#include <vector>
#include <array>
#include <cstring>
#include <cstdint>
#include <cmath>
#include <algorithm>
#include <map>
#include <string>
#include <atomic>
#include <thread>
#include <mutex>
#include <condition_variable>
#include <jni.h>
#ifdef HAVE_SOXR
#include <soxr.h>
#endif
#include <android/log.h>
#include <aaudio/AAudio.h>
#include <media/NdkMediaExtractor.h>
#include <media/NdkMediaCodec.h>
#include <media/NdkMediaFormat.h>
#ifdef __ARM_NEON
#include <arm_neon.h>
#endif

#define LOG_TAG "BeatraxusDSP"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

#ifndef M_PI
#define M_PI 3.14159265358979323846
#endif

// ===================== DSD / DoP UTILS =====================

struct DsfHeader {
    char id[4]; // "DSD "
    uint64_t size;
    uint64_t totalSize;
    uint64_t metadataPointer;
};

struct DsfFormatChunk {
    char id[4]; // "fmt "
    uint64_t size;
    uint32_t version;
    uint32_t formatId;
    uint32_t channelType;
    uint32_t channelCount;
    uint32_t sampleRate;
    uint32_t bitsPerSample;
    uint64_t sampleCount;
    uint32_t blockSize;
    uint32_t reserved;
};

class DsdProcessor {
public:
    // Packs 16 bits of DSD into a 24-bit PCM sample with DoP markers
    // DSD bits are expected in 16-bit units.
    static void packDoP(const uint8_t* dsd, int32_t* pcmInt, int frames, int channels, bool alternateMarker) {
        for (int f = 0; f < frames; f++) {
            for (int c = 0; c < channels; c++) {
                uint8_t marker = alternateMarker ? 0x05 : 0xFA;
                int32_t packed = (marker << 24) | (dsd[(f * channels + c) * 2] << 16) | (dsd[(f * channels + c) * 2 + 1] << 8);
                pcmInt[f * channels + c] = packed; // real integer sample, not reinterpreted
            }
            alternateMarker = !alternateMarker;
        }
    }

    static void dsdToPcm(const uint8_t* dsd, float* pcm, int frames, int channels) {
        // Bug 2 Fix: Real decimation with 32-tap windowed-sinc FIR
        // Each PCM sample is produced from one DSD byte per channel (8:1 decimation).
        // This takes DSD64 (2.8MHz) to DXD (352.8kHz).
        static const float fir[32] = {
            -0.0016f, -0.0022f, -0.0020f, 0.0000f, 0.0042f, 0.0104f, 0.0183f, 0.0270f,
            0.0355f, 0.0426f, 0.0475f, 0.0496f, 0.0487f, 0.0448f, 0.0384f, 0.0302f,
            0.0211f, 0.0121f, 0.0041f, -0.0023f, -0.0066f, -0.0087f, -0.0089f, -0.0076f,
            -0.0054f, -0.0030f, -0.0010f, 0.0003f, 0.0009f, 0.0010f, 0.0007f, 0.0004f
        };

        for (int f = 0; f < frames; f++) {
            for (int c = 0; c < channels; c++) {
                float sum = 0;
                // Look back up to 4 bytes (32 bits) for this channel to apply the 32-tap FIR
                for (int b_off = 0; b_off < 4; b_off++) {
                    int idx = f - b_off;
                    // 0xAA (10101010) is silence in DSD
                    uint8_t b = (idx >= 0) ? dsd[idx * channels + c] : 0xAA;
                    for (int bit = 0; bit < 8; bit++) {
                        float impulse = (b & (1 << (7 - bit))) ? 1.0f : -1.0f;
                        sum += impulse * fir[b_off * 8 + bit];
                    }
                }
                pcm[f * channels + c] = sum;
            }
        }
    }
};

// ===================== DITHER PROCESSOR =====================
class DitherProcessor {
    std::vector<uint32_t> lcgStateA, lcgStateB;
    std::vector<double> lastDitherErr;
    std::vector<double> lastNoise;
    int type = 2; // 2 = SHAPED
    int bitDepth = 16;
    bool enabled = false;

public:
    DitherProcessor() { init(2); }

    void init(int channels) {
        lcgStateA.assign(channels, 0x1234ABCD);
        lcgStateB.assign(channels, 0xDEADBEEF);
        for(int i=0; i<channels; i++) {
            lcgStateA[i] += i * 0x777;
            lcgStateB[i] += i * 0x333;
        }
        lastDitherErr.assign(channels, 0.0);
        lastNoise.assign(channels, 0.0);
    }

    void reset() {
        for(size_t i=0; i<lcgStateA.size(); i++) {
            lcgStateA[i] = 0x1234ABCD + (uint32_t)i * 0x777;
            lcgStateB[i] = 0xDEADBEEF + (uint32_t)i * 0x333;
        }
        std::fill(lastDitherErr.begin(), lastDitherErr.end(), 0.0);
        std::fill(lastNoise.begin(), lastNoise.end(), 0.0);
    }

    void setEnabled(bool e, int bd) {
        if (enabled != e || bitDepth != bd) {
            enabled = e;
            bitDepth = bd;
            // Clear history on state change to prevent DC offset pulse
            std::fill(std::begin(lastDitherErr), std::end(lastDitherErr), 0.0);
            std::fill(std::begin(lastNoise), std::end(lastNoise), 0.0);
        }
    }

    void setType(int t) {
        if (type != t) {
            type = t;
            // Clear history on type change
            std::fill(std::begin(lastDitherErr), std::end(lastDitherErr), 0.0);
            std::fill(std::begin(lastNoise), std::end(lastNoise), 0.0);
        }
    }

    template<typename T>
    void process(T* data, int frames, int channels) {
        if (!enabled || type == 0 || bitDepth >= 32) return;
        if (lcgStateA.size() < (size_t)channels) init(channels);

        double scale = 1.0 / (double)(1LL << (bitDepth - 1));

        for (int f = 0; f < frames; f++) {
            for (int c = 0; c < channels; c++) {
                uint32_t& stateA = lcgStateA[c];
                uint32_t& stateB = lcgStateB[c];

                stateA = 1664525u * stateA + 1013904223u;
                double r1 = (stateA >> 16) * (1.0 / 65536.0);
                stateB = 22695477u * stateB + 1u;
                double r2 = (stateB >> 16) * (1.0 / 65536.0);

                double noise = r1 - r2;
                int idx = f * channels + c;
                double input = static_cast<double>(data[idx]);

                if (type == 2) {
                    // Error-feedback noise shaping. The fed-back error must be this stage's own
                    // quantisation error (quantized - dithered); feeding back the total error made the
                    // filter recursive (pole at -0.9) and boosted high-frequency noise by ~20 dB.
                    input += -0.9 * lastDitherErr[c];           // apply 1st-order shaping
                    double dithered = input + noise * scale;
                    double quantized = std::floor(dithered / scale + 0.5) * scale;
                    lastDitherErr[c] = quantized - dithered;
                    data[idx] = static_cast<T>(quantized);
                } else if (type == 3) {
                    double hpNoise = noise - 0.5 * lastNoise[c];
                    lastNoise[c] = noise;
                    data[idx] = static_cast<T>(input + hpNoise * scale);
                } else {
                    data[idx] = static_cast<T>(input + noise * scale);
                }
            }
        }
    }
};

// ===================== KISS FFT MINIMAL =====================
#include <complex>

struct kiss_fft_state {
    int nfft;
    int inverse;
    std::vector<int> factors;
    std::vector<std::complex<double>> twiddles;
};

void kiss_fft_alloc(kiss_fft_state& state, int nfft, int inverse) {
    state.nfft = nfft;
    state.inverse = inverse;
    state.twiddles.resize(nfft);
    for (int i = 0; i < nfft; ++i) {
        double phase = (inverse ? 2.0 : -2.0) * M_PI * i / nfft;
        state.twiddles[i] = std::complex<double>(std::cos(phase), std::sin(phase));
    }
}

void kiss_fft_work(const kiss_fft_state& state, std::complex<double>* out, const std::complex<double>* in, int n, int step) {
    if (n == 1) {
        *out = *in;
        return;
    }
    int m = n / 2;
    kiss_fft_work(state, out, in, m, step * 2);
    kiss_fft_work(state, out + m, in + step, m, step * 2);
    for (int i = 0; i < m; ++i) {
        std::complex<double> t = state.twiddles[i * step] * out[i + m];
        out[i + m] = out[i] - t;
        out[i] += t;
    }
}

void kiss_fft(const kiss_fft_state& state, const std::complex<double>* in, std::complex<double>* out) {
    kiss_fft_work(state, out, in, state.nfft, 1);
    if (state.inverse) {
        for (int i = 0; i < state.nfft; ++i) out[i] /= state.nfft;
    }
}

// ===================== BIQUAD FILTER [RETAINED FOR EQ] =====================

enum class EqBandType : int {
    PEAKING = 0, LOW_SHELF = 1, HIGH_SHELF = 2,
    LOW_PASS = 3, HIGH_PASS = 4, NOTCH = 5,
    BAND_PASS = 6, ALL_PASS = 7
};

struct BiquadState {
    double b0, b1, b2, a1, a2;
    double z1_l, z2_l, z1_r, z2_r;
    bool enabled = true;
    EqBandType filterType = EqBandType::PEAKING;
    float freq, gain, q;

    BiquadState() { reset(); }

    void reset() {
        b0 = 1.0; b1 = 0.0; b2 = 0.0;
        a1 = 0.0; a2 = 0.0;
        z1_l = z2_l = z1_r = z2_r = 0.0;
    }

    template<typename T>
    inline void process(T& l, T& r) {
        if (!enabled || (filterType <= (EqBandType)2 && std::abs(gain) < 0.001f)) return;

        double in_l = (double)l;
        double out_l = in_l * b0 + z1_l;
        z1_l = in_l * b1 + z2_l - a1 * out_l;
        z2_l = in_l * b2 - a2 * out_l;
        l = (T)out_l;

        double in_r = (double)r;
        double out_r = in_r * b0 + z1_r;
        z1_r = in_r * b1 + z2_r - a1 * out_r;
        z2_r = in_r * b2 - a2 * out_r;
        r = (T)out_r;
    }

    template<typename T>
    inline void processSingle(T& s, bool isRight) {
        if (!enabled || (filterType <= (EqBandType)2 && std::abs(gain) < 0.001f)) return;

        double in = (double)s;
        double& z1 = isRight ? z1_r : z1_l;
        double& z2 = isRight ? z2_r : z2_l;

        double out = in * b0 + z1;
        z1 = in * b1 + z2 - a1 * out;
        z2 = in * b2 - a2 * out;
        s = (T)out;
    }

    void update(double sr) {
        double safeFreq = std::min((double)freq, sr * 0.49);
        double w0 = 2.0 * M_PI * safeFreq / sr;
        double alpha = std::sin(w0) / (2.0 * q);
        double cosw0 = std::cos(w0);
        double A = std::pow(10.0, gain / 40.0);
        double a0 = 1.0;

        switch (filterType) {
            case EqBandType::PEAKING:
                a0 = 1.0 + alpha / A;
                b0 = (1.0 + alpha * A) / a0;
                b1 = (-2.0 * cosw0) / a0;
                b2 = (1.0 - alpha * A) / a0;
                a1 = (-2.0 * cosw0) / a0;
                a2 = (1.0 - alpha / A) / a0;
                break;
            case EqBandType::LOW_SHELF:
                {
                    double sqrtA = std::sqrt(A);
                    a0 = (A + 1.0) + (A - 1.0) * cosw0 + 2.0 * sqrtA * alpha;
                    b0 = (A * ((A + 1.0) - (A - 1.0) * cosw0 + 2.0 * sqrtA * alpha)) / a0;
                    b1 = (2.0 * A * ((A - 1.0) + (A + 1.0) * cosw0)) / a0;
                    b2 = (A * ((A + 1.0) - (A - 1.0) * cosw0 - 2.0 * sqrtA * alpha)) / a0;
                    a1 = (-2.0 * ((A - 1.0) + (A + 1.0) * cosw0)) / a0;
                    a2 = ((A + 1.0) + (A - 1.0) * cosw0 - 2.0 * sqrtA * alpha) / a0;
                }
                break;
            case EqBandType::HIGH_SHELF:
                {
                    double sqrtA = std::sqrt(A);
                    a0 = (A + 1.0) - (A - 1.0) * cosw0 + 2.0 * sqrtA * alpha;
                    b0 = (A * ((A + 1.0) + (A - 1.0) * cosw0 + 2.0 * sqrtA * alpha)) / a0;
                    b1 = (-2.0 * A * ((A - 1.0) + (A + 1.0) * cosw0)) / a0;
                    b2 = (A * ((A + 1.0) + (A - 1.0) * cosw0 - 2.0 * sqrtA * alpha)) / a0;
                    a1 = (2.0 * ((A - 1.0) - (A + 1.0) * cosw0)) / a0;
                    a2 = ((A + 1.0) - (A - 1.0) * cosw0 - 2.0 * sqrtA * alpha) / a0;
                }
                break;
            case EqBandType::LOW_PASS:
                a0 = 1.0 + alpha;
                b0 = (1.0 - cosw0) / 2.0 / a0;
                b1 = (1.0 - cosw0) / a0;
                b2 = (1.0 - cosw0) / 2.0 / a0;
                a1 = (-2.0 * cosw0) / a0;
                a2 = (1.0 - alpha) / a0;
                break;
            case EqBandType::HIGH_PASS:
                a0 = 1.0 + alpha;
                b0 = (1.0 + cosw0) / 2.0 / a0;
                b1 = -(1.0 + cosw0) / a0;
                b2 = (1.0 + cosw0) / 2.0 / a0;
                a1 = (-2.0 * cosw0) / a0;
                a2 = (1.0 - alpha) / a0;
                break;
            case EqBandType::NOTCH:
                a0 = 1.0 + alpha;
                b0 = 1.0 / a0;
                b1 = -2.0 * cosw0 / a0;
                b2 = 1.0 / a0;
                a1 = -2.0 * cosw0 / a0;
                a2 = (1.0 - alpha) / a0;
                break;
            case EqBandType::BAND_PASS:
                a0 = 1.0 + alpha;
                b0 = alpha / a0;
                b1 = 0.0;
                b2 = -alpha / a0;
                a1 = -2.0 * cosw0 / a0;
                a2 = (1.0 - alpha) / a0;
                break;
            case EqBandType::ALL_PASS:
                a0 = 1.0 + alpha;
                b0 = (1.0 - alpha) / a0;
                b1 = -2.0 * cosw0 / a0;
                b2 = (1.0 + alpha) / a0;
                a1 = -2.0 * cosw0 / a0;
                a2 = (1.0 - alpha) / a0;
                break;
        }
    }

    void setLowShelf(double sr, float f, float g, float q_val) {
        filterType = EqBandType::LOW_SHELF;
        freq = f; gain = g; q = q_val;
        update(sr);
    }
    void setPeaking(double sr, float f, float g, float q_val) {
        filterType = EqBandType::PEAKING;
        freq = f; gain = g; q = q_val;
        update(sr);
    }
    void setHighShelf(double sr, float f, float g, float q_val) {
        filterType = EqBandType::HIGH_SHELF;
        freq = f; gain = g; q = q_val;
        update(sr);
    }
    void setLowPass(double sr, float f, float g, float q_val) {
        filterType = EqBandType::LOW_PASS;
        freq = f; gain = g; q = q_val;
        update(sr);
    }
    void setHighPass(double sr, float f, float g, float q_val) {
        filterType = EqBandType::HIGH_PASS;
        freq = f; gain = g; q = q_val;
        update(sr);
    }

    std::complex<double> response(double f, double sr) {
        if (!enabled) return 1.0;
        if (filterType == EqBandType::PEAKING && std::abs(gain) < 0.001) return 1.0;

        double w = 2.0 * M_PI * f / sr;
        std::complex<double> ejw = std::polar(1.0, -w);
        std::complex<double> ejw2 = std::polar(1.0, -2.0 * w);
        return (b0 + b1 * ejw + b2 * ejw2) / (1.0 + a1 * ejw + a2 * ejw2);
    }
};

// ===================== LINKWITZ-RILEY 4TH ORDER (LR4) =====================
// High-precision crossover filter. LR4 consists of two cascaded 2nd-order Butterworth
// filters, which provides a 24dB/octave slope and perfectly flat summation.
class LR4Filter {
    struct Biquad {
        double b0, b1, b2, a1, a2;
        double z1[2], z2[2]; // Stereo state
        void reset() { z1[0]=z1[1]=z2[0]=z2[1]=0.0; }
        void setLP(double f, double sr) {
            double omega = 2.0 * M_PI * f / sr;
            double sn = std::sin(omega), cs = std::cos(omega);
            double alpha = sn / std::sqrt(2.0);
            double a0 = 1.0 + alpha;
            b0 = (1.0 - cs) * 0.5 / a0; b1 = (1.0 - cs) / a0; b2 = (1.0 - cs) * 0.5 / a0;
            a1 = -2.0 * cs / a0; a2 = (1.0 - alpha) / a0;
        }
        void setHP(double f, double sr) {
            double omega = 2.0 * M_PI * f / sr;
            double sn = std::sin(omega), cs = std::cos(omega);
            double alpha = sn / std::sqrt(2.0);
            double a0 = 1.0 + alpha;
            b0 = (1.0 + cs) * 0.5 / a0; b1 = -(1.0 + cs) / a0; b2 = (1.0 + cs) * 0.5 / a0;
            a1 = -2.0 * cs / a0; a2 = (1.0 - alpha) / a0;
        }
        inline void process(double& l, double& r) {
            double in[2] = {l, r};
            for(int i=0; i<2; i++) {
                double out = in[i] * b0 + z1[i];
                z1[i] = in[i] * b1 + z2[i] - a1 * out;
                z2[i] = in[i] * b2 - a2 * out;
                in[i] = out;
            }
            l = in[0]; r = in[1];
        }
    };
    Biquad b1, b2; // Cascaded Butterworths
public:
    void reset() { b1.reset(); b2.reset(); }
    void setLP(double f, double sr) { b1.setLP(f, sr); b2.setLP(f, sr); }
    void setHP(double f, double sr) { b1.setHP(f, sr); b2.setHP(f, sr); }
    inline void process(double& l, double& r) { b1.process(l, r); b2.process(l, r); }
};

// 8-Band Crossover using a tree of LR4 filters
class Crossover8Band {
    // 2nd-order allpass, Q = 1/sqrt(2). This is exactly (LP4 + HP4) of an LR4 pair, so
    // running band i through the allpass of every *later* split makes all 8 bands share the
    // same phase response and the recombined output flat (see compensate()).
    struct AllPass2 {
        double b0 = 1, b1 = 0, b2 = 0, a1 = 0, a2 = 0;
        double z1[2] = {0, 0}, z2[2] = {0, 0};
        void set(double f, double sr) {
            double w = 2.0 * M_PI * f / sr, sn = std::sin(w), cs = std::cos(w);
            double al = sn / std::sqrt(2.0), a0 = 1.0 + al;
            b0 = (1.0 - al) / a0; b1 = -2.0 * cs / a0; b2 = (1.0 + al) / a0;
            a1 = -2.0 * cs / a0;  a2 = (1.0 - al) / a0;
        }
        void reset() { z1[0] = z1[1] = z2[0] = z2[1] = 0.0; }
        inline void process(double& l, double& r) {
            double in[2] = {l, r};
            for (int c = 0; c < 2; c++) {
                double out = in[c] * b0 + z1[c];
                z1[c] = in[c] * b1 + z2[c] - a1 * out;
                z2[c] = in[c] * b2 - a2 * out;
                in[c] = out;
            }
            l = in[0]; r = in[1];
        }
    };

    LR4Filter tree[7][2]; // 7 split points, each has LP and HP
    AllPass2 comp[7][7];  // comp[band][split], used for split > band
    double splitFreqs[7] = {120, 280, 550, 1100, 2500, 5000, 10000};
public:
    void init(double sr) {
        // A split point at or above Nyquist (5 kHz / 10 kHz at 8-16 kHz sample rates) makes the
        // biquads unstable and the output blows up. Keep every split below Nyquist; for any
        // sample rate where the split is already valid min() returns it unchanged.
        const double fMax = 0.49 * sr;
        for(int i=0; i<7; i++) {
            tree[i][0].setLP(std::min(splitFreqs[i], fMax), sr);
            tree[i][1].setHP(std::min(splitFreqs[i], fMax), sr);
            tree[i][0].reset(); tree[i][1].reset();
            for (int j = 0; j < 7; j++) { comp[i][j].set(std::min(splitFreqs[j], fMax), sr); comp[i][j].reset(); }
        }
    }
    // Phase-aligns the 8 bands produced by split() (in place). A plain serial LR4 split is NOT
    // flat when its bands are summed (about -4.7 dB around the crossover points), because the
    // lower bands never see the phase shift of the later splits. After this call the bands sum to
    // an allpass (flat magnitude). split() itself is unchanged; the caller decides whether to use
    // the raw bands or these compensated ones (see kFlatCrossoverWhenSpatialOff).
    void compensate(double L[8], double R[8]) {
        for (int i = 0; i < 7; i++)
            for (int j = i + 1; j < 7; j++) comp[i][j].process(L[i], R[i]);
    }
    void resetCompensation() {
        for (int i = 0; i < 7; i++) for (int j = 0; j < 7; j++) comp[i][j].reset();
    }
    // Splits input signal into 8 bands using sequential Linkwitz-Riley stages.
    void split(double l, double r, double outL[8], double outR[8]) {
        double curL = l; double curR = r;
        for(int i=0; i<7; i++) {
            double bandL = curL, bandR = curR;
            tree[i][0].process(bandL, bandR);
            outL[i] = bandL; outR[i] = bandR;
            tree[i][1].process(curL, curR);
        }
        outL[7] = curL; outR[7] = curR;
    }
};


class EqEngine {
    static constexpr int FIR_LEN = 2047;
    static constexpr int FFT_SIZE = 8192;
    static constexpr int HOP_SIZE = FFT_SIZE - FIR_LEN + 1;

    // 1.2: Double buffered band states for lock-free read/write
    std::array<BiquadState, 32> bands[2];
    std::atomic<int> activeBandsIdx{0};

    std::atomic<bool> enabled{false};
    std::atomic<bool> linearPhase{false};
    std::atomic<float> lastSr{48000};

    // FIR state
    // 1.1: Double buffered coefficients
    std::vector<double> firFreq[2];
    std::atomic<int> activeFirIdx{0};

    std::vector<double> overlapL, overlapR;
    kiss_fft_state fftForward, fftInverse;

    // Internal buffers to avoid allocations in audio thread
    std::vector<std::complex<double>> specL, specR, timeL, timeR;

    // 1.1: Pre-allocated scratch buffers for recomputeFir (Worker thread ONLY)
    std::vector<std::complex<double>> scratchH, scratchImp, scratchFirComplex, scratchFreqComplex;
    std::vector<double> scratchFir;

    // Worker thread components
    std::thread workerThread;
    std::mutex workerMutex;
    std::condition_variable workerCv;
    std::atomic<bool> workerExit{false};
    std::atomic<bool> recomputeRequested{false};
    std::atomic<double> autoHeadroomGain{1.0};
    std::atomic<double> autoHeadroomMeterDb{0.0};
    static constexpr double kHeadroomCompensationFactor = 0.35;
    static constexpr double kMaxHeadroomReductionDb = 4.0;

    void workerLoop() {
        while (!workerExit) {
            {
                std::unique_lock<std::mutex> lock(workerMutex);
                workerCv.wait(lock, [this] { return recomputeRequested.load() || workerExit.load(); });
                if (workerExit) break;
                recomputeRequested = false;
            }
            if (linearPhase) recomputeFir();

            // 2.7: Compute headroom
            double peakDb = computePeakGainDb(lastSr.load());
            autoHeadroomMeterDb.store(peakDb > 0.0 ? peakDb : 0.0, std::memory_order_release);
            double autoHeadroomDb = (peakDb > 0.0)
                ? -std::min(peakDb * kHeadroomCompensationFactor, kMaxHeadroomReductionDb)
                : 0.0;
            autoHeadroomGain.store(std::pow(10.0, autoHeadroomDb / 20.0), std::memory_order_release);
        }
    }

    double computePeakGainDb(int sampleRate) {
        const int kProbePoints = 256;
        double peakLinear = 0.0;
        int bandsIdx = activeBandsIdx.load(std::memory_order_acquire);
        std::array<BiquadState, 32> currentBands = bands[bandsIdx]; // COPY, not reference

        for (int i = 0; i < kProbePoints; ++i) {
            double t = (double)i / (kProbePoints - 1);
            double freq = 20.0 * std::pow((sampleRate / 2.0) / 20.0, t); // 20 Hz .. Nyquist

            std::complex<double> response(1.0, 0.0);
            for (auto& band : currentBands) {
                if (!band.enabled) continue;
                response *= band.response(freq, sampleRate);
            }
            peakLinear = std::max(peakLinear, std::abs(response));
        }
        return 20.0 * std::log10(std::max(peakLinear, 1e-6));
    }

public:
    EqEngine() {
        kiss_fft_alloc(fftForward, FFT_SIZE, 0);
        kiss_fft_alloc(fftInverse, FFT_SIZE, 1);
        overlapL.resize(FFT_SIZE, 0.0);
        overlapR.resize(FFT_SIZE, 0.0);
        specL.resize(FFT_SIZE); specR.resize(FFT_SIZE);
        timeL.resize(FFT_SIZE); timeR.resize(FFT_SIZE);

        scratchH.resize(FFT_SIZE);
        scratchImp.resize(FFT_SIZE);
        scratchFir.resize(FFT_SIZE);
        scratchFirComplex.resize(FFT_SIZE);
        scratchFreqComplex.resize(FFT_SIZE);

        firFreq[0].assign(FFT_SIZE * 2, 0.0);
        firFreq[1].assign(FFT_SIZE * 2, 0.0);

        workerThread = std::thread(&EqEngine::workerLoop, this);
    }

    ~EqEngine() {
        workerExit = true;
        workerCv.notify_all();
        if (workerThread.joinable()) workerThread.join();
    }

    void setEnabled(bool e) { enabled = e; }
    void setPhaseMode(bool lp) {
        if (linearPhase != lp) {
            linearPhase = lp;
            recomputeRequested = true;
            workerCv.notify_one();
        }
    }

    void setBand(int idx, float f, float g, float q, int type) {
        if (idx < 0 || idx >= 32) return;

        int currentActive = activeBandsIdx.load(std::memory_order_acquire);
        int stagingIdx = 1 - currentActive;

        // Copy current state to staging
        bands[stagingIdx] = bands[currentActive];

        bands[stagingIdx][idx].freq = f;
        bands[stagingIdx][idx].gain = g;
        bands[stagingIdx][idx].q = q;
        bands[stagingIdx][idx].filterType = (EqBandType)type;
        bands[stagingIdx][idx].enabled = (type > 2 || std::abs(g) > 0.001f);
        bands[stagingIdx][idx].update(lastSr.load());

        activeBandsIdx.store(stagingIdx, std::memory_order_release);

        recomputeRequested = true;
        workerCv.notify_one();
    }

    void init(float sr) {
        lastSr = sr;
        int currentActive = activeBandsIdx.load(std::memory_order_acquire);
        int stagingIdx = 1 - currentActive;

        bands[stagingIdx] = bands[currentActive];
        for (auto& b : bands[stagingIdx]) b.update(sr);

        activeBandsIdx.store(stagingIdx, std::memory_order_release);

        recomputeRequested = true;
        workerCv.notify_one();
    }

    template<typename T>
    void process(T* buf, int frames, int channels) {
        if (!enabled.load(std::memory_order_relaxed)) return;

        if (linearPhase.load(std::memory_order_relaxed)) processFir(buf, frames, channels);
        else processIir(buf, frames, channels);
    }

    int getLatencyFrames() const {
        return linearPhase.load(std::memory_order_relaxed) ? (FIR_LEN / 2) : 0;
    }

    double getAutoHeadroomGain() const {
        return autoHeadroomGain.load(std::memory_order_acquire);
    }
    double getAutoHeadroomMeterDb() const {
        return autoHeadroomMeterDb.load(std::memory_order_acquire);
    }

    void flush() {
        for (int i = 0; i < 2; i++) {
            for (auto& b : bands[i]) { b.z1_l = b.z2_l = b.z1_r = b.z2_r = 0.0; }
        }
        std::fill(overlapL.begin(), overlapL.end(), 0.0);
        std::fill(overlapR.begin(), overlapR.end(), 0.0);
    }

private:
    void recomputeFir() {
        int bandsIdx = activeBandsIdx.load(std::memory_order_acquire);
        std::array<BiquadState, 32> currentBands = bands[bandsIdx]; // COPY, not reference
        float sr = lastSr.load();

        for (int i = 0; i <= FFT_SIZE / 2; ++i) {
            double f = (double)i * sr / FFT_SIZE;
            double mag = 1.0;
            for (auto& b : currentBands) {
                if (b.enabled) {
                    std::complex<double> resp = b.response(f, sr);
                    mag *= std::abs(resp);
                }
            }
            scratchH[i] = std::complex<double>(mag, 0.0);
            if (i > 0 && i < FFT_SIZE / 2) scratchH[FFT_SIZE - i] = std::complex<double>(mag, 0.0);
        }

        kiss_fft(fftInverse, scratchH.data(), scratchImp.data());

        int half = FIR_LEN / 2;
        std::fill(scratchFir.begin(), scratchFir.end(), 0.0);
        for (int i = 0; i < FIR_LEN; ++i) {
            int idx = (i - half + FFT_SIZE) % FFT_SIZE;
            double w = 0.5 * (1.0 - std::cos(2.0 * M_PI * i / (FIR_LEN - 1))); // Hann window
            scratchFir[i] = scratchImp[idx].real() * w;
        }

        std::fill(scratchFirComplex.begin(), scratchFirComplex.end(), 0.0);
        for (int i = 0; i < FIR_LEN; ++i) scratchFirComplex[i] = scratchFir[i];

        kiss_fft(fftForward, scratchFirComplex.data(), scratchFreqComplex.data());

        int stagingFirIdx = 1 - activeFirIdx.load(std::memory_order_acquire);
        for(int i=0; i<FFT_SIZE; ++i) {
            firFreq[stagingFirIdx][i*2] = scratchFreqComplex[i].real();
            firFreq[stagingFirIdx][i*2+1] = scratchFreqComplex[i].imag();
        }
        activeFirIdx.store(stagingFirIdx, std::memory_order_release);
    }

    template<typename T>
    void processIir(T* buf, int frames, int channels) {
        int bandsIdx = activeBandsIdx.load(std::memory_order_acquire);
        auto& currentBands = bands[bandsIdx];
        if (channels == 2) {
#if defined(__ARM_NEON)
            if (std::is_same<T, float>::value) {
                // NEON optimization for 32-bit floats
                for (int f = 0; f < frames; f++) {
                    float32x2_t lr = vld1_f32((float*)&buf[f * 2]);
                    for (auto& b : currentBands) {
                        if (!b.enabled) continue;
                        float32x2_t z1 = {(float)b.z1_l, (float)b.z1_r};
                        float32x2_t z2 = {(float)b.z2_l, (float)b.z2_r};

                        float32x2_t out = vadd_f32(vmul_n_f32(lr, (float)b.b0), z1);
                        z1 = vsub_f32(vadd_f32(vmul_n_f32(lr, (float)b.b1), z2), vmul_n_f32(out, (float)b.a1));
                        z2 = vsub_f32(vmul_n_f32(lr, (float)b.b2), vmul_n_f32(out, (float)b.a2));

                        lr = out;
                        b.z1_l = (double)vget_lane_f32(z1, 0); b.z1_r = (double)vget_lane_f32(z1, 1);
                        b.z2_l = (double)vget_lane_f32(z2, 0); b.z2_r = (double)vget_lane_f32(z2, 1);
                    }
                    vst1_f32((float*)&buf[f * 2], lr);
                }
                return;
            }
#if defined(__aarch64__)
            if (std::is_same<T, double>::value) {
                // NEON optimization for 64-bit doubles (AArch64 ONLY)
                for (int f = 0; f < frames; f++) {
                    float64x2_t lr = vld1q_f64((double*)&buf[f * 2]);
                    for (auto& b : currentBands) {
                        if (!b.enabled) continue;
                        float64x2_t z1 = {b.z1_l, b.z1_r};
                        float64x2_t z2 = {b.z2_l, b.z2_r};

                        float64x2_t out = vaddq_f64(vmulq_n_f64(lr, b.b0), z1);
                        z1 = vsubq_f64(vaddq_f64(vmulq_n_f64(lr, b.b1), z2), vmulq_n_f64(out, b.a1));
                        z2 = vsubq_f64(vmulq_n_f64(lr, b.b2), vmulq_n_f64(out, b.a2));

                        lr = out;
                        b.z1_l = vgetq_lane_f64(z1, 0); b.z1_r = vgetq_lane_f64(z1, 1);
                        b.z2_l = vgetq_lane_f64(z2, 0); b.z2_r = vgetq_lane_f64(z2, 1);
                    }
                    vst1q_f64((double*)&buf[f * 2], lr);
                }
                return;
            }
#endif
#endif
            for (int f = 0; f < frames; f++) {
                double l = (double)buf[f * 2], r = (double)buf[f * 2 + 1];
                for (auto& b : currentBands) if (b.enabled) b.process(l, r);
                buf[f * 2] = (T)l; buf[f * 2 + 1] = (T)r;
            }
        } else {
            for (int f = 0; f < frames; f++) {
                // Process at least the first channel, or more if we have state.
                // For now, only process the first 2 channels properly to avoid corruption.
                double l = (double)buf[f * channels], r = (channels > 1) ? (double)buf[f * channels + 1] : 0.0;
                for (auto& b : currentBands) if (b.enabled) b.process(l, r);
                buf[f * channels] = (T)l;
                if (channels > 1) buf[f * channels + 1] = (T)r;
            }
        }
    }

    template<typename T>
    void processFir(T* buf, int frames, int channels) {
        int firIdx = activeFirIdx.load(std::memory_order_acquire);
        const auto& currentFir = firFreq[firIdx];
        int processed = 0;
        while (processed < frames) {
            int take = std::min(frames - processed, HOP_SIZE);

            std::fill(timeL.begin(), timeL.end(), 0.0);
            std::fill(timeR.begin(), timeR.end(), 0.0);
            if (channels >= 2) {
                for (int i = 0; i < take; i++) {
                    timeL[i] = (double)buf[(processed + i) * channels];
                    timeR[i] = (double)buf[(processed + i) * channels + 1];
                }
            } else {
                for (int i = 0; i < take; i++) {
                    timeL[i] = (double)buf[(processed + i) * channels];
                }
            }

            kiss_fft(fftForward, timeL.data(), specL.data());
            if (channels >= 2) kiss_fft(fftForward, timeR.data(), specR.data());

            for (int i = 0; i < FFT_SIZE; i++) {
                std::complex<double> f(currentFir[i*2], currentFir[i*2+1]);
                specL[i] *= f;
                if (channels >= 2) specR[i] *= f;
            }

            kiss_fft(fftInverse, specL.data(), timeL.data());
            if (channels >= 2) kiss_fft(fftInverse, specR.data(), timeR.data());

            if (channels >= 2) {
                for (int i = 0; i < take; i++) {
                    buf[(processed + i) * channels] = (T)(timeL[i].real() + overlapL[i]);
                    buf[(processed + i) * channels + 1] = (T)(timeR[i].real() + overlapR[i]);
                }
            } else {
                for (int i = 0; i < take; i++) {
                    buf[(processed + i) * channels] = (T)(timeL[i].real() + overlapL[i]);
                }
            }

            for (int i = 0; i < FFT_SIZE - take; i++) {
                overlapL[i] = (i + take < FFT_SIZE ? overlapL[i + take] : 0.0) + timeL[i + take].real();
                if (channels >= 2) {
                    overlapR[i] = (i + take < FFT_SIZE ? overlapR[i + take] : 0.0) + timeR[i + take].real();
                }
            }

            processed += take;
        }
    }
};

// ===================== DSP UTILITIES =====================

// ===================== LOOKAHEAD LIMITER (Transparent, Soft-Knee) =====================
class LookaheadLimiter {
    std::vector<double> delayBuffer;
    size_t delaySize = 0;
    size_t writePos = 0;
    double gainEnvelope = 1.0;
    double ceiling = 0.891; // -1 dBFS
    double releaseCoeff = 0.0;
    double attackCoeff = 0.0;
    int currentSampleRate = 48000;
    int currentChannels = 2;
    bool hardMode = false; // true = power-amp style: no soft knee, no envelope smoothing

public:
    void init(int sampleRate, int channels) {
        currentSampleRate = sampleRate;
        currentChannels = channels;
        // 5ms look-ahead delay for musical peak protection
        delaySize = (size_t)std::max(1, (int)std::ceil(0.005 * sampleRate));
        delayBuffer.assign(delaySize * channels, 0.0);
        writePos = 0;
        gainEnvelope = 1.0;

        // Default release/attack
        releaseCoeff = std::exp(-1.0 / (0.100 * sampleRate));
        attackCoeff = std::exp(-1.0 / (0.0005 * sampleRate));
    }

    void setParams(double thresholdDb, double attackMs, double releaseMs) {
        ceiling = std::pow(10.0, thresholdDb / 20.0);

        // Guard against 0 or negative ms, which would blow up the exp() below
        double safeAttackMs = std::max(0.01, attackMs);
        double safeReleaseMs = std::max(1.0, releaseMs);

        attackCoeff = std::exp(-1.0 / (safeAttackMs / 1000.0 * currentSampleRate));
        releaseCoeff = std::exp(-1.0 / (safeReleaseMs / 1000.0 * currentSampleRate));
    }

    void setHardMode(bool enabled) {
        hardMode = enabled;
    }

    template<typename T>
    void process(T* data, int frames, int channels) {
        if (delaySize == 0) return;

        for (int i = 0; i < frames; i++) {
            T maxPeak = 0;
            for (int c = 0; c < channels; c++) {
                T s = std::abs(data[i * channels + c]);
                if (s > maxPeak) maxPeak = s;
            }

            // 1. Required gain to hit ceiling
            double targetGain = 1.0;
            if (maxPeak > 1e-6) {
                if (hardMode) {
                    // Sharp threshold: untouched below ceiling, clamped exactly
                    // at it above — no soft-knee gain reduction pre-ceiling.
                    if ((double)maxPeak > ceiling) {
                        targetGain = ceiling / (double)maxPeak;
                    }
                } else {
                    // Soft-knee (quadratic) 6dB width
                    // Transition starts at -7dB, ends at -1dB
                    double peakDb = 20.0 * std::log10((double)maxPeak + 1e-9);
                    double ceilingDb = 20.0 * std::log10(ceiling);
                    double kneeDb = 6.0;

                    if (peakDb > ceilingDb + kneeDb / 2.0) {
                        targetGain = std::pow(10.0, (ceilingDb - peakDb) / 20.0);
                    } else if (peakDb > ceilingDb - kneeDb / 2.0) {
                        // Quadratic knee formula
                        double diff = peakDb - (ceilingDb - kneeDb / 2.0);
                        double reductionDb = (diff * diff) / (2.0 * kneeDb);
                        targetGain = std::pow(10.0, -reductionDb / 20.0);
                    }
                }
            }

            // 2. Envelope follower (Adjustable Attack, Adjustable Release)
            if (hardMode) {
                // No smoothing — gain snaps immediately to whatever's needed
                // this sample, like a plain peak clamp / power-amp limiter.
                gainEnvelope = targetGain;
            } else if (targetGain < gainEnvelope) {
                gainEnvelope = targetGain + (gainEnvelope - targetGain) * attackCoeff;
            } else {
                gainEnvelope = targetGain + (gainEnvelope - targetGain) * releaseCoeff;
            }

            // 3. Apply gain to delayed signal
            for (int c = 0; c < channels; c++) {
                size_t readPos = writePos * channels + c;
                T delayedSample = (T)delayBuffer[readPos];
                delayBuffer[readPos] = (double)data[i * channels + c];
                data[i * channels + c] = delayedSample * (T)gainEnvelope;
            }
            writePos = (writePos + 1) % delaySize;
        }
    }

    void reset() {
        std::fill(delayBuffer.begin(), delayBuffer.end(), 0.0);
        writePos = 0;
        gainEnvelope = 1.0;
    }
};

class DcBlocker {
    std::vector<double> x1, y1;
    double R;
public:
    DcBlocker() : R(0.999) { init(48000, 2); }
    void reset() { std::fill(x1.begin(), x1.end(), 0.0); std::fill(y1.begin(), y1.end(), 0.0); }
    void init(int sampleRate, int channels) {
        R = 1.0 - (2.0 * M_PI * 5.0 / sampleRate);
        x1.assign(channels, 0.0);
        y1.assign(channels, 0.0);
    }
    template<typename T>
    void process(T* buffer, int frames, int channels) {
        if (x1.size() < (size_t)channels) init(48000, channels);
        for (int f = 0; f < frames; f++) {
            for (int c = 0; c < channels; c++) {
                double in = (double)buffer[f * channels + c];
                double out = in - x1[c] + R * y1[c];
                x1[c] = in; y1[c] = out;
                buffer[f * channels + c] = (T)out;
            }
        }
    }
};

class Bs2b {
    double lp_b0, lp_b1, lp_a1;
    double lp_z_l, lp_z_r;
    static constexpr int DELAY_SAMPLES = 18;
    double delayL[DELAY_SAMPLES];
    double delayR[DELAY_SAMPLES];
    int delayIdx;
public:
    Bs2b() { reset(); }
    void reset() {
        lp_z_l = lp_z_r = 0.0;
        std::fill(std::begin(delayL), std::end(delayL), 0.0);
        std::fill(std::begin(delayR), std::end(delayR), 0.0);
        delayIdx = 0;
    }
    void init(int sampleRate, float cutHz = 700.0f) {
        double w = std::tan(M_PI * cutHz / sampleRate);
        double norm = 1.0 / (1.0 + w);
        lp_b0 = w * norm; lp_b1 = w * norm; lp_a1 = (w - 1.0) * norm;
    }
    template<typename T>
    inline void process(T& l, T& r, float level) {
        double in_l = (double)l; double in_r = (double)r;
        double lp_l = lp_b0 * in_l - lp_a1 * lp_z_l + lp_z_l;
        lp_z_l = lp_b1 * in_l - lp_a1 * lp_z_l;
        double lp_r = lp_b0 * in_r - lp_a1 * lp_z_r + lp_z_r;
        lp_z_r = lp_b1 * in_r - lp_a1 * lp_z_r;
        double blend = (double)level * 0.45;
        double direct = 1.0 - blend * 0.6;
        double dL = delayL[delayIdx]; double dR = delayR[delayIdx];
        delayL[delayIdx] = lp_l; delayR[delayIdx] = lp_r;
        delayIdx = (delayIdx + 1) % DELAY_SAMPLES;
        l = (T)(in_l * direct + dR * blend);
        r = (T)(in_r * direct + dL * blend);
    }
};

// ---- Helpers for the Modern spatial renderer ----
// Biquad coefficients (RBJ cookbook) shared by both ears.
struct SpatialBqCoef {
    double b0 = 1.0, b1 = 0.0, b2 = 0.0, a1 = 0.0, a2 = 0.0;
    void setHighShelf(double sr, double f, double gainDb, double q) {
        double w0 = 2.0 * M_PI * std::min(f, sr * 0.49) / sr;
        double alpha = std::sin(w0) / (2.0 * q), cs = std::cos(w0);
        double A = std::pow(10.0, gainDb / 40.0), sA = std::sqrt(A);
        double a0 = (A + 1.0) - (A - 1.0) * cs + 2.0 * sA * alpha;
        b0 = (A * ((A + 1.0) + (A - 1.0) * cs + 2.0 * sA * alpha)) / a0;
        b1 = (-2.0 * A * ((A - 1.0) + (A + 1.0) * cs)) / a0;
        b2 = (A * ((A + 1.0) + (A - 1.0) * cs - 2.0 * sA * alpha)) / a0;
        a1 = (2.0 * ((A - 1.0) - (A + 1.0) * cs)) / a0;
        a2 = ((A + 1.0) - (A - 1.0) * cs - 2.0 * sA * alpha) / a0;
    }
    void setPeaking(double sr, double f, double gainDb, double q) {
        double w0 = 2.0 * M_PI * std::min(f, sr * 0.49) / sr;
        double alpha = std::sin(w0) / (2.0 * q), cs = std::cos(w0);
        double A = std::pow(10.0, gainDb / 40.0);
        double a0 = 1.0 + alpha / A;
        b0 = (1.0 + alpha * A) / a0; b1 = (-2.0 * cs) / a0; b2 = (1.0 - alpha * A) / a0;
        a1 = (-2.0 * cs) / a0;       a2 = (1.0 - alpha / A) / a0;
    }
};
// Per-ear filter memory. Never bypassed (unlike BiquadState), so the state stays valid while a
// cue gain sweeps through 0 dB and there is no click when it comes back.
struct SpatialBqState {
    double z1 = 0.0, z2 = 0.0;
    void reset() { z1 = z2 = 0.0; }
    inline double tick(const SpatialBqCoef& c, double x) {
        double y = x * c.b0 + z1;
        z1 = x * c.b1 + z2 - c.a1 * y;
        z2 = x * c.b2 - c.a2 * y;
        return y;
    }
};
// A control value that glides linearly from its previous block value (a) to the new one (b).
struct SpatialRamp {
    double a = 0.0, b = 0.0;
    inline double at(double u) const { return a + (b - a) * u; }
    void push(double v, bool snap) { a = snap ? v : b; b = v; }
    void set(double v) { a = b = v; }
};
// Biquad coefficients that step toward a new target in equal increments, one per sample.
// (Stepping all five coefficients every 16 samples put a small click on every block while a
// source was moving.)
struct SpatialBqRamp {
    SpatialBqCoef cur, inc;
    void snapTo(const SpatialBqCoef& t) { cur = t; inc = SpatialBqCoef{0, 0, 0, 0, 0}; }
    void glideTo(const SpatialBqCoef& t, double steps) {
        inc.b0 = (t.b0 - cur.b0) / steps; inc.b1 = (t.b1 - cur.b1) / steps; inc.b2 = (t.b2 - cur.b2) / steps;
        inc.a1 = (t.a1 - cur.a1) / steps; inc.a2 = (t.a2 - cur.a2) / steps;
    }
    inline void advance() {
        cur.b0 += inc.b0; cur.b1 += inc.b1; cur.b2 += inc.b2; cur.a1 += inc.a1; cur.a2 += inc.a2;
    }
};
// The build uses -ffast-math, which lets the compiler assume values are finite and delete
// std::isfinite() checks. Test the exponent bits instead; that survives fast-math.
static inline bool spatialIsFinite(double x) {
    uint64_t bits; std::memcpy(&bits, &x, sizeof(bits));
    return ((bits >> 52) & 0x7FFu) != 0x7FFu;
}

// Refactored to support 8-band per-stem spatialization with HRTF cues.
// The engine splits the signal using an LR4 crossover and applies independent
// Panning, Distance, Depth, and Spectral (HRTF) processing to each band.
class Audio3DStageEngine {
    static constexpr int NUM_BANDS = 8;
    Crossover8Band crossover;

    struct BandSpatialState {
        double targetAz = 0.0, curAz = 0.0;
        double targetEl = 0.0, curEl = 0.0;
        double targetDist = 2.0, curDist = 2.0;

        // Per-band depth delay
        std::vector<double> delayL, delayR;
        size_t delaySize = 0, writePos = 0;
        double lpStateL = 0.0, lpStateR = 0.0;

        // ITD Delay buffers (Max ~1ms for extreme HRTF)
        std::vector<double> itdBufL, itdBufR;
        size_t itdSize = 0, itdWritePos = 0;

        // Spectral cues (HRTF) - Cascade of 2 Biquads per ear
        BiquadState hrtfL[2], hrtfR[2];

        // Elevation filters (persistent state to prevent clicks)
        BiquadState elFilterL, elFilterR;

        // ---- Modern-mode (Spatial Audio ON) renderer state ----
        // Spectral cue filters per ear (front/back shelf+notch, elevation shelf+pinna peak).
        // Coefficients are shared by both ears; only the memory is per ear.
        SpatialBqRamp bsC, bnC, esC, epC;
        SpatialBqState bsL, bsR, bnL, bnR, esL, esR, epL, epR;
        double shadowL = 0.0, shadowR = 0.0;     // head-shadow one-pole state (far ear)
        // Cue cache. Cues are recomputed every kCoefInterval samples (trig/pow/biquad design per
        // sample was the CPU hotspot) and every value that touches the waveform is then glided
        // across the block, so a moving source never zippers or clicks.
        SpatialRamp gL, gR, gD;                  // ear gains (applied to the mid), distance gain
        SpatialRamp itd, dly;                    // interaural delay (+ delays L) / depth delay, samples
        SpatialRamp shL, shR, air, sideK;        // head-shadow blend per ear, air-absorption coeff, side level
        bool cuesValid = false;
    };

    // HRTF "personality" profiles (index == HrtfMode ordinal).
    // Natural(Balanced), Natural(Wide), Cinematic, Studio(Reference)
    struct HrtfProfile { double ild, itd, shadow, back, elev, side; };
    static constexpr HrtfProfile kProfiles[4] = {
        {1.00, 1.00, 1.00, 1.00, 1.00, 1.00},
        {1.15, 1.25, 1.10, 1.00, 1.00, 0.85},
        {1.10, 1.40, 1.00, 1.30, 1.30, 0.80},
        {0.80, 0.80, 0.50, 0.40, 0.60, 1.20},
    };
    static constexpr int kCoefInterval = 16;     // samples between cue-coefficient refreshes
    // How much of the interaural time difference each band gets. Keep every entry at 1.0: the
    // bands overlap around each crossover point and carry the same signal there, so giving
    // neighbouring bands DIFFERENT delays makes them partly cancel on the far ear. Measured with a
    // hard-panned mono source, weights {1,1,1,1,.5,.15,0,0} cut the far ear by 18-37 dB at 1.3,
    // 2.4 and 5 kHz, while all-1.0 gives a smooth roll-off.
    static constexpr double kBandItdWeight[NUM_BANDS] = {1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0};
    static constexpr double kSideRetain = 0.55;  // how much of the original stereo difference survives
    // The flat (phase-aligned) crossover is used for the whole Modern path, Spatial on or off. The
    // original serial LR4 split loses 2-4.6 dB between 100 Hz and 5 kHz when its bands are summed,
    // which colours the Sound Stage even with Spatial off. Set to false to restore that response.
    static constexpr bool kFlatCrossoverWhenSpatialOff = true;
    unsigned int coefTick = 0;
    double shadowCoef = 0.4;                     // one-pole LP (~4 kHz) for head shadow
    double flatMix = 0.0;                        // 0 = original bands, 1 = phase-aligned bands
    bool flatWasOn = false;
    bool wetWasActive = false;

    BandSpatialState bands[NUM_BANDS];
    double targetWidth = 1.0, curWidth = 1.0;
    double targetCenterLock = 0.0, curCenterLock = 0.0;
    double targetSpatialIntensity = 1.0, curSpatialIntensity = 1.0;
    int hrtfMode = 0; // 0=Natural, 1=Natural Wide, 2=Cinematic, 3=Studio
    int spatialUiMode = 0; // 0=Modern, 1=Classic
    bool engineEnabled = false;
    int currentSampleRate = 48000;

public:
    void init(int sampleRate) {
        currentSampleRate = sampleRate;
        crossover.init((double)sampleRate);
        shadowCoef = 1.0 - std::exp(-2.0 * M_PI * 4000.0 / (double)sampleRate);
        coefTick = 0;

        for (int i = 0; i < NUM_BANDS; i++) {
            // Up to 25ms of depth delay per band
            bands[i].delaySize = (size_t)std::ceil(0.025 * sampleRate) + 4;
            bands[i].delayL.assign(bands[i].delaySize, 0.0);
            bands[i].delayR.assign(bands[i].delaySize, 0.0);
            bands[i].writePos = 0;
            bands[i].lpStateL = 0.0;
            bands[i].lpStateR = 0.0;

            // ITD Delay (Max 1ms)
            bands[i].itdSize = (size_t)std::ceil(0.0012 * sampleRate) + 4;
            bands[i].itdBufL.assign(bands[i].itdSize, 0.0);
            bands[i].itdBufR.assign(bands[i].itdSize, 0.0);
            bands[i].itdWritePos = 0;

            for(int j=0; j<2; j++) {
                bands[i].hrtfL[j].reset(); bands[i].hrtfR[j].reset();
            }
            bands[i].elFilterL.reset(); bands[i].elFilterR.reset();

            resetModernWetState(bands[i]);
        }
        flatMix = 0.0; flatWasOn = false; wetWasActive = false;
    }

    void setEnabled(bool enabled) { engineEnabled = enabled; }
    bool isEnabled() const { return engineEnabled; }

    void setWidth(double width) { targetWidth = std::clamp(width, 0.0, 2.0); }
    void setCenterLock(double centerLock) { targetCenterLock = std::clamp(centerLock, 0.0, 1.0); }
    void setSpatialIntensity(double intensity) { targetSpatialIntensity = std::clamp(intensity, 0.0, 1.0); }
    void setHrtfMode(int mode) { hrtfMode = std::clamp(mode, 0, 3); }
    void setSpatialUiMode(int mode) { spatialUiMode = mode; }

    void setBandPosition(int index, double azimuthDeg, double elevationDeg, double distanceM) {
        if (index < 0 || index >= NUM_BANDS) return;
        bands[index].targetAz = azimuthDeg;
        bands[index].targetEl = elevationDeg;
        bands[index].targetDist = std::max(0.3, distanceM);
    }

    void process(double& left, double& right) {
        if (!engineEnabled) return;

        const double smoothCoeff = 0.0015; // Smooth over ~10-20ms
        curWidth += (targetWidth - curWidth) * smoothCoeff;
        curCenterLock += (targetCenterLock - curCenterLock) * smoothCoeff;
        curSpatialIntensity += (targetSpatialIntensity - curSpatialIntensity) * smoothCoeff;

        coefTick++;

        if (spatialUiMode == 1) {
            // Classic Mode: treated as two independent speakers (L and R)
            double l0 = left, r0 = 0.0;
            processBand(0, l0, r0, smoothCoeff);
            double l1 = 0.0, r1 = right;
            processBand(1, l1, r1, smoothCoeff);
            left = l0 + l1;
            right = r0 + r1;
        } else {
            // Modern Mode: 8-band crossover
            double bandL[NUM_BANDS], bandR[NUM_BANDS];
            crossover.split(left, right, bandL, bandR);

            // Phase-aligned (flat) bands, glided in/out over ~10-20 ms. With
            // kFlatCrossoverWhenSpatialOff they are used whenever the engine runs; otherwise only
            // while Spatial is on (flatMix stays exactly 0 and the raw LR4 bands pass through).
            const bool flatWanted = kFlatCrossoverWhenSpatialOff || targetSpatialIntensity > 0.001;
            flatMix += ((flatWanted ? 1.0 : 0.0) - flatMix) * smoothCoeff;
            if (!flatWanted && flatMix < 1e-4) flatMix = 0.0;
            if (flatMix > 0.0) {
                double cL[NUM_BANDS], cR[NUM_BANDS];
                for (int b = 0; b < NUM_BANDS; b++) { cL[b] = bandL[b]; cR[b] = bandR[b]; }
                crossover.compensate(cL, cR);
                for (int b = 0; b < NUM_BANDS; b++) {
                    bandL[b] += (cL[b] - bandL[b]) * flatMix;
                    bandR[b] += (cR[b] - bandR[b]) * flatMix;
                }
                flatWasOn = true;
            } else if (flatWasOn) {
                crossover.resetCompensation();   // start clean next time Spatial is switched on
                flatWasOn = false;
            }

            // When the spatial renderer goes idle, wipe its delay lines / filter memory so old
            // audio can never leak back in when it is switched on again.
            const bool wetNow = curSpatialIntensity > 0.001;
            if (wetWasActive && !wetNow) {
                for (int b = 0; b < NUM_BANDS; b++) resetModernWetState(bands[b]);
            }
            wetWasActive = wetNow;

            double outSumL = 0.0, outSumR = 0.0;
            for (int i = 0; i < NUM_BANDS; i++) {
                processBand(i, bandL[i], bandR[i], smoothCoeff);
                outSumL += bandL[i];
                outSumR += bandR[i];
            }
            left = outSumL;
            right = outSumR;
        }
    }

private:
    void processBand(int i, double& bL, double& bR, double smoothCoeff) {
        BandSpatialState& s = bands[i];

        // 1. Parameter Smoothing
        if (spatialUiMode == 0) {
            // Modern: glide along the SHORTEST arc. A plain linear glide from 350 deg to 10 deg
            // would sweep the source through the back of the head (180 deg) on its way.
            double dAz = s.targetAz - s.curAz;
            if (dAz != 0.0) {
                if (dAz > 180.0 || dAz < -180.0) dAz -= 360.0 * std::floor(dAz / 360.0 + 0.5);
                s.curAz += dAz * smoothCoeff;
                if (s.curAz >= 360.0) s.curAz -= 360.0; else if (s.curAz < 0.0) s.curAz += 360.0;
            }
        } else {
            s.curAz += (s.targetAz - s.curAz) * smoothCoeff;
        }
        s.curEl += (s.targetEl - s.curEl) * smoothCoeff;
        s.curDist += (s.targetDist - s.curDist) * smoothCoeff;

        // 2. Width Expansion (Independent of 3D Pos)
        double mid = (bL + bR) * 0.5;
        double side = (bL - bR) * 0.5;
        double focusedSide = (side * curWidth) * (1.0 - curCenterLock) + (side * curCenterLock);
        bL = mid + focusedSide;
        bR = mid - focusedSide;

        // 3. 3D Spatialization (Apply only if Intensity > 0)
        if (curSpatialIntensity > 0.001 && spatialUiMode == 0) {
            // Modern mode: improved spatial renderer (only runs when Spatial Audio is ON).
            processModernWet(i, s, bL, bR);
        } else if (curSpatialIntensity > 0.001) {
            // Classic mode: unchanged legacy renderer.
            double azRad = (s.curAz - 90.0) * M_PI / 180.0;
            double cosAz = std::cos(azRad); // Positive = Right, Negative = Left
            double sinAz = std::sin(azRad); // Front/Back factor

            // a. Equal-Power Panning (Inter-aural Level Difference - ILD)
            double panL = std::sqrt(std::max(0.0, (1.0 - cosAz) * 0.5));
            double panR = std::sqrt(std::max(0.0, (1.0 + cosAz) * 0.5));

            double mono = (bL + bR) * 0.5;
            double spatialL = mono * panL;
            double spatialR = mono * panR;

            // b. Inter-aural Time Difference (ITD)
            double itdMaxSamples = 0.00066 * currentSampleRate;
            double itdSamples = cosAz * itdMaxSamples;

            s.itdBufL[s.itdWritePos] = spatialL;
            s.itdBufR[s.itdWritePos] = spatialR;

            auto getInterpolated = [](const std::vector<double>& buf, double delay, size_t writePos, size_t size) -> double {
                double readPos = (double)writePos + (double)size - delay;
                int i0 = (int)std::floor(readPos) % (int)size;
                int i1 = (i0 + 1) % (int)size;
                double frac = readPos - std::floor(readPos);
                return buf[i0] * (1.0 - frac) + buf[i1] * frac;
            };

            if (itdSamples >= 0) {
                spatialL = getInterpolated(s.itdBufL, itdSamples, s.itdWritePos, s.itdSize);
            } else {
                spatialR = getInterpolated(s.itdBufR, -itdSamples, s.itdWritePos, s.itdSize);
            }
            s.itdWritePos = (s.itdWritePos + 1) % s.itdSize;

            // c. Spectral Cues
            double backFactor = std::clamp((sinAz + 1.0) * 0.5, 0.0, 1.0);
            if (backFactor > 0.01) {
                double mufflingDb = -6.0 * backFactor;
                double notchDb = -12.0 * backFactor;
                s.hrtfL[0].setHighShelf(currentSampleRate, 4000.0, mufflingDb, 0.7);
                s.hrtfR[0].setHighShelf(currentSampleRate, 4000.0, mufflingDb, 0.7);
                s.hrtfL[1].setPeaking(currentSampleRate, 6500.0, notchDb, 4.0);
                s.hrtfR[1].setPeaking(currentSampleRate, 6500.0, notchDb, 4.0);
            } else {
                s.hrtfL[0].reset(); s.hrtfR[0].reset();
                s.hrtfL[1].reset(); s.hrtfR[1].reset();
            }

            double elFactor = s.curEl / 90.0;
            if (std::abs(elFactor) > 0.01) {
                double elDb = 3.0 * elFactor;
                s.elFilterL.setHighShelf(currentSampleRate, 3000.0, elDb, 0.7);
                s.elFilterR.setHighShelf(currentSampleRate, 3000.0, elDb, 0.7);
            } else {
                s.elFilterL.reset(); s.elFilterR.reset();
            }

            s.elFilterL.processSingle(spatialL, false);
            s.elFilterR.processSingle(spatialR, true);
            s.hrtfL[0].processSingle(spatialL, false);
            s.hrtfR[0].processSingle(spatialR, true);
            s.hrtfL[1].processSingle(spatialL, false);
            s.hrtfR[1].processSingle(spatialR, true);

            // d. Distance Falloff
            // Reduced exponent (0.2) to prevent aggressive volume drop at high distance.
            double distGain = 1.0 / std::pow(std::max(0.5, s.curDist), 0.2);
            // Boost factor increased to 1.6 to better maintain perceived loudness
            spatialL *= distGain * 1.6;
            spatialR *= distGain * 1.6;

            // e. Air Absorption
            double lpCoeff = std::clamp(1.0 - (s.curDist - 1.0) * 0.04, 0.2, 1.0);
            s.lpStateL += (spatialL - s.lpStateL) * lpCoeff;
            s.lpStateR += (spatialR - s.lpStateR) * lpCoeff;
            spatialL = s.lpStateL;
            spatialR = s.lpStateR;

            // f. Depth Delay
            double depthT = std::clamp((s.curDist - 0.3) / 10.0, 0.0, 1.0);
            int delaySamples = (int)(depthT * 0.02 * currentSampleRate);
            s.delayL[s.writePos] = spatialL;
            s.delayR[s.writePos] = spatialR;
            size_t readPos = (s.writePos + s.delaySize - delaySamples) % s.delaySize;
            spatialL = s.delayL[readPos];
            spatialR = s.delayR[readPos];
            s.writePos = (s.writePos + 1) % s.delaySize;

            // g. Final Blend (Equal Power)
            double dryGain = std::cos(curSpatialIntensity * M_PI * 0.5);
            double wetGain = std::sin(curSpatialIntensity * M_PI * 0.5);
            bL = bL * dryGain + spatialL * wetGain;
            bR = bR * dryGain + spatialR * wetGain;
        }
    }

    // Fractional (linearly interpolated) read from a circular delay line.
    // writePos must already point at the slot that was just written.
    static inline double readFractional(const std::vector<double>& buf, double delay,
                                        size_t writePos, size_t size) {
        double readPos = (double)writePos + (double)size - delay;
        double fl = std::floor(readPos);
        size_t i0 = (size_t)fl % size;
        size_t i1 = (i0 + 1) % size;
        double frac = readPos - fl;
        return buf[i0] * (1.0 - frac) + buf[i1] * frac;
    }

    // Wipe everything the Modern wet path remembers (delay lines, filter memory, cue cache).
    static void resetModernWetState(BandSpatialState& s) {
        std::fill(s.delayL.begin(), s.delayL.end(), 0.0);
        std::fill(s.delayR.begin(), s.delayR.end(), 0.0);
        std::fill(s.itdBufL.begin(), s.itdBufL.end(), 0.0);
        std::fill(s.itdBufR.begin(), s.itdBufR.end(), 0.0);
        s.lpStateL = s.lpStateR = 0.0;
        s.shadowL = s.shadowR = 0.0;
        s.bsL.reset(); s.bsR.reset(); s.bnL.reset(); s.bnR.reset();
        s.esL.reset(); s.esR.reset(); s.epL.reset(); s.epR.reset();
        s.bsC.snapTo(SpatialBqCoef()); s.bnC.snapTo(SpatialBqCoef());
        s.esC.snapTo(SpatialBqCoef()); s.epC.snapTo(SpatialBqCoef());
        s.gL.set(1.0); s.gR.set(1.0); s.gD.set(1.0);
        s.itd.set(0.0); s.dly.set(0.0);
        s.shL.set(0.0); s.shR.set(0.0); s.air.set(1.0); s.sideK.set(1.0);
        s.cuesValid = false;
    }

    // Recompute one band's cues for the current position and intensity.
    //
    // Design rule: Spatial Intensity scales the CUES (level difference in dB, delay in samples,
    // filter gains in dB), it does not crossfade a processed copy against the dry signal. At
    // intensity 0 every stage is therefore exactly neutral (gain 1, delay 0, filters flat), which
    // is also why there is no dry/wet comb filtering at partial intensity.
    // Cue magnitudes at intensity 1 are the same as the previous renderer.
    void updateModernCues(int bandIdx, BandSpatialState& s) {
        const HrtfProfile& P = kProfiles[std::clamp(hrtfMode, 0, 3)];
        const double sr = (double)currentSampleRate;
        const double t = std::clamp(curSpatialIntensity, 0.0, 1.0);
        const bool snap = !s.cuesValid;   // first block after a reset: jump, don't glide from neutral

        double azRad = (s.curAz - 90.0) * M_PI / 180.0;
        double cosAz = std::cos(azRad);  // +1 = right, -1 = left
        double sinAz = std::sin(azRad);  // +1 = behind, -1 = in front

        // ILD: power-preserving pan (gL^2 + gR^2 = 2, so a centred source keeps unity gain per
        // ear). The far ear is never silenced (real heads diffract): max ~10 dB for Natural.
        double lat = std::min(0.97, 0.8 * P.ild) * cosAz * t;
        s.gL.push(std::sqrt(std::max(0.0, 1.0 - lat)), snap);
        s.gR.push(std::sqrt(std::max(0.0, 1.0 + lat)), snap);

        // ITD (far ear delayed), capped to the delay-line size.
        s.itd.push(cosAz * std::min(0.00066 * P.itd, 0.00095) * sr * t * kBandItdWeight[bandIdx], snap);

        // Head shadow amount per ear (the ear away from the source).
        s.shL.push(std::min(1.0, std::max(0.0,  cosAz) * P.shadow) * t, snap);
        s.shR.push(std::min(1.0, std::max(0.0, -cosAz) * P.shadow) * t, snap);

        // Front/back spectral cues (continuous: no hard on/off switching) and elevation:
        // high shelf (up/down) plus pinna peak for elevated sources.
        double backFactor = std::clamp((sinAz + 1.0) * 0.5, 0.0, 1.0);
        double elF = std::clamp(s.curEl / 90.0, -1.0, 1.0);
        SpatialBqCoef nbs, nbn, nes, nep;
        nbs.setHighShelf(sr, 4000.0, -6.0  * backFactor * P.back * t, 0.7);
        nbn.setPeaking  (sr, 6500.0, -12.0 * backFactor * P.back * t, 4.0);
        nes.setHighShelf(sr, 3000.0, 4.0 * elF * P.elev * t, 0.7);
        nep.setPeaking  (sr, 7500.0, 3.0 * std::max(0.0, elF) * P.elev * t, 2.0);
        if (snap) { s.bsC.snapTo(nbs); s.bnC.snapTo(nbn); s.esC.snapTo(nes); s.epC.snapTo(nep); }
        else {
            s.bsC.glideTo(nbs, kCoefInterval); s.bnC.glideTo(nbn, kCoefInterval);
            s.esC.glideTo(nes, kCoefInterval); s.epC.glideTo(nep, kCoefInterval);
        }

        // Distance: level relative to the 2 m reference (neutral there), air absorption, and a
        // depth delay measured relative to the nearest band. Only the *relative* arrival time
        // between bands is a cue; a common delay would just be latency.
        s.gD.push(std::pow(2.0 / std::max(0.5, s.curDist), 0.2 * t), snap);
        double airC = std::clamp(1.0 - (s.curDist - 1.0) * 0.04, 0.2, 1.0);
        s.air.push(1.0 - (1.0 - airC) * t, snap);
        double nearest = 1.0;
        for (int b = 0; b < NUM_BANDS; b++)
            nearest = std::min(nearest, std::clamp((bands[b].curDist - 0.3) / 10.0, 0.0, 1.0));
        double depthT = std::clamp((s.curDist - 0.3) / 10.0, 0.0, 1.0) - nearest;
        s.dly.push(depthT * 0.02 * sr * t, snap);

        s.sideK.push(1.0 + (kSideRetain * P.side - 1.0) * t, snap);
        s.cuesValid = true;
    }

    // Spatial renderer for one band (Modern mode, runs only while Spatial is on).
    void processModernWet(int bandIdx, BandSpatialState& s, double& bL, double& bR) {
        const unsigned int k = (coefTick + (unsigned int)bandIdx * 2u) & (unsigned int)(kCoefInterval - 1);
        if (k == 0) updateModernCues(bandIdx, s);
        const double u = (double)(k + 1) / (double)kCoefInterval;   // position inside the block
        const double gL = s.gL.at(u), gR = s.gR.at(u), gD = s.gD.at(u);
        const double itd = s.itd.at(u), dly = s.dly.at(u);

        const double mid  = (bL + bR) * 0.5;
        const double side = (bL - bR) * 0.5;

        // ILD
        double spatialL = mid * gL;
        double spatialR = mid * gR;

        // ITD (fractional delay on the far ear)
        s.itdBufL[s.itdWritePos] = spatialL;
        s.itdBufR[s.itdWritePos] = spatialR;
        if (itd >= 0.0) {
            spatialL = readFractional(s.itdBufL, itd, s.itdWritePos, s.itdSize);
        } else {
            spatialR = readFractional(s.itdBufR, -itd, s.itdWritePos, s.itdSize);
        }
        s.itdWritePos = (s.itdWritePos + 1) % s.itdSize;

        // Head shadow: far ear loses highs (first-order low-pass blended in by lateral amount).
        s.shadowL += shadowCoef * (spatialL - s.shadowL);
        s.shadowR += shadowCoef * (spatialR - s.shadowR);
        spatialL += (s.shadowL - spatialL) * s.shL.at(u);
        spatialR += (s.shadowR - spatialR) * s.shR.at(u);

        // Spectral cues (elevation + front/back)
        spatialL = s.esL.tick(s.esC.cur, spatialL);  spatialR = s.esR.tick(s.esC.cur, spatialR);
        spatialL = s.epL.tick(s.epC.cur, spatialL);  spatialR = s.epR.tick(s.epC.cur, spatialR);
        spatialL = s.bsL.tick(s.bsC.cur, spatialL);  spatialR = s.bsR.tick(s.bsC.cur, spatialR);
        spatialL = s.bnL.tick(s.bnC.cur, spatialL);  spatialR = s.bnR.tick(s.bnC.cur, spatialR);
        s.esC.advance(); s.epC.advance(); s.bsC.advance(); s.bnC.advance();

        // Keep part of the original stereo difference so instruments don't collapse to mono.
        const double sideK = s.sideK.at(u);
        spatialL += side * sideK;
        spatialR -= side * sideK;

        // Distance gain + air absorption (coefficient 1 is a pass-through)
        spatialL *= gD;
        spatialR *= gD;
        const double air = s.air.at(u);
        s.lpStateL += (spatialL - s.lpStateL) * air;
        s.lpStateR += (spatialR - s.lpStateR) * air;
        spatialL = s.lpStateL;
        spatialR = s.lpStateR;

        // Depth delay (fractional, relative to the nearest band)
        s.delayL[s.writePos] = spatialL;
        s.delayR[s.writePos] = spatialR;
        spatialL = readFractional(s.delayL, dly, s.writePos, s.delaySize);
        spatialR = readFractional(s.delayR, dly, s.writePos, s.delaySize);
        s.writePos = (s.writePos + 1) % s.delaySize;

        // Safety: never let a bad value poison the delay lines / filters. (Bit test, not
        // std::isfinite: the build uses -ffast-math, which would optimise isfinite away.)
        if (!spatialIsFinite(spatialL) || !spatialIsFinite(spatialR)) {
            resetModernWetState(s);
            return;   // leave this band's dry signal untouched for this sample
        }

        bL = spatialL;
        bR = spatialR;
    }

public:
};



struct ReverbPreset {
    float roomSize; float damping; float predelayMs; float width;
};

static const std::map<int, ReverbPreset> REVERB_PRESETS = {
    {0, {0.0f, 0.5f,  0.0f, 1.0f}}, {1, {0.3f, 0.6f,  5.0f, 0.8f}}, {2, {0.7f, 0.4f, 20.0f, 1.0f}},
    {3, {0.9f, 0.2f, 40.0f, 1.0f}}, {4, {0.2f, 0.8f,  2.0f, 0.6f}}, {5, {0.5f, 0.7f,  1.0f, 0.9f}},
    {6, {0.4f, 0.5f, 10.0f, 0.8f}},
};

class Freeverb {
    static constexpr int numCombs = 8; static constexpr int numAllPasses = 4;
    static constexpr int stereoSpread = 23;
    static constexpr int combTuning[] = {1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617};
    static constexpr int allPassTuning[] = {556, 441, 341, 225};
    struct Comb {
        std::vector<double> buffer; int size = 0; int index = 0;
        double feedback = 0; double filterStore = 0; double damp = 0;
        void setSize(int s) { size = s; buffer.assign(size, 0.0); index = 0; filterStore = 0.0; }
        inline double process(double input) {
            double output = buffer[index];
            filterStore = (output * (1.0 - damp)) + (filterStore * damp);
            buffer[index] = input + (filterStore * feedback);
            if (++index >= size) index = 0; return output;
        }
        void mute() { std::fill(buffer.begin(), buffer.end(), 0.0); filterStore = 0.0; }
    };
    struct AllPass {
        std::vector<double> buffer; int size = 0; int index = 0; double feedback = 0.5;
        void setSize(int s) { size = s; buffer.assign(size, 0.0); index = 0; }
        inline double process(double input) {
            double bufOut = buffer[index]; double output = -input + bufOut;
            buffer[index] = input + (bufOut * feedback);
            if (++index >= size) index = 0; return output;
        }
        void mute() { std::fill(buffer.begin(), buffer.end(), 0.0); }
    };
    Comb combL[numCombs]; Comb combR[numCombs]; AllPass allPassL[numAllPasses]; AllPass allPassR[numAllPasses];
    std::vector<double> predelayBuffer; int predelayPos = 0; int predelaySize = 0;
    static constexpr double fixedgain = 0.015;
    std::atomic<double> roomSize{0.5}; std::atomic<double> damp{0.5}; std::atomic<double> wet{0.0};
    std::atomic<double> dry{1.0}; std::atomic<double> width{1.0};
    // Extra wet/dry balance on top of setWet(): 1.0/1.0 is neutral (see setMixBalance).
    std::atomic<double> wetTrim{1.0}; std::atomic<double> dryTrim{1.0};
public:
    void init(int sampleRate) {
        float scale = sampleRate / 44100.0f;
        for (int i = 0; i < numCombs; i++) {
            combL[i].setSize((int)(combTuning[i] * scale));
            combR[i].setSize((int)((combTuning[i] + stereoSpread) * scale));
        }
        for (int i = 0; i < numAllPasses; i++) {
            allPassL[i].setSize((int)(allPassTuning[i] * scale));
            allPassR[i].setSize((int)((allPassTuning[i] + stereoSpread) * scale));
            allPassL[i].feedback = allPassR[i].feedback = 0.5;
        }
        predelaySize = (int)(sampleRate * 0.5f); predelayBuffer.assign(predelaySize * 2, 0.0); predelayPos = 0;
    }
    void setRoomSize(float v) { roomSize.store((double)v * 0.28 + 0.7, std::memory_order_relaxed); }
    void setDamping(float v) { damp.store((double)v * 0.4, std::memory_order_relaxed); }
    void setWet(float v) {
        // Equal-power mix: as wet rises, dry falls, total power stays constant.
        // v = 0: dry=1, wet=0. v = 1: dry=0.707, wet=1.06 (Freeverb's fixedgain=0.015
        // already attenuates the reverb signal internally; the 1.06 factor is compensation).
        double w = std::sqrt((double)v) * 1.06;
        double d = std::sqrt(1.0 - (double)v * 0.3);  // dry dips only -1.3dB at full wet
        wet.store(w, std::memory_order_relaxed);
        dry.store(d, std::memory_order_relaxed);
    }
    void setWidth(float v) { width.store((double)v, std::memory_order_relaxed); }
    // UI "DRY/WET" balance, 0..1, neutral at 0.62 (the long-standing default): below it the
    // reverb tail is faded out, above it the direct signal is faded out. Applied on top of setWet().
    void setMixBalance(float mix) {
        constexpr double kNeutral = 0.62;
        double m = std::clamp((double)mix, 0.0, 1.0);
        wetTrim.store(m >= kNeutral ? 1.0 : m / kNeutral, std::memory_order_relaxed);
        dryTrim.store(m <= kNeutral ? 1.0 : (1.0 - m) / (1.0 - kNeutral), std::memory_order_relaxed);
    }
    template<typename T>
    inline void process(T& l, T& r, int predelaySamples) {
        double rs = roomSize.load(std::memory_order_relaxed); double d = damp.load(std::memory_order_relaxed);
        double w = wet.load(std::memory_order_relaxed) * wetTrim.load(std::memory_order_relaxed);
        double dr = dry.load(std::memory_order_relaxed) * dryTrim.load(std::memory_order_relaxed);
        double wid = width.load(std::memory_order_relaxed);
        int pSamples = std::min(predelaySamples, predelaySize - 1);
        int readPos = (predelayPos + predelaySize - pSamples) % predelaySize;
        double delayedL = predelayBuffer[readPos * 2]; double delayedR = predelayBuffer[readPos * 2 + 1];
        predelayBuffer[predelayPos * 2] = (double)l; predelayBuffer[predelayPos * 2 + 1] = (double)r;
        if (++predelayPos >= predelaySize) predelayPos = 0;
        double monoIn = (delayedL + delayedR) * fixedgain; double outL = 0, outR = 0;
        for (int i = 0; i < numCombs; i++) {
            combL[i].feedback = combR[i].feedback = rs; combL[i].damp = combR[i].damp = d;
            outL += combL[i].process(monoIn); outR += combR[i].process(monoIn);
        }
        for (int i = 0; i < numAllPasses; i++) {
            outL = allPassL[i].process(outL); outR = allPassR[i].process(outR);
        }
        double wet1 = w * (wid * 0.5 + 0.5); double wet2 = w * (1.0 - wid) * 0.5;
        double finalL = outL * wet1 + outR * wet2 + (double)l * dr;
        double finalR = outR * wet1 + outL * wet2 + (double)r * dr;
        l = (T)finalL; r = (T)finalR;
    }
    void mute() {
        for(int i=0; i<numCombs; i++) { combL[i].mute(); combR[i].mute(); }
        for(int i=0; i<numAllPasses; i++) { allPassL[i].mute(); allPassR[i].mute(); }
        std::fill(predelayBuffer.begin(), predelayBuffer.end(), 0.0);
    }
};

class TempoProcessor {
    int sampleRate = 48000;
    int channels = 2;
    float speed = 1.0f;
    std::vector<float> overlapBuffer;
    int overlapSamples = 0;
    static constexpr int CHUNK_MS = 30; // 30ms chunks for OLA
public:
    void init(int sr, int ch) {
        sampleRate = sr; channels = ch;
        int chunkSize = sr * CHUNK_MS / 1000;
        overlapSamples = chunkSize / 4;
        overlapBuffer.assign(overlapSamples * ch, 0.0f);
    }
    void setSpeed(float s) { speed = s; }

    int process(float* input, int inFrames, float* output, int maxOutFrames) {
        if (std::abs(speed - 1.0f) < 0.01f) {
            int frames = std::min(inFrames, maxOutFrames);
            std::copy(input, input + frames * channels, output);
            return frames;
        }

        int chunkSize = sampleRate * CHUNK_MS / 1000;
        int hopOut = chunkSize - overlapSamples;
        int hopIn  = (int)(hopOut * speed);
        int outFrames = 0, inPos = 0;
        bool firstChunk = true;

        while (inPos + chunkSize <= inFrames && outFrames + chunkSize <= maxOutFrames) {
            for (int i = 0; i < chunkSize; i++) {
                for (int c = 0; c < channels; c++) {
                    float sample = input[(inPos + i) * channels + c];
                    if (i < overlapSamples && !firstChunk) {
                        // Hann window: 0.5*(1 - cos(pi*t)), symmetric fade-in/fade-out
                        float t = (float)i / overlapSamples;
                        float fadeIn  = 0.5f * (1.0f - std::cos((float)M_PI * t));
                        float fadeOut = 0.5f * (1.0f - std::cos((float)M_PI * (1.0f - t)));
                        float prevTail = overlapBuffer[i * channels + c];
                        output[(outFrames + i) * channels + c] = sample * fadeIn + prevTail * fadeOut;
                    } else {
                        output[(outFrames + i) * channels + c] = sample;
                    }
                }
            }
            for (int i = 0; i < overlapSamples; i++)
                for (int c = 0; c < channels; c++)
                    overlapBuffer[i * channels + c] = input[(inPos + chunkSize - overlapSamples + i) * channels + c];

            outFrames += hopOut;
            inPos += hopIn;
            firstChunk = false;
        }
        return outFrames;
    }
};

// ===================== MMAP AUDIO OUTPUT =====================
class MmapStream {
    AAudioStream* stream = nullptr;
    int32_t channels = 2;
    int32_t sampleRate = 48000;
public:
    MmapStream(int sr, int ch, int bufferFrames, aaudio_format_t format = AAUDIO_FORMAT_PCM_FLOAT) {
        AAudioStreamBuilder* builder;
        AAudio_createStreamBuilder(&builder);
        AAudioStreamBuilder_setSampleRate(builder, sr);
        AAudioStreamBuilder_setChannelCount(builder, ch);
        AAudioStreamBuilder_setFormat(builder, format);
        AAudioStreamBuilder_setSharingMode(builder, AAUDIO_SHARING_MODE_EXCLUSIVE);
        AAudioStreamBuilder_setPerformanceMode(builder, AAUDIO_PERFORMANCE_MODE_LOW_LATENCY);

#if __ANDROID_API__ >= 28
        AAudioStreamBuilder_setUsage(builder, AAUDIO_USAGE_MEDIA);
        AAudioStreamBuilder_setContentType(builder, AAUDIO_CONTENT_TYPE_MUSIC);
#endif

        if (bufferFrames > 0) {
            AAudioStreamBuilder_setBufferCapacityInFrames(builder, bufferFrames * 4);
        }

        aaudio_result_t result = AAudioStreamBuilder_openStream(builder, &stream);
        if (result != AAUDIO_OK) {
            LOGI("AAudio stream open failed: %s", AAudio_convertResultToText(result));
            stream = nullptr;
        } else {
            sampleRate = AAudioStream_getSampleRate(stream);
            channels = AAudioStream_getChannelCount(stream);
            if (bufferFrames > 0) {
                AAudioStream_setBufferSizeInFrames(stream, bufferFrames);
            }
        }
        AAudioStreamBuilder_delete(builder);
    }
    ~MmapStream() { if (stream) AAudioStream_close(stream); }
    void start() { if (stream) AAudioStream_requestStart(stream); }
    void pause() { if (stream) AAudioStream_requestPause(stream); }
    void stop() { if (stream) AAudioStream_requestStop(stream); }
    void flush() { if (stream) AAudioStream_requestFlush(stream); }
    int write(void* data, int offset, int frames) {
        if (!stream) return 0;
        int elementSize = (AAudioStream_getFormat(stream) == AAUDIO_FORMAT_PCM_FLOAT) ? sizeof(float) : sizeof(int32_t);
        aaudio_result_t result = AAudioStream_write(stream, (uint8_t*)data + (offset * channels * elementSize), frames, 10000000LL); // 10ms timeout
        if (result < 0) return 0;
        return (int)result;
    }
    int64_t getPosition() {
        if (!stream) return 0;
        int64_t frames = 0, nanos = 0;
        AAudioStream_getTimestamp(stream, CLOCK_MONOTONIC, &frames, &nanos);
        return frames;
    }
    int getBufferSize() { return stream ? AAudioStream_getBufferSizeInFrames(stream) : 0; }
    int getSampleRate() { return sampleRate; }
    int getLatency() {
        if (!stream || sampleRate <= 0) return 0;
        // Queued latency = frames handed to the stream minus frames already presented.
        int64_t written = AAudioStream_getFramesWritten(stream);
        int64_t played = getPosition();
        int64_t queued = written - played;
        if (queued < 0) queued = 0;
        return (int)((queued * 1000LL) / sampleRate);
    }
    int getXRunCount() {
        if (!stream) return 0;
        int32_t x = AAudioStream_getXRunCount(stream);
        return x < 0 ? 0 : x;
    }
    void setBufferConfig(int bufferFrames, int bufferCount, int postFadeFrames) {
        if (stream) {
            AAudioStream_setBufferSizeInFrames(stream, bufferFrames);
        }
    }
};

// ===================== DSP ENGINE =====================
class DSP {
public:
    DSP() :
#ifdef HAVE_SOXR
            soxr_handle(nullptr),
#endif
            inRate(44100), outRate(44100), channels(2),
            useSox(true), dcBlockerEnabled(true), monoEnabled(false), dvcEnabled(true), rmsDvcEnabled(true), rmsLevelerEnabled(true), limiterEnabled(false), replayGainDb(0.0f), preampDb(0.0f),
            dvcLevel(1.0f), dvcMode(0),
            bassDb(0.0f), trebleDb(0.0f), airDb(0.0f),
            crossfeedEnabled(false), crossfeedLevel(0.4f),
            reverbAmount(0.0f),
            reverbType(0), reverbPredelayMs(0.0f), reverbWidth(1.0f),
            reverbDamping(0.5f), reverbRoomSize(0.5f),
            audio3DStageEnabled(false),
            bitDepth(16), cutoffRatio(0.97f),
            soxrQuality(3), float64Enabled(false),
            headroomManagementEnabled(true),
            noHeadroomGainEnabled(false),
            hardwareVolumeEnabled(false) {
        bandDbs.fill(0.0f);
        bandQs.fill(1.0f);
        bandFreqs.fill(1000.0f);
        std::vector<float> defaults = {31.25f, 62.5f, 125.0f, 250.0f, 500.0f, 1000.0f, 2000.0f, 4000.0f, 8000.0f, 16000.0f};
        for(size_t i=0; i<defaults.size(); i++) bandFreqs[i] = defaults[i];
        updateFilters();
    }

    ~DSP() {
#ifdef HAVE_SOXR
        if (soxr_handle) soxr_delete(soxr_handle);
#endif
    }

    void init(int inR, int outR, int ch) {
        if (inRate == inR && outRate == outR && channels == ch &&
#ifdef HAVE_SOXR
            soxr_handle != nullptr
#else
            true
#endif
        ) return;
        inRate = inR; outRate = outR; channels = ch;
        // Pre-compute DVC ramp coefficient once — avoids exp() on audio thread
        // 8ms time constant — perceptually smooth, matches Poweramp's volume feel
        dvcRampCoeff = 1.0 - std::exp(-1.0 / (0.008 * inRate));

        // Leveler coefficients (Hybrid Algorithm)
        // 50ms RMS window
        rmsEnvCoeff = 1.0 - std::exp(-1.0 / (0.050 * inRate));
        // 500ms attack, 1500ms release
        levelerAttackCoeff = 1.0 - std::exp(-1.0 / (0.500 * inRate));
        levelerReleaseCoeff = 1.0 - std::exp(-1.0 / (1.500 * inRate));

        // Width / balance glide: ~15 ms time constant, per sample (see processChain)
        spatialSmoothCoeff = 1.0 - std::exp(-1.0 / (0.015 * inRate));
        // New rate / channel layout = new stream: drop the tone filters' old state
        for (int p = 0; p < kTonePairs; p++) for (int t = 0; t < 3; t++) toneFilters[p][t].reset();

        dcBlocker.init(inRate, channels); reverb.init(inRate); crossfeed.init(inRate);
        audio3DStage.init(inRate);
        limiter.init(inRate, channels);
        dither.init(channels);
        limiter.setParams((double)limiterThresholdDb, (double)limiterAttackMs, (double)limiterReleaseMs);
        eq.init((float)inRate);
        tempo.init(inRate, channels);
        resetCubic();
        updateFilters(); updateSoxr();
    }

    float playbackSpeed = 1.0f;
    bool preservePitch = true;
    TempoProcessor tempo;

    // ---- SW Cubic resampler (4-point Catmull-Rom), continuous across chunks -------------------------
    // cubicPos is the read position in "combined" coordinates: the 3 history frames come first, then the
    // new chunk, so the first real sample of a stream sits at index 3.
    void resetCubic() {
        cubicHist.assign((size_t)3 * (size_t)std::max(1, channels), 0.0f);
        cubicLp.assign((size_t)std::max(1, channels), 0.0f);
        cubicPos = 3.0;
        cubicPrimed = false;
    }

    int cubicResample(const float* in, int inFrames, float* out, int outCapFrames, float ratio) {
        const int ch = std::max(1, channels);
        if (inFrames <= 0 || outCapFrames <= 0 || ratio <= 0.0f) return 0;
        if (cubicHist.size() != (size_t)3 * (size_t)ch) resetCubic();

        const int total = 3 + inFrames;
        cubicWork.resize((size_t)total * (size_t)ch);
        std::copy(cubicHist.begin(), cubicHist.end(), cubicWork.begin());

        // Downsampling: one-pole anti-alias pre-filter, state kept per channel across chunks.
        const bool needFilter = ratio < 0.999f;
        const float alpha = ratio / (ratio + 1.0f);
        for (int f = 0; f < inFrames; f++) {
            for (int c = 0; c < ch; c++) {
                float v = in[f * ch + c];
                if (needFilter) {
                    cubicLp[c] += alpha * (v - cubicLp[c]);
                    v = cubicLp[c];
                }
                cubicWork[(size_t)(3 + f) * ch + c] = v;
            }
        }
        if (!cubicPrimed) {
            // Start of stream: fill the history with the first sample instead of silence (no click).
            for (int h = 0; h < 3; h++)
                for (int c = 0; c < ch; c++)
                    cubicWork[(size_t)h * ch + c] = cubicWork[(size_t)3 * ch + c];
            cubicPrimed = true;
        }

        const double step = 1.0 / (double)ratio;
        int n = 0;
        while (n < outCapFrames) {
            int ix = (int)cubicPos;
            if (ix + 2 >= total) break;           // not enough look-ahead yet: wait for the next chunk
            float frac = (float)(cubicPos - (double)ix);
            for (int c = 0; c < ch; c++) {
                float y0 = cubicWork[(size_t)(ix - 1) * ch + c];
                float y1 = cubicWork[(size_t)(ix    ) * ch + c];
                float y2 = cubicWork[(size_t)(ix + 1) * ch + c];
                float y3 = cubicWork[(size_t)(ix + 2) * ch + c];
                float a  = (-0.5f * y0) + (1.5f * y1) - (1.5f * y2) + (0.5f * y3);
                float b  = y0 - (2.5f * y1) + (2.0f * y2) - (0.5f * y3);
                float c2 = (-0.5f * y0) + (0.5f * y2);
                out[(size_t)n * ch + c] = a * frac * frac * frac + b * frac * frac + c2 * frac + y1;
            }
            n++;
            cubicPos += step;
        }

        // Keep the last 3 frames and move the read position into the next chunk's coordinates.
        std::copy(cubicWork.begin() + (size_t)(total - 3) * ch, cubicWork.begin() + (size_t)total * ch, cubicHist.begin());
        cubicPos -= (double)inFrames;
        if (cubicPos < 0.0) cubicPos = 0.0;
        return n;
    }

    void updateSoxr() {
#ifdef HAVE_SOXR
        if (soxr_handle) { soxr_delete(soxr_handle); soxr_handle = nullptr; }
        double effectiveInRate = inRate;
        if (!preservePitch) effectiveInRate *= playbackSpeed;
        if (effectiveInRate == (double)outRate) return;

        soxr_error_t err; soxr_io_spec_t io_spec = soxr_io_spec(SOXR_FLOAT32_I, SOXR_FLOAT32_I);
        unsigned long recipe;
        switch (soxrQuality) {
            case 0: recipe = SOXR_QQ; break; case 1: recipe = SOXR_LQ; break; case 2: recipe = SOXR_MQ; break;
            case 3: recipe = SOXR_HQ; break; case 4: recipe = SOXR_VHQ; break; default: recipe = SOXR_HQ; break;
        }
        // The phase choice is part of the recipe, not of the flags argument.
        soxr_quality_spec_t q_spec = soxr_quality_spec(recipe | (unsigned long)soxrPhase, 0);
        // Passband edge follows the Cutoff Ratio setting (it used to be fixed at 0.997, which made the
        // filter extremely steep: ~0.67 s of delay and ~25 ms of pre-ringing). 0.95..0.97 stays flat to
        // 21 kHz at 44.1/48 kHz with ~40 ms delay. Clamped so a bad value can never build a broken filter.
        const double passbandEnd = std::min(0.995, std::max(0.80, (double)cutoffRatio));
        q_spec.passband_end = passbandEnd; q_spec.stopband_begin = 1.0;
        soxr_runtime_spec_t r_spec = soxr_runtime_spec(1);
        soxr_handle = soxr_create(effectiveInRate, (double)outRate, (unsigned)channels, &err, &io_spec, &q_spec, &r_spec);
#endif
    }

    void processInPlace(float* input, int inFrames) {
        if (float64Enabled) {
            int samples = inFrames * channels;
            doubleBuffer.resize(samples);
            for (int i = 0; i < samples; i++) doubleBuffer[i] = (double)input[i];
            processChain(doubleBuffer.data(), inFrames);
            for (int i = 0; i < samples; i++) input[i] = (float)doubleBuffer[i];
        } else {
            processChain(input, inFrames);
        }
    }

    template<typename T>
    void processChain(T* input, int inFrames) {
        int samples = inFrames * channels;

        // Update real-time levels (decaying peak)
        float currentPeakL = 0.0f, currentPeakR = 0.0f;
        for (int f = 0; f < inFrames; f++) {
            currentPeakL = std::max(currentPeakL, std::abs((float)input[f * channels]));
            if (channels >= 2) currentPeakR = std::max(currentPeakR, std::abs((float)input[f * channels + 1]));
        }
        float lastL = levelL.load(std::memory_order_relaxed);
        float lastR = levelR.load(std::memory_order_relaxed);
        // Fast attack, slower release (per-buffer)
        levelL.store(std::max(currentPeakL, lastL * 0.92f), std::memory_order_relaxed);
        levelR.store(std::max(currentPeakR, lastR * 0.92f), std::memory_order_relaxed);

        // Smooth tone targets towards current values to avoid coefficient jumps
        bool needUpdateFilters = false;
        {
            float tmb = toneTargetBass.load(std::memory_order_relaxed);
            float tt = toneTargetTreble.load(std::memory_order_relaxed);
            float ta = toneTargetAir.load(std::memory_order_relaxed);

            float diff;
            diff = tmb - toneCurrentBass;
            if (std::abs(diff) > 0.0005f) { toneCurrentBass += diff * toneSmoothingFactor; needUpdateFilters = true; }
            else if (toneCurrentBass != tmb) { toneCurrentBass = tmb; needUpdateFilters = true; }

            diff = tt - toneCurrentTreble;
            if (std::abs(diff) > 0.0005f) { toneCurrentTreble += diff * toneSmoothingFactor; needUpdateFilters = true; }
            else if (toneCurrentTreble != tt) { toneCurrentTreble = tt; needUpdateFilters = true; }

            diff = ta - toneCurrentAir;
            if (std::abs(diff) > 0.0005f) { toneCurrentAir += diff * toneSmoothingFactor; needUpdateFilters = true; }
            else if (toneCurrentAir != ta) { toneCurrentAir = ta; needUpdateFilters = true; }

            if (needUpdateFilters) {
                bassDb = toneCurrentBass; trebleDb = toneCurrentTreble; airDb = toneCurrentAir;
                updateFilters();
            }
        }

        if (dcBlockerEnabled && channels >= 1) dcBlocker.process(input, inFrames, channels);
        if (replayGainDb != 0.0f) {
            T gain = (T)std::pow(10.0, (double)replayGainDb / 20.0);
            for (int i = 0; i < samples; i++) input[i] *= gain;
        }
        if (preampDb != 0.0f) {
            T gain = (T)std::pow(10.0, (double)preampDb / 20.0);
            for (int i = 0; i < samples; i++) input[i] *= gain;
        }

    // 2.7: Headroom Management (Applied BEFORE EQ)
    if (headroomManagementEnabled && !noHeadroomGainEnabled) {
        T g = (T)eq.getAutoHeadroomGain();
        T aiG = (T)aiEq.getAutoHeadroomGain();
        T simG = (T)simEq.getAutoHeadroomGain();
        if (aiG < g) g = aiG;
        if (simG < g) g = simG;

        if (g < (T)0.999) {
            for (int i = 0; i < samples; i++) input[i] *= g;
        }
    }

    // AI EQ
    aiEq.process(input, inFrames, channels);

    // Simulation EQ (Phase 3.5)
    simEq.process(input, inFrames, channels);

    // EQ
    eq.process(input, inFrames, channels);

        // Tone (bass / treble / air) on EVERY channel, so a 5.1 / 7.1 video track is toned as a whole, not just its front
        // pair. Channels are filtered in pairs, each pair with its own filter state; an odd last channel (mono, or the
        // 6th of a 5-channel stream, ...) runs on its own. Stereo and mono use pair 0 only, exactly as before.
        // Channels past kTonePairs * 2 (8) are left as they are.
        {
            const int tonePairs = std::min((channels + 1) / 2, kTonePairs);
            for (int f = 0; f < inFrames; f++) {
                T* frame = input + f * channels;
                for (int p = 0; p < tonePairs; p++) {
                    BiquadState* tf = toneFilters[p];
                    const int c = p * 2;
                    if (c + 1 < channels) {
                        for (int t = 0; t < 3; t++) tf[t].process(frame[c], frame[c + 1]);
                    } else {
                        T dummy = 0;
                        for (int t = 0; t < 3; t++) tf[t].process(frame[c], dummy);
                    }
                }
            }
        }

        // Cinema Mode: dedicated dialogue-presence filter (~1-4kHz peaking boost).
        // Fully separate biquad from eq/aiEq/simEq/toneFilters so it never interacts
        // with the user's own EQ, AI EQ, headphone sim, or tone settings.
        if (cinemaModeEnabled) {
            if (channels >= 2) {
                for (int f = 0; f < inFrames; f++) {
                    T& l = input[f * channels]; T& r = input[f * channels + 1];
                    cinemaDialogueFilter.process(l, r);
                }
            } else {
                for (int i = 0; i < samples; i++) {
                    T& s = input[i]; T dummy = 0;
                    cinemaDialogueFilter.process(s, dummy);
                }
            }
        }

        // --- Mono Downmix ---
        if (monoEnabled && channels >= 2) {
            for (int f = 0; f < inFrames; f++) {
                T mono = (input[f * channels] + input[f * channels + 1]) * (T)0.5;
                input[f * channels] = input[f * channels + 1] = mono;
            }
        }
        if (channels >= 2) {
            // Width / balance: the control thread only sets targets; the values used here glide to them per sample, so
            // dragging the knob never steps the gain (no clicks). The first value after start-up is taken at once.
            if (spatialSnap.exchange(false, std::memory_order_acq_rel)) {
                widthCur = (double)widthTarget.load(std::memory_order_relaxed);
                balanceCur = (double)balanceTarget.load(std::memory_order_relaxed);
            }
            const double wT = (double)widthTarget.load(std::memory_order_relaxed);
            const double bT = (double)balanceTarget.load(std::memory_order_relaxed);
            // Untouched stereo (width 1, balance 0, nothing gliding): the mid/side round trip is an identity, skip it.
            if (!(widthCur == wT && balanceCur == bT && wT == 1.0 && bT == 0.0)) {
                const double c = spatialSmoothCoeff;
                for (int f = 0; f < inFrames; f++) {
                    if (widthCur != wT) { widthCur += (wT - widthCur) * c; if (std::fabs(wT - widthCur) < 1e-5) widthCur = wT; }
                    if (balanceCur != bT) { balanceCur += (bT - balanceCur) * c; if (std::fabs(bT - balanceCur) < 1e-5) balanceCur = bT; }
                    int lIdx = f * channels, rIdx = f * channels + 1;
                    T mid = (input[lIdx] + input[rIdx]) * (T)0.5; T side = (input[lIdx] - input[rIdx]) * (T)0.5;
                    side *= (T)widthCur; T left = mid + side; T right = mid - side;
                    if (balanceCur > 0.0) left *= (T)(1.0 - balanceCur); else if (balanceCur < 0.0) right *= (T)(1.0 + balanceCur);
                    input[lIdx] = left; input[rIdx] = right;
                }
            }
        }
        if (crossfeedEnabled && channels >= 2) {
            for (int f = 0; f < inFrames; f++) crossfeed.process(input[f * channels], input[f * channels + 1], crossfeedLevel);
        }
        if (audio3DStageEnabled && channels >= 2 && audio3DStage.isEnabled()) {
            for (int f = 0; f < inFrames; f++) {
                int lIdx = f * channels, rIdx = f * channels + 1;
                double l = (double)input[lIdx], r = (double)input[rIdx];
                audio3DStage.process(l, r);
                input[lIdx] = (T)l; input[rIdx] = (T)r;
            }
        }
        if (reverbAmount > 0.001f) {
            int predelaySamples = (int)(reverbPredelayMs * inRate / 1000.0f);
            for (int i = 0; i < samples; i += channels) {
                if (channels >= 2) reverb.process(input[i], input[i+1], predelaySamples);
                else { T dummy = input[i]; reverb.process(input[i], dummy, predelaySamples); }
            }
        }
        if (dvcEnabled) {
            // Target RMS: 0.12 (-18.4 dBFS)
            const double targetRms = 0.12;
            const double maxBoost = 2.0;       // +6dB
            const double maxAttenuation = 0.5; // -6dB

            for (int i = 0; i < samples; i += channels) {
                double levelerGainToApply = 1.0;

                if (rmsDvcEnabled) {
                    // Compute current frame RMS
                    double sumSq = 0;
                    for (int c = 0; c < channels; c++) sumSq += (double)input[i + c] * (double)input[i + c];
                    double frameRms = std::sqrt(sumSq / channels);

                    // Update RMS envelope (50ms window)
                    levelerRmsEnvelope += (frameRms - levelerRmsEnvelope) * rmsEnvCoeff;

                    // Compute required gain
                    double targetGain = 1.0;
                    if (levelerRmsEnvelope > 1e-6) {
                        targetGain = targetRms / levelerRmsEnvelope;
                    }
                    targetGain = std::clamp(targetGain, maxAttenuation, maxBoost);

                    // Smooth gain change (500ms attack, 1500ms release)
                    double levelerCoeff = (targetGain < levelerGain) ? levelerAttackCoeff : levelerReleaseCoeff;
                    levelerGain += (targetGain - levelerGain) * levelerCoeff;

                    if (rmsLevelerEnabled) {
                        levelerGainToApply = levelerGain;
                    }
                }

                // Apply Leveler gain AND User Volume (DVC Level)
                // Use perceptual ramp for user volume
                dvcCurrentLevel += (dvcLevel - dvcCurrentLevel) * dvcRampCoeff;
                T totalGain = (T)(levelerGainToApply * dvcCurrentLevel);

                for (int c = 0; c < channels; c++) input[i + c] *= totalGain;
            }
            // Snap user volume if close enough
            if (std::abs(dvcCurrentLevel - dvcLevel) < 1e-7) dvcCurrentLevel = dvcLevel;
        }
        if (softLimiterEnabled) {
            float softClipThreshold = std::pow(10.0f, limiterThresholdDb / 20.0f);
            for (int i = 0; i < samples; i++) {
                input[i] = std::tanh(input[i] / softClipThreshold) * softClipThreshold;
            }
        }
        if (limiterEnabled) limiter.process(input, inFrames, channels);
        dither.process(input, inFrames, channels);
    }

    void process(float* input, int inFrames, float* output, int& outFrames, int outputCapacityFrames) {
        processInPlace(input, inFrames);

        float* effectiveInput = input;
        int effectiveInFrames = inFrames;

        if (preservePitch && std::abs(playbackSpeed - 1.0f) > 0.01f) {
            // Tempo processing changes frame count
            int maxOut = (int)(inFrames / playbackSpeed * 1.5f) + 1024;
            tempoBuffer.resize(maxOut * channels);
            effectiveInFrames = tempo.process(input, inFrames, tempoBuffer.data(), maxOut);
            effectiveInput = tempoBuffer.data();
        }

        if (inRate != outRate || (!preservePitch && std::abs(playbackSpeed - 1.0f) > 0.01f)) {
            double effectiveInRate = inRate;
            if (!preservePitch) effectiveInRate *= playbackSpeed;

            int expectedOutFrames = (int)((float)effectiveInFrames * outRate / effectiveInRate);
            resampleBuffer.resize(expectedOutFrames * channels + 256);
#ifdef HAVE_SOXR
            if (useSox && soxr_handle) {
                size_t idone, odone;
                soxr_process(soxr_handle, effectiveInput, (size_t)effectiveInFrames, &idone, resampleBuffer.data(), (size_t)expectedOutFrames, &odone);
                outFrames = (int)odone;
            } else {
#else
            {
#endif
                // SW Cubic fallback. Stateful: it carries its fractional read position and the last 3 input
                // frames from one chunk to the next, so there are no restarts/edge clamps at chunk borders.
                float ratio = (float)outRate / (float)effectiveInRate;
                int capFrames = (int)(resampleBuffer.size() / (size_t)std::max(1, channels));
                outFrames = cubicResample(effectiveInput, effectiveInFrames, resampleBuffer.data(), capFrames, ratio);
            }

            if (outFrames > outputCapacityFrames) {
                LOGE("DSP::process: Output frames (%d) exceed capacity (%d). Clamping to prevent overflow.", outFrames, outputCapacityFrames);
                outFrames = outputCapacityFrames;
            }
            std::copy(resampleBuffer.begin(), resampleBuffer.begin() + (outFrames * channels), output);
        } else {
            int framesToCopy = std::min(effectiveInFrames, outputCapacityFrames);
            if (effectiveInFrames > outputCapacityFrames) {
                LOGE("DSP::process: Effective input frames (%d) exceed capacity (%d). Clamping to prevent overflow.", effectiveInFrames, outputCapacityFrames);
            }
            std::copy(effectiveInput, effectiveInput + (framesToCopy * channels), output);
            outFrames = framesToCopy;
        }
    }

    void setReplayGain(float db) { replayGainDb = db; }
    void setPreamp(float db) { preampDb = db; }
    void setVolume(float v) {
        if (hardwareVolumeEnabled) {
            dvcLevel = 1.0f;
        } else {
            dvcLevel = std::clamp(v, 0.0f, 1.0f);
        }
    }
    void setDcBlocker(bool enabled) { dcBlockerEnabled = enabled; }
    void setMono(bool enabled) { monoEnabled = enabled; }
    void setDvc(bool enabled) { dvcEnabled = enabled; }
    void setRmsDvc(bool enabled) { rmsDvcEnabled = enabled; }
    void setRmsLeveler(bool enabled) { rmsLevelerEnabled = enabled; }
    void setDvcLevel(float level) {
        if (hardwareVolumeEnabled) {
            dvcLevel = 1.0;
        } else {
            dvcLevel = std::clamp((double)level, 0.0, 1.0);
        }
        // Snap if within 0.1% linear — avoids ramping from power-on state
        if (std::abs(dvcCurrentLevel - dvcLevel) < 0.001) {
            dvcCurrentLevel = dvcLevel;
        }
    }
    void setHardwareVolume(bool enabled) {
        hardwareVolumeEnabled = enabled;
        if (enabled) {
            dvcLevel = 1.0;
            dvcCurrentLevel = 1.0;
        }
    }
    void setDvcMode(int mode) { dvcMode = mode; }
    void setCrossfeed(bool enabled, float level) { crossfeedEnabled = enabled; crossfeedLevel = std::clamp(level, 0.0f, 1.0f); }
    void setReverb(float amount) { reverbAmount = amount; reverb.setWet(amount); }
    void setReverbType(int type) {
        reverbType = type; auto it = REVERB_PRESETS.find(type);
        if (it != REVERB_PRESETS.end()) {
            setReverbParams(it->second.roomSize, it->second.damping);
            setReverbPredelay(it->second.predelayMs); setReverbWidth(it->second.width);
        }
    }
    void setReverbPredelay(float ms) { reverbPredelayMs = ms; }
    void setReverbWidth(float w) { reverbWidth = w; reverb.setWidth(w); }
    void setReverbMixBalance(float mix) { reverb.setMixBalance(mix); }
    void setReverbParams(float roomSize, float damping) {
        reverbRoomSize = roomSize; reverbDamping = damping; reverb.setRoomSize(roomSize); reverb.setDamping(damping);
    }
    void setAudio3DStageEnabled(bool enabled) {
        audio3DStageEnabled = enabled;
        audio3DStage.setEnabled(enabled);
    }
    void setAudio3DStageParams(float width, float depth, float height, float distance,
                                float centerFocus, float roomReflections) {
        audio3DStage.setWidth((double)width);
        audio3DStage.setCenterLock((double)centerFocus);
    }
    void setSoundStageWidth(float width) { audio3DStage.setWidth((double)width); }
    void setSoundStageCenterLock(float amount) { audio3DStage.setCenterLock((double)amount); }
    void setSpatialIntensity(float intensity) { audio3DStage.setSpatialIntensity((double)intensity); }
    void setSpatialUiMode(int mode) { audio3DStage.setSpatialUiMode(mode); }
    void setHrtfMode(int mode) { audio3DStage.setHrtfMode(mode); }

    void setAudio3DSpeakerPosition(int index, float az, float el, float dist) {
        audio3DStage.setBandPosition(index, (double)az, (double)el, (double)dist);
    }

    void setLimiter(bool enabled) {
        limiterEnabled = enabled;
        if (enabled) softLimiterEnabled = false;
    }
    void setSoftLimiter(bool enabled) {
        softLimiterEnabled = enabled;
        if (enabled) limiterEnabled = false;
    }
    void setLimiterParams(float thresholdDb, float attackMs, float releaseMs) {
        limiterThresholdDb = thresholdDb;
        limiterAttackMs = attackMs;
        limiterReleaseMs = releaseMs;
        limiter.setParams((double)thresholdDb, (double)attackMs, (double)releaseMs);
    }
    void setLimiterHardMode(bool enabled) {
        limiterHardModeEnabled = enabled;
        limiter.setHardMode(enabled);
    }
    void muteReverb() { reverb.mute(); reverbAmount = 0.0f; }
    void setBitDepth(int bd) { bitDepth = bd; }
    void setDither(bool enabled, int bd) { dither.setEnabled(enabled, bd); }
    void setDitherType(int mode) { dither.setType(mode); }
    void setCinemaMode(bool enabled, float intensity) {
        intensity = std::clamp(intensity, 0.0f, 1.0f);
        bool changed = (cinemaModeEnabled != enabled) || (fabsf(cinemaIntensity - intensity) > 0.005f);
        cinemaModeEnabled = enabled;
        cinemaIntensity = intensity;
        if (!changed) return;
        if (enabled) {
            // ~2.5kHz peaking presence boost covering the 1-4kHz dialogue range, scaled by intensity.
            cinemaDialogueFilter.setPeaking((double)inRate, 2500.0, 3.0f * intensity, 1.1f);
        } else {
            cinemaDialogueFilter.reset();
        }
    }
    void setTone(float bass, float treble, float air) {
        // Set targets atomically; actual application is smoothed in audio thread
        toneTargetBass.store(bass, std::memory_order_relaxed);
        toneTargetTreble.store(treble, std::memory_order_relaxed);
        toneTargetAir.store(air, std::memory_order_relaxed);
        // Do not call updateFilters() here to avoid coefficient jumps on the control thread
    }
    void setBand(int index, float freq, float gainDb, float Q, int type) {
        eq.setBand(index, freq, gainDb, Q, type);
    }
    void setSpatial(float b, float w) {
        // Targets only; the audio thread glides to them (see processChain), so this never causes a step in the sound.
        balanceTarget.store(std::clamp(b, -1.0f, 1.0f), std::memory_order_relaxed);
        widthTarget.store(std::clamp(w, 0.0f, 2.0f), std::memory_order_relaxed);
        if (!spatialPrimed) { spatialPrimed = true; spatialSnap.store(true, std::memory_order_release); }
    }
    void setEqEnabled(bool enabled) { eq.setEnabled(enabled); }
    void setEqPhaseMode(bool linearPhase) { eq.setPhaseMode(linearPhase); }
    void setHeadroomManagement(bool enabled) { headroomManagementEnabled = enabled; }
    void setNoHeadroomGain(bool enabled) { noHeadroomGainEnabled = enabled; }
    float getAutoHeadroomDb() {
        if (!headroomManagementEnabled) return 0.0f;
        double d = eq.getAutoHeadroomMeterDb();
        double aiD = aiEq.getAutoHeadroomMeterDb();
        double simD = simEq.getAutoHeadroomMeterDb();
        double worst = std::max({d, aiD, simD});
        return (float)(-worst);
    }

    void setAiBand(int index, float freq, float gainDb, float Q, int type) {
        aiEq.setBand(index, freq, gainDb, Q, type);
    }
    void setAiEqEnabled(bool enabled) { aiEq.setEnabled(enabled); }

    void setSimBand(int index, float freq, float gainDb, float Q, int type) {
        simEq.setBand(index, freq, gainDb, Q, type);
    }
    void setSimEqEnabled(bool enabled) { simEq.setEnabled(enabled); }

    void setUseSox(bool use) { if (useSox != use) { useSox = use; resetCubic(); updateSoxr(); } }
    void setCutoffRatio(float ratio) { if (fabsf(cutoffRatio - ratio) > 0.001f) { cutoffRatio = ratio; updateSoxr(); } }
    void setSoxrQuality(int quality) { if (soxrQuality != quality) { soxrQuality = quality; updateSoxr(); } }
    void setSoxrPhase(int phase) { if (soxrPhase != phase) { soxrPhase = phase; updateSoxr(); } }
    void setFloat64Mode(bool enabled) { float64Enabled = enabled; }
    void setSpeed(float speed, bool pitchCorrection) {
        if (playbackSpeed != speed || preservePitch != pitchCorrection) {
            playbackSpeed = std::clamp(speed, 0.5f, 2.0f);
            preservePitch = pitchCorrection;
            updateSoxr();
        }
    }
    int getEqLatencyFrames() const {
        int l = eq.getLatencyFrames();
        int al = aiEq.getLatencyFrames();
        int sl = simEq.getLatencyFrames();
        return l + al + sl;
    }

    void getLevels(float* l, float* r) {
        *l = levelL.load(std::memory_order_relaxed);
        *r = levelR.load(std::memory_order_relaxed);
    }

private:
    std::array<float, 32> bandDbs, bandQs, bandFreqs;

    void updateFilters() {
        double sr = (double)inRate;
        // Same tone curve on every channel pair (see the tone stage in processChain).
        for (int p = 0; p < kTonePairs; p++) {
            BiquadState* tf = toneFilters[p];
            // Tweak: Peaking filter at 80Hz for tighter, punchier bass (not muffled)
            if (fabsf(bassDb) > 0.05f) tf[0].setPeaking(sr, 80.0, (double)bassDb, 0.7); else tf[0].reset();
            if (fabsf(trebleDb) > 0.05f) tf[1].setHighShelf(sr, 6000.0, (double)trebleDb, 0.7); else tf[1].reset();
            if (fabsf(airDb) > 0.05f) tf[2].setHighShelf(sr, 12000.0, (double)airDb, 0.6); else tf[2].reset();
        }
        // Manual bands handled by EqEngine
    }
#ifdef HAVE_SOXR
    soxr_t soxr_handle;
#endif
    int inRate, outRate, channels;
    bool useSox;
    bool dcBlockerEnabled;
    DcBlocker dcBlocker;
    bool dvcEnabled; bool rmsDvcEnabled; bool rmsLevelerEnabled; double dvcLevel; double dvcCurrentLevel = 1.0; int dvcMode;
    // Pre-computed ramp coefficient (computed once on init, not per buffer)
    double dvcRampCoeff = 0.0;
    bool limiterEnabled, softLimiterEnabled = false;
    bool limiterHardModeEnabled = false;
    float limiterThresholdDb = -0.2f, limiterAttackMs = 5.0f, limiterReleaseMs = 100.0f;
    float cutoffRatio; int soxrQuality;
    int soxrPhase = 0;
    bool float64Enabled;
    bool headroomManagementEnabled;
    bool noHeadroomGainEnabled;
    bool hardwareVolumeEnabled;
    bool monoEnabled;
    std::atomic<float> levelL{0.0f}, levelR{0.0f};

    // RMS Leveler State
    double levelerGain = 1.0;
    double levelerRmsEnvelope = 0.0;
    double levelerAttackCoeff = 0.0;
    double levelerReleaseCoeff = 0.0;
    double rmsEnvCoeff = 0.0;
    DitherProcessor dither;
    float replayGainDb, preampDb; float bassDb, trebleDb, airDb;
    EqEngine eq;
    EqEngine aiEq; // New AI EQ Engine
    EqEngine simEq; // Headphone simulation EQ (Phase 3.5)
    // Tone filters: bass / treble / air for each channel PAIR (4 pairs = up to 8 channels, i.e. 7.1).
    static constexpr int kTonePairs = 4;
    BiquadState toneFilters[kTonePairs][3]; LookaheadLimiter limiter; Bs2b crossfeed;
    bool cinemaModeEnabled = false; float cinemaIntensity = 1.0f; BiquadState cinemaDialogueFilter;
    Audio3DStageEngine audio3DStage;
    bool audio3DStageEnabled;
    bool crossfeedEnabled; float crossfeedLevel; Freeverb reverb; float reverbAmount; int reverbType;
    float reverbPredelayMs; float reverbWidth; float reverbDamping; float reverbRoomSize;
    int bitDepth;

    // Width / balance: targets come from the control thread, the *Cur values glide to them on the audio thread only.
    std::atomic<float> balanceTarget{0.0f}, widthTarget{1.0f};
    std::atomic<bool> spatialSnap{false};   // set once by the first setSpatial(): take that value at once, no ramp
    bool spatialPrimed = false;             // control thread only
    double balanceCur = 0.0, widthCur = 1.0;
    double spatialSmoothCoeff = 1.0 - std::exp(-1.0 / (0.015 * 44100.0)); // recomputed in init()

    // Tone smoothing targets and current values to avoid coefficient jumps
    std::atomic<float> toneTargetBass{0.0f}, toneTargetTreble{0.0f}, toneTargetAir{0.0f};
    float toneCurrentBass = 0.0f, toneCurrentTreble = 0.0f, toneCurrentAir = 0.0f;
    float toneSmoothingFactor = 0.12f; // per-buffer interpolation

    std::vector<float> tempoBuffer, resampleBuffer; std::vector<double> doubleBuffer;
    std::vector<float> cubicHist, cubicLp, cubicWork; double cubicPos = 3.0; bool cubicPrimed = false;
};

// ===================== AUDIO ANALYZER (Offline) =====================
#include <unistd.h>
#include <sys/types.h>

struct AnalysisResults {
    float lufs;
    float rms;
    float peak;
    float dynamicRange;
    float bassScore;
    float midScore;
    float trebleScore;
    float stereoWidth;
    float tempoBpm;
    std::vector<float> spectralData; // For TFLite input
    std::vector<float> noveltyVector; // FFT novelty (spectral flux)
    // NEW: quality-analysis extensions
    float truePeakDb;       // estimated true (inter-sample) peak in dBFS
    float clippedSamplePct; // % of samples at or above ~-0.18 dBFS (0.0-100.0)
    float freqRangeLowHz;   // lowest frequency with meaningful energy
    float freqRangeHighHz;  // highest frequency with meaningful energy
    // Musical-key support: 12 pitch-class energies (C..B), sums to 1 (all zero when unavailable).
    float chroma[12];
    // Rate of the novelty vector in values per second (sampleRate / FFT hop).
    float noveltyRateHz;
    // True log-frequency spectrum for the AI EQ: 31 ISO third-octave bands (20 Hz ... 20 kHz) in dB, taken
    // over the loud-enough frames only. Median = what the track typically sounds like (robust against a
    // single drum hit), LTAS = long-term average power (shows burst-dominated bands). Empty when the clip
    // was too short / too quiet, or a band lies above Nyquist (that band is then kFineBandInvalidDb).
    std::vector<float> fineMedianDb;
    std::vector<float> fineLtasDb;
};

static constexpr int kFineBands = 31;
static constexpr float kFineBandInvalidDb = -120.0f;

class AudioAnalyzer {
    // K-weighting filters for LUFS (ITU-R BS.1770)
    BiquadState preFilter;
    BiquadState rlFilter;
    double sampleRate = 44100;

public:
    AudioAnalyzer(double sr) : sampleRate(sr) {
        // High-shelf pre-filter
        preFilter.setHighShelf(sr, 1500.0, 4.0, 0.707);
        // High-pass RL filter
        rlFilter.setHighPass(sr, 100.0, 0.0, 0.707);
    }

    AnalysisResults analyze(float* buffer, int frames, int channels) {
        AnalysisResults res = {};
        if (frames <= 0 || channels <= 0) return res;

        double sumSq[2] = {0, 0};
        float peak = 0;
        double sideEnergy = 0;

        // LUFS state
        double lufsSum[2] = {0, 0};

        // NEW: clipping + true-peak state
        long long clippedCount = 0;
        const float kClipThreshold = 0.98f; // ~ -0.18 dBFS
        float oversampledPeak = 0.0f;
        float prevL = 0.0f, prevR = 0.0f;

        // Spectral state
        int fftSize = 2048;
        kiss_fft_state fft;
        kiss_fft_alloc(fft, fftSize, 0);
        std::vector<std::complex<double>> in(fftSize), out(fftSize);

        double bassEnergy = 0, midEnergy = 0, trebleEnergy = 0;
        int fftCount = 0;
        std::vector<double> magSum(fftSize / 2, 0.0);

        std::vector<double> flux;
        double lastEnergy = 0;
        double chromaSum[12] = {0};

        for (int f = 0; f < frames; f++) {
            float l = buffer[f * channels];
            float r = (channels >= 2) ? buffer[f * channels + 1] : l;

            peak = std::max({peak, std::abs(l), std::abs(r)});
            sumSq[0] += (double)l * l;
            sumSq[1] += (double)r * r;
            sideEnergy += (double)(l - r) * (l - r);

            // Clipping detection (cheap: raw sample-domain threshold)
            if (std::abs(l) >= kClipThreshold || std::abs(r) >= kClipThreshold) {
                clippedCount++;
            }

            // True-peak estimate: 4x linear-interpolation oversampling between
            // consecutive sample pairs to catch inter-sample peaks. O(n), same pass.
            oversampledPeak = std::max(oversampledPeak, std::abs(l));
            oversampledPeak = std::max(oversampledPeak, std::abs(r));
            if (f > 0) {
                for (int k = 1; k < 4; k++) {
                    float t = k / 4.0f;
                    float il = prevL + (l - prevL) * t;
                    float ir = prevR + (r - prevR) * t;
                    oversampledPeak = std::max({oversampledPeak, std::abs(il), std::abs(ir)});
                }
            }
            prevL = l; prevR = r;

            // Apply LUFS K-weighting
            double fl = (double)l, fr = (double)r;
            preFilter.process(fl, fr);
            rlFilter.process(fl, fr);
            lufsSum[0] += fl * fl;
            lufsSum[1] += fr * fr;

            // Spectral analysis (on windowed blocks)
            if (f % fftSize == 0 && f + fftSize <= frames) {
                for (int i = 0; i < fftSize; i++) {
                    double w = 0.5 * (1.0 - std::cos(2.0 * M_PI * i / (fftSize - 1)));
                    in[i] = std::complex<double>((buffer[(f + i) * channels] + ((channels >= 2) ? buffer[(f + i) * channels + 1] : 0)) * 0.5 * w, 0.0);
                }
                kiss_fft(fft, in.data(), out.data());

                double currentEnergy = 0;
                double frameChroma[12] = {0};
                double frameChromaTotal = 0;
                for (int i = 0; i < fftSize / 2; i++) {
                    double freq = (double)i * sampleRate / fftSize;
                    double mag = std::abs(out[i]);
                    currentEnergy += mag;
                    magSum[i] += mag;
                    // Pitch-class (chroma) accumulation over 260 Hz - 4.2 kHz, where one FFT bin is
                    // narrower than ~1.4 semitones. The bin is split between its two nearest pitch classes.
                    if (freq >= 260.0 && freq <= 4200.0) {
                        double w = std::sqrt(mag);
                        double pitch = 12.0 * std::log2(freq / 440.0) + 69.0;
                        double pitchFloor = std::floor(pitch);
                        double frac = pitch - pitchFloor;
                        int pc0 = ((int)pitchFloor % 12 + 12) % 12;
                        int pc1 = (pc0 + 1) % 12;
                        frameChroma[pc0] += w * (1.0 - frac);
                        frameChroma[pc1] += w * frac;
                        frameChromaTotal += w;
                    }
                    if (freq < 250) bassEnergy += mag;
                    else if (freq < 4000) midEnergy += mag;
                    else trebleEnergy += mag;
                }
                // Normalise per frame so loud passages don't dominate the key estimate.
                if (frameChromaTotal > 1e-9) {
                    for (int c = 0; c < 12; c++) chromaSum[c] += frameChroma[c] / frameChromaTotal;
                }
                flux.push_back(std::max(0.0, currentEnergy - lastEnergy));
                res.noveltyVector.push_back((float)std::max(0.0, currentEnergy - lastEnergy));
                lastEnergy = currentEnergy;
                fftCount++;
            }
        }

        if (flux.size() > 10) {
            // Sample rate of flux is sampleRate / fftSize (one flux value per FFT hop)
            float fluxRate = (float)sampleRate / fftSize;
            float bestScore = 0.0f;
            float bestBpm = 120.0f;
            // Search 60-200 BPM (period in flux samples = fluxRate * 60 / bpm)
            for (float bpm = 60.0f; bpm <= 200.0f; bpm += 1.0f) {
                float period = fluxRate * 60.0f / bpm;
                if (period < 2.0f || period >= (float)flux.size()) continue;
                int lag = (int)std::round(period);
                double corr = 0.0;
                int count = 0;
                for (int i = 0; i + lag < (int)flux.size(); i++) {
                    corr += (double)flux[i] * flux[i + lag];
                    count++;
                }
                if (count > 0) corr /= count;
                if ((float)corr > bestScore) { bestScore = (float)corr; bestBpm = bpm; }
            }
            res.tempoBpm = bestBpm;
        } else {
            res.tempoBpm = 120.0f;
        }

        float totalSamples = (float)frames * channels;
        res.rms = (float)std::sqrt((sumSq[0] + sumSq[1]) / (totalSamples + 1e-10));
        res.peak = peak;
        res.dynamicRange = 20.0f * std::log10(res.peak + 1e-9f) - 20.0f * std::log10(res.rms + 1e-9f);
        res.dynamicRange = std::clamp(res.dynamicRange, 0.0f, 60.0f);
        res.stereoWidth = (float)(sideEnergy / (sumSq[0] + sumSq[1] + 1e-10));

        // NEW: clipping + true peak
        res.clippedSamplePct = frames > 0 ? (float)(100.0 * clippedCount / (double)frames) : 0.0f;
        res.truePeakDb = 20.0f * std::log10(oversampledPeak + 1e-9f);

        // LUFS Calculation (Simplified ITU-R BS.1770)
        double meanSqL = lufsSum[0] / frames;
        double meanSqR = lufsSum[1] / frames;
        // Channel weighting: G_i = 1.0 for L, R
        res.lufs = (float)(-0.691 + 10.0 * std::log10(meanSqL + meanSqR + 1e-10));

        res.noveltyRateHz = (float)(sampleRate / fftSize);
        {
            double chromaTotal = 0;
            for (int c = 0; c < 12; c++) chromaTotal += chromaSum[c];
            for (int c = 0; c < 12; c++) res.chroma[c] = chromaTotal > 1e-9 ? (float)(chromaSum[c] / chromaTotal) : 0.0f;
        }

        if (fftCount > 0) {
            double total = bassEnergy + midEnergy + trebleEnergy + 1e-10;
            res.bassScore = (float)(bassEnergy / total);
            res.midScore = (float)(midEnergy / total);
            res.trebleScore = (float)(trebleEnergy / total);

            // AI Feature Bucketing
            res.spectralData.assign(128, 0.0f);
            int binsPerBucket = std::max(1, (int)(magSum.size() / 128));
            for (int b = 0; b < 128; b++) {
                double sum = 0;
                for (int i = 0; i < binsPerBucket && (b * binsPerBucket + i) < (int)magSum.size(); i++)
                    sum += magSum[b * binsPerBucket + i];
                res.spectralData[b] = (float)(sum / binsPerBucket / std::max(1, fftCount));
            }

            // Frequency range: find first/last bin within -60 dB of the peak bin.
            double peakMag = 0.0;
            for (double m : magSum) peakMag = std::max(peakMag, m);
            double threshold = peakMag * std::pow(10.0, -60.0 / 20.0);
            int lowBin = -1, highBin = -1;
            for (int i = 0; i < (int)magSum.size(); i++) {
                if (magSum[i] >= threshold) { lowBin = i; break; }
            }
            for (int i = (int)magSum.size() - 1; i >= 0; i--) {
                if (magSum[i] >= threshold) { highBin = i; break; }
            }
            if (lowBin >= 0 && highBin >= 0) {
                res.freqRangeLowHz = (float)((double)lowBin * sampleRate / fftSize);
                res.freqRangeHighHz = (float)((double)highBin * sampleRate / fftSize);
            } else {
                res.freqRangeLowHz = 0.0f;
                res.freqRangeHighHz = 0.0f;
            }
        } else {
            res.spectralData.assign(128, 0.0f);
            res.freqRangeLowHz = 0.0f;
            res.freqRangeHighHz = 0.0f;
        }

        analyzeFineSpectrum(buffer, frames, channels, res);
        return res;
    }

    // 31 ISO third-octave bands (centre = 1 kHz * 2^((i-17)/3)), measured with an 8192-point Hann FFT at 50 %
    // overlap so even the 31 / 62 Hz bands have real bins behind them (the 2048-point legacy spectrum has one
    // bin every 21 Hz and linear buckets - it cannot tell 31 Hz from 125 Hz). Quiet frames (silence, fade in/out,
    // a sparse intro) are dropped so they cannot drag the answer; the median over the remaining frames is the
    // "typical" spectrum.
    void analyzeFineSpectrum(const float* buffer, int frames, int channels, AnalysisResults& res) const {
        const int N = 8192;
        const int hop = N / 2;
        res.fineMedianDb.clear();
        res.fineLtasDb.clear();
        if (frames < N * 3 || channels <= 0 || sampleRate < 8000.0) return;

        struct BandRange { int lo; int hi; double scale; bool valid; };
        BandRange ranges[kFineBands];
        const double binW = sampleRate / N;
        const double nyquist = sampleRate / 2.0;
        for (int b = 0; b < kFineBands; b++) {
            double fc = 1000.0 * std::pow(2.0, (b - 17) / 3.0);
            double lo = fc * std::pow(2.0, -1.0 / 6.0);
            double hi = fc * std::pow(2.0, 1.0 / 6.0);
            ranges[b].valid = hi <= nyquist;
            int binLo = (int)std::ceil(lo / binW);
            int binHi = (int)std::floor(hi / binW);
            if (binHi < binLo) { binLo = binHi = (int)std::lround(fc / binW); }
            if (binLo < 1) binLo = 1; // never the DC bin
            if (binHi < binLo) binHi = binLo;
            if (binHi >= N / 2) binHi = N / 2 - 1;
            // Energy of the whole band = sum of the bins inside it, scaled up when the band is narrower than
            // one bin (then the nearest bin stands in for it).
            int count = binHi - binLo + 1;
            ranges[b].lo = binLo; ranges[b].hi = binHi;
            ranges[b].scale = std::max(1.0, (hi - lo) / binW) / count;
        }

        kiss_fft_state fft;
        kiss_fft_alloc(fft, N, 0);
        std::vector<std::complex<double>> in(N), out(N);
        std::vector<double> window(N);
        double sumW2 = 0.0;
        for (int i = 0; i < N; i++) {
            window[i] = 0.5 * (1.0 - std::cos(2.0 * M_PI * i / (N - 1)));
            sumW2 += window[i] * window[i];
        }
        // Calibrated so the band energies add up to the signal power: a sine of amplitude A reads A^2/2.
        const double norm = 2.0 / ((double)N * sumW2);

        std::vector<float> bandDb;       // frameCount x kFineBands
        std::vector<float> frameTotalDb;
        for (int start = 0; start + N <= frames; start += hop) {
            for (int i = 0; i < N; i++) {
                const float* s = buffer + (size_t)(start + i) * channels;
                double m = (channels >= 2) ? 0.5 * ((double)s[0] + (double)s[1]) : (double)s[0];
                in[i] = std::complex<double>(m * window[i], 0.0);
            }
            kiss_fft(fft, in.data(), out.data());

            double total = 0.0;
            float row[kFineBands];
            for (int b = 0; b < kFineBands; b++) {
                if (!ranges[b].valid) { row[b] = kFineBandInvalidDb; continue; }
                double e = 0.0;
                for (int k = ranges[b].lo; k <= ranges[b].hi; k++) e += std::norm(out[k]);
                e *= norm * ranges[b].scale;
                total += e;
                row[b] = (float)(10.0 * std::log10(e + 1e-20));
            }
            bandDb.insert(bandDb.end(), row, row + kFineBands);
            frameTotalDb.push_back((float)(10.0 * std::log10(total + 1e-20)));
        }

        const int frameCount = (int)frameTotalDb.size();
        if (frameCount < 3) return;
        float loudest = *std::max_element(frameTotalDb.begin(), frameTotalDb.end());
        // Gate: within 35 dB of the loudest frame and above the noise floor of any real recording.
        const float gate = std::max(loudest - 35.0f, -80.0f);
        std::vector<int> kept;
        for (int f = 0; f < frameCount; f++) if (frameTotalDb[f] >= gate) kept.push_back(f);
        if (kept.size() < 3) return;

        res.fineMedianDb.assign(kFineBands, kFineBandInvalidDb);
        res.fineLtasDb.assign(kFineBands, kFineBandInvalidDb);
        std::vector<float> column(kept.size());
        for (int b = 0; b < kFineBands; b++) {
            if (!ranges[b].valid) continue;
            double powerSum = 0.0;
            for (size_t i = 0; i < kept.size(); i++) {
                float v = bandDb[(size_t)kept[i] * kFineBands + b];
                column[i] = v;
                powerSum += std::pow(10.0, v / 10.0);
            }
            size_t mid = column.size() / 2;
            std::nth_element(column.begin(), column.begin() + mid, column.end());
            float median = column[mid];
            if (column.size() % 2 == 0) {
                float lower = *std::max_element(column.begin(), column.begin() + mid);
                median = 0.5f * (median + lower);
            }
            res.fineMedianDb[b] = median;
            res.fineLtasDb[b] = (float)(10.0 * std::log10(powerSum / kept.size() + 1e-20));
        }
    }
};

// Flat layout shared by nExtractFeatures and nAnalyzePcm (parsed by parseNativeFeatures):
// [0..12] lufs, rms, peak, dynamicRange, bass, mid, treble, stereoWidth, tempo, truePeakDb,
// clippedSamplePct, freqRangeLowHz, freqRangeHighHz; [13] spectralLen; [14] noveltyLen; then spectral, novelty.
// Trailing extras (each block is ignored by parsers that predate it): 12 chroma values, novelty rate, then
// the fine spectrum as [count][count median dB][count LTAS dB] (count 0 = not available).
static std::vector<float> flattenAnalysis(const AnalysisResults& res) {
    int spectralLen = (int)res.spectralData.size();
    int noveltyLen = (int)res.noveltyVector.size();
    int fineLen = (res.fineMedianDb.size() == (size_t)kFineBands && res.fineLtasDb.size() == (size_t)kFineBands) ? kFineBands : 0;
    std::vector<float> data(15 + spectralLen + noveltyLen + 13 + 1 + 2 * fineLen);
    data[0] = res.lufs;
    data[1] = res.rms;
    data[2] = res.peak;
    data[3] = res.dynamicRange;
    data[4] = res.bassScore;
    data[5] = res.midScore;
    data[6] = res.trebleScore;
    data[7] = res.stereoWidth;
    data[8] = res.tempoBpm;
    data[9] = res.truePeakDb;
    data[10] = res.clippedSamplePct;
    data[11] = res.freqRangeLowHz;
    data[12] = res.freqRangeHighHz;
    data[13] = (float)spectralLen;
    data[14] = (float)noveltyLen;
    if (spectralLen > 0) memcpy(data.data() + 15, res.spectralData.data(), spectralLen * sizeof(float));
    if (noveltyLen > 0) memcpy(data.data() + 15 + spectralLen, res.noveltyVector.data(), noveltyLen * sizeof(float));
    for (int c = 0; c < 12; c++) data[15 + spectralLen + noveltyLen + c] = res.chroma[c];
    data[15 + spectralLen + noveltyLen + 12] = res.noveltyRateHz;
    const int fineStart = 15 + spectralLen + noveltyLen + 13;
    data[fineStart] = (float)fineLen;
    if (fineLen > 0) {
        memcpy(data.data() + fineStart + 1, res.fineMedianDb.data(), fineLen * sizeof(float));
        memcpy(data.data() + fineStart + 1 + fineLen, res.fineLtasDb.data(), fineLen * sizeof(float));
    }
    return data;
}

extern "C" {
JNIEXPORT jfloatArray JNICALL Java_com_beatraxus_app_engine_NativeDsp_nExtractFeatures(JNIEnv* env, jobject thiz, jint fd, jint seconds) {
    if (fd < 0) return nullptr;

    // Check if it's a DSF file first
    char magic[4];
    lseek(fd, 0, SEEK_SET);
    if (read(fd, magic, 4) == 4 && memcmp(magic, "DSD ", 4) == 0) {
        // Basic DSF metadata extraction
        DsfFormatChunk fmt = {};
        lseek(fd, 28, SEEK_SET); // Skip DSD header to get to fmt chunk
        if (read(fd, &fmt, sizeof(DsfFormatChunk)) != sizeof(DsfFormatChunk)) {
            return nullptr;
        }

        int spectralLen = 128;
        int noveltyLen = 0;
        int totalLen = 15 + spectralLen + noveltyLen;
        jfloatArray result = env->NewFloatArray(totalLen);
        if (!result) return nullptr;
        float dummy[15 + 128] = {0};
        dummy[0] = -10.0f; // LUFS
        dummy[1] = 0.1f;   // RMS
        dummy[2] = 1.0f;   // Peak
        dummy[3] = 20.0f;  // DR
        dummy[4] = 0.3f;   // Bass
        dummy[5] = 0.3f;   // Mid
        dummy[6] = 0.3f;   // Treble
        dummy[7] = 1.0f;   // Stereo
        dummy[8] = 120.0f; // Tempo
        dummy[9] = 0.0f;   // truePeakDb
        dummy[10] = 0.0f;  // clippedSamplePct
        dummy[11] = 20.0f; // freqRangeLowHz
        dummy[12] = 20000.0f; // freqRangeHighHz
        dummy[13] = (float)spectralLen;
        dummy[14] = (float)noveltyLen;

        env->SetFloatArrayRegion(result, 0, totalLen, dummy);
        return result;
    }

    AMediaExtractor* ex = AMediaExtractor_new();
    if (!ex) return nullptr;
    if (AMediaExtractor_setDataSourceFd(ex, fd, 0, 0x7FFFFFFFFFFFFFFFL) != AMEDIA_OK) {
        AMediaExtractor_delete(ex);
        return nullptr;
    }

    AMediaCodec* codec = nullptr;
    int trackIdx = -1;
    int64_t trackDurationUs = 0;
    for (int i = 0; i < AMediaExtractor_getTrackCount(ex); i++) {
        AMediaFormat* format = AMediaExtractor_getTrackFormat(ex, i);
        if (!format) continue;
        const char* mime = nullptr;
        bool found = false;
        if (AMediaFormat_getString(format, AMEDIAFORMAT_KEY_MIME, &mime) && mime &&
            strncmp(mime, "audio/", 6) == 0) {
            AMediaFormat_getInt64(format, AMEDIAFORMAT_KEY_DURATION, &trackDurationUs);
            // Only decode codecs known to be safe through the NDK. E-AC-3/AC-3/DTS/TrueHD/ALAC
            // can SIGSEGV inside MediaCodec on devices lacking a decoder. Caller falls back.
            static const char* kSafe[] = {"audio/mpeg", "audio/mp4a-latm", "audio/flac",
                                          "audio/vorbis", "audio/opus", "audio/raw",
                                          "audio/x-wav", "audio/amr-wb", "audio/3gpp"};
            bool safe = false;
            for (const char* s : kSafe) if (strcmp(mime, s) == 0) { safe = true; break; }
            if (!safe) {
                __android_log_print(ANDROID_LOG_WARN, "NativeDsp", "nExtractFeatures: unsafe mime %s, skipping", mime);
                AMediaFormat_delete(format);
                AMediaExtractor_delete(ex);
                return nullptr;
            }
            trackIdx = i;
            codec = AMediaCodec_createDecoderByType(mime);
            if (codec) {
                media_status_t status = AMediaCodec_configure(codec, format, nullptr, nullptr, 0);
                if (status != AMEDIA_OK) {
                    AMediaCodec_delete(codec);
                    codec = nullptr;
                } else {
                    AMediaExtractor_selectTrack(ex, i);
                    found = true;
                }
            }
        }
        // Delete the format exactly once (previously deleted twice when codec creation failed).
        AMediaFormat_delete(format);
        if (found) break;
    }

    if (!codec) {
        AMediaExtractor_delete(ex);
        return nullptr;
    }

    if (AMediaCodec_start(codec) != AMEDIA_OK) {
        AMediaCodec_delete(codec);
        AMediaExtractor_delete(ex);
        return nullptr;
    }

    std::vector<float> pcm;
    bool sawInputEOS = false, sawOutputEOS = false;
    int sampleRate = 44100, channels = 2;

    AMediaFormat* format = AMediaCodec_getOutputFormat(codec);
    if (format) {
        AMediaFormat_getInt32(format, AMEDIAFORMAT_KEY_SAMPLE_RATE, &sampleRate);
        AMediaFormat_getInt32(format, AMEDIAFORMAT_KEY_CHANNEL_COUNT, &channels);
        AMediaFormat_delete(format);
    }

    if (sampleRate <= 0) sampleRate = 44100;
    if (channels <= 0) channels = 2;
    int32_t pcmEncoding = 2; // ENCODING_PCM_16BIT
    {
        AMediaFormat* of = AMediaCodec_getOutputFormat(codec);
        if (of) { AMediaFormat_getInt32(of, "pcm-encoding", &pcmEncoding); AMediaFormat_delete(of); }
    }

    int64_t maxSamples = (int64_t)seconds * sampleRate * channels;
    if (maxSamples <= 0) maxSamples = 30 * sampleRate * channels;
    int guard = 0; // bail out instead of spinning forever on a stalled codec

    // Analyse the body of the song, not its intro: a sparse intro has no drums / bass / vocal and would give a
    // very different spectrum. Compressed audio frames are independent enough to start decoding mid-stream, so
    // the extractor just skips (without decoding) to ~30 % of the track. AMediaExtractor_seekTo needs API 28 and
    // the app supports 26, hence the advance loop. Short tracks (< ~2.2 clips) are analysed from the start.
    if (trackDurationUs > 0 && seconds > 0) {
        const int64_t clipUs = (int64_t)seconds * 1000000;
        if (trackDurationUs > clipUs * 22 / 10) {
            // explicit type: int64_t is `long` on arm64 but `long long` on 32-bit ARM / x86, so a plain min() with a
            // literal would not compile on every ABI
            int64_t startUs = std::min<int64_t>(trackDurationUs * 3 / 10, trackDurationUs - clipUs - 5000000);
            if (startUs > 0) {
                int skipGuard = 0;
                int64_t t;
                while ((t = AMediaExtractor_getSampleTime(ex)) >= 0 && t < startUs && skipGuard++ < 400000) {
                    if (!AMediaExtractor_advance(ex)) break;
                }
            }
        }
    }

    while (!sawOutputEOS && (int64_t)pcm.size() < maxSamples && guard < 20000) {
        guard++;
        if (!sawInputEOS) {
            ssize_t inputIdx = AMediaCodec_dequeueInputBuffer(codec, 2000);
            if (inputIdx >= 0) {
                size_t inputSize = 0;
                uint8_t* inputBuf = AMediaCodec_getInputBuffer(codec, inputIdx, &inputSize);
                if (!inputBuf) break;
                ssize_t sampleSize = AMediaExtractor_readSampleData(ex, inputBuf, inputSize);
                if (sampleSize < 0) {
                    AMediaCodec_queueInputBuffer(codec, inputIdx, 0, 0, 0, AMEDIACODEC_BUFFER_FLAG_END_OF_STREAM);
                    sawInputEOS = true;
                } else {
                    AMediaCodec_queueInputBuffer(codec, inputIdx, 0, sampleSize, AMediaExtractor_getSampleTime(ex), 0);
                    AMediaExtractor_advance(ex);
                }
            }
        }

        AMediaCodecBufferInfo info;
        ssize_t outputIdx = AMediaCodec_dequeueOutputBuffer(codec, &info, 2000);
        if (outputIdx >= 0) {
            if (info.flags & AMEDIACODEC_BUFFER_FLAG_END_OF_STREAM) sawOutputEOS = true;
            size_t outputSize;
            uint8_t* outputBuf = AMediaCodec_getOutputBuffer(codec, outputIdx, &outputSize);
            if (outputBuf && info.size > 0 && (size_t)(info.offset + info.size) <= outputSize) {
                if (pcmEncoding == 4) { // ENCODING_PCM_FLOAT
                    const float* f32 = (const float*)(outputBuf + info.offset);
                    int count = info.size / sizeof(float);
                    for (int i = 0; i < count; i++) pcm.push_back(f32[i]);
                } else {
                    const int16_t* s16 = (const int16_t*)(outputBuf + info.offset);
                    int count = info.size / sizeof(int16_t);
                    for (int i = 0; i < count; i++) pcm.push_back(s16[i] / 32768.0f);
                }
            }
            AMediaCodec_releaseOutputBuffer(codec, outputIdx, false);
        } else if (outputIdx == AMEDIACODEC_INFO_OUTPUT_FORMAT_CHANGED) {
            AMediaFormat* newFormat = AMediaCodec_getOutputFormat(codec);
            if (newFormat) {
                AMediaFormat_getInt32(newFormat, AMEDIAFORMAT_KEY_SAMPLE_RATE, &sampleRate);
                AMediaFormat_getInt32(newFormat, AMEDIAFORMAT_KEY_CHANNEL_COUNT, &channels);
                AMediaFormat_getInt32(newFormat, "pcm-encoding", &pcmEncoding);
                AMediaFormat_delete(newFormat);
                if (sampleRate <= 0) sampleRate = 44100;
                if (channels <= 0) channels = 2;
            }
        }
    }

    AMediaCodec_stop(codec); AMediaCodec_delete(codec); AMediaExtractor_delete(ex);

    if (pcm.size() < (size_t)channels * 4096) return nullptr; // too little audio to analyse

    AudioAnalyzer analyzer(sampleRate);
    AnalysisResults res = analyzer.analyze(pcm.data(), pcm.size() / channels, channels);

    std::vector<float> data = flattenAnalysis(res);
    jfloatArray result = env->NewFloatArray((jsize)data.size());
    if (!result) return nullptr;
    env->SetFloatArrayRegion(result, 0, (jsize)data.size(), data.data());
    return result;
}

// Runs the same analysis on PCM that Kotlin decoded itself (ALAC, Dolby, DTS, ... which the MediaCodec
// path above refuses to touch). `pcm` is interleaved float, `frames` * `channels` samples.
JNIEXPORT jfloatArray JNICALL Java_com_beatraxus_app_engine_NativeDsp_nAnalyzePcm(JNIEnv* env, jobject thiz, jfloatArray pcm, jint frames, jint sampleRate, jint channels) {
    if (!pcm || frames <= 0 || channels <= 0 || sampleRate <= 0) return nullptr;
    if ((int64_t)frames * channels > (int64_t)env->GetArrayLength(pcm)) return nullptr;
    if (frames < 4096) return nullptr; // too little audio to analyse

    jfloat* body = env->GetFloatArrayElements(pcm, nullptr);
    if (!body) return nullptr;
    AudioAnalyzer analyzer(sampleRate);
    AnalysisResults res = analyzer.analyze(body, frames, channels);
    env->ReleaseFloatArrayElements(pcm, body, JNI_ABORT); // read-only: nothing to copy back

    std::vector<float> data = flattenAnalysis(res);
    jfloatArray result = env->NewFloatArray((jsize)data.size());
    if (!result) return nullptr;
    env->SetFloatArrayRegion(result, 0, (jsize)data.size(), data.data());
    return result;
}

JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nPackDoP(JNIEnv* env, jobject thiz, jbyteArray dsd, jintArray pcm, jint frames, jint channels, jboolean alt) {
    jbyte* dsdData = env->GetByteArrayElements(dsd, nullptr);
    jint* pcmData = env->GetIntArrayElements(pcm, nullptr);
    DsdProcessor::packDoP((const uint8_t*)dsdData, (int32_t*)pcmData, frames, channels, alt);
    env->ReleaseByteArrayElements(dsd, dsdData, JNI_ABORT);
    env->ReleaseIntArrayElements(pcm, pcmData, 0);
}

JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nDsdToPcm(JNIEnv* env, jobject thiz, jbyteArray dsd, jfloatArray pcm, jint frames, jint channels) {
    jbyte* dsdData = env->GetByteArrayElements(dsd, nullptr);
    jfloat* pcmData = env->GetFloatArrayElements(pcm, nullptr);
    DsdProcessor::dsdToPcm((const uint8_t*)dsdData, pcmData, frames, channels);
    env->ReleaseByteArrayElements(dsd, dsdData, JNI_ABORT);
    env->ReleaseFloatArrayElements(pcm, pcmData, 0);
}

JNIEXPORT jlong JNICALL Java_com_beatraxus_app_engine_NativeDsp_nCreate(JNIEnv* env, jobject thiz) { return (jlong)new DSP(); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nDestroy(JNIEnv* env, jobject thiz, jlong handle) { if (handle) delete (DSP*)handle; }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nInitResampler(JNIEnv* env, jobject thiz, jlong handle, jfloat inputSR, jint channels, jfloat targetSR) { if (handle) ((DSP*)handle)->init((int)inputSR, (int)targetSR, channels); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetVolume(JNIEnv* env, jobject thiz, jlong handle, jfloat volume) { if (handle) ((DSP*)handle)->setVolume(volume); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetTone(JNIEnv* env, jobject thiz, jlong handle, jfloat bass, jfloat treble, jfloat air) { if (handle) ((DSP*)handle)->setTone(bass, treble, air); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetSpatial(JNIEnv* env, jobject thiz, jlong handle, jfloat balance, jfloat widen) { if (handle) ((DSP*)handle)->setSpatial(balance, widen); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetSpatialEnabled(JNIEnv* env, jobject thiz, jlong handle, jboolean enabled) { if (handle) ((DSP*)handle)->setAudio3DStageEnabled(enabled); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetSpatialIntensity(JNIEnv* env, jobject thiz, jlong handle, jfloat intensity) { if (handle) ((DSP*)handle)->setSpatialIntensity(intensity); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetHrtfMode(JNIEnv* env, jobject thiz, jlong handle, jint mode) { if (handle) ((DSP*)handle)->setHrtfMode(mode); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetSpatialUiMode(JNIEnv* env, jobject thiz, jlong handle, jint mode) { if (handle) ((DSP*)handle)->setSpatialUiMode(mode); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetCinemaMode(JNIEnv* env, jobject thiz, jlong handle, jboolean enabled, jfloat intensity) { if (handle) ((DSP*)handle)->setCinemaMode(enabled, intensity); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetBand(JNIEnv* env, jobject thiz, jlong handle, jint index, jfloat freq, jfloat gainDb, jfloat Q, jint type) { if (handle) ((DSP*)handle)->setBand(index, freq, gainDb, Q, type); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetEqEnabled(JNIEnv* env, jobject thiz, jlong handle, jboolean enabled) { if (handle) ((DSP*)handle)->setEqEnabled(enabled); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetEqPhaseMode(JNIEnv* env, jobject thiz, jlong handle, jboolean linearPhase) { if (handle) ((DSP*)handle)->setEqPhaseMode(linearPhase); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetHeadroomManagement(JNIEnv* env, jobject thiz, jlong handle, jboolean enabled) { if (handle) ((DSP*)handle)->setHeadroomManagement(enabled); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetNoHeadroomGain(JNIEnv* env, jobject thiz, jlong handle, jboolean enabled) { if (handle) ((DSP*)handle)->setNoHeadroomGain(enabled); }
JNIEXPORT jfloat JNICALL Java_com_beatraxus_app_engine_NativeDsp_nGetHeadroomDb(JNIEnv* env, jobject thiz, jlong handle) { return handle ? ((DSP*)handle)->getAutoHeadroomDb() : 0.0f; }
JNIEXPORT jint JNICALL Java_com_beatraxus_app_engine_NativeDsp_nGetEqLatencyFrames(JNIEnv* env, jobject thiz, jlong handle) { return handle ? ((DSP*)handle)->getEqLatencyFrames() : 0; }

JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetAiBand(JNIEnv* env, jobject thiz, jlong handle, jint index, jfloat freq, jfloat gainDb, jfloat Q, jint type) {
    if (handle) ((DSP*)handle)->setAiBand(index, freq, gainDb, Q, type);
}
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetAiEqEnabled(JNIEnv* env, jobject thiz, jlong handle, jboolean enabled) {
    if (handle) ((DSP*)handle)->setAiEqEnabled(enabled);
}

JNIEXPORT jfloatArray JNICALL Java_com_beatraxus_app_engine_NativeDsp_nGetLevels(JNIEnv* env, jobject thiz, jlong handle) {
    float levels[2] = {0, 0};
    if (handle) ((DSP*)handle)->getLevels(&levels[0], &levels[1]);
    jfloatArray result = env->NewFloatArray(2);
    env->SetFloatArrayRegion(result, 0, 2, levels);
    return result;
}

JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetSimBand(JNIEnv* env, jobject thiz, jlong handle, jint index, jfloat freq, jfloat gainDb, jfloat Q, jint type) {
    if (handle) ((DSP*)handle)->setSimBand(index, freq, gainDb, Q, type);
}
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetSimEqEnabled(JNIEnv* env, jobject thiz, jlong handle, jboolean enabled) {
    if (handle) ((DSP*)handle)->setSimEqEnabled(enabled);
}
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetHardwareVolume(JNIEnv* env, jobject thiz, jlong handle, jboolean enabled) {
    if (handle) ((DSP*)handle)->setHardwareVolume(enabled);
}

JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetHighQualityResampler(JNIEnv* env, jobject thiz, jlong handle, jboolean enabled) { if (handle) ((DSP*)handle)->setUseSox(enabled); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetPreamp(JNIEnv* env, jobject thiz, jlong handle, jfloat db) { if (handle) ((DSP*)handle)->setPreamp(db); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetDcBlocker(JNIEnv* env, jobject thiz, jlong handle, jboolean enabled) { if (handle) ((DSP*)handle)->setDcBlocker(enabled); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetReplayGain(JNIEnv* env, jobject thiz, jlong handle, jfloat db) { if (handle) ((DSP*)handle)->setReplayGain(db); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetDvc(JNIEnv* env, jobject thiz, jlong handle, jboolean enabled) { if (handle) ((DSP*)handle)->setDvc(enabled); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetRmsDvc(JNIEnv* env, jobject thiz, jlong handle, jboolean enabled) { if (handle) ((DSP*)handle)->setRmsDvc(enabled); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetRmsLeveler(JNIEnv* env, jobject thiz, jlong handle, jboolean enabled) { if (handle) ((DSP*)handle)->setRmsLeveler(enabled); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetDvcLevel(JNIEnv* env, jobject thiz, jlong handle, jfloat level) { if (handle) ((DSP*)handle)->setDvcLevel(level); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetDvcMode(JNIEnv* env, jobject thiz, jlong handle, jint mode) { if (handle) ((DSP*)handle)->setDvcMode(mode); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetBitDepth(JNIEnv* env, jobject thiz, jlong handle, jint bitDepth) { if (handle) ((DSP*)handle)->setBitDepth(bitDepth); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetDither(JNIEnv* env, jobject thiz, jlong handle, jboolean enabled, jint bitDepth) { if (handle) ((DSP*)handle)->setDither(enabled, bitDepth); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetDitherType(JNIEnv* env, jobject thiz, jlong handle, jint type) { if (handle) ((DSP*)handle)->setDitherType(type); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetCrossfeed(JNIEnv* env, jobject thiz, jlong handle, jboolean enabled, jfloat level) { if (handle) ((DSP*)handle)->setCrossfeed(enabled, level); }
JNIEXPORT jint JNICALL Java_com_beatraxus_app_engine_NativeDsp_nProcessResampled(JNIEnv* env, jobject thiz, jlong handle, jfloatArray input, jint inFrames, jfloatArray output, jint outputCapacityFrames) {
    if (!handle) return 0; jfloat* inBody = env->GetFloatArrayElements(input, 0); jfloat* outBody = env->GetFloatArrayElements(output, 0);
    int outFrames = 0; ((DSP*)handle)->process(inBody, inFrames, outBody, outFrames, outputCapacityFrames);
    env->ReleaseFloatArrayElements(input, inBody, JNI_ABORT); env->ReleaseFloatArrayElements(output, outBody, 0); return outFrames;
}
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nInit(JNIEnv* env, jobject thiz, jlong handle, jfloat sampleRate, jint channels) {
    if (handle) ((DSP*)handle)->init((int)sampleRate, (int)sampleRate, channels);
    // NOTE: call nInitResampler afterwards if output rate differs from input rate.
    // This is safe because nInitResampler calls init(inputSR, targetSR, channels)
    // which overwrites both rates correctly.
}
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nProcess(JNIEnv* env, jobject thiz, jlong handle, jfloatArray data, jint frames) {
    if (!handle) return; jfloat* body = env->GetFloatArrayElements(data, 0); ((DSP*)handle)->processInPlace(body, frames); env->ReleaseFloatArrayElements(data, body, 0);
}
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetAudio3DStageEnabled(JNIEnv* env, jobject thiz, jlong handle, jboolean enabled) {
    if (handle) ((DSP*)handle)->setAudio3DStageEnabled(enabled);
}
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetSoundStageWidth(JNIEnv* env, jobject thiz, jlong handle, jfloat width) {
    if (handle) ((DSP*)handle)->setSoundStageWidth(width);
}
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetSoundStageCenterLock(JNIEnv* env, jobject thiz, jlong handle, jfloat amount) {
    if (handle) ((DSP*)handle)->setSoundStageCenterLock(amount);
}
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetAudio3DStageParams(JNIEnv* env, jobject thiz, jlong handle, jfloat width, jfloat depth, jfloat height, jfloat distance, jfloat centerFocus, jfloat roomReflections) {
    if (handle) ((DSP*)handle)->setAudio3DStageParams(width, depth, height, distance, centerFocus, roomReflections);
}
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetSoundStageNodePosition(JNIEnv* env, jobject thiz, jlong handle, jint index, jfloat az, jfloat el, jfloat dist) {
    if (handle) ((DSP*)handle)->setAudio3DSpeakerPosition(index, az, el, dist);
}
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetReverb(JNIEnv* env, jobject thiz, jlong handle, jfloat amount) { if (handle) ((DSP*)handle)->setReverb(amount); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetReverbType(JNIEnv* env, jobject thiz, jlong handle, jint type) { if (handle) ((DSP*)handle)->setReverbType(type); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetReverbPredelay(JNIEnv* env, jobject thiz, jlong handle, jfloat ms) { if (handle) ((DSP*)handle)->setReverbPredelay(ms); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetReverbWidth(JNIEnv* env, jobject thiz, jlong handle, jfloat width) { if (handle) ((DSP*)handle)->setReverbWidth(width); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetReverbMixBalance(JNIEnv* env, jobject thiz, jlong handle, jfloat mix) { if (handle) ((DSP*)handle)->setReverbMixBalance(mix); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetReverbParams(JNIEnv* env, jobject thiz, jlong handle, jfloat roomSize, jfloat damping) { if (handle) ((DSP*)handle)->setReverbParams(roomSize, damping); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nMuteReverb(JNIEnv* env, jobject thiz, jlong handle) { if (handle) ((DSP*)handle)->muteReverb(); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetLimiter(JNIEnv* env, jobject thiz, jlong handle, jboolean enabled) { if (handle) ((DSP*)handle)->setLimiter(enabled); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetSoftLimiter(JNIEnv* env, jobject thiz, jlong handle, jboolean enabled) { if (handle) ((DSP*)handle)->setSoftLimiter(enabled); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetLimiterParams(JNIEnv* env, jobject thiz, jlong handle, jfloat thresholdDb, jfloat attackMs, jfloat releaseMs) {
    if (handle) ((DSP*)handle)->setLimiterParams(thresholdDb, attackMs, releaseMs);
}
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetLimiterHardMode(JNIEnv* env, jobject thiz, jlong handle, jboolean enabled) {
    if (handle) ((DSP*)handle)->setLimiterHardMode(enabled);
}
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetSpeed(JNIEnv* env, jobject thiz, jlong handle, jfloat speed, jboolean preservePitch) {
    if (handle) ((DSP*)handle)->setSpeed(speed, preservePitch);
}
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetMono(JNIEnv* env, jobject thiz, jlong handle, jboolean enabled) {
    if (handle) ((DSP*)handle)->setMono(enabled);
}
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetCutoffRatio(JNIEnv* env, jobject thiz, jlong handle, jfloat ratio) { if (handle) ((DSP*)handle)->setCutoffRatio(ratio); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetSoxrQuality(JNIEnv* env, jobject thiz, jlong handle, jint quality) { if (handle) ((DSP*)handle)->setSoxrQuality(quality); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetSoxrPhase(JNIEnv* env, jobject thiz, jlong handle, jint phase) { if (handle) ((DSP*)handle)->setSoxrPhase(phase); }
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_NativeDsp_nSetFloat64(JNIEnv* env, jobject thiz, jlong handle, jboolean enabled) { if (handle) ((DSP*)handle)->setFloat64Mode(enabled); }

// MMAP Audio Output JNI
JNIEXPORT jlong JNICALL Java_com_beatraxus_app_engine_MmapAudioOutput_nMmapCreate(JNIEnv* env, jobject thiz, jint sampleRate, jint channels, jint bufferFrames, jint format) {
    return (jlong)new MmapStream(sampleRate, channels, bufferFrames, (aaudio_format_t)format);
}
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_MmapAudioOutput_nMmapDestroy(JNIEnv* env, jobject thiz, jlong handle) {
    if (handle) delete (MmapStream*)handle;
}
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_MmapAudioOutput_nMmapStart(JNIEnv* env, jobject thiz, jlong handle) {
    if (handle) ((MmapStream*)handle)->start();
}
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_MmapAudioOutput_nMmapPause(JNIEnv* env, jobject thiz, jlong handle) {
    if (handle) ((MmapStream*)handle)->pause();
}
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_MmapAudioOutput_nMmapStop(JNIEnv* env, jobject thiz, jlong handle) {
    if (handle) ((MmapStream*)handle)->stop();
}
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_MmapAudioOutput_nMmapFlush(JNIEnv* env, jobject thiz, jlong handle) {
    if (handle) ((MmapStream*)handle)->flush();
}
JNIEXPORT jint JNICALL Java_com_beatraxus_app_engine_MmapAudioOutput_nMmapWrite(JNIEnv* env, jobject thiz, jlong handle, jfloatArray data, jint offset, jint frames) {
    if (!handle) return 0;
    jfloat* body = env->GetFloatArrayElements(data, nullptr);
    int written = ((MmapStream*)handle)->write(body, offset, frames);
    env->ReleaseFloatArrayElements(data, body, JNI_ABORT);
    return written;
}
JNIEXPORT jint JNICALL Java_com_beatraxus_app_engine_MmapAudioOutput_nMmapWriteInt(JNIEnv* env, jobject thiz, jlong handle, jintArray data, jint offset, jint frames) {
    if (!handle) return 0;
    jint* body = env->GetIntArrayElements(data, nullptr);
    int written = ((MmapStream*)handle)->write(body, offset, frames);
    env->ReleaseIntArrayElements(data, body, JNI_ABORT);
    return written;
}
JNIEXPORT jlong JNICALL Java_com_beatraxus_app_engine_MmapAudioOutput_nMmapGetPlaybackPosition(JNIEnv* env, jobject thiz, jlong handle) {
    return handle ? (jlong)((MmapStream*)handle)->getPosition() : 0;
}
JNIEXPORT jint JNICALL Java_com_beatraxus_app_engine_MmapAudioOutput_nMmapGetBufferFrames(JNIEnv* env, jobject thiz, jlong handle) {
    return handle ? ((MmapStream*)handle)->getBufferSize() : 0;
}
JNIEXPORT jint JNICALL Java_com_beatraxus_app_engine_MmapAudioOutput_nMmapGetLatencyMs(JNIEnv* env, jobject thiz, jlong handle) {
    return handle ? ((MmapStream*)handle)->getLatency() : 0;
}
JNIEXPORT jint JNICALL Java_com_beatraxus_app_engine_MmapAudioOutput_nMmapGetXRunCount(JNIEnv* env, jobject thiz, jlong handle) {
    return handle ? ((MmapStream*)handle)->getXRunCount() : 0;
}
JNIEXPORT jint JNICALL Java_com_beatraxus_app_engine_MmapAudioOutput_nMmapGetSampleRate(JNIEnv* env, jobject thiz, jlong handle) {
    return handle ? ((MmapStream*)handle)->getSampleRate() : 48000;
}
JNIEXPORT void JNICALL Java_com_beatraxus_app_engine_MmapAudioOutput_nMmapSetBufferConfig(JNIEnv* env, jobject thiz, jlong handle, jint bufferFrames, jint bufferCount, jint postFadeFrames) {
    if (handle) ((MmapStream*)handle)->setBufferConfig(bufferFrames, bufferCount, postFadeFrames);
}
}
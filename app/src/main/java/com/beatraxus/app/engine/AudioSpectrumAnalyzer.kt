package com.beatraxus.app.engine

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import com.beatraxus.app.model.Song
import com.beatraxus.app.model.SongSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * AudioSpectrumAnalyzer
 * =====================
 *
 * Single source of truth for the Music Detail Inspector's "SPECTROGRAM" +
 * "OVERALL QUALITY" cards: decodes a track (local OR cloud, ANY codec) once,
 * builds a waveform envelope + spectrogram, and classifies whether the file is
 * *genuinely* lossless or a lossy source repackaged/upsampled into a lossless
 * container — then exposes a color-coded badge for the spectrogram's top-right
 * corner.
 *
 * --------------------------------------------------------------------------
 * WHY THIS FILE EXISTS (bugs it fixes vs. the old WaveformExtractor + guards)
 * --------------------------------------------------------------------------
 * 1. Local ALAC (and DSD/WAV-variant) files never showed waveform/spectrogram
 *    detail. The old `WaveformExtractor.extract()` called
 *    `MediaCodec.createDecoderByType(mime)` directly on whatever mime
 *    MediaExtractor reported. Most Android builds ship NO software/hardware
 *    ALAC decoder, so `createDecoderByType("audio/alac")` throws (or silently
 *    fails to produce output); the exception was swallowed by the outer
 *    try/catch in `getOrExtract`, so the card just spun forever with no error.
 *    The app already solved this exact problem for *playback* — `DecoderFactory`
 *    routes ALAC/WAV/DSD/Dolby to `FfmpegAlacDecoder`. This analyzer reuses
 *    that SAME decoder factory instead of a second, weaker, raw-MediaCodec
 *    pipeline, so analysis now succeeds for every format playback succeeds for
 *    — local or cloud.
 *
 * 2. `NativeDsp.extractFeatures()` explicitly skips every ALAC file
 *    ("Skipping feature extraction for ALAC to avoid native crash") and every
 *    non-local (cloud) song via `AiAnalysisEngine.analyzeSong`'s
 *    `if (song.source != SongSource.LOCAL) return null` guard. That means
 *    "Overall Quality" silently stayed on "Analyzing…" forever for local ALAC
 *    AND for every single cloud song regardless of format. This analyzer
 *    replaces that native/JNI path for the Inspector screen with a pure-Kotlin
 *    decode (through DecoderFactory) so quality scoring works uniformly.
 *
 * 3. There was no concept of "is this container's content actually the
 *    resolution it claims?" — a 128kbps MP3 re-encoded to FLAC, or a 16-bit
 *    FLAC zero-padded to "24-bit", both reported as 100% lossless. This file
 *    adds `LosslessAuthenticity` detection (spectral cutoff + bit-depth LSB
 *    entropy) so the badge can tell genuine hi-res/lossless apart from a fake.
 */
internal class AudioSpectrumAnalyzer(
    private val context: Context,
    private val decoderFactory: DecoderFactory
) {
    // ------------------------------------------------------------------
    // Public result types
    // ------------------------------------------------------------------

    enum class LosslessAuthenticity {
        /** Full-bandwidth content, likely original master. (90-100% confidence) */
        ORIGINAL_LOSSLESS,
        /** High bandwidth with minor roll-off or artifacts; likely genuine. (70-89% confidence) */
        LIKELY_LOSSLESS,
        /** Significant band-limiting or suspicious noise floor detected. (40-69% confidence) */
        POSSIBLY_UPSCALED,
        /** Obvious brick-wall filtering or zero-padded bits detected. (0-39% confidence) */
        DEFINITELY_UPSCALED,
        /** The file itself is a lossy format (MP3, AAC, OGG...) so "lossless" does not apply. */
        LOSSY_FORMAT,
        /** Too short / too quiet to judge reliably. */
        INCONCLUSIVE
    }

    /** What the batch "Lossless audio check" keeps per song: the verdict and the detected cutoff (Hz, 0 = unknown). */
    data class QuickCheck(val authenticity: LosslessAuthenticity, val cutoffHz: Int)

    data class SpectrumAnalysisResult(
        val minPeaks: FloatArray,
        val maxPeaks: FloatArray,
        val spectrogramFrames: Array<FloatArray>, // SPECTROGRAM_BUCKETS magnitudes per frame, 0-1
        val durationMs: Long,
        val sampleRateHz: Int,
        val bitDepth: Int,
        val authenticity: LosslessAuthenticity,
        val confidenceScore: Int,        // 0-100 weighted confidence
        val spectralCutoffHz: Int,       // detected high-frequency rolloff point
        val nyquistHz: Int,              // sampleRateHz / 2, for comparison in the UI
        val bitDepthLooksPadded: Boolean, // true if the declared bit depth's low bits are silent/constant
        val edgeDropDb: Double = 0.0,     // size of the brick-wall step (dB) at [spectralCutoffHz]
        val hasBrickWall: Boolean = false,
        val bandwidthHz: Int = 0,         // highest frequency still within 70 dB of the mid-band level
        val analyzedSeconds: Int = 0,
        val reasons: List<String> = emptyList()
    ) {
        /** Badge color based on tier: Green for original, Amber for likely, Gray for fake. */
        fun badgeColor(): Color = when (authenticity) {
            LosslessAuthenticity.ORIGINAL_LOSSLESS -> Color(0xFF43E97B) // Green
            LosslessAuthenticity.LIKELY_LOSSLESS -> Color(0xFF43E97B)   // Green (still considered "good")
            LosslessAuthenticity.POSSIBLY_UPSCALED -> Color(0xFFFFB03B) // Amber/Orange
            LosslessAuthenticity.DEFINITELY_UPSCALED -> Color(0xFFFF6B6B) // Red
            LosslessAuthenticity.LOSSY_FORMAT -> Color(0xFF9AA3AF)      // Gray
            LosslessAuthenticity.INCONCLUSIVE -> Color(0xFF9AA3AF)      // Gray
        }

        fun badgeLabel(): String = when (authenticity) {
            LosslessAuthenticity.ORIGINAL_LOSSLESS -> "NO LOSSY CUTOFF"
            LosslessAuthenticity.LIKELY_LOSSLESS -> "LIKELY LOSSLESS"
            LosslessAuthenticity.POSSIBLY_UPSCALED -> "POSSIBLY UPSCALED"
            LosslessAuthenticity.DEFINITELY_UPSCALED -> "UPSCALED / FAKE"
            LosslessAuthenticity.LOSSY_FORMAT -> "LOSSY FORMAT"
            LosslessAuthenticity.INCONCLUSIVE -> "NOT ENOUGH DATA"
        }

        /** Detail text showing the score and detected cutoff. */
        fun badgeSubtitle(): String = when (authenticity) {
            LosslessAuthenticity.LOSSY_FORMAT, LosslessAuthenticity.INCONCLUSIVE ->
                "\u2248${"%.1f".format(spectralCutoffHz / 1000.0)}kHz"
            else -> "${confidenceScore}% \u00b7 \u2248${"%.1f".format(spectralCutoffHz / 1000.0)}kHz"
        }
    }

    // ------------------------------------------------------------------
    // Public API
    // ------------------------------------------------------------------

    /** Cached, coroutine-safe entry point — call this from the Inspector screen. */
    suspend fun getOrAnalyze(song: Song): SpectrumAnalysisResult? = withContext(Dispatchers.IO) {
        val cache = cacheFile(context, song)
        readCache(cache)?.let { return@withContext it }

        val result = try {
            analyze(song)
        } catch (t: Throwable) {
            android.util.Log.e(TAG, "Spectrum analysis crash prevented for ${song.title}", t)
            null
        }
        if (result != null) {
            try {
                writeCache(cache, result)
            } catch (e: Exception) {
                android.util.Log.e(TAG, "Failed to cache spectrum analysis for ${song.title}", e)
            }
        }
        result
    }

    /**
     * Verdict-only entry for the batch "Lossless audio check" in Library settings. Uses the Inspector's cached result
     * when there is one, otherwise runs the same analysis but does NOT write the (large) spectrogram cache, so
     * checking thousands of songs does not fill the device. Returns null when decoding failed.
     */
    suspend fun quickAuthenticity(song: Song): LosslessAuthenticity? = quickCheck(song)?.authenticity

    /** Same as [quickAuthenticity], but also returns the detected spectral cutoff so the check report can list it. */
    suspend fun quickCheck(song: Song): QuickCheck? = withContext(Dispatchers.IO) {
        readCache(cacheFile(context, song))?.let { return@withContext QuickCheck(it.authenticity, it.spectralCutoffHz) }
        try {
            analyze(song, quick = true)?.let { QuickCheck(it.authenticity, it.spectralCutoffHz) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (t: Throwable) {
            android.util.Log.e(TAG, "Quick check failed for ${song.title}", t)
            null
        }
    }

    /** Decodes the track once (via the SAME DecoderFactory playback uses — this is what
     *  fixes local ALAC / DSD / cloud-any-format) and derives the waveform, spectrogram,
     *  and lossless-authenticity signals from the decoded PCM. */
    private suspend fun analyze(song: Song, quick: Boolean = false): SpectrumAnalysisResult? {
        val decoder = decoderFactory.create(song)
        // Quick (batch lossless check) mode: the verdict only needs the long-term spectrum, so decode one
        // QUICK_ANALYSIS_SECONDS window from inside the song (intros are often quiet / band-limited) instead of
        // the whole track, and skip the waveform + spectrogram picture entirely.
        val durationSec = if (song.durationMs > 0) song.durationMs / 1000.0 else 0.0
        val startMs = if (quick && durationSec > QUICK_ANALYSIS_SECONDS + 20) {
            min((durationSec * 0.25 * 1000).toLong(), ((durationSec - QUICK_ANALYSIS_SECONDS) * 1000).toLong())
        } else 0L
        val analysisSec = when {
            durationSec <= 0 -> 0.0
            quick -> min(durationSec - startMs / 1000.0, QUICK_ANALYSIS_SECONDS.toDouble())
            else -> min(durationSec, MAX_ANALYSIS_SECONDS.toDouble())
        }
        val sink = AnalysisSink(
            declaredBitDepth = song.bitDepth.takeIf { it > 0 } ?: 16,
            analysisSec = analysisSec,
            quick = quick
        )

        val control = object : DecoderControl {
            @Volatile private var active = true
            override fun isActive(): Boolean = active && sink.framesCollected() < sink.maxFrames()
            override fun isSeekPending(): Boolean = false
            override fun consumePendingSeekMs(): Long? = null
            override fun setSeekListener(listener: () -> Unit) {}
            override fun notifySeek(positionMs: Long) {}
            override fun logDebug(message: String) {}
            override fun logWarn(message: String) { android.util.Log.w(TAG, message) }
            fun stop() { active = false }
        }

        val request = PlaybackRequest(song = song, startPositionMs = startMs)
        try {
            decoder.decode(request, sink, control)
        } catch (t: Throwable) {
            android.util.Log.e(TAG, "Decode failed during analysis for ${song.title}", t)
            if (!sink.hasAnyData()) return null
        }

        if (!sink.hasAnyData()) return null
        return sink.buildResult(song)
    }

    // ------------------------------------------------------------------
    // Streaming sink: consumes decoded PCM, builds envelope + spectrogram +
    // authenticity signals incrementally so we never hold the whole track in RAM.
    // ------------------------------------------------------------------
    private inner class AnalysisSink(
        private val declaredBitDepth: Int,
        /** Seconds of audio this run will cover (0 = unknown duration). */
        private val analysisSec: Double,
        /** Batch check: verdict only, no waveform / spectrogram picture. */
        private val quick: Boolean
    ) : DecoderSink {
        private var sampleRate = 44100
        private var channels = 2

        private val minPeaks = ArrayList<Float>(ENVELOPE_POINTS + 8)
        private val maxPeaks = ArrayList<Float>(ENVELOPE_POINTS + 8)
        private var bucketMin = 0f
        private var bucketMax = 0f
        private var bucketCount = 0L
        private var samplesPerEnvelopeBucket = 4096L
        private var totalMonoSamplesSeen = 0L

        private val fftBuffer = FloatArray(SPECTROGRAM_FFT_SIZE)
        private var fftFill = 0
        private val spectrogramFrames = ArrayList<FloatArray>()
        private var frameCounter = 0
        private var frameStride = 1
        /** Only every [fftStride]-th frame is FFT'd for the average spectrum (at most MAX_FFT_FRAMES per song):
         *  the long-term average does not get more accurate from 6000 frames than from 1200, but it costs 5x. */
        private var fftStride = 1
        private val frameFft = FrameFft(SPECTROGRAM_FFT_SIZE)

        // Average linear power per FFT bin (dBFS-normalised) over all non-silent frames.
        private val binPower = DoubleArray(SPECTRUM_BINS)
        private val framePower = DoubleArray(SPECTRUM_BINS)
        private var activeFrames = 0

        // Bit-depth authenticity: histogram of the lowest byte of each sample once
        // rescaled to the declared bit depth. A genuine 24-bit source has a roughly
        // uniform/noisy low byte; a 16-bit source zero-padded to 24-bit has a low byte
        // that is (almost) always 0.
        // (Replaced the low-byte histogram, which depended on the exact float->int scale the decoder used and
        // missed padded 16-bit files on loud masters.) Now: how many non-zero samples lie exactly on the
        // 16-bit grid, regardless of 24-bit scaling.
        private var gridSamples = 0L
        private var gridHits = 0L

        private var framesCollected = 0L
        private var maxFrames = FALLBACK_ANALYSIS_FRAMES
        fun framesCollected() = framesCollected
        fun maxFrames() = maxFrames

        fun hasAnyData(): Boolean = spectrogramFrames.isNotEmpty() || maxPeaks.isNotEmpty() || framesCollected > 0

        override suspend fun configure(format: PcmAudioFormat) {
            sampleRate = format.sampleRate.takeIf { it > 0 } ?: sampleRate
            channels = format.channels.takeIf { it > 0 } ?: channels

            // Size everything from the REAL analysed length (capped), so the 200 spectrogram columns and
            // the ~500 envelope points span the whole analysed audio instead of just its first ~93 s.
            if (analysisSec > 0) {
                val totalFrames = max(1L, (analysisSec * sampleRate / SPECTROGRAM_FFT_SIZE).toLong())
                maxFrames = totalFrames + 2 // small slack for rounding in the reported duration
                frameStride = max(1, ((totalFrames + SPECTROGRAM_MAX_FRAMES - 1) / SPECTROGRAM_MAX_FRAMES).toInt())
                samplesPerEnvelopeBucket = max(1L, (analysisSec * sampleRate).toLong() / ENVELOPE_POINTS)
            } else {
                maxFrames = if (quick) QUICK_FALLBACK_FRAMES else FALLBACK_ANALYSIS_FRAMES
                frameStride = max(1, (maxFrames / SPECTROGRAM_MAX_FRAMES).toInt())
                samplesPerEnvelopeBucket = 4096L
            }
            fftStride = max(1, ((maxFrames + MAX_FFT_FRAMES - 1) / MAX_FFT_FRAMES).toInt())
        }

        override suspend fun write(data: FloatArray, sampleCount: Int) {
            var i = 0
            while (i < sampleCount) {
                var mono = 0f
                var ch = 0
                var firstChannelSample = 0f
                while (ch < channels && i < sampleCount) {
                    val s = data[i]
                    mono += s
                    if (ch == 0) firstChannelSample = s
                    i++
                    ch++
                }
                mono /= channels
                totalMonoSamplesSeen++

                // Envelope (not needed for the batch verdict)
                if (!quick) {
                    if (mono < bucketMin) bucketMin = mono
                    if (mono > bucketMax) bucketMax = mono
                    bucketCount++
                    if (bucketCount >= samplesPerEnvelopeBucket) {
                        minPeaks.add(bucketMin); maxPeaks.add(bucketMax)
                        bucketMin = 0f; bucketMax = 0f; bucketCount = 0
                    }
                }

                // Bit-depth authenticity sampling (sparse — every 8th sample is plenty)
                if (totalMonoSamplesSeen % 8L == 0L) {
                    val onGrid = onSixteenBitGrid(firstChannelSample)
                    if (onGrid != null) { gridSamples++; if (onGrid) gridHits++ }
                }

                // Spectrogram / cutoff FFT feed
                fftBuffer[fftFill] = mono
                fftFill++
                if (fftFill >= SPECTROGRAM_FFT_SIZE) {
                    fftFill = 0
                    val wantColumn = !quick && frameCounter % frameStride == 0 &&
                        spectrogramFrames.size < SPECTROGRAM_MAX_FRAMES
                    val wantAverage = frameCounter % fftStride == 0
                    if (wantColumn || wantAverage) {
                        frameFft.transform(fftBuffer)
                        if (wantAverage) {
                            // Skip near-silent frames (intros, gaps) so they can't fake a "cutoff".
                            var sumSq = 0.0
                            for (v in fftBuffer) sumSq += v.toDouble() * v
                            if (kotlin.math.sqrt(sumSq / fftBuffer.size) >= SILENCE_RMS) {
                                frameFft.power(framePower)
                                for (k in 0 until SPECTRUM_BINS) binPower[k] += framePower[k]
                                activeFrames++
                            }
                        }
                        if (wantColumn) spectrogramFrames.add(frameFft.buckets())
                    }
                    frameCounter++
                    framesCollected++
                }
            }
        }

        /** null = digital silence (sits on every grid, says nothing); else whether the sample is an exact
         *  16-bit value. Accepts the 1/32768 and 1/32767 decoder conventions. */
        private fun onSixteenBitGrid(sample: Float): Boolean? {
            val a = kotlin.math.abs(sample.toDouble())
            if (a < 1e-9) return null
            return isOnGrid(sample.toDouble(), 32768.0) || isOnGrid(sample.toDouble(), 32767.0)
        }

        fun buildResult(song: Song): SpectrumAnalysisResult {
            if (bucketCount > 0) { minPeaks.add(bucketMin); maxPeaks.add(bucketMax) }

            val nyquist = sampleRate / 2
            val bitDepthPadded = detectBitDepthPaddingGrid(gridHits, gridSamples, declaredBitDepth)
            val declaredLosslessCodec = isDeclaredLossless(song.format, song.durationMs, song.fileSizeBytes, song.bitrate)

            val avgPower = DoubleArray(SPECTRUM_BINS) { binPower[it] / kotlin.math.max(1, activeFrames) }
            val edge = findSpectralEdge(avgPower, nyquist)
            val seconds = (framesCollected * SPECTROGRAM_FFT_SIZE / kotlin.math.max(1, sampleRate)).toInt()
            val enoughData = activeFrames >= MIN_ACTIVE_FRAMES && edge.refDb > MIN_REF_DB

            val reasons = ArrayList<String>()
            val score: Int
            val authenticity: LosslessAuthenticity
            when {
                !declaredLosslessCodec -> {
                    score = 0
                    authenticity = LosslessAuthenticity.LOSSY_FORMAT
                    reasons += "${song.format.uppercase()} is a lossy format, so it cannot be original lossless."
                    if (edge.hasBrickWall) reasons += "Encoder low-pass found at ${"%.1f".format(edge.edgeHz / 1000.0)} kHz."
                }
                !enoughData -> {
                    score = 0
                    authenticity = LosslessAuthenticity.INCONCLUSIVE
                    reasons += "The track is too short or too quiet to analyse reliably."
                }
                else -> {
                    score = scoreAuthenticity(edge, nyquist, bitDepthPadded, reasons)
                    authenticity = when {
                        score >= 90 -> LosslessAuthenticity.ORIGINAL_LOSSLESS
                        score >= 70 -> LosslessAuthenticity.LIKELY_LOSSLESS
                        score >= 40 -> LosslessAuthenticity.POSSIBLY_UPSCALED
                        else -> LosslessAuthenticity.DEFINITELY_UPSCALED
                    }
                }
            }
            val shownCutoff = if (edge.hasBrickWall) edge.edgeHz else edge.bandwidthHz

            return SpectrumAnalysisResult(
                minPeaks = minPeaks.toFloatArray(),
                maxPeaks = maxPeaks.toFloatArray(),
                spectrogramFrames = spectrogramFrames.toTypedArray(),
                durationMs = song.durationMs,
                sampleRateHz = sampleRate,
                bitDepth = declaredBitDepth,
                authenticity = authenticity,
                confidenceScore = score,
                spectralCutoffHz = shownCutoff,
                nyquistHz = nyquist,
                bitDepthLooksPadded = bitDepthPadded,
                edgeDropDb = edge.dropDb,
                hasBrickWall = edge.hasBrickWall,
                bandwidthHz = edge.bandwidthHz,
                analyzedSeconds = seconds,
                reasons = reasons
            )
        }
    }

    // ------------------------------------------------------------------
    // Signal-detection helpers
    // ------------------------------------------------------------------

    companion object {
        private const val TAG = "AudioSpectrumAnalyzer"
        private const val ENVELOPE_POINTS = 500
        private const val SPECTROGRAM_FFT_SIZE = 2048
        private const val SPECTROGRAM_BUCKETS = 128
        private const val SPECTROGRAM_MAX_FRAMES = 200
        private const val SPECTRUM_BINS = SPECTROGRAM_FFT_SIZE / 2
        private const val SILENCE_RMS = 0.001      // -60 dBFS
        private const val MIN_ACTIVE_FRAMES = 20
        private const val MIN_REF_DB = -80.0       // mid-band level below this = practically silent
        private const val BRICK_WALL_DROP_DB = 18.0
        private const val WIDE_WALL_DROP_DB = 22.0
        /** Decode cap (seconds of audio) so a 3-hour file doesn't stall analysis. The old cap was a flat
         *  2000 FFT frames (~93 s at 44.1 kHz), which silently covered only the start of a normal song. */
        private const val MAX_ANALYSIS_SECONDS = 600
        private const val FALLBACK_ANALYSIS_FRAMES = 2000L // used only when the song's duration is unknown
        /** Upper bound of FFTs feeding the average spectrum per song (evenly spread across the analysed audio). */
        private const val MAX_FFT_FRAMES = 1200L
        /** Batch lossless check: seconds decoded per song (one window from inside the track). */
        private const val QUICK_ANALYSIS_SECONDS = 75
        private const val QUICK_FALLBACK_FRAMES = 1700L // ~80 s at 44.1 kHz, unknown duration

        /** Spectrogram colour range in ABSOLUTE dBFS (0 dB = full-scale sine). Previously every column was
         *  rescaled to its own loudest bucket, so a -70 dB passage looked as bright as a -6 dB one. */
        internal const val SPECTROGRAM_FLOOR_DB = -110.0
        internal const val SPECTROGRAM_CEIL_DB = -20.0

        /** A 16-bit source sits exactly on the 1/32768 grid; allow float rounding only. */
        private const val GRID_TOLERANCE_LSB16 = 0.01
        private const val GRID_PADDED_FRACTION = 0.90
        private const val GRID_MIN_SAMPLES = 2000L

        private val LOSSLESS_CODECS = setOf("FLAC", "ALAC", "WAV", "AIFF", "APE", "WV", "DSD", "DSF", "PCM")

        /**
         * True when the song's codec is lossless. A bare "m4a"/"mp4" format is ambiguous (ALAC or AAC), so it is
         * judged by size per minute and bitrate, the same guess playback routing and the library badges use.
         */
        internal fun isDeclaredLossless(songFormat: String, durationMs: Long, fileSizeBytes: Long, bitrate: Int): Boolean {
            val format = songFormat.uppercase()
            if (LOSSLESS_CODECS.any { format.contains(it) }) return true
            if (format != "M4A" && format != "MP4") return false
            val durationMin = durationMs / 60000.0
            val sizeMb = fileSizeBytes / (1024.0 * 1024.0)
            val likelyLossy = (durationMin > 0 && sizeMb / durationMin < 2.3) || bitrate in 1 until 400000
            return !likelyLossy
        }

        private const val WEIGHT_CUTOFF = 0.40
        private const val WEIGHT_SLOPE = 0.25
        private const val WEIGHT_NOISE = 0.15
        private const val WEIGHT_STABILITY = 0.10
        private const val WEIGHT_BIT_DEPTH = 0.10

        data class SpectralEdge(
            val edgeHz: Int,
            val dropDb: Double,
            val refDb: Double,
            val bandwidthHz: Int,
            val hasBrickWall: Boolean
        )

        /**
         * Finds the steepest low-pass "wall" in the long-term average spectrum.
         * [power] = average linear power per FFT bin (dBFS-normalised), 0..Nyquist.
         * Lossy encoders (MP3/AAC/OGG) and CD-rate -> hi-res upsampling leave a very steep
         * step (usually 30-60 dB inside a few hundred Hz); real recordings roll off gently.
         * The step is measured as: mean level of the 600 Hz below a frequency minus the mean
         * level of the 600 Hz above it, searched from 8 kHz up to just under Nyquist.
         */
        internal fun findSpectralEdge(power: DoubleArray, nyquistHz: Int): SpectralEdge {
            val bins = power.size
            val bw = nyquistHz.toDouble() / bins
            val db = DoubleArray(bins) { 10.0 * log10(power[it].coerceAtLeast(1e-20)) }

            // Smooth (moving average in dB, ~150 Hz) using prefix sums with clamped edges.
            val sw = (kotlin.math.max(3, (150.0 / bw).roundToInt())) or 1
            val half = sw / 2
            val s = DoubleArray(bins) { i ->
                var sum = 0.0
                for (k in i - half..i + half) sum += db[k.coerceIn(0, bins - 1)]
                sum / sw
            }
            val sp = DoubleArray(bins + 1)
            for (i in 0 until bins) sp[i + 1] = sp[i] + s[i]

            val lo = (500.0 / bw).toInt().coerceIn(0, bins - 2)
            val hi = kotlin.math.max(lo + 2, (kotlin.math.min(8000.0, nyquistHz * 0.5) / bw).toInt()).coerceAtMost(bins)
            val refBand = s.copyOfRange(lo, hi).sorted()
            val refDb = refBand[refBand.size / 2]

            var bandwidth = 0
            for (i in bins - 1 downTo 0) if (s[i] >= refDb - 70.0) { bandwidth = (i * bw).toInt(); break }

            // Pass 1: narrow 600 Hz windows catch the steep walls real encoders leave (>= 18 dB step).
            // Pass 2: 1.5 kHz windows catch the same low-pass when it is spread over several kHz (gentle
            // filters, resampler transition bands) and slipped under pass 1 as only ~15 dB per 600 Hz.
            val narrow = scanEdge(s, sp, bw, nyquistHz, 600.0)
            if (narrow != null && narrow.drop >= BRICK_WALL_DROP_DB) {
                return SpectralEdge(narrow.edgeHz, narrow.drop, refDb, bandwidth, true)
            }
            val wide = scanEdge(s, sp, bw, nyquistHz, 1500.0)
            if (wide != null && wide.drop >= WIDE_WALL_DROP_DB && wide.tailDrop >= WIDE_WALL_DROP_DB - 2.0) {
                return SpectralEdge(wide.edgeHz, wide.drop, refDb, bandwidth, true)
            }
            val fallback = narrow ?: return SpectralEdge(nyquistHz, 0.0, refDb, bandwidth, false)
            return SpectralEdge(fallback.edgeHz, fallback.drop, refDb, bandwidth, false)
        }

        private class EdgeScan(val edgeHz: Int, val drop: Double, val tailDrop: Double)

        /** Largest "mean level of the [wHz] below minus mean level of the [wHz] above" step from 8 kHz up to just
         *  under Nyquist. The reported edge is where the smoothed level crosses the middle of that step (the
         *  window centre is biased towards the top of a wide transition). [tailDrop] = how far the level from the
         *  edge's upper window to Nyquist stays below the level beneath the edge (a real low-pass doesn't recover). */
        private fun scanEdge(s: DoubleArray, sp: DoubleArray, bw: Double, nyquistHz: Int, wHz: Double): EdgeScan? {
            val bins = s.size
            val w = kotlin.math.max(4, (wHz / bw).roundToInt())
            val start = (8000.0 / bw).toInt()
            val end = (nyquistHz * 0.985 / bw).toInt() - w
            if (end <= start + w) return null
            var best = -1e9
            var bestIdx = -1
            for (i in (start + w) until end) {
                val below = (sp[i] - sp[i - w]) / w
                val above = (sp[i + w] - sp[i]) / w
                val d = below - above
                if (d > best) { best = d; bestIdx = i }
            }
            if (bestIdx < 0) return null
            val below = (sp[bestIdx] - sp[bestIdx - w]) / w
            val above = (sp[bestIdx + w] - sp[bestIdx]) / w
            val mid = (below + above) / 2.0
            var edgeIdx = bestIdx
            for (k in (bestIdx - w)..(bestIdx + w)) {
                if (k in 1 until bins && s[k] <= mid) { edgeIdx = k; break }
            }
            val tailEnd = kotlin.math.min(bins, (nyquistHz * 0.985 / bw).toInt())
            val tailStart = kotlin.math.min(tailEnd - 1, bestIdx + w)
            val tail = if (tailEnd > tailStart) (sp[tailEnd] - sp[tailStart]) / (tailEnd - tailStart) else above
            return EdgeScan((edgeIdx * bw).roundToInt(), best, below - tail)
        }

        /** 0-100 "how likely is this a genuine, un-processed lossless file" from the spectrum + bit depth. */
        internal fun scoreAuthenticity(
            edge: SpectralEdge,
            nyquistHz: Int,
            bitDepthPadded: Boolean,
            reasons: MutableList<String>
        ): Int {
            val e = edge.edgeHz
            val ek = "%.1f".format(e / 1000.0)
            var score: Int
            if (!edge.hasBrickWall) {
                score = 95
                reasons += "No artificial low-pass: the spectrum rolls off naturally up to ${"%.1f".format(edge.bandwidthHz / 1000.0)} kHz. " +
                    "This cannot prove the file is original: lossy encodes above roughly 160 kbps may show no cutoff at all."
            } else if (nyquistHz > 24000) {
                // Hi-res container: genuine masters keep content well above CD bandwidth.
                score = when {
                    e < 27000 -> 15
                    e < 32000 -> 60
                    else -> 95
                }
                reasons += when {
                    e < 27000 -> "Hi-res file but content stops at $ek kHz: upsampled from CD-quality (44.1/48 kHz) or a lossy source."
                    e < 32000 -> "Content stops at $ek kHz inside a hi-res container: possibly upsampled."
                    else -> "Content extends to $ek kHz, beyond CD bandwidth."
                }
            } else {
                score = when {
                    e < 17000 -> 8
                    e < 19000 -> 22
                    e < 20000 -> 38
                    e < 20600 -> 60
                    e < 21000 -> 80
                    else -> 88
                }
                reasons += when {
                    e < 19000 -> "Hard cut-off at $ek kHz (${"%.0f".format(edge.dropDb)} dB step): typical of an MP3/AAC/OGG that was converted to lossless."
                    e < 20600 -> "Hard cut-off at $ek kHz (${"%.0f".format(edge.dropDb)} dB step): matches a 256-320 kbps lossy encode, but some CD masters use a 20 kHz filter too."
                    else -> "Slight low-pass at $ek kHz, normal for CD-rate masters."
                }
            }
            if (bitDepthPadded) {
                score = kotlin.math.min(score, 40)
                reasons += "The lowest bits are unused: the file is padded from a lower bit depth (fake hi-res)."
            }
            return score
        }

        data class CutoffMetrics(
            val cutoffHz: Int,
            val slopeDbOct: Double,
            val hfNoiseFloorDb: Double
        )

        /** Comprehensive spectral analysis: finds the cutoff, the steepness of the
         *  drop, and the noise floor level above the cutoff. */
        internal fun analyzeSpectralRollOff(accum: DoubleArray, frameCount: Int, nyquistHz: Int): CutoffMetrics {
            if (frameCount <= 0) return CutoffMetrics(nyquistHz, 0.0, -100.0)
            val buckets = accum.size
            val avg = DoubleArray(buckets) { accum[it] / frameCount }
            val hzPerBucket = nyquistHz.toDouble() / buckets

            // 1. Find Reference Level (median of 0-12kHz range)
            val refLimit = (12000.0 / hzPerBucket).toInt().coerceIn(1, buckets)
            val refBand = avg.copyOfRange(0, refLimit).sortedDescending()
            val refLevel = if (refBand.isNotEmpty()) refBand[refBand.size / 2] else 1e-6

            // 2. Find Cutoff (-30dB point)
            var cutoffBucket = buckets - 1
            for (b in buckets - 1 downTo 1) {
                val db = 20.0 * log10((avg[b] / refLevel).coerceAtLeast(1e-9))
                if (db > -30.0) { cutoffBucket = b; break }
            }

            // 3. Calculate Slope (dB/octave) just before cutoff
            val octRange = 0.1 // analyze 1/10th of an octave
            val startBucket = (cutoffBucket * (1.0 - octRange)).toInt().coerceAtLeast(0)
            val dbStart = 20.0 * log10((avg[startBucket] / refLevel).coerceAtLeast(1e-9))
            val dbEnd = 20.0 * log10((avg[cutoffBucket] / refLevel).coerceAtLeast(1e-9))
            // This is a simplified slope; in practice, brick-walls are >60dB/oct
            val slope = (dbStart - dbEnd) / octRange 

            // 4. Measure Noise Floor above cutoff
            var noiseFloorSum = 0.0
            var noiseFloorCount = 0
            for (b in cutoffBucket + 1 until buckets) {
                noiseFloorSum += avg[b]
                noiseFloorCount++
            }
            val avgNoise = if (noiseFloorCount > 0) noiseFloorSum / noiseFloorCount else 1e-9
            val noiseDb = 20.0 * log10((avgNoise / refLevel).coerceAtLeast(1e-9))

            return CutoffMetrics((cutoffBucket * hzPerBucket).roundToInt(), slope, noiseDb)
        }

        /** Backward compatibility for unit tests: returns only the cutoff frequency. */
        internal fun detectSpectralCutoff(accum: DoubleArray, frameCount: Int, nyquistHz: Int): Int {
            return analyzeSpectralRollOff(accum, frameCount, nyquistHz).cutoffHz
        }

        /** Backward compatibility for unit tests: determines if a cutoff is suspicious
         *  for a given container bandwidth. */
        internal fun isSuspiciousCutoff(cutoffHz: Int, nyquistHz: Int): Boolean {
            if (nyquistHz <= 24000) { // Only check standard 44.1/48kHz containers
                val ratio = cutoffHz.toDouble() / nyquistHz
                return ratio < 0.92
            }
            return false
        }

        internal fun computeTemporalStability(cutoffs: List<Int>, avgCutoff: Int): Double {
            if (cutoffs.isEmpty()) return 1.0
            var variance = 0.0
            for (c in cutoffs) variance += kotlin.math.abs(c - avgCutoff)
            val meanVar = variance / cutoffs.size
            // High stability (low variance) is actually SUSPICIOUS for lossy filters,
            // but natural roll-offs are also stable. We use this to distinguish
            // "clean" filters from "noisy" original content.
            // 0 = perfectly stable, 1 = wildly unstable
            return (meanVar / 2000.0).coerceIn(0.0, 1.0)
        }

        internal fun computeConfidenceScore(
            cutoffHz: Int,
            nyquistHz: Int,
            slopeDbOct: Double,
            noiseFloorDb: Double,
            temporalStability: Double,
            bitDepthPadded: Boolean,
            hfRatio: Double
        ): Int {
            // Cutoff Score: 100 if >20kHz, scales down to 0 at 15kHz
            val cutoffScore = ((cutoffHz - 15000.0) / (min(nyquistHz, 21000) - 15000.0))
                .coerceIn(0.0, 1.0) * 100.0

            // Slope Score: Natural roll-offs are gentle (<20dB/oct).
            // Brick-walls are >60dB/oct.
            val slopeScore = (1.0 - (slopeDbOct - 10.0) / 50.0).coerceIn(0.0, 1.0) * 100.0

            // Noise Score: -40dB to -70dB is good (analog noise).
            // -90dB or lower is likely a digital silence/filter.
            val noiseScore = ((noiseFloorDb + 90.0) / 40.0).coerceIn(0.0, 1.0) * 100.0

            // Stability: 100 if it wavers (genuine), 50 if perfectly static (clean filter).
            val stabilityScore = 50.0 + (temporalStability * 50.0)

            // Bit-depth: 100 if not padded, 0 if padded.
            val bitDepthScore = if (bitDepthPadded) 0.0 else 100.0

            // HF Energy ratio: hi-res recordings usually have >0.1% energy above 15kHz.
            // Brick-walls have near 0%.
            val hfScore = (hfRatio * 1000.0).coerceIn(0.0, 1.0) * 100.0

            val total = (cutoffScore * WEIGHT_CUTOFF) +
                        (slopeScore * WEIGHT_SLOPE) +
                        (noiseScore * WEIGHT_NOISE) +
                        (stabilityScore * WEIGHT_STABILITY) +
                        (bitDepthScore * WEIGHT_BIT_DEPTH * 0.5) + // reducing bit depth weight slightly to fit HF
                        (hfScore * 0.05)
            
            return total.roundToInt().coerceIn(0, 100)
        }

        /** A genuinely 24-bit (or deeper) source has dithered/noisy low-order bits; a
         *  16-bit source zero-padded to "24-bit" has a low byte that is overwhelmingly
         *  one value (typically 0). We flag padding when >85% of sampled low bytes are
         *  the single most common value. Only meaningful when the declared bit depth is
         *  >16; 16-bit-declared files are trivially "not padded" by definition. */
        internal fun detectBitDepthPadding(histogram: IntArray, totalSamples: Long, declaredBitDepth: Int): Boolean {
            if (declaredBitDepth <= 16 || totalSamples < 2000) return false
            val peak = histogram.maxOrNull() ?: return false
            val dominance = peak.toDouble() / totalSamples.toDouble()
            return dominance > 0.85
        }

        internal fun isOnGrid(sample: Double, scale: Double): Boolean {
            val v = sample * scale
            return kotlin.math.abs(v - Math.rint(v)) <= GRID_TOLERANCE_LSB16
        }

        /** Padded when (nearly) every non-silent sample is an exact 16-bit value although the file claims more
         *  than 16 bits. Independent of how the decoder scaled the samples, and works on loud masters. A genuine
         *  24-bit file has a noise floor of many LSBs, so only ~2% of its samples fall on the 16-bit grid by chance. */
        internal fun detectBitDepthPaddingGrid(hits: Long, total: Long, declaredBitDepth: Int): Boolean {
            if (declaredBitDepth <= 16 || total < GRID_MIN_SAMPLES) return false
            return hits.toDouble() / total.toDouble() >= GRID_PADDED_FRACTION
        }

        /** Windowed FFT -> 128-bucket log-magnitude spectrum, 0-1 normalized. Identical
         *  algorithm/constants to the previous WaveformExtractor so cached spectrogram
         *  visuals look the same to users. */
        internal fun computeSpectrogramFrame(buffer: FloatArray, sampleRate: Int, powerOut: DoubleArray? = null): FloatArray {
            val f = FrameFft(buffer.size)
            f.transform(buffer)
            if (powerOut != null) f.power(powerOut)
            return f.buckets()
        }

        /**
         * Reusable FFT for one analysis run: Hann window, bit-reversal and twiddle tables are built once and the
         * work buffers are reused, so a frame costs no allocations and no cos()/sin() calls. (The old path
         * allocated two 2048-double arrays and computed 2048 cosines for EVERY frame — thousands per song.)
         * Same maths / scaling as before, so spectrogram colours and verdicts are unchanged.
         */
        internal class FrameFft(private val n: Int) {
            private val window = DoubleArray(n) { 0.5 * (1.0 - cos(2.0 * PI * it / (n - 1))) }
            private val cosT = DoubleArray(n / 2) { cos(-2.0 * PI * it / n) }
            private val sinT = DoubleArray(n / 2) { sin(-2.0 * PI * it / n) }
            private val rev = IntArray(n).also { r ->
                var j = 0
                for (i in 1 until n) {
                    var bit = n shr 1
                    while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
                    j = j or bit
                    r[i] = j
                }
            }
            private val real = DoubleArray(n)
            private val imag = DoubleArray(n)

            fun transform(buffer: FloatArray) {
                for (i in 0 until n) { real[rev[i]] = buffer[i] * window[i]; imag[i] = 0.0 }
                var len = 2
                while (len <= n) {
                    val half = len shr 1
                    val step = n / len
                    var i = 0
                    while (i < n) {
                        var t = 0
                        for (k in 0 until half) {
                            val wr = cosT[t]; val wi = sinT[t]
                            val a = i + k; val b = a + half
                            val vR = real[b] * wr - imag[b] * wi
                            val vI = real[b] * wi + imag[b] * wr
                            val uR = real[a]; val uI = imag[a]
                            real[a] = uR + vR; imag[a] = uI + vI
                            real[b] = uR - vR; imag[b] = uI - vI
                            t += step
                        }
                        i += len
                    }
                    len = len shl 1
                }
            }

            /** dBFS-normalised power per bin (full-scale sine under a Hann window peaks at |X| = N/4). */
            fun power(out: DoubleArray) {
                val norm = (n / 4.0) * (n / 4.0)
                for (i in 0 until min(n / 2, out.size)) out[i] = (real[i] * real[i] + imag[i] * imag[i]) / norm
            }

            /** SPECTROGRAM_BUCKETS absolute-dBFS column, 0-1. */
            fun buckets(): FloatArray {
                val half = n / 2
                val binsPerBucket = max(1, half / SPECTROGRAM_BUCKETS)
                val refMag = n / 4.0
                val out = FloatArray(SPECTROGRAM_BUCKETS)
                val span = SPECTROGRAM_CEIL_DB - SPECTROGRAM_FLOOR_DB
                for (b in 0 until SPECTROGRAM_BUCKETS) {
                    var sumPow = 0.0
                    var i = 0
                    while (i < binsPerBucket && (b * binsPerBucket + i) < half) {
                        val idx = b * binsPerBucket + i
                        sumPow += real[idx] * real[idx] + imag[idx] * imag[idx]
                        i++
                    }
                    val rms = kotlin.math.sqrt(sumPow / binsPerBucket) / refMag
                    val db = 20.0 * log10(rms.coerceAtLeast(1e-9))
                    out[b] = ((db - SPECTROGRAM_FLOOR_DB) / span).coerceIn(0.0, 1.0).toFloat()
                }
                return out
            }
        }

    }

    // ------------------------------------------------------------------
    // Disk cache (mirrors WaveformExtractor's convention, extended with the
    // new authenticity fields, keyed by song id).
    // ------------------------------------------------------------------

    private fun cacheFile(context: Context, song: Song): File {
        val dir = File(context.filesDir, "spectrum_analysis_cache").apply { mkdirs() }
        // Task 3: key on both ID and size for extra safety against file swaps/updates.
        return File(dir, "${song.id}_${song.fileSizeBytes}_v4.json")
    }

    private fun readCache(file: File): SpectrumAnalysisResult? = try {
        val json = JSONObject(file.readText())
        val minArr = json.getJSONArray("min")
        val maxArr = json.getJSONArray("max")
        val min = FloatArray(minArr.length()) { minArr.getDouble(it).toFloat() }
        val max = FloatArray(maxArr.length()) { maxArr.getDouble(it).toFloat() }
        val specArr = json.getJSONArray("spec")
        val spec = Array(specArr.length()) { i ->
            val row = specArr.getJSONArray(i)
            FloatArray(row.length()) { j -> row.getDouble(j).toFloat() }
        }
        SpectrumAnalysisResult(
            minPeaks = min,
            maxPeaks = max,
            spectrogramFrames = spec,
            durationMs = json.optLong("durationMs", 0L),
            sampleRateHz = json.optInt("sampleRateHz", 44100),
            bitDepth = json.optInt("bitDepth", 16),
            authenticity = LosslessAuthenticity.valueOf(json.optString("authenticity", "DEFINITELY_UPSCALED")),
            confidenceScore = json.optInt("confidenceScore", 0),
            spectralCutoffHz = json.optInt("spectralCutoffHz", 0),
            nyquistHz = json.optInt("nyquistHz", 22050),
            bitDepthLooksPadded = json.optBoolean("bitDepthLooksPadded", false),
            edgeDropDb = json.optDouble("edgeDropDb", 0.0),
            hasBrickWall = json.optBoolean("hasBrickWall", false),
            bandwidthHz = json.optInt("bandwidthHz", 0),
            analyzedSeconds = json.optInt("analyzedSeconds", 0),
            reasons = json.optJSONArray("reasons")?.let { a -> List(a.length()) { a.getString(it) } } ?: emptyList()
        )
    } catch (e: Exception) {
        null
    }

    private fun writeCache(file: File, data: SpectrumAnalysisResult) {
        val json = JSONObject()
        json.put("min", JSONArray(data.minPeaks.map { it.toDouble() }))
        json.put("max", JSONArray(data.maxPeaks.map { it.toDouble() }))
        json.put("spec", JSONArray(data.spectrogramFrames.map { row -> JSONArray(row.map { it.toDouble() }) }))
        json.put("durationMs", data.durationMs)
        json.put("sampleRateHz", data.sampleRateHz)
        json.put("bitDepth", data.bitDepth)
        json.put("authenticity", data.authenticity.name)
        json.put("confidenceScore", data.confidenceScore)
        json.put("spectralCutoffHz", data.spectralCutoffHz)
        json.put("nyquistHz", data.nyquistHz)
        json.put("bitDepthLooksPadded", data.bitDepthLooksPadded)
        json.put("edgeDropDb", data.edgeDropDb)
        json.put("hasBrickWall", data.hasBrickWall)
        json.put("bandwidthHz", data.bandwidthHz)
        json.put("analyzedSeconds", data.analyzedSeconds)
        json.put("reasons", JSONArray(data.reasons))
        file.writeText(json.toString())
    }
}

// ============================================================================
// UI: spectrogram canvas + top-right authenticity badge (drop-in replacement
// for MusicDetailInspectorScreen's SpectrogramCard body).
// ============================================================================

/** Thermal palette — identical stops to the existing Inspector screen so the
 *  heatmap look doesn't change, only the corner badge is new. */
private val thermalStops = listOf(
    0.00f to Color(0xFF07060B),
    0.20f to Color(0xFF2A2A8C),
    0.40f to Color(0xFF1E9BD7),
    0.60f to Color(0xFF29E17A),
    0.80f to Color(0xFFF6E24C),
    1.00f to Color(0xFFFF3B3B)
)

private fun thermalColor(mag: Float): Color {
    val stops = thermalStops
    val m = mag.coerceIn(0f, 1f)
    for (i in 0 until stops.size - 1) {
        val (p0, c0) = stops[i]
        val (p1, c1) = stops[i + 1]
        if (m in p0..p1) {
            val t = if (p1 > p0) (m - p0) / (p1 - p0) else 0f
            return Color(
                red = c0.red + (c1.red - c0.red) * t,
                green = c0.green + (c1.green - c0.green) * t,
                blue = c0.blue + (c1.blue - c0.blue) * t
            )
        }
    }
    return stops.last().second
}

/** 256 ready-made thermal colours (as ARGB ints), so painting a cell is one array lookup. */
private val thermalLut: IntArray by lazy {
    IntArray(256) { i -> thermalColor(i / 255f).toArgb() }
}

/**
 * The whole heatmap as one small bitmap (one pixel per time/frequency cell, lowest frequency at the bottom).
 * It is drawn as a single image. Drawing a rectangle per cell made the Inspector screen stutter while scrolling
 * past this card, because thousands of draw operations were replayed on every frame.
 */
private fun buildSpectrogramBitmap(frames: Array<FloatArray>): androidx.compose.ui.graphics.ImageBitmap? {
    val cols = frames.size
    val rows = frames.firstOrNull()?.size ?: return null
    if (cols == 0 || rows == 0) return null
    val lut = thermalLut
    val pixels = IntArray(cols * rows)
    for (c in 0 until cols) {
        val frame = frames[c]
        for (r in 0 until rows) {
            val mag = if (r < frame.size) frame[r] else 0f
            val idx = (mag.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
            pixels[(rows - 1 - r) * cols + c] = lut[idx]
        }
    }
    return android.graphics.Bitmap.createBitmap(pixels, cols, rows, android.graphics.Bitmap.Config.ARGB_8888)
        .asImageBitmap()
}

/** Top-right corner badge: "ORIGINAL LOSSLESS" in green when the spectrum/bit-depth
 *  analysis confirms genuine lossless content; gray (with a short reason) when the
 *  file is an upsampled/transcoded fake or a plain lossy format. */
@Composable
internal fun LosslessAuthenticityBadge(result: AudioSpectrumAnalyzer.SpectrumAnalysisResult) {
    val color = result.badgeColor()
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(color.copy(alpha = 0.15f))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = "${result.badgeLabel()} \u00b7 ${result.badgeSubtitle()}",
            color = color,
            fontSize = 7.5.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.3.sp,
            maxLines = 1
        )
    }
}

/** Full spectrogram canvas + corner badge, positioned exactly like the request:
 *  the lossless-authenticity text sits in the spectrogram's top-right corner. */
@Composable
internal fun SpectrogramAnalysisView(
    result: AudioSpectrumAnalyzer.SpectrumAnalysisResult?,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier.padding(horizontal = 4.dp, vertical = 2.dp)) {
        // Frequency measurements on the outside (left)
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(end = 6.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End
        ) {
            val nyquistK = (result?.nyquistHz ?: 22050) / 1000f
            fun label(f: Float) = "%.1fk".format(nyquistK * f).replace(".0k", "k")
            Text(label(1f), color = Color.White.copy(0.4f), fontSize = 8.sp)
            Text(label(0.75f), color = Color.White.copy(0.4f), fontSize = 8.sp)
            Text(label(0.5f), color = Color.White.copy(0.4f), fontSize = 8.sp)
            Text(label(0.25f), color = Color.White.copy(0.4f), fontSize = 8.sp)
            Text("0", color = Color.White.copy(0.4f), fontSize = 8.sp)
        }

        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            val frames = result?.spectrogramFrames
            if (result != null && frames != null && frames.isNotEmpty()) {
                val cutoffFraction = if (result.hasBrickWall && result.nyquistHz > 0)
                    (result.spectralCutoffHz.toFloat() / result.nyquistHz).coerceIn(0f, 1f) else null
                // Built once per result, off the draw path: scrolling only replays one image.
                val heatmap = remember(frames) { buildSpectrogramBitmap(frames) }
                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (heatmap != null) {
                        drawImage(
                            image = heatmap,
                            dstSize = androidx.compose.ui.unit.IntSize(
                                size.width.roundToInt().coerceAtLeast(1),
                                size.height.roundToInt().coerceAtLeast(1)
                            ),
                            filterQuality = androidx.compose.ui.graphics.FilterQuality.None
                        )
                    }
                    // Dashed line at the detected low-pass edge so the verdict can be checked by eye.
                    if (cutoffFraction != null) {
                        val y = size.height * (1f - cutoffFraction)
                        drawLine(
                            color = Color.White.copy(alpha = 0.85f),
                            start = Offset(0f, y), end = Offset(size.width, y),
                            strokeWidth = 1.5f,
                            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                        )
                    }
                }
                val coveredMs = result.analyzedSeconds * 1000L
                if (result.durationMs > 0 && coveredMs + 2000L < result.durationMs) {
                    Text(
                        "first ${result.analyzedSeconds / 60} min ${result.analyzedSeconds % 60} s shown",
                        color = Color.White.copy(0.55f), fontSize = 8.sp,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp)
                    )
                }
            }
        }
    }
}

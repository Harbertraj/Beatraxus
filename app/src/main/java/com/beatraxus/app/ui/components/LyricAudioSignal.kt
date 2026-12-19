package com.beatraxus.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.beatraxus.app.engine.AudioOutput
import com.beatraxus.app.engine.Radix2FFT
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Live numbers the lyric designs react to. Every value is Compose state, so reading one inside a
 * graphicsLayer or draw lambda only invalidates that layer; nothing recomposes per frame.
 *
 * - [bass], [mid], [high]: smoothed band energy, 0..1.
 * - [beat]: 1 on a detected kick, then decays towards 0 (a ready-made pulse).
 * - [pan]: stereo position of the sound, -1 (left) .. 1 (right).
 * - [band]: 16 log-spaced spectrum bands, read with [bandAt] (also 0..1).
 */
@Stable
class LyricSignal {
    val bass = mutableFloatStateOf(0f)
    val mid = mutableFloatStateOf(0f)
    val high = mutableFloatStateOf(0f)
    val beat = mutableFloatStateOf(0f)
    val pan = mutableFloatStateOf(0f)

    private val bands = FloatArray(BANDS)
    /** Bumped after every analysis frame so draw code that reads [bandAt] redraws. */
    val frame = mutableFloatStateOf(0f)

    /** 0..1 level of one spectrum band; [fraction] 0 = lowest band, 1 = highest. */
    fun bandAt(fraction: Float): Float {
        frame.floatValue // subscribe the caller's draw/layer scope to new frames
        val i = (fraction.coerceIn(0f, 1f) * (BANDS - 1)).toInt()
        return bands[i]
    }

    private val waveform = FloatArray(WAVE)

    /** Time-domain waveform -1..1 (about 4 ms wide in total), [fraction] 0..1 along the window (wraps). */
    fun waveAt(fraction: Float): Float {
        frame.floatValue
        val f = fraction - kotlin.math.floor(fraction)
        return waveform[(f * (WAVE - 1)).toInt().coerceIn(0, WAVE - 1)]
    }

    internal fun setWave(i: Int, v: Float) { waveform[i] = v }
    internal fun waveValue(i: Int): Float = waveform[i]

    internal fun setBand(i: Int, v: Float) { bands[i] = v }
    internal fun bandValue(i: Int): Float = bands[i]

    companion object { const val BANDS = 16; const val WAVE = 128 }
}

/** The signal for the lyric lines below, or null when the lyric designs should not react to audio. */
val LocalLyricSignal = compositionLocalOf<LyricSignal?> { null }

/**
 * Samples the PCM pipeline ~30 times a second (the same tap the DSP graph and the live level use, so it also works in
 * bit-perfect output) and publishes a [LyricSignal]. Sampling only runs while [enabled] and [isPlaying] are both true.
 */
@Composable
fun ProvideLyricSignal(
    enabled: Boolean,
    isPlaying: Boolean,
    captureLiveWindow: () -> AudioOutput.LiveCapture?,
    content: @Composable () -> Unit
) {
    val signal = remember { LyricSignal() }
    val playing by rememberUpdatedState(isPlaying)
    val capture by rememberUpdatedState(captureLiveWindow)

    if (enabled) {
        LaunchedEffect(Unit) {
            val n = FFT_SIZE
            val fft = Radix2FFT(n)
            val re = FloatArray(n)
            val im = FloatArray(n)
            val window = FloatArray(n) { (0.5 - 0.5 * kotlin.math.cos(2.0 * PI * it / (n - 1))).toFloat() }
            val edges = IntArray(LyricSignal.BANDS + 1) { b ->
                // Log spacing from bin 2 (~90 Hz at 44.1 kHz) up to bin 372 (~16 kHz).
                (2.0 * Math.pow(186.0, b.toDouble() / LyricSignal.BANDS)).toInt().coerceIn(2, n / 2 - 1)
            }
            var bass = 0f; var mid = 0f; var high = 0f; var beat = 0f; var pan = 0f
            var bassAvg = 0.1f
            var prevBass = 0f
            val fluxBuf = FloatArray(30)
            var fluxPos = 0
            var ceiling = 20f
            var sinceBeat = 0
            var waveCeil = 0.2f
            while (true) {
                if (!playing) {
                    bass *= 0.8f; mid *= 0.8f; high *= 0.8f; beat *= 0.8f; pan *= 0.9f
                    for (i in 0 until LyricSignal.BANDS) signal.setBand(i, signal.bandValue(i) * 0.8f)
                    publish(signal, bass, mid, high, beat, pan)
                    delay(if (bass > 0.003f) 33L else 200L)
                    continue
                }
                val cap = runCatching { capture() }.getOrNull()
                if (cap != null && cap.samples.isNotEmpty()) {
                    val ch = cap.channels.coerceAtLeast(1)
                    val frames = cap.samples.size / ch
                    if (frames > 0) {
                        val take = minOf(frames, n)
                        val first = frames - take
                        var sumL = 0.0
                        var sumR = 0.0
                        for (i in 0 until n) {
                            if (i < take) {
                                val f = first + i
                                val l = cap.samples[f * ch]
                                val r = if (ch > 1) cap.samples[f * ch + 1] else l
                                sumL += (l * l).toDouble()
                                sumR += (r * r).toDouble()
                                re[i] = (l + r) * 0.5f * window[i]
                            } else re[i] = 0f
                            im[i] = 0f
                        }
                        // Waveform for Waveform Ribbon: 128 block averages of the mono signal, auto-gained.
                        var wPeak = 0f
                        val block = max(1, take / LyricSignal.WAVE)
                        for (k in 0 until LyricSignal.WAVE) {
                            var a = 0f
                            val base = first + k * block
                            for (j in 0 until block) {
                                val f = (base + j).coerceAtMost(frames - 1)
                                val l = cap.samples[f * ch]
                                val r = if (ch > 1) cap.samples[f * ch + 1] else l
                                a += (l + r) * 0.5f
                            }
                            a /= block
                            signal.setWave(k, a)
                            if (abs(a) > wPeak) wPeak = abs(a)
                        }
                        waveCeil = max(wPeak, max(waveCeil * 0.99f, 0.05f))
                        for (k in 0 until LyricSignal.WAVE) signal.setWave(k, (signal.waveValue(k) / waveCeil).coerceIn(-1f, 1f))
                        fft.fft(re, im)

                        var peak = 0f
                        for (b in 0 until LyricSignal.BANDS) {
                            val lo = edges[b]
                            val hi = max(edges[b + 1], lo + 1)
                            var s = 0f
                            for (k in lo until hi) s += sqrt(re[k] * re[k] + im[k] * im[k])
                            val v = s / (hi - lo)
                            signal.setBand(b, v)
                            if (v > peak) peak = v
                        }
                        // Auto-gain so quiet and loud tracks both use the whole 0..1 range.
                        ceiling = max(peak, max(ceiling * 0.995f, 6f))
                        for (b in 0 until LyricSignal.BANDS) {
                            val v = Math.pow((signal.bandValue(b) / ceiling).toDouble(), 0.8).toFloat().coerceIn(0f, 1f)
                            signal.setBand(b, v)
                        }
                        fun avg(from: Int, to: Int): Float {
                            var s = 0f
                            for (b in from until to) s += signal.bandValue(b)
                            return s / (to - from)
                        }
                        val bNow = avg(0, 4)
                        val mNow = avg(4, 10)
                        val hNow = avg(10, LyricSignal.BANDS)
                        bass = if (bNow > bass) bass + (bNow - bass) * 0.7f else bass * 0.85f
                        mid = if (mNow > mid) mid + (mNow - mid) * 0.6f else mid * 0.88f
                        high = if (hNow > high) high + (hNow - high) * 0.6f else high * 0.88f

                        // Beat = a sudden rise of the bass (spectral flux) well above its own recent noise, while the
                        // bass is above its slow average. Follows 70 to 130 BPM kicks and ignores a held bass note.
                        val flux = max(0f, bNow - prevBass)
                        prevBass = bNow
                        fluxBuf[fluxPos] = flux
                        fluxPos = (fluxPos + 1) % fluxBuf.size
                        var fMean = 0f
                        for (v in fluxBuf) fMean += v
                        fMean /= fluxBuf.size
                        var fVar = 0f
                        for (v in fluxBuf) fVar += (v - fMean) * (v - fMean)
                        val thr = max(0.08f, fMean + 1.6f * sqrt(fVar / fluxBuf.size))
                        bassAvg += (bNow - bassAvg) * 0.06f
                        sinceBeat++
                        if (flux > thr && bNow > 0.15f && bNow > bassAvg * 1.25f && sinceBeat >= 8) {
                            beat = 1f
                            sinceBeat = 0
                        } else beat *= 0.84f

                        val lr = sqrt(sumL / take).toFloat()
                        val rr = sqrt(sumR / take).toFloat()
                        val target = if (ch > 1 && lr + rr > 1e-4f) ((rr - lr) / (rr + lr)).coerceIn(-1f, 1f) else 0f
                        pan += (target * 2.2f - pan) * 0.25f
                        pan = pan.coerceIn(-1f, 1f)
                        publish(signal, bass, mid, high, beat, pan)
                    }
                }
                delay(33L)
            }
        }
    }

    CompositionLocalProvider(LocalLyricSignal provides (if (enabled) signal else null), content = content)
}

private fun publish(s: LyricSignal, bass: Float, mid: Float, high: Float, beat: Float, pan: Float) {
    s.bass.floatValue = bass
    s.mid.floatValue = mid
    s.high.floatValue = high
    s.beat.floatValue = beat
    s.pan.floatValue = pan
    s.frame.floatValue = s.frame.floatValue + 1f
}

private const val FFT_SIZE = 1024

/**
 * A made-up signal for the Settings preview (96 BPM kick, swaying pan, moving mids), so the designs can be shown
 * without any music playing.
 */
@Composable
fun rememberSimulatedLyricSignal(): LyricSignal {
    val signal = remember { LyricSignal() }
    LaunchedEffect(Unit) {
        val start = System.nanoTime()
        while (true) {
            val t = (System.nanoTime() - start) / 1e9f
            val beatLen = 60f / 96f
            val ph = (t % beatLen) / beatLen
            val pulse = kotlin.math.exp(-ph * 5f)
            val mid = 0.35f + 0.3f * sin(t * 2.1f) * sin(t * 2.1f)
            for (i in 0 until LyricSignal.BANDS) {
                val f = i / (LyricSignal.BANDS - 1f)
                val v = (1f - f) * (0.35f + 0.65f * pulse) * 0.9f + 0.25f * abs(sin(t * 3f + i * 0.7f)) * (0.4f + f * 0.6f)
                signal.setBand(i, v.coerceIn(0f, 1f))
            }
            for (k in 0 until LyricSignal.WAVE) {
                val x = k / (LyricSignal.WAVE - 1f)
                signal.setWave(k, ((0.55f * (0.25f + 0.6f * pulse) * sin(x * 22f + t * 9f) + 0.25f * sin(x * 60f + t * 14f) + 0.12f * sin(x * 150f - t * 21f))).coerceIn(-1f, 1f))
            }
            publish(signal, 0.25f + 0.7f * pulse, mid, 0.3f + 0.2f * abs(sin(t * 5f)), pulse, sin(t * 0.8f) * 0.9f)
            delay(33L)
        }
    }
    return signal
}

package com.beatraxus.app.engine

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * The ready-to-run filters of one virtual speaker layout, baked from an [HrtfDataset] at the output sample rate.
 *
 * The virtual speakers stand in mirrored pairs (left / right at the same angle), and the head is symmetric, so with
 *   N = response of the near ear, F = response of the far ear
 * a pair (xL, xR) reaches the ears as
 *   earL = N*xL + F*xR = P*(xL+xR) + D*(xL-xR)
 *   earR = F*xL + N*xR = P*(xL+xR) - D*(xL-xR)      with P = (N+F)/2, D = (N-F)/2.
 * That is two convolutions per pair instead of four. The centre speaker reaches both ears alike: one convolution.
 *
 * Signal slots: 0 = centre, 1 / 2 = front pair sum / difference, 3 / 4 = side pair, 5 / 6 = back pair (7.1 only).
 * Every slot keeps its own input history in a doubled ring, so a convolution is one contiguous dot product.
 *
 * Each response keeps the interaural time difference of its direction (the dataset's delay difference between the two
 * ears, as a fractional delay) and drops the common onset delay, which nobody can hear. Everything is scaled so a
 * mono signal on the front pair is as loud as the plain stereo it came from.
 */
internal class HrtfBank private constructor(
    val taps: Int,
    val pairs: Int,
    private val filters: Array<FloatArray>
) {
    private val slots = filters.size

    // The quiet end of a response (more than 60 dB under its peak) is skipped: with the taps stored newest-first it
    // is the start of the stored array, so a convolution just begins later.
    private val skip = IntArray(slots) { s ->
        val f = filters[s]
        var peak = 0f
        for (v in f) peak = max(peak, abs(v))
        var quiet = 0
        while (quiet < taps - 1 && abs(f[quiet]) < peak * TAIL_FLOOR) quiet++
        // Run a multiple of 4 taps (the unrolled loop), never fewer than the response needs.
        val kept = ((taps - quiet + 3) and 3.inv()).coerceAtMost(taps)
        taps - kept
    }

    /** Taps actually run per convolution, summed over the slots (for tests / cost estimates). */
    val activeTaps: Int get() = (0 until slots).sumOf { taps - skip[it] }
    private val history = Array(slots) { FloatArray(2 * taps) }
    private var pos = 0

    fun push(slot: Int, v: Float) {
        val h = history[slot]
        h[pos] = v
        h[pos + taps] = v
    }

    /** Dot product of slot's filter with its history; call after every slot has been pushed, before [advance]. */
    fun convolve(slot: Int): Float {
        val f = filters[slot]
        val h = history[slot]
        val start = pos + 1
        var a0 = 0f
        var a1 = 0f
        var a2 = 0f
        var a3 = 0f
        var k = skip[slot]
        while (k + 3 < taps) {
            a0 += f[k] * h[start + k]
            a1 += f[k + 1] * h[start + k + 1]
            a2 += f[k + 2] * h[start + k + 2]
            a3 += f[k + 3] * h[start + k + 3]
            k += 4
        }
        while (k < taps) {
            a0 += f[k] * h[start + k]
            k++
        }
        return (a0 + a1) + (a2 + a3)
    }

    fun advance() {
        pos++
        if (pos == taps) pos = 0
    }

    fun reset() {
        for (h in history) h.fill(0f)
        pos = 0
    }

    /** Frequency response magnitude of a slot's filter at [hz] (for tests and level matching). */
    fun magnitude(slot: Int, hz: Double, sampleRate: Double): Double = magnitudeOf(filtersInTimeOrder(slot), hz, sampleRate)

    /** Time-ordered copy of a slot's taps (the stored ones are reversed for the dot product). */
    fun filtersInTimeOrder(slot: Int): FloatArray = FloatArray(taps) { filters[slot][taps - 1 - it] }

    companion object {
        private const val SPEAKERS_FRONT_DEG = 30f
        private const val LEAD_SAMPLES = 4f      // room before the onset so the interpolation can ring "before" it
        private const val KERNEL_HALF_WIDTH = 8.0 // windowed-sinc half width, in samples of the dataset's rate
        private const val MAX_TAPS = 256
        private const val MIN_TAPS = 32
        private const val TAIL_FLOOR = 1e-3f // -60 dB

        /**
         * RMS gain per ear of a mono signal on the front pair, over 500 Hz .. 8 kHz. Just under the plain stereo level
         * (= 1) so loud masters keep a little headroom; the response is not flat, a head never is.
         */
        private const val FRONT_PAIR_MONO_GAIN = 0.95
        private const val LEVEL_PROBES = 20
        fun build(data: HrtfDataset, sampleRate: Double, sevenOne: Boolean): HrtfBank? {
            if (sampleRate < 8_000.0) return null
            // Speaker azimuths, degrees clockwise: left speakers are negative. 5.1 surrounds stand at the ITU 110.
            val sideDeg = if (sevenOne) 90f else 110f
            val pairDegs = if (sevenOne) floatArrayOf(SPEAKERS_FRONT_DEG, sideDeg, 150f) else floatArrayOf(SPEAKERS_FRONT_DEG, sideDeg)
            val pairs = pairDegs.size

            // [near, far] responses with their delays, per pair; then the centre.
            val nearIr = Array(pairs) { FloatArray(data.irSize) }
            val farIr = Array(pairs) { FloatArray(data.irSize) }
            val nearDelay = FloatArray(pairs)
            val farDelay = FloatArray(pairs)
            for (p in 0 until pairs) {
                // The left ear of a source on the left is the near ear; of a source on the right, the far ear.
                nearDelay[p] = data.leftEar(0f, -pairDegs[p], nearIr[p])
                farDelay[p] = data.leftEar(0f, pairDegs[p], farIr[p])
                val common = min(nearDelay[p], farDelay[p])
                nearDelay[p] -= common
                farDelay[p] -= common
            }
            val centreIr = FloatArray(data.irSize)
            data.leftEar(0f, 0f, centreIr)

            val ratio = sampleRate / data.sampleRate
            val cut = min(1.0, ratio)
            var maxDelay = 0f
            for (p in 0 until pairs) maxDelay = max(maxDelay, max(nearDelay[p], farDelay[p]))
            val span = data.irSize + maxDelay + LEAD_SAMPLES + (KERNEL_HALF_WIDTH / cut)
            val taps = ceil(span * ratio).toInt().coerceIn(MIN_TAPS, MAX_TAPS)

            val slots = 1 + 2 * pairs
            val timeFilters = Array(slots) { FloatArray(taps) }
            timeFilters[0] = resample(centreIr, 0f, data.sampleRate, sampleRate, taps)
            for (p in 0 until pairs) {
                val n = resample(nearIr[p], nearDelay[p], data.sampleRate, sampleRate, taps)
                val f = resample(farIr[p], farDelay[p], data.sampleRate, sampleRate, taps)
                val sum = timeFilters[1 + 2 * p]
                val diff = timeFilters[2 + 2 * p]
                for (k in 0 until taps) {
                    sum[k] = 0.5f * (n[k] + f[k])
                    diff[k] = 0.5f * (n[k] - f[k])
                }
            }
            if (taps == MAX_TAPS && span * ratio > MAX_TAPS) fadeTail(timeFilters, taps)

            // Level: mono on the front pair (xL = xR = x) gives 2*P*x in each ear; match it to the plain stereo level.
            var power = 0.0
            for (i in 0 until LEVEL_PROBES) {
                val hz = 500.0 * 16.0.pow(i / (LEVEL_PROBES - 1.0))
                val m = magnitudeOf(timeFilters[1], hz, sampleRate)
                power += m * m
            }
            val mean = sqrt(power / LEVEL_PROBES)
            if (!(mean > 1e-6)) return null
            val scale = (FRONT_PAIR_MONO_GAIN / 2.0 / mean).toFloat()

            val stored = Array(slots) { s ->
                val src = timeFilters[s]
                FloatArray(taps) { src[taps - 1 - it] * scale }
            }
            return HrtfBank(taps, pairs, stored)
        }

        /**
         * Re-samples [ir] (at [srcRate], starting [delay] samples late) to [dstRate] as [taps] causal taps, with a
         * windowed-sinc kernel; the gain follows the DC level of the response, not the sample count.
         */
        private fun resample(ir: FloatArray, delay: Float, srcRate: Int, dstRate: Double, taps: Int): FloatArray {
            val ratio = dstRate / srcRate
            val c = min(1.0, ratio)
            val width = KERNEL_HALF_WIDTH
            val out = FloatArray(taps)
            val gain = c / ratio
            for (n in 0 until taps) {
                val t = n / ratio - LEAD_SAMPLES - delay
                var acc = 0.0
                for (k in ir.indices) {
                    val x = c * (t - k)
                    if (abs(x) >= width) continue
                    val sinc = if (abs(x) < 1e-9) 1.0 else sin(PI * x) / (PI * x)
                    val win = 0.5 * (1.0 + cos(PI * x / width))
                    acc += ir[k] * sinc * win
                }
                out[n] = (acc * gain).toFloat()
            }
            return out
        }

        /** Half-Hann fade over the last eighth of the taps when the response had to be cut short. */
        private fun fadeTail(filters: Array<FloatArray>, taps: Int) {
            val len = taps / 8
            for (f in filters) for (i in 0 until len) {
                val w = 0.5f * (1f + cos(PI * (i + 1) / (len + 1)).toFloat())
                f[taps - len + i] *= w
            }
        }

        fun magnitudeOf(h: FloatArray, hz: Double, sampleRate: Double): Double {
            val w = 2.0 * PI * hz / sampleRate
            var re = 0.0
            var im = 0.0
            for (k in h.indices) {
                re += h[k] * cos(w * k)
                im -= h[k] * sin(w * k)
            }
            return hypot(re, im)
        }
    }
}

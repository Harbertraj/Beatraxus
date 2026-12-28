package com.beatraxus.app.engine

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Splits a stereo sample into what belongs in front of the listener and what belongs around them, the first step of
 * the headphone surround ("primary / ambient" decomposition, run in five frequency bands).
 *
 * Per band the running powers and cross-power of L and R give
 *  - ambience: the part L and R do not share (reverb, crowd, wide pads), from the smaller eigenvalue of the
 *    2x2 covariance, plus out-of-phase material;
 *  - centre: what is equally loud and in phase on both sides (lead voice, kick, snare);
 *  - wide: the share of the rest that is panned hard to one side (double-tracked guitars, percussion).
 *
 * The bands are complementary and there is no look-ahead, so `centre + restL + ambienceL == left` for every sample
 * (same on the right), with zero added latency. Pure Kotlin, allocation-free.
 */
internal class StereoSceneSplitter(sampleRate: Double) {

    /** Result of the last [split] call. */
    var centre = 0f
        private set
    var restL = 0f
        private set
    var restR = 0f
        private set
    var ambienceL = 0f
        private set
    var ambienceR = 0f
        private set
    /** Hard-panned part of [restL] / [restR] (already included in them), for the side speakers. */
    var wideL = 0f
        private set
    var wideR = 0f
        private set

    private val crossover = FloatArray(BANDS - 1) { onePole(CROSSOVER_HZ[it], sampleRate) }
    private val lp1L = FloatArray(BANDS - 1)
    private val lp2L = FloatArray(BANDS - 1)
    private val lp1R = FloatArray(BANDS - 1)
    private val lp2R = FloatArray(BANDS - 1)

    private val window = (1.0 - exp(-1.0 / (WINDOW_SECONDS * sampleRate))).toFloat()
    private val glide = (1.0 - exp(-1.0 / (GLIDE_SECONDS * sampleRate))).toFloat()
    private val pll = FloatArray(BANDS)
    private val prr = FloatArray(BANDS)
    private val plr = FloatArray(BANDS)
    private val ambTarget = FloatArray(BANDS)
    private val centreTarget = FloatArray(BANDS)
    private val wideTarget = FloatArray(BANDS)
    private val amb = FloatArray(BANDS)
    private val cen = FloatArray(BANDS)
    private val wide = FloatArray(BANDS)
    private var counter = 0

    fun split(l: Float, r: Float) {
        var c = 0f
        var rl = 0f
        var rr = 0f
        var al = 0f
        var ar = 0f
        var wl = 0f
        var wr = 0f
        var belowL = 0f
        var belowR = 0f
        val update = counter == 0
        counter = (counter + 1) and (UPDATE_EVERY - 1)

        for (b in 0 until BANDS) {
            val bl: Float
            val br: Float
            if (b < BANDS - 1) {
                val k = crossover[b]
                lp1L[b] += k * (l - lp1L[b])
                lp2L[b] += k * (lp1L[b] - lp2L[b])
                lp1R[b] += k * (r - lp1R[b])
                lp2R[b] += k * (lp1R[b] - lp2R[b])
                bl = lp2L[b] - belowL
                br = lp2R[b] - belowR
                belowL = lp2L[b]
                belowR = lp2R[b]
            } else {
                bl = l - belowL
                br = r - belowR
            }

            pll[b] += window * (bl * bl - pll[b])
            prr[b] += window * (br * br - prr[b])
            plr[b] += window * (bl * br - plr[b])
            if (update) analyse(b)

            amb[b] += glide * (ambTarget[b] - amb[b])
            cen[b] += glide * (centreTarget[b] - cen[b])
            wide[b] += glide * (wideTarget[b] - wide[b])

            val a = amb[b]
            val xl = a * bl
            val xr = a * br
            val pl = bl - xl
            val pr = br - xr
            val m = cen[b] * 0.5f * (pl + pr)
            c += m
            al += xl
            ar += xr
            rl += pl - m
            rr += pr - m
            wl += wide[b] * (pl - m)
            wr += wide[b] * (pr - m)
        }

        centre = c
        restL = rl
        restR = rr
        ambienceL = al
        ambienceR = ar
        wideL = wl
        wideR = wr
    }

    private fun analyse(b: Int) {
        val a = pll[b]
        val d = prr[b]
        val x = plr[b]
        val power = a + d
        if (!(power > 1e-9f)) {
            ambTarget[b] = 0f
            centreTarget[b] = 0f
            wideTarget[b] = 0f
            return
        }
        val geometric = sqrt(max(a * d, 0f))
        val correlation = if (geometric > 1e-10f) (x / geometric).coerceIn(-1f, 1f) else 0f
        val balance = (2f * geometric / power).coerceIn(0f, 1f)
        val smaller = 0.5f * (power - sqrt((a - d) * (a - d) + 4f * x * x))
        var ambient = sqrt((2f * smaller / power).coerceIn(0f, 1f))
        if (correlation < 0f) ambient = max(ambient, abs(correlation) * OUT_OF_PHASE_AMBIENCE)
        // The lowest band stays where it is: bass gives no direction and must keep its punch.
        ambTarget[b] = if (b == 0) 0f else ambient
        val together = correlation.coerceAtLeast(0f) * balance
        centreTarget[b] = together * together
        wideTarget[b] = if (b == 0) 0f else 1f - balance
    }

    fun reset() {
        lp1L.fill(0f); lp2L.fill(0f); lp1R.fill(0f); lp2R.fill(0f)
        pll.fill(0f); prr.fill(0f); plr.fill(0f)
        ambTarget.fill(0f); centreTarget.fill(0f); wideTarget.fill(0f)
        amb.fill(0f); cen.fill(0f); wide.fill(0f)
        counter = 0
    }

    private fun onePole(hz: Double, sr: Double): Float = (1.0 - exp(-2.0 * PI * hz / sr)).toFloat()

    private companion object {
        const val BANDS = 5
        val CROSSOVER_HZ = doubleArrayOf(200.0, 700.0, 2_000.0, 6_000.0)
        const val WINDOW_SECONDS = 0.04
        const val GLIDE_SECONDS = 0.012
        const val UPDATE_EVERY = 32 // power of two
        const val OUT_OF_PHASE_AMBIENCE = 0.7f
    }
}

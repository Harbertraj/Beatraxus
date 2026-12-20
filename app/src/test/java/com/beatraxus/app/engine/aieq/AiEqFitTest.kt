package com.beatraxus.app.engine.aieq

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class AiEqFitTest {
    private val centers = AiEqTonalBalance.CENTERS
    private val ones = FloatArray(centers.size) { 1f }

    private fun realized(gains: FloatArray): FloatArray {
        val bands = gains.indices.map { AiEqDeviceCorrection.Band(AiEqKnowledge.BAND_FREQUENCIES[it], gains[it], AiEqFit.BAND_Q) }
        return FloatArray(centers.size) { AiEqDeviceCorrection.responseDb(bands, centers[it]) }
    }

    private fun rms(a: FloatArray, b: FloatArray): Float {
        var s = 0f
        for (i in a.indices) s += (a[i] - b[i]) * (a[i] - b[i])
        return sqrt(s / a.size)
    }

    @Test fun reproducesACurveTheBandsCanMake() {
        val want = floatArrayOf(2f, 1.5f, 1f, 0f, -1f, 0f, 0.5f, 1f, 2f, 1f)
        val target = realized(want)
        val got = AiEqFit.fit(target, ones)
        assertTrue("response error ${rms(realized(got), target)}", rms(realized(got), target) < 0.25f)
        for (i in want.indices) assertEquals(want[i], got[i], 0.6f)
    }

    @Test fun beatsSettingTheGainsToTheCurveAtTheBandCentres() {
        // a smooth +3 dB hump over the low mids, sampled at the third-octave points
        val target = FloatArray(centers.size) { 3f * kotlin.math.exp(-0.5f * (kotlin.math.ln(centers[it] / 200f) / 0.7f).let { x -> x * x }) }
        val naive = FloatArray(10) { i -> AiEqTonalBalanceInterp.at(target, AiEqKnowledge.BAND_FREQUENCIES[i]) }
        val fitted = AiEqFit.fit(target, ones)
        val naiveErr = rms(realized(naive), target)
        val fitErr = rms(realized(fitted), target)
        assertTrue("fit $fitErr should beat naive $naiveErr", fitErr < naiveErr)
    }

    @Test fun neighbouringBoostsDoNotStackUp() {
        // three adjacent bands at the wanted +2 dB would give far more than +2 in the middle; the fit backs off
        val target = FloatArray(centers.size) { if (centers[it] in 100f..600f) 2f else 0f }
        val g = AiEqFit.fit(target, ones)
        val r = realized(g)
        assertTrue("peak ${r.max()}", r.max() < 3.0f)
        assertTrue(g.max() < 2.6f)
    }

    @Test fun zeroWeightPointsAreIgnored() {
        val target = FloatArray(centers.size) { 3f }
        val none = AiEqFit.fit(target, FloatArray(centers.size))
        none.forEach { assertEquals(0f, it, 0f) }
        // only the weighted region is fitted
        val w = FloatArray(centers.size) { if (centers[it] > 3000f) 1f else 0f }
        val g = AiEqFit.fit(target, w)
        assertTrue(g[8] > 1.5f)
    }

    @Test fun gainsStayWithinTheLimit() {
        val target = FloatArray(centers.size) { 20f }
        AiEqFit.fit(target, ones).forEach { assertTrue(it in -AiEqKnowledge.MAX_GAIN_DB..AiEqKnowledge.MAX_GAIN_DB) }
        AiEqFit.fit(target.map { -it }.toFloatArray(), ones).forEach { assertTrue(it in -AiEqKnowledge.MAX_GAIN_DB..AiEqKnowledge.MAX_GAIN_DB) }
    }

    @Test fun wrongSizesGiveFlat() {
        AiEqFit.fit(FloatArray(5), FloatArray(5)).forEach { assertEquals(0f, it, 0f) }
        AiEqFit.fit(FloatArray(31), FloatArray(30)).forEach { assertEquals(0f, it, 0f) }
    }

    /** Log-frequency interpolation of a third-octave curve at one frequency. */
    private object AiEqTonalBalanceInterp {
        fun at(curve: FloatArray, hz: Float): Float {
            val c = AiEqTonalBalance.CENTERS
            val f = hz.coerceIn(c.first(), c.last())
            for (i in 0 until c.size - 1) if (f <= c[i + 1]) {
                val t = (kotlin.math.ln(f / c[i]) / kotlin.math.ln(c[i + 1] / c[i])).coerceIn(0f, 1f)
                return curve[i] + (curve[i + 1] - curve[i]) * t
            }
            return curve.last()
        }
    }
}

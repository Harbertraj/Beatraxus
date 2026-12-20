package com.beatraxus.app.engine.aieq

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Turns a wanted correction curve (any number of points) into the ten gains of the AI EQ.
 *
 * Setting the ten gains equal to the wanted curve at the band centres is not what the ear gets: each band is a
 * peaking filter about an octave wide, so neighbouring bands overlap and add up (three adjacent +2 dB bands
 * make about +4 dB in the middle one). This solves a small weighted, ridge-regularised least-squares problem so
 * that the COMBINED response of the ten filters is as close as possible to the wanted curve, and refines it on the
 * exact filter response. Pure Kotlin, a few hundred multiplications - cheap enough to run for every song.
 */
object AiEqFit {
    /** Q the DSP uses for the AI EQ bands (see DspPipeline.applyEqBands). */
    const val BAND_Q = 1.41f

    private val LN2 = kotlin.math.ln(2f)
    private const val RIDGE = 0.08f
    private const val REFINE_PASSES = 2
    /** A band may only move where the wanted curve is within this window (octaves) and by at most this much beyond it. */
    private const val LOCAL_WINDOW_OCT = 0.6f
    private const val LOCAL_SLACK_DB = 0.3f

    /**
     * @param target wanted correction in dB at [pointsHz]
     * @param weights how much each point matters (0 = ignore); same size as [target]
     * @return ten gains in dB for [AiEqKnowledge.BAND_FREQUENCIES], limited to +/- [maxGainDb]
     */
    fun fit(
        target: FloatArray,
        weights: FloatArray,
        pointsHz: FloatArray = AiEqTonalBalance.CENTERS,
        maxGainDb: Float = AiEqKnowledge.MAX_GAIN_DB
    ): FloatArray {
        val n = AiEqKnowledge.BAND_COUNT
        val out = FloatArray(n)
        val k = pointsHz.size
        if (target.size != k || weights.size != k || weights.none { it > 0f }) return out

        // Response of band i at point p for +1 dB of gain (the response is close to linear in the gain).
        val basis = Array(n) { i ->
            val band = AiEqDeviceCorrection.Band(AiEqKnowledge.BAND_FREQUENCIES[i], 1f, BAND_Q)
            FloatArray(k) { p -> AiEqDeviceCorrection.responseDb(listOf(band), pointsHz[p]) }
        }

        // Least squares alone rings: to follow a narrow cut with octave-wide filters it adds small boosts on both
        // sides. Nobody asked for those (they cost headroom and colour the sound), so a band is confined to what
        // the wanted curve itself does around its centre.
        val lower = FloatArray(n); val upper = FloatArray(n)
        for (i in 0 until n) {
            var lo = Float.MAX_VALUE; var hi = -Float.MAX_VALUE
            for (p in 0 until k) {
                if (weights[p] <= 0f) continue
                if (abs(kotlin.math.ln(pointsHz[p] / AiEqKnowledge.BAND_FREQUENCIES[i]) / LN2) > LOCAL_WINDOW_OCT) continue
                lo = min(lo, target[p]); hi = max(hi, target[p])
            }
            if (lo == Float.MAX_VALUE) { lower[i] = 0f; upper[i] = 0f }
            else {
                lower[i] = (min(0f, lo) - LOCAL_SLACK_DB).coerceAtLeast(-maxGainDb)
                upper[i] = (max(0f, hi) + LOCAL_SLACK_DB).coerceAtMost(maxGainDb)
            }
        }

        val gains = FloatArray(n)
        val residual = FloatArray(k) { target[it] }
        for (pass in 0..REFINE_PASSES) {
            val delta = solve(basis, residual, weights) ?: break
            for (i in 0 until n) gains[i] = (gains[i] + delta[i]).coerceIn(lower[i], upper[i])
            // exact response of what we have so far, for the next residual
            val bands = List(n) { AiEqDeviceCorrection.Band(AiEqKnowledge.BAND_FREQUENCIES[it], gains[it], BAND_Q) }
            for (p in 0 until k) residual[p] = target[p] - AiEqDeviceCorrection.responseDb(bands, pointsHz[p])
        }
        for (i in 0 until n) out[i] = gains[i]
        return out
    }

    /** Normal equations (Bt W B + ridge I) x = Bt W r, solved by Gaussian elimination with partial pivoting. */
    private fun solve(basis: Array<FloatArray>, r: FloatArray, w: FloatArray): FloatArray? {
        val n = basis.size
        val k = r.size
        val a = Array(n) { DoubleArray(n + 1) }
        for (i in 0 until n) {
            for (j in 0 until n) {
                var s = 0.0
                for (p in 0 until k) s += w[p].toDouble() * basis[i][p] * basis[j][p]
                a[i][j] = s
            }
            a[i][i] += RIDGE.toDouble()
            var s = 0.0
            for (p in 0 until k) s += w[p].toDouble() * basis[i][p] * r[p]
            a[i][n] = s
        }
        for (col in 0 until n) {
            var pivot = col
            for (row in col + 1 until n) if (abs(a[row][col]) > abs(a[pivot][col])) pivot = row
            if (abs(a[pivot][col]) < 1e-12) return null
            if (pivot != col) { val t = a[col]; a[col] = a[pivot]; a[pivot] = t }
            for (row in col + 1 until n) {
                val f = a[row][col] / a[col][col]
                if (f == 0.0) continue
                for (c in col..n) a[row][c] -= f * a[col][c]
            }
        }
        val x = DoubleArray(n)
        for (row in n - 1 downTo 0) {
            var s = a[row][n]
            for (c in row + 1 until n) s -= a[row][c] * x[c]
            x[row] = s / a[row][row]
        }
        return FloatArray(n) { x[it].toFloat() }
    }
}

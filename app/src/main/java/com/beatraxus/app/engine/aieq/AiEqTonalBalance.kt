package com.beatraxus.app.engine.aieq

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Tonal-balance model of the AI EQ (pure Kotlin, no Android).
 *
 * The native analyzer reports the song on 31 ISO third-octave bands ([CENTERS]). This object compares that
 * spectrum with what a well-balanced recording of the same kind of music looks like ([referenceDb]) and turns
 * the difference into a correction curve, with the safeguards a blind "make it flat" EQ lacks:
 *
 *  - Level is aligned on the 160 Hz - 5 kHz median, so only the SHAPE is judged (a quiet master is not "dull").
 *  - A 1 dB dead band and a half-octave smoothing leave the song's natural character and its notes alone.
 *  - A band far below the reference is a codec cut-off or a missing octave, not a tone to fix: it is never
 *    boosted, and neither is anything above it.
 *  - Bands made of bursts (hi-hats, sibilance: LTAS well above the median) get a smaller boost limit.
 *  - Sub-bass and the top octave count less - speakers and codecs make those measurements unreliable.
 *  - Cuts may go deeper than boosts (a cut costs headroom nowhere).
 */
object AiEqTonalBalance {
    const val BANDS = 31

    /** Centre frequencies, 1 kHz * 2^((i-17)/3): 19.7 Hz ... 20.2 kHz (the ISO nominal 20 Hz ... 20 kHz). */
    val CENTERS: FloatArray = FloatArray(BANDS) { 1000f * 2f.pow((it - 17) / 3f) }

    /** Bands at or below this level (the native "above Nyquist" marker is -120) carry no information. */
    const val INVALID_DB = -110f

    private const val ALIGN_LOW_HZ = 160f
    private const val ALIGN_HIGH_HZ = 5000f
    private const val DEAD_BAND_DB = 1.0f
    private const val BASE_STRENGTH = 0.5f
    private const val MAX_BOOST_DB = 2.5f
    private const val MAX_CUT_DB = 4.0f
    /** A band this far below the reference is treated as missing content (codec low-pass, thin recording). */
    private const val MISSING_DEFICIT_DB = 12f
    /** Cut-offs are only looked for from here up (about band 24); a thin bass end is common and legitimate. */
    private const val CUTOFF_SEARCH_HZ = 5000f
    private const val SMOOTH_SIGMA_BANDS = 1.4f

    class Result(
        /** Correction in dB on each of the [BANDS] bands. 0 where nothing should change. */
        val correction: FloatArray,
        /** How much each band counts when the correction is fitted to the ten EQ bands (0..1). */
        val weights: FloatArray,
        /** Frequency above which the recording has no content (codec / master low-pass), 0 when none was found. */
        val cutoffHz: Float,
        /** Short human-readable findings, most important first. */
        val notes: List<String>
    )

    // ---- Reference spectra -------------------------------------------------------------------------------------

    /**
     * A well-balanced, commercial-sounding mix in third-octave ENERGY terms (pink noise would be flat here),
     * relative to 1 kHz: a low-mid hump around 200 Hz, about -1.5 dB/oct through the mids (the usual
     * -4.5 dB/oct of an FFT analyser minus pink's -3) and a steeper fall above 5 kHz.
     */
    private val REFERENCE_POINTS: Array<Pair<Float, Float>> = arrayOf(
        20f to -26f, 25f to -21f, 31.5f to -16f, 40f to -11f, 50f to -7f, 63f to -4f, 80f to -2f, 100f to -0.5f,
        125f to 1f, 160f to 1.5f, 200f to 1.8f, 250f to 1.8f, 315f to 1.5f, 400f to 1f, 500f to 0.5f, 630f to 0.3f,
        800f to 0.1f, 1000f to 0f, 1250f to -0.5f, 1600f to -1f, 2000f to -1.5f, 2500f to -2.2f, 3150f to -3f,
        4000f to -3.8f, 5000f to -4.8f, 6300f to -6f, 8000f to -8f, 10000f to -10.5f, 12500f to -13.5f,
        16000f to -18f, 20000f to -26f
    )

    private fun log2(x: Float): Float = ln(x) / ln(2f)

    private fun baseReference(freqHz: Float): Float {
        val f = freqHz.coerceIn(REFERENCE_POINTS.first().first, REFERENCE_POINTS.last().first)
        for (i in 0 until REFERENCE_POINTS.size - 1) {
            val (f0, g0) = REFERENCE_POINTS[i]
            val (f1, g1) = REFERENCE_POINTS[i + 1]
            if (f <= f1) {
                val t = ((ln(f / f0)) / ln(f1 / f0)).coerceIn(0f, 1f)
                return g0 + (g1 - g0) * t
            }
        }
        return REFERENCE_POINTS.last().second
    }

    private fun smooth01(x: Float): Float { val t = x.coerceIn(0f, 1f); return t * t * (3f - 2f * t) }

    /** Gain [gainDb] below [cornerHz], fading out over [widthOct] octaves. */
    private fun lowShelf(f: Float, cornerHz: Float, gainDb: Float, widthOct: Float = 1.2f): Float =
        gainDb * (1f - smooth01(log2(f / cornerHz) / widthOct + 0.5f))

    /** Gain [gainDb] above [cornerHz], fading in over [widthOct] octaves. */
    private fun highShelf(f: Float, cornerHz: Float, gainDb: Float, widthOct: Float = 1.2f): Float =
        gainDb * smooth01(log2(f / cornerHz) / widthOct + 0.5f)

    private fun bell(f: Float, centerHz: Float, gainDb: Float, widthOct: Float): Float {
        val x = log2(f / centerHz) / (widthOct / 2f)
        return gainDb * exp(-0.5f * x * x)
    }

    /**
     * What a good recording of this kind of music looks like at [freqHz], in dB relative to 1 kHz. Genres that are
     * naturally heavy in the sub-bass keep it (their style curve decides how much extra to add), classical and
     * acoustic music has less of it, speech has none and concentrates in the voice band.
     */
    fun referenceDb(curveKey: String, freqHz: Float): Float {
        val base = baseReference(freqHz)
        val shape = when (curveKey) {
            "EDM", "Hip-Hop", "Reggae" -> lowShelf(freqHz, 110f, 4.0f) + highShelf(freqHz, 9000f, if (curveKey == "EDM") 1.0f else 0f)
            "R&B" -> lowShelf(freqHz, 110f, 3.0f)
            "K-Pop" -> lowShelf(freqHz, 100f, 1.5f) + highShelf(freqHz, 8000f, 1.0f)
            "Rock" -> bell(freqHz, 3000f, 1.2f, 2.0f)
            "Metal" -> bell(freqHz, 500f, -2.0f, 1.6f) + bell(freqHz, 3000f, 1.5f, 2.0f)
            "Classical", "Jazz", "Acoustic", "Ambient" -> lowShelf(freqHz, 70f, -4.0f) + highShelf(freqHz, 6000f, -1.0f)
            "Devotional", "Indian Film" -> bell(freqHz, 2500f, 0.8f, 2.0f)
            "Lo-Fi" -> lowShelf(freqHz, 70f, -2.0f) + highShelf(freqHz, 6000f, -5.0f)
            "Speech" -> lowShelf(freqHz, 110f, -14f) + bell(freqHz, 1500f, 3.0f, 2.5f) + highShelf(freqHz, 7000f, -6.0f)
            else -> 0f
        }
        return base + shape
    }

    // ---- Analysis ----------------------------------------------------------------------------------------------

    /**
     * Correction curve for one song, or null when the spectrum cannot support one (wrong size, too few valid
     * bands). [medianDb] / [ltasDb] are the native third-octave levels ([BANDS] values each).
     */
    fun analyze(medianDb: FloatArray?, ltasDb: FloatArray?, curveKey: String): Result? {
        if (medianDb == null || medianDb.size != BANDS) return null
        val ltas = ltasDb?.takeIf { it.size == BANDS }
        val valid = BooleanArray(BANDS) { medianDb[it] > INVALID_DB && medianDb[it].isFinite() }
        if (valid.count { it } < 16) return null

        // 1. Typical spectrum: mostly the median (robust against single hits), a little LTAS for sustained power.
        val m = FloatArray(BANDS) { i ->
            if (!valid[i]) 0f else if (ltas != null && ltas[i] > INVALID_DB) 0.65f * medianDb[i] + 0.35f * ltas[i] else medianDb[i]
        }
        val ref = FloatArray(BANDS) { referenceDb(curveKey, CENTERS[it]) }

        // 2. Level alignment on the robust middle of the spectrum.
        val alignDiffs = ArrayList<Float>()
        for (i in 0 until BANDS) if (valid[i] && CENTERS[i] in ALIGN_LOW_HZ..ALIGN_HIGH_HZ) alignDiffs.add(m[i] - ref[i])
        if (alignDiffs.size < 6) return null
        val offset = median(alignDiffs)
        val dev = FloatArray(BANDS) { if (valid[it]) m[it] - ref[it] - offset else 0f }

        // 3. Reliability, missing content and the codec cut-off.
        val weight = FloatArray(BANDS) { i ->
            if (!valid[i]) 0f else when {
                CENTERS[i] < 40f -> 0.25f
                CENTERS[i] < 100f -> 0.6f
                CENTERS[i] > 12000f -> 0.5f
                CENTERS[i] > 8000f -> 0.8f
                else -> 1f
            }
        }
        val dead = BooleanArray(BANDS) { !valid[it] || dev[it] < -MISSING_DEFICIT_DB }
        var cutoffHz = 0f
        for (i in 0 until BANDS) {
            if (CENTERS[i] >= CUTOFF_SEARCH_HZ && dead[i] && valid[i]) {
                cutoffHz = CENTERS[i]
                for (j in i until BANDS) dead[j] = true
                break
            }
        }
        // A band above Nyquist is not a cut-off, just unmeasured: nothing above it is boosted either.
        val firstInvalidTop = (0 until BANDS).firstOrNull { !valid[it] && CENTERS[it] > 10000f }
        if (firstInvalidTop != null) for (j in firstInvalidTop until BANDS) dead[j] = true
        for (i in 0 until BANDS) if (dead[i]) weight[i] = 0f

        // 4. Half-octave weighted smoothing of the deviation (broad tone, not individual notes).
        val smoothed = FloatArray(BANDS)
        val radius = (SMOOTH_SIGMA_BANDS * 3f).toInt()
        for (i in 0 until BANDS) {
            if (dead[i]) continue
            var num = 0f; var den = 0f
            for (j in max(0, i - radius)..min(BANDS - 1, i + radius)) {
                if (dead[j]) continue
                val d = (j - i) / SMOOTH_SIGMA_BANDS
                val k = exp(-0.5f * d * d) * weight[j].coerceAtLeast(0.05f)
                num += k * dev[j]; den += k
            }
            smoothed[i] = if (den > 1e-6f) num / den else 0f
        }

        // 5. Correction: dead band, strength, limits.
        val strength = BASE_STRENGTH * ((valid.count { it } - 14) / 10f).coerceIn(0.3f, 1f)
        val correction = FloatArray(BANDS)
        for (i in 0 until BANDS) {
            if (dead[i]) continue
            val d = smoothed[i]
            val soft = if (d > 0f) max(0f, d - DEAD_BAND_DB) else -max(0f, -d - DEAD_BAND_DB)
            if (soft == 0f) continue
            if (soft > 0f) {
                // Too much energy -> cut.
                correction[i] = -min(strength * soft, MAX_CUT_DB)
            } else {
                // Too little -> boost, within what this band can take.
                var cap = if (CENTERS[i] < 45f) 1.5f else MAX_BOOST_DB
                if (ltas != null && ltas[i] > INVALID_DB) {
                    val burst = ltas[i] - medianDb[i]
                    if (burst > 4f) cap = max(0f, cap - (burst - 4f) * 0.7f)
                }
                correction[i] = min(strength * -soft, cap)
            }
        }

        return Result(correction, weight, cutoffHz, describe(correction, cutoffHz))
    }

    private fun median(values: List<Float>): Float {
        val s = values.sorted()
        val n = s.size
        return if (n % 2 == 1) s[n / 2] else (s[n / 2 - 1] + s[n / 2]) / 2f
    }

    private fun describe(correction: FloatArray, cutoffHz: Float): List<String> {
        val notes = ArrayList<String>()
        if (cutoffHz > 0f) notes += "Content ends near ${formatHz(cutoffHz)}: no extra top-end boost"
        val strongest = (0 until BANDS)
            .filter { abs(correction[it]) >= 0.8f }
            .sortedByDescending { abs(correction[it]) }
            .take(2)
        for (i in strongest) {
            val c = (correction[i] * 10f).roundToInt() / 10f
            notes += if (c < 0f) "Too much energy around ${formatHz(CENTERS[i])}: ${c} dB" else "Thin around ${formatHz(CENTERS[i])}: +${c} dB"
        }
        return notes
    }

    private fun formatHz(hz: Float): String = if (hz >= 1000f) {
        val k = (hz / 100f).roundToInt() / 10f
        (if (k == k.toInt().toFloat()) k.toInt().toString() else k.toString()) + " kHz"
    } else "${hz.roundToInt()} Hz"
}

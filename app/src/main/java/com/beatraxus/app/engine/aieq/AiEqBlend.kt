package com.beatraxus.app.engine.aieq

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Merges a song's own AI EQ curve with the default EQ of the output it is playing on.
 *
 * The song curve says what THIS recording needs (genre, mood, tempo, key, measured spectrum). The device curve says
 * what THIS output needs (a speaker can't play sub-bass, an IEM runs bass-heavy, a measured headphone has its own
 * response). Adding them gives each song a different EQ on each output. The song also decides how far the device may
 * go: a loud, compressed master is not boosted further, and a low-bitrate file is not given extra air.
 */
object AiEqBlend {
    /** Soft-limit knee: totals up to this are used as they are, beyond it they are compressed. */
    private const val KNEE_DB = 5f
    /** No band ever ends up beyond this, however song and device add up. */
    const val MAX_TOTAL_DB = 8f

    /** Facts about the recording that limit what the device may add. 0 / false = unknown. */
    data class SongTraits(
        val lufs: Float = 0f,
        val dynamicRangeDb: Float = 0f,
        val lowBitrate: Boolean = false
    )

    class Result(
        /** The ten gains to apply: song curve + device correction. */
        val gains: FloatArray,
        /** What the device added to each band (after strength and the song's limits). */
        val deviceContribution: FloatArray,
        /** Short human-readable reasons, most important first. */
        val reasons: List<String>
    )

    private val BAND_NAMES = arrayOf("31 Hz", "62 Hz", "125 Hz", "250 Hz", "500 Hz", "1 kHz", "2 kHz", "4 kHz", "8 kHz", "16 kHz")

    fun blend(songGains: FloatArray, device: AiEqDevice?, strengthPercent: Int, traits: SongTraits = SongTraits()): Result {
        val count = AiEqKnowledge.BAND_COUNT
        val song = if (songGains.size == count) songGains else FloatArray(count)
        val strength = strengthPercent.coerceIn(0, 100) / 100f
        if (device == null || !device.corrects || strength == 0f) {
            return Result(song.copyOf(), FloatArray(count), emptyList())
        }

        val reasons = ArrayList<String>()
        val dev = FloatArray(count) { device.curve[it] * strength }

        // The song limits how much the device may BOOST (cuts are always safe).
        var headroom = 1f
        val loudness = traits.lufs
        if (loudness < 0f && loudness > -60f) {
            if (loudness > -9f) headroom *= 0.6f else if (loudness > -11f) headroom *= 0.8f
        }
        if (traits.dynamicRangeDb in 1f..7f) headroom *= 0.85f
        headroom = headroom.coerceAtLeast(0.5f)
        var limitedBoost = false
        if (headroom < 1f) {
            for (i in 0 until count) if (dev[i] > 0f) { dev[i] *= headroom; limitedBoost = true }
        }
        var noAir = false
        if (traits.lowBitrate) {
            if (dev[9] > 0f) { dev[9] = 0f; noAir = true }
            if (dev[8] > 0f) { dev[8] *= 0.3f; noAir = true }
        }

        val total = FloatArray(count) { softLimit(song[it] + dev[it]) }
        val gains = FloatArray(count) { (total[it] * 10f).roundToInt() / 10f }
        val contribution = FloatArray(count) { (dev[it] * 10f).roundToInt() / 10f }

        reasons += headline(device, contribution)
        if (limitedBoost) {
            reasons += "Loud, compressed master: device boosts reduced by ${((1f - headroom) * 100).roundToInt()}%"
        }
        if (noAir) reasons += "Low-bitrate file: no extra top-end boost (it would only raise codec noise)"
        return Result(gains, contribution, reasons)
    }

    private fun softLimit(x: Float): Float {
        val a = abs(x)
        if (a <= KNEE_DB) return x
        val limited = (KNEE_DB + (a - KNEE_DB) * 0.5f).coerceAtMost(MAX_TOTAL_DB)
        return if (x < 0f) -limited else limited
    }

    private fun headline(device: AiEqDevice, contribution: FloatArray): String {
        val biggest = contribution.indices
            .filter { abs(contribution[it]) >= 0.8f }
            .sortedByDescending { abs(contribution[it]) }
            .take(2)
            .joinToString(", ") { "${signed(contribution[it])} dB at ${BAND_NAMES[it]}" }
        return when (device.source) {
            AiEqCurveSource.AUTOEQ_MATCH ->
                "${device.matchedName}: its measured response is corrected" + if (biggest.isNotEmpty()) " ($biggest)" else ""
            AiEqCurveSource.USER_PROFILE ->
                "Your AutoEq profile ${device.matchedName}: corrected" + if (biggest.isNotEmpty()) " ($biggest)" else ""
            AiEqCurveSource.CLASS_DEFAULT -> AiEqDeviceCorrection.classReason(device.kind)
            AiEqCurveSource.NONE -> ""
        }
    }

    private fun signed(v: Float): String {
        val r = (v * 10f).roundToInt() / 10f
        return if (r > 0f) "+$r" else "$r"
    }
}

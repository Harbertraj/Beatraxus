package com.beatraxus.app.engine.aieq

import kotlin.math.roundToInt

/**
 * The listener's own taste, kept on top of every song's AI EQ: three broad nudges (bass, vocal presence, air) in
 * half-dB steps. The AI decides what each recording needs; this is "and I like it a little warmer / brighter".
 * Pure Kotlin, applied after the song + output merge so it works for every song and every output.
 */
object AiEqTaste {
    const val STEP_DB = 0.5f
    const val MAX_STEPS = 6 // +/- 3 dB

    /** How strongly each nudge reaches the ten bands (31 Hz ... 16 kHz). */
    private val BASS = floatArrayOf(0.8f, 1f, 0.8f, 0.3f, 0f, 0f, 0f, 0f, 0f, 0f)
    private val PRESENCE = floatArrayOf(0f, 0f, 0f, 0f, 0.1f, 0.5f, 1f, 0.9f, 0.2f, 0f)
    private val AIR = floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0.1f, 0.4f, 0.9f, 1f)

    /** Total absolute limit after adding taste, same as the merge's soft limit. */
    private const val LIMIT_DB = 8f

    fun isNeutral(bassSteps: Int, presenceSteps: Int, airSteps: Int) = bassSteps == 0 && presenceSteps == 0 && airSteps == 0

    fun clampSteps(steps: Int) = steps.coerceIn(-MAX_STEPS, MAX_STEPS)

    fun label(steps: Int): String {
        val db = steps * STEP_DB
        return if (steps == 0) "0 dB" else (if (db > 0) "+" else "") + (if (db == db.toInt().toFloat()) db.toInt().toString() else db.toString()) + " dB"
    }

    /** [gains] (ten bands) with the taste added; returns [gains] itself when nothing is set. */
    fun apply(gains: FloatArray, bassSteps: Int, presenceSteps: Int, airSteps: Int): FloatArray {
        if (gains.size != AiEqKnowledge.BAND_COUNT || isNeutral(bassSteps, presenceSteps, airSteps)) return gains
        val b = clampSteps(bassSteps) * STEP_DB
        val p = clampSteps(presenceSteps) * STEP_DB
        val a = clampSteps(airSteps) * STEP_DB
        return FloatArray(gains.size) {
            ((gains[it] + b * BASS[it] + p * PRESENCE[it] + a * AIR[it]).coerceIn(-LIMIT_DB, LIMIT_DB) * 10f).roundToInt() / 10f
        }
    }
}

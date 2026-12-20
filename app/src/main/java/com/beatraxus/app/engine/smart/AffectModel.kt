package com.beatraxus.app.engine.smart

import kotlin.math.exp
import kotlin.math.max

/**
 * Places every mood on Russell's circumplex of affect (valence = how positive, arousal = how intense/active),
 * the two-dimension model most music-emotion research uses. Audio predicts arousal much better than valence,
 * so valence is the weak axis; the major/minor mode of the key is one of the few cheap audio cues that
 * helps it, which is why [modeValenceShift] exists.
 *
 * Pure Kotlin (no Android classes) so it can be unit tested on the JVM.
 */
object AffectModel {

    /** (valence, arousal), both 0..1. Hand-placed from the circumplex; tuned by feel, not trained. */
    private val COORDS: Map<String, Pair<Float, Float>> = mapOf(
        "Sleep" to (0.50f to 0.05f),
        "Calm" to (0.65f to 0.15f),
        "Meditation" to (0.55f to 0.08f),
        "Dreamy" to (0.60f to 0.20f),
        "Devotional" to (0.65f to 0.25f),
        "Focus" to (0.50f to 0.40f),
        "Late Night" to (0.40f to 0.25f),
        "Nostalgia" to (0.50f to 0.30f),
        "Romantic" to (0.65f to 0.30f),
        "Sunrise" to (0.75f to 0.35f),
        "Soulful" to (0.50f to 0.40f),
        "Emotional" to (0.30f to 0.35f),
        "Rainy Day" to (0.30f to 0.20f),
        "Sad" to (0.15f to 0.20f),
        "Heartbreak" to (0.10f to 0.30f),
        "Dark" to (0.12f to 0.55f),
        "Happy" to (0.85f to 0.65f),
        "Road Trip" to (0.75f to 0.65f),
        "Motivational" to (0.75f to 0.75f),
        "Epic" to (0.55f to 0.80f),
        "Energetic" to (0.70f to 0.85f),
        "Party" to (0.85f to 0.85f),
        "Workout" to (0.65f to 0.90f),
        "Beast Mode" to (0.40f to 0.95f),
        "Aggressive" to (0.15f to 0.92f)
    )

    private const val SIGMA = 0.30f

    fun coordsOf(mood: String): Pair<Float, Float>? = COORDS[mood]

    /** 1 when ([valence], [arousal]) sits exactly on the mood, falling smoothly to ~0 far away. 0 for unknown moods. */
    fun affinity(mood: String, valence: Float, arousal: Float): Float {
        val (mv, ma) = COORDS[mood] ?: return 0f
        val dv = valence - mv
        val da = arousal - ma
        return exp(-(dv * dv + da * da) / (2f * SIGMA * SIGMA))
    }

    /** Moods that fit a point best, best first (for a "how does this song feel" readout). */
    fun nearest(valence: Float, arousal: Float, count: Int = 3): List<String> =
        COORDS.keys.sortedByDescending { affinity(it, valence, arousal) }.take(max(1, count))

    /**
     * Valence nudge from the key's mode: [modeMajor] is 0 (clearly minor) .. 1 (clearly major), negative when
     * unknown. Up to +-0.15 either way, nothing when unknown.
     */
    fun modeValenceShift(modeMajor: Float): Float =
        if (modeMajor < 0f) 0f else (modeMajor.coerceIn(0f, 1f) - 0.5f) * 0.30f

    /**
     * Major-ness from a key estimate ([minor] + [confidence] 0..1): a confident major key is near 1, a confident
     * minor key near 0, an unsure estimate stays near the middle instead of pretending to know.
     */
    fun modeMajorOf(minor: Boolean, confidence: Float): Float {
        val c = confidence.coerceIn(0f, 1f)
        return if (minor) 0.5f - 0.5f * c else 0.5f + 0.5f * c
    }
}

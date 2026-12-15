package com.beatraxus.app.depth3d

import android.content.SharedPreferences
import com.beatraxus.app.depth3d.ai.DepthModel

/**
 * Everything the user can set for AI 3D. Immutable: the renderer reads one reference per frame, so a change made on
 * the UI thread is never seen half applied. All sliders are 0..1 (shown as 0..100%).
 */
data class Depth3DSettings(
    val enabled: Boolean = false,
    val mode: Depth3DMode = Depth3DMode.CINEMA,
    /** How far the picture is shifted (stereo and parallax) or how strong the depth cues are (Cinema). */
    val depthStrength: Float = 0.5f,
    /** Pulls near and far apart: 0 keeps the AI's gradual depth, 1 makes a hard near/far split. */
    val foregroundSeparation: Float = 0.5f,
    /** How much the far side of the picture takes part. 0.5 is neutral. */
    val backgroundDepth: Float = 0.5f,
    /** Reduces the shift at depth edges, where it would stretch and tear the picture. */
    val edgeProtection: Float = 0.6f,
    val motionSensitivity: Float = 0.5f,
    /** Motion Parallax follows the phone's movement; off leaves the view centred. */
    val motionTracking: Boolean = true,
    val quality: Depth3DQuality = Depth3DQuality.BALANCED,
    /** The AI model the user picked by hand. Null is Auto: the best model for this phone that is installed. */
    val model: DepthModel? = null
) {
    /** Needs the depth model and per-frame work. */
    val active: Boolean get() = enabled

    fun save(prefs: SharedPreferences) {
        val editor = prefs.edit()
            .putBoolean(KEY_ENABLED, enabled)
            .putString(KEY_MODE, mode.name)
            .putFloat(KEY_STRENGTH, depthStrength)
            .putFloat(KEY_FOREGROUND, foregroundSeparation)
            .putFloat(KEY_BACKGROUND, backgroundDepth)
            .putFloat(KEY_EDGE, edgeProtection)
            .putFloat(KEY_SENSITIVITY, motionSensitivity)
            .putBoolean(KEY_TRACKING, motionTracking)
            .putString(Depth3DQuality.PREF_KEY, quality.name)
        // Auto is stored as no value at all.
        if (model == null) editor.remove(KEY_MODEL) else editor.putString(KEY_MODEL, model.name)
        editor.apply()
    }

    /** The defaults, keeping the on/off state, the mode and the AI quality (Reset does not turn the feature off). */
    fun resetSliders(): Depth3DSettings {
        val d = Depth3DSettings()
        return copy(
            depthStrength = d.depthStrength,
            foregroundSeparation = d.foregroundSeparation,
            backgroundDepth = d.backgroundDepth,
            edgeProtection = d.edgeProtection,
            motionSensitivity = d.motionSensitivity,
            motionTracking = d.motionTracking
        )
    }

    companion object {
        private const val KEY_ENABLED = "video_depth3d_enabled"
        private const val KEY_MODE = "video_depth3d_mode"
        private const val KEY_STRENGTH = "video_depth3d_strength"
        private const val KEY_FOREGROUND = "video_depth3d_foreground"
        private const val KEY_BACKGROUND = "video_depth3d_background"
        private const val KEY_EDGE = "video_depth3d_edge"
        private const val KEY_SENSITIVITY = "video_depth3d_sensitivity"
        private const val KEY_TRACKING = "video_depth3d_tracking"
        private const val KEY_MODEL = "video_depth3d_model"

        fun load(prefs: SharedPreferences): Depth3DSettings {
            val d = Depth3DSettings()
            return Depth3DSettings(
                enabled = prefs.getBoolean(KEY_ENABLED, d.enabled),
                mode = Depth3DMode.fromName(prefs.getString(KEY_MODE, null)),
                depthStrength = prefs.getFloat(KEY_STRENGTH, d.depthStrength).coerceIn(0f, 1f),
                foregroundSeparation = prefs.getFloat(KEY_FOREGROUND, d.foregroundSeparation).coerceIn(0f, 1f),
                backgroundDepth = prefs.getFloat(KEY_BACKGROUND, d.backgroundDepth).coerceIn(0f, 1f),
                edgeProtection = prefs.getFloat(KEY_EDGE, d.edgeProtection).coerceIn(0f, 1f),
                motionSensitivity = prefs.getFloat(KEY_SENSITIVITY, d.motionSensitivity).coerceIn(0f, 1f),
                motionTracking = prefs.getBoolean(KEY_TRACKING, d.motionTracking),
                quality = Depth3DQuality.fromName(prefs.getString(Depth3DQuality.PREF_KEY, null)),
                model = DepthModel.entries.firstOrNull { it.name == prefs.getString(KEY_MODEL, null) }
            )
        }
    }
}

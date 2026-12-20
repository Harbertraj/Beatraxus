package com.beatraxus.app.fpsbooster

/** FPS Booster master switch. [AUTO] decides per video (see [FpsBoosterPlanner]). */
enum class BoosterMode(val label: String) {
    OFF("Off"),
    ON("On"),
    AUTO("Auto");

    companion object {
        fun fromName(name: String?): BoosterMode = entries.firstOrNull { it.name == name } ?: OFF
    }
}

/**
 * Interpolation engine: optical flow or classic.
 */
enum class BoosterEngine(val label: String, val description: String) {
    AUTO("Auto", "Optical flow when supported, otherwise Classic"),
    OPTICAL_FLOW("Optical flow", "Hierarchical bidirectional flow with occlusion handling"),
    CLASSIC("Classic", "Original block-matching engine");

    companion object {
        fun fromName(name: String?): BoosterEngine {
            // RIFE AI and Hybrid were removed; a saved choice of either now runs Optical flow.
            if (name == "RIFE" || name == "AI" || name == "AI_RIFE" || name == "HYBRID" || name == "Hybrid") return OPTICAL_FLOW
            return entries.firstOrNull { it.name == name } ?: AUTO
        }
    }
}

/**
 * Output frame cap. Quality presets only change the (cheap) motion-search size; the frame that is shown is
 * kept at the video's original resolution (4K cap is a memory safety limit only).
 */
const val FRAME_EDGE_ORIGINAL = 3840

/**
 * Quality preset for the optical-flow engine. [workEdge] is the longest side (px) of the luma image used
 * for motion search; [frameEdge] caps the stored/shown frame size; [searchRange] is the integer search
 * radius (px) at the coarsest pyramid level; [subpixel] enables half/quarter-pixel refinement.
 */
enum class BoosterQuality(
    val label: String,
    val workEdge: Int,
    val frameEdge: Int,
    val searchRange: Int,
    val subpixel: Boolean
) {
    PERFORMANCE("Performance", 640, FRAME_EDGE_ORIGINAL, FlowPyramid.COARSEST_RANGE, false),
    BALANCED("Balanced", 960, FRAME_EDGE_ORIGINAL, FlowPyramid.COARSEST_RANGE, true),
    QUALITY("Quality", 1280, FRAME_EDGE_ORIGINAL, FlowPyramid.COARSEST_RANGE, true);

    companion object {
        fun fromName(name: String?): BoosterQuality = entries.firstOrNull { it.name == name } ?: DEFAULT

        /**
         * Start at the strongest preset (motion search at 1280 px). There is no device test any more: "Adaptive resolution"
         * (on by default) lowers the motion-analysis size by itself on a device that cannot keep up, and raises it again.
         */
        val DEFAULT = QUALITY
    }
}

/** Target output rates offered in the UI. Whether one is usable depends on the panel (see [FpsBoosterPlanner]). */
object BoosterTargets {
    val ALL: List<Int> = listOf(30, 45, 60, 90, 120)
    const val DEFAULT = 60
    fun sanitize(fps: Int): Int = if (fps in ALL) fps else DEFAULT

    /** A stored Multiple target: one of [ALL], else 0 (Auto). Corrupt or missing values mean Auto. */
    fun sanitizeMultiple(fps: Int?): Int = if (fps != null && fps in ALL) fps else 0

    /**
     * The highest target the panel shows evenly (see [com.beatraxus.app.motionboost.MotionBoostTiming.isCleanRate]): 120 on a
     * 120 Hz panel, 60 on 60 / 90 Hz (90 Hz shows 90 and 45 evenly too, so 90), 30 as the last resort. Used as the first
     * target when nothing has been chosen yet, instead of a measured recommendation.
     */
    fun maxCleanTarget(panelRates: List<Float>): Int =
        ALL.filter { com.beatraxus.app.motionboost.MotionBoostTiming.isCleanRate(panelRates, it) }.maxOrNull() ?: 30
}

/**
 * Persistent user preferences. There is intentionally no "motion strength" slider: the interpolator has no
 * such parameter (warp trust is decided per pixel from measured consistency), so exposing one would be fake.
 */
data class FpsBoosterSettings(
    val mode: BoosterMode = BoosterMode.OFF,
    val targetFps: Int = BoosterTargets.DEFAULT,
    val engine: BoosterEngine = BoosterEngine.AUTO,
    val quality: BoosterQuality = BoosterQuality.DEFAULT,
    /** Let the controller lower the processing resolution (and finally stop) when the device cannot keep up. */
    val adaptiveResolution: Boolean = false,
    /** Cap target FPS at 60, force Performance quality and never raise quality automatically. */
    val batterySaver: Boolean = false,
    /** Show the live statistics overlay in the settings sheet. */
    val showStats: Boolean = true,
    /**
     * Learned fusion of the optical-flow candidates (see `docs/FPS_BOOSTER.md` section 13). On by default and only
     * honoured when the device test says the GPU can afford it ([BoosterRecommender.aiFusionVerdict]).
     */
    val aiFusion: Boolean = true,
    /**
     * Keep the sound in step with the picture: the booster holds every frame back by a few tens of milliseconds, and
     * with this on the player's clock is moved by the same amount (see [com.beatraxus.app.engine.AutoDelayRamp]).
     * Off by default; the user's own audio delay stays on top of it.
     */
    val avSync: Boolean = false,
    /** [BoosterStyle.GENERATE]: any target rate (the original behaviour). [BoosterStyle.MULTIPLE]: target / source times the video's rate (whole or fractional), phase-aligned. */
    val style: BoosterStyle = BoosterStyle.GENERATE,
    /** Multiple style: the TARGET FPS the user picked (one of [BoosterTargets.ALL]); 0 = Auto, the highest one the display and the device sustain. */
    val multipleTarget: Int = 0,
    /**
     * The "Multiple" toggle. Generate is always the method; with this on, Multiple (see [MultipleFallback]) runs only while the
     * device cannot render the target, and Generate returns once it can. [style] and [multipleTarget] are legacy values that the
     * app no longer offers (a stored Multiple method becomes this toggle, see [fromStored]).
     */
    val multipleFallback: Boolean = false
) {
    val isOn: Boolean get() = mode != BoosterMode.OFF

    companion object {
        /** Builds settings from raw stored values; unknown / missing / corrupt values fall back to defaults. */
        fun fromStored(
            mode: String?, targetFps: Int?, engine: String?, quality: String?,
            adaptive: Boolean?, batterySaver: Boolean?, showStats: Boolean?, aiFusion: Boolean? = null, avSync: Boolean? = null,
            style: String? = null, multipleTarget: Int? = null, multipleFallback: Boolean? = null
        ) = FpsBoosterSettings(
            mode = BoosterMode.fromName(mode),
            targetFps = BoosterTargets.sanitize(targetFps ?: BoosterTargets.DEFAULT),
            engine = BoosterEngine.fromName(engine),
            quality = BoosterQuality.fromName(quality),
            adaptiveResolution = adaptive ?: false,
            batterySaver = batterySaver ?: false,
            showStats = showStats ?: true,
            aiFusion = aiFusion ?: true,
            avSync = avSync ?: false,
            // Multiple is no longer a method of its own: a stored "Multiple" method becomes the toggle (Generate stays the method).
            style = BoosterStyle.GENERATE,
            multipleTarget = BoosterTargets.sanitizeMultiple(multipleTarget),
            multipleFallback = multipleFallback ?: (BoosterStyle.fromName(style) == BoosterStyle.MULTIPLE)
        )

        /**
         * One-time migration from the old single-choice preference.
         * Returns null when there is nothing to migrate.
         */
        fun migrateLegacy(legacyMode: String?, legacyExtreme: Boolean): FpsBoosterSettings? {
            val fps = when (legacyMode) {
                "FPS_45" -> 45
                "FPS_60" -> 60
                "FPS_90" -> 90
                "FPS_120" -> 120
                else -> return null
            }
            return FpsBoosterSettings(
                mode = BoosterMode.ON,
                targetFps = fps,
                engine = BoosterEngine.AUTO,
                quality = BoosterQuality.PERFORMANCE
            )
        }
    }
}

/** SharedPreferences keys (same file as the rest of the video player settings: "beatraxus"). */
object FpsBoosterPrefs {
    const val MODE = "fpsb_mode"
    const val TARGET = "fpsb_target"
    const val ENGINE = "fpsb_engine"
    const val QUALITY = "fpsb_quality"
    const val ADAPTIVE = "fpsb_adaptive"
    const val BATTERY = "fpsb_battery"
    const val SHOW_STATS = "fpsb_stats"
    const val AI_FUSION = "fpsb_ai_fusion"
    const val AV_SYNC = "fpsb_av_sync"
    const val STYLE = "fpsb_style"
    /**
     * LEGACY (never read as a target): before the fractional Multiple mode this held the whole multiplier (2, 3, 4 or 5). It is
     * dropped on the first save; [MULTIPLE_TARGET] replaces it. An old 2 must never become "2 FPS".
     */
    const val MULTIPLE = "fpsb_multiple"
    /** Multiple style: the target FPS (30 / 45 / 60 / 90 / 120), 0 = Auto. */
    const val MULTIPLE_TARGET = "fpsb_multiple_target"
    /** The Multiple toggle (on = Multiple runs only while the target is not reachable). */
    const val MULTIPLE_FALLBACK = "fpsb_multiple_fallback"
    const val MIGRATED = "fpsb_migrated_v1"
    const val BENCH = "fpsb_bench"
    const val BENCH_SKIPPED = "fpsb_bench_skipped"
}

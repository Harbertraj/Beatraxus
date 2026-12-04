package com.beatraxus.app.motionboost

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure timing / capability maths for the FPS Booster, kept free of Android classes so it can be
 * unit tested on the JVM.
 */
object MotionBoostTiming {

    /** Extra safety margin (ns) added to the presentation hold so a late decoder frame does not stutter. */
    private const val HOLD_MARGIN_NS = 4_000_000L
    private const val MAX_HOLD_NS = 150_000_000L

    /** A source frame this many ns after the previous one (or earlier than it) is a seek / pause / new clip. */
    const val DISCONTINUITY_NS = 1_000_000_000L

    /**
     * How long (ns) the renderer holds playback back so that the *next* source frame has already
     * arrived when an interpolated frame between the two is needed.
     *
     * ExoPlayer hands the renderer a frame [leadNs] before it should be on screen, so the hold is the
     * source frame interval minus that lead, plus one vsync of pipeline latency and a small margin.
     * [estimateNs] is extra time the pair's motion estimate needs after the second frame arrived (0 for engines
     * that have none, e.g. the Classic one).
     */
    fun holdNs(frameIntervalNs: Long, leadNs: Long, vsyncPeriodNs: Long, estimateNs: Long = 0L): Long =
        (frameIntervalNs - leadNs + vsyncPeriodNs + HOLD_MARGIN_NS + estimateNs).coerceIn(0L, MAX_HOLD_NS)

    /** Position (0..1) of [targetNs] between the previous and current source frame. */
    fun alpha(targetNs: Long, prevTsNs: Long, curTsNs: Long): Float {
        val span = curTsNs - prevTsNs
        if (span <= 0L) return 1f
        return ((targetNs - prevTsNs).toDouble() / span.toDouble()).coerceIn(0.0, 1.0).toFloat()
    }

    /** Sources that are already (nearly) at the target rate need no interpolation. */
    fun shouldBypass(sourceFps: Float, targetFps: Int): Boolean =
        sourceFps <= 0f || sourceFps >= targetFps * 0.95f

    /** True when the gap between two source timestamps is a normal frame step rather than a seek or pause. */
    fun isContinuous(prevTsNs: Long, newTsNs: Long): Boolean {
        val delta = newTsNs - prevTsNs
        return delta in 1 until DISCONTINUITY_NS
    }

    /**
     * Drift-free output frame step for frame pacing on panel refresh grids (e.g. 60 FPS on 120 Hz).
     */
    fun stepNs(intervalNs: Long, vsyncPeriodNs: Long): Long {
        val ratio = intervalNs.toDouble() / vsyncPeriodNs
        val n = Math.round(ratio)
        return if (n >= 1 && abs(ratio - n) < 0.03) n * vsyncPeriodNs else intervalNs
    }

    /**
     * Frame pacing: true when the output frame scheduled for [dueNs] should be drawn on the vsync at
     * [vsyncNs]. A frame is drawn on the vsync nearest to its due time, so 90 FPS on a 120 Hz panel
     * really produces 90 frames/s (a plain "time since last frame" gate would round it down to 60).
     */
    fun isDue(vsyncNs: Long, dueNs: Long, vsyncPeriodNs: Long): Boolean =
        vsyncNs + vsyncPeriodNs / 2 >= dueNs

    /** Due time of the output frame after the one that was due at [dueNs] and has just been drawn on [vsyncNs]. */
    fun nextDue(dueNs: Long, vsyncNs: Long, intervalNs: Long): Long {
        val next = dueNs + intervalNs
        // Fell far behind (pause, seek, GPU stall, target above the panel rate): re-anchor instead of bursting.
        return if (vsyncNs - next > 2 * intervalNs) vsyncNs + intervalNs else next
    }

    /**
     * Due time of the frame after the one drawn on [vsyncNs], when [stepNs] is a whole number of vsync periods (see
     * [com.beatraxus.app.fpsbooster.CadenceGovernor]). Anchored to the vsync that really showed the frame, not to its
     * due time: a measured vsync period that is a few microseconds off can no longer drift the cadence against the
     * panel, and a frame that missed its vsync delays the cadence once instead of being "caught up" by a short hold.
     */
    fun nextDueOnGrid(vsyncNs: Long, stepNs: Long): Long = vsyncNs + stepNs

    /**
     * Like [nextDueOnGrid], but a frame that was drawn LATE does not push the whole cadence back.
     *
     * [nextDueOnGrid] anchors the next frame to the vsync that really showed this one. After a frame that was a vsync late
     * (a skipped Choreographer callback, a GPU hiccup) the grid therefore moved by that vsync for good, and every later hiccup
     * moved it again: a 60 FPS target on a 120 Hz panel measured 52 FPS rendered with a handful of isolated late frames per
     * second. Here a frame that is late by more than half a vsync but by less than one whole output step keeps the old grid
     * ([dueNs] + [stepNs]), so the next frame is drawn straight after it and the lost time is caught up. A frame on time
     * (within half a vsync) is anchored to its vsync exactly as before, which is what keeps a slightly wrong vsync estimate
     * from drifting the cadence; a frame a whole step or more behind (stall, pause, seek, sustained overload) re-anchors on
     * its vsync instead of bursting. [dueNs] = 0 (the first frame) anchors on the vsync.
     */
    fun nextDueCatchUp(dueNs: Long, vsyncNs: Long, stepNs: Long, vsyncPeriodNs: Long): Long {
        if (dueNs <= 0L || stepNs <= 0L) return vsyncNs + stepNs
        val late = vsyncNs - dueNs
        return if (late > vsyncPeriodNs / 2 && late < stepNs) dueNs + stepNs else vsyncNs + stepNs
    }

    /**
     * True when [hz] shows [targetFps] evenly: [hz] is a whole multiple of the target (within 2 %), so every output
     * frame is held for the same number of vsyncs.
     */
    fun isCleanMultiple(hz: Float, targetFps: Int): Boolean {
        if (targetFps <= 0 || hz <= 0f) return false
        val ratio = hz / targetFps
        val multiple = ratio.roundToInt()
        return multiple >= 1 && abs(ratio - multiple) < 0.02f
    }

    /**
     * Whether [targetFps] can be shown with an even cadence on a panel offering [modes] (Hz): some mode is a whole
     * multiple of the target. 30 / 60 / 120 are clean on a 60 / 120 panel, 45 and 90 need a 90 Hz mode. Prefer this
     * over [isRateSupported] (which only checks the panel's peak rate) when deciding which targets to offer.
     */
    fun isCleanRate(modes: List<Float>, targetFps: Int): Boolean =
        targetFps > 0 && modes.any { isCleanMultiple(it, targetFps) }

    /**
     * The panel refresh rate (Hz) to ask the system for when playing at [targetFps]: an exact match
     * first, then the lowest integer multiple (45 -> 90, 60 -> 120), then the lowest rate above the
     * target, then the highest the panel has. Null when there is nothing to choose.
     */
    fun pickRefreshRate(modes: List<Float>, targetFps: Int): Float? {
        if (targetFps <= 0 || modes.isEmpty()) return null
        modes.filter { abs(it - targetFps) < 0.5f }.maxOrNull()?.let { return it }
        modes.filter { hz ->
            val ratio = hz / targetFps
            val multiple = ratio.roundToInt()
            multiple >= 1 && abs(ratio - multiple) < 0.02f
        }.minOrNull()?.let { return it }
        modes.filter { it >= targetFps }.minOrNull()?.let { return it }
        return modes.maxOrNull()
    }

    /**
     * The panel refresh rate (Hz) to pin the *whole app window* to while a booster plays at [targetFps].
     *
     * The window also carries the player controls, the option sheets and every Compose animation, so it must not be
     * dragged down to the video rate: [pickRefreshRate] returns the lowest match, which put a 30 FPS target on a
     * 30 / 60 Hz window and made the entire player UI run at that rate. The booster paces its own output on vsync
     * ([isDue]), so any integer multiple of [targetFps] shows it evenly. Choose the multiple closest to [uiHz] (the
     * rate the app would run at anyway; ties go to the higher one). With no multiple at all, use the mode closest to
     * [uiHz]. [uiHz] null means "as fast as possible".
     */
    fun pickWindowRefreshRate(modes: List<Float>, targetFps: Int, uiHz: Float?): Float? {
        if (targetFps <= 0 || modes.isEmpty()) return null
        val want = uiHz ?: modes.max()
        val multiples = modes.filter { isCleanMultiple(it, targetFps) }
        return multiples.ifEmpty { modes }.minWithOrNull(compareBy<Float>({ abs(it - want) }, { -it }))
    }

    /**
     * Whether [targetFps] can be offered on a panel with the given refresh [modes] (Hz): any target up to the panel's
     * highest rate. A 120 Hz panel offers every target, a 90 Hz panel greys out only 120, a 60 Hz panel greys out 90
     * and 120. Low targets (30 / 45 / 60) are therefore never unavailable. Targets above the panel rate cannot be shown.
     */
    fun isRateSupported(modes: List<Float>, targetFps: Int): Boolean {
        if (targetFps <= 0) return true
        val peak = modes.maxOrNull() ?: 60f
        return targetFps <= peak + 0.5f
    }
}

package com.beatraxus.app.fpsbooster

/** What [MultipleFallback.onWindow] asks the manager to do. */
enum class FallbackAction { NONE, ENGAGE, RELEASE }

/**
 * The "Multiple" toggle (pure Kotlin, unit tested on the JVM).
 *
 * Generate is always the normal method. With the toggle on, Multiple (see [MultipleMode], [PhaseLock]) takes over only while the
 * device cannot render the target: the presented frame rate stays below the target for [ENGAGE_AFTER] windows in a row, with the
 * quality ladder already at its floor. Multiple then lowers the output to the highest target the device really reached that is
 * also a clean multiple of the video (see [pickTarget]) and places the new frames by exact timestamps. When the device has been
 * calm for [RELEASE_AFTER] windows and the original target fits its draw budget again, Generate and the original target return.
 * A return that fails soon after (the target engages again within [TRIAL_WINDOWS]) doubles the wait, up to 8x, so a phone that
 * cannot hold a rate is not sent back to it every few seconds.
 *
 * This class only decides WHEN. The manager applies it; nothing in the Generate path is changed.
 */
class MultipleFallback(enabled: Boolean) {
    var enabled: Boolean = enabled
        private set
    /** True while Multiple is running instead of Generate. */
    var active: Boolean = false
        private set

    private var short = 0
    private var calm = 0
    private var sinceChange = COOLDOWN
    private var trial = 0
    private var failures = 0

    /**
     * One statistics window. [renderedFps] is what was presented, [expectedFps] what the presenter should reach (target, limited
     * by the panel). [canReturn] says the original target would fit again (draw budget, panel). Returns what to do; the caller
     * confirms with [engaged] / [declined] / [released].
     */
    fun onWindow(
        renderedFps: Float,
        expectedFps: Float,
        verdict: LoadVerdict,
        ladderAtFloor: Boolean,
        thermalCalm: Boolean,
        canReturn: Boolean
    ): FallbackAction {
        if (!enabled) return FallbackAction.NONE
        sinceChange++
        val shortfall = isShort(renderedFps, expectedFps)
        if (!active) {
            if (trial > 0 && --trial == 0) failures = 0
            short = if (shortfall && ladderAtFloor) short + 1 else 0
            val needed = if (verdict == LoadVerdict.SEVERE) 1 else ENGAGE_AFTER
            return if (short >= needed && sinceChange >= COOLDOWN) FallbackAction.ENGAGE else FallbackAction.NONE
        }
        calm = if (!shortfall && verdict == LoadVerdict.CALM && thermalCalm) calm + 1 else 0
        return if (calm >= releaseAfter() && canReturn && sinceChange >= COOLDOWN) FallbackAction.RELEASE else FallbackAction.NONE
    }

    /** Multiple is now running. A re-engage right after a release counts as a failed return. */
    fun engaged() {
        if (trial > 0) failures = (failures + 1).coerceAtMost(MAX_DOUBLINGS)
        trial = 0
        active = true
        short = 0; calm = 0; sinceChange = 0
    }

    /** There was no lower target to fall back to: stay in Generate and look again later. */
    fun declined() { short = 0; sinceChange = 0 }

    /** Generate and the original target are back. */
    fun released() {
        active = false
        short = 0; calm = 0; sinceChange = 0
        trial = TRIAL_WINDOWS
    }

    private fun releaseAfter(): Int = RELEASE_AFTER shl failures

    companion object {
        /** Presented frames per second below this share of the expected rate count as "target not reached". */
        const val SHORTFALL_RATIO = 0.93f
        /** Consecutive windows short of the target (with the ladder at its floor) before Multiple engages. */
        const val ENGAGE_AFTER = 2
        /** Calm windows in a row before the original target and Generate are tried again. */
        const val RELEASE_AFTER = 20
        /** Windows between two changes. */
        const val COOLDOWN = 3
        /** Windows after a release in which a new engage counts as a failed return. */
        const val TRIAL_WINDOWS = 20
        const val MAX_DOUBLINGS = 3

        fun isShort(renderedFps: Float, expectedFps: Float): Boolean =
            expectedFps > 0f && renderedFps < expectedFps * SHORTFALL_RATIO

        /**
         * The output rate to fall back to: the highest target BELOW [currentTarget] that the panel shows evenly, that is at least
         * 1.2x the video's rate (see [MultipleMode.options]) and that the device reached ([renderedFps]). When the device reached
         * less than every option, the lowest option. Null when the rate of the video is unknown or no lower option exists.
         */
        fun pickTarget(sourceFps: Float, panelRates: List<Float>, currentTarget: Int, renderedFps: Float): Int? {
            if (sourceFps <= 0f || currentTarget <= 1) return null
            val options = MultipleMode.options(SourceRate.snap(sourceFps), panelRates, currentTarget - 1)
            if (options.isEmpty()) return null
            return (options.lastOrNull { it.targetFps <= renderedFps + 0.5f } ?: options.first()).targetFps
        }
    }
}

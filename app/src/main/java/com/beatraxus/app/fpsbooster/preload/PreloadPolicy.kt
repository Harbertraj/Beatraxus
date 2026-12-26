package com.beatraxus.app.fpsbooster.preload

/** Numbers and decisions of "Preload frames" (pure Kotlin, unit tested). All times are µs of video. */
object PreloadPolicy {
    /** How far ahead of the picture on screen frames are generated. */
    const val AHEAD_US = 5_000_000L
    /** Generation starts this far ahead of the player; the original video plays until it gets there. */
    const val LEAD_US = 3_000_000L
    /** Source pictures this far before the start are still analysed, so the first output has its pair. */
    const val WARM_UP_NS = 250_000_000L
    /** The prepared picture takes over once this much of it is ready ... */
    const val SWITCH_AHEAD_US = 2_000_000L
    /** ... and gives way to the original video again below this. */
    const val LOW_US = 200_000L
    /** Playing time without getting ready after which the attempt counts as failed. */
    const val GIVE_UP_MS = 20_000L
    /** This many run-outs within [WINDOW_MS] mean the phone cannot keep up. */
    const val MAX_UNDERRUNS = 3
    const val WINDOW_MS = 60_000L

    /** Time to move from the original video to the prepared picture. */
    fun shouldSwitch(positionUs: Long, startUs: Long, readyUs: Long, finished: Boolean, playing: Boolean): Boolean =
        playing && positionUs >= startUs - 100_000L &&
            (readyUs - positionUs >= SWITCH_AHEAD_US || (finished && readyUs > positionUs))

    fun ranOut(positionUs: Long, readyUs: Long, finished: Boolean): Boolean = !finished && readyUs - positionUs < LOW_US

    /** [timesMs] are the earlier run-outs; adds [nowMs], forgets old ones and says whether to give up. */
    fun onUnderrun(timesMs: ArrayDeque<Long>, nowMs: Long): Boolean {
        timesMs.addLast(nowMs)
        while (timesMs.isNotEmpty() && nowMs - timesMs.first() > WINDOW_MS) timesMs.removeFirst()
        return timesMs.size >= MAX_UNDERRUNS
    }

    /** Index of the first output frame (at [fps], counted from [firstNs]) that is not before [startNs]. */
    fun firstIndex(firstNs: Long, startNs: Long, fps: Int): Long {
        if (startNs <= firstNs) return 0
        return ((startNs - firstNs) * fps + 999_999_999L) / 1_000_000_000L
    }
}

package com.beatraxus.app.fpsbooster.preload

/** Numbers and decisions of "Preload frames" (pure Kotlin, unit tested). All times are µs of video. */
object PreloadPolicy {
    /** How far ahead of the picture on screen frames are generated. */
    const val AHEAD_US = 5_000_000L
    /** Playback waits below this much prepared video ... */
    const val LOW_US = 200_000L
    /** ... and goes on once this much is ready again. */
    const val RESUME_US = 2_000_000L
    /** This many run-outs within [WINDOW_MS] mean the phone cannot keep up. */
    const val MAX_UNDERRUNS = 3
    const val WINDOW_MS = 60_000L

    fun shouldHold(aheadUs: Long, finished: Boolean): Boolean = !finished && aheadUs < LOW_US

    fun canResume(aheadUs: Long, finished: Boolean): Boolean = finished || aheadUs >= RESUME_US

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

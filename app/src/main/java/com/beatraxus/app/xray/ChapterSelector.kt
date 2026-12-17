package com.beatraxus.app.xray

/**
 * Turns the raw boundaries found by the local scene detector into a usable chapter list. A film is full of camera cuts;
 * chapters should be scenes, so the strongest changes win and weaker ones that sit close to them are dropped. Kept free of
 * Android types so it can be unit tested.
 */
object ChapterSelector {
    /** A detected change: when it happened and how strong it was (0..100 picture change, already kind-weighted). */
    data class Candidate(val timeMs: Long, val strength: Double)

    private const val MIN_CHAPTERS = 6
    private const val MAX_CHAPTERS = 60
    private const val TARGET_CHAPTER_MS = 120_000L
    private const val MIN_GAP_FLOOR_MS = 30_000L
    private const val MIN_GAP_CEIL_MS = 120_000L
    private const val GAP_DIVISOR = 90L

    /** Most chapters (including the one at 0:00) a video of this length gets: about one per two minutes, 6..60. */
    fun maxChapters(durationMs: Long): Int = (durationMs / TARGET_CHAPTER_MS).toInt().coerceIn(MIN_CHAPTERS, MAX_CHAPTERS)

    /** Chapters are never closer together than this: 1/90 of the video, between 30 s and 2 min (a 2 h film: 80 s). */
    fun minGapMs(durationMs: Long): Long = (durationMs / GAP_DIVISOR).coerceIn(MIN_GAP_FLOOR_MS, MIN_GAP_CEIL_MS)

    /** Weights a change by how likely it is a real scene change rather than a camera cut inside one scene. */
    fun weight(kind: SceneBoundaryTracker.Kind): Double = when (kind) {
        SceneBoundaryTracker.Kind.BLACK -> 1.6
        SceneBoundaryTracker.Kind.GRADUAL -> 1.3
        SceneBoundaryTracker.Kind.HARD_CUT -> 1.0
    }

    /**
     * The times (ascending, never 0) at which chapters start, in addition to the one at 0:00. Strongest first; a candidate is
     * skipped when it is within [minGapMs] of the start, of the end, or of one already chosen.
     */
    fun select(candidates: List<Candidate>, durationMs: Long): List<Long> {
        if (durationMs <= 0L || candidates.isEmpty()) return emptyList()
        val gap = minGapMs(durationMs)
        val room = maxChapters(durationMs) - 1
        val chosen = ArrayList<Long>()
        for (c in candidates.sortedWith(compareByDescending<Candidate> { it.strength }.thenBy { it.timeMs })) {
            if (chosen.size >= room) break
            if (c.timeMs < gap || durationMs - c.timeMs < gap) continue
            if (chosen.any { kotlin.math.abs(it - c.timeMs) < gap }) continue
            chosen.add(c.timeMs)
        }
        return chosen.sorted()
    }
}

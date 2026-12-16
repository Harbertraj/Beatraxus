package com.beatraxus.app.xray

/**
 * Maps a playback position to the active scene.
 *
 * It is a pure function of the position reported by the player, so it cannot drift: there is no
 * timer here. Pause, resume, buffering, seeking in either direction and playback-speed changes all
 * reduce to "the player reports media position P", and the answer depends only on P. Frame rate does
 * not matter either because ExoPlayer positions and scene boundaries are both in milliseconds.
 *
 * Scenes are expected sorted by start. Start is inclusive and end is exclusive, so adjacent scenes
 * never both match. A position inside a gap between scenes yields [NONE].
 */
class SceneTimeline(private val starts: LongArray, private val ends: LongArray) {
    val size: Int get() = starts.size

    fun startOf(index: Int) = starts[index]
    fun endOf(index: Int) = ends[index]

    /** Binary search, O(log n). */
    fun indexAt(positionMs: Long): Int {
        if (starts.isEmpty() || positionMs < starts[0]) return NONE
        var lo = 0
        var hi = starts.size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) ushr 1
            if (starts[mid] <= positionMs) lo = mid else hi = mid - 1
        }
        return if (positionMs < ends[lo]) lo else NONE
    }

    /** 0f..1f progress through scene [index] at [positionMs]. */
    fun progressIn(index: Int, positionMs: Long): Float {
        if (index !in starts.indices) return 0f
        val len = (ends[index] - starts[index]).coerceAtLeast(1L)
        return ((positionMs - starts[index]).toFloat() / len).coerceIn(0f, 1f)
    }

    companion object {
        const val NONE = -1

        fun ofScenes(scenes: List<XRayScene>): SceneTimeline {
            val sorted = scenes.sortedBy { it.startMs }
            return SceneTimeline(LongArray(sorted.size) { sorted[it].startMs }, LongArray(sorted.size) { sorted[it].endMs })
        }

        /**
         * Local detection only stores scene starts. Each scene is taken to run until the next start and the
         * last one until [durationMs]; there are no gaps by construction.
         */
        fun ofStarts(startsMs: List<Long>, durationMs: Long): SceneTimeline {
            val s = startsMs.distinct().sorted()
            val e = LongArray(s.size) { i -> if (i + 1 < s.size) s[i + 1] else maxOf(durationMs, s[i] + 1) }
            return SceneTimeline(s.toLongArray(), e)
        }
    }
}

/**
 * Remembers the current scene so the common case (position still inside it) costs two comparisons,
 * and reports a change only when the index really changes, which keeps Compose recompositions
 * limited to actual scene transitions rather than every position tick.
 */
class SceneTracker(private val timeline: SceneTimeline) {
    var current: Int = SceneTimeline.NONE
        private set

    /** Returns the active scene index for [positionMs] (or [SceneTimeline.NONE]); [current] holds the latest answer. */
    fun update(positionMs: Long): Int {
        val i = current
        if (i != SceneTimeline.NONE && positionMs >= timeline.startOf(i) && positionMs < timeline.endOf(i)) return i
        current = timeline.indexAt(positionMs)
        return current
    }
}

/**
 * Validates scenes before they are trusted: drops invalid ranges, sorts, and removes overlaps
 * by clamping each scene's end to the next scene's start. Returns the cleaned list plus how many were dropped.
 */
object SceneValidator {
    data class Result(val scenes: List<XRayScene>, val dropped: Int)

    fun clean(input: List<XRayScene>): Result {
        var dropped = 0
        val valid = input.filter { (it.startMs >= 0 && it.endMs > it.startMs).also { ok -> if (!ok) dropped++ } }
            .sortedBy { it.startMs }
        val out = ArrayList<XRayScene>(valid.size)
        for (i in valid.indices) {
            val s = valid[i]
            val next = valid.getOrNull(i + 1)
            val end = if (next != null && next.startMs < s.endMs) next.startMs else s.endMs
            if (end <= s.startMs) { dropped++; continue } // two scenes starting at the same instant
            out.add(if (end == s.endMs) s else s.copy(endMs = end))
        }
        return Result(out, dropped)
    }
}

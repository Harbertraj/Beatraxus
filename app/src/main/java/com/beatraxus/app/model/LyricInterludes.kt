package com.beatraxus.app.model

/** A stretch of the song with music but no singing. It gets its own row in the lyrics list. */
data class LyricInterlude(
    /** Index of the lyric line it follows; -1 = before the first line (the intro). */
    val afterIndex: Int,
    val startMs: Long,
    val endMs: Long,
    /** After the last line: it stays running until the song ends. */
    val isOutro: Boolean = false
) {
    fun isActive(positionMs: Long): Boolean = positionMs >= startMs && (isOutro || positionMs < endMs)

    fun progress(positionMs: Long): Float =
        if (endMs <= startMs) 0f else ((positionMs - startMs).toFloat() / (endMs - startMs)).coerceIn(0f, 1f)
}

/** [lines] are the input lines, with the ones that run into an interlude shortened to where the singing ends. */
data class LyricTimeline(val lines: List<LrcLine>, val interludes: List<LyricInterlude>)

private const val MIN_INTRO_MS = 3_000L
/** Shortest break when the lyrics file says where the line ends. */
private const val MIN_MARKED_GAP_MS = 3_000L
/** Shortest break when the end of the singing is only an estimate. Higher, so slow singing is not called a break. */
private const val MIN_ESTIMATED_GAP_MS = 6_000L

/**
 * Where the singing of [line] probably ends. Most lyric files only give start times, so a line (and its last word)
 * is stretched up to the next line, hiding any instrumental in between.
 */
private fun estimatedSungEnd(line: LrcLine): Long {
    val words = line.wordTimings
    val estimate = if (words != null && words.size >= 2) {
        val last = words.last()
        val pace = (last.startTime - words.first().startTime) / (words.size - 1)
        val length = maxOf(pace * 2, last.text.length * 220L).coerceIn(1_200L, 4_000L)
        last.startTime + if (last.duration > 0L) minOf(length, last.duration) else length
    } else {
        line.startTime + (line.text.length * 180L + 1_500L).coerceIn(4_000L, 9_000L)
    }
    return if (line.duration > 0L) minOf(estimate, line.endTime) else estimate
}

private fun LrcLine.endingAt(endMs: Long): LrcLine {
    if (duration > 0L && endMs >= endTime) return this
    val words = wordTimings?.toMutableList()
    if (!words.isNullOrEmpty()) {
        val last = words.last()
        val length = (endMs - last.startTime).coerceAtLeast(0L)
        words[words.lastIndex] = last.copy(duration = if (last.duration > 0L) minOf(last.duration, length) else length)
    }
    return copy(duration = (endMs - startTime).coerceAtLeast(0L), wordTimings = words)
}

/** Finds the intro, the breaks between lines and the ending of a timed song. Plain lyrics have none. */
fun buildLyricTimeline(lyrics: List<LrcLine>, songDurationMs: Long): LyricTimeline {
    if (lyrics.isEmpty() || lyrics.none { it.isTimed }) return LyricTimeline(lyrics, emptyList())

    val lines = lyrics.toMutableList()
    val interludes = ArrayList<LyricInterlude>()
    if (lyrics.first().startTime >= MIN_INTRO_MS) {
        interludes.add(LyricInterlude(-1, 0L, lyrics.first().startTime))
    }

    // The latest end so far: overlapping voices must all have finished.
    var sungUntil = 0L
    for (i in lyrics.indices) {
        val line = lyrics[i]
        val next = lyrics.getOrNull(i + 1)
        val marked = next != null && line.duration > 0L && line.endTime < next.startTime
        val end = if (marked) line.endTime else estimatedSungEnd(line)
        sungUntil = maxOf(sungUntil, end)

        val until = next?.startTime ?: songDurationMs
        val minGap = if (marked) MIN_MARKED_GAP_MS else MIN_ESTIMATED_GAP_MS
        if (until - sungUntil >= minGap) {
            interludes.add(LyricInterlude(i, sungUntil, until, isOutro = next == null))
            lines[i] = line.endingAt(end)
        }
    }
    return LyricTimeline(lines, interludes)
}

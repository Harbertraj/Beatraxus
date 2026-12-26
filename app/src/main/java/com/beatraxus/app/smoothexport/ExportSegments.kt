package com.beatraxus.app.smoothexport

/** Pure decisions of the parallel conversion (no Android types, unit tested). */
object ExportSegments {
    /** A part shorter than this is not worth a second decoder, encoder and GPU context. */
    const val MIN_PART_US = 30_000_000L

    /** Most parts at once: up to 1080p, and above it. */
    const val MAX_PARTS = 6
    const val MAX_PARTS_LARGE = 3

    /** How many parts to convert at once. [maxCodecs] is what the decoder and encoder allow. */
    fun partCount(durationUs: Long, width: Int, height: Int, cores: Int, maxCodecs: Int, lowRam: Boolean): Int {
        if (lowRam) return 1
        val bySize = if (width.toLong() * height > 1920L * 1088L) MAX_PARTS_LARGE else MAX_PARTS
        val byLength = (durationUs / MIN_PART_US).coerceAtMost(MAX_PARTS.toLong()).toInt()
        return minOf(bySize, byLength, cores - 2, maxCodecs).coerceAtLeast(1)
    }

    /**
     * Start times of the parts, the first being 0. [keyFrameBefore] returns the last key frame at or before a time.
     * Cuts that would leave a very short part are skipped.
     */
    fun starts(durationUs: Long, parts: Int, keyFrameBefore: (Long) -> Long): List<Long> {
        val result = mutableListOf(0L)
        for (i in 1 until parts) {
            val cut = keyFrameBefore(durationUs / parts * i)
            if (cut - result.last() >= MIN_PART_US / 2 && durationUs - cut >= MIN_PART_US / 2) result += cut
        }
        return result
    }
}

package com.beatraxus.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricInterludesTest {
    private fun line(start: Long, text: String, duration: Long) = LrcLine(start, text, duration = duration)

    @Test
    fun findsIntroStretchedBreakAndOutro() {
        val timeline = buildLyricTimeline(
            listOf(
                line(12_000, "first line", 4_000),
                // Stretched to the next line, as LRC files are: the singing ends long before 46 s.
                line(16_000, "second line here", 30_000),
                line(46_000, "third", 5_000)
            ),
            songDurationMs = 90_000
        )
        assertEquals(
            listOf(
                LyricInterlude(-1, 0, 12_000),
                LyricInterlude(1, 20_380, 46_000),
                LyricInterlude(2, 50_000, 90_000, isOutro = true)
            ),
            timeline.interludes
        )
        assertEquals(4_380, timeline.lines[1].duration)
    }

    @Test
    fun shortensAStretchedLastWord() {
        val words = listOf(WordTiming(1_000, 500, "a"), WordTiming(1_500, 18_000, "bee"))
        val timeline = buildLyricTimeline(
            listOf(LrcLine(1_000, "a bee", words, duration = 19_000), line(20_000, "c", 5_000)),
            songDurationMs = 26_000
        )
        assertEquals(1_200, timeline.lines[0].wordTimings!!.last().duration)
        assertEquals(LyricInterlude(0, 2_700, 20_000), timeline.interludes.single())
    }

    @Test
    fun plainLyricsHaveNoBreaks() {
        val plain = listOf(LrcLine(0, "words", isTimed = false))
        assertTrue(buildLyricTimeline(plain, 200_000).interludes.isEmpty())
    }
}

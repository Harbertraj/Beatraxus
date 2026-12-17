package com.beatraxus.app.xray

import com.beatraxus.app.xray.ChapterSelector.Candidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChapterSelectorTest {
    private val twoHours = 2L * 60 * 60 * 1000

    /** A camera cut roughly every 19 s: the 371 candidates the old detector turned into 371 chapters. */
    private fun manyCuts(count: Int, durationMs: Long) =
        (1..count).map { Candidate(it * durationMs / (count + 1), 15.0 + (it * 7919 % 40)) }

    @Test fun aTwoHourFilmWithHundredsOfCutsGetsAtMostSixtyChapters() {
        val chosen = ChapterSelector.select(manyCuts(371, twoHours), twoHours)
        assertTrue("got ${chosen.size}", chosen.size + 1 <= 60)
        assertTrue("a real film keeps plenty of chapters, got ${chosen.size}", chosen.size >= 40)
    }

    @Test fun chapterLimitsScaleWithLength() {
        assertEquals(60, ChapterSelector.maxChapters(twoHours))
        assertEquals(60, ChapterSelector.maxChapters(5L * 60 * 60 * 1000))
        assertEquals(6, ChapterSelector.maxChapters(3L * 60 * 1000))
        assertEquals(10, ChapterSelector.maxChapters(20L * 60 * 1000))
        assertEquals(80_000L, ChapterSelector.minGapMs(twoHours))
        assertEquals(30_000L, ChapterSelector.minGapMs(10L * 60 * 1000))
    }

    @Test fun chosenChaptersRespectTheMinimumGapAndTheEdges() {
        val gap = ChapterSelector.minGapMs(twoHours)
        val chosen = ChapterSelector.select(manyCuts(371, twoHours), twoHours)
        assertEquals(chosen.sorted(), chosen)
        chosen.zipWithNext().forEach { (a, b) -> assertTrue("$a -> $b", b - a >= gap) }
        assertTrue(chosen.first() >= gap)
        assertTrue(twoHours - chosen.last() >= gap)
    }

    @Test fun theStrongerChangeWinsWhenTwoAreClose() {
        val chosen = ChapterSelector.select(
            listOf(Candidate(600_000, 20.0), Candidate(630_000, 80.0), Candidate(1_200_000, 30.0)), twoHours
        )
        assertEquals(listOf(630_000L, 1_200_000L), chosen)
    }

    @Test fun fadesAndDissolvesOutrankPlainCutsOfTheSameSize() {
        assertTrue(ChapterSelector.weight(SceneBoundaryTracker.Kind.BLACK) > ChapterSelector.weight(SceneBoundaryTracker.Kind.GRADUAL))
        assertTrue(ChapterSelector.weight(SceneBoundaryTracker.Kind.GRADUAL) > ChapterSelector.weight(SceneBoundaryTracker.Kind.HARD_CUT))
    }

    @Test fun nothingToSelectGivesNoExtraChapters() {
        assertTrue(ChapterSelector.select(emptyList(), twoHours).isEmpty())
        assertTrue(ChapterSelector.select(manyCuts(5, twoHours), 0L).isEmpty())
    }

    @Test fun aShortClipKeepsAFewChapters() {
        val clip = 10L * 60 * 1000
        val chosen = ChapterSelector.select(manyCuts(40, clip), clip)
        assertTrue(chosen.size + 1 <= ChapterSelector.maxChapters(clip))
        assertTrue(chosen.isNotEmpty())
    }

    @Test fun trackerReportsHowBigTheChangeWas() {
        val t = SceneBoundaryTracker(minGapMs = 1_000)
        t.seed(0, IntArray(64) { 100 })
        val b = t.onSample(5_000, IntArray(64) { if (it % 2 == 0) 20 else 110 })!!
        assertTrue(b.strength > 15.0)
    }
}

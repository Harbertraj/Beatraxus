package com.beatraxus.app.engine.smart

import com.beatraxus.app.engine.smart.CommunityTags.Tag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommunityTagsTest {

    @Test fun weightsFollowListenerCountsAndDropJunk() {
        val w = CommunityTags.weights(listOf(Tag("Chill", 100), Tag("sad", 50), Tag("seen live", 90), Tag("rare", 2)))
        assertEquals(1f, w["chill"]!!, 1e-6f)
        assertEquals(0.5f, w["sad"]!!, 1e-6f)
        assertFalse(w.containsKey("seen live"))
        assertFalse(w.containsKey("rare"))
    }

    @Test fun withoutCountsTheOrderDecides() {
        val w = CommunityTags.weights(listOf(Tag("a"), Tag("b"), Tag("c")))
        assertEquals(1f, w["a"]!!, 1e-6f)
        assertTrue(w["a"]!! > w["b"]!! && w["b"]!! > w["c"]!!)
    }

    @Test fun agreeingTagsAddUpButNeverPassOne() {
        val m = CommunityTags.moodWeights(mapOf("chill" to 0.5f, "relaxing" to 0.5f, "party" to 1f, "party music" to 1f))
        assertEquals(0.75f, m["Calm"]!!, 1e-6f)
        assertEquals(1f, m["Party"]!!, 1e-6f)
    }

    @Test fun unknownTagsMapToNothing() {
        assertTrue(CommunityTags.moodWeights(mapOf("progressive rock" to 1f)).isEmpty())
    }

    @Test fun artistTagsOnlyFillGapsAndCountLess() {
        val m = CommunityTags.merge(mapOf("sad" to 0.5f), mapOf("sad" to 1f, "rock" to 1f))
        assertEquals(0.6f, m["sad"]!!, 1e-6f)
        assertEquals(0.6f, m["rock"]!!, 1e-6f)
        assertEquals(mapOf("sad" to 0.9f), CommunityTags.merge(mapOf("sad" to 0.9f), emptyMap()))
    }

    @Test fun resultKeepsBothViews() {
        val r = CommunityTags.resultOf(mapOf("sad" to 1f, "hip hop" to 0.8f))
        assertEquals(1f, r.moods["Sad"]!!, 1e-6f)
        assertEquals(0.8f, r.genres["hip hop"]!!, 1e-6f)
        assertTrue(CommunityTags.Result.EMPTY.isEmpty)
    }
}

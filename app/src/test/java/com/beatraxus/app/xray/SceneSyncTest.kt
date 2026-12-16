package com.beatraxus.app.xray

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneSyncTest {
    private fun scene(n: Int, s: Long, e: Long) = XRayScene(n, s, e, emptyList())
    private val timeline = SceneTimeline.ofScenes(listOf(scene(1, 0, 10_000), scene(2, 10_000, 25_000), scene(3, 30_000, 60_000)))

    @Test fun startIsInclusiveAndEndIsExclusive() {
        assertEquals(0, timeline.indexAt(0))
        assertEquals(0, timeline.indexAt(9_999))
        assertEquals(1, timeline.indexAt(10_000))
        assertEquals(1, timeline.indexAt(24_999))
    }

    @Test fun gapsAndOutOfRangePositionsHaveNoActiveScene() {
        assertEquals(SceneTimeline.NONE, timeline.indexAt(25_000))
        assertEquals(SceneTimeline.NONE, timeline.indexAt(29_999))
        assertEquals(2, timeline.indexAt(30_000))
        assertEquals(SceneTimeline.NONE, timeline.indexAt(60_000))
        assertEquals(SceneTimeline.NONE, timeline.indexAt(-5))
        assertEquals(SceneTimeline.NONE, SceneTimeline.ofScenes(emptyList()).indexAt(1000))
    }

    @Test fun unsortedInputIsSorted() {
        val t = SceneTimeline.ofScenes(listOf(scene(2, 10_000, 20_000), scene(1, 0, 10_000)))
        assertEquals(0, t.indexAt(5_000)); assertEquals(1, t.indexAt(15_000))
    }

    @Test fun seekingForwardAndBackwardAlwaysResolvesFromThePositionAlone() {
        val tracker = SceneTracker(timeline)
        assertEquals(0, tracker.update(1_000))
        assertEquals(2, tracker.update(45_000)) // jump forward over a scene
        assertEquals(0, tracker.update(500))    // jump back to the start
        assertEquals(1, tracker.update(12_000))
        assertEquals(1, tracker.update(12_001)) // fast path: still inside
    }

    @Test fun pausingBufferingAndSpeedChangesDoNotAffectTheAnswerBecauseOnlyMediaPositionMatters() {
        val tracker = SceneTracker(timeline)
        // Same media position reported repeatedly (paused / buffering) -> same scene.
        repeat(5) { assertEquals(1, tracker.update(15_000)) }
        // At 2x speed the player advances media position by 2 s per wall second; positions simply land later.
        var pos = 6_000L
        val seen = ArrayList<Int>()
        repeat(4) { pos += 2_000; seen.add(tracker.update(pos)) }
        assertEquals(listOf(0, 1, 1, 1), seen) // 10_000 -> scene 2 starts exactly at 10_000
    }

    @Test fun frameRateDoesNotMatterBecauseBoundariesAndPositionsAreMilliseconds() {
        // 23.976 fps frame boundary at ~10_010 ms and 25 fps at 10_000 ms both land in scene 2.
        assertEquals(1, timeline.indexAt(10_010)); assertEquals(1, timeline.indexAt(10_000))
        assertEquals(0, timeline.indexAt(9_958)) // one 23.976 fps frame earlier
    }

    @Test fun progressIsClampedToZeroAndOne() {
        assertEquals(0.5f, timeline.progressIn(0, 5_000), 0.0001f)
        assertEquals(0f, timeline.progressIn(1, 0), 0f)
        assertEquals(1f, timeline.progressIn(1, 99_000), 0f)
        assertEquals(0f, timeline.progressIn(SceneTimeline.NONE, 5_000), 0f)
    }

    @Test fun localStartsBecomeContiguousScenesUntilTheDuration() {
        val t = SceneTimeline.ofStarts(listOf(0, 30_000, 90_000, 30_000), 120_000)
        assertEquals(3, t.size)
        assertEquals(1, t.indexAt(45_000)); assertEquals(2, t.indexAt(119_999))
        assertEquals(SceneTimeline.NONE, t.indexAt(120_000))
    }

    @Test fun validatorDropsInvalidSortsAndClampsOverlaps() {
        val r = SceneValidator.clean(listOf(
            scene(3, 50_000, 70_000), scene(1, 0, 30_000), scene(2, 20_000, 50_000),
            scene(4, 80_000, 80_000), scene(5, -1, 10), scene(6, 90_000, 85_000)
        ))
        assertEquals(3, r.dropped)
        assertEquals(listOf(1, 2, 3), r.scenes.map { it.number })
        assertEquals(20_000L, r.scenes[0].endMs) // clamped to next start
        assertTrue(r.scenes.zipWithNext().all { (a, b) -> a.endMs <= b.startMs })
    }

    @Test fun twoScenesStartingAtTheSameInstantKeepOnlyOne() {
        val r = SceneValidator.clean(listOf(scene(1, 0, 10_000), scene(2, 0, 20_000)))
        assertEquals(1, r.scenes.size); assertEquals(1, r.dropped)
    }
}

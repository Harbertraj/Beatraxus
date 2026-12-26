package com.beatraxus.app.fpsbooster.preload

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreloadPolicyTest {
    @Test fun switchesOnlyOnceEnoughIsReadyAtTheStartPoint() {
        assertFalse(PreloadPolicy.shouldSwitch(1_000_000L, 3_000_000L, 9_000_000L, false, true))
        assertFalse(PreloadPolicy.shouldSwitch(3_000_000L, 3_000_000L, 4_000_000L, false, true))
        assertTrue(PreloadPolicy.shouldSwitch(3_000_000L, 3_000_000L, 5_000_000L, false, true))
        assertFalse(PreloadPolicy.shouldSwitch(3_000_000L, 3_000_000L, 5_000_000L, false, false))
        assertTrue(PreloadPolicy.shouldSwitch(3_000_000L, 3_000_000L, 4_000_000L, true, true))
    }

    @Test fun runsOutBeforeTheEndOnly() {
        assertTrue(PreloadPolicy.ranOut(5_000_000L, 5_100_000L, false))
        assertFalse(PreloadPolicy.ranOut(5_000_000L, 5_100_000L, true))
        assertFalse(PreloadPolicy.ranOut(5_000_000L, 6_000_000L, false))
    }

    @Test fun givesUpOnlyAfterRepeatedRunOutsInTheWindow() {
        val times = ArrayDeque<Long>()
        assertFalse(PreloadPolicy.onUnderrun(times, 0))
        assertFalse(PreloadPolicy.onUnderrun(times, 10_000))
        assertFalse(PreloadPolicy.onUnderrun(times, 100_000))
        assertFalse(PreloadPolicy.onUnderrun(times, 110_000))
        assertTrue(PreloadPolicy.onUnderrun(times, 120_000))
    }

    @Test fun firstOutputFrameIsNotBeforeTheStart() {
        assertEquals(0L, PreloadPolicy.firstIndex(1_000L, 0L, 60))
        assertEquals(60L, PreloadPolicy.firstIndex(0L, 1_000_000_000L, 60))
        assertEquals(61L, PreloadPolicy.firstIndex(0L, 1_000_000_001L, 60))
    }
}

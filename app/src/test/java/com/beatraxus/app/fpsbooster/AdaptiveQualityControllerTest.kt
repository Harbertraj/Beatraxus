package com.beatraxus.app.fpsbooster

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveQualityControllerTest {
    private val sec = 1_000_000_000L
    private fun win(est: Float = 5f, presented: Int = 60, dropped: Int = 0) =
        WindowStats(sec, 24, presented, 36, dropped, est, est, 2f)

    private fun AdaptiveQualityController.feed(w: WindowStats, thermal: ThermalLevel = ThermalLevel.NONE) =
        onWindow(w, 24f, 60f, thermal)

    private val overload = win(est = 35f) // ordinary overload at 24 FPS
    private val calm = win(est = 5f)

    @Test fun startsAtTheUsersPreset() {
        assertEquals(0, AdaptiveQualityController(BoosterQuality.QUALITY, true, false).index)
        assertEquals(1, AdaptiveQualityController(BoosterQuality.BALANCED, true, false).index)
        assertEquals(2, AdaptiveQualityController(BoosterQuality.PERFORMANCE, true, false).index)
    }

    @Test
    fun learnedStartRungIsUsedButNeverAboveThePresetOrWhenNotAdaptive() {
        assertEquals(2, AdaptiveQualityController(BoosterQuality.QUALITY, true, false, 2).index)
        assertEquals(1, AdaptiveQualityController(BoosterQuality.BALANCED, true, false, 0).index)
        assertEquals(AdaptiveQualityController.LADDER.lastIndex, AdaptiveQualityController(BoosterQuality.QUALITY, true, false, 9).index)
        assertEquals(0, AdaptiveQualityController(BoosterQuality.QUALITY, false, false, 2).index)
        assertEquals(2, AdaptiveQualityController(BoosterQuality.QUALITY, true, true).index)
    }

    @Test fun ladderMatchesThePresets() {
        BoosterQuality.entries.forEach { q ->
            val l = AdaptiveQualityController.LADDER[AdaptiveQualityController.indexFor(q)]
            assertEquals(q.workEdge, l.workEdge)
            assertEquals(q.frameEdge, l.frameEdge)
            assertEquals(q.searchRange, l.searchRange)
            assertEquals(q.subpixel, l.subpixel)
        }
    }

    @Test fun calmWindowsNeverChangeAnything() {
        val c = AdaptiveQualityController(BoosterQuality.BALANCED, true, false)
        repeat(50) {
            val d = c.feed(calm)
            assertTrue(!d.changed); assertNull(d.fallback)
        }
        assertEquals(1, c.index)
    }

    @Test fun overloadStepsDownAtMostOnceEveryCooldown() {
        val c = AdaptiveQualityController(BoosterQuality.BALANCED, true, false)
        c.feed(overload); assertEquals(2, c.index)
        c.feed(overload); assertEquals(2, c.index)   // cooling down
        c.feed(overload); assertEquals(3, c.index)
    }

    @Test
    fun severeLatencyForcesEmergencyDownshiftEvenWithoutAdaptiveResolution() {
        val c = AdaptiveQualityController(BoosterQuality.QUALITY, false, false)

        c.feed(win(est = 60f))

        // 60 ms exceeds 1.25 × the 41.67 ms source interval.
        // QUALITY (1280) -> PERFORMANCE (640).
        assertEquals(2, c.index)
    }

    @Test fun droppedFramesCountAsOverloadEvenWhenEstimateIsFast() {
        val c = AdaptiveQualityController(BoosterQuality.BALANCED, true, false)
        c.feed(win(est = 5f, presented = 50, dropped = 10))
        assertEquals(2, c.index)
    }

    @Test fun neverSwitchesOffBecauseOfLoad() {
        val c = AdaptiveQualityController(BoosterQuality.BALANCED, true, false)
        repeat(60) { assertNull(c.feed(overload).fallback) }
        assertEquals("keeps running at the lowest rung", AdaptiveQualityController.LADDER.lastIndex, c.index)
    }

    @Test fun withoutAdaptiveItKeepsRunningAndNeverLeavesPerformance() {
        val c = AdaptiveQualityController(BoosterQuality.BALANCED, false, false)
        repeat(60) { assertNull(c.feed(overload).fallback) }
        // Load shedding stops at PERFORMANCE: Minimal / Ultra Fast stay reserved for adaptive resolution.
        assertEquals(AdaptiveQualityController.SHED_FLOOR_INDEX, c.index)
    }

    // ---- Load shedding with adaptive resolution off (the 52 of 60 FPS dead zone) ----

    @Test fun oneOverloadedWindowOrTwoShedNothing() {
        val c = AdaptiveQualityController(BoosterQuality.QUALITY, false, false)
        repeat(AdaptiveQualityController.SHED_AFTER - 1) { c.feed(overload) }
        assertTrue(c.aiFusionAllowed)
        assertEquals(0, c.index)
        assertEquals("", c.shedNote)
    }

    @Test fun overloadWithoutAdaptiveShedsFusionThenSubpixelThenRungs() {
        val c = AdaptiveQualityController(BoosterQuality.QUALITY, false, false)
        val steps = AdaptiveQualityController.SHED_COOLDOWN
        // Not severe (35 ms < 1.25 x 41.7 ms), so only load shedding can react.
        repeat(steps) { c.feed(overload) }
        assertTrue("fusion goes first", !c.aiFusionAllowed)
        assertTrue(c.level.subpixel)
        assertEquals(0, c.index)

        repeat(steps) { c.feed(overload) }
        assertTrue("then sub-pixel refinement", !c.level.subpixel)
        assertEquals(0, c.index)
        assertEquals(1280, c.level.workEdge)

        repeat(steps) { c.feed(overload) }
        assertEquals("then one rung", 1, c.index)
        repeat(steps) { c.feed(overload) }
        assertEquals(2, c.index)
        repeat(30) { c.feed(overload) }
        assertEquals("never below Performance", 2, c.index)
    }

    @Test fun belowPresetIsReportedSoTheStatisticsNeverHideALowerRung() {
        val c = AdaptiveQualityController(BoosterQuality.QUALITY, false, false)
        assertTrue(!c.belowPreset)
        repeat(AdaptiveQualityController.SHED_COOLDOWN * 4) { c.feed(overload) }
        assertEquals(2, c.index)
        assertTrue("running Performance while the user chose Quality", c.belowPreset)
        // A user who chose Performance is never \"below\" it.
        val p = AdaptiveQualityController(BoosterQuality.PERFORMANCE, false, false)
        repeat(40) { p.feed(overload) }
        assertTrue(!p.belowPreset)
    }

    @Test fun sheddingNeverTouchesTheShownFrameSize() {
        val c = AdaptiveQualityController(BoosterQuality.QUALITY, false, false)
        repeat(40) { assertEquals(FRAME_EDGE_ORIGINAL, c.feed(overload).level.frameEdge) }
    }

    @Test fun adaptiveResolutionKeepsItsOwnPolicyAndNeverSheds() {
        val c = AdaptiveQualityController(BoosterQuality.QUALITY, true, false)
        repeat(AdaptiveQualityController.SHED_AFTER) { c.feed(overload) }
        assertTrue(c.aiFusionAllowed)
        assertEquals("", c.shedNote)
    }

    @Test fun calmOrBorderlineWindowsResetTheOverloadRun() {
        val c = AdaptiveQualityController(BoosterQuality.QUALITY, false, false)
        repeat(10) { c.feed(overload); c.feed(overload); c.feed(calm) }
        assertTrue(c.aiFusionAllowed)
    }

    @Test fun shedStepsAreUndoneInReverseAfterALongCalmRun() {
        val c = AdaptiveQualityController(BoosterQuality.QUALITY, false, false)
        repeat(12) { c.feed(overload) }                       // fusion, sub-pixel, Balanced, Performance
        assertEquals(2, c.index)
        repeat(AdaptiveQualityController.SHED_RECOVER_AFTER - 1) { c.feed(calm) }
        assertEquals("not yet", 2, c.index)
        c.feed(calm); assertEquals("rung comes back first", 1, c.index)
        repeat(AdaptiveQualityController.SHED_RECOVER_AFTER) { c.feed(calm) }
        assertEquals(0, c.index)
        repeat(AdaptiveQualityController.SHED_RECOVER_AFTER) { c.feed(calm) }
        assertTrue("sub-pixel back", c.level.subpixel)
        assertTrue(!c.aiFusionAllowed)
        repeat(AdaptiveQualityController.SHED_RECOVER_AFTER) { c.feed(calm) }
        assertTrue("fusion last", c.aiFusionAllowed)
        assertEquals("", c.shedNote)
    }

    @Test fun anUndoThatFailsIsBlockedForLonger() {
        val c = AdaptiveQualityController(BoosterQuality.QUALITY, false, false)
        repeat(AdaptiveQualityController.SHED_AFTER) { c.feed(overload) }
        assertTrue(!c.aiFusionAllowed)
        repeat(AdaptiveQualityController.SHED_RECOVER_AFTER) { c.feed(calm) }
        assertTrue("undone", c.aiFusionAllowed)
        repeat(AdaptiveQualityController.SHED_AFTER) { c.feed(overload) }
        assertTrue("overloaded again straight away", !c.aiFusionAllowed)
        repeat(AdaptiveQualityController.SHED_RECOVER_AFTER) { c.feed(calm) }
        assertTrue("blocked this time", !c.aiFusionAllowed)
        repeat(AdaptiveQualityController.SHED_RECOVER_BLOCK) { c.feed(calm) }
        assertTrue("allowed again once the block ran out", c.aiFusionAllowed)
    }

    @Test fun decisionCarriesTheFusionFlagAndFlagsTheSubpixelChangeAsAChange() {
        val c = AdaptiveQualityController(BoosterQuality.QUALITY, false, false)
        val d = (1..AdaptiveQualityController.SHED_COOLDOWN).map { c.feed(overload) }
        assertTrue(!d.last().aiFusionAllowed)
        assertTrue("fusion alone does not change the level", d.none { it.changed })
        val e = (1..AdaptiveQualityController.SHED_COOLDOWN).map { c.feed(overload) }
        assertTrue("dropping sub-pixel changes the level", e.last().changed)
        assertTrue(!e.last().level.subpixel)
    }

    @Test fun severeOverloadStillActsFirstWithoutAdaptive() {
        val c = AdaptiveQualityController(BoosterQuality.QUALITY, false, false)
        c.feed(win(est = 60f))
        assertEquals(2, c.index)
        assertTrue("no shedding in the same window", c.aiFusionAllowed)
    }

    @Test fun highRateWithoutAdaptiveNeverShedsPresetOrAiFusion() {
        val c = AdaptiveQualityController(BoosterQuality.QUALITY, adaptive = false, batterySaver = false)
        repeat(20) {
            val d = c.onWindow(win(est = 60f, presented = 90, dropped = 40), 24f, 90f, ThermalLevel.NONE)
            assertNull(d.fallback)
        }
        assertEquals(0, c.index)
        assertEquals("Quality", c.level.label)
        assertTrue(c.aiFusionAllowed)
        assertTrue(c.level.subpixel)
    }

    @Test fun raisingTheTargetWithoutAdaptiveRestoresFusionShedAtSixty() {
        val c = AdaptiveQualityController(BoosterQuality.QUALITY, adaptive = false, batterySaver = false)
        repeat(AdaptiveQualityController.SHED_AFTER) { c.onWindow(win(presented = 56, dropped = 4), 24f, 60f, ThermalLevel.NONE) }
        assertFalse("fusion is shed at 60 FPS", c.aiFusionAllowed)
        c.onWindow(win(presented = 90), 24f, 90f, ThermalLevel.NONE)
        assertTrue(c.aiFusionAllowed)
        assertEquals(0, c.index)
    }

    @Test fun sixtyFpsSourceOverloadStillDoesNotFallBack() {
        val c = AdaptiveQualityController(BoosterQuality.QUALITY, true, false)
        repeat(40) { assertNull(c.onWindow(win(est = 30f, presented = 70), 60f, 120f, ThermalLevel.NONE).fallback) }
    }

    @Test fun aSingleBadWindowDoesNotStopTheBooster() {
        val c = AdaptiveQualityController(BoosterQuality.PERFORMANCE, true, false)
        assertNull(c.feed(overload).fallback)
        repeat(10) { assertNull(c.feed(calm).fallback) }
    }

    @Test fun climbsBackAfterSustainedHeadroom() {
        val c = AdaptiveQualityController(BoosterQuality.BALANCED, true, false)
        c.feed(overload); assertEquals(2, c.index)
        repeat(AdaptiveQualityController.UPGRADE_AFTER - 1) { c.feed(calm); assertEquals(2, c.index) }
        c.feed(calm)
        assertEquals(1, c.index)
        repeat(30) { c.feed(calm) }
        assertEquals("never above the user's preset", 1, c.index)
    }

    @Test fun doesNotOscillateAfterAFailedUpgrade() {
        val c = AdaptiveQualityController(BoosterQuality.BALANCED, true, false)
        c.feed(overload)
        repeat(AdaptiveQualityController.UPGRADE_AFTER) { c.feed(calm) }
        assertEquals(1, c.index)                       // upgraded
        c.feed(overload); c.feed(overload)              // upgrade did not hold
        assertEquals(2, c.index)
        repeat(20) { c.feed(calm) }
        assertEquals("upgrades are blocked for a while", 2, c.index)
    }

    @Test fun moderateThermalForcesOneStepDownAndBlocksUpgrades() {
        val c = AdaptiveQualityController(BoosterQuality.BALANCED, true, false)
        c.feed(calm, ThermalLevel.MODERATE)
        assertEquals(2, c.index)
        repeat(30) { c.feed(calm, ThermalLevel.MODERATE) }
        assertEquals(2, c.index)
    }

    @Test fun severeThermalFallsBackImmediately() {
        val c = AdaptiveQualityController(BoosterQuality.QUALITY, true, false)
        assertEquals(FallbackReason.THERMAL, c.feed(calm, ThermalLevel.SEVERE).fallback)
    }

    @Test fun batterySaverNeverRaisesQuality() {
        val c = AdaptiveQualityController(BoosterQuality.QUALITY, true, true)
        repeat(60) { c.feed(calm) }
        assertEquals(2, c.index)
    }

    @Test fun thermalStatusMapping() {
        assertEquals(ThermalLevel.NONE, ThermalLevel.fromAndroidStatus(0))
        assertEquals(ThermalLevel.LIGHT, ThermalLevel.fromAndroidStatus(1))
        assertEquals(ThermalLevel.MODERATE, ThermalLevel.fromAndroidStatus(2))
        assertEquals(ThermalLevel.SEVERE, ThermalLevel.fromAndroidStatus(3))
        assertEquals(ThermalLevel.SEVERE, ThermalLevel.fromAndroidStatus(6))
    }

    @Test fun skippedEstimatesCountAsOverload() {
        val c = AdaptiveQualityController(BoosterQuality.QUALITY, true, false)
        // estimates are fast but 3 of 24 source frames (12 %) could not get one: the GPU is saturated
        val w = WindowStats(sec, 24, 60, 36, 0, 5f, 5f, 2f, skippedEstimates = 3)
        val d = c.feed(w)
        assertTrue("steps down", d.changed)
        assertEquals(1, c.index)
    }

    @Test fun fewSkipsDoNotChangeQualityButBlockUpgrade() {
        val c = AdaptiveQualityController(BoosterQuality.QUALITY, true, false)
        c.feed(overload); c.feed(calm); c.feed(calm)   // now at Balanced
        val at = c.index
        repeat(AdaptiveQualityController.UPGRADE_AFTER + 2) {
            c.feed(WindowStats(sec, 24, 60, 36, 0, 5f, 5f, 2f, skippedEstimates = 1))
        }
        assertEquals("a skip is not calm", at, c.index)
    }

    @Test fun repeatedFailedUpgradesBackOffLonger() {
        val c = AdaptiveQualityController(BoosterQuality.BALANCED, true, false)
        c.feed(overload)                                   // 1 -> 2
        var block = AdaptiveQualityController.UPGRADE_BLOCK
        repeat(3) {
            // wait out the block, climb once, fail at once
            var guard = 0
            while (c.index == 2 && guard++ < 1000) c.feed(calm)
            assertEquals(1, c.index)
            c.feed(overload); c.feed(overload)
            assertEquals(2, c.index)
            // right after the failure no upgrade may happen for the whole (doubled) block
            repeat(block - 1) { c.feed(calm); assertEquals("block $block", 2, c.index) }
            block *= 2
        }
    }

    @Test fun mostPairsWithoutEstimateStepsDownTwoRungs() {
        val c = AdaptiveQualityController(BoosterQuality.QUALITY, true, false)
        c.feed(WindowStats(sec, 24, 60, 4, 0, 20f, 20f, 2f, skippedEstimates = 20))   // 83 % skipped
        assertEquals(2, c.index)
    }

    @Test fun someSkipsStepDownOnlyOneRung() {
        val c = AdaptiveQualityController(BoosterQuality.QUALITY, true, false)
        c.feed(WindowStats(sec, 24, 60, 30, 0, 20f, 20f, 2f, skippedEstimates = 6))   // 25 % skipped
        assertEquals(1, c.index)
    }
}

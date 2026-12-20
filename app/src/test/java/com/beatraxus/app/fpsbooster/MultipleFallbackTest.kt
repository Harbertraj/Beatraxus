package com.beatraxus.app.fpsbooster

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MultipleFallbackTest {
    private val hz120 = listOf(60f, 120f)
    private val hz90 = listOf(60f, 90f, 120f)

    private fun FallbackActionHolder.short(verdict: LoadVerdict = LoadVerdict.OVERLOADED) =
        fb.onWindow(renderedFps = 40f, expectedFps = 60f, verdict = verdict, ladderAtFloor = true, thermalCalm = true, canReturn = true)

    private fun FallbackActionHolder.calm(canReturn: Boolean = true) =
        fb.onWindow(renderedFps = 60f, expectedFps = 60f, verdict = LoadVerdict.CALM, ladderAtFloor = true, thermalCalm = true, canReturn = canReturn)

    private class FallbackActionHolder(enabled: Boolean = true) { val fb = MultipleFallback(enabled) }

    // ---- when it engages ----

    @Test fun offToggleNeverActs() {
        val h = FallbackActionHolder(enabled = false)
        repeat(20) { assertEquals(FallbackAction.NONE, h.short(LoadVerdict.SEVERE)) }
        assertFalse(h.fb.active)
    }

    @Test fun engagesOnlyAfterTheTargetWasMissedForSeveralWindows() {
        val h = FallbackActionHolder()
        for (i in 1 until MultipleFallback.ENGAGE_AFTER) assertEquals(FallbackAction.NONE, h.short())
        assertEquals(FallbackAction.ENGAGE, h.short())
    }

    @Test fun aSevereLoadEngagesAtOnce() {
        val h = FallbackActionHolder()
        assertEquals(FallbackAction.ENGAGE, h.short(LoadVerdict.SEVERE))
    }

    @Test fun aReachedTargetNeverEngages() {
        val h = FallbackActionHolder()
        repeat(50) { assertEquals(FallbackAction.NONE, h.calm()) }
    }

    @Test fun aSmallShortfallIsNotAMiss() {
        val h = FallbackActionHolder()
        // 57 of 60 is 95 %: inside the tolerance.
        repeat(20) {
            assertEquals(FallbackAction.NONE, h.fb.onWindow(57f, 60f, LoadVerdict.NORMAL, true, true, true))
        }
    }

    @Test fun theQualityLadderGoesFirst() {
        val h = FallbackActionHolder()
        repeat(20) {
            assertEquals(FallbackAction.NONE, h.fb.onWindow(40f, 60f, LoadVerdict.OVERLOADED, ladderAtFloor = false, thermalCalm = true, canReturn = true))
        }
    }

    @Test fun aGoodWindowResetsTheMissCount() {
        val h = FallbackActionHolder()
        for (i in 1 until MultipleFallback.ENGAGE_AFTER) h.short()
        h.calm()
        for (i in 1 until MultipleFallback.ENGAGE_AFTER) assertEquals(FallbackAction.NONE, h.short())
        assertEquals(FallbackAction.ENGAGE, h.short())
    }

    @Test fun aDeclinedEngageWaitsForTheCooldownBeforeAskingAgain() {
        val h = FallbackActionHolder()
        repeat(MultipleFallback.ENGAGE_AFTER - 1) { h.short() }
        assertEquals(FallbackAction.ENGAGE, h.short())
        h.fb.declined()
        assertFalse(h.fb.active)
        // cooldown windows + the miss count have to build up again
        var asked = 0
        repeat(MultipleFallback.COOLDOWN + MultipleFallback.ENGAGE_AFTER) { if (h.short() == FallbackAction.ENGAGE) asked++ }
        assertTrue(asked >= 1)
    }

    // ---- when it releases ----

    private fun engaged(): FallbackActionHolder {
        val h = FallbackActionHolder()
        repeat(MultipleFallback.ENGAGE_AFTER - 1) { h.short() }
        assertEquals(FallbackAction.ENGAGE, h.short())
        h.fb.engaged()
        return h
    }

    @Test fun staysActiveWhileTheDeviceIsNotCalm() {
        val h = engaged()
        assertTrue(h.fb.active)
        repeat(100) { assertEquals(FallbackAction.NONE, h.short()) }
        assertTrue(h.fb.active)
    }

    @Test fun releasesAfterALongCalmRunWhenTheOriginalTargetFits() {
        val h = engaged()
        for (i in 1 until MultipleFallback.RELEASE_AFTER) assertEquals(FallbackAction.NONE, h.calm())
        assertEquals(FallbackAction.RELEASE, h.calm())
    }

    @Test fun doesNotReleaseWhenTheOriginalTargetWouldNotFit() {
        val h = engaged()
        repeat(MultipleFallback.RELEASE_AFTER * 3) { assertEquals(FallbackAction.NONE, h.calm(canReturn = false)) }
        assertTrue(h.fb.active)
    }

    @Test fun aHotPhoneDoesNotReleaseEither() {
        val h = engaged()
        repeat(MultipleFallback.RELEASE_AFTER * 3) {
            assertEquals(FallbackAction.NONE, h.fb.onWindow(60f, 60f, LoadVerdict.CALM, true, thermalCalm = false, canReturn = true))
        }
    }

    @Test fun aFailedReturnDoublesTheWaitNextTime() {
        val h = engaged()
        repeat(MultipleFallback.RELEASE_AFTER) { h.calm() }
        h.fb.released()
        assertFalse(h.fb.active)
        // the original target fails again right away
        var engage = false
        repeat(MultipleFallback.ENGAGE_AFTER + MultipleFallback.COOLDOWN) { if (h.short() == FallbackAction.ENGAGE) engage = true }
        assertTrue(engage)
        h.fb.engaged()
        for (i in 1 until MultipleFallback.RELEASE_AFTER * 2) assertEquals("window $i", FallbackAction.NONE, h.calm())
        assertEquals(FallbackAction.RELEASE, h.calm())
    }

    @Test fun aSuccessfulReturnForgetsEarlierFailures() {
        val h = engaged()
        repeat(MultipleFallback.RELEASE_AFTER) { h.calm() }
        h.fb.released()
        // stays fine for the whole trial: nothing engages
        repeat(MultipleFallback.TRIAL_WINDOWS + 2) { assertEquals(FallbackAction.NONE, h.calm()) }
        // a later problem is a fresh one: the normal wait applies again
        repeat(MultipleFallback.ENGAGE_AFTER - 1) { h.short() }
        assertEquals(FallbackAction.ENGAGE, h.short())
        h.fb.engaged()
        for (i in 1 until MultipleFallback.RELEASE_AFTER) assertEquals(FallbackAction.NONE, h.calm())
        assertEquals(FallbackAction.RELEASE, h.calm())
    }

    // ---- which target it falls back to ----

    @Test fun picksTheHighestCleanMultipleTheDeviceReached() {
        // 24 FPS on a 120 Hz panel (60 and 120 are clean): 120 not reached, 80 rendered -> 60 (2.5x)
        assertEquals(60, MultipleFallback.pickTarget(24f, hz120, 120, 80f))
        // 90 Hz mode available: 75 rendered -> 60 (45 is below, 60 is the highest <= 75.5)
        assertEquals(60, MultipleFallback.pickTarget(24f, hz90, 120, 75f))
        // 100 rendered of 120 with a 90 Hz mode -> 90 (3.75x)
        assertEquals(90, MultipleFallback.pickTarget(24f, hz90, 120, 100f))
    }

    @Test fun neverPicksTheCurrentTargetOrAHigherOne() {
        assertEquals(60, MultipleFallback.pickTarget(24f, hz120, 120, 500f))
        val t = MultipleFallback.pickTarget(24f, hz120, 60, 500f)
        assertTrue(t == null || t < 60)
    }

    @Test fun fallsToTheLowestOptionWhenTheDeviceReachedLessThanAll() {
        // 24 FPS, panel 60 / 120: options below 120 are 30, 60. Only 20 reached -> the lowest one.
        assertEquals(30, MultipleFallback.pickTarget(24f, hz120, 120, 20f))
    }

    @Test fun nothingToFallBackToWhenTheVideoIsAlreadyNearTheLowestTarget() {
        // A 30 FPS video has no clean target between 1.2x (36) and 60 on a 60 Hz-only panel below 60.
        assertNull(MultipleFallback.pickTarget(30f, listOf(60f), 60, 50f))
    }

    @Test fun unknownSourceRateGivesNoTarget() {
        assertNull(MultipleFallback.pickTarget(0f, hz120, 120, 60f))
    }

    @Test fun anAlmostNominalSourceRateIsSnappedFirst() {
        assertEquals(MultipleFallback.pickTarget(24f, hz120, 120, 80f), MultipleFallback.pickTarget(23.98f, hz120, 120, 80f))
    }

    // ---- planner / settings ----

    private fun caps(rates: List<Float>) = DeviceCaps(rates, glEs3 = true, floatRenderTargets = true)
    private fun src(fps: Float) = SourceInfo(fps, 1920, 1080, false)

    @Test fun thePlanCarriesTheToggleOnlyForTheOpticalFlowEngine() {
        val on = FpsBoosterSettings(mode = BoosterMode.ON, targetFps = 60, engine = BoosterEngine.OPTICAL_FLOW, multipleFallback = true)
        val p = FpsBoosterPlanner.plan(on, caps(hz120), src(24f))
        assertTrue(p.active); assertTrue(p.multipleFallback); assertFalse(p.phaseLock)   // Generate stays the method
        assertEquals(60, p.targetFps)
        assertFalse(FpsBoosterPlanner.plan(on.copy(multipleFallback = false), caps(hz120), src(24f)).multipleFallback)
        assertFalse(FpsBoosterPlanner.plan(on.copy(engine = BoosterEngine.CLASSIC), caps(hz120), src(24f)).multipleFallback)
    }

    @Test fun theToggleDoesNotChangeWhatGenerateDoesWhenOn() {
        val base = FpsBoosterSettings(mode = BoosterMode.ON, targetFps = 90, engine = BoosterEngine.OPTICAL_FLOW)
        val off = FpsBoosterPlanner.plan(base, caps(hz90), src(24f))
        val on = FpsBoosterPlanner.plan(base.copy(multipleFallback = true), caps(hz90), src(24f))
        assertEquals(off.copy(multipleFallback = true), on)
    }
}

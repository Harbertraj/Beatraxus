package com.beatraxus.app.xray

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneBoundaryTrackerTest {
    private fun frame(luma: Int, size: Int = 64) = IntArray(size) { luma }
    /** A frame with a distinct structure so two "different shots" differ even at the same mean brightness. */
    private fun shot(base: Int, size: Int = 64) = IntArray(size) { if (it % 2 == 0) base else (base + 90).coerceAtMost(255) }

    @Test fun hardCutIsDetectedAtTheSampleWhereItHappens() {
        val t = SceneBoundaryTracker(minGapMs = 5_000)
        t.seed(0, frame(100))
        assertNull(t.onSample(2_000, frame(101)))
        val b = t.onSample(4_000, shot(30))
        // Too close to the start (min gap) -> ignored, then accepted later.
        assertNull(b)
        val b2 = t.onSample(8_000, shot(160))
        assertNotNull(b2); assertEquals(SceneBoundaryTracker.Kind.HARD_CUT, b2!!.kind); assertEquals(8_000L, b2.timeMs)
    }

    @Test fun minimumGapSuppressesRapidCutsAndFlashes() {
        val t = SceneBoundaryTracker(minGapMs = 10_000)
        t.seed(0, frame(100))
        assertNotNull(t.onSample(10_000, shot(200)))
        assertNull(t.onSample(12_000, shot(40)))
        assertNull(t.onSample(14_000, shot(220)))
        assertNotNull(t.onSample(25_000, frame(60)))
    }

    @Test fun blackFramesNeverStartAScene() {
        val t = SceneBoundaryTrackerFixture.make()
        t.seed(0, shot(120))
        assertNull("black frame must not be a scene start", t.onSample(10_000, frame(2)))
        val after = t.onSample(12_000, shot(40))
        assertNotNull(after) // first real picture after the fade is the boundary
        assertEquals(12_000L, after!!.timeMs)
    }

    @Test fun fadeOutAndBackInToTheSameShotIsADuplicateNotANewScene() {
        val t = SceneBoundaryTrackerFixture.make()
        val s = shot(120)
        t.seed(0, s)
        assertNull(t.onSample(10_000, frame(1)))
        assertNull("same picture after a dip to black", t.onSample(12_000, s.copyOf()))
    }

    @Test fun gradualDissolveIsCaughtByDriftAgainstTheLastSceneEvenWithoutAHardJump() {
        val t = SceneBoundaryTracker(minGapMs = 5_000, hardThreshold = 15.0, gradualThreshold = 28.0)
        val a = IntArray(64) { 40 }
        val b = IntArray(64) { 200 }
        t.seed(0, a)
        var found: SceneBoundaryTracker.Boundary? = null
        for (step in 1..12) { // each step moves ~13/255*100 = 5% toward b: never a hard cut on its own
            val mix = IntArray(64) { (a[it] + (b[it] - a[it]) * step / 12.0).toInt() }
            val r = t.onSample(step * 2_000L + 4_000, mix)
            if (r != null && found == null) found = r
        }
        assertNotNull(found); assertEquals(SceneBoundaryTracker.Kind.GRADUAL, found!!.kind)
    }

    @Test fun lumaAndDifferenceHelpers() {
        assertEquals(100.0, SceneBoundaryTracker.meanLuma(frame(100)), 0.0001)
        assertEquals(0.0, SceneBoundaryTracker.difference(frame(10), frame(10)), 0.0)
        assertEquals(100.0, SceneBoundaryTracker.difference(frame(0), frame(255)), 0.0001)
        assertEquals(0.0, SceneBoundaryTracker.meanLuma(IntArray(0)), 0.0)
    }

    @Test fun refinerConvergesOnTheTrueCutWithFewProbes() {
        val cut = 7_300L
        var probes = 0
        val r = BoundaryRefiner.refine(0, 10_000, 8) { probes++; it >= cut }
        assertTrue("refined $r should be within 250ms of $cut", r - cut in 0..250)
        assertTrue(probes <= 8)
    }

    @Test fun refinerRespectsTheProbeBudget() {
        var probes = 0
        BoundaryRefiner.refine(0, 1_000_000, 3) { probes++; true }
        assertEquals(3, probes)
    }
}

private object SceneBoundaryTrackerFixture { fun make() = SceneBoundaryTracker(minGapMs = 5_000) }

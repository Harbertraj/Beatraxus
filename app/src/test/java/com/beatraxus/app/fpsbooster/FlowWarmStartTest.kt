package com.beatraxus.app.fpsbooster

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The CPU side of the flow-search warm start: when the previous pair's motion may be used, and with which factor. */
class FlowWarmStartTest {
    private val frameNs = 33_333_333L

    @Test fun onByDefault() {
        assertTrue(FlowWarmStart.ENABLED)
    }

    @Test fun switchedOffMeansNoPrior() {
        assertEquals(0f, FlowWarmStart.ratio(enabled = false, directSuccessor = true, prevDtNs = frameNs, newDtNs = frameNs), 0f)
    }

    @Test fun aPairThatDoesNotFollowThePreviousOneHasNoPrior() {
        assertEquals(0f, FlowWarmStart.ratio(enabled = true, directSuccessor = false, prevDtNs = frameNs, newDtNs = frameNs), 0f)
    }

    @Test fun equalIntervalsKeepTheMotionAsIs() {
        assertEquals(1f, FlowWarmStart.ratio(true, true, frameNs, frameNs), 1e-6f)
    }

    @Test fun displacementIsScaledByTheIntervalRatio() {
        // a real pair after a mid-frame pair (half the interval) doubles the guess; the other way round halves it
        assertEquals(2f, FlowWarmStart.ratio(true, true, frameNs / 2, frameNs), 1e-4f)
        assertEquals(0.5f, FlowWarmStart.ratio(true, true, frameNs, frameNs / 2), 1e-4f)
    }

    @Test fun intervalsThatDifferTooMuchGiveNoPrior() {
        assertEquals(0f, FlowWarmStart.ratio(true, true, frameNs, frameNs * 3), 0f)
        assertEquals(0f, FlowWarmStart.ratio(true, true, frameNs * 3, frameNs), 0f)
    }

    @Test fun unusableIntervalsGiveNoPrior() {
        assertEquals(0f, FlowWarmStart.ratio(true, true, 0L, frameNs), 0f)
        assertEquals(0f, FlowWarmStart.ratio(true, true, frameNs, 0L), 0f)
        assertEquals(0f, FlowWarmStart.ratio(true, true, frameNs, -frameNs), 0f)
    }

    @Test fun forwardGuessIsTheNegatedBackwardField() {
        // the previous backward field points from B back to A; going on from B means the opposite way
        assertEquals(-1f, FlowWarmStart.shaderScale(1f, forward = true), 0f)
        assertEquals(1f, FlowWarmStart.shaderScale(1f, forward = false), 0f)
        assertEquals(-2f, FlowWarmStart.shaderScale(2f, forward = true), 0f)
    }

    @Test fun noRatioMeansTheShaderGetsZero() {
        assertEquals(0f, FlowWarmStart.shaderScale(0f, forward = true), 0f)
        assertEquals(0f, FlowWarmStart.shaderScale(0f, forward = false), 0f)
    }
}

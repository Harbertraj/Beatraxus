package com.beatraxus.app.engine.aieq

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AiEqTasteTest {
    private val flat = FloatArray(10)

    @Test fun neutralTasteChangesNothing() {
        assertSame(flat, AiEqTaste.apply(flat, 0, 0, 0))
    }

    @Test fun bassNudgeMovesTheLowBandsOnly() {
        val g = AiEqTaste.apply(flat, 4, 0, 0) // +2 dB
        assertTrue(g[1] >= 1.9f)
        assertEquals(0f, g[6], 0f)
        assertEquals(0f, g[9], 0f)
    }

    @Test fun presenceAndAirReachTheirRegions() {
        val p = AiEqTaste.apply(flat, 0, 4, 0)
        assertTrue(p[6] >= 1.9f && p[0] == 0f)
        val a = AiEqTaste.apply(flat, 0, 0, -4)
        assertTrue(a[9] <= -1.9f && a[2] == 0f)
    }

    @Test fun tasteAddsToTheSongCurveAndIsLimited() {
        val song = FloatArray(10) { 7.5f }
        AiEqTaste.apply(song, 6, 6, 6).forEach { assertTrue(it <= 8f) }
        val g = AiEqTaste.apply(floatArrayOf(1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f), 0, 0, 2)
        assertEquals(1f, g[0], 0f)
        assertTrue(g[9] > 1.9f)
    }

    @Test fun stepsAreClampedAndLabelled() {
        assertEquals(6, AiEqTaste.clampSteps(40))
        assertEquals(-6, AiEqTaste.clampSteps(-40))
        assertEquals("+1.5 dB", AiEqTaste.label(3))
        assertEquals("-2 dB", AiEqTaste.label(-4))
        assertEquals("0 dB", AiEqTaste.label(0))
    }

    @Test fun wrongSizeIsReturnedUntouched() {
        val odd = FloatArray(3)
        assertSame(odd, AiEqTaste.apply(odd, 4, 4, 4))
    }
}

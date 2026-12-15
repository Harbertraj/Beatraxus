package com.beatraxus.app.depth3d

import com.beatraxus.app.depth3d.ai.DepthTemporalFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DepthTemporalFilterTest {
    private val w = 32
    private val h = 18

    private fun picture(value: Int) = ByteArray(w * h * 4) { value.toByte() }

    private fun ramp(offset: Float = 0f, scale: Float = 1f) = FloatArray(w * h) { (it % w) * scale + offset }

    @Test
    fun `a ramp of any scale is stretched to 0 to 1`() {
        val filter = DepthTemporalFilter(w, h)
        val out = FloatArray(w * h)
        filter.process(ramp(offset = 7f, scale = 3f), out, reset = true)
        assertTrue(out.min() < 0.05f)
        assertTrue(out.max() > 0.95f)
        assertTrue(out.all { it in 0f..1f })
    }

    @Test
    fun `a flat map has no depth`() {
        val filter = DepthTemporalFilter(w, h)
        val out = FloatArray(w * h)
        filter.process(FloatArray(w * h) { 4f }, out, reset = true)
        assertTrue(out.all { it == 0.5f })
    }

    @Test
    fun `a map that is not a number does not break the filter`() {
        val filter = DepthTemporalFilter(w, h)
        val out = FloatArray(w * h)
        filter.process(FloatArray(w * h) { Float.NaN }, out, reset = true)
        assertTrue(out.all { it == 0.5f })
    }

    @Test
    fun `smoothing moves part of the way and a reset takes the new map at once`() {
        val filter = DepthTemporalFilter(w, h)
        val out = FloatArray(w * h)
        val flipped = FloatArray(w * h) { (w - 1 - it % w).toFloat() }
        filter.process(ramp(), out, reset = true)
        val before = out[0]
        filter.process(flipped, out, reset = false)
        assertTrue("smoothed, not jumped", out[0] > before && out[0] < 0.95f)
        filter.process(flipped, out, reset = true)
        assertEquals(1f, out[0], 0.06f)
    }

    @Test
    fun `a change of brightness is a new scene and a steady picture is not`() {
        val filter = DepthTemporalFilter(w, h)
        assertFalse("the first picture has nothing to compare with", filter.isSceneChange(picture(40)))
        assertFalse(filter.isSceneChange(picture(42)))
        assertTrue(filter.isSceneChange(picture(200)))
        assertFalse(filter.isSceneChange(picture(200)))
    }
}

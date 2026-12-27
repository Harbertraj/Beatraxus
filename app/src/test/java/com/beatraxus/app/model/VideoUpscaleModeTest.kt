package com.beatraxus.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoUpscaleModeTest {

    @Test
    fun `unknown or missing name falls back to off`() {
        assertEquals(VideoUpscaleMode.OFF, VideoUpscaleMode.fromName(null))
        assertEquals(VideoUpscaleMode.OFF, VideoUpscaleMode.fromName("nonsense"))
        assertEquals(VideoUpscaleMode.EDGE, VideoUpscaleMode.fromName("EDGE"))
    }

    @Test
    fun `only off is not on`() {
        assertFalse(VideoUpscaleMode.OFF.isOn)
        assertTrue(VideoUpscaleMode.CLEAN.isOn)
        assertTrue(VideoUpscaleMode.EDGE.isOn)
    }

    @Test
    fun `720p fills a 2400x1080 screen at the height`() {
        assertEquals(1920 to 1080, UpscaleSizing.outputSize(1280, 720, 2400, 1080))
    }

    @Test
    fun `portrait video fits the screen the same way`() {
        assertEquals(1080 to 1920, UpscaleSizing.outputSize(720, 1280, 2400, 1080))
    }

    @Test
    fun `4K is shrunk to the screen and 1080p is left alone`() {
        assertEquals(1920 to 1080, UpscaleSizing.outputSize(3840, 2160, 2400, 1080))
        assertEquals(1920 to 1080, UpscaleSizing.outputSize(1920, 1080, 2400, 1080))
    }

    @Test
    fun `output never exceeds 4K pixels`() {
        val (w, h) = UpscaleSizing.outputSize(1280, 720, 7680, 4320)
        assertTrue(w.toLong() * h <= UpscaleSizing.MAX_OUTPUT_PIXELS + (w + h))
    }

    @Test
    fun `smaller video is cleaned more`() {
        assertEquals(0.7f, UpscaleSizing.cleanupAmount(256, 144), 0f)
        assertEquals(0.7f, UpscaleSizing.cleanupAmount(360, 640), 0f)
        assertEquals(0.5f, UpscaleSizing.cleanupAmount(854, 480), 0f)
        assertEquals(0.3f, UpscaleSizing.cleanupAmount(1280, 720), 0f)
        assertEquals(0f, UpscaleSizing.cleanupAmount(1920, 1080), 0f)
    }

    @Test
    fun `the network runs only where it can help and keep up`() {
        assertEquals(listOf("Restore_CNN_M", "Upscale_CNN_x2_M", "Upscale_CNN_x2_S"), UpscaleSizing.aiStages(426, 240, 1920))
        assertEquals(listOf("Restore_CNN_M", "Upscale_CNN_x2_M"), UpscaleSizing.aiStages(854, 480, 1920))
        assertEquals(listOf("Restore_CNN_S", "Upscale_CNN_x2_S"), UpscaleSizing.aiStages(1280, 720, 1920))
        assertTrue(UpscaleSizing.aiStages(1920, 1080, 2400).isEmpty())
        assertTrue(UpscaleSizing.aiStages(1280, 720, 1280).isEmpty())
    }

    @Test
    fun `the live-action network runs on small videos that are enlarged`() {
        assertTrue(UpscaleSizing.liveAiRuns(854, 480, 1920))
        assertFalse(UpscaleSizing.liveAiRuns(1280, 720, 1920))
        assertFalse(UpscaleSizing.liveAiRuns(854, 480, 1000))
        assertFalse(UpscaleSizing.liveAiRuns(0, 0, 1920))
    }

    @Test
    fun `only a real change of the shown size redraws`() {
        assertTrue(UpscaleSizing.sizeChanged(null, 1080 to 608))
        assertTrue(UpscaleSizing.sizeChanged(1080 to 608, 2400 to 1080))
        assertFalse(UpscaleSizing.sizeChanged(1080 to 608, 1080 to 610))
        assertFalse(UpscaleSizing.sizeChanged(1080 to 608, 0 to 0))
    }

    @Test
    fun `invalid input is passed through`() {
        assertEquals(0 to 0, UpscaleSizing.outputSize(0, 0, 2400, 1080))
    }
}

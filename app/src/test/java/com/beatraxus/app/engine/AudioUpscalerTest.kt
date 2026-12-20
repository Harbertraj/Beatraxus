package com.beatraxus.app.engine

import java.util.Random
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The audio upscaler runs after the limiter, so it must never push a loud master past full scale. */
class AudioUpscalerTest {

    /** Loud white noise: plenty of energy in the band the upscaler works on, and peaks right at [peak]. */
    private fun loudNoise(seconds: Int, sampleRate: Int, peak: Float): FloatArray {
        val rnd = Random(99L)
        return FloatArray(seconds * sampleRate * 2) { ((rnd.nextDouble() * 2 - 1) * peak).toFloat() }
    }

    /** Hard-limited multi-tone "loud master": flat tops at [ceiling] with lots of high-frequency content. */
    private fun limitedMusic(seconds: Int, sampleRate: Int, ceiling: Float): FloatArray {
        val rnd = Random(5L)
        val n = seconds * sampleRate
        val out = FloatArray(n * 2)
        val freqs = DoubleArray(28) { 100.0 + it * 500.0 }
        for (c in 0..1) {
            val phase = DoubleArray(freqs.size) { rnd.nextDouble() * 2 * Math.PI }
            for (i in 0 until n) {
                var v = 0.0
                for (k in freqs.indices) v += sin(2 * Math.PI * freqs[k] * i / sampleRate + phase[k])
                out[i * 2 + c] = max(-ceiling, min(ceiling, (v * 0.12).toFloat()))
            }
        }
        return out
    }

    /** Runs [input] through a fresh upscaler at amount 100% in 1024-frame blocks, as the engine does. */
    private fun upscale(input: FloatArray, sampleRate: Int, cutoffHz: Float = 16_000f): FloatArray {
        val upscaler = AudioUpscaler(sampleRate)
        upscaler.configure(1f, cutoffHz)
        val out = input.copyOf()
        val block = 1024 * 2
        val tmp = FloatArray(block)
        var i = 0
        while (i < out.size) {
            val len = min(block, out.size - i)
            System.arraycopy(out, i, tmp, 0, len)
            upscaler.process(tmp, len / 2)
            System.arraycopy(tmp, 0, out, i, len)
            i += len
        }
        return out
    }

    private fun assertNeverReachesFullScale(sampleRate: Int, input: FloatArray) {
        val out = upscale(input, sampleRate)
        var overshoot = 0
        var peak = 0f
        for (i in out.indices) {
            assertTrue("sample $i is not finite", out[i].isFinite())
            peak = max(peak, abs(out[i]))
            // Only count samples the upscaler itself pushed to full scale (the input here stays below it).
            if (abs(out[i]) >= 1f && abs(input[i]) < 1f) overshoot++
        }
        assertEquals("samples pushed to full scale at $sampleRate Hz", 0, overshoot)
        assertTrue("peak $peak must stay below full scale", peak < 1f)
    }

    @Test
    fun loudNoiseNeverClips_44100() = assertNeverReachesFullScale(44_100, loudNoise(2, 44_100, 0.91f))

    @Test
    fun loudNoiseNeverClips_48000() = assertNeverReachesFullScale(48_000, loudNoise(2, 48_000, 0.91f))

    @Test
    fun limitedMasterNeverClips_nearZeroDbfs() {
        assertNeverReachesFullScale(44_100, limitedMusic(2, 44_100, 0.99f))
        assertNeverReachesFullScale(48_000, limitedMusic(2, 48_000, 0.99f))
    }

    @Test
    fun musicItselfIsNeverReshaped_whenThereIsHeadroom() {
        // The stage is homogeneous (linear filters + rectifier), so with room to spare the output of a signal at half
        // level must be exactly half the output at full level: the headroom logic must not touch it.
        val loud = limitedMusic(1, 48_000, 0.3f)
        val quiet = FloatArray(loud.size) { loud[it] * 0.5f }
        val a = upscale(loud, 48_000)
        val b = upscale(quiet, 48_000)
        var worst = 0f
        for (i in a.indices) worst = max(worst, abs(a[i] * 0.5f - b[i]))
        assertTrue("headroom logic changed a signal that has room: $worst", worst < 1e-6f)
    }

    @Test
    fun silenceStaysSilent() {
        val out = upscale(FloatArray(48_000 * 2), 48_000)
        assertTrue(out.all { it == 0f })
    }
}

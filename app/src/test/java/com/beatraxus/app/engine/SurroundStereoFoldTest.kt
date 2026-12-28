package com.beatraxus.app.engine

import com.beatraxus.app.model.DEFAULT_SURROUND_TRIMS_DB
import com.beatraxus.app.model.SurroundMode
import com.beatraxus.app.model.tuning
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Surround on a stereo output must add to the recording, not take from it. */
class SurroundStereoFoldTest {
    private val sr = 48_000

    private fun render(
        input: FloatArray,
        channels: Int = 6,
        mode: SurroundMode = SurroundMode.MOVIE,
        trims: List<Float> = DEFAULT_SURROUND_TRIMS_DB,
        extras: SurroundExtras = SurroundExtras.NONE
    ): FloatArray {
        val frames = input.size / 2
        val up = SurroundUpmixer(sr)
        up.configure(channels, mode.tuning(), trims, extras = extras, stereoFold = true)
        val multi = FloatArray(frames * channels)
        up.process(input, 2, frames, multi)
        val out = FloatArray(frames * 2)
        up.foldToStereo(multi, frames, out)
        return out
    }

    private fun tone(hz: Double, left: Float, right: Float) = FloatArray(sr * 2) { i ->
        val v = sin(2 * PI * hz * (i / 2) / sr).toFloat()
        v * if (i % 2 == 0) left else right
    }

    private fun widthDb(input: FloatArray, out: FloatArray): Double {
        var o = 0.0
        var r = 0.0
        for (f in sr / 2 until sr) {
            val s = (out[2 * f] - out[2 * f + 1]) / 2.0
            val i = (input[2 * f] - input[2 * f + 1]) / 2.0
            o += s * s
            r += i * i
        }
        return 10 * log10(o / r)
    }

    @Test
    fun monoMaterialPassesUntouched() {
        val rnd = Random(1)
        val mono = FloatArray(sr * 2)
        for (f in 0 until sr) {
            val v = rnd.nextFloat() * 0.8f - 0.4f
            mono[2 * f] = v
            mono[2 * f + 1] = v
        }
        for (mode in SurroundMode.entries) for (ch in intArrayOf(6, 8)) {
            val out = render(mono, ch, mode)
            for (i in mono.indices) assertEquals(mono[i], out[i], 1e-5f)
        }
    }

    @Test
    fun widthHasNoCombNotches() {
        // 2036 / 4036 Hz were -14 dB notches when the platform folded the 5.1 stream down.
        for (mode in SurroundMode.entries) for (ch in intArrayOf(6, 8)) {
            var hz = 400.0
            while (hz < 16_000.0) {
                val input = tone(hz, 0.2f, -0.2f)
                val db = widthDb(input, render(input, ch, mode))
                assertTrue("$mode $ch ch at $hz Hz: width $db dB", db > -1.0 && db < 9.0)
                hz += 137.0
            }
        }
    }

    /** Switching the simulator on must be heard: the side signal comes out clearly wider on average. */
    @Test
    fun surroundIsAudible() {
        val rnd = Random(2)
        val input = FloatArray(sr * 2)
        for (f in 0 until sr) {
            val mid = rnd.nextFloat() * 0.4f - 0.2f
            val side = rnd.nextFloat() * 0.2f - 0.1f
            input[2 * f] = mid + side
            input[2 * f + 1] = mid - side
        }
        for (mode in SurroundMode.entries) for (ch in intArrayOf(6, 8)) {
            val db = widthDb(input, render(input, ch, mode))
            assertTrue("$mode $ch ch: width +$db dB", db > 2.0)
        }
    }

    @Test
    fun loudMastersAreNotPushedOverFullScale() {
        val input = tone(60.0, 1f, 0.6f)
        val out = render(input, trims = List(8) { 12f })
        assertTrue(out.all { abs(it) <= 1f })
    }

    @Test
    fun holdOriginalIsTheRecording() {
        val input = tone(1000.0, 0.5f, -0.2f)
        val out = render(input, extras = SurroundExtras(holdOriginal = true))
        for (f in sr / 2 until sr) {
            assertEquals(input[2 * f], out[2 * f], 1e-3f)
            assertEquals(input[2 * f + 1], out[2 * f + 1], 1e-3f)
        }
    }

    @Test
    fun subwooferSliderChangesBassOnly() {
        fun rms(a: FloatArray) = sqrt(a.drop(sr).sumOf { (it * it).toDouble() } / sr)
        val louder = DEFAULT_SURROUND_TRIMS_DB.toMutableList().also { it[7] = 8f }
        val bass = tone(40.0, 0.1f, 0.1f)
        val mids = tone(2000.0, 0.1f, 0.1f)
        assertTrue(rms(render(bass, trims = louder)) > rms(render(bass)) * 1.6)
        assertEquals(rms(render(mids)), rms(render(mids, trims = louder)), 1e-3)
    }
}

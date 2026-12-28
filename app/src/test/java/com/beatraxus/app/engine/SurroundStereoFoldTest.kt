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

    /** A centred voice is left alone apart from the headroom trim; only the subwoofer adds bass under it. */
    @Test
    fun monoVoiceKeepsItsLevel() {
        val input = tone(2000.0, 0.2f, 0.2f)
        for (mode in SurroundMode.entries) for (ch in intArrayOf(6, 8)) {
            val out = render(input, ch, mode)
            for (f in sr / 2 until sr) assertEquals(input[2 * f] * 0.95f, out[2 * f], 0.012f)
        }
    }

    /** Every speaker slider must be heard, as on real 5.1 / 7.1 speakers. */
    @Test
    fun everySpeakerSliderIsAudible() {
        val rnd = Random(3)
        val input = FloatArray(sr * 2) { rnd.nextFloat() * 0.3f - 0.15f }
        for (ch in intArrayOf(6, 8)) {
            val base = render(input, ch)
            // 0..4 = L, R, C, SL, SR; 5, 6 = the back pair (7.1 only). The subwoofer has its own bass test.
            for (speaker in 0 until if (ch == 8) 7 else 5) {
                val trims = DEFAULT_SURROUND_TRIMS_DB.toMutableList().also { it[speaker] = -40f }
                val muted = render(input, ch, trims = trims)
                var diff = 0.0
                for (i in sr until sr * 2) diff += ((base[i] - muted[i]) * (base[i] - muted[i])).toDouble()
                assertTrue("$ch ch: speaker $speaker changes nothing", sqrt(diff / sr) > 0.002)
            }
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
                assertTrue("$mode $ch ch at $hz Hz: width $db dB", db > -4.0 && db < 9.0)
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

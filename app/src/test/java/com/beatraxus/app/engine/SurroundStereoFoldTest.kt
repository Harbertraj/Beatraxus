package com.beatraxus.app.engine

import com.beatraxus.app.model.DEFAULT_SURROUND_TRIMS_DB
import com.beatraxus.app.model.SurroundMode
import com.beatraxus.app.model.tuning
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sinh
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

    /** A centred voice keeps its level: the room around it is quiet, and nothing is taken away. */
    @Test
    fun monoVoiceKeepsItsLevel() {
        val rnd = Random(5)
        val input = FloatArray(sr * 2)
        for (f in 0 until sr) {
            val v = rnd.nextFloat() * 0.3f - 0.15f
            input[2 * f] = v
            input[2 * f + 1] = v
        }
        for (mode in SurroundMode.entries) for (ch in intArrayOf(6, 8)) {
            val db = levelDb(input, render(input, ch, mode))
            assertTrue("$mode $ch ch: mono level $db dB", db > -1.0 && db < 1.5)
        }
    }

    private fun levelDb(input: FloatArray, out: FloatArray): Double =
        10 * log10(out.drop(sr).sumOf { (it * it).toDouble() } / input.drop(sr).sumOf { (it * it).toDouble() })

    /** Every speaker slider must be heard, as on real 5.1 / 7.1 speakers. */
    @Test
    fun everySpeakerSliderIsAudible() {
        val rnd = Random(3)
        // A shared voice plus a different part on each side, like a real mix (the centre speaker carries the voice).
        val input = FloatArray(sr * 2)
        for (f in 0 until sr) {
            val voice = rnd.nextFloat() * 0.2f - 0.1f
            input[2 * f] = voice + rnd.nextFloat() * 0.2f - 0.1f
            input[2 * f + 1] = voice + rnd.nextFloat() * 0.2f - 0.1f
        }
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

    /** The room must not colour the sound: every octave stays close to the recording, for voice and for width. */
    @Test
    fun octaveBalanceIsKept() {
        val rnd = Random(9)
        val wideNoise = FloatArray(sr * 2) { rnd.nextFloat() * 0.2f - 0.1f }
        val monoNoise = FloatArray(sr * 2)
        for (f in 0 until sr) {
            monoNoise[2 * f] = wideNoise[2 * f]
            monoNoise[2 * f + 1] = wideNoise[2 * f]
        }
        for (input in listOf(monoNoise, wideNoise)) for (mode in SurroundMode.entries) for (ch in intArrayOf(6, 8)) {
            val out = render(input, ch, mode)
            var hz = 125.0
            while (hz <= 8_000.0) {
                val db = 10 * log10(bandPower(out, hz) / bandPower(input, hz))
                assertTrue("$mode $ch ch at $hz Hz: $db dB", db > -2.5 && db < 6.0)
                hz *= 2
            }
        }
    }

    /** Power of both ears in the octave around [hz]. */
    private fun bandPower(x: FloatArray, hz: Double): Double {
        var total = 0.0
        for (ear in 0..1) {
            val w = 2 * PI * hz / sr
            val alpha = sin(w) * sinh(ln(2.0) / 2 * w / sin(w))
            val a0 = 1 + alpha
            var x1 = 0.0; var x2 = 0.0; var y1 = 0.0; var y2 = 0.0
            for (f in 0 until sr) {
                val v = x[2 * f + ear].toDouble()
                val y = (alpha * v - alpha * x2 + 2 * cos(w) * y1 - (1 - alpha) * y2) / a0
                x2 = x1; x1 = v; y2 = y1; y1 = y
                if (f >= sr / 2) total += y * y
            }
        }
        return total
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

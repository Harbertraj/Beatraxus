package com.beatraxus.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.Random
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

/** Headphone surround with the bundled measured HRTF: direction cues, level, room, stability, fallback. */
class SurroundBinauralizerTest {

    private val rate = 48_000

    private val dataset: HrtfDataset? by lazy {
        val f = listOf("src/main/assets/hrtf/Default HRTF.mhr", "app/src/main/assets/hrtf/Default HRTF.mhr")
            .map { File(it) }.firstOrNull { it.exists() }
        f?.let { HrtfDataset.parse(it.readBytes()) }
    }

    private fun needData(): HrtfDataset {
        assumeTrue("HRTF asset not found from the test working directory", dataset != null)
        return dataset!!
    }

    /** Impulse on one input slot (5.1 order FL FR FC LFE SL SR, 7.1 FL FR FC LFE BL BR SL SR); returns the ear signals. */
    private fun impulse(data: HrtfDataset?, channels: Int, slot: Int, room: Boolean, frames: Int = 4800): Pair<FloatArray, FloatArray> {
        val b = SurroundBinauralizer(rate, data, room)
        b.configure(channels)
        val input = FloatArray(frames * channels)
        input[slot] = 1f
        val out = FloatArray(frames * 2)
        b.process(input, frames, out, null)
        return FloatArray(frames) { out[it * 2] } to FloatArray(frames) { out[it * 2 + 1] }
    }

    private fun onset(x: FloatArray): Int {
        val peak = x.maxOf { abs(it) }
        return x.indexOfFirst { abs(it) > 0.25f * peak }
    }

    private fun energy(x: FloatArray, from: Int = 0, to: Int = 512): Double {
        var e = 0.0
        for (i in from until to) e += x[i].toDouble() * x[i]
        return e
    }

    private fun rms(x: FloatArray): Double = sqrt(energy(x, 0, x.size) / x.size)

    @Test
    fun parsesTheBundledFile() {
        val d = needData()
        assertEquals(48_000, d.sampleRate)
        assertEquals(64, d.irSize)
        assertEquals(19, d.elevations)
    }

    @Test
    fun rejectsGarbage() {
        assertNull(HrtfDataset.parse(ByteArray(100)))
        assertNull(HrtfDataset.parse("MinPHR03".toByteArray()))
        assertNull(HrtfDataset.parse(ByteArray(0)))
    }

    @Test
    fun mirroredSpeakersGiveMirroredEars() {
        val d = needData()
        val (fl, _) = impulse(d, 6, 0, room = false)
        val (_, fr) = impulse(d, 6, 1, room = false)
        for (i in 0 until 512) assertEquals(fl[i], fr[i], 1e-5f)
    }

    @Test
    fun leftSpeakerArrivesEarlierAndLouderAtTheLeftEar() {
        val d = needData()
        for ((slot, minItd) in listOf(0 to 8, 4 to 25)) { // front-left 30 deg, surround-left 110 deg
            val (l, r) = impulse(d, 6, slot, room = false)
            val itd = onset(r) - onset(l)
            assertTrue("ITD for slot $slot was $itd samples", itd >= minItd)
            assertTrue("ITD must stay physical (< 0.9 ms)", itd < 0.0009 * rate)
            assertTrue("far ear must be quieter", energy(r) < 0.5 * energy(l))
        }
    }

    @Test
    fun centreReachesBothEarsAlike() {
        val d = needData()
        val (l, r) = impulse(d, 6, 2, room = false)
        for (i in 0 until 512) assertEquals(l[i], r[i], 1e-5f)
    }

    @Test
    fun rearSpeakersLoseHighsComparedToFrontOnes() {
        val d = needData()
        // Same ear (left), left front vs left back speaker of a 7.1 layout: the back one is darker relative to its body.
        fun highShare(x: FloatArray): Double {
            var hi = 0.0
            var lo = 0.0
            var f = 200.0
            while (f < 12_000.0) {
                val m = HrtfBank.magnitudeOf(x.copyOf(512), f, rate.toDouble())
                if (f >= 5_000.0) hi += m * m else lo += m * m
                f += 200.0
            }
            return hi / lo
        }
        val (frontL, _) = impulse(d, 8, 0, room = false)
        val (backL, _) = impulse(d, 8, 4, room = false)
        assertTrue(highShare(backL) < highShare(frontL))
    }

    @Test
    fun monoOnTheFrontPairKeepsTheStereoLevel() {
        val d = needData()
        val b = SurroundBinauralizer(rate, d, roomEnabled = false)
        b.configure(6)
        val frames = 48_000
        val rnd = Random(3)
        val input = FloatArray(frames * 6)
        var inEnergy = 0.0
        for (f in 0 until frames) {
            val n = (rnd.nextGaussian() * 0.1).toFloat()
            input[f * 6] = n
            input[f * 6 + 1] = n
            inEnergy += n.toDouble() * n
        }
        val out = FloatArray(frames * 2)
        b.process(input, frames, out, null)
        val ratio = rms(FloatArray(frames) { out[it * 2] }) / sqrt(inEnergy / frames)
        val db = 20 * log10(ratio)
        assertTrue("level was $db dB", db in -3.0..1.5)
    }

    @Test
    fun roomAddsADiffuseDecorrelatedTailThatDecays() {
        val d = needData()
        val (dryL, dryR) = impulse(d, 6, 2, room = false, frames = 24_000)
        val (wetL, wetR) = impulse(d, 6, 2, room = true, frames = 24_000)
        val l = FloatArray(wetL.size) { wetL[it] - dryL[it] }
        val r = FloatArray(wetR.size) { wetR[it] - dryR[it] }
        val early = energy(l, 480, 4_800)       // 10 .. 100 ms
        val late = energy(l, 19_200, 24_000)     // 400 .. 500 ms
        assertTrue("room must be audible", early > 1e-6)
        assertTrue("tail must decay", late < early * 1e-3)
        var sl = 0.0
        var sr = 0.0
        var sx = 0.0
        for (i in 480 until 12_000) { sl += l[i] * l[i]; sr += r[i] * r[i]; sx += l[i] * r[i] }
        assertTrue("ears must hear different tails", abs(sx / sqrt(sl * sr)) < 0.3)
        // The first 4 ms are untouched: the direct sound comes first.
        assertEquals(0.0, energy(l, 0, 192), 1e-12)
    }

    @Test
    fun roomCanBeSwitchedOff() {
        val d = needData()
        val b = SurroundBinauralizer(rate, d, roomEnabled = true)
        b.configure(6)
        b.setRoomAmount(0f)
        val frames = 9_600
        val input = FloatArray(frames * 6).also { it[4] = 1f }
        val out = FloatArray(frames * 2)
        b.process(input, frames, out, null)
        val (dl, _) = impulse(d, 6, 4, room = false, frames = frames)
        // after the smoothing has settled (30 ms) both are the same
        for (i in 4_800 until frames) assertEquals(dl[i], out[i * 2], 1e-4f)
    }

    @Test
    fun staysFiniteAndBoundedAtFullScale() {
        val d = needData()
        for (channels in intArrayOf(6, 8)) for (sr in intArrayOf(44_100, 48_000, 96_000, 192_000)) {
            val b = SurroundBinauralizer(sr, d)
            b.configure(channels)
            assertTrue(b.usesMeasuredHrtf)
            val rnd = Random(9)
            val frames = 2_048
            val input = FloatArray(frames * channels)
            val out = FloatArray(frames * 2)
            repeat(40) {
                for (i in input.indices) input[i] = (rnd.nextGaussian() * 0.6).toFloat().coerceIn(-1f, 1f)
                b.process(input, frames, out, null)
                for (v in out) {
                    assertFalse(v.isNaN() || v.isInfinite())
                    assertTrue(abs(v) <= 1f)
                }
            }
        }
    }

    @Test
    fun withoutDatasetItFallsBackToTheHeadModel() {
        val saved = HrtfDataset.shared
        HrtfDataset.shared = null
        try {
            val b = SurroundBinauralizer(rate, null)
            b.configure(6)
            assertFalse(b.usesMeasuredHrtf)
            val (l, r) = impulse(null, 6, 0, room = false)
            assertTrue(energy(l) > energy(r))
            assertTrue(onset(r) > onset(l))
            assertNotNull(l)
        } finally {
            HrtfDataset.shared = saved
        }
    }

    @Test
    fun picksUpTheDatasetThatArrivesLate() {
        val d = needData()
        val saved = HrtfDataset.shared
        HrtfDataset.shared = null
        try {
            val b = SurroundBinauralizer(rate, null)
            b.configure(6)
            assertFalse(b.usesMeasuredHrtf)
            assertFalse(b.hrtfUpgradeAvailable)
            HrtfDataset.shared = d
            assertTrue(b.hrtfUpgradeAvailable)
            b.configure(6)
            assertTrue(b.usesMeasuredHrtf)
            assertFalse(b.hrtfUpgradeAvailable)
        } finally {
            HrtfDataset.shared = saved
        }
    }

    @Test
    fun holdCrossfadesToTheDrySignal() {
        val d = needData()
        val b = SurroundBinauralizer(rate, d)
        b.configure(6)
        b.setHold(true)
        val frames = 9_600
        val input = FloatArray(frames * 6)
        val dry = FloatArray(frames * 2) { 0.25f }
        val out = FloatArray(frames * 2)
        b.process(input, frames, out, dry)
        assertEquals(0.25f, out[(frames - 1) * 2], 1e-3f)
        assertEquals(0.25f, out[(frames - 1) * 2 + 1], 1e-3f)
    }
}

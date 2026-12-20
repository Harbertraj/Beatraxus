package com.beatraxus.app.engine.aieq

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiEqTonalBalanceTest {
    private val n = AiEqTonalBalance.BANDS
    private val centers = AiEqTonalBalance.CENTERS

    /** A spectrum that is exactly the reference for [key], at an arbitrary overall level. */
    private fun balanced(key: String = "Pop", level: Float = -40f) =
        FloatArray(n) { AiEqTonalBalance.referenceDb(key, centers[it]) + level }

    private fun index(hz: Float) = centers.indices.minByOrNull { kotlin.math.abs(centers[it] - hz) }!!

    @Test fun centersFollowTheIsoThirdOctaveSeries() {
        assertEquals(31, centers.size)
        assertEquals(1000f, centers[17], 0.01f)
        assertEquals(20f, centers[0], 0.5f)
        assertEquals(20000f, centers[30], 200f)
        assertEquals(125f, centers[8], 1f)
    }

    @Test fun referenceIsAnchoredAtOneKiloHertz() {
        assertEquals(0f, AiEqTonalBalance.referenceDb("Pop", 1000f), 0.01f)
        assertTrue(AiEqTonalBalance.referenceDb("Pop", 50f) < AiEqTonalBalance.referenceDb("Pop", 200f))
        assertTrue(AiEqTonalBalance.referenceDb("Pop", 12500f) < AiEqTonalBalance.referenceDb("Pop", 2000f))
    }

    @Test fun genresExpectDifferentLowEnds() {
        val edm = AiEqTonalBalance.referenceDb("EDM", 50f)
        val pop = AiEqTonalBalance.referenceDb("Pop", 50f)
        val classical = AiEqTonalBalance.referenceDb("Classical", 50f)
        assertTrue(edm > pop && pop > classical)
        assertTrue(AiEqTonalBalance.referenceDb("Speech", 50f) < classical)
    }

    @Test fun aBalancedSongIsLeftAlone() {
        val r = AiEqTonalBalance.analyze(balanced(), null, "Pop")
        assertNotNull(r)
        r!!.correction.forEach { assertEquals(0f, it, 0.001f) }
        assertTrue(r.notes.isEmpty())
        assertEquals(0f, r.cutoffHz, 0f)
    }

    @Test fun overallLevelDoesNotMatter() {
        val spec = balanced().also { it[index(6300f)] += 6f; it[index(5000f)] += 3f; it[index(8000f)] += 3f }
        val quiet = AiEqTonalBalance.analyze(spec.map { it - 20f }.toFloatArray(), null, "Pop")!!
        val loud = AiEqTonalBalance.analyze(spec.map { it + 15f }.toFloatArray(), null, "Pop")!!
        for (i in 0 until n) assertEquals(quiet.correction[i], loud.correction[i], 0.001f)
    }

    @Test fun anExcessIsCutAndTheNeighboursLessSo() {
        val spec = balanced().also {
            val c = index(6300f)
            it[c] += 6f; it[c - 1] += 3f; it[c + 1] += 3f
        }
        val r = AiEqTonalBalance.analyze(spec, null, "Pop")!!
        val c = index(6300f)
        assertTrue("cut at 6.3 kHz was ${r.correction[c]}", r.correction[c] < -1.0f)
        assertTrue(r.correction[c] <= r.correction[c - 1] && r.correction[c] <= r.correction[c + 1])
        assertEquals(0f, r.correction[index(250f)], 0.2f)
        assertTrue(r.correction.all { it >= -4.0f })
        assertTrue(r.notes.any { it.contains("kHz") })
    }

    @Test fun aDullSongGetsABoundedLift() {
        val spec = balanced().also { for (i in index(4000f)..index(12500f)) it[i] -= 7f }
        val r = AiEqTonalBalance.analyze(spec, null, "Pop")!!
        val top = r.correction[index(8000f)]
        assertTrue("lift at 8 kHz was $top", top > 0.5f)
        assertTrue(r.correction.all { it <= 2.5f + 0.001f })
    }

    @Test fun aCodecCutoffIsNeverBoosted() {
        // content ends at 16 kHz: that band and everything above it far below the reference, top band above Nyquist
        val spec = balanced().also {
            for (i in index(16000f) until n) it[i] = -100f
            it[30] = -120f
        }
        val r = AiEqTonalBalance.analyze(spec, null, "Pop")!!
        for (i in index(16000f) until n) assertEquals(0f, r.correction[i], 0f)
        assertEquals(16000f, r.cutoffHz, 200f)
        assertTrue(r.notes.first().contains("no extra top-end boost"))
    }

    @Test fun burstsLimitTheBoost() {
        val dull = balanced().also { for (i in index(6300f)..index(12500f)) it[i] -= 7f }
        val calm = AiEqTonalBalance.analyze(dull, dull.map { it + 0.5f }.toFloatArray(), "Pop")!!
        // LTAS 10 dB above the median in those bands: hi-hat / sibilance dominated, boosting would hurt
        val bursty = AiEqTonalBalance.analyze(dull, dull.mapIndexed { i, v -> if (i >= index(6300f)) v + 10f else v }.toFloatArray(), "Pop")!!
        val i = index(8000f)
        assertTrue(calm.correction[i] > bursty.correction[i])
        assertEquals(0f, bursty.correction[i], 0.001f)
    }

    @Test fun subBassBoostIsCapped() {
        val spec = balanced().also { for (i in 0..index(40f)) it[i] -= 10f }
        val r = AiEqTonalBalance.analyze(spec, null, "Pop")!!
        for (i in 0..index(40f)) assertTrue(r.correction[i] <= 1.5f + 0.001f)
    }

    @Test fun unusableSpectraGiveNoCorrection() {
        assertNull(AiEqTonalBalance.analyze(null, null, "Pop"))
        assertNull(AiEqTonalBalance.analyze(FloatArray(10), null, "Pop"))
        assertNull(AiEqTonalBalance.analyze(FloatArray(n) { -120f }, null, "Pop"))
        // only a handful of valid bands
        assertNull(AiEqTonalBalance.analyze(FloatArray(n) { if (it < 8) -40f else -120f }, null, "Pop"))
    }

    @Test fun correctionIsAlwaysBounded() {
        val wild = FloatArray(n) { if (it % 2 == 0) -20f else -70f }
        val r = AiEqTonalBalance.analyze(wild, null, "EDM")
        if (r != null) r.correction.forEach { assertTrue(it in -4.0f..2.5f) }
    }
}

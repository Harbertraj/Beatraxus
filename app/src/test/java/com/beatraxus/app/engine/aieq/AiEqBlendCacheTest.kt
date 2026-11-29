package com.beatraxus.app.engine.aieq

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiEqBlendCacheTest {

    private fun profile(id: String, at: Long = 1L, lufs: Float = 0f, lowBitrate: Boolean = false) = AiEqProfile(
        songId = id, genre = "Pop", mood = "Happy", language = "English",
        gains = floatArrayOf(2f, 2f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 1f),
        confidence = 0.8f, source = AiEqProfile.Source.AUDIO, lufs = lufs, lowBitrate = lowBitrate, createdAt = at
    )

    private fun device(key: String, bass: Float) = AiEqDevice(
        key, key, key, "", AiEqDeviceKind.IEM,
        floatArrayOf(bass, bass, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f), AiEqCurveSource.AUTOEQ_MATCH, key
    )

    @Test fun sameSongOutputAndStrengthIsServedFromTheCache() {
        AiEqBlendCache.clear()
        val p = profile("a")
        val d = device("iem", -1f)
        val first = AiEqBlendCache.get(p, d, 100)
        val second = AiEqBlendCache.get(p, d, 100)
        assertTrue(first === second)
        assertEquals(1, AiEqBlendCache.size)
    }

    @Test fun eachOutputGetsItsOwnEntryForTheSameSong() {
        AiEqBlendCache.clear()
        val p = profile("a")
        val onIem = AiEqBlendCache.get(p, device("iem", -2f), 100)
        val onOther = AiEqBlendCache.get(p, device("other", 2f), 100)
        assertFalse(onIem === onOther)
        assertTrue(onIem.gains[0] < onOther.gains[0])
        assertEquals(2, AiEqBlendCache.size)
    }

    @Test fun strengthAndRepredictionNeverServeAStaleMerge() {
        AiEqBlendCache.clear()
        val d = device("iem", -2f)
        val full = AiEqBlendCache.get(profile("a"), d, 100)
        val half = AiEqBlendCache.get(profile("a"), d, 50)
        val repredicted = AiEqBlendCache.get(profile("a", at = 2L), d, 100)
        assertFalse(full === half)
        assertFalse(full === repredicted)
        assertTrue(half.gains[0] > full.gains[0])
    }

    @Test fun deviceWithTheSameKeyButANewCurveIsNotServedStale() {
        AiEqBlendCache.clear()
        val p = profile("a")
        val before = AiEqBlendCache.get(p, device("iem", -1f), 100)
        val after = AiEqBlendCache.get(p, device("iem", -3f), 100)
        assertTrue(after.gains[0] < before.gains[0])
    }

    @Test fun cacheStaysBounded() {
        AiEqBlendCache.clear()
        val d = device("iem", -1f)
        for (i in 0 until 700) AiEqBlendCache.get(profile("song$i"), d, 100)
        assertTrue(AiEqBlendCache.size <= 512)
    }

    @Test fun profileTraitsReachTheMerge() {
        AiEqBlendCache.clear()
        val boosting = AiEqDevice("b", "b", "b", "", AiEqDeviceKind.IEM,
            floatArrayOf(0f, 0f, 2f, 0f, 0f, 0f, 0f, 0f, 0f, 2f), AiEqCurveSource.AUTOEQ_MATCH, "b")
        val normal = AiEqBlendCache.get(profile("n", lufs = -14f), boosting, 100)
        val loud = AiEqBlendCache.get(profile("l", lufs = -7f), boosting, 100)
        val lossy = AiEqBlendCache.get(profile("x", lowBitrate = true), boosting, 100)
        assertTrue(loud.gains[2] < normal.gains[2])
        assertTrue(lossy.gains[9] < normal.gains[9])
    }
}

package com.beatraxus.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/** The two parts of the headphone surround: the stereo split and the virtual speakers around the head. */
class BinauralSurroundTest {
    private val sr = 48_000.0

    @Test
    fun splitAddsBackUpToTheRecording() {
        val split = StereoSceneSplitter(sr)
        val rnd = Random(1)
        repeat(20_000) {
            val l = rnd.nextFloat() - 0.5f
            val r = 0.5f * l + rnd.nextFloat() - 0.5f
            split.split(l, r)
            assertEquals(l, split.centre + split.restL + split.ambienceL, 1e-4f)
            assertEquals(r, split.centre + split.restR + split.ambienceR, 1e-4f)
        }
    }

    @Test
    fun aVoiceGoesToTheCentreAndUnrelatedSoundGoesAround() {
        val rnd = Random(2)
        fun shares(same: Boolean): Pair<Double, Double> {
            val split = StereoSceneSplitter(sr)
            var centre = 0.0
            var around = 0.0
            var total = 0.0
            for (i in 0 until 48_000) {
                val l = rnd.nextFloat() - 0.5f
                val r = if (same) l else rnd.nextFloat() - 0.5f
                split.split(l, r)
                if (i < 24_000) continue
                centre += split.centre * split.centre.toDouble()
                around += split.ambienceL * split.ambienceL.toDouble()
                total += l * l.toDouble()
            }
            return centre / total to around / total
        }
        val voice = shares(same = true)
        assertTrue("centre ${voice.first}", voice.first > 0.9)
        assertTrue("around ${voice.second}", voice.second < 0.01)
        val room = shares(same = false)
        assertTrue("centre ${room.first}", room.first < 0.1)
        assertTrue("around ${room.second}", room.second > 0.3)
    }

    /** A speaker on the left side must reach the right ear later and quieter. */
    @Test
    fun aSideSpeakerIsHeardFromItsSide() {
        val room = BinauralRoom(sr)
        val frame = FloatArray(6)
        var firstLeft = -1
        var firstRight = -1
        var left = 0.0
        var right = 0.0
        for (i in 0 until 2_000) {
            frame[4] = if (i < 1_000) sin(2 * PI * 3_000.0 * i / sr).toFloat() else 0f
            room.render(frame, 0, sevenOne = false)
            if (firstLeft < 0 && abs(room.left) > 1e-3f) firstLeft = i
            if (firstRight < 0 && abs(room.right) > 1e-3f) firstRight = i
            left += room.left * room.left.toDouble()
            right += room.right * room.right.toDouble()
        }
        assertTrue("delay ${firstRight - firstLeft} samples", firstRight - firstLeft in 20..40)
        assertTrue("level ratio ${left / right}", left > right * 4)
    }

    @Test
    fun theCentreSpeakerIsUntouched() {
        val room = BinauralRoom(sr)
        val frame = FloatArray(6).also { it[2] = 0.5f }
        room.render(frame, 0, sevenOne = false)
        assertEquals(0.3535534f, room.left, 1e-5f)
        assertEquals(room.left, room.right, 0f)
    }

    @Test
    fun theRoomDiesAway() {
        val room = BinauralRoom(sr).also { it.room = 1f }
        val frame = FloatArray(8).also { it[0] = 1f }
        room.render(frame, 0, sevenOne = true)
        frame[0] = 0f
        var late = 0f
        for (i in 1 until 96_000) {
            room.render(frame, 0, sevenOne = true)
            if (i > 48_000) late = maxOf(late, abs(room.left), abs(room.right))
        }
        assertTrue("tail $late", late < 1e-4f)
    }
}

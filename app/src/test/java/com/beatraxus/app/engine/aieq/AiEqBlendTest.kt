package com.beatraxus.app.engine.aieq

import com.beatraxus.app.engine.aieq.AiEqBlend.SongTraits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiEqBlendTest {

    private fun device(vararg curve: Float, source: AiEqCurveSource = AiEqCurveSource.AUTOEQ_MATCH, kind: AiEqDeviceKind = AiEqDeviceKind.IEM) =
        AiEqDevice("k", "DAC → IEM", "DAC", "IEM", kind, curve, source, "Some IEM")

    private val flat = FloatArray(10)
    private val boomy = floatArrayOf(2.5f, 2.0f, 1.0f, 0f, 0f, 0f, 0f, 0.5f, 0.8f, 0f)

    @Test fun noDeviceLeavesTheSongCurveAlone() {
        val r = AiEqBlend.blend(boomy, null, 100)
        assertEquals(boomy.toList(), r.gains.toList())
        assertTrue(r.reasons.isEmpty())
    }

    @Test fun deviceCorrectionIsAddedToTheSongCurve() {
        val iem = device(-1.5f, -1.0f, 0f, 0f, 0f, 0f, 0f, -0.5f, 0f, 0f)
        val r = AiEqBlend.blend(boomy, iem, 100)
        assertEquals(1.0f, r.gains[0], 0.01f)
        assertEquals(1.0f, r.gains[1], 0.01f)
        assertEquals(1.0f, r.gains[2], 0.01f)
        assertEquals(-1.5f, r.deviceContribution[0], 0.01f)
    }

    @Test fun sameSongGetsDifferentEqOnDifferentOutputs() {
        val speaker = AiEqDevice("s", "This Device", "This Device", "", AiEqDeviceKind.SPEAKER,
            AiEqDeviceCorrection.classDefault(AiEqDeviceKind.SPEAKER), AiEqCurveSource.CLASS_DEFAULT, "")
        val iem = AiEqDevice("i", "DAC → IEM", "DAC", "IEM", AiEqDeviceKind.IEM,
            AiEqDeviceCorrection.classDefault(AiEqDeviceKind.IEM), AiEqCurveSource.CLASS_DEFAULT, "")
        val onSpeaker = AiEqBlend.blend(boomy, speaker, 100).gains
        val onIem = AiEqBlend.blend(boomy, iem, 100).gains
        assertTrue(AiEqKnowledge.maxDelta(onSpeaker, onIem) > 0.5f)
        assertTrue(onSpeaker[0] < boomy[0])
    }

    @Test fun strengthScalesTheCorrection() {
        val iem = device(-2f, -2f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
        assertEquals(boomy[0], AiEqBlend.blend(boomy, iem, 0).gains[0], 0.01f)
        assertEquals(boomy[0] - 1f, AiEqBlend.blend(boomy, iem, 50).gains[0], 0.01f)
        assertEquals(boomy[0] - 2f, AiEqBlend.blend(boomy, iem, 100).gains[0], 0.01f)
    }

    @Test fun loudMasterIsNotBoostedFurtherButStillGetsCuts() {
        val d = device(-2f, 0f, 2f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
        val normal = AiEqBlend.blend(flat, d, 100, SongTraits(lufs = -14f, dynamicRangeDb = 12f))
        val loud = AiEqBlend.blend(flat, d, 100, SongTraits(lufs = -7f, dynamicRangeDb = 5f))
        assertEquals(2f, normal.gains[2], 0.01f)
        assertTrue(loud.gains[2] < normal.gains[2])
        assertTrue(loud.gains[2] >= 1f) // never below half
        assertEquals(-2f, loud.gains[0], 0.01f)
        assertTrue(loud.reasons.any { it.contains("Loud") })
    }

    @Test fun lowBitrateFileGetsNoExtraAir() {
        val d = device(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 2f, 2f)
        val r = AiEqBlend.blend(flat, d, 100, SongTraits(lowBitrate = true))
        assertEquals(0f, r.gains[9], 0.01f)
        assertTrue(r.gains[8] < 1f)
        assertTrue(r.reasons.any { it.contains("Low-bitrate") })
    }

    @Test fun totalsAreSoftLimited() {
        val d = device(6f, 6f, 6f, 6f, 6f, 6f, 6f, 6f, 6f, 6f)
        val song = FloatArray(10) { 4.5f }
        val r = AiEqBlend.blend(song, d, 100)
        assertTrue(r.gains.all { it <= AiEqBlend.MAX_TOTAL_DB })
        assertTrue(r.gains.all { it > 5f })
    }

    @Test fun reasonNamesTheDeviceAndItsBiggestChanges() {
        val d = device(-3f, -1f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
        val reason = AiEqBlend.blend(flat, d, 100).reasons.first()
        assertTrue(reason.contains("Some IEM"))
        assertTrue(reason.contains("31 Hz"))
    }

    @Test fun deviceWithNoCorrectionChangesNothing() {
        val r = AiEqBlend.blend(boomy, AiEqDevice.NONE, 100)
        assertEquals(boomy.toList(), r.gains.toList())
    }
}

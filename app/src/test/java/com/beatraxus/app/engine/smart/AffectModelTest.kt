package com.beatraxus.app.engine.smart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AffectModelTest {

    @Test fun modeShiftIsSymmetricAndZeroWhenUnknown() {
        assertEquals(0f, AffectModel.modeValenceShift(-1f), 1e-6f)
        assertEquals(0.15f, AffectModel.modeValenceShift(1f), 1e-6f)
        assertEquals(-0.15f, AffectModel.modeValenceShift(0f), 1e-6f)
        assertEquals(0f, AffectModel.modeValenceShift(0.5f), 1e-6f)
    }

    @Test fun unsureKeyStaysNearTheMiddle() {
        assertEquals(1f, AffectModel.modeMajorOf(minor = false, confidence = 1f), 1e-6f)
        assertEquals(0f, AffectModel.modeMajorOf(minor = true, confidence = 1f), 1e-6f)
        assertEquals(0.5f, AffectModel.modeMajorOf(minor = false, confidence = 0f), 1e-6f)
        assertEquals(0.5f, AffectModel.modeMajorOf(minor = true, confidence = 0f), 1e-6f)
    }

    @Test fun affinityPeaksOnTheMoodAndFallsAway() {
        val (v, a) = AffectModel.coordsOf("Sad")!!
        assertEquals(1f, AffectModel.affinity("Sad", v, a), 1e-6f)
        assertTrue(AffectModel.affinity("Party", v, a) < 0.2f)
        assertEquals(0f, AffectModel.affinity("Not A Mood", v, a), 1e-6f)
        assertNull(AffectModel.coordsOf("Not A Mood"))
    }

    @Test fun nearestMoodOfAHappyIntensePoint() {
        assertEquals(listOf("Party"), AffectModel.nearest(0.85f, 0.85f, 1))
    }

    @Test fun everyCatalogMoodHasACoordinate() {
        for (m in MoodCatalog.ALL) assertTrue("no coordinate for $m", AffectModel.coordsOf(m) != null)
    }
}

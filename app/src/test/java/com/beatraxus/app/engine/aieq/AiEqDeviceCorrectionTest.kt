package com.beatraxus.app.engine.aieq

import com.beatraxus.app.engine.aieq.AiEqDeviceCorrection.Band
import com.beatraxus.app.engine.aieq.AiEqDeviceCorrection.BandType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiEqDeviceCorrectionTest {

    private val names = listOf(
        "Moondrop Aria", "Moondrop Blessing 2", "Moondrop Kato", "Sony WH-1000XM4", "Sony WH-1000XM5",
        "Sennheiser HD 558", "Sennheiser HD 558 (Alt)", "Apple AirPods Pro", "KZ ZST"
    )
    private val bandsFor = mapOf(
        "Moondrop Aria" to listOf(Band(105f, -3f, 0.7f), Band(3000f, 2f, 1.5f)),
        "Sony WH-1000XM4" to listOf(Band(105f, -4.5f, 0.71f), Band(210f, -3.2f, 0.7f)),
        "KZ ZST" to listOf(Band(105f, -4.5f, 0.71f), Band(3500f, 4.2f, 1.5f))
    )

    private fun resolve(
        route: AiEqRoute, routeName: String, paired: String = "",
        userName: String? = null, userBands: List<Band>? = null
    ) = AiEqDeviceCorrection.resolve(
        deviceId = "id", route = route, routeName = routeName, pairedName = paired,
        userProfileName = userName, userProfileBands = userBands,
        candidateNames = names, candidateBands = { bandsFor[names[it]].orEmpty() }
    )

    // ---- filter maths ------------------------------------------------------------------------------------------

    @Test fun peakingFilterHasItsGainAtTheCentreAndNothingFarAway() {
        val bands = listOf(Band(1000f, 6f, 1f))
        assertEquals(6f, AiEqDeviceCorrection.responseDb(bands, 1000f), 0.05f)
        assertEquals(0f, AiEqDeviceCorrection.responseDb(bands, 20f), 0.1f)
        assertEquals(0f, AiEqDeviceCorrection.responseDb(bands, 20000f), 0.1f)
    }

    @Test fun shelvesReachTheirGainOnTheirSideOnly() {
        val low = listOf(Band(200f, 6f, 0.7f, BandType.LOW_SHELF))
        assertEquals(6f, AiEqDeviceCorrection.responseDb(low, 20f), 0.3f)
        assertEquals(0f, AiEqDeviceCorrection.responseDb(low, 8000f), 0.3f)
        val high = listOf(Band(4000f, -5f, 0.7f, BandType.HIGH_SHELF))
        assertEquals(-5f, AiEqDeviceCorrection.responseDb(high, 18000f), 0.5f)
        assertEquals(0f, AiEqDeviceCorrection.responseDb(high, 100f), 0.3f)
    }

    @Test fun flatProfileSamplesToZeros() {
        assertTrue(AiEqDeviceCorrection.sampleCurve(emptyList()).all { it == 0f })
    }

    @Test fun sampledCurveKeepsTheShapeAndLosesTheOverallLevel() {
        val curve = AiEqDeviceCorrection.sampleCurve(listOf(Band(62f, 6f, 1f)))
        assertEquals(10, curve.size)
        assertEquals(1, curve.indices.maxByOrNull { curve[it] })
        assertEquals(0f, curve.average().toFloat(), 0.05f)
    }

    @Test fun sampledCurveNeverExceedsTheLimit() {
        val curve = AiEqDeviceCorrection.sampleCurve(listOf(Band(1000f, 20f, 0.5f), Band(100f, -20f, 0.5f)))
        assertTrue(curve.all { it in -AiEqDeviceCorrection.MAX_DEVICE_DB..AiEqDeviceCorrection.MAX_DEVICE_DB })
    }

    // ---- names -------------------------------------------------------------------------------------------------

    @Test fun kindIsGuessedFromTheModelName() {
        assertEquals(AiEqDeviceKind.IEM, AiEqDeviceCorrection.kindFromName("Moondrop Aria"))
        assertEquals(AiEqDeviceKind.IEM, AiEqDeviceCorrection.kindFromName("KZ ZST"))
        assertEquals(AiEqDeviceKind.IEM, AiEqDeviceCorrection.kindFromName("Shure SE215"))
        assertEquals(AiEqDeviceKind.OPEN_BACK, AiEqDeviceCorrection.kindFromName("Sennheiser HD 600"))
        assertEquals(AiEqDeviceKind.HEADPHONE, AiEqDeviceCorrection.kindFromName("Sony WH-1000XM4"))
        assertNull(AiEqDeviceCorrection.kindFromName("FiiO KA3"))
        assertNull(AiEqDeviceCorrection.kindFromName(""))
    }

    @Test fun modelNamesMatchTheList() {
        assertEquals(0, AiEqDeviceCorrection.bestMatch("Moondrop Aria", names))
        assertEquals(0, AiEqDeviceCorrection.bestMatch("moondrop aria", names))
        assertEquals(0, AiEqDeviceCorrection.bestMatch("Aria", names))
        assertEquals(3, AiEqDeviceCorrection.bestMatch("WH-1000XM4", names))
        assertEquals(3, AiEqDeviceCorrection.bestMatch("WH1000XM4", names))
        assertEquals(7, AiEqDeviceCorrection.bestMatch("AirPods Pro", names))
    }

    @Test fun differentModelsAreNotMixedUp() {
        assertEquals(4, AiEqDeviceCorrection.bestMatch("Sony WH-1000XM5", names))
        assertNull(AiEqDeviceCorrection.bestMatch("Moondrop Aria 2", names))
        assertNull(AiEqDeviceCorrection.bestMatch("AirPods Pro 2", names))
        assertNull(AiEqDeviceCorrection.bestMatch("Sony WH-1000XM6", names))
    }

    @Test fun ambiguousAndBrandOnlyNamesMatchNothing() {
        assertNull(AiEqDeviceCorrection.bestMatch("Moondrop", names))
        assertNull(AiEqDeviceCorrection.bestMatch("Sony", names))
        assertNull(AiEqDeviceCorrection.bestMatch("", names))
    }

    @Test fun plainEntryBeatsItsAltTwin() {
        assertEquals(5, AiEqDeviceCorrection.bestMatch("Sennheiser HD 558", names))
        assertEquals(6, AiEqDeviceCorrection.bestMatch("Sennheiser HD 558 (Alt)", names))
    }

    // ---- the device's default EQ -------------------------------------------------------------------------------

    @Test fun speakerGetsTheSpeakerCurve() {
        val d = resolve(AiEqRoute.SPEAKER, "This Device")
        assertEquals(AiEqDeviceKind.SPEAKER, d.kind)
        assertEquals(AiEqCurveSource.CLASS_DEFAULT, d.source)
        assertTrue(d.curve[0] < 0f)
        assertTrue(d.corrects)
    }

    @Test fun dacAloneSaysNothingAboutTheIem() {
        val d = resolve(AiEqRoute.USB, "FiiO KA3")
        assertEquals(AiEqCurveSource.NONE, d.source)
        assertFalse(d.corrects)
        assertEquals("FiiO KA3", d.label)
    }

    @Test fun dacWithPairedIemUsesThatIemsMeasurement() {
        val d = resolve(AiEqRoute.USB, "FiiO KA3", paired = "Moondrop Aria")
        assertEquals(AiEqCurveSource.AUTOEQ_MATCH, d.source)
        assertEquals("Moondrop Aria", d.matchedName)
        assertEquals(AiEqDeviceKind.IEM, d.kind)
        assertEquals("FiiO KA3 → Moondrop Aria", d.label)
        assertTrue(d.curve[1] < 0f) // the profile cuts around 105 Hz
    }

    @Test fun differentIemsBehindTheSameDacGetDifferentCurves() {
        val aria = resolve(AiEqRoute.USB, "FiiO KA3", paired = "Moondrop Aria")
        val zst = resolve(AiEqRoute.USB, "FiiO KA3", paired = "KZ ZST")
        assertNotNull(aria.curve)
        assertTrue(AiEqKnowledge.maxDelta(aria.curve, zst.curve) > 0.3f)
        assertTrue(aria.key != zst.key)
    }

    @Test fun unmatchedButRecognisableIemGetsTheIemCurve() {
        val d = resolve(AiEqRoute.USB, "FiiO KA3", paired = "KZ Mystery Edition")
        assertEquals(AiEqCurveSource.CLASS_DEFAULT, d.source)
        assertEquals(AiEqDeviceKind.IEM, d.kind)
    }

    @Test fun bluetoothHeadphoneIsFoundByItsOwnName() {
        val d = resolve(AiEqRoute.BLUETOOTH, "WH-1000XM4")
        assertEquals(AiEqCurveSource.AUTOEQ_MATCH, d.source)
        assertEquals("Sony WH-1000XM4", d.matchedName)
    }

    @Test fun unknownBluetoothDeviceGetsTheBluetoothCurve() {
        val d = resolve(AiEqRoute.BLUETOOTH, "My Speaker")
        assertEquals(AiEqDeviceKind.BLUETOOTH, d.kind)
        assertEquals(AiEqCurveSource.CLASS_DEFAULT, d.source)
        assertTrue(d.curve[9] < 0f)
    }

    @Test fun profileTheUserChoseWinsOverEverything() {
        val d = resolve(
            AiEqRoute.USB, "FiiO KA3", paired = "Moondrop Aria",
            userName = "My own profile", userBands = listOf(Band(8000f, -4f, 1f))
        )
        assertEquals(AiEqCurveSource.USER_PROFILE, d.source)
        assertEquals("My own profile", d.matchedName)
        assertTrue(d.curve[8] < 0f)
    }

    @Test fun entriesMarkedInEarAreTreatedAsIems() {
        val d = AiEqDeviceCorrection.resolve(
            deviceId = "id", route = AiEqRoute.USB, routeName = "FiiO KA3", pairedName = "KEFINE Klean",
            userProfileName = null, userProfileBands = null,
            candidateNames = listOf("KEFINE Klean", "Sony WH-1000XM4"),
            candidateBands = { listOf(Band(105f, -2f, 0.7f, BandType.LOW_SHELF)) },
            candidateInEar = { it == 0 }
        )
        assertEquals(AiEqCurveSource.AUTOEQ_MATCH, d.source)
        assertEquals(AiEqDeviceKind.IEM, d.kind)
    }

    @Test fun hdmiHasNoCorrection() {
        assertFalse(resolve(AiEqRoute.HDMI, "TV").corrects)
    }
}

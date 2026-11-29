package com.beatraxus.app.model

import org.junit.Assert.assertEquals
import org.junit.Test

class OutputDeviceLabelsTest {

    @Test fun dacWithPairedIemShowsBothNames() {
        assertEquals("FiiO KA3 → Moondrop Aria", OutputDeviceLabels.compose("FiiO KA3", "Moondrop Aria"))
    }

    @Test fun noPairingShowsTheRouteOnly() {
        assertEquals("FiiO KA3", OutputDeviceLabels.compose("FiiO KA3", null))
        assertEquals("FiiO KA3", OutputDeviceLabels.compose("FiiO KA3", ""))
        assertEquals("FiiO KA3", OutputDeviceLabels.compose("FiiO KA3", "   "))
    }

    @Test fun sameNameIsNotRepeated() {
        assertEquals("WH-1000XM4", OutputDeviceLabels.compose("WH-1000XM4", "wh-1000xm4"))
    }

    @Test fun surroundingSpacesAreTrimmed() {
        assertEquals("FiiO KA3 → Moondrop Aria", OutputDeviceLabels.compose("  FiiO KA3 ", " Moondrop Aria  "))
    }

    @Test fun missingRouteFallsBackToThePairedName() {
        assertEquals("Moondrop Aria", OutputDeviceLabels.compose("", "Moondrop Aria"))
    }
}

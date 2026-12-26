package com.beatraxus.app.smoothexport

import org.junit.Assert.assertEquals
import org.junit.Test

class ExportSegmentsTest {
    private val hour = 3_600_000_000L

    @Test fun partsDependOnTheVideoAndThePhone() {
        assertEquals(3, ExportSegments.partCount(hour, 1920, 800, 8, 16, false))
        assertEquals(2, ExportSegments.partCount(hour, 3840, 2160, 8, 16, false))
        assertEquals(1, ExportSegments.partCount(20_000_000L, 1920, 800, 8, 16, false))
        assertEquals(1, ExportSegments.partCount(hour, 1920, 800, 8, 16, true))
    }

    @Test fun cutsAreKeyFramesAndShortPartsAreSkipped() {
        assertEquals(listOf(0L, hour / 2), ExportSegments.starts(hour, 2) { it })
        assertEquals(listOf(0L), ExportSegments.starts(hour, 3) { 0L })
    }
}

package com.beatraxus.app.smoothexport

import org.junit.Assert.assertEquals
import org.junit.Test

class ExportSegmentsTest {
    private val hour = 3_600_000_000L

    @Test fun partsDependOnTheVideoAndThePhone() {
        assertEquals(6, ExportSegments.partCount(hour, 1920, 800, 8, 16, false))
        assertEquals(2, ExportSegments.partCount(hour, 1920, 800, 4, 16, false))
        assertEquals(4, ExportSegments.partCount(hour, 1920, 800, 8, 4, false))
        assertEquals(3, ExportSegments.partCount(90_000_000L, 1920, 800, 8, 16, false))
        assertEquals(3, ExportSegments.partCount(hour, 3840, 2160, 8, 16, false))
        assertEquals(1, ExportSegments.partCount(20_000_000L, 1920, 800, 8, 16, false))
        assertEquals(1, ExportSegments.partCount(hour, 1920, 800, 8, 16, true))
    }

    @Test fun cutsAreKeyFramesAndShortPartsAreSkipped() {
        assertEquals(listOf(0L, hour / 2), ExportSegments.starts(hour, 2) { it })
        assertEquals(List(6) { hour / 6 * it }, ExportSegments.starts(hour, 6) { it })
        assertEquals(listOf(0L), ExportSegments.starts(hour, 3) { 0L })
    }
}

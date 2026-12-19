package com.beatraxus.app.ui.components

import org.junit.Assert.assertArrayEquals
import org.junit.Test

class LyricFillGateTest {
    private fun gate(p: FloatArray, gap: BooleanArray = BooleanArray(p.size)): FloatArray {
        gateFill(p, gap)
        return p
    }

    @Test fun aLetterAfterAPartFilledOneStaysEmpty() {
        // Overlapping timings: the repeated word already has fill while the first copy is still being sung.
        assertArrayEquals(
            floatArrayOf(1f, 1f, 0.5f, 0f, 0f),
            gate(floatArrayOf(1f, 1f, 0.5f, 0.4f, 0.9f)),
            0f
        )
    }

    @Test fun anEmptyLetterHoldsBackEverythingAfterIt() {
        assertArrayEquals(floatArrayOf(1f, 0f, 0f, 0f), gate(floatArrayOf(1f, 0f, 0.7f, 1f)), 0f)
    }

    @Test fun aLineFilledInOrderIsUnchanged() {
        assertArrayEquals(floatArrayOf(1f, 1f, 0.3f, 0f), gate(floatArrayOf(1f, 1f, 0.3f, 0f)), 0f)
        assertArrayEquals(floatArrayOf(1f, 1f, 1f), gate(floatArrayOf(1f, 1f, 1f)), 0f)
        assertArrayEquals(floatArrayOf(0f, 0f, 0f), gate(floatArrayOf(0f, 0f, 0f)), 0f)
    }

    @Test fun spacesAndPunctuationNeverHoldTheFillBack() {
        // A line that starts with a bracket: the bracket is never "filled", yet the first letter must still fill.
        assertArrayEquals(
            floatArrayOf(0f, 0.5f, 0f),
            gate(floatArrayOf(0f, 0.5f, 0.3f), booleanArrayOf(true, false, false)),
            0f
        )
    }

    @Test fun aHyphenBetweenTwoCopiesOfAWordDoesNotLetTheSecondCopyStartEarly() {
        // pa ra va sa - pa ra va sa: the first copy is on its third letter, the second copy's timing is already running.
        val p = floatArrayOf(1f, 1f, 0.6f, 0f, 0f, 0.8f, 0.5f, 0.2f, 0f)
        val gap = booleanArrayOf(false, false, false, false, true, false, false, false, false)
        assertArrayEquals(floatArrayOf(1f, 1f, 0.6f, 0f, 0f, 0f, 0f, 0f, 0f), gate(p, gap), 0f)
    }
}

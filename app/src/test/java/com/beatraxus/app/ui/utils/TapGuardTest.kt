package com.beatraxus.app.ui.utils

import org.junit.Assert.assertTrue
import org.junit.Test

class TapGuardTest {
    @Test
    fun secondTapOfADoubleTapIsIgnored() {
        val guard = TapGuard(600)
        assertTrue(guard.allow(1_000))
        assertTrue(!guard.allow(1_200))
        assertTrue(!guard.allow(1_599))
        assertTrue(guard.allow(1_600))
    }
}

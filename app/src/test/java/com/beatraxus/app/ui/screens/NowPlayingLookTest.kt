package com.beatraxus.app.ui.screens

import com.beatraxus.app.model.NowPlayingLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NowPlayingLookTest {

    @Test
    fun classicIsTheOriginalLayout() {
        assertEquals(NowPlayingLook.Classic, NowPlayingLayout.CLASSIC.look())
        assertEquals(1f, NowPlayingLook.Classic.artWidthFraction, 0f)
        assertTrue(NowPlayingLook.Classic.transportPill && NowPlayingLook.Classic.utilityPill)
    }

    @Test
    fun everyOtherLayoutReallyDiffersFromClassic() {
        NowPlayingLayout.entries.filter { it != NowPlayingLayout.CLASSIC }.forEach {
            assertNotEquals("$it must not look like CLASSIC", NowPlayingLook.Classic, it.look())
        }
    }

    @Test
    fun layoutsDifferFromEachOther() {
        val looks = NowPlayingLayout.entries.map { it.look() }
        assertEquals(looks.size, looks.toSet().size)
    }

    @Test
    fun onlyVinylSpins() {
        NowPlayingLayout.entries.forEach { assertEquals(it == NowPlayingLayout.VINYL, it.look().artSpin) }
    }
}

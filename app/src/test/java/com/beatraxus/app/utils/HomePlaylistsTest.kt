package com.beatraxus.app.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomePlaylistsTest {
    private val now = 2_000_000_000L

    private fun track(
        id: Int, artist: String, composer: String = "", year: Int = 0,
        minutes: Double = 4.0, ageDays: Int = 100, hiRes: Boolean = false
    ) = PlaylistTrack(id, artist, composer, year, (minutes * 60_000).toLong(), now - ageDays * 86_400L, hiRes)

    @Test
    fun splitsArtistNames() {
        assertEquals(listOf("A", "B", "C", "D"), splitArtists("A, B & C feat. D"))
        assertEquals(listOf("AC/DC"), splitArtists("AC/DC"))
        assertTrue(splitArtists("<unknown>").isEmpty())
    }

    @Test
    fun buildsRowsFromTags() {
        val tracks = (1..4).map { track(it, "S. Janaki, SPB", "Ilaiyaraaja", year = 1985, hiRes = true) }
        val rows = buildHomePlaylists(tracks, now)

        assertEquals("'80s Flashback", rows.getValue(HomePlaylistKeys.CLASSICS).first().title)
        assertEquals("Ultra HD All Stars", rows.getValue(HomePlaylistKeys.ULTRA_HD).first().title)
        assertEquals("Ilaiyaraaja Hits", rows.getValue(HomePlaylistKeys.COMPOSERS).single().title)
        assertEquals(2, rows.getValue(HomePlaylistKeys.ARTISTS).size)
        assertEquals("S. Janaki & SPB", rows.getValue(HomePlaylistKeys.DUETS).single().title)
    }

    @Test
    fun rowsWithNothingToShowAreLeftOut() {
        val rows = buildHomePlaylists((1..3).map { track(it, "Unknown", ageDays = 5) }, now)
        assertEquals(setOf(HomePlaylistKeys.MOMENTS), rows.keys)
        assertEquals("Fresh Arrivals", rows.getValue(HomePlaylistKeys.MOMENTS).single().title)
    }
}

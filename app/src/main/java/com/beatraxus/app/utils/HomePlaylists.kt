package com.beatraxus.app.utils

import java.util.Locale

/*
 * Pure logic behind the playlist rows of the audio home screen ("Eternal Classics", "Ultra HD Playlists" ...).
 * Every playlist is built from tags already in the user's library; a row with nothing to show is left out.
 */

/** The home-screen section keys of the playlist rows, in their default order (below "Browse by Mood"). */
object HomePlaylistKeys {
    const val CLASSICS = "PL_CLASSICS"
    const val ULTRA_HD = "PL_ULTRA_HD"
    const val COMPOSERS = "PL_COMPOSERS"
    const val ARTISTS = "PL_ARTISTS"
    const val DUETS = "PL_DUETS"
    const val MOMENTS = "PL_MOMENTS"

    val ALL = listOf(CLASSICS, ULTRA_HD, COMPOSERS, ARTISTS, DUETS, MOMENTS)

    fun title(key: String): String = when (key) {
        CLASSICS -> "Eternal Classics"
        ULTRA_HD -> "Ultra HD Playlists"
        COMPOSERS -> "Music Directors"
        ARTISTS -> "Artist Essentials"
        DUETS -> "Duets & Collaborations"
        else -> "For Every Moment"
    }

    fun description(key: String): String = when (key) {
        CLASSICS -> "Decade flashbacks and unforgettable voices"
        ULTRA_HD -> "Playlists of your 24-bit and high sample-rate songs"
        COMPOSERS -> "The best of each composer in your library"
        ARTISTS -> "A playlist for each of your top artists"
        DUETS -> "Songs by artists who sing together"
        else -> "Quick hits, long drives and new arrivals"
    }
}

/** What the playlist builder needs to know about one song. */
data class PlaylistTrack<T>(
    val item: T,
    val artist: String,
    val composer: String,
    val year: Int,
    val durationMs: Long,
    val dateAdded: Long,
    val hiRes: Boolean
)

/** One card. [kicker] and [headline] are printed on the cover, [title] and [subtitle] under it. */
data class HomePlaylist<T>(
    val id: String,
    val kicker: String,
    val headline: String,
    val title: String,
    val subtitle: String,
    val items: List<T>
)

private const val MIN_SONGS = 3
private const val MAX_CARDS = 10
private const val MAX_SONGS = 100
/** Songs from before this year count as classics. */
private const val CLASSIC_BEFORE = 2010

private val ARTIST_SEPARATORS = Regex("\\s*(?:[,;&\\u0000]|\\bfeat\\.?\\s|\\bft\\.\\s)\\s*", RegexOption.IGNORE_CASE)
private val UNKNOWN_NAMES = setOf("", "unknown", "<unknown>", "unknown artist", "various artists", "various", "null")

/** "A, B & C feat. D" -> [A, B, C, D], without blanks, "Unknown" or repeats. */
fun splitArtists(raw: String): List<String> = raw.split(ARTIST_SEPARATORS)
    .map { it.trim().trim('(', ')').trim() }
    .filter { it.lowercase(Locale.ROOT) !in UNKNOWN_NAMES }
    .distinctBy { it.lowercase(Locale.ROOT) }

/** Groups the tracks under every name [names] gives them, ignoring case; biggest group first. */
private fun <T> groupByName(
    tracks: List<PlaylistTrack<T>>,
    names: (PlaylistTrack<T>) -> List<String>
): List<Pair<String, List<PlaylistTrack<T>>>> {
    val groups = LinkedHashMap<String, Pair<String, MutableList<PlaylistTrack<T>>>>()
    for (track in tracks) {
        for (name in names(track)) {
            groups.getOrPut(name.lowercase(Locale.ROOT)) { name to mutableListOf() }.second.add(track)
        }
    }
    return groups.values
        .filter { it.second.size >= MIN_SONGS }
        .sortedWith(
            compareByDescending<Pair<String, MutableList<PlaylistTrack<T>>>> { it.second.size }
                .thenBy { it.first.lowercase(Locale.ROOT) }
        )
}

/** The artists heard most on [tracks], for the line under a card. */
private fun <T> artistLine(tracks: List<PlaylistTrack<T>>): String {
    val names = tracks.flatMap { splitArtists(it.artist) }
    return names.groupingBy { it }.eachCount().entries
        .sortedByDescending { it.value }.take(3).joinToString(", ") { it.key }
}

private fun <T> playlist(
    id: String,
    kicker: String,
    headline: String,
    title: String,
    tracks: List<PlaylistTrack<T>>,
    subtitle: String = artistLine(tracks)
) = HomePlaylist(
    id = id,
    kicker = kicker,
    headline = headline,
    title = title,
    subtitle = subtitle.ifEmpty { "${tracks.size} songs" },
    items = tracks.take(MAX_SONGS).map { it.item }
)

private fun <T> classics(tracks: List<PlaylistTrack<T>>): List<HomePlaylist<T>> {
    val old = tracks.filter { it.year in 1900 until CLASSIC_BEFORE }
    val decades = old.groupBy { it.year / 10 * 10 }
        .filter { it.value.size >= MIN_SONGS }
        .toSortedMap()
        .map { (start, songs) ->
            val label = if (start < 2000) "'${start % 100}s" else "${start}s"
            playlist("decade_$start", "FLASHBACK", label, "$label Flashback", songs.sortedBy { it.year })
        }
    val voices = groupByName(old) { splitArtists(it.artist) }.take(MAX_CARDS - decades.size.coerceAtMost(MAX_CARDS))
        .map { (name, songs) -> playlist("classic_$name", "Unforgettable", name, "Unforgettable $name", songs) }
    return decades + voices
}

private fun <T> ultraHd(tracks: List<PlaylistTrack<T>>): List<HomePlaylist<T>> {
    val hiRes = tracks.filter { it.hiRes }
    if (hiRes.size < MIN_SONGS) return emptyList()
    val all = playlist("uhd_all", "Ultra HD", "All Stars", "Ultra HD All Stars", hiRes)
    return listOf(all) + groupByName(hiRes) { splitArtists(it.artist) }.take(MAX_CARDS - 1)
        .map { (name, songs) -> playlist("uhd_$name", "Ultra HD", name, "Ultra HD $name", songs) }
}

private fun <T> composers(tracks: List<PlaylistTrack<T>>) =
    groupByName(tracks) { splitArtists(it.composer) }.take(MAX_CARDS)
        .map { (name, songs) -> playlist("composer_$name", "The music of", name, "$name Hits", songs) }

private fun <T> artistEssentials(tracks: List<PlaylistTrack<T>>) =
    groupByName(tracks) { splitArtists(it.artist) }.take(MAX_CARDS)
        .map { (name, songs) ->
            playlist("artist_$name", "Essentials", name, "Best of $name", songs, "${songs.size} songs")
        }

private fun <T> duets(tracks: List<PlaylistTrack<T>>) =
    groupByName(tracks) { track ->
        // Every pair on the song, named in alphabetical order so "A & B" and "B & A" are one playlist.
        val names = splitArtists(track.artist).take(4).sortedBy { it.lowercase(Locale.ROOT) }
        names.flatMapIndexed { i, first -> names.drop(i + 1).map { "$first & $it" } }
    }.take(MAX_CARDS)
        .map { (pair, songs) ->
            playlist("duet_$pair", "Together", pair, pair, songs, "${songs.size} songs together")
        }

private fun <T> moments(tracks: List<PlaylistTrack<T>>, nowSeconds: Long): List<HomePlaylist<T>> {
    fun card(id: String, kicker: String, headline: String, subtitle: String, songs: List<PlaylistTrack<T>>) =
        if (songs.size < MIN_SONGS) null
        else playlist(id, kicker, headline, "$kicker $headline", songs, subtitle)

    val newest = tracks.sortedByDescending { it.dateAdded }
    return listOfNotNull(
        card(
            "moment_fresh", "Fresh", "Arrivals", "Added in the last 30 days",
            newest.filter { nowSeconds - it.dateAdded <= 30L * 24 * 3600 }
        ),
        card(
            "moment_quick", "Quick", "Hits", "Songs under 3½ minutes",
            newest.filter { it.durationMs in 60_000L..210_000L }
        ),
        card(
            "moment_long", "Long", "Drive", "Songs over 5 minutes",
            newest.filter { it.durationMs >= 300_000L }
        ),
        card(
            "moment_new", "New", "Era", "Songs from $CLASSIC_BEFORE onwards",
            tracks.filter { it.year >= CLASSIC_BEFORE }.sortedByDescending { it.year }
        )
    )
}

/**
 * The cards of every playlist row, keyed by section key. [nowSeconds] and each track's dateAdded are in seconds.
 * Rows without a single card are not in the result.
 */
fun <T> buildHomePlaylists(
    tracks: List<PlaylistTrack<T>>,
    nowSeconds: Long
): Map<String, List<HomePlaylist<T>>> = mapOf(
    HomePlaylistKeys.CLASSICS to classics(tracks),
    HomePlaylistKeys.ULTRA_HD to ultraHd(tracks),
    HomePlaylistKeys.COMPOSERS to composers(tracks),
    HomePlaylistKeys.ARTISTS to artistEssentials(tracks),
    HomePlaylistKeys.DUETS to duets(tracks),
    HomePlaylistKeys.MOMENTS to moments(tracks, nowSeconds)
).filterValues { it.isNotEmpty() }

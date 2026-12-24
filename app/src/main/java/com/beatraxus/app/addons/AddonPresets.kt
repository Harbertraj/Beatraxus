package com.beatraxus.app.addons

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * One-tap add-ons for the protocols Beatraxus speaks natively, so users don't need to build a
 * manifest ZIP by hand. Tapping one writes the same manifest.json a ZIP install would.
 */
data class AddonPreset(
    val id: String,
    val displayName: String,
    val blurb: String,
    val mediaType: String,
    val protocol: String,
    val authType: String,
    val brandColor: Color,
    val icon: ImageVector
)

object AddonPresets {
    val all: List<AddonPreset> = listOf(
        AddonPreset(
            id = "preset_navidrome",
            displayName = "Navidrome / Subsonic",
            blurb = "Your own music server — Navidrome, Airsonic, Gonic",
            mediaType = "audio",
            protocol = "subsonic",
            authType = "server_credentials",
            brandColor = Color(0xFF38B6FF),
            icon = Icons.Default.LibraryMusic
        ),
        AddonPreset(
            id = "preset_jellyfin",
            displayName = "Jellyfin",
            blurb = "Movies, shows and music from your Jellyfin server",
            mediaType = "video",
            protocol = "jellyfin",
            authType = "server_credentials",
            brandColor = Color(0xFF00A4DC),
            icon = Icons.Default.Cloud
        ),
        AddonPreset(
            id = "preset_emby",
            displayName = "Emby",
            blurb = "Movies, shows and music from your Emby server",
            mediaType = "video",
            protocol = "emby",
            authType = "server_credentials",
            brandColor = Color(0xFF52B54B),
            icon = Icons.Default.Movie
        ),
        AddonPreset(
            id = "preset_stremio",
            displayName = "Stremio catalog",
            blurb = "Paste any Stremio add-on manifest URL (direct-link streams)",
            mediaType = "video",
            protocol = "stremio",
            authType = "manifest_url",
            brandColor = Color(0xFFFF8A00),
            icon = Icons.Default.Movie
        ),
        AddonPreset(
            id = "preset_archive",
            displayName = "Internet Archive",
            blurb = "Public-domain films, concerts and albums — no sign-in",
            mediaType = "video",
            protocol = "archive_org",
            authType = "none",
            brandColor = Color(0xFF8E8E93),
            icon = Icons.Default.Archive
        ),
        AddonPreset(
            id = "preset_jamendo",
            displayName = "Jamendo Music",
            blurb = "Free music from independent artists — search by song or artist (needs a free Jamendo client ID)",
            mediaType = "audio",
            protocol = "jamendo",
            authType = "api_key",
            brandColor = Color(0xFFE5484D),
            icon = Icons.Default.MusicNote
        ),
        AddonPreset(
            id = "preset_audius",
            displayName = "Audius",
            blurb = "Independent artists, trending and search. No sign-in",
            mediaType = "audio",
            protocol = "audius",
            authType = "none",
            brandColor = Color(0xFFCC0FE0),
            icon = Icons.Default.Headphones
        ),
        AddonPreset(
            id = "preset_librivox",
            displayName = "LibriVox Audiobooks",
            blurb = "Free public-domain audiobooks. No sign-in",
            mediaType = "audio",
            protocol = "librivox",
            authType = "none",
            brandColor = Color(0xFFC9A227),
            icon = Icons.Default.MenuBook
        ),
        AddonPreset(
            id = "preset_peertube",
            displayName = "PeerTube",
            blurb = "Videos from the open PeerTube network. No sign-in",
            mediaType = "video",
            protocol = "peertube",
            authType = "none",
            brandColor = Color(0xFFF1680D),
            icon = Icons.Default.SmartDisplay
        )
    )
}

enum class AddonGroup(val label: String) { AUDIO("AUDIO"), VIDEO("VIDEO"), BOTH("AUDIO + VIDEO") }

fun addonGroupFor(protocol: String): AddonGroup = when (protocol) {
    "subsonic", "jamendo", "audius", "librivox" -> AddonGroup.AUDIO
    "stremio", "peertube" -> AddonGroup.VIDEO
    else -> AddonGroup.BOTH
}

val MusicServiceAddon.group: AddonGroup
    get() = addonGroupFor(
        when (this) {
            is SubsonicAddon -> "subsonic"
            is JamendoAddon -> "jamendo"
            is AudiusAddon -> "audius"
            is LibriVoxAddon -> "librivox"
            is StremioAddon -> "stremio"
            is PeerTubeAddon -> "peertube"
            else -> ""
        }
    )

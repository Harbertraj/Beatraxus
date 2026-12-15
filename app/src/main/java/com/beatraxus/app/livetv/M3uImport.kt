package com.beatraxus.app.livetv

import java.util.Locale

/** One line of an M3U file that points at media: a path or a link, with what its #EXTINF line said about it. */
internal data class M3uEntry(
    val title: String,
    val location: String,
    val attrs: Map<String, String> = emptyMap()
)

/** What an opened M3U file is mostly made of. Decides whether it lands in the audio or the video playlists. */
internal enum class M3uKind { AUDIO, VIDEO }

/**
 * Reads any M3U file (local paths and links alike) and tells audio playlists from video ones.
 * Pure Kotlin (no Android classes) so it can be unit-tested on the JVM.
 */
internal object M3uImport {

    private val ATTRIBUTE = Regex("([A-Za-z0-9_-]+)=\"([^\"]*)\"")

    private val AUDIO_EXT = setOf(
        "mp3", "aac", "aacp", "m4a", "flac", "wav", "ogg", "oga", "opus", "wma", "alac", "aiff", "aif", "ape", "mka", "wv"
    )
    private val VIDEO_EXT = setOf(
        "mp4", "mkv", "avi", "mov", "webm", "ts", "flv", "mpd", "m3u8", "wmv", "3gp", "mpg", "mpeg", "m4v"
    )
    private val AUDIO_GROUP_HINTS = listOf("radio", "music", "audio", "podcast", "fm")

    /** File extensions that make a link a stored video (a film, an episode) rather than a live channel. */
    val VOD_EXT = setOf("mp4", "mkv", "avi", "mov", "wmv", "webm", "mpg", "mpeg", "3gp", "m4v", "flv")

    fun extensionOf(location: String): String {
        val path = location.substringBefore('#').substringBefore('?').trimEnd('/')
        val name = path.substringAfterLast('/').substringAfterLast('\\')
        return if (name.contains('.')) name.substringAfterLast('.').lowercase(Locale.ROOT) else ""
    }

    fun entries(text: String): List<M3uEntry> {
        val found = ArrayList<M3uEntry>()
        var title = ""
        var attrs: Map<String, String> = emptyMap()
        for (raw in text.lineSequence()) {
            val line = raw.trim().trimStart('﻿')
            if (line.isEmpty()) continue
            when {
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    val matches = ATTRIBUTE.findAll(line).toList()
                    attrs = matches.associate { it.groupValues[1].lowercase(Locale.ROOT) to it.groupValues[2] }
                    val rest = line.substring(matches.lastOrNull()?.range?.last?.plus(1) ?: 0)
                    title = rest.substringAfter(',', "").trim()
                }
                line.startsWith("#") -> Unit
                else -> {
                    found += M3uEntry(title, line, attrs)
                    title = ""
                    attrs = emptyMap()
                }
            }
        }
        return found
    }

    fun detectKind(entries: List<M3uEntry>): M3uKind {
        if (entries.isEmpty()) return M3uKind.VIDEO
        var audio = 0
        var video = 0
        for (e in entries) {
            val ext = extensionOf(e.location)
            val group = e.attrs["group-title"].orEmpty().lowercase(Locale.ROOT)
            val radioFlag = e.attrs["radio"].equals("true", ignoreCase = true)
            when {
                ext in AUDIO_EXT || radioFlag -> audio++
                ext in VIDEO_EXT -> video++
                AUDIO_GROUP_HINTS.any { group.contains(it) } -> audio++
            }
        }
        // Streams with no telling address are common in TV lists, so audio must clearly win to be picked.
        return if (audio > video && audio * 2 >= entries.size) M3uKind.AUDIO else M3uKind.VIDEO
    }

    /** True for the MIME types file managers and browsers use for M3U / M3U8 playlists. */
    fun isPlaylistMime(mime: String?): Boolean = when (mime?.lowercase(Locale.ROOT)) {
        "audio/x-mpegurl", "audio/mpegurl", "audio/x-mpeg-url", "application/x-mpegurl",
        "application/vnd.apple.mpegurl", "application/mpegurl", "application/vnd.apple.mpegurl.audio" -> true
        else -> false
    }

    fun isPlaylistName(name: String?): Boolean {
        val ext = extensionOf(name ?: return false)
        return ext == "m3u" || ext == "m3u8"
    }
}

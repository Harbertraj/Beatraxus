package com.beatraxus.app.subtitles.player

import androidx.media3.common.MimeTypes
import com.beatraxus.app.subtitles.domain.SubtitleCueTimeline
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/**
 * A subtitle the player screen draws itself, outside the player's pipeline. Auto-generated subtitles are shown this
 * way: they grow while the video plays, and loading each new version into the player would reload the video.
 */
class OverlaySubtitle(
    val videoId: String,
    val timeline: SubtitleCueTimeline
)

private val NO_OVERLAY: StateFlow<OverlaySubtitle?> = MutableStateFlow(null)

interface SubtitlePlayerController {
    /** The subtitle to draw over the video, or null when the player shows its own text (or none). */
    val overlaySubtitle: StateFlow<OverlaySubtitle?> get() = NO_OVERLAY

    val activeExternalTrackId: StateFlow<String?>
    val activeExternalSubtitleName: StateFlow<String?>
    val isDelaySupported: StateFlow<Boolean>
    val currentDelayMs: StateFlow<Long>

    suspend fun attachExternalSubtitle(
        videoId: String,
        file: File,
        language: String?,
        label: String,
        mimeType: String = MimeTypes.APPLICATION_SUBRIP,
        subtitleId: String
    )

    suspend fun removeExternalSubtitle(videoId: String)

    /** Where the player is in the current video, in milliseconds (0 when there is no player). */
    suspend fun currentPositionMs(): Long = 0L

    fun selectEmbeddedTrack(groupIndex: Int)
    fun disableSubtitles()
    fun setSubtitleDelay(videoId: String, delayMs: Long, originalFileProvider: () -> File?)
    fun detachPlayer()
}

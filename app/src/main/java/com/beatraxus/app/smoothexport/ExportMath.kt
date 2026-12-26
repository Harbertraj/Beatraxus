package com.beatraxus.app.smoothexport

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Pure arithmetic of the smooth-video conversion (no Android types, unit tested). */
object ExportMath {
    val TARGETS = listOf(60, 90, 120)

    /** Time of output frame [index], counted from the first frame; computed from the index so it never drifts. */
    fun outputTimeNs(index: Long, fps: Int): Long = index * 1_000_000_000L / fps

    /** A target is worth offering only when the video is clearly slower than it. [sourceFps] 0 = unknown. */
    fun worthUpgrading(sourceFps: Float, target: Int): Boolean = sourceFps <= 0f || sourceFps < target * 0.95f

    /**
     * Output bitrate: the source's, raised less than linearly with the frame rate (the added frames are cheap to
     * encode), kept inside sane limits for the picture size.
     */
    fun bitrate(sourceBitrate: Int, sourceFps: Float, target: Int, width: Int, height: Int): Int {
        val fps = if (sourceFps > 1f) sourceFps else 30f
        val pixels = width.toLong() * height
        // 0.1 bit per pixel at 30 fps when the file does not say
        val base = if (sourceBitrate > 0) sourceBitrate.toFloat() else pixels * 3f
        // H.264 output needs more bits than the HEVC / VP9 sources it often replaces
        val wanted = base * 1.3f * sqrt(max(1f, target / fps))
        val floor = (pixels * 2.5f).toLong()
        return wanted.toLong().coerceIn(min(floor, 40_000_000L), 60_000_000L).toInt()
    }

    fun estimatedBytes(videoBitrate: Int, durationMs: Long, audioBytes: Long): Long =
        videoBitrate / 8L * durationMs / 1000L + audioBytes

    /** Seconds left, or -1 while there is too little to judge from. */
    fun etaSeconds(progress: Float, elapsedMs: Long): Long =
        if (progress < 0.01f || elapsedMs < 3000) -1L else (elapsedMs / progress * (1f - progress) / 1000f).toLong()

    fun formatEta(seconds: Long): String = when {
        seconds < 0 -> "Estimating time…"
        seconds < 60 -> "Less than a minute left"
        seconds < 3600 -> "About ${(seconds + 30) / 60} min left"
        else -> "About ${seconds / 3600} h ${(seconds % 3600) / 60} min left"
    }

    fun fileName(title: String, fps: Int, extension: String = "mp4"): String {
        val clean = title.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").trim().take(80).ifBlank { "video" }
        return "$clean ${fps}fps.$extension"
    }
}

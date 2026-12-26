package com.beatraxus.app.smoothexport

import android.content.Context
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build

/** What the setup screen needs to know about a file before converting it. */
data class VideoInfo(
    val width: Int,
    val height: Int,
    val rotation: Int,
    /** 0 when the container does not say. */
    val fps: Float,
    val durationUs: Long,
    val bitrate: Int,
    val isHdr: Boolean,
    /** [MediaFormat.KEY_COLOR_TRANSFER], 0 when unknown. */
    val transfer: Int = 0,
    val fullRange: Boolean = false
)

/** Size the phone's encoder can write at a given frame rate. */
data class EncodeSize(val width: Int, val height: Int)

object VideoProbe {

    fun MediaFormat.intOr(key: String, default: Int): Int =
        if (containsKey(key)) runCatching { getInteger(key) }.getOrDefault(default) else default

    fun hevcHdrProfile(transfer: Int): Int =
        if (transfer == MediaFormat.COLOR_TRANSFER_ST2084 && Build.VERSION.SDK_INT >= 29) {
            MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10
        } else {
            MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10
        }

    /** Null when the file has no readable video track. */
    fun probe(context: Context, uri: Uri): VideoInfo? {
        val ex = MediaExtractor()
        return try {
            ex.setDataSource(context, uri, null)
            var video: MediaFormat? = null
            for (i in 0 until ex.trackCount) {
                val f = ex.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true) { video = f; break }
            }
            val v = video ?: return null
            val durationUs = if (v.containsKey(MediaFormat.KEY_DURATION)) v.getLong(MediaFormat.KEY_DURATION) else 0L
            val fps = runCatching { v.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat() }
                .recoverCatching { v.getFloat(MediaFormat.KEY_FRAME_RATE) }.getOrDefault(0f)
            val transfer = v.intOr(MediaFormat.KEY_COLOR_TRANSFER, 0)
            VideoInfo(
                width = v.intOr(MediaFormat.KEY_WIDTH, 0),
                height = v.intOr(MediaFormat.KEY_HEIGHT, 0),
                rotation = v.intOr("rotation-degrees", 0),
                fps = fps,
                durationUs = durationUs,
                bitrate = v.intOr(MediaFormat.KEY_BIT_RATE, 0),
                isHdr = transfer == MediaFormat.COLOR_TRANSFER_ST2084 || transfer == MediaFormat.COLOR_TRANSFER_HLG,
                transfer = transfer,
                fullRange = v.intOr(MediaFormat.KEY_COLOR_RANGE, 0) == MediaFormat.COLOR_RANGE_FULL
            ).takeIf { it.width > 0 && it.height > 0 }
        } catch (e: Exception) {
            null
        } finally {
            ex.release()
        }
    }

    /**
     * The source size, or the largest smaller one (same shape) the encoder supports at [fps]. Null when even 640 px on
     * the long side is refused. A non-null [hdrTransfer] asks for a 10-bit HEVC encoder.
     */
    fun encodeSize(width: Int, height: Int, fps: Int, hdrTransfer: Int? = null): EncodeSize? {
        val mime = if (hdrTransfer != null) MediaFormat.MIMETYPE_VIDEO_HEVC else MediaFormat.MIMETYPE_VIDEO_AVC
        val profile = hdrTransfer?.let { hevcHdrProfile(it) }
        val caps = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
            .filter { it.isEncoder && (Build.VERSION.SDK_INT < 29 || it.isHardwareAccelerated) }
            .mapNotNull { info -> runCatching { info.getCapabilitiesForType(mime) }.getOrNull() }
            .filter { c -> profile == null || c.profileLevels.any { it.profile == profile } }
            .mapNotNull { it.videoCapabilities }
        val longest = maxOf(width, height)
        for (edge in listOf(longest, 3840, 2560, 1920, 1280, 960, 640).filter { it <= longest }.distinct()) {
            val s = edge.toFloat() / longest
            // keep the exact size when the encoder takes it; else round to multiples of 16, which every one does
            for (align in listOf(2, 16)) {
                val w = ((width * s).toInt() / align * align).coerceAtLeast(64)
                val h = ((height * s).toInt() / align * align).coerceAtLeast(64)
                if (caps.any { c -> runCatching { c.areSizeAndRateSupported(w, h, fps.toDouble()) }.getOrDefault(false) }) {
                    return EncodeSize(w, h)
                }
            }
        }
        return null
    }
}

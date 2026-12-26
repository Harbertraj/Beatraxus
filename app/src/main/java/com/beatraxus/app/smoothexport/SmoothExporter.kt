package com.beatraxus.app.smoothexport

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.view.Surface
import com.beatraxus.app.fpsbooster.AdaptiveQualityController
import com.beatraxus.app.fpsbooster.FallbackReason
import com.beatraxus.app.fpsbooster.OpticalFlowRenderer
import com.beatraxus.app.fpsbooster.WindowStats
import com.beatraxus.app.smoothexport.VideoProbe.intOr
import java.io.File

/**
 * Converts one file to a higher frame rate: decoder -> the FPS Booster's optical-flow renderer (offline mode) ->
 * encoder -> a video-only MP4 ([SmoothMux] adds
 * the audio and subtitles afterwards). H.264 for SDR; 10-bit HEVC when [hdr] keeps HDR; [toneMap] asks the decoder for
 * an SDR picture on phones that cannot keep it. Blocking; run on a worker thread. Nothing is timed
 * against the screen, so no frame is ever dropped or repeated for being late.
 */
class SmoothExporter(
    private val context: Context,
    private val source: Uri,
    private val info: VideoInfo,
    private val size: EncodeSize,
    private val targetFps: Int,
    private val bestQuality: Boolean,
    private val hdr: Boolean,
    private val toneMap: Boolean,
    private val isCancelled: () -> Boolean,
    private val onProgress: (Float) -> Unit,
    /** The stretch of the source to convert. [startUs] and [endUs] must be key frames (or the two ends of the file). */
    private val startUs: Long = 0L,
    private val endUs: Long = Long.MAX_VALUE,
    /** Time of the whole video's first picture, so that all parts share one output frame grid. -1: this is the start. */
    private val gridStartUs: Long = -1L
) {
    class Cancelled : Exception()

    /** Returns the source time (µs) of the first picture, which the muxer needs to keep audio in sync. */
    fun export(out: File): Long {
        var extractor: MediaExtractor? = null
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var encoderSurface: Surface? = null
        var renderer: OpticalFlowRenderer? = null
        var muxer: MediaMuxer? = null
        try {
            // ---- input ----
            val ex = MediaExtractor().also { extractor = it }
            ex.setDataSource(context, source, null)
            val videoIndex = (0 until ex.trackCount).first {
                ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
            }
            ex.selectTrack(videoIndex)
            val inFormat = ex.getTrackFormat(videoIndex)
            if (startUs > 0) ex.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

            // ---- encoder ----
            val mime = if (hdr) MediaFormat.MIMETYPE_VIDEO_HEVC else MediaFormat.MIMETYPE_VIDEO_AVC
            val bitrate = ExportMath.bitrate(info.bitrate, info.fps, targetFps, size.width, size.height)
            val outFormat = MediaFormat.createVideoFormat(mime, size.width, size.height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, targetFps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                if (hdr) {
                    setInteger(MediaFormat.KEY_PROFILE, VideoProbe.hevcHdrProfile(info.transfer))
                    setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT2020)
                    setInteger(MediaFormat.KEY_COLOR_TRANSFER, info.transfer)
                    setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED)
                    if (inFormat.containsKey(MediaFormat.KEY_HDR_STATIC_INFO)) {
                        setByteBuffer(MediaFormat.KEY_HDR_STATIC_INFO, inFormat.getByteBuffer(MediaFormat.KEY_HDR_STATIC_INFO))
                    }
                } else if (toneMap) {
                    setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT709)
                    setInteger(MediaFormat.KEY_COLOR_TRANSFER, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
                    setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED)
                } else {
                    // carry the source's colour description, so the copy does not look washed out or too dark
                    for (key in listOf(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.KEY_COLOR_RANGE, MediaFormat.KEY_COLOR_TRANSFER)) {
                        val value = inFormat.intOr(key, 0)
                        if (value != 0) setInteger(key, value)
                    }
                }
            }
            val encoderName = MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(
                MediaFormat.createVideoFormat(mime, size.width, size.height).apply {
                    if (hdr) setInteger(MediaFormat.KEY_PROFILE, VideoProbe.hevcHdrProfile(info.transfer))
                }
            )
            val enc = (if (encoderName != null) MediaCodec.createByCodecName(encoderName)
            else MediaCodec.createEncoderByType(mime)).also { encoder = it }
            enc.configure(outFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val encSurface = enc.createInputSurface().also { encoderSurface = it }
            enc.start()

            // ---- renderer ----
            var rendererError: String? = null
            val gl = OpticalFlowRenderer(encSurface, object : OpticalFlowRenderer.Callbacks {
                override fun onInputSurfaceReady(surface: Surface) = Unit
                override fun onWindow(stats: WindowStats, sourceFps: Float, workEdge: Int, addedDelayMs: Float) = Unit
                override fun onError(reason: FallbackReason, message: String) { rendererError = message }
            }, context, offline = true, hdrTransfer = if (hdr) info.transfer else 0, hdrFullRange = info.fullRange)
                .also { renderer = it }
            val quality = AdaptiveQualityController.LADDER[if (bestQuality) 0 else 2]
            val decodeSurface = gl.offlineStart(info.width, info.height, targetFps, quality)

            // ---- decoder ----
            // Rotation is written into the MP4 instead of being applied to the pixels.
            inFormat.setInteger("rotation-degrees", 0)
            if (Build.VERSION.SDK_INT >= 31) {
                inFormat.setInteger(MediaFormat.KEY_ALLOW_FRAME_DROP, 0)
                if (toneMap) inFormat.setInteger(MediaFormat.KEY_COLOR_TRANSFER_REQUEST, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
            }
            val dec = MediaCodec.createDecoderByType(inFormat.getString(MediaFormat.KEY_MIME)!!).also { decoder = it }
            dec.configure(inFormat, decodeSurface, null, 0)
            dec.start()

            val mux = MediaMuxer(out.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4).also { muxer = it }
            mux.setOrientationHint(info.rotation)

            var videoTrack = -1
            val encInfo = MediaCodec.BufferInfo()

            /** Moves whatever the encoder has finished into the file; with [end], until its end-of-stream. */
            fun drain(end: Boolean) {
                var idle = 0
                while (true) {
                    val index = enc.dequeueOutputBuffer(encInfo, if (end) 10_000L else 0L)
                    if (index == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        if (!end) return
                        check(++idle < 1000) { "the encoder did not finish" }
                    } else if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        // every track must be added before the muxer starts
                        videoTrack = mux.addTrack(enc.outputFormat)
                        mux.start()
                    } else if (index >= 0) {
                        idle = 0
                        val buffer = enc.getOutputBuffer(index)!!
                        val config = encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                        if (encInfo.size > 0 && !config) {
                            check(videoTrack >= 0) { "encoder sent data before its format" }
                            mux.writeSampleData(videoTrack, buffer, encInfo)
                        }
                        enc.releaseOutputBuffer(index, false)
                        if (encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                    }
                }
            }

            // ---- decode -> interpolate -> encode ----
            val decInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var firstNs = -1L
            var previousNs = -1L
            var lastGapNs = 1_000_000_000L / 30
            var frame = 0L
            var stalled = 0
            val startNs = if (startUs > 0) startUs * 1000L else Long.MIN_VALUE
            val endNs = if (endUs == Long.MAX_VALUE) Long.MAX_VALUE else endUs * 1000L
            var writtenFirstNs = -1L

            /** Writes every output frame that falls before [limitNs]. */
            fun emitUntil(limitNs: Long) {
                while (firstNs + ExportMath.outputTimeNs(frame, targetFps) < limitNs) {
                    if (isCancelled()) throw Cancelled()
                    val t = firstNs + ExportMath.outputTimeNs(frame, targetFps)
                    gl.offlineDraw(t, t)
                    if (writtenFirstNs < 0) writtenFirstNs = t
                    drain(false)
                    frame++
                }
            }

            while (!outputDone) {
                if (isCancelled()) throw Cancelled()
                rendererError?.let { error(it) }
                coolDown()
                if (!inputDone) {
                    val i = dec.dequeueInputBuffer(5_000L)
                    if (i >= 0) {
                        val n = ex.readSampleData(dec.getInputBuffer(i)!!, 0)
                        if (n < 0) {
                            dec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            dec.queueInputBuffer(i, 0, n, ex.sampleTime, 0)
                            ex.advance()
                        }
                    }
                }
                val o = dec.dequeueOutputBuffer(decInfo, 5_000L)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED && toneMap) {
                    val transfer = dec.outputFormat.intOr(MediaFormat.KEY_COLOR_TRANSFER, 0)
                    check(transfer != MediaFormat.COLOR_TRANSFER_ST2084 && transfer != MediaFormat.COLOR_TRANSFER_HLG) {
                        "This phone can neither keep HDR nor convert it to SDR"
                    }
                }
                if (o < 0) {
                    check(++stalled < 2000) { "the video decoder stopped responding" }
                    continue
                }
                stalled = 0
                val eos = decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                val ns = decInfo.presentationTimeUs * 1000L
                // pictures before this part's start belong to the part before it
                val show = decInfo.size > 0 && ns > previousNs && ns >= startNs
                dec.releaseOutputBuffer(o, show)
                if (show) {
                    gl.offlinePushFrame(ns)
                    if (firstNs < 0) {
                        firstNs = ns
                        if (gridStartUs >= 0) {
                            // join the whole video's frame grid at the first output time inside this part
                            firstNs = gridStartUs * 1000L
                            frame = maxOf(0L, (ns - firstNs) / 1_000_000_000L * targetFps)
                            while (firstNs + ExportMath.outputTimeNs(frame, targetFps) < ns) frame++
                        }
                    } else {
                        lastGapNs = ns - previousNs
                        emitUntil(minOf(ns, endNs))
                    }
                    previousNs = ns
                    val partUs = minOf(endUs, info.durationUs) - startUs
                    if (partUs > 0) onProgress(((decInfo.presentationTimeUs - startUs).toFloat() / partUs).coerceIn(0f, 0.99f))
                    // the next part's first picture was only needed to blend up to it
                    if (ns >= endNs) outputDone = true
                }
                if (eos) outputDone = true
            }
            check(firstNs >= 0) { "no video frame could be decoded" }
            if (previousNs < endNs) emitUntil(minOf(previousNs + lastGapNs, endNs))   // hold the last picture
            enc.signalEndOfInputStream()
            drain(true)
            mux.stop()
            onProgress(1f)
            check(writtenFirstNs >= 0) { "no frame was written" }
            return writtenFirstNs / 1000L
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { renderer?.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            runCatching { encoderSurface?.release() }
            runCatching { muxer?.release() }
            runCatching { extractor?.release() }
        }
    }

    /** Waits while the phone reports severe heat, instead of pushing it further. */
    private fun coolDown() {
        if (Build.VERSION.SDK_INT < 29) return
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        while (pm.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE && !isCancelled()) Thread.sleep(2000)
    }
}

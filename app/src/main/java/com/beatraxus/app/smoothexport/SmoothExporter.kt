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
import java.io.FileDescriptor
import java.nio.ByteBuffer

/**
 * Converts one file to a higher frame rate: decoder -> the FPS Booster's optical-flow renderer (offline mode) ->
 * H.264 encoder -> MP4, with the audio tracks copied unchanged. Blocking; run on a worker thread. Nothing is timed
 * against the screen, so no frame is ever dropped or repeated for being late.
 */
class SmoothExporter(
    private val context: Context,
    private val source: Uri,
    private val info: VideoInfo,
    private val size: EncodeSize,
    private val targetFps: Int,
    private val bestQuality: Boolean,
    private val isCancelled: () -> Boolean,
    private val onProgress: (Float) -> Unit
) {
    class Cancelled : Exception()

    private class AudioTrack(val extractor: MediaExtractor, val muxTrack: Int, var done: Boolean = false)

    fun export(out: FileDescriptor) {
        var extractor: MediaExtractor? = null
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var encoderSurface: Surface? = null
        var renderer: OpticalFlowRenderer? = null
        var muxer: MediaMuxer? = null
        val audio = ArrayList<AudioTrack>()
        try {
            // ---- input ----
            val ex = MediaExtractor().also { extractor = it }
            ex.setDataSource(context, source, null)
            val videoIndex = (0 until ex.trackCount).first {
                ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
            }
            ex.selectTrack(videoIndex)
            val inFormat = ex.getTrackFormat(videoIndex)

            // ---- encoder ----
            val bitrate = ExportMath.bitrate(info.bitrate, info.fps, targetFps, size.width, size.height)
            val outFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, size.width, size.height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, targetFps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                // carry the source's colour description, so the copy does not look washed out or too dark
                for (key in listOf(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.KEY_COLOR_RANGE, MediaFormat.KEY_COLOR_TRANSFER)) {
                    val value = inFormat.intOr(key, 0)
                    if (value != 0) setInteger(key, value)
                }
            }
            val encoderName = MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(
                MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, size.width, size.height)
            )
            val enc = (if (encoderName != null) MediaCodec.createByCodecName(encoderName)
            else MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)).also { encoder = it }
            enc.configure(outFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val encSurface = enc.createInputSurface().also { encoderSurface = it }
            enc.start()

            // ---- renderer ----
            var rendererError: String? = null
            val gl = OpticalFlowRenderer(encSurface, object : OpticalFlowRenderer.Callbacks {
                override fun onInputSurfaceReady(surface: Surface) = Unit
                override fun onWindow(stats: WindowStats, sourceFps: Float, workEdge: Int, addedDelayMs: Float) = Unit
                override fun onError(reason: FallbackReason, message: String) { rendererError = message }
            }, context, offline = true).also { renderer = it }
            val quality = AdaptiveQualityController.LADDER[if (bestQuality) 0 else 2]
            val decodeSurface = gl.offlineStart(info.width, info.height, targetFps, quality)

            // ---- decoder ----
            // Rotation is written into the MP4 instead of being applied to the pixels.
            inFormat.setInteger("rotation-degrees", 0)
            if (Build.VERSION.SDK_INT >= 31) inFormat.setInteger(MediaFormat.KEY_ALLOW_FRAME_DROP, 0)
            val dec = MediaCodec.createDecoderByType(inFormat.getString(MediaFormat.KEY_MIME)!!).also { decoder = it }
            dec.configure(inFormat, decodeSurface, null, 0)
            dec.start()

            val mux = MediaMuxer(out, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4).also { muxer = it }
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
                        addAudioTracks(mux, audio)
                        mux.start()
                    } else if (index >= 0) {
                        idle = 0
                        val buffer = enc.getOutputBuffer(index)!!
                        val config = encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                        if (encInfo.size > 0 && !config) {
                            check(videoTrack >= 0) { "encoder sent data before its format" }
                            mux.writeSampleData(videoTrack, buffer, encInfo)
                            pumpAudio(mux, audio, encInfo.presentationTimeUs)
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

            /** Writes every output frame that falls before [limitNs]. */
            fun emitUntil(limitNs: Long) {
                while (firstNs + ExportMath.outputTimeNs(frame, targetFps) < limitNs) {
                    if (isCancelled()) throw Cancelled()
                    val t = firstNs + ExportMath.outputTimeNs(frame, targetFps)
                    gl.offlineDraw(t, t)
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
                if (o < 0) {
                    check(++stalled < 2000) { "the video decoder stopped responding" }
                    continue
                }
                stalled = 0
                val eos = decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                val ns = decInfo.presentationTimeUs * 1000L
                val show = decInfo.size > 0 && ns > previousNs
                dec.releaseOutputBuffer(o, show)
                if (show) {
                    gl.offlinePushFrame(ns)
                    if (firstNs < 0) firstNs = ns else {
                        lastGapNs = ns - previousNs
                        emitUntil(ns)
                    }
                    previousNs = ns
                    if (info.durationUs > 0) onProgress((decInfo.presentationTimeUs.toFloat() / info.durationUs).coerceIn(0f, 0.99f))
                }
                if (eos) outputDone = true
            }
            check(firstNs >= 0) { "no video frame could be decoded" }
            emitUntil(previousNs + lastGapNs)   // hold the last picture for its own duration
            enc.signalEndOfInputStream()
            drain(true)
            pumpAudio(mux, audio, Long.MAX_VALUE)
            mux.stop()
            onProgress(1f)
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { renderer?.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            runCatching { encoderSurface?.release() }
            runCatching { muxer?.release() }
            runCatching { extractor?.release() }
            audio.forEach { runCatching { it.extractor.release() } }
        }
    }

    /** One extractor per audio track, so each can be read at its own pace. */
    private fun addAudioTracks(mux: MediaMuxer, into: MutableList<AudioTrack>) {
        val probe = MediaExtractor()
        val wanted = try {
            probe.setDataSource(context, source, null)
            (0 until probe.trackCount).filter {
                VideoProbe.canCopyAudio(probe.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty())
            }
        } finally {
            probe.release()
        }
        for (index in wanted) {
            val ex = MediaExtractor()
            ex.setDataSource(context, source, null)
            ex.selectTrack(index)
            into.add(AudioTrack(ex, mux.addTrack(ex.getTrackFormat(index))))
        }
    }

    private val audioBuffer: ByteBuffer = ByteBuffer.allocate(1 shl 20)

    /** Copies audio up to [untilUs], keeping it interleaved with the video in the file. */
    private fun pumpAudio(mux: MediaMuxer, tracks: List<AudioTrack>, untilUs: Long) {
        val info = MediaCodec.BufferInfo()
        for (t in tracks) {
            // sampleTime is -1 at the end of the track; the read below then marks it done
            while (!t.done && t.extractor.sampleTime <= untilUs) {
                val n = t.extractor.readSampleData(audioBuffer, 0)
                if (n < 0) { t.done = true; break }
                // encoder priming before time zero: the muxer refuses negative times
                if (t.extractor.sampleTime < 0) { t.extractor.advance(); continue }
                val sync = t.extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0
                info.set(0, n, t.extractor.sampleTime, if (sync) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                mux.writeSampleData(t.muxTrack, audioBuffer, info)
                t.extractor.advance()
            }
        }
    }

    /** Waits while the phone reports severe heat, instead of pushing it further. */
    private fun coolDown() {
        if (Build.VERSION.SDK_INT < 29) return
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        while (pm.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE && !isCancelled()) Thread.sleep(2000)
    }
}

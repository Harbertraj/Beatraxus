package com.beatraxus.app.fpsbooster.preload

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.util.Log
import android.view.Surface
import com.beatraxus.app.fpsbooster.BoosterQuality
import com.beatraxus.app.fpsbooster.AdaptiveQualityController
import com.beatraxus.app.fpsbooster.FallbackReason
import com.beatraxus.app.fpsbooster.OpticalFlowRenderer
import com.beatraxus.app.fpsbooster.WindowStats
import com.beatraxus.app.smoothexport.ExportMath
import com.beatraxus.app.smoothexport.VideoProbe
import com.beatraxus.app.smoothexport.VideoProbe.intOr
import java.util.concurrent.ConcurrentLinkedQueue

/** Position of the player, sampled on the main thread and read by the worker threads. */
class PreloadClock(startUs: Long) {
    private class Anchor(val positionUs: Long, val atNs: Long, val speed: Float, val playing: Boolean)

    @Volatile private var anchor = Anchor(startUs, System.nanoTime(), 1f, false)

    fun set(positionUs: Long, speed: Float, playing: Boolean) {
        anchor = Anchor(positionUs, System.nanoTime(), speed, playing)
    }

    val speed: Float get() = anchor.speed
    val playing: Boolean get() = anchor.playing

    fun nowUs(): Long {
        val a = anchor
        return if (a.playing) a.positionUs + ((System.nanoTime() - a.atNs) / 1000f * a.speed).toLong() else a.positionUs
    }
}

/**
 * One run of "Preload frames", from [startUs] on:
 *
 *  producer: file -> decoder -> the booster's renderer (offline mode) -> encoder -> packets kept in memory,
 *            up to [PreloadPolicy.AHEAD_US] ahead of the picture on screen;
 *  presenter: packets -> decoder -> screen, each frame at its time on the player's [clock]. It is started
 *             separately ([startPresenting]), once enough is ready and the player has let go of the surface.
 *
 * A seek needs a new session. [stop] is safe to call from the main thread; [awaitStopped] waits for both threads.
 */
class PreloadSession(
    private val context: Context,
    private val source: Uri,
    private val targetFps: Int,
    private val quality: BoosterQuality,
    private val aiFusion: Boolean,
    private val startUs: Long,
    private val clock: PreloadClock,
    /** The session before this one: it must have let go of the codecs and the surface first. */
    private var previous: PreloadSession?,
    private val onError: (String) -> Unit
) {
    private class Packet(val data: ByteArray, val ptsUs: Long, val flags: Int)

    private val packets = ConcurrentLinkedQueue<Packet>()
    @Volatile private var stopped = false
    @Volatile private var streamFormat: MediaFormat? = null
    @Volatile private var rotation = 0

    /** Video time up to which frames are ready. */
    @Volatile var readyUntilUs = startUs
        private set
    /** The whole rest of the file is ready. */
    @Volatile var finished = false
        private set
    /** Frames handed to the screen so far. */
    @Volatile var shown = 0L
        private set
    @Volatile var sourceFps = 0f
        private set
    /** Frames generated per second of work (waiting for the player not counted); 0 until measured. */
    @Volatile var generationFps = 0f
        private set

    private val producer = Thread({
        guard {
            previous?.awaitStopped(3_000)
            previous = null
            if (!stopped) produce()
        }
    }, "preload-produce")
    @Volatile private var presenting = false
    private var presenter: Thread? = null

    fun start() {
        producer.start()
    }

    /** Draws onto [output] from now on. Nothing else may be connected to it. */
    fun startPresenting(output: Surface) {
        presenting = true
        presenter = Thread({ guard { present(output) } }, "preload-present").also { it.start() }
    }

    /** Returns once the presenter has let go of the surface. */
    fun stopPresenting() {
        presenting = false
        runCatching { presenter?.join(1_000) }
        presenter = null
    }

    fun stop() {
        stopped = true
        stopPresenting()
    }

    fun awaitStopped(timeoutMs: Long) {
        runCatching { producer.join(timeoutMs) }
    }

    private fun guard(block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            Log.e(TAG, "preload failed", t)
            if (!stopped) {
                stopped = true
                onError(t.message ?: t.javaClass.simpleName)
            }
        }
    }

    private fun produce() {
        var extractor: MediaExtractor? = null
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var encoderSurface: Surface? = null
        var renderer: OpticalFlowRenderer? = null
        try {
            val info = VideoProbe.probe(context, source) ?: error("the video cannot be read")
            check(!info.isHdr) { "HDR video is not supported" }
            rotation = info.rotation
            sourceFps = info.fps
            val size = VideoProbe.encodeSize(info.width, info.height, targetFps)
            // Never silently smaller than the original picture.
            check(size != null && size.width >= info.width - 16 && size.height >= info.height - 16) {
                "this phone cannot encode ${info.width}x${info.height} at $targetFps FPS"
            }

            val ex = MediaExtractor().also { extractor = it }
            ex.setDataSource(context, source, null)
            val track = (0 until ex.trackCount).first {
                ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
            }
            ex.selectTrack(track)
            val inFormat = ex.getTrackFormat(track)
            // The player's position counts from the first picture of the file.
            val baseUs = ex.sampleTime.coerceAtLeast(0L)
            ex.seekTo(baseUs + startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

            val mime = MediaFormat.MIMETYPE_VIDEO_AVC
            // The same as "Upgrade FPS" uses, which the phone's encoder is known to accept.
            val bitrate = ExportMath.bitrate(info.bitrate, info.fps, targetFps, size.width, size.height)
            val outFormat = MediaFormat.createVideoFormat(mime, size.width, size.height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, targetFps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                if (Build.VERSION.SDK_INT >= 29) setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
                for (key in listOf(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.KEY_COLOR_RANGE, MediaFormat.KEY_COLOR_TRANSFER)) {
                    val value = inFormat.intOr(key, 0)
                    if (value != 0) setInteger(key, value)
                }
            }
            val name = MediaCodecList(MediaCodecList.REGULAR_CODECS)
                .findEncoderForFormat(MediaFormat.createVideoFormat(mime, size.width, size.height))
            val enc = (if (name != null) MediaCodec.createByCodecName(name) else MediaCodec.createEncoderByType(mime))
                .also { encoder = it }
            enc.configure(outFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val encSurface = enc.createInputSurface().also { encoderSurface = it }
            enc.start()

            var rendererError: String? = null
            val gl = OpticalFlowRenderer(encSurface, object : OpticalFlowRenderer.Callbacks {
                override fun onInputSurfaceReady(surface: Surface) = Unit
                override fun onWindow(stats: WindowStats, sourceFps: Float, workEdge: Int, addedDelayMs: Float) = Unit
                override fun onError(reason: FallbackReason, message: String) { rendererError = message }
            }, context, offline = true, hdrTransfer = 0, hdrFullRange = info.fullRange).also { renderer = it }
            if (aiFusion) gl.setAiFusion(true)
            val level = AdaptiveQualityController.LADDER.firstOrNull { it.label == quality.label }
                ?: AdaptiveQualityController.LADDER.first()
            val decodeSurface = gl.offlineStart(info.width, info.height, targetFps, level)

            inFormat.setInteger("rotation-degrees", 0)
            if (Build.VERSION.SDK_INT >= 31) inFormat.setInteger(MediaFormat.KEY_ALLOW_FRAME_DROP, 0)
            val dec = MediaCodec.createDecoderByType(inFormat.getString(MediaFormat.KEY_MIME)!!).also { decoder = it }
            dec.configure(inFormat, decodeSurface, null, 0)
            dec.start()

            val encInfo = MediaCodec.BufferInfo()

            fun drain(end: Boolean) {
                var idle = 0
                while (!stopped) {
                    val index = enc.dequeueOutputBuffer(encInfo, if (end) 10_000L else 0L)
                    if (index == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        if (!end) return
                        check(++idle < 1000) { "the encoder did not finish" }
                    } else if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        streamFormat = enc.outputFormat
                    } else if (index >= 0) {
                        idle = 0
                        val config = encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                        val eos = encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        if (encInfo.size > 0 && !config) {
                            val buffer = enc.getOutputBuffer(index)!!
                            buffer.position(encInfo.offset)
                            buffer.limit(encInfo.offset + encInfo.size)
                            val data = ByteArray(encInfo.size)
                            buffer.get(data)
                            packets.add(Packet(data, encInfo.presentationTimeUs, encInfo.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME))
                            readyUntilUs = encInfo.presentationTimeUs
                        }
                        enc.releaseOutputBuffer(index, false)
                        if (eos) return
                    }
                }
            }

            val decInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var firstNs = -1L
            var previousNs = -1L
            var lastGapNs = 1_000_000_000L / 30
            var frame = 0L
            var stalled = 0
            val startNs = startUs * 1000L
            var generated = 0
            var workStartNs = 0L
            var idleNs = 0L

            /** Generates every output frame before [limitNs], waiting while enough is ready already. */
            fun emitUntil(limitNs: Long) {
                while (!stopped) {
                    val t = firstNs + ExportMath.outputTimeNs(frame, targetFps)
                    if (t >= limitNs) return
                    while (!stopped && t / 1000L - clock.nowUs() > PreloadPolicy.AHEAD_US) {
                        val from = System.nanoTime()
                        drain(false)
                        Thread.sleep(15)
                        idleNs += System.nanoTime() - from
                    }
                    if (stopped) return
                    gl.offlineDraw(t, t)
                    drain(false)
                    frame++
                    if (workStartNs == 0L) workStartNs = System.nanoTime()
                    val workNs = System.nanoTime() - workStartNs - idleNs
                    if (++generated >= 30 && workNs > 0) generationFps = generated * 1e9f / workNs
                }
            }

            while (!outputDone && !stopped) {
                rendererError?.let { error(it) }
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
                // Times from here on are on the player's timeline.
                val ns = (decInfo.presentationTimeUs - baseUs) * 1000L
                // Decoding starts at the key frame before the start point, often seconds earlier: no motion search
                // is spent on those pictures, only on the last few.
                val show = decInfo.size > 0 && ns > previousNs && ns >= startNs - PreloadPolicy.WARM_UP_NS
                dec.releaseOutputBuffer(o, show)
                if (show) {
                    gl.offlinePushFrame(ns)
                    if (firstNs < 0) {
                        firstNs = ns
                        frame = PreloadPolicy.firstIndex(firstNs, startNs, targetFps)
                    } else {
                        lastGapNs = ns - previousNs
                        emitUntil(ns)
                    }
                    previousNs = ns
                }
                if (eos) outputDone = true
            }
            if (!stopped) {
                check(firstNs >= 0) { "no video frame could be decoded" }
                emitUntil(previousNs + lastGapNs)
                enc.signalEndOfInputStream()
                drain(true)
                finished = true
            }
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { renderer?.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            runCatching { encoderSurface?.release() }
            runCatching { extractor?.release() }
        }
    }

    /** Skips what is already in the past, up to the last key frame at or before the player's position. */
    private fun dropPast() {
        val now = clock.nowUs()
        var key: Packet? = null
        for (p in packets) {
            if (p.ptsUs > now) break
            if (p.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0) key = p
        }
        val from = key ?: return
        while (packets.peek() !== from) packets.poll()
    }

    private fun present(output: Surface) {
        var decoder: MediaCodec? = null
        try {
            val format = streamFormat ?: error("nothing was encoded")
            format.setInteger("rotation-degrees", rotation)
            val mime = format.getString(MediaFormat.KEY_MIME)!!
            var opened: MediaCodec? = null
            var attempts = 0
            while (opened == null) {
                val candidate = MediaCodec.createDecoderByType(mime)
                try {
                    candidate.configure(format, output, null, 0)
                    opened = candidate
                } catch (e: Exception) {
                    // the player's decoder may still be letting go of the surface
                    candidate.release()
                    if (++attempts >= 20) throw e
                    Thread.sleep(10)
                }
            }
            val dec: MediaCodec = opened
            decoder = dec
            dec.start()
            dropPast()

            val info = MediaCodec.BufferInfo()
            var held = -1
            var heldUs = 0L
            var first = true
            while (presenting && !stopped) {
                val next = packets.peek()
                if (next != null) {
                    val i = dec.dequeueInputBuffer(0L)
                    if (i >= 0) {
                        packets.poll()
                        val buffer = dec.getInputBuffer(i)!!
                        buffer.clear()
                        buffer.put(next.data)
                        dec.queueInputBuffer(i, 0, next.data.size, next.ptsUs, next.flags)
                    }
                }
                if (held < 0) {
                    val o = dec.dequeueOutputBuffer(info, 3_000L)
                    if (o >= 0) { held = o; heldUs = info.presentationTimeUs }
                    continue
                }
                val dueUs = heldUs - clock.nowUs()
                when {
                    // while paused the first picture is shown at once
                    first && !clock.playing -> { dec.releaseOutputBuffer(held, true); held = -1; first = false; shown++ }
                    dueUs < -40_000L -> { dec.releaseOutputBuffer(held, false); held = -1 }
                    !clock.playing || dueUs > 30_000L -> Thread.sleep(4)
                    else -> {
                        val delayNs = (dueUs.coerceAtLeast(0L) * 1000L / clock.speed.coerceAtLeast(0.1f)).toLong()
                        dec.releaseOutputBuffer(held, System.nanoTime() + delayNs)
                        held = -1
                        shown++
                    }
                }
            }
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
        }
    }

    private companion object { const val TAG = "FpsPreload" }
}

package com.beatraxus.app.smoothexport

import android.app.ActivityManager
import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.util.Log
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorCompletionService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Converts several parts of one video at the same time, cut at key frames, and joins the pictures without
 * re-encoding. Every part has its own extractor, decoder, renderer and encoder, with the same settings as a single
 * pass, so the picture quality is unchanged.
 */
class ParallelExport(
    private val context: Context,
    private val source: Uri,
    private val info: VideoInfo,
    private val size: EncodeSize,
    private val targetFps: Int,
    private val bestQuality: Boolean,
    private val hdr: Boolean,
    private val toneMap: Boolean,
    private val isCancelled: () -> Boolean,
    private val onProgress: (Float) -> Unit
) {
    @Volatile private var abort = false

    /** A part failed while converting, so the phone may manage with fewer of them. */
    private class PartFailed(cause: Throwable) : Exception(cause)

    /**
     * Same contract as [SmoothExporter.export]. When the phone cannot run that many parts, tries half as many, and
     * finally one pass.
     */
    fun export(out: File): Long {
        var limit = ExportSegments.MAX_PARTS
        while (limit > 1) {
            try {
                val (starts, firstUs) = plan(limit)
                if (starts.size <= 1) break
                limit = starts.size
                return parallel(out, starts, firstUs)
            } catch (e: SmoothExporter.Cancelled) {
                throw e
            } catch (e: Exception) {
                if (isCancelled()) throw SmoothExporter.Cancelled()
                out.delete()
                // a failure outside the parts (planning, joining) would only repeat with fewer of them
                limit = if (e is PartFailed) limit / 2 else 1
                Log.w(TAG, "parallel conversion failed, trying $limit part(s)", e)
            }
        }
        return exporter(isCancelled, onProgress).export(out)
    }

    private fun exporter(
        cancelled: () -> Boolean, progress: (Float) -> Unit,
        startUs: Long = 0L, endUs: Long = Long.MAX_VALUE, gridUs: Long = -1L
    ) = SmoothExporter(
        context, source, info, size, targetFps, bestQuality, hdr, toneMap, cancelled, progress, startUs, endUs, gridUs
    )

    /** Part start times and the time of the video's first picture. */
    private fun plan(limit: Int): Pair<List<Long>, Long> {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, source, null)
            val track = (0 until extractor.trackCount).first {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
            }
            extractor.selectTrack(track)
            val firstUs = extractor.sampleTime.coerceAtLeast(0L)
            val inMime = extractor.getTrackFormat(track).getString(MediaFormat.KEY_MIME)!!
            val outMime = if (hdr) MediaFormat.MIMETYPE_VIDEO_HEVC else MediaFormat.MIMETYPE_VIDEO_AVC
            val memory = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val parts = ExportSegments.partCount(
                info.durationUs, info.width, info.height, Runtime.getRuntime().availableProcessors(),
                minOf(instances(inMime, false), instances(outMime, true)), memory?.isLowRamDevice == true
            )
            val starts = ExportSegments.starts(info.durationUs, minOf(parts, limit)) {
                extractor.seekTo(it, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                extractor.sampleTime
            }
            return starts to firstUs
        } finally {
            extractor.release()
        }
    }

    private fun instances(mime: String, encoder: Boolean): Int =
        MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
            .firstOrNull { c -> c.isEncoder == encoder && c.supportedTypes.any { it.equals(mime, true) } }
            ?.let { c -> runCatching { c.getCapabilitiesForType(mime).maxSupportedInstances }.getOrNull() } ?: 1

    private fun parallel(out: File, starts: List<Long>, firstUs: Long): Long {
        val files = starts.indices.map { File(out.parentFile, "part$it.mp4") }
        val ends = starts.drop(1) + Long.MAX_VALUE
        val lengths = starts.indices.map { minOf(ends[it], info.durationUs) - starts[it] }
        val done = FloatArray(starts.size)
        val pool = Executors.newFixedThreadPool(starts.size)
        val results = LongArray(starts.size)
        try {
            val jobs = ExecutorCompletionService<Unit>(pool)
            starts.indices.forEach { i ->
                jobs.submit {
                    results[i] = exporter(
                        { abort || isCancelled() },
                        { p ->
                            synchronized(done) {
                                done[i] = p
                                val total = done.indices.sumOf { done[it].toDouble() * lengths[it] }
                                onProgress((total / lengths.sum()).toFloat().coerceIn(0f, 0.99f))
                            }
                        },
                        starts[i], ends[i], if (i == 0) -1L else firstUs
                    ).export(files[i])
                }
            }
            repeat(starts.size) { jobs.take().get() }   // the first failure surfaces at once
            join(files, results, out)
            onProgress(1f)
            return results[0]
        } catch (e: ExecutionException) {
            throw PartFailed(e.cause ?: e)
        } finally {
            abort = true
            pool.shutdown()
            // codecs must be released before the caller retries or deletes the folder
            while (!pool.awaitTermination(1, TimeUnit.SECONDS)) Unit
            abort = false
            files.forEach { it.delete() }
        }
    }

    private fun join(parts: List<File>, partStartUs: LongArray, out: File) {
        val muxer = MediaMuxer(out.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            muxer.setOrientationHint(info.rotation)
            val buffer = ByteBuffer.allocateDirect((size.width * size.height * 3 / 2).coerceAtLeast(1 shl 20))
            val sample = MediaCodec.BufferInfo()
            var track = -1
            var codecData: List<ByteBuffer?> = emptyList()
            parts.forEachIndexed { i, file ->
                if (isCancelled()) throw SmoothExporter.Cancelled()
                val extractor = MediaExtractor()
                try {
                    extractor.setDataSource(file.path)
                    extractor.selectTrack(0)
                    val format = extractor.getTrackFormat(0)
                    val data = listOf("csd-0", "csd-1").map { if (format.containsKey(it)) format.getByteBuffer(it) else null }
                    if (i == 0) {
                        codecData = data
                        track = muxer.addTrack(format)
                        muxer.start()
                    } else {
                        // one track can only describe one encoder setup
                        check(data == codecData) { "the parts were encoded differently" }
                    }
                    val base = extractor.sampleTime
                    while (true) {
                        val n = extractor.readSampleData(buffer, 0)
                        if (n < 0) break
                        val key = extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0
                        sample.set(
                            0, n, partStartUs[i] + extractor.sampleTime - base,
                            if (key) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                        )
                        muxer.writeSampleData(track, buffer, sample)
                        extractor.advance()
                    }
                } finally {
                    extractor.release()
                }
                file.delete()
            }
            muxer.stop()
        } finally {
            runCatching { muxer.release() }
        }
    }

    private companion object {
        const val TAG = "ParallelExport"
    }
}

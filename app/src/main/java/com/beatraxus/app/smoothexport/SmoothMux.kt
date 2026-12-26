package com.beatraxus.app.smoothexport

import android.content.Context
import android.net.Uri
import android.util.Log
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegKitConfig
import com.arthenica.ffmpegkit.FFprobeKit
import com.arthenica.ffmpegkit.ReturnCode
import java.io.File
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/** Puts the new picture together with the source's audio, subtitles and chapters, copying them with FFmpeg. */
object SmoothMux {
    private const val TAG = "SmoothMux"

    /** Returns a new file in [work] (.mp4 or .mkv). [firstVideoUs] is the source time of the first picture. */
    fun mux(
        context: Context, video: File, source: Uri, rotation: Int, firstVideoUs: Long, work: File,
        isCancelled: () -> Boolean
    ): File {
        val media = FFprobeKit.getMediaInformation(input(context, source)).mediaInformation
            ?: error("The audio of this video cannot be read")
        val streams = media.streams.map {
            MuxPlan.Stream(it.index.toInt(), it.type.orEmpty(), it.codec.orEmpty())
        }
        // FFmpeg starts every input at zero, so delay the picture by however much it started after the file did.
        val offset = (firstVideoUs / 1_000_000.0 - (media.startTime?.toDoubleOrNull() ?: 0.0))
            .takeIf { abs(it) in 0.001..5.0 } ?: 0.0

        val first = MuxPlan.plan(streams, rotation)
        // If MP4 refuses an unusual track, MKV takes it.
        val plans = listOfNotNull(
            first,
            if (first.extension == "mp4" && rotation % 360 == 0) MuxPlan.mkv(streams.filter { it.type == "subtitle" }) else null
        )
        var log = ""
        for (plan in plans) {
            val out = File(work, "mixed.${plan.extension}")
            val args = ArrayList<String>()
            args += listOf("-y", "-itsoffset", String.format(Locale.US, "%.6f", offset), "-i", video.path)
            args += listOf("-i", input(context, source))
            args += listOf("-map", "0:v:0", "-map", "1:a?")
            plan.subtitles.forEach { args += listOf("-map", "1:${it.first}") }
            if (plan.extension == "mkv") args += listOf("-map", "1:t?")   // fonts of styled subtitles
            args += listOf("-map_metadata", "1", "-map_chapters", "1", "-c", "copy")
            plan.subtitles.forEachIndexed { n, sub -> args += listOf("-c:s:$n", sub.second) }
            // the new stream is HEVC only for HDR; players want it tagged hvc1 inside MP4
            if (plan.extension == "mp4" && isHevc(video)) args += listOf("-tag:v", "hvc1")
            args += listOf("-strict", "-2", "-max_muxing_queue_size", "4096", out.path)

            val done = CountDownLatch(1)
            val session = FFmpegKit.executeWithArgumentsAsync(args.toTypedArray()) { done.countDown() }
            while (!done.await(300, TimeUnit.MILLISECONDS)) {
                if (isCancelled()) {
                    FFmpegKit.cancel(session.sessionId)
                    done.await(5, TimeUnit.SECONDS)
                    throw SmoothExporter.Cancelled()
                }
            }
            if (ReturnCode.isSuccess(session.returnCode)) return out
            log = session.allLogsAsString.takeLast(1500)
            Log.w(TAG, "muxing into ${plan.extension} failed: $log")
            out.delete()
        }
        error("Could not add the audio: " + log.trim().lines().lastOrNull().orEmpty())
    }

    /** A SAF address works for one FFmpeg run only, so ask again every time. */
    private fun input(context: Context, uri: Uri): String =
        if (uri.scheme == "content") FFmpegKitConfig.getSafParameterForRead(context, uri) else uri.path!!

    private fun isHevc(video: File): Boolean =
        FFprobeKit.getMediaInformation(video.path).mediaInformation?.streams?.any { it.codec == "hevc" } == true
}

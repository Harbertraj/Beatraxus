package com.beatraxus.app.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Process
import android.util.Log
import com.beatraxus.app.model.VideoChapterEntity
import com.beatraxus.app.utils.VideoBackgroundWork
import com.beatraxus.app.xray.BoundaryRefiner
import com.beatraxus.app.xray.ChapterSelector
import com.beatraxus.app.xray.SceneBoundaryTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.FileOutputStream

/**
 * Local, on-device scene detection (nothing leaves the phone). Frames are sampled at an adaptive interval, compared by the
 * Android-free [SceneBoundaryTracker] (hard cuts, fades through black, gradual dissolves, duplicate suppression), and each
 * detected boundary is then refined to a more accurate timestamp with a handful of extra probes instead of scanning every frame.
 * A film has hundreds of camera cuts, so the boundaries are only candidates: [ChapterSelector] keeps the strongest ones with a
 * minimum spacing and a cap, and thumbnails are written only for the chapters that are kept.
 */
class SceneChangeDetector(private val context: Context) {
    private val TAG = "SceneChangeDetector"

    suspend fun detectScenes(
        videoUri: Uri,
        videoId: String,
        durationMs: Long
    ): List<VideoChapterEntity> = withContext(Dispatchers.IO) {
        val chapters = mutableListOf<VideoChapterEntity>()
        val candidates = mutableListOf<ChapterSelector.Candidate>()
        VideoBackgroundWork.mutex.withLock {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            val retriever = MediaMetadataRetriever()

            try {
                retriever.setDataSource(context, videoUri)

                val interval = adaptiveIntervalMs(durationMs)
                val tracker = SceneBoundaryTracker()
                var prevTime = 0L
                var prevGray: IntArray? = grabGray(retriever, 0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                prevGray?.let { tracker.seed(0L, it) }

                var timeMs = interval
                while (timeMs < durationMs) {
                    if (!isActive) break
                    val gray = grabGray(retriever, timeMs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    if (gray == null) { timeMs += interval; continue }

                    val boundary = tracker.onSample(timeMs, gray)
                    if (boundary != null) {
                        val before = prevGray
                        // Bounded bisection between the last two samples: at most MAX_REFINE_PROBES extra frame decodes per scene.
                        val refined = if (before != null) {
                            BoundaryRefiner.refine(prevTime, timeMs, MAX_REFINE_PROBES) { probeMs ->
                                val g = grabGray(retriever, probeMs, MediaMetadataRetriever.OPTION_CLOSEST)
                                g != null && SceneBoundaryTracker.difference(before, g) > REFINE_CHANGED_PERCENT
                            }
                        } else timeMs
                        val at = refined.coerceIn(prevTime + 1, timeMs)
                        candidates.add(ChapterSelector.Candidate(at, boundary.strength * ChapterSelector.weight(boundary.kind)))
                    }
                    prevTime = timeMs
                    prevGray = gray
                    timeMs += interval
                }

                // Only a scan that ran to the end is trusted; a cancelled one stores nothing (it will be redone next time).
                if (isActive) {
                    // The first frame is always chapter 1; the strongest changes after it follow, with spacing and a cap.
                    val times = listOf(0L) + ChapterSelector.select(candidates, durationMs)
                    times.forEachIndexed { i, at ->
                        createChapter(retriever, videoId, at, i + 1)?.let { chapters.add(it) }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to detect scenes for $videoId", e)
            } finally {
                try { retriever.release() } catch (e: Exception) {}
            }
        }

        chapters
    }

    /** Longer films are sampled more sparsely to stay light on CPU and battery: ~500 samples, clamped to 2-8 s. */
    private fun adaptiveIntervalMs(durationMs: Long): Long = (durationMs / 500L).coerceIn(2_000L, 8_000L)

    private fun grabGray(retriever: MediaMetadataRetriever, timeMs: Long, option: Int): IntArray? {
        val timeUs = timeMs * 1000L
        var bitmap: Bitmap? = null
        if (Build.VERSION.SDK_INT >= 27) {
            try { bitmap = retriever.getScaledFrameAtTime(timeUs, option, 64, 36) } catch (e: Exception) { }
        }
        if (bitmap == null) {
            val orig = try { retriever.getFrameAtTime(timeUs, option) } catch (e: Exception) { null }
            if (orig != null) {
                bitmap = Bitmap.createScaledBitmap(orig, 64, 36, true)
                if (bitmap !== orig) orig.recycle()
            }
        }
        if (bitmap == null) return null
        val gray = getGrayscaleThumb(bitmap)
        bitmap.recycle()
        return gray
    }

    private fun getGrayscaleThumb(scaled: Bitmap): IntArray {
        val width = scaled.width
        val height = scaled.height
        val pixels = IntArray(width * height)
        scaled.getPixels(pixels, 0, width, 0, 0, width, height)
        
        val grayscale = IntArray(pixels.size)
        for (i in pixels.indices) {
            val p = pixels[i]
            val r = Color.red(p)
            val g = Color.green(p)
            val b = Color.blue(p)
            grayscale[i] = (r * 0.299 + g * 0.587 + b * 0.114).toInt()
        }
        return grayscale
    }

    private fun createChapter(
        retriever: MediaMetadataRetriever,
        videoId: String,
        timeMs: Long,
        index: Int
    ): VideoChapterEntity? {
        val timeUs = timeMs * 1000L
        var scaled: Bitmap? = null
        if (Build.VERSION.SDK_INT >= 27) {
            try {
                scaled = retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 320, 180)
            } catch (e: Exception) {}
        }
        if (scaled == null) {
            val orig = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            if (orig != null) {
                scaled = Bitmap.createScaledBitmap(orig, 320, 180, true)
                orig.recycle()
            }
        }
        if (scaled == null) return null

        val thumbFile = File(context.cacheDir, "chapters/${videoId}_$timeMs.jpg").apply {
            parentFile?.mkdirs()
        }
        
        try {
            FileOutputStream(thumbFile).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 70, out)
            }
            scaled.recycle()
            
            return VideoChapterEntity(
                videoId = videoId,
                timestampMs = timeMs,
                label = "Chapter $index",
                thumbnailPath = thumbFile.absolutePath
            )
        } catch (e: Exception) {
            scaled.recycle()
            return null
        }
    }

    private companion object {
        const val MAX_REFINE_PROBES = 4
        /** A probe frame counts as "already the new scene" when it differs from the old scene's last sample by more than this. */
        const val REFINE_CHANGED_PERCENT = 7.5
    }
}

package com.beatraxus.app.engine

import android.content.Context
import android.util.Log
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegKitConfig
import com.arthenica.ffmpegkit.FFprobeKit
import com.arthenica.ffmpegkit.ReturnCode
import com.beatraxus.app.model.Video
import com.beatraxus.app.model.VideoSource
import com.beatraxus.app.xray.IntroMatcher
import com.beatraxus.app.xray.SkipIntroRules
import com.beatraxus.app.xray.SkipSegment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.abs

/**
 * Finds the skippable parts of ONE video:
 *  1. chapters the file itself calls Intro / Opening / OP;
 *  2. audio it shares with other episodes of the same show (opening theme), measured separately for every episode,
 *     so a cold open of a different length does not move the button;
 *  3. audio at the very start that it shares with other files from the same streaming service (the service's logo sting);
 *  4. for a file tagged with a streaming service and no file to compare against: the first fade to black.
 */
class SkipIntroDetector(private val context: Context) {
    private val prefs = context.getSharedPreferences("skip_intro_segments", Context.MODE_PRIVATE)

    suspend fun detect(video: Video, queue: List<Video>): List<SkipSegment> = withContext(Dispatchers.IO) {
        if (video.source != VideoSource.LOCAL) return@withContext emptyList()
        val service = SkipIntroRules.serviceOf(video.displayName) ?: SkipIntroRules.serviceOf(video.title)
        val partners = partnersFor(video, queue, service)
        // The partners are part of the key: a new episode in the folder triggers a new look.
        val key = "v2|${video.id}|${video.sizeBytes}|" + partners.joinToString(",") { it.first.id }
        prefs.getString(key, null)?.let { cached -> decode(cached)?.let { return@withContext it } }

        val found = ArrayList<SkipSegment>()
        var complete = true
        try {
            found += chapterSegments(video)

            if (partners.isNotEmpty() && found.none { !it.isLogo && it.label.contains("intro", true) }) {
                val own = fingerprint(video)
                if (own == null) {
                    complete = false
                } else {
                    for ((partner, sameShow) in partners) {
                        coroutineContext.ensureActive()
                        val other = fingerprint(partner) ?: continue
                        for (match in IntroMatcher.findMatches(own, other, 2_500)) {
                            val segment = SkipIntroRules.classify(match, sameShow, service) ?: continue
                            // At most one logo and one series intro; the first (longest) match of each wins.
                            if (found.none { it.isLogo == segment.isLogo }) found += segment
                        }
                        if (found.any { !it.isLogo && it.label.contains("intro", true) }) break
                    }
                }
            }

            if (service != null && found.none { it.isLogo }) {
                firstFadeToBlack(video)?.let { end ->
                    if (found.none { it.startMs < end }) found += SkipSegment(0L, end, "Skip $service Intro", true)
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.w(TAG, "Intro detection failed for ${video.displayName}", t)
            complete = false
        }

        val result = found.sortedBy { it.startMs }
        if (complete) prefs.edit().putString(key, encode(result)).apply()
        result
    }

    /** Files to compare against, nearest episodes first; the flag says whether it is the same show. */
    private fun partnersFor(video: Video, queue: List<Video>, service: String?): List<Pair<Video, Boolean>> {
        val local = queue.filter { it.source == VideoSource.LOCAL && it.id != video.id }
        val self = SkipIntroRules.episodeOf(video.displayName)
        val episodes = if (self == null) emptyList() else local.mapNotNull { other ->
            val e = SkipIntroRules.episodeOf(other.displayName) ?: return@mapNotNull null
            val sameShow = e.show == self.show && (e.show.isNotEmpty() || other.folderPath == video.folderPath)
            // A second copy of this very episode would match from start to end.
            if (!sameShow || (e.season == self.season && e.episode == self.episode)) null
            else other to (abs(e.season - self.season) * 1000 + abs(e.episode - self.episode))
        }.sortedBy { it.second }.take(3).map { it.first to true }

        val sameService = if (service == null || episodes.isNotEmpty()) emptyList() else local
            .filter { SkipIntroRules.serviceOf(it.displayName) == service }
            .take(2).map { it to false }
        return episodes + sameService
    }

    private suspend fun fingerprint(video: Video): IntroMatcher.Fingerprint? {
        coroutineContext.ensureActive()
        // Intros live in the first part of a video: at most 10 minutes, and never more than 40% of it.
        val seconds = if (video.durationMs > 0) (video.durationMs * 2 / 5000).coerceIn(60L, 600L) else 600L
        val out = File(context.cacheDir, "skip_intro_${System.nanoTime()}.pcm")
        try {
            val session = FFmpegKit.executeWithArguments(
                arrayOf(
                    "-hide_banner", "-y", "-t", seconds.toString(),
                    "-i", FFmpegKitConfig.getSafParameterForRead(context, video.uri),
                    "-map", "0:a:0", "-vn", "-sn", "-ac", "1", "-ar", IntroMatcher.SAMPLE_RATE.toString(),
                    "-f", "s16le", out.absolutePath
                )
            )
            if (!ReturnCode.isSuccess(session.returnCode) || !out.exists()) return null
            val shorts = ByteBuffer.wrap(out.readBytes()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            val samples = ShortArray(shorts.remaining())
            shorts.get(samples)
            coroutineContext.ensureActive()
            return IntroMatcher.fingerprint(samples)
        } finally {
            out.delete()
        }
    }

    private fun chapterSegments(video: Video): List<SkipSegment> {
        val session = FFprobeKit.executeWithArguments(
            arrayOf(
                "-v", "quiet", "-print_format", "json", "-show_chapters",
                FFmpegKitConfig.getSafParameterForRead(context, video.uri)
            )
        )
        if (!ReturnCode.isSuccess(session.returnCode)) return emptyList()
        val output = session.output.orEmpty()
        val jsonStart = output.indexOf('{')
        if (jsonStart < 0) return emptyList()
        val chapters = runCatching { JSONObject(output.substring(jsonStart)).optJSONArray("chapters") }.getOrNull()
            ?: return emptyList()
        val segments = ArrayList<SkipSegment>()
        for (i in 0 until chapters.length()) {
            val c = chapters.optJSONObject(i) ?: continue
            val title = c.optJSONObject("tags")?.optString("title").orEmpty()
            val isIntro = SkipIntroRules.isIntroChapter(title)
            val isCredits = SkipIntroRules.isEndCreditsChapter(title)
            if (!isIntro && !isCredits) continue
            val start = ((c.optString("start_time").toDoubleOrNull() ?: continue) * 1000).toLong()
            val end = ((c.optString("end_time").toDoubleOrNull() ?: continue) * 1000).toLong()
            if (end - start in 5_000..240_000) {
                segments += SkipSegment(start, end, if (isCredits) "Skip End Credits" else "Skip Intro", false)
            }
        }
        return segments
    }

    private fun firstFadeToBlack(video: Video): Long? {
        val session = FFmpegKit.executeWithArguments(
            arrayOf(
                "-hide_banner", "-t", "25",
                "-i", FFmpegKitConfig.getSafParameterForRead(context, video.uri),
                "-map", "0:v:0", "-an", "-sn", "-vf", "scale=160:-2,blackdetect=d=0.15:pix_th=0.10",
                "-f", "null", "-"
            )
        )
        if (!ReturnCode.isSuccess(session.returnCode)) return null
        return Regex("""black_start:([\d.]+)\s+black_end:([\d.]+)""").findAll(session.allLogsAsString.orEmpty())
            .map { (it.groupValues[1].toDouble() * 1000).toLong() to (it.groupValues[2].toDouble() * 1000).toLong() }
            .firstOrNull { (start, end) -> start in 2_500..15_000 && end <= 18_000 }
            ?.second
    }

    private fun encode(segments: List<SkipSegment>): String = JSONArray().apply {
        segments.forEach {
            put(JSONObject().put("s", it.startMs).put("e", it.endMs).put("l", it.label).put("g", it.isLogo))
        }
    }.toString()

    private fun decode(raw: String): List<SkipSegment>? = runCatching {
        val array = JSONArray(raw)
        List(array.length()) {
            val o = array.getJSONObject(it)
            SkipSegment(o.getLong("s"), o.getLong("e"), o.getString("l"), o.getBoolean("g"))
        }
    }.getOrNull()

    private companion object {
        const val TAG = "SkipIntroDetector"
    }
}

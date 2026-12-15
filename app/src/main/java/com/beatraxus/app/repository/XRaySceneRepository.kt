package com.beatraxus.app.repository

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToLong

data class OnlineSceneCharacter(
    val characterName: String,
    val actorName: String,
    val imdbId: String?
)

data class OnlineScene(
    val sceneNumber: Int,
    val startMs: Long,
    val endMs: Long,
    val characters: List<OnlineSceneCharacter>
)

data class OnlineSceneMatch(
    val title: String,
    val year: String?,
    val scenes: List<OnlineScene>
)

/**
 * Loads per-title scene timelines generated from the published X-Ray research dataset.
 * The video itself is never uploaded. A timeline is accepted only when its runtime is
 * close to the actual media runtime; otherwise the caller must use local scene detection.
 */
class XRaySceneRepository(context: Context) {
    private val app = context.applicationContext
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
    .build()
    private val cache = app.getSharedPreferences("xray_scene_cache_v1", Context.MODE_PRIVATE)

    suspend fun findScenes(tmdbId: Long, actualDurationMs: Long): OnlineSceneMatch? = withContext(Dispatchers.IO) {
        if (tmdbId <= 0L) return@withContext null
        val cacheKey = "tmdb_$tmdbId"
        val now = System.currentTimeMillis()
        val cached = cache.getString(cacheKey, null)
        if (cached != null && now - cache.getLong("${cacheKey}_at", 0L) < CACHE_TTL_MS) {
            return@withContext runCatching { parse(JSONObject(cached), actualDurationMs) }.getOrNull()
        }
        try {
            val url = "$DATA_BASE_URL/$tmdbId.json"
            val request = Request.Builder().url(url).header("Accept", "application/json").build()
            val raw = client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                response.body?.string()?.takeIf { it.isNotBlank() } ?: return@withContext null
            }
            val parsed = parse(JSONObject(raw), actualDurationMs) ?: return@withContext null
            cache.edit().putString(cacheKey, raw).putLong("${cacheKey}_at", now).apply()
            parsed
        } catch (_: Exception) {
            null
        }
    }

    private fun parse(root: JSONObject, actualDurationMs: Long): OnlineSceneMatch? {
        val sourceDuration = root.optLong("durationMs").takeIf { it > 0L } ?: return null
        val ratio = if (actualDurationMs > 0L) actualDurationMs.toDouble() / sourceDuration else 1.0
        // Reject different cuts instead of silently sending users to the wrong moment.
        if (ratio !in 0.92..1.08) return null
        val array = root.optJSONArray("scenes") ?: return null
        val scenes = buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val originalStart = item.optLong("startMs", -1L)
                val originalEnd = item.optLong("endMs", -1L)
                if (originalStart < 0L || originalEnd <= originalStart) continue
                val start = (originalStart * ratio).roundToLong().coerceAtLeast(0L)
                val end = (originalEnd * ratio).roundToLong().coerceAtLeast(start + 1L)
                val people = item.optJSONArray("characters")
                val characters = buildList {
                    if (people != null) for (p in 0 until people.length()) {
                        val person = people.optJSONObject(p) ?: continue
                        val character = person.optString("character").takeIf { it.isNotBlank() && it != "null" } ?: continue
                        val actor = person.optString("person").takeIf { it.isNotBlank() && it != "null" } ?: "Unknown actor"
                        add(OnlineSceneCharacter(character, actor, person.optString("name_id").takeIf { it.isNotBlank() && it != "null" }))
                    }
                }.distinctBy { it.characterName.lowercase() + "|" + it.actorName.lowercase() }
                add(OnlineScene(item.optInt("scene", i + 1), start, end, characters))
            }
        }.sortedBy { it.startMs }
        if (scenes.isEmpty()) return null
        return OnlineSceneMatch(
            root.optString("title", "Matched movie"),
            root.optString("year").takeIf { it.isNotBlank() && it != "null" },
            scenes
        )
    }

    companion object {
        private const val CACHE_TTL_MS = 30L * 24L * 60L * 60L * 1000L
        private const val DATA_BASE_URL = "https://raw.githubusercontent.com/Harbertraj/Beatraxus/scene-data/data"
    }
}

package com.beatraxus.app.repository
import android.content.Context
import com.beatraxus.app.BuildConfig
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class SceneCastCredit(val characterName: String, val actorName: String, val profileUrl: String?)
data class SceneCastMatch(val title: String, val year: String?, val credits: List<SceneCastCredit>, val tmdbId: Long = 0L)

/** Retrieves title-level TMDB credits; these are not per-scene appearance timestamps. */
class SceneCastRepository(context: Context) {
    private val app = context.applicationContext
    private val key = BuildConfig.TMDB_API_KEY.trim()
    private val client = OkHttpClient.Builder().connectTimeout(5, TimeUnit.SECONDS).readTimeout(7, TimeUnit.SECONDS).callTimeout(10, TimeUnit.SECONDS).build()
    private val cache = app.getSharedPreferences("scene_cast_cache", Context.MODE_PRIVATE)

    suspend fun findCast(rawTitle: String): SceneCastMatch? = withContext(Dispatchers.IO) {
        if (key.isBlank()) return@withContext null
        val parsed = VideoMetadataRepository(app).parseTitle(rawTitle)
        val title = parsed.first.trim()
        val year = parsed.second
        val series = parsed.third
        if (title.isBlank()) return@withContext null
        val cacheKey = ("cast_v3|" + title + "|" + (year ?: "") + "|" + series).lowercase().replace(Regex("[^a-z0-9|]"), "")
        cache.getString(cacheKey, null)?.let { raw ->
            runCatching { decode(JSONObject(raw)) }.getOrNull()?.let { return@withContext it }
        }
        try {
            val media = if (series) "tv" else "movie"
            val encodedTitle = URLEncoder.encode(title, "UTF-8")
            val baseUrl = "https://api.themoviedb.org/3/search/$media?api_key=$key&include_adult=false&query=$encodedTitle"
            var results = getJson(baseUrl + (year?.let { if (series) "&first_air_date_year=$it" else "&year=$it" } ?: "")).optJSONArray("results") ?: JSONArray()
            var match = select(results, title, year, series)
            // Retry without a year filter because release filenames can contain an incorrect year.
            if (match == null && year != null) {
                results = getJson(baseUrl).optJSONArray("results") ?: JSONArray()
                match = select(results, title, year, series)
            }
            if (match == null) return@withContext null
            val id = match.optLong("id")
            if (id <= 0) return@withContext null
            val episode = Regex("(?i)S(\\d{1,2})E(\\d{1,3})").find(rawTitle)
            val creditsUrl = when {
                !series -> "https://api.themoviedb.org/3/movie/$id/credits?api_key=$key"
                episode != null -> "https://api.themoviedb.org/3/tv/$id/season/${episode.groupValues[1]}/episode/${episode.groupValues[2]}/credits?api_key=$key"
                else -> "https://api.themoviedb.org/3/tv/$id/aggregate_credits?api_key=$key"
            }
            val creditJson = getJson(creditsUrl)
            var cast = creditJson.optJSONArray("cast") ?: JSONArray()
            if (series && cast.length() == 0) cast = getJson("https://api.themoviedb.org/3/tv/$id/aggregate_credits?api_key=$key").optJSONArray("cast") ?: JSONArray()
            val credits = buildList {
                for (n in 0 until cast.length()) {
                    val person = cast.optJSONObject(n) ?: continue
                    val actor = person.optString("name").takeIf { it.isNotBlank() && it != "null" } ?: continue
                    val character = person.optString("character").takeIf { it.isNotBlank() && it != "null" }
                        ?: person.optJSONArray("roles")?.optJSONObject(0)?.optString("character")?.takeIf { it.isNotBlank() && it != "null" } ?: continue
                    val profile = person.optString("profile_path").takeIf { it.isNotBlank() && it != "null" }
                    add(SceneCastCredit(character, actor, profile?.let { "https://image.tmdb.org/t/p/w185$it" }))
                    if (size >= 16) break
                }
            }.distinctBy { it.characterName.lowercase() + "|" + it.actorName.lowercase() }
            if (credits.isEmpty()) return@withContext null
            val resultTitle = match.optString(if (series) "name" else "title", title)
            val resultYear = match.optString(if (series) "first_air_date" else "release_date").take(4).takeIf { it.length == 4 } ?: year
            val result = SceneCastMatch(resultTitle, resultYear, credits, id)
            cache.edit().putString(cacheKey, encode(result).toString()).apply()
            result
        } catch (_: Exception) { null }
    }

    private fun select(results: JSONArray, title: String, year: String?, series: Boolean): JSONObject? {
        val wanted = norm(title)
        var best: JSONObject? = null
        var bestScore = 0.0
        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            val name = item.optString(if (series) "name" else "title")
            if (name.isBlank()) continue
            val candidate = norm(name)
            val score = when {
                candidate == wanted -> 1.0
                candidate.startsWith(wanted) || wanted.startsWith(candidate) -> 0.86
                else -> {
                    val a = wanted.split(" ").filter(String::isNotBlank).toSet()
                    val b = candidate.split(" ").filter(String::isNotBlank).toSet()
                    if (a.isEmpty()) 0.0 else a.intersect(b).size.toDouble() / a.size
                }
            }
            val y = item.optString(if (series) "first_air_date" else "release_date").take(4)
            val adjusted = if (year != null && y.length == 4) score + if (y == year) 0.08 else -0.12 else score
            if (adjusted > bestScore) { bestScore = adjusted; best = item }
        }
        return best?.takeIf { bestScore >= 0.72 }
    }
    private fun norm(s: String) = s.lowercase().replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()
    private fun getJson(url: String): JSONObject {
        val request = Request.Builder().url(url).header("Accept", "application/json").build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("TMDB HTTP ${response.code}")
            return JSONObject(response.body?.string() ?: "{}")
        }
    }
    private fun encode(m: SceneCastMatch) = JSONObject().apply {
        put("title", m.title); put("year", m.year); put("tmdbId", m.tmdbId)
        put("credits", JSONArray().apply { m.credits.forEach { c -> put(JSONObject().put("character", c.characterName).put("actor", c.actorName).put("profile", c.profileUrl)) } })
    }
    private fun decode(o: JSONObject): SceneCastMatch {
        val a = o.optJSONArray("credits") ?: JSONArray()
        val list = buildList {
            for (i in 0 until a.length()) {
                val c = a.optJSONObject(i) ?: continue
                add(SceneCastCredit(c.optString("character"), c.optString("actor"), c.optString("profile").takeIf { it.isNotBlank() && it != "null" }))
            }
        }
        return SceneCastMatch(o.optString("title"), o.optString("year").takeIf { it.isNotBlank() && it != "null" }, list, o.optLong("tmdbId"))
    }
}

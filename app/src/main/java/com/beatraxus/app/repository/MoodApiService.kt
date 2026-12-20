package com.beatraxus.app.repository

import android.util.Log
import com.beatraxus.app.BuildConfig
import com.beatraxus.app.engine.smart.CommunityTags
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URLEncoder

class MoodApiService {
    private val client = OkHttpClient()
    private val TAG = "MoodApiService"
    private val apiKey = BuildConfig.LASTFM_API_KEY

    companion object {
        // Must match the 15 moods used in MainScreen.kt
        val STANDARD_MOODS = listOf(
            "Sleep", "Calm", "Focus", "Energetic", "Workout", "Happy", "Sad",
            "Romantic", "Party", "Motivational", "Aggressive", "Meditation",
            "Emotional", "Epic", "Dark",
            "Late Night", "Rainy Day", "Road Trip", "Heartbreak", "Sunrise", "Nostalgia",
            "Beast Mode", "Dreamy", "Soulful", "Devotional"
        )

        /** A song with fewer usable tags than this also asks for its artist's tags. */
        private const val MIN_SONG_TAGS = 4
    }

    /**
     * Community tags of the song as weights (see [CommunityTags]): how much listeners agree on each mood and
     * on each genre tag. Uses the song's own top tags (with listener counts); when the song has few, the artist's
     * top tags fill the gaps at a lower weight. Empty when offline, without an API key, or nothing is known.
     */
    suspend fun fetchCommunityTags(artist: String, title: String): CommunityTags.Result = withContext(Dispatchers.IO) {
        if (apiKey.isBlank() || artist.isBlank() || title.isBlank()) return@withContext CommunityTags.Result.EMPTY
        try {
            val song = CommunityTags.weights(
                fetchTopTags("track.getTopTags", "&artist=${enc(artist)}&track=${enc(title)}")
            )
            val artistTags = if (song.size < MIN_SONG_TAGS) {
                CommunityTags.weights(fetchTopTags("artist.getTopTags", "&artist=${enc(artist)}"))
            } else emptyMap()
            CommunityTags.resultOf(CommunityTags.merge(song, artistTags))
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching community tags", e)
            CommunityTags.Result.EMPTY
        }
    }

    /** Returns ALL moods this track matches, based on Last.fm's community tags (strongest first). */
    suspend fun fetchAccurateMoodTags(artist: String, title: String): List<String> =
        fetchCommunityTags(artist, title).moods.entries.sortedByDescending { it.value }.map { it.key }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun fetchTopTags(method: String, params: String): List<CommunityTags.Tag> {
        val url = "https://ws.audioscrobbler.com/2.0/?method=$method&api_key=$apiKey$params&autocorrect=1&format=json"
        val request = Request.Builder().url(url).header("User-Agent", "Beatraxus/1.0").build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            val body = response.body?.string() ?: return emptyList()
            return parseTopTags(body)
        }
    }

    internal fun parseTopTags(body: String): List<CommunityTags.Tag> {
        val toptags = JSONObject(body).optJSONObject("toptags") ?: return emptyList()
        // Last.fm sends a lone tag as an object instead of a one-element array.
        val array: JSONArray = toptags.optJSONArray("tag")
            ?: toptags.optJSONObject("tag")?.let { JSONArray().put(it) }
            ?: return emptyList()
        val out = ArrayList<CommunityTags.Tag>(array.length())
        for (i in 0 until array.length()) {
            val t = array.optJSONObject(i) ?: continue
            val name = t.optString("name").trim()
            if (name.isEmpty()) continue
            out += CommunityTags.Tag(name, if (t.has("count")) t.optInt("count", -1).takeIf { it >= 0 } else null)
        }
        return out
    }
}

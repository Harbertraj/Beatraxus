package com.beatraxus.app.util

import android.content.Context
import android.os.Build
import com.beatraxus.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** A newer GitHub release than the installed app. [downloadUrl] is the best APK for this phone (or the release page). */
data class AppUpdate(
    val versionName: String,
    val title: String,
    val notes: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val releasePageUrl: String,
)

/**
 * Looks for a newer GitHub release when the app opens. One small request, no account needed.
 * Any failure (offline, rate limit, odd tag) simply means "no update": it never disturbs the user.
 */
object UpdateChecker {
    private const val LATEST_URL = "https://api.github.com/repos/Harbertraj/Beatraxus/releases/latest"
    private const val PREFS = "update_checker"
    private const val KEY_DISMISSED = "dismissed_version"

    suspend fun check(context: Context): AppUpdate? = withContext(Dispatchers.IO) {
        try {
            val conn = URL(LATEST_URL).openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.setRequestProperty("User-Agent", "Beatraxus-App")
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            if (conn.responseCode != 200) return@withContext null
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            if (json.optBoolean("draft") || json.optBoolean("prerelease")) return@withContext null

            val tag = json.optString("tag_name")
            val remote = parseVersion(tag) ?: return@withContext null
            val local = parseVersion(BuildConfig.VERSION_NAME) ?: return@withContext null
            if (compare(remote, local) <= 0) return@withContext null
            if (dismissedVersion(context) == tag) return@withContext null

            val pageUrl = json.optString("html_url")
            val assets = json.optJSONArray("assets")
            val apks = buildList {
                if (assets != null) for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    val name = a.optString("name")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        add(Triple(name, a.optString("browser_download_url"), a.optLong("size")))
                    }
                }
            }
            // Pick this phone's build: matching CPU type first, then the universal APK. Skip debug builds.
            val candidates = apks.filter { !it.first.contains("debug", ignoreCase = true) }.ifEmpty { apks }
            val best = Build.SUPPORTED_ABIS.firstNotNullOfOrNull { abi -> candidates.firstOrNull { it.first.contains(abi) } }
                ?: candidates.firstOrNull { it.first.contains("universal", ignoreCase = true) }
                ?: candidates.firstOrNull()

            AppUpdate(
                versionName = tag.trimStart('v', 'V', '.'),
                title = json.optString("name").ifBlank { tag },
                notes = json.optString("body").trim(),
                downloadUrl = best?.second?.takeIf { it.isNotBlank() } ?: pageUrl,
                sizeBytes = best?.third ?: 0L,
                releasePageUrl = pageUrl,
            )
        } catch (_: Exception) {
            null
        }
    }

    /** "Later": do not show the card again for this release (a newer one will show again). */
    fun dismiss(context: Context, update: AppUpdate) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_DISMISSED, "v" + update.versionName).apply()
    }

    private fun dismissedVersion(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_DISMISSED, null)

    /** Reads "3.3.9-stable", "v3.4.0-stable", "v.2.8.3-beta" -> [3,3,9] etc. Null when no version numbers are found. */
    internal fun parseVersion(text: String): List<Int>? {
        val m = Regex("""(\d+)(?:\.(\d+))?(?:\.(\d+))?(?:\.(\d+))?""").find(text) ?: return null
        val parts = m.groupValues.drop(1).map { it.toIntOrNull() ?: 0 }
        // The 4th number (e.g. 3.4.0.1) is kept only when the text has one.
        return if (m.groupValues[4].isEmpty()) parts.take(3) else parts
    }

    internal fun compare(a: List<Int>, b: List<Int>): Int {
        for (i in 0 until maxOf(a.size, b.size)) {
            val d = a.getOrElse(i) { 0 }.compareTo(b.getOrElse(i) { 0 })
            if (d != 0) return d
        }
        return 0
    }
}

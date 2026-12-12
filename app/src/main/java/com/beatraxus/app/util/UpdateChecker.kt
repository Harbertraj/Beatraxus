package com.beatraxus.app.util

import android.content.Context
import android.os.Build
import com.beatraxus.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** A newer GitHub release than the installed app. [downloadUrl] is the best APK for this phone (or the release page). */
data class AppUpdate(
    val versionName: String,
    val title: String,
    val notes: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val releasePageUrl: String,
    /** Version code of the new release (from the update manifest); 0 when there is no manifest. */
    val versionCode: Int = 0,
    /** Set only when a small patch exists for exactly the build that is installed right now. */
    val patch: PatchUpdate? = null,
)

/**
 * A BSDIFF40 patch that turns the installed APK into the new release's APK for this phone's CPU type.
 * [sourceSha256] is the installed APK, [targetSha256] the rebuilt one (both checked before installing).
 */
data class PatchUpdate(
    val url: String,
    val sizeBytes: Long,
    val sourceSha256: String,
    val targetSha256: String,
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

            // Patch update: only when the release manifest has a patch for the installed build and CPU type.
            val patchInfo = try { findPatch(context, assets) } catch (_: Exception) { null }

            AppUpdate(
                versionName = tag.trimStart('v', 'V', '.'),
                title = json.optString("name").ifBlank { tag },
                notes = json.optString("body").trim(),
                downloadUrl = best?.second?.takeIf { it.isNotBlank() } ?: pageUrl,
                sizeBytes = best?.third ?: 0L,
                releasePageUrl = pageUrl,
                versionCode = patchInfo?.first ?: 0,
                patch = patchInfo?.second,
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Reads the release's update-manifest.json and looks for a patch whose source is exactly the installed APK
     * (same version code and same SHA-256) for one of this phone's CPU types. Returns the new version code
     * and the patch, or null (then the card offers the full APK only).
     */
    private fun findPatch(context: Context, assets: JSONArray?): Pair<Int, PatchUpdate>? {
        if (assets == null) return null
        var manifestUrl = ""
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            if (a.optString("name") == "update-manifest.json") manifestUrl = a.optString("browser_download_url")
        }
        if (manifestUrl.isBlank()) return null

        val manifest = JSONObject(httpGetText(manifestUrl) ?: return null)
        if (manifest.optInt("schemaVersion") != 1) return null
        if (manifest.optString("packageName") != context.packageName) return null
        val targetCode = manifest.optInt("versionCode")
        if (targetCode <= BuildConfig.VERSION_CODE) return null
        val entries = manifest.optJSONArray("assets") ?: return null

        // Only a plain single-APK install can be patched (split installs are not byte-identical to a release APK).
        val appInfo = context.applicationInfo
        if (!appInfo.splitSourceDirs.isNullOrEmpty()) return null

        // Candidate patches for the installed version code, in this phone's CPU order.
        val candidates = ArrayList<PatchUpdate>()
        for (abi in Build.SUPPORTED_ABIS) {
            for (j in 0 until entries.length()) {
                val entry = entries.getJSONObject(j)
                if (entry.optString("abi") != abi) continue
                val patches = entry.optJSONArray("patches") ?: continue
                for (k in 0 until patches.length()) {
                    val p = patches.getJSONObject(k)
                    if (p.optInt("sourceVersionCode") != BuildConfig.VERSION_CODE) continue
                    val url = p.optString("patchDownloadUrl")
                    val source = p.optString("sourceApkSha256").lowercase()
                    val target = p.optString("targetApkSha256").lowercase()
                    if (!url.startsWith("https://") || source.length != 64 || target.length != 64) continue
                    candidates.add(PatchUpdate(url, p.optLong("patchFileSize"), source, target))
                }
            }
        }
        if (candidates.isEmpty()) return null

        val installedSha = sha256(File(appInfo.sourceDir))
        val match = candidates.firstOrNull { it.sourceSha256 == installedSha } ?: return null
        return targetCode to match
    }

    private fun httpGetText(url: String): String? {
        val conn = URL(url).openConnection() as HttpURLConnection
        return try {
            conn.setRequestProperty("User-Agent", "Beatraxus-App")
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            if (conn.responseCode != 200) null else conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    /** Lower-case hex SHA-256 of a file. */
    internal fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(1 shl 20)
        file.inputStream().use { input ->
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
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

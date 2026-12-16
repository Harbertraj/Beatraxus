package com.beatraxus.app.util

import android.content.Context
import android.os.Build
import com.beatraxus.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    /** SHA-256 of the full APK, from the update manifest; null when the release has no manifest entry for it. */
    val fullApkSha256: String? = null,
) {
    /** True when [downloadUrl] is a real APK file the app can download itself (not just the release page). */
    val canDownloadInApp: Boolean get() = downloadUrl.endsWith(".apk", ignoreCase = true)
}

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
    private const val RELEASES_URL = "https://api.github.com/repos/Harbertraj/Beatraxus/releases?per_page=100"
    private const val PREFS = "update_checker"
    private const val KEY_DISMISSED = "dismissed_version"
    private const val KEY_OPENS_SINCE_DISMISS = "opens_since_dismiss"
    private const val KEY_BETA_TESTER = "beta_tester"
    /** After "Later", the card for the same release returns on this app open. */
    private const val REMIND_AFTER_OPENS = 5

    private val betaChanges = MutableStateFlow(0)
    /** Changes every time the Beta tester switch is flipped, so the update card can check again at once. */
    val channelChanges = betaChanges.asStateFlow()

    /** Settings > About > Beta tester. Off by default: only stable releases are offered. */
    fun isBetaTester(context: Context): Boolean = prefs(context).getBoolean(KEY_BETA_TESTER, false)

    fun setBetaTester(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_BETA_TESTER, enabled).apply()
        betaChanges.value++
    }

    /** Beta releases are marked in the tag ("v3.4.2.8-beta"); a GitHub pre-release counts as beta too. */
    internal fun isOffered(tag: String, prerelease: Boolean, betaTester: Boolean): Boolean =
        betaTester || (!prerelease && !tag.contains("beta", ignoreCase = true))

    suspend fun check(context: Context): AppUpdate? = withContext(Dispatchers.IO) {
        try {
            val local = parseVersion(BuildConfig.VERSION_NAME) ?: return@withContext null
            val list = JSONArray(httpGetText(RELEASES_URL, json = true) ?: return@withContext null)

            // Every published release newer than the installed app, newest first. Betas only for beta testers.
            val betaTester = isBetaTester(context)
            val newer = ArrayList<Pair<List<Int>, JSONObject>>()
            for (i in 0 until list.length()) {
                val r = list.getJSONObject(i)
                if (r.optBoolean("draft")) continue
                if (!isOffered(r.optString("tag_name"), r.optBoolean("prerelease"), betaTester)) continue
                val v = parseVersion(r.optString("tag_name")) ?: continue
                if (compare(v, local) > 0) newer.add(v to r)
            }
            if (newer.isEmpty()) return@withContext null
            newer.sortWith { x, y -> compare(y.first, x.first) }
            val json = newer[0].second

            val tag = json.optString("tag_name")
            if (isPostponed(context, tag)) return@withContext null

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

            // The release manifest gives the patch for the installed build and the checksum of the full APK.
            val manifest = try { loadManifest(context, assets) } catch (_: Exception) { null }
            val patchInfo = try { manifest?.let { findPatch(context, it) } } catch (_: Exception) { null }
            val fullSha = try { manifest?.let { fullApkSha(it, best?.first) } } catch (_: Exception) { null }

            // Show the card only when the release can really be installed: an APK file or a patch for this phone
            // (at least one). A release with neither (for example while its files are still uploading) is skipped.
            val hasApk = best != null && best.second.isNotBlank()
            if (!hasApk && patchInfo == null) return@withContext null

            AppUpdate(
                versionName = tag.trimStart('v', 'V', '.'),
                title = json.optString("name").ifBlank { tag },
                notes = combineNotes(newer.map { it.second.optString("tag_name") to it.second.optString("body") }),
                downloadUrl = best?.second?.takeIf { it.isNotBlank() } ?: pageUrl,
                sizeBytes = best?.third ?: 0L,
                releasePageUrl = pageUrl,
                versionCode = manifest?.optInt("versionCode") ?: 0,
                patch = patchInfo,
                fullApkSha256 = fullSha,
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * One "What's new" list for the whole jump. Each release newer than the installed app contributes its own
     * notes (newest first) under a "## version" line; the card shows one title, with version labels only when
     * several releases are combined. Headings and the standard install/APK/beta sections are dropped, and a line
     * that already appeared in a newer release is not repeated.
     */
    internal fun combineNotes(releases: List<Pair<String, String>>): String {
        val seen = HashSet<String>()
        val out = StringBuilder()
        for ((tag, body) in releases) {
            val lines = ArrayList<String>()
            for (raw in body.lines()) {
                val line = raw.trim()
                if (line.isEmpty() || line.startsWith("#")) continue
                // Everything after the first bold section title ("**Which APK to download**" ...) or rule is boilerplate.
                if (line.startsWith("---") || Regex("""^\*\*[^*]+\*\*:?$""").matches(line)) break
                val text = line.replace(Regex("""^([-*+•]|\d+[.)])\s+"""), "")
                    .replace(Regex("""\[([^\]]+)]\([^)]*\)"""), "$1")
                    .replace("**", "").replace("__", "").replace("`", "").trim()
                if (text.isEmpty() || !seen.add(text.lowercase())) continue
                lines.add(text)
            }
            if (lines.isEmpty()) continue
            if (out.isNotEmpty()) out.append('\n')
            out.append("## ").append(tag.trimStart('v', 'V', '.')).append('\n')
            lines.forEach { out.append("- ").append(it).append('\n') }
        }
        return out.toString().trim()
    }

    /** Downloads and validates the release's update-manifest.json (null when absent or not for this app/version). */
    private fun loadManifest(context: Context, assets: JSONArray?): JSONObject? {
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
        if (manifest.optInt("versionCode") <= BuildConfig.VERSION_CODE) return null
        return manifest
    }

    /** SHA-256 of the full APK asset called [apkName], when the manifest lists it. */
    private fun fullApkSha(manifest: JSONObject, apkName: String?): String? {
        if (apkName == null) return null
        val entries = manifest.optJSONArray("assets") ?: return null
        for (j in 0 until entries.length()) {
            val e = entries.getJSONObject(j)
            if (e.optString("fullApkFile") == apkName) {
                return e.optString("fullApkSha256").lowercase().takeIf { it.length == 64 }
            }
        }
        return null
    }

    /**
     * Looks in the manifest for a patch whose source is exactly the installed APK (same version code and same
     * SHA-256) for one of this phone's CPU types. Null means the card offers the full APK only.
     */
    private fun findPatch(context: Context, manifest: JSONObject): PatchUpdate? {
        val entries = manifest.optJSONArray("assets") ?: return null
        val appInfo = context.applicationInfo
        // Only a plain single-APK install can be patched (split installs are not byte-identical to a release APK).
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
        return candidates.firstOrNull { it.sourceSha256 == installedSha }
    }

    private fun httpGetText(url: String, json: Boolean = false): String? {
        val conn = URL(url).openConnection() as HttpURLConnection
        return try {
            conn.setRequestProperty("User-Agent", "Beatraxus-App")
            if (json) conn.setRequestProperty("Accept", "application/vnd.github+json")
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

    /** "Later": hide the card for this release until the app has been opened again enough times. */
    fun dismiss(context: Context, update: AppUpdate) {
        prefs(context).edit()
            .putString(KEY_DISMISSED, "v" + update.versionName)
            .putInt(KEY_OPENS_SINCE_DISMISS, 0)
            .apply()
    }

    /** Call once for every time the app is opened, before [check]. Counts the opens since "Later". */
    fun recordOpen(context: Context) {
        val prefs = prefs(context)
        if (!prefs.contains(KEY_DISMISSED)) return
        val opens = prefs.getInt(KEY_OPENS_SINCE_DISMISS, 0)
        if (opens < REMIND_AFTER_OPENS) prefs.edit().putInt(KEY_OPENS_SINCE_DISMISS, opens + 1).apply()
    }

    /** True while "Later" still hides [tag]. A newer release has another tag, so it shows at once. */
    private fun isPostponed(context: Context, tag: String): Boolean {
        val prefs = prefs(context)
        return prefs.getString(KEY_DISMISSED, null) == tag &&
            prefs.getInt(KEY_OPENS_SINCE_DISMISS, 0) < REMIND_AFTER_OPENS
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Reads "3.3.9-stable", "v3.4.0-stable", "v.2.8.3-beta" -> [3,3,9] etc. Null when no version numbers are found. */
    internal fun parseVersion(text: String): List<Int>? {
        val m = Regex("""(\d+)(?:\.(\d+))?(?:\.(\d+))?(?:\.(\d+))?""").find(text) ?: return null
        val parts = m.groupValues.drop(1).map { it.toIntOrNull() ?: 0 }
        // The 4th number (e.g. 3.4.0.1) is kept only when the text has one.
        return if (m.groupValues[4].isEmpty()) parts.take(3) else parts
    }

    /**
     * Version text for the update card: the numbers plus the release type, so "3.4.1.2-beta" shows as
     * "3.4.1.2 Beta" and "v3.4.0-stable" as "3.4.0 Stable". Text with no beta / stable mark shows just the numbers.
     */
    internal fun displayVersion(text: String): String {
        val numbers = parseVersion(text)?.joinToString(".") ?: return text.trimStart('v', 'V', '.')
        val lower = text.lowercase()
        val channel = when {
            "beta" in lower -> "Beta"
            "stable" in lower -> "Stable"
            else -> null
        }
        return if (channel != null) "$numbers $channel" else numbers
    }

    internal fun compare(a: List<Int>, b: List<Int>): Int {
        for (i in 0 until maxOf(a.size, b.size)) {
            val d = a.getOrElse(i) { 0 }.compareTo(b.getOrElse(i) { 0 })
            if (d != 0) return d
        }
        return 0
    }
}

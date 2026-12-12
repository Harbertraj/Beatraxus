package com.beatraxus.app.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.beatraxus.app.util.patch.BsPatch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Patch update: downloads the small patch, rebuilds the new APK from the APK that is installed right now,
 * checks the result against the SHA-256 published in the release manifest, then hands it to Android's installer.
 * Any problem becomes an [UpdateException] with a readable message; the card then still offers the full APK.
 */
object UpdateInstaller {
    private const val DIR = "updates"

    class UpdateException(message: String) : Exception(message)

    /** Whether Android already lets this app install APKs (Android 8+ asks once, per app). */
    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    /** Opens the "Install unknown apps" screen for this app. */
    fun openInstallPermissionSettings(context: Context) {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    /**
     * Downloads the patch and rebuilds the new APK. [onProgress] gets a label and an overall fraction 0..1
     * (called from a background thread). Returns the verified APK, ready to install.
     */
    suspend fun preparePatched(
        context: Context,
        update: AppUpdate,
        onProgress: (label: String, fraction: Float) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val patch = update.patch ?: throw UpdateException("No patch is available for this version.")
        val dir = File(context.cacheDir, DIR)
        dir.mkdirs()
        dir.listFiles()?.forEach { it.delete() } // leftovers from earlier attempts

        val base = File(context.applicationInfo.sourceDir)
        val needed = patch.sizeBytes + base.length() + 40L * 1024 * 1024
        if (dir.usableSpace < needed) {
            throw UpdateException("Not enough free storage. About %d MB is needed.".format(needed / 1_048_576))
        }

        val patchFile = File(dir, "update.patch")
        val newApk = File(dir, "update.apk")
        try {
            download(patch.url, patchFile, patch.sizeBytes) { f -> onProgress("Downloading patch", f * 0.40f) }

            onProgress("Checking installed app", 0.40f)
            ensureActive()
            if (UpdateChecker.sha256(base) != patch.sourceSha256) {
                throw UpdateException("The installed app does not match the patch.")
            }

            onProgress("Building the new version", 0.45f)
            BsPatch.apply(base, patchFile, newApk) { done, total ->
                ensureActive()
                onProgress("Building the new version", 0.45f + 0.45f * (done.toFloat() / total.coerceAtLeast(1L)))
            }
            patchFile.delete()

            onProgress("Verifying", 0.92f)
            ensureActive()
            if (UpdateChecker.sha256(newApk) != patch.targetSha256) {
                throw UpdateException("The rebuilt update failed verification.")
            }
            checkPackage(context, newApk, update.versionCode)
            onProgress("Ready to install", 1f)
            newApk
        } catch (e: CancellationException) {
            dir.listFiles()?.forEach { it.delete() }
            throw e
        } catch (e: UpdateException) {
            dir.listFiles()?.forEach { it.delete() }
            throw e
        } catch (e: Exception) {
            dir.listFiles()?.forEach { it.delete() }
            throw UpdateException("The patch update could not be completed (" + (e.message ?: e.javaClass.simpleName) + ").")
        }
    }

    /**
     * Downloads the full APK inside the app (progress bar, size and checksum checks) instead of handing the link to a
     * browser, whose download manager can stall at 100%. Returns the verified APK, ready to install.
     */
    suspend fun prepareFull(
        context: Context,
        update: AppUpdate,
        onProgress: (label: String, fraction: Float) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        if (!update.canDownloadInApp) throw UpdateException("This release has no APK file to download.")
        val dir = File(context.cacheDir, DIR)
        dir.mkdirs()
        dir.listFiles()?.forEach { it.delete() }

        val needed = update.sizeBytes + 40L * 1024 * 1024
        if (dir.usableSpace < needed) {
            throw UpdateException("Not enough free storage. About %d MB is needed.".format(needed / 1_048_576))
        }
        val apk = File(dir, "update.apk")
        try {
            download(update.downloadUrl, apk, update.sizeBytes) { f -> onProgress("Downloading update", f * 0.92f) }
            onProgress("Verifying", 0.94f)
            ensureActive()
            val expected = update.fullApkSha256
            if (expected != null && UpdateChecker.sha256(apk) != expected) {
                throw UpdateException("The downloaded file failed verification.")
            }
            checkPackage(context, apk, update.versionCode)
            onProgress("Ready to install", 1f)
            apk
        } catch (e: CancellationException) {
            dir.listFiles()?.forEach { it.delete() }
            throw e
        } catch (e: UpdateException) {
            dir.listFiles()?.forEach { it.delete() }
            throw e
        } catch (e: Exception) {
            dir.listFiles()?.forEach { it.delete() }
            throw UpdateException("The download could not be completed (" + (e.message ?: e.javaClass.simpleName) + ").")
        }
    }

    /** The file must be a Beatraxus package (and, when the new version code is known, exactly that version). */
    private fun checkPackage(context: Context, apk: File, expectedVersionCode: Int) {
        val info = context.packageManager.getPackageArchiveInfo(apk.absolutePath, 0)
        @Suppress("DEPRECATION")
        val code = info?.versionCode ?: -1
        if (info == null || info.packageName != context.packageName || (expectedVersionCode > 0 && code != expectedVersionCode)) {
            throw UpdateException("The update file is not a valid Beatraxus package.")
        }
    }

    /** Opens Android's installer for the verified APK. Android only accepts it if the signature matches the installed app. */
    fun launchInstall(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".updates", apk)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    private suspend fun download(url: String, dest: File, expectedSize: Long, onFraction: (Float) -> Unit) {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.setRequestProperty("User-Agent", "Beatraxus-App")
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            if (conn.responseCode != 200) throw UpdateException("Download failed (HTTP " + conn.responseCode + ").")
            val total = if (conn.contentLengthLong > 0) conn.contentLengthLong else expectedSize
            val buf = ByteArray(64 * 1024)
            var done = 0L
            var lastReport = 0L
            conn.inputStream.use { input ->
                FileOutputStream(dest).use { out ->
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        currentCoroutineContext().ensureActive()
                        val now = System.currentTimeMillis()
                        if (total > 0 && now - lastReport > 150) {
                            lastReport = now
                            onFraction((done.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
            }
            if (expectedSize > 0 && dest.length() != expectedSize) throw UpdateException("The download was incomplete.")
            onFraction(1f)
        } finally {
            conn.disconnect()
        }
    }
}

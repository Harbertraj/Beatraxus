package com.beatraxus.app.utils

import android.content.Context
import android.os.Build
import android.os.Looper
import android.os.Process
import android.util.Log
import com.beatraxus.app.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * A group of native libraries that is left out of the APK and downloaded the first time it is needed.
 * A download is kept only if its SHA-256 matches the one recorded when the APK was built.
 */
class RemoteNativeLib private constructor(private val group: String) {
    private class Item(val lib: String, val upload: String, val sha: String)

    private val mutex = Mutex()

    /** The CPU type this process runs as (a 32-bit APK on a 64-bit phone needs the 32-bit library). */
    private val abi: String
        get() = (if (Process.is64Bit()) Build.SUPPORTED_64_BIT_ABIS else Build.SUPPORTED_32_BIT_ABIS).first()

    private val items: List<Item> by lazy {
        BuildConfig.REMOTE_LIBS.split(';').map { it.split('|') }
            .filter { it[0] == group && it[1] == abi }
            .map { Item(it[2], it[3], it[4]) }
    }

    fun provides(lib: String) = items.any { it.lib == lib }

    private fun file(context: Context, item: Item) =
        File(context.noBackupFilesDir, "native-libs/${item.sha.take(12)}-${item.lib}")

    fun isReady(context: Context): Boolean {
        appContext = context.applicationContext
        return items.isNotEmpty() && items.all { file(context, it).isFile }
    }

    /** Loads the downloaded libraries. False if one is missing or cannot be loaded. */
    @Synchronized
    fun load(context: Context): Boolean {
        if (!isReady(context)) return false
        // One library may need another from the same group, so go round until nothing more loads.
        var left = items
        var error: UnsatisfiedLinkError? = null
        while (left.isNotEmpty()) {
            val failed = left.filter { item ->
                try {
                    System.load(file(context, item).absolutePath)
                    false
                } catch (e: UnsatisfiedLinkError) {
                    error = e
                    true
                }
            }
            if (failed.size == left.size) {
                Log.e(TAG, "cannot load $group", error)
                return false
            }
            left = failed
        }
        return true
    }

    /** For the feature code that is not a coroutine. Never downloads on the main thread. */
    fun ensureBlocking(context: Context): Boolean = when {
        isReady(context) -> true
        Looper.myLooper() == Looper.getMainLooper() -> false
        else -> runBlocking { ensure(context) }
    }

    /** Downloads what is missing. False when that fails (no internet, bad file). */
    suspend fun ensure(context: Context): Boolean = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (isReady(context)) return@withContext true
            items.isNotEmpty() && items.all { download(file(context, it), it) }
        }
    }

    private suspend fun download(target: File, item: Item): Boolean {
        if (target.isFile) return true
        val part = File(target.path + ".part")
        return try {
            target.parentFile?.mkdirs()
            val conn = URL("$BASE_URL/${item.upload}").openConnection() as HttpURLConnection
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            val digest = MessageDigest.getInstance("SHA-256")
            try {
                check(conn.responseCode == 200) { "HTTP ${conn.responseCode}" }
                conn.inputStream.use { input ->
                    part.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = input.read(buf)
                            if (n < 0) break
                            digest.update(buf, 0, n)
                            out.write(buf, 0, n)
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            check(actual == item.sha) { "checksum mismatch" }
            check(part.renameTo(target)) { "cannot save the file" }
            target.setReadOnly()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "download of ${item.upload} failed", e)
            false
        } finally {
            part.delete()
        }
    }

    companion object {
        private const val TAG = "RemoteNativeLib"
        private const val BASE_URL = "https://github.com/Harbertraj/Beatraxus/releases/download/native-libs-1"

        @Volatile internal var appContext: Context? = null

        val WEBRTC = RemoteNativeLib("webrtc")
        val TDLIB = RemoteNativeLib("tdlib")
        val ONNX = RemoteNativeLib("onnx")
        val TRANSLATE = RemoteNativeLib("translate")
    }
}

/** Where the System.loadLibrary calls inside the libraries' own classes end up (rewritten at build time). */
object NativeRedirect {
    @JvmStatic
    fun loadLibrary(name: String) {
        val file = System.mapLibraryName(name)
        val remote = with(RemoteNativeLib) { listOf(WEBRTC, TDLIB, ONNX, TRANSLATE) }.firstOrNull { it.provides(file) }
        val context = RemoteNativeLib.appContext
        if (remote == null) System.loadLibrary(name)
        else if (context == null || !remote.load(context)) throw UnsatisfiedLinkError("$name is not downloaded yet")
    }
}
package com.beatraxus.app.subtitles.generate

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlin.coroutines.cancellation.CancellationException

/** The offline models the viewer can download. Nothing is bundled in the APK. */
enum class WhisperModel(
    val title: String,
    val sizeLabel: String,
    val note: String,
    val fileName: String,
    val sha256: String
) {
    BASE("Flash", "57 MB", "Quick results, basic accuracy", "ggml-base-q5_1.bin",
        "422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898"),
    SMALL("Sharp", "181 MB", "Better accuracy, but much slower", "ggml-small-q5_1.bin",
        "ae85e4a935d7a567bd102fe55afc16bb595bdb618e11b2fc7591bc08120411bb");

    val url: String get() = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/$fileName"
}

sealed interface WhisperDownloadState {
    object Idle : WhisperDownloadState
    data class Downloading(val progress: Float) : WhisperDownloadState
    object Done : WhisperDownloadState
    data class Failed(val message: String) : WhisperDownloadState
}

object WhisperModelStore {
    private const val TAG = "WhisperModelStore"
    private const val RETIRED_FILE = "ggml-large-v3-turbo-q5_0.bin"

    private const val VAD_FILE = "ggml-silero-v6.2.0.bin"

    private val states = WhisperModel.entries.associateWith { MutableStateFlow<WhisperDownloadState>(WhisperDownloadState.Idle) }
    private val deletions = MutableStateFlow(0)
    /** Changes after a delete, so the screen redraws even when a model's download state stays the same. */
    val revision: StateFlow<Int> = deletions.asStateFlow()

    private val jobs = HashMap<WhisperModel, Job>()
    private val scope = CoroutineScope(Dispatchers.IO)
    private val client = OkHttpClient()

    fun stateFor(model: WhisperModel): StateFlow<WhisperDownloadState> = states.getValue(model).asStateFlow()

    fun file(context: Context, model: WhisperModel): File = File(File(context.filesDir, "whisper"), model.fileName)

    /** Only a finished, checksum-verified download ever gets the final name. */
    fun isDownloaded(context: Context, model: WhisperModel): Boolean = file(context, model).isFile

    /** Frees the space of a model this version no longer offers; the viewer has no other way to delete it. */
    fun deleteRetired(context: Context) {
        val dir = File(context.filesDir, "whisper")
        File(dir, RETIRED_FILE).delete()
        File(dir, "$RETIRED_FILE.part").delete()
    }

    /**
     * The small (under 1 MB) Silero voice activity model that ships in the APK, copied out once because the native
     * code reads it from a file. Null when it cannot be copied; recognition then runs without it.
     */
    @Synchronized
    fun vadModel(context: Context): File? = runCatching {
        val target = File(File(context.filesDir, "whisper"), VAD_FILE)
        if (!target.isFile) {
            target.parentFile?.mkdirs()
            val part = File(target.path + ".part")
            context.assets.open("whisper/$VAD_FILE").use { input -> part.outputStream().use { input.copyTo(it) } }
            if (!part.renameTo(target)) throw IOException("Could not save the voice activity model")
        }
        target
    }.onFailure { Log.w(TAG, "Voice activity model unavailable", it) }.getOrNull()

    fun delete(context: Context, model: WhisperModel) {
        file(context, model).delete()
        states.getValue(model).value = WhisperDownloadState.Idle
        deletions.value++
    }

    @Synchronized
    fun cancel(model: WhisperModel) {
        jobs.remove(model)?.cancel()
    }

    @Synchronized
    fun download(context: Context, model: WhisperModel) {
        if (jobs[model]?.isActive == true) return
        val state = states.getValue(model)
        val target = file(context.applicationContext, model)
        state.value = WhisperDownloadState.Downloading(0f)

        jobs[model] = scope.launch {
            val part = File(target.path + ".part")
            try {
                target.parentFile?.mkdirs()
                client.newCall(Request.Builder().url(model.url).build()).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("Download failed: HTTP ${response.code}")
                    val body = response.body ?: throw IOException("Empty response")
                    val total = body.contentLength()
                    if (total > 0 && target.parentFile!!.usableSpace < total + 50L * 1024 * 1024) {
                        throw IOException("Not enough free storage for the ${model.sizeLabel} model")
                    }
                    val digest = MessageDigest.getInstance("SHA-256")
                    var done = 0L
                    body.byteStream().use { input ->
                        part.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                ensureActive()
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                digest.update(buffer, 0, read)
                                done += read
                                if (total > 0) state.value = WhisperDownloadState.Downloading(done.toFloat() / total)
                            }
                        }
                    }
                    val hash = digest.digest().joinToString("") { "%02x".format(it) }
                    if (!hash.equals(model.sha256, ignoreCase = true)) throw IOException("Checksum mismatch")
                    if (!part.renameTo(target)) throw IOException("Could not save the model")
                    state.value = WhisperDownloadState.Done
                }
            } catch (e: CancellationException) {
                state.value = WhisperDownloadState.Idle
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Downloading ${model.fileName} failed", e)
                state.value = WhisperDownloadState.Failed(e.message ?: "Download failed")
            } finally {
                part.delete()
            }
        }
    }
}

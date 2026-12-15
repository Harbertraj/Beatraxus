package com.beatraxus.app.depth3d.ai

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

sealed interface DepthModelState {
    object NotInstalled : DepthModelState
    data class Downloading(val progress: Float) : DepthModelState
    object Installed : DepthModelState
    data class Failed(val reason: String) : DepthModelState
}

/**
 * Downloads and deletes the depth models in the app's private `models` folder. Process-wide, so a download goes on
 * when the panel or the player is closed, as long as the app keeps running. Nothing is downloaded unless asked for.
 */
object DepthModelManager {
    private const val TAG = "DepthModelManager"
    private const val SPARE_BYTES = 50L * 1024 * 1024

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client by lazy { OkHttpClient() }
    private val states = DepthModel.entries.associateWith { MutableStateFlow<DepthModelState>(DepthModelState.NotInstalled) }
    private val jobs = HashMap<DepthModel, Job>()
    private val calls = HashMap<DepthModel, Call>()

    fun file(context: Context, model: DepthModel): File =
        File(File(context.applicationContext.filesDir, "models"), model.fileName)

    /** A file is only ever moved into place after its checksum matched, so its presence is enough. */
    fun isInstalled(context: Context, model: DepthModel): Boolean = file(context, model).length() >= model.minBytes

    fun state(model: DepthModel): StateFlow<DepthModelState> = states.getValue(model).asStateFlow()

    /** Brings the states in line with what is on disk. */
    @Synchronized
    fun refresh(context: Context) {
        DepthModel.entries.forEach { model ->
            if (jobs[model]?.isActive == true) return@forEach
            val state = states.getValue(model)
            if (isInstalled(context, model)) state.value = DepthModelState.Installed
            else if (state.value !is DepthModelState.Failed) state.value = DepthModelState.NotInstalled
        }
    }

    @Synchronized
    fun download(context: Context, model: DepthModel) {
        if (jobs[model]?.isActive == true) return
        val appContext = context.applicationContext
        val state = states.getValue(model)
        state.value = DepthModelState.Downloading(0f)
        // Left over when the app was killed in the middle of a download.
        file(appContext, model).parentFile?.listFiles()
            ?.filter { it.name.startsWith(model.fileName + ".") && it.name.endsWith(".part") }
            ?.forEach { it.delete() }
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val self = coroutineContext[Job]
            // Only the download that is still registered may publish: a cancelled one must not overwrite a newer one.
            fun publish(value: DepthModelState) {
                synchronized(this@DepthModelManager) { if (jobs[model] === self) state.value = value }
            }
            try {
                fetch(appContext, model, this, ::publish)
                publish(DepthModelState.Installed)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ensureActive() // a cancelled call fails with an IOException; that is not a failed download
                Log.e(TAG, "Download of ${model.fileName} failed", e)
                publish(DepthModelState.Failed(e.message ?: "Download failed"))
            }
        }
        jobs[model] = job
        job.start()
    }

    private fun fetch(context: Context, model: DepthModel, job: CoroutineScope, publish: (DepthModelState) -> Unit) {
        val target = file(context, model)
        val folder = target.parentFile ?: throw IOException("No model folder")
        if (!folder.isDirectory && !folder.mkdirs()) throw IOException("Could not create the model folder")

        val call = client.newCall(Request.Builder().url(model.url).build())
        synchronized(this) {
            job.ensureActive()
            calls[model] = call
        }
        call.execute().use { response ->
            if (!response.isSuccessful) throw IOException("Download server answered ${response.code}")
            val body = response.body ?: throw IOException("Empty download")
            val length = body.contentLength()
            if (folder.usableSpace < maxOf(length, model.minBytes) + SPARE_BYTES) {
                throw IOException("Not enough free storage for the ${model.sizeLabel} model")
            }
            body.byteStream().use { input ->
                VerifiedFileWriter.write(
                    input, length, target, model.sha256, model.minBytes,
                    onProgress = { publish(DepthModelState.Downloading(it)) },
                    checkCancelled = { job.ensureActive() }
                )
            }
        }
    }

    @Synchronized
    fun cancel(model: DepthModel) {
        jobs.remove(model)?.cancel()
        calls.remove(model)?.cancel()
        states.getValue(model).value = DepthModelState.NotInstalled
    }

    @Synchronized
    fun delete(context: Context, model: DepthModel) {
        cancel(model)
        val file = file(context, model)
        if (file.exists() && !file.delete()) {
            states.getValue(model).value = DepthModelState.Failed("Could not delete the model file")
        }
    }
}

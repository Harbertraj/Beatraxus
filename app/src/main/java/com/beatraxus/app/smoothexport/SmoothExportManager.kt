package com.beatraxus.app.smoothexport

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import android.os.StatFs
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

/** The one conversion that may be running, and how the last one ended. UI, notification and service read this. */
object SmoothExportManager {

    data class Request(val videoId: String, val uri: Uri, val title: String, val targetFps: Int, val bestQuality: Boolean)

    sealed interface State {
        data class Running(val videoId: String, val title: String, val targetFps: Int, val progress: Float, val etaSeconds: Long) : State
        data class Done(val title: String, val targetFps: Int, val fileName: String) : State
        data class Failed(val title: String, val reason: String) : State
    }

    private const val TAG = "SmoothExport"
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val _state = MutableStateFlow<State?>(null)
    val state: StateFlow<State?> = _state.asStateFlow()
    @Volatile private var cancelled = false

    val isRunning: Boolean get() = _state.value is State.Running

    /** False when a conversion is already running. */
    @Synchronized
    fun start(context: Context, request: Request): Boolean {
        if (isRunning) return false
        val app = context.applicationContext
        cancelled = false
        _state.value = State.Running(request.videoId, request.title, request.targetFps, 0f, -1)
        SmoothExportService.start(app)
        scope.launch { run(app, request) }
        return true
    }

    fun cancel() { cancelled = true }

    /** Removes a finished / failed message. */
    @Synchronized
    fun dismiss() { if (!isRunning) _state.value = null }

    private fun run(context: Context, request: Request) {
        val wake = (context.getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "beatraxus:smoothexport")
        var output: Output? = null
        var end: State? = null
        try {
            wake.acquire(6 * 60 * 60 * 1000L)
            val info = VideoProbe.probe(context, request.uri) ?: error("This video cannot be read")
            check(!info.isHdr) { "HDR videos are not supported yet" }
            val size = VideoProbe.encodeSize(info.width, info.height, request.targetFps)
                ?: error("This phone cannot encode at ${request.targetFps} FPS")
            val bitrate = ExportMath.bitrate(info.bitrate, info.fps, request.targetFps, size.width, size.height)
            val needed = ExportMath.estimatedBytes(bitrate, info.durationUs / 1000, 0L) * 12 / 10
            check(StatFs(Environment.getExternalStorageDirectory().path).availableBytes > needed) {
                "Not enough free space (about ${needed / 1_000_000} MB needed)"
            }
            val name = ExportMath.fileName(request.title, request.targetFps)
            val out = create(context, name).also { output = it }
            val startedAt = SystemClock.elapsedRealtime()
            var shown = -1
            SmoothExporter(
                context, request.uri, info, size, request.targetFps, request.bestQuality,
                isCancelled = { cancelled },
                onProgress = { p ->
                    val permille = (p * 1000).toInt()
                    if (permille != shown) {
                        shown = permille
                        _state.value = State.Running(
                            request.videoId, request.title, request.targetFps, p,
                            ExportMath.etaSeconds(p, SystemClock.elapsedRealtime() - startedAt)
                        )
                    }
                }
            ).export(out.descriptor.fileDescriptor)
            out.publish(context)
            output = null
            end = State.Done(request.title, request.targetFps, name)
        } catch (e: SmoothExporter.Cancelled) {
            end = null
        } catch (e: Throwable) {
            Log.e(TAG, "conversion failed", e)
            end = State.Failed(request.title, e.message ?: e.javaClass.simpleName)
        } finally {
            output?.discard(context)          // never leave half a file behind
            if (wake.isHeld) wake.release()
            _state.value = end
        }
    }

    /** The new file, hidden from the gallery until it is complete. */
    private class Output(val descriptor: ParcelFileDescriptor, val uri: Uri?, val file: File?) {
        fun publish(context: Context) {
            descriptor.close()
            if (uri != null && Build.VERSION.SDK_INT >= 29) {
                context.contentResolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
            } else if (file != null) {
                MediaScannerConnection.scanFile(context, arrayOf(file.path), arrayOf("video/mp4"), null)
            }
        }

        fun discard(context: Context) {
            runCatching { descriptor.close() }
            runCatching { if (uri != null) context.contentResolver.delete(uri, null, null) else file?.delete() }
        }
    }

    /** Movies/Beatraxus; the original is never touched. */
    private fun create(context: Context, name: String): Output {
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, name)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Beatraxus")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create the output file")
            val pfd = context.contentResolver.openFileDescriptor(uri, "rw") ?: error("Could not open the output file")
            return Output(pfd, uri, null)
        }
        @Suppress("DEPRECATION")
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "Beatraxus")
        check(dir.isDirectory || dir.mkdirs()) { "Allow storage access to save the video" }
        var file = File(dir, name)
        var n = 2
        while (file.exists()) file = File(dir, "${name.removeSuffix(".mp4")} ($n).mp4").also { n++ }
        val mode = ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_CREATE
        return Output(ParcelFileDescriptor.open(file, mode), null, file)
    }
}

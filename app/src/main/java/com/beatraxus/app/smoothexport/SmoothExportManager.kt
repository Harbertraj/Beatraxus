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
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import com.beatraxus.app.BeatraxusApplication
import com.beatraxus.app.addons.AddonStreamHeaders
import com.beatraxus.app.drive.CloudVideoDataSource
import com.beatraxus.app.fpsbooster.OpticalFlowRenderer
import com.beatraxus.app.telegram.TelegramAwareDataSourceFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** The one conversion that may be running, and how the last one ended. UI, notification and service read this. */
object SmoothExportManager {

    data class Request(
        val videoId: String, val uri: Uri, val title: String, val targetFps: Int, val bestQuality: Boolean,
        /** Cloud videos are downloaded to a temporary file first. */
        val isCloud: Boolean = false,
        val sizeBytes: Long = 0L
    )

    enum class Stage(val label: String) { DOWNLOADING("Downloading"), CONVERTING("Upgrading"), FINISHING("Adding audio and subtitles") }

    sealed interface State {
        data class Running(
            val videoId: String, val title: String, val targetFps: Int, val progress: Float, val etaSeconds: Long,
            val stage: Stage = Stage.CONVERTING
        ) : State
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
        val work = File(context.externalCacheDir ?: context.cacheDir, "smoothexport")
        try {
            wake.acquire(6 * 60 * 60 * 1000L)
            work.deleteRecursively()   // left over from a killed process
            check(work.mkdirs()) { "Could not create a temporary folder" }

            val source = if (request.isCloud) Uri.fromFile(download(context, request, File(work, "source"))) else request.uri
            val info = VideoProbe.probe(context, source) ?: error("This video cannot be read")
            check(ExportMath.worthUpgrading(info.fps, request.targetFps)) { "The video is already this smooth" }

            val video = File(work, "video.mp4")
            val firstUs = convert(context, request, source, info, video)

            report(request, Stage.FINISHING, 0.99f, -1)
            val mixed = SmoothMux.mux(context, video, source, info.rotation, firstUs, work) { cancelled }
            video.delete()
            checkSpace(mixed.length())

            val name = ExportMath.fileName(request.title, request.targetFps, mixed.extension)
            val out = create(context, name).also { output = it }
            mixed.inputStream().use { input ->
                ParcelFileDescriptor.AutoCloseOutputStream(out.descriptor.dup()).use { copy(input, it) }
            }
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
            work.deleteRecursively()
            if (wake.isHeld) wake.release()
            _state.value = end
        }
    }

    /** HDR stays HDR when the phone can do it, else it is converted to SDR. Returns the first picture's time (µs). */
    private fun convert(context: Context, request: Request, source: Uri, info: VideoInfo, out: File): Long {
        fun attempt(hdr: Boolean): Long {
            val size = VideoProbe.encodeSize(info.width, info.height, request.targetFps, if (hdr) info.transfer else null)
                ?: if (hdr) throw OpticalFlowRenderer.HdrUnsupported("no 10-bit HEVC encoder")
                else error("This phone cannot encode at ${request.targetFps} FPS")
            val bitrate = ExportMath.bitrate(info.bitrate, info.fps, request.targetFps, size.width, size.height)
            // the temporary picture, the muxed file and the final copy
            checkSpace(ExportMath.estimatedBytes(bitrate, info.durationUs / 1000, 0L) * 22 / 10)
            val startedAt = SystemClock.elapsedRealtime()
            var shown = -1
            return SmoothExporter(
                context, source, info, size, request.targetFps, request.bestQuality,
                hdr = hdr, toneMap = info.isHdr && !hdr,
                isCancelled = { cancelled },
                onProgress = { p ->
                    val permille = (p * 1000).toInt()
                    if (permille != shown) {
                        shown = permille
                        report(request, Stage.CONVERTING, p, ExportMath.etaSeconds(p, SystemClock.elapsedRealtime() - startedAt))
                    }
                }
            ).export(out)
        }
        if (!info.isHdr) return attempt(false)
        return try {
            attempt(true)
        } catch (e: SmoothExporter.Cancelled) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "HDR cannot be kept, converting to SDR", e)
            check(Build.VERSION.SDK_INT >= 31) { "This phone can neither keep HDR nor convert it to SDR" }
            out.delete()
            attempt(false)
        }
    }

    /** Fetches a cloud video through the same data sources the player uses, resuming after a dropped connection. */
    @androidx.annotation.OptIn(UnstableApi::class)
    private fun download(context: Context, request: Request, into: File): File {
        if (request.sizeBytes > 0) checkSpace(request.sizeBytes * 2)
        val telegram = TelegramAwareDataSourceFactory(
            (context as BeatraxusApplication).tdLibManager,
            CloudVideoDataSource.wrap(context, AddonStreamHeaders.dataSourceFactory(context))
        )
        report(request, Stage.DOWNLOADING, 0f, -1)
        val startedAt = SystemClock.elapsedRealtime()
        val buffer = ByteArray(1 shl 16)
        var written = 0L
        var total = request.sizeBytes
        var failures = 0
        try {
            FileOutputStream(into).use { out ->
                while (true) {
                    val data = telegram.createDataSource()
                    try {
                        val length = data.open(DataSpec.Builder().setUri(request.uri).setPosition(written).build())
                        if (length != C.LENGTH_UNSET.toLong()) total = written + length
                        var shown = -1
                        while (true) {
                            if (cancelled) throw SmoothExporter.Cancelled()
                            val n = data.read(buffer, 0, buffer.size)
                            if (n == C.RESULT_END_OF_INPUT) break
                            out.write(buffer, 0, n)
                            written += n
                            failures = 0
                            if (total > 0) {
                                val p = (written.toFloat() / total).coerceIn(0f, 1f)
                                if ((p * 1000).toInt() != shown) {
                                    shown = (p * 1000).toInt()
                                    report(request, Stage.DOWNLOADING, p,
                                        ExportMath.etaSeconds(p, SystemClock.elapsedRealtime() - startedAt))
                                }
                            }
                        }
                        break
                    } catch (e: IOException) {
                        if (++failures > 4) throw e
                        Log.w(TAG, "download interrupted at $written, retrying", e)
                        Thread.sleep(2000L * failures)
                    } finally {
                        runCatching { data.close() }
                    }
                }
            }
        } finally {
            runCatching { runBlocking { telegram.purgeDownloads() } }
        }
        check(written > 0 && (total <= 0 || written >= total)) { "The download is incomplete" }
        return into
    }

    private fun report(request: Request, stage: Stage, progress: Float, eta: Long) {
        _state.value = State.Running(request.videoId, request.title, request.targetFps, progress, eta, stage)
    }

    private fun checkSpace(needed: Long) {
        check(StatFs(Environment.getExternalStorageDirectory().path).availableBytes > needed) {
            "Not enough free space (about ${needed / 1_000_000} MB needed)"
        }
    }

    private fun copy(input: InputStream, output: OutputStream) {
        val buffer = ByteArray(1 shl 20)
        while (true) {
            if (cancelled) throw SmoothExporter.Cancelled()
            val n = input.read(buffer)
            if (n < 0) return
            output.write(buffer, 0, n)
        }
    }

    /** The new file, hidden from the gallery until it is complete. */
    private class Output(val descriptor: ParcelFileDescriptor, val uri: Uri?, val file: File?) {
        fun publish(context: Context) {
            descriptor.close()
            if (uri != null && Build.VERSION.SDK_INT >= 29) {
                context.contentResolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
            } else if (file != null) {
                MediaScannerConnection.scanFile(context, arrayOf(file.path), arrayOf(mimeOf(file.name)), null)
            }
        }

        fun discard(context: Context) {
            runCatching { descriptor.close() }
            runCatching { if (uri != null) context.contentResolver.delete(uri, null, null) else file?.delete() }
        }
    }

    private fun mimeOf(name: String) = if (name.endsWith(".mkv")) "video/x-matroska" else "video/mp4"

    /** Movies/Beatraxus; the original is never touched. */
    private fun create(context: Context, name: String): Output {
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, name)
                put(MediaStore.Video.Media.MIME_TYPE, mimeOf(name))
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
        while (file.exists()) file = File(dir, "${name.substringBeforeLast('.')} ($n).${name.substringAfterLast('.')}").also { n++ }
        val mode = ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_CREATE
        return Output(ParcelFileDescriptor.open(file, mode), null, file)
    }
}

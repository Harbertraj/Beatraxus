package com.beatraxus.app.subtitles.generate

import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

object WhisperNative {
    init {
        System.loadLibrary("beatraxus_whisper")
    }

    external fun load(path: String): Long
    external fun progress(handle: Long): Int
    external fun resetAbort(handle: Long)
    external fun abort(handle: Long)
    external fun free(handle: Long)
    external fun transcribe(handle: Long, samples: FloatArray, language: String?, threads: Int, vadModel: String?): ByteArray?
}

/** Recognises speech on the phone. The model is loaded on the first chunk and freed by [close]. */
class LocalWhisperTranscriber(
    private val modelFile: File,
    /** Voice activity detection model: parts without speech are skipped. Null recognises everything. */
    private val vadModel: File? = null
) : SpeechTranscriber, Closeable {

    @Volatile
    private var handle = 0L

    /** How far the part being recognised is, 0..100. Only read while [transcribe] runs. */
    fun progress(): Int = handle.let { if (it == 0L) 0 else WhisperNative.progress(it) }

    /** The arm64 library is built with dot-product and FP16 instructions; loading it without them would crash the app. */
    private fun cpuSupported(): Boolean {
        if (Build.SUPPORTED_ABIS.firstOrNull() != "arm64-v8a") return true
        val info = runCatching { File("/proc/cpuinfo").readText() }.getOrNull() ?: return true
        return info.contains("asimddp") && info.contains("asimdhp")
    }

    override suspend fun transcribe(audio: File, languageCode: String?): WhisperTranscript = coroutineScope {
        if (!cpuSupported()) {
            throw GenerationException(GenerationException.Kind.SERVICE, "This phone's processor is too old for offline recognition. Use Online.")
        }
        if (handle == 0L) {
            handle = withContext(Dispatchers.Default) { WhisperNative.load(modelFile.absolutePath) }
            if (handle == 0L) {
                throw GenerationException(GenerationException.Kind.SERVICE, "The model could not be loaded. Delete it and download again, or use a smaller one.")
            }
        }
        val engine = handle
        WhisperNative.resetAbort(engine)
        // Stops the native loop when the viewer cancels; withContext still waits for it before the engine is freed.
        val watcher = launch {
            try {
                awaitCancellation()
            } finally {
                WhisperNative.abort(engine)
            }
        }
        val json = withContext(Dispatchers.Default) {
            val threads = (Runtime.getRuntime().availableProcessors() - 2).coerceIn(2, 4) // more threads land on the slow cores and hold the fast ones back
            WhisperNative.transcribe(engine, readWav(audio), WhisperLanguages.base(languageCode), threads, vadModel?.absolutePath)
        }
        ensureActive()
        watcher.cancel()
        if (json == null) throw GenerationException(GenerationException.Kind.SERVICE, "On-device recognition failed")
        WhisperResponseParser.parse(String(json, Charsets.UTF_8))
    }

    override fun close() {
        if (handle != 0L) WhisperNative.free(handle)
        handle = 0L
    }

    /** 16 kHz mono 16-bit WAV (as cut by [FfmpegChunkProvider]) to samples in -1..1. */
    private fun readWav(file: File): FloatArray {
        val bytes = ByteBuffer.wrap(file.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        // FFmpeg may write extra chunks before "data", so look for it instead of assuming a 44-byte header.
        var offset = 12
        while (offset + 8 <= bytes.limit()) {
            val size = bytes.getInt(offset + 4)
            if (bytes.getInt(offset) == 0x61746164) { // "data"
                val start = offset + 8
                val length = if (size <= 0) bytes.limit() - start else minOf(size, bytes.limit() - start)
                return FloatArray(length / 2) { bytes.getShort(start + it * 2) / 32768f }
            }
            offset += 8 + size + (size and 1)
        }
        throw GenerationException(GenerationException.Kind.UNSUPPORTED_SOURCE, "Could not read the audio track")
    }
}

package com.beatraxus.app.depth3d.ai

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

/**
 * Writes a download to its own temporary `.part` file and moves it to [target][write] only when its length and SHA-256 are right.
 * The part file never survives a failure or a cancel. Plain JVM code so it can be unit tested.
 */
object VerifiedFileWriter {

    /**
     * @param contentLength length announced by the server, or -1 when unknown.
     * @param checkCancelled throws to abort the download.
     * @throws IOException when the file is incomplete or does not match [sha256].
     */
    fun write(
        input: InputStream,
        contentLength: Long,
        target: File,
        sha256: String,
        minBytes: Long,
        onProgress: (Float) -> Unit = {},
        checkCancelled: () -> Unit = {}
    ) {
        // A name of its own, so a download that was just cancelled cannot delete the file of the one that replaced it.
        val part = File(target.parentFile, "${target.name}.${System.nanoTime()}.part")
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var total = 0L
            var lastPercent = -1
            part.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    checkCancelled()
                    val read = input.read(buffer)
                    if (read == -1) break
                    output.write(buffer, 0, read)
                    digest.update(buffer, 0, read)
                    total += read
                    if (contentLength > 0) {
                        val percent = (total * 100 / contentLength).toInt().coerceIn(0, 100)
                        if (percent != lastPercent) {
                            lastPercent = percent
                            onProgress(percent / 100f)
                        }
                    }
                }
            }
            if (total < minBytes || (contentLength > 0 && total != contentLength)) {
                throw IOException("Incomplete download ($total bytes)")
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actual.equals(sha256, ignoreCase = true)) throw IOException("SHA-256 checksum mismatch")
            if (target.exists() && !target.delete()) throw IOException("Could not replace the old model file")
            if (!part.renameTo(target)) throw IOException("Could not save the model file")
        } finally {
            if (part.exists()) part.delete()
        }
    }
}

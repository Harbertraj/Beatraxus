package com.beatraxus.app.utils

import android.content.Context
import java.io.File

/** Where the sharpened "HD cover" files live, and when they stop being valid. */
object HdCoverCache {
    fun file(context: Context, songId: String): File {
        val dir = File(context.cacheDir, "hd_cover").apply { mkdirs() }
        // ".v2": file already contains the HD enhancement (older files had none and are ignored).
        return File(dir, songId.replace(Regex("[^A-Za-z0-9_.-]"), "_") + ".v2.jpg")
    }

    /** The library art of [songId] as it is now, read only when there is an HD cover that could go stale. */
    fun artBefore(context: Context, songId: String, art: File): ByteArray? =
        runCatching { if (file(context, songId).exists() && art.exists()) art.readBytes() else null }.getOrNull()

    /** Call after rewriting [art]: a changed picture drops the HD cover so it is built again from the new one. */
    fun dropIfChanged(context: Context, songId: String, before: ByteArray?, art: File) {
        if (before == null) return
        runCatching { if (!before.contentEquals(art.readBytes())) file(context, songId).delete() }
    }
}

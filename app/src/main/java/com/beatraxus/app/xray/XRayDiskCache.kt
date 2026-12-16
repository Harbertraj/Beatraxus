package com.beatraxus.app.xray

import java.io.File
import java.security.MessageDigest

/**
 * Durable key/value text cache stored as one file per key under [dir] (the app's filesDir, so previously
 * downloaded scene data survives for offline use). The first line of each file is the write timestamp.
 * All methods are blocking and must be called off the main thread.
 */
class XRayDiskCache(private val dir: File, private val nowMs: () -> Long = { System.currentTimeMillis() }) : TextCache {
    init { dir.mkdirs() }

    private fun fileFor(key: String): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }.take(40)
        return File(dir, hash)
    }

    override fun get(key: String, maxAgeMs: Long, allowStale: Boolean): String? {
        val f = fileFor(key)
        if (!f.isFile) return null
        return try {
            val text = f.readText(Charsets.UTF_8)
            val nl = text.indexOf('\n')
            if (nl <= 0) return null
            val written = text.substring(0, nl).toLongOrNull() ?: return null
            if (!allowStale && nowMs() - written > maxAgeMs) return null
            text.substring(nl + 1)
        } catch (e: Exception) { null }
    }

    override fun put(key: String, value: String) {
        try {
            val f = fileFor(key)
            val tmp = File(dir, f.name + ".tmp")
            tmp.writeText(nowMs().toString() + "\n" + value, Charsets.UTF_8)
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) } // atomic enough: a crash never leaves a half-written entry
        } catch (e: Exception) { /* caching is best-effort */ }
    }

    override fun remove(key: String) { fileFor(key).delete() }

    /** Removes everything; used when the cache format version changes. */
    fun clear() { dir.listFiles()?.forEach { it.delete() } }
}

/** In-memory [TextCache] for tests and as a fallback. */
class MemoryTextCache(private val nowMs: () -> Long = { System.currentTimeMillis() }) : TextCache {
    private val map = HashMap<String, Pair<Long, String>>()
    override fun get(key: String, maxAgeMs: Long, allowStale: Boolean): String? {
        val (t, v) = map[key] ?: return null
        return if (allowStale || nowMs() - t <= maxAgeMs) v else null
    }
    override fun put(key: String, value: String) { map[key] = nowMs() to value }
    override fun remove(key: String) { map.remove(key) }
    val size: Int get() = map.size
}

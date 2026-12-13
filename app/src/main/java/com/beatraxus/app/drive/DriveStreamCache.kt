package com.beatraxus.app.drive

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.thread
import kotlin.concurrent.withLock

/**
 * On-disk cache of the Google Drive songs being played, so that seeking does not go to the network.
 *
 * The file is split into [BLOCK] sized blocks that are downloaded in the background over a few reused
 * connections; a reader that asks for a block that is not there yet (a seek) gets it fetched first.
 * [MediaCodecAudioDecoder] reads it through [Entry.read]; FFmpeg reads the finished file directly, or a
 * loopback HTTP address ([inputFor]) while the download is still running.
 */
internal class DriveStreamCache(
    private val dir: File,
    private val client: OkHttpClient,
    private val log: (String) -> Unit = {}
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Access ordered, so the eldest entry is the least recently used one. */
    private val entries = LinkedHashMap<String, Entry>(8, 0.75f, true)

    private var server: ServerSocket? = null
    private val secret = UUID.randomUUID().toString().replace("-", "")

    init {
        // Leftovers of a previous run: the block map only lives in memory, so they are unusable.
        dir.deleteRecursively()
        dir.mkdirs()
    }

    /**
     * Returns the cache entry of a song, creating it when needed. Null when the file cannot be cached
     * (too large, no free space): the caller then streams it directly, as before.
     */
    fun entry(
        key: String,
        songId: String,
        url: String,
        expectedSize: Long,
        headers: suspend () -> Map<String, String>
    ): Entry? = synchronized(entries) {
        entries[key]?.let { existing ->
            if (!existing.isBroken) return existing
            entries.remove(key)
            existing.close()
        }
        if (expectedSize > MAX_FILE_BYTES) return null
        dir.mkdirs()
        if (dir.usableSpace < expectedSize.coerceAtLeast(0L) + FREE_SPACE_MARGIN) return null
        while (entries.size >= MAX_ENTRIES) {
            val eldest = entries.entries.first()
            eldest.value.close()
            entries.remove(eldest.key)
        }
        val created = try {
            Entry(key, songId, url, headers, File(dir, "${UUID.randomUUID()}.part"))
        } catch (e: IOException) {
            log("Drive cache unavailable: ${e.message}")
            return null
        }
        entries[key] = created
        created
    }

    /** Deletes the cache of every song for which [keep] is false. */
    fun retain(keep: (songId: String) -> Boolean) {
        synchronized(entries) {
            val iterator = entries.values.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                if (!keep(entry.songId)) {
                    entry.close()
                    iterator.remove()
                }
            }
        }
    }

    fun close() {
        retain { false }
        synchronized(entries) {
            runCatching { server?.close() }
            server = null
        }
        scope.cancel()
    }

    /** What FFmpeg should open for [entry]: the file itself once complete, else the loopback address. */
    fun inputFor(entry: Entry): String? {
        entry.startFill()
        if (entry.isComplete) return entry.file.absolutePath
        val port = serverPort() ?: return null
        return "http://127.0.0.1:$port/$secret/${entry.key}"
    }

    inner class Entry internal constructor(
        val key: String,
        val songId: String,
        private val url: String,
        private val headers: suspend () -> Map<String, String>,
        val file: File
    ) {
        private val raf = RandomAccessFile(file, "rw")
        private val lock = ReentrantLock()
        private val changed = lock.newCondition()
        private val job = SupervisorJob(scope.coroutineContext[Job])
        private val entryScope = CoroutineScope(job + Dispatchers.IO)
        private val calls = ConcurrentHashMap.newKeySet<Call>()

        private var size = -1L
        private var filled = IntArray(0)          // bytes present at the start of each block
        private var claimed = BooleanArray(0)     // block belongs to a running background fetch
        private val demanded = HashSet<Int>()     // blocks a reader is waiting for right now
        private var fullBlocks = 0
        private var headStarted = false
        private var fillWanted = false
        private var workersStarted = false
        private var failingSince = 0L             // nanoTime of the first failure since data last arrived
        private var tooLarge = false
        private var closed = false
        @Volatile private var lastReadPosition = 0L

        val isBroken: Boolean get() = lock.withLock { closed || hasFailedLocked() }
        val isComplete: Boolean get() = lock.withLock { !closed && size > 0 && fullBlocks == filled.size }

        /** Downloads the first couple of MB only (preload of upcoming songs). */
        fun prime() = lock.withLock { startHeadLocked() }

        /** Downloads the whole file in the background (the song is being played). */
        fun startFill() = lock.withLock {
            fillWanted = true
            startHeadLocked()
            startWorkersLocked()
        }

        /** File size, waiting for the first response if it is not known yet. -1 if it cannot be had. */
        fun awaitSize(cancelled: () -> Boolean = { false }): Long = lock.withLock {
            startFill()
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(READ_TIMEOUT_MS)
            while (size < 0 && !closed && !hasFailedLocked() && !cancelled() && System.nanoTime() < deadline) {
                startHeadLocked()
                changed.await(POLL_MS, TimeUnit.MILLISECONDS)
            }
            size
        }

        /**
         * Reads up to [length] bytes at [position], waiting until at least one is there.
         * Returns -1 at the end of the file, when [cancelled] or when the data cannot be downloaded.
         */
        fun read(
            position: Long,
            target: ByteArray,
            offset: Int,
            length: Int,
            cancelled: () -> Boolean = { false }
        ): Int = lock.withLock {
            if (length <= 0) return 0
            startFill()
            lastReadPosition = position
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(READ_TIMEOUT_MS)
            while (!closed && !cancelled()) {
                if (size >= 0) {
                    if (position >= size) return -1
                    val available = contiguousEndLocked(position, position + length) - position
                    if (available > 0) {
                        val count = minOf(available, length.toLong()).toInt()
                        val view = ByteBuffer.wrap(target, offset, count)
                        var at = position
                        while (view.hasRemaining()) {
                            val n = raf.channel.read(view, at)
                            if (n < 0) return -1
                            at += n
                        }
                        return count
                    }
                    demandLocked((position / BLOCK).toInt())
                } else {
                    startHeadLocked()
                }
                if (hasFailedLocked() || System.nanoTime() >= deadline) return -1
                changed.await(POLL_MS, TimeUnit.MILLISECONDS)
            }
            -1
        }

        fun close() {
            lock.withLock {
                if (closed) return
                closed = true
                changed.signalAll()
            }
            job.cancel()
            calls.forEach { it.cancel() }
            lock.withLock { runCatching { raf.close() } }
            file.delete()
        }

        private fun blockLength(block: Int): Int = minOf(BLOCK.toLong(), size - block.toLong() * BLOCK).toInt()

        private fun isFullLocked(block: Int): Boolean = filled[block] >= blockLength(block)

        /** First missing byte at or after [position], not looking further than [limit]. */
        private fun contiguousEndLocked(position: Long, limit: Long): Long {
            var block = (position / BLOCK).toInt()
            var end = block.toLong() * BLOCK + filled[block]
            while (end < limit && isFullLocked(block) && block + 1 < filled.size) {
                block++
                end = block.toLong() * BLOCK + filled[block]
            }
            return end
        }

        private fun hasFailedLocked(): Boolean =
            tooLarge || (failingSince != 0L && System.nanoTime() - failingSince > TimeUnit.MILLISECONDS.toNanos(GIVE_UP_MS))

        private fun startHeadLocked() {
            if (headStarted || closed || size >= 0 || hasFailedLocked()) return
            headStarted = true
            entryScope.launch {
                val ok = fetch(0, HEAD_BLOCKS)
                if (!ok) delay(RETRY_DELAY_MS)
                lock.withLock {
                    headStarted = false
                    if (size >= 0 && fillWanted) startWorkersLocked()
                    changed.signalAll()
                }
            }
        }

        private fun startWorkersLocked() {
            if (workersStarted || closed || size < 0) return
            workersStarted = true
            repeat(WORKERS) { entryScope.launch { fillLoop() } }
        }

        /** A reader is stuck on [block]: fetch it now, without waiting for the background order. */
        private fun demandLocked(block: Int) {
            // Already on its way (being written by a background fetch or by an earlier demand).
            if (block in demanded || (claimed[block] && filled[block] > 0) || isFullLocked(block)) return
            demanded.add(block)
            entryScope.launch {
                val ok = fetch(block, minOf(block + DEMAND_BLOCKS, lock.withLock { filled.size }))
                if (!ok) delay(RETRY_DELAY_MS)
                lock.withLock {
                    demanded.remove(block)
                    changed.signalAll()
                }
            }
        }

        private suspend fun fillLoop() {
            while (entryScope.isActive) {
                var from = -1
                var to = -1
                lock.withLock {
                    if (closed || hasFailedLocked()) return
                    if (fullBlocks == filled.size) return
                    if (demanded.isEmpty()) {
                        // Continue from where the reader is, then go back and fill what was skipped.
                        val start = (lastReadPosition / BLOCK).toInt().coerceIn(0, filled.size - 1)
                        from = (start until filled.size).firstOrNull { !claimed[it] && !isFullLocked(it) }
                            ?: (0 until start).firstOrNull { !claimed[it] && !isFullLocked(it) }
                            ?: -1
                        if (from >= 0) {
                            to = from
                            while (to < filled.size && to - from < RUN_BLOCKS && !claimed[to] && !isFullLocked(to)) {
                                claimed[to] = true
                                to++
                            }
                        }
                    }
                }
                if (from < 0) {
                    delay(IDLE_DELAY_MS)
                    continue
                }
                val ok = fetch(from, to)
                lock.withLock { for (block in from until to) claimed[block] = false }
                if (!ok) delay(RETRY_DELAY_MS)
            }
        }

        /** Downloads blocks [fromBlock, toBlock). False when the request failed and is worth repeating. */
        private suspend fun fetch(fromBlock: Int, toBlock: Int): Boolean {
            val start = fromBlock.toLong() * BLOCK
            var call: Call? = null
            try {
                val end = lock.withLock {
                    val requested = toBlock.toLong() * BLOCK
                    if (size >= 0) minOf(requested, size) else requested
                } - 1
                val builder = Request.Builder().url(url).header("Range", "bytes=$start-$end")
                headers().forEach { (name, value) -> builder.header(name, value) }
                val request = client.newCall(builder.build())
                call = request
                calls.add(request)
                if (lock.withLock { closed }) return true

                request.execute().use { response ->
                    val partial = response.code == 206
                    if (!(partial || (response.code == 200 && start == 0L))) {
                        throw IOException("HTTP ${response.code}")
                    }
                    val body = response.body ?: throw IOException("empty body")
                    val total = if (partial) {
                        response.header("Content-Range")?.substringAfterLast('/')?.toLongOrNull()
                    } else {
                        body.contentLength().takeIf { it > 0 }
                    } ?: throw IOException("unknown file size")

                    lock.withLock {
                        if (closed) return true
                        if (size < 0) {
                            if (total > MAX_FILE_BYTES) {
                                tooLarge = true
                                return false
                            }
                            size = total
                            val blocks = ((total + BLOCK - 1) / BLOCK).toInt()
                            filled = IntArray(blocks)
                            claimed = BooleanArray(blocks)
                            changed.signalAll()
                        }
                    }

                    val input = body.byteStream()
                    val buffer = ByteArray(64 * 1024)
                    var position = start
                    val stopAt = minOf(end + 1, total)
                    while (position < stopAt) {
                        val count = input.read(buffer, 0, minOf(buffer.size.toLong(), stopAt - position).toInt())
                        if (count < 0) throw IOException("connection closed early")
                        lock.withLock {
                            if (closed) return true
                            store(position, buffer, count)
                            position += count
                            failingSince = 0L
                            changed.signalAll()
                        }
                        // The rest of this range was already downloaded by someone else.
                        if (position % BLOCK == 0L && position < stopAt &&
                            lock.withLock { !closed && isFullLocked((position / BLOCK).toInt()) }
                        ) {
                            request.cancel()
                            break
                        }
                    }
                }
                return true
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                lock.withLock {
                    if (closed) return true
                    if (failingSince == 0L) failingSince = System.nanoTime()
                    changed.signalAll()
                }
                log("Drive cache fetch failed at $start: ${e.message}")
                return false
            } finally {
                call?.let { calls.remove(it) }
            }
        }

        /** Writes a chunk and advances the block fill marks. Call with [lock] held. */
        private fun store(position: Long, data: ByteArray, count: Int) {
            val view = ByteBuffer.wrap(data, 0, count)
            var at = position
            while (view.hasRemaining()) at += raf.channel.write(view, at)

            var block = (position / BLOCK).toInt()
            while (block < filled.size && block.toLong() * BLOCK < position + count) {
                val blockStart = block.toLong() * BLOCK
                // Only extend the mark when the chunk continues it, never across a hole.
                if (position <= blockStart + filled[block]) {
                    val newFill = minOf(position + count - blockStart, blockLength(block).toLong()).toInt()
                    if (newFill > filled[block]) {
                        filled[block] = newFill
                        if (newFill == blockLength(block)) fullBlocks++
                    }
                }
                block++
            }
        }
    }

    // --- Loopback server for FFmpeg ----------------------------------------------------------------

    private fun serverPort(): Int? = synchronized(entries) {
        server?.takeIf { !it.isClosed }?.let { return it.localPort }
        val socket = try {
            ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        } catch (e: IOException) {
            log("Drive cache server failed: ${e.message}")
            return null
        }
        server = socket
        thread(name = "drive-cache-server", isDaemon = true) {
            while (!socket.isClosed) {
                val connection = try {
                    socket.accept()
                } catch (e: IOException) {
                    break
                }
                thread(name = "drive-cache-client", isDaemon = true) { serve(connection) }
            }
        }
        socket.localPort
    }

    private fun serve(connection: Socket) {
        try {
            connection.use { socket ->
                socket.soTimeout = 15_000
                val input = BufferedInputStream(socket.getInputStream())
                val requestLine = readLine(input)?.split(' ') ?: return
                var range: String? = null
                while (true) {
                    val line = readLine(input)
                    if (line.isNullOrEmpty()) break
                    if (line.startsWith("Range:", ignoreCase = true)) range = line.substring(6).trim()
                }
                val output = socket.getOutputStream()
                fun reply(status: String, vararg extra: String) {
                    val head = buildString {
                        append("HTTP/1.1 ").append(status).append("\r\n")
                        extra.forEach { append(it).append("\r\n") }
                        append("Connection: close\r\n\r\n")
                    }
                    output.write(head.toByteArray(Charsets.US_ASCII))
                }

                val path = requestLine.getOrNull(1).orEmpty()
                val entry = if (path.startsWith("/$secret/")) {
                    synchronized(entries) { entries[path.substring(secret.length + 2)] }
                } else null
                if (entry == null) {
                    reply("404 Not Found", "Content-Length: 0")
                    return
                }
                val total = entry.awaitSize()
                if (total <= 0) {
                    reply("502 Bad Gateway", "Content-Length: 0")
                    return
                }

                val spec = range?.removePrefix("bytes=")?.split('-')
                var start = spec?.getOrNull(0)?.toLongOrNull() ?: 0L
                var last = spec?.getOrNull(1)?.toLongOrNull() ?: (total - 1)
                if (spec != null && spec.getOrNull(0).isNullOrEmpty()) {
                    start = (total - last).coerceAtLeast(0L)
                    last = total - 1
                }
                last = minOf(last, total - 1)
                if (start > last) {
                    reply("416 Range Not Satisfiable", "Content-Range: bytes */$total", "Content-Length: 0")
                    return
                }
                val common = arrayOf(
                    "Content-Type: application/octet-stream",
                    "Accept-Ranges: bytes",
                    "Content-Length: ${last - start + 1}"
                )
                if (range != null) {
                    reply("206 Partial Content", *common, "Content-Range: bytes $start-$last/$total")
                } else {
                    reply("200 OK", *common)
                }
                if (requestLine[0] == "HEAD") return

                val buffer = ByteArray(64 * 1024)
                var position = start
                while (position <= last) {
                    val count = entry.read(position, buffer, 0, minOf(buffer.size.toLong(), last - position + 1).toInt())
                    if (count <= 0) break
                    output.write(buffer, 0, count)
                    position += count
                }
                output.flush()
            }
        } catch (e: IOException) {
            // FFmpeg drops the connection when it seeks or is cancelled.
        }
    }

    private fun readLine(input: InputStream): String? {
        val line = StringBuilder()
        while (line.length < 8192) {
            val next = input.read()
            if (next < 0) return if (line.isEmpty()) null else line.toString()
            if (next == '\n'.code) break
            if (next != '\r'.code) line.append(next.toChar())
        }
        return line.toString()
    }

    companion object {
        const val BLOCK = 256 * 1024
        private const val HEAD_BLOCKS = 8          // 2 MB preload
        private const val RUN_BLOCKS = 8           // background request size: 2 MB
        private const val DEMAND_BLOCKS = 4        // seek request size: 1 MB
        private const val WORKERS = 3
        private const val MAX_ENTRIES = 8
        private const val MAX_FILE_BYTES = 800L * 1024 * 1024
        private const val FREE_SPACE_MARGIN = 200L * 1024 * 1024
        private const val GIVE_UP_MS = 30_000L
        private const val READ_TIMEOUT_MS = 20_000L
        private const val POLL_MS = 20L
        private const val IDLE_DELAY_MS = 50L
        private const val RETRY_DELAY_MS = 700L
    }
}

package com.beatraxus.app.repository

import android.content.Context
import android.net.Uri
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

object WavArtHelper {

    interface WavSource : AutoCloseable {
        fun length(): Long
        fun position(): Long
        fun seek(pos: Long)
        fun skip(n: Long)
        fun readFully(bytes: ByteArray)
        fun read(): Int
    }

    private class RafSource(private val raf: RandomAccessFile) : WavSource {
        override fun length() = raf.length()
        override fun position() = raf.filePointer
        override fun seek(pos: Long) = raf.seek(pos)
        override fun skip(n: Long) { raf.skipBytes(n.toInt()) }
        override fun readFully(bytes: ByteArray) = raf.readFully(bytes)
        override fun read() = raf.read()
        override fun close() { /* handled by caller */ }
    }

    private class ChannelSource(private val channel: FileChannel) : WavSource {
        override fun length() = channel.size()
        override fun position() = channel.position()
        override fun seek(pos: Long) { channel.position(pos) }
        override fun skip(n: Long) { channel.position(channel.position() + n) }
        override fun readFully(bytes: ByteArray) {
            val buf = ByteBuffer.wrap(bytes)
            while (buf.hasRemaining()) {
                if (channel.read(buf) == -1) throw java.io.EOFException()
            }
        }
        override fun read(): Int {
            val buf = ByteBuffer.allocate(1)
            return if (channel.read(buf) == -1) -1 else buf.get(0).toInt() and 0xFF
        }
        override fun close() { /* handled by caller */ }
    }

    /**
     * Extracts embedded album art (APIC from ID3 or DISP chunk) from a WAV file.
     * Works with partial/sparse files if the relevant chunks are downloaded.
     */
    fun extractArt(path: String): ByteArray? {
        return try {
            RandomAccessFile(path, "r").use { raf ->
                extractArtFromSource(RafSource(raf))
            }
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Extracts album art using ContentResolver and Uri, allowing access to cloud files.
     */
    fun extractArt(context: Context, uri: Uri): ByteArray? {
        return try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                FileInputStream(pfd.fileDescriptor).use { fis ->
                    extractArtFromSource(ChannelSource(fis.channel))
                }
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun extractArtFromSource(source: WavSource): ByteArray? {
        // brokeEarly: the chunk walk could not reach the end of the file (holes in a partly downloaded
        // cloud file, a wrong chunk size, a read error). Only then is the slower signature scan used.
        val brokeEarly = BooleanArray(1)
        val walked = try {
            walkChunks(source, brokeEarly)
        } catch (e: Exception) {
            brokeEarly[0] = true
            null
        }
        if (walked != null) return walked
        if (!brokeEarly[0]) return null
        return try { scanForId3Chunk(source) } catch (e: Exception) { null }
    }

    private fun walkChunks(source: WavSource, brokeEarly: BooleanArray): ByteArray? {
        val len = source.length()
        if (len < 12) return null

        // WAV files are RIFF containers
        if (readFourCc(source) != "RIFF") return null
        source.skip(4) // skip RIFF size
        if (readFourCc(source) != "WAVE") return null

        while (source.position() + 8 <= len) {
            val chunkIdRaw = readFourCc(source)
            val chunkSize = readLittleEndianInt(source).toLong().and(0xFFFFFFFFL)
            val chunkStart = source.position()

            val chunkId = chunkIdRaw.trim().uppercase()

            // Safety break for holes in sparse cloud files
            if (chunkIdRaw.all { it == '\u0000' } && chunkSize == 0L) {
                // If we hit a hole, jump to the footer area (last 8MB) where tags usually live in WAV
                if (source.position() < len - 8_388_608L) {
                    source.seek(len - 8_388_608L)
                    continue
                }
                brokeEarly[0] = true
                break
            }

            if (chunkSize > len - chunkStart) {
                brokeEarly[0] = true
                break
            }

            when (chunkId) {
                "ID3" -> {
                    val bytes = ByteArray(chunkSize.toInt())
                    source.readFully(bytes)
                    extractApicFromId3(bytes)?.let { return it }
                }
                "DISP" -> {
                    if (chunkSize > 4) {
                        source.skip(4)
                        val artSize = (chunkSize - 4).toInt()
                        val bytes = ByteArray(artSize)
                        source.readFully(bytes)
                        if (bytes.isNotEmpty()) return bytes
                    }
                }
            }

            source.seek(chunkStart + chunkSize)
            // WAV chunks are word-aligned
            if ((chunkSize % 2) != 0L && source.position() < len) {
                source.skip(1)
            }
        }
        return null
    }

    /**
     * Fallback for files whose chunk list cannot be walked (partly downloaded cloud files, wrong sizes):
     * look for an "id3 " chunk (size + "ID3" header) in the first 8 MB and the last 12 MB of the file.
     */
    private fun scanForId3Chunk(source: WavSource): ByteArray? {
        val len = source.length()
        val windows = listOf(
            0L to minOf(len, 8_388_608L),
            maxOf(0L, len - 12_582_912L) to len
        )
        for ((from, to) in windows) {
            val size = (to - from).toInt()
            if (size < 16) continue
            val buf = ByteArray(size)
            source.seek(from)
            source.readFully(buf)
            var i = 0
            while (i + 12 <= buf.size) {
                if ((buf[i].toInt() or 0x20) == 'i'.code && buf[i + 1] == 'd'.code.toByte() &&
                    buf[i + 2] == '3'.code.toByte() && buf[i + 3] == ' '.code.toByte() &&
                    buf[i + 8] == 'I'.code.toByte() && buf[i + 9] == 'D'.code.toByte() && buf[i + 10] == '3'.code.toByte()
                ) {
                    val sz = ((buf[i + 4].toInt() and 0xFF) or ((buf[i + 5].toInt() and 0xFF) shl 8) or
                        ((buf[i + 6].toInt() and 0xFF) shl 16) or ((buf[i + 7].toInt() and 0xFF) shl 24)).toLong() and 0xFFFFFFFFL
                    val end = minOf(buf.size.toLong(), i + 8 + sz).toInt()
                    if (end > i + 8) extractApicFromId3(buf.copyOfRange(i + 8, end))?.let { return it }
                }
                i++
            }
        }
        return null
    }

    fun readFourCc(raf: RandomAccessFile): String = readFourCc(RafSource(raf))

    fun readFourCc(source: WavSource): String {
        val bytes = ByteArray(4)
        source.readFully(bytes)
        return String(bytes, Charsets.US_ASCII)
    }

    fun readLittleEndianInt(raf: RandomAccessFile): Int = readLittleEndianInt(RafSource(raf))

    fun readLittleEndianInt(source: WavSource): Int {
        val b0 = source.read()
        val b1 = source.read()
        val b2 = source.read()
        val b3 = source.read()
        return (b0 and 0xFF) or ((b1 and 0xFF) shl 8) or ((b2 and 0xFF) shl 16) or ((b3 and 0xFF) shl 24)
    }

    /**
     * Reads the cover from an ID3v2.2 / 2.3 / 2.4 tag. Frame sizes are synchsafe in v2.4 (plain in v2.3, 3 bytes
     * in v2.2), the extended header, unsynchronisation and v2.4 frame flags are honoured, and the front cover
     * is preferred when a tag holds more than one picture.
     */
    private fun extractApicFromId3(raw: ByteArray): ByteArray? {
        if (raw.size < 10 || raw[0] != 'I'.code.toByte() || raw[1] != 'D'.code.toByte() || raw[2] != '3'.code.toByte()) return null
        val version = raw[3].toInt() and 0xFF
        if (version !in 2..4) return null
        val flags = raw[5].toInt() and 0xFF
        val declared = synchsafeToInt(raw.copyOfRange(6, 10))
        val end = (10L + declared).coerceAtMost(raw.size.toLong()).toInt()
        val data = if (flags and 0x80 != 0) deunsync(raw, 10, end) else raw.copyOfRange(10, end)

        var offset = 0
        if (flags and 0x40 != 0 && version >= 3 && data.size >= 4) {
            val ext = if (version == 4) synchsafeToInt(data.copyOfRange(0, 4)) else bytesToInt(data, 0) + 4
            offset = ext.coerceIn(0, data.size)
        }
        val idLen = if (version == 2) 3 else 4
        val headerLen = if (version == 2) 6 else 10

        var best: ByteArray? = null
        var bestType = -1
        while (offset + headerLen <= data.size) {
            if (data[offset].toInt() == 0) break // padding
            val id = String(data, offset, idLen, Charsets.ISO_8859_1)
            var size = when (version) {
                2 -> ((data[offset + 3].toInt() and 0xFF) shl 16) or ((data[offset + 4].toInt() and 0xFF) shl 8) or (data[offset + 5].toInt() and 0xFF)
                3 -> bytesToInt(data, offset + 4)
                else -> synchsafeToInt(data.copyOfRange(offset + 4, offset + 8))
            }
            if (version == 4 && offset + headerLen + size > data.size) {
                // Some writers store plain (not synchsafe) sizes in v2.4.
                val plain = bytesToInt(data, offset + 4)
                if (plain in 1..(data.size - offset - headerLen)) size = plain
            }
            if (size <= 0 || offset + headerLen + size > data.size) break

            if (id == "APIC" || id == "PIC") {
                var frame = data.copyOfRange(offset + headerLen, offset + headerLen + size)
                if (version == 4) {
                    val formatFlags = data[offset + 9].toInt() and 0xFF
                    if (formatFlags and 0x01 != 0 && frame.size > 4) frame = frame.copyOfRange(4, frame.size)
                    if (formatFlags and 0x02 != 0) frame = deunsync(frame, 0, frame.size)
                }
                parseApicFrame(frame, version == 2)?.let { (type, image) ->
                    if (image.isNotEmpty() && (best == null || (type == 3 && bestType != 3))) {
                        best = image
                        bestType = type
                    }
                }
                if (bestType == 3) return best
            }
            offset += headerLen + size
        }
        return best
    }

    private fun parseApicFrame(frame: ByteArray, v22: Boolean): Pair<Int, ByteArray>? {
        if (frame.size < 5) return null
        val encoding = frame[0].toInt() and 0xFF
        var index = 1

        if (v22) {
            index += 3 // image format ("JPG" / "PNG")
        } else {
            // MIME type, ISO-8859-1, null terminated
            while (index < frame.size && frame[index].toInt() != 0) index++
            index++
        }
        if (index >= frame.size) return null
        val type = frame[index].toInt() and 0xFF
        index++

        // Description, in the frame's text encoding
        if (encoding == 0 || encoding == 3) {
            while (index < frame.size && frame[index].toInt() != 0) index++
            index++
        } else {
            while (index + 1 < frame.size && !(frame[index].toInt() == 0 && frame[index + 1].toInt() == 0)) index += 2
            index += 2
        }
        if (index !in 0 until frame.size) return null
        return type to trimToImage(frame.copyOfRange(index, frame.size))
    }

    /** Starts the bytes at the real image header (JPEG / PNG / GIF / WebP / BMP) if the description skip landed a little early. */
    private fun trimToImage(data: ByteArray): ByteArray {
        fun isImageAt(i: Int): Boolean {
            if (i + 4 > data.size) return false
            val b0 = data[i].toInt() and 0xFF
            val b1 = data[i + 1].toInt() and 0xFF
            val b2 = data[i + 2].toInt() and 0xFF
            val b3 = data[i + 3].toInt() and 0xFF
            return (b0 == 0xFF && b1 == 0xD8 && b2 == 0xFF) ||
                (b0 == 0x89 && b1 == 0x50 && b2 == 0x4E && b3 == 0x47) ||
                (b0 == 0x47 && b1 == 0x49 && b2 == 0x46 && b3 == 0x38) ||
                (b0 == 0x52 && b1 == 0x49 && b2 == 0x46 && b3 == 0x46) ||
                (b0 == 0x42 && b1 == 0x4D)
        }
        if (isImageAt(0)) return data
        for (i in 1 until minOf(data.size - 4, 512)) {
            if (isImageAt(i)) return data.copyOfRange(i, data.size)
        }
        return data
    }

    private fun deunsync(src: ByteArray, from: Int, to: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream(to - from)
        var i = from
        while (i < to) {
            val b = src[i]
            out.write(b.toInt())
            if (b.toInt() and 0xFF == 0xFF && i + 1 < to && src[i + 1].toInt() == 0) i++
            i++
        }
        return out.toByteArray()
    }

    private fun synchsafeToInt(bytes: ByteArray): Int {
        if (bytes.size < 4) return 0
        return (bytes[0].toInt() and 0x7F shl 21) or
                (bytes[1].toInt() and 0x7F shl 14) or
                (bytes[2].toInt() and 0x7F shl 7) or
                (bytes[3].toInt() and 0x7F)
    }

    private fun bytesToInt(bytes: ByteArray, offset: Int): Int {
        if (offset + 4 > bytes.size) return 0
        return ((bytes[offset].toInt() and 0xFF) shl 24) or
                ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
                ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
                (bytes[offset + 3].toInt() and 0xFF)
    }
}

package com.beatraxus.app.repository

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

/**
 * The exact stream facts of an audio file, read straight from its headers: no decoder, no guessing from the file
 * size, and only a few small reads per file. [read] returns null for anything it does not fully understand, so
 * the caller can fall back to the system readers.
 */
class AudioHeader(
    val format: String,
    val sampleRate: Int,
    /** 0 for lossy formats. */
    val bitDepth: Int,
    /** Bits per second of the audio itself (cover art and tags not counted); 0 when unknown. */
    val bitrate: Int,
    /** Text tags with upper case keys (ReplayGain, and for MP4 the usual song tags). */
    val tags: Map<String, String> = emptyMap(),
    val picture: ByteArray? = null,
    /** False when the file may hold tags or a cover that were not read here. */
    val tagsComplete: Boolean = true
) {
    companion object {
        private const val MAX_BLOCK = 32 * 1024 * 1024

        /** [extension] is lower case. */
        fun read(channel: FileChannel, extension: String): AudioHeader? = try {
            val source = Source(channel)
            val head = source.read(0, 12)
            when {
                ascii(head, 4, 4) == "ftyp" -> mp4(source)
                ascii(head, 0, 4) == "RIFF" && ascii(head, 8, 4) == "WAVE" -> wav(source)
                ascii(head, 0, 4) == "FORM" && ascii(head, 8, 3) == "AIF" -> aiff(source)
                else -> {
                    val id3 = if (ascii(head, 0, 3) == "ID3") id3(source) else null
                    val start = id3?.end ?: 0L
                    when {
                        ascii(source.read(start, 4), 0, 4) == "fLaC" -> flac(source, start)
                        extension == "mp3" -> mp3(source, start, id3)
                        else -> null
                    }
                }
            }
        } catch (e: Exception) {
            null
        }

        private class Source(private val channel: FileChannel) {
            val size = channel.size()

            /** Exactly [length] bytes, fewer only at the end of the file. */
            fun read(position: Long, length: Int): ByteArray {
                val wanted = minOf(length.toLong(), size - position).coerceAtLeast(0).toInt()
                val buffer = ByteBuffer.allocate(wanted)
                while (buffer.hasRemaining()) {
                    if (channel.read(buffer, position + buffer.position()) < 0) break
                }
                return buffer.array()
            }
        }

        private fun ascii(b: ByteArray, at: Int, length: Int) =
            if (at + length <= b.size) String(b, at, length, Charsets.ISO_8859_1) else ""

        private fun u8(b: ByteArray, at: Int) = b[at].toInt() and 0xff
        private fun u16(b: ByteArray, at: Int) = (u8(b, at) shl 8) or u8(b, at + 1)
        private fun u24(b: ByteArray, at: Int) = (u8(b, at) shl 16) or u16(b, at + 1)
        private fun u32(b: ByteArray, at: Int) = (u16(b, at).toLong() shl 16) or u16(b, at + 2).toLong()
        private fun u64(b: ByteArray, at: Int) = (u32(b, at) shl 32) or u32(b, at + 4)
        private fun le(b: ByteArray, at: Int, length: Int) =
            ByteBuffer.wrap(b, at, length).order(ByteOrder.LITTLE_ENDIAN)
        private fun le16(b: ByteArray, at: Int) = le(b, at, 2).short.toInt() and 0xffff
        private fun le32(b: ByteArray, at: Int) = le(b, at, 4).int.toLong() and 0xffffffffL

        private fun rate(bytes: Long, units: Long, unitsPerSecond: Long): Int =
            if (units <= 0 || bytes <= 0) 0 else (bytes * 8.0 * unitsPerSecond / units).toInt()

        // ------------------------------------------------------------ FLAC

        private fun flac(source: Source, start: Long): AudioHeader? {
            var at = start + 4
            var sampleRate = 0
            var bits = 0
            var samples = 0L
            val tags = HashMap<String, String>()
            var picture: ByteArray? = null
            var complete = true
            while (true) {
                val header = source.read(at, 4)
                if (header.size < 4) return null
                val type = u8(header, 0) and 0x7f
                val length = u24(header, 1)
                at += 4
                when (type) {
                    0 -> {
                        val info = source.read(at, 34)
                        sampleRate = (u24(info, 10) ushr 4)
                        bits = (((u8(info, 12) and 1) shl 4) or (u8(info, 13) ushr 4)) + 1
                        samples = ((u8(info, 13) and 0x0f).toLong() shl 32) or u32(info, 14)
                    }
                    4 -> {
                        val block = source.read(at, length)
                        var p = 4 + le32(block, 0).toInt()
                        val count = le32(block, p).toInt()
                        p += 4
                        repeat(count) {
                            val size = le32(block, p).toInt()
                            val entry = String(block, p + 4, size, Charsets.UTF_8)
                            p += 4 + size
                            val key = entry.substringBefore('=').uppercase()
                            if (key == "METADATA_BLOCK_PICTURE" || key == "COVERART") complete = false
                            else tags[key] = entry.substringAfter('=', "")
                        }
                    }
                    6 -> if (picture == null) {
                        val block = source.read(at, length)
                        var p = 4
                        p += 4 + u32(block, p).toInt() // MIME type
                        p += 4 + u32(block, p).toInt() // description
                        p += 16                        // width, height, depth, colours
                        val size = u32(block, p).toInt()
                        picture = block.copyOfRange(p + 4, p + 4 + size)
                    }
                }
                at += length
                if (u8(header, 0) and 0x80 != 0) break
            }
            if (sampleRate <= 0) return null
            return AudioHeader(
                "FLAC", sampleRate, bits, rate(source.size - at, samples, sampleRate.toLong()), tags, picture, complete
            )
        }

        // ------------------------------------------------------------ WAV and AIFF

        private fun wav(source: Source): AudioHeader? {
            var at = 12L
            var sampleRate = 0
            var bits = 0
            var bytesPerSecond = 0L
            var hasId3 = false
            while (at + 8 <= source.size) {
                val header = source.read(at, 8)
                val id = ascii(header, 0, 4)
                val length = le32(header, 4)
                if (id == "fmt ") {
                    val fmt = source.read(at + 8, minOf(length, 40L).toInt())
                    sampleRate = le32(fmt, 4).toInt()
                    bytesPerSecond = le32(fmt, 8)
                    bits = le16(fmt, 14)
                    // Extensible format: the container may be 32 bit while only 24 bits are real.
                    if (le16(fmt, 0) == 0xfffe && fmt.size >= 20 && le16(fmt, 18) > 0) bits = le16(fmt, 18)
                }
                if (id.equals("id3 ", ignoreCase = true)) hasId3 = true
                at += 8 + length + (length and 1)
            }
            if (sampleRate <= 0) return null
            return AudioHeader("WAV", sampleRate, bits, (bytesPerSecond * 8).toInt(), tagsComplete = !hasId3)
        }

        private fun aiff(source: Source): AudioHeader? {
            var at = 12L
            var result: Triple<Int, Int, Int>? = null
            var hasId3 = false
            while (at + 8 <= source.size) {
                val header = source.read(at, 8)
                val id = ascii(header, 0, 4)
                val length = u32(header, 4)
                if (id == "COMM") {
                    val comm = source.read(at + 8, 18)
                    // The sample rate is an 80 bit extended float.
                    val exponent = (u16(comm, 8) and 0x7fff) - 16383
                    val sampleRate = (u64(comm, 10) ushr (63 - exponent)).toInt()
                    result = Triple(sampleRate, u16(comm, 6), u16(comm, 0))
                }
                if (id == "ID3 ") hasId3 = true
                at += 8 + length + (length and 1)
            }
            val (sampleRate, bits, channels) = result ?: return null
            return AudioHeader("AIFF", sampleRate, bits, sampleRate * bits * channels, tagsComplete = !hasId3)
        }

        // ------------------------------------------------------------ MP4: ALAC and AAC

        private class Box(val type: String, val start: Int, val end: Int)

        private fun boxes(b: ByteArray, from: Int, to: Int): List<Box> {
            val out = ArrayList<Box>()
            var at = from
            while (at + 8 <= to) {
                var size = u32(b, at)
                var body = at + 8
                if (size == 1L) {
                    size = u64(b, at + 8)
                    body = at + 16
                } else if (size == 0L) {
                    size = (to - at).toLong()
                }
                if (size < body - at || at + size > to) break
                out += Box(ascii(b, at + 4, 4), body, (at + size).toInt())
                at += size.toInt()
            }
            return out
        }

        private fun child(b: ByteArray, parent: Box?, type: String): Box? =
            parent?.let { boxes(b, it.start, it.end).firstOrNull { box -> box.type == type } }

        private class Track(val codec: String, val sampleRate: Int, val bits: Int, val bitrate: Int)

        private fun mp4(source: Source): AudioHeader? {
            // Find "moov"; it may sit after the audio data, which is skipped without being read.
            var at = 0L
            var moov: ByteArray? = null
            while (at + 8 <= source.size) {
                val header = source.read(at, 16)
                var size = u32(header, 0)
                var headerSize = 8
                if (size == 1L) {
                    size = u64(header, 8)
                    headerSize = 16
                } else if (size == 0L) {
                    size = source.size - at
                }
                if (size < headerSize) return null
                if (ascii(header, 4, 4) == "moov") {
                    if (size > MAX_BLOCK) return null
                    moov = source.read(at + headerSize, (size - headerSize).toInt())
                    break
                }
                at += size
            }
            val b = moov ?: return null
            val all = boxes(b, 0, b.size)
            val tracks = all.filter { it.type == "trak" }.mapNotNull { track(b, it) }
            if (tracks.any { it.codec != "alac" && it.codec != "mp4a" }) return null
            val track = tracks.firstOrNull { it.codec == "alac" } ?: tracks.firstOrNull() ?: return null

            val tags = HashMap<String, String>()
            var picture: ByteArray? = null
            val meta = child(b, child(b, all.firstOrNull { it.type == "udta" }, "udta") ?: all.firstOrNull { it.type == "udta" }, "meta")
            // "meta" starts with four bytes of version and flags before its children.
            val ilst = meta?.let { child(b, Box("meta", it.start + 4, it.end), "ilst") }
            if (ilst != null) for (item in boxes(b, ilst.start, ilst.end)) {
                val data = child(b, item, "data") ?: continue
                val from = data.start + 8
                if (from > data.end) continue
                fun text() = String(b, from, data.end - from, Charsets.UTF_8)
                when (item.type) {
                    "covr" -> picture = b.copyOfRange(from, data.end)
                    "----" -> child(b, item, "name")?.let { name ->
                        tags[String(b, name.start + 4, name.end - name.start - 4, Charsets.UTF_8).uppercase()] = text()
                    }
                    "aART" -> tags["ALBUMARTIST"] = text()
                    "\u00a9wrt" -> tags["COMPOSER"] = text()
                    "\u00a9lyr" -> tags["LYRICS"] = text()
                    "\u00a9day" -> tags["DATE"] = text()
                    "\u00a9gen" -> tags["GENRE"] = text()
                    "trkn" -> if (data.end - from >= 4) tags["TRACKNUMBER"] = u16(b, from + 2).toString()
                    "disk" -> if (data.end - from >= 4) tags["DISCNUMBER"] = u16(b, from + 2).toString()
                }
            }
            val alac = track.codec == "alac"
            return AudioHeader(
                if (alac) "ALAC" else "AAC", track.sampleRate, if (alac) track.bits else 0, track.bitrate, tags, picture
            )
        }

        private fun track(b: ByteArray, trak: Box): Track? {
            val mdia = child(b, trak, "mdia") ?: return null
            val handler = child(b, mdia, "hdlr") ?: return null
            if (ascii(b, handler.start + 8, 4) != "soun") return null
            val mdhd = child(b, mdia, "mdhd") ?: return null
            val long = u8(b, mdhd.start) == 1
            val timescale = u32(b, mdhd.start + if (long) 20 else 12)
            val duration = if (long) u64(b, mdhd.start + 24) else u32(b, mdhd.start + 16)
            val stbl = child(b, child(b, mdia, "minf"), "stbl") ?: return null

            var bytes = 0L
            child(b, stbl, "stsz")?.let { stsz ->
                val fixed = u32(b, stsz.start + 4)
                val count = u32(b, stsz.start + 8).toInt()
                if (fixed != 0L) bytes = fixed * count
                else for (i in 0 until count) bytes += u32(b, stsz.start + 12 + i * 4)
            }

            val stsd = child(b, stbl, "stsd") ?: return null
            val entry = boxes(b, stsd.start + 8, stsd.end).firstOrNull() ?: return null
            val version = u16(b, entry.start + 8)
            var sampleRate = (u32(b, entry.start + 24) ushr 16).toInt()
            var bits = u16(b, entry.start + 18)
            if (entry.type == "alac") {
                val children = entry.start + when (version) { 1 -> 44; 2 -> 64; else -> 28 }
                val inner = Box("", children, entry.end)
                val config = child(b, inner, "alac") ?: child(b, child(b, inner, "wave"), "alac") ?: return null
                // ALACSpecificConfig follows four bytes of version and flags.
                bits = u8(b, config.start + 9)
                sampleRate = u32(b, config.start + 24).toInt()
            }
            if (sampleRate <= 0) return null
            return Track(entry.type, sampleRate, bits, rate(bytes, duration, timescale))
        }

        // ------------------------------------------------------------ MP3

        private class Id3(val end: Long, val tags: Map<String, String>, val picture: ByteArray?, val complete: Boolean)

        private fun syncSafe(b: ByteArray, at: Int) =
            (u8(b, at) shl 21) or (u8(b, at + 1) shl 14) or (u8(b, at + 2) shl 7) or u8(b, at + 3)

        private fun id3(source: Source): Id3 {
            val header = source.read(0, 10)
            val version = u8(header, 3)
            val flags = u8(header, 5)
            val size = syncSafe(header, 6)
            val end = 10L + size + if (flags and 0x10 != 0) 10 else 0
            // Unsynchronised or extended tags are left to the system readers.
            if (flags and 0xc0 != 0 || version !in 2..4 || size > MAX_BLOCK) return Id3(end, emptyMap(), null, false)
            val body = source.read(10, size)
            val tags = HashMap<String, String>()
            var picture: ByteArray? = null
            var complete = true
            var at = 0
            val headerSize = if (version == 2) 6 else 10
            while (at + headerSize <= body.size && body[at].toInt() != 0) {
                val id = ascii(body, at, if (version == 2) 3 else 4)
                val length = when (version) {
                    2 -> u24(body, at + 3)
                    3 -> u32(body, at + 4).toInt()
                    else -> syncSafe(body, at + 4)
                }
                val from = at + headerSize
                if (length <= 0 || length > body.size - from) break
                // Compressed, encrypted or unsynchronised frames.
                val packed = version != 2 && u8(body, at + 9) != 0
                when (id) {
                    "TXXX", "TXX" -> if (packed) complete = false else {
                        val charset = when (u8(body, from)) {
                            1 -> Charsets.UTF_16
                            2 -> Charsets.UTF_16BE
                            3 -> Charsets.UTF_8
                            else -> Charsets.ISO_8859_1
                        }
                        val parts = String(body, from + 1, length - 1, charset).split('\u0000')
                        if (parts.size >= 2) tags[parts[0].uppercase()] = parts[1].removePrefix("\uFEFF")
                    }
                    "APIC", "PIC" -> if (packed) complete = false else if (picture == null) {
                        val encoding = u8(body, from)
                        var p = from + 1
                        if (version == 2) p += 3 else {
                            while (body[p].toInt() != 0) p++
                            p++
                        }
                        p++ // picture type
                        if (encoding == 1 || encoding == 2) {
                            while (body[p].toInt() != 0 || body[p + 1].toInt() != 0) p += 2
                            p += 2
                        } else {
                            while (body[p].toInt() != 0) p++
                            p++
                        }
                        picture = body.copyOfRange(p, from + length)
                    }
                }
                at = from + length
            }
            return Id3(end, tags, picture, complete)
        }

        private class Frame(
            val version: Int, val sampleRate: Int, val bitrate: Int, val mono: Boolean, val length: Int
        )

        private val MPEG1_RATES = intArrayOf(0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320)
        private val MPEG2_RATES = intArrayOf(0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160)
        private val SAMPLE_RATES = intArrayOf(44100, 48000, 32000)

        /** A layer III frame header at [at], or null. */
        private fun frame(b: ByteArray, at: Int): Frame? {
            if (at + 4 > b.size || u8(b, at) != 0xff || u8(b, at + 1) and 0xe0 != 0xe0) return null
            val version = (u8(b, at + 1) shr 3) and 3 // 3 = MPEG1, 2 = MPEG2, 0 = MPEG2.5
            val layer = (u8(b, at + 1) shr 1) and 3
            val rateIndex = u8(b, at + 2) shr 4
            val sampleIndex = (u8(b, at + 2) shr 2) and 3
            if (version == 1 || layer != 1 || rateIndex == 0 || rateIndex == 15 || sampleIndex == 3) return null
            val sampleRate = SAMPLE_RATES[sampleIndex] shr when (version) { 3 -> 0; 2 -> 1; else -> 2 }
            val bitrate = (if (version == 3) MPEG1_RATES else MPEG2_RATES)[rateIndex] * 1000
            val length = (if (version == 3) 144 else 72) * bitrate / sampleRate + ((u8(b, at + 2) shr 1) and 1)
            return Frame(version, sampleRate, bitrate, u8(b, at + 3) shr 6 == 3, length)
        }

        private fun mp3(source: Source, start: Long, id3: Id3?): AudioHeader? {
            val b = source.read(start, 64 * 1024)
            var at = 0
            var first: Frame? = null
            while (at + 4 <= b.size) {
                val candidate = frame(b, at)
                // A real frame is followed by another one; a chance match is not.
                if (candidate != null && frame(b, at + candidate.length)?.sampleRate == candidate.sampleRate) {
                    first = candidate
                    break
                }
                at++
            }
            val frame = first ?: return null
            var bitrate = frame.bitrate
            // Variable bit rate files state their frame and byte counts in the first frame.
            val xing = at + 4 + if (frame.version == 3) (if (frame.mono) 17 else 32) else (if (frame.mono) 9 else 17)
            val samplesPerFrame = if (frame.version == 3) 1152L else 576L
            if (ascii(b, xing, 4) == "Xing" && u32(b, xing + 4) and 3L == 3L) {
                val frames = u32(b, xing + 8)
                bitrate = rate(u32(b, xing + 12), frames * samplesPerFrame, frame.sampleRate.toLong())
            } else if (ascii(b, at + 36, 4) == "VBRI") {
                val frames = u32(b, at + 50)
                bitrate = rate(u32(b, at + 46), frames * samplesPerFrame, frame.sampleRate.toLong())
            }
            // APE tags at the end can carry ReplayGain too.
            val tail = source.read((source.size - 160).coerceAtLeast(0), 160)
            val ape = String(tail, Charsets.ISO_8859_1).contains("APETAGEX")
            return AudioHeader(
                "MP3", frame.sampleRate, 0, bitrate, id3?.tags.orEmpty(), id3?.picture,
                (id3?.complete ?: true) && !ape
            )
        }
    }
}

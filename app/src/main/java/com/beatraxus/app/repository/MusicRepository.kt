package com.beatraxus.app.repository

import android.util.Log
import android.content.ContentUris
import android.content.Context
import android.media.MediaExtractor
import android.media.MediaMetadataRetriever
import android.media.MediaFormat
import android.media.AudioFormat
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegKitConfig
import com.arthenica.ffmpegkit.FFprobeKit
import com.arthenica.ffmpegkit.ReturnCode
import com.beatraxus.app.BeatraxusApplication
import com.beatraxus.app.model.Song
import com.beatraxus.app.utils.HdCoverCache
import com.beatraxus.app.model.toSong
import com.beatraxus.app.model.SongSource
import com.beatraxus.app.model.FolderEntity
import com.beatraxus.app.model.AppDatabase
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.max

class MusicRepository(private val context: Context) {

    // The library scan opens every changed audio file and decodes its art. It gets its own few
    // background-priority threads so it can never compete with the UI/render threads (on the shared
    // IO pool, up to 6 scan workers froze the first seconds of the app).
    private val scanDispatcher: CoroutineDispatcher by lazy {
        java.util.concurrent.Executors.newFixedThreadPool(4) { r ->
            Thread({
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
                r.run()
            }, "beatraxus-scan")
        }.asCoroutineDispatcher()
    }

    private val folderDao = (context.applicationContext as com.beatraxus.app.BeatraxusApplication).database.folderDao()

    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun scanAudioFiles(
        fullScan: Boolean = true,
        targetPath: String? = null,
        excludedPaths: List<String> = emptyList(),
        // Albums/artists already known from songs outside this scan (e.g. unchanged folders
        // during a quick scan), so the live counts are cumulative instead of per-folder.
        seedAlbums: Set<String> = emptySet(),
        seedArtists: Set<String> = emptySet(),
        // Songs already in the library. They are NOT re-read (no metadata extraction), so a
        // quick scan only processes songs that are new.
        skipIds: Set<String> = emptySet(),
        // Receives the ids of every song currently present in the scanned folders
        // (including skipped ones) so callers can detect removed songs.
        onPresentIds: ((Set<String>) -> Unit)? = null,
        onProgress: (count: Int, albumCount: Int, artistCount: Int, progress: Float) -> Unit
    ): List<Song> = withContext(scanDispatcher) {
        val albumsSet = seedAlbums.toMutableSet()
        val artistsSet = seedArtists.toMutableSet()
        onProgress(0, albumsSet.size, artistsSet.size, 0f)
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

        val projection = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.YEAR
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(MediaStore.Audio.Media.BITRATE)
                add(MediaStore.Audio.Media.GENRE)
            }
        }.toTypedArray()

        val selection = StringBuilder("${MediaStore.Audio.Media.DURATION} > 5000")
        val selectionArgs = mutableListOf<String>()

        if (targetPath != null) {
            val resolvedPath = if (targetPath.startsWith("content://")) {
                resolveUriToPath(targetPath)
            } else {
                targetPath
            }
            
            if (resolvedPath != null) {
                val normalizedTarget = if (resolvedPath.endsWith("/")) resolvedPath else "$resolvedPath/"
                selection.append(" AND ${MediaStore.Audio.Media.DATA} LIKE ?")
                selectionArgs.add("$normalizedTarget%")
            }
        } else if (!fullScan) {
            // Quick scan only searches in added folders
            val addedFolders = getMusicFolders()
            if (addedFolders.isNotEmpty()) {
                val folderClauses = mutableListOf<String>()
                addedFolders.forEach { path ->
                    val resolvedPath = if (path.startsWith("content://")) resolveUriToPath(path) else path
                    if (resolvedPath != null) {
                        val normalized = if (resolvedPath.endsWith("/")) resolvedPath else "$resolvedPath/"
                        folderClauses.add("${MediaStore.Audio.Media.DATA} LIKE ?")
                        selectionArgs.add("$normalized%")
                    }
                }
                if (folderClauses.isNotEmpty()) {
                    selection.append(" AND (${folderClauses.joinToString(" OR ")})")
                }
            } else {
                // If no folders added, quick scan returns nothing as per requirement
                // to "only search song in added folders"
                selection.append(" AND 1=0") 
            }
        }

        excludedPaths.forEach { path ->
            val normalizedExcluded = if (path.endsWith("/")) path else "$path/"
            selection.append(" AND ${MediaStore.Audio.Media.DATA} NOT LIKE ?")
            selectionArgs.add("$normalizedExcluded%")
        }

        val sortOrder  = "${MediaStore.Audio.Media.TITLE} ASC"

        val rawById = linkedMapOf<Long, RawSongData>()

        context.contentResolver.query(collection, projection, selection.toString(), if (selectionArgs.isEmpty()) null else selectionArgs.toTypedArray(), sortOrder)?.use { c ->
            val idCol      = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol   = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol  = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol   = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val durCol     = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val mimeCol    = c.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
            val sizeCol    = c.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
            val albumIdCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val dataCol    = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
            val dateCol    = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            val yearCol    = c.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
            val bitrateCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) c.getColumnIndex(MediaStore.Audio.Media.BITRATE) else -1
            val genreCol   = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) c.getColumnIndex(MediaStore.Audio.Media.GENRE) else -1

            while (c.moveToNext()) {
                val rawSong = RawSongData(
                    id = c.getLong(idCol),
                    title = c.getString(titleCol) ?: "Unknown Title",
                    artist = c.getString(artistCol) ?: "Unknown Artist",
                    album = c.getString(albumCol) ?: "Unknown Album",
                    duration = c.getLong(durCol),
                    mime = c.getString(mimeCol) ?: "",
                    size = c.getLong(sizeCol),
                    albumId = c.getLong(albumIdCol),
                    bitrate = if (bitrateCol != -1) c.getInt(bitrateCol) else 0,
                    genre = if (genreCol != -1) c.getString(genreCol) ?: "" else "",
                    path = c.getString(dataCol) ?: "",
                    dateAdded = c.getLong(dateCol),
                    year = c.getInt(yearCol)
                )
                rawById[rawSong.id] = rawSong
            }
        }

        onPresentIds?.invoke(rawById.keys.mapTo(HashSet()) { it.toString() })
        val rawList = if (skipIds.isEmpty()) rawById.values.toList()
            else rawById.values.filter { it.id.toString() !in skipIds }
        if (rawList.isEmpty()) return@withContext emptyList<Song>()

        val total = rawList.size
        // Start with only previously-known items (incremental scans). During a full
        // scan these sets are empty and grow only as each song's metadata is processed.
        onProgress(0, albumsSet.size, artistsSet.size, 0f)

        var processedCount = 0
        val processedSongs = mutableListOf<Song>()
        
        // Reduce concurrency to avoid exhausting system codec/file resources.
        // Scaled by CPU cores but capped to avoid hitting Android resource limits.
        // MediaMetadataRetriever / MediaExtractor are native media components. Some vendor codecs
        // are unstable when several files are probed simultaneously during first-run scans.
        // Serialize metadata extraction to avoid exhausting native codec and file-descriptor resources.
        val concurrency = 4

        rawList.asFlow()
            .flatMapMerge(concurrency = concurrency) { raw ->
                flow {
                    val uri = ContentUris.withAppendedId(collection, raw.id)
                    val extension = raw.path.substringAfterLast(".", "").lowercase()
                    val fallbackAlbumArt = ContentUris.withAppendedId(
                        Uri.parse("content://media/external/audio/albumart"),
                        raw.albumId
                    )

                    try {
                        // Force extraction for containers that can be both lossy and lossless
                        val isLosslessCandidate = extension == "flac" || extension == "wav" || extension == "alac" || extension == "m4a" || extension == "caf" ||
                                         raw.mime.contains("flac") || raw.mime.contains("wav") || raw.mime.contains("alac") ||
                                         raw.mime.contains("dsd") || raw.mime.contains("aiff")

                        // QUICK AND ACCURATE: 
                        // Use retriever for lossless candidates or when full scan is requested.
                        // This ensures accuracy for high-res files while keeping MP3/AAC scans fast.
                        val shouldReadRetriever = fullScan || isLosslessCandidate || raw.bitrate <= 0 || 
                                                raw.genre.isBlank() || raw.genre.equals("unknown", ignoreCase = true)
                        
                        // Exact stream facts from the file's own headers (null for containers it does not read).
                        val header = readAudioHeader(uri, extension)

                        // CRITICAL: Guard against ALAC files which cause native crashes in MediaMetadataRetriever/MediaCodec on some devices
                        val isAlacDetected = if (header != null) header.format == "ALAC"
                            else isLosslessCandidate && isAlacFile(context, uri)
                        
                        var sampleRate = guessSampleRate(raw.mime, raw.path)
                        var bitDepth = guessBitDepth(raw.mime, raw.path, raw.size, raw.duration)
                        var formatName = if (isAlacDetected) "ALAC" else mimeToFormat(raw.mime, raw.path, bitDepth)
                        var genre = raw.genre.ifEmpty { "Unknown" }
                        var albumArtUri: Uri = fallbackAlbumArt
                        var replayGain = ReplayGainMetadata()
                        var albumArtist: String? = null
                        var trackNumber: Int? = null
                        var discNumber: Int? = null
                        var composer: String? = null
                        var lyrics: String? = null
                        var extractedYear = raw.year
                        var bitrate = if (raw.bitrate > 0) raw.bitrate else 0

                        if (header != null) {
                            sampleRate = header.sampleRate
                            bitDepth = header.bitDepth
                            formatName = header.format
                            if (header.bitrate > 0) bitrate = header.bitrate

                            // FFprobe is slow, so it only runs when the headers could not give every tag.
                            replayGain = if (header.tagsComplete) {
                                ReplayGainMetadata(
                                    trackGainDb = parseReplayGainDb(header.tags["REPLAYGAIN_TRACK_GAIN"]),
                                    albumGainDb = parseReplayGainDb(header.tags["REPLAYGAIN_ALBUM_GAIN"]),
                                    trackPeak = parsePeak(header.tags["REPLAYGAIN_TRACK_PEAK"]),
                                    albumPeak = parsePeak(header.tags["REPLAYGAIN_ALBUM_PEAK"])
                                )
                            } else if (fullScan) {
                                runCatching { extractReplayGain(uri) }.getOrDefault(ReplayGainMetadata())
                            } else {
                                ReplayGainMetadata()
                            }

                            if (isAlacDetected) {
                                // The system tag reader is not safe for ALAC, so its tags come from the headers too.
                                albumArtist = header.tags["ALBUMARTIST"]
                                composer = header.tags["COMPOSER"]
                                lyrics = header.tags["LYRICS"]
                                trackNumber = header.tags["TRACKNUMBER"]?.toIntOrNull()
                                discNumber = header.tags["DISCNUMBER"]?.toIntOrNull()
                                if (extractedYear <= 0) extractedYear = header.tags["DATE"]?.take(4)?.toIntOrNull() ?: 0
                                if (genre == "Unknown") genre = header.tags["GENRE"] ?: "Unknown"
                            }

                            val retriever = if (shouldReadRetriever && !isAlacDetected) MediaMetadataRetriever() else null
                            try {
                                retriever?.setDataSource(context, uri)
                                if (retriever != null) {
                                    albumArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                                    trackNumber = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)?.toIntOrNull()
                                    discNumber = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER)?.toIntOrNull()
                                    composer = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_COMPOSER)
                                    lyrics = retriever.extractMetadata(23)
                                    if (extractedYear <= 0) {
                                        val date = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE)
                                            ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)
                                        extractedYear = date?.filter { it.isDigit() }?.take(4)?.toIntOrNull() ?: 0
                                    }
                                    if (genre == "Unknown") {
                                        genre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE) ?: "Unknown"
                                    }
                                }
                            } catch (e: Exception) {
                                Log.w("MusicRepository", "Could not read tags of ${raw.path}", e)
                            } finally {
                                try { retriever?.release() } catch (e: Exception) {}
                            }

                            if (fullScan || isLosslessCandidate) {
                                val picture = header.picture
                                if (picture != null && picture.isNotEmpty()) {
                                    albumArtUri = cacheEmbeddedAlbumArt(raw.id, raw.albumId, picture, forceRefresh = fullScan)
                                } else if (!header.tagsComplete) {
                                    // Only a file whose tags were not all read can still hide a cover.
                                    val art = (if (extension == "wav") extractEmbeddedArtFromWavFile(uri, raw.path, raw.id, raw.albumId) else null)
                                        ?: runCatching { extractEmbeddedArtWithFfmpeg(raw.id, uri, fullScan) }.getOrNull()
                                    if (art != null) albumArtUri = art
                                }
                            }
                        } else if (shouldReadRetriever && !isAlacDetected) {
                            val retriever = MediaMetadataRetriever()
                            try {
                                retriever.setDataSource(context, uri)
                                
                                albumArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                                trackNumber = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)?.toIntOrNull()
                                discNumber = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER)?.toIntOrNull()
                                composer = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_COMPOSER)
                                // METADATA_KEY_LYRIC = 23
                                lyrics = retriever.extractMetadata(23)

                                if (extractedYear <= 0) {
                                    val dateStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE)
                                        ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)
                                    if (!dateStr.isNullOrBlank()) {
                                        // Extract first 4 digits
                                        extractedYear = dateStr.filter { it.isDigit() }.take(4).toIntOrNull() ?: 0
                                    }
                                }

                                if (genre == "Unknown") {
                                    genre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE) ?: "Unknown"
                                }
                                val br = if (raw.bitrate > 0) raw.bitrate else {
                                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull() ?: 0
                                }
                                if (br > 0) bitrate = br

                                if (fullScan || isLosslessCandidate) {
                                    val artBytes = runCatching { retriever.embeddedPicture }.getOrNull()
                                    if (artBytes != null && artBytes.isNotEmpty()) {
                                        albumArtUri = cacheEmbeddedAlbumArt(raw.id, raw.albumId, artBytes, forceRefresh = fullScan)
                                    } else if (extension == "wav") {
                                        // Special handling for WAV files which often fail with MediaMetadataRetriever
                                        val wavArt = extractEmbeddedArtFromWavFile(uri, raw.path, raw.id, raw.albumId)
                                        if (wavArt != null) albumArtUri = wavArt
                                    }
                                    
                                    // Last resort fallback: FFmpeg if art is still the default and it's a deep scan or lossless
                                    if (albumArtUri == fallbackAlbumArt && (fullScan || isLosslessCandidate)) {
                                        val ffmpegArt = extractEmbeddedArtWithFfmpeg(raw.id, uri)
                                        if (ffmpegArt != null) albumArtUri = ffmpegArt
                                    }

                                    // ONLY extract ReplayGain if it's a FULL scan. FFprobe is too slow for quick scan.
                                    if (fullScan) {
                                        replayGain = runCatching { extractReplayGain(uri) }.onFailure {
                                            Log.w("MusicRepository", "Failed to extract ReplayGain for path: $uri", it)
                                        }.getOrElse {
                                            val existing = (context.applicationContext as BeatraxusApplication).database.songDao().getSongById(raw.id.toString())?.toSong()
                                            if (existing != null) {
                                                sampleRate = existing.sampleRateHz
                                                bitDepth = existing.bitDepth
                                                formatName = existing.format
                                                ReplayGainMetadata(
                                                    trackGainDb = existing.replayGainTrackDb,
                                                    albumGainDb = existing.replayGainAlbumDb,
                                                    trackPeak = existing.replayGainTrackPeak,
                                                    albumPeak = existing.replayGainAlbumPeak,
                                                    sampleRate = existing.sampleRateHz,
                                                    bitDepth = existing.bitDepth,
                                                    bitrate = existing.bitrate
                                                )
                                            } else {
                                                ReplayGainMetadata()
                                            }
                                        }
                                    }

                                    val extractor = MediaExtractor()
                                    try {
                                        extractor.setDataSource(context, uri, null)
                                        var trackFormat: MediaFormat? = null
                                        var bestAudioPriority = -1
                                        for (i in 0 until extractor.trackCount) {
                                            val f = extractor.getTrackFormat(i)
                                            val m = f.getString(MediaFormat.KEY_MIME) ?: continue
                                            if (!m.startsWith("audio/")) continue
                                            val p = when {
                                                m.contains("alac", true) -> 120
                                                m.contains("flac", true) -> 110
                                                m.contains("opus", true) -> 105
                                                m.contains("vorbis", true) -> 100
                                                m.contains("mpeg", true) || m.contains("mp3", true) -> 95
                                                m.contains("mp4a", true) || m.contains("aac", true) || m.contains("latm", true) -> 90
                                                else -> 10
                                            }
                                            if (p > bestAudioPriority) {
                                                bestAudioPriority = p
                                                trackFormat = f
                                            }
                                        }

                                        if (trackFormat != null) {
                                            if (trackFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                                sampleRate = trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                                            }
                                            if (trackFormat.containsKey("bits-per-sample")) {
                                                bitDepth = trackFormat.getInteger("bits-per-sample")
                                            } else if (trackFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                                                val encoding = trackFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
                                                bitDepth = when (encoding) {
                                                    AudioFormat.ENCODING_PCM_16BIT -> 16
                                                    AudioFormat.ENCODING_PCM_24BIT_PACKED -> 24
                                                    AudioFormat.ENCODING_PCM_32BIT -> 32
                                                    AudioFormat.ENCODING_PCM_FLOAT -> 32
                                                    else -> 16
                                                }
                                            }
                                            
                                            val extractorMime = trackFormat.getString(MediaFormat.KEY_MIME)?.lowercase() ?: ""
                                            
                                            // Precise identification for M4A container (ALAC vs AAC)
                                            val durationMin = raw.duration / 60000.0
                                            val sizeMb = raw.size / (1024.0 * 1024.0)
                                            val mbPerMin = if (durationMin > 0) sizeMb / durationMin else 0.0
                                            
                                            val isActuallyLossyM4A = (extension == "m4a" || extension == "mp4") && 
                                                (mbPerMin < 2.1 || (br > 0 && br < 400000))

                                            val isActuallyAlac = extractorMime.contains("alac") || 
                                                               (!isActuallyLossyM4A && (mbPerMin >= 2.1 || br >= 400000) && (extension == "m4a" || extension == "alac"))

                                            formatName = when {
                                                extractorMime.contains("eac3") || extension == "eac3" || extension == "ec3" -> "EAC3"
                                                extractorMime.contains("ac3") || extension == "ac3" -> "AC3"
                                                extractorMime.contains("dts") || extension == "dts" -> "DTS"
                                                extractorMime.contains("flac") || extension == "flac" -> "FLAC"
                                                extractorMime.contains("wav") || extractorMime.contains("x-raw") || extension == "wav" -> "WAV"
                                                extractorMime.contains("alac") || extension == "alac" || extension == "caf" -> "ALAC"
                                                extractorMime.contains("mp4a") || extractorMime.contains("aac") || extension == "m4a" || extension == "aac" -> {
                                                    if (isActuallyAlac) "ALAC" else "AAC"
                                                }
                                                extractorMime.contains("dsd") || extension == "dsf" || extension == "dff" -> "DSD"
                                                extractorMime.contains("aiff") || extension == "aiff" || extension == "aif" -> "AIFF"
                                                extractorMime.contains("mpeg") || extension == "mp3" -> "MP3"
                                                extractorMime.contains("ogg") || extension == "ogg" -> "OGG"
                                                extractorMime.contains("opus") || extension == "opus" -> "OPUS"
                                                extension == "ape" -> "APE"
                                                extension == "wv" -> "WV"
                                                extension == "tta" -> "TTA"
                                                extension == "mpc" -> "MPC"
                                                extension == "mka" -> "MKA"
                                                else -> "MP3"
                                            }
                                            
                                            if (formatName == "AAC" || formatName == "MP3" || formatName == "OPUS" || formatName == "OGG") {
                                                bitDepth = 0
                                            }
                                        }
                                    } finally {
                                        try { extractor.release() } catch (e: Exception) {}
                                    }
                                }

                                if (bitDepth <= 16 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && bitDepth > 0) {
                                    val bdStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITS_PER_SAMPLE)
                                    if (!bdStr.isNullOrEmpty()) {
                                        bdStr.toIntOrNull()?.let { bitDepth = it }
                                    }
                                }
                            } catch (e: Exception) {
                                formatName = mimeToFormat(raw.mime, raw.path, bitDepth)
                            } finally {
                                try { retriever.release() } catch (e: Exception) {}
                            }
                        } else if (isAlacDetected) {
                            val ffmpegArt = runCatching { extractEmbeddedArtWithFfmpeg(raw.id, uri, fullScan) }.getOrNull()
                            if (ffmpegArt != null) albumArtUri = ffmpegArt

                            val ffprobeData = runCatching { extractReplayGain(uri) }.onFailure {
                                Log.w("MusicRepository", "Failed to extract ReplayGain for path: $uri", it)
                            }.getOrElse {
                                val existing = (context.applicationContext as BeatraxusApplication).database.songDao().getSongById(raw.id.toString())?.toSong()
                                if (existing != null) {
                                    sampleRate = existing.sampleRateHz
                                    bitDepth = existing.bitDepth
                                    formatName = existing.format
                                    ReplayGainMetadata(
                                        trackGainDb = existing.replayGainTrackDb,
                                        albumGainDb = existing.replayGainAlbumDb,
                                        trackPeak = existing.replayGainTrackPeak,
                                        albumPeak = existing.replayGainAlbumPeak,
                                        sampleRate = existing.sampleRateHz,
                                        bitDepth = existing.bitDepth,
                                        bitrate = existing.bitrate
                                    )
                                } else {
                                    ReplayGainMetadata()
                                }
                            }
                            replayGain = ffprobeData
                            if (ffprobeData.sampleRate > 0) sampleRate = ffprobeData.sampleRate
                            if (ffprobeData.bitDepth > 0) bitDepth = ffprobeData.bitDepth
                            if (ffprobeData.bitrate > 0) bitrate = ffprobeData.bitrate
                        }

                        if (header == null && bitDepth <= 16 && raw.bitrate > 2116000 && bitDepth > 0) bitDepth = 24

                        emit(Song(
                            id = raw.id.toString(),
                            uri = uri,
                            title = raw.title,
                            artist = raw.artist,
                            album = raw.album,
                            durationMs = raw.duration,
                            format = formatName,
                            sampleRateHz = sampleRate,
                            bitDepth = bitDepth,
                            bitrate = if (bitrate > 0) bitrate else 0,
                            fileSizeBytes = raw.size,
                            albumArtUri = albumArtUri,
                            year = extractedYear,
                            genre = genre,
                            dateAdded = raw.dateAdded,
                            folder = raw.path.substringBeforeLast("/", "Unknown"),
                            replayGainTrackDb = replayGain.trackGainDb,
                            replayGainAlbumDb = replayGain.albumGainDb,
                            replayGainTrackPeak = replayGain.trackPeak,
                            replayGainAlbumPeak = replayGain.albumPeak,
                            albumArtist = albumArtist,
                            trackNumber = trackNumber,
                            discNumber = discNumber,
                            composer = composer,
                            lyrics = lyrics,
                            source = SongSource.LOCAL
                        ))
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        Log.e("MusicRepository", "Failed to process ${raw.path}", e)
                        val guessedSampleRate = guessSampleRate(raw.mime, raw.path)
                        val guessedBitDepth = guessBitDepth(raw.mime, raw.path, raw.size, raw.duration)
                        val guessedFormat = mimeToFormat(raw.mime, raw.path, guessedBitDepth)
                        emit(Song(
                            id = raw.id.toString(),
                            uri = uri,
                            title = raw.title,
                            artist = raw.artist,
                            album = raw.album,
                            durationMs = raw.duration,
                            format = guessedFormat,
                            sampleRateHz = guessedSampleRate,
                            bitDepth = guessedBitDepth,
                            bitrate = if (raw.bitrate > 0) raw.bitrate else 0,
                            fileSizeBytes = raw.size,
                            albumArtUri = fallbackAlbumArt,
                            year = raw.year,
                            genre = raw.genre.ifEmpty { "Unknown" },
                            dateAdded = raw.dateAdded,
                            folder = raw.path.substringBeforeLast("/", "Unknown"),
                            source = SongSource.LOCAL
                        ))
                    }
                }
            }
            .collect { song ->
                processedSongs.add(song)
                albumsSet.add(song.album)
                artistsSet.add(song.artist)
                processedCount++
                
                // Publish all three counters together for every completed song so
                // unique albums/artists visibly grow during the same scan as the song count.
                onProgress(processedCount, albumsSet.size, artistsSet.size, processedCount.toFloat() / total)
            }

        processedSongs.sortedBy { it.title }
    }

    private fun shouldReadWithRetriever(raw: RawSongData, forceDeepScan: Boolean): Boolean {
        if (forceDeepScan) return true
        if (raw.bitrate <= 0) return true
        if (raw.genre.isBlank() || raw.genre.equals("unknown", ignoreCase = true)) return true
        return raw.albumId <= 0L
    }

    private fun readAudioHeader(uri: Uri, extension: String): AudioHeader? = runCatching {
        context.contentResolver.openFileDescriptor(uri, "r")?.use { descriptor ->
            java.io.FileInputStream(descriptor.fileDescriptor).use { AudioHeader.read(it.channel, extension) }
        }
    }.getOrNull()

    private fun isAlacFile(context: Context, uri: Uri): Boolean {
        val extractor = android.media.MediaExtractor()
        return try {
            extractor.setDataSource(context, uri, null)
            var foundAlac = false
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(android.media.MediaFormat.KEY_MIME) ?: ""
                if (mime.contains("alac", ignoreCase = true)) {
                    foundAlac = true
                    break
                }
            }
            foundAlac
        } catch (e: Exception) {
            false
        } finally {
            try { extractor.release() } catch (e: Exception) {}
        }
    }

    private fun guessSampleRate(mime: String, path: String): Int = when {
        mime.contains("flac", true) || mime.contains("wav", true) || mime.contains("alac", true) ||
            path.endsWith(".flac", true) || path.endsWith(".wav", true) || path.endsWith(".alac", true) ||
            path.endsWith(".aiff", true) || path.endsWith(".aif", true) -> 48000
        else -> 44100
    }

    private fun guessBitDepth(mime: String, path: String, size: Long = 0, duration: Long = 0): Int {
        val m = mime.lowercase()
        val p = path.lowercase()
        return when {
            m.contains("flac") || m.contains("wav") || m.contains("alac") ||
                p.endsWith(".flac") || p.endsWith(".wav") || p.endsWith(".alac") ||
                p.endsWith(".aiff") || p.endsWith(".aif") -> 16
            p.endsWith(".m4a") || m.contains("mp4") -> {
                // Heuristic for ALAC in M4A container (typically > 2.5MB/min)
                if (duration > 0 && size > 0) {
                    val mbPerMin = (size / (1024.0 * 1024.0)) / (duration / 60000.0)
                    if (mbPerMin > 2.3) 16 else 0 
                } else 0
            }
            else -> 0
        }
    }

    private fun cacheEmbeddedAlbumArt(mediaStoreId: Long, albumId: Long, bytes: ByteArray, forceRefresh: Boolean = false): Uri {
        val dir = File(context.filesDir, "embedded_album_art").apply { mkdirs() }
        val f = File(dir, "$mediaStoreId.jpg")
        
        if (!forceRefresh && f.exists() && f.length() > 0) return Uri.fromFile(f)

        val prefs = context.getSharedPreferences("beatraxus", android.content.Context.MODE_PRIVATE)
        val useOriginalQuality = prefs.getBoolean("use_original_quality_art", false)
        val before = HdCoverCache.artBefore(context, mediaStoreId.toString(), f)

        return try {
            if (!useOriginalQuality && bytes.size > 100 * 1024) {
                val options = android.graphics.BitmapFactory.Options().apply {
                    inJustDecodeBounds = true
                }
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                
                var sampleSize = 1
                while (options.outWidth / (sampleSize * 2) >= 512 && options.outHeight / (sampleSize * 2) >= 512) {
                    sampleSize *= 2
                }
                
                val decodeOptions = android.graphics.BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                }
                val bitmap = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions)
                
                if (bitmap != null) {
                    FileOutputStream(f).use { out ->
                        bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 70, out)
                    }
                    bitmap.recycle()
                    HdCoverCache.dropIfChanged(context, mediaStoreId.toString(), before, f)
                    return Uri.fromFile(f)
                }
            }
            
            FileOutputStream(f).use { it.write(bytes) }
            HdCoverCache.dropIfChanged(context, mediaStoreId.toString(), before, f)
            Uri.fromFile(f)
        } catch (e: Exception) {
            ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), albumId)
        }
    }

    private fun mimeToFormat(mime: String, path: String, bitDepth: Int): String {
        val ext = path.substringAfterLast(".", "").lowercase()
        val m = mime.lowercase()
        return when {
            m.contains("eac3") || ext == "eac3" || ext == "ec3" -> "EAC3"
            m.contains("ac3") || ext == "ac3" -> "AC3"
            m.contains("dts") || ext == "dts" -> "DTS"
            ext == "flac" || m.contains("flac") -> "FLAC"
            ext == "wav" || m.contains("wav") || m.contains("wave") -> "WAV"
            ext == "alac" || ext == "caf" || m.contains("alac") -> "ALAC"
            ext == "dsf" || ext == "dff" || m.contains("dsd") -> "DSD"
            ext == "aiff" || ext == "aif" || m.contains("aiff") -> "AIFF"
            ext == "m4a" || ext == "aac" || m.contains("mp4") || m.contains("aac") -> {
                if (m.contains("alac") || ext == "alac") "ALAC" else "AAC"
            }
            ext == "ogg" || m.contains("ogg") -> "OGG"
            ext == "opus" || m.contains("opus") -> "OPUS"
            ext == "mp3" || m.contains("mpeg") -> "MP3"
            else -> "MP3"
        }
    }

    private fun extractEmbeddedArtWithFfmpeg(mediaStoreId: Long, uri: Uri, fullScan: Boolean = false): Uri? {
        val outputFile = File(File(context.filesDir, "embedded_album_art").apply { mkdirs() }, "$mediaStoreId-ffmpeg.jpg")
        if (fullScan && outputFile.exists()) {
            outputFile.delete()
        }
        val inputSource = FFmpegKitConfig.getSafParameterForRead(context, uri)
        val session = FFmpegKit.executeWithArguments(
            arrayOf(
                "-y",
                "-v", "error",
                "-i", inputSource,
                "-map", "0:v:0",
                "-frames:v", "1",
                outputFile.absolutePath
            )
        )
        return if (ReturnCode.isSuccess(session.returnCode) && outputFile.exists() && outputFile.length() > 0L) {
            Uri.fromFile(outputFile)
        } else {
            null
        }
    }

    private fun extractEmbeddedArtFromWavFile(uri: Uri, path: String, mediaStoreId: Long, albumId: Long): Uri? {
        return runCatching {
            val art = if (path.isNotBlank()) {
                WavArtHelper.extractArt(path) ?: WavArtHelper.extractArt(context, uri)
            } else {
                WavArtHelper.extractArt(context, uri)
            }
            if (art != null) {
                cacheEmbeddedAlbumArt(mediaStoreId, albumId, art, forceRefresh = true)
            } else {
                null
            }
        }.getOrElse {
            ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), albumId)
        }
    }

    private fun extractReplayGain(uri: Uri): ReplayGainMetadata {
        return runCatching {
            val source = FFmpegKitConfig.getSafParameterForRead(context, uri)
            val session = FFprobeKit.executeWithArguments(
                arrayOf("-v", "quiet", "-print_format", "json", "-show_format", "-show_streams", source)
            )
            if (!ReturnCode.isSuccess(session.returnCode)) {
                throw RuntimeException("FFprobe failed with code ${session.returnCode}")
            }

            val json = JSONObject(session.output.orEmpty())
            val formatTags = json.optJSONObject("format")?.optJSONObject("tags")
            val streams = json.optJSONArray("streams")
            val streamTags = buildList {
                if (streams != null) {
                    for (index in 0 until streams.length()) {
                        streams.optJSONObject(index)?.optJSONObject("tags")?.let(::add)
                    }
                }
            }

            val tagValue: (String) -> String? = { key ->
                formatTags?.optString(key)?.takeIf { it.isNotBlank() }
                    ?: streamTags.firstNotNullOfOrNull { tags ->
                        tags.optString(key).takeIf { it.isNotBlank() }
                    }
                    ?: formatTags?.keys()?.asSequence()
                        ?.firstOrNull { it.equals(key, ignoreCase = true) }
                        ?.let { formatTags.optString(it) }
                    ?: streamTags.firstNotNullOfOrNull { tags ->
                        tags.keys().asSequence()
                            .firstOrNull { it.equals(key, ignoreCase = true) }
                            ?.let { tags.optString(it) }
                            ?.takeIf { it.isNotBlank() }
                    }
            }

            val formatObj = json.optJSONObject("format")
            val audioStream = (0 until (streams?.length() ?: 0))
                .mapNotNull { streams?.optJSONObject(it) }
                .firstOrNull { it.optString("codec_type") == "audio" }

            val ffSampleRate = audioStream?.optString("sample_rate")?.toIntOrNull() ?: 0
            val bitsPerRaw = audioStream?.optString("bits_per_raw_sample")?.toIntOrNull()
            val sampleFmt = audioStream?.optString("sample_fmt")?.lowercase()
            val ffBitDepth = when {
                bitsPerRaw != null && bitsPerRaw > 0 -> bitsPerRaw
                sampleFmt?.contains("s32") == true || sampleFmt?.contains("flt") == true -> 32
                sampleFmt?.contains("s24") == true -> 24
                sampleFmt?.contains("s16") == true -> 16
                else -> audioStream?.optString("bits_per_sample")?.toIntOrNull() ?: 0
            }
            // The audio stream's own rate first: the container's figure also counts the embedded cover.
            val ffBitrate = audioStream?.optString("bit_rate")?.toIntOrNull()
                ?: formatObj?.optString("bit_rate")?.toIntOrNull()
                ?: 0

            ReplayGainMetadata(
                trackGainDb = parseReplayGainDb(tagValue("REPLAYGAIN_TRACK_GAIN")),
                albumGainDb = parseReplayGainDb(tagValue("REPLAYGAIN_ALBUM_GAIN")),
                trackPeak = parsePeak(tagValue("REPLAYGAIN_TRACK_PEAK")),
                albumPeak = parsePeak(tagValue("REPLAYGAIN_ALBUM_PEAK")),
                sampleRate = ffSampleRate,
                bitDepth = ffBitDepth,
                bitrate = ffBitrate
            )
        }.getOrThrow()
    }

    private fun parseReplayGainDb(value: String?): Float? {
        if (value.isNullOrBlank()) return null
        return Regex("""([+-]?\d+(?:\.\d+)?)""").find(value)?.groupValues?.get(1)?.toFloatOrNull()
    }

    private fun parsePeak(value: String?): Float? {
        if (value.isNullOrBlank()) return null
        return value.trim().toFloatOrNull()
    }

    private data class ReplayGainMetadata(
        val trackGainDb: Float? = null,
        val albumGainDb: Float? = null,
        val trackPeak: Float? = null,
        val albumPeak: Float? = null,
        val sampleRate: Int = 0,
        val bitDepth: Int = 0,
        val bitrate: Int = 0
    )

    private data class RawSongData(
        val id: Long,
        val title: String,
        val artist: String,
        val album: String,
        val duration: Long,
        val mime: String,
        val size: Long,
        val albumId: Long,
        val bitrate: Int,
        val genre: String,
        val path: String,
        val dateAdded: Long,
        val year: Int
    )

    fun deleteSongs(uris: List<Uri>): android.app.PendingIntent? {
        // MediaStore.createDeleteRequest throws IllegalArgumentException on an empty collection.
        if (uris.isEmpty()) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return MediaStore.createDeleteRequest(context.contentResolver, uris)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                uris.forEach { context.contentResolver.delete(it, null, null) }
            } catch (e: SecurityException) {
                val recoverableSecurityException = e as? android.app.RecoverableSecurityException
                return recoverableSecurityException?.userAction?.actionIntent
            }
        } else {
            uris.forEach { context.contentResolver.delete(it, null, null) }
        }
        return null
    }

    fun normalizePath(path: String): String {
        if (path.startsWith("content://")) {
            resolveUriToPath(path)?.let { return it }
        }
        return try {
            val file = File(path)
            file.canonicalPath
        } catch (e: Exception) {
            path.trimEnd('/')
        }
    }

    fun resolveUriToPath(uriString: String): String? {
        val uri = Uri.parse(uriString)
        if ("com.android.externalstorage.documents" == uri.authority) {
            val docId = try {
                // For tree URIs, the document ID is in the last segment
                uri.pathSegments.last()
            } catch (e: Exception) {
                return null
            }
            val split = docId.split(":")
            if (split.isEmpty()) return null
            val type = split[0]
            val path = if (split.size > 1) split[1] else ""
            
            return if ("primary".equals(type, ignoreCase = true)) {
                "/storage/emulated/0/$path"
            } else {
                // Non-primary storage (SD cards)
                "/storage/$type/$path"
            }
        } else if ("com.android.providers.downloads.documents" == uri.authority) {
            // Handle Downloads provider if possible, or fallback
            return null
        }
        return null
    }

    // Deprecated: Moving to Room-based folder management
    fun getMusicFoldersFlow(): Flow<List<String>> = folderDao.getActiveFolders().map { list -> 
        list.map { it.path } 
    }

    suspend fun getMusicFolders(): List<String> = withContext(Dispatchers.IO) {
        // First, check if there are legacy folders to migrate
        val prefs = context.getSharedPreferences("beatraxus", Context.MODE_PRIVATE)
        val foldersJson = prefs.getString("music_folders", null)
        if (foldersJson != null) {
            try {
                val array = org.json.JSONArray(foldersJson)
                val legacyFolders = List(array.length()) { array.getString(it) }
                legacyFolders.forEach { path ->
                    folderDao.insertFolder(FolderEntity(path))
                }
                // Clear legacy prefs AFTER successful insertion
                prefs.edit().remove("music_folders").apply()
            } catch (e: Exception) {
                Log.e("MusicRepository", "Migration failed", e)
            }
        }

        // Always return from Room
        folderDao.getActiveFoldersList().map { it.path }
    }

    suspend fun addMusicFolder(uri: String) {
        withContext(Dispatchers.IO) {
            folderDao.insertFolder(FolderEntity(uri))
        }
    }

    suspend fun addMusicFolders(uris: List<String>) {
        withContext(Dispatchers.IO) {
            uris.forEach { uri ->
                folderDao.insertFolder(FolderEntity(uri))
            }
        }
    }

    suspend fun removeMusicFolder(uri: String) {
        withContext(Dispatchers.IO) {
            val normalized = normalizePath(uri)
            folderDao.deleteFolder(uri)
            folderDao.deleteFolder(normalized)
            // Also remove any stored entry that resolves to the same folder (URI vs path,
            // trailing slash, ...), otherwise it keeps showing in "Music Folders".
            folderDao.getActiveFoldersList()
                .filter { it.path.trimEnd('/') == normalized.trimEnd('/') || normalizePath(it.path) == normalized }
                .forEach { folderDao.deleteFolder(it.path) }
            addBlockedFolder(normalized)
        }
    }

    private fun saveMusicFolders(folders: List<String>) {
        val prefs = context.getSharedPreferences("beatraxus", Context.MODE_PRIVATE)
        val array = org.json.JSONArray()
        folders.forEach { array.put(it) }
        prefs.edit().putString("music_folders", array.toString()).apply()
    }

    fun getBlockedFolders(): List<String> {
        val prefs = context.getSharedPreferences("beatraxus", Context.MODE_PRIVATE)
        val foldersJson = prefs.getString("blocked_folders", null) ?: return emptyList()
        return try {
            val array = org.json.JSONArray(foldersJson)
            List(array.length()) { array.getString(it) }
        } catch (e: Exception) {
            emptyList()
        }
    }

    // ---- Call recordings: kept out of the library by a full scan, unless the listener adds the folder back ----

    /** Call recording folders the listener added back on purpose; the automatic exclusion leaves them alone. */
    fun getCallRecordingAllowedFolders(): Set<String> {
        val prefs = context.getSharedPreferences("beatraxus", Context.MODE_PRIVATE)
        return prefs.getStringSet("call_recording_allowed_folders", emptySet())?.toSet() ?: emptySet()
    }

    /**
     * Remembers that the listener wants this folder. Only call recording folders are stored (adding "Music" says
     * nothing about the call folder inside it), so the list stays tiny.
     */
    fun allowCallRecordingFolder(path: String) {
        val normalized = normalizePath(path).trimEnd('/')
        if (!com.beatraxus.app.model.CallRecordingFolders.isCallRecordingFolder(normalized)) return
        val updated = getCallRecordingAllowedFolders() + normalized
        context.getSharedPreferences("beatraxus", Context.MODE_PRIVATE)
            .edit().putStringSet("call_recording_allowed_folders", updated).apply()
    }

    /**
     * Run at the start of a full scan. Looks at every folder that holds audio, and puts each call recording folder
     * (that the listener has not added back) into the excluded folders and out of the music folders, so the scan that
     * follows never reads it. Returns the folders that were excluded now.
     */
    suspend fun autoExcludeCallRecordingFolders(): List<String> = withContext(Dispatchers.IO) {
        try {
            val songFolders = HashSet<String>()
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Media.DATA),
                null, null, null
            )?.use { cursor ->
                val dataColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                while (cursor.moveToNext()) {
                    val data = cursor.getString(dataColumn) ?: continue
                    val folder = data.substringBeforeLast('/', "")
                    if (folder.isNotEmpty()) songFolders.add(folder)
                }
            }
            val toExclude = com.beatraxus.app.model.CallRecordingFolders.foldersToExclude(
                songFolders = songFolders,
                userAllowed = getCallRecordingAllowedFolders(),
                alreadyExcluded = getBlockedFolders()
            )
            toExclude.forEach { removeMusicFolder(it) } // drops it from the music folders and excludes it
            toExclude
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e("MusicRepository", "Call recording folder check failed", e)
            emptyList()
        }
    }

    fun addBlockedFolder(uri: String) {
        val normalized = normalizePath(uri)
        val current = getBlockedFolders().toMutableSet()
        if (current.add(normalized)) {
            saveBlockedFolders(current.toList())
        }
    }

    fun removeBlockedFolder(uri: String) {
        val normalized = normalizePath(uri)
        val current = getBlockedFolders().toMutableList()
        val removed = current.removeAll { it == normalized || it == uri }
        if (removed) {
            saveBlockedFolders(current)
        }
    }

    /** Excluded folders that were removed from the VIDEO folders list (so un-excluding restores them there). */
    fun getBlockedVideoFolders(): Set<String> {
        val prefs = context.getSharedPreferences("beatraxus", Context.MODE_PRIVATE)
        val json = prefs.getString("blocked_video_folders", null) ?: return emptySet()
        return try {
            val array = org.json.JSONArray(json)
            List(array.length()) { array.getString(it) }.toSet()
        } catch (e: Exception) {
            emptySet()
        }
    }

    fun markBlockedVideoFolder(path: String) {
        saveBlockedVideoFolders(getBlockedVideoFolders() + normalizePath(path))
    }

    /** Returns true if [path] was a blocked video folder (and forgets that mark). */
    fun consumeBlockedVideoFolder(path: String): Boolean {
        val normalized = normalizePath(path)
        val current = getBlockedVideoFolders()
        val hit = current.filter { it == normalized || it == path }
        if (hit.isEmpty()) return false
        saveBlockedVideoFolders(current - hit.toSet())
        return true
    }

    private fun saveBlockedVideoFolders(folders: Set<String>) {
        val prefs = context.getSharedPreferences("beatraxus", Context.MODE_PRIVATE)
        val array = org.json.JSONArray()
        folders.forEach { array.put(it) }
        prefs.edit().putString("blocked_video_folders", array.toString()).apply()
    }

    private fun saveBlockedFolders(folders: List<String>) {
        val prefs = context.getSharedPreferences("beatraxus", Context.MODE_PRIVATE)
        val array = org.json.JSONArray()
        folders.forEach { array.put(it) }
        prefs.edit().putString("blocked_folders", array.toString()).apply()
    }
}

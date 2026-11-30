package com.beatraxus.app.features

import android.content.Context
import android.net.Uri
import com.beatraxus.app.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/*
 * Plain-file exports for collectors:
 *  - the "Lossless audio check" report (CSV or text): song, extension, verdict and cutoff frequency
 *  - the list of every song name, one per line
 *
 * Text formatting is in CheckReportFormat.kt (pure, unit tested); this file maps songs to rows and writes the file.
 */

/** Human readable verdict, using the same four buckets the settings card and Smart Library show. */
fun verdictLabel(verdict: LosslessVerdict, hiRes: Boolean): String = when (verdict) {
    LosslessVerdict.REAL -> if (hiRes) "Real Hi-Res" else "Real lossless"
    LosslessVerdict.FAKE -> if (hiRes) "Fake Hi-Res" else "Fake lossless"
    LosslessVerdict.DOUBTFUL -> "Doubtful"
    LosslessVerdict.LOSSY -> "Lossy format"
    LosslessVerdict.UNKNOWN -> "Not judged"
}

/** Rows for every song that has a (still valid) verdict, sorted by name. Songs that were never checked are left out. */
fun buildCheckReportRows(songs: List<Song>, verdicts: Map<String, StoredVerdict>): List<CheckReportRow> =
    songs.mapNotNull { song ->
        val verdict = verdicts.verdictOf(song) ?: return@mapNotNull null
        CheckReportRow(
            song = displaySongName(song.title, song.artist),
            extension = songExtension(song),
            verdict = verdictLabel(verdict, isHiResSong(song)),
            // verdictOf() already dropped results for replaced files, so the stored cutoff belongs to this file.
            cutoffHz = verdicts[song.id]?.cutoffHz ?: 0
        )
    }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.song })

/** Every song name, one per line ("Artist - Title"), sorted A-Z. Blank titles are skipped. */
fun buildSongNameList(songs: List<Song>): String =
    songs.asSequence()
        .filter { it.title.isNotBlank() }
        .map { displaySongName(it.title, it.artist) }
        .sortedWith(String.CASE_INSENSITIVE_ORDER)
        .joinToString(separator = "\n", postfix = "\n")

/** Suggested file name for the save dialog, e.g. "beatraxus_lossless_report_2026-11-30.csv". */
fun reportFileName(prefix: String, extension: String, now: LocalDateTime = LocalDateTime.now()): String =
    "${prefix}_${now.format(DateTimeFormatter.ISO_LOCAL_DATE)}.$extension"

object LibraryExport {
    private const val UTF8_BOM = "﻿"

    /** Writes the check report to [uri]. CSV gets a BOM so Excel shows non-English song names correctly. */
    suspend fun writeCheckReport(
        context: Context,
        uri: Uri,
        format: ReportFormat,
        songs: List<Song>,
        verdicts: Map<String, StoredVerdict>
    ): Int = withContext(Dispatchers.IO) {
        val rows = buildCheckReportRows(songs, verdicts)
        val body = when (format) {
            ReportFormat.CSV -> UTF8_BOM + buildCheckReportCsv(rows)
            ReportFormat.TEXT -> buildCheckReportText(
                rows,
                LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
            )
        }
        writeText(context, uri, body)
        rows.size
    }

    /** Writes every song name, one per line, to [uri]. Returns how many songs were written. */
    suspend fun writeSongNames(context: Context, uri: Uri, songs: List<Song>): Int = withContext(Dispatchers.IO) {
        val text = buildSongNameList(songs)
        writeText(context, uri, text)
        songs.count { it.title.isNotBlank() }
    }

    private fun writeText(context: Context, uri: Uri, text: String) {
        // "wt" truncates, so re-saving over an existing longer file never leaves old lines behind.
        val stream = context.contentResolver.openOutputStream(uri, "wt")
            ?: throw IOException("Could not open the file for writing")
        stream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
    }
}

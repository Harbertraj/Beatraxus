package com.beatraxus.app.features

import java.util.Locale

/*
 * Pure text formatting for the exports in LibraryExport.kt. No Android or app types in here,
 * so it is covered by plain JVM unit tests.
 */

enum class ReportFormat(val extension: String, val mimeType: String) {
    CSV("csv", "text/csv"),
    TEXT("txt", "text/plain")
}

/** One line of the check report. [cutoffHz] is 0 when it was not recorded (results saved before the cutoff was kept). */
data class CheckReportRow(
    val song: String,
    val extension: String,
    val verdict: String,
    val cutoffHz: Int
)

private val UNKNOWN_ARTISTS = setOf("", "<unknown>", "unknown", "unknown artist")

/** "Artist - Title", or just the title when the artist is not known. */
fun displaySongName(title: String, artist: String): String {
    val t = title.trim()
    val a = artist.trim()
    return if (a.lowercase(Locale.ROOT) in UNKNOWN_ARTISTS) t else "$a - $t"
}

/** "21.5", or "" when the cutoff is unknown. Always uses a dot, so the file reads the same on every phone locale. */
fun formatCutoffKhz(cutoffHz: Int): String =
    if (cutoffHz <= 0) "" else String.format(Locale.US, "%.1f", cutoffHz / 1000.0)

/**
 * One CSV cell (RFC 4180 quoting). Cells that start with = + - @ get a leading apostrophe so a spreadsheet never
 * runs a song title as a formula.
 */
internal fun csvCell(raw: String): String {
    val safe = if (raw.isNotEmpty() && raw[0] in "=+-@\t\r") "'$raw" else raw
    val needsQuotes = safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
    return if (needsQuotes) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
}

fun buildCheckReportCsv(rows: List<CheckReportRow>): String = buildString {
    append("Song,Extension,Verdict,Cutoff (kHz)\r\n")
    for (r in rows) {
        append(csvCell(r.song)).append(',')
            .append(csvCell(r.extension)).append(',')
            .append(csvCell(r.verdict)).append(',')
            .append(formatCutoffKhz(r.cutoffHz)).append("\r\n")
    }
}

fun buildCheckReportText(rows: List<CheckReportRow>, createdAt: String): String = buildString {
    append("Beatraxus lossless audio check report\n")
    append("Created: ").append(createdAt).append('\n')
    append("Songs in report: ").append(rows.size).append("\n\n")
    append("Summary\n")
    rows.groupingBy { it.verdict }.eachCount()
        .toList()
        .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })
        .forEach { (verdict, n) -> append("  ").append(verdict).append(": ").append(n).append('\n') }
    append("\nSong | Extension | Verdict | Cutoff\n")
    append("-".repeat(48)).append('\n')
    for (r in rows) {
        val cutoff = formatCutoffKhz(r.cutoffHz).let { if (it.isEmpty()) "n/a" else "$it kHz" }
        append(r.song).append(" | ").append(r.extension).append(" | ")
            .append(r.verdict).append(" | ").append(cutoff).append('\n')
    }
}

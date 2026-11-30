package com.beatraxus.app.features

import org.junit.Assert.assertEquals
import org.junit.Test

class CheckReportFormatTest {

    private val rows = listOf(
        CheckReportRow("Adele - Hello", "FLAC", "Real lossless", 21_500),
        CheckReportRow("Queen - Bohemian Rhapsody", "WAV", "Fake lossless", 16_000),
        CheckReportRow("Old Song", "FLAC", "Real lossless", 0)
    )

    @Test
    fun `csv has the four columns, CRLF lines and a blank cutoff when unknown`() {
        val csv = buildCheckReportCsv(rows)
        assertEquals(
            "Song,Extension,Verdict,Cutoff (kHz)\r\n" +
                "Adele - Hello,FLAC,Real lossless,21.5\r\n" +
                "Queen - Bohemian Rhapsody,WAV,Fake lossless,16.0\r\n" +
                "Old Song,FLAC,Real lossless,\r\n",
            csv
        )
    }

    @Test
    fun `csv quotes commas, quotes and line breaks`() {
        assertEquals("\"Hello, World\"", csvCell("Hello, World"))
        assertEquals("\"She said \"\"hi\"\"\"", csvCell("She said \"hi\""))
        assertEquals("\"two\nlines\"", csvCell("two\nlines"))
        assertEquals("plain", csvCell("plain"))
    }

    @Test
    fun `csv never lets a song title run as a spreadsheet formula`() {
        assertEquals("'=1+1", csvCell("=1+1"))
        assertEquals("'+44 rock", csvCell("+44 rock"))
        assertEquals("'@home", csvCell("@home"))
        assertEquals("'-1", csvCell("-1"))
        assertEquals("Mr. Blue Sky", csvCell("Mr. Blue Sky"))
    }

    @Test
    fun `cutoff is written in kHz with a dot whatever the phone language`() {
        val before = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.GERMANY)
            assertEquals("21.5", formatCutoffKhz(21_500))
            assertEquals("22.1", formatCutoffKhz(22_050))
        } finally {
            java.util.Locale.setDefault(before)
        }
        assertEquals("", formatCutoffKhz(0))
        assertEquals("", formatCutoffKhz(-5))
    }

    @Test
    fun `text report has a summary and one line per song`() {
        val text = buildCheckReportText(rows, "2026-11-30 22:30")
        val lines = text.lines()
        assertEquals("Beatraxus lossless audio check report", lines[0])
        assertEquals("Created: 2026-11-30 22:30", lines[1])
        assertEquals("Songs in report: 3", lines[2])
        assertEquals("  Real lossless: 2", lines[5])
        assertEquals("  Fake lossless: 1", lines[6])
        assertEquals(
            listOf(
                "Adele - Hello | FLAC | Real lossless | 21.5 kHz",
                "Queen - Bohemian Rhapsody | WAV | Fake lossless | 16.0 kHz",
                "Old Song | FLAC | Real lossless | n/a"
            ),
            lines.filter { " | " in it && !it.startsWith("Song |") }
        )
    }

    @Test
    fun `song name drops an unknown artist`() {
        assertEquals("Adele - Hello", displaySongName("Hello", "Adele"))
        assertEquals("Hello", displaySongName("Hello", "<unknown>"))
        assertEquals("Hello", displaySongName(" Hello ", "  "))
        assertEquals("Hello", displaySongName("Hello", "Unknown Artist"))
    }
}

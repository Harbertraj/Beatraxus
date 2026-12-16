package com.beatraxus.app.xray

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TitleParserTest {
    private fun p(name: String) = TitleParser.parse(name)

    @Test fun releaseNameWithGroupCodecAndAudioIsCleaned() {
        val r = p("Dune.Part.Two.2024.2160p.WEB-DL.DDP5.1.Atmos.H.265-FLUX.mkv")
        assertEquals("Dune Part Two", r.query)
        assertEquals(2024, r.year)
        assertEquals(MediaKind.MOVIE, r.kind)
    }

    @Test fun bracketedReleaseTagsAndSiteTagsAreRemoved() {
        val r = p("www.TamilMV.fyi - Mookuthi Amman 2 (2025) [1080p HQ HDRip - x264 - AAC - 2.4GB].mkv")
        assertEquals("Mookuthi Amman 2", r.query)
        assertEquals(2025, r.year)
    }

    @Test fun regionalTitleWithSubtitleKeepsWholeTitleAndLanguageHint() {
        val r = p("Mookuthi.Amman.2.Maha.Sakthi.2025.Tamil.1080p.WEB-DL.x264.mkv")
        assertEquals("Mookuthi Amman 2 Maha Sakthi", r.query)
        assertEquals(2025, r.year)
        assertTrue("ta" in r.languageHints)
    }

    @Test fun trailingLanguageWordsWithoutYearAreNotPartOfTheTitle() {
        val r = p("Vikram Vedha Hindi 720p HDRip.mp4")
        assertEquals("Vikram Vedha", r.query)
        assertTrue("hi" in r.languageHints)
    }

    @Test fun titleStartingWithLanguageWordSurvives() {
        assertEquals("Hindi Medium", p("Hindi Medium 2017 1080p BluRay.mkv").query)
    }

    @Test fun yearThatIsPartOfTheTitleIsKept() {
        val a = p("Blade Runner 2049 2017 1080p BluRay x264.mkv")
        assertEquals("Blade Runner 2049", a.query); assertEquals(2017, a.year)
        val b = p("Blade Runner 2049 1080p BluRay.mkv")
        assertEquals("Blade Runner 2049", b.query); assertNull(b.year)
        val c = p("1917.2019.1080p.BluRay.mkv")
        assertEquals("1917", c.query); assertEquals(2019, c.year)
        val d = p("2012 (2009) 720p.mkv")
        assertEquals("2012", d.query); assertEquals(2009, d.year)
    }

    @Test fun ambiguousWordsOnlyEndTheTitleAfterAYear() {
        assertEquals("The Cam Girl", p("The Cam Girl 2018 1080p.mkv").query)
        assertEquals("The Cam Girl", p("The Cam Girl.mkv").query)
    }

    @Test fun seriesEpisodeMarkersAreDetected() {
        val a = p("Breaking.Bad.S05E14.Ozymandias.1080p.BluRay.x265.mkv")
        assertEquals("Breaking Bad", a.query); assertEquals(MediaKind.TV, a.kind)
        assertEquals(5, a.season); assertEquals(14, a.episode)
        val b = p("The Family Man 2x03 720p.mkv")
        assertEquals("The Family Man", b.query); assertEquals(2, b.season); assertEquals(3, b.episode)
        val c = p("Sacred Games Season 2 Episode 4 WEBRip.mkv")
        assertEquals("Sacred Games", c.query); assertEquals(2, c.season); assertEquals(4, c.episode)
    }

    @Test fun cameraAndGenericFileNamesAreUnsupported() {
        assertTrue(TitleParser.isUnsupported(p("IMG_20250101_120000.mp4")))
        assertTrue(TitleParser.isUnsupported(p("VID_0042.mp4")))
        assertTrue(TitleParser.isUnsupported(p("1234567.mp4")))
        assertTrue(TitleParser.isUnsupported(p(".mkv")))
        assertFalse(TitleParser.isUnsupported(p("2012.mkv")))
        assertFalse(TitleParser.isUnsupported(p("Jawan 2023.mkv")))
    }

    @Test fun normalizeHandlesPunctuationDiacriticsAndNumerals() {
        assertEquals("amelie", TitleParser.normalize("Amélie"))
        assertEquals("rocky 2", TitleParser.normalize("Rocky II"))
        assertEquals("fast and furious", TitleParser.normalize("Fast & Furious"))
        assertEquals("avengers 2", TitleParser.normalize("The Avengers: Part 2"))
        assertEquals("matrix", TitleParser.normalize("The Matrix"))
    }

    @Test fun variantsCoverSubtitleSplitsAndAreBounded() {
        val v = TitleParser.variants("Mookuthi Amman 2 Maha Sakthi")
        assertEquals("Mookuthi Amman 2 Maha Sakthi", v.first())
        assertTrue("Mookuthi Amman 2" in v)
        assertTrue("Maha Sakthi" in v)
        assertTrue(v.size <= 6)
        assertEquals(listOf("Jawan"), TitleParser.variants("Jawan"))
    }
}

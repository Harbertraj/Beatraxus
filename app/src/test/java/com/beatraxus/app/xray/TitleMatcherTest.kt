package com.beatraxus.app.xray

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TitleMatcherTest {
    private fun cand(id: Long, title: String, year: Int?, lang: String = "en", orig: String = title, aliases: List<String> = emptyList(), kind: MediaKind = MediaKind.MOVIE) =
        TmdbCandidate(id, kind, title, orig, lang, year, 10.0, aliases)

    private fun parsed(name: String) = TitleParser.parse(name)

    @Test fun exactTitleAndYearIsAccepted() {
        val d = TitleMatcher.decide(parsed("Jawan 2023 1080p.mkv"), listOf(cand(1, "Jawan", 2023, "hi")))
        assertTrue(d is TitleMatcher.Decision.Accepted)
    }

    @Test fun aliasMatchesAnyOfTheThreeKnownNames() {
        val movie = cand(7, "Mookuthi Amman 2", 2025, "ta", aliases = listOf("Maha Sakthi", "Mookuthi Amman 2 Maha Sakthi"))
        for (name in listOf("Mookuthi Amman 2 2025.mkv", "Maha Sakthi 2025.mkv", "Mookuthi Amman 2 Maha Sakthi 2025 Tamil.mkv")) {
            val d = TitleMatcher.decide(parsed(name), listOf(movie))
            assertTrue("$name should match", d is TitleMatcher.Decision.Accepted)
        }
    }

    @Test fun combinedFileNameMatchesTheShorterTmdbTitleViaVariants() {
        val movie = cand(7, "Mookuthi Amman 2", 2025, "ta")
        val d = TitleMatcher.decide(parsed("Mookuthi Amman 2 Maha Sakthi 2025.mkv"), listOf(movie))
        assertTrue(d is TitleMatcher.Decision.Accepted)
    }

    @Test fun similarButUnrelatedTitleIsRejected() {
        val d = TitleMatcher.decide(parsed("Avatar 2009.mkv"), listOf(cand(2, "Avatar: The Way of Water", 2022), cand(3, "The Last Airbender", 2010)))
        assertTrue(d is TitleMatcher.Decision.Rejected)
    }

    @Test fun yearMismatchOfMoreThanOneYearLowersConfidenceBelowTheThreshold() {
        val d = TitleMatcher.decide(parsed("Dune 1984 720p.mkv"), listOf(cand(4, "Dune", 2021)))
        assertTrue("Dune 2021 must not be chosen for a 1984 file", d is TitleMatcher.Decision.Rejected)
    }

    @Test fun yearOffByOneIsToleratedBecauseOfRegionalReleaseDates() {
        val d = TitleMatcher.decide(parsed("Pushpa 2 2024.mkv"), listOf(cand(5, "Pushpa 2: The Rule", 2025, "te", aliases = listOf("Pushpa 2"))))
        assertTrue(d is TitleMatcher.Decision.Accepted)
    }

    @Test fun sameNameDifferentYearsWithoutAYearIsAmbiguousNotAGuess() {
        val d = TitleMatcher.decide(parsed("Dune 1080p.mkv"), listOf(cand(4, "Dune", 2021), cand(6, "Dune", 1984)))
        assertTrue(d is TitleMatcher.Decision.Ambiguous)
    }

    @Test fun yearInTheFileNameDisambiguatesRemakes() {
        val d = TitleMatcher.decide(parsed("Dune 1984 1080p.mkv"), listOf(cand(4, "Dune", 2021), cand(6, "Dune", 1984)))
        assertEquals(6L, (d as TitleMatcher.Decision.Accepted).best.candidate.id)
    }

    @Test fun originalLanguageHintBreaksTiesInFavourOfTheRightFilm() {
        val tamil = cand(10, "Vikram", 2022, "ta")
        val hindi = cand(11, "Vikram", 2022, "hi")
        val s1 = TitleMatcher.score(parsed("Vikram 2022 Tamil 1080p.mkv"), listOf("Vikram"), tamil)
        val s2 = TitleMatcher.score(parsed("Vikram 2022 Tamil 1080p.mkv"), listOf("Vikram"), hindi)
        assertTrue(s1.raw > s2.raw)
    }

    @Test fun seriesFileNameDoesNotMatchAMovieOfTheSameName() {
        val p = parsed("Dark.S01E01.1080p.mkv")
        val movie = TitleMatcher.score(p, listOf("Dark"), cand(20, "Dark", 2017, kind = MediaKind.MOVIE))
        val tv = TitleMatcher.score(p, listOf("Dark"), cand(21, "Dark", 2017, "de", kind = MediaKind.TV))
        assertTrue(tv.confidence > movie.confidence)
    }

    @Test fun regionalOriginalTitleMatchesWhenLocalisedTitleDiffers() {
        val c = cand(30, "Kantara", 2022, "kn", orig = "ಕಾಂತಾರ", aliases = listOf("Kantara: A Legend"))
        assertTrue(TitleMatcher.decide(parsed("Kantara 2022 Kannada.mkv"), listOf(c)) is TitleMatcher.Decision.Accepted)
    }
}

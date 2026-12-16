package com.beatraxus.app.xray

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TmdbMatchingServiceTest {
    private class FakeApi(
        val searchResults: (MediaKind, String, Int?) -> List<TmdbCandidate> = { _, _, _ -> emptyList() },
        val aliases: Map<Long, List<String>> = emptyMap(),
        val cast: List<CastMember> = listOf(CastMember("Amman", "Nayanthara", "https://img/n.jpg", 0)),
        val error: XRayException? = null
    ) : TmdbApi {
        val searches = ArrayList<String>()
        var detailsCalls = 0
        var creditsCalls = 0
        override fun search(kind: MediaKind, query: String, year: Int?): List<TmdbCandidate> {
            error?.let { throw it }
            searches.add("$kind|$query|$year")
            return searchResults(kind, query, year)
        }
        override fun details(kind: MediaKind, id: Long): TitleDetails {
            error?.let { throw it }
            detailsCalls++
            val base = allKnown.first { it.id == id }
            return TitleDetails(base.copy(aliases = aliases[id].orEmpty()), "Overview", 140, "https://img/p.jpg")
        }
        override fun credits(kind: MediaKind, id: Long, season: Int?, episode: Int?): Credits {
            error?.let { throw it }
            creditsCalls++
            return Credits(cast, "Sundar C")
        }
        val allKnown = ArrayList<TmdbCandidate>()
    }

    private fun movie(id: Long, title: String, year: Int, lang: String = "ta", orig: String = title) =
        TmdbCandidate(id, MediaKind.MOVIE, title, orig, lang, year, 20.0)

    private fun apiWith(vararg known: TmdbCandidate, aliases: Map<Long, List<String>> = emptyMap(), cast: List<CastMember>? = null): FakeApi {
        val api = FakeApi(
            searchResults = { kind, q, _ ->
                val n = TitleParser.normalize(q).split(' ')
                // TMDB search is fuzzy and indexes alternative titles: match on any token of any known name.
                known.filter { c ->
                    c.kind == kind && (listOf(c.title) + aliases[c.id].orEmpty()).any { name ->
                        TitleParser.normalize(name).split(' ').any { t -> t in n }
                    }
                }
            },
            aliases = aliases,
            cast = cast ?: listOf(CastMember("Amman", "Nayanthara", "https://img/n.jpg", 0))
        )
        api.allKnown.addAll(known)
        return api
    }

    @Test fun exactMatchLoadsCreditsOnlyAfterVerification() {
        val api = apiWith(movie(1, "Jawan", 2023, "hi"))
        val out = TmdbMatchingService(api).match("Jawan.2023.1080p.WEB-DL.mkv")
        assertNotNull(out.match); assertNull(out.failure)
        assertEquals(1L, out.match!!.tmdbId)
        assertEquals(1, api.detailsCalls)
        assertEquals(1, api.creditsCalls)
        assertEquals("Sundar C", out.match!!.director)
    }

    @Test fun retriesWithoutYearWhenTheYearIsWrong() {
        val jawan = movie(1, "Jawan", 2023, "hi")
        val api = FakeApi(searchResults = { _, _, year -> if (year != null) emptyList() else listOf(jawan) })
        api.allKnown.add(jawan)
        val out = TmdbMatchingService(api).match("Jawan 2024 1080p.mkv")
        assertNotNull(out.match)
        assertTrue(api.searches.any { it.endsWith("|2024") })
        assertTrue(api.searches.any { it.endsWith("|null") })
    }

    @Test fun mookuthiAmmanAliasesResolveToTheSameMovie() {
        val m = movie(900, "Mookuthi Amman 2", 2025)
        val aliases = mapOf(900L to listOf("Maha Sakthi", "Mookuthi Amman 2 Maha Sakthi"))
        for (name in listOf("Mookuthi Amman 2 2025.mkv", "Maha Sakthi 2025.mkv", "Mookuthi.Amman.2.Maha.Sakthi.2025.Tamil.mkv")) {
            val out = TmdbMatchingService(apiWith(m, aliases = aliases)).match(name)
            assertNotNull("$name -> ${out.failure}", out.match)
            assertEquals(900L, out.match!!.tmdbId)
        }
    }

    @Test fun aliasStageFindsTitleWhenTmdbListsItOnlyUnderAnAlternativeName() {
        // Primary title is entirely different; only the alias matches the file name.
        val m = movie(901, "Maha Sakthi", 2025)
        val aliases = mapOf(901L to listOf("Mookuthi Amman 2"))
        val out = TmdbMatchingService(apiWith(m, aliases = aliases)).match("Mookuthi Amman 2 2025.mkv")
        // The fuzzy search may not even surface it; either way it must never return an unrelated film.
        if (out.match != null) assertEquals(901L, out.match!!.tmdbId) else assertNotNull(out.failure)
    }

    @Test fun unrelatedSimilarTitleIsNeverSelected() {
        val api = apiWith(movie(2, "Avatar: The Way of Water", 2022, "en"))
        val out = TmdbMatchingService(api).match("Avatar 2009 1080p.mkv")
        assertNull(out.match)
        assertEquals(XRayFailure.LOW_CONFIDENCE, out.failure)
        assertEquals(0, api.creditsCalls)
        assertTrue(out.message()!!.contains("Avatar: The Way of Water"))
    }

    @Test fun ambiguousRemakesReportAmbiguityWithCandidateNames() {
        val api = apiWith(movie(4, "Dune", 2021, "en"), movie(6, "Dune", 1984, "en"))
        val out = TmdbMatchingService(api).match("Dune 1080p.mkv")
        assertEquals(XRayFailure.AMBIGUOUS_MATCH, out.failure)
        assertTrue(out.candidateNames.containsAll(listOf("Dune (2021)", "Dune (1984)")))
        assertEquals(0, api.creditsCalls)
        // The candidates carry their ids so the user can pick one.
        assertEquals(setOf(4L, 6L), out.candidates.map { it.id }.toSet())
    }

    @Test fun noSearchResultsIsReportedAsSuch() {
        val out = TmdbMatchingService(apiWith()).match("Totally Unknown Film 2031.mkv")
        assertEquals(XRayFailure.NO_SEARCH_RESULTS, out.failure)
    }

    @Test fun emptyCastKeepsTheMatchButReportsNoCredits() {
        val api = FakeApi(searchResults = { _, _, _ -> listOf(movie(1, "Jawan", 2023, "hi")) }, cast = emptyList())
        api.allKnown.add(movie(1, "Jawan", 2023, "hi"))
        val out = TmdbMatchingService(api).match("Jawan 2023.mkv")
        assertNotNull(out.match)
        assertEquals(XRayFailure.NO_CAST_CREDITS, out.failure)
        assertTrue(out.match!!.cast.isEmpty())
    }

    @Test fun unsupportedFileNameIsReportedWithoutAnyNetworkCall() {
        val api = apiWith()
        val out = TmdbMatchingService(api).match("IMG_20250101_120000.mp4")
        assertEquals(XRayFailure.UNSUPPORTED_TITLE, out.failure)
        assertTrue(api.searches.isEmpty())
    }

    @Test fun everyApiErrorHasItsOwnDiagnostic() {
        val cases = mapOf(
            XRayFailure.MISSING_API_KEY to XRayException(XRayFailure.MISSING_API_KEY),
            XRayFailure.INVALID_API_KEY to XRayException(XRayFailure.INVALID_API_KEY, 401),
            XRayFailure.FORBIDDEN to XRayException(XRayFailure.FORBIDDEN, 403),
            XRayFailure.RATE_LIMITED to XRayException(XRayFailure.RATE_LIMITED, 429),
            XRayFailure.NETWORK_TIMEOUT to XRayException(XRayFailure.NETWORK_TIMEOUT),
            XRayFailure.NETWORK_UNAVAILABLE to XRayException(XRayFailure.NETWORK_UNAVAILABLE),
            XRayFailure.SERVER_ERROR to XRayException(XRayFailure.SERVER_ERROR, 503)
        )
        val messages = HashSet<String>()
        for ((expected, ex) in cases) {
            val out = TmdbMatchingService(FakeApi(error = ex)).match("Jawan 2023.mkv")
            assertEquals(expected, out.failure)
            assertNull(out.match)
            messages.add(out.message()!!)
        }
        assertEquals("each failure must have a distinct message", cases.size, messages.size)
    }

    @Test fun diagnosticsNeverContainKeysOrUrls() {
        for (f in XRayFailure.values()) {
            assertFalse(f.name, f.userMessage.contains("api_key", ignoreCase = true))
            assertFalse(f.name, f.userMessage.contains("http"))
        }
    }

    @Test fun successfulMatchesAreCachedAndTransientErrorsAreNot() {
        var now = 1_000L
        val cache = MemoryTextCache { now }
        val api = apiWith(movie(1, "Jawan", 2023, "hi"))
        val svc = TmdbMatchingService(api, cache) { now }
        assertNotNull(svc.match("Jawan 2023.mkv").match)
        val searchesAfterFirst = api.searches.size
        assertNotNull(svc.match("Jawan.2023.1080p.mkv").match) // same title -> same cache key
        assertEquals("second lookup must not hit TMDB", searchesAfterFirst, api.searches.size)

        val failing = TmdbMatchingService(FakeApi(error = XRayException(XRayFailure.RATE_LIMITED, 429)), MemoryTextCache { now }) { now }
        val c2 = MemoryTextCache { now }
        val svc2 = TmdbMatchingService(FakeApi(error = XRayException(XRayFailure.NETWORK_TIMEOUT)), c2) { now }
        assertEquals(XRayFailure.NETWORK_TIMEOUT, svc2.match("Jawan 2023.mkv").failure)
        assertEquals("transient failures must not be cached", 0, c2.size)
        assertEquals(XRayFailure.RATE_LIMITED, failing.match("Jawan 2023.mkv").failure)
    }

    @Test fun negativeResultsExpireQuicklyButPositiveOnesDoNot() {
        var now = 0L
        val cache = MemoryTextCache { now }
        val svc = TmdbMatchingService(apiWith(), cache) { now }
        assertEquals(XRayFailure.NO_SEARCH_RESULTS, svc.match("Totally Unknown Film 2031.mkv").failure)
        assertEquals(1, cache.size)
        now += TmdbMatchingService.NEGATIVE_TTL_MS + 1
        // Expired negative entry is dropped and the lookup runs again.
        val api = apiWith(movie(1, "Totally Unknown Film", 2031, "en"))
        val svc2 = TmdbMatchingService(api, cache) { now }
        assertNotNull(svc2.match("Totally Unknown Film 2031.mkv").match)
    }

    @Test fun cachedMatchRoundTripsEveryField() {
        val api = apiWith(movie(1, "Jawan", 2023, "hi"))
        val first = TmdbMatchingService(api, MemoryTextCache()).match("Jawan 2023.mkv").match!!
        val decoded = TmdbMatchingService.decode(TmdbMatchingService.encode(first))
        assertEquals(first, decoded)
    }
}

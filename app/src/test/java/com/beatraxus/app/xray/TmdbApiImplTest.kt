package com.beatraxus.app.xray

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class TmdbApiImplTest {
    private class Fake(val responses: Map<String, String>) : HttpTransport {
        val paths = ArrayList<String>()
        override fun get(path: String, params: Map<String, String>): String {
            paths.add(path)
            return responses[path] ?: throw XRayException(HttpErrorMapper.map(404), 404)
        }
    }

    @Test fun httpStatusCodesMapToDistinctFailures() {
        assertEquals(XRayFailure.INVALID_API_KEY, HttpErrorMapper.map(401))
        assertEquals(XRayFailure.FORBIDDEN, HttpErrorMapper.map(403))
        assertEquals(XRayFailure.RATE_LIMITED, HttpErrorMapper.map(429))
        assertEquals(XRayFailure.SERVER_ERROR, HttpErrorMapper.map(503))
        assertEquals(XRayFailure.NO_SEARCH_RESULTS, HttpErrorMapper.map(404))
    }

    @Test fun searchParsesMovieAndTvShapes() {
        val api = TmdbApiImpl(Fake(mapOf(
            "search/movie" to """{"results":[{"id":5,"title":"Jawan","original_title":"जवान","original_language":"hi","release_date":"2023-09-07","popularity":55.5}]}""",
            "search/tv" to """{"results":[{"id":9,"name":"Dark","original_name":"Dark","original_language":"de","first_air_date":"2017-12-01","popularity":40}]}"""
        )))
        val m = api.search(MediaKind.MOVIE, "Jawan", 2023).single()
        assertEquals("जवान", m.originalTitle); assertEquals("hi", m.originalLanguage); assertEquals(2023, m.year)
        val t = api.search(MediaKind.TV, "Dark", null).single()
        assertEquals(MediaKind.TV, t.kind); assertEquals(2017, t.year)
    }

    @Test fun emptyOrMissingResultsYieldEmptyList() {
        assertTrue(TmdbApiImpl(Fake(mapOf("search/movie" to """{"results":[]}"""))).search(MediaKind.MOVIE, "x", null).isEmpty())
        assertTrue(TmdbApiImpl(Fake(mapOf("search/movie" to """{}"""))).search(MediaKind.MOVIE, "x", null).isEmpty())
    }

    @Test fun detailsMergesAlternativeTitlesAndTranslationsForMoviesAndSeries() {
        val movie = """{"id":900,"title":"Mookuthi Amman 2","original_title":"Mookuthi Amman 2","original_language":"ta","release_date":"2025-04-01",
            "runtime":148,"overview":"o","poster_path":"/p.jpg",
            "alternative_titles":{"titles":[{"title":"Maha Sakthi","iso_3166_1":"IN"},{"title":"Mookuthi Amman 2 Maha Sakthi"}]},
            "translations":{"translations":[{"iso_639_1":"en","data":{"title":"Mookuthi Amman Two"}},{"iso_639_1":"hi","data":{"title":""}}]}}"""
        val tv = """{"id":9,"name":"Dark","original_name":"Dark","original_language":"de","first_air_date":"2017-12-01","episode_run_time":[55],
            "alternative_titles":{"results":[{"title":"Dark Germany"}]}}"""
        val api = TmdbApiImpl(Fake(mapOf("movie/900" to movie, "tv/9" to tv)))
        val d = api.details(MediaKind.MOVIE, 900)
        assertEquals(148, d.runtimeMinutes)
        assertEquals("https://image.tmdb.org/t/p/w342/p.jpg", d.posterUrl)
        assertTrue(d.candidate.aliases.containsAll(listOf("Maha Sakthi", "Mookuthi Amman 2 Maha Sakthi", "Mookuthi Amman Two")))
        assertTrue("blank translations must be dropped", d.candidate.aliases.none { it.isBlank() })
        val t = api.details(MediaKind.TV, 9)
        assertEquals(55, t.runtimeMinutes); assertTrue("Dark Germany" in t.candidate.aliases)
    }

    @Test fun creditsParseCastDirectorAndOrder() {
        val body = """{"cast":[{"name":"Nayanthara","character":"Amman","profile_path":"/n.jpg","order":0},
            {"name":"No Role","character":"","order":1},{"name":"RJ Balaji","character":"Rajesh","profile_path":null,"order":2}],
            "crew":[{"name":"Sundar C","job":"Director"},{"name":"X","job":"Writer"}]}"""
        val c = TmdbApiImpl(Fake(mapOf("movie/900/credits" to body))).credits(MediaKind.MOVIE, 900, null, null)
        assertEquals(listOf("Amman", "Rajesh"), c.cast.map { it.characterName })
        assertEquals("https://image.tmdb.org/t/p/w185/n.jpg", c.cast[0].profileUrl)
        assertNull(c.cast[1].profileUrl)
        assertEquals("Sundar C", c.director)
    }

    @Test fun emptyCastResponseIsAnEmptyList() {
        val c = TmdbApiImpl(Fake(mapOf("movie/1/credits" to """{"cast":[],"crew":[]}"""))).credits(MediaKind.MOVIE, 1, null, null)
        assertTrue(c.cast.isEmpty()); assertNull(c.director)
    }

    @Test fun tvEpisodeCreditsFallBackToAggregateCredits() {
        val fake = Fake(mapOf("tv/9/aggregate_credits" to """{"cast":[{"name":"Louis Hofmann","roles":[{"character":"Jonas"}],"order":0}]}"""))
        val c = TmdbApiImpl(fake).credits(MediaKind.TV, 9, 1, 2)
        assertEquals("Jonas", c.cast.single().characterName)
        assertEquals(listOf("tv/9/season/1/episode/2/credits", "tv/9/aggregate_credits"), fake.paths)
    }

    @Test fun nonJsonBodyIsAnUnknownFailureNotACrash() {
        try { TmdbApiImpl(Fake(mapOf("search/movie" to "<html>blocked</html>"))).search(MediaKind.MOVIE, "x", null); fail() }
        catch (e: XRayException) { assertEquals(XRayFailure.UNKNOWN, e.failure) }
    }
}

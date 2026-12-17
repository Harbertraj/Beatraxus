package com.beatraxus.app.xray

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Scene titles and the TMDB cast-sheet (person details) path. */
class SceneCastSheetTest {
    // ---- scene titles ----------------------------------------------------------------------------------------------

    @Test fun titleWithoutAnyDetailIsJustTheSceneNumber() {
        assertEquals("Scene 4", SceneTitles.title(4, null, null, emptyList(), null))
        assertEquals("Scene 4", SceneTitles.title(4, "  ", " ", listOf(" "), "  "))
    }

    @Test fun locationBeatsDescriptionBeatsCharactersBeatsEpisodeName() {
        val chars = listOf("Rocky", "Adrian")
        assertEquals("Scene 2 \u00B7 Pet shop", SceneTitles.title(2, "Pet shop", "Rocky visits.", chars, "Pilot"))
        assertEquals("Scene 2 \u00B7 Rocky visits", SceneTitles.title(2, null, "Rocky visits. They talk.", chars, "Pilot"))
        assertEquals("Scene 2 \u00B7 Rocky & Adrian", SceneTitles.title(2, null, null, chars, "Pilot"))
        assertEquals("Scene 2 \u00B7 Pilot", SceneTitles.title(2, null, null, emptyList(), "Pilot"))
    }

    @Test fun characterListIsShortenedAndDeduplicated() {
        assertEquals("Scene 1 \u00B7 Rocky", SceneTitles.title(1, null, null, listOf("Rocky", "rocky"), null))
        assertEquals("Scene 1 \u00B7 Rocky, Adrian +2", SceneTitles.title(1, null, null, listOf("Rocky", "Adrian", "Paulie", "Mickey"), null))
    }

    @Test fun longDetailIsTruncatedWithAnEllipsis() {
        val t = SceneTitles.title(1, "A".repeat(200), null, emptyList(), null)
        assertTrue(t.endsWith("\u2026"))
        assertTrue(t.length <= "Scene 1 \u00B7 ".length + 44)
    }

    // ---- TMDB person details ---------------------------------------------------------------------------------------

    private class Fake(val responses: Map<String, String>) : HttpTransport {
        val paths = ArrayList<String>()
        override fun get(path: String, params: Map<String, String>): String {
            paths.add(path)
            return responses[path] ?: throw XRayException(HttpErrorMapper.map(404), 404)
        }
    }

    private val personBody = """{"id":77,"name":"Nayanthara","biography":"Indian actress.","birthday":"1984-11-18","deathday":null,
        "place_of_birth":"Bengaluru, India","known_for_department":"Acting","profile_path":"/n.jpg",
        "combined_credits":{"cast":[
          {"title":"Jawan","vote_count":900},{"name":"Minor Show","vote_count":3},{"title":"Billa","vote_count":300},
          {"title":"Jawan","vote_count":10},{"title":"Raja Rani","vote_count":500},{"title":"Aramm","vote_count":200},{"title":"Extra","vote_count":1}]}}"""

    @Test fun personDetailsParseFactsPhotoAndTopKnownFor() {
        val p = TmdbApiImpl(Fake(mapOf("person/77" to personBody))).person(77)!!
        assertEquals("Nayanthara", p.name)
        assertEquals("1984-11-18", p.birthday)
        assertNull("null deathday must stay null, not the text \"null\"", p.deathday)
        assertEquals("Bengaluru, India", p.placeOfBirth)
        assertEquals("https://image.tmdb.org/t/p/w342/n.jpg", p.profileUrl)
        assertEquals(listOf("Jawan", "Raja Rani", "Billa", "Aramm"), p.knownFor)
    }

    @Test fun unknownPersonIsNullNotAnError() {
        assertNull(TmdbApiImpl(Fake(emptyMap())).person(5))
        assertNull(TmdbApiImpl(Fake(emptyMap())).person(0))
    }

    @Test fun personSearchAcceptsOnlyAnExactNameMatch() {
        val body = """{"results":[{"id":1,"name":"Nayan Thara"},{"id":77,"name":"nayanthara"}]}"""
        assertEquals(77L, TmdbApiImpl(Fake(mapOf("search/person" to body))).searchPerson("Nayanthara"))
        assertNull(TmdbApiImpl(Fake(mapOf("search/person" to """{"results":[{"id":1,"name":"Nayan Thara"}]}"""))).searchPerson("Nayanthara"))
    }

    @Test fun episodeTitleReadsTheEpisodeName() {
        val api = TmdbApiImpl(Fake(mapOf("tv/9/season/1/episode/2" to """{"name":"Lies"}""")))
        assertEquals("Lies", api.episodeTitle(9, 1, 2))
        assertNull(api.episodeTitle(9, 1, 3))
    }

    @Test fun creditsKeepTheTmdbPersonId() {
        val body = """{"cast":[{"id":77,"name":"Nayanthara","character":"Amman","order":0}]}"""
        val cast = TmdbApiImpl(Fake(mapOf("movie/1/credits" to body))).credits(MediaKind.MOVIE, 1, null, null).cast
        assertEquals(77L, cast.single().personId)
    }

    // ---- caching and codec -----------------------------------------------------------------------------------------

    private class MemoryCache : TextCache {
        val map = HashMap<String, String>()
        override fun get(key: String, maxAgeMs: Long, allowStale: Boolean): String? = map[key]
        override fun put(key: String, value: String) { map[key] = value }
        override fun remove(key: String) { map.remove(key) }
    }

    private class PersonApi : TmdbApi {
        var personCalls = 0
        var searchCalls = 0
        override fun search(kind: MediaKind, query: String, year: Int?) = emptyList<TmdbCandidate>()
        override fun details(kind: MediaKind, id: Long): TitleDetails = throw XRayException(XRayFailure.UNKNOWN)
        override fun credits(kind: MediaKind, id: Long, season: Int?, episode: Int?) = Credits(emptyList(), null)
        override fun person(id: Long): PersonDetails? {
            personCalls++
            return PersonDetails(id, "Name $id", "Bio", "1990-01-02", null, "Chennai", "Acting", listOf("A", "B"), null)
        }
        override fun searchPerson(name: String): Long? { searchCalls++; return if (name == "Known Actor") 5L else null }
    }

    @Test fun personDetailsAreCachedAndUseTheKnownIdWithoutSearching() {
        val api = PersonApi()
        val service = TmdbMatchingService(api, MemoryCache())
        assertEquals("Name 42", service.personDetails("Anyone", 42)!!.name)
        assertEquals("Name 42", service.personDetails("Anyone", 42)!!.name)
        assertEquals("second lookup must come from the cache", 1, api.personCalls)
        assertEquals("a known id must not trigger a name search", 0, api.searchCalls)
    }

    @Test fun personWithoutIdIsFoundByExactNameOrNotAtAll() {
        val api = PersonApi()
        val service = TmdbMatchingService(api, MemoryCache())
        assertEquals("Name 5", service.personDetails("Known Actor", 0)!!.name)
        assertNull(service.personDetails("Somebody Else", 0))
    }

    @Test fun personDetailsSurviveTheCacheCodec() {
        val p = PersonDetails(9, "X", "Bio", "1990-01-02", "2020-03-04", "Place", "Directing", listOf("A", "B"), "https://i/x.jpg")
        assertEquals(p, TmdbMatchingService.decodePerson(TmdbMatchingService.encodePerson(p).toString()))
        assertNull(TmdbMatchingService.decodePerson("not json"))
    }

    @Test fun matchCodecKeepsPersonIdsAndEpisodeTitle() {
        val m = XRayMatch(
            tmdbId = 9, kind = MediaKind.TV, title = "Dark", originalTitle = "Dark", originalLanguage = "de", year = 2017,
            overview = null, runtimeMinutes = 55, posterUrl = null, director = null, aliases = emptyList(),
            cast = listOf(CastMember("Jonas", "Louis Hofmann", null, 0, 1234L)), confidence = 1.0,
            season = 1, episode = 2, episodeTitle = "Lies"
        )
        val back = TmdbMatchingService.decode(TmdbMatchingService.encode(m))
        assertEquals("Lies", back.episodeTitle)
        assertEquals(1234L, back.cast.single().personId)
        assertNotNull(back)
    }
}

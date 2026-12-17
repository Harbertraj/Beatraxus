package com.beatraxus.app.xray

import org.json.JSONArray
import org.json.JSONObject

/** Minimal HTTP seam. Implementations add the API key themselves so nothing above this layer ever sees it. */
interface HttpTransport {
    /** GET https://api.themoviedb.org/3/[path]; returns the body or throws [XRayException]. */
    fun get(path: String, params: Map<String, String> = emptyMap()): String
}

object HttpErrorMapper {
    fun map(code: Int): XRayFailure = when {
        code == 401 -> XRayFailure.INVALID_API_KEY
        code == 403 -> XRayFailure.FORBIDDEN
        code == 404 -> XRayFailure.NO_SEARCH_RESULTS
        code == 429 -> XRayFailure.RATE_LIMITED
        code in 500..599 -> XRayFailure.SERVER_ERROR
        else -> XRayFailure.UNKNOWN
    }
}

interface TmdbApi {
    fun search(kind: MediaKind, query: String, year: Int?): List<TmdbCandidate>
    fun details(kind: MediaKind, id: Long): TitleDetails
    fun credits(kind: MediaKind, id: Long, season: Int?, episode: Int?): Credits

    /** Cast-sheet details for one TMDB person; null when TMDB has no such person. */
    fun person(id: Long): PersonDetails? = null

    /** TMDB id of the person whose name matches [name] exactly (ignoring case), or null. A near match is never guessed. */
    fun searchPerson(name: String): Long? = null

    /** TMDB name of one episode of a series, or null. */
    fun episodeTitle(id: Long, season: Int, episode: Int): String? = null
}

class TmdbApiImpl(private val http: HttpTransport) : TmdbApi {
    private fun path(kind: MediaKind) = if (kind == MediaKind.MOVIE) "movie" else "tv"

    override fun search(kind: MediaKind, query: String, year: Int?): List<TmdbCandidate> {
        val params = linkedMapOf("query" to query, "include_adult" to "false")
        if (year != null) params[if (kind == MediaKind.MOVIE) "year" else "first_air_date_year"] = year.toString()
        val results = obj(http.get("search/" + path(kind), params)).optJSONArray("results") ?: return emptyList()
        val out = ArrayList<TmdbCandidate>(results.length())
        for (i in 0 until results.length()) results.optJSONObject(i)?.let { candidate(kind, it)?.let(out::add) }
        return out
    }

    override fun details(kind: MediaKind, id: Long): TitleDetails {
        val o = obj(http.get("${path(kind)}/$id", mapOf("append_to_response" to "alternative_titles,translations")))
        val base = candidate(kind, o) ?: throw XRayException(XRayFailure.NO_SEARCH_RESULTS)
        val aliases = linkedSetOf<String>()
        val alt = o.optJSONObject("alternative_titles")
        (alt?.optJSONArray("titles") ?: alt?.optJSONArray("results"))?.let { arr ->
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.optString("title")?.let { t -> text(t)?.let(aliases::add) }
        }
        o.optJSONObject("translations")?.optJSONArray("translations")?.let { arr ->
            for (i in 0 until arr.length()) {
                val data = arr.optJSONObject(i)?.optJSONObject("data") ?: continue
                text(data.optString("title"))?.let(aliases::add)
                text(data.optString("name"))?.let(aliases::add)
            }
        }
        val runtime = if (kind == MediaKind.MOVIE) o.optInt("runtime", 0)
        else o.optJSONArray("episode_run_time")?.optInt(0, 0) ?: 0
        return TitleDetails(
            candidate = base.copy(aliases = aliases.filter { it != base.title && it != base.originalTitle }),
            overview = text(o.optString("overview")),
            runtimeMinutes = runtime.takeIf { it > 0 },
            posterUrl = text(o.optString("poster_path"))?.let { "https://image.tmdb.org/t/p/w342$it" }
        )
    }

    override fun credits(kind: MediaKind, id: Long, season: Int?, episode: Int?): Credits {
        val body = when {
            kind == MediaKind.MOVIE -> http.get("movie/$id/credits")
            season != null && episode != null -> try {
                http.get("tv/$id/season/$season/episode/$episode/credits")
            } catch (e: XRayException) {
                if (e.failure == XRayFailure.NO_SEARCH_RESULTS) http.get("tv/$id/aggregate_credits") else throw e
            }
            else -> http.get("tv/$id/aggregate_credits")
        }
        val o = obj(body)
        val cast = ArrayList<CastMember>()
        fun addAll(arr: JSONArray?) {
            if (arr == null) return
            for (i in 0 until arr.length()) {
                val p = arr.optJSONObject(i) ?: continue
                val actor = text(p.optString("name")) ?: continue
                val character = text(p.optString("character"))
                    ?: text(p.optJSONArray("roles")?.optJSONObject(0)?.optString("character")) ?: continue
                cast.add(
                    CastMember(
                        character, actor, text(p.optString("profile_path"))?.let { "https://image.tmdb.org/t/p/w185$it" },
                        p.optInt("order", cast.size), p.optLong("id", 0L)
                    )
                )
            }
        }
        addAll(o.optJSONArray("cast"))
        addAll(o.optJSONArray("guest_stars"))
        val director = o.optJSONArray("crew")?.let { crew ->
            (0 until crew.length()).mapNotNull { crew.optJSONObject(it) }
                .firstOrNull { it.optString("job") == "Director" }?.let { text(it.optString("name")) }
        }
        return Credits(cast.distinctBy { it.characterName.lowercase() + "|" + it.actorName.lowercase() }.sortedBy { it.order }, director)
    }

    override fun person(id: Long): PersonDetails? {
        if (id <= 0L) return null
        val o = try {
            obj(http.get("person/$id", mapOf("append_to_response" to "combined_credits")))
        } catch (e: XRayException) {
            if (e.failure == XRayFailure.NO_SEARCH_RESULTS) return null else throw e
        }
        val name = text(o.optString("name")) ?: return null
        // Best-known credits: the titles with the most TMDB votes, each title once.
        val credits = o.optJSONObject("combined_credits")?.optJSONArray("cast")
        val known = ArrayList<Pair<String, Int>>()
        if (credits != null) for (i in 0 until credits.length()) {
            val c = credits.optJSONObject(i) ?: continue
            val title = text(c.optString("title")) ?: text(c.optString("name")) ?: continue
            known.add(title to c.optInt("vote_count", 0))
        }
        return PersonDetails(
            personId = id, name = name,
            biography = text(o.optString("biography")),
            birthday = text(o.optString("birthday")),
            deathday = text(o.optString("deathday")),
            placeOfBirth = text(o.optString("place_of_birth")),
            knownForDepartment = text(o.optString("known_for_department")),
            knownFor = known.sortedByDescending { it.second }.map { it.first }.distinct().take(MAX_KNOWN_FOR),
            profileUrl = text(o.optString("profile_path"))?.let { "https://image.tmdb.org/t/p/w342$it" }
        )
    }

    override fun searchPerson(name: String): Long? {
        val wanted = name.trim()
        if (wanted.isEmpty()) return null
        val results = obj(http.get("search/person", mapOf("query" to wanted, "include_adult" to "false"))).optJSONArray("results")
            ?: return null
        for (i in 0 until results.length()) {
            val p = results.optJSONObject(i) ?: continue
            if (text(p.optString("name"))?.equals(wanted, ignoreCase = true) == true) {
                return p.optLong("id", 0L).takeIf { it > 0L }
            }
        }
        return null
    }

    override fun episodeTitle(id: Long, season: Int, episode: Int): String? = try {
        text(obj(http.get("tv/$id/season/$season/episode/$episode")).optString("name"))
    } catch (e: XRayException) {
        if (e.failure == XRayFailure.NO_SEARCH_RESULTS) null else throw e
    }

    private fun candidate(kind: MediaKind, o: JSONObject): TmdbCandidate? {
        val id = o.optLong("id", 0L)
        if (id <= 0L) return null
        val movie = kind == MediaKind.MOVIE
        val title = text(o.optString(if (movie) "title" else "name")) ?: return null
        val date = o.optString(if (movie) "release_date" else "first_air_date")
        return TmdbCandidate(
            id = id, kind = kind, title = title,
            originalTitle = text(o.optString(if (movie) "original_title" else "original_name")) ?: title,
            originalLanguage = text(o.optString("original_language")) ?: "",
            year = date.take(4).toIntOrNull(), popularity = o.optDouble("popularity", 0.0)
        )
    }

    private fun obj(body: String): JSONObject = try { JSONObject(body) } catch (e: Exception) { throw XRayException(XRayFailure.UNKNOWN) }
    private fun text(v: String?): String? = v?.trim()?.takeIf { it.isNotEmpty() && it != "null" }

    private companion object {
        const val MAX_KNOWN_FOR = 4
    }
}

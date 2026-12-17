package com.beatraxus.app.xray

import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CancellationException

/** Small text cache seam (disk in the app, in-memory in tests). */
interface TextCache {
    /** Returns the stored text if present and younger than [maxAgeMs]; with [allowStale] the age is ignored. */
    fun get(key: String, maxAgeMs: Long, allowStale: Boolean = false): String?
    fun put(key: String, value: String)
    fun remove(key: String)
}

/**
 * Multi-stage title identification:
 * 1. parse + clean the file name, 2. search with year, 3. retry without year, 4. retry with title variants
 * (subtitle split/aliases), 5. fetch alternative + translated titles for the closest candidates and re-score,
 * 6. verify the winner against its full alias list, 7. only then fetch credits.
 * It never accepts a candidate below [TitleMatcher.ACCEPT_THRESHOLD] and never picks between near-equal titles.
 */
class TmdbMatchingService(
    private val api: TmdbApi,
    private val cache: TextCache? = null,
    private val nowMs: () -> Long = { System.currentTimeMillis() }
) {
    private fun cacheKey(parsed: ParsedTitle) =
        "match2|" + TitleParser.normalize(parsed.query) + "|" + (parsed.year ?: "") + "|" + parsed.kind +
            "|" + (parsed.season ?: "") + "|" + (parsed.episode ?: "")

    /** [refresh] ignores (and replaces) the saved result, so "search again" really asks TMDB again. */
    fun match(rawName: String, refresh: Boolean = false): MatchOutcome {
        val parsed = TitleParser.parse(rawName)
        if (TitleParser.isUnsupported(parsed)) return MatchOutcome.failed(XRayFailure.UNSUPPORTED_TITLE)
        val cacheKey = cacheKey(parsed)
        if (refresh) cache?.remove(cacheKey) else readCache(cacheKey)?.let { return it }
        return try {
            val outcome = run(parsed)
            writeCache(cacheKey, outcome)
            outcome
        } catch (e: XRayException) {
            // Transient and configuration failures are never cached.
            MatchOutcome.failed(e.failure)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            MatchOutcome.failed(XRayFailure.UNKNOWN)
        }
    }

    private fun run(parsed: ParsedTitle): MatchOutcome {
        val kinds = listOf(parsed.kind, if (parsed.kind == MediaKind.MOVIE) MediaKind.TV else MediaKind.MOVIE)
        var last: TitleMatcher.Decision? = null
        var anyResults = false
        for (kind in kinds) {
            // A file with an episode marker is a series; a bare name is tried as a movie first, then as a series.
            val effective = parsed.copy(kind = kind)
            val pool = LinkedHashMap<Long, TmdbCandidate>()
            val variants = TitleParser.variants(parsed.query)
            for ((index, q) in variants.withIndex()) {
                val years = if (index == 0 && parsed.year != null) listOf(parsed.year, null) else listOf(null)
                for (y in years) {
                    val found = api.search(kind, q, y)
                    if (found.isNotEmpty()) anyResults = true
                    found.forEach { pool.putIfAbsent(it.id, it) }
                    if (pool.isEmpty()) continue
                    val d = TitleMatcher.decide(effective, pool.values.toList())
                    last = d
                    resolveEarly(d, effective)?.let { return it }
                }
            }
            // Alias stage: fetch alternative/translated titles for the closest candidates and re-score.
            if (pool.isNotEmpty()) {
                val variantsForScore = TitleParser.variants(parsed.query)
                // No minimum name score here: a title TMDB found only through an alternative name looks dissimilar until its
                // aliases are loaded. sortedByDescending is stable, so equal scores keep TMDB's own relevance order.
                val closest = pool.values.sortedByDescending { TitleMatcher.nameScore(variantsForScore, it) }.take(3)
                if (closest.isNotEmpty()) {
                    val enriched = closest.map { api.details(kind, it.id).candidate }
                    val merged = pool.values.map { c -> enriched.firstOrNull { it.id == c.id } ?: c }
                    val d = TitleMatcher.decide(effective, merged)
                    last = d
                    resolveEarly(d, effective)?.let { return it }
                }
            }
        }
        return when (val d = last) {
            is TitleMatcher.Decision.Ambiguous -> MatchOutcome.failed(XRayFailure.AMBIGUOUS_MATCH, d.top.map(::label), d.top.map { it.candidate })
            is TitleMatcher.Decision.Rejected -> if (d.top.isEmpty() && !anyResults) MatchOutcome.failed(XRayFailure.NO_SEARCH_RESULTS)
            else MatchOutcome.failed(XRayFailure.LOW_CONFIDENCE, d.top.map(::label), d.top.map { it.candidate })
            else -> MatchOutcome.failed(if (anyResults) XRayFailure.LOW_CONFIDENCE else XRayFailure.NO_SEARCH_RESULTS)
        }
    }

    /** Accepted -> verified match; Ambiguous -> stop immediately (more searching cannot make it less ambiguous); else keep going. */
    private fun resolveEarly(d: TitleMatcher.Decision, parsed: ParsedTitle): MatchOutcome? = when (d) {
        is TitleMatcher.Decision.Accepted -> verifyAndLoad(d.best, parsed)
        is TitleMatcher.Decision.Ambiguous -> MatchOutcome.failed(XRayFailure.AMBIGUOUS_MATCH, d.top.map(::label), d.top.map { it.candidate })
        is TitleMatcher.Decision.Rejected -> null
    }

    private fun verifyAndLoad(best: TitleMatcher.Scored, parsed: ParsedTitle): MatchOutcome {
        val kind = best.candidate.kind
        // Verification: re-score against the full alias list before spending a credits request.
        val details = api.details(kind, best.candidate.id)
        val verified = TitleMatcher.score(parsed, TitleParser.variants(parsed.query), details.candidate)
        if (verified.confidence < TitleMatcher.ACCEPT_THRESHOLD) {
            return MatchOutcome.failed(XRayFailure.LOW_CONFIDENCE, listOf(label(verified)))
        }
        return load(kind, best.candidate.id, details, parsed, verified.confidence)
    }

    private fun load(kind: MediaKind, id: Long, details: TitleDetails, parsed: ParsedTitle, confidence: Double): MatchOutcome {
        val credits = api.credits(kind, id, parsed.season, parsed.episode)
        val c = details.candidate
        // Best effort: the episode name only decorates scene titles, so a failure here never fails the match.
        val episodeTitle = if (kind == MediaKind.TV && parsed.season != null && parsed.episode != null) {
            try { api.episodeTitle(id, parsed.season, parsed.episode) } catch (e: XRayException) { null }
        } else null
        val match = XRayMatch(
            tmdbId = c.id, kind = kind, title = c.title, originalTitle = c.originalTitle, originalLanguage = c.originalLanguage,
            year = c.year, overview = details.overview, runtimeMinutes = details.runtimeMinutes, posterUrl = details.posterUrl,
            director = credits.director, aliases = c.aliases, cast = credits.cast, confidence = confidence,
            season = parsed.season, episode = parsed.episode, episodeTitle = episodeTitle
        )
        return if (credits.cast.isEmpty()) MatchOutcome(match, XRayFailure.NO_CAST_CREDITS) else MatchOutcome.success(match)
    }

    /**
     * The user picked [id] from the list shown for an ambiguous result. It is loaded without the confidence check (the user's
     * choice is the verification) and saved under the file's normal cache key, so the same file opens with this title next time.
     */
    fun matchChosen(rawName: String, kind: MediaKind, id: Long): MatchOutcome {
        val parsed = TitleParser.parse(rawName)
        return try {
            val outcome = load(kind, id, api.details(kind, id), parsed, 1.0)
            writeCache(cacheKey(parsed), outcome)
            outcome
        } catch (e: XRayException) {
            MatchOutcome.failed(e.failure)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            MatchOutcome.failed(XRayFailure.UNKNOWN)
        }
    }

    /**
     * Cast-sheet details for one person. [knownId] is the TMDB person id from the title's credits when the actor is in them
     * (0 otherwise); without it the person is looked up by exact name only. Returns null when nothing trustworthy is found or
     * TMDB cannot be reached; successful lookups are cached on disk.
     */
    fun personDetails(actorName: String, knownId: Long): PersonDetails? {
        return try {
            val id = knownId.takeIf { it > 0L } ?: api.searchPerson(actorName) ?: return null
            val key = "person1|$id"
            cache?.get(key, PERSON_TTL_MS)?.let { raw -> decodePerson(raw)?.let { return it } }
            val person = api.person(id) ?: return null
            cache?.put(key, encodePerson(person).toString())
            person
        } catch (e: XRayException) {
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    /** Fresh, wider TMDB search for the "search again" option: up to [limit] distinct titles, best name match first. */
    fun searchMore(rawName: String, limit: Int = 10): List<TmdbCandidate> {
        val parsed = TitleParser.parse(rawName)
        if (TitleParser.isUnsupported(parsed)) return emptyList()
        val variants = TitleParser.variants(parsed.query)
        val pool = LinkedHashMap<Long, TmdbCandidate>()
        try {
            for (kind in listOf(parsed.kind, if (parsed.kind == MediaKind.MOVIE) MediaKind.TV else MediaKind.MOVIE)) {
                for (q in variants) api.search(kind, q, null).forEach { pool.putIfAbsent(it.id, it) }
            }
        } catch (e: XRayException) {
            if (pool.isEmpty()) throw e
        }
        return pool.values.sortedByDescending { TitleMatcher.nameScore(variants, it) }.take(limit)
    }

    private fun label(s: TitleMatcher.Scored) = s.candidate.title + (s.candidate.year?.let { " ($it)" } ?: "")

    // ---- caching -------------------------------------------------------------------------------------------------

    private fun readCache(key: String): MatchOutcome? {
        val c = cache ?: return null
        val raw = c.get(key, MATCH_TTL_MS) ?: return null
        return try {
            val o = JSONObject(raw)
            if (o.optInt("v") != CODEC_VERSION) { c.remove(key); return null }
            if (o.has("failure")) {
                // Negative results expire quickly so a renamed file or newer TMDB data is picked up.
                if (nowMs() - o.optLong("at") > NEGATIVE_TTL_MS) { c.remove(key); return null }
                val f = XRayFailure.valueOf(o.getString("failure"))
                MatchOutcome.failed(f, jsonStrings(o.optJSONArray("names")), decodeCandidates(o.optJSONArray("cands")))
            } else {
                val m = decode(o.getJSONObject("match"))
                MatchOutcome(m, if (m.cast.isEmpty()) XRayFailure.NO_CAST_CREDITS else null)
            }
        } catch (e: Exception) { c.remove(key); null }
    }

    private fun writeCache(key: String, outcome: MatchOutcome) {
        val c = cache ?: return
        val o = JSONObject().put("v", CODEC_VERSION).put("at", nowMs())
        val m = outcome.match
        if (m != null) o.put("match", encode(m))
        else when (outcome.failure) {
            XRayFailure.NO_SEARCH_RESULTS, XRayFailure.LOW_CONFIDENCE, XRayFailure.AMBIGUOUS_MATCH, XRayFailure.UNSUPPORTED_TITLE ->
                o.put("failure", outcome.failure.name).put("names", JSONArray(outcome.candidateNames))
                    .put("cands", JSONArray().also { arr -> outcome.candidates.forEach { arr.put(encodeCandidate(it)) } })
            else -> return
        }
        c.put(key, o.toString())
    }

    private fun encodeCandidate(c: TmdbCandidate) = JSONObject().put("id", c.id).put("kind", c.kind.name).put("title", c.title)
        .put("orig", c.originalTitle).put("lang", c.originalLanguage).put("year", c.year ?: JSONObject.NULL).put("pop", c.popularity)

    private fun decodeCandidates(a: JSONArray?): List<TmdbCandidate> {
        if (a == null) return emptyList()
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { o ->
            TmdbCandidate(
                id = o.optLong("id"), kind = MediaKind.valueOf(o.optString("kind", "MOVIE")), title = o.optString("title"),
                originalTitle = o.optString("orig"), originalLanguage = o.optString("lang"),
                year = if (o.isNull("year")) null else o.optInt("year"), popularity = o.optDouble("pop", 0.0)
            )
        }
    }

    private fun jsonStrings(a: JSONArray?): List<String> = if (a == null) emptyList() else (0 until a.length()).map { a.optString(it) }

    companion object {
        const val CODEC_VERSION = 4
        const val MATCH_TTL_MS = 14L * 24 * 60 * 60 * 1000
        const val PERSON_TTL_MS = 30L * 24 * 60 * 60 * 1000

        fun encodePerson(p: PersonDetails): JSONObject = JSONObject()
            .put("id", p.personId).put("name", p.name).put("bio", p.biography ?: JSONObject.NULL)
            .put("born", p.birthday ?: JSONObject.NULL).put("died", p.deathday ?: JSONObject.NULL)
            .put("place", p.placeOfBirth ?: JSONObject.NULL).put("dept", p.knownForDepartment ?: JSONObject.NULL)
            .put("known", JSONArray(p.knownFor)).put("photo", p.profileUrl ?: JSONObject.NULL)

        fun decodePerson(raw: String): PersonDetails? = try {
            val o = JSONObject(raw)
            fun s(k: String): String? = if (o.isNull(k)) null else o.optString(k).takeIf { it.isNotBlank() }
            val known = o.optJSONArray("known") ?: JSONArray()
            PersonDetails(
                personId = o.optLong("id"), name = o.getString("name"), biography = s("bio"), birthday = s("born"),
                deathday = s("died"), placeOfBirth = s("place"), knownForDepartment = s("dept"),
                knownFor = (0 until known.length()).map { known.optString(it) }.filter { it.isNotBlank() }, profileUrl = s("photo")
            )
        } catch (e: Exception) { null }
        const val NEGATIVE_TTL_MS = 60L * 60 * 1000

        fun encode(m: XRayMatch): JSONObject = JSONObject()
            .put("id", m.tmdbId).put("kind", m.kind.name).put("title", m.title).put("originalTitle", m.originalTitle)
            .put("lang", m.originalLanguage).put("year", m.year ?: JSONObject.NULL).put("overview", m.overview ?: JSONObject.NULL)
            .put("runtime", m.runtimeMinutes ?: JSONObject.NULL).put("poster", m.posterUrl ?: JSONObject.NULL)
            .put("director", m.director ?: JSONObject.NULL).put("aliases", JSONArray(m.aliases)).put("confidence", m.confidence)
            .put("season", m.season ?: JSONObject.NULL).put("episode", m.episode ?: JSONObject.NULL)
            .put("episodeTitle", m.episodeTitle ?: JSONObject.NULL)
            .put("cast", JSONArray().also { arr ->
                m.cast.forEach {
                    arr.put(
                        JSONObject().put("c", it.characterName).put("a", it.actorName).put("p", it.profileUrl ?: JSONObject.NULL)
                            .put("o", it.order).put("i", it.personId)
                    )
                }
            })

        fun decode(o: JSONObject): XRayMatch {
            fun s(k: String): String? = if (o.isNull(k)) null else o.optString(k).takeIf { it.isNotBlank() }
            fun i(k: String): Int? = if (o.isNull(k) || !o.has(k)) null else o.optInt(k)
            val castArr = o.optJSONArray("cast") ?: JSONArray()
            val cast = (0 until castArr.length()).mapNotNull { castArr.optJSONObject(it) }.map {
                CastMember(
                    it.optString("c"), it.optString("a"), if (it.isNull("p")) null else it.optString("p").takeIf { p -> p.isNotBlank() },
                    it.optInt("o"), it.optLong("i", 0L)
                )
            }
            val aliasArr = o.optJSONArray("aliases") ?: JSONArray()
            return XRayMatch(
                tmdbId = o.optLong("id"), kind = MediaKind.valueOf(o.optString("kind", "MOVIE")), title = o.optString("title"),
                originalTitle = o.optString("originalTitle"), originalLanguage = o.optString("lang"), year = i("year"),
                overview = s("overview"), runtimeMinutes = i("runtime"), posterUrl = s("poster"), director = s("director"),
                aliases = (0 until aliasArr.length()).map { aliasArr.optString(it) }, cast = cast,
                confidence = o.optDouble("confidence", 0.0), season = i("season"), episode = i("episode"),
                episodeTitle = s("episodeTitle")
            )
        }
    }
}

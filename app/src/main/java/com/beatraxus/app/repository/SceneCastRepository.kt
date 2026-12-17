package com.beatraxus.app.repository

import android.content.Context
import com.beatraxus.app.xray.InFlight
import com.beatraxus.app.xray.MatchOutcome
import com.beatraxus.app.xray.PersonDetails
import com.beatraxus.app.xray.TmdbCandidate
import com.beatraxus.app.xray.XRayMatch
import com.beatraxus.app.xray.XRayServices
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class SceneCastCredit(val characterName: String, val actorName: String, val profileUrl: String?)
data class SceneCastMatch(val title: String, val year: String?, val credits: List<SceneCastCredit>, val tmdbId: Long = 0L)

/**
 * Identifies the title with TMDB (multi-stage, confidence-scored; see TmdbMatchingService) and returns title-level credits.
 * Credits are NOT per-scene appearances; scene-level data comes only from the scene database.
 */
class SceneCastRepository(context: Context) {
    private val app = context.applicationContext

    init {
        // The previous SharedPreferences cache used a matching strategy that is no longer trusted; drop it once.
        runCatching { app.getSharedPreferences("scene_cast_cache", Context.MODE_PRIVATE).edit().clear().apply() }
    }

    /** Full result with a precise failure reason. Never throws (except cancellation). Blocking work runs on IO. */
    suspend fun identify(rawTitle: String, refresh: Boolean = false): MatchOutcome = withContext(Dispatchers.IO) {
        inFlight.run(rawTitle.trim().lowercase() + if (refresh) "|refresh" else "") {
            XRayServices.matchingService(app).match(rawTitle, refresh)
        }
    }

    /** The user picked one of the titles offered for an ambiguous file name. The choice is remembered for this file name. */
    suspend fun identifyChosen(rawTitle: String, candidate: TmdbCandidate): MatchOutcome = withContext(Dispatchers.IO) {
        XRayServices.matchingService(app).matchChosen(rawTitle, candidate.kind, candidate.id)
    }

    /** "Search again": a fresh, wider TMDB search. Empty when TMDB cannot be reached. */
    suspend fun searchMore(rawTitle: String): List<TmdbCandidate> = withContext(Dispatchers.IO) {
        runCatching { XRayServices.matchingService(app).searchMore(rawTitle) }.getOrDefault(emptyList())
    }

    /** TMDB cast-sheet details for one person (photo, bio, birth, known-for); null when unavailable. Cached on disk. */
    suspend fun personDetails(actorName: String, personId: Long): PersonDetails? = withContext(Dispatchers.IO) {
        XRayServices.matchingService(app).personDetails(actorName, personId)
    }

    /** Backwards-compatible entry point: null unless a verified match with cast credits exists. */
    suspend fun findCast(rawTitle: String): SceneCastMatch? {
        val m = identify(rawTitle).match ?: return null
        if (m.cast.isEmpty()) return null
        return toLegacy(m)
    }

    companion object {
        private val inFlight = InFlight<MatchOutcome>()

        fun toLegacy(m: XRayMatch) = SceneCastMatch(
            m.title, m.year?.toString(),
            m.cast.take(MAX_LEGACY_CREDITS).map { SceneCastCredit(it.characterName, it.actorName, it.profileUrl) }, m.tmdbId
        )
        private const val MAX_LEGACY_CREDITS = 40
    }
}

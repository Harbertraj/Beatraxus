package com.beatraxus.app.repository

import android.content.Context
import com.beatraxus.app.xray.InFlight
import com.beatraxus.app.xray.MatchOutcome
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
    suspend fun identify(rawTitle: String): MatchOutcome = withContext(Dispatchers.IO) {
        inFlight.run(rawTitle.trim().lowercase()) { XRayServices.matchingService(app).match(rawTitle) }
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

package com.beatraxus.app.xray

/**
 * Pure (Android-free) domain models for the X-Ray system. Metadata providers, scene
 * recognition and playback synchronisation all talk through these types so each can be
 * replaced independently.
 */

enum class MediaKind { MOVIE, TV }

/**
 * How strongly a character/actor association is supported.
 *
 * Only [VERIFIED_SCENE] means "this character appears in this scene" and it can only come from
 * scene-level source data. [TRUSTED_CREDIT] means the character/actor pairing is correct for the
 * title (TMDB credit) but says nothing about any particular scene. [INFERRED] and [UNKNOWN] exist
 * so future optional analysers can be shown honestly; nothing in the app produces [INFERRED]
 * automatically today.
 */
enum class Evidence { VERIFIED_SCENE, TRUSTED_CREDIT, INFERRED, UNKNOWN }

data class ParsedTitle(
    val query: String,
    val year: Int?,
    val kind: MediaKind,
    val season: Int?,
    val episode: Int?,
    /** ISO-639-1 codes hinted at by the file name (e.g. "TAM" -> "ta"). Hints only; never required. */
    val languageHints: Set<String>
)

data class TmdbCandidate(
    val id: Long,
    val kind: MediaKind,
    val title: String,
    val originalTitle: String,
    val originalLanguage: String,
    val year: Int?,
    val popularity: Double,
    val aliases: List<String> = emptyList()
) {
    fun allNames(): List<String> = (listOf(title, originalTitle) + aliases).filter { it.isNotBlank() }.distinct()
}

data class CastMember(
    val characterName: String,
    val actorName: String,
    val profileUrl: String?,
    val order: Int,
    /** TMDB person id, or 0 when unknown (older cached matches). Used to open the person's cast-sheet details. */
    val personId: Long = 0L
)

/**
 * TMDB person details shown on the cast sheet. Every field except [personId] and [name] may be missing; nothing here is
 * invented, an empty field is simply not shown.
 */
data class PersonDetails(
    val personId: Long,
    val name: String,
    val biography: String?,
    /** ISO date (yyyy-MM-dd) as TMDB returns it. */
    val birthday: String?,
    val deathday: String?,
    val placeOfBirth: String?,
    val knownForDepartment: String?,
    /** Titles of the person's best-known credits (TMDB combined credits, most voted first). */
    val knownFor: List<String>,
    val profileUrl: String?
)

data class TitleDetails(
    val candidate: TmdbCandidate,
    val overview: String?,
    val runtimeMinutes: Int?,
    val posterUrl: String?
)

data class Credits(val cast: List<CastMember>, val director: String?)

data class SceneCharacter(
    val characterName: String,
    val actorName: String,
    val actorProfileUrl: String?,
    val evidence: Evidence
)

/**
 * One scene. [description] and [location] are only populated when the source dataset supplies
 * them; the app never writes these itself.
 */
data class XRayScene(
    val number: Int,
    val startMs: Long,
    val endMs: Long,
    val characters: List<SceneCharacter>,
    val description: String? = null,
    val location: String? = null,
    val thumbnailPath: String? = null
) {
    val durationMs: Long get() = endMs - startMs
}

data class SceneDatabase(
    val schemaVersion: Int,
    val databaseVersion: String?,
    val tmdbId: Long,
    val title: String,
    val year: String?,
    val aliases: List<String>,
    /** Runtime covered by the scenes (end of the last scene), not necessarily the full file length. */
    val sceneSpanMs: Long,
    val scenes: List<XRayScene>,
    val source: String?,
    val license: String?,
    val attribution: String?,
    val generatedAt: String?
)

/** A fully verified title match with everything the navigator needs. */
data class XRayMatch(
    val tmdbId: Long,
    val kind: MediaKind,
    val title: String,
    val originalTitle: String,
    val originalLanguage: String,
    val year: Int?,
    val overview: String?,
    val runtimeMinutes: Int?,
    val posterUrl: String?,
    val director: String?,
    val aliases: List<String>,
    val cast: List<CastMember>,
    val confidence: Double,
    val season: Int? = null,
    val episode: Int? = null,
    /** TMDB name of the matched episode for series files; null for movies or when TMDB has none. */
    val episodeTitle: String? = null
)

/**
 * Builds the title shown for a scene. TMDB has no per-scene titles, so the text comes only from data that exists:
 * the dataset's location or description, else the scene's verified characters, else the TMDB episode name.
 * The scene number is always kept so scenes stay distinguishable.
 */
object SceneTitles {
    private const val MAX_DETAIL = 44

    fun title(number: Int, location: String?, description: String?, characterNames: List<String>, episodeTitle: String?): String {
        val label = "Scene $number"
        val detail = location?.let { shorten(it) }
            ?: description?.let { shorten(firstSentence(it)) }
            ?: names(characterNames)
            ?: episodeTitle?.let { shorten(it) }
        return if (detail == null) label else "$label \u00B7 $detail"
    }

    private fun names(all: List<String>): String? {
        val n = all.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
        return when (n.size) {
            0 -> null
            1 -> shorten(n[0])
            2 -> shorten("${n[0]} & ${n[1]}")
            else -> shorten("${n[0]}, ${n[1]} +${n.size - 2}")
        }
    }

    private fun firstSentence(s: String): String {
        val t = s.trim()
        val end = t.indexOfFirst { it == '.' || it == '!' || it == '?' }
        return if (end in 1 until t.length - 1) t.substring(0, end) else t.trimEnd('.', '!', '?')
    }

    private fun shorten(s: String): String? {
        val t = s.trim().replace(Regex("\\s+"), " ")
        if (t.isEmpty()) return null
        return if (t.length <= MAX_DETAIL) t else t.take(MAX_DETAIL - 1).trimEnd() + "\u2026"
    }
}

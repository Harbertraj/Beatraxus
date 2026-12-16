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
    val order: Int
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
    val episode: Int? = null
)

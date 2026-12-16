package com.beatraxus.app.xray

/**
 * Precise reasons an X-Ray lookup can fail. Messages are user-visible, so they must never
 * contain URLs, query strings or key material.
 */
enum class XRayFailure(val userMessage: String, val retryable: Boolean) {
    MISSING_API_KEY("This build has no TMDB API key configured. Add your TMDB key to the build secrets and rebuild.", false),
    INVALID_API_KEY("TMDB rejected the API key (HTTP 401). Check that the key is valid and not revoked.", false),
    FORBIDDEN("TMDB refused the request (HTTP 403). The key may lack access or the request was blocked.", false),
    RATE_LIMITED("TMDB is rate limiting requests (HTTP 429). Try again in a minute.", true),
    NETWORK_TIMEOUT("The connection to TMDB timed out. Check your connection and try again.", true),
    NETWORK_UNAVAILABLE("No network connection to TMDB. Previously downloaded data is used when available.", true),
    SERVER_ERROR("TMDB had a server problem. Try again shortly.", true),
    NO_SEARCH_RESULTS("TMDB has no results for this file name. Rename the file to the movie or series title.", false),
    LOW_CONFIDENCE("TMDB returned results, but none matched the title closely enough to be trusted.", false),
    AMBIGUOUS_MATCH("More than one TMDB title matches equally well. Adding the release year to the file name usually fixes this.", false),
    NO_CAST_CREDITS("The title was matched, but TMDB has no cast credits for it.", false),
    DATABASE_UNAVAILABLE("The online scene database could not be reached. Local scene detection is used instead.", true),
    DATABASE_NOT_PUBLISHED("The online scene database has no entry for this title. Local scene detection is used instead.", false),
    DATABASE_INVALID("The online scene data failed its integrity check and was ignored.", false),
    DATABASE_RUNTIME_MISMATCH("The online scene data is for a different cut of this title, so it was not used.", false),
    UNSUPPORTED_TITLE("This file name has no usable title (it looks like a camera or generic file name).", false),
    UNKNOWN("Something unexpected went wrong while matching this title.", true)
}

/** Thrown by the TMDB layer. Deliberately carries no URL so it can never leak the API key. */
class XRayException(val failure: XRayFailure, val httpCode: Int? = null) : Exception(failure.name)

/** Result of a match attempt: exactly one of [match] or [failure] is set. */
data class MatchOutcome(
    val match: XRayMatch?,
    val failure: XRayFailure?,
    /** For [XRayFailure.AMBIGUOUS_MATCH] / [XRayFailure.LOW_CONFIDENCE]: the best candidate names, for display. */
    val candidateNames: List<String> = emptyList(),
    /** The same candidates with their TMDB ids, so the user can pick one when the result is ambiguous. */
    val candidates: List<TmdbCandidate> = emptyList()
) {
    companion object {
        fun success(m: XRayMatch) = MatchOutcome(m, null)
        fun failed(f: XRayFailure, names: List<String> = emptyList(), candidates: List<TmdbCandidate> = emptyList()) =
            MatchOutcome(null, f, names, candidates)
    }

    /** User-facing explanation; includes candidate names for ambiguous results. */
    fun message(): String? {
        val f = failure ?: return null
        if (candidateNames.isNotEmpty() && (f == XRayFailure.AMBIGUOUS_MATCH || f == XRayFailure.LOW_CONFIDENCE)) {
            return f.userMessage + " Closest: " + candidateNames.take(3).joinToString(", ") + "."
        }
        return f.userMessage
    }
}

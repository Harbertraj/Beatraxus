package com.beatraxus.app.xray

import org.json.JSONObject

/** One source of verified scene data. Future sources (user files, other licensed datasets) implement this. */
interface SceneDataSource {
    val id: String
    /** Blocking; throws nothing. Always returns a [SceneLookup]. */
    fun load(tmdbId: Long): SceneLookup
}

sealed class SceneLookup {
    data class Found(val db: SceneDatabase, val fromCache: Boolean, val droppedScenes: Int) : SceneLookup()
    data class Missing(val failure: XRayFailure) : SceneLookup()
}

/** Raw HTTP result for the online database, with conditional-request support. */
data class RemoteResponse(val code: Int, val body: String?, val etag: String?)

interface RemoteFetcher {
    /** Throws java.io.IOException on network problems. [etag] enables `If-None-Match`. */
    fun fetch(url: String, etag: String?): RemoteResponse
}

/**
 * The published `scene-data` branch. Per title:
 *  - fresh cache (< [FRESH_MS]) is used without touching the network;
 *  - otherwise a conditional request (ETag) revalidates it, so unchanged data costs one tiny 304;
 *  - on any network failure the previously downloaded copy is used (offline mode);
 *  - invalid/corrupt data is discarded, never trusted.
 */
class OnlineSceneDataSource(
    private val fetcher: RemoteFetcher,
    private val cache: TextCache,
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val nowMs: () -> Long = { System.currentTimeMillis() }
) : SceneDataSource {
    override val id = "xray-online"

    override fun load(tmdbId: Long): SceneLookup {
        if (tmdbId <= 0L) return SceneLookup.Missing(XRayFailure.DATABASE_NOT_PUBLISHED)
        val key = "scene|$tmdbId"
        val stored = readEntry(cache.get(key, Long.MAX_VALUE, allowStale = true))
        if (stored != null && nowMs() - stored.checkedAt < FRESH_MS) {
            parseStored(stored, tmdbId, fromCache = true)?.let { return it }
        }
        return try {
            val r = fetcher.fetch("$baseUrl/$tmdbId.json", stored?.etag)
            when {
                r.code == 304 && stored != null -> {
                    cache.put(key, writeEntry(stored.copy(checkedAt = nowMs())))
                    parseStored(stored, tmdbId, fromCache = true) ?: SceneLookup.Missing(XRayFailure.DATABASE_INVALID)
                }
                r.code == 404 -> {
                    cache.remove(key)
                    SceneLookup.Missing(XRayFailure.DATABASE_NOT_PUBLISHED)
                }
                r.code in 200..299 && !r.body.isNullOrBlank() -> {
                    val parsed = SceneDatabaseParser.parse(r.body, tmdbId)
                    when (parsed) {
                        is SceneDatabaseParser.Result.Ok -> {
                            cache.put(key, writeEntry(Entry(nowMs(), r.etag, r.body)))
                            SceneLookup.Found(parsed.db, fromCache = false, droppedScenes = parsed.droppedScenes)
                        }
                        is SceneDatabaseParser.Result.Invalid -> {
                            cache.remove(key)
                            SceneLookup.Missing(parsed.failure)
                        }
                    }
                }
                else -> fallback(stored, tmdbId)
            }
        } catch (e: java.io.IOException) {
            fallback(stored, tmdbId)
        }
    }

    private fun fallback(stored: Entry?, tmdbId: Long): SceneLookup =
        (stored?.let { parseStored(it, tmdbId, fromCache = true) }) ?: SceneLookup.Missing(XRayFailure.DATABASE_UNAVAILABLE)

    private fun parseStored(e: Entry, tmdbId: Long, fromCache: Boolean): SceneLookup? =
        when (val p = SceneDatabaseParser.parse(e.body, tmdbId)) {
            is SceneDatabaseParser.Result.Ok -> SceneLookup.Found(p.db, fromCache, p.droppedScenes)
            is SceneDatabaseParser.Result.Invalid -> { cache.remove("scene|$tmdbId"); null }
        }

    private data class Entry(val checkedAt: Long, val etag: String?, val body: String)

    private fun writeEntry(e: Entry): String =
        JSONObject().put("checkedAt", e.checkedAt).put("etag", e.etag ?: JSONObject.NULL).put("body", e.body).toString()

    private fun readEntry(raw: String?): Entry? {
        if (raw == null) return null
        return try {
            val o = JSONObject(raw)
            Entry(o.optLong("checkedAt"), if (o.isNull("etag")) null else o.optString("etag"), o.optString("body")).takeIf { it.body.isNotBlank() }
        } catch (e: Exception) { null }
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://raw.githubusercontent.com/Harbertraj/Beatraxus/scene-data/data"
        const val FRESH_MS = 24L * 60 * 60 * 1000
    }
}

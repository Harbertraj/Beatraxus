package com.beatraxus.app.xray

import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException

/**
 * TMDB transport. The key is added here and nowhere else: it is never logged, and thrown
 * [XRayException]s carry only a failure code, so no URL or key can reach logs or the UI.
 * Accepts either a v3 API key (query parameter) or a v4 read-access token (Bearer header).
 */
class OkHttpTmdbTransport(
    private val client: OkHttpClient,
    apiKey: String,
    private val sleep: (Long) -> Unit = { Thread.sleep(it) }
) : HttpTransport {
    private val key = apiKey.trim()
    private val bearer = key.length > 40 && key.count { it == '.' } == 2

    override fun get(path: String, params: Map<String, String>): String {
        if (key.isBlank()) throw XRayException(XRayFailure.MISSING_API_KEY)
        val url = HttpUrl.Builder().scheme("https").host("api.themoviedb.org")
            .addPathSegments("3/" + path.trimStart('/')).apply {
                params.forEach { (k, v) -> addQueryParameter(k, v) }
                if (!bearer) addQueryParameter("api_key", key)
            }.build()
        val request = Request.Builder().url(url).header("Accept", "application/json")
            .apply { if (bearer) header("Authorization", "Bearer $key") }.build()
        var attempt = 0
        while (true) {
            try {
                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) return response.body?.string().orEmpty()
                    throw XRayException(HttpErrorMapper.map(response.code), response.code)
                }
            } catch (e: XRayException) {
                // One retry for server errors only; auth, not-found and rate-limit answers will not improve by retrying immediately.
                if (e.failure == XRayFailure.SERVER_ERROR && attempt < 1) { attempt++; sleep(400); continue }
                throw e
            } catch (e: SocketTimeoutException) {
                if (attempt < 1) { attempt++; sleep(400); continue }
                throw XRayException(XRayFailure.NETWORK_TIMEOUT)
            } catch (e: InterruptedIOException) {
                throw XRayException(XRayFailure.NETWORK_TIMEOUT)
            } catch (e: IOException) {
                throw XRayException(XRayFailure.NETWORK_UNAVAILABLE)
            }
        }
    }
}

/** Fetcher for the public scene-data branch (no credentials involved). */
class OkHttpRemoteFetcher(private val client: OkHttpClient) : RemoteFetcher {
    override fun fetch(url: String, etag: String?): RemoteResponse {
        val request = Request.Builder().url(url).header("Accept", "application/json")
            .apply { if (etag != null) header("If-None-Match", etag) }.build()
        client.newCall(request).execute().use { r ->
            val body = if (r.code == 304) null else r.body?.string()
            return RemoteResponse(r.code, body, r.header("ETag"))
        }
    }
}

package com.beatraxus.app.xray

import android.content.Context
import com.beatraxus.app.BuildConfig
import kotlinx.coroutines.CompletableDeferred
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Process-wide X-Ray collaborators. Kept in one place so TMDB responses and downloaded scene data share one durable cache
 * (under filesDir, so previously downloaded data keeps working offline).
 */
object XRayServices {
    @Volatile private var matching: TmdbMatchingService? = null
    @Volatile private var scenes: OnlineSceneDataSource? = null

    fun matchingService(context: Context): TmdbMatchingService =
        matching ?: synchronized(this) {
            matching ?: run {
                val app = context.applicationContext
                val http = OkHttpTmdbTransport(TmdbNetwork.client(app), BuildConfig.TMDB_API_KEY)
                TmdbMatchingService(TmdbApiImpl(http), XRayDiskCache(File(app.filesDir, "xray/tmdb")))
            }.also { matching = it }
        }

    fun sceneSource(context: Context): OnlineSceneDataSource =
        scenes ?: synchronized(this) {
            scenes ?: run {
                val app = context.applicationContext
                // GitHub raw content is not a TMDB host, so this deliberately uses a plain client (no TMDB routing).
                val client = OkHttpClient.Builder().connectTimeout(5, TimeUnit.SECONDS).readTimeout(8, TimeUnit.SECONDS)
                    .callTimeout(12, TimeUnit.SECONDS).build()
                OnlineSceneDataSource(OkHttpRemoteFetcher(client), XRayDiskCache(File(app.filesDir, "xray/scenes")))
            }.also { scenes = it }
        }
}

/** Collapses concurrent identical requests into one: later callers await the first caller's result. */
class InFlight<T> {
    private val map = ConcurrentHashMap<String, CompletableDeferred<T>>()

    suspend fun run(key: String, block: suspend () -> T): T {
        val mine = CompletableDeferred<T>()
        val existing = map.putIfAbsent(key, mine)
        if (existing != null) return existing.await()
        try {
            val value = block()
            mine.complete(value)
            return value
        } catch (t: Throwable) {
            mine.completeExceptionally(t)
            throw t
        } finally {
            map.remove(key)
        }
    }
}

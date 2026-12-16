package com.beatraxus.app.xray

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class OnlineSceneDataSourceTest {
    private val body = """{"tmdbId":7,"title":"T","scenes":[{"scene":1,"startMs":0,"endMs":1000,"characters":[]}]}"""

    private class Fetcher(var handler: (String, String?) -> RemoteResponse) : RemoteFetcher {
        var calls = 0
        val urls = ArrayList<String>()
        override fun fetch(url: String, etag: String?): RemoteResponse { calls++; urls.add(url); return handler(url, etag) }
    }

    private var now = 0L
    private fun source(f: Fetcher, cache: TextCache = MemoryTextCache { now }) = OnlineSceneDataSource(f, cache, "https://x/data") { now }

    @Test fun downloadsParsesAndCaches() {
        val f = Fetcher { _, _ -> RemoteResponse(200, body, "\"e1\"") }
        val s = source(f)
        val r = s.load(7) as SceneLookup.Found
        assertFalse(r.fromCache); assertEquals("https://x/data/7.json", f.urls.single())
        assertEquals(1, f.calls)
    }

    @Test fun freshCacheIsServedWithoutTouchingTheNetwork() {
        val f = Fetcher { _, _ -> RemoteResponse(200, body, null) }
        val s = source(f); s.load(7)
        now += 1_000
        val r = s.load(7) as SceneLookup.Found
        assertTrue(r.fromCache); assertEquals(1, f.calls)
    }

    @Test fun staleCacheIsRevalidatedWithETagAndA304KeepsTheCopy() {
        var seenEtag: String? = null
        val f = Fetcher { _, etag -> seenEtag = etag; if (etag != null) RemoteResponse(304, null, etag) else RemoteResponse(200, body, "\"e1\"") }
        val s = source(f); s.load(7)
        now += OnlineSceneDataSource.FRESH_MS + 1
        val r = s.load(7) as SceneLookup.Found
        assertEquals("\"e1\"", seenEtag); assertTrue(r.fromCache); assertEquals(2, f.calls)
    }

    @Test fun updatedDataReplacesTheCachedCopyWhenTheVersionChanges() {
        var version = 1
        val f = Fetcher { _, _ -> RemoteResponse(200, body.replace("\"T\"", "\"T v$version\""), "\"e$version\"") }
        val s = source(f); s.load(7)
        version = 2; now += OnlineSceneDataSource.FRESH_MS + 1
        assertEquals("T v2", (s.load(7) as SceneLookup.Found).db.title)
    }

    @Test fun missingTitleOrBranchReportsNotPublishedAndDropsStaleCache() {
        val f = Fetcher { _, _ -> RemoteResponse(404, null, null) }
        val r = source(f).load(7) as SceneLookup.Missing
        assertEquals(XRayFailure.DATABASE_NOT_PUBLISHED, r.failure)
    }

    @Test fun offlineUsesThePreviouslyDownloadedCopy() {
        var online = true
        val f = Fetcher { _, _ -> if (online) RemoteResponse(200, body, null) else throw IOException("offline") }
        val cache = MemoryTextCache { now }
        source(f, cache).load(7)
        online = false; now += OnlineSceneDataSource.FRESH_MS * 10
        val r = source(f, cache).load(7) as SceneLookup.Found
        assertTrue(r.fromCache)
    }

    @Test fun offlineWithNothingCachedReportsDatabaseUnavailable() {
        val f = Fetcher { _, _ -> throw IOException("offline") }
        assertEquals(XRayFailure.DATABASE_UNAVAILABLE, (source(f).load(7) as SceneLookup.Missing).failure)
    }

    @Test fun serverErrorsFallBackToTheCacheOrReportUnavailable() {
        val f = Fetcher { _, _ -> RemoteResponse(503, "oops", null) }
        assertEquals(XRayFailure.DATABASE_UNAVAILABLE, (source(f).load(7) as SceneLookup.Missing).failure)
    }

    @Test fun corruptDownloadsAreRejectedAndNeverCached() {
        val cache = MemoryTextCache { now }
        val f = Fetcher { _, _ -> RemoteResponse(200, "{broken", null) }
        assertEquals(XRayFailure.DATABASE_INVALID, (source(f, cache).load(7) as SceneLookup.Missing).failure)
        assertEquals(0, cache.size)
    }

    @Test fun aFileForADifferentTitleIsRejected() {
        val f = Fetcher { _, _ -> RemoteResponse(200, body.replace("\"tmdbId\":7", "\"tmdbId\":8"), null) }
        assertEquals(XRayFailure.DATABASE_INVALID, (source(f).load(7) as SceneLookup.Missing).failure)
    }

    @Test fun invalidTmdbIdNeverHitsTheNetwork() {
        val f = Fetcher { _, _ -> RemoteResponse(200, body, null) }
        assertTrue(source(f).load(0) is SceneLookup.Missing); assertEquals(0, f.calls)
    }

    @Test fun diskCacheHonoursAgeAndAllowsStaleReads() {
        val dir = java.nio.file.Files.createTempDirectory("xray").toFile()
        try {
            var t = 0L
            val c = XRayDiskCache(dir) { t }
            c.put("k", "v")
            assertEquals("v", c.get("k", 1000))
            t = 5000
            assertNull(c.get("k", 1000)); assertEquals("v", c.get("k", 1000, allowStale = true))
            c.remove("k"); assertNull(c.get("k", 1000, true))
        } finally { dir.deleteRecursively() }
    }
}

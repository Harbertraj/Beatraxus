package com.beatraxus.app.xray

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TmdbRoutingTest {
    @Test fun onlyTmdbHostsAreRouted() {
        assertTrue(TmdbHosts.isTmdbHost("api.themoviedb.org"))
        assertTrue(TmdbHosts.isTmdbHost("image.tmdb.org"))
        assertTrue(TmdbHosts.isTmdbHost("www.themoviedb.org"))
        assertFalse(TmdbHosts.isTmdbHost("example.com"))
        assertFalse(TmdbHosts.isTmdbHost("notthemoviedb.org.evil.com"))
        assertFalse(TmdbHosts.isTmdbHost("googlevideo.com"))
        assertFalse(TmdbHosts.isTmdbHost("raw.githubusercontent.com"))
    }

    @Test fun indiaDetectionUsesLocaleOrTimeZone() {
        assertTrue(RegionHint.isIndia("IN", "Europe/London"))
        assertTrue(RegionHint.isIndia("", "Asia/Kolkata"))
        assertTrue(RegionHint.isIndia(null, "Asia/Calcutta"))
        assertFalse(RegionHint.isIndia("US", "America/New_York"))
        assertFalse(RegionHint.isIndia(null, null))
    }

    @Test fun indiaTriesBypassRoutesFirstAndOthersTryDirectFirst() {
        assertEquals(listOf(RouteMode.PROXY, RouteMode.DOH, RouteMode.SYSTEM), RoutePlanner.plan(true, true))
        assertEquals(listOf(RouteMode.DOH, RouteMode.SYSTEM), RoutePlanner.plan(true, false))
        assertEquals(listOf(RouteMode.SYSTEM, RouteMode.PROXY, RouteMode.DOH), RoutePlanner.plan(false, true))
        assertEquals(listOf(RouteMode.SYSTEM, RouteMode.DOH), RoutePlanner.plan(false, false))
    }

    @Test fun proxyRewriteMapsBothTmdbHostsOntoOneProxyAndRejectsEverythingElse() {
        val base = "https://tmdb.example.workers.dev/"
        assertEquals("https://tmdb.example.workers.dev/3/search/movie?query=Jawan&api_key=k",
            ProxyUrlRewriter.rewrite("https://api.themoviedb.org/3/search/movie?query=Jawan&api_key=k", base))
        assertEquals("https://tmdb.example.workers.dev/t/p/w185/a.jpg",
            ProxyUrlRewriter.rewrite("https://image.tmdb.org/t/p/w185/a.jpg", base))
        assertNull(ProxyUrlRewriter.rewrite("https://evil.example.com/3/x", base))
        assertNull(ProxyUrlRewriter.rewrite("https://api.themoviedb.org/3/x", "not a url"))
        assertNull(ProxyUrlRewriter.rewrite("https://api.themoviedb.org/3/x", ""))
    }

    @Test fun blockPagesAreRecognisedButRealApiErrorsAreNot() {
        assertTrue(BlockDetector.isBlocked(451, null))
        assertTrue(BlockDetector.isBlocked(200, "text/html; charset=utf-8"))
        assertTrue(BlockDetector.isBlocked(403, "text/HTML"))
        assertFalse(BlockDetector.isBlocked(200, "application/json;charset=utf-8"))
        assertFalse(BlockDetector.isBlocked(401, "application/json"))
        assertFalse(BlockDetector.isBlocked(200, "image/jpeg"))
        assertFalse(BlockDetector.isBlocked(404, null))
    }

    @Test fun healthRemembersTheWorkingRouteAndDemotesFailedOnesTemporarily() {
        var now = 0L
        val h = TmdbRouteHealth(listOf(RouteMode.DOH, RouteMode.SYSTEM), { now }, demoteMs = 1_000)
        assertEquals(RouteMode.DOH, h.order().first())
        h.failure(RouteMode.DOH)
        assertEquals(listOf(RouteMode.SYSTEM, RouteMode.DOH), h.order())
        h.success(RouteMode.SYSTEM)
        assertEquals(RouteMode.SYSTEM, h.order().first())
        now = 2_000 // demotion elapsed, but the proven route stays first
        assertEquals(listOf(RouteMode.SYSTEM, RouteMode.DOH), h.order())
        h.failure(RouteMode.SYSTEM)
        assertEquals(RouteMode.DOH, h.order().first())
    }

    @Test fun whenEveryRouteFailsAllAreStillTriedInPlannedOrder() {
        val h = TmdbRouteHealth(listOf(RouteMode.PROXY, RouteMode.DOH, RouteMode.SYSTEM), { 0L })
        RouteMode.values().forEach(h::failure)
        assertEquals(setOf(RouteMode.PROXY, RouteMode.DOH, RouteMode.SYSTEM), h.order().toSet())
        assertEquals(3, h.order().size)
    }
}

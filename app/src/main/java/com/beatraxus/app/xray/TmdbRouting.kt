package com.beatraxus.app.xray

/**
 * Android-free routing logic for reaching TMDB where ISPs block it (notably India, where
 * api.themoviedb.org / image.tmdb.org / themoviedb.org are frequently blocked by DNS poisoning or
 * court-ordered blocks). This applies to TMDB hosts ONLY; no other app traffic is routed through it.
 *
 * Routes, tried in order with automatic failover:
 *  - SYSTEM: normal system DNS, direct connection.
 *  - DOH: direct connection, but TMDB host names are resolved over DNS-over-HTTPS, which defeats DNS-level blocking.
 *  - PROXY: a reverse proxy the owner deploys (see tools/tmdb-proxy/worker.js) that forwards the /3/ and /t/p/ path spaces to TMDB,
 *    which also defeats SNI/IP-level blocking. Only used when TMDB_PROXY_URL is configured.
 */
enum class RouteMode { SYSTEM, DOH, PROXY }

object TmdbHosts {
    const val API = "api.themoviedb.org"
    const val IMAGES = "image.tmdb.org"
    fun isTmdbHost(host: String): Boolean {
        val h = host.lowercase()
        return h == API || h == IMAGES || h == "themoviedb.org" || h.endsWith(".themoviedb.org") || h.endsWith(".tmdb.org")
    }
}

object RegionHint {
    /** True when the device looks like it is in India (locale country or time zone). */
    fun isIndia(country: String?, timeZoneId: String?): Boolean =
        country.equals("IN", ignoreCase = true) || timeZoneId == "Asia/Kolkata" || timeZoneId == "Asia/Calcutta"
}

object RoutePlanner {
    /**
     * India defaults to the bypass routes first, so users there never wait for a blocked direct connection:
     * [PROXY (if configured), DOH, SYSTEM]. Elsewhere direct is first: [SYSTEM, PROXY?, DOH].
     */
    fun plan(india: Boolean, proxyConfigured: Boolean): List<RouteMode> =
        if (india) listOfNotNull(if (proxyConfigured) RouteMode.PROXY else null, RouteMode.DOH, RouteMode.SYSTEM)
        else listOfNotNull(RouteMode.SYSTEM, if (proxyConfigured) RouteMode.PROXY else null, RouteMode.DOH)
}

object ProxyUrlRewriter {
    /**
     * Rewrites an api.themoviedb.org / image.tmdb.org URL onto a reverse-proxy base such as
     * `https://tmdb.example.workers.dev`. TMDB's path spaces (`/3/...` and `/t/p/...`) are disjoint, so one proxy host
     * serves both. Returns null for non-TMDB URLs or an unusable base.
     */
    fun rewrite(url: String, proxyBase: String): String? {
        val base = proxyBase.trim().trimEnd('/')
        if (!base.startsWith("https://") && !base.startsWith("http://")) return null
        val m = Regex("^https?://([^/?#]+)(/[^#]*)?(#.*)?$").find(url) ?: return null
        val host = m.groupValues[1].substringBefore(':').lowercase()
        if (host != TmdbHosts.API && host != TmdbHosts.IMAGES) return null
        val rest = m.groupValues[2].ifEmpty { "/" }
        return base + rest
    }
}

object BlockDetector {
    /**
     * ISP block pages come back as HTTP 451, or as an HTML page where TMDB (and a correct proxy) answers JSON or an image.
     * Anything flagged here counts as a route failure so the next route is tried.
     */
    fun isBlocked(code: Int, contentType: String?): Boolean =
        code == 451 || (contentType != null && contentType.lowercase().contains("text/html"))
}

/**
 * Tracks which routes work. A failing route is demoted for [demoteMs]; the last working route is kept first, so after the
 * first request the app does not pay a connect timeout again. Thread-safe.
 */
class TmdbRouteHealth(
    private val planned: List<RouteMode>,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
    private val demoteMs: Long = 5L * 60 * 1000
) {
    private val failedAt = HashMap<RouteMode, Long>()
    private var preferred: RouteMode? = null

    @Synchronized
    fun order(): List<RouteMode> {
        val now = nowMs()
        val (healthy, demoted) = planned.partition { m -> failedAt[m]?.let { now - it >= demoteMs } ?: true }
        val head = preferred?.takeIf { it in healthy }
        return (listOfNotNull(head) + healthy.filter { it != head } + demoted).ifEmpty { planned }
    }

    @Synchronized fun success(mode: RouteMode) { failedAt.remove(mode); preferred = mode }
    @Synchronized fun failure(mode: RouteMode) { failedAt[mode] = nowMs(); if (preferred == mode) preferred = null }
}

package com.beatraxus.app.xray

import android.content.Context
import com.beatraxus.app.BuildConfig
import okhttp3.Call
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.dnsoverhttps.DnsOverHttps
import java.io.IOException
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * The only OkHttp client that talks to TMDB (API and images). It adds ISP-block workarounds for TMDB hosts only:
 * DNS-over-HTTPS resolution and an optional reverse proxy ([BuildConfig.TMDB_PROXY_URL]), with automatic failover
 * between routes (see [RoutePlanner]). Requests to any other host pass straight through untouched.
 */
object TmdbNetwork {
    @Volatile private var cached: OkHttpClient? = null

    fun client(context: Context): OkHttpClient =
        cached ?: synchronized(this) { cached ?: build().also { cached = it } }

    /**
     * For the app-wide Coil loader: TMDB URLs use [client]; every other URL uses a plain client exactly as before.
     */
    fun hostAwareCallFactory(context: Context): Call.Factory {
        val tmdb = client(context)
        val other = OkHttpClient.Builder().build()
        return Call.Factory { request -> if (TmdbHosts.isTmdbHost(request.url.host)) tmdb.newCall(request) else other.newCall(request) }
    }

    private fun build(): OkHttpClient {
        val proxy = BuildConfig.TMDB_PROXY_URL.trim().takeIf { it.isNotEmpty() }
        val india = RegionHint.isIndia(Locale.getDefault().country, TimeZone.getDefault().id)
        val health = TmdbRouteHealth(RoutePlanner.plan(india, proxy != null))
        val forced = ThreadLocal<RouteMode?>()

        // Bootstrap IPs are hard-coded so resolving the DoH server never depends on the (possibly poisoned) system DNS.
        val bootstrap = OkHttpClient.Builder().connectTimeout(4, TimeUnit.SECONDS).readTimeout(4, TimeUnit.SECONDS).build()
        val doh = listOf(
            DnsOverHttps.Builder().client(bootstrap).url("https://cloudflare-dns.com/dns-query".toHttpUrl())
                .bootstrapDnsHosts(ip(1, 1, 1, 1), ip(1, 0, 0, 1)).build(),
            DnsOverHttps.Builder().client(bootstrap).url("https://dns.google/dns-query".toHttpUrl())
                .bootstrapDnsHosts(ip(8, 8, 8, 8), ip(8, 8, 4, 4)).build()
        )
        val dns = TmdbDns(doh, forced, health)
        val interceptor = FailoverInterceptor(health, proxy, forced)
        return OkHttpClient.Builder()
            .dns(dns)
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .callTimeout(25, TimeUnit.SECONDS)
            .addInterceptor(interceptor)
            .build()
    }

    private fun ip(a: Int, b: Int, c: Int, d: Int): InetAddress =
        InetAddress.getByAddress(byteArrayOf(a.toByte(), b.toByte(), c.toByte(), d.toByte()))

    /** DoH is consulted for TMDB hosts only; all other hosts use the system resolver. */
    private class TmdbDns(
        private val doh: List<Dns>,
        private val forced: ThreadLocal<RouteMode?>,
        private val health: TmdbRouteHealth
    ) : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            if (!TmdbHosts.isTmdbHost(hostname)) return Dns.SYSTEM.lookup(hostname)
            val mode = forced.get() ?: health.order().first()
            val resolvers: List<Dns> = if (mode == RouteMode.DOH) doh + Dns.SYSTEM else listOf(Dns.SYSTEM) + doh
            var last: Exception? = null
            for (r in resolvers) {
                try {
                    val result = r.lookup(hostname)
                    if (result.isNotEmpty()) return result
                } catch (e: Exception) { last = e }
            }
            throw (last as? UnknownHostException) ?: UnknownHostException(hostname)
        }
    }

    private class FailoverInterceptor(
        private val health: TmdbRouteHealth,
        private val proxyBase: String?,
        private val forced: ThreadLocal<RouteMode?>
    ) : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val original = chain.request()
            if (!TmdbHosts.isTmdbHost(original.url.host)) return chain.proceed(original)
            var last: IOException? = null
            for (mode in health.order()) {
                val request = if (mode == RouteMode.PROXY) {
                    val target = proxyBase?.let { ProxyUrlRewriter.rewrite(original.url.toString(), it) } ?: continue
                    original.newBuilder().url(target).build()
                } else original
                forced.set(mode)
                try {
                    val response = chain.proceed(request)
                    if (BlockDetector.isBlocked(response.code, response.header("Content-Type"))) {
                        response.close()
                        health.failure(mode)
                        last = IOException("TMDB route $mode looks blocked")
                        continue
                    }
                    health.success(mode)
                    return response
                } catch (e: IOException) {
                    if (chain.call().isCanceled()) throw e // user navigated away; not a route failure
                    health.failure(mode)
                    last = e
                } finally {
                    forced.remove()
                }
            }
            throw last ?: IOException("No TMDB route available")
        }
    }
}

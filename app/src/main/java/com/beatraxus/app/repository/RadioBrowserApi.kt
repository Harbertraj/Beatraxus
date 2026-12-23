package com.beatraxus.app.repository

import com.beatraxus.app.model.RadioStation
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object RadioBrowserApi {
    // Public mirrors of the free Radio-Browser API — no key required.
    private val hosts = listOf(
        "https://de1.api.radio-browser.info",
        "https://at1.api.radio-browser.info",
        "https://nl1.api.radio-browser.info"
    )

    fun stationsByCountry(country: String, limit: Int = 500): List<RadioStation> =
        fetch("/json/stations/bycountry/${enc(country)}?limit=$limit&$ORDER")

    /** Stations of a country by its two-letter code, optionally only those of one [state]. */
    fun stationsByPlace(countryCode: String, state: String = "", limit: Int = 1000): List<RadioStation> {
        val byState = if (state.isBlank()) "" else "&state=${enc(state)}"
        return search("countrycode=${enc(countryCode)}$byState&limit=$limit")
    }

    /**
     * Stations tagged with a genre/language keyword (e.g. "tamil"), ordered by
     * popularity. Radio-Browser's `tags` field is community-maintained, so this
     * catches stations that self-tag as Tamil regardless of which country they're
     * registered under (includes India, Sri Lanka, Malaysia, Singapore, diaspora
     * stations, etc).
     */
    fun stationsByTag(tag: String, limit: Int = 500): List<RadioStation> =
        fetch("/json/stations/bytag/${enc(tag)}?limit=$limit&$ORDER")

    /** Stations whose primary broadcast language is set to the given language. */
    fun stationsByLanguage(language: String, limit: Int = 500): List<RadioStation> =
        fetch("/json/stations/bylanguage/${enc(language)}?limit=$limit&$ORDER")

    /**
     * Union of the Tamil tag, language, Tamil Nadu and Kollywood lookups, deduplicated.
     * This is what backs the default "Tamil" radio section — no typing required.
     */
    fun tamilStations(limit: Int = 1000): List<RadioStation> =
        (stationsByTag("tamil", limit) +
            stationsByLanguage("tamil", limit) +
            stationsByPlace("IN", "Tamil Nadu", limit) +
            stationsByTag("kollywood", limit))
            .distinctBy { it.streamUrl }
            .take(limit)

    /** Free-text station search on the station name (e.g. an artist or actor name), most popular first. */
    fun stationsByName(name: String, limit: Int = 200): List<RadioStation> =
        search("name=${enc(name)}&limit=$limit")

    /** Stations carrying a community tag (e.g. "ilayaraja"), most popular first. */
    fun stationsByTagLoose(tag: String, limit: Int = 200): List<RadioStation> =
        search("tag=${enc(tag)}&tagExact=false&limit=$limit")

    /**
     * Union of name- and tag-based lookups for a list of search terms (artist / actor radios).
     * Deduplicated and ordered by first appearance, so the best matching term wins.
     */
    fun stationsForTerms(terms: List<String>, limit: Int = 200): List<RadioStation> {
        val out = LinkedHashMap<String, RadioStation>()
        for (term in terms.take(3)) {
            val found = stationsByName(term, limit) + stationsByTagLoose(term, limit)
            found.forEach { out.putIfAbsent(it.streamUrl, it) }
            if (out.size >= limit) break
        }
        return out.values.take(limit)
    }

    fun topStations(limit: Int = 500): List<RadioStation> =
        fetch("/json/stations/topclick/$limit?hidebroken=true")

    private const val ORDER = "hidebroken=true&order=clickcount&reverse=true"

    private fun enc(v: String) = URLEncoder.encode(v, "UTF-8").replace("+", "%20")

    private fun search(params: String): List<RadioStation> = fetch("/json/stations/search?$params&$ORDER")

    /** Reads [path] from the first mirror that answers; empty when none does. */
    private fun fetch(path: String): List<RadioStation> {
        for (host in hosts) {
            try {
                val conn = (URL(host + path).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 20000 // long lists take a while on mobile data
                    setRequestProperty("User-Agent", "Beatraxus/1.0")
                }
                return parse(conn.inputStream.bufferedReader().use { it.readText() })
            } catch (e: Exception) { /* try next mirror */ }
        }
        return emptyList()
    }

    private fun parse(body: String): List<RadioStation> {
        val arr = JSONArray(body)
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i)
            val url = o.optString("url_resolved").ifBlank { o.optString("url") }
            if (url.isBlank()) return@mapNotNull null
            RadioStation(
                id = o.optString("stationuuid"),
                name = o.optString("name"),
                streamUrl = url,
                country = o.optString("country"),
                band = if (o.optInt("bitrate") in 1..64) "AM" else "FM",
                favicon = o.optString("favicon").ifBlank { null }
            )
        }
    }
}

package com.beatraxus.app.xray

import java.text.Normalizer

/**
 * Turns release-style file names into a clean title query plus year / season / episode / language hints.
 *
 * Strategy: tokenise, find where the "title" ends (year, season/episode marker or the first
 * release-metadata token), and keep everything before that. Ambiguous tokens (for example "Cam",
 * "Web", "Audio") are only treated as junk after a year, so titles such as "The Cam Girl" survive.
 */
object TitleParser {
    private val currentYearLimit = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) + 1

    private val strongJunk = Regex(
        "^(\\d{3,4}p|\\d{3,4}i|4k|uhd|x26[45]|h26[45]|hevc|avc|xvid|divx|av1|bluray|blu|bdrip|brrip|bdremux|remux|" +
            "webrip|webdl|hdrip|dvdrip|dvdscr|hdtv|pdtv|hdcam|camrip|hdts|hdtc|ch\\d+|(dd|ddp|aac|ac3|eac3|dts|dtshd|truehd|flac)\\d*)$"
    )
    private val weakJunk = setOf(
        "cam", "ts", "tc", "dv", "hdr", "hdr10", "web", "dl", "dd", "atmos", "10bit", "8bit", "multi", "dual",
        "audio", "esub", "esubs", "msubs", "subs", "sub", "hc", "proper", "repack", "extended", "unrated",
        "imax", "dubbed", "org", "line", "true", "dsnp", "nf", "amzn", "hmax", "hulu", "atvp", "zee5"
    )
    private val languageTokens = mapOf(
        "tam" to "ta", "tamil" to "ta", "tel" to "te", "telugu" to "te", "hin" to "hi", "hindi" to "hi",
        "mal" to "ml", "malayalam" to "ml", "kan" to "kn", "kannada" to "kn", "eng" to "en", "english" to "en",
        "ben" to "bn", "bengali" to "bn", "mar" to "mr", "marathi" to "mr", "pun" to "pa", "punjabi" to "pa",
        "kor" to "ko", "korean" to "ko", "jap" to "ja", "japanese" to "ja", "fre" to "fr", "french" to "fr",
        "spa" to "es", "spanish" to "es", "ger" to "de", "german" to "de", "chi" to "zh", "chinese" to "zh"
    )
    private val camSenseless = Regex("^(img|vid|mov|pxl|dsc|mvi|video|clip|screen[ _-]?recording|screenrecording)([ _-]?\\d+)*$", RegexOption.IGNORE_CASE)

    fun parse(rawInput: String): ParsedTitle {
        var s = rawInput.substringAfterLast('/').substringAfterLast('\\')
        s = s.replace(Regex("(?i)\\.(mkv|mp4|avi|mov|m4v|webm|ts|flv|wmv|mpg|mpeg|3gp)$"), "")
        // Leading site tags such as "www.site.com - " or "www.site.com_-_".
        s = s.replace(Regex("^(?i)www\\.[a-z0-9-]+\\.[a-z]{2,}(?:\\s*-\\s*|_+-_+|\\s+)"), "")
        // Keep a year that sits in brackets, then drop every other bracketed group (release tags).
        s = s.replace(Regex("[\\(\\[]\\s*((?:19|20)\\d{2})\\s*[\\)\\]]"), " $1 ")
        s = s.replace(Regex("\\[[^\\]]*\\]|\\([^)]*\\)|\\{[^}]*\\}"), " ")
        // Glue audio / codec notations that contain dots so the dot-split does not shred them.
        s = s.replace(Regex("(?i)\\bh\\.?(26[45])\\b"), "h$1")
        s = s.replace(Regex("(?i)\\b(dd|ddp|aac|ac3|eac3|dts)[ .]?([257])\\.([01])\\b"), "$1$2$3")
        s = s.replace(Regex("\\b[257]\\.[01]\\b"), " ch51 ")
        // Season/episode forms other than SxxExx.
        var season: Int? = null
        var episode: Int? = null
        val sxe = Regex("(?i)\\bS(\\d{1,2})[ ._-]?E(\\d{1,3})\\b").find(s)
            ?: Regex("(?i)\\b(\\d{1,2})x(\\d{2,3})\\b").find(s)
        if (sxe != null) {
            season = sxe.groupValues[1].toInt(); episode = sxe.groupValues[2].toInt()
            s = s.replaceRange(sxe.range, " sxxexx ")
        } else {
            val word = Regex("(?i)\\bSeason[ ._-]?(\\d{1,2})(?:[ ._-]*Episode[ ._-]?(\\d{1,3}))?\\b").find(s)
            if (word != null) {
                season = word.groupValues[1].toInt()
                episode = word.groupValues[2].takeIf { it.isNotEmpty() }?.toInt()
                s = s.replaceRange(word.range, " sxxexx ")
            }
        }
        val isSeries = season != null

        val tokens = s.split(Regex("[._\\s+\\-]+")).filter { it.isNotBlank() }
        val lower = tokens.map { it.lowercase() }

        val markerIdx = lower.indexOf("sxxexx")
        var strongIdx = lower.indexOfFirst { it != "sxxexx" && strongJunk.matches(it) }
        if (strongIdx == 0) strongIdx = -1 // a title cannot start with release metadata
        val hardEnd = listOf(markerIdx, strongIdx).filter { it > 0 }.minOrNull() ?: tokens.size

        // Year: the last plausible year (index > 0) before the first hard-junk token.
        var yearIdx = -1
        for (i in 1 until hardEnd) {
            val y = lower[i].toIntOrNull() ?: continue
            if (lower[i].length == 4 && y in 1900..currentYearLimit) yearIdx = i
        }
        // When the only year-like token is the whole title ("2012") there is no year; handled by i>=1.
        val year = if (yearIdx >= 0) lower[yearIdx].toInt() else null

        var titleEnd = if (yearIdx >= 0) yearIdx else hardEnd
        if (yearIdx < 0) {
            // Without a year, a weak token only ends the title when everything after it is release metadata.
            val weakIdx = (1 until hardEnd).firstOrNull { lower[it] in weakJunk && i0Weak(lower, it) }
            if (weakIdx != null) titleEnd = minOf(titleEnd, weakIdx)
        }

        val titleTokens = tokens.subList(0, titleEnd).toMutableList()
        val hints = linkedSetOf<String>()
        // Trailing language words/abbreviations belong to the release, not the title.
        while (titleTokens.size > 1) {
            val code = languageTokens[titleTokens.last().lowercase()] ?: break
            hints.add(code); titleTokens.removeAt(titleTokens.size - 1)
        }
        for (i in titleEnd until tokens.size) languageTokens[lower[i]]?.let { hints.add(it) }
        // A trailing "Season"/"Part" word left behind by a stripped marker.
        while (titleTokens.size > 1 && titleTokens.last().lowercase() in setOf("season", "series", "episode")) {
            titleTokens.removeAt(titleTokens.size - 1)
        }

        val query = titleTokens.joinToString(" ").trim()
        return ParsedTitle(
            query = query,
            year = year,
            kind = if (isSeries) MediaKind.TV else MediaKind.MOVIE,
            season = season,
            episode = episode,
            languageHints = hints
        )
    }

    // A weak token ends the title (without a year) only when everything after it is also release-ish.
    private fun i0Weak(lower: List<String>, index: Int): Boolean {
        for (i in index until lower.size) {
            val t = lower[i]
            if (t !in weakJunk && !strongJunk.matches(t) && t != "sxxexx" && languageTokens[t] == null) return false
        }
        return true
    }

    /** True when the query is empty or looks like a camera / recorder file rather than a title. */
    fun isUnsupported(parsed: ParsedTitle): Boolean {
        val q = parsed.query.trim()
        if (q.length < 2) return true
        if (camSenseless.matches(q)) return true
        if (q.all { it.isDigit() } && q.length != 4) return true
        return false
    }

    /** Lower-cased, diacritic-free, punctuation-free form used for all title comparisons. */
    fun normalize(input: String): String {
        var s = Normalizer.normalize(input, Normalizer.Form.NFKD).replace(Regex("\\p{M}+"), "")
        s = s.lowercase().replace("&", " and ")
        s = s.replace(Regex("\\b(part|chapter|vol|volume)\\.?\\s*(\\d+|[ivx]+)\\b"), "$2")
        s = s.replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
        val roman = mapOf("ii" to "2", "iii" to "3", "iv" to "4", "v" to "5", "vi" to "6", "vii" to "7", "viii" to "8", "ix" to "9")
        val parts = s.split(' ').filter { it.isNotEmpty() }.toMutableList()
        for (i in 1 until parts.size) roman[parts[i]]?.let { parts[i] = it }
        if (parts.size > 1 && parts[0] in setOf("the", "a", "an")) parts.removeAt(0)
        return parts.joinToString(" ")
    }

    /**
     * Query variants for TMDB searches, most specific first, capped to keep API usage small.
     * Variants exist because releases often join a primary title and a subtitle
     * ("Mookuthi Amman 2 Maha Sakthi") that TMDB lists separately or as aliases.
     */
    fun variants(query: String, max: Int = 6): List<String> {
        val words = query.split(' ').filter { it.isNotBlank() }
        val out = linkedSetOf(words.joinToString(" "))
        if (words.size >= 3) {
            for (drop in 1..3) if (words.size - drop >= 2) out.add(words.subList(0, words.size - drop).joinToString(" "))
            for (take in 2..3) if (words.size - take >= 2 && words.size > take) {
                val tail = words.subList(words.size - take, words.size)
                if (tail.first().toIntOrNull() == null) out.add(tail.joinToString(" "))
            }
        }
        return out.filter { it.isNotBlank() }.take(max)
    }
}

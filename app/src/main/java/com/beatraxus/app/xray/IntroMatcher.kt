package com.beatraxus.app.xray

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.exp
import kotlin.math.sin

/**
 * Finds audio that two videos have in common: a series opening theme, or the logo sting a streaming service puts in
 * front of its titles. Pure Kotlin (no Android types) so it is unit tested on the JVM.
 *
 * The fingerprint is the classic Haitsma-Kalker one: every ~93 ms frame becomes 32 bits, each bit saying whether the energy
 * difference of two neighbouring frequency bands grew or shrank since the previous frame. The same recording gives nearly
 * the same bits even after different encoders; unrelated audio differs in about half of them.
 */
object IntroMatcher {
    const val SAMPLE_RATE = 5512
    private const val WINDOW = 4096
    private const val HOP = 512
    private const val BANDS = 33
    private const val MIN_HZ = 300.0
    private const val MAX_HZ = 2000.0

    const val FRAME_MS: Double = HOP * 1000.0 / SAMPLE_RATE

    class Fingerprint(val bits: IntArray, val audible: BooleanArray)

    /** A stretch of the first fingerprint that also occurs in the second one. */
    data class Match(val startMs: Long, val endMs: Long, val otherStartMs: Long) {
        val lengthMs: Long get() = endMs - startMs
    }

    fun fingerprint(samples: ShortArray): Fingerprint {
        if (samples.size < WINDOW + HOP) return Fingerprint(IntArray(0), BooleanArray(0))
        val frames = (samples.size - WINDOW) / HOP + 1
        val hann = DoubleArray(WINDOW) { 0.5 - 0.5 * cos(2 * PI * it / (WINDOW - 1)) }
        val edges = IntArray(BANDS + 1) {
            val hz = exp(ln(MIN_HZ) + (ln(MAX_HZ) - ln(MIN_HZ)) * it / BANDS)
            (hz * WINDOW / SAMPLE_RATE).toInt()
        }
        val re = DoubleArray(WINDOW)
        val im = DoubleArray(WINDOW)
        val bits = IntArray(frames)
        val audible = BooleanArray(frames)
        var previous = DoubleArray(BANDS)
        var current = DoubleArray(BANDS)
        for (f in 0 until frames) {
            val base = f * HOP
            var power = 0.0
            for (i in 0 until WINDOW) {
                val x = samples[base + i] / 32768.0
                power += x * x
                re[i] = x * hann[i]
                im[i] = 0.0
            }
            fft(re, im)
            for (b in 0 until BANDS) {
                var e = 0.0
                val to = maxOf(edges[b + 1], edges[b] + 1)
                for (k in edges[b] until to) e += re[k] * re[k] + im[k] * im[k]
                current[b] = e
            }
            if (f > 0) {
                var word = 0
                for (m in 0 until 32) {
                    if ((current[m] - current[m + 1]) - (previous[m] - previous[m + 1]) > 0) word = word or (1 shl m)
                }
                bits[f] = word
                // Silence must never count as "the same audio".
                audible[f] = power / WINDOW > 1e-5
            }
            val swap = previous; previous = current; current = swap
        }
        return Fingerprint(bits, audible)
    }

    /**
     * All stretches of at least [minLengthMs] that [a] shares with [b], longest first and not overlapping in [a].
     * Every alignment of the two is tried, so the shared part may sit at a different time in each video.
     */
    fun findMatches(a: Fingerprint, b: Fingerprint, minLengthMs: Long): List<Match> {
        val n = a.bits.size
        val m = b.bits.size
        val smooth = 11
        val minFrames = (minLengthMs / FRAME_MS).toInt().coerceAtLeast(smooth)
        if (n < minFrames || m < minFrames) return emptyList()
        val maxGap = (1500 / FRAME_MS).toInt()
        val found = ArrayList<Match>()
        val err = IntArray(minOf(n, m) + 1)

        for (offset in -(n - minFrames)..(m - minFrames)) {
            val from = maxOf(0, -offset)
            val to = minOf(n, m - offset)
            val len = to - from
            if (len < minFrames) continue
            err[0] = 0
            for (k in 0 until len) {
                val i = from + k
                val j = i + offset
                val e = if (a.audible[i] && b.audible[j]) Integer.bitCount(a.bits[i] xor b.bits[j]) else 16
                err[k + 1] = err[k] + e
            }
            var runStart = -1
            var lastGood = -1
            fun close() {
                if (runStart < 0) return
                var s = runStart
                var t = lastGood + smooth
                // Trim the smoothing window's overhang: the ends must themselves be good frames.
                fun frameErr(k: Int) = err[k + 1] - err[k]
                while (s < t - 3 && (err[s + 3] - err[s]) > 3 * GOOD_BITS) s++
                while (t > s + 3 && (err[t] - err[t - 3]) > 3 * GOOD_BITS) t--
                while (s < t && frameErr(s) > GOOD_BITS + 3) s++
                while (t > s && frameErr(t - 1) > GOOD_BITS + 3) t--
                if (t - s >= minFrames && (err[t] - err[s]) <= (t - s) * GOOD_BITS) {
                    val startFrame = from + s
                    found.add(
                        Match(
                            startMs = (startFrame * FRAME_MS).toLong(),
                            endMs = ((from + t - 1) * FRAME_MS + WINDOW * 500.0 / SAMPLE_RATE).toLong(),
                            otherStartMs = ((startFrame + offset) * FRAME_MS).toLong()
                        )
                    )
                }
                runStart = -1
            }
            for (k in 0..len - smooth) {
                if (err[k + smooth] - err[k] <= smooth * GOOD_BITS) {
                    if (runStart >= 0 && k - lastGood > maxGap) close()
                    if (runStart < 0) runStart = k
                    lastGood = k
                }
            }
            close()
        }

        found.sortByDescending { it.lengthMs }
        val out = ArrayList<Match>()
        for (c in found) {
            if (out.none { c.startMs < it.endMs && it.startMs < c.endMs }) out.add(c)
        }
        return out
    }

    /** Average differing bits (of 32) under which two frames are considered the same audio. */
    private const val GOOD_BITS = 10

    private fun fft(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) {
                var t = re[i]; re[i] = re[j]; re[j] = t
                t = im[i]; im[i] = im[j]; im[j] = t
            }
        }
        var size = 2
        while (size <= n) {
            val angle = -2 * PI / size
            val wr = cos(angle)
            val wi = sin(angle)
            var start = 0
            while (start < n) {
                var cr = 1.0
                var ci = 0.0
                for (k in 0 until size / 2) {
                    val p = start + k
                    val q = p + size / 2
                    val xr = re[q] * cr - im[q] * ci
                    val xi = re[q] * ci + im[q] * cr
                    re[q] = re[p] - xr; im[q] = im[p] - xi
                    re[p] += xr; im[p] += xi
                    val next = cr * wr - ci * wi
                    ci = cr * wi + ci * wr
                    cr = next
                }
                start += size
            }
            size = size shl 1
        }
    }
}

/** A part of a video the player offers to skip. */
data class SkipSegment(val startMs: Long, val endMs: Long, val label: String, val isLogo: Boolean)

/** File-name facts and classification rules for [SkipSegment]s. Pure Kotlin. */
object SkipIntroRules {
    data class Episode(val show: String, val season: Int, val episode: Int)

    private val SXXEXX = Regex("""^(.*?)(?:^|[ ._\-\[(])[Ss](\d{1,2})[ ._-]*[Ee](\d{1,3})(?!\d)""")
    private val NXNN = Regex("""^(.*?)(?:^|[ ._\-\[(])(\d{1,2})x(\d{2,3})(?!\d)""")
    private val EP_ONLY = Regex("""(?i)^(.*?)(?:^|[ ._\-\[(])(?:episode|ep|e)[ ._-]*(\d{1,3})(?!\d)""")

    fun episodeOf(name: String): Episode? {
        fun show(raw: String) = raw.lowercase().replace(Regex("""[^\p{L}\p{N}]+"""), " ").trim()
        (SXXEXX.find(name) ?: NXNN.find(name))?.let {
            return Episode(show(it.groupValues[1]), it.groupValues[2].toInt(), it.groupValues[3].toInt())
        }
        EP_ONLY.find(name)?.let { return Episode(show(it.groupValues[1]), 1, it.groupValues[2].toInt()) }
        return null
    }

    private val SERVICES: List<Pair<Regex, String>> = listOf(
        "nf|netflix" to "Netflix",
        "amzn|amazon|primevideo" to "Prime Video",
        "dsnp|dsny|disney" to "Disney+",
        "jhs|hs|hotstar|jiohotstar" to "JioHotstar",
        "atvp|aptv|appletv" to "Apple TV+",
        "hmax|hbo" to "HBO",
        "hulu" to "Hulu",
        "pcok|peacock" to "Peacock",
        "pmtp|paramount" to "Paramount+",
        "zee5" to "ZEE5",
        "sonyliv|sliv" to "SonyLIV",
        "sunnxt|snxt" to "Sun NXT",
        "aha" to "aha",
        "crav|crave" to "Crave",
        "cr|crunchyroll" to "Crunchyroll",
        "mxplayer" to "MX Player"
    ).map { (tags, name) -> Regex("""(?:^|[ ._\-\[(])(?:$tags)(?=$|[ ._\-\])])""", RegexOption.IGNORE_CASE) to name }

    private val SOURCE_MARK = Regex("""(?i)(?:web[ ._-]?(?:dl|rip)|2160p|1080p|720p|480p)""")

    /** Name of the streaming service a file says it came from ("Show.S01E01.1080p.NF.WEB-DL.mkv" -> Netflix), or null. */
    fun serviceOf(name: String): String? {
        // Service tags are short words, so they only count in the technical part of a release name.
        val tagArea = SOURCE_MARK.find(name)?.let { mark ->
            val from = episodeTagEnd(name).coerceAtMost(mark.range.first)
            name.substring(from)
        } ?: return null
        return SERVICES.firstOrNull { it.first.containsMatchIn(tagArea) }?.second
    }

    private fun episodeTagEnd(name: String): Int =
        (SXXEXX.find(name) ?: NXNN.find(name))?.range?.last?.plus(1) ?: 0

    private val INTRO_CHAPTER = Regex("""(?i)^\W*(?:intro(?:duction)?|opening(?: credits| theme| titles?)?|op(?: ?\d+)?|title sequence|main titles?|theme song)\W*$""")
    private val END_CREDITS_CHAPTER = Regex("""(?i)^\W*(?:end(?:ing)? credits?|closing credits?|credits?|outro)\W*$""")

    fun isIntroChapter(title: String): Boolean = INTRO_CHAPTER.matches(title.trim())
    fun isEndCreditsChapter(title: String): Boolean = END_CREDITS_CHAPTER.matches(title.trim())

    /** Turns one shared stretch of audio into a skip button, or null when it does not look like an intro. */
    fun classify(match: IntroMatcher.Match, sameShow: Boolean, service: String?): SkipSegment? {
        val length = match.lengthMs
        return when {
            match.startMs <= 12_000 && length in 2_500..19_999 && (service != null || (sameShow && length < 15_000)) ->
                SkipSegment(match.startMs, match.endMs, if (service != null) "Skip $service Intro" else "Skip Logo", true)
            sameShow && length in 15_000..150_000 ->
                SkipSegment(match.startMs, match.endMs, "Skip Intro", false)
            else -> null
        }
    }
}

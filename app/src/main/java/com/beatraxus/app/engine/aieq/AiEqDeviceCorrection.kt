package com.beatraxus.app.engine.aieq

import com.beatraxus.app.model.OutputDeviceLabels
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

/**
 * Pure-Kotlin (no Android) logic for the device side of the AI EQ: what a device's default EQ is, how to find it,
 * and how to turn a parametric AutoEq profile into the ten AI EQ bands.
 */
object AiEqDeviceCorrection {
    /** The device curve never moves a band further than this; the song's own EQ does the rest. */
    const val MAX_DEVICE_DB = 6f

    private const val SHELF_Q = 0.707
    private const val SAMPLES_PER_BAND = 5
    private const val MATCH_THRESHOLD = 0.6f
    private const val STRONG_MATCH = 0.8f

    enum class BandType { PEAK, LOW_SHELF, HIGH_SHELF }

    /** One parametric filter of an AutoEq profile. */
    data class Band(val freqHz: Float, val gainDb: Float, val q: Float, val type: BandType = BandType.PEAK)

    // ---- Parametric profile -> ten bands ----------------------------------------------------------------------

    /** Combined response of [bands] in dB at [freqHz] (analog biquad prototypes, which match the DSP well below 16 kHz). */
    fun responseDb(bands: List<Band>, freqHz: Float): Float {
        var totalDb = 0.0
        for (b in bands) {
            if (b.freqHz <= 0f || b.gainDb == 0f) continue
            val a = 10.0.pow(b.gainDb / 40.0)
            val x = freqHz.toDouble() / b.freqHz
            val x2 = x * x
            val q = max(if (b.type == BandType.PEAK) b.q.toDouble() else SHELF_Q, 0.1)
            val power = when (b.type) {
                BandType.PEAK -> {
                    val base = (1.0 - x2) * (1.0 - x2)
                    (base + (x * a / q).pow(2)) / (base + (x / (a * q)).pow(2))
                }
                BandType.LOW_SHELF -> {
                    val k = x2 * a / (q * q)
                    a * a * (((a - x2) * (a - x2)) + k) / (((1.0 - a * x2) * (1.0 - a * x2)) + k)
                }
                BandType.HIGH_SHELF -> {
                    val k = x2 * a / (q * q)
                    a * a * (((1.0 - a * x2) * (1.0 - a * x2)) + k) / (((a - x2) * (a - x2)) + k)
                }
            }
            totalDb += 10.0 * log10(power)
        }
        return totalDb.toFloat()
    }

    /**
     * The profile as ten gains. Each AI EQ band is about an octave wide, so a band takes the average response over
     * +/- a third of an octave rather than one point (a narrow notch must not become a deep band). The overall level
     * is removed - only the shape matters, loudness is handled by the headroom control - and the result is limited
     * to +/- [MAX_DEVICE_DB].
     */
    fun sampleCurve(bands: List<Band>): FloatArray {
        val centers = AiEqKnowledge.BAND_FREQUENCIES
        val raw = FloatArray(centers.size) { i ->
            var sum = 0f
            for (k in 0 until SAMPLES_PER_BAND) {
                val octaves = ((k.toFloat() / (SAMPLES_PER_BAND - 1)) - 0.5f) * (2f / 3f)
                sum += responseDb(bands, centers[i] * 2f.pow(octaves))
            }
            sum / SAMPLES_PER_BAND
        }
        val mean = raw.average().toFloat()
        return FloatArray(raw.size) { (raw[it] - mean).coerceIn(-MAX_DEVICE_DB, MAX_DEVICE_DB) }
    }

    // ---- Typical curves per kind of device --------------------------------------------------------------------

    /**
     * What a kind of device usually needs, on 31 Hz ... 16 kHz. Only used when the exact model has no measurement.
     * Phone speakers cannot reproduce sub-bass (boosting it only distorts); sealed IEMs exaggerate bass and have a
     * 5-8 kHz peak; open-back headphones roll off in the sub-bass; Bluetooth codecs roll off the top octave.
     */
    fun classDefault(kind: AiEqDeviceKind): FloatArray = when (kind) {
        AiEqDeviceKind.SPEAKER -> floatArrayOf(-2.5f, -1.8f, 0.4f, 1.2f, 0.6f, 0f, 0f, -0.5f, -0.2f, -0.5f)
        AiEqDeviceKind.IEM -> floatArrayOf(-1.2f, -0.8f, -0.3f, 0f, 0f, 0f, 0.2f, -0.6f, -0.5f, 0f)
        AiEqDeviceKind.HEADPHONE -> floatArrayOf(0.4f, 0.3f, 0.1f, 0f, 0f, 0f, 0f, -0.2f, 0f, 0f)
        AiEqDeviceKind.OPEN_BACK -> floatArrayOf(1.4f, 1.0f, 0.4f, 0f, 0f, 0f, 0f, 0f, 0.2f, 0f)
        AiEqDeviceKind.BLUETOOTH -> floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, -0.2f, -0.5f, -0.9f)
        AiEqDeviceKind.HDMI, AiEqDeviceKind.UNKNOWN -> FloatArray(AiEqKnowledge.BAND_COUNT)
    }

    /** One-line reason shown next to the song's EQ when only a typical curve is used. */
    fun classReason(kind: AiEqDeviceKind): String = when (kind) {
        AiEqDeviceKind.SPEAKER -> "Speaker: small drivers can't play deep bass, so sub-bass is trimmed and the low mids lifted"
        AiEqDeviceKind.IEM -> "IEM: sealed in-ears exaggerate bass, so the low end is eased and the 4-8 kHz peak softened"
        AiEqDeviceKind.HEADPHONE -> "Headphones: a touch of bass to offset typical closed-back roll-off"
        AiEqDeviceKind.OPEN_BACK -> "Open-back: sub-bass is lifted to offset the roll-off open designs have"
        AiEqDeviceKind.BLUETOOTH -> "Bluetooth: the top octave is eased because wireless codecs roll it off"
        AiEqDeviceKind.HDMI, AiEqDeviceKind.UNKNOWN -> ""
    }

    // ---- Guessing the kind from a model name ------------------------------------------------------------------

    private val OPEN_BACK_COMPACT = listOf(
        "hd600", "hd650", "hd660", "hd800", "hd58x", "hd6xx", "dt990", "dt880", "k701", "k702", "k712",
        "he400", "he500", "he560", "arya", "sundara", "ananda", "editionxs", "focalclear", "elex", "openback"
    )
    private val IEM_COMPACT = listOf(
        "moondrop", "truthear", "simgot", "tangzu", "letshuoer", "thieaudio", "softears", "hidizs", "tripowin",
        "campfire", "etymotic", "westone", "64audio", "empireears", "uniquemelody", "dunu", "fiiofh", "fiiofd",
        "fiiofa", "fiiojh", "shozy", "nicehck", "ziigaat", "inear", "kefine", "kbear", "bqeyz", "oriolus", "visionears"
    )
    private val IEM_TOKENS = setOf("iem", "iems", "kz", "cca", "7hz", "kiwi", "ikko", "blon", "tin", "qdc")
    private val IEM_PATTERNS = listOf(Regex("\\bie ?\\d{2,3}\\b"), Regex("\\bse ?\\d{3}\\b"), Regex("\\ber ?[24]\\w*\\b"))
    private val HEADPHONE_COMPACT = listOf(
        "headphone", "wh1000", "momentum", "airpodsmax", "qc35", "qc45", "athm", "dt770", "hd25", "hd280", "k371", "overear", "onear"
    )

    /** Best guess of what a model name is, or null when nothing about it says. */
    fun kindFromName(name: String): AiEqDeviceKind? {
        val lower = name.lowercase()
        val compact = lower.filter { it.isLetterOrDigit() }
        if (compact.isEmpty()) return null
        val words = lower.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }.toSet()
        return when {
            OPEN_BACK_COMPACT.any { compact.contains(it) } -> AiEqDeviceKind.OPEN_BACK
            IEM_TOKENS.any { it in words } || IEM_COMPACT.any { compact.contains(it) } ||
                IEM_PATTERNS.any { it.containsMatchIn(lower) } -> AiEqDeviceKind.IEM
            HEADPHONE_COMPACT.any { compact.contains(it) } -> AiEqDeviceKind.HEADPHONE
            else -> null
        }
    }

    // ---- Finding a model in the AutoEq list -------------------------------------------------------------------

    private val STOP_WORDS = setOf(
        "headphones", "headphone", "earphones", "earphone", "earbuds", "earbud", "wireless", "bluetooth",
        "iem", "iems", "in", "ear", "over", "on", "the", "and", "with"
    )

    /** Meaningful lower-case words of a model name: no stop words, no "(Alt)" suffix, no possessive "'s". */
    fun tokens(name: String): List<String> {
        val cleaned = name.lowercase()
            .replace('’', '\'')
            .replace("'s ", " ")
            .replace(Regex("\\(.*?\\)"), " ")
        return cleaned.split(Regex("[^a-z0-9]+")).filter {
            it.isNotEmpty() && it !in STOP_WORDS && (it.length > 1 || it[0].isDigit())
        }
    }

    private fun compact(name: String) = name.lowercase().filter { it.isLetterOrDigit() }

    /**
     * Index of the entry of [candidates] that [query] names, or null when none does (or it is ambiguous: "Sony"
     * must not pick one of many Sony models). Equal names match at once; otherwise words are compared, and numbers
     * must agree exactly so "Aria" never becomes "Aria 2" and "AirPods Pro 2" never becomes "AirPods Pro".
     */
    fun bestMatch(query: String, candidates: List<String>): Int? {
        val queryCompact = compact(query)
        if (queryCompact.isEmpty()) return null
        candidates.indexOfFirst { it.equals(query.trim(), ignoreCase = true) }.takeIf { it >= 0 }?.let { return it }
        candidates.indexOfFirst { compact(it) == queryCompact }.takeIf { it >= 0 }?.let { return it }

        // A model code typed without its hyphen or brand ("WH1000XM4") inside exactly one list entry.
        if (queryCompact.length >= 5 && queryCompact.any { it.isDigit() }) {
            val containing = candidates.indices.filter { compact(candidates[it]).contains(queryCompact) }
            if (containing.size == 1) return containing[0]
        }

        val q = tokens(query).toSet()
        if (q.isEmpty()) return null
        val qDigits = q.filter { t -> t.any { it.isDigit() } }.toSet()

        var best = 0f
        val winners = ArrayList<Int>()
        candidates.forEachIndexed { index, name ->
            val p = tokens(name).toSet()
            if (p.isEmpty()) return@forEachIndexed
            if (p.filter { t -> t.any { it.isDigit() } }.toSet() != qDigits) return@forEachIndexed
            val overlap = q.count { it in p }
            if (overlap == 0) return@forEachIndexed
            val score = 2f * overlap / (q.size + p.size)
            if (score < MATCH_THRESHOLD) return@forEachIndexed
            // Every word of the shorter name must be in the longer one ("Aria" in "Moondrop Aria"), or the names must
            // be nearly identical. Sharing only a brand and a number ("Aria 2" / "Blessing 2") is not a match.
            val subset = overlap == minOf(q.size, p.size)
            if (!subset && score < STRONG_MATCH) return@forEachIndexed
            when {
                score > best + 1e-6f -> { best = score; winners.clear(); winners.add(index) }
                score > best - 1e-6f -> winners.add(index)
            }
        }
        if (winners.size > 1) {
            // "X" and "X (Alt)" are the same model: the plain entry wins a tie.
            val plain = winners.filter { '(' !in candidates[it] }
            return if (plain.size == 1) plain[0] else null
        }
        return winners.firstOrNull()
    }

    // ---- Putting it together ----------------------------------------------------------------------------------

    /**
     * Works out the default EQ of the current output.
     *
     *  1. An AutoEq profile the user chose for this output wins (they asked for it).
     *  2. Else the IEM / headphone paired with the output (or, on Bluetooth and wired, the device's own name) is looked
     *     up in the AutoEq list and its measured correction is used.
     *  3. Else a typical curve for what the device is: speaker, IEM, open-back, Bluetooth...
     *  4. Else nothing - a DAC with no pairing says nothing about what is plugged into it.
     */
    fun resolve(
        deviceId: String,
        route: AiEqRoute,
        routeName: String,
        pairedName: String,
        userProfileName: String?,
        userProfileBands: List<Band>?,
        candidateNames: List<String>,
        candidateBands: (Int) -> List<Band>,
        /** True when the list marks entry [Int] as an in-ear monitor. */
        candidateInEar: (Int) -> Boolean = { false }
    ): AiEqDevice {
        val paired = pairedName.trim()
        val label = OutputDeviceLabels.compose(routeName, paired)
        // Only Bluetooth and wired outputs name the headphone themselves; a USB DAC names the DAC.
        val lookupName = when {
            paired.isNotEmpty() -> paired
            route == AiEqRoute.BLUETOOTH || route == AiEqRoute.WIRED -> routeName.trim()
            else -> ""
        }
        val routeKind = when (route) {
            AiEqRoute.SPEAKER -> AiEqDeviceKind.SPEAKER
            AiEqRoute.BLUETOOTH -> AiEqDeviceKind.BLUETOOTH
            AiEqRoute.HDMI -> AiEqDeviceKind.HDMI
            else -> AiEqDeviceKind.UNKNOWN
        }

        fun device(kind: AiEqDeviceKind, curve: FloatArray, source: AiEqCurveSource, matched: String) = AiEqDevice(
            key = "$deviceId|$paired|${source.name}|$matched",
            label = label, routeName = routeName, transducerName = paired,
            kind = kind, curve = curve, source = source, matchedName = matched
        )

        if (!userProfileBands.isNullOrEmpty()) {
            val kind = kindFromName(paired.ifEmpty { userProfileName.orEmpty() }) ?: AiEqDeviceKind.HEADPHONE
            return device(kind, sampleCurve(userProfileBands), AiEqCurveSource.USER_PROFILE, userProfileName.orEmpty())
        }

        if (route == AiEqRoute.SPEAKER) {
            return device(AiEqDeviceKind.SPEAKER, classDefault(AiEqDeviceKind.SPEAKER), AiEqCurveSource.CLASS_DEFAULT, "")
        }

        if (lookupName.isNotEmpty()) {
            val index = bestMatch(lookupName, candidateNames)
            if (index != null) {
                val matched = candidateNames[index]
                val bands = candidateBands(index)
                if (bands.isNotEmpty()) {
                    val kind = if (candidateInEar(index)) AiEqDeviceKind.IEM
                        else kindFromName(matched) ?: kindFromName(lookupName)
                        ?: if (route == AiEqRoute.BLUETOOTH) AiEqDeviceKind.BLUETOOTH else AiEqDeviceKind.HEADPHONE
                    return device(kind, sampleCurve(bands), AiEqCurveSource.AUTOEQ_MATCH, matched)
                }
            }
        }

        val kind = kindFromName(lookupName) ?: routeKind
        val curve = classDefault(kind)
        return if (curve.any { it != 0f }) device(kind, curve, AiEqCurveSource.CLASS_DEFAULT, "")
        else device(kind, curve, AiEqCurveSource.NONE, "")
    }
}

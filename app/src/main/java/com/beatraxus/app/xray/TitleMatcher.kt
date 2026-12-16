package com.beatraxus.app.xray

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Confidence scoring for TMDB candidates. Pure and deterministic.
 *
 * confidence = nameScore + yearAdjustment + languageBonus + kindAdjustment + popularityTieBreak, clamped to 0..1.
 *  - nameScore: best similarity between any query variant and any known name (title, original title,
 *    alternative/translated titles). Exact = 1.0; partial containment needs >= 2 shared tokens.
 *  - A year more than one off is a strong negative, so "Dune 1984" never silently becomes "Dune (2021)".
 */
object TitleMatcher {
    const val ACCEPT_THRESHOLD = 0.80
    /** Two different titles closer than this are reported as ambiguous instead of guessing. */
    const val AMBIGUITY_MARGIN = 0.05

    /** [raw] is unclamped so strong matches stay ordered; [confidence] is the 0..1 value shown and thresholded. */
    data class Scored(val candidate: TmdbCandidate, val raw: Double, val nameScore: Double) {
        val confidence: Double get() = raw.coerceIn(0.0, 1.0)
    }

    sealed class Decision {
        data class Accepted(val best: Scored) : Decision()
        data class Ambiguous(val top: List<Scored>) : Decision()
        data class Rejected(val top: List<Scored>) : Decision()
    }

    fun similarity(a: String, b: String): Double {
        val na = TitleParser.normalize(a)
        val nb = TitleParser.normalize(b)
        if (na.isEmpty() || nb.isEmpty()) return 0.0
        if (na == nb) return 1.0
        val ta = na.split(' ').toSet()
        val tb = nb.split(' ').toSet()
        val shared = ta.intersect(tb).size
        if (shared == 0) return 0.0
        val dice = 2.0 * shared / (ta.size + tb.size)
        val shorter = if (ta.size <= tb.size) ta else tb
        val longer = if (ta.size <= tb.size) tb else ta
        // Containment of a multi-word title inside a longer one is a plausible subtitle relationship.
        if (shorter.size >= 2 && longer.containsAll(shorter)) {
            return max(dice, 0.80 + 0.10 * shorter.size / longer.size)
        }
        return dice
    }

    fun nameScore(variants: List<String>, candidate: TmdbCandidate): Double {
        var best = 0.0
        variants.forEachIndexed { i, v ->
            val weight = if (i == 0) 1.0 else 0.92
            for (name in candidate.allNames()) best = max(best, similarity(v, name) * weight)
        }
        return best
    }

    fun score(parsed: ParsedTitle, variants: List<String>, c: TmdbCandidate): Scored {
        val name = nameScore(variants, c)
        var adj = 0.0
        if (parsed.year != null && c.year != null) {
            adj += when (abs(parsed.year - c.year)) {
                0 -> 0.10
                1 -> 0.04 // regional release dates differ by a year regularly
                else -> -0.25
            }
        }
        if (c.originalLanguage.isNotBlank() && c.originalLanguage in parsed.languageHints) adj += 0.08
        if (c.kind != parsed.kind) adj -= 0.30
        adj += min(0.02, c.popularity / 5000.0)
        return Scored(c, name + adj, name)
    }

    fun decide(parsed: ParsedTitle, candidates: List<TmdbCandidate>): Decision {
        val variants = TitleParser.variants(parsed.query)
        val scored = candidates.map { score(parsed, variants, it) }.sortedByDescending { it.raw }
        val best = scored.firstOrNull() ?: return Decision.Rejected(emptyList())
        if (best.confidence < ACCEPT_THRESHOLD) return Decision.Rejected(scored.take(3))
        val rival = scored.firstOrNull {
            it.candidate.id != best.candidate.id && it.confidence >= ACCEPT_THRESHOLD &&
                best.raw - it.raw <= AMBIGUITY_MARGIN &&
                // Same name but different years only count as a rival when the file named no year.
                (parsed.year == null || it.candidate.year == best.candidate.year || it.candidate.year == null)
        }
        return if (rival != null) Decision.Ambiguous(scored.take(3)) else Decision.Accepted(best)
    }
}

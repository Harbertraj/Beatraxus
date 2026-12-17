package com.beatraxus.app.xray

import kotlin.math.abs

/**
 * Streaming scene-boundary logic for the local detector, kept free of Android types so it can be
 * unit tested. The detector feeds it small grayscale thumbnails sampled in time order; it decides
 * whether a boundary occurred and of which kind.
 *
 * Kinds:
 *  - HARD_CUT: the difference between consecutive samples jumps above [hardThreshold].
 *  - BLACK: a near-black sample after a non-black one (fade/transition through black).
 *  - GRADUAL: no single jump, but the sample has drifted far from the frame at the last boundary
 *    ([gradualThreshold]), which catches dissolves and slow pans between locations.
 * A candidate is ignored when it is closer than [minGapMs] to the previous boundary, or when the frame is a
 * near duplicate of the last accepted scene's frame (fade-out/fade-in back to the same shot).
 */
class SceneBoundaryTracker(
    private val minGapMs: Long = 12_000L,
    private val hardThreshold: Double = 15.0,
    private val gradualThreshold: Double = 28.0,
    private val duplicateThreshold: Double = 3.0,
    private val blackLuma: Double = 12.0
) {
    enum class Kind { HARD_CUT, BLACK, GRADUAL }

    /** [strength] is how big the picture change was (0..100); used to keep the most important boundaries. */
    data class Boundary(val timeMs: Long, val kind: Kind, val strength: Double = 0.0)

    private var previous: IntArray? = null
    private var anchor: IntArray? = null // frame at the last accepted boundary
    private var lastBoundaryMs = Long.MIN_VALUE / 2
    private var previousWasBlack = false

    /** The sample at [timeMs] looked like the previous one; returns the boundary it triggers, or null. */
    fun onSample(timeMs: Long, gray: IntArray): Boundary? {
        val prev = previous ?: anchor
        val black = meanLuma(gray) < blackLuma
        var result: Boundary? = null
        if (prev != null && gray.size == prev.size) {
            val stepDiff = difference(prev, gray)
            val anchorDiff = anchor?.takeIf { it.size == gray.size }?.let { difference(it, gray) } ?: 0.0
            val kind = when {
                stepDiff > hardThreshold -> Kind.HARD_CUT
                !black && previousWasBlack && stepDiff > hardThreshold / 2 -> Kind.BLACK
                anchorDiff > gradualThreshold -> Kind.GRADUAL
                else -> null
            }
            val farEnough = timeMs - lastBoundaryMs >= minGapMs
            val duplicate = anchor?.takeIf { it.size == gray.size }?.let { difference(it, gray) < duplicateThreshold } ?: false
            // Never start a scene on a black frame: wait for the next real picture.
            if (kind != null && farEnough && !duplicate && !black) {
                result = Boundary(timeMs, kind, maxOf(stepDiff, anchorDiff))
                anchor = gray
                lastBoundaryMs = timeMs
            }
        } else if (prev == null && !black) {
            anchor = gray
        }
        previous = gray
        previousWasBlack = black
        return result
    }

    /** Seeds the very first scene (time 0) so duplicates and gradual drift are measured against it. */
    fun seed(timeMs: Long, gray: IntArray) {
        anchor = gray
        lastBoundaryMs = timeMs
    }

    companion object {
        fun meanLuma(gray: IntArray): Double {
            if (gray.isEmpty()) return 0.0
            var sum = 0L
            for (v in gray) sum += v
            return sum.toDouble() / gray.size
        }

        /** Mean absolute difference as a percentage of full scale (0..100). */
        fun difference(a: IntArray, b: IntArray): Double {
            var sum = 0L
            for (i in a.indices) sum += abs(a[i] - b[i])
            return (sum.toDouble() / a.size) / 2.55
        }
    }
}

/** Refines a coarse boundary to the earliest changed sample using a bounded bisection. */
object BoundaryRefiner {
    /**
     * Given a changed pair of coarse samples at [beforeMs] (old scene) and [afterMs] (new scene), finds the first time
     * whose frame already belongs to the new scene using at most [maxSteps] probes of [probeChanged].
     * [probeChanged] must return true when the frame at that time differs from the old scene.
     */
    fun refine(beforeMs: Long, afterMs: Long, maxSteps: Int, probeChanged: (Long) -> Boolean): Long {
        var lo = beforeMs
        var hi = afterMs
        var steps = 0
        while (hi - lo > 250L && steps < maxSteps) {
            val mid = lo + (hi - lo) / 2
            if (probeChanged(mid)) hi = mid else lo = mid
            steps++
        }
        return hi
    }
}

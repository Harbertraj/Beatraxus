package com.beatraxus.app.fpsbooster

/**
 * Warm start of the optical-flow search: the motion found for the previous pair is the first guess for the next one
 * (see "Warm start" in assets/fpsbooster/flow_search.frag and docs/FPS_BOOSTER.md). Video motion is smooth from frame to
 * frame, so the guess is usually already close; the search then only has to confirm and refine it, which costs less GPU
 * time and keeps the vectors steadier from one pair to the next.
 *
 * The shader falls back to the full search by itself where the guess no longer matches, and after a hard cut or a whip
 * pan (it reads the previous pair's own cut verdict). This object decides the part only the CPU knows: whether the pair
 * is the direct successor of the previous one at all, and how the guess has to be scaled. Pure Kotlin so it is unit
 * tested on the JVM; the harness mirror is `WARM_START` / `WARM_RATIO` in tools/fpsbooster_harness/new_engine.py.
 */
object FlowWarmStart {
    /**
     * Master switch. On by default. Set to false to get exactly the old search back: the renderer then sends a prior
     * scale of 0 and flow_search.frag runs the same code path as before (checked bit for bit in the desktop harness).
     */
    const val ENABLED = true

    /** The new pair's frame interval over the previous pair's must lie in this range, else the old motion is not a guess. */
    const val MIN_RATIO = 0.4f
    const val MAX_RATIO = 2.5f

    /**
     * Factor for the previous pair's motion, or 0 when there is no usable prior. A displacement grows with the frame
     * interval, so the old displacement is scaled by new / previous interval (a mid frame halves the interval, a real
     * frame after two mid frames doubles it).
     *
     * @param directSuccessor the new pair starts with the frame the previous pair ended with, in the same sequence, and
     *   the previous estimate finished (no seek, pause, skipped pair or quality change in between)
     * @param prevDtNs frame interval of the previous pair; @param newDtNs frame interval of the new pair
     */
    fun ratio(enabled: Boolean, directSuccessor: Boolean, prevDtNs: Long, newDtNs: Long): Float {
        if (!enabled || !directSuccessor || prevDtNs <= 0L || newDtNs <= 0L) return 0f
        val r = newDtNs.toFloat() / prevDtNs.toFloat()
        return if (r in MIN_RATIO..MAX_RATIO) r else 0f
    }

    /** Signed factor the search shader gets: the previous backward field negated for the forward search, as is for the backward one. */
    fun shaderScale(ratio: Float, forward: Boolean): Float = if (ratio <= 0f) 0f else if (forward) -ratio else ratio
}

package com.beatraxus.app.depth3d.ai

import kotlin.math.abs

/**
 * Turns the raw model output into a steady 0..1 depth map (1 = near) and keeps it steady between inferences.
 *
 * The model's depth has no fixed scale: it is relative and shifts from frame to frame. So each map is first
 * stretched between its 2nd and 98th percentile, then blended with the previous one. A cut to another scene is
 * detected from the picture itself and drops the history, so the new scene is not mixed with the old depth.
 *
 * Plain Kotlin on arrays, no Android types: it is unit tested on the JVM. Not thread safe; one worker uses it.
 */
class DepthTemporalFilter(private val width: Int, private val height: Int) {
    private val previous = FloatArray(width * height)
    private var hasPrevious = false
    private val grid = FloatArray(GRID_W * GRID_H)
    private val previousGrid = FloatArray(GRID_W * GRID_H)
    private var hasGrid = false
    private val histogram = IntArray(BINS)

    /** True when [rgba] (width x height, 4 bytes a pixel) shows a different scene than the last one given. */
    fun isSceneChange(rgba: ByteArray): Boolean {
        for (gy in 0 until GRID_H) for (gx in 0 until GRID_W) {
            val x = ((gx + 0.5f) / GRID_W * width).toInt().coerceIn(0, width - 1)
            val y = ((gy + 0.5f) / GRID_H * height).toInt().coerceIn(0, height - 1)
            val i = (y * width + x) * 4
            val r = rgba[i].toInt() and 0xFF
            val g = rgba[i + 1].toInt() and 0xFF
            val b = rgba[i + 2].toInt() and 0xFF
            grid[gy * GRID_W + gx] = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
        }
        var changed = false
        if (hasGrid) {
            var sum = 0f
            for (i in grid.indices) sum += abs(grid[i] - previousGrid[i])
            changed = sum / grid.size > SCENE_CHANGE
        }
        grid.copyInto(previousGrid)
        hasGrid = true
        return changed
    }

    /**
     * Normalises [raw] into [out] (both width * height) and smooths it over time.
     * [reset] drops the history first (scene cut, seek, new video).
     */
    fun process(raw: FloatArray, out: FloatArray, reset: Boolean) {
        if (reset) hasPrevious = false
        normalise(raw, out)
        if (hasPrevious) {
            for (i in out.indices) out[i] = previous[i] + (out[i] - previous[i]) * BLEND
        }
        out.copyInto(previous)
        hasPrevious = true
    }

    /** Forgets everything; the next map is taken as it comes. */
    fun reset() {
        hasPrevious = false
        hasGrid = false
    }

    private fun normalise(raw: FloatArray, out: FloatArray) {
        var min = Float.MAX_VALUE
        var max = -Float.MAX_VALUE
        for (v in raw) {
            if (v < min) min = v
            if (v > max) max = v
        }
        val span = max - min
        if (!(span > 1e-6f)) { // flat or not a number: no depth rather than noise
            out.fill(0.5f)
            return
        }
        histogram.fill(0)
        val scale = (BINS - 1) / span
        for (v in raw) histogram[((v - min) * scale).toInt().coerceIn(0, BINS - 1)]++
        val lowCount = (raw.size * 0.02f).toInt()
        val highCount = (raw.size * 0.98f).toInt()
        var cumulative = 0
        var lowBin = 0
        var highBin = BINS - 1
        var foundLow = false
        for (b in 0 until BINS) {
            cumulative += histogram[b]
            if (!foundLow && cumulative > lowCount) { lowBin = b; foundLow = true }
            if (cumulative >= highCount) { highBin = b; break }
        }
        val low = min + lowBin / scale
        val high = min + (highBin + 1) / scale
        val range = (high - low).coerceAtLeast(span * 0.05f)
        for (i in raw.indices) out[i] = ((raw[i] - low) / range).coerceIn(0f, 1f)
    }

    companion object {
        private const val BINS = 256
        private const val GRID_W = 16
        private const val GRID_H = 9
        /** Mean brightness change of the sample grid (0..1) above which a frame counts as a new scene. */
        const val SCENE_CHANGE = 0.12f
        /** Share of the new map taken per inference. Lower is steadier but slower to follow movement. */
        const val BLEND = 0.55f
    }
}

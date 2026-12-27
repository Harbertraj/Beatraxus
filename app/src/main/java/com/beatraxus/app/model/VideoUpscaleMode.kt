package com.beatraxus.app.model

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Video upscaler: redraws every frame on the GPU at a higher resolution than the file, so low-resolution video
 * looks cleaner on a high-resolution screen.
 *
 * These are lightweight shaders (AMD FSR 1, not the neural-network upscalers of desktop players), so they run on
 * ordinary phones.
 */
enum class VideoUpscaleMode(val label: String, val description: String) {
    OFF("Off", "Show the picture at the size the video has; the screen scales it"),

    /** Low-resolution clean-up, FSR 1 scaling and sharpening. */
    CLEAN("Clean upscale", "Reduces noise in low-resolution video, then FSR 1 upscaling and sharpening. Best for movies and live action"),

    /** The same, with extra smoothing along edges. */
    EDGE("Edge-smooth", "Like Clean upscale, with extra smoothing of jagged lines. Best for anime, cartoons and low-resolution video"),

    /** Anime4K neural networks, then FSR 1 for what is left of the way to the screen size. */
    AI("AI upscale (anime)", "Anime4K neural network for video up to 720p. Made for anime and cartoons; uses much more GPU"),

    /** FSRCNNX neural network on the brightness channel, then FSR 1 for the rest of the way. */
    AI_LIVE("AI upscale (live action)", "FSRCNNX neural network for video up to 576p. Trained on real pictures; uses much more GPU");

    val isOn: Boolean get() = this != OFF

    /** Shader switch value: 0 = off, 1 = clean, 2 = edge-smooth, 3 = AI (anime), 4 = AI (live action). */
    val shaderValue: Int get() = ordinal

    companion object {
        const val PREF_KEY = "video_upscale_mode"
        const val STRENGTH_KEY = "video_upscale_strength"
        const val DEFAULT_STRENGTH = 0.5f

        fun fromName(name: String?): VideoUpscaleMode = entries.firstOrNull { it.name == name } ?: OFF
    }
}

/** Decides how large the processed frame is. Pure maths so it can be unit tested. */
object UpscaleSizing {
    /** Never draw more pixels than a 4K frame, whatever the screen says. */
    const val MAX_OUTPUT_PIXELS = 3840L * 2160L

    /** How strongly to clean a frame before enlarging it (0..1): the smaller the video, the more it needs. */
    fun cleanupAmount(inputWidth: Int, inputHeight: Int): Float {
        val shortSide = min(inputWidth, inputHeight)
        return when {
            shortSide <= 360 -> 0.7f
            shortSide <= 480 -> 0.5f
            shortSide <= 720 -> 0.3f
            else -> 0f
        }
    }

    /**
     * The Anime4K files (assets/anime4k) to run one after another, or none when the video is too large for the network
     * to keep up with, or is not enlarged enough to matter.
     */
    fun aiStages(inputWidth: Int, inputHeight: Int, outputWidth: Int): List<String> {
        val pixels = inputWidth.toLong() * inputHeight
        if (pixels <= 0 || pixels > 1280L * 720L || outputWidth <= inputWidth * 1.2f) return emptyList()
        val size = if (min(inputWidth, inputHeight) <= 480) "M" else "S"
        val stages = mutableListOf("Restore_CNN_$size", "Upscale_CNN_x2_$size")
        // a very small video is still far from the screen after one doubling
        if (outputWidth > inputWidth * 2 * 1.2f && pixels * 4 <= 1280L * 720L) stages += "Upscale_CNN_x2_S"
        return stages
    }

    /** The largest input the live-action network is run on: it is heavier than the anime one. */
    const val MAX_LIVE_AI_PIXELS = 1024L * 576L

    /** The live-action network doubles the frame once, when the video is small enough and is enlarged enough. */
    fun liveAiRuns(inputWidth: Int, inputHeight: Int, outputWidth: Int): Boolean {
        val pixels = inputWidth.toLong() * inputHeight
        return pixels in 1..MAX_LIVE_AI_PIXELS && outputWidth > inputWidth * 1.3f
    }

    /** Whether a new on-screen size of the video differs enough from [old] to redraw at it. */
    fun sizeChanged(old: Pair<Int, Int>?, new: Pair<Int, Int>): Boolean {
        if (new.first <= 0 || new.second <= 0) return false
        if (old == null) return true
        return kotlin.math.abs(new.first - old.first) > old.first * 0.08f ||
            kotlin.math.abs(new.second - old.second) > old.second * 0.08f
    }

    /**
     * The size the frame is shown at when it fits the screen, so it is scaled once, by the shader, and sharpened at
     * that size. Drawing any other size makes the screen scale it again, which blurs the sharpening away.
     * A frame larger than the screen is shrunk, a smaller one enlarged.
     */
    fun outputSize(inputWidth: Int, inputHeight: Int, displayLongSide: Int, displayShortSide: Int): Pair<Int, Int> {
        if (inputWidth <= 0 || inputHeight <= 0 || displayLongSide <= 0 || displayShortSide <= 0) return inputWidth to inputHeight
        var scale = min(
            displayLongSide.toDouble() / max(inputWidth, inputHeight),
            displayShortSide.toDouble() / min(inputWidth, inputHeight)
        )
        val area = inputWidth.toDouble() * inputHeight * scale * scale
        if (area > MAX_OUTPUT_PIXELS) scale = kotlin.math.sqrt(MAX_OUTPUT_PIXELS / (inputWidth.toDouble() * inputHeight))
        if (kotlin.math.abs(scale - 1.0) < 0.02) return inputWidth to inputHeight
        return (inputWidth * scale).roundToInt().coerceAtLeast(1) to (inputHeight * scale).roundToInt().coerceAtLeast(1)
    }
}

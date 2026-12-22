package com.beatraxus.app.model

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Video upscaler: redraws every frame on the GPU at a higher resolution than the file, so low-resolution video
 * looks cleaner on a high-resolution screen.
 *
 * These are lightweight single-pass shaders (not the heavy neural-network upscalers of desktop players), so they
 * run on ordinary phones.
 */
enum class VideoUpscaleMode(val label: String, val description: String) {
    OFF("Off", "Show the picture at the size the video has; the screen scales it"),

    /** Catmull-Rom bicubic scaling followed by a limited sharpen. */
    CLEAN("Clean upscale", "Smooth bicubic scaling with gentle sharpening. Best for movies and live action"),

    /** Edge-directed smoothing on top of the bicubic result, then the same sharpen. */
    EDGE("Edge-smooth", "Smooths jagged diagonal lines along their edges, then sharpens. Best for anime, cartoons and low-resolution video");

    val isOn: Boolean get() = this != OFF

    /** Shader switch value: 0 = off, 1 = clean, 2 = edge-smooth. */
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

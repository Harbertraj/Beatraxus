package com.beatraxus.app.upscale

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import com.beatraxus.app.model.VideoUpscaleMode

/**
 * The player's one picture effect: scaling to the size the video is shown at, contrast adaptive sharpening and gamma.
 * Every value is read on every frame, so it can change while the video plays; the output size is fixed at start.
 *
 * [strength] is the upscaler's sharpening (used while [mode] is on), [sharpness] the Color Grading slider (both 0..1).
 * [gamma] 1 = off, above 1 brightens the mid-tones.
 */
@UnstableApi
class VideoUpscaleEffect(
    @Volatile var mode: VideoUpscaleMode,
    @Volatile var strength: Float,
    @Volatile var sharpness: Float = 0f,
    @Volatile var gamma: Float = 1f,
    /** The size the video is shown at, in screen pixels; null until the player view has been laid out. */
    val viewSize: Pair<Int, Int>? = null
) : GlEffect {
    /** Split screen: the left half is drawn without the upscaler, to see what it changes. */
    @Volatile var compare: Boolean = false

    /** What the shader is really doing, for the upscaler sheet. Empty until a frame has been drawn. */
    @Volatile var status: String = ""

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        val metrics = context.resources.displayMetrics
        val (w, h) = viewSize ?: (metrics.widthPixels to metrics.heightPixels)
        return VideoUpscaleShaderProgram(context.applicationContext, useHdr, this, maxOf(w, h), minOf(w, h))
    }
}

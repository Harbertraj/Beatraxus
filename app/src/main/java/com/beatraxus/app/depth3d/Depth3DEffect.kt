package com.beatraxus.app.depth3d

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import com.beatraxus.app.depth3d.ai.Depth3DRuntime
import com.beatraxus.app.depth3d.ai.Depth3DStatus
import com.beatraxus.app.depth3d.ai.DepthFrameProcessor
import com.beatraxus.app.depth3d.gl.Depth3DShaderProgram

/**
 * A [GlEffect] that gives each frame depth from an AI depth map. [settings] and the parallax view position are read
 * on every frame, so sliders work while the video plays.
 *
 * One effect lives as long as the player; the GL program is made again whenever the pipeline is configured (a new
 * video, a new surface), but the depth engine behind it is kept. Call [release] when the player goes.
 */
@UnstableApi
class Depth3DEffect(context: Context) : GlEffect {
    private val processor = DepthFrameProcessor(context)

    @Volatile var settings: Depth3DSettings = Depth3DSettings()
        set(value) {
            field = value
            processor.quality = value.quality
            processor.preferredModel = value.model
            if (value.enabled) processor.warmUp()
        }

    /** Where the viewer's eye is, -1..1 on each axis, for Motion Parallax. 0, 0 is straight on. */
    @Volatile var viewX: Float = 0f
    @Volatile var viewY: Float = 0f

    /** Bumped by [resetDepth]; the shader program drops its depth map when it sees a new number. */
    @Volatile internal var resetToken: Int = 0
        private set

    init {
        processor.quality = settings.quality
        processor.preferredModel = settings.model
        if (settings.enabled) processor.warmUp()
    }

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        Depth3DShaderProgram(useHdr, this, processor)

    /** Call on a seek or a new video: the old depth no longer fits the picture. */
    fun resetDepth() {
        resetToken++
        processor.reset()
    }

    fun release() {
        processor.close()
        Depth3DRuntime.set(Depth3DStatus.Idle)
    }
}

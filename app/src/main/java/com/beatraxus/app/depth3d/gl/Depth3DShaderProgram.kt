package com.beatraxus.app.depth3d.gl

import android.opengl.GLES20
import android.opengl.GLES30
import android.util.Log
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import com.beatraxus.app.depth3d.Depth3DEffect
import com.beatraxus.app.depth3d.Depth3DMode
import com.beatraxus.app.depth3d.Depth3DQuality
import com.beatraxus.app.depth3d.ai.Depth3DRuntime
import com.beatraxus.app.depth3d.ai.Depth3DStatus
import com.beatraxus.app.depth3d.ai.DepthFrameProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Draws each video frame with depth. Two jobs per frame:
 *
 *  1. When the processor wants a new depth map, a small copy of the frame is drawn into an offscreen buffer and
 *     read back for the AI (a few times a second, not every frame). Finished maps are uploaded as a texture.
 *  2. The frame is drawn to the output with that depth: Cinema depth cues, Motion Parallax, or one of the three
 *     stereoscopic layouts. Until the first map exists, and whenever the AI fails, the picture is drawn unchanged.
 *
 * Everything here runs on the effect pipeline's GL thread. The GL state this program changes while capturing (the
 * framebuffer, the viewport, the active texture unit) is put back before it draws.
 */
@UnstableApi
class Depth3DShaderProgram(
    useHdr: Boolean,
    private val effect: Depth3DEffect,
    private val processor: DepthFrameProcessor
) : BaseGlShaderProgram(useHdr, 1) {

    private val drawProgram: GlProgram = GlProgram(VERTEX, DRAW_FRAGMENT)
    private val captureProgram: GlProgram = GlProgram(CAPTURE_VERTEX, CAPTURE_FRAGMENT)

    private var texelW = 1f / 1920f
    private var texelH = 1f / 1080f

    private var depthTexture = 0
    private var depthW = 0
    private var depthH = 0
    private var depthReady = false
    private var seenResetToken = effect.resetToken
    private val stagingDepth: ByteBuffer = ByteBuffer
        .allocateDirect(Depth3DQuality.entries.maxOf { it.inputWidth * it.inputHeight })
        .order(ByteOrder.nativeOrder())

    private var captureFramebuffer = 0
    private var captureTexture = 0
    private var captureW = 0
    private var captureH = 0
    private var captureBroken = false

    // Asynchronous read-back (OpenGL ES 3): the picture is requested into a pixel buffer on one frame and collected
    // on a later one, so the GL thread never waits for the GPU. That wait was a visible hitch every few frames.
    private var asyncRead: Boolean? = null
    private var pbo = 0
    private var pboBytes = 0
    private var pendingTarget: ByteBuffer? = null
    private var pendingFrames = 0

    private val savedViewport = IntArray(4)
    private val savedFramebuffer = IntArray(1)

    init {
        // A 1x1 neutral map, so the sampler is complete before the first real one arrives.
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        depthTexture = ids[0]
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, depthTexture)
        setDepthTextureParameters()
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE, 1, 1, 0,
            GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, ByteBuffer.wrap(byteArrayOf(127))
        )
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        texelW = 1f / inputWidth.coerceAtLeast(1)
        texelH = 1f / inputHeight.coerceAtLeast(1)
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTextureId: Int, presentationTimeUs: Long) {
        val settings = effect.settings
        if (settings.enabled) {
            try {
                updateDepth(inputTextureId)
            } catch (e: Throwable) { // never let the depth work take the video down
                Log.w(TAG, "Depth update failed", e)
                captureBroken = true
                Depth3DRuntime.set(Depth3DStatus.Failed(e.message?.take(120) ?: "Depth capture failed"))
            }
        }
        val usable = settings.enabled && depthReady && !processor.hasFailed
        drawOutput(inputTextureId, settings, usable)
    }

    private fun updateDepth(inputTextureId: Int) {
        if (effect.resetToken != seenResetToken) {
            seenResetToken = effect.resetToken
            depthReady = false
            // A picture requested before the seek no longer fits the video.
            if (pendingTarget != null) {
                pendingTarget = null
                processor.abort()
            }
        }
        val packed = processor.pollDepth(stagingDepth)
        if (packed != 0) uploadDepth(packed ushr 16, packed and 0xFFFF)

        if (captureBroken) return
        val waiting = pendingTarget
        if (waiting != null) {
            // Collect on a later frame than the one that asked, so the GPU has long finished.
            if (++pendingFrames >= 2) {
                pendingTarget = null
                var committed = false
                try {
                    finishAsyncCapture(waiting)
                    processor.commit(System.nanoTime())
                    committed = true
                } finally {
                    if (!committed) processor.abort()
                }
            }
            return
        }
        val buffer = processor.acquireInput(System.nanoTime()) ?: return
        var handedOn = false
        try {
            val w = processor.acquiredWidth
            val h = processor.acquiredHeight
            if (useAsyncRead()) {
                startAsyncCapture(inputTextureId, w, h)
                pendingTarget = buffer
                pendingFrames = 0
                handedOn = true
            } else {
                capture(inputTextureId, buffer, w, h)
                processor.commit(System.nanoTime())
                handedOn = true
            }
        } finally {
            if (!handedOn) processor.abort()
        }
    }

    private fun useAsyncRead(): Boolean {
        asyncRead?.let { return it }
        val version = GLES20.glGetString(GLES20.GL_VERSION).orEmpty()
        return version.startsWith("OpenGL ES 3").also { asyncRead = it }
    }

    /** Draws the small copy and asks for its pixels to be written into a pixel buffer; returns at once. */
    private fun startAsyncCapture(inputTextureId: Int, w: Int, h: Int) {
        ensureCaptureBuffer(w, h)
        val bytes = w * h * 4
        if (pbo == 0 || pboBytes != bytes) {
            if (pbo != 0) GLES30.glDeleteBuffers(1, intArrayOf(pbo), 0)
            val ids = IntArray(1)
            GLES30.glGenBuffers(1, ids, 0)
            pbo = ids[0]
            GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, pbo)
            GLES30.glBufferData(GLES30.GL_PIXEL_PACK_BUFFER, bytes, null, GLES30.GL_STREAM_READ)
            GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, 0)
            pboBytes = bytes
        }
        GLES20.glGetIntegerv(GLES20.GL_FRAMEBUFFER_BINDING, savedFramebuffer, 0)
        GLES20.glGetIntegerv(GLES20.GL_VIEWPORT, savedViewport, 0)
        try {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, captureFramebuffer)
            GLES20.glViewport(0, 0, w, h)
            drawCapture(inputTextureId, w, h)
            GLES20.glPixelStorei(GLES20.GL_PACK_ALIGNMENT, 1)
            GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, pbo)
            GLES30.glReadPixels(0, 0, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, 0)
        } finally {
            GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, 0)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, savedFramebuffer[0])
            GLES20.glViewport(savedViewport[0], savedViewport[1], savedViewport[2], savedViewport[3])
        }
    }

    /** Copies the pixels the last [startAsyncCapture] asked for into [target]. */
    private fun finishAsyncCapture(target: ByteBuffer) {
        GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, pbo)
        try {
            val mapped = GLES30.glMapBufferRange(GLES30.GL_PIXEL_PACK_BUFFER, 0, pboBytes, GLES30.GL_MAP_READ_BIT) as? ByteBuffer
                ?: throw IllegalStateException("The depth capture buffer could not be read")
            try {
                target.clear()
                mapped.limit(minOf(pboBytes, target.capacity()))
                target.put(mapped)
                target.rewind()
            } finally {
                GLES30.glUnmapBuffer(GLES30.GL_PIXEL_PACK_BUFFER)
            }
        } finally {
            GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, 0)
        }
    }

    private fun uploadDepth(w: Int, h: Int) {
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, depthTexture)
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1)
        if (w != depthW || h != depthH) {
            GLES20.glTexImage2D(
                GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE, w, h, 0,
                GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, stagingDepth
            )
            depthW = w
            depthH = h
        } else {
            GLES20.glTexSubImage2D(
                GLES20.GL_TEXTURE_2D, 0, 0, 0, w, h,
                GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, stagingDepth
            )
        }
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        depthReady = true
    }

    /** Draws a small, top-row-first copy of the frame into the capture buffer and reads it into [target]. */
    private fun capture(inputTextureId: Int, target: ByteBuffer, w: Int, h: Int) {
        ensureCaptureBuffer(w, h)
        GLES20.glGetIntegerv(GLES20.GL_FRAMEBUFFER_BINDING, savedFramebuffer, 0)
        GLES20.glGetIntegerv(GLES20.GL_VIEWPORT, savedViewport, 0)
        try {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, captureFramebuffer)
            GLES20.glViewport(0, 0, w, h)
            drawCapture(inputTextureId, w, h)
            GLES20.glPixelStorei(GLES20.GL_PACK_ALIGNMENT, 1)
            // Waits for the GPU to finish this small draw; done a few times a second only.
            GLES20.glReadPixels(0, 0, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, target)
        } finally {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, savedFramebuffer[0])
            GLES20.glViewport(savedViewport[0], savedViewport[1], savedViewport[2], savedViewport[3])
        }
    }

    private fun drawCapture(inputTextureId: Int, w: Int, h: Int) {
        captureProgram.use()
        captureProgram.setSamplerTexIdUniform("uTexSampler", inputTextureId, 0)
        captureProgram.setFloatsUniform("uQuarter", floatArrayOf(0.375f / w, 0.375f / h))
        captureProgram.setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), 4)
        captureProgram.setBufferAttribute("aTexSamplingCoords", GlUtil.getTextureCoordinateBounds(), 4)
        captureProgram.bindAttributesAndUniforms()
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun ensureCaptureBuffer(w: Int, h: Int) {
        if (captureFramebuffer != 0 && captureW == w && captureH == h) return
        releaseCaptureBuffer()
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        captureTexture = ids[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, captureTexture)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0,
            GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null
        )
        GLES20.glGetIntegerv(GLES20.GL_FRAMEBUFFER_BINDING, savedFramebuffer, 0)
        val fbs = IntArray(1)
        GLES20.glGenFramebuffers(1, fbs, 0)
        captureFramebuffer = fbs[0]
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, captureFramebuffer)
        GLES20.glFramebufferTexture2D(
            GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, captureTexture, 0
        )
        val status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, savedFramebuffer[0])
        if (status != GLES20.GL_FRAMEBUFFER_COMPLETE) {
            releaseCaptureBuffer()
            throw IllegalStateException("The depth capture buffer is not supported (0x${status.toString(16)})")
        }
        captureW = w
        captureH = h
    }

    private fun releaseCaptureBuffer() {
        if (captureFramebuffer != 0) GLES20.glDeleteFramebuffers(1, intArrayOf(captureFramebuffer), 0)
        if (captureTexture != 0) GLES20.glDeleteTextures(1, intArrayOf(captureTexture), 0)
        captureFramebuffer = 0
        captureTexture = 0
        captureW = 0
        captureH = 0
    }

    private fun drawOutput(inputTextureId: Int, settings: com.beatraxus.app.depth3d.Depth3DSettings, useDepth: Boolean) {
        val mode = settings.mode
        // The parallax view position: the phone's tilt, scaled by Motion Sensitivity, or centred.
        val gain = 0.3f + 1.7f * settings.motionSensitivity
        val tracking = mode == Depth3DMode.PARALLAX && settings.motionTracking
        val viewX = if (tracking) (effect.viewX * gain).coerceIn(-1f, 1f) else 0f
        val viewY = if (tracking) (effect.viewY * gain).coerceIn(-1f, 1f) else 0f

        drawProgram.use()
        drawProgram.setSamplerTexIdUniform("uTexSampler", inputTextureId, 0)
        drawProgram.setSamplerTexIdUniform("uDepth", depthTexture, 1)
        drawProgram.setIntUniform("uMode", if (useDepth) mode.shaderId else PASSTHROUGH)
        drawProgram.setFloatUniform("uStrength", settings.depthStrength)
        drawProgram.setFloatUniform("uForeground", settings.foregroundSeparation)
        drawProgram.setFloatUniform("uBackScale", settings.backgroundDepth * 2f)
        drawProgram.setFloatUniform("uEdge", settings.edgeProtection)
        drawProgram.setFloatsUniform("uShift", floatArrayOf(viewX, viewY))
        drawProgram.setFloatsUniform("uTexel", floatArrayOf(texelW, texelH))
        drawProgram.setFloatsUniform(
            "uDepthTexel",
            floatArrayOf(1f / depthW.coerceAtLeast(1), 1f / depthH.coerceAtLeast(1))
        )
        drawProgram.setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), 4)
        drawProgram.setBufferAttribute("aTexSamplingCoords", GlUtil.getTextureCoordinateBounds(), 4)
        drawProgram.bindAttributesAndUniforms()
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
    }

    override fun release() {
        super.release()
        if (pendingTarget != null) {
            pendingTarget = null
            processor.abort()
        }
        if (pbo != 0) GLES30.glDeleteBuffers(1, intArrayOf(pbo), 0)
        pbo = 0
        drawProgram.delete()
        captureProgram.delete()
        releaseCaptureBuffer()
        if (depthTexture != 0) GLES20.glDeleteTextures(1, intArrayOf(depthTexture), 0)
        depthTexture = 0
    }

    private fun setDepthTextureParameters() {
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
    }

    private companion object {
        const val TAG = "Depth3DShader"
        const val PASSTHROUGH = -1

        val VERTEX = """
            attribute vec4 aFramePosition;
            attribute vec4 aTexSamplingCoords;
            varying vec2 vTexSamplingCoords;
            void main() {
              gl_Position = aFramePosition;
              vTexSamplingCoords = aTexSamplingCoords.xy;
            }
        """.trimIndent()

        /** The capture copy is upside down on purpose: the first row read back must be the top of the picture. */
        val CAPTURE_VERTEX = """
            attribute vec4 aFramePosition;
            attribute vec4 aTexSamplingCoords;
            varying vec2 vTexSamplingCoords;
            void main() {
              gl_Position = aFramePosition;
              vTexSamplingCoords = vec2(aTexSamplingCoords.x, 1.0 - aTexSamplingCoords.y);
            }
        """.trimIndent()

        val CAPTURE_FRAGMENT = """
            precision mediump float;
            uniform sampler2D uTexSampler;
            uniform vec2 uQuarter;
            varying vec2 vTexSamplingCoords;
            void main() {
              vec2 p = vTexSamplingCoords;
              vec3 c = texture2D(uTexSampler, p + vec2(-uQuarter.x, -uQuarter.y)).rgb
                     + texture2D(uTexSampler, p + vec2( uQuarter.x, -uQuarter.y)).rgb
                     + texture2D(uTexSampler, p + vec2(-uQuarter.x,  uQuarter.y)).rgb
                     + texture2D(uTexSampler, p + vec2( uQuarter.x,  uQuarter.y)).rgb;
              gl_FragColor = vec4(c * 0.25, 1.0);
            }
        """.trimIndent()

        val DRAW_FRAGMENT = """
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            precision highp float;
            #else
            precision mediump float;
            #endif
            uniform sampler2D uTexSampler;
            uniform sampler2D uDepth;
            uniform int uMode;          // -1 original, 0 cinema, 1 parallax, 2 side-by-side, 3 top-and-bottom, 4 anaglyph
            uniform float uStrength;    // 0..1
            uniform float uForeground;  // 0..1
            uniform float uBackScale;   // 0..2, 1 = neutral
            uniform float uEdge;        // 0..1
            uniform vec2 uShift;        // parallax view position, -1..1
            uniform vec2 uTexel;        // one video pixel in uv
            uniform vec2 uDepthTexel;   // one depth pixel in uv
            varying vec2 vTexSamplingCoords;

            const float MAX_SHIFT = 0.02;

            // The depth map is stored top row first, the video texture bottom row first.
            float depthAt(vec2 p) { return texture2D(uDepth, vec2(p.x, 1.0 - p.y)).r; }

            // 0 far .. 1 near. Foreground separation sharpens the split between the two.
            float shaped(vec2 p) {
              float d = depthAt(p);
              return mix(d, smoothstep(0.30, 0.70, d), uForeground);
            }

            float edgeAmount(vec2 p) {
              vec2 t = uDepthTexel * 2.0;
              float r = depthAt(p + vec2(t.x, 0.0));
              float l = depthAt(p - vec2(t.x, 0.0));
              float u = depthAt(p + vec2(0.0, t.y));
              float b = depthAt(p - vec2(0.0, t.y));
              return clamp(length(vec2(r - l, u - b)) * 3.0, 0.0, 1.0);
            }

            // Positive for near, negative for far, and smaller where the depth jumps.
            float disparity(vec2 p) {
              float z = shaped(p) - 0.5;
              if (z < 0.0) z *= uBackScale;
              return z * (1.0 - uEdge * edgeAmount(p));
            }

            vec3 tex(vec2 p) { return texture2D(uTexSampler, clamp(p, 0.0, 1.0)).rgb; }

            // One eye's view. p is the position inside that view; eye is -1 (left) or 1 (right).
            vec3 eyeView(vec2 p, float eye) {
              return tex(vec2(p.x + eye * disparity(p) * MAX_SHIFT * uStrength * 2.0, p.y));
            }

            vec3 cinema(vec2 uv) {
              float d = shaped(uv);
              vec3 c = tex(uv);
              float far = 1.0 - d;

              // Soft focus on the far background. A tap nearer than this pixel is left out, so the subject does
              // not smear into the background; Edge Protection tightens that rule.
              float radius = far * far * uBackScale * uStrength * 10.0;
              float tolerance = mix(0.25, 0.03, uEdge);
              vec3 sum = c;
              float weight = 1.0;
              for (int i = 0; i < 8; i++) {
                float a = float(i) * 0.785398;
                vec2 q = uv + vec2(cos(a), sin(a)) * radius * uTexel;
                float w = shaped(q) <= d + tolerance ? 1.0 : 0.0;
                sum += tex(q) * w;
                weight += w;
              }
              c = sum / weight;

              // Distance haze: the far side is a little cooler, flatter and less colourful.
              float haze = far * uBackScale * 0.5 * uStrength;
              float luma = dot(c, vec3(0.299, 0.587, 0.114));
              c = mix(c, vec3(luma), haze * 0.35);
              c = mix(c, c * 0.92 + vec3(0.0, 0.012, 0.03), haze);

              // The near side gets a little more contrast, so it stands out.
              c = (c - 0.5) * (1.0 + d * uStrength * 0.30) + 0.5;
              return clamp(c, 0.0, 1.0);
            }

            void main() {
              vec2 uv = vTexSamplingCoords;
              vec3 c;
              if (uMode < 0) {
                c = tex(uv);
              } else if (uMode == 0) {
                c = cinema(uv);
              } else if (uMode == 1) {
                // Zoom in just enough that the shifted picture never runs out at the edges.
                float zoom = 1.0 / (1.0 - 0.05 * uStrength);
                vec2 p = (uv - 0.5) / zoom + 0.5;
                float k = disparity(p) * MAX_SHIFT * uStrength * 2.0;
                c = tex(vec2(p.x + uShift.x * k, p.y + uShift.y * k * 0.6));
              } else if (uMode == 2) {
                bool left = uv.x < 0.5;
                c = eyeView(vec2(left ? uv.x * 2.0 : (uv.x - 0.5) * 2.0, uv.y), left ? -1.0 : 1.0);
              } else if (uMode == 3) {
                bool top = uv.y >= 0.5;
                c = eyeView(vec2(uv.x, top ? (uv.y - 0.5) * 2.0 : uv.y * 2.0), top ? -1.0 : 1.0);
              } else {
                // Both eyes use the same depth at this pixel: work it out once.
                float shift = disparity(uv) * MAX_SHIFT * uStrength * 2.0;
                vec3 l = tex(vec2(uv.x - shift, uv.y));
                vec3 r = tex(vec2(uv.x + shift, uv.y));
                c = vec3(l.r, r.g, r.b);
              }
              gl_FragColor = vec4(c, 1.0);
            }
        """.trimIndent()
    }
}

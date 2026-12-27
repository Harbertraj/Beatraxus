package com.beatraxus.app.upscale

import android.content.Context
import android.opengl.GLES20
import android.util.Log
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import com.beatraxus.app.model.UpscaleSizing
import com.beatraxus.app.model.VideoUpscaleMode

/**
 * Draws the frame at the shown size. Enlarging SDR with the upscaler on runs [UpscaleShaders] (clean-up, FSR 1 scaling,
 * FSR 1 sharpening, with a neural network in between in the AI modes); everything else (upscaler off, shrinking, HDR) is one pass with adaptive sharpening and gamma.
 */
@UnstableApi
class VideoUpscaleShaderProgram(
    private val context: Context,
    private val useHdr: Boolean,
    private val effect: VideoUpscaleEffect,
    private val displayLongSide: Int,
    private val displayShortSide: Int
) : BaseGlShaderProgram(useHdr, 1) {

    private val glProgram: GlProgram
    private var fsr: Fsr? = null
    private var aiFailed = false
    private val vertexShader = """
        attribute vec4 aFramePosition;
        attribute vec4 aTexSamplingCoords;
        varying vec2 vTexSamplingCoords;
        void main() {
          gl_Position = aFramePosition;
          vTexSamplingCoords = aTexSamplingCoords.xy;
        }
    """.trimIndent()
    private var inW = 1f
    private var inH = 1f
    private var outW = 1f
    private var outH = 1f

    init {
        val fragmentShader = """
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            precision highp float;
            #else
            precision mediump float;
            #endif
            uniform sampler2D uTexSampler;
            uniform vec2 uInSize;     // input size in pixels
            uniform vec2 uOutTexel;   // one OUTPUT pixel in uv units
            uniform int uMode;        // 0 off, 1 clean, 2 edge-smooth
            uniform float uSharp;     // 0..1
            uniform float uGamma;
            varying vec2 vTexSamplingCoords;

            vec3 tex(vec2 p) { return texture2D(uTexSampler, p).rgb; }
            float luma(vec3 c) { return dot(c, vec3(0.299, 0.587, 0.114)); }

            // Catmull-Rom bicubic with 9 bilinear taps (needs a linearly filtered texture).
            vec3 bicubic(vec2 uv) {
                vec2 samplePos = uv * uInSize;
                vec2 texPos1 = floor(samplePos - 0.5) + 0.5;
                vec2 f = samplePos - texPos1;
                vec2 w0 = f * (-0.5 + f * (1.0 - 0.5 * f));
                vec2 w1 = 1.0 + f * f * (-2.5 + 1.5 * f);
                vec2 w2 = f * (0.5 + f * (2.0 - 1.5 * f));
                vec2 w3 = f * f * (-0.5 + 0.5 * f);
                vec2 w12 = w1 + w2;
                vec2 offset12 = w2 / w12;
                vec2 p0 = (texPos1 - 1.0) / uInSize;
                vec2 p3 = (texPos1 + 2.0) / uInSize;
                vec2 p12 = (texPos1 + offset12) / uInSize;
                vec3 c = vec3(0.0);
                c += tex(vec2(p0.x, p0.y)) * (w0.x * w0.y);
                c += tex(vec2(p12.x, p0.y)) * (w12.x * w0.y);
                c += tex(vec2(p3.x, p0.y)) * (w3.x * w0.y);
                c += tex(vec2(p0.x, p12.y)) * (w0.x * w12.y);
                c += tex(vec2(p12.x, p12.y)) * (w12.x * w12.y);
                c += tex(vec2(p3.x, p12.y)) * (w3.x * w12.y);
                c += tex(vec2(p0.x, p3.y)) * (w0.x * w3.y);
                c += tex(vec2(p12.x, p3.y)) * (w12.x * w3.y);
                c += tex(vec2(p3.x, p3.y)) * (w3.x * w3.y);
                return clamp(c, 0.0, 1.0);
            }

            // The picture at the output pixel, before sharpening.
            vec3 resample(vec2 uv) {
                vec2 ratio = uOutTexel * uInSize; // input pixels per output pixel
                if (max(ratio.x, ratio.y) > 1.01) {
                    // Shrinking (e.g. 4K on a 1080p screen): average four taps inside the output pixel, so nothing shimmers.
                    vec2 o = uOutTexel * 0.25;
                    return (tex(uv + o) + tex(uv - o) + tex(uv + vec2(o.x, -o.y)) + tex(uv + vec2(-o.x, o.y))) * 0.25;
                }
                if (max(ratio.x, ratio.y) > 0.99) return tex(uv); // same size
                vec3 base = bicubic(uv);
                if (uMode == 2) {
                    // Local edge direction from the luma gradient around the nearest input pixel.
                    vec2 inTexel = 1.0 / uInSize;
                    vec2 c = (floor(uv * uInSize) + 0.5) * inTexel;
                    float lL = luma(tex(c - vec2(inTexel.x, 0.0)));
                    float lR = luma(tex(c + vec2(inTexel.x, 0.0)));
                    float lU = luma(tex(c - vec2(0.0, inTexel.y)));
                    float lD = luma(tex(c + vec2(0.0, inTexel.y)));
                    vec2 g = vec2(lR - lL, lD - lU);
                    float mag = length(g);
                    float edge = smoothstep(0.03, 0.20, mag);
                    if (edge > 0.0) {
                        // Average ALONG the edge (perpendicular to the gradient): removes staircase jaggies.
                        vec2 along = vec2(-g.y, g.x) / max(mag, 0.0001) * inTexel;
                        vec3 a = tex(uv - 0.75 * along) * 0.2 + tex(uv - 0.25 * along) * 0.3
                               + tex(uv + 0.25 * along) * 0.3 + tex(uv + 0.75 * along) * 0.2;
                        base = mix(base, a, edge * 0.8);
                    }
                }
                return base;
            }

            void main() {
                vec2 uv = vTexSamplingCoords;
                vec3 rgb = resample(uv);

                if (uSharp > 0.001) {
                    // Contrast adaptive sharpening (after AMD FidelityFX CAS): strong on soft detail, gentle on edges that
                    // already have contrast, so it does not draw halos. The step is one source pixel or one screen pixel,
                    // whichever is larger: that is where the picture's finest detail lives.
                    vec2 st = max(uOutTexel, 1.0 / uInSize);
                    vec3 n = tex(uv - vec2(0.0, st.y));
                    vec3 s = tex(uv + vec2(0.0, st.y));
                    vec3 w = tex(uv - vec2(st.x, 0.0));
                    vec3 e = tex(uv + vec2(st.x, 0.0));
                    vec3 mn = min(rgb, min(min(n, s), min(w, e)));
                    vec3 mx = max(rgb, max(max(n, s), max(w, e)));
                    vec3 amp = sqrt(clamp(min(mn, 1.0 - mx) / max(mx, vec3(0.001)), 0.0, 1.0));
                    vec3 k = -amp * (0.21 * uSharp);
                    vec3 sharp = (rgb + (n + s + w + e) * k) / (1.0 + 4.0 * k);
                    rgb = clamp(sharp, mn - 0.08, mx + 0.08);
                }

                rgb = pow(clamp(rgb, 0.0, 1.0), vec3(1.0 / max(uGamma, 0.01)));
                gl_FragColor = vec4(rgb, 1.0);
            }
        """.trimIndent()
        glProgram = GlProgram(vertexShader, fragmentShader)
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        inW = inputWidth.coerceAtLeast(1).toFloat()
        inH = inputHeight.coerceAtLeast(1).toFloat()
        fsr?.releaseTargets()
        val (w, h) = UpscaleSizing.outputSize(inputWidth, inputHeight, displayLongSide, displayShortSide)
        outW = w.coerceAtLeast(1).toFloat()
        outH = h.coerceAtLeast(1).toFloat()
        return Size(w, h)
    }

    override fun drawFrame(inputTextureId: Int, presentationTimeUs: Long) {
        val upscalerSharpening = if (effect.mode.isOn) effect.strength else 0f
        val sharpening = (upscalerSharpening + effect.sharpness).coerceIn(0f, 1f)
        val sizes = "${inW.toInt()}×${inH.toInt()} → ${outW.toInt()}×${outH.toInt()}"
        // FSR and the network expect display-encoded SDR values and only ever enlarge.
        if (effect.mode.isOn && !useHdr && outW > inW * 1.01f) {
            (fsr ?: Fsr().also { fsr = it }).draw(inputTextureId, sharpening, sizes)
            return
        }
        effect.status = when {
            !effect.mode.isOn -> ""
            useHdr -> "Basic sharpening only (HDR) · $sizes"
            else -> "Nothing to enlarge, sharpening only · $sizes"
        }
        glProgram.use()
        glProgram.setSamplerTexIdUniform("uTexSampler", inputTextureId, 0)
        glProgram.setFloatsUniform("uInSize", floatArrayOf(inW, inH))
        glProgram.setFloatsUniform("uOutTexel", floatArrayOf(1f / outW, 1f / outH))
        glProgram.setIntUniform("uMode", effect.mode.shaderValue)
        glProgram.setFloatUniform("uSharp", sharpening)
        glProgram.setFloatUniform("uGamma", effect.gamma)
        drawQuad(glProgram)
    }

    private fun drawQuad(program: GlProgram) {
        program.setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), 4)
        program.setBufferAttribute("aTexSamplingCoords", GlUtil.getTextureCoordinateBounds(), 4)
        program.bindAttributesAndUniforms()
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    override fun release() {
        super.release()
        glProgram.delete()
        fsr?.release()
        fsr = null
        effect.status = ""
    }

    /** An off-screen picture one pass writes and the next reads. */
    private class Target(val width: Int, val height: Int, highPrecision: Boolean = false) {
        val texture = GlUtil.createTexture(width, height, highPrecision)
        val fbo = GlUtil.createFboForTexture(texture)
        fun release() {
            GlUtil.deleteFbo(fbo)
            GlUtil.deleteTexture(texture)
        }
    }

    private inner class Fsr {
        private val cleanup = GlProgram(vertexShader, UpscaleShaders.CLEANUP)
        private val easu = GlProgram(vertexShader, UpscaleShaders.EASU)
        private val rcas = GlProgram(vertexShader, UpscaleShaders.RCAS)
        private var cleaned: Target? = null
        private var enlarged: Target? = null
        private val copy = GlProgram(vertexShader, UpscaleShaders.COPY)
        private val luma = GlProgram(vertexShader, UpscaleShaders.LUMA)
        private val merge = GlProgram(vertexShader, UpscaleShaders.MERGE)
        private var brightness: Target? = null
        private var merged: Target? = null
        private var network: MpvNetwork? = null

        fun draw(inputTextureId: Int, sharpening: Float, sizes: String) {
            // the framebuffer the caller bound for this effect's output
            val output = IntArray(1)
            GLES20.glGetIntegerv(GLES20.GL_FRAMEBUFFER_BINDING, output, 0)

            var source = inputTextureId
            var width = inW.toInt()
            var height = inH.toInt()
            val wantsAnime = effect.mode == VideoUpscaleMode.AI
            val wantsLive = effect.mode == VideoUpscaleMode.AI_LIVE
            val stages = if (wantsAnime) UpscaleSizing.aiStages(width, height, outW.toInt()) else emptyList()
            val useAnime = stages.isNotEmpty() && !aiFailed
            val useLive = wantsLive && !aiFailed && UpscaleSizing.liveAiRuns(width, height, outW.toInt())
            // a network does its own restoring, so it gets a lighter clean-up
            val amount = UpscaleSizing.cleanupAmount(width, height) * (if (useAnime || useLive) 0.5f else 1f)
            if (amount > 0f) {
                val target = cleaned ?: Target(inW.toInt(), inH.toInt()).also { cleaned = it }
                GlUtil.focusFramebufferUsingCurrentContext(target.fbo, target.width, target.height)
                cleanup.use()
                cleanup.setSamplerTexIdUniform("uTexSampler", source, 0)
                cleanup.setFloatsUniform("uInSize", floatArrayOf(inW, inH))
                cleanup.setFloatUniform("uAmount", amount)
                drawQuad(cleanup)
                source = target.texture
            }

            if (useAnime || useLive) {
                try {
                    val net = network ?: MpvNetwork().also { network = it }
                    if (useAnime) {
                        val result = net.run(stages.map { "anime4k/Anime4K_$it.glsl" }, "MAIN", source, width, height)
                        source = result.texture
                        width = result.width
                        height = result.height
                    } else {
                        val y = brightness ?: Target(width, height).also { brightness = it }
                        GlUtil.focusFramebufferUsingCurrentContext(y.fbo, y.width, y.height)
                        luma.use()
                        luma.setSamplerTexIdUniform("uTexSampler", source, 0)
                        drawQuad(luma)
                        val result = net.run(listOf(LIVE_NETWORK), "LUMA", y.texture, width, height)
                        val out = merged ?: Target(result.width, result.height).also { merged = it }
                        GlUtil.focusFramebufferUsingCurrentContext(out.fbo, out.width, out.height)
                        merge.use()
                        merge.setSamplerTexIdUniform("uTexSampler", source, 0)
                        merge.setSamplerTexIdUniform("uLuma", result.texture, 1)
                        drawQuad(merge)
                        source = out.texture
                        width = out.width
                        height = out.height
                    }
                } catch (e: Exception) {
                    // no float render targets, or the driver rejects a shader: stay with FSR for this video
                    Log.w("VideoUpscale", "AI upscale unavailable", e)
                    aiFailed = true
                    while (GLES20.glGetError() != GLES20.GL_NO_ERROR) Unit // or the next pass reports this one
                }
            }
            effect.status = when {
                !wantsAnime && !wantsLive -> "FSR running · $sizes"
                aiFailed -> "FSR running (this phone cannot run the AI) · $sizes"
                wantsAnime && stages.isEmpty() -> "FSR running (AI is for video up to 720p) · $sizes"
                wantsLive && !useLive -> "FSR running (this AI is for video up to 576p, enlarged) · $sizes"
                else -> "AI running · $sizes"
            }

            val big = enlarged ?: Target(outW.toInt(), outH.toInt()).also { enlarged = it }
            GlUtil.focusFramebufferUsingCurrentContext(big.fbo, big.width, big.height)
            if (outW > width * 1.01f) {
                easu.use()
                easu.setSamplerTexIdUniform("uTexSampler", source, 0)
                easu.setFloatsUniform("uInSize", floatArrayOf(width.toFloat(), height.toFloat()))
                easu.setIntUniform("uMode", effect.mode.shaderValue)
                drawQuad(easu)
            } else {
                // COPY reads no size uniform
                copy.use()
                copy.setSamplerTexIdUniform("uTexSampler", source, 0)
                drawQuad(copy)
            }

            GlUtil.focusFramebufferUsingCurrentContext(output[0], outW.toInt(), outH.toInt())
            rcas.use()
            rcas.setSamplerTexIdUniform("uTexSampler", big.texture, 0)
            rcas.setFloatsUniform("uInSize", floatArrayOf(outW, outH))
            // the live-action network already draws crisp edges: the same sharpening on top of it only adds noise
            rcas.setFloatUniform("uSharp", if (useLive && !aiFailed) sharpening * 0.4f else sharpening)
            rcas.setFloatUniform("uGamma", effect.gamma)
            rcas.setSamplerTexIdUniform("uOriginal", inputTextureId, 1)
            rcas.setIntUniform("uCompare", if (effect.compare) 1 else 0)
            drawQuad(rcas)
        }

        fun releaseTargets() {
            cleaned?.release()
            cleaned = null
            enlarged?.release()
            enlarged = null
            brightness?.release()
            brightness = null
            merged?.release()
            merged = null
            network?.releaseTargets()
        }

        fun release() {
            releaseTargets()
            cleanup.delete()
            easu.delete()
            rcas.delete()
            copy.delete()
            luma.delete()
            merge.delete()
            network?.release()
        }
    }

    /** Runs mpv shader files one after another, each pass into its own off-screen picture. */
    private inner class MpvNetwork {
        private val files = HashMap<String, List<Pair<Anime4kShader.Pass, GlProgram>>>()
        private val targets = HashMap<String, Target>()

        init {
            check(GLES20.glGetString(GLES20.GL_VERSION).orEmpty().contains("OpenGL ES 3")) { "needs OpenGL ES 3" }
        }

        private fun load(path: String) = files.getOrPut(path) {
            val source = context.assets.open(path).bufferedReader().use { it.readText() }
            Anime4kShader.parse(source).map { it to GlProgram(Anime4kShader.VERTEX, it.fragment) }
        }

        /** [hook] is the name the files give the picture they work on. */
        fun run(paths: List<String>, hook: String, input: Int, inputWidth: Int, inputHeight: Int): Picture {
            var main = Picture(input, inputWidth, inputHeight)
            paths.forEachIndexed { stage, path ->
                val pictures = hashMapOf(hook to main)
                load(path).forEachIndexed { index, (pass, program) ->
                    val base = pictures.getValue(pass.sizeOf)
                    val target = targets.getOrPut("$path/$stage/$index") {
                        // passes before the last one hand on signed values, which need half floats
                        Target(base.width * pass.scale, base.height * pass.scale, pass.save != hook).also {
                            GlUtil.focusFramebufferUsingCurrentContext(it.fbo, it.width, it.height)
                            val complete = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) ==
                                GLES20.GL_FRAMEBUFFER_COMPLETE
                            if (!complete) it.release()
                            check(complete) { "this GPU cannot render the network's pictures" }
                        }
                    }
                    GlUtil.focusFramebufferUsingCurrentContext(target.fbo, target.width, target.height)
                    program.use()
                    pass.binds.forEachIndexed { unit, bind ->
                        program.setSamplerTexIdUniform(bind, pictures.getValue(bind).texture, unit)
                    }
                    drawQuad(program)
                    pictures[pass.save] = Picture(target.texture, target.width, target.height)
                }
                main = pictures.getValue(hook)
            }
            return main
        }

        fun releaseTargets() {
            targets.values.forEach { it.release() }
            targets.clear()
        }

        fun release() {
            releaseTargets()
            files.values.forEach { passes -> passes.forEach { it.second.delete() } }
            files.clear()
        }
    }

    private companion object {
        const val LIVE_NETWORK = "fsrcnnx/FSRCNNX_x2_8-0-4-1.glsl"
    }

    private class Picture(val texture: Int, val width: Int, val height: Int)
}

package com.beatraxus.app.colorgrade

import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.common.util.Size

/**
 * A [BaseGlShaderProgram] that applies color grading (brightness, contrast, saturation).
 */
@UnstableApi
class ColorGradeShaderProgram(
    useHdr: Boolean,
    private val effect: ColorGradeEffect
) : BaseGlShaderProgram(useHdr, 1) {

    private val glProgram: GlProgram
    private var texelWidth = 0f
    private var texelHeight = 0f
    // Sharpening radius in texels: 1 at <=1080p, grows with resolution so 4K detail (shown on a ~1080p screen) is visibly sharpened.
    private var radius = 1f

    init {
        val vertexShader = """
            attribute vec4 aFramePosition;
            attribute vec4 aTexSamplingCoords;
            varying vec2 vTexSamplingCoords;
            void main() {
              gl_Position = aFramePosition;
              vTexSamplingCoords = aTexSamplingCoords.xy;
            }
        """.trimIndent()
        
        val fragmentShader = """
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            precision highp float;
            #else
            precision mediump float;
            #endif
            uniform sampler2D uTexSampler;
            uniform float uBrightness;
            uniform float uContrast;
            uniform float uSaturation;
            uniform float uGamma;
            uniform float uSharpness;
            uniform vec2 uTexel;
            uniform float uRadius;
            varying vec2 vTexSamplingCoords;
            
            void main() {
                vec4 color = texture2D(uTexSampler, vTexSamplingCoords);
                vec3 rgb = color.rgb;

                // 1. Sharpness first, on the untouched picture. Use highp UV arithmetic above:
                // mediump can quantize a 1/1920 or 1/3840 texel offset to the centre coordinate,
                // making all neighbour samples identical and the sharpness slider appear ineffective.
                // A 3x3 Gaussian-like neighbourhood gives a cleaner unsharp mask than four axial taps.
                if (uSharpness > 0.001) {
                    vec2 dx = vec2(uTexel.x * uRadius, 0.0);
                    vec2 dy = vec2(0.0, uTexel.y * uRadius);
                    vec3 blur = texture2D(uTexSampler, vTexSamplingCoords + dx).rgb * 0.125
                              + texture2D(uTexSampler, vTexSamplingCoords - dx).rgb * 0.125
                              + texture2D(uTexSampler, vTexSamplingCoords + dy).rgb * 0.125
                              + texture2D(uTexSampler, vTexSamplingCoords - dy).rgb * 0.125
                              + texture2D(uTexSampler, vTexSamplingCoords + dx + dy).rgb * 0.125
                              + texture2D(uTexSampler, vTexSamplingCoords + dx - dy).rgb * 0.125
                              + texture2D(uTexSampler, vTexSamplingCoords - dx + dy).rgb * 0.125
                              + texture2D(uTexSampler, vTexSamplingCoords - dx - dy).rgb * 0.125;
                    vec3 detail = rgb - blur;
                    // Strong enough to be visible at 100%, while limiting extreme halos/clipping.
                    rgb += clamp(detail * (uSharpness * 3.0 * uRadius), vec3(-0.22), vec3(0.22));
                }

                // 2. Brightness
                rgb += uBrightness;

                // 3. Contrast
                rgb = (rgb - 0.5) * uContrast + 0.5;

                // 4. Saturation
                float luma = dot(rgb, vec3(0.299, 0.587, 0.114));
                rgb = mix(vec3(luma), rgb, uSaturation);

                // 5. Gamma (above 1 lifts the mid-tones, below 1 deepens them)
                rgb = pow(clamp(rgb, 0.0, 1.0), vec3(1.0 / max(uGamma, 0.01)));

                gl_FragColor = vec4(clamp(rgb, 0.0, 1.0), color.a);
            }
        """.trimIndent()
        glProgram = GlProgram(vertexShader, fragmentShader)
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        texelWidth = 1f / inputWidth.coerceAtLeast(1)
        texelHeight = 1f / inputHeight.coerceAtLeast(1)
        radius = (maxOf(inputWidth, inputHeight) / 1920f).coerceIn(1f, 2.5f)
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTextureId: Int, presentationTimeUs: Long) {
        glProgram.use()
        glProgram.setSamplerTexIdUniform("uTexSampler", inputTextureId, 0)
        glProgram.setFloatUniform("uBrightness", effect.brightness)
        glProgram.setFloatUniform("uContrast", effect.contrast)
        glProgram.setFloatUniform("uSaturation", effect.saturation)
        glProgram.setFloatUniform("uGamma", effect.gamma)
        glProgram.setFloatUniform("uSharpness", effect.sharpness)
        glProgram.setFloatUniform("uRadius", radius)
        glProgram.setFloatsUniform("uTexel", floatArrayOf(texelWidth, texelHeight))
        
        glProgram.setBufferAttribute(
            "aFramePosition",
            GlUtil.getNormalizedCoordinateBounds(),
            4
        )
        glProgram.setBufferAttribute(
            "aTexSamplingCoords",
            GlUtil.getTextureCoordinateBounds(),
            4
        )
        glProgram.bindAttributesAndUniforms()
        android.opengl.GLES20.glDrawArrays(android.opengl.GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    override fun release() {
        super.release()
        glProgram.delete()
    }
}

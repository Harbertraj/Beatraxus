package com.beatraxus.app.fpsbooster

import android.opengl.GLES30
import android.util.Log

/**
 * TURBO: a very light output pass. Instead of deciding every pixel (flow_interp.frag), the motion vectors move the
 * corners of a coarse mesh and the GPU fills in between, so each output pixel costs one texture read, at the full
 * output resolution. Edges of fast objects can stretch.
 *
 * Self-contained: to remove Turbo, delete this file and every line marked `TURBO`.
 *
 * GL thread only.
 */
internal class TurboWarp {
    private var program = 0
    private var failed = false
    private val locations = HashMap<String, Int>()

    private fun loc(name: String) = locations.getOrPut(name) { GLES30.glGetUniformLocation(program, name) }

    /**
     * Draws the picture at phase [t] (0 = frame A, 1 = frame B) into the bound framebuffer, warping the nearer frame.
     * False when the program cannot be built; the caller then draws the normal way.
     */
    fun draw(
        frameA: Int, frameB: Int, forward: Int, backward: Int, cut: Int, global: Int, t: Float, warp: Boolean,
        workW: Int, workH: Int, gridW: Int, gridH: Int, pitch: Float, orient: FloatArray,
        brightness: Float, contrast: Float, saturation: Float, colorDelta: FloatArray, consLo: Float, consHi: Float
    ): Boolean {
        if (!build()) return false
        val fromA = t < 0.5f
        // how far the chosen frame is from the moment being drawn; zero shows it untouched
        val distance = if (!warp) 0f else if (fromA) t else 1f - t
        val cols = if (workW >= workH) MESH else maxOf(2, MESH * workW / workH)
        val rows = if (workH >= workW) MESH else maxOf(2, MESH * workH / workW)

        GLES30.glUseProgram(program)
        bind(0, "uFrame", if (fromA) frameA else frameB)
        bind(1, "uFlow", if (fromA) forward else backward)
        bind(2, "uCut", cut)
        bind(3, "uGlobal", global)
        GLES30.glUniform2i(loc("uMesh"), cols, rows)
        GLES30.glUniform2f(loc("uWork"), workW.toFloat(), workH.toFloat())
        GLES30.glUniform2f(loc("uFlowUv"), workW / (gridW * pitch), workH / (gridH * pitch))
        GLES30.glUniform1f(loc("uDistance"), distance)
        GLES30.glUniform1f(loc("uGlobalSign"), if (fromA) 1f else -1f)
        GLES30.glUniform2f(loc("uCons"), consLo, consHi)
        GLES30.glUniformMatrix2fv(loc("uOrient"), 1, false, orient, 0)
        GLES30.glUniform3f(loc("uGrade"), brightness, contrast, saturation)
        GLES30.glUniformMatrix3fv(loc("uColorDelta"), 1, false, colorDelta, 0)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, cols * rows * 6)
        return true
    }

    private fun bind(unit: Int, name: String, texture: Int) {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture)
        GLES30.glUniform1i(loc(name), unit)
    }

    private fun build(): Boolean {
        if (program != 0) return true
        if (failed) return false
        val vs = compile(GLES30.GL_VERTEX_SHADER, VERTEX)
        val fs = compile(GLES30.GL_FRAGMENT_SHADER, FRAGMENT)
        val id = GLES30.glCreateProgram()
        GLES30.glAttachShader(id, vs)
        GLES30.glAttachShader(id, fs)
        GLES30.glLinkProgram(id)
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        val ok = IntArray(1)
        GLES30.glGetProgramiv(id, GLES30.GL_LINK_STATUS, ok, 0)
        if (ok[0] != GLES30.GL_TRUE) {
            Log.w("TurboWarp", "Turbo unavailable: " + GLES30.glGetProgramInfoLog(id))
            GLES30.glDeleteProgram(id)
            failed = true
            return false
        }
        program = id
        return true
    }

    private fun compile(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        return shader
    }

    /** Call with the GL context current, before it is destroyed. */
    fun release() {
        if (program != 0) GLES30.glDeleteProgram(program)
        program = 0
        failed = false
        locations.clear()
    }

    companion object {
        /** Motion is searched at no more than this many pixels on the long side while Turbo is on. */
        const val WORK_EDGE = 640

        /** Mesh cells along the long side. */
        private const val MESH = 128

        private const val VERTEX = """#version 300 es
precision highp float;
precision highp int;
precision highp sampler2D;
uniform sampler2D uFlow;
uniform sampler2D uCut;
uniform sampler2D uGlobal;
uniform ivec2 uMesh;
uniform vec2 uWork;
uniform vec2 uFlowUv;
uniform float uDistance;
uniform float uGlobalSign;
uniform vec2 uCons;
uniform mat2 uOrient;
out vec2 vSrc;
void main() {
  const ivec2 CORNER[6] = ivec2[6](ivec2(0, 0), ivec2(1, 0), ivec2(0, 1), ivec2(0, 1), ivec2(1, 0), ivec2(1, 1));
  int cell = gl_VertexID / 6;
  ivec2 at = ivec2(cell % uMesh.x, cell / uMesh.x) + CORNER[gl_VertexID % 6];
  vec2 p = vec2(at) / vec2(uMesh);
  vec2 uv = uOrient * (p - 0.5) + 0.5;
  vec4 flow = textureLod(uFlow, uv * uFlowUv, 0.0);
  vec4 cam = texelFetch(uGlobal, ivec2(0), 0);
  // where the two motion fields disagree, follow the camera motion if most of the picture shares it
  float doubt = smoothstep(uCons.x, uCons.y, flow.a) * step(0.35, cam.b);
  vec2 motion = mix(flow.rg, cam.rg * uGlobalSign, doubt);
  if (textureLod(uCut, vec2(0.5), 0.0).b > 0.5) motion = vec2(0.0);   // scene cut: show the real frame
  vSrc = uv - motion / uWork * uDistance;
  gl_Position = vec4(p * 2.0 - 1.0, 0.0, 1.0);
}
"""

        private const val FRAGMENT = """#version 300 es
precision highp float;
uniform sampler2D uFrame;
uniform vec3 uGrade;
uniform mat3 uColorDelta;
in vec2 vSrc;
out vec4 o;
void main() {
  vec3 rgb = texture(uFrame, vSrc).rgb;
  rgb += uGrade.x;
  rgb = (rgb - 0.5) * uGrade.y + 0.5;
  float l = dot(rgb, vec3(0.299, 0.587, 0.114));
  rgb = mix(vec3(l), rgb, uGrade.z);
  rgb += uColorDelta * rgb;
  o = vec4(clamp(rgb, 0.0, 1.0), 1.0);
}
"""
    }
}

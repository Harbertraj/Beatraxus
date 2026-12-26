package com.beatraxus.app.upscale

/**
 * Turns an Anime4K shader file (written for the mpv player, MIT licence, kept unmodified in assets/anime4k) into
 * OpenGL ES 3.0 fragment shaders, one per pass. No Android types, so it can be tested on its own.
 *
 * The files assume the first picture row is the top one; OpenGL textures here start at the bottom. All positions are
 * flipped on the way in and out, so the network sees the picture the right way up.
 */
object Anime4kShader {

    /** [binds] are the textures read ("MAIN" is the picture); the output is [sizeOf]'s size times [scale]. */
    class Pass(val binds: List<String>, val save: String, val sizeOf: String, val scale: Int, val fragment: String)

    const val VERTEX = """#version 300 es
in vec4 aFramePosition;
in vec4 aTexSamplingCoords;
out vec2 vUv;
void main() {
  gl_Position = aFramePosition;
  vUv = aTexSamplingCoords.xy;
}
"""

    fun parse(source: String): List<Pass> =
        source.split("//!DESC").drop(1).map { block ->
            val lines = block.lines().drop(1)
            fun values(key: String) = lines.filter { it.startsWith("//!$key ") }.map { it.substringAfter(' ').trim() }
            val binds = values("BIND")
            val width = values("WIDTH").single().split(' ')
            val body = lines.filterNot { it.startsWith("//") }.joinToString("\n")
            Pass(binds, values("SAVE").single(), width[0].substringBefore('.'), if (width.size > 1) width[1].toInt() else 1,
                fragment(binds, body))
        }

    private fun fragment(binds: List<String>, body: String): String = buildString {
        append("#version 300 es\n")
        // sampler precision defaults to low, which would ruin the signed values the passes hand to each other
        append("precision highp float;\nprecision highp int;\nprecision highp sampler2D;\n")
        append("in vec2 vUv;\nout vec4 outColor;\n")
        for (name in binds) {
            append("uniform sampler2D $name;\n")
            append("#define ${name}_pos vec2(vUv.x, 1.0 - vUv.y)\n")
            append("#define ${name}_size vec2(textureSize($name, 0))\n")
            append("#define ${name}_pt (1.0 / ${name}_size)\n")
            append("vec4 ${name}_tex(vec2 p) { return texture($name, vec2(p.x, 1.0 - p.y)); }\n")
            append("#define ${name}_texOff(o) ${name}_tex(${name}_pos + (o) * ${name}_pt)\n")
        }
        append(body)
        append("\nvoid main() { outColor = hook(); }\n")
    }
}

package com.beatraxus.app.upscale

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Anime4kShaderTest {

    private fun parse(path: String) = Anime4kShader.parse(File("src/main/assets/$path").readText())

    @Test
    fun `FSRCNNX keeps its size until the last pass doubles the brightness`() {
        val passes = parse("fsrcnnx/FSRCNNX_x2_8-0-4-1.glsl")
        assertEquals(14, passes.size)
        assertTrue(passes.dropLast(1).all { it.scale == 1 && it.sizeOf == "LUMA" })
        assertEquals("LUMA", passes.last().save)
        assertEquals(2, passes.last().scale)
    }

    @Test
    fun `every Anime4K pass only reads pictures made before it`() {
        File("src/main/assets/anime4k").listFiles { f -> f.name.endsWith(".glsl") }!!.forEach { file ->
            val made = mutableSetOf("MAIN")
            Anime4kShader.parse(file.readText()).forEach { pass ->
                assertTrue(file.name, made.containsAll(pass.binds))
                made += pass.save
            }
        }
    }
}

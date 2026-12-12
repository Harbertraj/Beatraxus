package com.beatraxus.app.util.patch

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

/** The fixtures were produced with the standard bsdiff tool (BSDIFF40), like the release workflow's patches. */
class BsPatchTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun resource(name: String): File {
        val bytes = javaClass.classLoader!!.getResourceAsStream("patch/$name")!!.use { it.readBytes() }
        return tmp.newFile(name).also { it.writeBytes(bytes) }
    }

    @Test
    fun rebuildsTheNewFileExactly() {
        val out = File(tmp.root, "rebuilt.bin")
        BsPatch.apply(resource("old.bin"), resource("update.patch"), out, null)
        assertArrayEquals(resource("new.bin").readBytes(), out.readBytes())
    }

    @Test
    fun reportsProgressUpToTheFullSize() {
        val out = File(tmp.root, "rebuilt.bin")
        var last = 0L
        BsPatch.apply(resource("old.bin"), resource("update.patch"), out) { done, total ->
            assertTrue(done in last..total)
            last = done
        }
        assertTrue(last == resource("new.bin").length())
    }

    @Test
    fun rejectsAFileThatIsNotAPatch() {
        val out = File(tmp.root, "rebuilt.bin")
        try {
            BsPatch.apply(resource("old.bin"), resource("new.bin"), out, null)
            fail("Expected an IOException")
        } catch (_: IOException) {
            assertTrue(!out.exists())
        }
    }

    @Test
    fun rejectsATruncatedPatchAndLeavesNoOutput() {
        val patch = resource("update.patch")
        val cut = tmp.newFile("cut.patch").also { it.writeBytes(patch.readBytes().copyOf((patch.length() / 2).toInt())) }
        val out = File(tmp.root, "rebuilt.bin")
        try {
            BsPatch.apply(resource("old.bin"), cut, out, null)
            fail("Expected an IOException")
        } catch (_: IOException) {
            assertTrue(!out.exists())
        }
    }
}

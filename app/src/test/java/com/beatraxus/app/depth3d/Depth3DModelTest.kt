package com.beatraxus.app.depth3d

import com.beatraxus.app.depth3d.ai.DepthModel
import com.beatraxus.app.depth3d.ai.VerifiedFileWriter
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.security.MessageDigest

class Depth3DModelTest {
    private lateinit var folder: File
    private val data = ByteArray(200_000) { (it % 251).toByte() }
    private val sha = MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }

    @Before fun setUp() { folder = Files.createTempDirectory("depth").toFile() }
    @After fun tearDown() { folder.deleteRecursively() }

    private fun write(
        target: File,
        bytes: ByteArray = data,
        length: Long = bytes.size.toLong(),
        hash: String = sha,
        cancel: () -> Unit = {}
    ) = VerifiedFileWriter.write(ByteArrayInputStream(bytes), length, target, hash, 100_000L, checkCancelled = cancel)

    @Test fun savesAFileWithTheRightChecksum() {
        val target = File(folder, "m.onnx")
        write(target)
        assertArrayEquals(data, target.readBytes())
        assertEquals(listOf("m.onnx"), folder.list()!!.toList())
    }

    @Test fun rejectsAWrongChecksumAndLeavesNothing() {
        assertThrows(IOException::class.java) { write(File(folder, "m.onnx"), hash = "0".repeat(64)) }
        assertEquals(0, folder.list()!!.size)
    }

    @Test fun rejectsAShortDownload() {
        assertThrows(IOException::class.java) { write(File(folder, "m.onnx"), length = data.size + 1L) }
        assertEquals(0, folder.list()!!.size)
    }

    @Test fun aCancelledDownloadLeavesNothing() {
        assertThrows(IllegalStateException::class.java) {
            write(File(folder, "m.onnx"), cancel = { error("cancelled") })
        }
        assertEquals(0, folder.list()!!.size)
    }

    @Test fun everyModelIsPinned() {
        DepthModel.entries.forEach {
            assertTrue(it.name, it.sha256.matches(Regex("[0-9a-f]{64}")))
            assertTrue(it.name, it.url.contains(DepthModel.REVISION))
            assertTrue(it.name, it.url.startsWith("https://"))
        }
    }

    @Test fun inputSizesAreMultiplesOfThePatchSize() {
        Depth3DQuality.entries.forEach {
            assertEquals(0, it.inputWidth % 14)
            assertEquals(0, it.inputHeight % 14)
        }
    }

    @Test fun unknownQualityFallsBackToBalanced() {
        assertEquals(Depth3DQuality.BALANCED, Depth3DQuality.fromName("nope"))
    }
}

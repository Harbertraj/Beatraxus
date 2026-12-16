package com.beatraxus.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {
    private val newest = """
        ## Beatraxus v3.4.1.1-beta

        ### What's new in 3.4.1.1-beta

        - Fixed: ALAC songs were reported as lossy.
        - Improved: AAC stays lossy.

        **Which APK to download**
        - `arm64-v8a`: most phones.

        **Install**
        - Install over your current version.
    """.trimIndent()

    private val older = """
        ## Beatraxus v3.4.1-beta

        ### What's new
        - Added universal APK.
        - Improved: AAC stays lossy.
    """.trimIndent()

    @Test
    fun combinesAllReleasesNewestFirstWithOneLabelEach() {
        val notes = UpdateChecker.combineNotes(listOf("v3.4.1.1-beta" to newest, "v3.4.1-beta" to older))
        assertEquals(
            """
            ## 3.4.1.1-beta
            - Fixed: ALAC songs were reported as lossy.
            - Improved: AAC stays lossy.

            ## 3.4.1-beta
            - Added universal APK.
            """.trimIndent(),
            notes,
        )
    }

    @Test
    fun dropsHeadingsAndStandardSections() {
        val notes = UpdateChecker.combineNotes(listOf("v3.4.1.1-beta" to newest))
        assertFalse(notes.contains("What's new"))
        assertFalse(notes.contains("Which APK"))
        assertFalse(notes.contains("Install over"))
        assertTrue(notes.startsWith("## 3.4.1.1-beta"))
    }

    @Test
    fun releaseWithNoNotesIsSkipped() {
        val notes = UpdateChecker.combineNotes(listOf("v3.5.0" to "", "v3.4.1-beta" to older))
        assertFalse(notes.contains("## 3.5.0"))
        assertTrue(notes.startsWith("## 3.4.1-beta"))
    }

    @Test
    fun betasAreOfferedOnlyToBetaTesters() {
        assertFalse(UpdateChecker.isOffered("v3.4.2.8-beta", prerelease = false, betaTester = false))
        assertFalse(UpdateChecker.isOffered("v3.5.0", prerelease = true, betaTester = false))
        assertTrue(UpdateChecker.isOffered("v3.4.3-stable", prerelease = false, betaTester = false))
        assertTrue(UpdateChecker.isOffered("v3.4.2.8-beta", prerelease = false, betaTester = true))
        assertTrue(UpdateChecker.isOffered("v3.4.3-stable", prerelease = false, betaTester = true))
    }

    @Test
    fun displayVersionShowsBetaAndStable() {
        assertEquals("3.4.1.2 Beta", UpdateChecker.displayVersion("3.4.1.2-beta"))
        assertEquals("3.4.1.1 Beta", UpdateChecker.displayVersion("v3.4.1.1-beta"))
        assertEquals("3.4.0 Stable", UpdateChecker.displayVersion("v3.4.0-stable"))
        assertEquals("3.5.0", UpdateChecker.displayVersion("v3.5.0"))
    }

    @Test
    fun versionsWithFourNumbersCompareCorrectly() {
        val a = UpdateChecker.parseVersion("v3.4.1.1-beta")!!
        val b = UpdateChecker.parseVersion("v3.4.1-beta")!!
        val c = UpdateChecker.parseVersion("3.4.0-stable")!!
        assertTrue(UpdateChecker.compare(a, b) > 0)
        assertTrue(UpdateChecker.compare(b, c) > 0)
        assertEquals(0, UpdateChecker.compare(c, UpdateChecker.parseVersion("v.3.4.0")!!))
    }
}

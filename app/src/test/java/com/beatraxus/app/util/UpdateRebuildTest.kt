package com.beatraxus.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateRebuildTest {
    private val hex = "a".repeat(64)

    @Test fun githubAssetDigestIsReadWithOrWithoutTheAlgorithmPrefix() {
        assertEquals(hex, UpdateChecker.parseDigest("sha256:$hex"))
        assertEquals(hex, UpdateChecker.parseDigest("sha256:" + hex.uppercase()))
        assertEquals(hex, UpdateChecker.parseDigest(hex))
    }

    @Test fun aMissingOrBrokenDigestIsNotUsedAsAChecksum() {
        assertNull(UpdateChecker.parseDigest(""))
        assertNull(UpdateChecker.parseDigest("null"))
        assertNull(UpdateChecker.parseDigest("sha256:abc"))
        assertNull(UpdateChecker.parseDigest("sha256:" + "z".repeat(64)))
    }

    @Test fun theInstalledVersionsOwnTagIsRecognised() {
        assertTrue(UpdateChecker.isInstalledTag("v3.4.3.8-beta", "3.4.3.8-beta"))
        assertTrue(UpdateChecker.isInstalledTag("v.3.4.3.8-beta", "3.4.3.8-beta"))
        assertTrue(UpdateChecker.isInstalledTag("V3.4.3.8-BETA", "3.4.3.8-beta"))
    }

    @Test fun aStableAndABetaWithTheSameNumbersAreNotMixedUp() {
        assertFalse(UpdateChecker.isInstalledTag("v3.4.3.8", "3.4.3.8-beta"))
        assertFalse(UpdateChecker.isInstalledTag("v3.4.3.7-beta", "3.4.3.8-beta"))
    }

    @Test fun laterOnOneBuildDoesNotHideARebuiltRelease() {
        val first = UpdateChecker.dismissKey("3.4.3.8-beta", "1111aaaa2222")
        val rebuilt = UpdateChecker.dismissKey("3.4.3.8-beta", "3333bbbb4444")
        assertFalse(first == rebuilt)
        assertEquals(first, UpdateChecker.dismissKey("3.4.3.8-beta", "1111aaaa2222"))
    }

    @Test fun aNormalUpdateKeepsTheOldLaterKey() {
        assertEquals("v3.4.3.8-beta", UpdateChecker.dismissKey("3.4.3.8-beta", null))
        assertEquals("v3.4.3.8-beta", UpdateChecker.dismissKey("3.4.3.8-beta", ""))
    }
}

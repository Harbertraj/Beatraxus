package com.beatraxus.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class IconScopeStylesTest {

    @Test
    fun everyScreenOffersEverySetWithClassicFirst() {
        IconScope.entries.forEach { scope ->
            assertEquals(IconStyle.DEFAULT, scope.styles.first())
            assertEquals(IconStyle.entries.toList(), scope.styles)
        }
    }

    @Test
    fun everySetButClassicHasItsOwnFile() {
        assertNull(IconStyle.DEFAULT.pack)
        val packs = IconStyle.entries.filter { it != IconStyle.DEFAULT }.map { it.pack!! }
        assertEquals(packs.size, packs.toSet().size)
        // Unit tests run with the app module as the working directory.
        packs.forEach { assertTrue(it, File("src/main/assets/iconpacks/$it.json").isFile) }
    }
}

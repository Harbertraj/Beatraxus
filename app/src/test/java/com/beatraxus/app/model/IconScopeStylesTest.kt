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

    @Test
    fun everySetDrawsTheSameIcons() {
        // A name missing from one set would show the classic icon there. Keys are matched as text: org.json is a stub in unit tests.
        val key = Regex("\"(\\w+)\":\\{\"v\":")
        val names = IconStyle.entries.mapNotNull { it.pack }.associateWith { pack ->
            key.findAll(File("src/main/assets/iconpacks/$pack.json").readText()).map { it.groupValues[1] }.toSet()
        }
        val all = names.values.flatten().toSet()
        names.forEach { (pack, has) -> assertEquals(pack, emptySet<String>(), all - has) }
    }
}

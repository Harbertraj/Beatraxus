package com.beatraxus.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IconScopeStylesTest {

    @Test
    fun `every screen starts with the default icons and offers its own extra styles`() {
        IconScope.entries.forEach { scope ->
            assertEquals(IconStyle.DEFAULT, scope.styles.first())
            assertTrue("${scope.name} has no styles of its own", scope.styles.size > 1)
        }
    }

    @Test
    fun `no style is offered on two screens`() {
        val seen = HashSet<IconStyle>()
        IconScope.entries.forEach { scope ->
            scope.styles.filter { it != IconStyle.DEFAULT }.forEach { style ->
                assertTrue("$style is offered on more than one screen", seen.add(style))
            }
        }
    }

    @Test
    fun `every non-default style belongs to a screen`() {
        val offered = IconScope.entries.flatMap { it.styles }.toSet()
        IconStyle.entries.forEach { assertTrue("$it is not offered anywhere", it in offered) }
    }

    @Test
    fun `a style of one screen is not valid on another`() {
        assertFalse(IconStyle.NEON_GLOW in IconScope.MAIN.styles)
        assertTrue(IconStyle.NEON_GLOW in IconScope.NOW_PLAYING.styles)
    }
}

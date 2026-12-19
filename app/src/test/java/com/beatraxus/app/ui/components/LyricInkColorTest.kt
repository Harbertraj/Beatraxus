package com.beatraxus.app.ui.components

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricInkColorTest {
    private fun hueGap(a: Float, b: Float): Float {
        val d = Math.abs(a - b) % 360f
        return if (d > 180f) 360f - d else d
    }

    @Test fun hslOfPrimaries() {
        assertEquals(0f, colorHsl(Color(1f, 0f, 0f))[0], 0.5f)
        assertEquals(120f, colorHsl(Color(0f, 1f, 0f))[0], 0.5f)
        assertEquals(240f, colorHsl(Color(0f, 0f, 1f))[0], 0.5f)
    }

    @Test fun hslOfGreyHasNoSaturation() {
        val hsl = colorHsl(Color(0.4f, 0.4f, 0.4f))
        assertEquals(0f, hsl[1], 1e-4f)
        assertEquals(0.4f, hsl[2], 1e-4f)
    }

    @Test fun inkIsTheOppositeHueOfTheCover() {
        for (art in listOf(
            Color(0xFFD32F2F), Color(0xFF1976D2), Color(0xFF388E3C), Color(0xFFFBC02D), Color(0xFF7B1FA2), Color(0xFFFF6F00)
        )) {
            val ink = colorHsl(complementaryInkColor(art))[0]
            assertEquals("cover ${art.value}", 180f, hueGap(colorHsl(art)[0], ink), 1.5f)
        }
    }

    @Test fun redCoverGivesCyanInk() {
        assertEquals(180f, colorHsl(complementaryInkColor(Color(1f, 0f, 0f)))[0], 1f)
    }

    @Test fun inkStaysVividOnAMutedCover() {
        // A muted (low saturation) but coloured cover still gets a clearly coloured ink.
        val muted = Color.hsl(210f, 0.25f, 0.4f)
        assertTrue(colorHsl(complementaryInkColor(muted))[1] >= 0.5f)
    }

    @Test fun greyCoverKeepsANeutralInk() {
        assertTrue(colorHsl(complementaryInkColor(Color(0.5f, 0.5f, 0.5f)))[1] < 0.1f)
    }

    @Test fun spectralInkColorsUseOneHueWithArtInk() {
        val ink = complementaryInkColor(Color(0xFFD32F2F))
        val hue = colorHsl(ink)[0]
        val colors = spectralInkColors(signal = null, alpha = 1f, ink = ink)
        assertEquals(6, colors.size)
        for (c in colors) assertEquals(0f, hueGap(hue, colorHsl(c)[0]), 1.5f)
    }

    @Test fun whiteHasNoSaturationSoItCountsAsNeutralInk() {
        assertTrue(colorHsl(Color.White)[1] < NEUTRAL_INK_SAT)
    }

    @Test fun whiteInkGivesPlainWhiteAcrossTheLine() {
        val colors = spectralInkColors(signal = null, alpha = 0.8f, ink = Color.White)
        assertEquals(6, colors.size)
        for (c in colors) {
            assertEquals(1f, c.red, 1e-4f)
            assertEquals(1f, c.green, 1e-4f)
            assertEquals(1f, c.blue, 1e-4f)
            assertEquals(0.8f, c.alpha, 1e-4f)
        }
    }

    @Test fun previewInkIsOnlyForSpectralInk() {
        val red = Color(0xFFD32F2F)
        for (d in com.beatraxus.app.model.LyricDesign.entries.filter { it != com.beatraxus.app.model.LyricDesign.SPECTRAL_INK }) {
            assertEquals(null, previewInkColor(d, albumInk = true, cover = red))
        }
    }

    @Test fun previewInkIsWhiteWhenAlbumColourIsOffOrThereIsNoCover() {
        val ink = com.beatraxus.app.model.LyricDesign.SPECTRAL_INK
        assertEquals(Color.White, previewInkColor(ink, albumInk = false, cover = Color(0xFFD32F2F)))
        assertEquals(Color.White, previewInkColor(ink, albumInk = true, cover = null))
        assertEquals(Color.White, previewInkColor(ink, albumInk = false, cover = null))
    }

    @Test fun previewInkIsTheCoverOppositeWhenAlbumColourIsOn() {
        val red = Color(0xFFD32F2F)
        val ink = previewInkColor(com.beatraxus.app.model.LyricDesign.SPECTRAL_INK, albumInk = true, cover = red)!!
        assertEquals(180f, hueGap(colorHsl(red)[0], colorHsl(ink)[0]), 1.5f)
    }

    @Test fun spectralInkColorsWithoutArtKeepTheRainbowSweep() {
        val colors = spectralInkColors(signal = null, alpha = 1f)
        assertTrue(hueGap(colorHsl(colors.first())[0], colorHsl(colors.last())[0]) > 60f)
    }

    @Test fun albumColourKeepsTheHueOfTheCover() {
        for (art in listOf(Color(0xFFD32F2F), Color(0xFF1976D2), Color(0xFF388E3C), Color(0xFFFBC02D), Color(0xFF7B1FA2))) {
            assertEquals("cover ${art.value}", 0f, hueGap(colorHsl(art)[0], colorHsl(albumMatchColor(art))[0]), 1.5f)
        }
    }

    @Test fun albumColourStaysVividAndLight() {
        val c = colorHsl(albumMatchColor(Color.hsl(210f, 0.2f, 0.4f)))
        assertTrue(c[1] >= 0.45f)
        assertTrue(c[2] > 0.5f)
    }

    @Test fun greyCoverKeepsANeutralAlbumColour() {
        assertTrue(colorHsl(albumMatchColor(Color(0.5f, 0.5f, 0.5f)))[1] < NEUTRAL_INK_SAT)
    }

    @Test fun stageToneUsesTheFallbackWithoutACover() {
        assertEquals(Color(0xFFFFC878), albumTone(null, 0.75f, Color(0xFFFFC878)))
    }

    @Test fun stageToneKeepsTheCoverHue() {
        val tint = albumMatchColor(Color(0xFF1976D2))
        assertEquals(0f, hueGap(colorHsl(tint)[0], colorHsl(albumTone(tint, 0.8f, Color.White))[0]), 1.5f)
    }
}

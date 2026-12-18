package com.beatraxus.app.ui.screens

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.beatraxus.app.model.AppearanceConfig
import com.beatraxus.app.model.NowPlayingLayout
import com.beatraxus.app.ui.theme.BxRadius

/**
 * The concrete structure numbers of one [NowPlayingLayout]. NowPlayingScreen reads these at the few
 * places where the layouts differ (cover shape and size, text alignment, transport and utility
 * bars, play button), so the screen's animations and shared-element bounds stay in one place.
 */
@Immutable
data class NowPlayingLook(
    /** Cover outline. */
    val artShape: Shape,
    /** Cover width as a fraction of the content width (the cover is always square). */
    val artWidthFraction: Float,
    /** Cover turns slowly like a record while playing. */
    val artSpin: Boolean,
    /** Title and artist are centred instead of left-aligned. */
    val centerText: Boolean,
    val titleSizeSp: Int,
    val titleWeight: FontWeight,
    /** Glass pill behind shuffle / previous / next / repeat. */
    val transportPill: Boolean,
    /** Glass card behind Sleep Timer / Lyrics / Queue. */
    val utilityPill: Boolean,
    val playShape: Shape,
    /** Play button uses the theme accent instead of white. */
    val playUsesAccent: Boolean
) {
    companion object {
        val Classic = NowPlayingLook(
            artShape = RoundedCornerShape(BxRadius.Xl),
            artWidthFraction = 1f,
            artSpin = false,
            centerText = false,
            titleSizeSp = 24,
            titleWeight = FontWeight.Bold,
            transportPill = true,
            utilityPill = true,
            playShape = CircleShape,
            playUsesAccent = false
        )

        /** A turning record: round cover, centred text, the usual pill controls. */
        val Vinyl = Classic.copy(
            artShape = CircleShape,
            artWidthFraction = 0.86f,
            artSpin = true,
            centerText = true,
            titleSizeSp = 26,
            playUsesAccent = true
        )

        /** Concert poster: a big, almost square-cornered cover, a loud left-aligned title, flat controls. */
        val Poster = Classic.copy(
            artShape = RoundedCornerShape(4.dp),
            titleSizeSp = 32,
            titleWeight = FontWeight.Black,
            transportPill = false,
            utilityPill = false,
            playShape = RoundedCornerShape(10.dp),
            playUsesAccent = true
        )

        /** Soft and airy: a squircle cover, centred text, no boxes behind the controls. */
        val Aura = Classic.copy(
            artShape = RoundedCornerShape(56.dp),
            artWidthFraction = 0.84f,
            centerText = true,
            titleSizeSp = 22,
            titleWeight = FontWeight.SemiBold,
            transportPill = false,
            utilityPill = false,
            playUsesAccent = true
        )
    }
}

fun NowPlayingLayout.look(): NowPlayingLook = when (this) {
    NowPlayingLayout.CLASSIC -> NowPlayingLook.Classic
    NowPlayingLayout.VINYL -> NowPlayingLook.Vinyl
    NowPlayingLayout.POSTER -> NowPlayingLook.Poster
    NowPlayingLayout.AURA -> NowPlayingLook.Aura
}

/** The layout the applied theme asks for; CLASSIC when there is no theme or it names none (or an unknown one). */
val AppearanceConfig.nowPlayingLayout: NowPlayingLayout
    get() = activeTheme?.layout?.nowPlaying
        ?.let { name -> NowPlayingLayout.entries.firstOrNull { it.name == name } }
        ?: NowPlayingLayout.CLASSIC

package com.beatraxus.app.ui.theme

import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * Corner radii of the redesigned look. The Material shape scale in [BeatraxusTheme] is built from
 * these same steps (and multiplied by a theme's corner scale), so a Material card, a dialog and a
 * hand-drawn surface that use the same step always match.
 */
object BxRadius {
    val Xs = 8.dp
    val Sm = 12.dp
    val Md = 16.dp
    val Lg = 24.dp
    val Xl = 32.dp
}

/** 4 dp spacing grid and the standard screen margin. */
object BxSpace {
    val Xxs = 4.dp
    val Xs = 8.dp
    val Sm = 12.dp
    val Md = 16.dp
    val Lg = 24.dp
    val Xl = 32.dp
    val ScreenMargin = 20.dp
}

/** Width of the 1 dp hairline that separates surfaces instead of glows and heavy blur. */
val BxHairlineWidth = 1.dp

/** Hairline colour; follows the active theme's divider token. */
val BxHairlineColor: Color get() = ThemePalette.current.divider

/** Draws the standard 1 dp hairline border around [shape]. */
fun Modifier.hairlineBorder(shape: Shape): Modifier = border(BxHairlineWidth, BxHairlineColor, shape)

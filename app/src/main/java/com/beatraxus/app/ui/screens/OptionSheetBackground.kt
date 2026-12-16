package com.beatraxus.app.ui.screens

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** Width of the edge over which a player option sheet blends into the video. */
val SheetFadeSize: Dp = 120.dp

/** The sheet edge that faces the video (the one that fades out). */
enum class SheetFadeEdge { Start, End, Top }

/**
 * Pitch-black, square-cornered background for the player option sheets. The first [SheetFadeSize] from [edge] ramps
 * from fully transparent to [innerAlpha] (eased, so there is no visible line), then the body goes on to [outerAlpha].
 * Callers pad their content by [fadeSize] on that edge, so the fade is added outside the content.
 */
fun Modifier.optionSheetBackground(
    edge: SheetFadeEdge,
    innerAlpha: Float = 0.45f,
    outerAlpha: Float = 0.60f,
    fadeSize: Dp = SheetFadeSize
): Modifier = drawBehind {
    val vertical = edge == SheetFadeEdge.Top
    val length = if (vertical) size.height else size.width
    if (length <= 0f) return@drawBehind
    val fade = (fadeSize.toPx() / length).coerceAtMost(1f)
    val steps = 12
    val stops = Array(steps + 2) { i ->
        if (i <= steps) {
            val t = i / steps.toFloat()
            fade * t to Color.Black.copy(alpha = innerAlpha * t * t * (3f - 2f * t))
        } else {
            1f to Color.Black.copy(alpha = outerAlpha)
        }
    }
    val fromFarSide = !vertical && ((edge == SheetFadeEdge.End) != (layoutDirection == LayoutDirection.Rtl))
    val near = Offset.Zero
    val far = if (vertical) Offset(0f, size.height) else Offset(size.width, 0f)
    drawRect(
        Brush.linearGradient(
            colorStops = *stops,
            start = if (fromFarSide) far else near,
            end = if (fromFarSide) near else far
        )
    )
}

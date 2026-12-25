package com.beatraxus.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Which page layout the skeleton imitates. */
enum class PageSkeletonKind { HOME, LIST, GRID, VIDEO }

/**
 * Placeholder shown while the side menu switches to another page: the page's blocks with a light sweep across them.
 * One Canvas, and the sweep is read only in the draw phase, so it never recomposes while the drawer is moving.
 */
@Composable
fun DrawerPageSkeleton(kind: PageSkeletonKind, columns: Int, modifier: Modifier = Modifier) {
    val sweep by rememberInfiniteTransition(label = "skeletonSweep").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart),
        label = "skeletonSweepX"
    )
    Canvas(modifier) {
        val band = size.width * 0.7f
        val x = -band + (size.width + band * 2f) * sweep
        val brush = Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.07f),
                Color.White.copy(alpha = 0.17f),
                Color.White.copy(alpha = 0.07f)
            ),
            start = Offset(x - band / 2f, 0f),
            end = Offset(x + band / 2f, band * 0.35f)
        )

        fun block(left: Float, top: Float, width: Float, height: Float, radius: Float) {
            if (top < size.height) {
                drawRoundRect(brush, Offset(left, top), Size(width, height), CornerRadius(radius, radius))
            }
        }

        val pad = 16.dp.toPx()
        val gap = 12.dp.toPx()
        val r = 14.dp.toPx()
        val line = 12.dp.toPx()
        val content = size.width - pad * 2f

        // Header: menu button, title, action button.
        val button = 42.dp.toPx()
        block(12.dp.toPx(), 4.dp.toPx(), button, button, button / 2f)
        block(68.dp.toPx(), 10.dp.toPx(), size.width * 0.14f, 8.dp.toPx(), 4.dp.toPx())
        block(68.dp.toPx(), 24.dp.toPx(), size.width * 0.36f, 16.dp.toPx(), 8.dp.toPx())
        block(size.width - 12.dp.toPx() - button, 4.dp.toPx(), button, button, button / 2f)

        var y = 66.dp.toPx()
        when (kind) {
            PageSkeletonKind.HOME -> {
                val hero = 180.dp.toPx()
                block(pad, y, content, hero, 24.dp.toPx())
                y += hero + 16.dp.toPx()
                val chip = (content - gap * 2f) / 3f
                repeat(3) { block(pad + it * (chip + gap), y, chip, 56.dp.toPx(), r) }
                y += 56.dp.toPx() + 22.dp.toPx()
                val card = 128.dp.toPx()
                while (y < size.height) {
                    block(pad, y, size.width * 0.4f, 16.dp.toPx(), 8.dp.toPx())
                    y += 30.dp.toPx()
                    var left = pad
                    while (left < size.width) {
                        block(left, y, card, card, r)
                        block(left, y + card + 8.dp.toPx(), card * 0.75f, line, line / 2f)
                        left += card + gap
                    }
                    y += card + 44.dp.toPx()
                }
            }
            PageSkeletonKind.LIST -> {
                block(pad, y, content, 44.dp.toPx(), 22.dp.toPx())
                y += 44.dp.toPx() + 14.dp.toPx()
                val art = 52.dp.toPx()
                var row = 0
                while (y < size.height) {
                    block(pad, y, art, art, 12.dp.toPx())
                    val textLeft = pad + art + gap
                    val textWidth = content - art - gap - 36.dp.toPx()
                    block(textLeft, y + 11.dp.toPx(), textWidth * (if (row % 2 == 0) 0.78f else 0.6f), line, line / 2f)
                    block(textLeft, y + 31.dp.toPx(), textWidth * (if (row % 3 == 0) 0.5f else 0.38f), line * 0.8f, line / 2f)
                    block(size.width - pad - 18.dp.toPx(), y + 17.dp.toPx(), 18.dp.toPx(), 18.dp.toPx(), 9.dp.toPx())
                    y += art + 14.dp.toPx()
                    row++
                }
            }
            PageSkeletonKind.GRID -> {
                val count = columns.coerceIn(1, 6)
                val cell = (content - gap * (count - 1)) / count
                // A single column is a wide card, not a full-width square.
                val art = if (count == 1) 120.dp.toPx() else cell
                while (y < size.height) {
                    repeat(count) {
                        val left = pad + it * (cell + gap)
                        block(left, y, cell, art, r)
                        block(left, y + art + 8.dp.toPx(), cell * 0.7f, line, line / 2f)
                    }
                    y += art + 34.dp.toPx()
                }
            }
            PageSkeletonKind.VIDEO -> {
                val thumb = content * 9f / 16f
                while (y < size.height) {
                    block(pad, y, content, thumb, r)
                    y += thumb + 10.dp.toPx()
                    block(pad, y, content * 0.7f, line, line / 2f)
                    block(pad, y + 20.dp.toPx(), content * 0.4f, line * 0.8f, line / 2f)
                    y += 50.dp.toPx()
                }
            }
        }
    }
}

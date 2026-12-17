package com.beatraxus.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.beatraxus.app.ui.theme.Icon
import kotlin.math.roundToInt

/**
 * Shrinks the whole Now Playing bar (background included) and moves it off the left edge (or the right
 * one, with [toRight]) as [progress]
 * goes 0 -> 1. Done at placement, so child bounds used by the Now Playing transition stay up to date.
 */
internal fun Modifier.miniPlayerTuck(toRight: Boolean, progress: () -> Float): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height) {
        val p = progress().coerceIn(0f, 1f)
        // Ends fully off-screen, so the hidden bar cannot be touched.
        val distance = (p * (placeable.width * 0.35f + 12.dp.toPx())).roundToInt()
        val x = if (toRight) distance else -distance
        placeable.placeWithLayer(x, 0) {
            transformOrigin = TransformOrigin(if (toRight) 1f else 0f, 0.5f)
            scaleX = 1f - 0.7f * p
            scaleY = 1f - 0.7f * p
            alpha = 1f - p * p
        }
    }
}

/** Watches touches without consuming them: a touch outside the bar hides it and still does its normal job. */
internal fun Modifier.hideMiniPlayerOnOutsideTouch(
    enabled: Boolean,
    barBounds: () -> Rect?,
    onHide: () -> Unit
): Modifier = composed {
    val isEnabled by rememberUpdatedState(enabled)
    val bounds by rememberUpdatedState(barBounds)
    val hide by rememberUpdatedState(onHide)
    val coordinates = remember { mutableStateOf<LayoutCoordinates?>(null) }

    onGloballyPositioned { coordinates.value = it }
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val c = coordinates.value
                val bar = bounds()
                if (isEnabled && c != null && c.isAttached && bar != null && !bar.contains(c.localToRoot(down.position))) {
                    hide()
                }
            }
        }
}

/** The small arrow tab left at the screen edge while the bar is hidden. [height] is the Now Playing bar's height. */
@Composable
internal fun MiniPlayerRevealTab(
    visible: Boolean,
    height: Dp,
    color: Color,
    onRight: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // As tall as the Now Playing bar and slim: flat on the screen edge, rounded on the side facing into the screen.
    val tabWidth = 26.dp
    val tabHeight = height
    // Built by hand because RoundedCornerShape shrinks a radius like this to half the tab's width.
    val shape = remember(onRight) {
        GenericShape { size, _ ->
            val round = CornerRadius(size.width)
            val flat = CornerRadius.Zero
            addRoundRect(
                RoundRect(
                    rect = Rect(0f, 0f, size.width, size.height),
                    topLeft = if (onRight) round else flat,
                    topRight = if (onRight) flat else round,
                    bottomRight = if (onRight) flat else round,
                    bottomLeft = if (onRight) round else flat
                )
            )
        }
    }
    // +1 slides off the right edge, -1 off the left one.
    val direction = if (onRight) 1 else -1
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = slideInHorizontally(tween(220, delayMillis = 200)) { it * direction } + fadeIn(tween(220, delayMillis = 200)),
        exit = slideOutHorizontally(tween(160)) { it * direction } + fadeOut(tween(160))
    ) {
        Box(
            modifier = Modifier
                .width(tabWidth)
                .height(tabHeight)
                .shadow(8.dp, shape, clip = false)
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            androidx.compose.ui.graphics.lerp(color, Color.White, 0.10f).copy(alpha = 0.96f),
                            color.copy(alpha = 0.96f)
                        )
                    )
                )
                .border(
                    0.8.dp,
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.08f))),
                    shape
                )
                .clickable(role = Role.Button, onClick = onClick),
            // The chevron sits toward the rounded side, away from the screen edge.
            contentAlignment = if (onRight) Alignment.CenterStart else Alignment.CenterEnd
        ) {
            Icon(
                if (onRight) Icons.Rounded.ChevronLeft else Icons.Rounded.ChevronRight,
                contentDescription = "Show now playing bar",
                tint = Color.White.copy(alpha = 0.92f),
                modifier = Modifier.padding(horizontal = 2.dp).size(20.dp)
            )
        }
    }
}

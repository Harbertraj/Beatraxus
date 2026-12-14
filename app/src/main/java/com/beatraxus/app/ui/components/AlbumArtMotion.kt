package com.beatraxus.app.ui.components

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.beatraxus.app.model.AlbumArtTransform
import kotlin.math.abs

/**
 * Song-change animations for the Now Playing cover, shared by the framed cover and Full Cover Art.
 * The whole cover (picture, rounded corners and border) is what moves.
 *
 * Use [albumArtContentTransform] as the AnimatedContent transitionSpec and put [albumArtMotion] on the
 * root of each piece of content.
 *
 * [order] counts song changes. It decides which cover is drawn on top: for "throw away" styles the
 * outgoing one, otherwise the incoming one.
 */
internal fun albumArtContentTransform(transform: AlbumArtTransform, order: Int): ContentTransform {
    val content = when (transform) {
        // Soft cross-fade; the new art settles in from a hair larger. The old art starts leaving only when the new
        // one is mostly in, so the two are never both faint with the background showing through.
        AlbumArtTransform.SOFT_FADE ->
            (fadeIn(tween(220, easing = LinearOutSlowInEasing)) +
                scaleIn(tween(260, easing = FastOutSlowInEasing), initialScale = 1.04f))
                .togetherWith(fadeOut(tween(140, delayMillis = 120)))
        // Depth: old art sinks back, new art rises up from behind.
        AlbumArtTransform.DEPTH ->
            (scaleIn(tween(260, easing = FastOutSlowInEasing), initialScale = 0.9f) +
                slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 10 } +
                fadeIn(tween(220)))
                .togetherWith(
                    scaleOut(tween(220, easing = FastOutSlowInEasing), targetScale = 0.94f) +
                        fadeOut(tween(160))
                )
        // Pop: new art springs in with a small, soft bounce.
        AlbumArtTransform.POP ->
            (scaleIn(
                spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                initialScale = 0.86f
            ) + fadeIn(tween(140)))
                .togetherWith(fadeOut(tween(120)))
        // Everything else is drawn by albumArtMotion (NONE simply switches).
        else -> EnterTransition.None.togetherWith(
            if (transform == AlbumArtTransform.NONE) ExitTransition.None
            // A fade from 1 to 1: invisible, but keeps the old cover until albumArtMotion has finished.
            // (Any real fade would draw it in a clipped layer and cut off a moving cover.)
            else fadeOut(tween(420), targetAlpha = 1f)
        )
    }
    val oldOnTop = transform == AlbumArtTransform.CARD_STACK || transform == AlbumArtTransform.DOOR
    return ContentTransform(
        targetContentEnter = content.targetContentEnter,
        initialContentExit = content.initialContentExit,
        targetContentZIndex = if (oldOnTop) -order.toFloat() else order.toFloat(),
        // No size animation, so nothing is clipped to the cover's own box while it travels.
        sizeTransform = null
    )
}

/** Moves one whole cover. [direction] is +1 for next and -1 for previous. */
@Composable
internal fun AnimatedContentScope.albumArtMotion(transform: AlbumArtTransform, direction: Int): Modifier {
    when (transform) {
        AlbumArtTransform.NONE,
        AlbumArtTransform.SOFT_FADE,
        AlbumArtTransform.DEPTH,
        AlbumArtTransform.POP -> return Modifier
        else -> Unit
    }
    val bouncy = transform == AlbumArtTransform.SWING || transform == AlbumArtTransform.DROP
    // 1 = waiting to come in, 0 = in place, -1 = gone.
    val phase by transition.animateFloat(
        transitionSpec = {
            if (bouncy && targetState == EnterExitState.Visible) spring(dampingRatio = 0.6f, stiffness = 220f)
            else tween(420, easing = FastOutSlowInEasing)
        },
        label = "albumArtPhase"
    ) { state ->
        when (state) {
            EnterExitState.PreEnter -> 1f
            EnterExitState.Visible -> 0f
            EnterExitState.PostExit -> -1f
        }
    }
    val dir = if (direction >= 0) 1f else -1f

    return Modifier.graphicsLayer {
        val p = phase
        val a = abs(p).coerceAtMost(1f)
        // Side of the screen the cover is on: positive = right.
        val x = p * dir
        val w = size.width
        val h = size.height
        // One cover width plus the screen margin, so a cover leaves the screen completely.
        val travel = w + 28.dp.toPx()
        cameraDistance = 14f * density

        when (transform) {
            AlbumArtTransform.SLIDE -> {
                translationX = x * travel
                scaleX = 1f - 0.06f * a
                scaleY = 1f - 0.06f * a
            }
            AlbumArtTransform.CUBE -> {
                transformOrigin = TransformOrigin(if (x > 0f) 0f else 1f, 0.5f)
                translationX = x * w
                rotationY = 90f * x
                alpha = if (a > 0.99f) 0f else 1f
            }
            // Old cover turns to its edge, then the new one turns into view.
            AlbumArtTransform.FLIP -> {
                rotationY = 180f * x
                alpha = if (a < 0.5f) 1f else 0f
            }
            AlbumArtTransform.FLIP_UP -> {
                rotationX = -180f * x
                alpha = if (a < 0.5f) 1f else 0f
            }
            AlbumArtTransform.SPIN -> {
                rotationZ = 180f * x
                scaleX = 1f - 0.85f * a
                scaleY = 1f - 0.85f * a
                alpha = 1f - a
            }
            // Old cover is tossed off the top of the stack; the next one comes up from under it.
            AlbumArtTransform.CARD_STACK -> {
                if (p < 0f) {
                    translationX = x * travel * 1.15f
                    rotationZ = 18f * x
                } else {
                    scaleX = 1f - 0.12f * a
                    scaleY = 1f - 0.12f * a
                    translationY = 24.dp.toPx() * a
                    alpha = 1f - 0.5f * a
                }
            }
            // Old cover swings open on its side hinge and shows the next one behind it.
            AlbumArtTransform.DOOR -> {
                if (p < 0f) {
                    transformOrigin = TransformOrigin(if (dir > 0f) 0f else 1f, 0.5f)
                    rotationY = 100f * x
                    alpha = if (a > 0.9f) (1f - a) * 10f else 1f
                } else {
                    scaleX = 1f - 0.1f * a
                    scaleY = 1f - 0.1f * a
                    alpha = 1f - a
                }
            }
            // Hung from the top edge, swinging into place.
            AlbumArtTransform.SWING -> {
                transformOrigin = TransformOrigin(0.5f, 0f)
                rotationZ = 40f * x
                alpha = 1f - a
            }
            // New cover drops in from above and bounces; the old one falls away.
            AlbumArtTransform.DROP -> {
                translationY = -p * h * 0.6f
                rotationZ = 6f * x
                alpha = 1f - a
            }
            AlbumArtTransform.ZOOM -> {
                val s = if (p > 0f) 1f - 0.6f * a else 1f + 0.5f * a
                scaleX = s
                scaleY = s
                alpha = 1f - a
            }
            // Rolls across like a wheel.
            AlbumArtTransform.ROLL -> {
                translationX = x * travel
                rotationZ = 90f * x
            }
            AlbumArtTransform.COVER_FLOW -> {
                translationX = x * w * 0.8f
                rotationY = -55f * x
                scaleX = 1f - 0.3f * a
                scaleY = 1f - 0.3f * a
                alpha = 1f - a
            }
            AlbumArtTransform.NONE,
            AlbumArtTransform.SOFT_FADE,
            AlbumArtTransform.DEPTH,
            AlbumArtTransform.POP -> Unit
        }
    }
}

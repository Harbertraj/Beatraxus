package com.beatraxus.app.ui.transitions

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.unit.IntOffset
import com.beatraxus.app.R

/**
 * One motion for every screen change.
 *
 * The screen on top slides over the one below, which drifts a quarter of the width the same way (parallax). Nothing
 * cross-fades: fading two full screens at once needs an off-screen buffer for each of them on every frame, and leaves
 * both half transparent in the middle, which read as a dim flash. A plain slide only moves layers the GPU already has.
 * For that each screen has to be opaque, see [OpaqueScreen].
 */
object ScreenTransitions {
    /** Quick to leave, long soft landing. */
    val Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    private const val SCREEN_MS = 400

    private fun spec() = tween<IntOffset>(SCREEN_MS, easing = Easing)

    fun pushEnter(): EnterTransition = slideInHorizontally(spec()) { it }
    fun pushExit(): ExitTransition = slideOutHorizontally(spec()) { -it / 4 }
    fun popEnter(): EnterTransition = slideInHorizontally(spec()) { -it / 4 }
    fun popExit(): ExitTransition = slideOutHorizontally(spec()) { it }

    /** For screens that come up from the bottom (video player); the screen below stays put. */
    fun riseEnter(): EnterTransition = slideInVertically(spec()) { it }
    fun sinkExit(): ExitTransition = slideOutVertically(spec()) { it }
    /** Holds the covered screen on display, unmoved, for as long as the one rising over it takes. */
    fun stay(): ExitTransition = slideOutVertically(spec()) { 0 }
}

/** The window's own background behind a screen, so it can slide over another one without showing it through. */
@Composable
fun OpaqueScreen(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(colorResource(R.color.bg_deep))) { content() }
}

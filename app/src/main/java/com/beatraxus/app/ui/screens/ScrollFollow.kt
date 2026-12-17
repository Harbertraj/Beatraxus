package com.beatraxus.app.ui.screens

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import kotlinx.coroutines.delay

/**
 * Lets a list follow playback (current scene or chapter) without fighting the person scrolling it. While a finger is on the
 * list, while it is still flinging, and for [IDLE_MS] after the finger lifts, [awaitIdle] does not return, so the list stays
 * exactly where the viewer put it and only goes back to the current item once they have stopped browsing.
 */
class UserScrollGuard(private val state: ScrollableState) {
    private var holding = false
    private var lastReleaseMs = 0L

    internal fun onTouch(down: Boolean) {
        holding = down
        if (!down) lastReleaseMs = System.currentTimeMillis()
    }

    private fun busy(): Boolean =
        holding || state.isScrollInProgress || System.currentTimeMillis() - lastReleaseMs < IDLE_MS

    /** Suspends until the viewer is not scrolling. Cancelled (and so restarted) whenever the followed item changes. */
    suspend fun awaitIdle() {
        while (busy()) delay(CHECK_MS)
    }

    private companion object {
        const val IDLE_MS = 8_000L
        const val CHECK_MS = 400L
    }
}

@Composable
fun rememberUserScrollGuard(state: LazyListState): UserScrollGuard {
    val guard = remember(state) { UserScrollGuard(state) }
    LaunchedEffect(state) {
        state.interactionSource.interactions.collect { i ->
            when (i) {
                is DragInteraction.Start -> guard.onTouch(true)
                is DragInteraction.Stop, is DragInteraction.Cancel -> guard.onTouch(false)
            }
        }
    }
    return guard
}

/**
 * Brings item [index] into view if it is not already, once the viewer is idle. An item that is already visible is left alone,
 * so a list that shows the current item never moves at all.
 */
suspend fun LazyListState.followItem(guard: UserScrollGuard, index: Int, scrollTo: Int = index) {
    if (index < 0) return
    guard.awaitIdle()
    if (layoutInfo.visibleItemsInfo.any { it.index == index }) return
    animateScrollToItem(scrollTo.coerceAtLeast(0))
}

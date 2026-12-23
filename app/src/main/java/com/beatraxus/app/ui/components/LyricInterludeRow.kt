package com.beatraxus.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.beatraxus.app.model.LyricDesign
import com.beatraxus.app.model.LyricInterlude

/** Brightness of a break that is not playing; the same idea as a lyric line that is not playing. */
private const val IDLE_ALPHA = 0.45f

/**
 * The lyric-list row of one instrumental break. It is always there, like a lyric line: resting while the break is
 * not playing, and animated in the style of the chosen lyric design while it is.
 */
@Composable
internal fun LyricInterludeRow(
    interlude: LyricInterlude,
    design: LyricDesign,
    isActive: Boolean,
    isPlaying: Boolean,
    height: Dp,
    progressMs: () -> Long,
    onClick: () -> Unit
) {
    val live = animateFloatAsState(
        targetValue = if (isActive) 1f else 0f,
        animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
        label = "interludeLive"
    )
    // Only the playing break runs a frame clock; pausing holds the picture where it is.
    val time = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isActive, isPlaying) {
        if (!isActive || !isPlaying) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            time.floatValue += ((now - last) / 1e9f).coerceIn(0f, 0.05f)
            last = now
        }
    }

    val signal = LocalLyricSignal.current
    val ink = LocalLyricInkColor.current
    val album = LocalLyricAlbumColor.current
    val color = when (design) {
        LyricDesign.SPECTRAL_INK -> ink ?: design.fillColor()
        LyricDesign.SOUNDSTAGE -> albumTone(album, 0.75f, design.fillColor())
        else -> design.fillColor()
    }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp) // the same breathing room as a lyric line
            .height(height)
            .graphicsLayer { alpha = IDLE_ALPHA + (1f - IDLE_ALPHA) * live.value }
            .semantics { contentDescription = "Instrumental" }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
    ) {
        val amount = live.value
        val reacting = if (amount > 0f) signal else null
        reacting?.frame?.floatValue // new audio frame -> redraw
        drawInterludeMark(
            design,
            InterludeFrame(
                live = amount,
                time = time.floatValue,
                progress = if (isActive) interlude.progress(progressMs()) else 0f,
                color = color,
                bass = reacting?.bass?.floatValue ?: 0f,
                beat = reacting?.beat?.floatValue ?: 0f,
                level = reacting?.let { s -> { at: Float -> s.bandAt(at) } }
            )
        )
    }
}

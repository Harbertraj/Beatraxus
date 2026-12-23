package com.beatraxus.app.ui.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp
import com.beatraxus.app.model.LyricDesign
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

/*
 * The "music only" mark of each lyric design. Every one rests as a small dim shape (a break that is coming or has
 * passed) and grows into its animation while that break is playing; `live` runs 0..1 between the two.
 */

/** What one frame of an interlude mark is drawn from. */
internal class InterludeFrame(
    val live: Float,
    /** Seconds of animation; it stops while the song is paused. */
    val time: Float,
    /** How far through the break the song is, 0..1. */
    val progress: Float,
    val color: Color,
    val bass: Float = 0f,
    val beat: Float = 0f,
    /** Spectrum level 0..1 at a position 0 (low) .. 1 (high), or null when not reacting to the audio. */
    val level: ((Float) -> Float)? = null
)

private fun mix(a: Float, b: Float, f: Float) = a + (b - a) * f

/** A smooth, never quite repeating 0..1 movement, different for every [i]. */
private fun wobble(time: Float, i: Int): Float =
    (0.5f + 0.32f * sin(time * (7.1f + i * 1.3f) + i * 2.1f) + 0.18f * sin(time * (11.7f - i * 0.9f) + i * 4.4f))
        .coerceIn(0f, 1f)

internal fun DrawScope.drawInterludeMark(design: LyricDesign, f: InterludeFrame) {
    when (design) {
        LyricDesign.CLASSIC -> drawClassicMark(f)
        LyricDesign.SPECTRAL_INK -> drawInkMark(f)
        LyricDesign.SHOCKWAVE -> drawShockMark(f)
        LyricDesign.SUSTAIN_STRETCH -> drawLiftMark(f)
        LyricDesign.SOUNDSTAGE -> drawStageMark(f)
        LyricDesign.WAVEFORM_RIBBON -> drawRibbonMark(f)
    }
}

/** Five dots that rise into five equalizer bars standing on one baseline. */
private fun DrawScope.drawClassicMark(f: InterludeFrame) {
    val u = 1.dp.toPx()
    val width = 2.8f * u
    val pitch = 5.4f * u
    val base = center.y + 12f * u
    val reach = floatArrayOf(0.6f, 0.75f, 1f, 0.95f, 0.55f)
    for (i in 0 until 5) {
        val bar = (8f + 19f * reach[i] * wobble(f.time, i)) * u
        val h = mix(width, bar, f.live)
        val cy = mix(center.y, base - h / 2f, f.live)
        drawRoundRect(
            color = f.color,
            topLeft = Offset(center.x + (i - 2) * pitch - width / 2f, cy - h / 2f),
            size = Size(width, h),
            cornerRadius = CornerRadius(width / 2f, width / 2f)
        )
    }
}

/** Liquid Ink: five drops that fill with waving ink, one after another, counting down to the next line. */
private fun DrawScope.drawInkMark(f: InterludeFrame) {
    val u = 1.dp.toPx()
    val pitch = mix(6f, 17f, f.live) * u
    val r = mix(1.8f, 6f, f.live) * u
    for (i in 0 until 5) {
        val filling = (f.progress * 5f - i).coerceIn(0f, 1f)
        val cx = center.x + (i - 2) * pitch
        val cy = center.y + sin(f.time * 2.4f + i * 0.9f) * (1.5f + 2.5f * f.bass) * u * f.live
        drawCircle(f.color.copy(alpha = mix(1f, 0.22f, f.live)), r, Offset(cx, cy))
        if (f.live <= 0.01f) continue
        val level = cy + r - 2f * r * (0.2f + 0.8f * filling)
        val drop = Path().apply { addOval(Rect(cx - r, cy - r, cx + r, cy + r)) }
        val ink = Path().apply {
            moveTo(cx - r, cy + r)
            for (s in 0..10) {
                val x = cx - r + 2f * r * s / 10f
                lineTo(x, level + sin(f.time * 5f + s * 0.65f + i) * 1.3f * u * (1f - filling))
            }
            lineTo(cx + r, cy + r)
            close()
        }
        clipPath(drop) { drawPath(ink, f.color.copy(alpha = f.live)) }
        drawCircle(Color.White.copy(alpha = 0.55f * f.live), 1.1f * u, Offset(cx - r * 0.35f, cy - r * 0.35f))
    }
}

/** Shockwave: a pulsing core that throws red and cyan rings, with the dots around it jumping as they pass. */
private fun DrawScope.drawShockMark(f: InterludeFrame) {
    val u = 1.dp.toPx()
    val split = (1f + 2.5f * f.beat) * u * f.live
    if (f.live > 0.01f) {
        for (k in 0 until 3) {
            val phase = (f.time * 0.85f + k / 3f) % 1f
            val radius = (4f + 30f * phase) * u
            val a = (1f - phase) * (1f - phase) * f.live
            val width = Stroke(mix(2.4f, 0.6f, phase) * u)
            drawCircle(Color(0xFFFF4D6D).copy(alpha = a), radius, Offset(center.x - split, center.y), style = width)
            drawCircle(Color(0xFF4DE8FF).copy(alpha = a), radius, Offset(center.x + split, center.y), style = width)
        }
    }
    val pulse = max(f.beat, max(0f, sin(f.time * 2f * PI.toFloat() * 0.85f * 3f)) * 0.6f)
    for (i in -2..2) {
        val pitch = mix(6f, 14f, f.live) * u
        val jump = max(0f, sin(f.time * 6f - abs(i) * 1.2f)) * 5f * u * f.live * if (i == 0) 0f else 1f
        val core = if (i == 0) mix(1.8f, 5f + 2.5f * pulse, f.live) else mix(1.8f, 2.4f, f.live)
        drawCircle(f.color, core * u, Offset(center.x + i * pitch, center.y - jump))
    }
}

/** Sustain Lift: dots float up one by one on a soft light, over a line that grows with the break. */
private fun DrawScope.drawLiftMark(f: InterludeFrame) {
    val u = 1.dp.toPx()
    val pitch = mix(6f, 15f, f.live) * u
    for (i in 0 until 5) {
        val lift = max(0f, sin(f.time * 3.2f - i * 0.65f))
        val c = Offset(center.x + (i - 2) * pitch, center.y - lift * 10f * u * f.live)
        if (f.live > 0.01f) drawCircle(f.color.copy(alpha = 0.22f * lift * f.live), 9f * u, c)
        drawCircle(f.color, mix(1.8f, 2.8f + 1.4f * lift, f.live) * u, c)
    }
    if (f.live > 0.01f) {
        val left = center.x - 36f * u
        val y = center.y + 12f * u
        drawLine(f.color.copy(alpha = 0.2f * f.live), Offset(left, y), Offset(left + 72f * u, y), 2f * u, StrokeCap.Round)
        drawLine(f.color.copy(alpha = f.live), Offset(left, y), Offset(left + 72f * u * f.progress, y), 2f * u, StrokeCap.Round)
    }
}

/** 3D Soundstage: solid equalizer blocks with a lit top, a shaded side and a reflection on the floor. */
private fun DrawScope.drawStageMark(f: InterludeFrame) {
    val u = 1.dp.toPx()
    val width = mix(3.5f, 7f, f.live) * u
    val pitch = mix(7f, 14f, f.live) * u
    val depth = mix(1f, 3.5f, f.live) * u
    val floor = center.y + mix(2f, 11f, f.live) * u
    for (i in 0 until 7) {
        // Two extra blocks only appear while the break is playing.
        val shown = if (i == 0 || i == 6) f.live else 1f
        if (shown <= 0.01f) continue
        val music = f.level?.invoke(i / 6f) ?: wobble(f.time * 0.8f, i)
        val h = mix(3.5f, 5f + 21f * (0.7f * music + 0.3f * wobble(f.time, i)), f.live) * u
        val x = center.x + (i - 3) * pitch - width / 2f
        val top = floor - h
        drawRoundRect(f.color.copy(alpha = shown), Offset(x, top), Size(width, h))
        val side = Path().apply {
            moveTo(x + width, top); lineTo(x + width + depth, top - depth)
            lineTo(x + width + depth, floor - depth); lineTo(x + width, floor); close()
        }
        drawPath(side, f.color.copy(alpha = 0.45f * shown))
        val cap = Path().apply {
            moveTo(x, top); lineTo(x + depth, top - depth)
            lineTo(x + width + depth, top - depth); lineTo(x + width, top); close()
        }
        drawPath(cap, Color.White.copy(alpha = 0.55f * shown))
        drawRoundRect(f.color.copy(alpha = 0.18f * f.live * shown), Offset(x, floor + 1.5f * u), Size(width, h * 0.32f))
    }
}

/** Waveform Ribbon: silk strands that open out of the dots and take colour as the break plays. */
private fun DrawScope.drawRibbonMark(f: InterludeFrame) {
    val u = 1.dp.toPx()
    if (f.live < 0.99f) {
        for (i in -2..2) drawCircle(f.color.copy(alpha = 1f - f.live), 1.8f * u, Offset(center.x + i * 6f * u, center.y))
    }
    if (f.live <= 0.01f) return
    val half = mix(12f, 78f, f.live) * u
    val steps = 48
    for (k in 0 until 3) {
        val played = Path()
        val ahead = Path()
        for (s in 0..steps) {
            val at = s / steps.toFloat()
            val music = f.level?.invoke(at) ?: 0.55f
            val amp = (13f - 3f * k) * u * f.live * (0.45f + 0.75f * music) * sin(PI.toFloat() * at)
            val x = center.x - half + 2f * half * at
            val y = center.y + amp * sin(at * (9f + k * 3f) - f.time * (3.2f + k) + k * 2f)
            val done = at <= f.progress
            val path = if (done) played else ahead
            if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
            // Carry the pen across the point where the colour changes, so the strand has no break.
            if (done && (s + 1) / steps.toFloat() > f.progress) ahead.moveTo(x, y)
            else if (s == 0 && !done) ahead.moveTo(x, y)
        }
        val stroke = Stroke(width = (2.2f - 0.5f * k) * u, cap = StrokeCap.Round)
        drawPath(played, f.color.copy(alpha = f.live * (1f - 0.22f * k)), style = stroke)
        drawPath(ahead, f.color.copy(alpha = f.live * (0.32f - 0.07f * k)), style = stroke)
    }
}

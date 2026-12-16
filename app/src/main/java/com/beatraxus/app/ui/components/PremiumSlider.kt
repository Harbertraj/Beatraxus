package com.beatraxus.app.ui.components

import com.beatraxus.app.ui.theme.BxRadius
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.beatraxus.app.model.SliderStyle
import com.beatraxus.app.ui.theme.PremiumTeal
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/** The slider look chosen in Settings > Settings Interface. Provided once at the app root. */
val LocalSliderStyle = compositionLocalOf { SliderStyle.RULER }

/** Space kept at both ends of the track so the thumb never leaves the control. */
private val SliderPad = 12.dp

/**
 * Drop-in replacement for the Material [androidx.compose.material3.Slider] that draws itself in the
 * style from [LocalSliderStyle]. Same behaviour (tap, drag, steps, disabled, interaction source).
 */
@Composable
fun PremiumSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    enabled: Boolean = true,
    accentColor: Color = PremiumTeal,
    thumbColor: Color = accentColor,
    onValueChangeFinished: (() -> Unit)? = null,
    interactionSource: MutableInteractionSource? = null
) {
    val style = LocalSliderStyle.current
    val span = valueRange.endInclusive - valueRange.start
    val fraction = if (span == 0f) 0f else ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val currentChange by rememberUpdatedState(onValueChange)
    val currentFinished by rememberUpdatedState(onValueChangeFinished)
    var pressed by remember { mutableStateOf(false) }
    val press by animateFloatAsState(if (pressed) 1f else 0f, tween(140), label = "sliderPress")
    val padPx = with(LocalDensity.current) { SliderPad.toPx() }
    val pressHolder = remember { arrayOfNulls<PressInteraction.Press>(1) }

    fun valueAt(x: Float, widthPx: Float): Float {
        val usable = (widthPx - 2f * padPx).coerceAtLeast(1f)
        var f = ((x - padPx) / usable).coerceIn(0f, 1f)
        if (steps > 0) f = (f * (steps + 1)).roundToInt() / (steps + 1).toFloat()
        return valueRange.start + f * span
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 32.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .semantics {
                if (!enabled) disabled()
                progressBarRangeInfo = ProgressBarRangeInfo(
                    value.coerceIn(valueRange.start, valueRange.endInclusive),
                    valueRange.start..valueRange.endInclusive,
                    steps
                )
                setProgress { target ->
                    currentChange(target.coerceIn(valueRange.start, valueRange.endInclusive))
                    true
                }
            }
            .pointerInput(enabled, valueRange.start, valueRange.endInclusive, steps, padPx) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    currentChange(valueAt(offset.x, size.width.toFloat()))
                    currentFinished?.invoke()
                }
            }
            .pointerInput(enabled, valueRange.start, valueRange.endInclusive, steps, padPx) {
                if (!enabled) return@pointerInput
                fun release() {
                    pressed = false
                    pressHolder[0]?.let { interactionSource?.tryEmit(PressInteraction.Release(it)) }
                    pressHolder[0] = null
                }
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        pressed = true
                        val p = PressInteraction.Press(offset)
                        pressHolder[0] = p
                        interactionSource?.tryEmit(p)
                        currentChange(valueAt(offset.x, size.width.toFloat()))
                    },
                    onDragEnd = {
                        release()
                        currentFinished?.invoke()
                    },
                    onDragCancel = { release() },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        currentChange(valueAt(change.position.x, size.width.toFloat()))
                    }
                )
            }
    ) {
        Canvas(Modifier.matchParentSize()) {
            drawSliderStyle(style, fraction, accentColor, thumbColor, press)
        }
    }
}

private val Inactive = Color.White.copy(alpha = 0.10f)

private fun DrawScope.roundBar(color: Color, x0: Float, x1: Float, cy: Float, thickness: Float) {
    if (x1 <= x0) return
    drawRoundRect(color, Offset(x0, cy - thickness / 2f), Size(x1 - x0, thickness), CornerRadius(thickness / 2f))
}

/** Draws one slider of [style] at [f] (0..1). [press] (0..1) grows the thumb while dragging. */
internal fun DrawScope.drawSliderStyle(
    style: SliderStyle,
    f: Float,
    accent: Color,
    thumb: Color,
    press: Float
) {
    val pad = SliderPad.toPx()
    val h = size.height
    val cy = h / 2f
    val x0 = pad
    val x1 = (size.width - pad).coerceAtLeast(x0 + 1f)
    val tx = x0 + (x1 - x0) * f

    when (style) {
        // The original look: slim track and a round thumb.
        SliderStyle.CLASSIC -> {
            val th = 4.dp.toPx()
            roundBar(Inactive, x0, x1, cy, th)
            roundBar(accent, x0, tx, cy, th)
            drawCircle(thumb, (10f + 2f * press).dp.toPx(), Offset(tx, cy))
        }

        // Hairline track with a small ring thumb.
        SliderStyle.HAIRLINE -> {
            val th = 2.dp.toPx()
            roundBar(Color.White.copy(0.18f), x0, x1, cy, th)
            roundBar(accent, x0, tx, cy, th)
            val r = (7f + 1.5f * press).dp.toPx()
            drawCircle(Color(0xFF0A0C10), r, Offset(tx, cy))
            drawCircle(accent, r, Offset(tx, cy), style = Stroke(2.dp.toPx()))
        }

        // Chunky pill filled with colour and a grip line at the edge.
        SliderStyle.PILL_FILL -> {
            val bh = minOf(h, 22.dp.toPx())
            val bx0 = x0 - 6.dp.toPx()
            val bx1 = x1 + 6.dp.toPx()
            val top = cy - bh / 2f
            val r = CornerRadius(bh / 2f)
            drawRoundRect(Color.White.copy(0.08f), Offset(bx0, top), Size(bx1 - bx0, bh), r)
            val clip = Path().apply {
                addRoundRect(androidx.compose.ui.geometry.RoundRect(bx0, top, bx1, top + bh, r))
            }
            clipPath(clip) {
                drawRect(accent, Offset(bx0, top), Size((tx + 6.dp.toPx()) - bx0, bh))
            }
            val gh = bh * (0.45f + 0.1f * press)
            drawRoundRect(
                Color.White.copy(0.92f), Offset(tx - 1.5.dp.toPx(), cy - gh / 2f),
                Size(3.dp.toPx(), gh), CornerRadius(1.5.dp.toPx())
            )
        }

        // Soft neon glow around the active track and thumb.
        SliderStyle.GLOW -> {
            val th = 4.dp.toPx()
            roundBar(Inactive, x0, x1, cy, th)
            for (i in 3 downTo 1) roundBar(accent.copy(alpha = 0.10f), x0, tx, cy, th + i * 4.dp.toPx())
            roundBar(accent, x0, tx, cy, th)
            val gr = (16f + 3f * press).dp.toPx()
            drawCircle(
                Brush.radialGradient(listOf(accent.copy(0.45f), Color.Transparent), Offset(tx, cy), gr),
                gr, Offset(tx, cy)
            )
            drawCircle(Color.White, 6.dp.toPx(), Offset(tx, cy))
            drawCircle(accent, 8.dp.toPx(), Offset(tx, cy), style = Stroke(2.dp.toPx()))
        }

        // Accent gradient on the active part, white thumb with a coloured ring.
        SliderStyle.GRADIENT -> {
            val th = 6.dp.toPx()
            roundBar(Inactive, x0, x1, cy, th)
            if (tx > x0) {
                drawRoundRect(
                    Brush.horizontalGradient(
                        listOf(accent.copy(0.55f), lerpColor(accent, Color.White, 0.35f)),
                        startX = x0, endX = tx
                    ),
                    Offset(x0, cy - th / 2f), Size(tx - x0, th), CornerRadius(th / 2f)
                )
            }
            val r = (9f + 1.5f * press).dp.toPx()
            drawCircle(Color.White, r, Offset(tx, cy))
            drawCircle(accent, r - 1.5.dp.toPx(), Offset(tx, cy), style = Stroke(3.dp.toPx()))
        }

        // Matches the Onyx toggle: dark inset groove, accent fill, metallic thumb with a light.
        SliderStyle.ONYX -> {
            val th = 10.dp.toPx()
            val top = cy - th / 2f
            drawRoundRect(Color(0xFF0A0C10), Offset(x0 - 4.dp.toPx(), top), Size(x1 - x0 + 8.dp.toPx(), th), CornerRadius(th / 2f))
            drawRoundRect(
                Color.White.copy(0.06f), Offset(x0 - 4.dp.toPx(), top), Size(x1 - x0 + 8.dp.toPx(), th),
                CornerRadius(th / 2f), style = Stroke(1.dp.toPx())
            )
            roundBar(accent.copy(0.85f), x0, tx, cy, th - 4.dp.toPx())
            val r = (12f + 1.5f * press).dp.toPx()
            drawCircle(Color.Black.copy(0.35f), r + 1.5.dp.toPx(), Offset(tx, cy + 1.5.dp.toPx()))
            drawCircle(
                Brush.verticalGradient(listOf(Color(0xFF2C323D), Color(0xFF161921)), cy - r, cy + r),
                r, Offset(tx, cy)
            )
            drawCircle(Color.White.copy(0.10f), r, Offset(tx, cy), style = Stroke(1.dp.toPx()))
            drawCircle(accent.copy(0.30f), 8.dp.toPx(), Offset(tx, cy))
            drawCircle(accent, 4.5.dp.toPx(), Offset(tx, cy))
        }

        // Equalizer bars that grow taller to the right.
        SliderStyle.BARS -> {
            val n = 24
            val maxH = h * 0.78f
            val minH = 6.dp.toPx()
            for (i in 0 until n) {
                val t = i / (n - 1).toFloat()
                val x = x0 + (x1 - x0) * t
                val bh = minH + (maxH - minH) * t
                val lit = t <= f + 0.001f
                val current = lit && (i + 1) / (n - 1).toFloat() > f + 0.001f
                drawLine(
                    color = when {
                        current -> Color.White.copy(0.95f)
                        lit -> accent
                        else -> Color.White.copy(0.12f)
                    },
                    start = Offset(x, cy - bh / 2f), end = Offset(x, cy + bh / 2f),
                    strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round
                )
            }
        }

        // A row of dots that light up, with a bigger dot as the handle.
        SliderStyle.DOTS -> {
            val n = 16
            for (i in 0 until n) {
                val t = i / (n - 1).toFloat()
                drawCircle(
                    if (t <= f + 0.001f) accent else Color.White.copy(0.14f),
                    2.5.dp.toPx(), Offset(x0 + (x1 - x0) * t, cy)
                )
            }
            drawCircle(accent.copy(0.28f), (11f + 2f * press).dp.toPx(), Offset(tx, cy))
            drawCircle(accent, 6.5.dp.toPx(), Offset(tx, cy))
            drawCircle(Color.White.copy(0.85f), 2.dp.toPx(), Offset(tx, cy))
        }

        // LED level meter: accent, then amber, then red near the top.
        SliderStyle.LED_METER -> {
            val n = 14
            val gap = 2.dp.toPx()
            val bw = ((x1 - x0) - gap * (n - 1)) / n
            val bh = 14.dp.toPx()
            for (i in 0 until n) {
                val t = (i + 0.5f) / n
                val on = t <= f
                val base = when {
                    t > 0.85f -> Color(0xFFFF5252)
                    t > 0.62f -> Color(0xFFFFC83D)
                    else -> accent
                }
                drawRoundRect(
                    if (on) base else Color.White.copy(0.10f),
                    Offset(x0 + i * (bw + gap), cy - bh / 2f), Size(bw, bh), CornerRadius(2.dp.toPx())
                )
            }
        }

        // Thin track with a diamond handle.
        SliderStyle.DIAMOND -> {
            val th = 2.dp.toPx()
            roundBar(Color.White.copy(0.16f), x0, x1, cy, th)
            roundBar(accent, x0, tx, cy, th)
            val s = (6f + 1f * press).dp.toPx()
            rotate(45f, Offset(tx, cy)) {
                drawRect(accent, Offset(tx - s, cy - s), Size(s * 2f, s * 2f))
                drawRect(Color.White.copy(0.65f), Offset(tx - s, cy - s), Size(s * 2f, s * 2f), style = Stroke(1.dp.toPx()))
            }
        }

        // Ruler ticks with a needle.
        SliderStyle.RULER -> {
            val n = 21
            for (i in 0 until n) {
                val t = i / (n - 1).toFloat()
                val x = x0 + (x1 - x0) * t
                val major = i % 5 == 0
                drawLine(
                    if (t <= f + 0.001f) accent else Color.White.copy(0.25f),
                    Offset(x, cy + 2.dp.toPx()), Offset(x, cy + (if (major) 11f else 6f).dp.toPx()),
                    strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round
                )
            }
            drawLine(
                accent, Offset(tx, cy - 9.dp.toPx()), Offset(tx, cy + 11.dp.toPx()),
                strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round
            )
            drawCircle(accent, (3.5f + 1f * press).dp.toPx(), Offset(tx, cy - 10.dp.toPx()))
        }

        // Wavy active track and a pill-shaped handle.
        SliderStyle.WAVE -> {
            val th = 3.dp.toPx()
            val amp = (3f + 1.5f * press).dp.toPx()
            val wl = 18.dp.toPx()
            roundBar(Color.White.copy(0.14f), tx, x1, cy, th)
            if (tx > x0) {
                val path = Path()
                var x = x0
                path.moveTo(x, cy)
                while (x < tx) {
                    x = (x + 2f).coerceAtMost(tx)
                    path.lineTo(x, cy + amp * sin(((x - x0) / wl * 2.0 * PI).toFloat()))
                }
                drawPath(path, accent, style = Stroke(th, cap = StrokeCap.Round))
            }
            val hh = (18f + 2f * press).dp.toPx()
            drawRoundRect(accent, Offset(tx - 2.dp.toPx(), cy - hh / 2f), Size(4.dp.toPx(), hh), CornerRadius(2.dp.toPx()))
        }

        // Slim track with a wide capsule handle.
        SliderStyle.CAPSULE -> {
            val th = 4.dp.toPx()
            roundBar(Inactive, x0, x1, cy, th)
            roundBar(accent.copy(0.7f), x0, tx, cy, th)
            val cw = 30.dp.toPx()
            val ch = (16f + 2f * press).dp.toPx()
            drawRoundRect(accent, Offset(tx - cw / 2f, cy - ch / 2f), Size(cw, ch), CornerRadius(ch / 2f))
            drawRoundRect(
                Color.White.copy(0.45f), Offset(tx - 1.dp.toPx(), cy - 3.dp.toPx()),
                Size(2.dp.toPx(), 6.dp.toPx()), CornerRadius(1.dp.toPx())
            )
        }
    }
}

/**
 * Settings Interface > "Slider Style": pick the look of every slider on the settings screens.
 * Each card shows a live preview that moves by itself.
 */
@Composable
fun SliderStyleSection(
    selected: SliderStyle,
    onSelect: (SliderStyle) -> Unit
) {
    val transition = rememberInfiniteTransition(label = "sliderPreview")
    val previewFraction by transition.animateFloat(
        initialValue = 0.15f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "previewFraction"
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column {
            Text("Slider Style", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(
                "Changes the look of the sliders on the settings screens",
                color = Color.White.copy(0.6f), fontSize = 12.sp
            )
        }
        SliderStyle.entries.chunked(2).forEach { rowStyles ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                rowStyles.forEach { style ->
                    SliderStyleCard(
                        style = style,
                        isSelected = style == selected,
                        fraction = { previewFraction },
                        onClick = { onSelect(style) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (rowStyles.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SliderStyleCard(
    style: SliderStyle,
    isSelected: Boolean,
    fraction: () -> Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = PremiumTeal
    val shape = RoundedCornerShape(BxRadius.Md)
    Column(
        modifier = modifier
            .clip(shape)
            .background(if (isSelected) accent.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.04f))
            .border(1.dp, if (isSelected) accent.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.08f), shape)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Canvas(Modifier.fillMaxWidth().height(32.dp)) {
            drawSliderStyle(style, fraction(), accent, accent, 0f)
        }
        Text(
            style.label,
            color = if (isSelected) accent else Color.White.copy(0.85f),
            fontSize = 12.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center
        )
    }
}

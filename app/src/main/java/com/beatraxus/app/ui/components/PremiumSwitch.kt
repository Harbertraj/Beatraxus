package com.beatraxus.app.ui.components

import com.beatraxus.app.ui.theme.BxRadius
import com.beatraxus.app.ui.theme.bgTone
import com.beatraxus.app.ui.theme.PremiumTeal
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.text.style.TextAlign
import com.beatraxus.app.model.ToggleStyle
import kotlinx.coroutines.delay


/** The toggle look chosen in Settings > Settings Interface. Provided once at the app root. */
val LocalToggleStyle = compositionLocalOf { ToggleStyle.ROCKER }

private val ToggleW = 64.dp
private val ToggleH = 36.dp

private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

/**
 * The app's on/off toggle. Every style is the same 64x36dp size, so screens that lay it out
 * (or scale it down in compact headers) work with all of them. The look comes from [LocalToggleStyle].
 */
@Composable
fun PremiumSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accentColor: Color = PremiumTeal // Default Teal
) {
    val style = LocalToggleStyle.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .size(ToggleW, ToggleH)
            .graphicsLayer { alpha = if (enabled || style == ToggleStyle.ONYX) 1f else 0.5f }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onCheckedChange?.invoke(!checked)
            }
    ) {
        ToggleBody(style, checked, accentColor)
    }
}

/** The drawn toggle (no click handling), so it can also be shown as a live preview. */
@Composable
internal fun ToggleBody(style: ToggleStyle, checked: Boolean, accent: Color) {
    if (style == ToggleStyle.ONYX) {
        OnyxBody(checked, accent)
        return
    }
    val p by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(durationMillis = 280),
        label = "toggleProgress"
    )
    when (style) {
        ToggleStyle.IOS -> IosBody(p, accent)
        ToggleStyle.MATERIAL -> MaterialBody(p, accent)
        ToggleStyle.NEON -> NeonBody(p, accent)
        ToggleStyle.GLASS -> GlassBody(p, accent)
        ToggleStyle.MINIMAL -> MinimalBody(p, accent)
        ToggleStyle.SEGMENTED -> SegmentedBody(p, accent)
        ToggleStyle.GRADIENT -> GradientBody(p, accent)
        ToggleStyle.LED -> LedBody(p, accent)
        ToggleStyle.RING -> RingBody(p, accent)
        ToggleStyle.DAY_NIGHT -> DayNightBody(p)
        ToggleStyle.ROCKER -> RockerBody(p, accent)
        ToggleStyle.FILL_BAR -> FillBarBody(p, accent)
        ToggleStyle.ONYX -> Unit
    }
}

// 1. Classic pill: solid colour track, white round thumb.
@Composable
private fun IosBody(p: Float, accent: Color) {
    Box(
        Modifier.size(ToggleW, ToggleH)
            .clip(RoundedCornerShape(BxRadius.Lg))
            .background(lerpColor(Color(0xFF3A3D45), accent, p)),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            Modifier.padding(2.dp)
                .offset(x = (28f * p).dp)
                .size(32.dp)
                .shadow(3.dp, CircleShape)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

// 2. Material check: outlined when off, filled with a growing thumb and a check mark when on.
@Composable
private fun MaterialBody(p: Float, accent: Color) {
    val outline = Color(0xFF8A8F99)
    Box(
        Modifier.size(ToggleW, ToggleH)
            .clip(RoundedCornerShape(BxRadius.Lg))
            .background(lerpColor(Color(0xFF1E2128), accent, p))
            .border(mix(2f, 0f, p).dp, outline.copy(alpha = 1f - p), RoundedCornerShape(BxRadius.Lg)),
        contentAlignment = Alignment.CenterStart
    ) {
        val thumb = mix(16f, 26f, p)
        Box(
            Modifier.offset(x = mix(10f, 34f, p).dp)
                .size(thumb.dp)
                .clip(CircleShape)
                .background(lerpColor(outline, Color.White, p)),
            contentAlignment = Alignment.Center
        ) {
            if (p > 0.5f) {
                Canvas(Modifier.size(14.dp)) {
                    val a = ((p - 0.5f) * 2f).coerceIn(0f, 1f)
                    val path = Path().apply {
                        moveTo(size.width * 0.12f, size.height * 0.55f)
                        lineTo(size.width * 0.40f, size.height * 0.82f)
                        lineTo(size.width * 0.88f, size.height * 0.20f)
                    }
                    drawPath(
                        path, accent.copy(alpha = a),
                        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
        }
    }
}

// 3. Neon glow: dark track with a glowing accent outline and thumb.
@Composable
private fun NeonBody(p: Float, accent: Color) {
    val shape = RoundedCornerShape(BxRadius.Lg)
    Box(
        Modifier.size(ToggleW, ToggleH)
            .shadow((10f * p).dp, shape, ambientColor = accent, spotColor = accent)
            .clip(shape)
            .background(Color(0xFF07090D))
            .border(1.5.dp, lerpColor(Color(0xFF2A303A), accent, p), shape),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            Modifier.padding(start = 5.dp)
                .offset(x = (30f * p).dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(Brush.radialGradient(listOf(lerpColor(Color(0xFF4A515E), Color.White, p * 0.6f), lerpColor(Color(0xFF2A303A), accent, p))))
                .border(1.dp, lerpColor(Color(0xFF3A404B), accent, p), CircleShape)
        )
    }
}

// 4. Frosted glass: translucent track with an accent tint and a glossy thumb.
@Composable
private fun GlassBody(p: Float, accent: Color) {
    val shape = RoundedCornerShape(BxRadius.Lg)
    Box(
        Modifier.size(ToggleW, ToggleH)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color.White.copy(0.16f), Color.White.copy(0.06f))))
            .background(accent.copy(alpha = 0.38f * p))
            .border(1.dp, Color.White.copy(alpha = mix(0.18f, 0.35f, p)), shape),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            Modifier.padding(start = 4.dp)
                .offset(x = (28f * p).dp)
                .size(28.dp)
                .shadow(4.dp, CircleShape)
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(Color.White.copy(0.95f), Color.White.copy(0.70f))))
                .border(1.dp, Color.White.copy(0.6f), CircleShape)
        )
    }
}

// 5. Minimal line: hairline outline and a small dot.
@Composable
private fun MinimalBody(p: Float, accent: Color) {
    val shape = RoundedCornerShape(BxRadius.Lg)
    Box(
        Modifier.size(ToggleW, ToggleH)
            .clip(shape)
            .border(1.5.dp, lerpColor(Color.White.copy(0.30f), accent, p), shape),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            Modifier.padding(start = 11.dp)
                .offset(x = (28f * p).dp)
                .size(14.dp)
                .clip(CircleShape)
                .background(lerpColor(Color.White.copy(0.5f), accent, p))
        )
    }
}

// 6. Segmented: OFF | ON with a sliding highlight.
@Composable
private fun SegmentedBody(p: Float, accent: Color) {
    val shape = RoundedCornerShape(BxRadius.Sm)
    Box(
        Modifier.size(ToggleW, ToggleH)
            .clip(shape)
            .background(Color(0xFF12151B))
            .border(1.dp, Color.White.copy(0.08f), shape)
            .padding(3.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            Modifier.offset(x = (29f * p).dp)
                .width(29.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(7.dp))
                .background(lerpColor(Color(0xFF3A3F4A), accent, p))
        )
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "OFF", Modifier.weight(1f), textAlign = TextAlign.Center,
                color = lerpColor(Color.White, Color.White.copy(0.35f), p),
                fontSize = 10.sp, fontWeight = FontWeight.Black
            )
            Text(
                "ON", Modifier.weight(1f), textAlign = TextAlign.Center,
                color = lerpColor(Color.White.copy(0.35f), Color(0xFF0A0C10), p),
                fontSize = 10.sp, fontWeight = FontWeight.Black
            )
        }
    }
}

// 7. Gradient pill: accent gradient track fades in, white thumb.
@Composable
private fun GradientBody(p: Float, accent: Color) {
    val shape = RoundedCornerShape(BxRadius.Lg)
    Box(
        Modifier.size(ToggleW, ToggleH)
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(Color(0xFF2B2F38), Color(0xFF1F2229))))
            .background(
                Brush.horizontalGradient(listOf(accent, lerpColor(accent, Color.White, 0.30f))),
                alpha = p
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            Modifier.padding(3.dp)
                .offset(x = (28f * p).dp)
                .size(30.dp)
                .shadow(3.dp, CircleShape)
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFD9DDE4))))
        )
    }
}

// 8. Retro LED: square bezel, grooved sliding knob and a status LED.
@Composable
private fun LedBody(p: Float, accent: Color) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        Modifier.size(ToggleW, ToggleH)
            .clip(shape)
            .background(Color(0xFF14171C))
            .border(1.dp, Color(0xFF3A3F4A), shape),
        contentAlignment = Alignment.CenterStart
    ) {
        // LED sits on the side the knob has left free.
        Box(
            Modifier.offset(x = mix(46f, 10f, p).dp)
                .size(8.dp)
                .clip(CircleShape)
                .background(lerpColor(Color(0xFF3A2A2A), accent, p))
                .border(1.dp, Color.Black.copy(0.4f), CircleShape)
        )
        Row(
            Modifier.padding(2.dp)
                .offset(x = (30f * p).dp)
                .size(width = 30.dp, height = 30.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF4A515E), Color(0xFF2A2F38))))
                .border(1.dp, Color.White.copy(0.10f), RoundedCornerShape(4.dp)),
            horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(3) {
                Box(Modifier.width(2.dp).height(16.dp).background(Color.Black.copy(0.45f)))
            }
        }
    }
}

// 9. Ring: outlined track, hollow ring thumb that fills when on.
@Composable
private fun RingBody(p: Float, accent: Color) {
    val shape = RoundedCornerShape(BxRadius.Lg)
    Box(
        Modifier.size(ToggleW, ToggleH)
            .clip(shape)
            .background(Color(0xFF0E1014))
            .border(1.dp, lerpColor(Color.White.copy(0.12f), accent.copy(0.6f), p), shape),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            Modifier.padding(start = 5.dp)
                .offset(x = (30f * p).dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = p))
                .border(3.dp, lerpColor(Color(0xFF4A515E), accent, p), CircleShape)
        )
    }
}

// 10. Day / Night: starry night with a moon turns into a sunny sky with a sun.
@Composable
private fun DayNightBody(p: Float) {
    val shape = RoundedCornerShape(BxRadius.Lg)
    Box(
        Modifier.size(ToggleW, ToggleH)
            .clip(shape)
            .background(lerpColor(Color(0xFF1B2440), Color(0xFF5CA9E8), p)),
        contentAlignment = Alignment.CenterStart
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stars = listOf(Offset(0.58f, 0.30f), Offset(0.72f, 0.62f), Offset(0.86f, 0.28f), Offset(0.66f, 0.80f))
            stars.forEach { s ->
                drawCircle(Color.White.copy(alpha = 0.85f * (1f - p)), 1.3.dp.toPx(), Offset(size.width * s.x, size.height * s.y))
            }
            val cloud = Color.White.copy(alpha = 0.85f * p)
            drawCircle(cloud, 4.dp.toPx(), Offset(size.width * 0.26f, size.height * 0.68f))
            drawCircle(cloud, 5.dp.toPx(), Offset(size.width * 0.36f, size.height * 0.62f))
            drawCircle(cloud, 4.dp.toPx(), Offset(size.width * 0.46f, size.height * 0.70f))
        }
        Box(
            Modifier.padding(4.dp)
                .offset(x = (28f * p).dp)
                .size(28.dp)
                .shadow(3.dp, CircleShape)
                .clip(CircleShape)
                .background(lerpColor(Color(0xFFE6E9F0), Color(0xFFFFC83D), p))
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val crater = Color(0xFFB8BECC).copy(alpha = 1f - p)
                drawCircle(crater, 3.dp.toPx(), Offset(size.width * 0.35f, size.height * 0.35f))
                drawCircle(crater, 2.dp.toPx(), Offset(size.width * 0.65f, size.height * 0.60f))
                drawCircle(crater, 1.5.dp.toPx(), Offset(size.width * 0.38f, size.height * 0.72f))
            }
        }
    }
}

// 11. Power rocker: a rocker with power glyphs; the pressed side lights up.
@Composable
private fun RockerBody(p: Float, accent: Color) {
    val shape = RoundedCornerShape(BxRadius.Xs)
    Box(
        Modifier.size(ToggleW, ToggleH)
            .clip(shape)
            .background(Color(0xFF0E1014))
            .border(1.5.dp, Color(0xFF2E333D), shape)
            .padding(2.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            Modifier.offset(x = (30f * p).dp)
                .width(30.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(6.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            lerpColor(Color(0xFF3A3F4A), lerpColor(accent, Color.White, 0.25f), p),
                            lerpColor(Color(0xFF242830), accent, p)
                        )
                    )
                )
        )
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            // "O" (off) glyph
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(11.dp)
                        .border(2.dp, lerpColor(Color.White, Color.White.copy(0.3f), p), CircleShape)
                )
            }
            // "I" (on) glyph
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(width = 2.5.dp, height = 12.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(lerpColor(Color.White.copy(0.3f), Color(0xFF0A0C10), p))
                )
            }
        }
    }
}

// 12. Fill bar: the track fills with colour from the left, with a grip handle at the edge.
@Composable
private fun FillBarBody(p: Float, accent: Color) {
    val shape = RoundedCornerShape(BxRadius.Lg)
    Box(
        Modifier.size(ToggleW, ToggleH)
            .clip(shape)
            .background(Color(0xFF14171C))
            .border(1.dp, Color.White.copy(0.06f), shape),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            Modifier.width(mix(20f, 64f, p).dp)
                .fillMaxHeight()
                .clip(shape)
                .background(lerpColor(Color(0xFF2E333D), accent, p)),
            contentAlignment = Alignment.CenterEnd
        ) {
            Box(
                Modifier.padding(end = 8.dp)
                    .size(width = 4.dp, height = 18.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = mix(0.55f, 0.95f, p)))
            )
        }
    }
}

// 0. Onyx: the original Beatraxus toggle (default).
@Composable
private fun OnyxBody(checked: Boolean, accentColor: Color) {
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 28.dp else 0.dp,
        animationSpec = tween(durationMillis = 300),
        label = "thumbOffset"
    )

    val indicatorColor = if (checked) accentColor else bgTone(0xFF1A1D24)
    val indicatorGlow by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(300),
        label = "indicatorGlow"
    )

    Box(
        modifier = Modifier
            .size(ToggleW, ToggleH)
            .clip(RoundedCornerShape(BxRadius.Lg))
            .background(bgTone(0xFF0A0C10)) // Onyx Black
            .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(BxRadius.Lg)),
        contentAlignment = Alignment.CenterStart
    ) {
        // "ON" / "OFF" Text
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "ON",
                color = if (checked) accentColor.copy(alpha = 0.9f) else Color.Transparent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.graphicsLayer { alpha = if (checked) 1f else 0f }
            )
            Text(
                text = "OFF",
                color = if (!checked) Color(0xFF343D49) else Color.Transparent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.graphicsLayer { alpha = if (!checked) 1f else 0f }
            )
        }

        // Thumb
        Box(
            modifier = Modifier
                .padding(2.dp)
                .offset(x = thumbOffset)
                .size(32.dp)
                .shadow(4.dp, CircleShape)
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(Color(0xFF2C323D), bgTone(0xFF161921))))
                .border(1.dp, Color.White.copy(alpha = 0.08f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            // Small central light
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(indicatorColor)
                    .graphicsLayer { if (checked) shadowElevation = 8f * indicatorGlow }
                    .border(1.dp, if (checked) Color.White.copy(0.3f) else Color.Black.copy(0.3f), CircleShape)
            )

            // Glow effect
            if (checked) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .graphicsLayer { alpha = 0.3f * indicatorGlow }
                        .background(Brush.radialGradient(listOf(accentColor, Color.Transparent)), CircleShape)
                )
            }
        }
    }
}

/**
 * Settings Interface > "Toggle Style": pick the look of every toggle in the app.
 * Each card shows a live, self-animating preview of that style.
 */
@Composable
fun ToggleStyleSection(
    selected: ToggleStyle,
    onSelect: (ToggleStyle) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column {
            Text("Toggle Style", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(
                "Changes the look of every on/off toggle in the app",
                color = Color.White.copy(0.6f), fontSize = 12.sp
            )
        }
        ToggleStyle.entries.chunked(2).forEach { rowStyles ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                rowStyles.forEach { style ->
                    ToggleStyleCard(
                        style = style,
                        isSelected = style == selected,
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
private fun ToggleStyleCard(
    style: ToggleStyle,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = PremiumTeal
    val shape = RoundedCornerShape(BxRadius.Md)
    var previewOn by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1700)
            previewOn = !previewOn
        }
    }
    Column(
        modifier = modifier
            .clip(shape)
            .background(if (isSelected) accent.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.04f))
            .border(1.dp, if (isSelected) accent.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.08f), shape)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(Modifier.size(ToggleW, ToggleH)) { ToggleBody(style, previewOn, accent) }
        Text(
            style.label,
            color = if (isSelected) accent else Color.White.copy(0.85f),
            fontSize = 12.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center
        )
    }
}

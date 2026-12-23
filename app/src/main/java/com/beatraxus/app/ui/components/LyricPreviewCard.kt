package com.beatraxus.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.beatraxus.app.model.LyricDesign

/* The Settings > Lyric Style preview: a miniature Now Playing card running the real lyric renderers. */

private class SampleCover(val name: String, val color: Color)

private val SAMPLE_COVERS = listOf(
    SampleCover("Crimson cover", Color(0xFFD32F2F)),
    SampleCover("Ocean cover", Color(0xFF1E6FD9)),
    SampleCover("Forest cover", Color(0xFF2E9E4F)),
    SampleCover("Violet cover", Color(0xFF8E3FD1)),
    SampleCover("Amber cover", Color(0xFFF59E0B))
)

/**
 * The ink colour the preview gives a design, by the same rules as the Now Playing screen: only Spectral Ink uses it,
 * it is the colour of the cover, and it is white when "Ink from album art" is off or the song has no cover.
 */
internal fun previewInkColor(design: LyricDesign, albumInk: Boolean, cover: Color?): Color? = when {
    design != LyricDesign.SPECTRAL_INK -> null
    !albumInk || cover == null -> Color.White
    else -> albumMatchColor(cover)
}

/** A dark, background-ready version of [c] at the given lightness. */
private fun shade(c: Color, lightness: Float, satScale: Float = 0.85f): Color {
    val hsl = colorHsl(c)
    return Color.hsl(hsl[0], (hsl[1] * satScale).coerceIn(0f, 1f), lightness)
}

@Composable
fun LyricDesignPreviewCard(design: LyricDesign, albumInk: Boolean, brightUnsung: Boolean, modifier: Modifier = Modifier) {
    // Index into SAMPLE_COVERS; -1 is "no cover art". Only Spectral Ink reads the cover, so only it shows the picker.
    var sample by rememberSaveable { mutableStateOf(0) }
    val isInk = design == LyricDesign.SPECTRAL_INK
    val info = design.info()
    val cover = if (isInk) SAMPLE_COVERS.getOrNull(sample)?.color else null
    val tint by animateColorAsState(
        targetValue = if (isInk) (cover ?: Color(0xFF4A4A52)) else info.color,
        animationSpec = tween(450),
        label = "previewTint"
    )
    val ink = previewInkColor(design, albumInk, cover)
    val shape = RoundedCornerShape(24.dp)

    val pulse by rememberInfiniteTransition(label = "livePulse").animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "livePulseAlpha"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.verticalGradient(listOf(shade(tint, 0.26f), shade(tint, 0.12f), Color(0xFF0A0A0D))))
            .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFFFF5A5F).copy(alpha = pulse)))
                Text(
                    "LIVE PREVIEW",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.2.sp
                )
            }
            Text(info.name, color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (isInk && cover == null) Brush.linearGradient(listOf(Color(0xFF3A3A40), Color(0xFF232327)))
                        else Brush.linearGradient(listOf(shade(tint, 0.58f, 1f), shade(tint, 0.32f, 1f)))
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text("\u266A", color = Color.White.copy(alpha = 0.75f), fontSize = 20.sp)
            }
            Column {
                Text("Sample song", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("Sample artist", color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp)
            }
        }

        Box(
            modifier = Modifier.fillMaxWidth().heightIn(min = 104.dp).padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            CompositionLocalProvider(LocalLyricInkColor provides ink, LocalLyricInkBrightUnsung provides brightUnsung) {
                LyricDesignPreview(design, Modifier.padding(vertical = 6.dp))
            }
        }

        if (isInk) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Try a cover", color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    SAMPLE_COVERS.forEachIndexed { i, s ->
                        CoverSwatch(s.color, sample == i, s.name) { sample = i }
                    }
                    CoverSwatch(null, sample == -1, "No cover art") { sample = -1 }
                }
                val caption = when {
                    !albumInk -> "Ink: white (album colour is off)"
                    cover == null -> "Ink: white (no cover art)"
                    else -> "Ink: the colour of the cover"
                }
                Row(
                    modifier = Modifier.padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        Modifier.size(10.dp).clip(CircleShape).background(ink ?: Color.White)
                            .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
                    )
                    Text(caption, color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                }
            }
        }
    }
}

/** One round cover swatch; a null [color] is the "no cover art" choice. */
@Composable
private fun CoverSwatch(color: Color?, selected: Boolean, label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(color ?: Color.White.copy(alpha = 0.08f))
                .border(
                    if (selected) 2.dp else 1.dp,
                    if (selected) Color.White else Color.White.copy(alpha = 0.25f),
                    CircleShape
                )
                .drawBehind {
                    if (color == null) {
                        drawLine(
                            Color.White.copy(alpha = 0.65f),
                            Offset(size.width * 0.28f, size.height * 0.72f),
                            Offset(size.width * 0.72f, size.height * 0.28f),
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }
        )
    }
}

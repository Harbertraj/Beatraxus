package com.beatraxus.app.ui.components

import com.beatraxus.app.ui.theme.BxRadius
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import com.beatraxus.app.ui.theme.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.beatraxus.app.model.AlbumArtTransform
import com.beatraxus.app.model.QualityBadgeStyle
import com.beatraxus.app.ui.screens.QualityBadgeSample
import com.beatraxus.app.ui.screens.albumArtTransformLabel
import com.beatraxus.app.ui.screens.qualityBadgeStyleLabel
import com.beatraxus.app.ui.theme.PremiumTeal
import kotlinx.coroutines.delay

/** Milliseconds between two sample-cover changes in the Album Art Animation previews. */
private const val ART_PREVIEW_STEP_MS = 2000L

private val SampleCoverA = listOf(Color(0xFF2BB5A6), Color(0xFF3A5BD9))
private val SampleCoverB = listOf(Color(0xFFE5508A), Color(0xFFF3A33C))

/**
 * Settings Interface > "Album Art Animation": pick how the cover changes when the song changes.
 * Every card plays its own animation on two sample covers, the same way the toggle cards play theirs.
 * Tapping a card selects it and replays the animation at once.
 */
@Composable
fun AlbumArtAnimationSection(
    selected: AlbumArtTransform,
    onSelect: (AlbumArtTransform) -> Unit
) {
    // One shared "song change" counter drives every preview card.
    var step by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(ART_PREVIEW_STEP_MS)
            step++
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column {
            Text("Album Art Animation", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(
                "How the cover changes when the song changes. Each card plays its animation",
                color = Color.White.copy(0.6f), fontSize = 12.sp
            )
        }
        AlbumArtTransform.entries.chunked(3).forEach { rowStyles ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                rowStyles.forEach { transform ->
                    AlbumArtAnimationCard(
                        transform = transform,
                        step = step,
                        isSelected = transform == selected,
                        onClick = {
                            step++
                            onSelect(transform)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(3 - rowStyles.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun AlbumArtAnimationCard(
    transform: AlbumArtTransform,
    step: Int,
    isSelected: Boolean,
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
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // The cover travels outside its own box in some styles, so the preview area clips it.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .clipToBounds(),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = step,
                transitionSpec = { albumArtContentTransform(transform, targetState) },
                contentAlignment = Alignment.Center,
                label = "albumArtPreview",
                modifier = Modifier.size(52.dp)
            ) { target ->
                val coverShape = RoundedCornerShape(BxRadius.Sm)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(albumArtMotion(transform, 1))
                        .clip(coverShape)
                        .background(Brush.linearGradient(if (target % 2 == 0) SampleCoverA else SampleCoverB))
                        .border(1.dp, Color.White.copy(alpha = 0.10f), coverShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
        Text(
            albumArtTransformLabel(transform),
            color = if (isSelected) accent else Color.White.copy(0.85f),
            fontSize = 11.5.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Settings Interface > "Quality Badge Style": pick the look of the Hi-Res / Lossless badge.
 * Each card shows the real badge, animation included, with sample Hi-Res text.
 */
@Composable
fun QualityBadgeStyleSection(
    selected: QualityBadgeStyle,
    onSelect: (QualityBadgeStyle) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column {
            Text("Quality Badge Style", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(
                "Look of the Hi-Res / Lossless badge on the player. Each card shows a live preview",
                color = Color.White.copy(0.6f), fontSize = 12.sp
            )
        }
        QualityBadgeStyle.entries.forEach { style ->
            QualityBadgeStyleCard(
                style = style,
                isSelected = style == selected,
                onClick = { onSelect(style) }
            )
        }
    }
}

@Composable
private fun QualityBadgeStyleCard(
    style: QualityBadgeStyle,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val accent = PremiumTeal
    val shape = RoundedCornerShape(BxRadius.Md)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (isSelected) accent.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.04f))
            .border(1.dp, if (isSelected) accent.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.08f), shape)
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.heightIn(min = 40.dp), contentAlignment = Alignment.Center) {
            QualityBadgeSample(style)
        }
        Text(
            qualityBadgeStyleLabel(style),
            color = if (isSelected) accent else Color.White.copy(0.85f),
            fontSize = 12.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center
        )
        Text(
            qualityBadgeStyleSubtitle(style),
            color = Color.White.copy(0.5f),
            fontSize = 10.5.sp,
            textAlign = TextAlign.Center
        )
    }
}

private fun qualityBadgeStyleSubtitle(style: QualityBadgeStyle): String = when (style) {
    QualityBadgeStyle.NONE -> "No badge on the player"
    QualityBadgeStyle.GOLDEN_SHIMMER -> "Gold badge with a moving shimmer"
    QualityBadgeStyle.MINIMAL_OUTLINE -> "Thin, quiet outline"
    QualityBadgeStyle.GLASSMORPHIC -> "Frosted glass look"
    QualityBadgeStyle.NEON_PULSE -> "Neon badge that pulses softly"
}

package com.beatraxus.app.ui.components

import com.beatraxus.app.ui.theme.BxRadius
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.beatraxus.app.model.IconScope
import com.beatraxus.app.model.IconStyle
import com.beatraxus.app.ui.theme.Icon
import com.beatraxus.app.ui.theme.LocalIconStyle
import com.beatraxus.app.ui.theme.PremiumTeal

/**
 * "Icon Style" block of a screen's interface settings. Every card shows a live preview of that
 * style (the same icons the screen uses, drawn by the same Icon component), and the choice only
 * changes the icons on that one screen.
 */
@Composable
fun IconStyleSection(
    screenName: String,
    scope: IconScope,
    selected: IconStyle,
    onSelect: (IconStyle) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column {
            Text("Icon Style", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(
                "Changes the look of every icon on the $screenName screen",
                color = Color.White.copy(0.6f), fontSize = 12.sp
            )
        }
        scope.styles.chunked(2).forEach { rowStyles ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                rowStyles.forEach { style ->
                    IconStyleCard(style, scope, style == selected, { onSelect(style) }, Modifier.weight(1f))
                }
                if (rowStyles.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun IconStyleCard(style: IconStyle, scope: IconScope, isSelected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val accent = PremiumTeal
    val shape = RoundedCornerShape(BxRadius.Md)
    Column(
        modifier = modifier
            .clip(shape)
            .background(if (isSelected) accent.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.04f))
            .border(1.dp, if (isSelected) accent.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.08f), shape)
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // The icons this screen really uses, so the card shows what the style will look like there.
        val tints = listOf(accent, Color(0xFFFF5C8A), Color.White, Color.White, Color(0xFFFFC857), accent)
        CompositionLocalProvider(LocalIconStyle provides style) {
            previewIcons(scope).chunked(3).forEachIndexed { row, icons ->
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    icons.forEachIndexed { i, icon -> Icon(icon, null, Modifier.size(20.dp), tint = tints[row * 3 + i]) }
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                style.label,
                color = if (isSelected) accent else Color.White.copy(0.85f),
                fontSize = 12.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.Center
            )
            Text(
                iconStyleSubtitle(style),
                color = Color.White.copy(0.5f),
                fontSize = 10.5.sp,
                lineHeight = 13.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** One-line description shown under each Icon Style option's name. */
private fun iconStyleSubtitle(style: IconStyle): String = when (style) {
    IconStyle.DEFAULT -> "Plain icons, exactly as they are"
    IconStyle.SOFT_TILE -> "Icon on a soft rounded tile"
    IconStyle.SQUIRCLE -> "Thin squircle outline around the icon"
    IconStyle.LIFTED -> "Raised tile with a gentle shadow"
    IconStyle.NEON_GLOW -> "Icon with a bright neon glow"
    IconStyle.GLASS_DISC -> "Frosted glass disc behind the icon"
    IconStyle.CAPSULE -> "Glowing capsule behind the icon"
    IconStyle.ROUND_BADGE -> "Icon inside a round tinted badge"
    IconStyle.CORNER_DOT -> "Small accent dot in the corner"
    IconStyle.ACCENT_BAR -> "Accent bar beside the icon"
    IconStyle.RING -> "Thin ring around the icon"
    IconStyle.UNDERLINE -> "Accent line under the icon"
    IconStyle.ORBIT -> "Small dot orbiting the icon"
    IconStyle.GRADIENT -> "Icon filled with a colour gradient"
    IconStyle.BRACKETS -> "Icon framed by corner brackets"
    IconStyle.SPECTRUM -> "Tiny spectrum bars under the icon"
}

/** Six icons that screen really shows, in the order the preview draws them (two rows of three). */
private fun previewIcons(scope: IconScope): List<ImageVector> = when (scope) {
    IconScope.MAIN -> listOf(Icons.Rounded.MusicNote, Icons.Rounded.Album, Icons.Rounded.Person, Icons.Rounded.Folder, Icons.Rounded.GridView, Icons.Rounded.Cloud)
    IconScope.NOW_PLAYING -> listOf(Icons.Rounded.SkipPrevious, Icons.Rounded.PlayArrow, Icons.Rounded.SkipNext, Icons.Rounded.Shuffle, Icons.Rounded.Favorite, Icons.Rounded.Lyrics)
    IconScope.HOME -> listOf(Icons.Rounded.Shuffle, Icons.Rounded.Favorite, Icons.Rounded.Album, Icons.Rounded.Person, Icons.Rounded.CalendarToday, Icons.Rounded.NewReleases)
    IconScope.SETTINGS -> listOf(Icons.Rounded.Settings, Icons.Rounded.Palette, Icons.Rounded.Storage, Icons.Rounded.Sync, Icons.Rounded.Info, Icons.Rounded.VolumeUp)
    IconScope.DSP -> listOf(Icons.Rounded.GraphicEq, Icons.Rounded.Equalizer, Icons.Rounded.Tune, Icons.Rounded.SurroundSound, Icons.Rounded.Headphones, Icons.Rounded.Speaker)
}

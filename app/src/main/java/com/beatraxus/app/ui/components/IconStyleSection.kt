package com.beatraxus.app.ui.components

import com.beatraxus.app.ui.theme.BxRadius
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.beatraxus.app.model.AppearanceConfig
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
    onSelect: (IconStyle) -> Unit,
    /** Puts the set chosen here on every screen. */
    onApplyToAll: ((IconStyle) -> Unit)? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column {
            Text("Icon Style", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(
                "Replaces every icon on the $screenName screen",
                color = Color.White.copy(0.6f), fontSize = 12.sp
            )
        }
        // One full-width card per set, so each preview is large enough to compare.
        scope.styles.forEach { style ->
            IconStyleCard(style, scope, style == selected, { onSelect(style) }, Modifier.fillMaxWidth())
        }
        if (onApplyToAll != null) {
            TextButton(onClick = { onApplyToAll(selected) }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("Use ${selected.label} on all audio screens", color = PremiumTeal, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** The icon set used by every screen, or null when the screens differ from each other. */
fun overallIconStyle(appearance: AppearanceConfig): IconStyle? = listOf(
    appearance.mainIconStyle, appearance.nowPlayingIconStyle, appearance.homeIconStyle,
    appearance.settingsIconStyle, appearance.dspIconStyle, appearance.videoIconStyle
).distinct().singleOrNull()

/** Settings > Appearance > Overall Icon Style: one tap puts a set on every screen. */
@Composable
fun OverallIconStyleSection(selected: IconStyle?, onSelect: (IconStyle) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "Replaces the icons everywhere in the app, audio and video. A screen's own Icon Style can still be changed afterwards.",
            color = Color.White.copy(0.6f), fontSize = 12.sp
        )
        IconStyle.entries.forEach { style ->
            IconStyleCard(style, IconScope.NOW_PLAYING, style == selected, { onSelect(style) }, Modifier.fillMaxWidth())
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
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    style.label,
                    color = if (isSelected) accent else Color.White.copy(0.9f),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(style.description, color = Color.White.copy(0.5f), fontSize = 11.sp, lineHeight = 14.sp)
            }
            if (isSelected) Icon(Icons.Rounded.CheckCircle, "Selected", Modifier.size(20.dp), tint = accent)
        }
        // The icons this screen really uses, drawn in this card's set.
        CompositionLocalProvider(LocalIconStyle provides style) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                previewIcons(scope).forEach { icon -> Icon(icon, null, Modifier.size(26.dp), tint = Color.White) }
            }
        }
    }
}

/** Eight icons that screen really shows. */
private fun previewIcons(scope: IconScope): List<ImageVector> = when (scope) {
    IconScope.MAIN -> listOf(Icons.Rounded.MusicNote, Icons.Rounded.Album, Icons.Rounded.Person, Icons.Rounded.Folder, Icons.Rounded.GridView, Icons.Rounded.Cloud, Icons.Rounded.Search, Icons.Rounded.MoreVert)
    IconScope.NOW_PLAYING -> listOf(Icons.Rounded.SkipPrevious, Icons.Rounded.PlayArrow, Icons.Rounded.SkipNext, Icons.Rounded.Shuffle, Icons.Rounded.Favorite, Icons.Rounded.Lyrics, Icons.Rounded.Pause, Icons.Rounded.MoreVert)
    IconScope.HOME -> listOf(Icons.Rounded.Shuffle, Icons.Rounded.Favorite, Icons.Rounded.Album, Icons.Rounded.Person, Icons.Rounded.CalendarToday, Icons.Rounded.NewReleases, Icons.Rounded.Home, Icons.Rounded.History)
    IconScope.SETTINGS -> listOf(Icons.Rounded.Settings, Icons.Rounded.Palette, Icons.Rounded.Storage, Icons.Rounded.Sync, Icons.Rounded.Info, Icons.Rounded.VolumeUp, Icons.Rounded.Download, Icons.Rounded.Delete)
    IconScope.VIDEO -> listOf(Icons.Rounded.PlayArrow, Icons.Rounded.Pause, Icons.Rounded.SkipNext, Icons.Rounded.Folder, Icons.Rounded.History, Icons.Rounded.Search, Icons.Rounded.VolumeUp, Icons.Rounded.MoreVert)
    IconScope.DSP -> listOf(Icons.Rounded.GraphicEq, Icons.Rounded.Equalizer, Icons.Rounded.Tune, Icons.Rounded.SurroundSound, Icons.Rounded.Headphones, Icons.Rounded.Speaker, Icons.Rounded.Waves, Icons.Rounded.RestartAlt)
}

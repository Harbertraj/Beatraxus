package com.beatraxus.app.ui.components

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
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
                    IconStyleCard(style, style == selected, { onSelect(style) }, Modifier.weight(1f))
                }
                if (rowStyles.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun IconStyleCard(style: IconStyle, isSelected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val accent = PremiumTeal
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(if (isSelected) accent.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.04f))
            .border(1.dp, if (isSelected) accent.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.08f), shape)
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CompositionLocalProvider(LocalIconStyle provides style) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.PlayArrow, null, Modifier.size(20.dp), tint = accent)
                Icon(Icons.Rounded.Favorite, null, Modifier.size(20.dp), tint = Color(0xFFFF5C8A))
                Icon(Icons.Rounded.MusicNote, null, Modifier.size(20.dp), tint = Color.White)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Home, null, Modifier.size(20.dp), tint = Color.White)
                Icon(Icons.Rounded.SkipNext, null, Modifier.size(20.dp), tint = Color(0xFFFFC857))
                Icon(Icons.Rounded.Settings, null, Modifier.size(20.dp), tint = accent)
            }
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

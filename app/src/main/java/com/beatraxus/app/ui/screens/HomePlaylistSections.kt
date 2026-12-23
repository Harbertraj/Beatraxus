package com.beatraxus.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.beatraxus.app.model.Song
import com.beatraxus.app.ui.components.AlbumArtOrDefault
import com.beatraxus.app.ui.theme.BxRadius
import com.beatraxus.app.utils.HomePlaylist
import com.beatraxus.app.utils.HomePlaylistKeys

// The playlist rows of the audio home screen. What goes into each one is decided in utils/HomePlaylists.kt.

private val RowAccents = mapOf(
    HomePlaylistKeys.CLASSICS to Color(0xFFC2185B),
    HomePlaylistKeys.ULTRA_HD to Color(0xFF101014),
    HomePlaylistKeys.COMPOSERS to Color(0xFF00695C),
    HomePlaylistKeys.ARTISTS to Color(0xFF4527A0),
    HomePlaylistKeys.DUETS to Color(0xFFAD3F00),
    HomePlaylistKeys.MOMENTS to Color(0xFF1565C0)
)

/** One row: a heading and a sideways list of large playlist covers. */
internal fun LazyListScope.homePlaylistSection(
    key: String,
    playlists: Map<String, List<HomePlaylist<Song>>>,
    hidden: Set<String>,
    onPlay: (List<Song>) -> Unit
) {
    val cards = playlists[key]
    if (cards.isNullOrEmpty() || key in hidden) return
    item(key = key) { HomeSectionHeader(HomePlaylistKeys.title(key)) }
    item(key = "${key}_CONTENT") {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            items(cards, key = { it.id }) { card ->
                PlaylistCard(card, RowAccents.getValue(key)) { onPlay(card.items) }
            }
        }
    }
}

@Composable
private fun PlaylistCard(card: HomePlaylist<Song>, accent: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(BxRadius.Lg)
    Column(
        modifier = Modifier
            .width(168.dp)
            .clip(shape)
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(168.dp)
                .clip(shape)
                .background(accent)
                .border(1.dp, Color.White.copy(0.12f), shape)
        ) {
            AlbumArtOrDefault(
                model = card.items.firstNotNullOfOrNull { it.albumArtUri },
                modifier = Modifier.fillMaxSize()
            )
            // The lower part fades into the row's colour so the lettering stays readable on any cover.
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to accent.copy(alpha = 0.96f)))
            )
            Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
                Text(
                    text = card.kicker,
                    color = Color.White.copy(0.85f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = card.headline,
                    color = Color.White,
                    fontSize = if (card.headline.length <= 8) 28.sp else 19.sp,
                    lineHeight = if (card.headline.length <= 8) 30.sp else 22.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = card.title,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Text(
            text = card.subtitle,
            color = Color.White.copy(0.6f),
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }
}

package com.beatraxus.app.ui.screens

import com.beatraxus.app.ui.theme.BxRadius
import com.beatraxus.app.ui.theme.bgTone
import com.beatraxus.app.ui.theme.themeAccentOr
import com.beatraxus.app.ui.theme.themeCycle
import com.beatraxus.app.ui.theme.themeSecondaryOr
import com.beatraxus.app.ui.theme.themeTextOr
import android.net.Uri
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import kotlinx.coroutines.delay
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VideoLibrary
import com.beatraxus.app.ui.theme.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.beatraxus.app.model.LibraryView
import com.beatraxus.app.model.PlayerUiState
import com.beatraxus.app.model.Video
import com.beatraxus.app.model.VideoRecentlyPlayedEntity
import com.beatraxus.app.utils.VideoThumbnailHelper
import com.beatraxus.app.viewmodel.PlayerViewModel

private val CinemaCyan = Color(0xFF00F2FF)
private val CinemaBlue = Color(0xFF0A84FF)
private val CinemaAmber = Color(0xFFFFAB40)

/** True while the Minimal theme is active; set around the home list in MainScreen. */
internal val LocalVideoMinimal = androidx.compose.runtime.staticCompositionLocalOf { false }

@Composable
private fun vCyan(): Color = if (LocalVideoMinimal.current) Color(0xFFFF4D9D) else themeAccentOr(CinemaCyan)

@Composable
private fun vBlue(): Color = if (LocalVideoMinimal.current) Color(0xFF9B5CF6) else themeSecondaryOr(CinemaBlue)

/**
 * Video-mode home. The "play last video" button now lives INSIDE the hero card
 * (bottom-right corner of the card) instead of floating over the whole screen.
 *
 * Call from HomeScreen's LazyColumn:  videoHomeItems(viewModel, uiState, videos, videoFolders, greeting)
 */
fun LazyListScope.videoHomeItems(
    viewModel: PlayerViewModel,
    uiState: PlayerUiState,
    videos: List<Video>,
    videoFolders: List<com.beatraxus.app.model.VideoFolder>,
    greeting: String,
    onConnectCloudVideo: (com.beatraxus.app.ui.components.CloudVideoProvider) -> Unit = {},
    onOpenDrawer: () -> Unit = {}
) {
    val libMode = uiState.libraryMode
    // Hero carousel: up to 3 slides — videos in progress first, topped up with the newest videos.
    val heroCw = uiState.continueWatching.take(3).map { it.first to (it.second as VideoRecentlyPlayedEntity?) }
    val heroIds = heroCw.map { it.first.id }.toSet()
    val heroItems: List<Pair<Video, VideoRecentlyPlayedEntity?>> = heroCw +
        videos.filter { it.id !in heroIds }.take((3 - heroCw.size).coerceAtLeast(0)).map { it to (null as VideoRecentlyPlayedEntity?) }

    // ── Greeting + stats ────────────────────────────────────────────────
    item(key = "VIDEO_GREETING") {
      if (LocalVideoMinimal.current) {
        val totalMs = remember(videos) { videos.sumOf { it.durationMs } }
        com.beatraxus.app.ui.minimal.MinimalHeaderCard(
            eyebrow = greeting,
            title = "Your ",
            titleAccent = "Cinema",
            chips = buildList {
                add(Triple(Icons.Rounded.VideoLibrary, Color(0xFFFF4D9D), "${videos.size} videos"))
                add(Triple(Icons.Rounded.FolderCopy, Color(0xFFFFAB40), "${videoFolders.size} folders"))
                if (totalMs > 0) add(Triple(Icons.Rounded.AccessTime, Color(0xFF9B5CF6), formatHours(totalMs).removeSuffix(" total")))
            },
            onOpenDrawer = onOpenDrawer
        )
      } else {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp)) {
            Text(
                text = greeting.uppercase(),
                color = vCyan(),
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 3.sp
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Your Cinema",
                color = themeTextOr(Color.White),
                fontSize = 32.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-1).sp
            )
            Spacer(Modifier.height(14.dp))
            val totalMs = remember(videos) { videos.sumOf { it.durationMs } }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatPill("${videos.size} videos")
                StatPill("${videoFolders.size} folders")
                if (totalMs > 0) StatPill(formatHours(totalMs))
            }
        }
      }
    }

    // Running / finished "Ultra Smooth" upgrade (draws nothing when there is none).
    item(key = "VIDEO_SMOOTH_EXPORT") { com.beatraxus.app.smoothexport.SmoothExportBanner() }

    // ── Live TV (available in every library mode, so it sits above the cloud gate) ───
    // Only drawn once the user has added a playlist; the drawer's "Playlists" entry is where the first one is added.
    item(key = "VIDEO_LIVE_TV") {
        val hasPlaylists by com.beatraxus.app.livetv.LiveTvStore.hasPlaylists.collectAsStateWithLifecycle()
        if (hasPlaylists) {
            com.beatraxus.app.livetv.LiveTvBanner(
                onClick = { viewModel.setLibraryView(LibraryView.LIVE_TV) },
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(Modifier.height(16.dp))
        }
    }

    // ── Cloud / Combined: connect cloud videos ───────────────────────────
    // Only offer the full connect panel while nothing is connected; afterwards the library's source chips take over.
    if (libMode != com.beatraxus.app.model.LibraryMode.LOCAL) {
        val anyConnected = uiState.telegramChannels.isNotEmpty() || uiState.driveAccounts.isNotEmpty() ||
            uiState.dropboxAccounts.isNotEmpty() ||
            uiState.boxAccounts.isNotEmpty() || uiState.nextcloudAccounts.isNotEmpty()
        if (!anyConnected) {
            item(key = "VIDEO_CLOUD_CONNECT") {
                com.beatraxus.app.ui.components.CloudVideoConnectCard(uiState, onConnectCloudVideo)
                Spacer(Modifier.height(12.dp))
            }
            // Cloud-only with no account: nothing to list.
            if (libMode == com.beatraxus.app.model.LibraryMode.CLOUD) return
        }
    }

    // ── Hero card with integrated play button ───────────────────────────
    if (heroItems.isNotEmpty()) {
        item(key = "VIDEO_HERO") {
            VideoHeroCarousel(items = heroItems, onPlay = { viewModel.playVideo(it) })
            Spacer(Modifier.height(20.dp))
        }
    }

    // ── Library shortcuts ───────────────────────────────────────────────
    item(key = "VIDEO_SHORTCUTS") {
      if (LocalVideoMinimal.current) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                com.beatraxus.app.ui.minimal.MinimalQuickTile(Icons.Rounded.VideoLibrary, "All Videos", listOf(Color(0xFFE23DA6), Color(0xFF9B5CF6)), Modifier.weight(1f)) { viewModel.setLibraryView(LibraryView.VIDEO_ALL) }
                com.beatraxus.app.ui.minimal.MinimalQuickTile(Icons.Rounded.FolderCopy, "Folders", listOf(Color(0xFFFFB347), Color(0xFFFFD54F)), Modifier.weight(1f)) { viewModel.setLibraryView(LibraryView.VIDEO_FOLDERS) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                com.beatraxus.app.ui.minimal.MinimalQuickTile(Icons.Rounded.NewReleases, "Recently Added", listOf(Color(0xFFFF8A4C), Color(0xFFFFA45C)), Modifier.weight(1f)) { viewModel.setLibraryView(LibraryView.VIDEO_RECENTLY_ADDED) }
                com.beatraxus.app.ui.minimal.MinimalQuickTile(Icons.Rounded.History, "Recently Played", listOf(Color(0xFF22B573), Color(0xFF2ED69A)), Modifier.weight(1f)) { viewModel.setLibraryView(LibraryView.VIDEO_RECENTLY_PLAYED) }
            }
        }
      } else {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            QuickShortcut("All", Icons.Rounded.VideoLibrary, vBlue(), Modifier.weight(1f)) {
                viewModel.setLibraryView(LibraryView.VIDEO_ALL)
            }
            QuickShortcut("Folders", Icons.Rounded.FolderCopy, themeCycle(CinemaAmber, 2), Modifier.weight(1f)) {
                viewModel.setLibraryView(LibraryView.VIDEO_FOLDERS)
            }
            QuickShortcut("New", Icons.Rounded.NewReleases, themeCycle(Color(0xFFFF5E62), 0), Modifier.weight(1f)) {
                viewModel.setLibraryView(LibraryView.VIDEO_RECENTLY_ADDED)
            }
            QuickShortcut("History", Icons.Rounded.History, themeCycle(Color(0xFFBF5AF2), 2), Modifier.weight(1f)) {
                viewModel.setLibraryView(LibraryView.VIDEO_RECENTLY_PLAYED)
            }
        }
      }
        Spacer(Modifier.height(8.dp))
    }

    // ── Continue watching ───────────────────────────────────────────────
    if (uiState.continueWatching.size > 1) {
        item(key = "VIDEO_CONTINUE") {
            VSection("Continue Watching", "Pick up where you left off")
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(uiState.continueWatching.drop(1), key = { it.first.id }) { (video, entity) ->
                    ContinueCard(video, entity) { viewModel.playVideo(video) }
                }
            }
        }
    }

    // ── Folders ─────────────────────────────────────────────────────────
    if (videoFolders.isNotEmpty()) {
        item(key = "VIDEO_FOLDERS_HOME") {
            VSection("Folders", "${videoFolders.size} locations") {
                viewModel.setLibraryView(LibraryView.VIDEO_FOLDERS)
            }
            val palette = listOf(
                themeCycle(CinemaAmber, 0), vBlue(), themeCycle(Color(0xFFBF5AF2), 2), themeCycle(Color(0xFF30D158), 1), themeCycle(Color(0xFFFF5E62), 0)
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(videoFolders.take(8).withIndex().toList()) { (i, folder) ->
                    FolderTile(
                        name = folder.name,
                        count = folder.videoCount,
                        accent = palette[i % palette.size],
                        previews = videos.asSequence().filter { it.folderPath == folder.path }
                            .mapNotNull { it.thumbnailUri }.take(3).toList()
                    ) { viewModel.navigateToVideoFolder(folder.path, folder.name) }
                }
            }
        }
    }

    // ── Latest videos (2-up grid) ───────────────────────────────────────
    if (videos.isNotEmpty()) {
        item(key = "VIDEO_LATEST_TITLE") {
            VSection("Latest Videos", "See all") {
                viewModel.setLibraryView(LibraryView.VIDEO_ALL)
            }
        }
        item(key = "VIDEO_LATEST_GRID") {
            var filter by remember { mutableStateOf(HomeFilter.ALL) }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(HomeFilter.values().toList()) { f ->
                    FilterChipPill(f.label, selected = filter == f) { filter = f }
                }
            }
            val shown = remember(videos, filter) { videos.filter { filter.matches(it) }.take(10) }
            if (shown.isEmpty()) {
                Text(
                    "No videos match this filter",
                    color = Color.White.copy(0.5f), fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp)
                )
            }
            shown.chunked(2).forEach { pair ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    pair.forEach { v ->
                        // Same card as the All Videos grid.
                        com.beatraxus.app.ui.screens.library.VideoItem(
                            video = v,
                            onClick = { viewModel.playVideo(v) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════
// Hero carousel: swipeable, auto-advances every 5 s, pill-shaped page dots
// ═══════════════════════════════════════════════════════════════════════
@Composable
private fun VideoHeroCarousel(
    items: List<Pair<Video, VideoRecentlyPlayedEntity?>>,
    onPlay: (Video) -> Unit
) {
    val pagerState = rememberPagerState(pageCount = { items.size })
    if (items.size > 1) {
        LaunchedEffect(pagerState, items.size) {
            while (true) {
                delay(5000)
                if (!pagerState.isScrollInProgress) {
                    pagerState.animateScrollToPage((pagerState.currentPage + 1) % items.size)
                }
            }
        }
    }
    Column {
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxWidth()) { page ->
            val (video, entity) = items[page]
            val label = when {
                entity != null && page == 0 -> "LAST PLAYED"
                entity != null -> "CONTINUE"
                page == 0 -> "START WATCHING"
                else -> "RECENTLY ADDED"
            }
            VideoHeroCard(video, entity, label) { onPlay(video) }
        }
        if (items.size > 1) {
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(items.size) { i ->
                    val active = pagerState.currentPage == i
                    val width by animateDpAsState(if (active) 22.dp else 7.dp, label = "dotW")
                    Box(
                        Modifier
                            .padding(horizontal = 3.dp)
                            .height(7.dp)
                            .width(width)
                            .clip(CircleShape)
                            .background(if (active) vCyan() else Color.White.copy(0.3f))
                    )
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════
// Hero card  (play button is part of the card, bottom-right corner)
// ═══════════════════════════════════════════════════════════════════════
@Composable
private fun VideoHeroCard(
    video: Video,
    entity: VideoRecentlyPlayedEntity?,
    label: String,
    onPlay: () -> Unit
) {
    val thumb = rememberVideoThumb(video)
    val progress = if (entity != null && entity.durationMs > 0)
        (entity.lastPositionMs.toFloat() / entity.durationMs).coerceIn(0f, 1f) else 0f
    val isResume = entity != null && entity.lastPositionMs > 0
    val leftMs = if (entity != null && entity.durationMs > 0)
        (entity.durationMs - entity.lastPositionMs).coerceAtLeast(0) else video.durationMs

    val pulse = rememberInfiniteTransition(label = "heroPulse")
    val ring by pulse.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
        label = "ring"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .shadow(if (LocalVideoMinimal.current) 0.dp else 20.dp, RoundedCornerShape(BxRadius.Xl), ambientColor = vCyan(), spotColor = vBlue())
            .clip(RoundedCornerShape(BxRadius.Xl))
            .aspectRatio(16f / 10.5f)
            .background(bgTone(0xFF0B1220))
            .border(
                BorderStroke(
                    1.dp,
                    Brush.verticalGradient(listOf(Color.White.copy(0.28f), Color.White.copy(0.04f)))
                ),
                RoundedCornerShape(BxRadius.Xl)
            )
            .clickable(onClick = onPlay)
    ) {
        AsyncImage(
            model = thumb ?: video.uri.takeUnless { video.isCloud },
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        // cinematic scrims
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(0.35f),
                    0.35f to Color.Transparent,
                    1f to Color.Black.copy(0.92f)
                )
            )
        )

        // label chip
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(16.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(0.45f))
                .border(0.5.dp, Color.White.copy(0.2f), RoundedCornerShape(50))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(7.dp).background(vCyan(), CircleShape))
            Spacer(Modifier.width(8.dp))
            Text(
                label,
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.5.sp
            )
        }

        // title / meta  (bottom-left)
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 20.dp, end = 104.dp, bottom = 26.dp)
        ) {
            Text(
                video.title,
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Black,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 24.sp
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.AccessTime, null,
                    tint = Color.White.copy(0.6f), modifier = Modifier.size(13.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    if (isResume) "Resume ${formatClock(entity!!.lastPositionMs)}  ·  ${formatClock(leftMs)} left" else formatClock(video.durationMs),
                    color = Color.White.copy(0.7f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (video.resolutionHeight > 0) {
                    Text(
                        "  ·  ${qualityLabel(video.resolutionHeight)}",
                        color = Color.White.copy(0.5f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // ▶ integrated play button (bottom-right corner of the card)
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 18.dp, bottom = 22.dp)
                .size(72.dp),
            contentAlignment = Alignment.Center
        ) {
            // soft expanding ring
            Box(
                Modifier
                    .size(72.dp)
                    .graphicsLayer {
                        val s = 0.75f + ring * 0.45f
                        scaleX = s; scaleY = s; alpha = (1f - ring) * 0.55f
                    }
                    .border(2.dp, vCyan(), CircleShape)
            )
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .shadow(12.dp, CircleShape, ambientColor = vCyan(), spotColor = vCyan())
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(vCyan(), vBlue())))
                    .clickable(role = Role.Button, onClick = onPlay)
                    .semantics { contentDescription = if (isResume) "Resume last video" else "Play video" },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(34.dp))
            }
        }

        // progress line
        if (progress > 0f) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(Color.White.copy(0.18f))
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .background(Brush.horizontalGradient(listOf(vCyan(), vBlue())))
                )
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════
// Small building blocks
// ═══════════════════════════════════════════════════════════════════════
@Composable
private fun StatPill(text: String) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(0.07f))
            .border(0.5.dp, Color.White.copy(0.12f), RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(text, color = Color.White.copy(0.8f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun VSection(title: String, sub: String? = null, onClick: (() -> Unit)? = null) {
    if (LocalVideoMinimal.current) {
        com.beatraxus.app.ui.minimal.MinimalSectionTitle(title, if (onClick != null) sub else null) { onClick?.invoke() }
    } else SectionTitle(title, sub, onClick)
}

@Composable
private fun SectionTitle(title: String, sub: String? = null, onClick: (() -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .width(4.dp)
                    .height(20.dp)
                    .background(Brush.verticalGradient(listOf(vCyan(), vBlue())), RoundedCornerShape(2.dp))
            )
            Spacer(Modifier.width(10.dp))
            Text(title, color = themeTextOr(Color.White), fontSize = 20.sp, fontWeight = FontWeight.Black)
        }
        if (sub != null) {
            Spacer(Modifier.width(8.dp))
            // Takes only the room the title leaves and shrinks to fit it, so "Pick up where you left off" stays on
            // one line next to a long title (wide fonts used to wrap it onto a second line).
            com.beatraxus.app.ui.components.AutoFitText(
                text = sub,
                baseFontSize = 12.sp,
                minFontSize = 8.sp,
                color = if (onClick != null) vCyan() else Color.White.copy(0.5f),
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            )
        }
    }
}

/** Smart filters for the Latest Videos grid, derived from fields every Video already has. */
private enum class HomeFilter(val label: String) {
    ALL("All"), UHD("4K"), HDR("HDR"), SHORT("Short clips"), LONG("Long films");

    fun matches(v: Video): Boolean = when (this) {
        ALL -> true
        UHD -> v.resolutionHeight >= 2160
        HDR -> v.isHdr
        SHORT -> v.durationMs in 1 until 10 * 60_000L
        LONG -> v.durationMs >= 45 * 60_000L
    }
}

@Composable
private fun FilterChipPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        Modifier
            .clip(shape)
            .background(if (selected) vCyan() else Color.White.copy(0.07f))
            .border(0.5.dp, if (selected) vCyan() else Color.White.copy(0.18f), shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Text(
            label,
            color = if (selected) Color.Black else Color.White.copy(0.8f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun QuickShortcut(
    label: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier.clip(RoundedCornerShape(BxRadius.Md)).clickable(onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(50.dp).clip(RoundedCornerShape(16.dp)).background(accent.copy(0.20f))
                .border(0.5.dp, accent.copy(0.30f), RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = accent, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(label, color = themeTextOr(Color.White).copy(0.85f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun ShortcutTile(
    label: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(BxRadius.Lg))
            .background(Brush.horizontalGradient(listOf(accent.copy(0.20f), Color.White.copy(0.04f))))
            .border(0.5.dp, accent.copy(0.30f), RoundedCornerShape(BxRadius.Lg))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(34.dp).background(accent.copy(0.22f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = accent, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(8.dp))
        // Takes all the width that is left and shrinks a little if needed, so names such as
        // "Recently Played" and "Network Stream" are shown in full instead of ending in "..."
        com.beatraxus.app.ui.components.AutoFitText(
            text = label,
            baseFontSize = 13.sp,
            minFontSize = 11.sp,
            color = themeTextOr(Color.White),
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ContinueCard(
    video: Video,
    entity: VideoRecentlyPlayedEntity,
    onClick: () -> Unit
) {
    val thumb = rememberVideoThumb(video)
    val progress = if (entity.durationMs > 0)
        (entity.lastPositionMs.toFloat() / entity.durationMs).coerceIn(0f, 1f) else 0f
    val left = (entity.durationMs - entity.lastPositionMs).coerceAtLeast(0)

    Column(Modifier.width(230.dp).clip(RoundedCornerShape(BxRadius.Lg)).clickable(onClick = onClick)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(BxRadius.Lg))
                .background(Color.White.copy(0.05f))
        ) {
            AsyncImage(
                model = thumb ?: video.uri.takeUnless { video.isCloud }, contentDescription = null,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(0.75f))
                )
            )
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
                    .size(34.dp)
                    .background(Color.Black.copy(0.55f), CircleShape)
                    .border(1.dp, Color.White.copy(0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
            Box(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp)
                    .background(Color.White.copy(0.2f))
            ) {
                Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(vCyan()))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            video.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp)
        )
        Text(
            "${formatClock(left)} left", color = Color.White.copy(0.5f), fontSize = 11.sp,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }
}

@Composable
private fun FolderTile(name: String, count: Int, accent: Color, previews: List<Uri> = emptyList(), onClick: () -> Unit) {
    Box(
        Modifier
            .width(168.dp)
            .height(104.dp)
            .clip(RoundedCornerShape(BxRadius.Lg))
            .background(Brush.linearGradient(listOf(accent.copy(0.30f), Color.Black.copy(0.15f))))
            .border(0.5.dp, accent.copy(0.35f), RoundedCornerShape(BxRadius.Lg))
            .clickable(onClick = onClick)
    ) {
        if (previews.isEmpty()) {
            Icon(
                Icons.Rounded.Folder, null, tint = accent.copy(0.22f),
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 4.dp).size(72.dp)
            )
        } else {
            // Fanned stack of up to three thumbnails from inside the folder.
            Box(Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 12.dp).size(width = 84.dp, height = 40.dp)) {
                previews.asReversed().forEachIndexed { idx, uri ->
                    val offset = (previews.size - 1 - idx) * 14
                    AsyncImage(
                        model = uri, contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .padding(start = (28 - offset).coerceAtLeast(0).dp)
                            .size(width = 56.dp, height = 36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(0.08f))
                            .border(0.5.dp, Color.White.copy(0.25f), RoundedCornerShape(8.dp))
                    )
                }
            }
        }
        Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
            Text(
                name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text("$count videos", color = Color.White.copy(0.6f), fontSize = 11.sp)
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════
// Helpers
// ═══════════════════════════════════════════════════════════════════════
@Composable
private fun rememberVideoThumb(video: Video): Uri? {
    val context = LocalContext.current
    var thumb by remember(video.id) { mutableStateOf(video.thumbnailUri) }
    LaunchedEffect(video.id, video.thumbnailUri) {
        val cached = video.thumbnailUri
        thumb = if (video.isCloud) {
            cached // streamed videos can't be decoded here; they bring their own thumbnail
        } else if (cached == null || !VideoThumbnailHelper.thumbnailExists(context, video.id)) {
            VideoThumbnailHelper.getThumbnail(context, video.uri, video.id)
        } else cached
    }
    return thumb
}

private fun formatClock(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

private fun formatHours(ms: Long): String {
    val h = ms / 3_600_000
    val m = (ms % 3_600_000) / 60_000
    return if (h > 0) "${h}h ${m}m total" else "${m}m total"
}

private fun qualityLabel(height: Int): String = when {
    height >= 2160 -> "4K"
    height >= 1440 -> "2K"
    height >= 1080 -> "1080p"
    height >= 720 -> "720p"
    else -> "${height}p"
}

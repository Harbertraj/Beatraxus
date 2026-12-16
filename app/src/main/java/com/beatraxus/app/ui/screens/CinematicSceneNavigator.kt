package com.beatraxus.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.beatraxus.app.ui.theme.BxRadius
import com.beatraxus.app.ui.theme.themeAccentSoftOr
import com.beatraxus.app.viewmodel.VideoPlayerUiState
import com.beatraxus.app.xray.Evidence
import com.beatraxus.app.xray.SceneCharacterAssociator
import com.beatraxus.app.xray.SceneTimeline
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.File

/** One entry of the unified scene timeline: either a verified online scene or a locally detected one. */
private data class NavScene(
    val startMs: Long,
    val endMs: Long,
    val title: String,
    val thumbnailPath: String?,
    val characters: List<com.beatraxus.app.repository.OnlineSceneCharacter>,
    val description: String?,
    val location: String?,
    /** True when [characters]/[description] came from scene-level source data. */
    val hasSceneData: Boolean
)

private val Accent: Color get() = themeAccentSoftOr(Color(0xFFFFB347))

/**
 * X-Ray style navigator. The active scene is derived from the player's own position (ViewModel.positionFlow, which mirrors
 * ExoPlayer.currentPosition), mapped through a binary-search [SceneTimeline] and de-duplicated, so the UI recomposes only when the
 * scene actually changes. Seeking, pausing, buffering and speed changes need no special handling because only the position matters.
 */
@Composable
fun CinematicSceneNavigatorSection(
    uiState: VideoPlayerUiState,
    positionFlow: StateFlow<Long>,
    onSeek: (Long) -> Unit,
    onRetry: () -> Unit
) {
    val scenes = remember(uiState.onlineScenes, uiState.chapters, uiState.duration) {
        buildNavScenes(uiState)
    }
    val timeline = remember(scenes) {
        SceneTimeline(LongArray(scenes.size) { scenes[it].startMs }, LongArray(scenes.size) { scenes[it].endMs })
    }
    val activeIndex by produceState(SceneTimeline.NONE, timeline) {
        positionFlow.map { timeline.indexAt(it) }.distinctUntilChanged().collect { value = it }
    }
    val active = scenes.getOrNull(activeIndex)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MatchStatusCard(uiState, onRetry)

        if (scenes.isEmpty()) {
            BuildingSceneMap(uiState.onlineScenesMessage)
        } else {
            NowPlayingCard(active, activeIndex, scenes.size, positionFlow, uiState.onlineScenesApproximate)
            CharactersInScene(active, hasOnlineData = uiState.onlineScenes.isNotEmpty())
            SceneTimelineRow(scenes, activeIndex, onSeek)
            if (!uiState.onlineScenesMessage.isNullOrBlank()) {
                Text(uiState.onlineScenesMessage!!, color = Color.White.copy(0.48f), fontSize = 11.sp)
            }
        }

        uiState.xrayMovie?.let { movie ->
            MovieInformation(movie)
            ExploreCast(movie.cast)
        }
        Attribution(uiState)
    }
}

private fun buildNavScenes(ui: VideoPlayerUiState): List<NavScene> {
    val chapters = ui.chapters
    if (ui.onlineScenes.isNotEmpty()) {
        return ui.onlineScenes.map { s ->
            // A locally captured frame that falls inside this scene is a real picture of it; no frame is ever invented.
            val frame = chapters.firstOrNull { it.timestampMs in s.startMs until s.endMs }?.thumbnailPath
            NavScene(s.startMs, s.endMs, "Scene ${s.sceneNumber}", frame, s.characters, s.description, s.location, true)
        }
    }
    if (chapters.isEmpty()) return emptyList()
    val total = maxOf(ui.duration, ui.currentVideo?.durationMs ?: 0L)
    return chapters.sortedBy { it.timestampMs }.mapIndexed { i, c ->
        val end = chapters.getOrNull(i + 1)?.timestampMs ?: maxOf(total, c.timestampMs + 1)
        NavScene(c.timestampMs, end, c.label, c.thumbnailPath, emptyList(), null, null, false)
    }
}

@Composable
private fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(BxRadius.Md))
            .background(Color.White.copy(0.05f)).padding(12.dp)
    ) { content() }
}

@Composable
private fun SectionLabel(text: String, trailing: String? = null) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = Color.White.copy(0.62f), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
        if (trailing != null) Text(trailing, color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun MatchStatusCard(ui: VideoPlayerUiState, onRetry: () -> Unit) {
    if (ui.xrayMovie == null && !ui.isSceneCastLoading && ui.sceneCastMessage == null) return
    Card {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("ONLINE TITLE MATCH", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            ui.sceneCastTitle?.let { Text(it, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
            if (ui.isSceneCastLoading) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), color = Accent, strokeWidth = 2.dp)
                    Text("Matching title and cast online…", color = Color.White.copy(0.6f), fontSize = 12.sp)
                }
            }
            // The precise reason (missing key, invalid key, rate limit, timeout, no results, ambiguous, ...) comes from the matcher.
            ui.sceneCastMessage?.let { Text(it, color = Color.White.copy(0.6f), fontSize = 12.sp) }
            if (ui.sceneCastRetryable) TextButton(onClick = onRetry) { Text("Retry", color = Accent) }
        }
    }
}

@Composable
private fun BuildingSceneMap(message: String?) {
    Card {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.Movie, null, tint = Accent, modifier = Modifier.size(30.dp))
            Text("Building your scene map", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(
                "BeatRaxus is scanning scene changes on this device in the background. Online scene data appears when a reliable match is available.",
                color = Color.White.copy(0.55f), fontSize = 12.sp, textAlign = TextAlign.Center
            )
            if (!message.isNullOrBlank()) Text(message, color = Color.White.copy(0.45f), fontSize = 11.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun NowPlayingCard(active: NavScene?, index: Int, total: Int, positionFlow: StateFlow<Long>, approximate: Boolean) {
    Card {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel("CURRENTLY PLAYING", if (active != null) "${index + 1} / $total" else null)
            if (active == null) {
                Text("Between scenes", color = Color.White.copy(0.6f), fontSize = 13.sp)
                return@Column
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(132.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(BxRadius.Xs)).background(Color.Black)) {
                    active.thumbnailPath?.let {
                        AsyncImage(model = File(it), contentDescription = active.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.weight(1f)) {
                    Text(active.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    // Description / location are shown only when the source dataset supplied them.
                    active.description?.let { Text(it, color = Color.White.copy(0.75f), fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis) }
                    active.location?.let { Text(it, color = Color.White.copy(0.55f), fontSize = 11.sp) }
                    Text(fmt(active.startMs) + " – " + fmt(active.endMs) + if (approximate) "  (approx.)" else "", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
            SceneClock(positionFlow, active.startMs, active.endMs)
        }
    }
}

/** The only per-tick composable: it reads the player position, so the rest of the sheet stays still between scene changes. */
@Composable
private fun SceneClock(positionFlow: StateFlow<Long>, startMs: Long, endMs: Long) {
    val position by positionFlow.collectAsState()
    val progress = ((position - startMs).toFloat() / (endMs - startMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = Accent, trackColor = Color.White.copy(0.12f))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(fmt(position), color = Color.White.copy(0.8f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Text("-" + fmt((endMs - position).coerceAtLeast(0L)), color = Color.White.copy(0.5f), fontSize = 11.sp)
        }
    }
}

@Composable
private fun CharactersInScene(active: NavScene?, hasOnlineData: Boolean) {
    if (active == null) return
    Card {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel("CHARACTERS IN THIS SCENE")
            when {
                active.characters.isNotEmpty() -> active.characters.take(8).forEach { c ->
                    PersonRow(c.characterName, c.actorName, c.profileUrl, SceneCharacterAssociator.label(c.evidence), c.evidence == Evidence.VERIFIED_SCENE)
                }
                hasOnlineData -> Text("The scene dataset lists no characters for this scene.", color = Color.White.copy(0.5f), fontSize = 12.sp)
                else -> Text(
                    "Character-by-scene data needs an online scene match. Movie cast is listed below; it does not say who appears in which scene.",
                    color = Color.White.copy(0.5f), fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun PersonRow(character: String, actor: String, photoUrl: String?, badge: String?, verified: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (photoUrl != null) {
            AsyncImage(model = photoUrl, contentDescription = actor, contentScale = ContentScale.Crop, modifier = Modifier.size(38.dp).clip(CircleShape))
        } else {
            Box(Modifier.size(38.dp).clip(CircleShape).background(Color.White.copy(0.1f)), contentAlignment = Alignment.Center) {
                Text(actor.take(1).uppercase(), color = Color.White.copy(0.7f), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(character, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(actor, color = Color.White.copy(0.58f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (badge != null) {
            Text(
                badge, color = if (verified) Accent else Color.White.copy(0.5f), fontSize = 10.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(BxRadius.Xs)).background((if (verified) Accent else Color.White).copy(0.12f))
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
private fun SceneTimelineRow(scenes: List<NavScene>, activeIndex: Int, onSeek: (Long) -> Unit) {
    val listState = rememberLazyListState()
    // Follow playback without animation: a plain jump keeps the sheet calm and costs nothing between scene changes.
    androidx.compose.runtime.LaunchedEffect(activeIndex) {
        if (activeIndex >= 0) listState.scrollToItem((activeIndex - 1).coerceAtLeast(0))
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel("SCENE TIMELINE", "${scenes.size} scenes")
        LazyRow(state = listState, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(scenes, key = { i, s -> "${s.startMs}_$i" }) { i, s ->
                val isActive = i == activeIndex
                Column(
                    modifier = Modifier.width(150.dp).clip(RoundedCornerShape(BxRadius.Md))
                        .background(if (isActive) Accent.copy(0.16f) else Color.White.copy(0.055f))
                        .border(BorderStroke(if (isActive) 1.5.dp else 0.dp, if (isActive) Accent else Color.Transparent), RoundedCornerShape(BxRadius.Md))
                        .clickable { onSeek(s.startMs) }.padding(7.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(BxRadius.Sm)).background(Color.Black)) {
                        s.thumbnailPath?.let {
                            AsyncImage(model = File(it), contentDescription = s.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        }
                        Text(
                            fmt(s.startMs), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.BottomEnd).background(Color.Black.copy(0.72f), RoundedCornerShape(topStart = 7.dp))
                                .padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                    Text(s.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (s.hasSceneData && s.characters.isNotEmpty()) {
                        Text("${s.characters.size} characters", color = Color.White.copy(0.5f), fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun Expandable(title: String, initiallyOpen: Boolean, content: @Composable () -> Unit) {
    var open by rememberSaveable(title) { mutableStateOf(initiallyOpen) }
    Card {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth().clickable { open = !open }, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = Color.White.copy(0.62f), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = Color.White.copy(0.6f))
            }
            if (open) content()
        }
    }
}

@Composable
private fun MovieInformation(m: com.beatraxus.app.xray.XRayMatch) {
    Expandable("MOVIE INFORMATION", initiallyOpen = false) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            m.posterUrl?.let {
                AsyncImage(model = it, contentDescription = m.title, contentScale = ContentScale.Crop,
                    modifier = Modifier.width(84.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(BxRadius.Xs)))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(m.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                val facts = listOfNotNull(
                    m.year?.toString(), m.runtimeMinutes?.let { "${it / 60}h ${it % 60}m" },
                    m.originalLanguage.takeIf { it.isNotBlank() }?.let { java.util.Locale(it).getDisplayLanguage(java.util.Locale.getDefault()).ifBlank { it } }
                )
                if (facts.isNotEmpty()) Text(facts.joinToString("  ·  "), color = Accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                if (m.originalTitle.isNotBlank() && m.originalTitle != m.title) Text(m.originalTitle, color = Color.White.copy(0.5f), fontSize = 11.sp)
                m.director?.let { Text("Directed by $it", color = Color.White.copy(0.7f), fontSize = 12.sp) }
                Text("${m.cast.size} credited cast", color = Color.White.copy(0.5f), fontSize = 11.sp)
            }
        }
        m.overview?.let { Text(it, color = Color.White.copy(0.7f), fontSize = 12.sp, lineHeight = 17.sp) }
    }
}

@Composable
private fun ExploreCast(cast: List<com.beatraxus.app.xray.CastMember>) {
    if (cast.isEmpty()) return
    var showAll by rememberSaveable { mutableStateOf(false) }
    Expandable("EXPLORE CAST", initiallyOpen = false) {
        Text("Movie-level credits. These say who plays whom in the film, not who is on screen right now.", color = Color.White.copy(0.45f), fontSize = 11.sp)
        (if (showAll) cast else cast.take(10)).forEach { PersonRow(it.characterName, it.actorName, it.profileUrl, null, false) }
        if (cast.size > 10) {
            TextButton(onClick = { showAll = !showAll }) { Text(if (showAll) "Show fewer" else "Show all ${cast.size}", color = Accent) }
        }
    }
}

@Composable
private fun Attribution(ui: VideoPlayerUiState) {
    val parts = ArrayList<String>()
    if (ui.xrayMovie != null) parts.add("Movie data and images from TMDB. This product uses the TMDB API but is not endorsed or certified by TMDB.")
    ui.onlineSceneAttribution?.let { parts.add("Scene data: $it") }
    if (parts.isNotEmpty()) Text(parts.joinToString("\n"), color = Color.White.copy(0.35f), fontSize = 10.sp, lineHeight = 14.sp)
}

private fun fmt(ms: Long): String {
    val total = (ms.coerceAtLeast(0L)) / 1000
    val h = total / 3600; val m = (total % 3600) / 60; val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

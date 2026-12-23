package com.beatraxus.app.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.CircularProgressIndicator
import com.beatraxus.app.ui.theme.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.beatraxus.app.ui.theme.themeAccentSoftOr
import com.beatraxus.app.viewmodel.VideoPlayerUiState
import com.beatraxus.app.xray.Evidence
import com.beatraxus.app.xray.PersonDetails
import com.beatraxus.app.xray.SceneCharacterAssociator
import com.beatraxus.app.xray.SceneTimeline
import com.beatraxus.app.xray.SceneTitles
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

/** Width of the panel in landscape and height of the panel in portrait; the player controls take the rest. */
fun xrayPanelWidth(screenWidth: Dp): Dp = min(340.dp, screenWidth * 0.42f)
fun xrayPanelHeight(screenHeight: Dp): Dp = screenHeight * 0.52f

private enum class XRayTab(val label: String) { IN_SCENE("In scene"), SCENES("Scenes"), CAST("Cast"), ABOUT("About") }

/**
 * X-Ray style panel over the running video: it takes the left side in landscape (the bottom in portrait) and leaves the
 * transport controls and the seek bar usable next to it. The active scene is derived from the player's own position
 * through a binary-search [SceneTimeline], so the panel recomposes only when the scene actually changes.
 */
@Composable
fun CinematicSceneNavigatorPanel(
    uiState: VideoPlayerUiState,
    positionFlow: StateFlow<Long>,
    landscape: Boolean,
    onSeek: (Long) -> Unit,
    onRetry: () -> Unit,
    onChooseTitle: (com.beatraxus.app.xray.TmdbCandidate) -> Unit,
    onSearchAgain: () -> Unit,
    /** Loads TMDB cast-sheet details for a tapped person (actor name, TMDB person id or 0). */
    loadPerson: suspend (String, Long) -> PersonDetails? = { _, _ -> null },
    modifier: Modifier = Modifier
) {
    val scenes = remember(uiState.onlineScenes, uiState.chapters, uiState.duration, uiState.xrayMovie) {
        buildNavScenes(uiState)
    }
    val timeline = remember(scenes) {
        SceneTimeline(LongArray(scenes.size) { scenes[it].startMs }, LongArray(scenes.size) { scenes[it].endMs })
    }
    val activeIndex by produceState(SceneTimeline.NONE, timeline) {
        positionFlow.map { timeline.indexAt(it) }.distinctUntilChanged().collect { value = it }
    }
    var tab by rememberSaveable { mutableStateOf(XRayTab.IN_SCENE) }
    var noticeDismissed by remember(uiState.sceneNetworkFailed) { mutableStateOf(false) }
    com.beatraxus.app.ui.components.NetworkNoticeBar(
        visible = uiState.sceneNetworkFailed && !noticeDismissed,
        onRetry = onRetry,
        onDismiss = { noticeDismissed = true }
    )

    // Same pitch-black panel as the other option sheets: square, fading out on the side that faces the video.
    Column(
        modifier = modifier
            .optionSheetBackground(if (landscape) SheetFadeEdge.End else SheetFadeEdge.Top)
            .padding(end = if (landscape) SheetFadeSize else 0.dp, top = if (landscape) 0.dp else SheetFadeSize)
            // Taps on empty panel space stay in the panel instead of closing it.
            .pointerInput(Unit) { detectTapGestures { } }
            .windowInsetsPadding(
                WindowInsets.displayCutout.only(
                    if (landscape) WindowInsetsSides.Start + WindowInsetsSides.Vertical else WindowInsetsSides.Bottom
                )
            )
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("SCENES & CAST", color = Accent, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Text(
                    uiState.xrayMovie?.title ?: uiState.sceneCastTitle ?: uiState.currentVideo?.title.orEmpty(),
                    color = Color.White, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }

        TabStrip(tab) { tab = it }

        val listState = rememberLazyListState()
        val scrollGuard = rememberUserScrollGuard(listState)
        // Which tab the list was last positioned for: opening a tab always starts it in the right place straight away.
        var positionedTab by remember { mutableStateOf<XRayTab?>(null) }
        LaunchedEffect(tab, activeIndex) {
            if (positionedTab != tab) {
                // Scenes opens at the current scene, every other tab at its top.
                val start = if (tab == XRayTab.SCENES && activeIndex >= 0) (activeIndex - 1).coerceAtLeast(0) else 0
                listState.scrollToItem(start)
                positionedTab = tab
                return@LaunchedEffect
            }
            when (tab) {
                // While playing, these follow the scene, but never while the viewer is scrolling through them.
                XRayTab.SCENES -> listState.followItem(scrollGuard, activeIndex, activeIndex - 1)
                XRayTab.IN_SCENE -> { scrollGuard.awaitIdle(); listState.scrollToItem(0) }
                else -> Unit
            }
        }
        CompositionLocalProvider(LocalPersonLoader provides loadPerson) {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (tab) {
                    XRayTab.IN_SCENE -> inSceneTab(uiState, scenes, activeIndex, positionFlow, onRetry, onChooseTitle, onSearchAgain)
                    XRayTab.SCENES -> scenesTab(uiState, scenes, activeIndex, positionFlow, onSeek)
                    XRayTab.CAST -> castTab(uiState, onRetry, onChooseTitle, onSearchAgain)
                    XRayTab.ABOUT -> aboutTab(uiState, onRetry, onChooseTitle, onSearchAgain)
                }
            }
        }
    }
}

private fun buildNavScenes(ui: VideoPlayerUiState): List<NavScene> {
    val chapters = ui.chapters
    val episodeTitle = ui.xrayMovie?.episodeTitle
    if (ui.onlineScenes.isNotEmpty()) {
        // Chapters sorted once, then a binary search per scene: opening the panel no longer does scenes x chapters
        // work on the main thread.
        val byTime = chapters.sortedBy { it.timestampMs }
        val times = LongArray(byTime.size) { byTime[it].timestampMs }
        return ui.onlineScenes.map { s ->
            // A locally captured frame that falls inside this scene is a real picture of it; no frame is ever invented.
            var lo = 0
            var hi = times.size
            while (lo < hi) {
                val mid = (lo + hi) ushr 1
                if (times[mid] < s.startMs) lo = mid + 1 else hi = mid
            }
            val frame = if (lo < times.size && times[lo] < s.endMs) byTime[lo].thumbnailPath else null
            // TMDB has no scene titles: the title is built from the dataset's location/description, the scene's characters,
            // or the TMDB episode name, in that order (see SceneTitles).
            val title = SceneTitles.title(s.sceneNumber, s.location, s.description, s.characters.map { it.characterName }, episodeTitle)
            NavScene(s.startMs, s.endMs, title, frame, s.characters, s.description, s.location, true)
        }
    }
    if (chapters.isEmpty()) return emptyList()
    val total = maxOf(ui.duration, ui.currentVideo?.durationMs ?: 0L)
    val sorted = chapters.sortedBy { it.timestampMs }
    return sorted.mapIndexed { i, c ->
        val end = sorted.getOrNull(i + 1)?.timestampMs ?: maxOf(total, c.timestampMs + 1)
        NavScene(c.timestampMs, end, c.label, c.thumbnailPath, emptyList(), null, null, false)
    }
}

@Composable
private fun TabStrip(selected: XRayTab, onSelect: (XRayTab) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
        val tabs = XRayTab.values()
        val tabWidth = maxWidth / tabs.size
        val indicatorX by animateDpAsState(tabWidth * selected.ordinal, tween(220), label = "xrayTab")
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(1.dp).background(Color.White.copy(0.10f)))
        Box(
            Modifier.align(Alignment.BottomStart).offset(x = indicatorX + tabWidth * 0.2f)
                .width(tabWidth * 0.6f).height(2.5.dp).clip(CircleShape).background(Accent)
        )
        Row(Modifier.fillMaxWidth()) {
            tabs.forEach { t ->
                Box(
                    Modifier.width(tabWidth).height(36.dp).clickable(role = Role.Tab) { onSelect(t) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        t.label,
                        color = if (t == selected) Color.White else Color.White.copy(0.55f),
                        fontSize = 12.sp,
                        fontWeight = if (t == selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1, softWrap = false
                    )
                }
            }
        }
    }
}

/**
 * Matching spinner, or the reason there is no online match, with Retry when that can help. When TMDB found more than one
 * equally good title, the titles are listed so the user can pick the right one (or search again for more).
 */
private fun LazyListScope.matchStatus(
    ui: VideoPlayerUiState,
    onRetry: () -> Unit,
    onChooseTitle: (com.beatraxus.app.xray.TmdbCandidate) -> Unit,
    onSearchAgain: () -> Unit
) {
    if (!ui.isSceneCastLoading && ui.sceneCastMessage == null) return
    item(key = "match-status") {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(0.06f)).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (ui.isSceneCastLoading) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), color = Accent, strokeWidth = 2.dp)
                    Text("Matching title and cast online…", color = Color.White.copy(0.65f), fontSize = 12.sp)
                }
            }
            if (ui.sceneCastCandidates.size > 1 && !ui.isSceneCastLoading) {
                Text("CHOOSE THE RIGHT TITLE", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                Text(
                    "More than one TMDB title matches this file. Pick the one you are watching.",
                    color = Color.White.copy(0.65f), fontSize = 12.sp, lineHeight = 17.sp
                )
                Spacer(Modifier.height(4.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ui.sceneCastCandidates.forEach { c -> TitleChoiceRow(c) { onChooseTitle(c) } }
                }
                TextButton(onClick = onSearchAgain, enabled = !ui.sceneCastSearching) {
                    if (ui.sceneCastSearching) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), color = Accent, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (ui.sceneCastSearching) "Searching…" else "Search again", color = Accent)
                }
                if (!ui.sceneCastMessage.isNullOrBlank() && ui.xrayMovie == null &&
                    ui.sceneCastMessage.startsWith("TMDB could not")
                ) Text(ui.sceneCastMessage, color = Color.White.copy(0.5f), fontSize = 11.sp)
            } else {
                ui.sceneCastMessage?.let { Text(it, color = Color.White.copy(0.65f), fontSize = 12.sp) }
                if (ui.sceneCastRetryable) TextButton(onClick = onRetry) { Text("Retry", color = Accent) }
            }
        }
    }
}

@Composable
private fun TitleChoiceRow(c: com.beatraxus.app.xray.TmdbCandidate, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(Color.White.copy(0.045f))
            .border(1.dp, Color.White.copy(0.10f), shape)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                c.title + (c.year?.let { " ($it)" } ?: ""),
                color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            Text(
                if (c.kind == com.beatraxus.app.xray.MediaKind.TV) "TV series" else "Movie",
                color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp
            )
        }
    }
}

private fun LazyListScope.inSceneTab(
    ui: VideoPlayerUiState,
    scenes: List<NavScene>,
    activeIndex: Int,
    positionFlow: StateFlow<Long>,
    onRetry: () -> Unit,
    onChooseTitle: (com.beatraxus.app.xray.TmdbCandidate) -> Unit,
    onSearchAgain: () -> Unit
) {
    matchStatus(ui, onRetry, onChooseTitle, onSearchAgain)
    if (scenes.isEmpty()) {
        item(key = "building") { BuildingSceneMap(ui.onlineScenesMessage) }
    }
    val active = scenes.getOrNull(activeIndex)
    if (active != null) {
        item(key = "now") { NowCard(active, activeIndex, scenes.size, positionFlow, ui.onlineScenesApproximate) }
    }
    val characters = active?.characters.orEmpty()
    if (characters.isNotEmpty()) {
        item(key = "in-scene-label") { SectionLabel("In this scene") }
        // The scene dataset has no TMDB person ids; the id comes from the title's credits when the actor is listed there.
        val idsByActor = ui.xrayMovie?.cast.orEmpty().filter { it.personId > 0L }.associate { it.actorName.trim().lowercase() to it.personId }
        items(characters.take(12)) { c ->
            PersonRow(
                c.actorName, c.characterName, c.profileUrl, SceneCharacterAssociator.label(c.evidence), c.evidence == Evidence.VERIFIED_SCENE,
                idsByActor[c.actorName.trim().lowercase()] ?: 0L
            )
        }
    } else {
        val cast = ui.xrayMovie?.cast.orEmpty()
        if (scenes.isNotEmpty()) {
            item(key = "no-characters") {
                Hint(
                    if (ui.onlineScenes.isNotEmpty()) "No characters are listed for this scene."
                    else "There is no scene-by-scene cast data for this video."
                )
            }
        }
        if (cast.isNotEmpty()) {
            item(key = "top-cast-label") { SectionLabel("Top cast of the title") }
            items(cast.take(8)) { PersonRow(it.actorName, it.characterName, it.profileUrl, null, false, it.personId) }
        }
    }
}

private fun LazyListScope.scenesTab(
    ui: VideoPlayerUiState,
    scenes: List<NavScene>,
    activeIndex: Int,
    positionFlow: StateFlow<Long>,
    onSeek: (Long) -> Unit
) {
    if (scenes.isEmpty()) {
        item(key = "building") { BuildingSceneMap(ui.onlineScenesMessage) }
        return
    }
    itemsIndexed(scenes, key = { i, s -> "${s.startMs}_$i" }) { i, s ->
        SceneRow(s, i == activeIndex, positionFlow) { onSeek(s.startMs) }
    }
}

private fun LazyListScope.castTab(
    ui: VideoPlayerUiState,
    onRetry: () -> Unit,
    onChooseTitle: (com.beatraxus.app.xray.TmdbCandidate) -> Unit,
    onSearchAgain: () -> Unit
) {
    matchStatus(ui, onRetry, onChooseTitle, onSearchAgain)
    val cast = ui.xrayMovie?.cast.orEmpty()
    if (cast.isEmpty()) {
        if (!ui.isSceneCastLoading) item(key = "no-cast") { Hint("No cast information is available for this video.") }
        return
    }
    items(cast) { PersonRow(it.actorName, it.characterName, it.profileUrl, null, false, it.personId) }
}

private fun LazyListScope.aboutTab(
    ui: VideoPlayerUiState,
    onRetry: () -> Unit,
    onChooseTitle: (com.beatraxus.app.xray.TmdbCandidate) -> Unit,
    onSearchAgain: () -> Unit
) {
    matchStatus(ui, onRetry, onChooseTitle, onSearchAgain)
    val movie = ui.xrayMovie
    if (movie == null) {
        if (!ui.isSceneCastLoading) item(key = "no-about") { Hint("No title information is available for this video.") }
    } else {
        item(key = "about") { MovieInformation(movie) }
    }
    item(key = "attribution") { Attribution(ui) }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(), color = Color.White.copy(0.55f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp)
    )
}

@Composable
private fun Hint(text: String) {
    Text(text, color = Color.White.copy(0.5f), fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(horizontal = 4.dp))
}

@Composable
private fun BuildingSceneMap(message: String?) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(0.06f)).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(Icons.Rounded.Movie, null, tint = Accent, modifier = Modifier.size(30.dp))
        Text("Building your scene map", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(
            "BeatRaxus is scanning scene changes on this device in the background. Online scene data appears when a reliable match is available.",
            color = Color.White.copy(0.55f), fontSize = 12.sp, textAlign = TextAlign.Center
        )
        if (!message.isNullOrBlank()) Text(message, color = Color.White.copy(0.45f), fontSize = 11.sp, textAlign = TextAlign.Center)
    }
}

/** The scene that is on screen now: its frame, its range and how far through it the video is. */
@Composable
private fun NowCard(scene: NavScene, index: Int, total: Int, positionFlow: StateFlow<Long>, approximate: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(2.1f).clip(RoundedCornerShape(16.dp))
                .background(Color.White.copy(0.06f)).border(1.dp, Color.White.copy(0.10f), RoundedCornerShape(16.dp))
        ) {
            if (scene.thumbnailPath != null) {
                AsyncImage(model = File(scene.thumbnailPath), contentDescription = scene.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Icon(Icons.Rounded.Movie, null, tint = Color.White.copy(0.18f), modifier = Modifier.align(Alignment.Center).size(40.dp))
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color(0xE6000000))))
            Row(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                Column(Modifier.weight(1f)) {
                    Text(scene.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(fmt(scene.startMs) + " – " + fmt(scene.endMs) + if (approximate) "  (approx.)" else "", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
                Text("${index + 1} / $total", color = Color.White.copy(0.75f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
        SceneProgress(positionFlow, scene.startMs, scene.endMs)
        // Description / location are shown only when the source dataset supplied them.
        scene.description?.let { Hint(it) }
        scene.location?.let { Hint(it) }
    }
}

/** One of the few per-tick composables: it reads the player position, so the rest of the panel stays still. */
@Composable
private fun SceneProgress(positionFlow: StateFlow<Long>, startMs: Long, endMs: Long) {
    val position by positionFlow.collectAsState()
    val progress = ((position - startMs).toFloat() / (endMs - startMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
    LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
        color = Accent, trackColor = Color.White.copy(0.12f)
    )
}

@Composable
private fun SceneRow(scene: NavScene, active: Boolean, positionFlow: StateFlow<Long>, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .background(if (active) Accent.copy(0.14f) else Color.White.copy(0.045f))
            .border(1.dp, if (active) Accent.copy(0.7f) else Color.Transparent, shape)
            .clickable(role = Role.Button, onClick = onClick).padding(6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            Modifier.width(108.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(0.6f)),
            contentAlignment = Alignment.Center
        ) {
            scene.thumbnailPath?.let {
                AsyncImage(model = File(it), contentDescription = scene.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            if (active || scene.thumbnailPath == null) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(Color.Black.copy(0.55f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.PlayArrow, null, tint = if (active) Accent else Color.White.copy(0.8f), modifier = Modifier.size(20.dp))
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(scene.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(fmt(scene.startMs), color = if (active) Accent else Color.White.copy(0.5f), fontSize = 11.sp)
            if (scene.hasSceneData && scene.characters.isNotEmpty()) {
                Text(
                    scene.characters.take(3).joinToString(", ") { it.characterName },
                    color = Color.White.copy(0.5f), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            if (active) SceneProgress(positionFlow, scene.startMs, scene.endMs)
        }
    }
}

/** Loads TMDB cast-sheet details on demand; provided by the panel so rows do not need the player's view model. */
private val LocalPersonLoader = staticCompositionLocalOf<suspend (String, Long) -> PersonDetails?> { { _, _ -> null } }

private sealed interface PersonLoad {
    object Loading : PersonLoad
    object Missing : PersonLoad
    class Ready(val person: PersonDetails) : PersonLoad
}

/**
 * Actor first, character under it, with a portrait: the way Prime Video lists cast. Tapping the row opens the cast sheet
 * (TMDB photo, bio, birth, known-for); nothing is requested until the person taps.
 */
@Composable
private fun PersonRow(actor: String, character: String, photoUrl: String?, badge: String?, verified: Boolean, personId: Long = 0L) {
    var expanded by remember(actor, character) { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White.copy(0.055f)).animateContentSize()
    ) {
        PersonHeader(actor, character, photoUrl, badge, verified, Modifier.clickable(role = Role.Button) { expanded = !expanded })
        if (expanded) PersonSheet(actor, personId)
    }
}

@Composable
private fun PersonSheet(actor: String, personId: Long) {
    val loader = LocalPersonLoader.current
    val state by produceState<PersonLoad>(PersonLoad.Loading, actor, personId) {
        value = loader(actor, personId)?.let { PersonLoad.Ready(it) } ?: PersonLoad.Missing
    }
    Column(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp, top = 2.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        when (val s = state) {
            is PersonLoad.Loading -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Accent)
                Text("Loading details from TMDB…", color = Color.White.copy(0.65f), fontSize = 12.sp)
            }
            is PersonLoad.Missing -> Text(
                "No TMDB details are available for this person right now.",
                color = Color.White.copy(0.55f), fontSize = 12.sp
            )
            is PersonLoad.Ready -> PersonFacts(s.person)
        }
    }
}

@Composable
private fun PersonFacts(p: PersonDetails) {
    var fullBio by remember(p.personId) { mutableStateOf(false) }
    val born = formatDate(p.birthday)
    val bornLine = when {
        born != null -> "Born $born" + (p.placeOfBirth?.let { "  \u00B7  $it" } ?: "")
        p.placeOfBirth != null -> "Born in ${p.placeOfBirth}"
        else -> null
    }
    p.knownForDepartment?.let { Text(it.uppercase(), color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp) }
    bornLine?.let { Text(it, color = Color.White.copy(0.75f), fontSize = 12.sp) }
    formatDate(p.deathday)?.let { Text("Died $it", color = Color.White.copy(0.75f), fontSize = 12.sp) }
    if (p.knownFor.isNotEmpty()) {
        Text("Known for: " + p.knownFor.joinToString("  \u00B7  "), color = Color.White.copy(0.85f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
    p.biography?.let { bio ->
        Text(
            bio, color = Color.White.copy(0.66f), fontSize = 12.sp, lineHeight = 17.sp,
            maxLines = if (fullBio) Int.MAX_VALUE else 5, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clickable(role = Role.Button) { fullBio = !fullBio }
        )
    }
    if (bornLine == null && p.knownFor.isEmpty() && p.biography == null) {
        Text("TMDB has no further details for ${p.name}.", color = Color.White.copy(0.55f), fontSize = 12.sp)
    }
}

private fun formatDate(iso: String?): String? = iso?.let {
    try {
        java.time.LocalDate.parse(it).format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM))
    } catch (e: Exception) {
        it
    }
}

@Composable
private fun PersonHeader(actor: String, character: String, photoUrl: String?, badge: String?, verified: Boolean, modifier: Modifier) {
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.width(58.dp).height(72.dp).background(Color.White.copy(0.08f)), contentAlignment = Alignment.Center) {
            Text(actor.take(1).uppercase(), color = Color.White.copy(0.55f), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            if (photoUrl != null) {
                AsyncImage(model = photoUrl, contentDescription = actor, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Column(Modifier.weight(1f).padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(actor, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (character.isNotBlank()) Text(character, color = Color.White.copy(0.62f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (badge != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (verified) Icon(Icons.Rounded.Verified, null, tint = Accent, modifier = Modifier.size(12.dp))
                    Text(badge, color = if (verified) Accent else Color.White.copy(0.45f), fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun MovieInformation(m: com.beatraxus.app.xray.XRayMatch) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            m.posterUrl?.let {
                AsyncImage(model = it, contentDescription = m.title, contentScale = ContentScale.Crop,
                    modifier = Modifier.width(96.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(m.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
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
        m.overview?.let { Text(it, color = Color.White.copy(0.72f), fontSize = 12.sp, lineHeight = 18.sp) }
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

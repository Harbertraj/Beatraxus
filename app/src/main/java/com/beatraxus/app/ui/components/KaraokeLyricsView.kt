package com.beatraxus.app.ui.components

import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.sin
import kotlin.math.exp
import com.beatraxus.app.ui.theme.BxRadius
import com.beatraxus.app.ui.theme.bgTone
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Source
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.beatraxus.app.model.LrcLine
import com.beatraxus.app.model.LyricDesign
import com.beatraxus.app.model.LyricSpeaker
import com.beatraxus.app.model.WordTiming
import com.beatraxus.app.repository.LyricsSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import com.beatraxus.app.ui.theme.Icon

/** Devanagari through Sinhala (Hindi, Bengali, Gujarati, Tamil, Telugu, Kannada, Malayalam...). */
private fun isIndicScript(text: String): Boolean = text.any { it in '\u0900'..'\u0DFF' }

private val LYRIC_LINE_FONT_SIZE = 22.sp
private val LYRIC_LINE_HEIGHT = 34.sp
private val PLAIN_LYRIC_FONT_SIZE = 19.sp
private val PLAIN_LYRIC_LINE_HEIGHT = 28.sp

/** Full line box for Indic text so vowel signs above/below the line are not crushed. */
private val IndicLineHeightStyle = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None
)

/** Speed of the auto-follow, kept between restarts so a new target bends the movement instead of stopping it. */
private class FollowMotion {
    var velocity = 0f
    var lastNanos = 0L // time of the last step, kept so a restart still moves on its very first frame
    var placed = false // false until the first line has been centred; that first time it must not glide
}

/** How far (px) the middle of item [index] is below the middle of the list, or null when it is not laid out. */
private fun LazyListState.centreError(index: Int): Float? {
    val info = layoutInfo
    val item = info.visibleItemsInfo.firstOrNull { it.index == index } ?: return null
    return item.offset + item.size / 2f - (info.viewportStartOffset + info.viewportEndOffset) / 2f
}

/**
 * Moves line [index] to the middle of the list with a soft spring. The target is read again on every frame, so it
 * stays right while the view grows or shrinks (full screen opening and closing) and while a line re-wraps.
 */
private suspend fun LazyListState.followToCentre(index: Int, motion: FollowMotion) {
    if (centreError(index) == null) {
        scrollToItem(index) // far away (seek or tap): bring it on screen first
        motion.velocity = 0f
        withFrameNanos { }
    }
    scroll {
        if (!motion.placed) {
            centreError(index)?.let {
                scrollBy(it)
                motion.placed = true
            }
            return@scroll
        }
        while (true) {
            val now = withFrameNanos { it }
            val gap = now - motion.lastNanos
            val dt = if (gap in 1L..50_000_000L) (gap / 1e9f).coerceAtMost(1f / 30f) else 1f / 60f
            motion.lastNanos = now
            val error = centreError(index) ?: break
            if (abs(error) < 0.5f && abs(motion.velocity) < 8f) break
            // Spring: stiffness 110, damping ratio 0.9.
            motion.velocity += (110f * error - 18.9f * motion.velocity) * dt
            val step = motion.velocity * dt
            if (abs(step) > 0.01f && scrollBy(step) == 0f) break // end of the list
        }
        motion.velocity = 0f
    }
}

@Composable
fun KaraokeLyricsView(
    lyrics: List<LrcLine>,
    currentIndex: Int,
    isLoading: Boolean,
    lyricsSource: LyricsSource?,
    onLineClick: (Long) -> Unit,
    onAdjustOffset: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onSetOffset: (Long) -> Unit = {},
    onSwipeDown: () -> Unit = {},
    onSearchOnline: (() -> Unit)? = null,
    lyricsErrorMessage: String? = null,
    lyricsOffsetMs: Long = 0L, // Keep this for sync controls
    progressMs: () -> Long = { 0L }, // Live playback position, drives the word-fill sweep
    providerLabel: String? = null,
    alignBySinger: Boolean = true,
    translateEnabled: Boolean = false,
    translateLanguage: String = "en",
    translationStatus: String? = null,
    onSetTranslation: ((Boolean, String) -> Unit)? = null,
    /** When set, TRANSLATE asks the host screen to show the popup (so the screen behind blurs like Sources). */
    onShowTranslate: (() -> Unit)? = null,
    onShowAllLyrics: (() -> Unit)? = null,
    accentColor: Color = Color.White,
    /** Identifies the playing song. When it changes the lyrics jump back to the top (see below). */
    songKey: Any? = null,
    /** Full-screen lyrics state and toggle; the button is shown only when a toggle is given. */
    isExpanded: Boolean = false,
    onToggleExpand: (() -> Unit)? = null,
    /** Extra text scale for the lyric lines (full screen reads larger). */
    textScale: Float = 1f,
    /** 0 = normal, 1 = full screen. Full screen drops the list's side inset so lines align with the header. */
    expandFraction: Float = 0f,
    /** Lyric design for the current line (Settings > Lyric Style). */
    lyricDesign: LyricDesign = LyricDesign.CLASSIC,
    /** False while the song is paused or stopped: the 3D Soundstage floor and ball fade away until it plays again. */
    isPlaying: Boolean = true,
    /** 3D Soundstage with Surround on: the ball sweeps across the stage. */
    ballSweeps: Boolean = false,
    /** 3D Soundstage: the current line moves with the ball. False keeps the line still while the ball moves. */
    followBall: Boolean = true
) {
    val listState = rememberLazyListState()
    val isDragged by listState.interactionSource.collectIsDraggedAsState()
    var autoScrollEnabled by remember { mutableStateOf(true) }
    var containerHeight by remember { mutableStateOf(0) }
    var showSyncControls by remember { mutableStateOf(false) }
    var showTranslateDialog by remember { mutableStateOf(false) }
    var lastInteractionTime by remember { mutableLongStateOf(0L) }
    var isLongPressing by remember { mutableStateOf(false) }
    var tempOffsetStr by remember { mutableStateOf("") }
    
    val isPlainLyrics = remember(lyrics) { lyrics.isNotEmpty() && lyrics.none { it.isTimed } }

    // Treat a real timed gap between two lyric lines as its own row in the lyric sequence.
    // The row is inserted only while playback is inside that gap, so it gets the same
    // 24dp spacing above and below as an ordinary lyric without adding permanent blank space.
    val adjustedPlaybackMs = progressMs() + lyricsOffsetMs
    val interludeAfterIndex = remember(lyrics, adjustedPlaybackMs, currentIndex, isPlaying, isPlainLyrics) {
        if (isPlainLyrics || !isPlaying || currentIndex != -1 || lyrics.size < 2) {
            null
        } else {
            (0 until lyrics.lastIndex).firstOrNull { index ->
                val gapStart = lyrics[index].endTime
                val gapEnd = lyrics[index + 1].startTime
                gapEnd - gapStart >= MIN_INTERLUDE_GAP_MS &&
                    adjustedPlaybackMs >= gapStart && adjustedPlaybackMs < gapEnd
            }
        }
    }
    val currentDisplayIndex = when {
        interludeAfterIndex != null -> interludeAfterIndex + 1
        currentIndex in lyrics.indices -> currentIndex
        else -> -1
    }
    val displayItemCount = lyrics.size + if (interludeAfterIndex != null) 1 else 0

    LaunchedEffect(isDragged, isPlainLyrics) {
        if (isDragged) {
            // Plain lyrics have nothing to auto-scroll, but the controls still appear
            // (offset is shown as unavailable) so the source can be changed.
            if (!isPlainLyrics) autoScrollEnabled = false
            showSyncControls = true
            lastInteractionTime = System.currentTimeMillis()
        } else if (isPlainLyrics && lastInteractionTime == 0L) {
            showSyncControls = true
            lastInteractionTime = System.currentTimeMillis()
        }
    }

    // Hide the controls and follow the song again 3 s after the last scroll or tap. Every tap restarts the countdown,
    // so the controls can never be left on screen.
    LaunchedEffect(isDragged, isPlainLyrics, lastInteractionTime) {
        if (isDragged) return@LaunchedEffect
        delay(3000)
        if (!isPlainLyrics) autoScrollEnabled = true
        showSyncControls = false
    }

    // A new song always starts at the top. The scroll position belongs to this view, which stays on screen across
    // songs, so without this the next song's lyrics opened on the last line of the previous one and only moved once
    // its first line played. Auto-follow is switched back on too, in case the user had scrolled away on the last song.
    LaunchedEffect(songKey) {
        autoScrollEnabled = true
        listState.scrollToItem(0)
    }

    // The current line sits in the middle of the lyric area, in the normal and in the full screen view.
    val followMotion = remember(songKey, isPlainLyrics) { FollowMotion() }
    LaunchedEffect(currentDisplayIndex, autoScrollEnabled, isPlainLyrics, lyrics, followMotion) {
        if (isPlainLyrics || !autoScrollEnabled || currentDisplayIndex !in 0 until displayItemCount) {
            followMotion.velocity = 0f
            return@LaunchedEffect
        }
        // Follow the synthetic interlude row exactly like a lyric line, keeping the animation in the centre.
        snapshotFlow {
            val info = listState.layoutInfo
            info.viewportSize.height to info.visibleItemsInfo.firstOrNull { it.index == currentDisplayIndex }?.size
        }
            .distinctUntilChanged()
            .collectLatest {
                if (containerHeight > 0) listState.followToCentre(currentDisplayIndex, followMotion)
            }
    }

    // Where the ball is, -1 (left) .. 1 (right). One value shared by the ball and the current line, so they move together.
    // It is only read while drawing, so moving it does not recompose the list.
    val ballX = remember { mutableFloatStateOf(0f) }
    val ballActive = ballSweeps && lyricDesign == LyricDesign.SOUNDSTAGE
    val ballSignal = LocalLyricSignal.current
    LaunchedEffect(ballActive, isPlaying, ballSignal) {
        if (!ballActive) return@LaunchedEffect
        var last = withFrameNanos { it }
        var phase = 0f
        while (true) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1e9f).coerceIn(0f, 0.05f)
            last = now
            // A slow sweep (about 7 s from left to right and back), leaning with the real stereo position of the sound.
            phase += dt * 0.9f
            val target = if (isPlaying) (sin(phase) * 0.75f + (ballSignal?.pan?.floatValue ?: 0f) * 0.35f).coerceIn(-1f, 1f) else 0f
            ballX.floatValue += (target - ballX.floatValue) * (1f - exp(-7f * dt))
            if (!isPlaying && abs(ballX.floatValue) < 0.005f) {
                ballX.floatValue = 0f
                break
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { containerHeight = it.size.height }
    ) {
        if (isLoading && lyrics.isEmpty()) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = Color.White.copy(alpha = 0.5f)
            )
        } else if (lyrics.isEmpty()) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onSearchOnline?.invoke() }
                    ),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "No lyrics found",
                    color = Color.White.copy(alpha = 0.4f),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                if (lyricsErrorMessage != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        lyricsErrorMessage,
                        color = Color(0xFFFF8A80).copy(alpha = 0.85f),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Tap to retry",
                        color = Color.White.copy(alpha = 0.3f),
                        style = MaterialTheme.typography.bodySmall
                    )
                } else if (lyricsSource == null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Tap to search online",
                        color = Color.White.copy(alpha = 0.25f),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        } else {
            if (lyricDesign == LyricDesign.SOUNDSTAGE) {
                // 0 = hidden (not playing), 1 = fully shown. Fading out sinks the stage a little; playing again reverses it.
                val stage = animateFloatAsState(
                    targetValue = if (isPlaying) 1f else 0f,
                    animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing),
                    label = "soundstage"
                )
                // Removed once fully faded, so a paused screen draws nothing.
                val stageShown by remember(isPlaying) { derivedStateOf { isPlaying || stage.value > 0.001f } }
                if (stageShown) {
                    LyricStageBackdrop(
                        signal = LocalLyricSignal.current,
                        // Always drawn into its own layer with the sides faded out: a layer is only as large as the view,
                        // so without the fade the grid showed hard cut edges while it faded on pause and play.
                        modifier = Modifier.fillMaxSize()
                            .graphicsLayer {
                                compositingStrategy = CompositingStrategy.Offscreen
                                alpha = stage.value
                                translationY = (1f - stage.value) * 28.dp.toPx()
                            }
                            .drawWithContent {
                                drawContent()
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        0f to Color.Transparent, 0.14f to Color.Black,
                                        0.86f to Color.Black, 1f to Color.Transparent
                                    ),
                                    blendMode = BlendMode.DstIn
                                )
                            },
                        ballX = if (ballActive) ({ ballX.floatValue }) else null
                    )
                }
            }
            val density = LocalDensity.current
            // Half a screen of space above and below, so the first and last lines can reach the middle too. It grows
            // and shrinks with the view, which keeps the centred line centred while full screen opens or closes.
            val halfHeight = with(density) { (containerHeight / 2).toDp() }
            val interludeRowHeight = with(density) { LYRIC_LINE_HEIGHT.toDp() * textScale }
            CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale * textScale)) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .drawWithContent {
                        drawContent()
                        val colors = listOf(Color.Transparent, Color.Black, Color.Black, Color.Transparent)
                        val stops = floatArrayOf(0f, 0.15f, 0.85f, 1f)
                        drawRect(
                            brush = Brush.verticalGradient(
                                colorStops = stops.zip(colors).toTypedArray(),
                                startY = 0f,
                                endY = size.height
                            ),
                            blendMode = BlendMode.DstIn
                        )
                    },
                contentPadding = PaddingValues(
                    top = if (isPlainLyrics) 64.dp else maxOf(64.dp, halfHeight),
                    bottom = if (isPlainLyrics) 450.dp else maxOf(64.dp, halfHeight),
                    // Equal sides, so a centred line is in the middle of the screen.
                    start = (32f * (1f - expandFraction)).dp, end = (32f * (1f - expandFraction)).dp
                ),
                verticalArrangement = Arrangement.spacedBy(24.dp),
                horizontalAlignment = Alignment.Start
            ) {
                items(
                    count = displayItemCount,
                    key = { displayIndex ->
                        if (interludeAfterIndex != null && displayIndex == interludeAfterIndex + 1) {
                            "interlude-${lyrics[interludeAfterIndex].startTime}-${lyrics[interludeAfterIndex + 1].startTime}"
                        } else {
                            val lyricIndex = if (interludeAfterIndex != null && displayIndex > interludeAfterIndex + 1) displayIndex - 1 else displayIndex
                            "${lyrics[lyricIndex].startTime}_$lyricIndex"
                        }
                    }
                ) { displayIndex ->
                    if (interludeAfterIndex != null && displayIndex == interludeAfterIndex + 1) {
                        // A real lyric-sized row: the list's 24dp arrangement supplies equal spacing on both sides.
                        Box(
                            modifier = Modifier.fillMaxWidth().height(interludeRowHeight),
                            contentAlignment = Alignment.Center
                        ) {
                            LyricPlayingBars()
                        }
                    } else {
                    val index = if (interludeAfterIndex != null && displayIndex > interludeAfterIndex + 1) displayIndex - 1 else displayIndex
                    val line = lyrics[index]
                    val speakerToUse = if (alignBySinger) line.speaker else LyricSpeaker.NONE
                    
                    if (isPlainLyrics) {
                        PlainLyricLine(
                            text = line.text,
                            translation = line.translation,
                            speaker = speakerToUse,
                            onLongClick = { onSearchOnline?.invoke() }
                        )
                    } else {
                        val isCurrent = index == currentIndex
                        val distance = abs(index - currentIndex)

                        // Every line that is not playing has the same brightness, including the ones right next to it.
                        val lineAlpha = if (isCurrent) 1.0f else INACTIVE_LINE_ALPHA

                        SyncedLyricLine(
                            line = line,
                            isCurrent = isCurrent,
                            distance = distance,
                            targetAlpha = lineAlpha,
                            progressMs = progressMs,
                            onClick = {
                                onLineClick(line.startTime)
                                lastInteractionTime = System.currentTimeMillis()
                            },
                            onLongClick = {
                                onSearchOnline?.invoke()
                            },
                            speaker = speakerToUse,
                            design = lyricDesign,
                            isPast = index < currentIndex,
                            ballX = if (ballActive && followBall) ({ ballX.floatValue }) else null,
                            stageStill = !followBall
                        )
                    }
                    }
                }

                if (providerLabel != null) {
                    item {
                        Text(
                            text = "Source: $providerLabel",
                            color = Color.White.copy(alpha = 0.2f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 32.dp)
                        )
                    }
                }
            }
            }

        }

        // Top controls: offset stepper, sources, translate and full screen appear while browsing and hide again.
        // While searching / with no lyrics there is nothing to browse, so none of them show (Back or the Lyrics
        // button leaves full screen).
        if (lyrics.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 16.dp)
            ) {
                AnimatedVisibility(
                    visible = showSyncControls,
                    enter = fadeIn() + expandHorizontally(),
                    exit = fadeOut() + shrinkHorizontally(),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                    ) {
                        Surface(
                            color = Color.White.copy(alpha = 0.10f),
                            shape = RoundedCornerShape(BxRadius.Lg),
                            border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.10f)),
                            // weight(fill=false): the text pills are measured first and keep their
                            // full width; the offset pill only shrinks if space runs out.
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .clip(RoundedCornerShape(BxRadius.Lg))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.height(34.dp).padding(horizontal = 2.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(androidx.compose.foundation.shape.CircleShape)
                                        .clickable(enabled = !isPlainLyrics) {
                                            onAdjustOffset(-100)
                                            lastInteractionTime = System.currentTimeMillis()
                                        }
                                ) {
                                    Icon(
                                        Icons.Rounded.Remove, "Earlier",
                                        tint = Color.White.copy(alpha = if (isPlainLyrics) 0.3f else 0.95f),
                                        modifier = Modifier.size(17.dp)
                                    )
                                }

                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier
                                        // Fixed width: synced and plain lyrics render the SAME pill size.
                                        .width(74.dp)
                                        .clickable(enabled = !isPlainLyrics) {
                                            tempOffsetStr = lyricsOffsetMs.toString()
                                            isLongPressing = true
                                        }
                                ) {
                                    Text(
                                        text = if (isPlainLyrics) "Plain"
                                        else "${if (lyricsOffsetMs >= 0) "+" else ""}${lyricsOffsetMs}ms",
                                        color = Color.White.copy(alpha = if (isPlainLyrics) 0.55f else 1f),
                                        fontSize = 12.sp,
                                        lineHeight = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Text(
                                        text = if (isPlainLyrics) "NO SYNC" else "SYNC OFFSET",
                                        color = Color.White.copy(alpha = 0.45f),
                                        fontSize = 8.sp,
                                        lineHeight = 9.sp,
                                        letterSpacing = 0.8.sp,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }

                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(androidx.compose.foundation.shape.CircleShape)
                                        .clickable(enabled = !isPlainLyrics) {
                                            onAdjustOffset(100)
                                            lastInteractionTime = System.currentTimeMillis()
                                        }
                                ) {
                                    Icon(
                                        Icons.Rounded.Add, "Later",
                                        tint = Color.White.copy(alpha = if (isPlainLyrics) 0.3f else 0.95f),
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }

                        if (onShowAllLyrics != null) {
                            LyricsOptionPill(icon = Icons.Rounded.Source, label = "Lyrics sources", highlighted = false) { onShowAllLyrics.invoke() }
                        }

                        if (onSetTranslation != null) {
                            LyricsOptionPill(icon = Icons.Rounded.Translate, label = "Translate lyrics", highlighted = translateEnabled) {
                                if (onShowTranslate != null) onShowTranslate() else showTranslateDialog = true
                                lastInteractionTime = System.currentTimeMillis()
                            }
                        }

                        // Same show / hide as the other lyric icons.
                        if (onToggleExpand != null) {
                            LyricsExpandButton(isExpanded) {
                                onToggleExpand()
                                // The controls leave with the screen change and the lyrics go back to the current line.
                                showSyncControls = false
                                if (!isPlainLyrics) autoScrollEnabled = true
                            }
                        }
                    }
                }
            }
        }

        if (showTranslateDialog && onSetTranslation != null) {
            LyricsTranslateDialog(
                enabled = translateEnabled,
                language = translateLanguage,
                status = translationStatus,
                onChange = onSetTranslation,
                onDismiss = { showTranslateDialog = false }
            )
        }

        if (isLongPressing) {
            AlertDialog(
                onDismissRequest = { isLongPressing = false },
                title = { Text("Manual Sync Adjustment") },
                text = {
                    Column {
                        Text("Enter offset (ms). Positive values delay lyrics, negative values speed them up.")
                        Spacer(Modifier.height(16.dp))
                        OutlinedTextField(
                            value = tempOffsetStr,
                            onValueChange = {
                                if (it.isEmpty() || it == "-" || it.toLongOrNull() != null) {
                                    tempOffsetStr = it
                                }
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Offset (ms)") }
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        tempOffsetStr.toLongOrNull()?.let { onSetOffset(it) }
                        isLongPressing = false
                    }) {
                        Text("Save Offset")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { isLongPressing = false }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlainLyricLine(
    text: String,
    translation: String? = null,
    speaker: LyricSpeaker,
    onLongClick: () -> Unit
) {
    val lineTextAlign = when (speaker) {
        // No singer info -> centred. With singer info: male left, female right, duet/chorus centre.
        LyricSpeaker.MALE -> TextAlign.Start
        LyricSpeaker.FEMALE -> TextAlign.End
        LyricSpeaker.NONE, LyricSpeaker.DUET_BOTH, LyricSpeaker.CHORUS -> TextAlign.Center
    }

    val linePadding = when (speaker) {
        LyricSpeaker.NONE -> PaddingValues(0.dp)
        LyricSpeaker.MALE -> PaddingValues(end = 32.dp)
        LyricSpeaker.FEMALE -> PaddingValues(start = 32.dp)
        LyricSpeaker.DUET_BOTH, LyricSpeaker.CHORUS -> PaddingValues(horizontal = 16.dp)
    }

    val isIndic = remember(text) { isIndicScript(text) }
    // Plain lyrics: one size for every line, whatever the script.
    val baseStyle = MaterialTheme.typography.headlineMedium.copy(
        fontWeight = FontWeight.Bold,
        fontSize = PLAIN_LYRIC_FONT_SIZE,
        lineHeight = PLAIN_LYRIC_LINE_HEIGHT,
        textAlign = lineTextAlign,
        letterSpacing = if (isIndic) 0.sp else (-0.3).sp,
        lineHeightStyle = IndicLineHeightStyle,
        shadow = Shadow(
            color = Color.White.copy(alpha = 0.35f),
            blurRadius = with(LocalDensity.current) { 10.dp.toPx() }
        )
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(linePadding)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
                onLongClick = onLongClick
            )
    ) {
        Text(
            text = text,
            style = baseStyle,
            color = Color.White,
            modifier = Modifier.fillMaxWidth()
        )
        if (!translation.isNullOrBlank()) TranslationText(translation, lineTextAlign)
    }
}

/** Translated line shown below the original: smaller and dimmer so the original stays the lead. */
@Composable
private fun TranslationText(text: String, textAlign: TextAlign, modifier: Modifier = Modifier) {
    val isIndic = remember(text) { isIndicScript(text) }
    Text(
        text = text,
        color = Color.White.copy(alpha = 0.6f),
        fontSize = 15.sp,
        lineHeight = if (isIndic) 22.sp else 20.sp,
        fontWeight = FontWeight.Medium,
        textAlign = textAlign,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
    )
}

/** Small round glass button used by the lyrics option row (sources / translate): icon only, label kept for accessibility. */
@Composable
private fun LyricsOptionPill(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, highlighted: Boolean, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(34.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(if (highlighted) Color.White.copy(alpha = 0.26f) else Color.White.copy(alpha = 0.10f))
            .border(
                BorderStroke(0.8.dp, Color.White.copy(alpha = if (highlighted) 0.30f else 0.10f)),
                androidx.compose.foundation.shape.CircleShape
            )
            .clickable(onClick = onClick)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = Color.White.copy(alpha = if (highlighted) 1f else 0.9f),
            modifier = Modifier.size(17.dp)
        )
    }
}

/**
 * On/off + target language picker for lyric translation.
 * Same floating glass card as the lyrics Sources popup: header with icon + close, then rounded rows.
 */
@Composable
fun LyricsTranslateDialog(
    enabled: Boolean,
    language: String,
    status: String?,
    onChange: (Boolean, String) -> Unit,
    onDismiss: () -> Unit,
    albumArtUri: Any? = null,
    useArtBackdrop: Boolean = false
) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }

    val maxHeight = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.74f).dp
    val cardShape = RoundedCornerShape(BxRadius.Xl)
    val accent = Color(0xFF8E6BFF)

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        com.beatraxus.app.ui.utils.DialogBlurBehind(radiusDp = 0)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.Center
        ) {
            AnimatedVisibility(
                visible = shown,
                enter = fadeIn(tween(200)) + scaleIn(
                    initialScale = 0.9f,
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium)
                )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .heightIn(max = maxHeight)
                        .clip(cardShape)
                        .background(bgTone(0xFF0E0E14))
                        .border(
                            BorderStroke(
                                1.dp,
                                Brush.verticalGradient(listOf(Color.White.copy(0.22f), Color.White.copy(0.04f)))
                            ),
                            cardShape
                        )
                        // swallow taps so touching the card doesn't dismiss
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                ) {
                    // Same blurred album-art backdrop as the Sources popup
                    if (useArtBackdrop && albumArtUri != null) {
                        coil.compose.AsyncImage(
                            model = coil.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current)
                                .data(albumArtUri).size(200, 200).build(),
                            contentDescription = null,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier
                                .matchParentSize()
                                .graphicsLayer { scaleX = 1.4f; scaleY = 1.4f }
                                .blur(60.dp)
                                .alpha(0.28f)
                        )
                    }

                    Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 18.dp)) {
                        // ── header ──
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(androidx.compose.foundation.shape.CircleShape)
                                    .background(Brush.linearGradient(listOf(Color(0xFF8E6BFF), Color(0xFFFF4D9D)))),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Translate, null, tint = Color.White, modifier = Modifier.size(22.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Translate Lyrics",
                                    color = Color.White,
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = when {
                                        !enabled -> "Off · pick a language to start"
                                        status != null -> status
                                        else -> "On · shown below each line"
                                    },
                                    color = Color.White.copy(alpha = 0.5f),
                                    fontSize = 12.sp
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(androidx.compose.foundation.shape.CircleShape)
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .clickable(onClick = onDismiss),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Close, "Close", tint = Color.White.copy(0.85f), modifier = Modifier.size(18.dp))
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        // ── on / off card ──
                        val rowShape = RoundedCornerShape(BxRadius.Lg)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(rowShape)
                                .background(if (enabled) accent.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.05f))
                                .border(
                                    BorderStroke(
                                        if (enabled) 1.4.dp else 1.dp,
                                        if (enabled) accent.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.07f)
                                    ),
                                    rowShape
                                )
                                .clickable { onChange(!enabled, language) }
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text(
                                "Show translation below each line",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(checked = enabled, onCheckedChange = { onChange(it, language) })
                        }

                        Spacer(Modifier.height(14.dp))
                        Text(
                            "TRANSLATE INTO",
                            color = Color.White.copy(alpha = 0.45f),
                            fontSize = 11.sp,
                            letterSpacing = 1.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(8.dp))

                        // ── language cards ──
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 4.dp)
                        ) {
                            items(com.beatraxus.app.model.LyricsTranslationLogic.LANGUAGES, key = { it.tag }) { lang ->
                                val selected = enabled && lang.tag == language
                                val shape = RoundedCornerShape(BxRadius.Lg)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(shape)
                                        .background(if (selected) accent.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.05f))
                                        .border(
                                            BorderStroke(
                                                if (selected) 1.4.dp else 1.dp,
                                                if (selected) accent.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.07f)
                                            ),
                                            shape
                                        )
                                        .clickable { onChange(true, lang.tag) }
                                        .padding(horizontal = 16.dp, vertical = 12.dp)
                                ) {
                                    Text(
                                        lang.name,
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (selected) {
                                        Icon(Icons.Rounded.Check, null, tint = accent, modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Brightness of a line that is not playing, and of the text on it. */
private const val INACTIVE_LINE_ALPHA = 0.35f
private const val INACTIVE_TEXT_ALPHA = 0.6f

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SyncedLyricLine(
    line: LrcLine,
    isCurrent: Boolean,
    distance: Int,
    targetAlpha: Float,
    progressMs: () -> Long,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    speaker: LyricSpeaker = LyricSpeaker.NONE,
    design: LyricDesign = LyricDesign.CLASSIC,
    /** The line is before the current one (3D Soundstage sends those over the listener's head). */
    isPast: Boolean = false,
    /** Position of the 3D Soundstage ball (-1..1) when the current line should travel with it. */
    ballX: (() -> Float)? = null,
    /** 3D Soundstage: the current line is disconnected from the ball and does not move sideways. */
    stageStill: Boolean = false
) {
    val lyricSignal = LocalLyricSignal.current
    val infiniteTransition = rememberInfiniteTransition(label = "ambient")
    val ambientSway by infiniteTransition.animateFloat(
        initialValue = -3f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(4000, easing = CubicBezierEasing(0.445f, 0.05f, 0.55f, 0.95f)),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sway"
    )

    val animatedAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = 600),
        label = "alpha"
    )

    // Every line is drawn at the same size; only brightness, glow and position tell the current line apart.

    val targetOffset = when {
        isCurrent -> 0f
        else -> (distance.coerceAtMost(4) * 5f)
    }
    val verticalOffset by animateFloatAsState(
        targetValue = targetOffset,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = if (isCurrent) Spring.StiffnessVeryLow else Spring.StiffnessLow
        ),
        label = "upwardMovement"
    )

    val filledAlpha by animateFloatAsState(
        targetValue = if (isCurrent) 1f else 0f,
        animationSpec = tween(durationMillis = 300),
        label = "filledAlpha"
    )

    val lineTextAlign = when (speaker) {
        // No singer info -> centred. With singer info: male left, female right, duet/chorus centre.
        LyricSpeaker.MALE -> TextAlign.Start
        LyricSpeaker.FEMALE -> TextAlign.End
        LyricSpeaker.NONE, LyricSpeaker.DUET_BOTH, LyricSpeaker.CHORUS -> TextAlign.Center
    }

    val lineTransformOrigin = when (speaker) {
        LyricSpeaker.MALE -> TransformOrigin(0f, 0.5f)
        LyricSpeaker.FEMALE -> TransformOrigin(1f, 0.5f)
        LyricSpeaker.NONE, LyricSpeaker.DUET_BOTH, LyricSpeaker.CHORUS -> TransformOrigin(0.5f, 0.5f)
    }

    val linePadding = when (speaker) {
        LyricSpeaker.NONE -> PaddingValues(0.dp)
        LyricSpeaker.MALE -> PaddingValues(end = 32.dp)
        LyricSpeaker.FEMALE -> PaddingValues(start = 32.dp)
        LyricSpeaker.DUET_BOTH, LyricSpeaker.CHORUS -> PaddingValues(horizontal = 16.dp)
    }

    val isIndic = remember(line.text) { isIndicScript(line.text) }
    // Letter-by-letter designs (Spectral Ink, Shockwave, Sustain Stretch, Waveform Ribbon). Indic syllables are drawn as
    // whole clusters; only right-to-left scripts (joined letters) keep the whole-line version.
    val perLetter = remember(line.text, design) { design.isPerLetter() && !hasRtlLetters(line.text) }
    // One size and line height for every line, whatever the script (Tamil, English or mixed lines used to differ).
    val baseStyle = MaterialTheme.typography.headlineMedium.copy(
        fontWeight = FontWeight.ExtraBold,
        fontSize = LYRIC_LINE_FONT_SIZE,
        lineHeight = LYRIC_LINE_HEIGHT,
        textAlign = lineTextAlign,
        letterSpacing = if (isIndic) 0.sp else (-0.5).sp,
        lineHeightStyle = IndicLineHeightStyle
    )
    // Line breaks come from the VISIBLE text. The highlight reuses its line boundaries
    // instead of measuring a second, independent layout that could wrap differently.
    var baseLayout by remember(line.text) { mutableStateOf<TextLayoutResult?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(linePadding)
            // The same breathing room between lines in every design: halfway between Classic (tight) and Waveform
            // 3D Soundstage scales and slides lines; keep room at both sides so the first and last letters are not cut.
            .padding(
                horizontal = when (design) {
                    LyricDesign.SOUNDSTAGE -> STAGE_SIDE_MARGIN
                    // Liquid Ink grows with the beat; without this room a wide line lost both ends at the screen edges.
                    LyricDesign.SPECTRAL_INK -> INK_SIDE_ROOM
                    else -> 0.dp
                }
            )
            // Ribbon (wide, because it used to add its own padding).
            .padding(vertical = 8.dp)
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.ModulateAlpha
                clip = false
                alpha = animatedAlpha
                translationY = verticalOffset
                translationX = if (stageStill && design == LyricDesign.SOUNDSTAGE) 0f else when (speaker) {
                    LyricSpeaker.FEMALE -> if (isCurrent) -ambientSway else 0f
                    LyricSpeaker.MALE -> if (isCurrent) ambientSway else 0f
                    else -> if (isCurrent) ambientSway * 0.5f else 0f
                }
                transformOrigin = lineTransformOrigin
            }
            .lyricDesignMotion(design, isCurrent, distance, line, progressMs, lyricSignal, perLetter, isPast, stageStill)
            .then(
                if (isCurrent && ballX != null) Modifier.graphicsLayer {
                    // Travel only as far as the widest wrapped row has room, so no letter leaves the screen.
                    val layout = baseLayout ?: return@graphicsLayer
                    var widest = 0f
                    for (i in 0 until layout.lineCount) widest = maxOf(widest, layout.getLineRight(i) - layout.getLineLeft(i))
                    val room = (size.width - widest) / 2f + STAGE_SIDE_MARGIN.toPx() * 0.6f
                    translationX = ballX() * room.coerceAtLeast(0f)
                } else Modifier
            )
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = when (speaker) {
                LyricSpeaker.FEMALE -> Alignment.End
                LyricSpeaker.MALE -> Alignment.Start
                else -> Alignment.CenterHorizontally
            }
        ) {
        val ribbonPad = 0.dp // line spacing is the same in every design now (see the padding above)
        Box(modifier = Modifier.fillMaxWidth()) {
            // 3D Soundstage: the words not sung yet look exactly like the other lines; only the sung part is lit and
            // gets the 3D sides (drawn by KaraokeText).
            val stageLine = design == LyricDesign.SOUNDSTAGE && isCurrent
            val sideColor = if (stageLine) albumTone(LocalLyricAlbumColor.current, 0.28f, Color(0xFF6B4A2E)) else null
            Text(
                text = line.text,
                style = baseStyle,
                // Divided by the line's own fade-in, so it stays at the inactive brightness while becoming current.
                color = if (stageLine) Color.White.copy(
                        alpha = (INACTIVE_TEXT_ALPHA * INACTIVE_LINE_ALPHA / animatedAlpha.coerceAtLeast(INACTIVE_LINE_ALPHA))
                    )
                    else Color.White.copy(
                        alpha = (if (design == LyricDesign.SPECTRAL_INK && isCurrent) inkUnsungAlpha(LocalLyricInkBrightUnsung.current) else INACTIVE_TEXT_ALPHA) *
                            (if (perLetter) 1f - filledAlpha else 1f)
                    ),
                modifier = Modifier.fillMaxWidth().padding(vertical = ribbonPad),
                onTextLayout = { baseLayout = it }
            )

            val bl = baseLayout
            if (filledAlpha > 0.01f && perLetter && bl != null) {
                DesignLyricText(
                    line = line,
                    design = design,
                    progressMs = progressMs,
                    style = baseStyle,
                    baseLayout = bl,
                    filledAlpha = filledAlpha,
                    signal = lyricSignal,
                    modifier = Modifier.matchParentSize(),
                    topOffsetPx = with(LocalDensity.current) { ribbonPad.toPx() }
                )
            } else if (filledAlpha > 0.01f) {
                KaraokeText(
                    line = line,
                    isCurrent = isCurrent,
                    progressMs = progressMs,
                    style = baseStyle,
                    baseLayout = baseLayout,
                    filledAlpha = filledAlpha,
                    modifier = Modifier.fillMaxWidth(),
                    // Liquid Ink pours in the album-art colour, if there is one.
                    fillColor = (if (design == LyricDesign.SPECTRAL_INK) LocalLyricInkColor.current else null)
                        ?: (if (design == LyricDesign.SOUNDSTAGE) albumTone(LocalLyricAlbumColor.current, 0.9f, design.fillColor()) else null)
                        ?: design.fillColor(),
                    design = design,
                    signal = lyricSignal,
                    sideColor = sideColor,
                    ballX = ballX
                )
            }
        }
        if (!line.translation.isNullOrBlank()) {
            TranslationText(line.translation, lineTextAlign)
        }
        }
    }
}

private const val MIN_INTERLUDE_GAP_MS = 500L
private val INK_SIDE_ROOM = 14.dp

/** Compact five-bar music visualizer replacing only the original intro three-dot indicator. */
@Composable
private fun LyricPlayingBars(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "lyricsPlayingBars")
    val h0 by transition.animateFloat(6f, 15f, infiniteRepeatable(tween(430, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "lyricBar0")
    val h1 by transition.animateFloat(10f, 22f, infiniteRepeatable(tween(560, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "lyricBar1")
    val h2 by transition.animateFloat(8f, 25f, infiniteRepeatable(tween(390, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "lyricBar2")
    val h3 by transition.animateFloat(11f, 20f, infiniteRepeatable(tween(510, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "lyricBar3")
    val h4 by transition.animateFloat(5f, 14f, infiniteRepeatable(tween(470, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "lyricBar4")
    val heights = listOf(h0, h1, h2, h3, h4)

    Canvas(modifier.size(width = 30.dp, height = 26.dp)) {
        val barWidth = 3.dp.toPx()
        val gap = 3.dp.toPx()
        val totalWidth = barWidth * heights.size + gap * (heights.size - 1)
        val startX = (size.width - totalWidth) / 2f
        heights.forEachIndexed { index, height ->
            val barHeight = height.dp.toPx().coerceAtMost(size.height)
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(startX + index * (barWidth + gap), (size.height - barHeight) / 2f),
                size = Size(barWidth, barHeight),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth / 2f)
            )
        }
    }
}

private class WordCharRange(
    val startTime: Long,
    val duration: Long,
    val startChar: Int,
    val endChar: Int
)

@Composable
fun KaraokeText(
    line: LrcLine,
    isCurrent: Boolean,
    progressMs: () -> Long,
    style: TextStyle,
    filledAlpha: Float,
    modifier: Modifier = Modifier,
    baseLayout: TextLayoutResult? = null,
    fillColor: Color = Color.White,
    design: LyricDesign = LyricDesign.CLASSIC,
    signal: LyricSignal? = null,
    /** 3D Soundstage: colour of the letters' side faces, drawn under the sung part only. */
    sideColor: Color? = null,
    ballX: (() -> Float)? = null
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // Spectral Ink's album-art colour (null = no art colour, keep the rainbow). Only that design uses it.
    val inkColor = if (design == LyricDesign.SPECTRAL_INK) LocalLyricInkColor.current else null

    val featherPx = remember(density) { with(density) { 32.dp.toPx() } }
    val glowRadiusPx = remember(density) { with(density) { 10.dp.toPx() } }

    val glowShadow = remember(glowRadiusPx, filledAlpha, fillColor) {
        Shadow(
            color = fillColor.copy(alpha = 0.35f * filledAlpha),
            blurRadius = glowRadiusPx
        )
    }

    val wordRanges = remember(line.wordTimings, line.text) {
        val wordTimings = line.wordTimings
        if (wordTimings.isNullOrEmpty()) {
            null
        } else {
            val ranges = ArrayList<WordCharRange>(wordTimings.size)
            var currentIdx = 0
            for (w in wordTimings) {
                val wordLen = w.text.length
                // Search from exactly where the previous word ended; one character later can skip the real start and land
                // on a later repeat of the same letters (see locateWordStart).
                val start = locateWordStart(line.text, w.text, currentIdx)
                val end = (start + wordLen).coerceAtMost(line.text.length)
                ranges.add(WordCharRange(w.startTime, w.duration, start, end))
                currentIdx = end
            }
            ranges
        }
    }

    BoxWithConstraints(modifier = modifier) {
        val width = this.constraints.maxWidth
        // Prefer the visible text's own layout so the highlight wraps exactly like it;
        // fall back to measuring (first frame, before the base Text reported its layout).
        val textLayoutResult = remember(baseLayout, line.text, style, width) {
            baseLayout ?: textMeasurer.measure(
                text = line.text,
                style = style,
                constraints = Constraints(maxWidth = width)
            )
        }

        val miniLayouts = remember(textLayoutResult, line.text, style) {
            val count = textLayoutResult.lineCount
            List(count) { l ->
                val start = textLayoutResult.getLineStart(l)
                val end = textLayoutResult.getLineEnd(l)
                val text = line.text.substring(start, end)
                textMeasurer.measure(
                    text = text,
                    style = style,
                    softWrap = false,
                    maxLines = 1,
                    constraints = Constraints()
                )
            }
        }

        Canvas(modifier = Modifier.matchParentSize()) {
            val currentProgress = progressMs()
            val forceComplete = !isCurrent && currentProgress > line.startTime
            if (!forceComplete && currentProgress < line.startTime) return@Canvas

            val lineCount = textLayoutResult.lineCount
            val textLength = line.text.length
            if (textLength == 0) return@Canvas

            // Audio-reactive extras (Settings > Lyric Style). All of this is read in the draw phase only.
            signal?.frame?.floatValue
            val reactive = signal != null && design != LyricDesign.CLASSIC
            val beat = if (reactive) signal!!.beat.floatValue else 0f
            val bass = if (reactive) signal!!.bass.floatValue else 0f
            // 3D Soundstage fills the letter shapes only: a blurred glow spilled outside them and was cut into boxes.
            val lineShadow = if (design == LyricDesign.SOUNDSTAGE) {
                Shadow.None
            } else if (reactive) {
                Shadow(
                    color = (inkColor ?: fillColor).copy(alpha = ((0.35f + 0.4f * beat) * filledAlpha).coerceAtMost(1f)),
                    blurRadius = glowRadiusPx * (1f + 1.6f * bass + 1.2f * beat)
                )
            } else glowShadow
            val splitMode = reactive && design == LyricDesign.SHOCKWAVE && beat > 0.05f
            val splitPx = glowRadiusPx * 0.7f * beat

            val (activeLine, activeX) = if (forceComplete) {
                Pair(lineCount - 1, textLayoutResult.getLineRight(lineCount - 1))
            } else {
                calculateActivePosition(
                    line = line,
                    progressMs = currentProgress,
                    textLayout = textLayoutResult,
                    wordRanges = wordRanges
                )
            }

            for (l in 0 until lineCount) {
                val lStart = textLayoutResult.getLineStart(l)
                val lEnd = textLayoutResult.getLineEnd(l)
                if (lStart >= lEnd) continue

                val lTop = textLayoutResult.getLineTop(l)
                val lBottom = textLayoutResult.getLineBottom(l)
                val lLeft = textLayoutResult.getLineLeft(l)
                val lRight = textLayoutResult.getLineRight(l)

                val mini = miniLayouts[l]
                val isRtl = textLayoutResult.getParagraphDirection(lStart) == ResolvedTextDirection.Rtl

                if (design == LyricDesign.SPECTRAL_INK) {
                    // Rows already sung are full, the row being sung is filled up to the pen, later rows stay empty.
                    if (l <= activeLine) {
                        drawLiquidInk(
                            row = mini, topLeft = Offset(lLeft, lTop),
                            front = if (l < activeLine || forceComplete) null else activeX,
                            rtl = isRtl, ink = inkColor ?: fillColor, alpha = filledAlpha,
                            // The wave moves with the song position, so it stands still when the song is paused.
                            time = (currentProgress % 100_000L) / 1000f, bass = bass, beat = beat
                        )
                    }
                    continue
                }

                if (l < activeLine) {
                    clipRect(
                        left = lLeft - featherPx,
                        top = lTop - 3 * glowRadiusPx,
                        right = lRight + featherPx,
                        bottom = lBottom + 3 * glowRadiusPx
                    ) {
                        if (splitMode) {
                            drawText(mini, color = Color(0xFFFF2E6E).copy(alpha = 0.55f * beat * filledAlpha), topLeft = Offset(lLeft - splitPx, lTop))
                            drawText(mini, color = Color(0xFF2EE6FF).copy(alpha = 0.55f * beat * filledAlpha), topLeft = Offset(lLeft + splitPx, lTop))
                        }
                        if (sideColor != null) {
                            // Solid darker copies stepped down behind the text; they lean away from the ball.
                            val dx = -(ballX?.invoke() ?: 0f) * 0.6.dp.toPx()
                            val dy = 0.75.dp.toPx()
                            for (i in 6 downTo 1) {
                                drawText(mini, color = lerp(sideColor, Color.Black, i / 9f).copy(alpha = filledAlpha), topLeft = Offset(lLeft + dx * i, lTop + dy * i), shadow = Shadow.None)
                            }
                        }
                        drawText(
                            textLayoutResult = mini,
                            color = fillColor.copy(alpha = filledAlpha),
                            topLeft = Offset(lLeft, lTop),
                            shadow = lineShadow
                        )
                    }
                } else if (l == activeLine) {
                    if (splitMode && !isRtl) {
                        clipRect(
                            left = lLeft - featherPx,
                            top = lTop - 3 * glowRadiusPx,
                            right = activeX,
                            bottom = lBottom + 3 * glowRadiusPx
                        ) {
                            drawText(mini, color = Color(0xFFFF2E6E).copy(alpha = 0.55f * beat * filledAlpha), topLeft = Offset(lLeft - splitPx, lTop))
                            drawText(mini, color = Color(0xFF2EE6FF).copy(alpha = 0.55f * beat * filledAlpha), topLeft = Offset(lLeft + splitPx, lTop))
                        }
                    }
                    clipRect(
                        left = lLeft - featherPx,
                        top = lTop - 3 * glowRadiusPx,
                        right = lRight + featherPx,
                        bottom = lBottom + 3 * glowRadiusPx
                    ) {
                        // drawText paints the brush in the row's own coordinates (0 at its left edge), so the
                        // pen position is made relative to the row; without this the fill ran ahead of the singing.
                        val brush = if (!isRtl) {
                            val startX = activeX - lLeft - featherPx
                            val endX = activeX - lLeft
                            Brush.horizontalGradient(
                                0.0f to fillColor.copy(alpha = filledAlpha),
                                0.65f to fillColor.copy(alpha = filledAlpha),
                                1.0f to fillColor.copy(alpha = 0f),
                                startX = startX,
                                endX = endX
                            )
                        } else {
                            val startX = activeX - lLeft
                            val endX = activeX - lLeft + featherPx
                            Brush.horizontalGradient(
                                0.0f to fillColor.copy(alpha = 0f),
                                0.35f to fillColor.copy(alpha = filledAlpha),
                                1.0f to fillColor.copy(alpha = filledAlpha),
                                startX = startX,
                                endX = endX
                            )
                        }

                        if (sideColor != null) {
                            val dx = -(ballX?.invoke() ?: 0f) * 0.6.dp.toPx()
                            val dy = 0.75.dp.toPx()
                            val startX = if (!isRtl) activeX - lLeft - featherPx else activeX - lLeft
                            for (i in 6 downTo 1) {
                                val side = lerp(sideColor, Color.Black, i / 9f).copy(alpha = filledAlpha)
                                val clear = side.copy(alpha = 0f)
                                drawText(
                                    textLayoutResult = mini,
                                    brush = Brush.horizontalGradient(
                                        0.0f to if (isRtl) clear else side,
                                        (if (isRtl) 0.35f else 0.65f) to side,
                                        1.0f to if (isRtl) side else clear,
                                        startX = startX,
                                        endX = startX + featherPx
                                    ),
                                    topLeft = Offset(lLeft + dx * i, lTop + dy * i),
                                    shadow = Shadow.None
                                )
                            }
                        }
                        drawText(
                            textLayoutResult = mini,
                            brush = brush,
                            topLeft = Offset(lLeft, lTop),
                            shadow = lineShadow
                        )
                    }
                }
            }
        }
    }
}

/**
 * One wrapped row of "Liquid Ink": the ink pours into the letters up to [front] (canvas x; null = the whole row).
 * Its leading edge is a moving wave with a bright wet band behind it. Everything is painted through the glyphs
 * themselves, so no colour or glow ever appears outside a letter.
 */
private fun DrawScope.drawLiquidInk(
    row: TextLayoutResult,
    topLeft: Offset,
    front: Float?,
    rtl: Boolean,
    ink: Color,
    alpha: Float,
    time: Float,
    bass: Float,
    beat: Float
) {
    val height = row.size.height.toFloat()
    val body = Brush.verticalGradient(
        0.15f to lerp(ink, Color.White, 0.45f).copy(alpha = alpha),
        0.85f to ink.copy(alpha = alpha),
        startY = 0f, endY = height
    )
    if (front == null) {
        drawText(textLayoutResult = row, brush = body, topLeft = topLeft, shadow = Shadow.None)
        return
    }

    val margin = 12.dp.toPx()
    val amp = 3.dp.toPx() + bass * 4.dp.toPx()
    val top = topLeft.y - margin
    val bottom = topLeft.y + height + margin
    // the far side of the filled area: left of the row, or right of it for right-to-left text
    val start = if (rtl) topLeft.x + row.size.width + margin else topLeft.x - margin
    val wave = Path().apply {
        moveTo(start, top)
        var y = top
        while (y <= bottom) {
            val k = y / 1.dp.toPx()
            lineTo(front + amp * sin(k * 0.16f + time * 5f) + amp * 0.45f * sin(k * 0.37f - time * 3.3f), y)
            y += 2.dp.toPx()
        }
        lineTo(start, bottom)
        close()
    }
    clipPath(wave) {
        drawText(textLayoutResult = row, brush = body, topLeft = topLeft, shadow = Shadow.None)
        // the wet shine just behind the wave
        val band = 22.dp.toPx()
        val local = front - topLeft.x
        val shine = Color.White.copy(alpha = ((0.75f + 0.25f * beat) * alpha).coerceIn(0f, 1f))
        val clear = Color.White.copy(alpha = 0f)
        drawText(
            textLayoutResult = row,
            brush = Brush.horizontalGradient(
                0f to clear, 0.8f to shine, 1f to shine,
                startX = if (rtl) local + band else local - band,
                endX = local
            ),
            topLeft = topLeft,
            shadow = Shadow.None
        )
    }
}

private fun calculateActivePosition(
    line: LrcLine,
    progressMs: Long,
    textLayout: TextLayoutResult,
    wordRanges: List<WordCharRange>?
): Pair<Int, Float> {
    val textLength = line.text.length
    if (textLength == 0) return Pair(0, 0f)

    if (!wordRanges.isNullOrEmpty()) {
        val firstWord = wordRanges.first()
        val lastWord = wordRanges.last()

        if (progressMs < firstWord.startTime) {
            val x0 = textLayout.getLineLeft(0)
            return Pair(0, x0)
        }

        val lastEnd = lastWord.startTime + lastWord.duration
        if (progressMs >= lastEnd) {
            val lastLine = textLayout.lineCount - 1
            val xLast = textLayout.getLineRight(lastLine)
            return Pair(lastLine, xLast)
        }

        for (i in wordRanges.indices) {
            val w = wordRanges[i]
            val wEnd = w.startTime + w.duration

            if (progressMs in w.startTime until wEnd) {
                val frac = if (w.duration > 0) {
                    (progressMs - w.startTime).toFloat() / w.duration.toFloat()
                } else {
                    1f
                }.coerceIn(0f, 1f)

                return interpolateCharPosition(textLayout, w.startChar, w.endChar, frac)
            } else if (progressMs < w.startTime) {
                if (i > 0) {
                    val prev = wordRanges[i - 1]
                    val safeIdx = prev.endChar.coerceIn(0, textLength)
                    val prevLine = textLayout.getLineForOffset(safeIdx)
                    
                    val endVisible = textLayout.getLineEnd(prevLine, visibleEnd = true)
                    val prevX = if (safeIdx >= endVisible) {
                        textLayout.getLineRight(prevLine)
                    } else {
                        textLayout.getHorizontalPosition(safeIdx, true)
                    }
                    return Pair(prevLine, prevX)
                } else {
                    val x0 = textLayout.getLineLeft(0)
                    return Pair(0, x0)
                }
            }
        }

        val lastLine = textLayout.lineCount - 1
        return Pair(lastLine, textLayout.getLineRight(lastLine))
    } else {
        val duration = if (line.duration > 0) line.duration else 3000L
        val elapsed = (progressMs - line.startTime).coerceIn(0L, duration)
        val frac = (elapsed.toFloat() / duration.toFloat()).coerceIn(0f, 1f)

        return interpolateCharPosition(textLayout, 0, textLength, frac)
    }
}

private fun interpolateCharPosition(
    textLayout: TextLayoutResult,
    startChar: Int,
    endChar: Int,
    fraction: Float
): Pair<Int, Float> {
    val textLength = textLayout.layoutInput.text.length
    if (startChar >= endChar || textLength == 0) {
        val safeIdx = startChar.coerceIn(0, maxOf(0, textLength - 1))
        val line = textLayout.getLineForOffset(safeIdx)
        val x = textLayout.getHorizontalPosition(safeIdx, true)
        return Pair(line, x)
    }

    val totalChars = endChar - startChar
    val charPos = startChar + fraction * totalChars
    val charIndex = charPos.toInt().coerceIn(startChar, endChar - 1)
    val charFrac = charPos - charIndex

    val safeIndex = charIndex.coerceIn(0, textLength - 1)
    val line = textLayout.getLineForOffset(safeIndex)

    val startX = textLayout.getHorizontalPosition(safeIndex, true)
    
    val nextIdx = (safeIndex + 1).coerceAtMost(textLength)
    val endVisible = textLayout.getLineEnd(line, visibleEnd = true)
    
    val endX = if (nextIdx >= endVisible) {
        textLayout.getLineRight(line)
    } else {
        textLayout.getHorizontalPosition(nextIdx, true)
    }

    val activeX = startX + (endX - startX) * charFrac
    return Pair(line, activeX)
}


/** Full screen lyrics button. Shown and hidden together with the other lyric icons. */
@Composable
private fun LyricsExpandButton(isExpanded: Boolean, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(34.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(Color.White)
            .clickable(onClick = onClick)
    ) {
        Icon(
            if (isExpanded) Icons.Rounded.CloseFullscreen else Icons.Rounded.OpenInFull,
            contentDescription = if (isExpanded) "Exit full screen lyrics" else "Expand lyrics",
            tint = Color.Black,
            modifier = Modifier.size(16.dp)
        )
    }
}
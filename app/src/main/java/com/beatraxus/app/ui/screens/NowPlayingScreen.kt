package com.beatraxus.app.ui.screens

import com.beatraxus.app.ui.utils.guardedBack
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clipToBounds
import com.beatraxus.app.ui.theme.BxRadius
import com.beatraxus.app.features.verdictOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.beatraxus.app.ui.theme.bgTone
import com.beatraxus.app.ui.components.LyricsSourcesPopup
import com.beatraxus.app.ui.components.LyricsTranslateDialog
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.ui.composed
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.sharp.SkipPrevious
import androidx.compose.material.icons.sharp.SkipNext
import androidx.compose.material.icons.sharp.PlayArrow
import androidx.compose.material.icons.sharp.Pause
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import com.beatraxus.app.utils.ImageUtils
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.ImageLoader
import coil.imageLoader
import coil.size.Precision
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import androidx.palette.graphics.Palette
import com.beatraxus.app.R
import com.beatraxus.app.model.AlbumArtTransform
import com.beatraxus.app.model.NowPlayingBackgroundMode
import com.beatraxus.app.model.anyDspStageOn
import com.beatraxus.app.model.Song
import com.beatraxus.app.model.SongSource
import com.beatraxus.app.ui.components.seekbars.AppSeekBar
import com.beatraxus.app.ui.components.CoverMeshBackground
import com.beatraxus.app.ui.components.CoverNavTracker
import com.beatraxus.app.ui.components.CoverPalette
import com.beatraxus.app.ui.components.FullCoverBackdrop
import com.beatraxus.app.ui.components.FluidArtworkBackground
import com.beatraxus.app.ui.components.NOW_PLAYING_DEFAULT_BLUR
import com.beatraxus.app.ui.components.NOW_PLAYING_DEFAULT_DARKNESS
import com.beatraxus.app.ui.components.fluidBlurScale
import com.beatraxus.app.ui.components.fluidBrightnessScale
import com.beatraxus.app.ui.components.isFluidSupported
import com.beatraxus.app.ui.components.FullCoverLayer
import com.beatraxus.app.ui.components.albumArtContentTransform
import com.beatraxus.app.ui.components.albumArtMotion
import com.beatraxus.app.ui.components.cachedHdCover
import com.beatraxus.app.ui.components.resolveHdCover
import com.beatraxus.app.ui.components.prefetchCoverAnalysis
import com.beatraxus.app.ui.components.KaraokeLyricsView
import com.beatraxus.app.ui.components.PremiumSwitch
import com.beatraxus.app.ui.components.rememberCoverPalette
import com.beatraxus.app.ui.components.SongInfoDialog
import com.beatraxus.app.ui.components.SongOptionsSheet
import com.beatraxus.app.ui.components.StereoFieldVisualizerDialog
import com.beatraxus.app.ui.components.glassIconBackground
import com.beatraxus.app.ui.utils.FastBlurTransformation
import com.beatraxus.app.ui.utils.RenderEffectHelper
import android.graphics.Shader
import android.os.Build
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.PlatformTextStyle
import androidx.core.graphics.ColorUtils
import com.beatraxus.app.model.PlayerUiState
import com.beatraxus.app.model.QualityBadgeStyle
import com.beatraxus.app.repository.LyricsCandidate
import com.beatraxus.app.repository.LyricsType
import com.beatraxus.app.repository.lyrics.LyricsProviderRegistry
import com.beatraxus.app.ui.components.PipelineSignalPathSheet
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import java.util.Locale
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import kotlin.math.roundToInt
import com.beatraxus.app.ui.theme.Icon

/** Window-Y of the bottom of the quality badge as last measured; survives Now Playing being closed and reopened. */
private var lastBadgeBottomWindowPx = 0f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    song: Song?,
    isPlaying: Boolean,
    progressMs: () -> Long,
    durationMs: Long,
    shuffleMode: Boolean,
    repeatMode: Int,
    uiState: com.beatraxus.app.model.PlayerUiState,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    onSeek: (Long) -> Unit,
    onClose: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onToggleQueue: () -> Unit,
    onRemoveFromQueue: (String) -> Unit,
    onMoveInQueue: (Int, Int) -> Unit,
    onPlayFromQueue: (String) -> Unit,
    previousSongs: List<Song>,
    upcomingSongs: List<Song>,
    isFavorite: Boolean,
    onFavoriteClick: () -> Unit,
    onNavigateToAlbum: (String) -> Unit,
    onNavigateToInspector: (String) -> Unit = {},
    onSetShowSongInfoConsumed: () -> Unit = {},
    onClearPendingInspectorReturn: () -> Unit = {},
    onToggleLyrics: () -> Unit = {},
    onAdjustOffset: (Long) -> Unit = {},
    onSetLyricsOffset: (Long) -> Unit = {},
    onSearchLyricsOnline: () -> Unit = {},
    lyricsTranslationStatus: String? = null,
    onSetLyricsTranslation: ((Boolean, String) -> Unit)? = null,
    onLoadLyricsCandidates: () -> Unit = {},
    onApplyLyricsCandidate: (LyricsCandidate) -> Unit = {},
    showPipelineOverlay: Boolean = false,
    onTogglePipeline: (Boolean) -> Unit = {},
    onSetSleepTimer: (Int, Boolean, Int) -> Unit = { _, _, _ -> },
    onStopSleepTimer: () -> Unit = {},
    onAddToPlaylist: (Song) -> Unit = {},
    onDeleteSong: (Song) -> Unit = {},
    onGoToArtist: (String) -> Unit = {},
    onGoToFolder: (String, String) -> Unit = { _, _ -> },
    onGoToGenre: (String) -> Unit = {},
    /** Live drag-to-close: finger travel since the drag began (+ = down). The host moves the whole screen with it. */
    onPlayerDrag: (Float) -> Unit = {},
    /** Release of that drag, with the finger's vertical velocity in px/s (+ = down); the host settles open or closed. */
    onPlayerDragEnd: (Float) -> Unit = {},
    onTagsSaved: (Song, com.beatraxus.app.features.TagData) -> Unit = { _, _ -> },
    onLoadLyrics: suspend (Song) -> String? = { null },
    onPlaySongs: (List<Song>, Int) -> Unit = { _, _ -> },
    onPauseLocalPlayback: () -> Unit = {},
    captureLiveWindow: () -> com.beatraxus.app.engine.AudioOutput.LiveCapture? = { null },
    // Mini bar <-> Now Playing shared album art. The screen reports where its cover sits (null when it is not shown as a
    // normal square cover) and the caller can hide the cover while its own copy of it is flying between bar and screen.
    onArtBounds: (androidx.compose.ui.geometry.Rect?) -> Unit = {},
    artHidden: () -> Boolean = { false },
    // Mini bar <-> Now Playing shared title / artist / play button: the screen reports where each one rests (null when
    // it is not shown) and the caller hides them while its own flying copies travel between bar and screen.
    onTitleBounds: (androidx.compose.ui.geometry.Rect?) -> Unit = {},
    onArtistBounds: (androidx.compose.ui.geometry.Rect?) -> Unit = {},
    onPlayBounds: (androidx.compose.ui.geometry.Rect?) -> Unit = {},
    metaHidden: () -> Boolean = { false },
    // True once the open transition has finished and the title has settled in its place. The audio quality badge waits
    // for it, then pops in.
    playerSettled: () -> Boolean = { true }
) {
    if (song == null) return
    DisposableEffect(Unit) {
        onDispose {
            onTitleBounds(null)
            onArtistBounds(null)
            onPlayBounds(null)
        }
    }
    val abLoop = com.beatraxus.app.features.rememberAbLoopState(song.id)
    com.beatraxus.app.features.AbLoopEffect(
        state = abLoop,
        isPlaying = isPlaying,
        positionMs = progressMs,
        seekTo = onSeek
    )
    val showQueue = uiState.showQueue
    val showLyrics = uiState.showLyrics
    // Full-screen lyrics: the header and controls shrink so the lyrics get the space. [expand] runs 0..1 and drives
    // every size below, so opening and closing move together.
    var lyricsExpandRequested by rememberSaveable { mutableStateOf(false) }
    val lyricsExpanded = lyricsExpandRequested && showLyrics && !showQueue
    val alwaysExpandLyrics = uiState.appearance.nowPlayingAlwaysExpandLyrics
    // Opening the lyrics goes straight to full screen when the setting is on; closing them resets it.
    LaunchedEffect(showLyrics) {
        lyricsExpandRequested = showLyrics && alwaysExpandLyrics
    }
    // The controls stay compact while the queue is open on top of full screen lyrics, so closing the queue does not
    // replay the expand animation. They only grow back once the lyrics themselves are left.
    val controlsCompact = lyricsExpandRequested && showLyrics
    val expand by animateFloatAsState(
        targetValue = if (controlsCompact) 1f else 0f,
        animationSpec = tween(500, easing = FastOutSlowInEasing),
        label = "lyricsExpand"
    )
    // The floating dock fades in over the first part of the transition, faster than the old
    // per-button backgrounds fade out, so the controls never flash empty while expanding.
    val dockFade = (expand / 0.6f).coerceIn(0f, 1f)
    // With "Always expand lyrics" on, full screen lyrics are the normal state, so Back goes straight to the main
    // screen. With it off, Back first returns from full screen to the normal lyrics, then to the main screen.
    // (Not while the queue is open: Back closes the queue first.)
    androidx.activity.compose.BackHandler(enabled = lyricsExpanded && !alwaysExpandLyrics) { lyricsExpandRequested = false }
    // The screen stays on while full-screen lyrics are playing.
    val hostView = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(lyricsExpanded && isPlaying) {
        val keepAwake = lyricsExpanded && isPlaying
        if (keepAwake) hostView.keepScreenOn = true
        onDispose { if (keepAwake) hostView.keepScreenOn = false }
    }
    var showSleepTimerSheet by remember { mutableStateOf(false) }
    // True while the sleep timer sheet slides away, so the blur fades out together with it.
    var sleepSheetClosing by remember { mutableStateOf(false) }
    var showSongOptions by remember { mutableStateOf(false) }
    var showSongInfo by remember { mutableStateOf(false) }
    var showStereoFieldVisualizer by remember { mutableStateOf(false) }
    var showLyricsSourcesSheet by remember { mutableStateOf(false) }
    var showLyricsTranslateSheet by remember { mutableStateOf(false) }

    // Sink the one-shot ViewModel flag: MainActivity sets uiState.showSongInfo = true right
    // before popping back from the Inspector screen (when it was opened from here). Local
    // `remember` state doesn't survive this screen leaving/re-entering composition across
    // navigation, so we mirror it back in from the ViewModel, then clear the flag.
    LaunchedEffect(uiState.showSongInfo) {
        if (uiState.showSongInfo) {
            showSongInfo = true
            onSetShowSongInfoConsumed()
        }
    }

    val context = LocalContext.current
    val dominantColorsCache = remember { mutableStateMapOf<String, Color>() }
    val currentDominantColor by animateColorAsState(
        targetValue = dominantColorsCache[song.id] ?: bgTone(0xFF2C2C2C),
        animationSpec = tween(250),
        label = "dominantColor"
    )

    // Full Cover Art only: colours taken from the cover, shared by the background, the queue and
    // the sleep timer. Null (and nothing is computed) while the option is off.
    val coverPalette: State<CoverPalette>? = if (uiState.appearance.nowPlayingFullCoverArt) {
        rememberCoverPalette(
            artUri = song.albumArtUri,
            songKey = song.id,
            seed = currentDominantColor
        )
    } else null

    // Always warm Coil's memory cache with the art of this and the neighbouring songs (same size/precision as the
    // views below, so the cache keys match). Without it the art was only read from disk after the song had changed.
    run {
        val nextSong = upcomingSongs.firstOrNull()
        val next2Song = upcomingSongs.getOrNull(1)
        val prevSong = previousSongs.lastOrNull()
        val blurIntensity = uiState.appearance.nowPlayingBlurIntensity
        val warmPx = framedArtDecodePx(context, uiState.appearance.nowPlayingHdCover)
        LaunchedEffect(song.albumArtUri, nextSong?.albumArtUri, next2Song?.albumArtUri, prevSong?.albumArtUri, blurIntensity, warmPx) {
            val loader = context.imageLoader
            val hdOn = uiState.appearance.nowPlayingHdCover
            for (s in listOfNotNull(song, nextSong, prevSong, next2Song)) {
                val art = (if (hdOn) cachedHdCover(context, s.id.toString()) else null) ?: s.albumArtUri ?: continue
                loader.enqueue(
                    ImageRequest.Builder(context).data(art)
                        .size(warmPx, warmPx).precision(Precision.INEXACT).build()
                )
                loader.enqueue(
                    ImageRequest.Builder(context).data(art)
                        .size(256, 256).precision(Precision.INEXACT)
                        .apply {
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                                transformations(FastBlurTransformation(blurIntensity))
                            }
                        }.build()
                )
            }
        }
    }

    // Full Cover Art + HD: prepare the covers of this and the neighbouring songs ahead of time so a
    // song change shows its HD cover instantly.
    if (uiState.appearance.nowPlayingFullCoverArt || uiState.appearance.nowPlayingHdCover) {
        val hdCover = uiState.appearance.nowPlayingHdCover
        val nextSong = upcomingSongs.firstOrNull()
        val next2Song = upcomingSongs.getOrNull(1)
        val prevSong = previousSongs.lastOrNull()
        LaunchedEffect(song.id, nextSong?.id, next2Song?.id, prevSong?.id, hdCover) {
            val songs = listOfNotNull(song, nextSong, prevSong, next2Song)
            // The quick part for every song first, so a skip never waits behind another song's HD build.
            for (s in songs) prefetchCoverAnalysis(context, s.albumArtUri)
            if (hdCover) for (s in songs) resolveHdCover(context, s.id, s.uri, s.albumArtUri)
        }
    }

    // Direction of the last song change (+1 next / -1 previous), used by the Full Cover Art animation.
    val coverNav = remember { CoverNavTracker() }
    val coverDirection = coverNav.update(song.id, previousSongs)

    val lyricAccentColorsCache = remember { mutableStateMapOf<String, Color>() }
    val lyricAccentColor by animateColorAsState(
        targetValue = lyricAccentColorsCache[song.id] ?: Color(0xFFF2F2F2),
        animationSpec = tween(600),
        label = "lyricAccentColor"
    )

    // Lyric colour taken from the cover (soft and light, same hue): used by Spectral Ink and the 3D Soundstage. A song
    // with no usable cover has no entry, and Spectral Ink then uses white while the Soundstage keeps its amber.
    val lyricInkColorsCache = remember { mutableStateMapOf<String, Color>() }

    LaunchedEffect(song.id, song.albumArtUri) {
        if (dominantColorsCache.containsKey(song.id) && lyricAccentColorsCache.containsKey(song.id) &&
            lyricInkColorsCache.containsKey(song.id)
        ) return@LaunchedEffect

        val loader = context.imageLoader
        val request = ImageRequest.Builder(context)
            .data(song.albumArtUri)
            .allowHardware(false)
            .size(100, 100)
            .precision(Precision.INEXACT)
            .build()

        val result = (loader.execute(request) as? SuccessResult)?.drawable
        val bitmap = (result as? BitmapDrawable)?.bitmap
        if (bitmap != null) {
            Palette.from(bitmap).generate { palette ->
                val color = palette?.vibrantSwatch?.rgb
                    ?: palette?.dominantSwatch?.rgb
                if (color != null) {
                    dominantColorsCache[song.id] = Color(color)
                    lyricInkColorsCache[song.id] = com.beatraxus.app.ui.components.albumMatchColor(Color(color))
                }

                val swatch = palette?.lightVibrantSwatch
                    ?: palette?.lightMutedSwatch
                    ?: palette?.vibrantSwatch
                    ?: palette?.dominantSwatch

                if (swatch != null) {
                    val hsl = FloatArray(3)
                    ColorUtils.colorToHSL(swatch.rgb, hsl)
                    if (hsl[1] < 0.08f) {
                        hsl[1] = minOf(hsl[1], 0.04f)
                        hsl[2] = 0.92f
                    } else {
                        hsl[1] = hsl[1].coerceIn(0.05f, 0.85f)
                        hsl[2] = hsl[2].coerceAtLeast(0.72f)
                    }
                    lyricAccentColorsCache[song.id] = Color(ColorUtils.HSLToColor(hsl))
                } else {
                    lyricAccentColorsCache[song.id] = Color(0xFFF2F2F2)
                }
            }
        } else {
            if (!lyricAccentColorsCache.containsKey(song.id)) {
                lyricAccentColorsCache[song.id] = Color(0xFFF2F2F2)
            }
        }
    }

    // Key ensures derived state (progress calc) resets on song change
    val songChangeKey = song.id to (durationMs)

    val isBadgeEnabled = uiState.appearance.qualityBadgeStyle != com.beatraxus.app.model.QualityBadgeStyle.NONE
    // The badge waits until the open transition is over and the title has settled in its place, then pops in with its
    // spring (fade + bouncy scale). Its row keeps its space from the first frame, so nothing moves when it appears.
    // A song change while the screen is open pops the new badge in after a short pause.
    var badgeVisible by rememberSaveable(song.id) { mutableStateOf(false) }
    var shouldAnimateBadge by rememberSaveable(song.id) { mutableStateOf(true) }

    LaunchedEffect(song.id) {
        if (!badgeVisible) {
            val alreadySettled = playerSettled()
            // Opening: wait for the title to land (snapshotFlow follows the transition value without recomposing).
            snapshotFlow { playerSettled() }.first { it }
            delay(if (alreadySettled) 350 else 180)
            badgeVisible = true
        } else {
            // If already visible (returning from another screen), don't animate again
            shouldAnimateBadge = false
        }
    }

    val metadataHeight by animateDpAsState(
        targetValue = if (showLyrics || !isBadgeEnabled) 64.dp else 90.dp,
        animationSpec = tween(600),
        label = "metadataHeight"
    )

    val backgroundBlurEffect = remember(uiState.appearance.nowPlayingBlurIntensity) {
        RenderEffectHelper.createBlurEffect(
            uiState.appearance.nowPlayingBlurIntensity,
            uiState.appearance.nowPlayingBlurIntensity
        )
    }

    // Screen behind every popup is blurred + dimmed.
    //  - Sleep timer / lyric sources: deeper dim, softer blur (focus on the sheet).
    //  - Song info / signal path: only a LITTLE dim on top of the existing blur.
    val strongOverlay = (showSleepTimerSheet && !sleepSheetClosing) || showLyricsSourcesSheet || showLyricsTranslateSheet
    val lightOverlay = showPipelineOverlay || showSongInfo || showStereoFieldVisualizer
    val overlayBlurActive = strongOverlay || lightOverlay
    // Quick to blur, slower to clear, so closing a popup looks gradual.
    val overlayFadeMs = if (overlayBlurActive) 280 else 600
    val pipelineBlurRadius by animateDpAsState(
        targetValue = when {
            strongOverlay -> 14.dp
            lightOverlay -> 24.dp
            else -> 0.dp
        },
        animationSpec = tween(overlayFadeMs),
        label = "pipelineBlur"
    )
    val overlayDim by animateFloatAsState(
        targetValue = when {
            strongOverlay -> 0.42f
            lightOverlay -> 0.16f
            else -> 0f
        },
        animationSpec = tween(overlayFadeMs),
        label = "overlayDim"
    )
    val pipelineScale by animateFloatAsState(
        targetValue = if (overlayBlurActive && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) 0.97f else 1.0f,
        animationSpec = tween(250),
        label = "pipelineScale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    drawContent()
                    if (overlayDim > 0f) {
                        // Soft vignette-style dim: a touch darker at the edges, lighter in the
                        // middle, so the screen recedes without looking flat or muddy.
                        drawRect(Color.Black.copy(alpha = overlayDim * 0.8f))
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = overlayDim * 0.5f)),
                                center = center,
                                radius = size.maxDimension * 0.75f
                            )
                        )
                    }
                }
                .then(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && pipelineBlurRadius > 0.dp) {
                        Modifier.blur(
                            radius = pipelineBlurRadius,
                            edgeTreatment = BlurredEdgeTreatment.Unbounded
                        )
                    } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && pipelineScale < 1f) {
                        Modifier.graphicsLayer {
                            scaleX = pipelineScale
                            scaleY = pipelineScale
                        }
                    } else {
                        Modifier
                    }
                )
        ) {
        // --- NEW DYNAMIC BACKGROUND ---
        val appearance = uiState.appearance
        val fullCoverArt = appearance.nowPlayingFullCoverArt
        val isFullCoverArtBlurred = showLyrics || showQueue || (showSleepTimerSheet && !sleepSheetClosing) || showLyricsSourcesSheet || showLyricsTranslateSheet || showSongInfo || showPipelineOverlay || showStereoFieldVisualizer
        // Full Cover Art: window-Y of the bottom of the audio-quality badge row. The cover is sized to end
        // there, so it touches the badge instead of leaving an empty band above it.
        // Starts from the last measured position (kept for the whole app session): reopening Now Playing with the
        // lyrics on used to size the cover with a default height first and only jump to the final (zoomed) size
        // once the badge had been measured again after the lyrics closed.
        var badgeBottomWindowPx by remember { mutableStateOf(lastBadgeBottomWindowPx) }

        // Same background as with Full Cover Art off (black / solid / blurred cover, per setting).
        // With Full Cover Art on, the cover is simply drawn over its top part and fades into it.
        // Full Cover Art ON: the background is a full-screen blurred copy of the cover (reference style).
        // Full Cover Art OFF: the normal background modes below, untouched.
        // Static backgrounds (unchanged). Used directly, or as the fallback of the animated background.
        val staticBackground: @Composable () -> Unit = {
        if (fullCoverArt) {
            FullCoverBackdrop(
                uri = song.albumArtUri,
                isBlurred = isFullCoverArtBlurred,
                strongBlur = showLyrics || showQueue
            )
        } else when (appearance.nowPlayingBackgroundMode) {
            NowPlayingBackgroundMode.BLACK -> {
                // Background is already black from the parent Box
            }
            NowPlayingBackgroundMode.SOLID -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(currentDominantColor.copy(alpha = appearance.nowPlayingSolidColorIntensity))
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = appearance.nowPlayingSolidColorDarkness))
                )
            }
            NowPlayingBackgroundMode.BLUR -> {
                AnimatedContent(
                    targetState = song.id to song.albumArtUri,
                    transitionSpec = {
                        fadeIn(tween(180)).togetherWith(fadeOut(tween(180)))
                    },
                    label = "backgroundTransition",
                    modifier = Modifier.fillMaxSize()
                ) { (_, targetArtUri) ->
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(targetArtUri)
                            .diskCachePolicy(CachePolicy.ENABLED)
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .size(256, 256)
                            .precision(Precision.INEXACT)
                            .crossfade(false)
                            .error(ImageUtils.getDefaultAlbumArtRes())
                            .fallback(ImageUtils.getDefaultAlbumArtRes())
                            .apply {
                                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                                    transformations(FastBlurTransformation(appearance.nowPlayingBlurIntensity))
                                }
                            }
                            .build(),
                        contentDescription = null,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                alpha = 0.85f
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    renderEffect = backgroundBlurEffect
                                }
                            },
                        contentScale = ContentScale.Crop,
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = appearance.nowPlayingBlurDarkness))
                )
            }
        }
        }
        // Animated background: Full Cover Art ON -> replaces the backdrop behind the cover (the cover melts into it);
        // Full Cover Art OFF -> fills the whole screen. Below Android 12 / low-RAM it falls back to the static one.
        // The Settings > Appearance > Background options apply to it, with or without Full Cover Art:
        //  Blur  -> Blur Intensity and Darkness scale its blur and brightness.
        //  Solid -> the album colour (Color Intensity) and Darkness are laid over the moving art.
        //  Black -> plain black, as chosen.
        val fluidSupported = isFluidSupported()
        if (!appearance.nowPlayingAnimatedBackground) {
            staticBackground()
        } else if (appearance.nowPlayingBackgroundMode == NowPlayingBackgroundMode.BLACK && fluidSupported) {
            // Background is already black from the parent Box
        } else {
            val blurMode = appearance.nowPlayingBackgroundMode == NowPlayingBackgroundMode.BLUR
            FluidArtworkBackground(
                artworkUrl = song.albumArtUri?.toString(),
                seedKey = song.id,
                modifier = Modifier.fillMaxSize(),
                blurScale = if (blurMode) fluidBlurScale(appearance.nowPlayingBlurIntensity, NOW_PLAYING_DEFAULT_BLUR) else 1f,
                brightnessScale = if (blurMode) fluidBrightnessScale(appearance.nowPlayingBlurDarkness, NOW_PLAYING_DEFAULT_DARKNESS) else 1f,
                fallback = staticBackground
            )
            if (fluidSupported && appearance.nowPlayingBackgroundMode == NowPlayingBackgroundMode.SOLID) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(currentDominantColor.copy(alpha = appearance.nowPlayingSolidColorIntensity.coerceIn(0f, 1f)))
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = appearance.nowPlayingSolidColorDarkness.coerceIn(0f, 1f)))
                )
            }
        }

        if (fullCoverArt) {
            FullCoverArtBackground(
                artUri = song.albumArtUri,
                songKey = song.id,
                audioUri = song.uri,
                hdCover = appearance.nowPlayingHdCover,
                isBlurred = isFullCoverArtBlurred,
                // Lyrics and queue: much stronger blur on the cover area.
                strongBlur = showLyrics || showQueue,
                transform = appearance.albumArtTransform,
                direction = coverDirection,
                artBottomWindowPx = if (isBadgeEnabled) badgeBottomWindowPx else 0f,
                // The mini bar's cover flies onto this box when Now Playing opens (and back when it closes).
                onCoverBounds = onArtBounds,
                artHidden = artHidden
            )
        }

        val evenShade by animateFloatAsState(
            targetValue = if (fullCoverArt && (showLyrics || showQueue)) 1f else 0f,
            animationSpec = tween(350),
            label = "evenShade"
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = if (fullCoverArt) 0f else 0.2f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.4f * (1f - evenShade))
                        )
                    )
                )
        )

        // Structure chosen by the applied theme (cover shape/size, text alignment, control style).
        val look = remember(uiState.appearance.activeTheme?.layout) { uiState.appearance.nowPlayingLayout.look() }

        val latestPlayerDrag by rememberUpdatedState(onPlayerDrag)
        val latestPlayerDragEnd by rememberUpdatedState(onPlayerDragEnd)

        // Full Cover Art + "Hide Top Bar": the title, info icon and close arrow disappear on the main player
        // only. Queue and lyrics keep their top content exactly as before.
        val hideTopBar = appearance.nowPlayingHideTopBar && !showQueue && !showLyrics
        val topBarAlpha by animateFloatAsState(
            targetValue = if (hideTopBar) 0f else 1f,
            animationSpec = tween(300),
            label = "topBarAlpha"
        )

        val swipeChangeTrack = appearance.nowPlayingSwipeChangeTrack && !showQueue
        Scaffold(
            modifier = Modifier
                .pointerInput(swipeChangeTrack) {
                    // Settings > Now Playing Interface > Swipe to change track: swipe left for the next track, right
                    // for the previous one. Sliders, lists and lyrics consume their own drags first.
                    if (!swipeChangeTrack) return@pointerInput
                    val threshold = 72.dp.toPx()
                    var totalX = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { totalX = 0f },
                        onDragEnd = {
                            if (totalX <= -threshold) { coverNav.markTap(1); onNext() }
                            else if (totalX >= threshold) { coverNav.markTap(-1); onPrevious() }
                        },
                        onDragCancel = { totalX = 0f },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            totalX += dragAmount
                        }
                    )
                }
                .pointerInput(Unit) {
                    // Pull down anywhere that doesn't scroll: the screen follows the finger and, on release, either
                    // settles closed (past halfway or flicked) or springs back. Scrollable children consume their own
                    // drags first, so lists, lyrics and sliders are unaffected.
                    val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                    var totalY = 0f
                    detectVerticalDragGestures(
                        onDragStart = { totalY = 0f; tracker.resetTracking() },
                        onVerticalDrag = { change, dragAmount ->
                            tracker.addPosition(change.uptimeMillis, change.position)
                            totalY += dragAmount
                            latestPlayerDrag(totalY)
                        },
                        onDragEnd = { latestPlayerDragEnd(tracker.calculateVelocity().y) },
                        onDragCancel = { latestPlayerDragEnd(0f) }
                    )
                },
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.systemBars,
            topBar = {
                AnimatedContent(
                    targetState = lyricsExpanded,
                    transitionSpec = {
                        fadeIn(tween(350, delayMillis = 120)).togetherWith(fadeOut(tween(200)))
                            .using(SizeTransform(clip = false) { _, _ -> tween(500, easing = FastOutSlowInEasing) })
                    },
                    label = "lyricsHeader"
                ) { compactHeader ->
                    if (compactHeader) {
                        // Title and artist sit in the exact middle of the screen, like the Queue header. The same side
                        // space (two buttons wide) is kept on both sides; longer names scroll.
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .windowInsetsPadding(TopAppBarDefaults.windowInsets)
                                .padding(start = 12.dp, end = 12.dp)
                                .height(56.dp)
                        ) {
                            // Acts directly instead of pressing the system Back button: once nothing was left to
                            // close, a second tap pressed Back on the app itself and left it.
                            IconButton(
                                modifier = Modifier.align(Alignment.CenterStart),
                                onClick = guardedBack {
                                    if (alwaysExpandLyrics) {
                                        onTogglePipeline(false)
                                        onClose()
                                    } else {
                                        lyricsExpandRequested = false
                                    }
                                }
                            ) {
                                Icon(
                                    Icons.Rounded.KeyboardArrowDown, contentDescription = "Back",
                                    tint = Color.White, modifier = Modifier.size(28.dp)
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .fillMaxWidth()
                                    .padding(horizontal = 96.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    song.title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                                    maxLines = 1, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE)
                                )
                                Text(
                                    song.artist, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp,
                                    maxLines = 1, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE)
                                )
                            }
                            Row(
                                modifier = Modifier.align(Alignment.CenterEnd),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = onFavoriteClick) {
                                    Icon(
                                        if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        contentDescription = if (isFavorite) "Remove from favorites" else "Add to favorites",
                                        tint = if (isFavorite) Color(0xFFFF4081) else Color.White.copy(0.7f),
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                IconButton(onClick = { showSongOptions = true }) {
                                    Icon(
                                        Icons.Rounded.MoreVert, contentDescription = "More options",
                                        tint = Color.White.copy(0.7f), modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        CenterAlignedTopAppBar(
                            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color.Transparent),
                            title = {
                                AnimatedContent(
                                    targetState = showLyrics,
                                    modifier = Modifier.offset(y = (-8).dp).alpha(topBarAlpha),
                                    transitionSpec = {
                                        (fadeIn(tween(600)) + slideInVertically(tween(600)) { it / 2 })
                                            .togetherWith(fadeOut(tween(600)) + slideOutVertically(tween(600)) { -it / 2 })
                                    },
                                    label = "titleTransition"
                                ) { lyricsVisible ->
                                    if (lyricsVisible) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                song.title,
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 18.sp
                                                ),
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                song.artist,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 12.sp,
                                                    color = Color.White.copy(alpha = 0.6f)
                                                ),
                                                maxLines = 1
                                            )
                                        }
                                    } else {
                                        Text(
                                            if (showQueue) "Queue" else "Now Playing",
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 22.sp,
                                                letterSpacing = 1.sp
                                            ),
                                            color = Color.White
                                        )
                                    }
                                }
                            },
                            navigationIcon = {
                                Box(
                                    modifier = Modifier
                                        .padding(start = 12.dp)
                                        .offset(y = (-8).dp)
                                        .alpha(topBarAlpha)
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .clickable(enabled = !hideTopBar, onClick = guardedBack {
                                            if (showQueue) onToggleQueue()
                                            else {
                                                onTogglePipeline(false)
                                                onClose()
                                            }
                                        }),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "Close player",
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            },
                            actions = {
                                AnimatedContent(
                                    targetState = showQueue,
                                    transitionSpec = {
                                        (fadeIn(tween(700)) + scaleIn(initialScale = 0.85f))
                                            .togetherWith(fadeOut(tween(700)) + scaleOut(targetScale = 0.85f))
                                    },
                                    label = "actionToggle",
                                    modifier = Modifier
                                        .padding(end = 12.dp)
                                        .offset(y = (-8).dp)
                                        .alpha(topBarAlpha)
                                ) { queueVisible ->
                                    if (!queueVisible) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .clickable(enabled = !hideTopBar, onClick = { showSongInfo = true }),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Rounded.Info,
                                                contentDescription = "Song info",
                                                tint = Color.White.copy(alpha = 0.8f),
                                                modifier = Modifier.size(26.dp)
                                            )
                                        }
                                    } else {
                                        // Sleep Timer Button
                                        Surface(
                                            onClick = { showSleepTimerSheet = true },
                                            shape = RoundedCornerShape(BxRadius.Md),
                                            color = if (uiState.isSleepTimerActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.08f),
                                            border = BorderStroke(1.dp, if (uiState.isSleepTimerActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f) else Color.White.copy(alpha = 0.05f))
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = if (uiState.isSleepTimerActive) 10.dp else 8.dp, vertical = 8.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Timer,
                                                    null,
                                                    tint = if (uiState.isSleepTimerActive) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.8f),
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                if (uiState.isSleepTimerActive) {
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(
                                                        text = fmtSleepTime(uiState.sleepTimerRemainingSeconds),
                                                        color = MaterialTheme.colorScheme.primary,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        )
                    }
                }
            }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (showQueue) {
                    // Full Cover Art: fade the queue in over the same 350 ms the cover blur takes,
                    // so the queue and the blur arrive together instead of the blur coming late.
                    val queueAlpha = remember { Animatable(if (fullCoverArt) 0f else 1f) }
                    LaunchedEffect(Unit) { queueAlpha.animateTo(1f, tween(350)) }
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = queueAlpha.value }
                    ) {
                        QueueView(
                            currentSong = song,
                            previousSongs = previousSongs,
                            upcomingSongs = upcomingSongs,
                            onRemoveFromQueue = onRemoveFromQueue,
                            onMove = onMoveInQueue,
                            onPlayFromQueue = {
                                onPlayFromQueue(it)
                            },
                            onClose = onToggleQueue,
                            dominantColor = currentDominantColor,
                            coverPalette = coverPalette
                        )
                    }
                } else {
                    // Middle Section: Album Art or Lyrics
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .offset(y = (-3).dp),
                        contentAlignment = Alignment.Center
                    ) {
                        // Lyrics toggle: art melts into its own bottom-center (scale -> 0 + fade),
                        // and grows back out of the same point when lyrics close.
                        val albumArtAlpha by animateFloatAsState(
                            targetValue = if (showLyrics) 0f else 1f,
                            animationSpec = tween(
                                durationMillis = if (showLyrics) 380 else 520,
                                delayMillis = if (showLyrics) 0 else 90,
                                easing = LinearOutSlowInEasing
                            ),
                            label = "albumArtAlpha"
                        )
                        val albumArtScale by animateFloatAsState(
                            targetValue = if (showLyrics) 0f else 1f,
                            animationSpec = tween(
                                durationMillis = if (showLyrics) 560 else 620,
                                easing = FastOutSlowInEasing
                            ),
                            label = "albumArtScale"
                        )

                        DisposableEffect(Unit) { onDispose { onArtBounds(null) } }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(look.artWidthFraction)
                                .aspectRatio(1f)
                                // Reported before the layer below, so the lyrics scale never skews it.
                                .onGloballyPositioned { c ->
                                    // Full Cover Art reports the full-width cover box instead (FullCoverArtBackground).
                                    if (!fullCoverArt) {
                                        onArtBounds(if (showLyrics || !c.isAttached) null else c.boundsInRoot())
                                    }
                                }
                                .graphicsLayer {
                                    alpha = if (artHidden()) 0f else albumArtAlpha
                                    scaleX = albumArtScale
                                    scaleY = albumArtScale
                                    // bottom-center of the album art
                                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
                                }
                        ) {
                            // No Surface fill / shadow / gradient here: those drew a dark rounded rectangle
                            // behind the art while it scaled back in after the lyrics closed.
                            val artShape = look.artShape
                            // Full Cover Art: the cover is already the background, so the framed art is not drawn.
                            if (!fullCoverArt) {
                                // The next cover is shown only once its picture is loaded, so an empty card never moves in.
                                val artContext = LocalContext.current
                                val artHdOn = uiState.appearance.nowPlayingHdCover
                                val artPx = framedArtDecodePx(artContext, artHdOn)
                                var shownArt by remember { mutableStateOf(FramedArt(song.id, song.albumArtUri, 0, null)) }
                                LaunchedEffect(song.id, song.albumArtUri, artHdOn) {
                                    if (shownArt.songId == song.id && shownArt.uri == song.albumArtUri) return@LaunchedEffect
                                    val data: Any? = (if (artHdOn) cachedHdCover(artContext, song.id.toString()) else null) ?: song.albumArtUri
                                    val result = withTimeoutOrNull(FRAMED_COVER_READY_TIMEOUT_MS) {
                                        artContext.imageLoader.execute(
                                            ImageRequest.Builder(artContext)
                                                .data(data)
                                                .diskCachePolicy(CachePolicy.ENABLED)
                                                .memoryCachePolicy(CachePolicy.ENABLED)
                                                .size(artPx, artPx)
                                                .precision(Precision.INEXACT)
                                                .build()
                                        )
                                    }
                                    shownArt = FramedArt(
                                        song.id, song.albumArtUri, shownArt.order + 1,
                                        (result as? SuccessResult)?.memoryCacheKey
                                    )
                                }

                                // Vinyl layout: the cover turns slowly while music plays and rests where it stopped.
                                val spin = remember { Animatable(0f) }
                                LaunchedEffect(look.artSpin, isPlaying) {
                                    if (look.artSpin && isPlaying) {
                                        while (true) {
                                            spin.animateTo(
                                                spin.value + 360f,
                                                tween(24000, easing = androidx.compose.animation.core.LinearEasing)
                                            )
                                        }
                                    }
                                }
                                AnimatedContent(
                                    targetState = shownArt,
                                    transitionSpec = {
                                        albumArtContentTransform(uiState.appearance.albumArtTransform, targetState.order)
                                    },
                                    contentKey = { it.songId to it.uri },
                                    label = "albumArtTransition",
                                    modifier = Modifier.fillMaxSize()
                                ) { (targetId, targetArtUri, _, readyKey) ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .then(albumArtMotion(uiState.appearance.albumArtTransform, coverDirection))
                                            .then(if (look.artSpin) Modifier.graphicsLayer { rotationZ = spin.value } else Modifier)
                                            .clip(artShape)
                                            .border(1.dp, Color.White.copy(alpha = 0.10f), artShape)
                                    ) {
                                        // HD Cover on the normal art: original embedded cover, sharpened (falls back to the library art).
                                        val hdOn = uiState.appearance.nowPlayingHdCover
                                        val hdCtx = LocalContext.current
                                        val hdModel by produceState<Any?>(
                                            if (hdOn) cachedHdCover(hdCtx, targetId.toString()) else null,
                                            targetId, targetArtUri, hdOn
                                        ) {
                                            value = if (!hdOn) null
                                            else if (value != null) value
                                            // Only the song that is current now may be resolved: the exiting art of the previous song keeps what it has.
                                            else if (targetId == song.id) resolveHdCover(hdCtx, targetId.toString(), song.uri, targetArtUri)
                                            else null
                                        }
                                        // The HD cover is prepared after the plain cover is already on screen. Swapping the picture
                                        // used to leave the art empty for a moment (a blink). The picture that is showing stays as the
                                        // placeholder and the HD one fades in over it, slowly enough not to be noticed.
                                        var shownArtKey by remember { mutableStateOf(readyKey) }
                                        AsyncImage(
                                            model = ImageRequest.Builder(LocalContext.current)
                                                .data(hdModel ?: targetArtUri)
                                                .diskCachePolicy(CachePolicy.ENABLED)
                                                .memoryCachePolicy(CachePolicy.ENABLED)
                                                .size(artPx, artPx)
                                                .precision(Precision.INEXACT)
                                                .placeholderMemoryCacheKey(shownArtKey)
                                                .crossfade(if (shownArtKey != null) 320 else 0)
                                                .error(ImageUtils.getDefaultAlbumArtRes())
                                                .fallback(ImageUtils.getDefaultAlbumArtRes())
                                                .build(),
                                            contentDescription = null,
                                            modifier = Modifier
                                                .fillMaxSize(),
                                            contentScale = ContentScale.Crop,
                                            onSuccess = { shownArtKey = it.result.memoryCacheKey }
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(
                                                    Brush.verticalGradient(
                                                        colors = listOf(
                                                            Color.White.copy(alpha = 0.02f),
                                                            Color.Transparent,
                                                            Color.Black.copy(alpha = 0.08f)
                                                        )
                                                    )
                                                )
                                        )
                                    }
                                }
                            }
                        }

                        androidx.compose.animation.AnimatedVisibility(
                            visible = showLyrics,
                            enter = fadeIn(tween(450, delayMillis = 160)) + scaleIn(initialScale = 1.05f, animationSpec = tween(450, delayMillis = 160)),
                            exit = fadeOut(tween(300)) + scaleOut(targetScale = 1.05f, animationSpec = tween(300))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                            ) {
                                com.beatraxus.app.ui.components.ProvideLyricSignal(
                                    enabled = uiState.appearance.lyricDesign != com.beatraxus.app.model.LyricDesign.CLASSIC && uiState.appearance.lyricDesignReactive,
                                    isPlaying = isPlaying,
                                    captureLiveWindow = captureLiveWindow
                                ) {
                                // Album-art colour; white when the setting is off or the song has no cover.
                                val lyricInkColor = (if (uiState.appearance.lyricInkAlbumColor) lyricInkColorsCache[song.id] else null)
                                    ?: Color.White
                                androidx.compose.runtime.CompositionLocalProvider(
                                    com.beatraxus.app.ui.components.LocalLyricInkColor provides lyricInkColor,
                                    com.beatraxus.app.ui.components.LocalLyricInkBrightUnsung provides uiState.appearance.lyricInkBrightUnsung,
                                    com.beatraxus.app.ui.components.LocalLyricAlbumColor provides lyricInkColorsCache[song.id]
                                ) {
                                KaraokeLyricsView(
                                    lyrics = uiState.lyrics,
                                    isExpanded = lyricsExpanded,
                                    onToggleExpand = { lyricsExpandRequested = !lyricsExpanded },
                                    textScale = 1f + 0.15f * expand,
                                    expandFraction = expand,
                                    currentIndex = uiState.lyricsCurrentIndex,
                                    lyricsOffsetMs = uiState.lyricsOffsetMs,
                                    isLoading = uiState.isLoadingLyrics,
                                    lyricsSource = uiState.lyricsSource,
                                    onLineClick = onSeek,
                                    onAdjustOffset = onAdjustOffset,
                                    onSetOffset = onSetLyricsOffset,
                                    modifier = Modifier.fillMaxSize(),
                                    onSwipeDown = { onClose() },
                                    onSearchOnline = onSearchLyricsOnline,
                                    lyricsErrorMessage = uiState.lyricsErrorMessage,
                                    progressMs = progressMs,
                                    accentColor = Color.White,
                                    songKey = uiState.currentSong?.id,
                                    songDurationMs = uiState.currentSong?.durationMs ?: 0L,
                                    providerLabel = uiState.lyricsProviderId?.let { id ->
                                        val name = if (id == "embedded") {
                                            "Embedded (file tag)"
                                        } else {
                                            LyricsProviderRegistry.providers.find { it.id == id }?.displayName ?: id
                                        }
                                        if (id == "unison") {
                                            "$name — Lyrics from Unison (https://unison.boidu.dev)"
                                        } else {
                                            name
                                        }
                                    },
                                    alignBySinger = uiState.appearance.alignLyricsBySinger,
                                    lyricDesign = uiState.appearance.lyricDesign,
                                    isPlaying = isPlaying,
                                    followBall = uiState.appearance.lyricStageFollowBall,
                                    ballSweeps = uiState.dsp.config.let {
                                        it.surroundEnabled && !it.bypassAll && !it.bitPerfectEnabled
                                    },
                                    translateEnabled = uiState.appearance.lyricsTranslateEnabled,
                                    translateLanguage = uiState.appearance.lyricsTranslateLanguage,
                                    translationStatus = lyricsTranslationStatus,
                                    onSetTranslation = onSetLyricsTranslation,
                                    // Popup is hosted here (like Sources) so the screen behind blurs/dims the same way.
                                    onShowTranslate = if (onSetLyricsTranslation != null) {
                                        { showLyricsTranslateSheet = true }
                                    } else null,
                                    onShowAllLyrics = if (uiState.appearance.lyricsShowAll) {
                                        {
                                            showLyricsSourcesSheet = true
                                            onLoadLyricsCandidates()
                                        }
                                    } else null
                                )
                                }
                                }
                            }
                        }
                    }

                    // Controls: in full-screen lyrics both rows merge into one floating glass island.
                    Column(
                        modifier = Modifier
                            .padding(bottom = (10f * expand).dp)
                            .fillMaxWidth()
                            .drawBehind {
                                if (expand > 0f) {
                                    val radius = androidx.compose.ui.geometry.CornerRadius(38.dp.toPx())
                                    drawRoundRect(
                                        brush = Brush.verticalGradient(
                                            listOf(Color.White.copy(alpha = 0.11f * dockFade), Color.White.copy(alpha = 0.045f * dockFade))
                                        ),
                                        cornerRadius = radius
                                    )
                                    drawRoundRect(
                                        brush = Brush.verticalGradient(
                                            listOf(Color.White.copy(alpha = 0.26f * dockFade), Color.White.copy(alpha = 0.04f * dockFade))
                                        ),
                                        cornerRadius = radius,
                                        style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx())
                                    )
                                }
                            }
                    ) {
                    // Metadata/Controls Section
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = (16f * (1f - expand)).dp, bottom = (12f * (1f - expand)).dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                // The A-B loop button needs the full touch height.
                                .height(if (abLoop.pointA != null) (metadataHeight - 36.dp * expand).coerceAtLeast(48.dp) else metadataHeight * (1f - expand)),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            androidx.compose.animation.AnimatedVisibility(
                                visible = !showLyrics && isBadgeEnabled,
                                enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                                exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(
                                        modifier = Modifier
                                            .height(36.dp)
                                            .onGloballyPositioned { coords ->
                                                // Not while lyrics are open: the row is collapsing then.
                                                // Also wait until the metadata row finished animating: measuring while it
                                                // re-expands moved the cover height every frame (late album art).
                                                if (fullCoverArt && !showLyrics && metadataHeight == 90.dp) {
                                                    badgeBottomWindowPx = coords.positionInWindow().y + coords.size.height
                                                    lastBadgeBottomWindowPx = badgeBottomWindowPx
                                                }
                                            },
                                        contentAlignment = Alignment.BottomCenter
                                    ) {
                                        key(song.id) {
                                            androidx.compose.animation.AnimatedVisibility(
                                                visible = badgeVisible,
                                                enter = if (shouldAnimateBadge) {
                                                    fadeIn(tween(500)) + scaleIn(
                                                        initialScale = 0.6f,
                                                        animationSpec = spring(
                                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                                            stiffness = Spring.StiffnessLow
                                                        )
                                                    )
                                                } else EnterTransition.None,
                                                exit = fadeOut(tween(100))
                                            ) {
                                                AudioQualityBadge(
                                                    song = song,
                                                    uiState = uiState,
                                                    onClick = { },
                                                    onLongPress = { onTogglePipeline(true) }
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(0.dp))
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Dynamic Middle Content
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp),
                                    contentAlignment = if (look.centerText) Alignment.Center else Alignment.CenterStart
                                ) {
                                    androidx.compose.animation.AnimatedVisibility(
                                        visible = !showLyrics,
                                        enter = fadeIn(tween(600)) + expandHorizontally(tween(600)),
                                        exit = fadeOut(tween(600)) + shrinkHorizontally(tween(600))
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalAlignment = if (look.centerText) Alignment.CenterHorizontally else Alignment.Start,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            DisposableEffect(Unit) {
                                                onDispose {
                                                    onTitleBounds(null)
                                                    onArtistBounds(null)
                                                }
                                            }
                                            Text(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .onGloballyPositioned { c ->
                                                        onTitleBounds(if (showLyrics || !c.isAttached) null else c.boundsInRoot())
                                                    }
                                                    .graphicsLayer { alpha = if (metaHidden()) 0f else 1f },
                                                text = song.title,
                                                style = MaterialTheme.typography.headlineSmall.copy(
                                                    fontWeight = look.titleWeight,
                                                    fontSize = look.titleSizeSp.sp,
                                                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                                                ),
                                                color = Color.White,
                                                textAlign = if (look.centerText) TextAlign.Center else TextAlign.Start,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val titleSpacerHeight by animateDpAsState(
                                                targetValue = 0.dp,
                                                animationSpec = tween(600),
                                                label = "titleSpacerHeight"
                                            )
                                            Spacer(modifier = Modifier.height(titleSpacerHeight))
                                            Text(
                                                text = "${song.artist} • ${song.album}",
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontSize = 15.sp,
                                                    color = Color.White.copy(alpha = 0.6f),
                                                    lineHeight = 22.sp,
                                                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                                                ),
                                                textAlign = if (look.centerText) TextAlign.Center else TextAlign.Start,
                                                maxLines = 1,
                                                modifier = Modifier
                                                    .offset(y = (3).dp)
                                                    .onGloballyPositioned { c ->
                                                        onArtistBounds(if (showLyrics || !c.isAttached) null else c.boundsInRoot())
                                                    }
                                                    .graphicsLayer { alpha = if (metaHidden()) 0f else 1f }
                                                    .basicMarquee(iterations = Int.MAX_VALUE)
                                                    .clickable {
                                                        onNavigateToAlbum(song.album)
                                                        onClose()
                                                    }
                                            )
                                        }
                                    }

                                    androidx.compose.animation.AnimatedVisibility(
                                        visible = showLyrics && !lyricsExpanded,
                                        enter = fadeIn(tween(600)) + expandHorizontally(tween(600)),
                                        exit = fadeOut(tween(600)) + shrinkHorizontally(tween(600))
                                    ) {
                                        LyricsProgressSeekBar(
                                            progressMs = progressMs,
                                            durationMs = durationMs,
                                            onSeek = onSeek,
                                            songId = song.id,
                                            uiState = uiState,
                                            dominantColor = currentDominantColor,
                                            isPlaying = isPlaying
                                        )
                                    }
                                }

                                // A-B loop control: small button next to the like button, only while a loop is
                                // being set (Set B) or running (tap = stop). It never replaces the like button.
                                if (abLoop.pointA != null) {
                                    val waitingForB = abLoop.pointB == null
                                    IconButton(onClick = { abLoop.tap(progressMs()) }) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Rounded.Loop,
                                                contentDescription = if (waitingForB) "Set loop point B" else "Stop A-B loop",
                                                tint = if (waitingForB) Color.White.copy(0.7f) else com.beatraxus.app.ui.theme.AccentBlue,
                                                modifier = Modifier.size(26.dp)
                                            )
                                            Text(
                                                if (waitingForB) "B" else "A-B",
                                                color = Color.White,
                                                fontSize = 7.sp,
                                                fontWeight = FontWeight.Black
                                            )
                                        }
                                    }
                                }

                                androidx.compose.animation.AnimatedVisibility(
                                    visible = !lyricsExpanded,
                                    enter = fadeIn(tween(500)) + expandHorizontally(tween(500)),
                                    exit = fadeOut(tween(300)) + shrinkHorizontally(tween(500))
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        // Like Button (located between song name and three dot button) - always visible
                                        IconButton(onClick = onFavoriteClick) {
                                            Icon(
                                                if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                                contentDescription = if (isFavorite) "Remove from favorites" else "Add to favorites",
                                                tint = if (isFavorite) Color(0xFFFF4081) else Color.White.copy(0.7f),
                                                modifier = Modifier.size(28.dp)
                                            )
                                        }

                                        // Song Options Menu (three dot button)
                                        IconButton(onClick = { showSongOptions = true }) {
                                            Icon(
                                                Icons.Rounded.MoreVert,
                                                contentDescription = "More options",
                                                tint = Color.White.copy(0.7f),
                                                modifier = Modifier.size(28.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Seekbar Area (Timers and Technical Info always visible, Big Wavebar conditional)
                        Column(modifier = Modifier.fillMaxWidth()) {
                            androidx.compose.animation.AnimatedVisibility(
                                visible = !showLyrics,
                                enter = expandVertically(tween(600)) + fadeIn(tween(600)),
                                exit = shrinkVertically(tween(600)) + fadeOut(tween(600))
                            ) {
                                MainProgressSeekBar(
                                    progressMs = progressMs,
                                    durationMs = durationMs,
                                    onSeek = onSeek,
                                    songId = song.id,
                                    showLyrics = showLyrics,
                                    uiState = uiState,
                                    dominantColor = currentDominantColor,
                                    isPlaying = isPlaying
                                )
                            }

                            // Times and audio details collapse away completely in full-screen lyrics;
                            // playback progress is the ring around the play button.
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clipToBounds()
                                    .layout { measurable, constraints ->
                                        val placeable = measurable.measure(constraints)
                                        val h = (placeable.height * (1f - expand)).toInt()
                                        layout(placeable.width, h) { if (h > 0) placeable.place(0, 0) }
                                    }
                                    .graphicsLayer { alpha = 1f - expand }
                                    .padding(top = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PlaybackTimerText(progressMs, true)
                                TechnicalInfo(song, uiState)
                                Text(fmtTime(durationMs), color = Color.White.copy(0.5f), fontSize = 12.sp, modifier = Modifier.width(45.dp), textAlign = TextAlign.End)
                            }
                        }
                    }

                    // Redesigned Controls Pill
                    val (prevIcon, playIcon, pauseIcon, nextIcon) = remember { transportIcons() }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 0.dp)
                            .height((84f - 16f * expand).dp),
                        contentAlignment = Alignment.Center
                    ) {
                        // The Pill Background
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.95f - 0.07f * expand)
                                .height((68f - 12f * expand).dp)
                                .align(Alignment.Center)
                                .shadow(
                                    elevation = ((if (look.transportPill) 8f else 0f) * (1f - expand)).dp,
                                    shape = RoundedCornerShape(34.dp),
                                    // The dark shade fades out with the shrinking controls instead of lingering until the end.
                                    ambientColor = Color.Black.copy(alpha = 1f - expand),
                                    spotColor = Color.Black.copy(alpha = 1f - expand)
                                )
                                .background(Color.White.copy(alpha = (if (look.transportPill) 0.08f else 0f) * (1f - expand)), RoundedCornerShape(34.dp))
                                .border(1.dp, Color.White.copy(alpha = (if (look.transportPill) 0.15f else 0f) * (1f - expand)), RoundedCornerShape(34.dp))
                                .clip(RoundedCornerShape(34.dp))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Shuffle
                                IconButton(onClick = onShuffle, modifier = Modifier.weight(1f)) {
                                    Icon(
                                        if (shuffleMode) Icons.Rounded.Shuffle else Icons.Outlined.Shuffle,
                                        null,
                                        tint = if (shuffleMode) Color.White else Color.White.copy(0.5f),
                                        modifier = Modifier.size(24.dp)
                                    )
                                }

                                // Previous
                                IconButton(onClick = { coverNav.markTap(-1); onPrevious() }, modifier = Modifier.weight(1f)) {
                                    Icon(prevIcon, null, tint = Color.White, modifier = Modifier.size(28.dp))
                                }

                                // Placeholder for Play/Pause (which is elevated)
                                Spacer(modifier = Modifier.weight(1.6f))

                                // Next
                                IconButton(onClick = { coverNav.markTap(1); onNext() }, modifier = Modifier.weight(1f)) {
                                    Icon(nextIcon, null, tint = Color.White, modifier = Modifier.size(28.dp))
                                }

                                // Repeat
                                IconButton(onClick = onRepeat, modifier = Modifier.weight(1f)) {
                                    val repeatIcon = when (repeatMode) {
                                        1 -> Icons.Rounded.RepeatOne
                                        2 -> Icons.Rounded.Repeat
                                        else -> Icons.Outlined.Repeat
                                    }
                                    Icon(
                                        repeatIcon,
                                        null,
                                        tint = if (repeatMode != 0) Color.White else Color.White.copy(0.5f),
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                        }

                        // Full-screen lyrics: song progress as a ring around play (replaces the runtime row).
                        // Drag along the ring (or tap it) to change the runtime.
                        if (expand > 0f) {
                            LyricsProgressRing(
                                progressMs = progressMs,
                                durationMs = durationMs,
                                onSeek = onSeek,
                                expand = expand
                            )
                        }

                        // Elevated Play/Pause Button
                        Surface(
                            onClick = onPlayPause,
                            modifier = Modifier
                                .size((72f - 16f * expand).dp)
                                .onGloballyPositioned { c ->
                                    onPlayBounds(if (!c.isAttached) null else c.boundsInRoot())
                                }
                                // Inside the layer, so the shadow disappears with the button while its copy flies.
                                .graphicsLayer { alpha = if (metaHidden()) 0f else 1f }
                                .shadow(16.dp, look.playShape, ambientColor = Color.Black.copy(0.5f)),
                            shape = look.playShape,
                            color = if (look.playUsesAccent) MaterialTheme.colorScheme.primary else Color.White
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    if (isPlaying) pauseIcon else playIcon,
                                    null,
                                    tint = if (look.playUsesAccent) MaterialTheme.colorScheme.onPrimary else Color.Black,
                                    modifier = Modifier.size((36f - 6f * expand).dp)
                                )
                            }
                        }
                    }

                    // Utility Pill
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(top = (8f - 6f * expand).dp, bottom = (24f - 16f * expand).dp)
                            .fillMaxWidth(0.95f - 0.11f * expand)
                            .height((90f - 46f * expand).dp)
                            .background(Color.White.copy(alpha = if (look.utilityPill) 0.08f - 0.02f * expand else 0f), RoundedCornerShape(BxRadius.Lg))
                            .border(1.dp, Color.White.copy(alpha = if (look.utilityPill) 0.15f * (1f - expand) else 0f), RoundedCornerShape(BxRadius.Lg))
                            .clip(RoundedCornerShape(BxRadius.Lg))
                    ) {
                        // Every icon gets a fixed equal slot, so its centre never depends on its label width (the wide
                        // "Sleep Timer" label used to push the icons sideways while the labels collapsed). While expanding,
                        // the row narrows so the icons gather together in place as they shrink.
                        Row(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .fillMaxWidth(1f - 0.24f * expand)
                                .fillMaxHeight()
                                .padding(vertical = (8f * (1f - expand)).dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Sleep Timer
                            UtilityItem(
                                modifier = Modifier.weight(1f),
                                icon = Icons.Rounded.Timer,
                                iconSize = (28f - 6f * expand).dp,
                                labelFraction = 1f - expand,
                                label = "Sleep Timer",
                                isActive = uiState.isSleepTimerActive,
                                onClick = { showSleepTimerSheet = true }
                            )

                            // Lyrics
                            UtilityItem(
                                modifier = Modifier.weight(1f),
                                icon = Icons.Rounded.Lyrics,
                                iconSize = (28f - 6f * expand).dp,
                                labelFraction = 1f - expand,
                                label = "Lyrics",
                                isActive = showLyrics,
                                onClick = onToggleLyrics
                            )

                            // Queue
                            UtilityItem(
                                modifier = Modifier.weight(1f),
                                icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                label = "Queue",
                                isActive = showQueue,
                                onClick = onToggleQueue,
                                iconSize = (34f - 8f * expand).dp, // Slightly larger to match visual weight
                                labelFraction = 1f - expand
                            )

                            // Equalizer: filled while anything on any Studio DSP page (EQ, Surround, Master, Reverb,
                            // Spatial) is switched on, outlined otherwise.
                            val dspOn = remember(uiState.dsp.config) { uiState.dsp.config.anyDspStageOn() }
                            UtilityItem(
                                modifier = Modifier.weight(1f),
                                icon = if (dspOn) Icons.Rounded.Equalizer else Icons.Outlined.Equalizer,
                                label = "Equalizer",
                                iconSize = (28f - 6f * expand).dp,
                                labelFraction = 1f - expand,
                                isActive = dspOn,
                                onClick = onOpenEqualizer
                            )
                        }
                    }
                    }


                }
            }
        }

        if (showSleepTimerSheet) {
            SleepTimerSheet(
                albumArtUri = song.albumArtUri,
                uiState = uiState,
                onSetTimer = { seconds, finishTrack, playCount ->
                    onSetSleepTimer(seconds, finishTrack, playCount)
                },
                onStopTimer = onStopSleepTimer,
                onDismiss = {
                    showSleepTimerSheet = false
                    sleepSheetClosing = false
                },
                onClosing = { sleepSheetClosing = it },
                coverPalette = coverPalette
            )
        }

        if (showSongOptions) {
            SongOptionsSheet(
                showDlnaOption = false,
                song = song,
                currentPlayingSong = uiState.currentSong,
                onDismiss = { showSongOptions = false },
                onInspect = {
                    onClearPendingInspectorReturn()
                    onNavigateToInspector(it.id)
                },
                onPlayNext = { /* Not shown */ },
                onAddToQueue = {
                    onToggleQueue()
                    showSongOptions = false
                },
                onAddToPlaylist = {
                    onAddToPlaylist(song)
                    showSongOptions = false
                },
                onInfo = {
                    showSongInfo = true
                    showSongOptions = false
                },
                onDelete = {
                    onDeleteSong(song)
                    showSongOptions = false
                },
                isFavorite = isFavorite,
                onToggleFavorite = onFavoriteClick,
                onGoToArtist = {
                    onGoToArtist(song.artist)
                    showSongOptions = false
                },
                onGoToAlbum = {
                    onNavigateToAlbum(song.album)
                    showSongOptions = false
                },
                onGoToFolder = {
                    onGoToFolder(song.folder, song.folder.substringAfterLast("/"))
                    showSongOptions = false
                },
                onGoToGenre = {
                    onGoToGenre(song.genre)
                    showSongOptions = false
                },
                onTagsSaved = onTagsSaved,
                onLoadLyrics = onLoadLyrics,
                onPlaySongs = onPlaySongs,
                onPauseLocalPlayback = onPauseLocalPlayback,
                currentPositionMs = progressMs(),
                showPlayNext = false,
                showMark = false,
                abLoopLabel = abLoop.label,
                abLoopActive = abLoop.pointA != null,
                onAbLoop = { abLoop.tap(progressMs()) },
                onStereoFieldVisualizer = { showStereoFieldVisualizer = true }
            )
        }

        if (showStereoFieldVisualizer) {
            StereoFieldVisualizerDialog(
                captureLiveWindow = captureLiveWindow,
                onDismiss = { showStereoFieldVisualizer = false }
            )
        }

        if (showSongInfo) {
            SongInfoDialog(
                song = song,
                lastFmTrackInfo = uiState.lastFmTrackInfo,
                lastFmArtistInfo = uiState.lastFmArtistInfo,
                lastFmAlbumInfo = uiState.lastFmAlbumInfo,
                isLoadingInfo = uiState.isLoadingOnlineInfo,
                windowBlur = false, // this screen already blurs itself
                onDismiss = { showSongInfo = false },
                onOpenInspector = {
                    onClearPendingInspectorReturn()
                    onNavigateToInspector(it.id)
                }
            )
        }

        if (showLyricsSourcesSheet) {
            LyricsSourcesPopup(
                candidates = uiState.lyricsCandidates,
                isLoading = uiState.isLoadingLyricsCandidates,
                appliedProviderId = uiState.lyricsProviderId,
                albumArtUri = song.albumArtUri,
                useArtBackdrop = uiState.appearance.nowPlayingBackgroundMode == NowPlayingBackgroundMode.BLUR,
                onApply = { candidate ->
                    onApplyLyricsCandidate(candidate)
                    showLyricsSourcesSheet = false
                },
                onDismiss = { showLyricsSourcesSheet = false }
            )
        }

        if (showLyricsTranslateSheet && onSetLyricsTranslation != null) {
            LyricsTranslateDialog(
                enabled = uiState.appearance.lyricsTranslateEnabled,
                language = uiState.appearance.lyricsTranslateLanguage,
                status = lyricsTranslationStatus,
                onChange = onSetLyricsTranslation,
                onDismiss = { showLyricsTranslateSheet = false },
                albumArtUri = song.albumArtUri,
                useArtBackdrop = uiState.appearance.nowPlayingBackgroundMode == NowPlayingBackgroundMode.BLUR
            )
        }

        if (showPipelineOverlay) {
            PipelineSignalPathSheet(
                song = song,
                uiState = uiState,
                onDismiss = { onTogglePipeline(false) },
                modifier = Modifier.fillMaxSize(),
                windowBlur = false // this screen already blurs itself
            )
        }
    }
}
}

internal data class TransportIconSet(
    val prev: androidx.compose.ui.graphics.vector.ImageVector,
    val play: androidx.compose.ui.graphics.vector.ImageVector,
    val pause: androidx.compose.ui.graphics.vector.ImageVector,
    val next: androidx.compose.ui.graphics.vector.ImageVector
)

internal fun transportIcons(): TransportIconSet = TransportIconSet(
    Icons.Filled.SkipPrevious, Icons.Filled.PlayArrow, Icons.Filled.Pause, Icons.Filled.SkipNext
)

@Composable
fun AudioQualityBadge(
    song: Song,
    uiState: com.beatraxus.app.model.PlayerUiState,
    onClick: () -> Unit,
    onLongPress: () -> Unit
) {
    // Lossless audio check result drives only the badge ICON colour (the text keeps its normal colour):
    // real = gold, doubtful = bronze, fake = silver. Unchecked songs keep the normal colours.
    val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    androidx.compose.runtime.LaunchedEffect(Unit) {
        com.beatraxus.app.features.LosslessCheckRunner.ensureLoaded(appContext)
    }
    val checkVerdicts by com.beatraxus.app.features.LosslessCheckRunner.verdicts.collectAsState()
    val verdict = checkVerdicts.verdictOf(song)

    val format = song.format.lowercase()
    val bitDepth = song.bitDepth
    val sampleRate = song.sampleRateHz
    val bitrate = song.bitrate

    val durationMin = song.durationMs / 60000.0
    val sizeMb = song.fileSizeBytes / (1024.0 * 1024.0)
    val isLikelyLossyM4A = (format == "m4a" || format == "mp4" || format == "aac") &&
            ((durationMin > 0 && (sizeMb / durationMin) < 2.3) || (bitrate > 0 && bitrate < 400000))

    val isALAC = format.contains("alac") || ((format == "m4a" || format == "mp4") && !isLikelyLossyM4A)
    val isLosslessFormat = format.contains("flac") || isALAC || format.contains("wav") || format.contains("dsd") || format.contains("aiff") || format.contains("dts") || format.contains("ac3")
    val isHiRes = (bitDepth >= 24 || sampleRate > 48000) && isLosslessFormat

    val primaryColor = when {
        isHiRes -> Color(0xFFFFD54F)       // Premium Gold
        isLosslessFormat -> Color(0xFF4FC3F7) // Premium Cyan
        else -> Color(0xFFE0E0E0)          // Silver
    }

    val secondaryColor = when {
        isHiRes -> Color(0xFFFF8F00)
        isLosslessFormat -> Color(0xFF00ACC1)
        else -> Color(0xFF757575)
    }

    val label = when {
        isHiRes -> "HIRES LOSSLESS"
        isLosslessFormat -> "LOSSLESS"
        else -> "${format.uppercase(Locale.US)} QUALITY"
    }

    val icon = if (isHiRes) Icons.Rounded.Diamond else Icons.Rounded.HighQuality
    // Only lossless-format files have a verdict, so lossy songs always keep the normal icon colour.
    val iconTint: Color? = if (!isLosslessFormat) null else when (verdict) {
        com.beatraxus.app.features.LosslessVerdict.REAL -> Color(0xFFFFD54F)    // Gold
        com.beatraxus.app.features.LosslessVerdict.DOUBTFUL -> Color(0xFFCD7F32) // Bronze
        com.beatraxus.app.features.LosslessVerdict.FAKE -> Color(0xFFC0C6CC)     // Silver
        else -> null
    }

    when (uiState.appearance.qualityBadgeStyle) {
        QualityBadgeStyle.NONE -> {}
        QualityBadgeStyle.MINIMAL_OUTLINE -> QualityBadgeMinimalOutline(
            primaryColor, label, icon, onClick, onLongPress, iconTint
        )
        QualityBadgeStyle.GLASSMORPHIC -> QualityBadgeGlassmorphic(
            primaryColor, secondaryColor, label, icon, onClick, onLongPress, iconTint
        )
        QualityBadgeStyle.NEON_PULSE -> QualityBadgeNeonPulse(
            primaryColor, secondaryColor, label, icon, onClick, onLongPress, iconTint
        )
        QualityBadgeStyle.GOLDEN_SHIMMER -> QualityBadgeGoldenShimmer(
            primaryColor, secondaryColor, label, icon, onClick, onLongPress, iconTint
        )
    }
}


/**
 * Settings preview of a badge style: the real badge with sample Hi-Res text, not clickable.
 * [QualityBadgeStyle.NONE] shows a muted "No badge" note instead.
 */
@Composable
internal fun QualityBadgeSample(style: QualityBadgeStyle) {
    val primaryColor = Color(0xFFFFD54F)
    val secondaryColor = Color(0xFFFF8F00)
    val label = "HIRES LOSSLESS"
    val icon = Icons.Rounded.Diamond
    val noClick: () -> Unit = {}
    when (style) {
        QualityBadgeStyle.NONE -> Text(
            text = "No badge",
            color = Color.White.copy(alpha = 0.45f),
            fontSize = 13.sp
        )
        QualityBadgeStyle.MINIMAL_OUTLINE -> QualityBadgeMinimalOutline(
            primaryColor, label, icon, noClick, noClick
        )
        QualityBadgeStyle.GLASSMORPHIC -> QualityBadgeGlassmorphic(
            primaryColor, secondaryColor, label, icon, noClick, noClick
        )
        QualityBadgeStyle.NEON_PULSE -> QualityBadgeNeonPulse(
            primaryColor, secondaryColor, label, icon, noClick, noClick
        )
        QualityBadgeStyle.GOLDEN_SHIMMER -> QualityBadgeGoldenShimmer(
            primaryColor, secondaryColor, label, icon, noClick, noClick
        )
    }
}

/**
 * Press handling for the quality badge. The clickable is clipped to the badge's own shape and has
 * no indication, so a long press never paints the square dark ripple/shade over the curved badge.
 */
@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.badgePressable(
    shape: androidx.compose.ui.graphics.Shape,
    onClick: () -> Unit,
    onLongPress: () -> Unit
): Modifier = composed {
    this
        .clip(shape)
        .combinedClickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onClick,
            onLongClick = onLongPress
        )
}

/** The original badge style: gradient border, shimmer sweep, animated glow shadow. */
@Composable
private fun QualityBadgeGoldenShimmer(
    primaryColor: Color,
    secondaryColor: Color,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    iconTint: Color? = null
) {
    val infiniteTransition = rememberInfiniteTransition(label = "premiumBadge")
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow"
    )

    val shimmerTranslate by infiniteTransition.animateFloat(
        initialValue = -300f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer"
    )

    Surface(
        modifier = Modifier
            .shadow(
                elevation = 26.dp,
                shape = RoundedCornerShape(BxRadius.Lg),
                ambientColor = primaryColor.copy(alpha = glowAlpha * 0.55f),
                spotColor = primaryColor.copy(alpha = glowAlpha * 0.75f)
            )
            .badgePressable(RoundedCornerShape(BxRadius.Lg), onClick, onLongPress),
        shape = RoundedCornerShape(BxRadius.Lg),
        color = Color(0xCC0A0A0F),
        border = BorderStroke(
            1.4.dp,
            Brush.linearGradient(
                colors = listOf(
                    primaryColor.copy(alpha = 0.95f),
                    secondaryColor.copy(alpha = 0.75f),
                    Color.White.copy(alpha = 0.35f)
                )
            )
        )
    ) {
        Box(
            modifier = Modifier
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.08f),
                            Color.Transparent,
                            primaryColor.copy(alpha = 0.08f)
                        )
                    )
                )
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = 0.22f),
                                Color.Transparent
                            ),
                            start = Offset(shimmerTranslate - 180f, 0f),
                            end = Offset(shimmerTranslate, size.height)
                        )
                    )
                }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint ?: primaryColor,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer {
                            shadowElevation = 18f
                            spotShadowColor = primaryColor
                        }
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.5.sp
                    ),
                    color = primaryColor
                )
            }
        }
    }
}

/** A flat, quiet pill: thin outline, no shimmer, no glow — for users who find the gold style too loud. */
@Composable
private fun QualityBadgeMinimalOutline(
    primaryColor: Color,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    iconTint: Color? = null
) {
    Surface(
        modifier = Modifier.badgePressable(RoundedCornerShape(BxRadius.Md), onClick, onLongPress),
        shape = RoundedCornerShape(BxRadius.Md),
        color = Color.Transparent,
        border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.6f))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint ?: primaryColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp
                ),
                color = primaryColor.copy(alpha = 0.9f)
            )
        }
    }
}

/** Frosted glass pill: blurred translucent backdrop, soft border, static (no shimmer/glow animation). */
@Composable
private fun QualityBadgeGlassmorphic(
    primaryColor: Color,
    secondaryColor: Color,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    iconTint: Color? = null
) {
    Surface(
        modifier = Modifier
            .badgePressable(RoundedCornerShape(BxRadius.Lg), onClick, onLongPress),
        shape = RoundedCornerShape(BxRadius.Lg),
        color = Color.White.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
    ) {
        Box(
            modifier = Modifier
                .blur(18.dp)
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            primaryColor.copy(alpha = 0.18f),
                            secondaryColor.copy(alpha = 0.1f)
                        )
                    )
                )
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint ?: primaryColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.2.sp
                ),
                color = Color.White.copy(alpha = 0.92f)
            )
        }
    }
}

/** Bold flat fill with a pulsing glow ring — no shimmer sweep, just a steady heartbeat-like pulse. */
@Composable
private fun QualityBadgeNeonPulse(
    primaryColor: Color,
    secondaryColor: Color,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    iconTint: Color? = null
) {
    val infiniteTransition = rememberInfiniteTransition(label = "neonPulseBadge")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.5f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Surface(
        modifier = Modifier
            .shadow(
                elevation = (18 * pulse).dp,
                shape = RoundedCornerShape(BxRadius.Md),
                ambientColor = primaryColor.copy(alpha = pulse),
                spotColor = secondaryColor.copy(alpha = pulse)
            )
            .badgePressable(RoundedCornerShape(BxRadius.Md), onClick, onLongPress),
        shape = RoundedCornerShape(BxRadius.Md),
        color = primaryColor.copy(alpha = 0.16f),
        border = BorderStroke(1.6.dp, primaryColor.copy(alpha = pulse))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint ?: primaryColor,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.5.sp
                ),
                color = primaryColor
            )
        }
    }
}

@Composable
fun AudioPipelineOverlay(
    song: Song,
    uiState: com.beatraxus.app.model.PlayerUiState,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    PipelineSignalPathSheet(
        song = song,
        uiState = uiState,
        onDismiss = onDismiss,
        modifier = modifier
    )
}

/** Position of [p] around [center] as 0..1, starting at 12 o'clock and running clockwise. */
private fun ringFraction(p: androidx.compose.ui.geometry.Offset, center: androidx.compose.ui.geometry.Offset): Float {
    val degrees = Math.toDegrees(kotlin.math.atan2((p.y - center.y).toDouble(), (p.x - center.x).toDouble())).toFloat()
    return (((degrees + 90f) % 360f + 360f) % 360f) / 360f
}

/**
 * Full-screen lyrics: song progress drawn as a ring around the play button. Press and drag along the ring, or tap it,
 * to scrub; the song seeks when the finger lifts. Only the band outside the play button reacts, so the button in the
 * middle keeps its own tap.
 */
@Composable
private fun LyricsProgressRing(
    progressMs: () -> Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    expand: Float
) {
    val haptic = LocalHapticFeedback.current
    val latestDuration by rememberUpdatedState(durationMs)
    val latestOnSeek by rememberUpdatedState(onSeek)
    // Where the finger is while scrubbing, and the spot just seeked to until the player has caught up with it.
    var scrubFraction by remember { mutableStateOf<Float?>(null) }
    var settleFraction by remember { mutableStateOf<Float?>(null) }

    LaunchedEffect(settleFraction) {
        if (settleFraction != null) {
            delay(800)
            settleFraction = null
        }
    }
    // A new song starts from its own progress, not from a leftover scrub position.
    LaunchedEffect(durationMs) {
        scrubFraction = null
        settleFraction = null
    }

    val interactive = expand > 0.95f && durationMs > 0

    Box(Modifier.size(68.dp), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(interactive) {
                    if (!interactive) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
                        // Inside the play button (radius 28dp) is the button's own touch area.
                        if ((down.position - center).getDistance() < 29.dp.toPx()) return@awaitEachGesture
                        down.consume()
                        var last = ringFraction(down.position, center)
                        scrubFraction = last
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        drag(down.id) { change ->
                            change.consume()
                            val raw = ringFraction(change.position, center)
                            // Crossing 12 o'clock sticks to the start or end instead of jumping across the song.
                            last = when {
                                last > 0.75f && raw < 0.25f -> 1f
                                last < 0.25f && raw > 0.75f -> 0f
                                else -> raw
                            }
                            scrubFraction = last
                        }
                        val target = last
                        scrubFraction = null
                        settleFraction = target
                        latestOnSeek((target * latestDuration).toLong())
                    }
                }
        ) {
            val scrubbing = scrubFraction != null
            val fraction = scrubFraction ?: settleFraction
                ?: if (durationMs > 0) (progressMs().toFloat() / durationMs).coerceIn(0f, 1f) else 0f
            val baseStroke = 2.5.dp.toPx()
            val stroke = if (scrubbing) 4.5.dp.toPx() else baseStroke
            // The ring's radius stays fixed; only its thickness grows while scrubbing.
            val inset = baseStroke / 2
            val arcSize = androidx.compose.ui.geometry.Size(size.width - baseStroke, size.height - baseStroke)
            val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
            drawArc(
                Color.White.copy(alpha = 0.16f * expand), 0f, 360f, false, topLeft, arcSize,
                style = androidx.compose.ui.graphics.drawscope.Stroke(stroke)
            )
            drawArc(
                Color.White.copy(alpha = expand), -90f, 360f * fraction, false, topLeft, arcSize,
                style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            )
            if (scrubbing) {
                val radius = arcSize.width / 2f
                val angle = Math.toRadians((-90f + 360f * fraction).toDouble())
                drawCircle(
                    Color.White,
                    radius = 6.dp.toPx(),
                    center = androidx.compose.ui.geometry.Offset(
                        size.width / 2f + radius * kotlin.math.cos(angle).toFloat(),
                        size.height / 2f + radius * kotlin.math.sin(angle).toFloat()
                    )
                )
            }
        }
        // Time of the spot being scrubbed to, floating above the ring.
        scrubFraction?.let { s ->
            Text(
                text = fmtTime((s * durationMs).toLong()),
                color = Color.White,
                fontSize = 12.sp,
                modifier = Modifier
                    .offset(y = (-52).dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
private fun LyricsProgressSeekBar(
    progressMs: () -> Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    songId: String,
    uiState: com.beatraxus.app.model.PlayerUiState,
    dominantColor: Color,
    isPlaying: Boolean = false
) {
    val progress = if (durationMs > 0) {
        (progressMs().toFloat() / durationMs).coerceIn(0f, 1f)
    } else 0f

    val seekHeight by animateDpAsState(
        targetValue = 40.dp,
        animationSpec = tween(600),
        label = "seekHeight"
    )

    AppSeekBar(
        style = uiState.appearance.seekbarStyle,
        progress = progress,
        onProgressChange = { },
        onProgressFinished = {
            onSeek((it * durationMs).toLong())
        },
        modifier = Modifier
            .fillMaxWidth()
            .height(24.dp),
        activeColor = Color.White,
        inactiveColor = Color.White.copy(0.2f),
        seed = songId.hashCode(),
        dominantColor = dominantColor,
        durationMs = durationMs,
        chapters = uiState.chapters,
        lyrics = uiState.lyrics,
        loudnessData = uiState.loudnessData,
        spectrumData = uiState.spectrumData,
        isPlaying = isPlaying
    )
}

@Composable
private fun MainProgressSeekBar(
    progressMs: () -> Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    songId: String,
    showLyrics: Boolean,
    uiState: com.beatraxus.app.model.PlayerUiState,
    dominantColor: Color,
    isPlaying: Boolean = false
) {
    val progress = if (durationMs > 0) {
        (progressMs().toFloat() / durationMs).coerceIn(0f, 1f)
    } else 0f

    val seekHeight by animateDpAsState(
        targetValue = if (showLyrics) 40.dp else 44.dp,
        animationSpec = tween(600),
        label = "bigSeekHeight"
    )

    Column {
        Spacer(Modifier.height(18.dp))
        AppSeekBar(
            style = uiState.appearance.seekbarStyle,
            progress = progress,
            onProgressChange = { },
            onProgressFinished = {
                onSeek((it * durationMs).toLong())
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(seekHeight),
            activeColor = Color.White,
            inactiveColor = Color.White.copy(0.2f),
            seed = songId.hashCode(),
            dominantColor = dominantColor,
            durationMs = durationMs,
            chapters = uiState.chapters,
            lyrics = uiState.lyrics,
            loudnessData = uiState.loudnessData,
            spectrumData = uiState.spectrumData,
            isPlaying = isPlaying
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun PlaybackTimerText(progressMs: () -> Long, isLeading: Boolean) {
    Text(
        text = fmtTime(progressMs()),
        color = Color.White.copy(0.5f),
        fontSize = 12.sp,
        modifier = Modifier.width(45.dp),
        textAlign = if (isLeading) TextAlign.Start else TextAlign.End
    )
}

@Composable
fun TechnicalInfo(song: Song, uiState: com.beatraxus.app.model.PlayerUiState) {
    val rawFormat = song.format.lowercase()
    val bitDepth = when {
        rawFormat.contains("24") -> 24
        rawFormat.contains("16") -> 16
        song.bitDepth > 0 -> song.bitDepth
        else -> 16
    }
    val sampleRate = song.sampleRateHz
    val bitrate = song.bitrate

    val khz = String.format(Locale.US, "%.1f", sampleRate / 1000.0).removeSuffix(".0")

    val accurateBitrate = if (bitrate > 0) {
        bitrate.toLong()
    } else if (song.durationMs > 0) {
        (song.fileSizeBytes * 8 * 1000) / song.durationMs
    } else 0L
    val kbps = accurateBitrate / 1000

    Surface(
        shape = RoundedCornerShape(BxRadius.Md),
        color = Color.White.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, Brush.verticalGradient(listOf(Color.White.copy(0.2f), Color.Transparent)))
    ) {
        val info = buildString {
            if (song.isCloud()) {
                // 16BIT | 96KHZ | FLAC | GDRIVE/TELEGRAM
                append("${bitDepth}BIT | ")
                append("${khz}KHZ | ")
                append("${rawFormat.uppercase(Locale.US)} | ")
                append(song.source.name)
            } else {
                // 16BIT | 1566KBPS | 96KHZ | ALAC
                append("${bitDepth}BIT | ")
                if (kbps > 0) {
                    append("${kbps}KBPS | ")
                }
                append("${khz}KHZ")

                val durationMin = song.durationMs / 60000.0
                val sizeMb = song.fileSizeBytes / (1024.0 * 1024.0)
                val isLikelyLossyM4A = (rawFormat == "m4a" || rawFormat == "mp4" || rawFormat == "aac") &&
                        ((durationMin > 0 && (sizeMb / durationMin) < 2.3) || (bitrate > 0 && bitrate < 400000))

                val displayFormat = when {
                    rawFormat.contains("alac") || ((rawFormat == "m4a" || rawFormat == "mp4") && !isLikelyLossyM4A) -> "ALAC"
                    rawFormat.contains("dts") -> "DTS"
                    rawFormat.contains("eac3") -> "EAC3"
                    rawFormat.contains("ac3") -> "AC3"
                    else -> rawFormat.uppercase(Locale.US)
                }
                append(" | $displayFormat")
            }
        }
        Text(
            text = info,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp
            ),
            color = Color.White.copy(alpha = 0.7f)
        )
    }
}

@Composable
fun QueueView(
    currentSong: Song,
    previousSongs: List<Song>,
    upcomingSongs: List<Song>,
    onRemoveFromQueue: (String) -> Unit,
    onMove: (Int, Int) -> Unit,
    onPlayFromQueue: (String) -> Unit,
    onClose: () -> Unit,
    dominantColor: Color,
    // Full Cover Art only: art-derived palette -> glass cards on the colour mesh. Null = classic look.
    coverPalette: State<CoverPalette>? = null
) {
    val context = LocalContext.current

    val animatedDominantColor by animateColorAsState(
        targetValue = dominantColor,
        animationSpec = tween(500),
        label = "dominantColor"
    )

    val palette = coverPalette?.value
    val glass = palette != null
    val headerColor = palette?.accent ?: animatedDominantColor

    val isLight = if (glass) {
        false // palette colours are graded for white text
    } else remember(animatedDominantColor) {
        val luminance = 0.299 * animatedDominantColor.red + 0.587 * animatedDominantColor.green + 0.114 * animatedDominantColor.blue
        luminance > 0.5
    }
    val textColor = if (isLight) Color.Black else Color.White
    val subTextColor = if (isLight) Color.Black.copy(0.7f) else Color.White.copy(0.7f)

    Column(modifier = Modifier.fillMaxSize()) {
        val lazyListState = rememberLazyListState()
        
        // Auto-scroll to Now Playing when queue is opened
        LaunchedEffect(Unit) {
            val nowPlayingIndex = if (previousSongs.isNotEmpty()) previousSongs.size + 1 else 0
            lazyListState.scrollToItem(nowPlayingIndex)
        }

        val nextUpHeaderIndex = (if (previousSongs.isNotEmpty()) previousSongs.size + 1 else 0) + 1 // +1 for Now Playing
        val firstNextUpIndex = nextUpHeaderIndex + 1

        val reorderableState = rememberReorderableLazyListState(lazyListState) { from, to ->
            if (from.index >= firstNextUpIndex && to.index >= firstNextUpIndex) {
                val fromRelativeIndex = from.index - firstNextUpIndex
                val toRelativeIndex = to.index - firstNextUpIndex
                onMove(fromRelativeIndex, toRelativeIndex)
            }
        }

        // We use a single LazyColumn for the whole queue
        LazyColumn(
            state = lazyListState,
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 120.dp)
        ) {
            // Previous Songs Section
            if (previousSongs.isNotEmpty()) {
                item {
                    SectionHeader("PREVIOUSLY PLAYED", previousSongs.size, headerColor)
                }
                items(previousSongs, key = { "prev_${it.id}" }) { song ->
                    SongQueueItem(
                        song = song,
                        isCurrent = false,
                        isPrevious = true,
                        animatedDominantColor = animatedDominantColor,
                        onPlay = { onPlayFromQueue(song.id) },
                        onRemove = { onRemoveFromQueue(song.id) },
                        glass = glass
                    )
                }
            }

            // Enhanced Now Playing Card in Queue
            item(key = "now_playing_item") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp)
                        .shadow(12.dp, RoundedCornerShape(BxRadius.Lg))
                        .clickable { onClose() },
                    shape = RoundedCornerShape(BxRadius.Lg),
                    color = if (palette != null) palette.c1.copy(alpha = 0.82f) else animatedDominantColor.copy(alpha = 0.9f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = if (isLight) 0.1f else 0.2f))
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        // Subtle gradient overlay for depth
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.White.copy(alpha = 0.15f), Color.Transparent)
                                    )
                                )
                        )

                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(60.dp)
                                    .shadow(8.dp, RoundedCornerShape(BxRadius.Md))
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(LocalContext.current)
                                        .data(currentSong.albumArtUri)
                                        .error(ImageUtils.getDefaultAlbumArtRes())
                                        .fallback(ImageUtils.getDefaultAlbumArtRes())
                                        .diskCachePolicy(CachePolicy.ENABLED)
                                        .memoryCachePolicy(CachePolicy.ENABLED)
                                        .build(),
                                    contentDescription = null,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(BxRadius.Md)),
                                    contentScale = ContentScale.Crop
                                )
                            }
                            Spacer(Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Rounded.GraphicEq,
                                        null,
                                        tint = textColor.copy(alpha = 0.8f),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "NOW PLAYING",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.2.sp
                                        ),
                                        color = subTextColor
                                    )
                                }
                                Text(
                                    currentSong.title,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                    color = textColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    currentSong.artist,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    color = subTextColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                Icons.Rounded.KeyboardArrowUp,
                                null,
                                tint = textColor.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
            }

            // Next Up Section
            if (upcomingSongs.isNotEmpty()) {
                item {
                    SectionHeader("NEXT UP", upcomingSongs.size, headerColor)
                }
                items(upcomingSongs, key = { it.id }) { song ->
                    ReorderableItem(reorderableState, key = song.id) { isDragging ->
                        val elevation by animateDpAsState(if (isDragging) 12.dp else 0.dp)

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPlayFromQueue(song.id) },
                            shape = RoundedCornerShape(BxRadius.Lg),
                            color = if (isDragging)
                                (palette?.c1 ?: animatedDominantColor).copy(alpha = 0.4f)
                            else
                                Color.White.copy(alpha = if (glass) 0.09f else 0.05f),
                            border = BorderStroke(
                                1.dp,
                                if (isDragging) Color.White.copy(alpha = 0.3f) else Color.White.copy(alpha = if (glass) 0.08f else 0.03f)
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.DragHandle,
                                    null,
                                    tint = Color.White.copy(alpha = 0.2f),
                                    modifier = Modifier.draggableHandle()
                                )
                                Spacer(Modifier.width(12.dp))
                                Box(modifier = Modifier.size(52.dp)) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(LocalContext.current)
                                            .data(song.albumArtUri)
                                            .error(ImageUtils.getDefaultAlbumArtRes())
                                            .fallback(ImageUtils.getDefaultAlbumArtRes())
                                            .diskCachePolicy(CachePolicy.ENABLED)
                                            .memoryCachePolicy(CachePolicy.ENABLED)
                                            .build(),
                                        contentDescription = null,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(BxRadius.Sm)),
                                        contentScale = ContentScale.Crop
                                    )
                                }
                                Spacer(Modifier.width(16.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        song.title,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        song.artist,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                        color = Color.White.copy(alpha = 0.5f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onRemoveFromQueue(song.id) },
                                    modifier = Modifier.alpha(0.6f)
                                ) {
                                    Icon(Icons.Rounded.RemoveCircleOutline, null, tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
            } else if (previousSongs.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(200.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.AutoMirrored.Rounded.QueueMusic,
                                null,
                                tint = Color.White.copy(alpha = 0.1f),
                                modifier = Modifier.size(80.dp)
                            )
                            Spacer(Modifier.height(16.dp))
                            Text(
                                "Queue is empty",
                                color = Color.White.copy(alpha = 0.3f),
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, count: Int, color: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            color = color.copy(alpha = 0.15f),
            shape = RoundedCornerShape(BxRadius.Md),
            border = BorderStroke(1.dp, color.copy(alpha = 0.25f))
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Icon(
                    if (title.contains("NEXT")) Icons.AutoMirrored.Rounded.PlaylistPlay else Icons.Rounded.History,
                    null,
                    tint = Color.White.copy(0.9f),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    title,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.sp
                    ),
                    color = Color.White
                )
            }
        }

        Text(
            "$count SONGS",
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp
            ),
            color = Color.White.copy(alpha = 0.5f),
            modifier = Modifier.padding(end = 4.dp)
        )
    }
}

@Composable
private fun SongQueueItem(
    song: Song,
    isCurrent: Boolean,
    isPrevious: Boolean,
    animatedDominantColor: Color,
    onPlay: () -> Unit,
    onRemove: () -> Unit,
    glass: Boolean = false
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onPlay() },
        shape = RoundedCornerShape(BxRadius.Lg),
        color = if (isPrevious) Color.White.copy(alpha = if (glass) 0.05f else 0.02f)
        else Color.White.copy(alpha = if (glass) 0.09f else 0.05f),
        border = BorderStroke(
            1.dp,
            if (isPrevious) Color.White.copy(alpha = if (glass) 0.04f else 0.01f)
            else Color.White.copy(alpha = if (glass) 0.08f else 0.03f)
        )
    ) {
        Row(
            modifier = Modifier.padding(12.dp).alpha(if (isPrevious) 0.6f else 1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(52.dp)) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(song.albumArtUri)
                        .error(ImageUtils.getDefaultAlbumArtRes())
                        .fallback(ImageUtils.getDefaultAlbumArtRes())
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .build(),
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(BxRadius.Sm)),
                    contentScale = ContentScale.Crop
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    song.title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    song.artist,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = Color.White.copy(alpha = 0.5f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.alpha(0.6f)
            ) {
                Icon(Icons.Rounded.RemoveCircleOutline, null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/**
 * Full Cover Art cover layer.
 *
 * The cover sits at the top, full width, and its lower edge fades out (alpha mask) so it melts into
 * whatever Now Playing background is behind it (the same one used when Full Cover Art is off).
 *
 * When [isBlurred] is true (sleep timer, song info ...) the cover is softly blurred and dimmed.
 * When [strongBlur] is true (lyrics, queue) it is blurred and dimmed much more.
 *
 * The whole cover is what animates when the song changes, using the Album Art Animation setting
 * ([transform]); Slide follows [direction] (+1 next, -1 previous).
 */
@Composable
private fun FullCoverArtBackground(
    artUri: Any?,
    songKey: Any?,
    audioUri: android.net.Uri? = null,
    hdCover: Boolean = true,
    isBlurred: Boolean = false,
    strongBlur: Boolean = false,
    transform: AlbumArtTransform = AlbumArtTransform.SOFT_FADE,
    direction: Int = 1,
    /** Window-Y where the cover should end (bottom of the quality badge); 0 = use the default height. */
    artBottomWindowPx: Float = 0f,
    /** Bounds (in root) of the full-width cover box, or null when it is not shown (lyrics / queue). Used as the landing spot of the mini-bar cover flight. */
    onCoverBounds: (androidx.compose.ui.geometry.Rect?) -> Unit = {},
    /** True while the flying copy of the cover is on screen; the real cover layer is hidden meanwhile. */
    artHidden: () -> Boolean = { false }
) {
    var backgroundTopWindowPx by remember { mutableStateOf(Float.NaN) }
    var coverBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    LaunchedEffect(coverBounds, strongBlur) { onCoverBounds(if (strongBlur) null else coverBounds) }
    DisposableEffect(Unit) { onDispose { onCoverBounds(null) } }
    val blurFadeMs = if (strongBlur || isBlurred) 350 else 600
    val blurRadius by animateDpAsState(
        targetValue = when {
            strongBlur -> 80.dp
            isBlurred -> 32.dp
            else -> 0.dp
        },
        animationSpec = tween(blurFadeMs),
        label = "fullCoverBlurRadius"
    )
    val blurDim by animateFloatAsState(
        targetValue = when {
            strongBlur -> 0.34f
            isBlurred -> 0.24f
            else -> 0f
        },
        animationSpec = tween(blurFadeMs),
        label = "fullCoverBlurDim"
    )

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { backgroundTopWindowPx = it.positionInWindow().y }
    ) {
        // Roughly square-plus box. The cover is fitted to the full width inside it (nothing is cut at
        // the sides); whatever the cover does not reach is filled by a blurred copy of itself.
        val legacyHeight = (maxWidth * 1.16f).coerceAtMost(maxHeight * 0.58f)
        // With the quality badge on screen the box ends exactly at the badge, so the cover touches it.
        val anchoredPx = artBottomWindowPx - backgroundTopWindowPx
        // With the quality badge on screen the cover box ends at the badge, so there is no empty band.
        val reachBadge = artBottomWindowPx > 0f && !backgroundTopWindowPx.isNaN() && anchoredPx > 0f
        val artHeight = if (reachBadge) {
            with(LocalDensity.current) { anchoredPx.toDp() }.coerceIn(maxHeight * 0.35f, maxHeight * 0.85f)
        } else legacyHeight

        // Lyrics / queue: the (blurred) sharp cover layer steps aside so the whole screen is the same
        // single blurred backdrop + one even dim: no top / bottom difference.
        val coverLayerAlpha by animateFloatAsState(
            targetValue = if (strongBlur) 0f else 1f,
            animationSpec = tween(350),
            label = "fullCoverLayerAlpha"
        )
        // The cover on show only changes once the next one is READY (aspect known, HD resolved, picture decoded). Switching
        // at once started the song-change animation over an empty box and the picture popped in a moment later (the
        // "late album art"). While it prepares, the old cover stays; a hidden copy of the next one, laid out exactly like the
        // final one, does the loading so the real layer finds everything in the caches and shows on its first frame.
        val wanted = Triple(songKey, artUri, audioUri)
        var onShow by remember { mutableStateOf(wanted) }
        // Counts song changes; decides which cover is drawn on top while they move.
        var showOrder by remember { mutableIntStateOf(0) }
        if (onShow != wanted) {
            key(wanted) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(artHeight)
                        .alpha(0f)
                ) {
                    FullCoverLayer(
                        uri = artUri,
                        songId = songKey,
                        audioUri = audioUri,
                        hdEnabled = hdCover,
                        isBlurred = isBlurred,
                        strongBlur = strongBlur,
                        blurRadius = blurRadius,
                        blurDim = blurDim,
                        reachBottom = reachBadge,
                        onReady = { if (onShow != wanted) { showOrder++; onShow = wanted } }
                    )
                }
                // A cover that never becomes ready (slow network art, decode failure) must not freeze the screen.
                LaunchedEffect(wanted) {
                    delay(FULL_COVER_READY_TIMEOUT_MS)
                    showOrder++
                    onShow = wanted
                }
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(artHeight)
                .onGloballyPositioned { c ->
                    coverBounds = if (c.isAttached) c.boundsInRoot() else null
                }
                .graphicsLayer { alpha = if (artHidden()) 0f else coverLayerAlpha }
        ) {
            AnimatedContent(
                targetState = onShow,
                transitionSpec = { albumArtContentTransform(transform, showOrder) },
                label = "fullCoverArt",
                modifier = Modifier.fillMaxSize()
            ) { (key, uri, audio) ->
                Box(Modifier.fillMaxSize().then(albumArtMotion(transform, direction))) {
                    FullCoverLayer(
                        uri = uri,
                        songId = key,
                        audioUri = audio,
                        hdEnabled = hdCover,
                        isBlurred = isBlurred,
                        strongBlur = strongBlur,
                        blurRadius = blurRadius,
                        blurDim = blurDim,
                        reachBottom = reachBadge
                    )
                }
            }
        }
        // One even dim over the WHOLE screen (cover area + blurred backdrop), not only the cover's half.
        if (blurDim > 0f) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = blurDim)))
        }
    }
}

/**
 * Size the framed cover is decoded at. With HD Cover it follows the screen width: at a fixed 600 px the sharpened
 * picture was shrunk again and then stretched over the art box, which lost most of the gain.
 */
private fun framedArtDecodePx(context: android.content.Context, hd: Boolean): Int =
    if (hd) context.resources.displayMetrics.widthPixels.coerceIn(600, 1600) else 600

/** The framed cover on screen. [order] counts song changes; [cacheKey] is its already loaded picture. */
private data class FramedArt(
    val songId: String,
    val uri: android.net.Uri?,
    val order: Int,
    val cacheKey: MemoryCache.Key?
)

/** Longest the framed cover waits for the next picture before switching anyway. */
private const val FRAMED_COVER_READY_TIMEOUT_MS = 600L

/** Longest the previous cover stays on screen while the next one prepares. */
private const val FULL_COVER_READY_TIMEOUT_MS = 600L

@Composable
internal fun UtilityItem(
    icon: ImageVector,
    label: String,
    isActive: Boolean,
    onClick: () -> Unit,
    iconSize: androidx.compose.ui.unit.Dp = 28.dp,
    // 1 = icon with label, 0 = icon only.
    labelFraction: Float = 1f,
    modifier: Modifier = Modifier
) {
    val tint = if (isActive) Color.White else Color.White.copy(alpha = 0.6f)
    // The item has a FIXED layout size and the icon / label never change their measured size while the screen
    // expands. Icon size, label fade and icon lift are all drawn with graphicsLayer, so nothing is re-measured or
    // rounded to whole pixels frame by frame (that integer rounding was what made the icons shake).
    Box(
        modifier = modifier
            .height(56.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier
                .size(UTILITY_ICON_LAYOUT_SIZE)
                .graphicsLayer {
                    val scale = iconSize.value / UTILITY_ICON_LAYOUT_SIZE.value
                    scaleX = scale
                    scaleY = scale
                    // Icon sits above the label while it is visible, and slides to the centre as the label fades.
                    translationY = -8.dp.toPx() * labelFraction
                }
        )
        if (labelFraction > 0.01f) Text(
            text = label,
            modifier = Modifier
                // Contributes its width (so a standalone item is as wide as its label) but zero height, so the
                // label never changes the item's vertical layout.
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    layout(placeable.width, 0) { placeable.place(0, 0) }
                }
                .graphicsLayer {
                    alpha = labelFraction
                    // Label centre sits 16dp below the item centre (text is ~12dp tall, placed from the centre down).
                    translationY = 10.dp.toPx()
                },
            // One line only; the label is just faded (never re-measured) while the screen expands.
            maxLines = 1,
            softWrap = false,
            overflow = androidx.compose.ui.text.style.TextOverflow.Clip,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium
            ),
            color = tint
        )
    }
}

private val UTILITY_ICON_LAYOUT_SIZE = 34.dp

private fun fmtTime(ms: Long): String {
    val s = ms / 1000; return "%d:%02d".format(s / 60, s % 60)
}

internal fun fmtSleepTime(seconds: Int): String {
    val m = seconds / 60
    val s = seconds % 60
    return if (m > 0) "%d:%02d".format(m, s) else "%ds".format(s)
}

// Removed old string-based Pipeline overlay builders

@OptIn(ExperimentalMaterial3Api::class)
/** Shared popup look: same panel opacity + dim level as Song Info / Signal Path popups. */
private const val POPUP_PANEL_ALPHA = 0.96f

@Composable
internal fun SleepTimerSheet(
    albumArtUri: Uri?,
    uiState: PlayerUiState,
    onSetTimer: (Int, Boolean, Int) -> Unit,
    onStopTimer: () -> Unit,
    onDismiss: () -> Unit,
    // Live radio has no tracks: hides "Play Count" and "Finish current track", duration only.
    liveStream: Boolean = false,
    // Full Cover Art only: art-derived colour mesh + accent for the sheet. Null = classic look.
    coverPalette: State<CoverPalette>? = null,
    // True as soon as the sheet starts to close, false again if it comes back (a swipe that is let go).
    onClosing: (Boolean) -> Unit = {}
) {
    val palette = coverPalette?.value
    val accent = palette?.accent ?: Color(0xFFFFB2AD)
    val onAccent = if (palette != null) bgTone(0xFF14110F) else bgTone(0xFF2C1817)
    val glassFill = if (palette != null) 0.09f else 0.04f
    val presets = listOf(0, 15, 30, 45, 60, 120, 180, 240) // in minutes
    var timerValue by remember { mutableFloatStateOf(0f) }
    var playCountValue by remember { mutableFloatStateOf(0f) }
    var endOfTrack by remember { mutableStateOf(uiState.sleepTimerFinishTrack) }
    var showCustomPicker by remember { mutableStateOf(false) }

    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true
    )
    val scope = rememberCoroutineScope()
    val currentOnClosing by rememberUpdatedState(onClosing)
    // Swipe down, tap outside and Back: the sheet's target turns Hidden when it starts to leave.
    LaunchedEffect(sheetState) {
        var opened = false
        snapshotFlow { sheetState.targetValue }.collect { target ->
            if (target != SheetValue.Hidden) {
                opened = true
                currentOnClosing(false)
            } else if (opened) {
                currentOnClosing(true)
            }
        }
    }
    // Buttons: slide the sheet down first, then apply the choice and remove it.
    fun closeSheet(action: () -> Unit = {}) {
        currentOnClosing(true)
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            action()
            onDismiss()
        }
    }

    val selectedMinutes = remember(timerValue) {
        val index = (timerValue * (presets.size - 1)).roundToInt()
        presets[index]
    }

    val selectedPlayCount = remember(playCountValue, liveStream) {
        if (liveStream) 0 else (playCountValue * 50).roundToInt()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        scrimColor = Color.Transparent, // NowPlayingScreen dims + blurs itself (animated)
        dragHandle = null
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 42.dp, topEnd = 42.dp))
                // Same panel look as the Lyrics Sources popup: solid dark card, glass edge, blurred art backdrop.
                .background(bgTone(0xFF0E0E14))
                .border(
                    BorderStroke(
                        1.dp,
                        Brush.verticalGradient(listOf(Color.White.copy(0.22f), Color.White.copy(0.04f)))
                    ),
                    RoundedCornerShape(topStart = 42.dp, topEnd = 42.dp)
                )
        ) {
            if (uiState.appearance.nowPlayingBackgroundMode == NowPlayingBackgroundMode.BLUR && albumArtUri != null) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(albumArtUri)
                        .size(200, 200)
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer { scaleX = 1.4f; scaleY = 1.4f }
                        .blur(60.dp)
                        .alpha(0.28f)
                )
            }

            Column(
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .padding(top = 16.dp, bottom = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Refined Drag handle
                Box(
                    modifier = Modifier
                        .size(40.dp, 4.dp)
                        .background(Color.White.copy(0.2f), CircleShape)
                )

                // Title Section with active state
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "Sleep Timer",
                        color = Color.White,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.5.sp
                        )
                    )

                    Spacer(Modifier.height(4.dp))

                    if (uiState.isSleepTimerActive) {
                        Surface(
                            color = accent.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(BxRadius.Sm),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.3f))
                        ) {
                            val remaining = uiState.sleepTimerRemainingSeconds
                            val h = remaining / 3600
                            val m = (remaining % 3600) / 60
                            val s = remaining % 60
                            val countdownText = if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)

                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(accent, CircleShape)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Ends in $countdownText",
                                    color = accent,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.sp
                                    )
                                )
                            }
                        }
                    } else {
                        Text(
                            "Set a timer to automatically stop playback",
                            color = Color.White.copy(alpha = 0.4f),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                // Enhanced Control Section
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White.copy(glassFill), RoundedCornerShape(BxRadius.Xl))
                        .border(1.dp, Color.White.copy(0.06f), RoundedCornerShape(BxRadius.Xl))
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    // Timer Slider
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Timer, null, tint = Color.White.copy(0.6f), modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Duration", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Text(
                                text = if (selectedMinutes == 0) "Off" else if (selectedMinutes >= 60) "${selectedMinutes/60}h ${if (selectedMinutes%60>0) "${selectedMinutes%60}m" else ""}" else "${selectedMinutes}m",
                                color = accent,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        PremiumSnappingSlider(
                            value = timerValue,
                            onValueChange = { timerValue = it },
                            steps = presets.size
                        )
                    }

                    // Play Count Slider
                    if (!liveStream) Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.MusicNote, null, tint = Color.White.copy(0.6f), modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Play Count", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Text(
                                text = if (selectedPlayCount == 0) "Off" else "$selectedPlayCount songs",
                                color = accent,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        PremiumSnappingSlider(
                            value = playCountValue,
                            onValueChange = { playCountValue = it },
                            steps = 51
                        )
                    }
                }

                // Switch and Buttons Section
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    // End of track switch
                    if (!liveStream) Surface(
                        onClick = { endOfTrack = !endOfTrack },
                        shape = RoundedCornerShape(BxRadius.Lg),
                        color = Color.White.copy(if (palette != null) 0.09f else 0.05f),
                        border = BorderStroke(1.dp, Color.White.copy(0.05f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    "Finish current track",
                                    color = Color.White.copy(0.9f),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Stop only after song finishes",
                                    color = Color.White.copy(0.4f),
                                    fontSize = 12.sp
                                )
                            }
                            PremiumSwitch(
                                checked = endOfTrack,
                                onCheckedChange = { endOfTrack = it }
                            )
                        }
                    }

                    // Action Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (uiState.isSleepTimerActive) {
                            Button(
                                onClick = {
                                    closeSheet { onStopTimer() }
                                },
                                modifier = Modifier.weight(1f).height(64.dp),
                                shape = RoundedCornerShape(BxRadius.Lg),
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(0.1f)),
                                border = BorderStroke(1.dp, Color.White.copy(0.1f))
                            ) {
                                Text("Stop Timer", color = Color.White.copy(0.9f), fontWeight = FontWeight.Bold)
                            }
                        }

                        Button(
                            onClick = {
                                if (selectedMinutes > 0 || selectedPlayCount > 0) {
                                    closeSheet { onSetTimer(selectedMinutes * 60, endOfTrack && !liveStream, selectedPlayCount) }
                                } else {
                                    showCustomPicker = true
                                }
                            },
                            modifier = Modifier.weight(if (uiState.isSleepTimerActive) 1.5f else 1f).height(64.dp),
                            shape = RoundedCornerShape(BxRadius.Lg),
                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 8.dp)
                        ) {
                            Text(
                                if (selectedMinutes == 0 && selectedPlayCount == 0) "Custom Time" else "Set Timer",
                                color = onAccent,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.sp
                            )
                        }

                        if (!uiState.isSleepTimerActive) {
                            IconButton(
                                onClick = { closeSheet() },
                                modifier = Modifier
                                    .size(64.dp)
                                    .background(Color.White.copy(0.05f), RoundedCornerShape(BxRadius.Lg))
                                    .border(1.dp, Color.White.copy(0.05f), RoundedCornerShape(BxRadius.Lg))
                            ) {
                                Icon(Icons.Rounded.Close, null, tint = Color.White.copy(0.6f))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCustomPicker) {
        CustomTimePickerDialog(
            onDismiss = { showCustomPicker = false },
            onConfirm = { seconds ->
                showCustomPicker = false
                closeSheet { onSetTimer(seconds, endOfTrack && !liveStream, 0) }
            }
        )
    }
}

@Composable
fun PremiumSnappingSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    steps: Int
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val horizontalPaddingPx = with(density) { 30.dp.toPx() }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .clip(RoundedCornerShape(BxRadius.Xl))
            .background(Color.White.copy(0.05f))
            .pointerInput(steps) {
                detectTapGestures { offset ->
                    val availableWidth = size.width - (horizontalPaddingPx * 2)
                    val raw = ((offset.x - horizontalPaddingPx) / availableWidth).coerceIn(0f, 1f)
                    val stepped = if (steps > 1) {
                        (raw * (steps - 1)).roundToInt() / (steps - 1).toFloat()
                    } else raw

                    if (stepped != value) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onValueChange(stepped)
                    }
                }
            }
            .pointerInput(steps) {
                detectDragGestures { change, _ ->
                    val availableWidth = size.width - (horizontalPaddingPx * 2)
                    val raw = ((change.position.x - horizontalPaddingPx) / availableWidth).coerceIn(0f, 1f)
                    val stepped = if (steps > 1) {
                        (raw * (steps - 1)).roundToInt() / (steps - 1).toFloat()
                    } else raw

                    if (stepped != value) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onValueChange(stepped)
                    }
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        val animatedValue by animateFloatAsState(
            targetValue = value,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "sliderProgress"
        )

        Canvas(modifier = Modifier.fillMaxSize()) {
            val availableWidth = size.width - (horizontalPaddingPx * 2)
            val thumbX = horizontalPaddingPx + (animatedValue * availableWidth)

            // Track Progress Fill
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color(0xFF4A2F2D), Color(0xFF6D4542))
                ),
                size = Size(thumbX, size.height)
            )

            // Draw Dots for steps if not too many
            if (steps in 2..12) {
                for (i in 0 until steps) {
                    val dotX = horizontalPaddingPx + i * (availableWidth / (steps - 1))
                    drawCircle(
                        color = Color.White.copy(0.2f),
                        radius = 2.dp.toPx(),
                        center = Offset(dotX, size.height / 2)
                    )
                }
            }

            // Thumb
            drawRoundRect(
                color = Color(0xFFFFB2AD),
                topLeft = Offset(thumbX - 3.dp.toPx(), 14.dp.toPx()),
                size = Size(6.dp.toPx(), size.height - 28.dp.toPx()),
                cornerRadius = CornerRadius(3.dp.toPx())
            )
        }
    }
}

@Composable
fun CustomTimePickerDialog(
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var hours by remember { mutableIntStateOf(0) }
    var minutes by remember { mutableIntStateOf(30) }
    var seconds by remember { mutableIntStateOf(0) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.85f)
                .wrapContentHeight(),
            shape = RoundedCornerShape(BxRadius.Xl),
            color = bgTone(0xFF1E1B1B),
            border = BorderStroke(1.dp, Color.White.copy(0.1f))
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                Text(
                    "Custom Duration",
                    color = Color.White,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TimeValuePicker("HH", hours) { hours = it.coerceIn(0, 23) }
                    Text(":", color = Color.White.copy(0.3f), fontSize = 32.sp, fontWeight = FontWeight.Light)
                    TimeValuePicker("MM", minutes) { minutes = it.coerceIn(0, 59) }
                    Text(":", color = Color.White.copy(0.3f), fontSize = 32.sp, fontWeight = FontWeight.Light)
                    TimeValuePicker("SS", seconds) { seconds = it.coerceIn(0, 59) }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).height(54.dp)
                    ) {
                        Text("Cancel", color = Color.White.copy(0.6f))
                    }
                    Button(
                        onClick = {
                            val totalSeconds = (hours * 3600) + (minutes * 60) + seconds
                            if (totalSeconds > 0) onConfirm(totalSeconds)
                        },
                        modifier = Modifier.weight(1.5f).height(54.dp),
                        shape = RoundedCornerShape(BxRadius.Lg),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFB2AD))
                    ) {
                        Text("Set Timer", color = bgTone(0xFF331D1B), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeValuePicker(label: String, value: Int, onValueChange: (Int) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = { onValueChange(value + 1) }) {
            Icon(Icons.Rounded.KeyboardArrowUp, null, tint = Color.White.copy(0.5f))
        }
        Column(
            modifier = Modifier
                .width(60.dp)
                .height(70.dp)
                .background(Color.White.copy(0.06f), RoundedCornerShape(BxRadius.Md)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "%02d".format(value),
                color = Color(0xFFFFB2AD),
                fontSize = 28.sp,
                fontWeight = FontWeight.Black
            )
            Text(label, color = Color.White.copy(0.3f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        IconButton(onClick = { onValueChange(value - 1) }) {
            Icon(Icons.Rounded.KeyboardArrowDown, null, tint = Color.White.copy(0.5f))
        }
    }
}


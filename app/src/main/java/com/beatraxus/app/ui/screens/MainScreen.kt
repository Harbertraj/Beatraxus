package com.beatraxus.app.ui.screens

import android.util.Log
import androidx.activity.compose.BackHandler
import com.beatraxus.app.utils.ImageUtils
import com.beatraxus.app.ui.components.AlbumArtOrDefault
import com.beatraxus.app.utils.HomeSectionKeys
import com.beatraxus.app.utils.HomePlaylistKeys
import com.beatraxus.app.utils.PlaylistTrack
import com.beatraxus.app.utils.buildHomePlaylists
import com.beatraxus.app.utils.byDecade
import com.beatraxus.app.utils.hiResVault
import com.beatraxus.app.utils.rediscover
import com.beatraxus.app.utils.GenreBucket
import com.beatraxus.app.engine.smart.LibraryGrouping
import com.beatraxus.app.engine.smart.smartProfile
import com.beatraxus.app.engine.smart.basicProfile
import androidx.compose.animation.*
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.animation.core.*
import kotlin.math.sqrt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.BorderStroke
import com.beatraxus.app.ui.components.DrawerPageSkeleton
import com.beatraxus.app.ui.components.PageSkeletonKind
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.launch
import android.graphics.Shader
import android.os.Build
import com.beatraxus.app.ui.utils.FastBlurTransformation
import com.beatraxus.app.ui.utils.RenderEffectHelper
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.Canvas
import com.beatraxus.app.ui.components.CastButton
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.zIndex
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import coil.compose.AsyncImage
import com.beatraxus.app.ui.components.LibraryDetailHeader
import com.beatraxus.app.ui.components.DetailSectionLabel
import com.beatraxus.app.ui.components.popularSongsOf
import com.beatraxus.app.ui.components.detailHeaderItemCount
import com.beatraxus.app.ui.components.detailSubtitle
import com.beatraxus.app.ui.screens.library.VideoListItem
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.beatraxus.app.model.*
import com.beatraxus.app.repository.RadioBrowserApi
import com.beatraxus.app.repository.RadioStationCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.beatraxus.app.ui.components.*
import com.beatraxus.app.ui.minimal.*
import com.beatraxus.app.ui.pro.isPro
import com.beatraxus.app.ui.pro.proHomeItems
import com.beatraxus.app.ui.vinyl.isVinyl
import com.beatraxus.app.ui.vinyl.vinylHomeItems
import com.beatraxus.app.ui.theme.*
import com.beatraxus.app.viewmodel.PlayerViewModel
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.SuccessResult
import android.graphics.drawable.BitmapDrawable
import androidx.compose.ui.semantics.Role
import coil.size.Precision
import java.util.Calendar
import com.beatraxus.app.ui.theme.appFontFamily
import com.beatraxus.app.ui.theme.Icon

@Composable
fun DefaultAlbumArt(modifier: Modifier = Modifier) {
    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val colors = when (hour) {
        in 5..11 -> listOf(Color(0xFF00F2FF).copy(0.15f), Color(0xFF0066FF).copy(0.05f))
        in 12..16 -> listOf(Color(0xFFFFD60A).copy(0.15f), Color(0xFFFF9F0A).copy(0.05f))
        in 17..20 -> listOf(Color(0xFFFF5E62).copy(0.15f), Color(0xFFB91D73).copy(0.05f))
        else -> listOf(Color(0xFF5E5CE6).copy(0.18f), bgTone(0xFF131B2A).copy(0.08f))
    }
    Box(
        modifier = modifier.background(Brush.linearGradient(colors)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(36.dp)
        )
    }
}

@Composable
fun MainBackground(
    albumArtUri: android.net.Uri?,
    blurEffect: RenderEffect?,
    appearance: AppearanceConfig,
    currentView: LibraryView,
    dominantColor: Color,
    playbackMode: com.beatraxus.app.model.PlaybackMode = com.beatraxus.app.model.PlaybackMode.AUDIO
) {
    val isHome = currentView == LibraryView.HOME
    val isVideoMode = playbackMode == com.beatraxus.app.model.PlaybackMode.VIDEO
    val showVideoBg = isVideoMode && isHome

    Crossfade(
        targetState = showVideoBg,
        animationSpec = tween(300),
        label = "mainBackgroundCrossfade"
    ) { inVideoBg ->
        if (inVideoBg) {
            // Unique Cinematic Background for Video Mode
            Box(Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    bgTone(0xFF000814),
                                    themeOr(
                                        Color(0xFF001D3D),
                                        androidx.compose.ui.graphics.lerp(ThemePalette.current.bgBase, ThemePalette.current.accent, 0.16f)
                                    ),
                                    bgTone(0xFF000814)
                                )
                            )
                        )
                )
                // Add some subtle animated or static cinematic elements
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val width = size.width
                    val height = size.height
                    
                    // Subtle top/bottom anamorphic shadows
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to Color.Black.copy(0.6f),
                            0.2f to Color.Transparent,
                            0.8f to Color.Transparent,
                            1f to Color.Black.copy(0.6f)
                        )
                    )
                    
                    // Dynamic accent glow
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(themeAccentOr(Color(0xFF00E5FF)).copy(0.08f), Color.Transparent),
                            center = Offset(width * 0.8f, height * 0.2f),
                            radius = width * 0.6f
                        ),
                        radius = width * 0.6f
                    )
                }
            }
        } else {
            val mode = if (isHome) appearance.homeBackgroundMode else appearance.mainBackgroundMode
            val solidIntensity = if (isHome) appearance.homeSolidColorIntensity else appearance.mainSolidColorIntensity
            val solidDarkness = if (isHome) appearance.homeSolidColorDarkness else appearance.mainSolidColorDarkness
            val blurIntensityValue = if (isHome) appearance.homeBlurIntensity else appearance.mainBlurIntensity
            val blurDarknessValue = if (isHome) appearance.homeBlurDarkness else appearance.mainBlurDarkness

            val effectiveBlurEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                remember(blurIntensityValue) {
                    RenderEffectHelper.createBlurEffect(blurIntensityValue, blurIntensityValue)
                }
            } else null

            Box(Modifier.fillMaxSize()) {
                when (mode) {
                    NowPlayingBackgroundMode.BLACK -> {
                        Box(Modifier.fillMaxSize().background(Color.Black))
                    }
                    NowPlayingBackgroundMode.SOLID -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(dominantColor.copy(alpha = solidIntensity))
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = solidDarkness))
                        )
                    }
                    NowPlayingBackgroundMode.BLUR -> {
                        AnimatedContent(
                            targetState = albumArtUri,
                            transitionSpec = {
                                fadeIn(tween(800)) togetherWith fadeOut(tween(800))
                            },
                            label = "mainBackgroundArt"
                        ) { artUri ->
                            if (artUri != null) {
                                Box(Modifier.fillMaxSize()) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(LocalContext.current)
                                            .data(artUri)
                                            .diskCachePolicy(CachePolicy.ENABLED)
                                            .memoryCachePolicy(CachePolicy.ENABLED)
                                            .apply {
                                                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                                                    transformations(FastBlurTransformation(blurIntensityValue))
                                                }
                                            }
                                            .build(),
                                        contentDescription = null,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer {
                                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                                    renderEffect = effectiveBlurEffect
                                                }
                                                alpha = 0.45f
                                            },
                                        contentScale = ContentScale.Crop,
                                    )
                                    Box(
                                        Modifier
                                            .fillMaxSize()
                                            .background(Color.Black.copy(alpha = blurDarknessValue))
                                    )
                                }
                            } else {
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .background(BgDeep)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

enum class MainSheetType {
    SORT, CAST, CLOUD, DENSITY
}

/**
 * A state read inside [content] recomposes only [content], not the caller. MainScreen is huge and Box is inline, so
 * without this every drawer flag flip recomposed the whole screen while the drawer was animating.
 */
@Composable
private fun RecomposeScope(content: @Composable () -> Unit) = content()

@Composable
private fun BoxScope.RecomposeScopeBox(content: @Composable BoxScope.() -> Unit) = content()

// The default threshold (0.01) snaps the last 1% of the slide into place, which shows as a small jump.
private fun drawerSpring(stiffness: Float) =
    spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = stiffness, visibilityThreshold = 0.001f)

// Closing is timed, not sprung: every layer of the page lands together, and there is no long spring tail where the
// last few pixels creep and the page looks stuck just short of full screen.
private const val DRAWER_CLOSE_MS = 400

private fun drawerCloseSpec(): AnimationSpec<Float> = tween(durationMillis = DRAWER_CLOSE_MS, easing = FastOutSlowInEasing)

private fun skeletonKindFor(view: LibraryView): PageSkeletonKind = when (view) {
    LibraryView.HOME -> PageSkeletonKind.HOME
    LibraryView.ALBUMS, LibraryView.ARTISTS, LibraryView.FOLDERS, LibraryView.YEARS,
    LibraryView.GENRES, LibraryView.PLAYLISTS -> PageSkeletonKind.GRID
    LibraryView.VIDEO_ALL, LibraryView.VIDEO_FOLDERS, LibraryView.VIDEO_FOLDER_DETAIL,
    LibraryView.VIDEO_RECENTLY_ADDED, LibraryView.VIDEO_RECENTLY_PLAYED, LibraryView.LIVE_TV -> PageSkeletonKind.VIDEO
    else -> PageSkeletonKind.LIST
}

/** The library switch the drawer is preparing; plain fields, so changing them never recomposes anything. */
private class DrawerPageSwap {
    var job: kotlinx.coroutines.Job? = null
    var preparing = false
}

/**
 * Like animateFloatAsState for the drawer, but [open] is never read during composition, so tapping the menu button
 * starts the animation without recomposing MainScreen first.
 */
@Composable
private fun animateDrawerFloat(open: () -> Boolean, spec: (Boolean) -> AnimationSpec<Float>): State<Float> {
    val value = remember { Animatable(if (androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation(open)) 1f else 0f) }
    LaunchedEffect(Unit) {
        // A new launch per change (not collectLatest) lets a reversed animation keep its velocity.
        snapshotFlow(open).collect { isOpen -> launch { value.animateTo(if (isOpen) 1f else 0f, spec(isOpen)) } }
    }
    return value.asState()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: PlayerViewModel,
    onNavigateToSettings: () -> Unit,
    onNavigateToDsp: () -> Unit,
    onNavigateToPlayTogether: () -> Unit = {},
    onNavigateToInspector: (String) -> Unit = {},
    onRequestPermissions: (onGranted: () -> Unit) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val progressMs by viewModel.progressMs.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val dominantColorsCache = remember { mutableStateMapOf<String, Color>() }
    val currentDominantColor by animateColorAsState(
        targetValue = uiState.currentSong?.let { dominantColorsCache[it.id] } ?: bgTone(0xFF2C2C2C),
        animationSpec = tween(600),
        label = "dominantColor"
    )

    LaunchedEffect(uiState.currentSong?.id, uiState.currentSong?.albumArtUri) {
        val song = uiState.currentSong ?: return@LaunchedEffect
        if (dominantColorsCache.containsKey(song.id)) return@LaunchedEffect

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
                }
            }
        }
    }

    val rawViewAccentColor = when (uiState.currentView) {
        LibraryView.HOME -> Color(0xFF40C4FF)
        LibraryView.ALL_SONGS -> Color(0xFFFF4081)
        LibraryView.ALBUMS, LibraryView.ALBUM_DETAIL -> Color(0xFFB2FF59)
        LibraryView.ARTISTS, LibraryView.ARTIST_DETAIL -> Color(0xFF7C4DFF)
        LibraryView.FOLDERS, LibraryView.FOLDER_DETAIL -> Color(0xFFFFAB40)
        LibraryView.YEARS, LibraryView.YEAR_DETAIL -> Color(0xFFFF5252)
        LibraryView.GENRES, LibraryView.GENRE_DETAIL -> Color(0xFFE040FB)
        LibraryView.PLAYLISTS, LibraryView.PLAYLIST_DETAIL -> Color(0xFFFDD835)
        LibraryView.FAVORITES -> Color(0xFFFF4081)
        LibraryView.RECENTLY_PLAYED -> Color(0xFF00E676)
        LibraryView.RECENTLY_ADDED -> Color(0xFF00E676)
        LibraryView.CLOUD -> Color(0xFF1A73E8)
        LibraryView.RADIO -> Color(0xFF00B8D4)
        LibraryView.SMB_NAS -> Color(0xFF546E7A)
        LibraryView.FTP_SFTP -> Color(0xFF8D6E63)
        LibraryView.ADDONS -> Color(0xFFFFA000)
        LibraryView.SMART_PLAYLISTS -> Color(0xFF7C4DFF)
        LibraryView.VIDEO_ALL, LibraryView.VIDEO_FOLDER_DETAIL -> Color(0xFF00E5FF)
        LibraryView.VIDEO_FOLDERS -> Color(0xFFFFAB40)
        LibraryView.VIDEO_RECENTLY_ADDED -> Color(0xFF00E676)
        LibraryView.VIDEO_RECENTLY_PLAYED -> Color(0xFF00E676)
        LibraryView.LIVE_TV -> Color(0xFFFF3B5C)
    }
    // Video mode follows the applied theme (the Default look keeps its own per-view colours).
    val targetAccentColor = if (uiState.playbackMode == com.beatraxus.app.model.PlaybackMode.VIDEO) {
        themeAccentOr(rawViewAccentColor)
    } else rawViewAccentColor
    val viewAccentColor by animateColorAsState(
        targetValue = targetAccentColor,
        animationSpec = tween(500),
        label = "viewAccentColor"
    )

    // The side drawer and the glass stack behind the page: the theme's accent under a theme, the view colour otherwise.
    val drawerAccent = themeAccentOr(viewAccentColor)

    val songs   by viewModel.songs.collectAsStateWithLifecycle()
    val smartAllSongs by viewModel.allSongs.collectAsStateWithLifecycle()
    var smartCurrentList by remember { mutableStateOf<List<com.beatraxus.app.model.Song>>(emptyList()) }
    val smartQualityTiers by viewModel.songQualityTiers.collectAsStateWithLifecycle()
    val albums  by viewModel.albums.collectAsStateWithLifecycle()
    val artists by viewModel.artists.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val years   by viewModel.years.collectAsStateWithLifecycle()
    val genres  by viewModel.genres.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    // Video mode has its own playlists; they never show in the audio Playlists library (and vice versa).
    val videoPlaylists by viewModel.videoPlaylists.collectAsStateWithLifecycle()
    val isVideoPlaylistMode = uiState.playbackMode == com.beatraxus.app.model.PlaybackMode.VIDEO
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val detailRecent by viewModel.homeRecentlyPlayed.collectAsStateWithLifecycle()
    val deleteRequest by viewModel.deleteRequest.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current

    LaunchedEffect(uiState.castErrorMessage) {
        uiState.castErrorMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.setCastErrorMessage(null)
        }
    }

    val activeItemsCount by remember(uiState.currentView, uiState.isSearchActive, songs, albums, artists, folders, years, genres, playlists, searchResults, smartCurrentList) {
        derivedStateOf {
            if (uiState.isSearchActive) searchResults.size
            else when (uiState.currentView) {
                LibraryView.HOME -> 1
                LibraryView.ALBUMS -> albums.size
                LibraryView.ARTISTS -> artists.size
                LibraryView.FOLDERS -> folders.size
                LibraryView.YEARS -> years.size
                LibraryView.GENRES -> genres.size
                LibraryView.PLAYLISTS -> playlists.size
                LibraryView.VIDEO_ALL -> uiState.videos.size
                LibraryView.VIDEO_FOLDERS -> uiState.videoFolders.size
                LibraryView.VIDEO_FOLDER_DETAIL -> uiState.videos.size
                LibraryView.VIDEO_RECENTLY_ADDED -> uiState.videos.size
                LibraryView.VIDEO_RECENTLY_PLAYED -> uiState.videos.size
                // Smart Playlists show their own list, so the strip hides on scroll like All Songs
                LibraryView.SMART_PLAYLISTS -> smartCurrentList.size
                else -> songs.size
            }
        }
    }

    val cachedBlurEffect = remember {
        RenderEffectHelper.createBlurEffect(20f, 20f)
    }
    val cachedBackgroundBlurEffect = remember {
        RenderEffectHelper.createBlurEffect(120f, 120f)
    }

    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            viewModel.onDeleteSuccess()
        }
    }

    LaunchedEffect(deleteRequest) {
        deleteRequest?.let { intent ->
            launcher.launch(androidx.activity.result.IntentSenderRequest.Builder(intent).build())
            viewModel.consumeDeleteRequest()
        }
    }
    val listState = rememberLazyListState()
    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()

    // Separate scroll states for different views to avoid jumps/flicker when switching content
    val homeListState = rememberLazyListState()
    val cloudListState = rememberLazyListState()
    val allSongsListState = rememberLazyListState()
    val albumsGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val artistsGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val foldersGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val yearsGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val genresGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val playlistsGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val favoritesListState = rememberLazyListState()
    val recentlyAddedListState = rememberLazyListState()
    val recentlyPlayedListState = rememberLazyListState()

    val albumDetailListState = rememberLazyListState()
    val albumDetailGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val artistDetailListState = rememberLazyListState()
    val artistDetailGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val folderDetailListState = rememberLazyListState()
    val folderDetailGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val yearDetailListState = rememberLazyListState()
    val yearDetailGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val genreDetailListState = rememberLazyListState()
    val genreDetailGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val playlistDetailListState = rememberLazyListState()
    val playlistDetailGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()

    val videoAllGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val videoFoldersGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val videoFolderDetailGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()

    val searchFieldRowVisible = uiState.isSearchActive
    // Smart Playlists has its own controls and no search icon, so don't leave search open there.
    LaunchedEffect(uiState.currentView) {
        if (uiState.currentView == LibraryView.SMART_PLAYLISTS && uiState.isSearchActive) {
            viewModel.setSearchActive(false)
        }
    }

    val scope = rememberCoroutineScope()

    // Header hide on scroll logic
    var headerVisible by remember { mutableStateOf(true) }

    val keyboardController = LocalSoftwareKeyboardController.current
    val searchFocusRequester = remember { FocusRequester() }
    LaunchedEffect(searchFieldRowVisible) {
        if (searchFieldRowVisible) {
            kotlinx.coroutines.delay(60)
            searchFocusRequester.requestFocus()
            keyboardController?.show()
        } else {
            keyboardController?.hide()
            headerVisible = true // Ensure top icons return when search is closed
        }
    }
    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                if (delta < -12f && headerVisible) {
                    headerVisible = false
                } else if (delta > 32f && !headerVisible) {
                    headerVisible = true
                }
                return Offset.Zero
            }
        }
    }

    var showFullPlayer by rememberSaveable { mutableStateOf(false) }

    // Mini player <-> Now Playing transition. One 0..1 value drives everything: the Now Playing screen grows out of
    // the mini player's own rectangle (position, size and corner radius) and shrinks back into it on close. It is
    // only read while drawing, so the animation never recomposes this screen.
    val miniBarGeometry = remember { MiniBarGeometry() }

    // Auto-hide (Settings > Appearance > Mini Player): the bar rests as an arrow tab at the chosen screen edge until the
    // arrow is tapped. Keyed on the mode, so switching Audio <-> Video always tucks it away again.
    val miniAutoHide = if (uiState.playbackMode == com.beatraxus.app.model.PlaybackMode.VIDEO) {
        uiState.appearance.miniPlayerAutoHideVideo
    } else {
        uiState.appearance.miniPlayerAutoHideAudio
    }
    var miniRevealed by remember(uiState.playbackMode) { mutableStateOf(false) }
    // Now Playing shrinks back into the bar when it closes, so the bar has to be showing by then.
    LaunchedEffect(showFullPlayer, uiState.playbackMode) {
        if (showFullPlayer) miniRevealed = true
    }
    val miniCollapsed = miniAutoHide && !miniRevealed
    // Starts at its target, so an app opened in a hidden mode shows the bar already tucked away.
    val miniHideProgress = animateFloatAsState(
        targetValue = if (miniCollapsed) 1f else 0f,
        animationSpec = tween(360, easing = FastOutSlowInEasing),
        label = "miniPlayerAutoHide"
    )
    // The bar's album art at a small size, for the stretched background of the opening / closing animation. Loaded
    // as soon as a song plays, so it is ready on the first frame of the motion.
    val revealArtContext = LocalContext.current
    val revealArtUri = uiState.currentSong?.albumArtUri
    val revealArtPainter = coil.compose.rememberAsyncImagePainter(
        model = remember(revealArtUri) {
            ImageRequest.Builder(revealArtContext)
                .data(revealArtUri)
                // Blurred anyway: a small decode is enough and costs little memory.
                .size(256)
                .diskCachePolicy(CachePolicy.ENABLED)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .error(ImageUtils.getDefaultAlbumArtRes())
                .fallback(ImageUtils.getDefaultAlbumArtRes())
                .build()
        }
    )
    val playerOpen = showFullPlayer && uiState.currentSong != null
    val playerExpand = remember { Animatable(if (playerOpen) 1f else 0f) }
    val playerScope = rememberCoroutineScope()
    val playerGesture = remember { PlayerGestureState() }
    val playerOpenNow by rememberUpdatedState(playerOpen)
    // How far a finger has to travel to take the player from fully closed to fully open (and back).
    val playerDragTravelPx = with(LocalDensity.current) {
        androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp.toPx() * 0.62f
    }
    // Critically damped: no bounce, and it carries the finger's / animation's velocity into the settle.
    // Spring for drag release and re-taps, matched to the medium-speed open / close (was 420, then 269, then 130).
    val playerSettleSpec = remember { spring<Float>(dampingRatio = 1f, stiffness = 280f, visibilityThreshold = 0.0005f) }

    // Live drag: the screen follows the finger one-to-one. [totalDy] is the finger's travel since the drag began
    // (+ = down). It starts on the bar (closed, dragging up opens) or on the open screen (dragging down closes).
    val onPlayerDrag: (Float) -> Unit = { totalDy ->
        playerGesture.dragging = true
        val base = if (playerOpenNow) 1f else 0f
        val p = (base - totalDy / playerDragTravelPx).coerceIn(0f, 1f)
        playerScope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { playerExpand.snapTo(p) }
    }
    // Release: decide from position AND speed (a quick flick works from anywhere), then settle with a spring that
    // starts at the finger's speed so the motion never stops and restarts.
    val onPlayerDragEnd: (Float) -> Unit = { velocityY ->
        playerGesture.dragging = false
        val p = playerExpand.value
        val wantOpen = when {
            velocityY < -900f -> true
            velocityY > 900f -> false
            else -> p > 0.5f
        }
        // The tap/close effect below must not restart the animation we are about to run ourselves.
        if (wantOpen != playerOpenNow) playerGesture.settledByGesture = true
        showFullPlayer = wantOpen
        playerScope.launch {
            playerExpand.animateTo(
                targetValue = if (wantOpen) 1f else 0f,
                animationSpec = playerSettleSpec,
                initialVelocity = -velocityY / playerDragTravelPx
            )
        }
    }
    val onPlayerDragState = rememberUpdatedState(onPlayerDrag)
    val onPlayerDragEndState = rememberUpdatedState(onPlayerDragEnd)

    LaunchedEffect(playerOpen) {
        if (playerGesture.settledByGesture) {
            // A drag release already started the (velocity-aware) settle for this change.
            playerGesture.settledByGesture = false
            return@LaunchedEffect
        }
        if (playerOpen && playerExpand.value < 0.001f) {
            // The screen composes and measures for the first time on this very frame; if the motion started now, its
            // first frames would be swallowed by that work and the opening would jump ahead of the bar. Two frames
            // later the layout is settled and the animation starts from exactly the bar's rectangle.
            androidx.compose.runtime.withFrameNanos { }
            androidx.compose.runtime.withFrameNanos { }
        }
        val target = if (playerOpen) 1f else 0f
        val from = playerExpand.value
        if (kotlin.math.abs(target - from) < 0.98f) {
            // Interrupted part-way (tapped again mid-flight, or released from a predictive-back swipe): a spring that
            // inherits the current velocity reverses or finishes smoothly. A fresh tween here would stall at 0
            // velocity and always take the full duration, which is what made quick re-taps feel sticky.
            playerExpand.animateTo(target, playerSettleSpec, initialVelocity = playerExpand.velocity)
        } else {
            playerExpand.animateTo(
                targetValue = target,
                // One curve in both directions (the close is the exact reverse of the open), so the player and the bar
                // always look like the same object growing and shrinking. A gentle start and a long, soft finish: the
                // screen is mostly in place early, and the last part of the travel eases in instead of snapping.
                animationSpec = tween(
                    // Medium speed: a calm start and a soft finish without dragging (was 480 / 420 ms, then 900 / 800 ms).
                    durationMillis = if (playerOpen) 600 else 530,
                    easing = CubicBezierEasing(0.3f, 0f, 0.1f, 1f)
                )
            )
        }
    }
    // Decode the cover at Now Playing size ahead of time (into the shared memory cache), so the flying art has its
    // pixels on the very first frame of the opening animation.
    val artPrewarmContext = LocalContext.current
    val fullCoverFly = uiState.appearance.nowPlayingFullCoverArt
    LaunchedEffect(uiState.currentSong?.id, uiState.currentSong?.albumArtUri, fullCoverFly) {
        val cur = uiState.currentSong ?: return@LaunchedEffect
        if (cur.isRadioStream || cur.isFromVideo) return@LaunchedEffect
        artPrewarmContext.imageLoader.enqueue(nowPlayingArtRequest(artPrewarmContext, cur.albumArtUri, fullCoverFly))
    }
    // The one extra animation: the stretched card fades in over the real bar as the motion starts, and back out to it as
    // the card lands, so the bar's background never changes in a single frame. Time based, because the motion itself
    // covers its first stretch too quickly for a fade tied to its progress to be seen.
    LaunchedEffect(Unit) {
        snapshotFlow {
            val p = playerExpand.value
            // Closing: start fading out just before the card lands (p = 0.06 is about 180 ms before the end).
            p > 0.001f && (playerOpenNow || playerGesture.dragging || p > 0.06f)
        }.collectLatest { showCard ->
            miniBarGeometry.card.animateTo(
                targetValue = if (showCard) 1f else 0f,
                animationSpec = tween(280, easing = Easing { t -> t * t * (3f - 2f * t) })
            )
        }
    }
    // True while open and until the closing animation and the fade back to the bar have finished.
    val playerComposed by remember(playerOpen) {
        derivedStateOf { playerOpen || miniBarGeometry.moving(playerExpand.value) }
    }

    // Sink UI state from ViewModel
    LaunchedEffect(uiState.showFullPlayer) {
        if (uiState.showFullPlayer) {
            showFullPlayer = true
            viewModel.setShowFullPlayer(false)
        }
    }
    var activeMainSheet by remember { mutableStateOf<MainSheetType?>(null) }
    var sortAnchor by remember { mutableStateOf(Rect.Zero) }
    var cloudAnchor by remember { mutableStateOf(Rect.Zero) }
    var densityAnchor by remember { mutableStateOf(Rect.Zero) }
    // Smart Playlists: selected list (driven by the top strip's filter) and its songs (for Shuffle All)
    var smartKindOrdinal by rememberSaveable { mutableIntStateOf(0) }
    // Smart playlists keep their own natural order until the user picks a sort in the filter dropdown
    var smartSortActive by rememberSaveable { mutableStateOf(false) }
    val smartLists = com.beatraxus.app.features.rememberSmartPlaylistLists(
        smartAllSongs, enabled = uiState.currentView == LibraryView.SMART_PLAYLISTS
    )
    var selectedSongForOptions by remember { mutableStateOf<com.beatraxus.app.model.Song?>(null) }
    var selectedVideoForOptions by remember { mutableStateOf<com.beatraxus.app.model.Video?>(null) }
    var reopenSongOptionsInfo by remember { mutableStateOf(false) }

    // True while the song sheet is the one restored after coming back from the Inspector,
    // so it appears already open instead of replaying the slide-up animation.
    var songSheetRestored by remember { mutableStateOf(false) }
    LaunchedEffect(selectedSongForOptions) {
        if (selectedSongForOptions == null) songSheetRestored = false
    }
    // Restore the song menu after coming back from the Inspector.
    // The pending song is set *before* navigating away, so it must not be consumed while this
    // screen is still composed under the outgoing transition (that would clear it too early and
    // the back handler would then land on Now Playing). Consume it only when this screen is
    // (re)entered: on first composition after a pop, or when its lifecycle resumes.
    val restoreSongMenuAfterInspector = {
        val pendingSong = viewModel.uiState.value.pendingInspectorReturnSong
        if (pendingSong != null) {
            selectedSongForOptions = pendingSong
            songSheetRestored = true
            // "Inspect" menu entry -> back to the plain menu; Info dialog route -> back to the info overlay.
            reopenSongOptionsInfo = !viewModel.inspectorReturnToMenu
            viewModel.inspectorReturnToMenu = false
            viewModel.setPendingInspectorReturn(null)
        }
    }
    LaunchedEffect(Unit) { restoreSongMenuAfterInspector() }
    val inspectorLifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(inspectorLifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) restoreSongMenuAfterInspector()
        }
        inspectorLifecycleOwner.lifecycle.addObserver(observer)
        onDispose { inspectorLifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var showPlaylistDialog by remember { mutableStateOf(false) }
    var playlistDialogSong by remember { mutableStateOf<com.beatraxus.app.model.Song?>(null) }
    var playlistToDelete by remember { mutableStateOf<com.beatraxus.app.model.Playlist?>(null) }
    var showPipelineOverlay by remember { mutableStateOf(false) }
    var showDrawer by rememberSaveable { mutableStateOf(false) }
    var showRadioGlobe by rememberSaveable { mutableStateOf(false) }
    // Whatever way the player closes (button, back, drag, flick) the pipeline sheet that lives inside it goes too.
    LaunchedEffect(playerOpen) { if (!playerOpen) showPipelineOverlay = false }

    var categoryGridColumns by rememberSaveable { mutableIntStateOf(2) }
    var trackLayoutDensity by rememberSaveable { mutableIntStateOf(1) }
    var videoLayoutDensity by rememberSaveable { mutableIntStateOf(1) }

    val isCompactList = trackLayoutDensity == 2

    var titleWidth by remember { mutableFloatStateOf(0f) }
    var settingsLeft by remember { mutableFloatStateOf(Float.MAX_VALUE) }
    
    var showVideoFab by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.playbackMode) {
        showVideoFab = false
        if (uiState.playbackMode == com.beatraxus.app.model.PlaybackMode.VIDEO) {
            kotlinx.coroutines.delay(2000)
            showVideoFab = true
        }
    }
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val density = LocalDensity.current
    val screenWidthPx = remember(configuration, density) {
        with(density) { configuration.screenWidthDp.dp.toPx() }
    }
    val isTitleTouchingSettings by remember { derivedStateOf { (titleWidth + with(density) { 128.dp.toPx() }) > screenWidthPx } }

    LaunchedEffect(showFullPlayer) {
        if (showFullPlayer) {
            viewModel.setSearchActive(false)
            keyboardController?.hide()
            focusManager.clearFocus()
            viewModel.setShowFullPlayer(false)
        }
    }

    // Opening the side menu closes the keyboard (the search text and results stay as they are).
    // Observed through snapshotFlow, NOT as a LaunchedEffect key: a key reads showDrawer during composition, which
    // recomposed all of MainScreen on every tap, right before the slide animation began (the stutter on the first frames).
    LaunchedEffect(Unit) {
        snapshotFlow { showDrawer }.collect { open ->
            if (open) {
                keyboardController?.hide()
                focusManager.clearFocus()
            }
        }
    }

    // ---- Album / artist detail: online info, backdrop colour, artist link -------------------------
    val isRichDetailView = uiState.currentView == LibraryView.ALBUM_DETAIL ||
        uiState.currentView == LibraryView.ARTIST_DETAIL
    val isAlbumDetail = uiState.currentView == LibraryView.ALBUM_DETAIL
    val detailAlbumArtists = remember(songs, isAlbumDetail) {
        if (isAlbumDetail) com.beatraxus.app.ui.components.albumArtistNames(songs) else emptyList()
    }
    val onlineArtist by com.beatraxus.app.ui.components.rememberOnlineArtistInfo(
        if (uiState.currentView == LibraryView.ARTIST_DETAIL) uiState.selectedItemName else null
    )
    val onlineAlbum by com.beatraxus.app.ui.components.rememberOnlineAlbumInfo(
        if (isAlbumDetail) uiState.selectedItemName else null,
        detailAlbumArtists.firstOrNull()?.takeIf { !it.equals("Various Artists", ignoreCase = true) }
    )
    val detailArtModels: List<Any?> = if (!isRichDetailView) emptyList() else if (isAlbumDetail) {
        listOf(onlineAlbum?.imageUrl, songs.firstNotNullOfOrNull { it.albumArtUri })
    } else {
        val key = com.beatraxus.app.util.ArtistNameUtils.normalizeKey(uiState.selectedItemName.orEmpty())
        listOf(
            onlineArtist?.imageUrl,
            artists.firstOrNull { com.beatraxus.app.util.ArtistNameUtils.normalizeKey(it.first) == key }?.third
                ?: songs.firstNotNullOfOrNull { it.albumArtUri }
        )
    }
    val detailColor by com.beatraxus.app.ui.components.rememberDominantColor(
        models = detailArtModels,
        resetKey = if (isRichDetailView) uiState.currentView to uiState.selectedItemName else null,
        fallback = viewAccentColor
    )

    val isDetailView = uiState.currentView in listOf(
        LibraryView.ALBUM_DETAIL, LibraryView.ARTIST_DETAIL,
        LibraryView.FOLDER_DETAIL, LibraryView.YEAR_DETAIL, LibraryView.GENRE_DETAIL,
        LibraryView.PLAYLIST_DETAIL
    )

    RecomposeScope {
        BackHandler(enabled = showFullPlayer || uiState.isSearchActive || isDetailView || uiState.currentView != LibraryView.HOME || showDrawer || (activeMainSheet == MainSheetType.SORT) || showPipelineOverlay || uiState.isMultiSelectMode) {
            if (showDrawer) {
                showDrawer = false
            } else if (uiState.isMultiSelectMode) {
                viewModel.setMultiSelectMode(false)
            } else if (showPipelineOverlay) {
                showPipelineOverlay = false
            } else if (activeMainSheet == MainSheetType.SORT) {
                activeMainSheet = null
            } else if (showFullPlayer) {
                if (uiState.showQueue) {
                    viewModel.toggleQueue()
                } else {
                    showFullPlayer = false
                }
            } else if (uiState.isSearchActive) {
                viewModel.setSearchActive(false)
            } else if (isDetailView) {
                // Artist opened from an album's artist link: back returns to that album
                val returnedToAlbum = uiState.currentView == LibraryView.ARTIST_DETAIL && viewModel.consumeAlbumReturn()
                if (!returnedToAlbum) {
                val backView = uiState.previousView ?: when(uiState.currentView) {
                    LibraryView.ALBUM_DETAIL -> LibraryView.ALBUMS
                    LibraryView.ARTIST_DETAIL -> LibraryView.ARTISTS
                    LibraryView.FOLDER_DETAIL -> LibraryView.FOLDERS
                    LibraryView.YEAR_DETAIL -> LibraryView.YEARS
                    LibraryView.GENRE_DETAIL -> LibraryView.GENRES
                    LibraryView.PLAYLIST_DETAIL -> LibraryView.PLAYLISTS
                    LibraryView.VIDEO_FOLDER_DETAIL -> LibraryView.VIDEO_FOLDERS
                    else -> LibraryView.HOME
                }
                if (uiState.cameFromNowPlaying) {
                    viewModel.setCameFromNowPlaying(false)
                    showFullPlayer = true
                    viewModel.setLibraryView(backView)
                } else {
                    viewModel.setLibraryView(backView)
                    if (uiState.wasSearchingBeforeDetail) {
                        viewModel.setSearchActive(true)
                    }
                }
                }
            } else if (uiState.currentView != LibraryView.HOME) {
                viewModel.setLibraryView(LibraryView.HOME)
            }
        }
    }

    // Predictive back for the player: while the system back gesture is in progress the screen shrinks back towards
    // the bar with the finger; releasing commits the close (the same settle spring finishes it), cancelling springs
    // the screen back open. Only when nothing else (queue, drawer, sheets...) would handle back first; otherwise the
    // BackHandler above keeps doing exactly what it did.
    RecomposeScope {
        androidx.activity.compose.PredictiveBackHandler(
            enabled = playerOpen && !uiState.showQueue && !showDrawer && !uiState.isMultiSelectMode &&
                !showPipelineOverlay && activeMainSheet != MainSheetType.SORT
        ) { progress ->
            try {
                progress.collect { event -> playerExpand.snapTo(1f - 0.35f * event.progress) }
                showPipelineOverlay = false
                showFullPlayer = false // the LaunchedEffect(playerOpen) above springs it the rest of the way
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                playerScope.launch { playerExpand.animateTo(1f, playerSettleSpec) }
            }
        }
    }

    val blurByScan = 0f
    val saturationByScan = 1f
    val alphaByScan = 1f

    // These are State objects, NOT `by` delegates: reading `.value` in the composable body would recompose this whole
    // screen on every animation frame (the drawer lag). They are read only inside graphicsLayer / draw lambdas, which
    // run in the layer and draw phases and never trigger a recomposition.
    val drawerOpenTarget: () -> Boolean = remember { { showDrawer } }
    // 1.35x slower drawer motion while preserving the same critically damped, no-bounce feel.
    // Spring stiffness is divided by 1.35 squared to lengthen its settling time by approximately 1.35x.
    val drawerProgressState = animateDrawerFloat(drawerOpenTarget) { opening -> if (opening) drawerSpring(190f) else drawerCloseSpec() }
    // The glass layers behind the page retain their parallax timing, also slowed by 1.35x.
    val deckProgress1State = animateDrawerFloat(drawerOpenTarget) { opening -> if (opening) drawerSpring(150f) else drawerCloseSpec() }
    val deckProgress2State = animateDrawerFloat(drawerOpenTarget) { opening -> if (opening) drawerSpring(120f) else drawerCloseSpec() }
    // Menu items appear a beat after the page starts sliding and leave first on close.
    val menuProgressState = animateDrawerFloat(drawerOpenTarget) { opening ->
        if (opening) {
            tween(durationMillis = 405, delayMillis = 40, easing = LinearOutSlowInEasing)
        } else {
            tween(durationMillis = 270, easing = FastOutSlowInEasing)
        }
    }

    // Strength of the coloured rim and highlight on the page's top edge: follows the page while opening, and fades out
    // evenly over the whole close (the spring alone drops most of it in the first moments).
    val drawerEdgeState = animateDrawerFloat(drawerOpenTarget) { opening ->
        if (opening) drawerSpring(190f) else tween(durationMillis = DRAWER_CLOSE_MS, easing = LinearEasing)
    }

    val contentRotation = 0f // Removed rotation for uniform spacing

    // Booleans that flip only when the drawer starts or finishes moving (twice per open/close), so reading them in
    // composition costs two recompositions in total instead of one per frame.
    val drawerMenuVisibleState = remember { derivedStateOf { drawerProgressState.value > 0f || menuProgressState.value > 0.001f } }
    val drawerMenuVisible by drawerMenuVisibleState
    // Handed to the menu as a lambda so the menu itself never recomposes when the drawer starts or stops moving.
    val drawerMenuVisibleProvider: () -> Boolean = remember { { drawerMenuVisibleState.value } }

    // Building the menu (16+ rows, gradients, blurs) takes several frames. It used to happen on every open, while the
    // open animation was running. Now it is built once, a moment after the first screen is up, and then stays composed,
    // parked off-screen with its animations off while the drawer is closed.
    var drawerKept by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(1500)
        drawerKept = true
    }
    val drawerDeckVisible by remember {
        derivedStateOf { drawerProgressState.value > 0f || deckProgress1State.value > 0.001f || deckProgress2State.value > 0.001f }
    }
    val drawerOpenAny by remember { derivedStateOf { drawerProgressState.value > 0f } }
    val drawerFullyClosed by remember { derivedStateOf { drawerProgressState.value == 0f } }
    val menuProgressProvider: () -> Float = remember { { menuProgressState.value } }
    // The Minimal theme slides the page over a plain dark drawer: no stacked glass cards, coloured glow or rim.
    val minimalDrawerStyle = uiState.appearance.isMinimal

    // Corner radius of the page and the glass cards: full almost at once while opening, then shrinking with the page
    // while closing (same spring), so the curve flattens out exactly as the page fits the screen again.
    val drawerCornerState = animateDrawerFloat(drawerOpenTarget) { opening ->
        if (opening) tween(durationMillis = 90) else drawerCloseSpec()
    }
    val drawerCornerShape = remember {
        object : androidx.compose.ui.graphics.Shape {
            override fun createOutline(
                size: Size,
                layoutDirection: androidx.compose.ui.unit.LayoutDirection,
                density: androidx.compose.ui.unit.Density
            ): androidx.compose.ui.graphics.Outline {
                val r = with(density) { 38.dp.toPx() } * drawerCornerState.value.coerceIn(0f, 1f)
                return androidx.compose.ui.graphics.Outline.Rounded(
                    androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width, size.height, androidx.compose.ui.geometry.CornerRadius(r, r))
                )
            }
        }
    }

    // Picking a library view or switching audio/video or the library source rebuilds the whole page, which takes a few
    // frames. Doing that while the drawer is closing froze the page part-way. So the order is: the old page turns into
    // a skeleton while the drawer is still open, the new page is built under it, and then the drawer closes and the
    // skeleton fades into the new page.
    val pageSwapAlpha = remember { Animatable(1f) }
    // Set while a new page is being prepared, so the menu's own close request cannot start the slide too early.
    val pageSwap = remember { DrawerPageSwap() }
    // Non-null only while a switch is in progress. Read inside RecomposeScope blocks only.
    var skeletonKind by remember { mutableStateOf<PageSkeletonKind?>(null) }
    val closeDrawerWithSwitch: (PageSkeletonKind, () -> Unit) -> Unit = remember {
        { kind, action ->
            pageSwap.job?.cancel()
            pageSwap.preparing = true
            pageSwap.job = scope.launch {
                skeletonKind = kind
                pageSwapAlpha.animateTo(0f, tween(durationMillis = 140, easing = LinearEasing))
                action()
                repeat(3) { withFrameNanos { } }
                pageSwap.preparing = false
                showDrawer = false
                // The skeleton stays for the first part of the slide, then turns into the real page.
                pageSwapAlpha.animateTo(1f, tween(durationMillis = 360, delayMillis = 220, easing = FastOutSlowInEasing))
                skeletonKind = null
            }
        }
    }
    val closeDrawerFromMenu: () -> Unit = remember { { if (!pageSwap.preparing) showDrawer = false } }
    val selectViewFromDrawer: (LibraryView) -> Unit = remember {
        { view ->
            if (viewModel.uiState.value.currentView == view) showDrawer = false
            else closeDrawerWithSwitch(skeletonKindFor(view)) { viewModel.setLibraryView(view) }
        }
    }

    Box(Modifier.fillMaxSize()) {
        // 1. Static Full-Screen Background - This will be revealed behind the drawer
        Box(Modifier.fillMaxSize().background(Color.Black))
        MainBackground(
            albumArtUri = uiState.currentSong?.albumArtUri,
            blurEffect = cachedBackgroundBlurEffect,
            appearance = uiState.appearance,
            currentView = uiState.currentView,
            dominantColor = currentDominantColor,
            playbackMode = uiState.playbackMode
        )

        // Slide drawer (Reveals the background behind it)
        RecomposeScopeBox { if (drawerMenuVisible || drawerKept) {
            Box(
                Modifier
                    .width(180.dp)
                    .fillMaxHeight(1.0f)
                    .align(Alignment.TopStart)
                    .zIndex(10f)
                    // While closed it is parked far off-screen so it is never seen or touched.
                    .offset { androidx.compose.ui.unit.IntOffset(if (drawerMenuVisible) 0 else -100_000, 0) }
                    .graphicsLayer {
                        val open = drawerProgressState.value
                        translationX = -with(density) { 60.dp.toPx() } * (1f - open)
                        alpha = (open * 1.5f).coerceIn(0f, 1f)
                        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                        // the menu grows out of the left edge while the page tilts away
                        val grow = 0.94f + 0.06f * open.coerceIn(0f, 1f)
                        scaleX = grow
                        scaleY = grow
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    }
                    .clip(RoundedCornerShape(topEnd = themeCorner(BxRadius.Xl), bottomEnd = themeCorner(BxRadius.Xl)))
            ) {
                if (uiState.appearance.isMinimal) MinimalDrawerMenu(
                    currentView = uiState.currentView,
                    libraryMode = uiState.libraryMode,
                    playbackMode = uiState.playbackMode,
                    onSelectView = selectViewFromDrawer,
                    onSetLibraryMode = { mode ->
                        if (uiState.libraryMode == mode) showDrawer = false
                        else closeDrawerWithSwitch(
                            skeletonKindFor(
                                if (mode == LibraryMode.ADDONS) LibraryView.ADDONS else viewModel.uiState.value.currentView
                            )
                        ) { viewModel.setLibraryMode(mode) }
                    },
                    onSetPlaybackMode = { mode ->
                        if (uiState.playbackMode == mode) showDrawer = false
                        else closeDrawerWithSwitch(
                            if (mode == com.beatraxus.app.model.PlaybackMode.VIDEO) PageSkeletonKind.VIDEO
                            else PageSkeletonKind.HOME
                        ) {
                            if (mode == com.beatraxus.app.model.PlaybackMode.VIDEO) {
                                onRequestPermissions { viewModel.setPlaybackMode(mode) }
                            } else viewModel.setPlaybackMode(mode)
                        }
                    },
                    onNavigateToSettings = onNavigateToSettings,
                    onNavigateToDsp = onNavigateToDsp,
                    onNavigateToPlayTogether = onNavigateToPlayTogether,
                    onClose = closeDrawerFromMenu

                ) else SlideDrawerMenu(
                    currentView = uiState.currentView,
                    libraryMode = uiState.libraryMode,
                    playbackMode = uiState.playbackMode,
                    accentColor = drawerAccent,
                    drawerProgress = menuProgressProvider,
                    isPlaying = uiState.isPlaying,
                    visible = drawerMenuVisibleProvider,
                    onSelectView = selectViewFromDrawer,
                    onSetLibraryMode = { mode ->
                        if (uiState.libraryMode == mode) showDrawer = false
                        else closeDrawerWithSwitch(
                            skeletonKindFor(
                                if (mode == LibraryMode.ADDONS) LibraryView.ADDONS else viewModel.uiState.value.currentView
                            )
                        ) { viewModel.setLibraryMode(mode) }
                    },
                    onSetPlaybackMode = { mode ->
                        if (uiState.playbackMode == mode) showDrawer = false
                        else closeDrawerWithSwitch(
                            if (mode == com.beatraxus.app.model.PlaybackMode.VIDEO) PageSkeletonKind.VIDEO
                            else PageSkeletonKind.HOME
                        ) {
                            if (mode == com.beatraxus.app.model.PlaybackMode.VIDEO) {
                                onRequestPermissions { viewModel.setPlaybackMode(mode) }
                            } else viewModel.setPlaybackMode(mode)
                        }
                    },
                    onNavigateToSettings = onNavigateToSettings,
                    onNavigateToDsp = onNavigateToDsp,
                    onNavigateToPlayTogether = onNavigateToPlayTogether,
                    onClose = closeDrawerFromMenu
                )
            }
        } }

        val headerTopPaddingPx = with(LocalDensity.current) {
            WindowInsets.statusBars.getTop(this) + 16.dp.toPx()
        }

        // Two translucent black cards peek out behind the page without library tint.
        RecomposeScopeBox {
            if (drawerDeckVisible && !minimalDrawerStyle) {
                val deckShape = drawerCornerShape
                for (depth in 1..2) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .zIndex(1f)
                            .graphicsLayer {
                                val p = (if (depth == 1) deckProgress1State.value else deckProgress2State.value).coerceAtLeast(0f)
                                translationX = p * with(density) { (200 - 11 * depth).dp.toPx() }
                                val targetScale = if (size.height > 0f) {
                                    (1f - (2f * headerTopPaddingPx / size.height)).coerceIn(0.5f, 1f)
                                } else 0.88f
                                // Recents-style stack: each layer is SHORTER than the one in front of it
                                // (page > layer 1 > layer 2) and WIDER than the one in front of it
                                // (page < layer 1 < layer 2). The left hinge stays fixed, so the extra
                                // width extends to the right and the stack keeps its parallel edges.
                                val shrink = if (depth == 1) 0.05f else 0.10f
                                val grow = if (depth == 1) 0.05f else 0.10f
                                val pageScale = 1f - ((1f - targetScale) * p)
                                scaleX = pageScale * (1f + grow * p)
                                scaleY = pageScale * (1f - shrink * p)
                                // exactly the page's own tilt and left hinge, so the edges stay parallel
                                rotationY = -12f * p
                                cameraDistance = 16f * density.density
                                transformOrigin = TransformOrigin(0f, 0.5f)
                                alpha = p.coerceIn(0f, 1f)
                                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                                shape = RoundedCornerShape(38.dp.toPx() * drawerCornerState.value.coerceIn(0f, 1f))
                                clip = true
                            }
                            // Frosted glass sheets: the library accent glows at the top of each sheet
                            // and melts into near-black at the bottom, so the stack reads as layered
                            // glass instead of flat grey cards.
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        drawerAccent.copy(alpha = if (depth == 1) 0.34f else 0.20f),
                                        bgTone(0xFF0B0B12).copy(alpha = if (depth == 1) 0.74f else 0.86f),
                                        themeOr(Color.Black, BgDeep).copy(alpha = if (depth == 1) 0.90f else 0.95f)
                                    )
                                )
                            )
                            .drawWithCache {
                                val sheen = Brush.linearGradient(
                                    colorStops = arrayOf(
                                        0.0f to Color.White.copy(alpha = if (depth == 1) 0.12f else 0.07f),
                                        0.38f to Color.Transparent,
                                        1.0f to Color.Transparent
                                    ),
                                    start = Offset.Zero,
                                    end = Offset(size.width, size.height)
                                )
                                onDrawWithContent {
                                    drawContent()
                                    // diagonal glass sheen sweeping across the sheet
                                    drawRect(brush = sheen)
                                }
                            }
                            // luminous rim: bright accent at the top edge fading to a faint white line
                            .border(
                                1.dp,
                                Brush.verticalGradient(
                                    listOf(
                                        drawerAccent.copy(alpha = if (depth == 1) 0.85f else 0.50f),
                                        Color.White.copy(alpha = if (depth == 1) 0.10f else 0.05f)
                                    )
                                ),
                                deckShape
                            )
                    )
                }
            }
        }

        val needsGraphicsLayer = blurByScan > 0.1f || saturationByScan < 0.99f || alphaByScan < 0.99f
        Box(
            Modifier
                .fillMaxSize()
                .zIndex(2f) // Main content is on top
                .graphicsLayer {
                    val drawerProgress = drawerProgressState.value
                    translationX = drawerProgress * with(density) { 200.dp.toPx() }

                    val targetScale = if (size.height > 0f) {
                        (1f - (2f * headerTopPaddingPx / size.height)).coerceIn(0.5f, 1f)
                    } else {
                        0.88f
                    }
                    val currentScale = 1f - ((1f - targetScale) * drawerProgress)
                    scaleX = currentScale
                    scaleY = currentScale

                    rotationZ = contentRotation
                    // the page tilts away from the menu, hinged on its left edge
                    rotationY = -12f * drawerProgress
                    cameraDistance = 16f * density.density
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    shape = RoundedCornerShape(38.dp.toPx() * drawerCornerState.value.coerceIn(0f, 1f))
                    clip = true
                    // the page floats above the glass stack, casting an accent-coloured glow onto it
                    shadowElevation = with(density) { 28.dp.toPx() } * drawerProgress
                    ambientShadowColor = if (minimalDrawerStyle) Color.Black else drawerAccent
                    spotShadowColor = if (minimalDrawerStyle) Color.Black else drawerAccent
                }
                .drawWithCache {
                    // Shaders are built once per size/colour and faded with the draw alpha, instead of being rebuilt
                    // every frame of the slide. Same pixels: a gradient's alpha scales linearly with the draw alpha.
                    val sheenBrush = Brush.verticalGradient(
                        colors = listOf(Color.White.copy(alpha = 0.10f), Color.Transparent),
                        startY = 0f,
                        endY = size.height * 0.22f
                    )
                    val rimBrush = Brush.linearGradient(
                        colorStops = arrayOf(
                            0.0f to drawerAccent.copy(alpha = 0.95f),
                            0.25f to Color.White.copy(alpha = 0.30f),
                            0.60f to Color.Transparent,
                            1.0f to drawerAccent.copy(alpha = 0.45f)
                        ),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height)
                    )
                    val rimStroke = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
                    val sheenSize = androidx.compose.ui.geometry.Size(size.width, size.height * 0.22f)
                    val fullRadius = 38.dp.toPx()
                    onDrawWithContent {
                        drawContent()
                        val p = drawerEdgeState.value.coerceIn(0f, 1f)
                        if (p > 0.001f && !minimalDrawerStyle) {
                            val r = fullRadius * drawerCornerState.value.coerceIn(0f, 1f) // same radius as the page clip
                            // soft reflection across the top of the page, like light on a glass card
                            drawRect(brush = sheenBrush, size = sheenSize, alpha = p)
                            // glassy rim that fades in with the drawer: library accent on the top edge,
                            // a bright white catch-light, and a cool accent return on the bottom edge
                            drawRoundRect(
                                brush = rimBrush,
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(r),
                                style = rimStroke,
                                alpha = p
                            )
                        }
                    }
                }
                // The page gets its own layer: redrawing the rim above then reuses it instead of redrawing it all.
                .graphicsLayer { }
        ) {
            // Main Content Area Background
            // When drawer is closed (progress 0), it's transparent to show the Album Art behind
            // When drawer is open (progress 1), it becomes solid BgDeep (interchange effect)
            // Use a stable alpha transition based purely on progress to avoid flicker during state toggles
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { }
                    .drawBehind {
                        // Eased over almost the whole slide (it used to be done in the first quarter, so the album-art
                        // backdrop vanished in a snap): the page turns solid gradually as it moves away, and turns
                        // see-through again gradually as it comes back.
                        val t = (drawerProgressState.value / 0.85f).coerceIn(0f, 1f)
                        drawRect(BgDeep.copy(alpha = t * t * (3f - 2f * t)))
                    }
            )

            Box(
                Modifier
                    .fillMaxSize()
                    .then(
                        if (needsGraphicsLayer) {
                            Modifier.graphicsLayer {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    val blurEffect = if (blurByScan > 19.9f && blurByScan < 20.1f) {
                                        cachedBlurEffect
                                    } else if (blurByScan > 0.1f) {
                                        RenderEffectHelper.createBlurEffect(
                                            blurByScan,
                                            blurByScan
                                        )
                                    } else null

                                    val colorFilterEffect = if (saturationByScan < 0.99f) {
                                        RenderEffectHelper.createSaturationEffect(saturationByScan)
                                    } else null

                                    this.renderEffect = when {
                                        blurEffect != null && colorFilterEffect != null ->
                                            RenderEffectHelper.createBlurAndSaturationEffect(blurByScan, saturationByScan)
                                        blurEffect != null -> blurEffect
                                        colorFilterEffect != null -> colorFilterEffect
                                        else -> null
                                    }
                                }
                                alpha = alphaByScan
                            }
                        } else Modifier
                    )
                    .hideMiniPlayerOnOutsideTouch(
                        enabled = miniAutoHide && miniRevealed,
                        barBounds = { miniBarGeometry.rect },
                        onHide = { miniRevealed = false }
                    )
            ) {
                Scaffold(
                    containerColor = Color.Transparent,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {},
                    contentWindowInsets = WindowInsets.systemBars
                ) { paddingValues ->
                    val isMinimalLayout = uiState.appearance.isMinimal && uiState.playbackMode == PlaybackMode.AUDIO
                    val minimalPage = isMinimalLayout && uiState.currentView in minimalPageViews &&
                        !uiState.isSearchActive && !uiState.isMultiSelectMode
                    val isMinimalVideo = uiState.appearance.isMinimal && uiState.playbackMode == PlaybackMode.VIDEO
                    val minimalHideHeader = (isMinimalLayout && (uiState.currentView == LibraryView.HOME || minimalPage)) ||
                        (isMinimalVideo && uiState.currentView == LibraryView.HOME)
                    val minimalActions = MinimalActions(
                        onBack = { viewModel.setLibraryView(LibraryView.HOME) },
                        onSearch = { viewModel.setSearchActive(true) },
                        onFilter = { r -> sortAnchor = r; activeMainSheet = MainSheetType.SORT }
                    )
                    Box(Modifier.fillMaxSize()) {
                    if (isRichDetailView) {
                        com.beatraxus.app.ui.components.DetailBackdrop(
                            color = detailColor,
                            scrollPx = {
                                if (isAlbumDetail) {
                                    if (trackLayoutDensity <= 2) {
                                        if (albumDetailListState.firstVisibleItemIndex == 0) albumDetailListState.firstVisibleItemScrollOffset.toFloat() else 100000f
                                    } else {
                                        if (albumDetailGridState.firstVisibleItemIndex == 0) albumDetailGridState.firstVisibleItemScrollOffset.toFloat() else 100000f
                                    }
                                } else {
                                    if (trackLayoutDensity <= 2) {
                                        if (artistDetailListState.firstVisibleItemIndex == 0) artistDetailListState.firstVisibleItemScrollOffset.toFloat() else 100000f
                                    } else {
                                        if (artistDetailGridState.firstVisibleItemIndex == 0) artistDetailGridState.firstVisibleItemScrollOffset.toFloat() else 100000f
                                    }
                                }
                            }
                        )
                    }
                    if (minimalHideHeader) MinimalBackdrop(uiState.currentView)
                    // Removed full-screen mode transition to align with library navigation style
                        Column(
                            Modifier
                                .fillMaxSize()
                                // Fades the old page out and the new one in when the drawer switches library. The mini
                                // player is outside this column, so it stays put.
                                .graphicsLayer {
                                    alpha = pageSwapAlpha.value
                                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                                }
                                .nestedScroll(nestedScrollConnection)
                                .padding(
                                    top = paddingValues.calculateTopPadding(),
                                    bottom = 0.dp
                                )
                        ) {
                            // New Integrated Header - Always Visible
                            if (minimalHideHeader) {} else Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                                    .zIndex(10f),
                                contentAlignment = Alignment.Center
                            ) {
                                val isDetailView = uiState.currentView in listOf(
                                    LibraryView.ALBUM_DETAIL, LibraryView.ARTIST_DETAIL,
                                    LibraryView.FOLDER_DETAIL, LibraryView.YEAR_DETAIL,
                                    LibraryView.GENRE_DETAIL, LibraryView.PLAYLIST_DETAIL
                                )

                                val titleText = when (uiState.currentView) {
                                    LibraryView.HOME -> "HOME"
                                    LibraryView.ALL_SONGS -> "ALL SONGS"
                                    LibraryView.ALBUMS -> "ALBUMS"
                                    LibraryView.ARTISTS -> "ARTISTS"
                                    LibraryView.FOLDERS -> "FOLDERS"
                                    LibraryView.YEARS -> "YEARS"
                                    LibraryView.GENRES -> "GENRES"
                                    LibraryView.PLAYLISTS -> "PLAYLISTS"
                                    LibraryView.FAVORITES -> "FAVORITES"
                                    LibraryView.RECENTLY_PLAYED -> "RECENTLY PLAYED"
                                    LibraryView.RECENTLY_ADDED -> "RECENTLY ADDED"
                                    LibraryView.ALBUM_DETAIL -> uiState.selectedItemName ?: "ALBUM"
                                    LibraryView.ARTIST_DETAIL -> uiState.selectedItemName ?: "ARTIST"
                                    LibraryView.PLAYLIST_DETAIL -> uiState.selectedItemName ?: "PLAYLIST"
                                    LibraryView.FOLDER_DETAIL -> uiState.selectedItemName ?: "FOLDER"
                                    LibraryView.YEAR_DETAIL -> uiState.selectedItemName ?: "YEAR"
                                    LibraryView.GENRE_DETAIL -> uiState.selectedItemName ?: "GENRE"
                                    LibraryView.CLOUD -> "CLOUD"
                                    LibraryView.RADIO -> "RADIO"
                                    LibraryView.SMB_NAS -> "SMB/NAS"
                                    LibraryView.FTP_SFTP -> "FTP/SFTP"
                                    LibraryView.ADDONS -> "ADD-ONS"
                                    LibraryView.SMART_PLAYLISTS -> "SMART PLAYLISTS"
                                    LibraryView.VIDEO_ALL -> "ALL VIDEOS"
                                    LibraryView.VIDEO_FOLDERS -> "VIDEO FOLDERS"
                                    LibraryView.VIDEO_FOLDER_DETAIL -> uiState.selectedItemName ?: "VIDEO FOLDER"
                                    LibraryView.VIDEO_RECENTLY_ADDED -> "RECENTLY ADDED"
                                    LibraryView.VIDEO_RECENTLY_PLAYED -> "RECENTLY PLAYED"
                                    LibraryView.LIVE_TV -> "PLAYLISTS"
                                }
                                val titleIcon = when (uiState.currentView) {
                                    LibraryView.HOME -> Icons.Rounded.Home
                                    LibraryView.ALL_SONGS -> Icons.Rounded.MusicNote
                                    LibraryView.ALBUMS -> Icons.Rounded.Album
                                    LibraryView.ARTISTS -> Icons.Rounded.Person
                                    LibraryView.FOLDERS -> Icons.Rounded.Folder
                                    LibraryView.YEARS -> Icons.Rounded.CalendarMonth
                                    LibraryView.GENRES -> Icons.Rounded.GridView
                                    LibraryView.PLAYLISTS -> Icons.AutoMirrored.Rounded.PlaylistPlay
                                    LibraryView.FAVORITES -> Icons.Rounded.Favorite
                                    LibraryView.RECENTLY_PLAYED -> Icons.Rounded.History
                                    LibraryView.RECENTLY_ADDED -> Icons.Rounded.NewReleases
                                    LibraryView.ALBUM_DETAIL -> Icons.Rounded.Album
                                    LibraryView.ARTIST_DETAIL -> Icons.Rounded.Person
                                    LibraryView.FOLDER_DETAIL -> Icons.Rounded.Folder
                                    LibraryView.YEAR_DETAIL -> Icons.Rounded.CalendarMonth
                                    LibraryView.GENRE_DETAIL -> Icons.Rounded.GridView
                                    LibraryView.PLAYLIST_DETAIL -> Icons.AutoMirrored.Rounded.PlaylistPlay
                                    LibraryView.CLOUD -> Icons.Rounded.Cloud
                                    LibraryView.RADIO -> Icons.Rounded.Radio
                                    LibraryView.SMB_NAS -> Icons.Rounded.Storage
                                    LibraryView.FTP_SFTP -> Icons.Rounded.NetworkCheck
                                    LibraryView.ADDONS -> Icons.Rounded.Extension
                                    LibraryView.SMART_PLAYLISTS -> Icons.Rounded.AutoAwesome
                                    LibraryView.VIDEO_ALL -> Icons.Rounded.Movie
                                    LibraryView.VIDEO_FOLDERS -> Icons.Rounded.FolderOpen
                                    LibraryView.VIDEO_FOLDER_DETAIL -> Icons.Rounded.Folder
                                    LibraryView.VIDEO_RECENTLY_ADDED -> Icons.Rounded.VideoLibrary
                                    LibraryView.VIDEO_RECENTLY_PLAYED -> Icons.Rounded.History
                                    LibraryView.LIVE_TV -> Icons.Rounded.LiveTv
                                }

                                // Menu icon on the left
                                IconButton(
                                    onClick = {
                                        showDrawer = !showDrawer
                                    },
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(0.08f))
                                        .border(0.5.dp, Color.White.copy(0.18f), CircleShape)
                                ) {
                                    // Menu and back arrow cross-fade and turn with the drawer, instead of swapping in one
                                    // frame; driven by the slide's own progress in the layer phase (no recomposition).
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Menu,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.graphicsLayer {
                                                val p = drawerProgressState.value.coerceIn(0f, 1f)
                                                alpha = 1f - p
                                                rotationZ = 90f * p
                                            }
                                        )
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.graphicsLayer {
                                                val p = drawerProgressState.value.coerceIn(0f, 1f)
                                                alpha = p
                                                rotationZ = -90f * (1f - p)
                                            }
                                        )
                                    }
                                }

                                // Centered Title - Unique & Premium
                                if (uiState.currentView == LibraryView.RADIO) {
                                    RadioTopTitle(accent = viewAccentColor)
                                }
                                if (!isRichDetailView && uiState.currentView != LibraryView.RADIO) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(
                                            start = if (uiState.currentView == LibraryView.HOME) 64.dp else 56.dp,
                                            end = if (uiState.currentView == LibraryView.HOME) {
                                                if (isTitleTouchingSettings) 12.dp else 64.dp
                                            } else 56.dp
                                        )
                                        .animateContentSize(),
                                    contentAlignment = if (uiState.currentView == LibraryView.HOME) Alignment.Center else Alignment.CenterStart
                                ) {
                                    val isHome = uiState.currentView == LibraryView.HOME
                                    // What the header shows for the current view. The title block below is animated on this key,
                                    // so switching views from the drawer cross-fades the title instead of swapping it in one frame.
                                    val headerKicker = when (uiState.currentView) {
                                        LibraryView.ALBUM_DETAIL -> "ALBUM"
                                        LibraryView.ARTIST_DETAIL -> "ARTIST"
                                        LibraryView.FOLDER_DETAIL, LibraryView.VIDEO_FOLDER_DETAIL -> "FOLDER"
                                        LibraryView.YEAR_DETAIL -> "YEAR"
                                        LibraryView.GENRE_DETAIL -> "GENRE"
                                        LibraryView.PLAYLIST_DETAIL -> "PLAYLIST"
                                        else -> "LIBRARY"
                                    }
                                    val headerTitle = if (isDetailView) titleText else titleText.uppercase()

                                    Box(
                                        modifier = Modifier
                                            .animateContentSize()
                                            .onGloballyPositioned { titleWidth = it.size.width.toFloat() }
                                            .clip(RoundedCornerShape(BxRadius.Md))
                                            .clickable { showDrawer = true }
                                    ) {
                                        androidx.compose.animation.AnimatedContent(
                                            targetState = if (isHome) null else (headerKicker to headerTitle),
                                            transitionSpec = {
                                                // The new title eases in a little after the old one starts leaving, sliding a short
                                                // way with it. Size is snapped here because the Box around it already animates size.
                                                (fadeIn(tween(240, delayMillis = 70)) +
                                                    slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { it / 10 })
                                                    .togetherWith(
                                                        fadeOut(tween(110)) +
                                                            slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { -it / 10 }
                                                    )
                                                    .using(SizeTransform(clip = false) { _, _ -> snap() })
                                            },
                                            label = "headerTitleTransition"
                                        ) { headerTarget ->
                                        if (headerTarget == null) {
                                            // Unique Home Brand Look - BEATRAXUS
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(vertical = 4.dp)
                                            ) {
                                                Text(
                                                    text = "BEAT",
                                                    fontWeight = FontWeight.Black,
                                                    fontSize = 22.sp,
                                                    color = Color.White,
                                                    letterSpacing = 1.sp
                                                )

                                                // Unique Music Planet Icon (Custom drawn for premium look)
                                                Box(
                                                    modifier = Modifier
                                                        .size(28.dp)
                                                        .padding(horizontal = 4.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                                        val centerPoint = Offset(size.width / 2, size.height / 2)
                                                        val planetRadius = size.minDimension * 0.38f

                                                        // 1. Planet Atmosphere Glow
                                                        drawCircle(
                                                            brush = Brush.radialGradient(
                                                                colors = listOf(viewAccentColor.copy(alpha = 0.4f), Color.Transparent),
                                                                center = centerPoint,
                                                                radius = planetRadius * 2.2f
                                                            ),
                                                            radius = planetRadius * 2.2f
                                                        )

                                                        // 2. The Planet Sphere with custom multi-stop gradient
                                                        drawCircle(
                                                            brush = Brush.linearGradient(
                                                                colors = listOf(
                                                                    Color(0xFF00E676), // Home Accent (Green)
                                                                    Color(0xFF00B0FF), // Cyber Blue
                                                                    Color(0xFFD500F9)  // Deep Purple
                                                                ),
                                                                start = Offset.Zero,
                                                                end = Offset(size.width, size.height)
                                                            ),
                                                            radius = planetRadius
                                                        )

                                                        // 3. Saturn-style Planet Ring (Unique touch)
                                                        withTransform({
                                                            rotate(-25f, centerPoint)
                                                        }) {
                                                            drawOval(
                                                                brush = Brush.linearGradient(
                                                                    colors = listOf(
                                                                        Color.White.copy(alpha = 0.1f),
                                                                        Color.White.copy(alpha = 0.8f),
                                                                        Color.White.copy(alpha = 0.1f)
                                                                    )
                                                                ),
                                                                topLeft = Offset(centerPoint.x - planetRadius * 1.7f, centerPoint.y - planetRadius * 0.3f),
                                                                size = Size(planetRadius * 3.4f, planetRadius * 0.6f),
                                                                style = Stroke(width = 1.5.dp.toPx())
                                                            )
                                                        }
                                                    }

                                                    // 4. Unique Music Symbol (Glassy/Neon effect)
                                                    Icon(
                                                        imageVector = Icons.Rounded.MusicNote,
                                                        contentDescription = null,
                                                        modifier = Modifier
                                                            .size(15.dp)
                                                            .graphicsLayer(alpha = 0.99f)
                                                            .drawWithCache {
                                                                onDrawWithContent {
                                                                    drawContent()
                                                                    drawRect(
                                                                        Brush.verticalGradient(
                                                                            colors = listOf(Color.White, Color.White.copy(alpha = 0.8f))
                                                                        ),
                                                                        blendMode = BlendMode.SrcAtop
                                                                    )
                                                                }
                                                            },
                                                        tint = Color.White
                                                    )
                                                }

                                                Text(
                                                    text = "RAXUS",
                                                    fontWeight = FontWeight.Black,
                                                    fontSize = 22.sp,
                                                    color = viewAccentColor,
                                                    letterSpacing = 1.sp
                                                )
                                            }
                                        } else {
                                            Column(
                                                modifier = Modifier.padding(vertical = 2.dp),
                                                horizontalAlignment = Alignment.Start
                                            ) {
                                                // Same look as the Inspect screen header: small accent kicker above a bold title
                                                Text(
                                                    text = headerTarget.first,
                                                    color = viewAccentColor,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Black,
                                                    letterSpacing = 2.sp,
                                                    maxLines = 1
                                                )
                                                com.beatraxus.app.ui.components.AutoFitText(
                                                    text = headerTarget.second,
                                                    fontWeight = FontWeight.Black,
                                                    baseFontSize = 27.sp,
                                                    minFontSize = 14.sp,
                                                    color = Color.White,
                                                    letterSpacing = 1.sp,
                                                    style = androidx.compose.ui.text.TextStyle(
                                                        shadow = Shadow(
                                                            color = viewAccentColor.copy(alpha = 0.55f),
                                                            offset = Offset(0f, 0f),
                                                            blurRadius = 18f
                                                        )
                                                    )
                                                )
                                                Spacer(Modifier.height(3.dp))
                                                if ((uiState.isCloudScanning || uiState.isScanning) && uiState.scanProgress < 1f) {
                                                    LinearProgressIndicator(
                                                        progress = { uiState.scanProgress },
                                                        modifier = Modifier
                                                            .width(60.dp)
                                                            .height(3.dp)
                                                            .clip(CircleShape),
                                                        color = viewAccentColor,
                                                        trackColor = viewAccentColor.copy(alpha = 0.2f),
                                                    )
                                                } else {
                                                    // Small accent underline that fades out, a signature touch under the title
                                                    Box(
                                                        modifier = Modifier
                                                            .width(60.dp)
                                                            .height(3.dp)
                                                            .background(
                                                                Brush.horizontalGradient(
                                                                    listOf(viewAccentColor, viewAccentColor.copy(alpha = 0f))
                                                                ),
                                                                CircleShape
                                                            )
                                                    )
                                                }
                                            }
                                        }
                                        } // end headerTitleTransition
                                    }
                                }
                                } // end !isRichDetailView

                                // Icons on the right (Smart Playlists has its own controls, so no app search icon there)
                                if (uiState.currentView != LibraryView.SMART_PLAYLISTS && uiState.currentView != LibraryView.LIVE_TV) Row(
                                    modifier = Modifier.align(Alignment.CenterEnd).wrapContentSize(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val searchBgColor by animateColorAsState(
                                        targetValue = if (uiState.isSearchActive) AccentBlue.copy(0.15f) else Color.White.copy(0.08f),
                                        label = "searchBg"
                                    )
                                    if (uiState.currentView == LibraryView.RADIO) {
                                        // 3D globe: choose radio by place.
                                        IconButton(
                                            onClick = { showRadioGlobe = !showRadioGlobe },
                                            modifier = Modifier
                                                .size(42.dp)
                                                .clip(CircleShape)
                                                .background(if (showRadioGlobe) AccentBlue.copy(0.15f) else Color.White.copy(0.08f))
                                                .border(0.5.dp, if (showRadioGlobe) AccentBlue.copy(0.4f) else Color.White.copy(0.18f), CircleShape)
                                        ) {
                                            Icon(
                                                Icons.Rounded.Public,
                                                contentDescription = "3D radio globe",
                                                tint = if (showRadioGlobe) AccentBlue else Color.White
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            val nextActive = !uiState.isSearchActive
                                            viewModel.setSearchActive(nextActive)
                                        },
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .background(searchBgColor)
                                            .border(0.5.dp, if (uiState.isSearchActive) AccentBlue.copy(0.4f) else Color.White.copy(0.18f), CircleShape)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Search,
                                            null,
                                            tint = if (uiState.isSearchActive) AccentBlue else Color.White
                                        )
                                    }
                                }
                            }


                            Spacer(Modifier.height(4.dp))

                            // Search field
                            AnimatedVisibility(
                                visible = searchFieldRowVisible,
                                enter = fadeIn(tween(250)) + expandVertically(tween(250)),
                                exit = fadeOut(tween(200)) + shrinkVertically(tween(200)),
                                modifier = Modifier.padding(horizontal = 24.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(46.dp)
                                        .clip(RoundedCornerShape(BxRadius.Lg))
                                        .background(Color.White.copy(0.1f))
                                        .border(1.dp, Color.White.copy(0.15f), RoundedCornerShape(BxRadius.Lg)),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    ) {
                                        Icon(Icons.Rounded.Search, null, tint = Color.White.copy(0.6f), modifier = Modifier.size(22.dp))
                                        Spacer(Modifier.width(12.dp))
                                        BasicTextField(
                                            value = uiState.searchQuery,
                                            onValueChange = { viewModel.setSearchQuery(it) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .focusRequester(searchFocusRequester),
                                            textStyle = androidx.compose.ui.text.TextStyle(
                                                fontFamily = appFontFamily,
                                                color = Color.White,
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            cursorBrush = SolidColor(AccentBlue),
                                            singleLine = true,
                                            decorationBox = { innerTextField ->
                                                Box(contentAlignment = Alignment.CenterStart) {
                                                    if (uiState.searchQuery.isEmpty()) {
                                                        Text(
                                                            "Search songs, artists, albums...",
                                                            color = Color.White.copy(0.4f),
                                                            fontSize = 15.sp
                                                        )
                                                    }
                                                    innerTextField()
                                                }
                                            }
                                        )
                                        // Removed clear button
                                        Spacer(Modifier.width(8.dp))
                                    }
                                }
                            }

                            Spacer(Modifier.height(4.dp))

                            Spacer(Modifier.height(4.dp))

                            // Cloud Sync Status - New location requested
                            androidx.compose.animation.AnimatedVisibility(
                                visible = uiState.currentView == LibraryView.CLOUD && uiState.isCloudScanning && uiState.scanProgress < 1f,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut(),
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                            ) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = Color(0xFF1A73E8).copy(0.12f),
                                    shape = RoundedCornerShape(BxRadius.Md),
                                    border = BorderStroke(1.dp, Color(0xFF1A73E8).copy(0.4f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        CircularProgressIndicator(
                                            progress = { uiState.scanProgress },
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = Color(0xFF1A73E8),
                                            trackColor = Color(0xFF1A73E8).copy(alpha = 0.2f)
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Text(
                                            text = if (uiState.scanProgress > 0f) "Enriching Metadata... ${(uiState.scanProgress * 100).toInt()}%" else "Syncing Cloud Library...",
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            // Shared by the top bar and by the album / artist detail header
                            val libraryActionStrip: @Composable () -> Unit = {
                                        val canShufflePlay = when (uiState.currentView) {
                                            LibraryView.ALBUMS, LibraryView.ARTISTS, LibraryView.FOLDERS,
                                            LibraryView.YEARS, LibraryView.GENRES, LibraryView.PLAYLISTS,
                                            LibraryView.VIDEO_ALL, LibraryView.VIDEO_FOLDERS, LibraryView.VIDEO_FOLDER_DETAIL -> false
                                            else -> true
                                        }

                                        if (uiState.currentView != LibraryView.HOME) {
                                            val isCloud = uiState.currentView == LibraryView.CLOUD
                                            val isSmart = uiState.currentView == LibraryView.SMART_PLAYLISTS
                                            LibraryActionStrip(
                                                showShuffle = canShufflePlay,
                                                onShuffle = {
                                                    if (isSmart) {
                                                        // Shuffle the smart playlist that is currently selected
                                                        if (smartCurrentList.isNotEmpty()) viewModel.playList(smartCurrentList.shuffled(), 0)
                                                    } else {
                                                        viewModel.shuffleAndPlay()
                                                    }
                                                },
                                                actions = listOfNotNull(
                                                    // Recently added / recently played keep their own fixed order, so there is nothing to sort
                                                    if (uiState.currentView == LibraryView.VIDEO_RECENTLY_ADDED ||
                                                        uiState.currentView == LibraryView.VIDEO_RECENTLY_PLAYED
                                                    ) null else StripAction(
                                                        icon = if (isCloud || isSmart) Icons.Rounded.FilterList else Icons.AutoMirrored.Rounded.Sort,
                                                        contentDescription = if (isCloud || isSmart) "Filter" else "Sort",
                                                        accent = LibraryStripActive,
                                                        selected = activeMainSheet == MainSheetType.SORT,
                                                        onClick = { r -> sortAnchor = r; activeMainSheet = MainSheetType.SORT }
                                                    ),
                                                    // Cloud accounts don't apply to smart playlists
                                                    if (isSmart) null else StripAction(
                                                        icon = Icons.Rounded.Cloud,
                                                        contentDescription = "Cloud",
                                                        accent = LibraryStripActive,
                                                        selected = activeMainSheet == MainSheetType.CLOUD,
                                                        onClick = { r -> cloudAnchor = r; activeMainSheet = MainSheetType.CLOUD }
                                                    ),
                                                    StripAction(
                                                        icon = Icons.Rounded.GridView,
                                                        contentDescription = "Layout density",
                                                        accent = LibraryStripActive,
                                                        selected = activeMainSheet == MainSheetType.DENSITY,
                                                        onClick = { r -> densityAnchor = r; activeMainSheet = MainSheetType.DENSITY }
                                                    )
                                                )
                                            )
                                        }
                            }

                            // OTT-style header shared by the album and artist detail screens
                            val detailHeader: @Composable () -> Unit = {
                                val libraryArtists = remember(artists) { com.beatraxus.app.ui.components.libraryArtistLookup(artists) }
                                val localYear = songs.firstOrNull { it.year > 0 }?.year
                                val onlineMeta: String? = if (isAlbumDetail) {
                                    listOfNotNull(
                                        onlineAlbum?.genre,
                                        if (localYear == null) onlineAlbum?.year?.toString() else null,
                                        onlineAlbum?.trackCount?.let { "$it tracks" }
                                    ).joinToString(" • ").ifBlank { null }
                                } else {
                                    listOfNotNull(
                                        onlineArtist?.description?.replaceFirstChar { it.uppercase() },
                                        onlineArtist?.fans?.let { "${com.beatraxus.app.ui.components.formatCount(it)} fans" }
                                    ).joinToString(" • ").ifBlank { null }
                                }
                                val artistLineContent: (@Composable () -> Unit)? =
                                    if (isAlbumDetail && detailAlbumArtists.isNotEmpty()) ({
                                        com.beatraxus.app.ui.components.AlbumArtistLine(
                                            names = detailAlbumArtists,
                                            libraryArtists = libraryArtists,
                                            onArtistClick = { viewModel.openArtistFromAlbum(it) }
                                        )
                                    }) else null
                                com.beatraxus.app.ui.components.LibraryDetailHeader(
                                    title = uiState.selectedItemName ?: if (isAlbumDetail) "ALBUM" else "ARTIST",
                                    artModels = detailArtModels,
                                    isArtist = !isAlbumDetail,
                                    localMeta = com.beatraxus.app.ui.components.detailSubtitle(songs, isArtist = !isAlbumDetail),
                                    onlineMeta = onlineMeta,
                                    about = if (isAlbumDetail) onlineAlbum?.about else onlineArtist?.bio,
                                    aboutSource = if ((if (isAlbumDetail) onlineAlbum?.about else onlineArtist?.bio) != null) "Wikipedia" else null,
                                    aboutUrl = if (isAlbumDetail) onlineAlbum?.wikiUrl else onlineArtist?.wikiUrl,
                                    artistLine = artistLineContent
                                ) {
                                    if (!uiState.isMultiSelectMode) libraryActionStrip()
                                }
                            }

                            // Smart playlist chips: above the top icon strip, always visible (only the strip hides on scroll)
                            if (uiState.currentView == LibraryView.SMART_PLAYLISTS && !minimalPage) {
                                com.beatraxus.app.features.SmartPlaylistChips(
                                    lists = smartLists,
                                    selectedOrdinal = smartKindOrdinal,
                                    onSelectedOrdinalChange = { smartKindOrdinal = it }
                                )
                            }

                            // Action Icons Row
                            AnimatedVisibility(
                                // Radio has its own screen without the shuffle / sort / cloud / density strip.
                                visible = !minimalPage && (headerVisible || activeItemsCount <= 8) && uiState.currentView != LibraryView.HOME && uiState.currentView != LibraryView.RADIO &&
                                    uiState.currentView != LibraryView.LIVE_TV &&
                                    (!isRichDetailView || uiState.isMultiSelectMode),
                                enter = fadeIn(tween(250)) + expandVertically(tween(250)),
                                exit = fadeOut(tween(200)) + shrinkVertically(tween(200))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp)
                                ) {
                                    if (uiState.isMultiSelectMode) {
                                        MultiSelectActionBar(
                                            showDelete = uiState.currentView != LibraryView.CLOUD,
                                            onSelectAll = {
                                                if (uiState.currentView == LibraryView.SMART_PLAYLISTS) {
                                                    viewModel.toggleSelectSongs(smartCurrentList.map { it.id })
                                                } else viewModel.selectAll()
                                            },
                                            onDelete = { viewModel.deleteSelected() },
                                            onPlayNext = { viewModel.playNextSelected() },
                                            onAddToPlaylist = {
                                                playlistDialogSong = null
                                                showPlaylistDialog = true
                                            },
                                            onShare = { viewModel.shareSelected() },
                                            showHide = uiState.currentView in listOf(
                                                LibraryView.ALL_SONGS, LibraryView.ALBUM_DETAIL, LibraryView.ARTIST_DETAIL,
                                                LibraryView.FOLDER_DETAIL, LibraryView.YEAR_DETAIL, LibraryView.GENRE_DETAIL,
                                                LibraryView.PLAYLIST_DETAIL, LibraryView.FAVORITES, LibraryView.RECENTLY_ADDED,
                                                LibraryView.RECENTLY_PLAYED, LibraryView.CLOUD, LibraryView.SMART_PLAYLISTS
                                            ),
                                            onHide = { viewModel.hideSelectedSongs() }
                                        )
                                    } else {
                                        libraryActionStrip()
                                    }
                                }
                            }

                            // Content Area
                            Box(
                                Modifier
                                    .weight(1f)
                                    .pinchToZoom(
                                        // The radio globe zooms itself.
                                        enabled = !(showRadioGlobe && uiState.currentView == LibraryView.RADIO),
                                        onZoomIn  = {
                                            val isGrid = uiState.currentView in listOf(
                                                LibraryView.ALBUMS, LibraryView.ARTISTS, LibraryView.FOLDERS,
                                                LibraryView.YEARS, LibraryView.GENRES, LibraryView.PLAYLISTS
                                            )
                                            val isVideo = uiState.currentView in listOf(
                                                LibraryView.VIDEO_ALL, LibraryView.VIDEO_FOLDERS,
                                                LibraryView.VIDEO_RECENTLY_ADDED, LibraryView.VIDEO_RECENTLY_PLAYED,
                                                LibraryView.VIDEO_FOLDER_DETAIL
                                            )
                                            
                                            if (isVideo) {
                                                videoLayoutDensity = (videoLayoutDensity - 1).coerceAtLeast(1)
                                            } else if (isGrid) {
                                                categoryGridColumns = (categoryGridColumns - 1).coerceAtLeast(1)
                                            } else {
                                                trackLayoutDensity = (trackLayoutDensity - 1).coerceAtLeast(1)
                                            }
                                        },
                                        onZoomOut = {
                                            val isGrid = uiState.currentView in listOf(
                                                LibraryView.ALBUMS, LibraryView.ARTISTS, LibraryView.FOLDERS,
                                                LibraryView.YEARS, LibraryView.GENRES, LibraryView.PLAYLISTS
                                            )
                                            val isVideo = uiState.currentView in listOf(
                                                LibraryView.VIDEO_ALL, LibraryView.VIDEO_FOLDERS,
                                                LibraryView.VIDEO_RECENTLY_ADDED, LibraryView.VIDEO_RECENTLY_PLAYED,
                                                LibraryView.VIDEO_FOLDER_DETAIL
                                            )
                                            
                                            if (isVideo) {
                                                videoLayoutDensity = (videoLayoutDensity + 1).coerceAtMost(4)
                                            } else if (isGrid) {
                                                categoryGridColumns = (categoryGridColumns + 1).coerceAtMost(5)
                                            } else {
                                                trackLayoutDensity = (trackLayoutDensity + 1).coerceAtMost(6)
                                            }
                                        }
                                    )
                            ) {
                                // Normal Content
                                Box(modifier = Modifier.fillMaxSize()) {
                                    androidx.compose.animation.AnimatedContent(
                                        targetState = uiState.isSearchActive && uiState.searchQuery.isNotEmpty(),
                                        transitionSpec = {
                                            (fadeIn(animationSpec = tween(300)) +
                                                    scaleIn(initialScale = 0.98f, animationSpec = tween(300))
                                                    ).togetherWith(
                                                    fadeOut(animationSpec = tween(250))
                                                )
                                        },
                                        label = "searchContentTransition"
                                    ) { isSearching ->
                                        if (isSearching) {
                                            // Search Results logic
                                            Box(modifier = Modifier.fillMaxSize().background(Color.Transparent)) {
                                                LazyColumn(
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentPadding = PaddingValues(bottom = 120.dp)
                                                ) {
                                                    var songIndex = 1
                                                    searchResults.forEachIndexed { index, item ->
                                                        when (item) {
                                                            is String -> {
                                                                item(key = "header_${item}_$index") {
                                                                    songIndex = 1
                                                                    Surface(
                                                                        color = Color.White.copy(alpha = 0.15f),
                                                                        shape = RoundedCornerShape(BxRadius.Sm),
                                                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)),
                                                                        modifier = Modifier.padding(16.dp, 16.dp, 16.dp, 8.dp)
                                                                    ) {
                                                                        Text(
                                                                            text = item,
                                                                            color = Color.White,
                                                                            fontSize = 12.sp,
                                                                            fontWeight = FontWeight.Black,
                                                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                                                                        )
                                                                    }
                                                                }
                                                            }
                                                            is com.beatraxus.app.model.Song -> {
                                                                val currentNumber = songIndex++
                                                                item(key = "song_${item.id}") {
                                                                    Box(modifier = Modifier.padding(horizontal = 8.dp).animateItem()) {
                                                                        SongListItem(
                                                                            song = item,
                                                                            trackNumber = currentNumber,
                                                                            isPlaying = uiState.currentSong?.id == item.id,
                                                                            onClick = {
                                                                                if (uiState.isMultiSelectMode) {
                                                                                    viewModel.toggleSongSelection(item.id)
                                                                                } else {
                                                                                    viewModel.playSong(item)
                                                                                }
                                                                            },
                                                                            isMultiSelectMode = uiState.isMultiSelectMode,
                                                                            isSelected = uiState.selectedIds.contains(item.id),
                                                                            onMoreClick = { selectedSongForOptions = item },
                                                                            onLongClick = {
                                                                                if (!uiState.isMultiSelectMode) {
                                                                                    viewModel.setMultiSelectMode(true)
                                                                                    viewModel.toggleSongSelection(item.id)
                                                                                }
                                                                            },
                                                                            isCompact = isCompactList
                                                                        )
                                                                    }
                                                                }
                                                            }
                                                            is Triple<*, *, *> -> {
                                                                val title = item.first as String
                                                                val artist = item.second as String
                                                                val art = item.third as android.net.Uri?
                                                                item(key = "album_$title") {
                                                                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).animateItem()) {
                                                                        LibraryGridItem(title, artist, art, onClick = {
                                                                            viewModel.setLibraryView(LibraryView.ALBUM_DETAIL, title)
                                                                        })
                                                                    }
                                                                }
                                                            }
                                                            is Pair<*, *> -> {
                                                                val name = item.first as String
                                                                val art = item.second as android.net.Uri?
                                                                item(key = "artist_$name") {
                                                                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).animateItem()) {
                                                                        LibraryGridItem(name, "Artist", art, onClick = {
                                                                            viewModel.setLibraryView(LibraryView.ARTIST_DETAIL, name)
                                                                        })
                                                                    }
                                                                }
                                                            }
                                                            is com.beatraxus.app.model.Video -> {
                                                                item(key = "video_${item.id}") {
                                                                    Box(modifier = Modifier.padding(horizontal = 8.dp).animateItem()) {
                                                                        com.beatraxus.app.ui.screens.library.VideoListItem(
                                                                            video = item,
                                                                            isSelected = uiState.selectedIds.contains(item.id),
                                                                            isMultiSelectMode = uiState.isMultiSelectMode,
                                                                            onClick = {
                                                                                if (uiState.isMultiSelectMode) viewModel.toggleItemSelection(item.id)
                                                                                else viewModel.playVideo(item)
                                                                            },
                                                                            onLongClick = {
                                                                                if (uiState.isMultiSelectMode) viewModel.toggleItemSelection(item.id)
                                                                                else selectedVideoForOptions = item
                                                                            }
                                                                        )
                                                                    }
                                                                }
                                                            }
                                                            is com.beatraxus.app.model.VideoFolder -> {
                                                                item(key = "vfolder_${item.path}") {
                                                                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).animateItem()) {
                                                                        LibraryGridItem(item.name, "${item.videoCount} videos", item.previewThumbnails.firstOrNull(), onClick = {
                                                                            viewModel.navigateToVideoFolder(item.path, item.name)
                                                                        })
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        } else {
                                            // Normal Content
                                        androidx.compose.animation.AnimatedContent(
                                            targetState = uiState.currentView to uiState.playbackMode,
                                            transitionSpec = {
                                                // Both screens stay composed while switching, so keep it cheap: a fade plus a short
                                                // upward slide (both run in the layer phase), no scaling of the whole page and no
                                                // animated size (that re-measured it every frame). The new page starts easing in as
                                                // the drawer finishes closing, so the page change reads as one motion with it.
                                                (fadeIn(tween(280, delayMillis = 50, easing = LinearOutSlowInEasing)) +
                                                    slideInVertically(tween(320, easing = FastOutSlowInEasing)) { it / 32 })
                                                    .togetherWith(fadeOut(animationSpec = tween(110)))
                                                    .using(SizeTransform(clip = false) { _, _ -> snap() })
                                            },
                                            label = "viewTransition"
                                        ) { (targetView, _) ->
                                            when (targetView) {
                                                LibraryView.HOME -> {
                                                    CompositionLocalProvider(LocalVideoMinimal provides uiState.appearance.isMinimal) {
                                                        com.beatraxus.app.ui.theme.ProvideIconStyle(
                                                            if (uiState.playbackMode == com.beatraxus.app.model.PlaybackMode.VIDEO) uiState.appearance.videoIconStyle
                                                            else uiState.appearance.homeIconStyle
                                                        ) {
                                                            HomeScreen(viewModel, uiState, homeListState, onNavigateToSettings, onOpenDrawer = { showDrawer = true })
                                                        }
                                                    }
                                                }
                                                LibraryView.CLOUD -> {
                                                    val accounts = uiState.driveAccounts.isNotEmpty() ||
                                                        uiState.dropboxAccounts.isNotEmpty() ||
                                                        uiState.boxAccounts.isNotEmpty() ||
                                                        uiState.nextcloudAccounts.isNotEmpty()
                                                    val tgChannels = uiState.telegramChannels
                                                    if (!accounts && tgChannels.isEmpty()) {
                                                        Column(Modifier.fillMaxSize(), horizontalAlignment=Alignment.CenterHorizontally, verticalArrangement=Arrangement.Center) {
                                                            Icon(Icons.Rounded.Cloud, null, tint=Color(0xFF1A73E8), modifier=Modifier.size(64.dp))
                                                            Spacer(Modifier.height(16.dp))
                                                            Text("No Cloud accounts or Telegram channels connected", color=Color.White.copy(0.6f), textAlign=TextAlign.Center)
                                                            Text("Add an account in Settings", color=Color.White.copy(0.3f), fontSize=13.sp, textAlign=TextAlign.Center)
                                                        }
                                                    } else if (songs.isEmpty()) {
                                                        if (uiState.isCloudScanning) {
                                                            Column(Modifier.fillMaxSize(), horizontalAlignment=Alignment.CenterHorizontally, verticalArrangement=Arrangement.Center) {
                                                                CircularProgressIndicator(color=Color(0xFF1A73E8))
                                                                Spacer(Modifier.height(16.dp))
                                                                Text("Scanning Cloud Library...", color=Color.White.copy(0.6f), textAlign=TextAlign.Center)
                                                                Text("This may take a moment depending on your library size", color=Color.White.copy(0.3f), fontSize=12.sp, textAlign=TextAlign.Center)
                                                            }
                                                        } else {
                                                            Column(Modifier.fillMaxSize(), horizontalAlignment=Alignment.CenterHorizontally, verticalArrangement=Arrangement.Center) {
                                                                Icon(Icons.Rounded.SearchOff, null, tint=Color.White.copy(0.3f), modifier=Modifier.size(64.dp))
                                                                Spacer(Modifier.height(16.dp))
                                                                Text("No music found in your Cloud Account", color=Color.White.copy(0.6f), textAlign=TextAlign.Center)
                                                                Text("Try clicking 'Sync' in Settings if you have new files", color=Color.White.copy(0.3f), fontSize=12.sp, textAlign=TextAlign.Center)
                                                            }
                                                        }
                                                    } else {
                                                        val albumCount = remember(songs) { songs.map { it.album }.distinct().size }
                                                        val artistCount = remember(songs) { songs.map { it.artist }.distinct().size }
                                                        var showSyncConfirm by remember { mutableStateOf(false) }

                                                        if (showSyncConfirm) {
                                                            AlertDialog(
                                                                onDismissRequest = { showSyncConfirm = false },
                                                                title = { Text("Sync Cloud Account?") },
                                                                text = { Text("Do you want to scan your Cloud Account for new music? This may take some time.") },
                                                                confirmButton = {
                                                                    TextButton(onClick = {
                                                                        showSyncConfirm = false
                                                                        viewModel.refreshCloudLibrary()
                                                                    }) {
                                                                        Text("Sync", color = Color(0xFF1A73E8))
                                                                    }
                                                                },
                                                                dismissButton = {
                                                                    TextButton(onClick = { showSyncConfirm = false }) {
                                                                        Text("Cancel", color = Color.White.copy(0.6f))
                                                                    }
                                                                },
                                                                containerColor = bgTone(0xFF1C1C1E),
                                                                titleContentColor = Color.White,
                                                                textContentColor = Color.White.copy(0.7f)
                                                            )
                                                        }

                                                        Box(Modifier.fillMaxSize()) {
                                                            LazyColumn(state=cloudListState, modifier = Modifier.fillMaxSize(), contentPadding=PaddingValues(bottom=120.dp)) {
                                                                item {
                                                                    Column {
                                                                        androidx.compose.animation.AnimatedVisibility(
                                                                    visible = false, // Moved to main UI stack above
                                                                    enter = expandVertically() + fadeIn(),
                                                                    exit = shrinkVertically() + fadeOut()
                                                                ) {
                                                                    // Placeholder to keep indexing stable during transition
                                                                }
                                                                    }
                                                                }

                                                                item {
                                                                    Column(
                                                                        modifier = Modifier
                                                                            .fillMaxWidth()
                                                                            .padding(top = 20.dp, bottom = 10.dp),
                                                                        horizontalAlignment = Alignment.CenterHorizontally
                                                                    ) {
                                                                        Row(
                                                                            modifier = Modifier
                                                                                .fillMaxWidth()
                                                                                .padding(horizontal = 16.dp),
                                                                            horizontalArrangement = Arrangement.SpaceEvenly,
                                                                            verticalAlignment = Alignment.CenterVertically
                                                                        ) {
                                                                            StatItem(Icons.Rounded.MusicNote, songs.size.toString(), "Songs", Color(0xFFFF4081))
                                                                            StatItem(Icons.Rounded.Album, albumCount.toString(), "Albums", Color(0xFFB2FF59))
                                                                            StatItem(Icons.Rounded.Person, artistCount.toString(), "Artists", Color(0xFF7C4DFF))
                                                                        }
                                                                    }
                                                                }
                                                                itemsIndexed(songs, key={_,s->s.id}) { index, song ->
                                                                    Box(Modifier.animateItem()) {
                                                                        SongListItem(
                                                                            song = song, isPlaying = uiState.isPlaying && uiState.currentSong?.id == song.id,
                                                                            trackNumber = index + 1, isCompact = isCompactList,
                                                                            onClick = {
                                                                                if (uiState.isMultiSelectMode) {
                                                                                    viewModel.toggleSongSelection(song.id)
                                                                                } else {
                                                                                    viewModel.playSong(song)
                                                                                }
                                                                            },
                                                                            isMultiSelectMode = uiState.isMultiSelectMode,
                                                                            isSelected = uiState.selectedIds.contains(song.id),
                                                                            onMoreClick = { selectedSongForOptions = song },
                                                                            onLongClick = {
                                                                                if (!uiState.isMultiSelectMode) {
                                                                                    viewModel.setMultiSelectMode(true)
                                                                                    viewModel.toggleSongSelection(song.id)
                                                                                }
                                                                            }
                                                                        )
                                                                    }
                                                                }
                                                            }

                                                            if (songs.size > 20) {
                                                                val songTitles = remember(songs) {
                                                                    songs.map { it.title }
                                                                }
                                                                AlphabetScroller(
                                                                    modifier = Modifier
                                                                        .align(Alignment.CenterEnd)
                                                                        .padding(end = 4.dp, top = 20.dp, bottom = 120.dp),
                                                                    items = songTitles,
                                                                    onScrollTo = { targetIndex: Int ->
                                                                        scope.launch {
                                                                            cloudListState.scrollToItem(targetIndex)
                                                                        }
                                                                    }
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                                LibraryView.ALBUMS -> {
                                                    val isGridView = trackLayoutDensity <= 2 // In this view, zoom affects item size but not layout type, OR we can implement something similar
                                                    if (minimalPage) MinimalAlbumsPage(
                                                        albums = albums, songs = songs, actions = minimalActions,
                                                        onOpen = { viewModel.setLibraryView(LibraryView.ALBUM_DETAIL, it) },
                                                        onLongPress = { viewModel.setMultiSelectMode(true); viewModel.toggleItemSelection(it) }
                                                    ) else Box(Modifier.fillMaxSize()) {
                                                        LazyVerticalGrid(
                                                            state = albumsGridState,
                                                            columns = GridCells.Fixed(categoryGridColumns.coerceIn(1, 5)),
                                                            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 120.dp),
                                                            horizontalArrangement = Arrangement.spacedBy(if (categoryGridColumns >= 3) 8.dp else 16.dp),
                                                            verticalArrangement = Arrangement.spacedBy(if (categoryGridColumns >= 3) 8.dp else 16.dp)
                                                        ) {
                                                            items(albums, key = { it.first + it.second }) { album ->
                                                                Box(Modifier.animateItem()) {
                                                                    LibraryGridItem(
                                                                        title = album.first,
                                                                        subtitle = album.second,
                                                                        artUri = album.third,
                                                                        isSelected = uiState.selectedIds.contains(album.first),
                                                                        isMultiSelectMode = uiState.isMultiSelectMode,
                                                                        onClick = {
                                                                            if (uiState.isMultiSelectMode) {
                                                                                viewModel.toggleItemSelection(album.first)
                                                                            } else {
                                                                                viewModel.setLibraryView(LibraryView.ALBUM_DETAIL, album.first)
                                                                            }
                                                                        },
                                                                        onLongClick = {
                                                                            if (!uiState.isMultiSelectMode) {
                                                                                viewModel.setMultiSelectMode(true)
                                                                                viewModel.toggleItemSelection(album.first)
                                                                            }
                                                                        }
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                                LibraryView.ALBUM_DETAIL -> {
                                                    val albumSongs = songs
                                                    val albumPopular = remember(albumSongs, favorites, detailRecent) { popularSongsOf(albumSongs, favorites, detailRecent) }
                                                    val albumHeaderCount = detailHeaderItemCount(albumPopular.size)
                                                    val isListView = trackLayoutDensity <= 2
                                                    AnimatedContent(
                                                        targetState = isListView,
                                                        transitionSpec = {
                                                            (fadeIn(tween(200)) + scaleIn(initialScale = 0.98f, animationSpec = tween(200)))
                                                                .togetherWith(fadeOut(tween(150)))
                                                        },
                                                        label = "albumDetailTransition"
                                                    ) { targetIsListView ->
                                                        Box(Modifier.fillMaxSize()) {
                                                            if (targetIsListView) {
                                                                LazyColumn(
                                                                    state = albumDetailListState,
                                                                    modifier = Modifier.fillMaxSize(),
                                                                    contentPadding = PaddingValues(
                                                                        top = 8.dp,
                                                                        bottom = paddingValues.calculateBottomPadding() + 120.dp,
                                                                        end = 0.dp
                                                                    )
                                                                ) {
item(key = "detail_header") {
detailHeader()
}
if (albumPopular.isNotEmpty()) {
    item(key = "detail_popular_label") { DetailSectionLabel("Popular") }
    itemsIndexed(albumPopular, key = { _, s -> "pop_" + s.id }) { pIndex, song ->
        Box(Modifier.padding(end = 28.dp)) {
SongListItem(
    song = song,
    isPlaying = uiState.isPlaying && uiState.currentSong?.id == song.id,
    trackNumber = pIndex + 1,
    onClick = {
        if (uiState.isMultiSelectMode) viewModel.toggleSongSelection(song.id)
        else viewModel.playSong(song)
    },
    isMultiSelectMode = uiState.isMultiSelectMode,
    isSelected = uiState.selectedIds.contains(song.id),
    onMoreClick = { selectedSongForOptions = song },
    onLongClick = {
        if (!uiState.isMultiSelectMode) {
            viewModel.setMultiSelectMode(true)
            viewModel.toggleSongSelection(song.id)
        }
    },
    isCompact = trackLayoutDensity == 2
)
        }
    }
    item(key = "detail_all_label") { DetailSectionLabel("All songs") }
}
itemsIndexed(albumSongs, key = { _, song -> song.id }) { index, song ->
    Box(Modifier.animateItem().padding(end = 28.dp)) {
                                                                    SongListItem(
                                                                                song = song,
                                                                                isPlaying = uiState.isPlaying && uiState.currentSong?.id == song.id,
                                                                                trackNumber = index + 1,
                                                                                onClick = {
                                                                                    if (uiState.isMultiSelectMode) {
                                                                                        viewModel.toggleSongSelection(song.id)
                                                                                    } else {
                                                                                        viewModel.playSong(song)
                                                                                    }
                                                                                },
                                                                                isMultiSelectMode = uiState.isMultiSelectMode,
                                                                                isSelected = uiState.selectedIds.contains(song.id),
                                                                                onMoreClick = {
                                                                                    selectedSongForOptions = song
                                                                                },
                                                                                onLongClick = {
                                                                                    if (!uiState.isMultiSelectMode) {
                                                                                        viewModel.setMultiSelectMode(true)
                                                                                        viewModel.toggleSongSelection(song.id)
                                                                                    }
                                                                                },
                                                                                isCompact = trackLayoutDensity == 2
                                                                            )
                                                                        }
                                                                    }
                                                                }

                                                                val albumShowAz by remember { derivedStateOf { albumDetailListState.firstVisibleItemIndex >= 1 } }
androidx.compose.animation.AnimatedVisibility(
    visible = albumSongs.size > 20 && albumShowAz,
    enter = fadeIn(),
    exit = fadeOut(),
    modifier = Modifier
        .align(Alignment.CenterEnd)
        .padding(end = 4.dp, top = 20.dp, bottom = 120.dp)
) {
    val songTitles = remember(albumSongs) { albumSongs.map { it.title } }
    AlphabetScroller(
        items = songTitles,
        onScrollToTop = { scope.launch { albumDetailListState.scrollToItem(0) } },
        onScrollTo = { targetIndex: Int ->
            scope.launch { albumDetailListState.scrollToItem(targetIndex + albumHeaderCount) }
        }
    )
}
                                                            } else {
                                                                LazyVerticalGrid(
                                                                    state = albumDetailGridState,
                                                                    columns = GridCells.Fixed(trackLayoutDensity.coerceIn(1, 6)),
                                                                    contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 120.dp),
                                                                    horizontalArrangement = Arrangement.spacedBy(if (trackLayoutDensity >= 3) 8.dp else 16.dp),
                                                                    verticalArrangement = Arrangement.spacedBy(if (trackLayoutDensity >= 3) 8.dp else 16.dp)
                                                                ) {
                                                                    item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }, key = "detail_header") {
detailHeader()
}
items(albumSongs, key = { it.id }) { song ->
                                                                        Box(Modifier.animateItem()) {
                                                                            SongGridItem(
                                                                                song = song,
                                                                                isCurrent = uiState.currentSong?.id == song.id,
                                                                                isPlaying = uiState.isPlaying && uiState.currentSong?.id == song.id,
                                                                                isSelected = uiState.selectedIds.contains(song.id),
                                                                                isMultiSelectMode = uiState.isMultiSelectMode,
                                                                                onClick = {
                                                                                    if (uiState.isMultiSelectMode) {
                                                                                        viewModel.toggleSongSelection(song.id)
                                                                                    } else {
                                                                                        viewModel.playSong(song)
                                                                                    }
                                                                                },
                                                                                onLongClick = {
                                                                                    if (!uiState.isMultiSelectMode) {
                                                                                        viewModel.setMultiSelectMode(true)
                                                                                        viewModel.toggleSongSelection(song.id)
                                                                                    }
                                                                                },
                                                                                isCompact = trackLayoutDensity >= 5
                                                                            )
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                                LibraryView.ARTISTS -> {
                                                    if (minimalPage) MinimalArtistsPage(
                                                        artists = artists, actions = minimalActions,
                                                        onOpen = { viewModel.setLibraryView(LibraryView.ARTIST_DETAIL, it) },
                                                        onLongPress = { viewModel.setMultiSelectMode(true); viewModel.toggleItemSelection(it) }
                                                    ) else Box(Modifier.fillMaxSize()) {
                                                        LazyVerticalGrid(
                                                            state = artistsGridState,
                                                            columns = GridCells.Fixed(categoryGridColumns.coerceIn(1, 5)),
                                                            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 120.dp),
                                                            horizontalArrangement = Arrangement.spacedBy(if (categoryGridColumns >= 3) 8.dp else 16.dp),
                                                            verticalArrangement = Arrangement.spacedBy(if (categoryGridColumns >= 3) 8.dp else 16.dp)
                                                        ) {
                                                            items(artists, key = { it.first }) { artist ->
                                                                Box(Modifier.animateItem()) {
                                                                    LibraryGridItem(
                                                                        title = artist.first,
                                                                        subtitle = artist.second,
                                                                        artUri = artist.third,
                                                                        isArtistTile = true,
                                                                        isSelected = uiState.selectedIds.contains(artist.first),
                                                                        isMultiSelectMode = uiState.isMultiSelectMode,
                                                                        onClick = {
                                                                            if (uiState.isMultiSelectMode) {
                                                                                viewModel.toggleItemSelection(artist.first)
                                                                            } else {
                                                                                viewModel.setLibraryView(LibraryView.ARTIST_DETAIL, artist.first)
                                                                            }
                                                                        },
                                                                        onLongClick = {
                                                                            if (!uiState.isMultiSelectMode) {
                                                                                viewModel.setMultiSelectMode(true)
                                                                                viewModel.toggleItemSelection(artist.first)
                                                                            }
                                                                        }
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                                LibraryView.ARTIST_DETAIL -> {
                                                    val artistSongs = songs
                                                    val artistPopular = remember(artistSongs, favorites, detailRecent) { popularSongsOf(artistSongs, favorites, detailRecent) }
                                                    val artistHeaderCount = detailHeaderItemCount(artistPopular.size)
                                                    val isListView = trackLayoutDensity <= 2
                                                    AnimatedContent(
                                                        targetState = isListView,
                                                        transitionSpec = {
                                                            (fadeIn(tween(200)) + scaleIn(initialScale = 0.98f, animationSpec = tween(200)))
                                                                .togetherWith(fadeOut(tween(150)))
                                                        },
                                                        label = "artistDetailTransition"
                                                    ) { targetIsListView ->
                                                        Box(Modifier.fillMaxSize()) {
                                                            if (targetIsListView) {
                                                                LazyColumn(
                                                                    state = artistDetailListState,
                                                                    modifier = Modifier.fillMaxSize(),
                                                                    contentPadding = PaddingValues(
                                                                        top = 8.dp,
                                                                        bottom = paddingValues.calculateBottomPadding() + 120.dp,
                                                                        end = 0.dp
                                                                    )
                                                                ) {
item(key = "detail_header") {
detailHeader()
}
if (artistPopular.isNotEmpty()) {
    item(key = "detail_popular_label") { DetailSectionLabel("Popular") }
    itemsIndexed(artistPopular, key = { _, s -> "pop_" + s.id }) { pIndex, song ->
        Box(Modifier.padding(end = 28.dp)) {
SongListItem(
    song = song,
    isPlaying = uiState.isPlaying && uiState.currentSong?.id == song.id,
    trackNumber = pIndex + 1,
    onClick = {
        if (uiState.isMultiSelectMode) viewModel.toggleSongSelection(song.id)
        else viewModel.playSong(song)
    },
    isMultiSelectMode = uiState.isMultiSelectMode,
    isSelected = uiState.selectedIds.contains(song.id),
    onMoreClick = { selectedSongForOptions = song },
    onLongClick = {
        if (!uiState.isMultiSelectMode) {
            viewModel.setMultiSelectMode(true)
            viewModel.toggleSongSelection(song.id)
        }
    },
    isCompact = trackLayoutDensity == 2
)
        }
    }
    item(key = "detail_all_label") { DetailSectionLabel("All songs") }
}
itemsIndexed(artistSongs, key = { _, song -> song.id }) { index, song ->
    Box(Modifier.animateItem().padding(end = 28.dp)) {
                                                                    SongListItem(
                                                                                song = song,
                                                                                isPlaying = uiState.isPlaying && uiState.currentSong?.id == song.id,
                                                                                trackNumber = index + 1,
                                                                                onClick = {
                                                                                    if (uiState.isMultiSelectMode) {
                                                                                        viewModel.toggleSongSelection(song.id)
                                                                                    } else {
                                                                                        viewModel.playSong(song)
                                                                                    }
                                                                                },
                                                                                isMultiSelectMode = uiState.isMultiSelectMode,
                                                                                isSelected = uiState.selectedIds.contains(song.id),
                                                                                onMoreClick = {
                                                                                    selectedSongForOptions = song
                                                                                },
                                                                                onLongClick = {
                                                                                    if (!uiState.isMultiSelectMode) {
                                                                                        viewModel.setMultiSelectMode(true)
                                                                                        viewModel.toggleSongSelection(song.id)
                                                                                    }
                                                                                },
                                                                                isCompact = trackLayoutDensity == 2
                                                                            )
                                                                        }
                                                                    }
                                                                }

                                                                val artistShowAz by remember { derivedStateOf { artistDetailListState.firstVisibleItemIndex >= 1 } }
androidx.compose.animation.AnimatedVisibility(
    visible = artistSongs.size > 20 && artistShowAz,
    enter = fadeIn(),
    exit = fadeOut(),
    modifier = Modifier
        .align(Alignment.CenterEnd)
        .padding(end = 4.dp, top = 20.dp, bottom = 120.dp)
) {
    val songTitles = remember(artistSongs) { artistSongs.map { it.title } }
    AlphabetScroller(
        items = songTitles,
        onScrollToTop = { scope.launch { artistDetailListState.scrollToItem(0) } },
        onScrollTo = { targetIndex: Int ->
            scope.launch { artistDetailListState.scrollToItem(targetIndex + artistHeaderCount) }
        }
    )
}
                                                            } else {
                                                                LazyVerticalGrid(
                                                                    state = artistDetailGridState,
                                                                    columns = GridCells.Fixed(trackLayoutDensity.coerceIn(1, 6)),
                                                                    contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 120.dp),
                                                                    horizontalArrangement = Arrangement.spacedBy(if (trackLayoutDensity >= 3) 8.dp else 16.dp),
                                                                    verticalArrangement = Arrangement.spacedBy(if (trackLayoutDensity >= 3) 8.dp else 16.dp)
                                                                ) {
                                                                    item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }, key = "detail_header") {
detailHeader()
}
items(artistSongs, key = { it.id }) { song ->
                                                                        Box(Modifier.animateItem()) {
                                                                            SongGridItem(
                                                                                song = song,
                                                                                isCurrent = uiState.currentSong?.id == song.id,
                                                                                isPlaying = uiState.isPlaying && uiState.currentSong?.id == song.id,
                                                                                isSelected = uiState.selectedIds.contains(song.id),
                                                                                isMultiSelectMode = uiState.isMultiSelectMode,
                                                                                onClick = {
                                                                                    if (uiState.isMultiSelectMode) {
                                                                                        viewModel.toggleSongSelection(song.id)
                                                                                    } else {
                                                                                        viewModel.playSong(song)
                                                                                    }
                                                                                },
                                                                                onLongClick = {
                                                                                    if (!uiState.isMultiSelectMode) {
                                                                                        viewModel.setMultiSelectMode(true)
                                                                                        viewModel.toggleSongSelection(song.id)
                                                                                    }
                                                                                },
                                                                                isCompact = trackLayoutDensity >= 5
                                                                            )
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                                LibraryView.FOLDERS -> {
                                                    if (minimalPage) MinimalFoldersPage(
                                                        folders = folders, songs = songs, actions = minimalActions,
                                                        onOpen = { path, name -> viewModel.navigateToFolder(path, name) },
                                                        onLongPress = { viewModel.setMultiSelectMode(true); viewModel.toggleItemSelection(it) }
                                                    ) else LazyVerticalGrid(
                                                        state = foldersGridState,
                                                        columns = GridCells.Fixed(categoryGridColumns.coerceIn(1, 5)),
                                                        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 120.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(if (categoryGridColumns >= 3) 8.dp else 16.dp),
                                                        verticalArrangement = Arrangement.spacedBy(if (categoryGridColumns >= 3) 8.dp else 16.dp)
                                                    ) {
                                                        items(folders, key = { it.first }) { folder ->
                                                            Box(Modifier.animateItem()) {
                                                                LibraryGridItem(
                                                                    title = folder.second,
                                                                    subtitle = folder.first,
                                                                    artUri = folder.third,
                                                                    isSelected = uiState.selectedIds.contains(folder.first),
                                                                    isMultiSelectMode = uiState.isMultiSelectMode,
                                                                    onClick = {
                                                                        if (uiState.isMultiSelectMode) {
                                                                            viewModel.toggleItemSelection(folder.first)
                                                                        } else {
                                                                            viewModel.navigateToFolder(folder.first, folder.second)
                                                                        }
                                                                    },
                                                                    onLongClick = {
                                                                        if (!uiState.isMultiSelectMode) {
                                                                            viewModel.setMultiSelectMode(true)
                                                                            viewModel.toggleItemSelection(folder.first)
                                                                        }
                                                                    }
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                                // FIX 5: FOLDER_DETAIL branch properly closed
                                                LibraryView.FOLDER_DETAIL -> {
                                                    val folderSongs = songs
                                                    val isListView = trackLayoutDensity <= 2
                                                    AnimatedContent(
                                                        targetState = isListView,
                                                        transitionSpec = {
                                                            (fadeIn(tween(200)) + scaleIn(initialScale = 0.98f, animationSpec = tween(200)))
                                                                .togetherWith(fadeOut(tween(150)))
                                                        },
                                                        label = "folderDetailTransition"
                                                    ) { targetIsListView ->
                                                        Box(Modifier.fillMaxSize()) {
                                                            if (targetIsListView) {
                                                                LazyColumn(
                                                                    state = folderDetailListState,
                                                                    modifier = Modifier.fillMaxSize(),
                                                                    contentPadding = PaddingValues(
                                                                        top = 8.dp,
                                                                        bottom = paddingValues.calculateBottomPadding() + 120.dp,
                                                                        end = 32.dp
                                                                    )
                                                                ) {
                                                                    itemsIndexed(folderSongs, key = { _, song -> song.id }) { index, song ->
                                                                        Box(Modifier.animateItem()) {
                                                                    SongListItem(
                                                                                song = song,
                                                                                isPlaying = uiState.isPlaying && uiState.currentSong?.id == song.id,
                                                                                trackNumber = index + 1,
                                                                                onClick = {
                                                                                    if (uiState.isMultiSelectMode) {
                                                                                        viewModel.toggleSongSelection(song.id)
                                                                                    } else {
                                                                                        viewModel.playSong(song)
                                                                                    }
                                                                                },
                                                                                isMultiSelectMode = uiState.isMultiSelectMode,
                                                                                isSelected = uiState.selectedIds.contains(song.id),
                                                                                onMoreClick = {
                                                                                    selectedSongForOptions = song
                                                                                },
                                                                                onLongClick = {
                                                                                    if (!uiState.isMultiSelectMode) {
                                                                                        viewModel.setMultiSelectMode(true)
                                                                                        viewModel.toggleSongSelection(song.id)
                                                                                    }
                                                                                },
                                                                                isCompact = trackLayoutDensity == 2
                                                                            )
                                                                        }
                                                                    }
                                                                }

                                                                if (folderSongs.size > 20) {
                                                                    val songTitles = remember(folderSongs) {
                                                                        folderSongs.map { it.title }
                                                                    }
                                                                    AlphabetScroller(
                                                                        modifier = Modifier
                                                                            .align(Alignment.CenterEnd)
                                                                            .padding(end = 4.dp, top = 20.dp, bottom = 120.dp),
                                                                        items = songTitles,
                                                                        onScrollTo = { targetIndex: Int ->
                                                                            scope.launch {
                                                                                folderDetailListState.scrollToItem(targetIndex)
                                                                            }
                                                                        }
                                                                    )
                                                                }
                                                            } else {
                                                                LazyVerticalGrid(
                                                                    state = folderDetailGridState,
                                                                    columns = GridCells.Fixed(trackLayoutDensity.coerceIn(1, 6)),
                                                                    contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 120.dp),
                                                                    horizontalArrangement = Arrangement.spacedBy(if (trackLayoutDensity >= 3) 8.dp else 16.dp),
                                                                    verticalArrangement = Arrangement.spacedBy(if (trackLayoutDensity >= 3) 8.dp else 16.dp)
                                                                ) {
                                                                    items(folderSongs, key = { it.id }) { song ->
                                                                        Box(Modifier.animateItem()) {
                                                                            SongGridItem(
                                                                                song = song,
                                                                                isCurrent = uiState.currentSong?.id == song.id,
                                                                                isPlaying = uiState.isPlaying && uiState.currentSong?.id == song.id,
                                                                                isSelected = uiState.selectedIds.contains(song.id),
                                                                                isMultiSelectMode = uiState.isMultiSelectMode,
                                                                                onClick = {
                                                                                    if (uiState.isMultiSelectMode) {
                                                                                        viewModel.toggleSongSelection(song.id)
                                                                                    } else {
                                                                                        viewModel.playSong(song)
                                                                                    }
                                                                                },
                                                                                onLongClick = {
                                                                                    if (!uiState.isMultiSelectMode) {
                                                                                        viewModel.setMultiSelectMode(true)
                                                                                        viewModel.toggleSongSelection(song.id)
                                                                                    }
                                                                                },
                                                                                isCompact = trackLayoutDensity >= 5
                                                                            )
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                                LibraryView.YEARS -> {
                                                    if (minimalPage) MinimalYearsPage(
                                                        years = years, actions = minimalActions,
                                                        onOpen = { viewModel.setLibraryView(LibraryView.YEAR_DETAIL, it) },
                                                        onLongPress = { viewModel.setMultiSelectMode(true); viewModel.toggleItemSelection(it) }
                                                    ) else LazyVerticalGrid(
                                                        state = yearsGridState,
                                                        columns = GridCells.Fixed(categoryGridColumns.coerceIn(1, 5)),
                                                        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 120.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(if (categoryGridColumns >= 3) 8.dp else 16.dp),
                                                        verticalArrangement = Arrangement.spacedBy(if (categoryGridColumns >= 3) 8.dp else 16.dp)
                                                    ) {
                                                        items(years, key = { it.first }) { year ->
                                                            Box(Modifier.animateItem()) {
                                                                LibraryGridItem(
                                                                    title = year.first,
                                                                    subtitle = year.second,
                                                                    artUri = year.third,
                                                                    isSelected = uiState.selectedIds.contains(year.first),
                                                                    isMultiSelectMode = uiState.isMultiSelectMode,
                                                                    onClick = {
                                                                        if (uiState.isMultiSelectMode) {
                                                                            viewModel.toggleItemSelection(year.first)
                                                                        } else {
                                                                            viewModel.setLibraryView(LibraryView.YEAR_DETAIL, year.first)
                                                                        }
                                                                    },
                                                                    onLongClick = {
                                                                        if (!uiState.isMultiSelectMode) {
                                                                            viewModel.setMultiSelectMode(true)
                                                                            viewModel.toggleItemSelection(year.first)
                                                                        }
                                                                    }
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                                LibraryView.YEAR_DETAIL -> {
                                                    val yearSongs = songs
                                                    val isListView = trackLayoutDensity <= 2
                                                    AnimatedContent(
                                                        targetState = isListView,
                                                        transitionSpec = {
                                                            (fadeIn(tween(200)) + scaleIn(initialScale = 0.98f, animationSpec = tween(200)))
                                                                .togetherWith(fadeOut(tween(150)))
                                                        },
                                                        label = "yearDetailTransition"
                                                    ) { targetIsListView ->
                                                        Box(Modifier.fillMaxSize()) {
                                                            if (targetIsListView) {
                                                                LazyColumn(
                                                                    state = yearDetailListState,
                                                                    modifier = Modifier.fillMaxSize(),
                                                                    contentPadding = PaddingValues(
                                                                        top = 8.dp,
                                                                        bottom = paddingValues.calculateBottomPadding() + 120.dp,
                                                                        end = 32.dp
                                                                    )
                                                                ) {
                                                                    itemsIndexed(yearSongs, key = { _, song -> song.id }) { index, song ->
                                                                        Box(Modifier.animateItem()) {
                                                                    SongListItem(
                                                                                song = song,
                                                                                isPlaying = uiState.isPlaying && uiState.currentSong?.id == song.id,
                                                                                trackNumber = index + 1,
                                                                                onClick = {
                                                                                    if (uiState.isMultiSelectMode) {
                                                                                        viewModel.toggleSongSelection(song.id)
                                                                                    } else {
                                                                                        viewModel.playSong(song)
                                                                                    }
                                                                                },
                                                                                isMultiSelectMode = uiState.isMultiSelectMode,
                                                                                isSelected = uiState.selectedIds.contains(song.id),
                                                                                onMoreClick = {
                                                                                    selectedSongForOptions = song
                                                                                },
                                                                                onLongClick = {
                                                                                    if (!uiState.isMultiSelectMode) {
                                                                                        viewModel.setMultiSelectMode(true)
                                                                                        viewModel.toggleSongSelection(song.id)
                                                                                    }
                                                                                },
                                                                                isCompact = trackLayoutDensity == 2
                                                                            )
                                                                        }
                                                                    }
                                                                }

                                                                if (yearSongs.size > 20) {
                                                                    val songTitles = remember(yearSongs) {
                                                                        yearSongs.map { it.title }
                                                                    }
                                                                    AlphabetScroller(
                                                                        modifier = Modifier
                                                                            .align(Alignment.CenterEnd)
                                                                            .padding(end = 4.dp, top = 20.dp, bottom = 120.dp),
                                                                        items = songTitles,
                                                                        onScrollTo = { targetIndex: Int ->
                                                                            scope.launch {
                                                                                yearDetailListState.scrollToItem(targetIndex)
                                                                            }
                                                                        }
                                                                    )
                                                                }
                                                            } else {
                                                                LazyVerticalGrid(
                                                                    state = yearDetailGridState,
                                                                    columns = GridCells.Fixed(trackLayoutDensity.coerceIn(1, 6)),
                                                                    contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 120.dp),
                                                                    horizontalArrangement = Arrangement.spacedBy(if (trackLayoutDensity >= 3) 8.dp else 16.dp),
                                                                    verticalArrangement = Arrangement.spacedBy(if (trackLayoutDensity >= 3) 8.dp else 16.dp)
                                                                ) {
                                                                    items(yearSongs, key = { it.id }) { song ->
                                                                        Box(Modifier.animateItem()) {
                                                                            SongGridItem(
                                                                                song = song,
                                                                                isCurrent = uiState.currentSong?.id == song.id,
                                                                                isPlaying = uiState.isPlaying && uiState.currentSong?.id == song.id,
                                                                                isSelected = uiState.selectedIds.contains(song.id),
                                                                                isMultiSelectMode = uiState.isMultiSelectMode,
                                                                                onClick = {
                                                                                    if (uiState.isMultiSelectMode) {
                                                                                        viewModel.toggleSongSelection(song.id)
                                                                                    } else {
                                                                                        viewModel.playSong(song)
                                                                                    }
                                                                                },
                                                                                onLongClick = {
                                                                                    if (!uiState.isMultiSelectMode) {
                                                                                        viewModel.setMultiSelectMode(true)
                                                                                        viewModel.toggleSongSelection(song.id)
                                                                                    }
                                                                                },
                                                                                isCompact = trackLayoutDensity >= 5
                                                                            )
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                                LibraryView.GENRES -> {
                                                    if (minimalPage) MinimalGenresPage(
                                                        genres = genres, actions = minimalActions,
                                                        onOpen = { viewModel.setLibraryView(LibraryView.GENRE_DETAIL, it) },
                                                        onLongPress = { viewModel.setMultiSelectMode(true); viewModel.toggleItemSelection(it) }
                                                    ) else LazyVerticalGrid(
                                                        state = genresGridState,
                                                        columns = GridCells.Fixed(categoryGridColumns.coerceIn(1, 5)),
                                                        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 120.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(if (categoryGridColumns >= 3) 8.dp else 16.dp),
                                                        verticalArrangement = Arrangement.spacedBy(if (categoryGridColumns >= 3) 8.dp else 16.dp)
                                                    ) {
                                                        items(genres, key = { it.first }) { genre ->
                                                            Box(Modifier.animateItem()) {
                                                                GenreGridItem(
                                                                    title = genre.first,
                                                                    subtitle = genre.second,
                                                                    isSelected = uiState.selectedIds.contains(genre.first),
                                                                    isMultiSelectMode = uiState.isMultiSelectMode,
                                                                    onClick = {
                                                                        if (uiState.isMultiSelectMode) {
                                                                            viewModel.toggleItemSelection(genre.first)
                                                                        } else {
                                                                            viewModel.setLibraryView(LibraryView.GENRE_DETAIL, genre.first)
                                                                        }
                                                                    },
                                                                    onLongClick = {
                                                                        if (!uiState.isMultiSelectMode) {
                                                                            viewModel.setMultiSelectMode(true)
                                                                            viewModel.toggleItemSelection(genre.first)
                                                                        }
                                                                    }
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                                LibraryView.GENRE_DETAIL -> {
                                                    val genreSongs = songs
                                                    val isListView = trackLayoutDensity <= 2
                                                    AnimatedContent(
                                                        targetState = isListView,
                                                        transitionSpec = {
                                                            (fadeIn(tween(200)) + scaleIn(initialScale = 0.98f, animationSpec = tween(200)))
                                                                .togetherWith(fadeOut(tween(150)))
                                                        },
                                                        label = "genreDetailTransition"
                                                    ) { targetIsListView ->
                                                        Box(Modifier.fillMaxSize()) {
                                                            if (targetIsListView) {
                                                                LazyColumn(
                                                                    state = genreDetailListState,
                                                                    modifier = Modifier.fillMaxSize(),
                                                                    contentPadding = PaddingValues(
                                                                        top = 8.dp,
                                                                        bottom = paddingValues.calculateBottomPadding() + 120.dp,
                                                                        end = 32.dp
                                                                    )
                                                                ) {
                                                                    itemsIndexed(genreSongs, key = { _, song -> song.id }) { index, song ->
                                                                        Box(Modifier.animateItem()) {
                                                                    SongListItem(
                                                                                song = song,
                                                                                isPlaying = uiState.isPlaying && uiState.currentSong?.id == song.id,
                                                                                trackNumber = index + 1,
                                                                                onClick = {
                                                                                    if (uiState.isMultiSelectMode) {
                                                                                        viewModel.toggleSongSelection(song.id)
                                                                                    } else {
                                                                                        viewModel.playSong(song)
                                                                                    }
                                                                                },
                                                                                isMultiSelectMode = uiState.isMultiSelectMode,
                                                                                isSelected = uiState.selectedIds.contains(song.id),
                                                                                onMoreClick = {
                                                                                    selectedSongForOptions = song
                                                                                },
                                                                                onLongClick = {
                                                                                    if (!uiState.isMultiSelectMode) {
                                                                                        viewModel.setMultiSelectMode(true)
                                                                                        viewModel.toggleSongSelection(song.id)
                                                                                    }
                                                                                },
                                                                                isCompact = trackLayoutDensity == 2
                                                                            )
                                                                        }
                                                                    }
                                                                }

                                                                if (genreSongs.size > 20) {
                                                                    val songTitles = remember(genreSongs) {
                                                                        genreSongs.map { it.title }
                                                                    }
                                                                    AlphabetScroller(
                                                                        modifier = Modifier
                                                                            .align(Alignment.CenterEnd)
                                                                            .padding(end = 4.dp, top = 20.dp, bottom = 120.dp),
                                                                        items = songTitles,
                                                                        onScrollTo = { targetIndex: Int ->
                                                                            scope.launch {
                                                                                genreDetailListState.scrollToItem(targetIndex)
                                                                            }
                                                                        }
                                                                    )
                                                                }
                                                            } else {
                                                                LazyVerticalGrid(
                                                                    state = genreDetailGridState,
                                                                    columns = GridCells.Fixed(trackLayoutDensity.coerceIn(1, 6)),
                                                                    contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 120.dp),
                                                                    horizontalArrangement = Arrangement.spacedBy(if (trackLayoutDensity >= 3) 8.dp else 16.dp),
                                                                    verticalArrangement = Arrangement.spacedBy(if (trackLayoutDensity >= 3) 8.dp else 16.dp)
                                                                ) {
                                                                    items(genreSongs, key = { it.id }) { song ->
                                                                        Box(Modifier.animateItem()) {
                                                                            SongGridItem(
                                                                                song = song,
                                                                                isCurrent = uiState.currentSong?.id == song.id,
                                                                                isPlaying = uiState.isPlaying && uiState.currentSong?.id == song.id,
                                                                                isSelected = uiState.selectedIds.contains(song.id),
                                                                                isMultiSelectMode = uiState.isMultiSelectMode,
                                                                                onClick = {
                                                                                    if (uiState.isMultiSelectMode) {
                                                                                        viewModel.toggleSongSelection(song.id)
                                                                                    } else {
                                                                                        viewModel.playSong(song)
                                                                                    }
                                                                                },
                                                                                onLongClick = {
                                                                                    if (!uiState.isMultiSelectMode) {
                                                                                        viewModel.setMultiSelectMode(true)
                                                                                        viewModel.toggleSongSelection(song.id)
                                                                                    }
                                                                                },
                                                                                isCompact = trackLayoutDensity >= 5
                                                                            )
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                                LibraryView.PLAYLISTS -> {
                                                    val shownPlaylists = if (isVideoPlaylistMode) videoPlaylists else playlists
                                                    if (minimalPage && !isVideoPlaylistMode) MinimalPlaylistsPage(
                                                        playlists = playlists, actions = minimalActions,
                                                        onOpen = { viewModel.setLibraryView(LibraryView.PLAYLIST_DETAIL, it) },
                                                        onLongPress = { viewModel.setMultiSelectMode(true); viewModel.toggleItemSelection(it) },
                                                        onCreate = { playlistDialogSong = null; showPlaylistDialog = true }
                                                    ) else if (shownPlaylists.isEmpty()) {
                                                        // ...
                                                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                                Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null, modifier = Modifier.size(64.dp), tint = TextMuted)
                                                                Spacer(Modifier.height(16.dp))
                                                                Text("No playlists yet", color = TextMuted, fontSize = 18.sp)
                                                                Spacer(Modifier.height(4.dp))
                                                                Button(
                                                                    onClick = {
                                                                        // Open playlist dialog to prompt for name
                                                                        playlistDialogSong = null
                                                                        showPlaylistDialog = true
                                                                    },
                                                                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                                                                ) {
                                                                    Text("Create Playlist", color = Color.Black)
                                                                }
                                                            }
                                                        }
                                                    } else {
                                                        LazyVerticalGrid(
                                                            state = playlistsGridState,
                                                            columns = GridCells.Fixed(categoryGridColumns.coerceIn(1, 5)),
                                                            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 120.dp),
                                                            horizontalArrangement = Arrangement.spacedBy(if (categoryGridColumns >= 3) 8.dp else 16.dp),
                                                            verticalArrangement = Arrangement.spacedBy(if (categoryGridColumns >= 3) 8.dp else 16.dp)
                                                        ) {
                                                            items(shownPlaylists, key = { it.id }) { playlist ->
                                                                Box(Modifier.animateItem()) {
                                                                    LibraryGridItem(
                                                                        title = playlist.name,
                                                                        subtitle = "${playlist.songIds.size} ${if (isVideoPlaylistMode) "videos" else "songs"}",
                                                                        artUri = null,
                                                                        isSelected = uiState.selectedIds.contains(playlist.id),
                                                                        isMultiSelectMode = uiState.isMultiSelectMode,
                                                                        onClick = {
                                                                            if (uiState.isMultiSelectMode) {
                                                                                viewModel.toggleItemSelection(playlist.id)
                                                                            } else {
                                                                                viewModel.setLibraryView(LibraryView.PLAYLIST_DETAIL, playlist.name)
                                                                            }
                                                                        },
                                                                        onLongClick = {
                                                                            if (!uiState.isMultiSelectMode) {
                                                                                viewModel.setMultiSelectMode(true)
                                                                                viewModel.toggleItemSelection(playlist.id)
                                                                            }
                                                                        }
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                                LibraryView.PLAYLIST_DETAIL -> {
                                                    if (isVideoPlaylistMode) {
                                                        val playlistVideos = videoPlaylists
                                                            .find { it.name == uiState.selectedItemName }
                                                            ?.songIds
                                                            ?.mapNotNull { id -> uiState.videos.find { it.id == id } }
                                                            ?: emptyList()
                                                        if (playlistVideos.isEmpty()) {
                                                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                                Text("No videos in this playlist", color = TextMuted, fontSize = 16.sp)
                                                            }
                                                        } else {
                                                            com.beatraxus.app.ui.screens.library.VideoLibraryScreen(
                                                                videos = playlistVideos,
                                                                continueWatching = emptyList(),
                                                                isRefreshing = false,
                                                                columns = videoLayoutDensity.coerceIn(1, 4),
                                                                onRefresh = {},
                                                                selectedIds = uiState.selectedIds,
                                                                isMultiSelectMode = uiState.isMultiSelectMode,
                                                                onVideoClick = { video ->
                                                                    if (uiState.isMultiSelectMode) {
                                                                        viewModel.toggleItemSelection(video.id)
                                                                    } else {
                                                                        viewModel.playVideo(video, playlistVideos)
                                                                    }
                                                                },
                                                                onVideoLongClick = { video ->
                                                                    if (uiState.isMultiSelectMode) {
                                                                        viewModel.toggleItemSelection(video.id)
                                                                    } else {
                                                                        selectedVideoForOptions = video
                                                                    }
                                                                }
                                                            )
                                                        }
                                                    } else {
                                                    val playlistName = uiState.selectedItemName
                                                    val playlist = playlists.find { it.name == playlistName }
                                                    val playlistSongs = songs.filter { playlist?.songIds?.contains(it.id) == true }
                                                    val isListView = trackLayoutDensity <= 2
                                                    AnimatedContent(
                                                        targetState = isListView,
                                                        transitionSpec = {
                                                            (fadeIn(tween(200)) + scaleIn(initialScale = 0.98f, animationSpec = tween(200)))
                                                                .togetherWith(fadeOut(tween(150)))
                                                        },
                                                        label = "playlistDetailTransition"
                                                    ) { targetIsListView ->
                                                        Box(Modifier.fillMaxSize()) {
                                                            if (targetIsListView) {
                                                                LazyColumn(
                                                                    state = playlistDetailListState,
                                                                    modifier = Modifier.fillMaxSize(),
                                                                    contentPadding = PaddingValues(
                                                                        top = 8.dp,
                                                                        bottom = paddingValues.calculateBottomPadding() + 120.dp,
                                                                        end = 32.dp
                                                                    )
                                                                ) {
                                                                    itemsIndexed(playlistSongs, key = { _, song -> song.id }) { index, song ->
                                                                        Box(Modifier.animateItem()) {
                                                                    SongListItem(
                                                                                song = song,
                                                                                isPlaying = uiState.isPlaying && uiState.currentSong?.id == song.id,
                                                                                trackNumber = index + 1,
                                                                                onClick = {
                                                                                    if (uiState.isMultiSelectMode) {
                                                                                        viewModel.toggleSongSelection(song.id)
                                                                                    } else {
                                                                                        viewModel.playSong(song)
                                                                                    }
                                                                                },
                                                                                isMultiSelectMode = uiState.isMultiSelectMode,
                                                                                isSelected = uiState.selectedIds.contains(song.id),
                                                                                onMoreClick = {
                                                                                    selectedSongForOptions = song
                                                                                },
                                                                                onLongClick = {
                                                                                    if (!uiState.isMultiSelectMode) {
                                                                                        viewModel.setMultiSelectMode(true)
                                                                                        viewModel.toggleSongSelection(song.id)
                                                                                    }
                                                                                },
                                                                                isCompact = trackLayoutDensity == 2
                                                                            )
                                                                        }
                                                                    }
                                                                }

                                                                if (playlistSongs.size > 20) {
                                                                    val songTitles = remember(playlistSongs) {
                                                                        playlistSongs.map { it.title }
                                                                    }
                                                                    AlphabetScroller(
                                                                        modifier = Modifier
                                                                            .align(Alignment.CenterEnd)
                                                                            .padding(end = 4.dp, top = 20.dp, bottom = 120.dp),
                                                                        items = songTitles,
                                                                        onScrollTo = { targetIndex: Int ->
                                                                            scope.launch {
                                                                                playlistDetailListState.scrollToItem(targetIndex)
                                                                            }
                                                                        }
                                                                    )
                                                                }
                                                            } else {
                                                                LazyVerticalGrid(
                                                                    state = playlistDetailGridState,
                                                                    columns = GridCells.Fixed(trackLayoutDensity.coerceIn(1, 6)),
                                                                    contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 120.dp),
                                                                    horizontalArrangement = Arrangement.spacedBy(if (trackLayoutDensity >= 3) 8.dp else 16.dp),
                                                                    verticalArrangement = Arrangement.spacedBy(if (trackLayoutDensity >= 3) 8.dp else 16.dp)
                                                                ) {
                                                                    items(playlistSongs, key = { it.id }) { song ->
                                                                        Box(Modifier.animateItem()) {
                                                                            SongGridItem(
                                                                                song = song,
                                                                                isCurrent = uiState.currentSong?.id == song.id,
                                                                                isPlaying = uiState.isPlaying && uiState.currentSong?.id == song.id,
                                                                                isSelected = uiState.selectedIds.contains(song.id),
                                                                                isMultiSelectMode = uiState.isMultiSelectMode,
                                                                                onClick = {
                                                                                    if (uiState.isMultiSelectMode) {
                                                                                        viewModel.toggleSongSelection(song.id)
                                                                                    } else {
                                                                                        viewModel.playSong(song)
                                                                                    }
                                                                                },
                                                                                onLongClick = {
                                                                                    if (!uiState.isMultiSelectMode) {
                                                                                        viewModel.setMultiSelectMode(true)
                                                                                        viewModel.toggleSongSelection(song.id)
                                                                                    }
                                                                                },
                                                                                isCompact = trackLayoutDensity >= 5
                                                                            )
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                    } // end audio playlist detail
                                                }
                                                LibraryView.SMART_PLAYLISTS -> {
                                                    com.beatraxus.app.features.SmartPlaylistsScreen(
                                                        songs = smartAllSongs,
                                                        lists = smartLists,
                                                        selectedOrdinal = smartKindOrdinal,
                                                        layoutDensity = trackLayoutDensity,
                                                        currentSongId = uiState.currentSong?.id,
                                                        isPlaying = uiState.isPlaying,
                                                        onPlay = { list, index -> viewModel.playList(list, index) },
                                                        onCurrentListChange = { smartCurrentList = it },
                                                        sortActive = smartSortActive,
                                                        sortType = uiState.sortType,
                                                        sortAscending = uiState.isAscending,
                                                        qualityTier = uiState.qualityTierFilter,
                                                        qualityTiers = smartQualityTiers,
                                                        isMultiSelectMode = uiState.isMultiSelectMode,
                                                        selectedIds = uiState.selectedIds,
                                                        onToggleSelect = { s ->
                                                            if (!uiState.isMultiSelectMode) viewModel.setMultiSelectMode(true)
                                                            viewModel.toggleSongSelection(s.id)
                                                        },
                                                        onSongMenu = { s -> selectedSongForOptions = s }
                                                    )
                                                }
                                                LibraryView.VIDEO_ALL -> com.beatraxus.app.ui.components.VideoCloudGate(
                                                    libraryMode = uiState.libraryMode,
                                                    uiState = uiState,
                                                    onConnect = { p ->
                                                        com.beatraxus.app.ui.components.SettingsDeepLink.request(p.settingsPath)
                                                        onNavigateToSettings()
                                                    },
                                                    onSelectSource = { viewModel.setVideoSourceFilter(it) }
                                                ) {
                                                    com.beatraxus.app.ui.screens.library.VideoLibraryScreen(
                                                        videos = uiState.videos,
                                                        continueWatching = uiState.continueWatching,
                                                        isRefreshing = uiState.isLoadingVideos,
                                                        columns = videoLayoutDensity.coerceIn(1, 4),
                                                        onRefresh = { viewModel.refreshVideos() },
                                                        selectedIds = uiState.selectedIds,
                                                        isMultiSelectMode = uiState.isMultiSelectMode,
                                                        onVideoClick = { video ->
                                                            if (uiState.isMultiSelectMode) {
                                                                viewModel.toggleItemSelection(video.id)
                                                            } else {
                                                                viewModel.playVideo(video)
                                                            }
                                                        },
                                                        onVideoLongClick = { video ->
                                                            if (uiState.isMultiSelectMode) {
                                                                viewModel.toggleItemSelection(video.id)
                                                            } else {
                                                                selectedVideoForOptions = video
                                                            }
                                                        }
                                                    )
                                                }
                                                LibraryView.VIDEO_FOLDERS -> com.beatraxus.app.ui.components.VideoCloudGate(
                                                    libraryMode = uiState.libraryMode,
                                                    uiState = uiState,
                                                    onConnect = { p ->
                                                        com.beatraxus.app.ui.components.SettingsDeepLink.request(p.settingsPath)
                                                        onNavigateToSettings()
                                                    },
                                                    onSelectSource = { viewModel.setVideoSourceFilter(it) }
                                                ) {
                                                    com.beatraxus.app.ui.screens.library.VideoFoldersScreen(
                                                        folders = uiState.videoFolders,
                                                        isRefreshing = uiState.isLoadingVideos,
                                                        onRefresh = { viewModel.refreshVideos() },
                                                        onFolderClick = { folder ->
                                                            viewModel.navigateToVideoFolder(folder.path, folder.name)
                                                        }
                                                    )
                                                }
                                                LibraryView.VIDEO_FOLDER_DETAIL -> {
                                                    com.beatraxus.app.ui.screens.library.VideoLibraryScreen(
                                                        videos = uiState.videos.filter { it.folderPath == uiState.currentFolderPath },
                                                        continueWatching = uiState.continueWatching.filter { it.first.folderPath == uiState.currentFolderPath },
                                                        isRefreshing = uiState.isLoadingVideos,
                                                        columns = videoLayoutDensity.coerceIn(1, 4),
                                                        onRefresh = { viewModel.refreshVideos() },
                                                        selectedIds = uiState.selectedIds,
                                                        isMultiSelectMode = uiState.isMultiSelectMode,
                                                        onVideoClick = { video ->
                                                            if (uiState.isMultiSelectMode) {
                                                                viewModel.toggleItemSelection(video.id)
                                                            } else {
                                                                viewModel.playVideo(video)
                                                            }
                                                        },
                                                        onVideoLongClick = { video ->
                                                            if (uiState.isMultiSelectMode) {
                                                                viewModel.toggleItemSelection(video.id)
                                                            } else {
                                                                selectedVideoForOptions = video
                                                            }
                                                        }
                                                    )
                                                }
                                                LibraryView.VIDEO_RECENTLY_ADDED -> com.beatraxus.app.ui.components.VideoCloudGate(
                                                    libraryMode = uiState.libraryMode,
                                                    uiState = uiState,
                                                    onConnect = { p ->
                                                        com.beatraxus.app.ui.components.SettingsDeepLink.request(p.settingsPath)
                                                        onNavigateToSettings()
                                                    },
                                                    onSelectSource = { viewModel.setVideoSourceFilter(it) }
                                                ) {
                                                    com.beatraxus.app.ui.screens.library.VideoLibraryScreen(
                                                        videos = uiState.videos,
                                                        continueWatching = uiState.continueWatching,
                                                        isRefreshing = uiState.isLoadingVideos,
                                                        columns = videoLayoutDensity.coerceIn(1, 4),
                                                        onRefresh = { viewModel.refreshVideos() },
                                                        selectedIds = uiState.selectedIds,
                                                        isMultiSelectMode = uiState.isMultiSelectMode,
                                                        onVideoClick = { video ->
                                                            if (uiState.isMultiSelectMode) {
                                                                viewModel.toggleItemSelection(video.id)
                                                            } else {
                                                                viewModel.playVideo(video)
                                                            }
                                                        },
                                                        onVideoLongClick = { video ->
                                                            if (uiState.isMultiSelectMode) {
                                                                viewModel.toggleItemSelection(video.id)
                                                            } else {
                                                                selectedVideoForOptions = video
                                                            }
                                                        }
                                                    )
                                                }
                                                LibraryView.VIDEO_RECENTLY_PLAYED -> com.beatraxus.app.ui.components.VideoCloudGate(
                                                    libraryMode = uiState.libraryMode,
                                                    uiState = uiState,
                                                    onConnect = { p ->
                                                        com.beatraxus.app.ui.components.SettingsDeepLink.request(p.settingsPath)
                                                        onNavigateToSettings()
                                                    },
                                                    onSelectSource = { viewModel.setVideoSourceFilter(it) }
                                                ) {
                                                    com.beatraxus.app.ui.screens.library.VideoLibraryScreen(
                                                        videos = uiState.videos,
                                                        continueWatching = uiState.continueWatching,
                                                        isRefreshing = uiState.isLoadingVideos,
                                                        columns = videoLayoutDensity.coerceIn(1, 4),
                                                        onRefresh = { viewModel.refreshVideos() },
                                                        selectedIds = uiState.selectedIds,
                                                        isMultiSelectMode = uiState.isMultiSelectMode,
                                                        onVideoClick = { video ->
                                                            if (uiState.isMultiSelectMode) {
                                                                viewModel.toggleItemSelection(video.id)
                                                            } else {
                                                                viewModel.playVideo(video)
                                                            }
                                                        },
                                                        onVideoLongClick = { video ->
                                                            if (uiState.isMultiSelectMode) {
                                                                viewModel.toggleItemSelection(video.id)
                                                            } else {
                                                                selectedVideoForOptions = video
                                                            }
                                                        }
                                                    )
                                                }
                                                LibraryView.FAVORITES -> {
                                                    val favSongs = songs.filter { favorites.contains(it.id) }
                                                    val isListView = trackLayoutDensity <= 2
                                                    if (minimalPage) MinimalSongsPage(
                                                        title = "Favorites", songs = favSongs, favorites = favorites,
                                                        currentSongId = uiState.currentSong?.id, actions = minimalActions, likedHero = true,
                                                        onPlayAt = { viewModel.playList(favSongs, it) },
                                                        onShuffle = { if (favSongs.isNotEmpty()) viewModel.playList(favSongs.shuffled(), 0) },
                                                        onToggleFavorite = { viewModel.toggleFavorite(it) },
                                                        onLongPress = { viewModel.setMultiSelectMode(true); viewModel.toggleSongSelection(it.id) }
                                                    ) else AnimatedContent(
                                                        targetState = isListView,
                                                        transitionSpec = {
                                                            (fadeIn(tween(200)) + scaleIn(initialScale = 0.98f, animationSpec = tween(200)))
                                                                .togetherWith(fadeOut(tween(150)))
                                                        },
                                                        label = "favoritesTransition"
                                                    ) { targetIsListView ->
                                                        Box(Modifier.fillMaxSize()) {
                                                            if (targetIsListView) {
                                                                LazyColumn(
                                                                    state = favoritesListState,
                                                                    modifier = Modifier.fillMaxSize(),
                                                                    contentPadding = PaddingValues(
                                                                        top = 8.dp,
                                                                        bottom = paddingValues.calculateBottomPadding() + 120.dp,
                                                                        end = 32.dp
                                                                    )
                                                                ) {
                                                                    itemsIndexed(favSongs, key = { _, song -> song.id }) { index, song ->
                                                                        Box(Modifier.animateItem()) {
                                                                    SongListItem(
                                                                                song = song,
                                                                                isPlaying = uiState.isPlaying && uiState.currentSong?.id == song.id,
                                                                                trackNumber = index + 1,
                                                                                onClick = {
                                                                                    if (uiState.isMultiSelectMode) {
                                                                                        viewModel.toggleSongSelection(song.id)
                                                                                    } else {
                                                                                        viewModel.playSong(song)
                                                                                    }
                                                                                },
                                                                                isMultiSelectMode = uiState.isMultiSelectMode,
                                                                                isSelected = uiState.selectedIds.contains(song.id),
                                                                                onMoreClick = {
                                                                                    selectedSongForOptions = song
                                                                                },
                                                                                onLongClick = {
                                                                                    if (!uiState.isMultiSelectMode) {
                                                                                        viewModel.setMultiSelectMode(true)
                                                                                        viewModel.toggleSongSelection(song.id)
                                                                                    }
                                                                                },
                                                                                isCompact = trackLayoutDensity == 2
                                                                            )
                                                                        }
                                                                    }
                                                                }

                                                                if (favSongs.size > 20) {
                                                                    val songTitles = remember(favSongs) {
                                                                        favSongs.map { it.title }
                                                                    }
                                                                    AlphabetScroller(
                                                                        modifier = Modifier
                                                                            .align(Alignment.CenterEnd)
                                                                            .padding(end = 4.dp, top = 20.dp, bottom = 120.dp),
                                                                        items = songTitles,
                                                                        onScrollTo = { targetIndex: Int ->
                                                                            scope.launch {
                                                                                favoritesListState.scrollToItem(targetIndex)
                                                                            }
                                                                        }
                                                                    )
                                                                }
                                                            } else {
                                                                LazyVerticalGrid(
                                                                    state = gridState,
                                                                    columns = GridCells.Fixed(trackLayoutDensity.coerceIn(1, 6)),
                                                                    contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 120.dp),
                                                                    horizontalArrangement = Arrangement.spacedBy(if (trackLayoutDensity >= 3) 8.dp else 16.dp),
                                                                    verticalArrangement = Arrangement.spacedBy(if (trackLayoutDensity >= 3) 8.dp else 16.dp)
                                                                ) {
                                                                    items(favSongs, key = { it.id }) { song ->
                                                                        Box(Modifier.animateItem()) {
                                                                            SongGridItem(
                                                                                song = song,
                                                                                isCurrent = uiState.currentSong?.id == song.id,
                                                                                isPlaying = uiState.isPlaying && uiState.currentSong?.id == song.id,
                                                                                isSelected = uiState.selectedIds.contains(song.id),
                                                                                isMultiSelectMode = uiState.isMultiSelectMode,
                                                                                onClick = {
                                                                                    if (uiState.isMultiSelectMode) {
                                                                                        viewModel.toggleSongSelection(song.id)
                                                                                    } else {
                                                                                        viewModel.playSong(song)
                                                                                    }
                                                                                },
                                                                                onLongClick = {
                                                                                    if (!uiState.isMultiSelectMode) {
                                                                                        viewModel.setMultiSelectMode(true)
                                                                                        viewModel.toggleSongSelection(song.id)
                                                                                    }
                                                                                },
                                                                                isCompact = trackLayoutDensity >= 5
                                                                            )
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                                LibraryView.SMB_NAS -> {
                                                    SmbBrowserScreen(uiState, viewModel)
                                                }
                                                LibraryView.FTP_SFTP -> {
                                                    FtpBrowserScreen(uiState, viewModel)
                                                }
                                                LibraryView.RADIO -> {
                                                    RadioLibraryScreen(
                                                        currentSongId = uiState.currentSong?.id,
                                                        isPlaying = uiState.isPlaying,
                                                        accent = viewAccentColor,
                                                        onStationClick = { station -> viewModel.playSong(station.toSong()) },
                                                        favoriteIds = favorites,
                                                        showGlobe = showRadioGlobe,
                                                        onCloseGlobe = { showRadioGlobe = false }
                                                    )
                                                }
                                                LibraryView.LIVE_TV -> {
                                                    com.beatraxus.app.livetv.LiveTvScreen(
                                                        accent = viewAccentColor,
                                                        onPlay = { channels, index -> viewModel.playLiveChannels(channels, index) },
                                                        onPlayNetworkStream = { url -> viewModel.playNetworkStream(url) }
                                                    )
                                                }
                                                else -> {
                                                    // Library list or grid based on zoom
                                                    val isListView = trackLayoutDensity <= 2
                                                    if (minimalPage && targetView == LibraryView.ALL_SONGS) MinimalSongsPage(
                                                        title = "All Songs", songs = songs, favorites = favorites,
                                                        currentSongId = uiState.currentSong?.id, actions = minimalActions, likedHero = false,
                                                        onPlayAt = { viewModel.playList(songs, it) },
                                                        onShuffle = { viewModel.shuffleAndPlay() },
                                                        onToggleFavorite = { viewModel.toggleFavorite(it) },
                                                        onLongPress = { viewModel.setMultiSelectMode(true); viewModel.toggleSongSelection(it.id) }
                                                    ) else AnimatedContent(
                                                        targetState = isListView,
                                                        transitionSpec = {
                                                            (fadeIn(tween(200)) + scaleIn(initialScale = 0.98f, animationSpec = tween(200)))
                                                                .togetherWith(fadeOut(tween(150)))
                                                        },
                                                        label = "mainLibraryTransition"
                                                    ) { targetIsListView ->
                                                        val currentState = when(targetView) {
                                                            LibraryView.RECENTLY_PLAYED -> recentlyPlayedListState
                                                            LibraryView.RECENTLY_ADDED -> recentlyAddedListState
                                                            else -> allSongsListState
                                                        }
                                                        Box(Modifier.fillMaxSize()) {
                                                            if (targetIsListView) {
                                                                LazyColumn(
                                                                    state = currentState,
                                                                    modifier = Modifier.fillMaxSize(),
                                                                    contentPadding = PaddingValues(
                                                                        top = 8.dp,
                                                                        bottom = paddingValues.calculateBottomPadding() + 100.dp,
                                                                        end = 32.dp
                                                                    )
                                                                ) {
                                                                    itemsIndexed(songs, key = { _, song -> song.id }) { index, song ->
                                                                        Box(Modifier.animateItem()) {
                                                                    SongListItem(
                                                                                song = song,
                                                                                isPlaying = uiState.isPlaying && uiState.currentSong?.id == song.id,
                                                                                trackNumber = index + 1,
                                                                                onClick = {
                                                                                    if (uiState.isMultiSelectMode) {
                                                                                        viewModel.toggleSongSelection(song.id)
                                                                                    } else {
                                                                                        viewModel.playSong(song)
                                                                                    }
                                                                                },
                                                                                isMultiSelectMode = uiState.isMultiSelectMode,
                                                                                isSelected = uiState.selectedIds.contains(song.id),
                                                                                onMoreClick = {
                                                                                    selectedSongForOptions = song
                                                                                },
                                                                                onLongClick = {
                                                                                    if (!uiState.isMultiSelectMode) {
                                                                                        viewModel.setMultiSelectMode(true)
                                                                                        viewModel.toggleSongSelection(song.id)
                                                                                    }
                                                                                },
                                                                                isCompact = trackLayoutDensity == 2
                                                                            )
                                                                        }
                                                                    }
                                                                }

                                                                // Alphabet Fast Scroller
                                                                val viewsWithAlphabet = setOf(
                                                                    LibraryView.ALL_SONGS,
                                                                    LibraryView.ALBUM_DETAIL,
                                                                    LibraryView.ARTIST_DETAIL,
                                                                    LibraryView.FOLDER_DETAIL,
                                                                    LibraryView.PLAYLIST_DETAIL,
                                                                    LibraryView.RECENTLY_ADDED,
                                                                    LibraryView.RECENTLY_PLAYED,
                                                                    LibraryView.FAVORITES,
                                                                    LibraryView.CLOUD
                                                                )
                                                                if (uiState.currentView in viewsWithAlphabet && songs.size > 20) {
                                                                    val songTitles = remember(songs) {
                                                                        songs.map { it.title }
                                                                    }
                                                                    AlphabetScroller(
                                                                        modifier = Modifier
                                                                            .align(Alignment.CenterEnd)
                                                                            .padding(end = 4.dp, top = 20.dp, bottom = 120.dp),
                                                                        items = songTitles,
                                                                        onScrollTo = { targetIndex: Int ->
                                                                            scope.launch {
                                                                                currentState.scrollToItem(targetIndex)
                                                                            }
                                                                        }
                                                                    )
                                                                }
                                                            } else {
                                                                LazyVerticalGrid(
                                                                    state = gridState,
                                                                    columns = GridCells.Fixed(trackLayoutDensity.coerceIn(1, 6)),
                                                                    contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 120.dp),
                                                                    horizontalArrangement = Arrangement.spacedBy(if (trackLayoutDensity >= 3) 8.dp else 16.dp),
                                                                    verticalArrangement = Arrangement.spacedBy(if (trackLayoutDensity >= 3) 8.dp else 16.dp)
                                                                ) {
                                                                    items(songs, key = { it.id }) { song ->
                                                                        Box(Modifier.animateItem()) {
                                                                            SongGridItem(
                                                                                song = song,
                                                                                isCurrent = uiState.currentSong?.id == song.id,
                                                                                isPlaying = uiState.isPlaying && uiState.currentSong?.id == song.id,
                                                                                isSelected = uiState.selectedIds.contains(song.id),
                                                                                isMultiSelectMode = uiState.isMultiSelectMode,
                                                                                onClick = {
                                                                                    if (uiState.isMultiSelectMode) {
                                                                                        viewModel.toggleSongSelection(song.id)
                                                                                    } else {
                                                                                        viewModel.playSong(song)
                                                                                    }
                                                                                },
                                                                                onLongClick = {
                                                                                    if (!uiState.isMultiSelectMode) {
                                                                                        viewModel.setMultiSelectMode(true)
                                                                                        viewModel.toggleSongSelection(song.id)
                                                                                    }
                                                                                },
                                                                                isCompact = trackLayoutDensity >= 5
                                                                            )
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
                                } // end Column
                            } // end mode AnimatedContent

                                if ((isMinimalLayout || (isMinimalVideo && uiState.currentView in minimalVideoNavViews)) &&
                                    !showFullPlayer && !uiState.isSearchActive && !uiState.isMultiSelectMode
                                ) {
                                    MinimalBottomNav(
                                        currentView = uiState.currentView,
                                        video = isMinimalVideo,
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .zIndex(21f)
                                            .padding(bottom = paddingValues.calculateBottomPadding() + 10.dp)
                                            .padding(horizontal = 16.dp),
                                        onHome = { viewModel.setLibraryView(LibraryView.HOME) },
                                        onSearch = { viewModel.setSearchActive(true) },
                                        onLibrary = {
                                            if (isMinimalVideo) {
                                                viewModel.setLibraryView(LibraryView.VIDEO_ALL)
                                            } else if (uiState.currentView == LibraryView.HOME || uiState.currentView == LibraryView.RADIO) {
                                                viewModel.setLibraryView(LibraryView.ALL_SONGS)
                                            }
                                        },
                                        onRadio = {
                                            viewModel.setLibraryView(if (isMinimalVideo) LibraryView.VIDEO_FOLDERS else LibraryView.RADIO)
                                        }
                                    )
                                }

                                // Unified Now Playing Bar (Adaptive for Audio & Video)
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .zIndex(20f)
                                        .padding(bottom = paddingValues.calculateBottomPadding() + (if ((isMinimalLayout || (isMinimalVideo && uiState.currentView in minimalVideoNavViews)) && !uiState.isSearchActive) 78.dp else 12.dp))
                                        .padding(horizontal = 12.dp)
                                        // The settled rectangle of the bar (after padding, outside the slide), kept for the
                                        // Now Playing open / close transition. Ignored while the bar is hidden (height 0).
                                        .onGloballyPositioned { c ->
                                            if (c.size.height > 0) miniBarGeometry.rect = c.boundsInRoot()
                                        }
                                ) {
                                    val tabAppearance = uiState.appearance
                                    MiniPlayerRevealTab(
                                        visible = uiState.currentSong != null && miniCollapsed,
                                        height = if (tabAppearance.miniPlayerStyle == com.beatraxus.app.model.MiniPlayerStyle.PILL) {
                                            tabAppearance.miniPlayerHeight.coerceIn(56f, 120f).dp
                                        } else 64.dp,
                                        color = if (tabAppearance.miniPlayerBackgroundMode == NowPlayingBackgroundMode.BLACK) bgTone(0xFF121212)
                                            else androidx.compose.ui.graphics.lerp(currentDominantColor, Color.Black, 0.5f),
                                        onRight = tabAppearance.miniPlayerArrowOnRight,
                                        onClick = { miniRevealed = true },
                                        modifier = Modifier
                                            .align(if (tabAppearance.miniPlayerArrowOnRight) Alignment.CenterEnd else Alignment.CenterStart)
                                            // Cancels the bar's side padding so the tab sits on the screen edge.
                                            .offset(x = if (tabAppearance.miniPlayerArrowOnRight) 12.dp else (-12).dp)
                                    )

                                    // The bar stays composed while Now Playing opens and closes (it used to be removed on open
                                    // and slid / faded back in on close, out of step with the growing screen). Its own opacity
                                    // follows the same 0..1 value as the screen (see below), so the two cross-fade exactly in
                                    // step, in both directions. The slide-in is only for the bar's first appearance.
                                    val isVisible = uiState.currentSong != null
                                    val miniInteractive by rememberUpdatedState(!showFullPlayer)

                                    androidx.compose.animation.AnimatedVisibility(
                                        visible = isVisible,
                                        enter = slideInVertically(
                                            initialOffsetY = { it / 3 },
                                            animationSpec = tween(320, easing = FastOutSlowInEasing)
                                        ) + fadeIn(tween(220, delayMillis = 90)),
                                        exit = fadeOut(tween(150)),
                                    ) {
                                        val currentSong = uiState.currentSong
                                        val isFromVideo = currentSong?.isFromVideo == true

                                        // Mini player layout (Settings > Appearance > Mini Player)
                                        val miniAppearance = uiState.appearance
                                        val miniPill = miniAppearance.miniPlayerStyle == com.beatraxus.app.model.MiniPlayerStyle.PILL
                                        val miniBarHeight = if (miniPill) miniAppearance.miniPlayerHeight.coerceIn(56f, 120f).dp else 64.dp
                                        // Everything inside the pill scales with its height. 64 dp (the Classic
                                        // bar height) -> 15/12/11 sp text, 88 dp -> 19/15/14 sp, so the title,
                                        // artist and time always fit however short or tall the pill is.
                                        val pillT = ((miniBarHeight.value - 64f) / 24f)
                                        val pillTitleSp = (15f + 4f * pillT).sp
                                        val pillArtistSp = (12f + 3f * pillT).sp
                                        val pillTimeSp = (11f + 3f * pillT).sp
                                        val pillRingSize = (miniBarHeight - 24.dp).coerceIn(36.dp, 68.dp)
                                        val pillPlayButtonSize = pillRingSize * 0.76f
                                        // Play icon is always larger than the Next icon.
                                        val pillPlayIconSize = pillPlayButtonSize * 0.80f
                                        val pillNextIconSize = maxOf(pillPlayIconSize * 0.75f, 20.dp)
                                        val miniCornerDp =
                                            if (miniPill) miniAppearance.miniPlayerCornerRadius.coerceIn(8f, miniAppearance.miniPlayerHeight.coerceIn(56f, 120f) / 2f)
                                            else 20f
                                        val miniShape = RoundedCornerShape(miniCornerDp.dp)
                                        // Corner radius for the Now Playing transition (plain field, no recomposition).
                                        miniBarGeometry.cornerPx = miniCornerDp * LocalDensity.current.density
                                        val miniAccent = if (miniPill && miniAppearance.miniPlayerTintFromArt)
                                            androidx.compose.ui.graphics.lerp(currentDominantColor, Color.White, 0.55f)
                                        else Color.White.copy(0.7f)

                                        // Live radio: no duration / progress, and next / previous (buttons and
                                        // swipe) step through stations because the song queue is just this stream.
                                        val miniIsRadio = !isFromVideo && uiState.currentSong?.isRadioStream == true
                                        val miniNext: () -> Unit = {
                                            val cur = uiState.currentSong
                                            if (miniIsRadio && cur != null) {
                                                RadioStationCache.neighbour(cur.id, +1)?.let { viewModel.playSong(it.toSong()) }
                                            } else viewModel.skipToNext()
                                        }
                                        val miniPrev: () -> Unit = {
                                            val cur = uiState.currentSong
                                            if (miniIsRadio && cur != null) {
                                                RadioStationCache.neighbour(cur.id, -1)?.let { viewModel.playSong(it.toSong()) }
                                            } else viewModel.skipToPrevious()
                                        }
                                        val miniNextState by rememberUpdatedState(miniNext)
                                        val miniPrevState by rememberUpdatedState(miniPrev)

                                        Box(
                                            modifier = Modifier
                                                .miniPlayerTuck(miniAppearance.miniPlayerArrowOnRight) { miniHideProgress.value }
                                                .fillMaxWidth()
                                                .height(miniBarHeight)
                                                // No fade of its own any more: the Now Playing container starts as this
                                                // bar's exact rectangle and fades in over it as the motion
                                                // starts (and fades back out to it as a close lands).
                                                .shadow(16.dp, miniShape)
                                                .clip(miniShape)
                                                .combinedClickable(
                                                    enabled = miniInteractive,
                                                    onClick = { 
                                                        if (isFromVideo) {
                                                            viewModel.resumeBackgroundVideo()
                                                        } else {
                                                            showFullPlayer = true 
                                                        }
                                                    },
                                                    onLongClick = {
                                                        if (!isFromVideo) {
                                                            uiState.currentSong?.let { current ->
                                                                val index = songs.indexOfFirst { it.id == current.id }
                                                                if (index >= 0) {
                                                                    // ... existing scroll logic ...
                                                                    val currentState = when(uiState.currentView) {
                                                                        LibraryView.HOME -> homeListState
                                                                        LibraryView.CLOUD -> cloudListState
                                                                        LibraryView.ALBUMS -> null 
                                                                        LibraryView.ARTISTS -> null
                                                                        LibraryView.ALBUM_DETAIL -> albumDetailListState
                                                                        LibraryView.ARTIST_DETAIL -> artistDetailListState
                                                                        LibraryView.FAVORITES -> favoritesListState
                                                                        LibraryView.RECENTLY_PLAYED -> recentlyPlayedListState
                                                                        LibraryView.RECENTLY_ADDED -> recentlyAddedListState
                                                                        else -> allSongsListState
                                                                    }
                                                                    val currentGridState = when(uiState.currentView) {
                                                                        LibraryView.ALBUMS -> albumsGridState
                                                                        LibraryView.ARTISTS -> artistsGridState
                                                                        LibraryView.FOLDERS -> foldersGridState
                                                                        LibraryView.YEARS -> yearsGridState
                                                                        LibraryView.GENRES -> genresGridState
                                                                        LibraryView.PLAYLISTS -> playlistsGridState
                                                                        LibraryView.ALBUM_DETAIL -> albumDetailGridState
                                                                        LibraryView.ARTIST_DETAIL -> artistDetailGridState
                                                                        else -> null
                                                                    }
                                                                    val detailScrollOffset = when (uiState.currentView) {
                                                                        LibraryView.ALBUM_DETAIL, LibraryView.ARTIST_DETAIL ->
                                                                            if (trackLayoutDensity <= 2) detailHeaderItemCount(popularSongsOf(songs, favorites, detailRecent).size) else 1
                                                                        else -> 0
                                                                    }
                                                                    scope.launch {
                                                                        if (trackLayoutDensity <= 2) {
                                                                            currentState?.scrollToItem(index = index + detailScrollOffset, scrollOffset = -200)
                                                                        } else {
                                                                            currentGridState?.scrollToItem(index = index + detailScrollOffset, scrollOffset = -200)
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                )
                                                // Drag up on the bar: Now Playing grows under the finger (see onPlayerDrag).
                                                .pointerInput(isFromVideo) {
                                                    val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                                                    var totalY = 0f
                                                    var live = false
                                                    detectVerticalDragGestures(
                                                        onDragStart = {
                                                            totalY = 0f
                                                            tracker.resetTracking()
                                                            live = miniInteractive && !isFromVideo
                                                        },
                                                        onDragEnd = {
                                                            if (live) onPlayerDragEndState.value(tracker.calculateVelocity().y)
                                                            live = false
                                                        },
                                                        onDragCancel = {
                                                            if (live) onPlayerDragEndState.value(0f)
                                                            live = false
                                                        },
                                                        onVerticalDrag = { change, dragAmount ->
                                                            if (live) {
                                                                change.consume()
                                                                tracker.addPosition(change.uptimeMillis, change.position)
                                                                totalY += dragAmount
                                                                onPlayerDragState.value(totalY)
                                                            }
                                                        }
                                                    )
                                                }
                                                .pointerInput(Unit) {
                                                    var totalX = 0f
                                                    detectHorizontalDragGestures(
                                                        onDragStart = { totalX = 0f },
                                                        onDragEnd = {
                                                            if (miniInteractive) {
                                                                if (totalX > 50) miniPrevState()
                                                                else if (totalX < -50) miniNextState()
                                                            }
                                                        },
                                                        onHorizontalDrag = { change, dragAmount ->
                                                            change.consume()
                                                            totalX += dragAmount
                                                        }
                                                    )
                                                }
                                        ) {
                                            // Glass Background Layer
                                            val miniMode = miniAppearance.miniPlayerBackgroundMode
                                            val miniBlurIntensity = miniAppearance.miniPlayerBlurIntensity
                                            // Starting colour of the Now Playing container (plain field, no recomposition):
                                            // it opens in the bar's own tone and darkens into the player.
                                            miniBarGeometry.barTint =
                                                if (miniMode == NowPlayingBackgroundMode.BLACK) bgTone(0xFF121212)
                                                else androidx.compose.ui.graphics.lerp(currentDominantColor, Color.Black, 0.5f)

                                            // Settings > Appearance > Animated Background > Animate Now Playing Bar: the same slow,
                                            // smooth moving background as the Now Playing screen. Devices that cannot render it
                                            // (below Android 12 / low RAM) keep the normal background below.
                                            val miniAnimated = miniAppearance.nowPlayingAnimatedBackground && miniAppearance.miniPlayerAnimatedBackground
                                            val miniStaticBackground: @Composable () -> Unit = {
                                                if (miniMode == NowPlayingBackgroundMode.BLACK) {
                                                    Box(Modifier.fillMaxSize().background(bgTone(0xFF121212)))
                                                } else {
                                                    AnimatedContent(
                                                        targetState = uiState.currentSong,
                                                        transitionSpec = {
                                                            fadeIn(tween(400)) togetherWith fadeOut(tween(400))
                                                        },
                                                        label = "miniPlayerBgArt"
                                                    ) { currentSong ->
                                                        val context = LocalContext.current
                                                        val model = remember(currentSong?.id) {
                                                            ImageRequest.Builder(context)
                                                                .data(currentSong?.albumArtUri)
                                                                .diskCachePolicy(CachePolicy.ENABLED)
                                                                .memoryCachePolicy(CachePolicy.ENABLED)
                                                                .error(ImageUtils.getDefaultAlbumArtRes())
                                                                .fallback(ImageUtils.getDefaultAlbumArtRes())
                                                                .build()
                                                        }
                                                        AsyncImage(
                                                            model = model,
                                                            contentDescription = null,
                                                            modifier = Modifier
                                                                .fillMaxSize()
                                                                .blur(miniBlurIntensity.dp),
                                                            contentScale = ContentScale.Crop,
                                                            alpha = if (miniMode == NowPlayingBackgroundMode.SOLID) 
                                                                miniAppearance.miniPlayerSolidColorIntensity else 1f
                                                        )
                                                    }
                                                    if (miniMode == NowPlayingBackgroundMode.SOLID) {
                                                        Box(
                                                            Modifier
                                                                .fillMaxSize()
                                                                .background(currentDominantColor.copy(alpha = miniAppearance.miniPlayerSolidColorIntensity))
                                                        )
                                                    }
                                                    Box(
                                                        Modifier
                                                            .fillMaxSize()
                                                            .background(
                                                                Brush.verticalGradient(
                                                                    listOf(
                                                                        Color.Black.copy(alpha = if (miniMode == NowPlayingBackgroundMode.SOLID) 
                                                                            miniAppearance.miniPlayerSolidColorDarkness else 0.4f),
                                                                        Color.Black.copy(alpha = if (miniMode == NowPlayingBackgroundMode.SOLID) 
                                                                            miniAppearance.miniPlayerSolidColorDarkness else 0.6f)
                                                                    )
                                                                )
                                                            )
                                                            .border(
                                                                width = 0.5.dp,
                                                                brush = Brush.verticalGradient(
                                                                    listOf(Color.White.copy(0.4f), Color.White.copy(0.05f))
                                                                ),
                                                                shape = miniShape
                                                            )
                                                    )
                                                }
                                            }

                                            Box(Modifier.fillMaxSize()) {
                                                if (miniAnimated) {
                                                    // Mini Player Background options apply to it: Blur -> Blur Intensity and Darkness,
                                                    // Solid -> album colour + Darkness over the moving art, Black -> plain dark.
                                                    val miniFluidSupported = isFluidSupported()
                                                    val miniBlurMode = miniMode == NowPlayingBackgroundMode.BLUR
                                                    if (miniMode == NowPlayingBackgroundMode.BLACK && miniFluidSupported) {
                                                        Box(Modifier.fillMaxSize().background(bgTone(0xFF121212)))
                                                    } else {
                                                        // Level of the music is not used: the bar flows on its own.
                                                        FluidArtworkBackground(
                                                            artworkUrl = currentSong?.albumArtUri?.toString(),
                                                            seedKey = currentSong?.id ?: "",
                                                            modifier = Modifier.fillMaxSize(),
                                                            blurScale = if (miniBlurMode) fluidBlurScale(miniBlurIntensity, MINI_PLAYER_DEFAULT_BLUR) else 1f,
                                                            brightnessScale = if (miniBlurMode) fluidBrightnessScale(miniAppearance.miniPlayerBlurDarkness, MINI_PLAYER_DEFAULT_DARKNESS) else 1f,
                                                            fallback = miniStaticBackground
                                                        )
                                                    }
                                                    if (miniFluidSupported && miniMode == NowPlayingBackgroundMode.SOLID) {
                                                        Box(Modifier.fillMaxSize().background(currentDominantColor.copy(alpha = miniAppearance.miniPlayerSolidColorIntensity.coerceIn(0f, 1f))))
                                                        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = miniAppearance.miniPlayerSolidColorDarkness.coerceIn(0f, 1f))))
                                                    }
                                                    // Keeps the title, artist and controls readable on bright artwork (the fallback has its own).
                                                    if (miniFluidSupported) {
                                                        Box(
                                                            Modifier
                                                                .fillMaxSize()
                                                                .background(Color.Black.copy(alpha = if (miniBlurMode) 0.22f else 0f))
                                                                .border(
                                                                    width = 0.5.dp,
                                                                    brush = Brush.verticalGradient(
                                                                        listOf(Color.White.copy(0.4f), Color.White.copy(0.05f))
                                                                    ),
                                                                    shape = miniShape
                                                                )
                                                        )
                                                    }
                                                } else {
                                                    miniStaticBackground()
                                                }
                                            }

                                            // The pill style shows progress as a ring around play/pause instead.
                                            if (miniIsRadio) {
                                                MiniPlayerLiveBar(playing = uiState.isPlaying)
                                            } else if (!(miniPill && miniAppearance.miniPlayerShowProgressRing)) {
                                                MiniPlayerProgressBar(
                                                    progressProvider = {
                                                        val duration = uiState.currentSong?.durationMs ?: 0L
                                                        if (duration > 0) progressMs.toFloat() / duration.toFloat() else 0f
                                                    }
                                                )
                                            }

                                            Row(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(horizontal = if (miniPill) 14.dp else 12.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                val miniArtCorner = if (miniPill) miniAppearance.miniPlayerArtCornerRadius.coerceIn(0f, 40f).dp else 8.dp
                                                miniBarGeometry.artCornerPx = with(LocalDensity.current) { miniArtCorner.toPx() }
                                                // Text metrics of the bar's title / artist and the shape of its play button, so
                                                // the flying copies start exactly like the real ones (plain fields, no recomposition).
                                                miniBarGeometry.titleSize = if (miniPill) pillTitleSp else 15.sp
                                                miniBarGeometry.titleLineHeight = if (miniPill) pillTitleSp * 1.2f else 18.sp
                                                miniBarGeometry.artistSize = if (miniPill) pillArtistSp else 12.sp
                                                miniBarGeometry.artistLineHeight = if (miniPill) pillArtistSp * 1.25f else 15.sp
                                                miniBarGeometry.artistAlpha = if (miniPill) 0.62f else 0.7f
                                                miniBarGeometry.artistMedium = miniPill
                                                miniBarGeometry.playHasCircle = miniPill
                                                miniBarGeometry.playIconFrac = if (miniPill) 0.8f else 1f
                                                Surface(
                                                    modifier = Modifier
                                                        .size(if (miniPill) miniBarHeight - 20.dp else 44.dp)
                                                        .onGloballyPositioned { c ->
                                                            miniBarGeometry.barArt =
                                                                if (miniIsRadio || isFromVideo || !c.isAttached) null else c.boundsInRoot()
                                                        }
                                                        // Hidden while its flying copy travels to the Now Playing cover.
                                                        .graphicsLayer {
                                                            alpha = if (miniBarGeometry.artFlying(playerExpand.value)) 0f else 1f
                                                        },
                                                    shape = RoundedCornerShape(if (miniPill) miniAppearance.miniPlayerArtCornerRadius.coerceIn(0f, 40f).dp else 8.dp),
                                                    color = Color.White.copy(0.05f)
                                                ) {
                                                    if (miniIsRadio) {
                                                        RadioStationLogo(
                                                            logoUrl = uiState.currentSong?.albumArtUri?.toString(),
                                                            accent = Color(0xFF00B8D4),
                                                            size = if (miniPill) miniBarHeight - 20.dp else 44.dp,
                                                            cornerRadius = if (miniPill) miniAppearance.miniPlayerArtCornerRadius.coerceIn(0f, 40f).dp else 8.dp
                                                        )
                                                    } else if (isFromVideo) {
                                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.background(AccentBlue.copy(0.15f))) {
                                                            Icon(Icons.Rounded.Movie, null, tint = AccentBlue, modifier = Modifier.size(20.dp))
                                                        }
                                                    } else {
                                                        AnimatedContent(
                                                            targetState = uiState.currentSong,
                                                            transitionSpec = {
                                                                fadeIn(tween(300)) togetherWith fadeOut(tween(300))
                                                            },
                                                            label = "miniPlayerArt"
                                                        ) { currentSong ->
                                                            val context = LocalContext.current
                                                            val model = remember(currentSong?.id) {
                                                                ImageRequest.Builder(context)
                                                                    .data(currentSong?.albumArtUri)
                                                                    .diskCachePolicy(CachePolicy.ENABLED)
                                                                    .memoryCachePolicy(CachePolicy.ENABLED)
                                                                    .error(ImageUtils.getDefaultAlbumArtRes())
                                                                    .fallback(ImageUtils.getDefaultAlbumArtRes())
                                                                    .build()
                                                            }
                                                            AsyncImage(
                                                                model = model,
                                                                contentDescription = null,
                                                                contentScale = ContentScale.Crop
                                                            )
                                                        }
                                                    }
                                                }

                                                Spacer(Modifier.width(if (miniPill) 14.dp else 12.dp))

                                                // Tight vertical stack: explicit line heights remove the big
                                                // default gap between title, artist and runtime.
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(if (miniPill) 2.dp else 1.dp, Alignment.CenterVertically)
                                                ) {
                                                    Text(
                                                        text = uiState.currentSong?.title ?: "Unknown",
                                                        color = Color.White,
                                                        fontSize = if (miniPill) pillTitleSp else 15.sp,
                                                        lineHeight = if (miniPill) pillTitleSp * 1.2f else 18.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .onGloballyPositioned { c ->
                                                                miniBarGeometry.barTitle =
                                                                    if (miniIsRadio || isFromVideo || !c.isAttached) null else c.boundsInRoot()
                                                            }
                                                            // Hidden while its flying copy travels to the Now Playing title.
                                                            .graphicsLayer {
                                                                alpha = if (miniBarGeometry.metaFlying(playerExpand.value)) 0f else 1f
                                                            }
                                                    )
                                                    if (miniPill) {
                                                        Text(
                                                            text = if (isFromVideo) "Playing in Background" else (uiState.currentSong?.artist ?: "Unknown Artist"),
                                                            color = Color.White.copy(0.62f),
                                                            fontSize = pillArtistSp,
                                                            lineHeight = pillArtistSp * 1.25f,
                                                            fontWeight = FontWeight.Medium,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .onGloballyPositioned { c ->
                                                                    miniBarGeometry.barArtist =
                                                                        if (miniIsRadio || isFromVideo || !c.isAttached) null else c.boundsInRoot()
                                                                }
                                                                .graphicsLayer {
                                                                    alpha = if (miniBarGeometry.metaFlying(playerExpand.value)) 0f else 1f
                                                                }
                                                        )
                                                        if (miniIsRadio) {
                                                            MiniPlayerLiveText(
                                                                playing = uiState.isPlaying,
                                                                pill = true,
                                                                pillFontSize = pillTimeSp
                                                            )
                                                        } else if (miniAppearance.miniPlayerShowTime) {
                                                            MiniPlayerTimeText(
                                                                progressProvider = { progressMs },
                                                                duration = uiState.currentSong?.durationMs ?: 0L,
                                                                pill = true,
                                                                color = miniAccent,
                                                                pillFontSize = pillTimeSp
                                                            )
                                                        }
                                                    } else {
                                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                                            Text(
                                                                text = if (isFromVideo) "Playing in Background" else (uiState.currentSong?.artist ?: "Unknown Artist"),
                                                                color = Color.White.copy(0.7f),
                                                                fontSize = 12.sp,
                                                                lineHeight = 15.sp,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                                modifier = Modifier
                                                                    .weight(1f, fill = false)
                                                                    .onGloballyPositioned { c ->
                                                                        miniBarGeometry.barArtist =
                                                                            if (miniIsRadio || isFromVideo || !c.isAttached) null else c.boundsInRoot()
                                                                    }
                                                                    .graphicsLayer {
                                                                        alpha = if (miniBarGeometry.metaFlying(playerExpand.value)) 0f else 1f
                                                                    }
                                                            )
                                                            Spacer(Modifier.width(6.dp))
                                                            if (miniIsRadio) {
                                                                MiniPlayerLiveText(playing = uiState.isPlaying)
                                                            } else MiniPlayerTimeText(
                                                                progressProvider = { progressMs },
                                                                duration = uiState.currentSong?.durationMs ?: 0L
                                                            )
                                                        }
                                                    }
                                                }

                                                if (miniPill) {
                                                    val ringDuration = uiState.currentSong?.durationMs ?: 0L
                                                    Spacer(Modifier.width(8.dp))
                                                    Box(
                                                        modifier = Modifier.size(pillRingSize),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Canvas(
                                                            Modifier
                                                                .fillMaxSize()
                                                                // The ring stays behind while the button flies away.
                                                                .graphicsLayer { alpha = 1f - nowPlayingStep(0f, 0.22f, playerExpand.value) }
                                                        ) {
                                                            val stroke = 4.dp.toPx()
                                                            val inset = stroke / 2f
                                                            val arcSize = Size(size.width - stroke, size.height - stroke)
                                                            drawArc(
                                                                color = Color.White.copy(alpha = 0.14f),
                                                                startAngle = 0f, sweepAngle = 360f, useCenter = false,
                                                                topLeft = Offset(inset, inset), size = arcSize,
                                                                style = Stroke(width = stroke)
                                                            )
                                                            if (miniAppearance.miniPlayerShowProgressRing && ringDuration > 0L) {
                                                                val p = (progressMs.toFloat() / ringDuration).coerceIn(0f, 1f)
                                                                drawArc(
                                                                    color = miniAccent,
                                                                    startAngle = -90f, sweepAngle = 360f * p, useCenter = false,
                                                                    topLeft = Offset(inset, inset), size = arcSize,
                                                                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                                                                )
                                                            }
                                                        }
                                                        Box(
                                                            modifier = Modifier
                                                                .size(pillPlayButtonSize)
                                                                .onGloballyPositioned { c ->
                                                                    miniBarGeometry.barPlay =
                                                                        if (miniIsRadio || isFromVideo || !c.isAttached) null else c.boundsInRoot()
                                                                }
                                                                .graphicsLayer {
                                                                    alpha = if (miniBarGeometry.metaFlying(playerExpand.value)) 0f else 1f
                                                                }
                                                                .clip(CircleShape)
                                                                .background(Color.White)
                                                                .clickable(role = Role.Button) { viewModel.togglePlayPause() },
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Icon(
                                                                if (uiState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                                contentDescription = if (uiState.isPlaying) "Pause" else "Play",
                                                                tint = Color.Black,
                                                                modifier = Modifier.size(pillPlayIconSize)
                                                            )
                                                        }
                                                    }
                                                    Box(
                                                        modifier = Modifier
                                                            .size(46.dp)
                                                            .graphicsLayer { alpha = 1f - nowPlayingStep(0f, 0.22f, playerExpand.value) }
                                                            .clip(CircleShape)
                                                            .clickable(role = Role.Button) {
                                                                if (isFromVideo) viewModel.resumeBackgroundVideo() else miniNextState()
                                                            },
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            if (isFromVideo) Icons.Rounded.Fullscreen else Icons.Rounded.SkipNext,
                                                            contentDescription = if (isFromVideo) "Open video" else "Next",
                                                            tint = Color.White.copy(0.9f),
                                                            modifier = Modifier.size(pillNextIconSize)
                                                        )
                                                    }
                                                } else {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    IconButton(onClick = { viewModel.togglePlayPause() }) {
                                                        Icon(
                                                            if (uiState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                            null,
                                                            tint = Color.White,
                                                            modifier = Modifier
                                                                .size(28.dp)
                                                                .onGloballyPositioned { c ->
                                                                    miniBarGeometry.barPlay =
                                                                        if (miniIsRadio || isFromVideo || !c.isAttached) null else c.boundsInRoot()
                                                                }
                                                                .graphicsLayer {
                                                                    alpha = if (miniBarGeometry.metaFlying(playerExpand.value)) 0f else 1f
                                                                }
                                                        )
                                                    }
                                                    if (isFromVideo) {
                                                        IconButton(onClick = { viewModel.resumeBackgroundVideo() }) {
                                                            Icon(Icons.Rounded.Fullscreen, null, tint = Color.White)
                                                        }
                                                    } else {
                                                        IconButton(onClick = { miniNextState() }) {
                                                            Icon(
                                                                Icons.Rounded.SkipNext,
                                                                null,
                                                                tint = Color.White.copy(0.8f),
                                                                modifier = Modifier
                                                                    .size(24.dp)
                                                                    .graphicsLayer { alpha = 1f - nowPlayingStep(0f, 0.22f, playerExpand.value) }
                                                            )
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

                        // The skeleton cross-fades with the page above while the side menu switches pages.
                        RecomposeScope {
                            skeletonKind?.let { kind ->
                                // Video mode's Home is a video page.
                                val shown = if (kind == PageSkeletonKind.HOME && uiState.playbackMode == PlaybackMode.VIDEO) {
                                    PageSkeletonKind.VIDEO
                                } else kind
                                DrawerPageSkeleton(
                                    kind = shown,
                                    columns = categoryGridColumns,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(top = paddingValues.calculateTopPadding())
                                        .graphicsLayer { alpha = 1f - pageSwapAlpha.value }
                                )
                            }
                        }



                        var songToDelete by remember { mutableStateOf<com.beatraxus.app.model.Song?>(null) }

                        if (songToDelete != null) {
                            AlertDialog(
                                onDismissRequest = { songToDelete = null },
                                title = { Text("Delete Song?") },
                                text = { Text("Are you sure you want to delete '${songToDelete?.title}'? This action cannot be undone.") },
                                confirmButton = {
                                    TextButton(
                                        onClick = {
                                            songToDelete?.let { viewModel.deleteSong(it) }
                                            songToDelete = null
                                            selectedSongForOptions = null
                                        },
                                        colors = ButtonDefaults.textButtonColors(contentColor = Color.Red)
                                    ) {
                                        Text("Delete")
                                    }
                                },
                                dismissButton = {
                                    TextButton(onClick = { songToDelete = null }) {
                                        Text("Cancel")
                                    }
                                },
                                containerColor = bgTone(0xFF1A1A1A),
                                titleContentColor = Color.White,
                                textContentColor = Color.White.copy(0.7f)
                            )
                        }

                                selectedSongForOptions?.let { song ->
                            SongOptionsSheet(
                                song = song,
                                currentPlayingSong = uiState.currentSong,
                                initialShowInfoOverlay = reopenSongOptionsInfo.also { reopenSongOptionsInfo = false },
                                animateOpen = !songSheetRestored,
                                onDismiss = { selectedSongForOptions = null },
                                onPlayNext = {
                                    viewModel.playNext(song)
                                    selectedSongForOptions = null
                                },
                                onAddToQueue = {
                                    viewModel.addToQueue(song)
                                    selectedSongForOptions = null
                                },
                                        onAddToPlaylist = {
                                            // Open playlist selection for single song
                                            playlistDialogSong = song
                                            showPlaylistDialog = true
                                            selectedSongForOptions = null
                                        },
                                onInfo = {
                                    viewModel.fetchOnlineInfo(song)
                                },
                                onDelete = {
                                    songToDelete = song
                                },
                                isFavorite = favorites.contains(song.id),
                                onToggleFavorite = { viewModel.toggleFavorite(song) },
                                onGoToArtist = {
                                    viewModel.setLibraryView(com.beatraxus.app.model.LibraryView.ARTIST_DETAIL, song.artist)
                                    selectedSongForOptions = null
                                },
                                onGoToAlbum = {
                                    viewModel.setLibraryView(com.beatraxus.app.model.LibraryView.ALBUM_DETAIL, song.album)
                                    selectedSongForOptions = null
                                },
                                onGoToFolder = {
                                    viewModel.navigateToFolder(song.folder, song.folder.substringAfterLast("/"))
                                    selectedSongForOptions = null
                                },
                                onGoToGenre = {
                                    viewModel.setLibraryView(com.beatraxus.app.model.LibraryView.GENRE_DETAIL, song.genre)
                                    selectedSongForOptions = null
                                },
                                onMark = {
                                    viewModel.setMultiSelectMode(true)
                                    viewModel.toggleSongSelection(song.id)
                                    selectedSongForOptions = null
                                },
                                onHide = {
                                    viewModel.hideSongs(listOf(song.id))
                                    selectedSongForOptions = null
                                },
                                onOpenInspector = { s ->
                                    viewModel.setPendingInspectorReturn(s)
                                    onNavigateToInspector(s.id)
                                    selectedSongForOptions = null
                                },
                                onInspect = { s ->
                                    viewModel.inspectorReturnToMenu = true
                                    viewModel.setPendingInspectorReturn(s)
                                    onNavigateToInspector(s.id)
                                    selectedSongForOptions = null
                                },
                                onTagsSaved = { s, t -> viewModel.applyEditedTags(s, t) },
                                onLoadLyrics = { s -> viewModel.loadEditableLyrics(s) },
                                onPlaySongs = { list, index -> viewModel.playList(list, index) },
                                onPauseLocalPlayback = { viewModel.pausePlayback() },
                                currentPositionMs = if (song.id == uiState.currentSong?.id) progressMs else 0L,
                                lastFmTrackInfo = uiState.lastFmTrackInfo,
                                lastFmArtistInfo = uiState.lastFmArtistInfo,
                                lastFmAlbumInfo = uiState.lastFmAlbumInfo,
                                isLoadingInfo = uiState.isLoadingOnlineInfo,
                                selectedLastFmTrackInfo = uiState.selectedLastFmTrackInfo,
                                selectedLastFmArtistInfo = uiState.selectedLastFmArtistInfo,
                                selectedLastFmAlbumInfo = uiState.selectedLastFmAlbumInfo,
                                isSelectedLoading = uiState.isSelectedLoadingOnlineInfo
                            )
                        }

                        // Cast keeps its bottom sheet
                        if (activeMainSheet == MainSheetType.CAST) {
                            ModalBottomSheet(
                                onDismissRequest = { activeMainSheet = null },
                                modifier = Modifier.fillMaxHeight(0.6f),
                                containerColor = BgDeep.copy(alpha = 0.95f),
                                scrimColor = Color.Black.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                                tonalElevation = 8.dp
                            ) {
                                val context = LocalContext.current
                                CastSheetContent(
                                    currentSong = uiState.currentSong,
                                    onCast = { route ->
                                        uiState.currentSong?.let { song ->
                                            com.beatraxus.app.cast.CastManager.castSong(context, route, song, song.uri.toString())
                                        }
                                    },
                                    onDismiss = { activeMainSheet = null }
                                )
                                Spacer(modifier = Modifier.height(24.dp))
                            }
                        }

                        // Sort / Filter / Cloud / Density: small dropdowns under the strip segment
                        LibraryDropdown(
                            expanded = activeMainSheet == MainSheetType.SORT,
                            onDismiss = { activeMainSheet = null },
                            anchor = sortAnchor,
                            width = 200.dp
                        ) {
                            // Smart Playlists use the very same Sort / Filter dropdown as All Songs
                            val inSmart = uiState.currentView == LibraryView.SMART_PLAYLISTS
                            val inRecent = uiState.currentView == LibraryView.RECENTLY_PLAYED
                            SortDropdownContent(
                                viewModel, uiState,
                                onDismiss = { activeMainSheet = null },
                                sortActive = if (inRecent) uiState.recentSortType != null else !inSmart || smartSortActive,
                                onSortChanged = { if (inSmart) smartSortActive = true },
                                onResetOrder = if (inSmart) {
                                    { smartSortActive = false; activeMainSheet = null }
                                } else if (inRecent) {
                                    { viewModel.resetRecentSort(); activeMainSheet = null }
                                } else null,
                                resetOrderLabel = if (inRecent) "Recently Played" else "Default order",
                                isVideo = uiState.currentView in listOf(
                                    LibraryView.VIDEO_ALL, LibraryView.VIDEO_FOLDERS, LibraryView.VIDEO_FOLDER_DETAIL
                                )
                            )
                        }

                        LibraryDropdown(
                            expanded = activeMainSheet == MainSheetType.CLOUD,
                            onDismiss = { activeMainSheet = null },
                            anchor = cloudAnchor,
                            width = 240.dp
                        ) {
                            val allCloudAccounts = uiState.driveAccounts.map {
                                CloudAccountUi(it.email, it.accountName, it.enabled, com.beatraxus.app.model.SongSource.GDRIVE)
                            } + uiState.dropboxAccounts.map {
                                CloudAccountUi(it.email, it.accountName, it.enabled, com.beatraxus.app.model.SongSource.DROPBOX)
                            } + uiState.boxAccounts.map {
                                CloudAccountUi(it.email, it.accountName, it.enabled, com.beatraxus.app.model.SongSource.BOX)
                            } + uiState.nextcloudAccounts.map {
                                CloudAccountUi(it.username, it.displayName, it.enabled, com.beatraxus.app.model.SongSource.NEXTCLOUD)
                            }
                            CloudDropdownContent(
                                accounts = allCloudAccounts,
                                telegramChannels = uiState.telegramChannels,
                                onSelectAccount = { email -> viewModel.setLibraryView(LibraryView.CLOUD, email) },
                                onSelectTelegramChannel = { url -> viewModel.setLibraryViewTelegram(url) },
                                onRefreshAccount = { account ->
                                    when (account.source) {
                                        com.beatraxus.app.model.SongSource.GDRIVE -> viewModel.scanDriveAccount(account.email)
                                        com.beatraxus.app.model.SongSource.DROPBOX -> viewModel.scanDropboxAccount(account.email)
                                        com.beatraxus.app.model.SongSource.BOX -> viewModel.scanBoxAccount(account.email)
                                        com.beatraxus.app.model.SongSource.NEXTCLOUD -> {
                                            val nc = uiState.nextcloudAccounts.find { it.username == account.email }
                                            if (nc != null) viewModel.scanNextcloudAccount(nc.serverUrl, nc.username)
                                        }
                                        else -> {}
                                    }
                                },
                                onSyncTelegramChannel = { url -> viewModel.syncTelegramChannel(url) },
                                onDismiss = { activeMainSheet = null }
                            )
                        }

                        LibraryDropdown(
                            expanded = activeMainSheet == MainSheetType.DENSITY,
                            onDismiss = { activeMainSheet = null },
                            anchor = densityAnchor,
                            width = 220.dp
                        ) {
                            val isGrid = uiState.currentView in listOf(
                                LibraryView.ALBUMS, LibraryView.ARTISTS, LibraryView.FOLDERS,
                                LibraryView.YEARS, LibraryView.GENRES, LibraryView.PLAYLISTS
                            )
                            val isVideo = uiState.currentView in listOf(
                                LibraryView.VIDEO_ALL, LibraryView.VIDEO_FOLDERS,
                                LibraryView.VIDEO_RECENTLY_ADDED, LibraryView.VIDEO_RECENTLY_PLAYED,
                                LibraryView.VIDEO_FOLDER_DETAIL
                            )
                            DensityDropdownContent(
                                isGrid = isGrid,
                                isVideo = isVideo,
                                categoryGridColumns = categoryGridColumns,
                                onCategoryGridColumnsChange = { categoryGridColumns = it },
                                trackLayoutDensity = trackLayoutDensity,
                                onTrackLayoutDensityChange = { trackLayoutDensity = it },
                                videoLayoutDensity = videoLayoutDensity,
                                onVideoLayoutDensityChange = { videoLayoutDensity = it }
                            )
                        }
                    }
            }
            }

            // Depth shading when side menu is open: the page stays vivid next to the menu and
            // falls into shadow toward the far edge, with an accent glow bleeding in from the right.
            RecomposeScopeBox {
                if (drawerOpenAny) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer { }
                            .drawWithCache {
                                val shade = Brush.horizontalGradient(
                                    listOf(Color.Black.copy(alpha = 0.04f), Color.Black.copy(alpha = 0.42f))
                                )
                                val glow = Brush.radialGradient(
                                    colors = listOf(drawerAccent.copy(alpha = 0.22f), Color.Transparent),
                                    center = Offset(size.width, size.height * 0.5f),
                                    radius = size.height * 0.55f
                                )
                                onDrawBehind {
                                    val p = drawerProgressState.value.coerceIn(0f, 1f)
                                    drawRect(shade, alpha = p)
                                    drawRect(glow, alpha = p)
                                }
                            }
                            .clickable(
                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                indication = null
                            ) { showDrawer = false }
                    )
                    // slim accent grip on the right edge: a visual cue that the page can be tapped shut
                    Box(
                        Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 10.dp)
                            .width(4.dp)
                            .height(56.dp)
                            .graphicsLayer { alpha = drawerProgressState.value.coerceIn(0f, 1f) * 0.9f }
                            .clip(RoundedCornerShape(50))
                            .background(
                                Brush.verticalGradient(
                                    listOf(drawerAccent, Color.White.copy(alpha = 0.55f))
                                )
                            )
                    )
                }
            }
        }

        var showVideoProperties by remember { mutableStateOf<com.beatraxus.app.model.Video?>(null) }
        var videoToRename by remember { mutableStateOf<com.beatraxus.app.model.Video?>(null) }
        var videoToDelete by remember { mutableStateOf<com.beatraxus.app.model.Video?>(null) }

        // "Extract Audio" of the video long-press menu: a popup (same look as the Video Properties popup) lists the file's
        // audio tracks, the user chooses one and a destination folder, then the shared extraction manager saves
        // "[Language] Title.ext" and reports progress inside the menu row.
        val audioExtractState by com.beatraxus.app.util.VideoAudioExtractionManager.state.collectAsStateWithLifecycle()
        val extractUiScope = rememberCoroutineScope()
        var extractVideo by remember { mutableStateOf<com.beatraxus.app.model.Video?>(null) }
        var extractTracks by remember { mutableStateOf<List<com.beatraxus.app.util.VideoAudioExtractor.AudioTrackSummary>>(emptyList()) }
        var extractTrackChoice by remember { mutableIntStateOf(0) }
        var extractLoading by remember { mutableStateOf(false) }
        var showExtractTrackChooser by remember { mutableStateOf(false) }
        val extractFolderPicker = androidx.activity.compose.rememberLauncherForActivityResult(
            contract = androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()
        ) { tree: android.net.Uri? ->
            val v = extractVideo
            val t = extractTracks.firstOrNull { it.nativeIndex == extractTrackChoice }
            if (tree != null && v != null && t != null) {
                com.beatraxus.app.util.VideoAudioExtractionManager.start(context, v, t.nativeIndex, t.label, tree)
            }
        }
        if (showExtractTrackChooser) {
            val chosenTrack = extractTracks.firstOrNull { it.nativeIndex == extractTrackChoice }
            com.beatraxus.app.ui.components.InfoStyleDialog(
                title = "Extract Audio",
                icon = Icons.Rounded.Unarchive,
                onDismiss = { showExtractTrackChooser = false },
                footer = {
                    com.beatraxus.app.ui.components.InfoActionButton(
                        "Cancel",
                        onClick = { showExtractTrackChooser = false },
                        modifier = Modifier.weight(1f)
                    )
                    com.beatraxus.app.ui.components.InfoActionButton(
                        "Choose folder",
                        onClick = {
                            showExtractTrackChooser = false
                            extractFolderPicker.launch(null)
                        },
                        primary = true,
                        enabled = chosenTrack != null,
                        modifier = Modifier.weight(1f)
                    )
                }
            ) {
                com.beatraxus.app.ui.components.InfoSectionLabel("VIDEO")
                com.beatraxus.app.ui.components.InfoGlassBlock {
                    com.beatraxus.app.ui.components.InfoMetaRow("Title", extractVideo?.title.orEmpty())
                    com.beatraxus.app.ui.components.InfoMetaRow(
                        "Saved as",
                        "[${chosenTrack?.label ?: "Language"}] ${extractVideo?.title.orEmpty()}",
                        stacked = true,
                        showDivider = false
                    )
                }
                com.beatraxus.app.ui.components.InfoSectionLabel("WHICH AUDIO TRACK?")
                if (extractLoading) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = AccentBlue, strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Reading audio tracks…", color = Color.White.copy(0.6f), fontSize = 13.sp)
                    }
                }
                extractTracks.forEach { t ->
                    val selected = extractTrackChoice == t.nativeIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(BxRadius.Md))
                            .background(if (selected) AccentBlue.copy(0.16f) else Color.White.copy(0.05f))
                            .border(
                                if (selected) 1.dp else 0.5.dp,
                                if (selected) AccentBlue.copy(0.7f) else Color.White.copy(0.08f),
                                RoundedCornerShape(BxRadius.Md)
                            )
                            .clickable { extractTrackChoice = t.nativeIndex }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(34.dp).background(AccentBlue.copy(0.14f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.Rounded.AudioFile, null, tint = AccentBlue, modifier = Modifier.size(18.dp)) }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                t.bracketLabel, color = Color.White, fontSize = 14.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                listOfNotNull(
                                    t.mime.removePrefix("audio/").uppercase().takeIf { it.isNotBlank() },
                                    t.channelCount.takeIf { it > 0 }?.let { "$it ch" },
                                    t.sampleRate.takeIf { it > 0 }?.let { "${it / 1000f} kHz" }
                                ).joinToString(" · "),
                                color = Color.White.copy(0.5f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                        RadioButton(
                            selected = selected,
                            onClick = { extractTrackChoice = t.nativeIndex },
                            colors = RadioButtonDefaults.colors(selectedColor = AccentBlue, unselectedColor = Color.White.copy(0.5f))
                        )
                    }
                }
            }
        }

        var smoothExportVideo by remember { mutableStateOf<com.beatraxus.app.model.Video?>(null) }
        smoothExportVideo?.let { video ->
            com.beatraxus.app.smoothexport.SmoothExportScreen(video = video, onClose = { smoothExportVideo = null })
        }

        selectedVideoForOptions?.let { video ->
            ModalBottomSheet(
                onDismissRequest = { selectedVideoForOptions = null },
                containerColor = BgDeep,
                scrimColor = Color.Black.copy(0.6f)
            ) {
                VideoOptionsSheetContent(
                    video = video,
                    onDismiss = { selectedVideoForOptions = null },
                    onDelete = { videoToDelete = video },
                    onEditName = { videoToRename = video },
                    onMark = {
                        viewModel.setMultiSelectMode(true)
                        viewModel.toggleItemSelection(video.id)
                        selectedVideoForOptions = null
                    },
                    onShare = { 
                        val intent = viewModel.getShareVideoIntent(video)
                        context.startActivity(android.content.Intent.createChooser(intent, "Share Video"))
                    },
                    onProperties = { showVideoProperties = video; selectedVideoForOptions = null },
                    extractState = audioExtractState,
                    onExtractAudio = {
                        // The popup opens right away ("Reading audio tracks…") and always asks which track, even for one.
                        extractVideo = video
                        extractTracks = emptyList()
                        extractTrackChoice = 0
                        extractLoading = true
                        showExtractTrackChooser = true
                        extractUiScope.launch {
                            val tracks = com.beatraxus.app.util.VideoAudioExtractor.listAudioTracks(context, video.uri)
                            extractLoading = false
                            if (tracks.isEmpty()) {
                                showExtractTrackChooser = false
                                android.widget.Toast.makeText(context, "No audio track found in this video", android.widget.Toast.LENGTH_SHORT).show()
                            } else {
                                extractTracks = tracks
                                extractTrackChoice = tracks.first().nativeIndex
                            }
                        }
                    },
                    onCancelExtract = { com.beatraxus.app.util.VideoAudioExtractionManager.cancel() },
                    onSmoothUpgrade = { smoothExportVideo = video }
                )
            }
        }

        videoToRename?.let { video ->
            VideoRenameDialog(
                video = video,
                onDismiss = { videoToRename = null },
                onRename = { newName ->
                    viewModel.renameVideo(video, newName)
                    videoToRename = null
                }
            )
        }

        videoToDelete?.let { video ->
            com.beatraxus.app.ui.components.InfoStyleDialog(
                title = "Delete Video?",
                icon = Icons.Rounded.Delete,
                onDismiss = { videoToDelete = null },
                footer = {
                    com.beatraxus.app.ui.components.InfoActionButton("Cancel", onClick = { videoToDelete = null }, modifier = Modifier.weight(1f))
                    com.beatraxus.app.ui.components.InfoActionButton(
                        "Delete",
                        onClick = {
                            viewModel.deleteVideo(video)
                            videoToDelete = null
                            selectedVideoForOptions = null
                        },
                        danger = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            ) {
                com.beatraxus.app.ui.components.InfoGlassBlock {
                    com.beatraxus.app.ui.components.InfoMetaRow("File", video.title, showDivider = false)
                }
                Text(
                    "This will permanently remove the file from your device.",
                    color = Color.White.copy(0.7f),
                    fontSize = 13.sp
                )
            }
        }

        showVideoProperties?.let { video ->
            VideoPropertiesDialog(video = video, onDismiss = { showVideoProperties = null })
        }

        if (showPlaylistDialog) {
            PlaylistSelectionDialog(
                playlists = if (isVideoPlaylistMode && playlistDialogSong == null) videoPlaylists else playlists,
                onDismiss = {
                    showPlaylistDialog = false
                    playlistDialogSong = null
                },
                onSelect = { playlist ->
                    if (playlistDialogSong != null) {
                        viewModel.addSongToPlaylist(playlist.name, playlistDialogSong!!.id)
                    } else {
                        viewModel.addSelectedToPlaylist(playlist.name)
                    }
                    showPlaylistDialog = false
                    playlistDialogSong = null
                },
                onCreateNew = { name ->
                    if (playlistDialogSong != null) {
                        viewModel.addSongToPlaylist(name, playlistDialogSong!!.id)
                    } else if (uiState.selectedIds.isEmpty()) {
                        // Opened from the Playlists screen (+ button): just create an empty playlist.
                        viewModel.createPlaylist(name)
                    } else {
                        viewModel.addSelectedToPlaylist(name)
                    }
                    showPlaylistDialog = false
                    playlistDialogSong = null
                }
            )
        }

        if (playlistToDelete != null) {
            AlertDialog(
                onDismissRequest = { playlistToDelete = null },
                title = { Text("Delete Playlist?") },
                text = { Text("Are you sure you want to delete '${playlistToDelete?.name}'? This action cannot be undone.") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            playlistToDelete?.let { viewModel.deletePlaylist(it.id) }
                            playlistToDelete = null
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = Color.Red)
                    ) {
                        Text("Delete")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { playlistToDelete = null }) {
                        Text("Cancel")
                    }
                },
                containerColor = bgTone(0xFF1A1A1A),
                titleContentColor = Color.White,
                textContentColor = Color.White.copy(0.7f)
            )
        }

        // Floating Add button on Playlists view to create new playlists
        RecomposeScopeBox {
            // Stays composed while the drawer moves and fades out / back in with it (it used to vanish and pop back
            // in a single frame); it only takes taps once the page is fully back.
            if (uiState.currentView == LibraryView.PLAYLISTS && !showFullPlayer) {
                val isMiniPlayerVisible = uiState.currentSong != null
                val bottomPadding by animateDpAsState(
                    targetValue = if (isMiniPlayerVisible) 80.dp else 16.dp,
                    label = "fab_bottom_padding"
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = bottomPadding, end = 16.dp)
                        .graphicsLayer {
                            val fade = (drawerProgressState.value / 0.6f).coerceIn(0f, 1f)
                            alpha = 1f - fade
                            val s = 1f - 0.15f * fade
                            scaleX = s
                            scaleY = s
                            // scale about the button's own corner, not the middle of the whole screen
                            transformOrigin = TransformOrigin(1f, 1f)
                        },
                    contentAlignment = Alignment.BottomEnd
                ) {
                    Surface(
                        shape = RoundedCornerShape(BxRadius.Xl),
                        color = AccentBlue,
                        tonalElevation = 6.dp,
                        modifier = Modifier
                            .size(56.dp)
                            .clickable(enabled = drawerFullyClosed) {
                                playlistDialogSong = null
                                showPlaylistDialog = true
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Add, null, tint = Color.Black, modifier = Modifier.size(28.dp))
                        }
                    }
                }
            }
        }

        if (playerComposed) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(100f)
                .onGloballyPositioned {
                    miniBarGeometry.wrapperOrigin = it.positionInRoot()
                    miniBarGeometry.wrapperSize = Size(it.size.width.toFloat(), it.size.height.toFloat())
                }
                // Reveal: the screen is clipped to a rounded rectangle that starts as the mini player's exact bounds
                // and grows to full screen (and the reverse on close). Progress is read here, in the draw phase.
                .drawWithContent {
                    val p = playerExpand.value.coerceIn(0f, 1f)
                    // Do not keep the full player inside a nearly-full-size rounded clip for the last
                    // fraction of the animation. On some frame timings the value can remain just below
                    // 0.999f long enough to leave a visible top/right edge or an empty corner.
                    // The reveal is visually complete by 99%; release the clip slightly before the
                    // animation endpoint in both directions.
                    if (p >= 0.99f) {
                        drawContent()
                        return@drawWithContent
                    }
                    val clip = androidx.compose.ui.graphics.Path().apply {
                        addRoundRect(miniBarGeometry.revealRect(p, size.width, size.height, this@drawWithContent.density))
                    }
                    clipPath(clip) {
                        this@drawWithContent.drawContent()
                    }
                }
        ) {
        // The bar's background, stretched with the growing window, over a solid base. Both are one layer whose opacity
        // is the fade above: at 0 the real bar shows (static, animated or black), at 1 the card covers it. The base keeps
        // a semi-transparent Mini Player Background (Solid mode) from letting the list show through once faded in.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = miniBarGeometry.card.value.coerceIn(0f, 1f) }
                .drawBehind {
                    val p = playerExpand.value.coerceIn(0f, 1f)
                    val screenTone = androidx.compose.ui.graphics.lerp(currentDominantColor, Color.Black, 0.72f)
                    drawRect(androidx.compose.ui.graphics.lerp(miniBarGeometry.barTint, screenTone, nowPlayingStep(0f, 0.8f, p)))
                }
        ) {
            StretchedBarBackground(
                geometry = miniBarGeometry,
                progress = { playerExpand.value },
                painter = revealArtPainter,
                appearance = uiState.appearance,
                dominant = currentDominantColor
            )
        }
        // The screen's content fades in as the rectangle grows (so the bar shows through at first). Reversed on close.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = playerExpand.value.coerceIn(0f, 1f)
                    // When the title, artist and play button fly, the rest of the screen (seek bar, controls) arrives
                    // last, so the eye follows the carried-over content first. The backdrop is already there: the card's
                    // backing takes on its tone early (see the reveal above).
                    // Spread over most of the travel, so the bar's background turns into the screen's own one gradually.
                    alpha = if (miniBarGeometry.metaReady()) nowPlayingStep(0.12f, 0.85f, p) else nowPlayingStep(0.04f, 0.6f, p)
                }
                // The screen slides up with the cover, locked to it (instead of sitting still behind the growing
                // window). This is a draw-time translation only: layout bounds are untouched, so the cover still
                // reports its real resting position as the flying art's landing spot.
                .drawWithContent {
                    val lift = miniBarGeometry.screenLiftPx(playerExpand.value.coerceIn(0f, 1f))
                    if (lift == 0f) drawContent() else translate(top = lift) { this@drawWithContent.drawContent() }
                }
        ) {
            com.beatraxus.app.ui.utils.ProvideLiveAudioLevel(viewModel, uiState.isPlaying) {
                // Live radio gets its own Now Playing screen; the song screen below is used for
                // everything else. This follows uiState.currentSong, so switching between a radio
                // station and a song swaps the screens automatically.
                val radioSong = uiState.currentSong?.takeIf { it.isRadioStream }
                if (radioSong != null) {
                    RadioNowPlayingScreen(
                        song = radioSong,
                        isPlaying = uiState.isPlaying,
                        uiState = uiState,
                        isFavorite = favorites.contains(radioSong.id),
                        onFavoriteClick = { viewModel.toggleFavorite(radioSong) },
                        onPlayPause = { viewModel.togglePlayPause() },
                        onPlayStation = { viewModel.playSong(it) },
                        onClose = { showFullPlayer = false },
                        onOpenEqualizer = onNavigateToDsp,
                        onSetSleepTimer = { seconds, finishTrack, playCount ->
                            viewModel.setSleepTimer(seconds, finishTrack, playCount)
                        },
                        onStopSleepTimer = { viewModel.stopSleepTimer() }
                    )
                    return@ProvideLiveAudioLevel
                }
                com.beatraxus.app.ui.theme.ProvideIconStyle(uiState.appearance.nowPlayingIconStyle) {
                    NowPlayingScreen(
                    song = uiState.currentSong,
                    isPlaying = uiState.isPlaying,
                    progressMs = { progressMs },
                    durationMs = uiState.currentSong?.durationMs ?: 0L,
                    shuffleMode = uiState.shuffleMode,
                    repeatMode = uiState.repeatMode,
                    uiState = uiState,
                    onPlayPause = { viewModel.togglePlayPause() },
                    onNext = { viewModel.skipToNext() },
                    onPrevious = { viewModel.skipToPrevious() },
                    onShuffle = { viewModel.toggleShuffle() },
                    onRepeat = { viewModel.toggleRepeat() },
                    onSeek = { viewModel.seekTo(it) },
                    onTagsSaved = { s, t -> viewModel.applyEditedTags(s, t) },
                    onLoadLyrics = { s -> viewModel.loadEditableLyrics(s) },
                    onPlaySongs = { list, index -> viewModel.playList(list, index) },
                    onPauseLocalPlayback = { viewModel.pausePlayback() },
                    captureLiveWindow = { viewModel.captureLiveWindow() },
                    onClose = { showFullPlayer = false },
                    onOpenEqualizer = onNavigateToDsp,
                    onToggleQueue = { viewModel.toggleQueue() },
                    onRemoveFromQueue = { viewModel.removeFromQueue(it) },
                    onMoveInQueue = { from, to -> viewModel.moveInQueue(from, to) },
                    onPlayFromQueue = { viewModel.playFromQueue(it) },
                    previousSongs = uiState.previousSongs,
                    upcomingSongs = uiState.upcomingSongs,
                    isFavorite = uiState.currentSong?.let { favorites.contains(it.id) } ?: false,
                    onFavoriteClick = { uiState.currentSong?.let { viewModel.toggleFavorite(it) } },
                    onNavigateToAlbum = { album ->
                        viewModel.setCameFromNowPlaying(true)
                        viewModel.setLibraryView(com.beatraxus.app.model.LibraryView.ALBUM_DETAIL, album)
                        showFullPlayer = false
                    },
                    onNavigateToInspector = { songId ->
                        onNavigateToInspector(songId)
                    },
                    onPlayerDrag = { onPlayerDragState.value(it) },
                    onPlayerDragEnd = { onPlayerDragEndState.value(it) },
                    onArtBounds = { miniBarGeometry.playerArt = it },
                    artHidden = { miniBarGeometry.artFlying(playerExpand.value) },
                    onTitleBounds = { miniBarGeometry.playerTitle = it },
                    onArtistBounds = { miniBarGeometry.playerArtist = it },
                    onPlayBounds = { miniBarGeometry.playerPlay = it },
                    metaHidden = { miniBarGeometry.metaFlying(playerExpand.value) },
                    playerSettled = { playerOpenNow && playerExpand.value >= 0.999f },
                    onSetShowSongInfoConsumed = { viewModel.setShowSongInfo(false) },
                    onClearPendingInspectorReturn = { viewModel.setPendingInspectorReturn(null) },
                    onToggleLyrics = { viewModel.toggleLyrics() },
                    onAdjustOffset = { viewModel.adjustLyricsOffset(it) },
                    onSetLyricsOffset = { viewModel.setLyricsOffset(it) },
                    onSearchLyricsOnline = { viewModel.forceSearchLyricsOnline() },
                    lyricsTranslationStatus = viewModel.lyricsTranslationStatus.collectAsState().value,
                    onSetLyricsTranslation = { enabled, language -> viewModel.setLyricsTranslation(enabled, language) },
                    onLoadLyricsCandidates = { viewModel.loadLyricsCandidates() },
                    onApplyLyricsCandidate = { viewModel.applyLyricsCandidate(it) },
                    showPipelineOverlay = showPipelineOverlay,
                    onTogglePipeline = { showPipelineOverlay = it },
                    onSetSleepTimer = { seconds, finishTrack, playCount ->
                        viewModel.setSleepTimer(seconds, finishTrack, playCount)
                    },
                    onStopSleepTimer = { viewModel.stopSleepTimer() },
                    onAddToPlaylist = { song ->
                        playlistDialogSong = song
                        showPlaylistDialog = true
                    },
                    onDeleteSong = { song ->
                        // We'll reuse the existing songToDelete state if possible, or just call directly if safe
                        // MainScreen already has songToDelete logic for the main list
                        viewModel.deleteSong(song)
                    },
                    onGoToArtist = { artist ->
                        viewModel.setLibraryView(com.beatraxus.app.model.LibraryView.ARTIST_DETAIL, artist)
                        showFullPlayer = false
                    },
                    onGoToFolder = { folder, name ->
                        viewModel.navigateToFolder(folder, name)
                        showFullPlayer = false
                    },
                    onGoToGenre = { genre ->
                        viewModel.setLibraryView(com.beatraxus.app.model.LibraryView.GENRE_DETAIL, genre)
                        showFullPlayer = false
                    }
                )
                }
            }
        } // end content graphicsLayer Box

        // Shared album art: one copy of the cover travels from the bar's thumbnail to the Now Playing cover (and back on
        // close), driven by the same 0..1 value as the screen. Both real covers are hidden while it flies, so it is one
        // continuous object. It is laid out once at the cover's final size and only scaled / moved / re-rounded in the
        // layer, so it costs no recomposition or relayout per frame.
        val flyingSong = uiState.currentSong
        if (flyingSong != null && !flyingSong.isRadioStream && !flyingSong.isFromVideo) {
            val flyContext = LocalContext.current
            val flyModel = remember(flyingSong.id, flyingSong.albumArtUri, fullCoverFly) {
                nowPlayingArtRequest(flyContext, flyingSong.albumArtUri, fullCoverFly)
            }
            DisposableEffect(Unit) { onDispose { miniBarGeometry.artReady = false } }
            AsyncImage(
                model = flyModel,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onSuccess = { miniBarGeometry.artReady = true },
                onError = { miniBarGeometry.artReady = true },
                modifier = Modifier
                    .layout { measurable, _ ->
                        val r = miniBarGeometry.playerArt
                        val w = r?.width?.let { kotlin.math.round(it).toInt() } ?: 0
                        val h = r?.height?.let { kotlin.math.round(it).toInt() } ?: 0
                        val placeable = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(w, h))
                        layout(w, h) { placeable.place(0, 0) }
                    }
                    .graphicsLayer {
                        val p = playerExpand.value.coerceIn(0f, 1f)
                        val f = miniBarGeometry.flyFrame(p, fullCoverFly)
                        if (f == null) {
                            alpha = 0f
                            return@graphicsLayer
                        }
                        val o = miniBarGeometry.wrapperOrigin
                        // The cover is laid out once at its final size. The visible window (a Crop of it) grows from the
                        // bar's square thumbnail to the cover's final rectangle: for the framed cover that is a square,
                        // for Full Cover Art it is the screen-wide box at the very top of the screen.
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                        translationX = f.left - o.x - f.winLeft * f.scale
                        translationY = f.top - o.y - f.winTop * f.scale
                        scaleX = f.scale
                        scaleY = f.scale
                        val endCorner = if (fullCoverFly) 0f else 28.dp.toPx()
                        val corner = miniBarGeometry.artCornerPx + (endCorner - miniBarGeometry.artCornerPx) * p
                        shape = FlyWindowShape(f.winLeft, f.winTop, f.winW, f.winH, corner / f.scale)
                        clip = true
                        if (fullCoverFly) compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                    }
                    // Drawn AFTER the graphics layer in the modifier chain, so it runs inside the layer: in the cover's own
                    // coordinates and (Offscreen) on the cover only. Before the layer it hit the whole screen behind it.
                    .drawWithContent {
                        drawContent()
                        val p = playerExpand.value.coerceIn(0f, 1f)
                        val f = miniBarGeometry.flyFrame(p, fullCoverFly) ?: return@drawWithContent
                        val winSize = Size(f.winW, f.winH)
                        val winTopLeft = Offset(f.winLeft, f.winTop)
                        if (fullCoverFly) {
                            // Full Cover Art: the real cover melts into the backdrop at its bottom and has a light scrim
                            // under the status bar. Both fade in over the flight, so the handover to the real cover
                            // (which carries them) shows no change.
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0f to Color.Black.copy(alpha = 0.30f * nowPlayingStep(0f, 0.7f, p)),
                                    0.18f to Color.Transparent,
                                    startY = f.winTop,
                                    endY = f.winTop + f.winH
                                ),
                                topLeft = winTopLeft,
                                size = winSize
                            )
                            drawRect(
                                brush = flyCoverFadeBrush(nowPlayingStep(0f, 0.7f, p), f.winTop, f.winTop + f.winH),
                                topLeft = winTopLeft,
                                size = winSize,
                                blendMode = BlendMode.DstIn
                            )
                        } else if (p > 0f) {
                            // Cover edge fades in during the flight, so nothing changes at the handover to the real cover.
                            val w = 1.dp.toPx()
                            val rr = (28.dp.toPx() * p + miniBarGeometry.artCornerPx * (1f - p)) / f.scale - w / 2f
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.10f * p),
                                topLeft = Offset(f.winLeft + w / 2f, f.winTop + w / 2f),
                                size = Size(f.winW - w, f.winH - w),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(rr.coerceAtLeast(0f), rr.coerceAtLeast(0f)),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(w)
                            )
                        }
                    }
            )

            // Shared title, artist and play button: the same 0..1 value carries them from the bar to their place on the
            // Now Playing screen (and back). They are drawn here, in the draw phase only, with the text re-measured per
            // frame at the interpolated size, so the motion costs no recomposition. The real pieces are hidden while
            // these fly (metaHidden / graphicsLayer alpha), so each one is a single continuous object.
            val flyTitleStyle = MaterialTheme.typography.headlineSmall
            val flyArtistStyle = MaterialTheme.typography.titleMedium
            val flyBarStyle = MaterialTheme.typography.bodyLarge
            val flyMeasurer = rememberTextMeasurer()
            val flyTransport = remember { transportIcons() }
            // These are painted directly, so each takes the icon set of the screen it flies from or to.
            val flyBarIcon = rememberVectorPainter(
                com.beatraxus.app.ui.theme.rememberStyledIcon(if (uiState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow)
            )
            val flyPlayerIcon = rememberVectorPainter(
                remember(uiState.isPlaying, uiState.appearance.nowPlayingIconStyle) {
                    com.beatraxus.app.ui.theme.IconPacks.styled(
                        flyContext, uiState.appearance.nowPlayingIconStyle,
                        if (uiState.isPlaying) flyTransport.pause else flyTransport.play
                    )
                }
            )
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val p = playerExpand.value.coerceIn(0f, 1f)
                        if (!miniBarGeometry.metaFlying(p)) return@drawBehind
                        val bTitle = miniBarGeometry.barTitle ?: return@drawBehind
                        val bArtist = miniBarGeometry.barArtist ?: return@drawBehind
                        val bPlay = miniBarGeometry.barPlay ?: return@drawBehind
                        val fTitle = miniBarGeometry.playerTitle ?: return@drawBehind
                        val fArtist = miniBarGeometry.playerArtist ?: return@drawBehind
                        val fPlay = miniBarGeometry.playerPlay ?: return@drawBehind
                        val o = miniBarGeometry.wrapperOrigin
                        // Staggered choreography: the cover leads, the title and artist leave a little later and arrive
                        // last (so they do not cross the still-growing cover early), and the play button glides on its own.
                        val tp = nowPlayingStep(0.06f, 0.98f, p).let { it * it * (3f - 2f * it) }
                        val pp = nowPlayingStep(0f, 1f, p)

                        // Soft scrim behind the text while it crosses the cover (peaks mid-flight, gone at both ends).
                        run {
                            val band = 24.dp.toPx()
                            val top = flyLerp(bTitle.top, fTitle.top, tp) - o.y - band
                            val bottom = flyLerp(bArtist.bottom, fArtist.bottom, tp) - o.y + band
                            val a = 0.5f * kotlin.math.sin(Math.PI.toFloat() * p)
                            if (a > 0.01f && bottom > top) {
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0f to Color.Transparent,
                                        0.5f to Color.Black.copy(alpha = a),
                                        1f to Color.Transparent,
                                        startY = top,
                                        endY = bottom
                                    ),
                                    topLeft = Offset(0f, top),
                                    size = Size(size.width, bottom - top)
                                )
                            }
                        }

                        // Title
                        val titleStyle = TextStyle(
                            color = Color.White,
                            fontSize = flyLerpSp(miniBarGeometry.titleSize, 24.sp, tp),
                            lineHeight = flyLerpSp(miniBarGeometry.titleLineHeight, flyTitleStyle.lineHeight, tp),
                            letterSpacing = flyLerpSp(flyBarStyle.letterSpacing, flyTitleStyle.letterSpacing, tp),
                            fontWeight = FontWeight.Bold
                        )
                        val titleLayout = flyMeasurer.measure(
                            text = flyingSong.title,
                            style = titleStyle,
                            overflow = TextOverflow.Ellipsis,
                            maxLines = 1,
                            constraints = androidx.compose.ui.unit.Constraints(
                                maxWidth = flyLerp(bTitle.width, fTitle.width, tp).toInt().coerceAtLeast(1)
                            )
                        )
                        drawText(
                            titleLayout,
                            topLeft = Offset(
                                flyLerp(bTitle.left, fTitle.left, tp) - o.x,
                                flyLerp(bTitle.top, fTitle.top, tp) - o.y
                            )
                        )

                        // Artist (the screen adds the album after it: that part fades in once the line is on its way)
                        val artistStyle = TextStyle(
                            color = Color.White.copy(alpha = flyLerp(miniBarGeometry.artistAlpha, 0.6f, tp)),
                            fontSize = flyLerpSp(miniBarGeometry.artistSize, 15.sp, tp),
                            lineHeight = flyLerpSp(miniBarGeometry.artistLineHeight, flyArtistStyle.lineHeight, tp),
                            letterSpacing = flyLerpSp(flyBarStyle.letterSpacing, flyArtistStyle.letterSpacing, tp),
                            fontWeight = if (miniBarGeometry.artistMedium) FontWeight.Medium
                            else FontWeight((flyLerp(FontWeight.Normal.weight.toFloat(), FontWeight.Medium.weight.toFloat(), p)).toInt())
                        )
                        val artistMaxW = flyLerp(bArtist.width, fArtist.width, tp).toInt().coerceAtLeast(1)
                        val artistLayout = flyMeasurer.measure(
                            text = flyingSong.artist,
                            style = artistStyle,
                            overflow = TextOverflow.Ellipsis,
                            maxLines = 1,
                            constraints = androidx.compose.ui.unit.Constraints(maxWidth = artistMaxW)
                        )
                        val artistTopLeft = Offset(
                            flyLerp(bArtist.left, fArtist.left, tp) - o.x,
                            flyLerp(bArtist.top, fArtist.top, tp) - o.y
                        )
                        drawText(artistLayout, topLeft = artistTopLeft)
                        val albumAlpha = nowPlayingStep(0.45f, 0.9f, p)
                        if (albumAlpha > 0f && flyingSong.album.isNotBlank()) {
                            val albumLayout = flyMeasurer.measure(
                                text = " \u2022 ${flyingSong.album}",
                                style = artistStyle.copy(color = artistStyle.color.copy(alpha = artistStyle.color.alpha * albumAlpha)),
                                overflow = TextOverflow.Ellipsis,
                                maxLines = 1,
                                constraints = androidx.compose.ui.unit.Constraints(
                                    maxWidth = (artistMaxW - artistLayout.size.width).coerceAtLeast(1)
                                )
                            )
                            if (artistLayout.size.width < artistMaxW) {
                                drawText(
                                    albumLayout,
                                    topLeft = Offset(artistTopLeft.x + artistLayout.size.width, artistTopLeft.y)
                                )
                            }
                        }

                        // Play / pause: the bar's button grows into the big Now Playing button. A bare bar icon (classic
                        // style) gains the white disc along the way; the icon cross-fades from the bar's glyph to the
                        // screen's, and turns black once it sits on the disc.
                        val pw = flyLerp(bPlay.width, fPlay.width, pp)
                        val ph = flyLerp(bPlay.height, fPlay.height, pp)
                        val cx = flyLerp(bPlay.left, fPlay.left, pp) - o.x + pw / 2f
                        val cy = flyLerp(bPlay.top, fPlay.top, pp) - o.y + ph / 2f
                        val discAlpha = if (miniBarGeometry.playHasCircle) 1f else nowPlayingStep(0f, 0.5f, p)
                        val diameter = kotlin.math.min(pw, ph)
                        drawCircle(
                            color = Color.White.copy(alpha = discAlpha),
                            radius = diameter / 2f,
                            center = Offset(cx, cy)
                        )
                        val iconSz = diameter * flyLerp(miniBarGeometry.playIconFrac, 0.5f, pp)
                        val swap = nowPlayingStep(0.15f, 0.6f, p)
                        val barTint = if (miniBarGeometry.playHasCircle) Color.Black
                        else androidx.compose.ui.graphics.lerp(Color.White, Color.Black, nowPlayingStep(0f, 0.5f, p))
                        translate(left = cx - iconSz / 2f, top = cy - iconSz / 2f) {
                            with(flyBarIcon) {
                                draw(Size(iconSz, iconSz), alpha = 1f - swap, colorFilter = ColorFilter.tint(barTint))
                            }
                            with(flyPlayerIcon) {
                                draw(Size(iconSz, iconSz), alpha = swap, colorFilter = ColorFilter.tint(Color.Black))
                            }
                        }
                    }
            )
        }
        } // end clip Box
        } // end if (playerComposed)

        AnimatedVisibility(
            visible = showPipelineOverlay && !uiState.showQueue && !showFullPlayer, // NowPlayingScreen shows its own sheet
            modifier = Modifier.fillMaxSize().zIndex(110f),
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180))
        ) {
            uiState.currentSong?.let { song ->
                AudioPipelineOverlay(
                    song = song,
                    uiState = uiState,
                    onDismiss = { showPipelineOverlay = false },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
fun CastSheetContent(
    currentSong: com.beatraxus.app.model.Song?,
    onCast: (androidx.mediarouter.media.MediaRouter.RouteInfo) -> Unit,
    onDismiss: () -> Unit
) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .background(AccentBlue.copy(0.15f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Cast, null, tint = AccentBlue, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(14.dp))
            Text(
                "CAST TO DEVICE",
                color = Color.White,
                fontWeight = FontWeight.Black,
                fontSize = 14.sp,
                letterSpacing = 1.sp
            )
        }

        HorizontalDivider(color = Color.White.copy(0.08f), modifier = Modifier.padding(horizontal = 16.dp))

        if (com.beatraxus.app.cast.CastManager.availableDevices.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    color = AccentBlue.copy(0.5f),
                    strokeWidth = 2.dp
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    "Searching for devices...",
                    color = Color.White.copy(0.5f),
                    fontSize = 13.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.heightIn(max = 280.dp),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                items(com.beatraxus.app.cast.CastManager.availableDevices) { route ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onCast(route); onDismiss() }
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .clip(RoundedCornerShape(BxRadius.Sm))
                            .background(Color.White.copy(0.03f))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(Color.White.copy(0.08f), RoundedCornerShape(BxRadius.Sm)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Tv, null, tint = Color.White.copy(0.8f), modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                route.name,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(modifier = Modifier.size(6.dp).background(Color(0xFF00E676), CircleShape))
                                Spacer(Modifier.width(6.dp))
                                Text("Ready to cast", color = Color(0xFF00E676).copy(0.8f), fontSize = 11.sp)
                            }
                        }
                        Icon(Icons.Rounded.ChevronRight, null, tint = Color.White.copy(0.3f), modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        if (com.beatraxus.app.cast.CastManager.isConnected) {
            Box(
                modifier = Modifier
                    .padding(16.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(BxRadius.Md))
                    .background(Color(0xFFFF5252).copy(0.08f))
                    .border(1.dp, Color(0xFFFF5252).copy(0.15f), RoundedCornerShape(BxRadius.Md))
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "CURRENTLY CASTING",
                            color = Color(0xFFFF5252).copy(0.7f),
                            fontWeight = FontWeight.Black,
                            fontSize = 9.sp,
                            letterSpacing = 1.sp
                        )
                        Text(
                            com.beatraxus.app.cast.CastManager.connectedDeviceName ?: "Device",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }

                    IconButton(
                        onClick = { com.beatraxus.app.cast.CastManager.stopCast(); onDismiss() },
                        modifier = Modifier
                            .size(36.dp)
                            .background(Color(0xFFFF5252), CircleShape)
                    ) {
                        Icon(Icons.Rounded.Close, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun CastDevicePopup(
    expanded: Boolean,
    onDismiss: () -> Unit,
    anchorBounds: Rect,
    currentSong: com.beatraxus.app.model.Song?,
    onCast: (androidx.mediarouter.media.MediaRouter.RouteInfo) -> Unit
) {
    GlassMenuPopup(
        expanded = expanded,
        onDismiss = onDismiss,
        anchorBounds = anchorBounds,
        cardWidth = 240.dp
    ) {
        CastSheetContent(currentSong, onCast, onDismiss)
    }
}

@Composable
fun LayoutDensityPopup(
    expanded: Boolean,
    onDismiss: () -> Unit,
    anchorBounds: Rect,
    isGrid: Boolean,
    categoryGridColumns: Int,
    onCategoryGridColumnsChange: (Int) -> Unit,
    trackLayoutDensity: Int,
    onTrackLayoutDensityChange: (Int) -> Unit
) {
    GlassMenuPopup(
        expanded = expanded,
        onDismiss = onDismiss,
        anchorBounds = anchorBounds,
        cardWidth = 240.dp
    ) {
        val maxVal = if (isGrid) 5f else 6f
        val currentVal = if (isGrid) categoryGridColumns.toFloat() else trackLayoutDensity.toFloat()

        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    if (isGrid) Icons.Rounded.GridView else Icons.Rounded.FormatLineSpacing,
                    null,
                    tint = AccentBlue,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isGrid) "GRID COLUMNS" else "LAYOUT DENSITY",
                    color = Color.White.copy(0.8f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp
                )
            }

            Spacer(Modifier.height(24.dp))

            Box(contentAlignment = Alignment.Center) {
                Slider(
                    value = currentVal,
                    onValueChange = { newSize ->
                        if (isGrid) {
                            onCategoryGridColumnsChange(newSize.toInt().coerceIn(1, 5))
                        } else {
                            onTrackLayoutDensityChange(newSize.toInt().coerceIn(1, 6))
                        }
                    },
                    valueRange = 1f..maxVal,
                    steps = (maxVal - 2).toInt(),
                    colors = SliderDefaults.colors(
                        thumbColor = AccentBlue,
                        activeTrackColor = AccentBlue,
                        inactiveTrackColor = Color.White.copy(0.1f)
                    ),
                    modifier = Modifier.height(24.dp)
                )
            }

            Spacer(Modifier.height(16.dp))

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(AccentBlue.copy(0.12f), CircleShape)
                    .border(1.dp, AccentBlue.copy(0.3f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = currentVal.toInt().toString(),
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    fontSize = 18.sp
                )
            }
        }
    }
}

data class CloudAccountUi(
    val email: String,
    val accountName: String,
    val enabled: Boolean,
    val source: com.beatraxus.app.model.SongSource
)

@Composable
fun CloudDrivePopup(
    expanded: Boolean,
    onDismiss: () -> Unit,
    anchorBounds: Rect,
    accounts: List<CloudAccountUi>,
    telegramChannels: List<com.beatraxus.app.model.TelegramChannel>,
    onSelectAccount: (String?) -> Unit,
    onSelectTelegramChannel: (String) -> Unit,
    onRefreshAccount: (CloudAccountUi) -> Unit,
    onSyncTelegramChannel: (String) -> Unit
) {
    val enabledAccounts = remember(accounts) { accounts.filter { it.enabled } }

    GlassMenuPopup(
        expanded = expanded,
        onDismiss = onDismiss,
        anchorBounds = anchorBounds,
        cardWidth = 240.dp
    ) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            Text(
                "CLOUD ACCOUNTS",
                color = Color.White,
                fontWeight = FontWeight.Black,
                fontSize = 14.sp,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
            )

            // Option to show ALL cloud songs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectAccount(null); onDismiss() }
                    .padding(horizontal = 10.dp, vertical = 3.dp)
                    .clip(RoundedCornerShape(BxRadius.Sm))
                    .background(Color.White.copy(0.04f))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(30.dp).background(AccentBlue.copy(0.15f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.CloudQueue, null, tint = AccentBlue, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text("All Accounts", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp, horizontal = 14.dp), color = Color.White.copy(0.08f))

            if (enabledAccounts.isEmpty()) {
                Text(
                    "No accounts connected",
                    color = Color.White.copy(0.4f),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    textAlign = TextAlign.Center
                )
            } else {
                enabledAccounts.forEach { account ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectAccount(account.email); onDismiss() }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                            .clip(RoundedCornerShape(BxRadius.Sm))
                            .background(Color.White.copy(0.03f))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(36.dp).background(Color.White.copy(0.08f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.AccountCircle, null, tint = Color.White.copy(0.5f), modifier = Modifier.size(22.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                account.accountName,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                account.email,
                                color = Color.White.copy(0.4f),
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Surface(
                            onClick = { onRefreshAccount(account) },
                            color = AccentBlue.copy(0.15f),
                            shape = RoundedCornerShape(BxRadius.Md),
                            modifier = Modifier.height(26.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Sync, null, tint = AccentBlue, modifier = Modifier.size(12.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("SYNC", color = AccentBlue, fontSize = 9.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }
            }

            val enabledChannels = telegramChannels.filter { it.enabled }
            if (enabledChannels.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "TELEGRAM CHANNELS",
                    color = Color.White.copy(0.5f),
                    fontWeight = FontWeight.Black,
                    fontSize = 10.sp,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )

                enabledChannels.forEach { channel ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectTelegramChannel(channel.url); onDismiss() }
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                            .clip(RoundedCornerShape(BxRadius.Sm))
                            .background(Color(0xFF2AABEE).copy(0.05f))
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .background(Color(0xFF2AABEE).copy(0.15f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                channel.name.firstOrNull()?.uppercaseChar()?.toString() ?: "",
                                color = Color(0xFF2AABEE),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            channel.name,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            onClick = { onSyncTelegramChannel(channel.url) },
                            color = Color(0xFF2AABEE).copy(0.12f),
                            shape = RoundedCornerShape(BxRadius.Md),
                            modifier = Modifier.height(26.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Sync, null, tint = Color(0xFF2AABEE), modifier = Modifier.size(12.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("SYNC", color = Color(0xFF2AABEE), fontSize = 9.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
fun HomeScreen(
    viewModel: PlayerViewModel,
    uiState: com.beatraxus.app.model.PlayerUiState,
    listState: LazyListState,
    onNavigateToSettings: () -> Unit = {},
    onOpenDrawer: () -> Unit = {}
) {
    val recentlyPlayed by viewModel.homeRecentlyPlayed.collectAsStateWithLifecycle()
    val quickPicks by viewModel.homeQuickPicks.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val artists by viewModel.artists.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    // Home follows the Local / Cloud / Combined selector, so every section below uses only the songs of that mode.
    val allSongs by viewModel.homeSongs.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val aiAnalysis by viewModel.aiAnalysis.collectAsStateWithLifecycle()
    val songProfiles by viewModel.songProfiles.collectAsStateWithLifecycle()
    val videos by viewModel.modeVideos.collectAsStateWithLifecycle()
    val videoFolders by viewModel.videoFolders.collectAsStateWithLifecycle()
    val isVideoMode = uiState.playbackMode == com.beatraxus.app.model.PlaybackMode.VIDEO
    
    var showAllMoodsDialog by remember { mutableStateOf(false) }

    val allMoods = remember {
        listOf(
            MoodData("Sleep", Icons.Rounded.Bedtime, Color(0xFF5E5CE6), listOf("Sleep", "Ambient", "Calm")),
            MoodData("Calm", Icons.Rounded.SelfImprovement, Color(0xFF32D74B), listOf("Calm", "Relaxing", "Chill", "Acoustic")),
            MoodData("Focus", Icons.Rounded.CenterFocusStrong, Color(0xFF00F2FF), listOf("Focus", "Classical", "Lofi")),
            MoodData("Energetic", Icons.Rounded.FlashOn, Color(0xFFFFD60A), listOf("Energy", "EDM", "Dance")),
            MoodData("Workout", Icons.Rounded.FitnessCenter, Color(0xFFFF6B00), listOf("Workout", "Gym", "Hip-Hop")),
            MoodData("Happy", Icons.Rounded.SentimentVerySatisfied, Color(0xFFFFC107), listOf("Happy", "Pop", "Feel Good")),
            MoodData("Sad", Icons.Rounded.WaterDrop, Color(0xFF5C6BC0), listOf("Sad", "Blues", "Ballad")),
            MoodData("Romantic", Icons.Rounded.Favorite, Color(0xFFFF4081), listOf("Romantic", "Love", "R&B")),
            MoodData("Party", Icons.Rounded.Celebration, Color(0xFFE040FB), listOf("Party", "Dance", "Club")),
            MoodData("Motivational", Icons.Rounded.EmojiEvents, Color(0xFFFF9100), listOf("Motivational", "Inspirational")),
            MoodData("Aggressive", Icons.Rounded.Whatshot, Color(0xFFFF1744), listOf("Aggressive", "Metal", "Rock")),
            MoodData("Meditation", Icons.Rounded.Spa, Color(0xFF00BFA5), listOf("Meditation", "Yoga", "Ambient")),
            MoodData("Emotional", Icons.Rounded.TheaterComedy, Color(0xFF7C4DFF), listOf("Emotional", "Soul")),
            MoodData("Epic", Icons.Rounded.Landscape, Color(0xFFFF6D00), listOf("Epic", "Soundtrack", "Cinematic")),
            MoodData("Dark", Icons.Rounded.NightsStay, Color(0xFF37474F), listOf("Dark", "Gothic", "Industrial")),
            // New moods created by the in-app AI (see engine/smart/SongProfiler.kt)
            MoodData("Late Night", Icons.Rounded.DarkMode, Color(0xFF3F51B5), listOf("Late Night", "Night")),
            MoodData("Rainy Day", Icons.Rounded.WaterDrop, Color(0xFF29B6F6), listOf("Rainy Day", "Rain")),
            MoodData("Road Trip", Icons.Rounded.DirectionsCar, Color(0xFF26A69A), listOf("Road Trip", "Drive")),
            MoodData("Heartbreak", Icons.Rounded.SentimentDissatisfied, Color(0xFFEC407A), listOf("Heartbreak", "Breakup")),
            MoodData("Sunrise", Icons.Rounded.WbSunny, Color(0xFFFFA726), listOf("Sunrise", "Morning")),
            MoodData("Nostalgia", Icons.Rounded.Album, Color(0xFF8D6E63), listOf("Nostalgia", "Oldies", "Retro")),
            MoodData("Beast Mode", Icons.Rounded.LocalFireDepartment, Color(0xFFD50000), listOf("Beast Mode")),
            MoodData("Dreamy", Icons.Rounded.Cloud, Color(0xFF4DD0E1), listOf("Dreamy", "Dream")),
            MoodData("Soulful", Icons.Rounded.Mic, Color(0xFFAB47BC), listOf("Soulful", "Soul", "Jazz")),
            MoodData("Devotional", Icons.Rounded.AutoAwesome, Color(0xFFFFCA28), listOf("Devotional", "Bhajan"))
        )
    }

    // Mood matching uses the in-app AI profile: measured sound (energy, pace, brightness...) + genre +
    // title words + online tags, never a single weak signal. Best matches first, shuffled within a tier.
    fun playMood(mood: MoodData) {
        fun profileOf(song: Song) = songProfiles[song.id] ?: song.basicProfile()
        val moodSongs = allSongs
            .filter { song -> profileOf(song).moods.any { it.equals(mood.label, ignoreCase = true) } }
            .shuffled()
            .sortedByDescending { ((profileOf(it).moodScores[mood.label] ?: 0f) * 5f).toInt() }
        if (moodSongs.isNotEmpty()) viewModel.playList(moodSongs, 0)
    }

    val calendar = java.util.Calendar.getInstance()
    val hour = calendar.get(java.util.Calendar.HOUR_OF_DAY)

    val greeting = when (hour) {
        in 5..11 -> "Good Morning"
        in 12..16 -> "Good Afternoon"
        in 17..20 -> "Good Evening"
        else -> "Good Night"
    }

    val greetingIcon = when (hour) {
        in 5..11 -> Icons.Rounded.WbSunny
        in 12..16 -> Icons.Rounded.LightMode
        in 17..20 -> Icons.Rounded.WbTwilight
        else -> Icons.Rounded.NightsStay
    }

    // Two-tone palette per time of day (accent, second colour): dawn gold into peach, midday sky into
    // blue, dusk coral into magenta, night indigo into violet.
    val greetingPair = when (hour) {
        in 5..11 -> Color(0xFFFFB347) to Color(0xFFFF6F91)
        in 12..16 -> Color(0xFF38BDF8) to Color(0xFF6366F1)
        in 17..20 -> Color(0xFFFF6B6B) to Color(0xFFC026D3)
        else -> Color(0xFF7C83FF) to Color(0xFF9B5CFF)
    }

    val deviceName = "Welcome back"

    // Audio-mode home helpers (hero card + header stats)
    val totalLibraryDurationMs = remember(allSongs) { allSongs.sumOf { it.durationMs } }
    val heroSong = uiState.currentSong
        ?: recentlyPlayed.firstOrNull()
        ?: quickPicks.firstOrNull()
        ?: allSongs.firstOrNull()

    // Extra sections under "Browse by Mood" (selection logic lives in utils/HomeSectionLogic.kt)
    val hiResSongs = remember(allSongs) {
        hiResVault(allSongs, ::isHiResSong, { it.sampleRateHz }, { it.bitDepth }, { it.title })
    }
    val decadeBuckets = remember(allSongs) { byDecade(allSongs, { it.year }) }
    val genreBuckets = remember(allSongs, songProfiles) {
        LibraryGrouping.topGroups(allSongs, { songProfiles[it.id] ?: it.basicProfile() })
            .map { GenreBucket(it.label, it.items) }
    }
    val recentIds = remember(recentlyPlayed) { recentlyPlayed.map { it.id }.toSet() }
    val epochDay = remember { java.time.LocalDate.now().toEpochDay() }
    val rediscoverSongs = remember(allSongs, recentIds) {
        rediscover(allSongs, { it.id }, recentIds, epochDay)
    }

    // Playlist rows (what goes in each one: utils/HomePlaylists.kt).
    val homePlaylists = remember(allSongs) {
        val now = System.currentTimeMillis() / 1000
        buildHomePlaylists(
            allSongs.filter { !it.isVideoFile }.map {
                PlaylistTrack(
                    item = it,
                    artist = it.artist,
                    composer = it.composer.orEmpty(),
                    year = it.year,
                    durationMs = it.durationMs,
                    // Local files store seconds, cloud files milliseconds.
                    dateAdded = if (it.dateAdded > 100_000_000_000L) it.dateAdded / 1000 else it.dateAdded,
                    hiRes = isHiResSong(it)
                )
            },
            now
        )
    }
    val hiddenSections = uiState.appearance.hiddenHomeSections
    val playPlaylist: (List<Song>) -> Unit = { viewModel.playList(it, 0) }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = if (uiState.appearance.isMinimal) 210.dp else 140.dp)
    ) {
        // The other themes' Home layouts get the same playlist rows, after their own sections.
        fun themedPlaylistRows() = uiState.appearance.homeScreenSectionsOrder
            .filter { it in HomePlaylistKeys.ALL }
            .forEach { homePlaylistSection(it, homePlaylists, hiddenSections, playPlaylist) }

        if (isVideoMode) {
            // Video Mode Home (hero card with integrated play button) -> VideoHomeContent.kt
            videoHomeItems(
                viewModel = viewModel,
                uiState = uiState,
                videos = videos,
                videoFolders = videoFolders,
                greeting = greeting,
                onConnectCloudVideo = { p ->
                    com.beatraxus.app.ui.components.SettingsDeepLink.request(p.settingsPath)
                    onNavigateToSettings()
                },
                onOpenDrawer = onOpenDrawer
            )
        } else if (uiState.appearance.isMinimal) {
            minimalHomeItems(
                greeting = greeting,
                songCount = allSongs.size,
                favoriteCount = favorites.size,
                albumCount = albums.size,
                heroSong = heroSong,
                quickPicks = quickPicks,
                recentlyPlayed = recentlyPlayed,
                hiResSongs = hiResSongs,
                rediscoverSongs = rediscoverSongs,
                artists = artists,
                decades = decadeBuckets,
                onOpenDrawer = onOpenDrawer,
                onNavigate = { viewModel.setLibraryView(it) },
                onPlayHero = { heroSong?.let { viewModel.playSong(it) } },
                onLiked = { viewModel.setLibraryView(LibraryView.FAVORITES) },
                onShuffleAll = { viewModel.shuffleAndPlay() },
                onRecentlyAdded = { viewModel.setLibraryView(LibraryView.RECENTLY_ADDED) },
                onHiResVault = { if (hiResSongs.isNotEmpty()) viewModel.playList(hiResSongs, 0) },
                onRediscover = { if (rediscoverSongs.isNotEmpty()) viewModel.playList(rediscoverSongs, 0) },
                onPlayList = { list, index -> viewModel.playList(list, index) },
                onMood = { label ->
                    val mood = allMoods.firstOrNull { it.label == label }
                    if (mood == null) showAllMoodsDialog = true else playMood(mood)
                },
                onArtist = { viewModel.setLibraryView(LibraryView.ARTIST_DETAIL, it) }
            )
            themedPlaylistRows()
        } else if (uiState.appearance.isPro) {
            // Built-in "Graphite Pro" theme: its own Home layout (same data and actions as the other Home screens).
            proHomeItems(
                greeting = greeting,
                songCount = allSongs.size,
                favoriteCount = favorites.size,
                albumCount = albums.size,
                heroSong = heroSong,
                heroIsCurrent = heroSong != null && uiState.currentSong?.id == heroSong.id,
                heroIsPlaying = uiState.isPlaying,
                quickPicks = quickPicks,
                recentlyPlayed = recentlyPlayed,
                hiResSongs = hiResSongs,
                rediscoverSongs = rediscoverSongs,
                artists = artists,
                decades = decadeBuckets,
                onNavigate = { viewModel.setLibraryView(it) },
                onPlayHero = {
                    heroSong?.let {
                        if (uiState.currentSong?.id == it.id) viewModel.togglePlayPause() else viewModel.playSong(it)
                    }
                },
                onLiked = { viewModel.setLibraryView(LibraryView.FAVORITES) },
                onShuffleAll = { viewModel.shuffleAndPlay() },
                onRecentlyAdded = { viewModel.setLibraryView(LibraryView.RECENTLY_ADDED) },
                onHiResVault = { if (hiResSongs.isNotEmpty()) viewModel.playList(hiResSongs, 0) },
                onRediscover = { if (rediscoverSongs.isNotEmpty()) viewModel.playList(rediscoverSongs, 0) },
                onPlayList = { list, index -> viewModel.playList(list, index) },
                onMood = { label ->
                    val mood = allMoods.firstOrNull { it.label == label }
                    if (mood == null) showAllMoodsDialog = true else playMood(mood)
                },
                onArtist = { viewModel.setLibraryView(LibraryView.ARTIST_DETAIL, it) }
            )
            themedPlaylistRows()
        } else if (uiState.appearance.isVinyl) {
            // Built-in "Vinyl Lounge" theme: its own Home layout (same data and actions as the other Home screens).
            vinylHomeItems(
                greeting = greeting,
                songCount = allSongs.size,
                favoriteCount = favorites.size,
                albumCount = albums.size,
                heroSong = heroSong,
                heroIsCurrent = heroSong != null && uiState.currentSong?.id == heroSong.id,
                heroIsPlaying = uiState.isPlaying,
                quickPicks = quickPicks,
                recentlyPlayed = recentlyPlayed,
                hiResSongs = hiResSongs,
                rediscoverSongs = rediscoverSongs,
                artists = artists,
                decades = decadeBuckets,
                onNavigate = { viewModel.setLibraryView(it) },
                onPlayHero = {
                    heroSong?.let {
                        if (uiState.currentSong?.id == it.id) viewModel.togglePlayPause() else viewModel.playSong(it)
                    }
                },
                onLiked = { viewModel.setLibraryView(LibraryView.FAVORITES) },
                onShuffleAll = { viewModel.shuffleAndPlay() },
                onRecentlyAdded = { viewModel.setLibraryView(LibraryView.RECENTLY_ADDED) },
                onHiResVault = { if (hiResSongs.isNotEmpty()) viewModel.playList(hiResSongs, 0) },
                onRediscover = { if (rediscoverSongs.isNotEmpty()) viewModel.playList(rediscoverSongs, 0) },
                onPlayList = { list, index -> viewModel.playList(list, index) },
                onMood = { label ->
                    val mood = allMoods.firstOrNull { it.label == label }
                    if (mood == null) showAllMoodsDialog = true else playMood(mood)
                },
                onArtist = { viewModel.setLibraryView(LibraryView.ARTIST_DETAIL, it) }
            )
            themedPlaylistRows()
        } else {
            uiState.appearance.homeScreenSectionsOrder.forEach { sectionKey ->
            when (sectionKey) {
                "GREETING" -> {
                    if (uiState.appearance.showGreetingHeader) {
                        item(key = "GREETING") {
                            AudioGreetingHeader(
                                greeting = greeting,
                                greetingIcon = greetingIcon,
                                accent = greetingPair.first,
                                accent2 = greetingPair.second,
                                name = deviceName,
                                songCount = allSongs.size,
                                favoriteCount = favorites.size,
                                albumCount = albums.size,
                                artistCount = artists.size,
                                totalDurationMs = totalLibraryDurationMs
                            )
                        }
                        if (heroSong != null) {
                            item(key = "AUDIO_HERO") {
                                AudioHeroCard(
                                    song = heroSong,
                                    isCurrent = uiState.currentSong?.id == heroSong.id,
                                    isPlaying = uiState.isPlaying,
                                    hasHistory = recentlyPlayed.isNotEmpty(),
                                    onPlay = {
                                        if (uiState.currentSong?.id == heroSong.id) viewModel.togglePlayPause()
                                        else viewModel.playSong(heroSong)
                                    }
                                )
                                Spacer(Modifier.height(8.dp))
                            }
                        }
                    }
                }
                "ACTION_CHIPS" -> {
                    item(key = "ACTION_CHIPS") {
                        AudioQuickActions(
                            onShuffleAll = { viewModel.shuffleAndPlay() },
                            onFavorites = {
                                val favSongs = allSongs.filter { favorites.contains(it.id) }
                                if (favSongs.isNotEmpty()) viewModel.playList(favSongs, 0)
                            },
                            onRecentlyAdded = {
                                val recentSongs = allSongs.sortedByDescending { it.dateAdded }
                                if (recentSongs.isNotEmpty()) viewModel.playList(recentSongs, 0)
                            }
                        )
                    }
                }
                "CLOUD_LIBRARY" -> {
                    item(key = "CLOUD_LIBRARY") {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = uiState.libraryMode != LibraryMode.LOCAL || uiState.showSyncStatusOnHome,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            var showCloudPopup by remember { mutableStateOf(false) }
                            var anchorBounds by remember { mutableStateOf(Rect.Zero) }

                            val currentAccount = when {
                                uiState.selectedCloudEmail != null -> uiState.selectedCloudEmail
                                uiState.selectedTelegramChannelUrl != null ->
                                    uiState.telegramChannels.find { it.url == uiState.selectedTelegramChannelUrl }?.name ?: "Telegram"
                                else -> "All Accounts"
                            }
                            val cloudStatusText = if (uiState.isCloudScanning) {
                                uiState.enrichmentStatus ?: uiState.driveErrorMessage ?: uiState.telegramSyncErrorMessage ?: "Syncing..."
                            } else if (uiState.isSyncFinishedRecently) {
                                uiState.driveErrorMessage ?: uiState.telegramSyncErrorMessage ?: "Sync Complete"
                            } else ""

                            AudioCloudLibraryCard(
                                accountLabel = currentAccount ?: "All Accounts",
                                isScanning = uiState.isCloudScanning,
                                isSyncDone = uiState.isSyncFinishedRecently,
                                scanProgress = uiState.scanProgress,
                                statusText = cloudStatusText,
                                songCount = uiState.cloudSongCount,
                                albumCount = uiState.cloudAlbumCount,
                                artistCount = uiState.cloudArtistCount,
                                switcherOpen = showCloudPopup,
                                onSwitcherBounds = { anchorBounds = it },
                                onSwitcherClick = { showCloudPopup = true },
                                onOpen = {
                                    if (uiState.selectedTelegramChannelUrl != null) {
                                        viewModel.setLibraryViewTelegram(uiState.selectedTelegramChannelUrl!!)
                                    } else {
                                        viewModel.setLibraryView(LibraryView.CLOUD, uiState.selectedCloudEmail)
                                    }
                                },
                                popup = {
                                if (showCloudPopup) {
                                    val allCloudAccounts = remember(
                                        uiState.driveAccounts, uiState.dropboxAccounts,
                                        uiState.boxAccounts, uiState.nextcloudAccounts
                                    ) {
                                        uiState.driveAccounts.map {
                                            CloudAccountUi(it.email, it.accountName, it.enabled, com.beatraxus.app.model.SongSource.GDRIVE)
                                        } + uiState.dropboxAccounts.map {
                                            CloudAccountUi(it.email, it.accountName, it.enabled, com.beatraxus.app.model.SongSource.DROPBOX)
                                        } + uiState.boxAccounts.map {
                                            CloudAccountUi(it.email, it.accountName, it.enabled, com.beatraxus.app.model.SongSource.BOX)
                                        } + uiState.nextcloudAccounts.map {
                                            CloudAccountUi(it.username, it.displayName, it.enabled, com.beatraxus.app.model.SongSource.NEXTCLOUD)
                                        }
                                    }
                                    CloudDrivePopup(
                                        expanded = showCloudPopup,
                                        onDismiss = { showCloudPopup = false },
                                        anchorBounds = anchorBounds,
                                        accounts = allCloudAccounts,
                                        telegramChannels = uiState.telegramChannels,
                                        onSelectAccount = { viewModel.setCloudAccount(it) },
                                        onSelectTelegramChannel = { viewModel.setCloudTelegram(it) },
                                        onRefreshAccount = { account ->
                                            when (account.source) {
                                                com.beatraxus.app.model.SongSource.GDRIVE -> viewModel.scanDriveAccount(account.email)
                                                com.beatraxus.app.model.SongSource.DROPBOX -> viewModel.scanDropboxAccount(account.email)
                                                com.beatraxus.app.model.SongSource.BOX -> viewModel.scanBoxAccount(account.email)
                                                com.beatraxus.app.model.SongSource.NEXTCLOUD -> {
                                                    val nc = uiState.nextcloudAccounts.find { it.username == account.email }
                                                    if (nc != null) viewModel.scanNextcloudAccount(nc.serverUrl, nc.username)
                                                }
                                                else -> {}
                                            }
                                        },
                                        onSyncTelegramChannel = { viewModel.syncTelegramChannel(it) }
                                    )
                                }
                                }
                            )
                        }
                    }
                }
                "MOODS" -> {
                    if (uiState.appearance.showBrowseByMood) {
                        item(key = "MOODS") {
                            HomeSectionHeader(
                                title = "Browse by Mood",
                                actionText = "See All",
                                actionIcon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                onActionClick = { showAllMoodsDialog = true }
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(allMoods) { mood ->
                                    MoodTile(mood) { playMood(mood) }
                                }
                            }
                        }
                    }
                }
                in HomePlaylistKeys.ALL ->
                    homePlaylistSection(sectionKey, homePlaylists, hiddenSections, playPlaylist)
                "HI_RES_VAULT" -> {
                    if (HomeSectionKeys.HI_RES_VAULT !in uiState.appearance.hiddenHomeSections) {
                        hiResVaultSection(hiResSongs) { index -> viewModel.playList(hiResSongs, index) }
                    }
                }
                "DECADES" -> {
                    if (HomeSectionKeys.DECADES !in uiState.appearance.hiddenHomeSections) {
                        decadesSection(decadeBuckets) { songs -> viewModel.playList(songs, 0) }
                    }
                }
                "GENRES" -> {
                    if (HomeSectionKeys.GENRES !in uiState.appearance.hiddenHomeSections) {
                        genresSection(genreBuckets) { songs -> viewModel.playList(songs, 0) }
                    }
                }
                "REDISCOVER" -> {
                    if (HomeSectionKeys.REDISCOVER !in uiState.appearance.hiddenHomeSections) {
                        rediscoverSection(rediscoverSongs) { index -> viewModel.playList(rediscoverSongs, index) }
                    }
                }
                "MADE_FOR_YOU" -> {
                    if (quickPicks.isNotEmpty() && uiState.appearance.showMadeForYou) {
                        item(key = "MADE_FOR_YOU") { HomeSectionHeader("Made For You") }
                        item(key = "MADE_FOR_YOU_CONTENT") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                itemsIndexed(quickPicks.take(5), key = { _, s -> "featured_${s.id}" }) { index, song ->
                                    AudioFeaturedCard(song = song, rank = index + 1) { viewModel.playSong(song) }
                                }
                            }
                        }
                    }
                }
                "LISTEN_AGAIN" -> {
                    if (recentlyPlayed.isNotEmpty() && uiState.appearance.showListenAgain) {
                        item(key = "LISTEN_AGAIN") { HomeSectionHeader("Listen Again") }
                        item(key = "LISTEN_AGAIN_CONTENT") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                items(recentlyPlayed, key = { it.id }) { song ->
                                    HomeSongItem(song) { viewModel.playSong(song) }
                                }
                            }
                        }
                    }
                }
                "RECENTLY_ADDED" -> {
                    // Audio home: audio files only, a video file in the library never shows here.
                    val recentlyAddedSongs = allSongs.filter { !it.isVideoFile }.sortedByDescending { it.dateAdded }.take(15)
                    if (recentlyAddedSongs.isNotEmpty() && uiState.appearance.showRecentlyAddedHome) {
                        item(key = "RECENTLY_ADDED") { HomeSectionHeader("Recently Added") }
                        item(key = "RECENTLY_ADDED_CONTENT") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                itemsIndexed(recentlyAddedSongs, key = { _, song -> "recent_${song.id}" }) { index, song ->
                                    HomeSongItem(song) {
                                        viewModel.playList(recentlyAddedSongs, index)
                                    }
                                }
                            }
                        }
                    }
                }
                "YOUR_FAVORITES" -> {
                    val favoriteSongs = allSongs.filter { favorites.contains(it.id) }.take(15)
                    if (favoriteSongs.isNotEmpty() && uiState.appearance.showYourFavoritesHome) {
                        item(key = "YOUR_FAVORITES") { HomeSectionHeader("Your Favorites") }
                        item(key = "YOUR_FAVORITES_CONTENT") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                itemsIndexed(favoriteSongs, key = { _, song -> "fav_${song.id}" }) { index, song ->
                                    HomeSongItem(song) {
                                        viewModel.playList(favoriteSongs, index)
                                    }
                                }
                            }
                        }
                    }
                }
                "FEATURED_ALBUMS" -> {
                    if (albums.isNotEmpty() && uiState.appearance.showFeaturedAlbums) {
                        item(key = "FEATURED_ALBUMS") { HomeSectionHeader("Featured Albums") }
                        item(key = "FEATURED_ALBUMS_CONTENT") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                items(albums.take(10), key = { it.first }) { album ->
                                    HomeGridItem(album.first, album.second, album.third) {
                                        viewModel.setLibraryView(com.beatraxus.app.model.LibraryView.ALBUM_DETAIL, album.first)
                                    }
                                }
                            }
                        }
                    }
                }
                "ARTISTS_YOU_LOVE" -> {
                    if (artists.isNotEmpty() && uiState.appearance.showArtistsYouLove) {
                        item(key = "ARTISTS_YOU_LOVE") { HomeSectionHeader("Artists You Love") }
                        item(key = "ARTISTS_YOU_LOVE_CONTENT") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                items(artists.take(10), key = { it.first }) { artist ->
                                    HomeArtistItem(artist.first, artist.third) {
                                        viewModel.setLibraryView(com.beatraxus.app.model.LibraryView.ARTIST_DETAIL, artist.first)
                                    }
                                }
                            }
                        }
                    }
                }
                "YOUR_PLAYLISTS" -> {
                    if (playlists.isNotEmpty() && uiState.appearance.showYourPlaylists) {
                        item(key = "YOUR_PLAYLISTS") { HomeSectionHeader("Your Playlists") }
                        item(key = "YOUR_PLAYLISTS_CONTENT") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                items(playlists, key = { it.id }) { playlist ->
                                    HomeGridItem(playlist.name, "${playlist.songIds.size} songs", null) {
                                        viewModel.setLibraryView(com.beatraxus.app.model.LibraryView.PLAYLIST_DETAIL, playlist.name)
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

    if (showAllMoodsDialog) {
        AllMoodsDialog(
            moods = allMoods,
            onDismiss = { showAllMoodsDialog = false },
            onMoodClick = { mood -> playMood(mood); showAllMoodsDialog = false }
        )
    }
}

private data class MoodData(
    val label: String,
    val icon: ImageVector,
    val color: Color,
    val keywords: List<String>
)

@Composable
private fun MoodTile(
    mood: MoodData,
    modifier: Modifier = Modifier.size(width = 138.dp, height = 96.dp),
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(BxRadius.Lg)
    Box(
        modifier = modifier
            .clip(shape)
            .background(Brush.linearGradient(listOf(mood.color.copy(0.62f), mood.color.copy(0.14f))))
            .border(
                0.8.dp,
                Brush.linearGradient(listOf(Color.White.copy(0.30f), mood.color.copy(0.25f))),
                shape
            )
            .clickable { onClick() }
            .padding(14.dp)
    ) {
        Icon(
            imageVector = mood.icon,
            contentDescription = null,
            tint = Color.White.copy(0.20f),
            modifier = Modifier
                .size(66.dp)
                .align(Alignment.BottomEnd)
                .offset(x = 16.dp, y = 16.dp)
        )
        Box(
            modifier = Modifier
                .size(30.dp)
                .align(Alignment.TopStart)
                .background(Color.Black.copy(0.25f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(mood.icon, null, tint = Color.White, modifier = Modifier.size(17.dp))
        }
        Text(
            text = mood.label,
            color = Color.White,
            fontWeight = FontWeight.Black,
            fontSize = 15.sp,
            maxLines = 1,
            modifier = Modifier.align(Alignment.BottomStart)
        )
    }
}

@Composable
private fun AllMoodsDialog(
    moods: List<MoodData>,
    onDismiss: () -> Unit,
    onMoodClick: (MoodData) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.97f))
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(20.dp, 24.dp, 20.dp, 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("All Moods", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                    }
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(20.dp, 8.dp, 20.dp, 40.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(moods) { mood ->
                        MoodTile(
                            mood = mood,
                            modifier = Modifier.fillMaxWidth().height(110.dp)
                        ) { onMoodClick(mood) }
                    }
                }
            }
        }
    }
}

@Composable
private fun GenreChip(label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = Color.White.copy(0.08f),
        shape = CircleShape,
        border = BorderStroke(1.dp, Color.White.copy(0.08f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = Color(0xFF00F2FF).copy(alpha = 0.7f),
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun ActionChip(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = Color.White.copy(0.08f),
        shape = CircleShape,
        border = BorderStroke(1.dp, Color.White.copy(0.08f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color(0xFF00F2FF).copy(alpha = 0.8f),
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}


@Composable
fun HomeSectionHeader(
    title: String,
    actionText: String? = null,
    actionIcon: ImageVector? = null,
    onActionClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 16.dp, top = 22.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .width(4.dp)
                    .height(20.dp)
                    .background(
                        Brush.verticalGradient(listOf(AudioPink, AudioViolet)),
                        RoundedCornerShape(2.dp)
                    )
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = title,
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-0.3).sp
            )
        }
        if (actionText != null || actionIcon != null) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(AudioCyan.copy(alpha = 0.10f))
                    .border(0.5.dp, AudioCyan.copy(alpha = 0.35f), RoundedCornerShape(50))
                    .clickable { onActionClick?.invoke() }
                    .padding(
                        start = 12.dp,
                        end = if (actionIcon != null) 6.dp else 12.dp,
                        top = 5.dp,
                        bottom = 5.dp
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (actionText != null) {
                    Text(
                        text = actionText,
                        color = AudioCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (actionIcon != null) {
                    Icon(
                        imageVector = actionIcon,
                        contentDescription = null,
                        tint = AudioCyan,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun HomeSongCard(song: com.beatraxus.app.model.Song, onClick: () -> Unit) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .clickable { onClick() },
            color = Color.White.copy(0.06f),
            shape = RoundedCornerShape(BxRadius.Md),
            border = BorderStroke(0.5.dp, Color.White.copy(0.06f))
        ) {
            Row(
                modifier = Modifier.padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AlbumArtOrDefault(model = song.albumArtUri, modifier = Modifier.size(56.dp).clip(RoundedCornerShape(BxRadius.Sm)))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = song.title,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = song.artist,
                    color = Color.White.copy(0.5f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun HomeSongItem(song: com.beatraxus.app.model.Song, onClick: () -> Unit) {
    val artShape = RoundedCornerShape(BxRadius.Lg)
    Column(
        modifier = Modifier
            .width(144.dp)
            .clip(RoundedCornerShape(topStart = BxRadius.Lg, topEnd = BxRadius.Lg))
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .size(144.dp)
                .clip(artShape)
                .background(Color.White.copy(0.05f))
                .border(0.5.dp, Color.White.copy(0.10f), artShape)
        ) {
            AlbumArtOrDefault(model = song.albumArtUri, modifier = Modifier.fillMaxSize())
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(0.55f))
                    )
            )
            if (isHiResSong(song)) {
                Text(
                    "HI-RES",
                    color = Color.Black,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .background(AudioGold, RoundedCornerShape(50))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .size(32.dp)
                    .background(Color.Black.copy(0.55f), CircleShape)
                    .border(1.dp, Color.White.copy(0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(19.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = song.title,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Text(
            text = song.artist,
            color = Color.White.copy(0.6f),
            fontSize = 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }
}

@Composable
fun HomeGridItem(title: String, subtitle: String, artUri: android.net.Uri?, onClick: () -> Unit) {
    val artShape = RoundedCornerShape(BxRadius.Lg)
    Column(
        modifier = Modifier
            .width(150.dp)
            .clickable { onClick() }
    ) {
        // "Record sleeve" stack: two faded cards peeking out behind the cover
        Box(Modifier.size(width = 150.dp, height = 158.dp)) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 22.dp)
                    .fillMaxWidth()
                    .height(150.dp)
                    .clip(artShape)
                    .background(Color.White.copy(0.07f))
            )
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 4.dp, start = 11.dp, end = 11.dp)
                    .fillMaxWidth()
                    .height(150.dp)
                    .clip(artShape)
                    .background(Color.White.copy(0.12f))
            )
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .size(150.dp)
                    .clip(artShape)
                    .background(Color.White.copy(0.10f))
                    .border(0.5.dp, Color.White.copy(0.14f), artShape)
            ) {
                AlbumArtOrDefault(model = artUri, modifier = Modifier.fillMaxSize())
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(0.6f to Color.Transparent, 1f to Color.Black.copy(0.45f))
                        )
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            title,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Text(
            subtitle,
            color = Color.White.copy(0.6f),
            fontSize = 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }
}

@Composable
private fun HomeVideoFolderItem(title: String, subtitle: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(150.dp)
            .clickable { onClick() }
    ) {
        Surface(
            modifier = Modifier.size(150.dp),
            shape = RoundedCornerShape(BxRadius.Md),
            color = Color.Transparent
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFFFFAB40).copy(alpha = 0.18f),
                                Color.White.copy(alpha = 0.05f)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Folder,
                    contentDescription = null,
                    modifier = Modifier.size(72.dp),
                    tint = Color(0xFFFFAB40)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(subtitle, color = Color.White.copy(0.6f), fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
fun HomeArtistItem(name: String, artUri: android.net.Uri?, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(112.dp)
            .clickable { onClick() }
    ) {
        // gradient ring around the artist photo
        Box(
            modifier = Modifier
                .size(112.dp)
                .border(
                    2.dp,
                    Brush.sweepGradient(listOf(AudioPink, AudioViolet, AudioCyan, AudioPink)),
                    CircleShape
                )
                .padding(5.dp)
                .clip(CircleShape)
                .background(Color.White.copy(0.10f)),
            contentAlignment = Alignment.Center
        ) {
            if (artUri != null) {
                AsyncImage(
                    model = artUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Brush.linearGradient(listOf(AudioViolet.copy(0.6f), AudioPink.copy(0.4f)))),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = name.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                        color = Color.White,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            name,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun MiniPlayerProgressBar(progressProvider: () -> Float) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(2.5.dp)
            .background(Color.White.copy(0.1f))
    ) {
        val progress by remember { derivedStateOf { progressProvider().coerceIn(0f, 1f) } }
        Box(
            Modifier
                .fillMaxWidth(progress)
                .fillMaxHeight()
                .background(Color.White)
        )
    }
}

/** Mini-player stand-in for the progress line while a live radio stream plays: a soft breathing line. */
@Composable
fun MiniPlayerLiveBar(playing: Boolean) {
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "miniLiveBar")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(1100, easing = androidx.compose.animation.core.LinearEasing),
            androidx.compose.animation.core.RepeatMode.Reverse
        ),
        label = "miniLiveBarPulse"
    )
    Box(
        Modifier
            .fillMaxWidth()
            .height(2.5.dp)
            .background(Color(0xFF00B8D4).copy(alpha = if (playing) pulse else 0.2f))
    )
}

/** "● LIVE" in place of the "0:00 / 0:00" time on the mini player while a radio stream plays. */
@Composable
fun MiniPlayerLiveText(
    playing: Boolean,
    pill: Boolean = false,
    pillFontSize: androidx.compose.ui.unit.TextUnit = 14.sp
) {
    Text(
        text = if (playing) "● LIVE" else "Paused",
        color = if (playing) Color(0xFF00B8D4) else Color.White.copy(0.55f),
        fontSize = if (pill) pillFontSize else 11.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = if (pill) pillFontSize * 1.25f else 15.sp,
        maxLines = 1
    )
}

@Composable
fun MiniPlayerTimeText(
    progressProvider: () -> Long,
    duration: Long,
    pill: Boolean = false,
    color: Color = Color.White.copy(0.55f),
    pillFontSize: androidx.compose.ui.unit.TextUnit = 14.sp
) {
    val currentProgress by remember { derivedStateOf { formatTime(progressProvider()) } }
    val totalDuration = remember(duration) { formatTime(duration) }
    Text(
        text = if (pill) "$currentProgress / $totalDuration" else "($currentProgress/$totalDuration)",
        color = if (pill) color else Color.White.copy(0.55f),
        fontSize = if (pill) pillFontSize else 11.sp,
        fontWeight = if (pill) FontWeight.SemiBold else null,
        lineHeight = if (pill) pillFontSize * 1.25f else 15.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun StatItemSmall(label: String, count: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .background(color, CircleShape)
        )
        Spacer(Modifier.width(8.dp))
        Column {
            Text(count, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(label, color = Color.White.copy(0.5f), fontSize = 10.sp)
        }
    }
}

@Composable
fun StatItem(icon: androidx.compose.ui.graphics.vector.ImageVector, count: String, label: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(color.copy(alpha = 0.15f), CircleShape)
                .border(1.dp, color.copy(alpha = 0.3f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(count, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text(label, color = Color.White.copy(0.5f), fontSize = 11.sp)
    }
}


@Composable
fun AlphabetScroller(
    modifier: Modifier = Modifier,
    items: List<String>,
    onScrollToTop: (() -> Unit)? = null,
    onScrollTo: (Int) -> Unit
) {
    val latestOnScrollTo by androidx.compose.runtime.rememberUpdatedState(onScrollTo)
    val latestOnScrollToTop by androidx.compose.runtime.rememberUpdatedState(onScrollToTop)
    val alphabet = remember { listOf('↑', '0') + ('A'..'Z').toList() + '#' }
    var currentLetter by remember { mutableStateOf<Char?>(null) }
    var itemHeight by remember { mutableFloatStateOf(0f) }

    val alphabetIndices = remember(items) {
        alphabet.associateWith { letter ->
            when (letter) {
                '↑' -> 0
                '0' -> items.indexOfFirst { it.firstOrNull()?.isDigit() == true }
                '#' -> items.indexOfFirst { it.firstOrNull()?.let { c -> !c.isLetterOrDigit() && !c.isWhitespace() } == true }
                else -> items.indexOfFirst { it.startsWith(letter, ignoreCase = true) }
            }
        }
    }

    fun dispatchLetter(letter: Char) {
        val top = latestOnScrollToTop
        if (letter == '↑' && top != null) top()
        else alphabetIndices[letter]?.let { if (it != -1) latestOnScrollTo(it) }
    }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .width(28.dp)
            .onGloballyPositioned {
                itemHeight = it.size.height.toFloat() / alphabet.size.coerceAtLeast(1)
            }
            // FIX 4: awaitFirstDown directly inside awaitEachGesture, updateScroll as local fun
            .pointerInput(alphabetIndices) {
                awaitEachGesture {
                    val down = awaitFirstDown()

                    var lastLetter: Char? = null

                    fun updateScroll(pos: Offset) {
                        if (itemHeight <= 0) return
                        val index = (pos.y / itemHeight).toInt().coerceIn(0, alphabet.size - 1)
                        val letter = alphabet[index]
                        if (lastLetter != letter) {
                            lastLetter = letter
                            currentLetter = letter
                            dispatchLetter(letter)
                        }
                    }

                    updateScroll(down.position)

                    while (true) {
                        val event = awaitPointerEvent()
                        val anyPressed = event.changes.any { it.pressed }
                        if (anyPressed) {
                            val pos = event.changes.first().position
                            updateScroll(pos)
                            event.changes.forEach { it.consume() }
                        } else {
                            // When released, perform a final smooth scroll to the exact start of the section
                            currentLetter?.let { letter ->
                                dispatchLetter(letter)
                            }
                            currentLetter = null
                            break
                        }
                    }
                }
            }
            .background(Color.Transparent)
            .wrapContentHeight(Alignment.CenterVertically)
    ) {
        Column(
            modifier = Modifier
                .width(22.dp)
                .fillMaxHeight()
                .background(Color.Black.copy(0.3f), RoundedCornerShape(BxRadius.Sm))
                .padding(vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceEvenly,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            alphabet.forEach { letter ->
                Text(
                    text = letter.toString(),
                    color = if (currentLetter == letter) AccentBlue else Color.White.copy(0.5f),
                    fontSize = 8.sp,
                    lineHeight = 8.sp,
                    fontWeight = if (currentLetter == letter) FontWeight.ExtraBold else FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }
        }

        if (currentLetter != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .offset(x = (-40).dp)
                    .size(50.dp)
                    .clip(RoundedCornerShape(BxRadius.Sm))
                    .background(Color.Black.copy(0.8f))
                    .border(1.dp, Color.White.copy(0.2f), RoundedCornerShape(BxRadius.Sm)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = currentLetter.toString(),
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}


@Composable
fun GenreGridItem(
    title: String,
    subtitle: String,
    isSelected: Boolean = false,
    isMultiSelectMode: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
    val randomColor = remember(title) {
        listOf(
            Color(0xFF8E44AD), Color(0xFF2980B9), Color(0xFF27AE60),
            Color(0xFFD35400), Color(0xFFC0392B), Color(0xFF16A085),
            Color(0xFFF39C12), Color(0xFF2C3E50)
        ).random()
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.85f)
            .clip(RoundedCornerShape(BxRadius.Md))
            .background(randomColor.copy(alpha = 0.8f))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(12.dp)
    ) {
        Column {
            Text(
                title,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Black,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                subtitle,
                color = Color.White.copy(0.7f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }

        if (isMultiSelectMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (isSelected) AccentBlue.copy(0.4f) else Color.Transparent),
                contentAlignment = Alignment.TopEnd
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .background(if (isSelected) AccentBlue else Color.Black.copy(0.3f), CircleShape)
                        .border(1.dp, Color.White.copy(0.5f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(Icons.Rounded.Check, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        Icon(
            Icons.Rounded.MusicNote,
            null,
            tint = Color.White.copy(0.2f),
            modifier = Modifier
                .size(64.dp)
                .align(Alignment.BottomEnd)
                .offset(x = 12.dp, y = 12.dp)
        )
    }
}

@Composable
fun LibraryGridItem(
    title: String,
    subtitle: String,
    artUri: android.net.Uri?,
    isSelected: Boolean = false,
    isMultiSelectMode: Boolean = false,
    isArtistTile: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .graphicsLayer {}
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .graphicsLayer {
                    clip = true
                    shape = RoundedCornerShape(BxRadius.Md)
                },
            color = Color.White.copy(0.15f)
        ) {
            if (isArtistTile && artUri == null) {
                // No embedded album art — show a deterministic initials avatar instead
                ArtistAvatar(name = title, modifier = Modifier.fillMaxSize())
            } else {
                AsyncImage(
                    model = artUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop
                )
            }

            if (isMultiSelectMode) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(if (isSelected) AccentBlue.copy(0.4f) else Color.Transparent),
                    contentAlignment = Alignment.TopEnd
                ) {
                    Box(
                        modifier = Modifier
                            .padding(8.dp)
                            .size(24.dp)
                            .background(if (isSelected) AccentBlue else Color.Black.copy(0.3f), CircleShape)
                            .border(1.dp, Color.White.copy(0.5f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            Icon(Icons.Rounded.Check, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            title,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            subtitle,
            color = Color.White.copy(0.6f),
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SongGridItem(
    song: com.beatraxus.app.model.Song,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
    isCompact: Boolean = false,
    isSelected: Boolean = false,
    isMultiSelectMode: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            shape = RoundedCornerShape(BxRadius.Md),
            color = Color.White.copy(0.05f)
        ) {
            AsyncImage(
                model = song.albumArtUri,
                contentDescription = null,
                contentScale = ContentScale.Crop
            )
            if (isCurrent && !isMultiSelectMode) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(0.4f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        null,
                        tint = Color.White,
                        modifier = Modifier.size(48.dp)
                    )
                }
            }
            if (isMultiSelectMode) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(if (isSelected) AccentBlue.copy(0.4f) else Color.Transparent),
                    contentAlignment = Alignment.TopEnd
                ) {
                    Box(
                        modifier = Modifier
                            .padding(8.dp)
                            .size(24.dp)
                            .background(if (isSelected) AccentBlue else Color.Black.copy(0.3f), CircleShape)
                            .border(1.dp, Color.White.copy(0.5f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            Icon(Icons.Rounded.Check, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(if (isCompact) 4.dp else 8.dp))
        Text(
            song.title,
            color = Color.White,
            fontSize = if (isCompact) 11.sp else 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!isCompact) {
            Text(
                song.artist,
                color = Color.White.copy(0.6f),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}


@Composable
fun SortDropdown(
    expanded: Boolean,
    onDismiss: () -> Unit,
    anchorBounds: Rect,
    viewModel: PlayerViewModel,
    uiState: com.beatraxus.app.model.PlayerUiState
) {
    GlassMenuPopup(
        expanded = expanded,
        onDismiss = onDismiss,
        anchorBounds = anchorBounds,
        cardWidth = 190.dp
    ) {
        Column(modifier = Modifier.padding(vertical = 2.dp)) {
            // Compact Header with Order Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "SORT BY",
                    color = Color.White.copy(0.5f),
                    fontWeight = FontWeight.Black,
                    fontSize = 11.sp,
                    letterSpacing = 1.2.sp
                )

                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(0.06f))
                        .border(0.5.dp, Color.White.copy(0.1f), CircleShape)
                        .clickable { viewModel.toggleSortOrder() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (uiState.isAscending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                        null,
                        tint = AccentBlue,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }

            listOf(
                Triple("Name", SortType.NAME, Icons.Rounded.SortByAlpha),
                Triple("Date Added", SortType.DATE_ADDED, Icons.Rounded.CalendarToday),
                Triple("File Size", SortType.FILE_SIZE, Icons.Rounded.Storage),
                Triple("Duration", SortType.DURATION, Icons.Rounded.Schedule)
            ).forEach { (label, type, icon) ->
                val isSelected = uiState.sortType == type
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 1.dp)
                        .clip(RoundedCornerShape(BxRadius.Sm))
                        .background(if (isSelected) AccentBlue.copy(0.12f) else Color.Transparent)
                        .clickable { viewModel.setSortType(type); onDismiss() }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        icon,
                        null,
                        tint = if (isSelected) AccentBlue else Color.White.copy(0.5f),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        label,
                        color = if (isSelected) Color.White else Color.White.copy(0.7f),
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                    if (isSelected) {
                        Spacer(Modifier.weight(1f))
                        Box(modifier = Modifier.size(4.dp).background(AccentBlue, CircleShape))
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}


/** Where the mini player sits on screen, so Now Playing can open from / close into it. Plain fields, not state. */
/** The cover as the Now Playing screen requests it (same size, so both share one memory-cache entry). */
private fun nowPlayingArtRequest(
    context: android.content.Context,
    uri: android.net.Uri?,
    fullCover: Boolean = false
): ImageRequest =
    ImageRequest.Builder(context)
        .data(uri)
        .diskCachePolicy(CachePolicy.ENABLED)
        .memoryCachePolicy(CachePolicy.ENABLED)
        // Full Cover Art lands on a screen-wide cover, so it needs more pixels than the framed cover.
        .size(if (fullCover) 1080 else 600, if (fullCover) 1080 else 600)
        .precision(Precision.INEXACT)
        .crossfade(false)
        .error(ImageUtils.getDefaultAlbumArtRes())
        .fallback(ImageUtils.getDefaultAlbumArtRes())
        .build()

/** Smoothstep used by the mini bar <-> Now Playing cross-fade. */
private fun flyLerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

private fun flyLerpSp(a: TextUnit, b: TextUnit, t: Float): TextUnit {
    val x = if (a.isSpecified) a.value else 0f
    val y = if (b.isSpecified) b.value else 0f
    return flyLerp(x, y, t).sp
}

private fun nowPlayingStep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** Screen position of the flying cover's visible window ([left], [top]) and where that window sits inside the laid-out cover. */
private class FlyFrame(
    val left: Float,
    val top: Float,
    val scale: Float,
    val winLeft: Float,
    val winTop: Float,
    val winW: Float,
    val winH: Float
)

/** Rounded rectangle (in the flying cover's own coordinates) that clips it to the current window. */
private class FlyWindowShape(
    private val l: Float,
    private val t: Float,
    private val w: Float,
    private val h: Float,
    private val r: Float
) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        density: androidx.compose.ui.unit.Density
    ): androidx.compose.ui.graphics.Outline = androidx.compose.ui.graphics.Outline.Rounded(
        androidx.compose.ui.geometry.RoundRect(l, t, l + w, t + h, androidx.compose.ui.geometry.CornerRadius(r, r))
    )
}

/**
 * The Full Cover Art bottom feather (same stops as the real cover's fade, which is solid for its top 58%), blended in by
 * [strength] (0 = fully opaque thumbnail, 1 = the real cover's fade) between [startY] and [endY].
 */
private fun flyCoverFadeBrush(strength: Float, startY: Float, endY: Float): Brush {
    fun a(full: Float) = 1f - (1f - full) * strength
    return Brush.verticalGradient(
        0f to Color.Black,
        0.58f to Color.Black,
        0.685f to Color.Black.copy(alpha = a(0.90f)),
        0.79f to Color.Black.copy(alpha = a(0.64f)),
        0.887f to Color.Black.copy(alpha = a(0.30f)),
        0.958f to Color.Black.copy(alpha = a(0.08f)),
        1f to Color.Black.copy(alpha = a(0f)),
        startY = startY,
        endY = endY
    )
}

/** Plain flags shared by the drag / back / tap code that drive the player's open-close value (no recomposition). */
private class PlayerGestureState {
    /** A finger is currently moving the player. */
    var dragging = false
    /** A drag release already started the settle animation for the open/close change that is about to be observed. */
    var settledByGesture = false
}

/**
 * The mini bar's background (blurred album art + its darkening, per Mini Player Background) drawn into the Now Playing
 * reveal window's current rectangle, covering the whole growing card (bar included). Over the travel it drifts towards
 * the Now Playing backdrop tone, so the hand-over to the screen's own background is gradual.
 */
@Composable
private fun StretchedBarBackground(
    geometry: MiniBarGeometry,
    progress: () -> Float,
    painter: androidx.compose.ui.graphics.painter.Painter,
    appearance: com.beatraxus.app.model.AppearanceConfig,
    dominant: Color
) {
    val mode = appearance.miniPlayerBackgroundMode
    val blurDp = appearance.miniPlayerBlurIntensity
    val solidIntensity = appearance.miniPlayerSolidColorIntensity.coerceIn(0f, 1f)
    val solidDarkness = appearance.miniPlayerSolidColorDarkness.coerceIn(0f, 1f)
    val black = bgTone(0xFF121212)
    val screenTone = androidx.compose.ui.graphics.lerp(dominant, Color.Black, 0.72f)
    // Runs [draw] with the reveal window's current rectangle (this layer fills the wrapper, so same coordinates).
    fun androidx.compose.ui.graphics.drawscope.DrawScope.inWrapper(p: Float, draw: androidx.compose.ui.graphics.drawscope.DrawScope.(win: androidx.compose.ui.geometry.RoundRect, alpha: Float) -> Unit) {
        val ws = geometry.wrapperSize
        draw(geometry.revealRect(p, ws.width, ws.height, density), 1f)
    }
    if (mode != NowPlayingBackgroundMode.BLACK) {
        // Album art, blurred like the bar's (Blur Intensity).
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .blur(blurDp.dp)
                .drawBehind {
                    val p = progress().coerceIn(0f, 1f)
                    if (!geometry.stretchActive(p)) return@drawBehind
                    val img = painter.intrinsicSize
                    if (img == Size.Unspecified || !(img.width > 0f && img.height > 0f)) return@drawBehind
                    // Starts with the bar's own crop (no sudden zoom), then eases past the window so the blur does not
                    // pull transparent pixels in at the edges.
                    val bleed = blurDp.dp.toPx() * 2f * nowPlayingStep(0f, 0.45f, p)
                    val artAlpha = if (mode == NowPlayingBackgroundMode.SOLID) solidIntensity else 1f
                    inWrapper(p) { win, a ->
                        val boxL = win.left - bleed
                        val boxT = win.top - bleed
                        val boxW = win.width + bleed * 2f
                        val boxH = win.height + bleed * 2f
                        // ContentScale.Crop, like the bar's image.
                        val sc = kotlin.math.max(boxW / img.width, boxH / img.height)
                        val dw = img.width * sc
                        val dh = img.height * sc
                        translate(left = boxL + (boxW - dw) / 2f, top = boxT + (boxH - dh) / 2f) {
                            with(painter) { draw(Size(dw, dh), alpha = artAlpha * a) }
                        }
                    }
                }
        )
    }
    // Tint and darkening over the art, exactly as the bar has them (not blurred).
    Spacer(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                val p = progress().coerceIn(0f, 1f)
                if (!geometry.stretchActive(p)) return@drawBehind
                inWrapper(p) { win, a ->
                    val r = Rect(win.left, win.top, win.right, win.bottom).inflate(2f)
                    when (mode) {
                        NowPlayingBackgroundMode.BLACK -> drawRect(black, r.topLeft, r.size, alpha = a)
                        NowPlayingBackgroundMode.SOLID -> {
                            drawRect(dominant.copy(alpha = solidIntensity), r.topLeft, r.size, alpha = a)
                            drawRect(Color.Black.copy(alpha = solidDarkness), r.topLeft, r.size, alpha = a)
                        }
                        else -> drawRect(
                            brush = Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.4f),
                                1f to Color.Black.copy(alpha = 0.6f),
                                startY = win.top,
                                endY = win.bottom
                            ),
                            topLeft = r.topLeft,
                            size = r.size,
                            alpha = a
                        )
                    }
                    // Gradually towards the Now Playing backdrop tone while the screen fades in over it.
                    drawRect(screenTone, r.topLeft, r.size, alpha = 0.85f * nowPlayingStep(0.05f, 0.8f, p))
                }
            }
    )
}

private class MiniBarGeometry {
    // Shared album art (bar thumbnail <-> Now Playing cover). barArt / artCornerPx are plain fields written on layout;
    // playerArt / artReady are state because the flying copy of the art reads them while drawing.
    var barArt: Rect? = null
    var artCornerPx: Float = 0f
    var playerArt: Rect? by mutableStateOf(null)
    var artReady: Boolean by mutableStateOf(false)

    // Shared title / artist / play button (bar <-> Now Playing). bar* rects and the text metrics are plain fields written on
    // layout / composition; player* rects are state because the flying copies read them while drawing.
    var barTitle: Rect? = null
    var barArtist: Rect? = null
    var barPlay: Rect? = null
    var titleSize: TextUnit = 15.sp
    var titleLineHeight: TextUnit = 18.sp
    var artistSize: TextUnit = 12.sp
    var artistLineHeight: TextUnit = 15.sp
    var artistAlpha: Float = 0.7f
    var artistMedium: Boolean = false
    /** Pill style: the bar's play button is a white disc. Classic style: a bare icon that turns into the disc. */
    var playHasCircle: Boolean = true
    /** Icon size as a fraction of the play button's size, in the bar (the Now Playing button uses 0.5). */
    var playIconFrac: Float = 0.8f
    var playerTitle: Rect? by mutableStateOf(null)
    var playerArtist: Rect? by mutableStateOf(null)
    var playerPlay: Rect? by mutableStateOf(null)

    /** Opacity of the stretched card over the real bar (see the fade in MainScreen). */
    val card = Animatable(0f)

    /** True while the card is moving, or has landed and is still fading back into the bar. */
    fun moving(p: Float): Boolean = p > 0.001f || card.value > 0.001f

    /** Every shared piece has both ends measured, so title, artist and play button can fly. */
    fun metaReady(): Boolean =
        barTitle != null && barArtist != null && barPlay != null &&
            playerTitle != null && playerArtist != null && playerPlay != null

    /** True while the flying copies are shown (and the real bar / screen pieces are hidden). */
    fun metaFlying(p: Float): Boolean = metaReady() && moving(p) && p < 0.999f

    /** True while the flying copy of the art is shown (and the two real covers are hidden). */
    fun artFlying(p: Float): Boolean =
        artReady && barArt != null && playerArt != null && moving(p) && p < 0.999f

    /**
     * One frame of the cover flight at progress [p], or null when it is not flying. The cover is laid out at its final
     * size; the visible window is a centred Crop of it whose size runs from the bar thumbnail to the final rectangle
     * (width and height separately, so a square thumbnail can grow into a wide, screen-wide cover).
     */
    fun flyFrame(p: Float, fullCover: Boolean = false): FlyFrame? {
        val bar = barArt ?: return null
        val fin = playerArt ?: return null
        if (fin.width <= 0f || fin.height <= 0f || !artFlying(p)) return null
        // Full Cover Art: the screen's reveal window reaches the screen sides / bottom by 70% of the travel (see the
        // reveal in MainScreen), so the cover's size and left edge use that same easing. With the linear p the cover's
        // right edge lagged behind the window and a dark strip showed beside it until the very end. The top edge stays
        // linear: it is locked to the lifting screen (screenLiftPx).
        val e = if (fullCover) nowPlayingStep(0f, 0.7f, p) else p
        val curW = bar.width + (fin.width - bar.width) * e
        val curH = bar.height + (fin.height - bar.height) * e
        val sc = kotlin.math.max(curW / fin.width, curH / fin.height)
        val winW = curW / sc
        val winH = curH / sc
        return FlyFrame(
            left = bar.left + (fin.left - bar.left) * e,
            top = bar.top + (fin.top - bar.top) * p,
            scale = sc,
            winLeft = (fin.width - winW) / 2f,
            winTop = (fin.height - winH) / 2f,
            winW = winW,
            winH = winH
        )
    }

    var rect: Rect? = null
    var cornerPx: Float = 0f
    var wrapperOrigin: Offset = Offset.Zero
    var wrapperSize: Size = Size.Zero

    /** True while the stretched bar background is drawn (by the growing card and by the bar under it). */
    fun stretchActive(p: Float): Boolean = moving(p) && p < 0.99f && wrapperSize.width > 0f && wrapperSize.height > 0f

    /** The bar's rectangle in the Now Playing wrapper's coordinates (a bottom pill guess until it is measured). */
    fun barInWrapper(w: Float, h: Float, density: Float): Rect {
        val bar = rect
        val o = wrapperOrigin
        if (bar != null) return Rect(bar.left - o.x, bar.top - o.y, bar.right - o.x, bar.bottom - o.y)
        val margin = 12f * density
        val b = h - margin - 24f * density
        return Rect(margin, b - 64f * density, w - margin, b)
    }

    /**
     * The Now Playing reveal window at progress [p] in a wrapper of [w] x [h] px: the bar's exact rounded rectangle
     * at 0, the full screen at 1. Shared by the clip and the stretched bar background, so both are always the same shape.
     */
    fun revealRect(p: Float, w: Float, h: Float, density: Float): androidx.compose.ui.geometry.RoundRect {
        val bar = barInWrapper(w, h, density)
        // Sides and bottom reach the screen edges by ~70% of the travel, so only the top edge is still
        // moving at the end. The top edge starts at the bar and, within the first 30%, hands over to the
        // sliding screen's own top (it rides up with the cover, see screenLiftPx).
        val s = nowPlayingStep(0f, 0.7f, p)
        val l = bar.left * (1f - s)
        val r = bar.right + (w - bar.right) * s
        val b = bar.bottom + (h - bar.bottom) * s
        val lift = screenLiftPx(p)
        val t = bar.top * (1f - p) + (lift - bar.top * (1f - p)) * nowPlayingStep(0f, 0.3f, p)
        // Corners round from the bar's radius towards the cover's 28 dp while flying, then square off at
        // the very end as the window becomes the full screen.
        val panelCorner = 28f * density
        val corner = if (p < 0.85f) {
            cornerPx + (panelCorner - cornerPx) * (p / 0.85f)
        } else {
            panelCorner * (1f - nowPlayingStep(0.85f, 1f, p))
        }
        return androidx.compose.ui.geometry.RoundRect(l, t, r, b, androidx.compose.ui.geometry.CornerRadius(corner, corner))
    }

    /** The bar's background tone; the Now Playing container starts in it and darkens into the player. */
    var barTint: Color = Color(0xFF0F0A08)

    /**
     * Vertical offset of the Now Playing screen at progress [p], so it travels with the flying cover: at p = 0 the
     * screen's cover sits on the bar's thumbnail, at p = 1 it is at rest. 0 when there is no cover to follow.
     */
    fun screenLiftPx(p: Float): Float {
        val bar = barArt ?: return 0f
        val fin = playerArt ?: return 0f
        if (!artReady || p >= 0.999f) return 0f
        return (bar.top - fin.top) * (1f - p)
    }
}

data class DrawerMenuItem(
    val label: String,
    val view: LibraryView,
    val icon: ImageVector,
    val color: Color
)

@Composable
fun SlideDrawerMenu(
    currentView: LibraryView,
    libraryMode: LibraryMode,
    playbackMode: com.beatraxus.app.model.PlaybackMode,
    accentColor: Color,
    drawerProgress: () -> Float = { 1f },
    isPlaying: Boolean = false,
    visible: () -> Boolean = { true },
    onSelectView: (LibraryView) -> Unit,
    onSetLibraryMode: (LibraryMode) -> Unit,
    onSetPlaybackMode: (com.beatraxus.app.model.PlaybackMode) -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToDsp: () -> Unit,
    onNavigateToPlayTogether: () -> Unit = {},
    onClose: () -> Unit
) {
    // Kept as a State and only read while DRAWING (drawBehind below). Reading it with `by` in the body made the
    // whole drawer recompose on every frame for as long as it was open, which stole frame time from scrolling
    // the library list. Not running while the drawer is closed.
    // An Animatable run from a coroutine that watches [visible], instead of a rememberInfiniteTransition that was
    // created or dropped in composition. That made the whole menu recompose on the very first frame of the slide.
    val gradientAnim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        snapshotFlow(visible).collectLatest { shown ->
            if (shown) {
                while (true) {
                    gradientAnim.animateTo(1000f, tween(15000, easing = LinearEasing))
                    gradientAnim.animateTo(0f, tween(15000, easing = LinearEasing))
                }
            }
        }
    }
    val gradientOffset: State<Float> = gradientAnim.asState()

    val baseMenuItems = remember(libraryMode, playbackMode, PremiumTeal) {
        if (playbackMode == com.beatraxus.app.model.PlaybackMode.VIDEO) {
            listOf(
                DrawerMenuItem("Home", LibraryView.HOME, Icons.Rounded.Home, Color(0xFF40C4FF)),
                DrawerMenuItem("All Videos", LibraryView.VIDEO_ALL, Icons.Rounded.Movie, Color(0xFF00E5FF)),
                DrawerMenuItem("Folders", LibraryView.VIDEO_FOLDERS, Icons.Rounded.FolderOpen, Color(0xFFFFAB40)),
                DrawerMenuItem("Recently Added", LibraryView.VIDEO_RECENTLY_ADDED, Icons.Rounded.VideoLibrary, Color(0xFF00E676)),
                DrawerMenuItem("Recently Played", LibraryView.VIDEO_RECENTLY_PLAYED, Icons.Rounded.History, Color(0xFF00E676)),
                DrawerMenuItem("Video Playlists", LibraryView.PLAYLISTS, Icons.AutoMirrored.Rounded.PlaylistPlay, Color(0xFFFDD835)),
                DrawerMenuItem("Playlists", LibraryView.LIVE_TV, Icons.Rounded.LiveTv, Color(0xFFFF3B5C)),
                DrawerMenuItem("Add-ons", LibraryView.ADDONS, Icons.Rounded.Extension, PremiumTeal)
            )
        } else {
            listOf(
                DrawerMenuItem("Home", LibraryView.HOME, Icons.Rounded.Home, Color(0xFF40C4FF)),
                DrawerMenuItem("Smart Playlists", LibraryView.SMART_PLAYLISTS, Icons.Rounded.AutoAwesome, Color(0xFF7C4DFF)),
                DrawerMenuItem("All Songs", LibraryView.ALL_SONGS, Icons.Rounded.MusicNote, Color(0xFFFF4081)),
                DrawerMenuItem("Albums", LibraryView.ALBUMS, Icons.Rounded.Album, Color(0xFFB2FF59)),
                DrawerMenuItem("Artists", LibraryView.ARTISTS, Icons.Rounded.Person, Color(0xFF7C4DFF)),
                DrawerMenuItem("Folders", LibraryView.FOLDERS, Icons.Rounded.Folder, Color(0xFFFFAB40)),
                DrawerMenuItem("Years", LibraryView.YEARS, Icons.Rounded.CalendarToday, Color(0xFFFF5252)),
                DrawerMenuItem("Genres", LibraryView.GENRES, Icons.Rounded.GridView, Color(0xFFE040FB)),
                DrawerMenuItem("Playlists", LibraryView.PLAYLISTS, Icons.AutoMirrored.Rounded.PlaylistPlay, Color(0xFFFDD835)),
                DrawerMenuItem("Favorite Songs", LibraryView.FAVORITES, Icons.Rounded.Favorite, Color(0xFFFF5252)),
                DrawerMenuItem("Recently Added", LibraryView.RECENTLY_ADDED, Icons.Rounded.NewReleases, Color(0xFF00E676)),
                DrawerMenuItem("Recently Played", LibraryView.RECENTLY_PLAYED, Icons.Rounded.History, Color(0xFF00E676)),
                DrawerMenuItem("Radio", LibraryView.RADIO, Icons.Rounded.Radio, Color(0xFF00B8D4)),
                DrawerMenuItem("SMB / NAS", LibraryView.SMB_NAS, Icons.Rounded.Storage, Color(0xFF546E7A)),
                DrawerMenuItem("FTP / SFTP", LibraryView.FTP_SFTP, Icons.Rounded.Dns, Color(0xFF8D6E63)),
                DrawerMenuItem("Add-ons", LibraryView.ADDONS, Icons.Rounded.Extension, PremiumTeal)
            ).filter { item ->
                !(item.view == LibraryView.FOLDERS && libraryMode == LibraryMode.CLOUD)
            }
        }
    }

    // Under a theme the rows are recoloured from the theme (accent, secondary, soft accent in turn); Default keeps
    // its own colours.
    val themed = ThemePalette.isThemed
    val themePalette = ThemePalette.current
    val menuItems = remember(baseMenuItems, themed, themePalette) {
        if (!themed) baseMenuItems
        else baseMenuItems.mapIndexed { i, item -> item.copy(color = themeCycle(item.color, i)) }
    }

    Box(
        modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth()
            .graphicsLayer {
                alpha = drawerProgress().coerceIn(0f, 1f)
                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
            }
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // SECTION 1 — Header
            Column(
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(top = 16.dp, start = 16.dp, end = 16.dp, bottom = 24.dp)
            ) {
                Surface(
                    color = Color.Transparent,
                    shape = RoundedCornerShape(themeCorner(BxRadius.Xl)),
                    border = BorderStroke(
                        1.dp,
                        Brush.verticalGradient(
                            listOf(accentColor.copy(0.55f), themeTextOr(Color.White).copy(0.06f), accentColor.copy(0.20f))
                        )
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawBehind {
                            val o = gradientOffset.value
                            drawRoundRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        accentColor.copy(0.22f),
                                        themeTextOr(Color.White).copy(0.05f),
                                        accentColor.copy(0.12f)
                                    ),
                                    start = Offset(o, o),
                                    end = Offset(o + 500f, o + 500f)
                                ),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(themeCorner(BxRadius.Xl).toPx())
                            )
                        }
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        val hasCastDevices = com.beatraxus.app.cast.CastManager.isConnected ||
                                com.beatraxus.app.cast.CastManager.availableDevices.isNotEmpty()
                        CastButton(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(12.dp)
                                .size(32.dp)
                                .graphicsLayer {
                                    alpha = if (hasCastDevices) 1f else 0f
                                },
                            tint = themeTextOr(Color.White)
                        )
                        if (isPlaying) {
                            DrawerFloatingNotes(visible = visible, accentColor = accentColor)
                        }

                        Column(
                            modifier = Modifier
                                .padding(16.dp)
                                .graphicsLayer {
                                    alpha = drawerProgress().coerceIn(0f, 1f)
                                    translationY = 20f * (1f - drawerProgress())
                                },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .graphicsLayer {
                                        scaleX = 0.8f + (0.2f * drawerProgress())
                                        scaleY = 0.8f + (0.2f * drawerProgress())
                                        alpha = drawerProgress()
                                    }
                                    .size(52.dp)
                                    .background(
                                        Brush.linearGradient(
                                            listOf(accentColor.copy(0.38f), accentColor.copy(0.10f))
                                        ),
                                        RoundedCornerShape(themeCorner(BxRadius.Lg))
                                    )
                                    .border(1.dp, accentColor.copy(0.45f), RoundedCornerShape(themeCorner(BxRadius.Lg))),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    if (playbackMode == com.beatraxus.app.model.PlaybackMode.VIDEO) Icons.Rounded.Movie else Icons.Rounded.Headphones,
                                    null,
                                    modifier = Modifier.size(28.dp),
                                    tint = accentColor
                                )
                            }
                            Spacer(Modifier.height(BxSpace.Xs))

                            Text(
                                if (playbackMode == com.beatraxus.app.model.PlaybackMode.VIDEO) "Video\nLibrary" else "Hello\nAudiophile",
                                color = themeTextOr(Color.White),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.2.sp,
                                textAlign = TextAlign.Center,
                                lineHeight = 24.sp,
                                modifier = Modifier.graphicsLayer {
                                    alpha = drawerProgress().coerceIn(0f, 1f)
                                    translationX = -10f * (1f - drawerProgress())
                                }
                            )
                            Spacer(Modifier.height(BxSpace.Xs))
                            Box(
                                modifier = Modifier
                                    .width(28.dp)
                                    .height(3.dp)
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(accentColor.copy(0.2f), accentColor, accentColor.copy(0.2f))
                                        ),
                                        CircleShape
                                    )
                            )
                            Spacer(Modifier.height(BxSpace.Sm))
                            com.beatraxus.app.ui.components.PlaybackModeSelector(
                                currentMode = playbackMode,
                                onModeSelected = onSetPlaybackMode,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        alpha = drawerProgress().coerceIn(0f, 1f)
                                        translationX = -7f * (1f - drawerProgress())
                                    }
                            )
                            Spacer(Modifier.height(8.dp))
                            com.beatraxus.app.ui.components.LibraryModeSelector(
                                currentMode = libraryMode,
                                onModeSelected = onSetLibraryMode,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        alpha = drawerProgress().coerceIn(0f, 1f)
                                        translationX = -5f * (1f - drawerProgress())
                                    }
                            )
                        }
                    }
                }
            }

        // SECTION 3 — Library items
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer {
                        alpha = drawerProgress().coerceIn(0f, 1f)
                        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                    },
                contentPadding = PaddingValues(horizontal = BxSpace.Sm),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                item {
                    Text(
                        if (playbackMode == com.beatraxus.app.model.PlaybackMode.VIDEO) "VIDEO LIBRARY" else "AUDIO LIBRARY",
                        color = themeTextOr(Color.White).copy(0.38f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp,
                        modifier = Modifier.padding(start = 12.dp, top = 0.dp, bottom = 6.dp)
                    )
                }
                items(menuItems, key = { it.view }) { item ->
                    val isSelected = currentView == item.view ||
                            (item.view == LibraryView.ALBUMS && currentView == LibraryView.ALBUM_DETAIL) ||
                            (item.view == LibraryView.ARTISTS && currentView == LibraryView.ARTIST_DETAIL) ||
                            (item.view == LibraryView.FOLDERS && currentView == LibraryView.FOLDER_DETAIL) ||
                            (item.view == LibraryView.YEARS && currentView == LibraryView.YEAR_DETAIL) ||
                            (item.view == LibraryView.GENRES && currentView == LibraryView.GENRE_DETAIL) ||
                            (item.view == LibraryView.PLAYLISTS && currentView == LibraryView.PLAYLIST_DETAIL) ||
                            (item.view == LibraryView.VIDEO_FOLDERS && currentView == LibraryView.VIDEO_FOLDER_DETAIL)

                    val rowShape = RoundedCornerShape(themeCorner(BxRadius.Md))
                    val rowBg = if (isSelected) {
                        Brush.horizontalGradient(listOf(accentColor.copy(0.18f), accentColor.copy(0.03f)))
                    } else null

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .clip(rowShape)
                            .then(if (rowBg != null) Modifier.background(rowBg) else Modifier)
                            .clickable { onSelectView(item.view); onClose() }
                    ) {
                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .width(3.dp)
                                    .height(20.dp)
                                    .background(accentColor, RoundedCornerShape(topEnd = 3.dp, bottomEnd = 3.dp))
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = 10.dp, end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .background(
                                        if (isSelected) accentColor.copy(0.22f) else themeTextOr(Color.White).copy(0.06f),
                                        RoundedCornerShape(themeCorner(BxRadius.Sm))
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    item.icon,
                                    null,
                                    modifier = Modifier.size(20.dp),
                                    tint = if (isSelected) accentColor else themeTextOr(Color.White).copy(0.72f)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            // Same size for every label; a long one ("Smart Playlists") stacks as "Smart" / "Playlists".
                            com.beatraxus.app.ui.components.DrawerItemLabel(
                                label = item.label,
                                color = if (isSelected) themeTextOr(Color.White) else themeTextOr(Color.White).copy(0.72f),
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // SECTION 4 — Bottom controls
            Column(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(12.dp)
                    .graphicsLayer {
                        alpha = drawerProgress().coerceIn(0f, 1f)
                        translationY = 10f * (1f - drawerProgress())
                    },
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(BxHairlineWidth)
                        .background(BxHairlineColor)
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DrawerBottomIconButton(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.GraphicEq,
                        contentDescription = "Equalizer",
                        iconSize = 22.dp,
                        onClick = { 
                            onClose() 
                            // Give time for drawer animation to finish so the UI remains smooth
                            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                                onNavigateToDsp()
                            }, 250)
                        }
                    )
                    DrawerBottomIconButton(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Groups,
                        contentDescription = "Play Together",
                        iconSize = 24.dp,
                        onClick = { 
                            onClose()
                            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                                onNavigateToPlayTogether()
                            }, 250)
                        }
                    )
                    DrawerBottomIconButton(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Settings,
                        contentDescription = "Settings",
                        iconSize = 22.dp,
                        onClick = {
                            // Close the drawer and open Settings together: the drawer closes behind the
                            // sliding Settings screen, so going back shows the normal main screen.
                            onClose()
                            onNavigateToSettings()
                        }
                    )
                }
            }
        }
    }
}

/**
 * The two blurred notes drifting about the menu header while music plays. Their four animations are driven by
 * coroutines that only run while [visible] says the drawer is on screen, and they are read in graphicsLayer, so
 * neither starting nor running them recomposes anything.
 */
@Composable
private fun BoxScope.DrawerFloatingNotes(visible: () -> Boolean, accentColor: Color) {
    val n1x = remember { Animatable(0.1f) }
    val n1y = remember { Animatable(0.2f) }
    val n2x = remember { Animatable(0.8f) }
    val n2y = remember { Animatable(0.7f) }
    LaunchedEffect(Unit) {
        snapshotFlow(visible).collectLatest { shown ->
            if (!shown) return@collectLatest
            coroutineScope {
                fun drift(a: Animatable<Float, AnimationVector1D>, from: Float, to: Float, ms: Int) = launch {
                    while (true) {
                        a.animateTo(to, tween(ms))
                        a.animateTo(from, tween(ms))
                    }
                }
                drift(n1x, 0.1f, 0.9f, 6000)
                drift(n1y, 0.2f, 0.8f, 8000)
                drift(n2x, 0.8f, 0.2f, 7000)
                drift(n2y, 0.7f, 0.3f, 9000)
            }
        }
    }
    Icon(
        Icons.Rounded.MusicNote, null,
        modifier = Modifier
            .align(Alignment.TopStart)
            .graphicsLayer {
                translationX = 180.dp.toPx() * n1x.value
                translationY = 100.dp.toPx() * n1y.value
            }
            .blur(8.dp)
            .size(40.dp),
        tint = themeTextOr(Color.White).copy(0.2f)
    )
    Icon(
        Icons.Rounded.Audiotrack, null,
        modifier = Modifier
            .align(Alignment.TopStart)
            .graphicsLayer {
                translationX = 180.dp.toPx() * n2x.value
                translationY = 100.dp.toPx() * n2y.value
            }
            .blur(6.dp)
            .size(36.dp),
        tint = accentColor.copy(0.25f)
    )
}

/**
 * Drawer shortcut button with the original rounded-rectangle background (14dp corners, full-width
 * share of the row). The clip is applied BEFORE clickable so the ripple follows the same shape.
 */
@Composable
private fun DrawerBottomIconButton(
    icon: ImageVector,
    contentDescription: String?,
    iconSize: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(themeCorner(BxRadius.Md)))
            .background(themeTextOr(Color.White).copy(0.06f))
            .hairlineBorder(RoundedCornerShape(themeCorner(BxRadius.Md)))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = themeTextOr(Color.White).copy(0.85f),
            modifier = Modifier.size(iconSize)
        )
    }
}

fun Modifier.pinchToZoom(enabled: Boolean = true, onZoomIn: () -> Unit, onZoomOut: () -> Unit): Modifier =
    this.pointerInput(enabled) {
        // Off for content with its own pinch: this handler reads touches first and would take them away.
        if (!enabled) return@pointerInput
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            var initialDist = -1f
            var fired = false

            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val changes = event.changes

                if (changes.size >= 2) {
                    val p1 = changes[0].position
                    val p2 = changes[1].position
                    val dx = p1.x - p2.x
                    val dy = p1.y - p2.y
                    val dist = sqrt(dx * dx + dy * dy)

                    if (initialDist < 0) {
                        initialDist = dist
                    } else if (!fired && initialDist > 10f) {
                        val ratio = dist / initialDist
                        if (ratio > 1.22f) {
                            onZoomIn()
                            fired = true
                        } else if (ratio < 0.82f) {
                            onZoomOut()
                            fired = true
                        }
                    }

                    if (fired) {
                        changes.forEach { it.consume() }
                    }
                }

                if (changes.none { it.pressed }) break
            }
        }
    }

@Composable
fun SortDropdownContent(
    viewModel: PlayerViewModel,
    uiState: com.beatraxus.app.model.PlayerUiState,
    onDismiss: () -> Unit,
    // Smart Playlists only: show a sort row as selected only once a sort has really been applied ...
    sortActive: Boolean = true,
    // ... get told when the user changes the sort / order ...
    onSortChanged: () -> Unit = {},
    // ... and offer a way back to the playlist's natural order (null = no such row)
    onResetOrder: (() -> Unit)? = null,
    resetOrderLabel: String = "Default order",
    // Video library feature 21: the video views have their own remembered sort, separate from the music one
    isVideo: Boolean = false
) {
    val inRecent = uiState.currentView == LibraryView.RECENTLY_PLAYED
    val currentSortType = when {
        isVideo -> uiState.videoSortType
        inRecent -> uiState.recentSortType
        else -> uiState.sortType
    }
    val currentAscending = when {
        isVideo -> uiState.videoSortAscending
        inRecent -> uiState.recentSortAscending
        else -> uiState.isAscending
    }
    DropdownHeader(
        title = if (uiState.currentView == LibraryView.CLOUD) "SORT & FILTER" else "SORT BY",
        trailing = {
            // Compact order toggle: small circle, still easy to hit via the padded click area.
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable {
                        if (isVideo) viewModel.toggleVideoSortOrder() else viewModel.toggleSortOrder()
                        onSortChanged()
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .background(Color.White.copy(0.08f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (currentAscending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                        contentDescription = "Toggle order",
                        tint = AccentBlue,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
    )
    listOf(
        Triple("Name", com.beatraxus.app.model.SortType.NAME, Icons.Rounded.SortByAlpha),
        Triple("Date Added", com.beatraxus.app.model.SortType.DATE_ADDED, Icons.Rounded.CalendarToday),
        Triple("File Size", com.beatraxus.app.model.SortType.FILE_SIZE, Icons.Rounded.Storage),
        Triple("Duration", com.beatraxus.app.model.SortType.DURATION, Icons.Rounded.Schedule)
    ).forEach { (label, type, icon) ->
        DropdownRow(
            icon = icon,
            label = label,
            selected = sortActive && currentSortType == type,
            onClick = {
                if (isVideo) viewModel.setVideoSortType(type) else viewModel.setSortType(type)
                onSortChanged()
                onDismiss()
            }
        )
    }
    if (onResetOrder != null) {
        DropdownRow(
            icon = Icons.Rounded.AutoAwesome,
            label = resetOrderLabel,
            selected = !sortActive,
            onClick = onResetOrder
        )
    }

    if (uiState.currentView == LibraryView.ALL_SONGS ||
        uiState.currentView == LibraryView.FAVORITES ||
        uiState.currentView == LibraryView.RECENTLY_ADDED ||
        uiState.currentView == LibraryView.SMART_PLAYLISTS
    ) {
        HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp, horizontal = 8.dp), color = Color.White.copy(0.08f))
        DropdownHeader(title = "QUALITY")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf<String?>(null, "Excellent", "Good", "Fair", "Poor").forEach { tier ->
                val isSelected = uiState.qualityTierFilter == tier
                Text(
                    text = tier ?: "All",
                    color = if (isSelected) Color.White else Color.White.copy(0.7f),
                    fontSize = 11.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(BxRadius.Md))
                        .background(if (isSelected) AccentBlue.copy(0.22f) else Color.White.copy(0.05f))
                        .border(1.dp, if (isSelected) AccentBlue.copy(0.6f) else Color.White.copy(0.08f), RoundedCornerShape(BxRadius.Md))
                        .clickable { viewModel.setQualityTierFilter(tier) }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
fun CloudDropdownContent(
    accounts: List<CloudAccountUi>,
    telegramChannels: List<com.beatraxus.app.model.TelegramChannel>,
    onSelectAccount: (String?) -> Unit,
    onSelectTelegramChannel: (String) -> Unit,
    onRefreshAccount: (CloudAccountUi) -> Unit,
    onSyncTelegramChannel: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val enabledAccounts = remember(accounts) { accounts.filter { it.enabled } }

    @Composable
    fun SyncPill(color: Color, onClick: () -> Unit) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(BxRadius.Sm))
                .background(color.copy(0.15f))
                .clickable(onClick = onClick)
                .padding(horizontal = 7.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Sync, null, tint = color, modifier = Modifier.size(11.dp))
            Spacer(Modifier.width(3.dp))
            Text("SYNC", color = color, fontSize = 9.sp, fontWeight = FontWeight.Black)
        }
    }

    DropdownHeader(title = "CLOUD ACCOUNTS")
    DropdownRow(
        icon = Icons.Rounded.CloudQueue,
        label = "All Accounts",
        selected = false,
        onClick = { onSelectAccount(null); onDismiss() }
    )
    if (enabledAccounts.isEmpty()) {
        Text(
            "No accounts connected",
            color = Color.White.copy(0.4f),
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
        )
    }
    enabledAccounts.forEach { account ->
        DropdownRow(
            icon = Icons.Rounded.AccountCircle,
            label = account.accountName,
            subLabel = account.email,
            selected = false,
            onClick = { onSelectAccount(account.email); onDismiss() },
            trailing = { SyncPill(AccentBlue) { onRefreshAccount(account) } }
        )
    }
    val enabledChannels = telegramChannels.filter { it.enabled }
    if (enabledChannels.isNotEmpty()) {
        HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp, horizontal = 8.dp), color = Color.White.copy(0.08f))
        DropdownHeader(title = "TELEGRAM")
        enabledChannels.forEach { channel ->
            DropdownRow(
                icon = Icons.AutoMirrored.Rounded.Send,
                label = channel.name,
                selected = false,
                accent = Color(0xFF2AABEE),
                onClick = { onSelectTelegramChannel(channel.url); onDismiss() },
                trailing = { SyncPill(Color(0xFF2AABEE)) { onSyncTelegramChannel(channel.url) } }
            )
        }
    }
}

@Composable
fun DensityDropdownContent(
    isGrid: Boolean,
    isVideo: Boolean = false,
    categoryGridColumns: Int,
    onCategoryGridColumnsChange: (Int) -> Unit,
    trackLayoutDensity: Int,
    onTrackLayoutDensityChange: (Int) -> Unit,
    videoLayoutDensity: Int = 1,
    onVideoLayoutDensityChange: (Int) -> Unit = {}
) {
    val maxVal = if (isVideo) 4f else if (isGrid) 5f else 6f
    val currentVal = if (isVideo) videoLayoutDensity.toFloat()
                     else if (isGrid) categoryGridColumns.toFloat()
                     else trackLayoutDensity.toFloat()

    DropdownHeader(title = if (isVideo) "VIDEO COLUMNS" else if (isGrid) "GRID COLUMNS" else "LAYOUT DENSITY")
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Slider(
            value = currentVal,
            onValueChange = {
                if (isVideo) onVideoLayoutDensityChange(it.toInt())
                else if (isGrid) onCategoryGridColumnsChange(it.toInt())
                else onTrackLayoutDensityChange(it.toInt())
            },
            valueRange = 1f..maxVal,
            steps = (maxVal - 2).toInt(),
            colors = SliderDefaults.colors(
                thumbColor = AccentBlue,
                activeTrackColor = AccentBlue,
                inactiveTrackColor = Color.White.copy(0.12f)
            ),
            modifier = Modifier.weight(1f).height(28.dp)
        )
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(28.dp)
                .background(AccentBlue.copy(0.14f), CircleShape)
                .border(1.dp, AccentBlue.copy(0.35f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(currentVal.toInt().toString(), color = Color.White, fontWeight = FontWeight.Black, fontSize = 13.sp)
        }
    }
}

/** ONE calm accent for the selected library top icon (sort / cloud / layout). */
private val LibraryStripActive: Color get() = AccentBlue

@Composable
fun SortSheetContent(
    viewModel: PlayerViewModel,
    uiState: com.beatraxus.app.model.PlayerUiState,
    onDismiss: () -> Unit
) {
    Column(modifier = Modifier.padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val titleText = if (uiState.currentView == com.beatraxus.app.model.LibraryView.CLOUD) "SORT & FILTER" else "SORT BY"
            Text(titleText, color = Color.White, fontWeight = FontWeight.Black, fontSize = 14.sp, letterSpacing = 1.sp)
            IconButton(onClick = { viewModel.toggleSortOrder() }, modifier = Modifier.size(40.dp).background(Color.White.copy(0.06f), CircleShape)) {
                Icon(if (uiState.isAscending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward, null, tint = AccentBlue, modifier = Modifier.size(20.dp))
            }
        }
        listOf(
            Triple("Name", com.beatraxus.app.model.SortType.NAME, Icons.Rounded.SortByAlpha),
            Triple("Date Added", com.beatraxus.app.model.SortType.DATE_ADDED, Icons.Rounded.CalendarToday),
            Triple("File Size", com.beatraxus.app.model.SortType.FILE_SIZE, Icons.Rounded.Storage),
            Triple("Duration", com.beatraxus.app.model.SortType.DURATION, Icons.Rounded.Schedule)
        ).forEach { (label, type, icon) ->
            val isSelected = uiState.sortType == type
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(BxRadius.Sm))
                    .background(if (isSelected) AccentBlue.copy(0.12f) else Color.White.copy(0.04f))
                    .clickable { viewModel.setSortType(type); onDismiss() }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, null, tint = if (isSelected) AccentBlue else Color.White.copy(0.5f), modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(16.dp))
                Text(label, color = if (isSelected) Color.White else Color.White.copy(0.7f), fontSize = 15.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium)
            }
        }

        // Phase 4: quality-tier filter chips (audio quality analyzer). Shown for the
        // main song list views where a per-song SongQualityEntity is meaningful.
        if (uiState.currentView == com.beatraxus.app.model.LibraryView.ALL_SONGS ||
            uiState.currentView == com.beatraxus.app.model.LibraryView.FAVORITES ||
            uiState.currentView == com.beatraxus.app.model.LibraryView.RECENTLY_ADDED
        ) {
            Spacer(Modifier.height(20.dp))
            Text("QUALITY", color = Color.White.copy(0.5f), fontWeight = FontWeight.Black, fontSize = 12.sp, letterSpacing = 1.sp)
            Spacer(Modifier.height(8.dp))
            androidx.compose.foundation.lazy.LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(listOf(null, "Excellent", "Good", "Fair", "Poor")) { tier ->
                    val isSelected = uiState.qualityTierFilter == tier
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(BxRadius.Lg))
                            .background(if (isSelected) AccentBlue.copy(0.18f) else Color.White.copy(0.04f))
                            .border(
                                1.dp,
                                if (isSelected) AccentBlue.copy(0.6f) else Color.White.copy(0.08f),
                                RoundedCornerShape(BxRadius.Lg)
                            )
                            .clickable { viewModel.setQualityTierFilter(tier) }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            tier ?: "All",
                            color = if (isSelected) Color.White else Color.White.copy(0.7f),
                            fontSize = 13.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun CloudSheetContent(
    accounts: List<CloudAccountUi>,
    telegramChannels: List<com.beatraxus.app.model.TelegramChannel>,
    onSelectAccount: (String?) -> Unit,
    onSelectTelegramChannel: (String) -> Unit,
    onRefreshAccount: (CloudAccountUi) -> Unit,
    onSyncTelegramChannel: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val enabledAccounts = remember(accounts) { accounts.filter { it.enabled } }
    Column(modifier = Modifier.padding(16.dp)) {
        Text("CLOUD ACCOUNTS", color = Color.White, fontWeight = FontWeight.Black, fontSize = 14.sp, letterSpacing = 1.sp, modifier = Modifier.padding(bottom = 16.dp))
        Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(BxRadius.Sm)).background(Color.White.copy(0.04f)).clickable { onSelectAccount(null); onDismiss() }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.CloudQueue, null, tint = AccentBlue, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(16.dp))
            Text("All Accounts", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(12.dp))
        enabledAccounts.forEach { account ->
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(BxRadius.Sm)).background(Color.White.copy(0.04f)).clickable { onSelectAccount(account.email); onDismiss() }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AccountCircle, null, tint = Color.White.copy(0.5f), modifier = Modifier.size(32.dp))
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(account.accountName, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(account.email, color = Color.White.copy(0.4f), fontSize = 11.sp)
                }
                Surface(
                    onClick = { onRefreshAccount(account) },
                    color = AccentBlue.copy(0.15f),
                    shape = RoundedCornerShape(BxRadius.Md),
                    modifier = Modifier.height(26.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Sync, null, tint = AccentBlue, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("SYNC", color = AccentBlue, fontSize = 9.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
        }
        val enabledChannels = telegramChannels.filter { it.enabled }
        if (enabledChannels.isNotEmpty()) {
            Text("TELEGRAM CHANNELS", color = Color.White.copy(0.5f), fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
            enabledChannels.forEach { channel ->
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(BxRadius.Sm)).background(Color(0xFF2AABEE).copy(0.05f)).clickable { onSelectTelegramChannel(channel.url); onDismiss() }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(channel.name.firstOrNull()?.uppercaseChar()?.toString() ?: "", color = Color(0xFF2AABEE), fontSize = 14.sp, fontWeight = FontWeight.Black)
                    Spacer(Modifier.width(12.dp))
                    Text(channel.name, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Surface(
                        onClick = { onSyncTelegramChannel(channel.url) },
                        color = Color(0xFF2AABEE).copy(0.12f),
                        shape = RoundedCornerShape(BxRadius.Md),
                        modifier = Modifier.height(26.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Sync, null, tint = Color(0xFF2AABEE), modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("SYNC", color = Color(0xFF2AABEE), fontSize = 9.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun LayoutDensitySheetContent(
    isGrid: Boolean,
    isVideo: Boolean = false,
    categoryGridColumns: Int,
    onCategoryGridColumnsChange: (Int) -> Unit,
    trackLayoutDensity: Int,
    onTrackLayoutDensityChange: (Int) -> Unit,
    videoLayoutDensity: Int = 1,
    onVideoLayoutDensityChange: (Int) -> Unit = {},
    onDismiss: () -> Unit
) {
    val maxVal = if (isVideo) 4f else if (isGrid) 5f else 6f
    val currentVal = if (isVideo) videoLayoutDensity.toFloat() 
                     else if (isGrid) categoryGridColumns.toFloat() 
                     else trackLayoutDensity.toFloat()
                     
    Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            if (isVideo) "VIDEO COLUMNS" else if (isGrid) "GRID COLUMNS" else "LAYOUT DENSITY", 
            color = Color.White, 
            fontWeight = FontWeight.Black, 
            fontSize = 14.sp, 
            letterSpacing = 1.sp
        )
        Spacer(Modifier.height(24.dp))
        Slider(
            value = currentVal, 
            onValueChange = { 
                if (isVideo) onVideoLayoutDensityChange(it.toInt())
                else if (isGrid) onCategoryGridColumnsChange(it.toInt()) 
                else onTrackLayoutDensityChange(it.toInt()) 
            }, 
            valueRange = 1f..maxVal, 
            steps = (maxVal - 2).toInt(), 
            colors = SliderDefaults.colors(thumbColor = AccentBlue, activeTrackColor = AccentBlue)
        )
        Text(currentVal.toInt().toString(), color = AccentBlue, fontWeight = FontWeight.Black, fontSize = 24.sp)
        Spacer(Modifier.height(24.dp))
        Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)) { Text("DONE", color = Color.White) }
    }
}

@Composable
fun VideoOptionsSheetContent(
    video: com.beatraxus.app.model.Video,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    onEditName: () -> Unit,
    onMark: () -> Unit,
    onShare: () -> Unit,
    onProperties: () -> Unit,
    /** Progress of the running "extract audio track" job (any video), or null. */
    extractState: com.beatraxus.app.util.VideoAudioExtractionManager.State? = null,
    onExtractAudio: () -> Unit = {},
    onCancelExtract: () -> Unit = {},
    onSmoothUpgrade: () -> Unit = {}
) {
    Column(modifier = Modifier.padding(16.dp).navigationBarsPadding()) {
        Text(
            text = video.title,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(bottom = 16.dp)
        )
        
        // Cloud videos are streamed: there is no file on this device to delete or rename.
        val options = listOfNotNull(
            // Saves a higher frame rate copy (cloud videos are downloaded first). A live channel has no end to convert.
            if (video.source == com.beatraxus.app.model.VideoSource.LIVE_TV ||
                video.source == com.beatraxus.app.model.VideoSource.NETWORK) null else Triple("Upgrade FPS", Icons.Rounded.AutoAwesome, onSmoothUpgrade),
            if (video.isCloud) null else Triple("Delete", Icons.Rounded.Delete, onDelete),
            if (video.isCloud) null else Triple("Edit Name", Icons.Rounded.Edit, onEditName),
            Triple("Mark", Icons.Rounded.CheckCircle, onMark),
            Triple("Share", Icons.Rounded.Share, onShare),
            // Saves one audio track of the file (e.g. "[Tamil] Movie.m4a"); the percentage shows inside this row.
            if (video.isCloud) null else Triple("Extract Audio", Icons.Rounded.Unarchive, onExtractAudio),
            Triple("Properties", Icons.Rounded.Info, onProperties)
        )
        
        options.forEach { (label, icon, action) ->
            if (label == "Extract Audio") {
                val running = extractState != null
                val thisVideo = extractState?.videoId == video.id
                val percent = ((extractState?.progress ?: 0f) * 100).toInt().coerceIn(0, 100)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !running || thisVideo) { if (thisVideo) onCancelExtract() else action() }
                        .padding(vertical = 12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (thisVideo) Icons.Rounded.Close else icon, null,
                            tint = Color.White.copy(if (running && !thisVideo) 0.3f else 0.7f),
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                if (thisVideo) "Extracting [${extractState?.language}]" else label,
                                color = Color.White.copy(if (running && !thisVideo) 0.3f else 1f),
                                fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            if (thisVideo) {
                                Text("Tap to cancel", color = Color.White.copy(0.5f), fontSize = 12.sp)
                            } else if (running) {
                                Text("Another extraction is running", color = Color.White.copy(0.3f), fontSize = 12.sp)
                            }
                        }
                        if (thisVideo) {
                            Text("$percent%", color = AccentBlue, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (thisVideo) {
                        LinearProgressIndicator(
                            progress = { percent / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp, start = 40.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(50)),
                            color = AccentBlue,
                            trackColor = Color.White.copy(alpha = 0.15f)
                        )
                    }
                }
                return@forEach
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { action(); if (label != "Delete" && label != "Edit Name") onDismiss() }
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, null, tint = Color.White.copy(0.7f), modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(label, color = Color.White, fontSize = 16.sp)
                    if (label == "Upgrade FPS") {
                        Text("Make motion smoother", color = Color.White.copy(0.5f), fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun VideoRenameDialog(
    video: com.beatraxus.app.model.Video,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit
) {
    var name by remember { mutableStateOf(video.displayName) }
    com.beatraxus.app.ui.components.InfoStyleDialog(
        title = "Edit Name",
        icon = Icons.Rounded.Edit,
        onDismiss = onDismiss,
        footer = {
            com.beatraxus.app.ui.components.InfoActionButton("Cancel", onClick = onDismiss, modifier = Modifier.weight(1f))
            com.beatraxus.app.ui.components.InfoActionButton(
                "Save",
                onClick = { onRename(name) },
                primary = true,
                enabled = name.isNotBlank(),
                modifier = Modifier.weight(1f)
            )
        }
    ) {
        com.beatraxus.app.ui.components.InfoSectionLabel("FILE NAME")
        com.beatraxus.app.ui.components.InfoTextField(label = "New name", value = name, onValueChange = { name = it })
    }
}

@Composable
fun VideoPropertiesDialog(
    video: com.beatraxus.app.model.Video,
    onDismiss: () -> Unit
) {
    com.beatraxus.app.ui.components.InfoStyleDialog(
        title = "Video Properties",
        icon = Icons.Rounded.Info,
        onDismiss = onDismiss
    ) {
        com.beatraxus.app.ui.components.InfoSectionLabel("FILE METADATA")
        com.beatraxus.app.ui.components.InfoGlassBlock {
            com.beatraxus.app.ui.components.InfoMetaRow("Title", video.title)
            com.beatraxus.app.ui.components.InfoMetaRow("Format", video.mimeType)
            com.beatraxus.app.ui.components.InfoMetaRow("Resolution", "${video.resolutionWidth} x ${video.resolutionHeight}")
            com.beatraxus.app.ui.components.InfoMetaRow("Duration", com.beatraxus.app.utils.FormatUtils.formatDuration(video.durationMs))
            com.beatraxus.app.ui.components.InfoMetaRow("Size", com.beatraxus.app.utils.FormatUtils.formatFileSize(video.sizeBytes))
            com.beatraxus.app.ui.components.InfoMetaRow("Added", com.beatraxus.app.utils.FormatUtils.formatDateShort(video.dateAdded * 1000))
            com.beatraxus.app.ui.components.InfoMetaRow("Location", video.folderPath, stacked = true, showDivider = false)
        }
    }
}

@Composable
fun PropertyRow(label: String, value: String) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(label, color = Color.White.copy(0.4f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Text(value, color = Color.White, fontSize = 14.sp)
    }
}

@Composable
fun CornerPlayButton(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    Box(
        modifier = modifier
            .size(44.dp)
            .background(AccentBlue, CircleShape)
            .let { m ->
                if (onClick != null) m.clickable(onClick = onClick) else m
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = null,
            tint = Color.Black,
            modifier = Modifier.size(28.dp)
        )
    }
}


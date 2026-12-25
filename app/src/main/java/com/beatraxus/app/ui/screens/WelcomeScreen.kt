package com.beatraxus.app.ui.screens

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.beatraxus.app.ui.theme.BxRadius
import com.beatraxus.app.ui.theme.Icon
import com.beatraxus.app.ui.theme.PremiumGold
import com.beatraxus.app.ui.theme.PremiumGoldSoft
import com.beatraxus.app.ui.theme.bgTone
import com.beatraxus.app.ui.utils.FastBlur
import com.beatraxus.app.viewmodel.PlayerViewModel
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val WelcomeBg: Color get() = bgTone(0xFF07080C)
private val WelcomeAccent: Color get() = PremiumGold
private val WelcomeSurface = Color.White.copy(alpha = 0.05f)
private val WelcomeHairline = Color.White.copy(alpha = 0.08f)

/**
 * First-run flow: intro (four pages: music, video, library, radio) -> library setup -> scanning.
 *
 * All artwork on the intro and setup screens is drawn in code, so no default album art is used there.
 * The scanning screen shows the listener's own album covers.
 */
@Composable
fun WelcomeScreen(
    viewModel: PlayerViewModel,
    onEnterFlow: (onGranted: () -> Unit) -> Unit,
    onFinish: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var hasStartedScanning by rememberSaveable { mutableStateOf(false) }
    var isFinished by rememberSaveable { mutableStateOf(false) }

    // True when only the chosen folders are being scanned, so the scan screen shows covers from those folders.
    var foldersOnly by rememberSaveable { mutableStateOf(false) }
    // A backup is offered once, after permission is granted and before the first scan reads anything.
    var offerRestore by rememberSaveable { mutableStateOf(false) }
    fun startChosenScan() {
        offerRestore = false
        if (foldersOnly) viewModel.startAddedFoldersScan() else viewModel.startFullScan()
    }
    val time = rememberWelcomeTime()

    // The welcome flow replaces the cold-start screen for this launch.
    LaunchedEffect(Unit) { AppOpenSplashState.shown = true }

    // Automatically transition to scanning screen based on state
    LaunchedEffect(uiState.isScanning, uiState.scanProgress) {
        if (uiState.isScanning || uiState.scanProgress > 0f) {
            hasStartedScanning = true
        }
    }

    // Effect to navigate when scanning finishes
    LaunchedEffect(hasStartedScanning, uiState.isScanning, uiState.scanProgress) {
        if (hasStartedScanning && !uiState.isScanning && uiState.scanProgress >= 0.99f) {
            isFinished = true
            // Give a small delay so user can see 100% for a moment
            delay(1000)
            onFinish()
        }
    }

    // Handle the case where first run is marked complete externally
    LaunchedEffect(uiState.isFirstRun) {
        if (!uiState.isFirstRun) {
            onFinish()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(WelcomeBg)
    ) {
        AnimatedContent(
            targetState = when {
                uiState.isScanning || isFinished || uiState.scanProgress >= 0.99f -> 2
                uiState.showScanOptions -> 1
                else -> 0
            },
            transitionSpec = { fadeIn(tween(350)) togetherWith fadeOut(tween(200)) },
            label = "welcomeState",
            modifier = Modifier.fillMaxSize()
        ) { state ->
            when (state) {
                0 -> WelcomeIntro(
                    time = time,
                    permissionDenied = uiState.permissionDenied,
                    onStart = {
                        if (!uiState.isScanning) {
                            viewModel.showScanOptions()
                        }
                    }
                )
                1 -> ScanSetup(
                    time = time,
                    folders = uiState.musicFolders,
                    onFullScan = {
                        foldersOnly = false
                        onEnterFlow { offerRestore = true }
                    },
                    onAddFolder = { onEnterFlow { viewModel.openFolderPicker() } },
                    onRemoveFolder = { viewModel.removeMusicFolder(it) },
                    onScanFolders = {
                        foldersOnly = true
                        onEnterFlow { offerRestore = true }
                    }
                )
                else -> ScanProgress(
                    time = time,
                    errorMessage = uiState.errorMessage,
                    folders = if (foldersOnly) uiState.musicFolders else emptyList(),
                    songs = uiState.scanCount,
                    albums = uiState.albumCount,
                    artists = uiState.artistCount,
                    progress = uiState.scanProgress
                )
            }
        }
        RestoreBackupOffer(visible = offerRestore, onSkip = { startChosenScan() })
    }
}

// ---------------------------------------------------------------------------------------------
// Screen 1 - intro
// ---------------------------------------------------------------------------------------------

private data class WelcomeFeature(val icon: ImageVector, val name: String, val detail: String)

private data class WelcomePage(
    val label: String,
    val title: String,
    val tint: Color,
    val features: List<WelcomeFeature>
)

private val WelcomePages = listOf(
    WelcomePage(
        "MUSIC", "Your music,\nstudio grade.", Color(0xFFFFB020),
        listOf(
            WelcomeFeature(Icons.Rounded.Usb, "Bit-perfect", "USB DAC output"),
            WelcomeFeature(Icons.Rounded.HighQuality, "Hi-Res", "up to 32-bit / 192 kHz"),
            WelcomeFeature(Icons.Rounded.Tune, "Parametric EQ", "with AutoEQ profiles"),
            WelcomeFeature(Icons.Rounded.AutoAwesome, "AI EQ", "a curve for every song"),
            WelcomeFeature(Icons.Rounded.SurroundSound, "3D stage", "and 5.1 / 7.1 upmix"),
            WelcomeFeature(Icons.Rounded.GraphicEq, "Stem mixer", "vocals, drums, more"),
            WelcomeFeature(Icons.Rounded.Mic, "Karaoke lyrics", "word by word")
        )
    ),
    WelcomePage(
        "VIDEO", "Smoother motion,\nsharper picture.", Color(0xFFFF7A59),
        listOf(
            WelcomeFeature(Icons.Rounded.Speed, "FPS Booster", "up to 120 FPS"),
            WelcomeFeature(Icons.Rounded.AutoFixHigh, "Upscaler", "clean or edge-smooth"),
            WelcomeFeature(Icons.Rounded.Palette, "Color tuning", "and night filter"),
            WelcomeFeature(Icons.Rounded.Subtitles, "Subtitles", "online or auto-made"),
            WelcomeFeature(Icons.Rounded.SurroundSound, "3D sound", "with EQ for video"),
            WelcomeFeature(Icons.Rounded.Memory, "Decoding", "hardware and software"),
            WelcomeFeature(Icons.Rounded.Cast, "Cast", "Google Cast and DLNA")
        )
    ),
    WelcomePage(
        "LIBRARY", "Every source,\none library.", Color(0xFF4FD6A3),
        listOf(
            WelcomeFeature(Icons.Rounded.PhoneAndroid, "Device", "music and video folders"),
            WelcomeFeature(Icons.Rounded.Cloud, "Cloud", "Drive, Dropbox, Box"),
            WelcomeFeature(Icons.Rounded.Lan, "Network", "SMB, FTP and SFTP"),
            WelcomeFeature(Icons.AutoMirrored.Rounded.Send, "Telegram", "channels as a source"),
            WelcomeFeature(Icons.Rounded.Extension, "Add-ons", "Jellyfin, Emby, Navidrome"),
            WelcomeFeature(Icons.Rounded.Sell, "Tag editor", "and ringtone cutter")
        )
    ),
    WelcomePage(
        "RADIO & MORE", "Tune in.\nListen together.", Color(0xFF5AA9FF),
        listOf(
            WelcomeFeature(Icons.Rounded.Public, "3D globe", "radio by country"),
            WelcomeFeature(Icons.Rounded.Radio, "Indian radio", "browse by state"),
            WelcomeFeature(Icons.Rounded.LiveTv, "Live TV", "your M3U playlists"),
            WelcomeFeature(Icons.Rounded.Groups, "Play Together", "in sync with friends"),
            WelcomeFeature(Icons.Rounded.Widgets, "Widgets", "on your home screen"),
            WelcomeFeature(Icons.Rounded.Palette, "Your look", "themes and 50+ fonts")
        )
    )
)

private const val AUTO_ADVANCE_SECONDS = 7f

@Composable
private fun WelcomeIntro(
    time: State<Float>,
    permissionDenied: Boolean,
    onStart: () -> Unit
) {
    val pager = rememberPagerState(pageCount = { WelcomePages.size })
    val scope = rememberCoroutineScope()
    val dragged by pager.interactionSource.collectIsDraggedAsState()
    // Pages move on by themselves only until the listener takes over, and never past the last one.
    var userTookOver by rememberSaveable { mutableStateOf(false) }
    val filled = remember { Animatable(0f) }
    // The page [filled] belongs to. The pager moves to the next page before it settles there; until the fill
    // restarts, that page's segment must stay empty instead of showing the finished one.
    var filledPage by remember { mutableIntStateOf(-1) }
    val page = pager.currentPage
    val last = page == WelcomePages.lastIndex
    val animationsOn = rememberAnimationsOn()

    LaunchedEffect(dragged) { if (dragged) userTookOver = true }
    // Fill one segment fully before the next begins. Manual navigation and the
    // final page use the same continuous fill animation; only auto-advance is disabled.
    LaunchedEffect(pager.settledPage, animationsOn) {
        filled.snapTo(0f)
        filledPage = pager.settledPage
        if (animationsOn) {
            filled.animateTo(1f, tween((AUTO_ADVANCE_SECONDS * 1000).toInt(), easing = LinearEasing))
        } else {
            filled.snapTo(1f)
        }
    }
    LaunchedEffect(pager.settledPage, userTookOver, animationsOn) {
        if (!userTookOver && animationsOn && pager.settledPage < WelcomePages.lastIndex) {
            delay((AUTO_ADVANCE_SECONDS * 1000).toLong())
            pager.animateScrollToPage(pager.settledPage + 1)
        }
    }
    BackHandler(enabled = page > 0) {
        userTookOver = true
        scope.launch { pager.animateScrollToPage(page - 1) }
    }

    val tint by animateColorAsState(WelcomePages[page].tint, tween(700), label = "pageTint")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(0f to tint.copy(alpha = 0.22f), 0.6f to Color.Transparent))
            .systemBarsPadding()
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, top = 12.dp)
                .height(44.dp)
        ) {
            val t = time.value
            inDp { w, h -> drawSoundWave(Size(w, h), t, tint) }
        }

        HorizontalPager(
            state = pager,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) { index ->
            val item = WelcomePages[index]
            WelcomeIntroPage(
                item = item,
                active = pager.currentPage == index,
                time = time,
                artModifier = Modifier.graphicsLayer {
                    val offset = ((pager.currentPage - index) + pager.currentPageOffsetFraction)
                        .coerceIn(-1f, 1f)
                    translationX = offset * size.width * 0.35f
                    val shrink = 1f - abs(offset) * 0.15f
                    scaleX = shrink
                    scaleY = shrink
                    alpha = 1f - abs(offset) * 0.6f
                }
            ) { area, t ->
                when (index) {
                    0 -> drawVinyl(area, t, item.tint)
                    1 -> drawFilm(area, t, item.tint)
                    2 -> drawSoundCore(area, t, item.tint)
                    else -> drawGlobe(area, t)
                }
            }
        }

        Column(modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 20.dp)) {
            Row(
                modifier = Modifier.padding(bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                WelcomePages.indices.forEach { i ->
                    Canvas(
                        modifier = Modifier
                            .weight(1f)
                            .height(3.dp)
                            .clip(CircleShape)
                    ) {
                        drawRect(Color.White.copy(alpha = 0.14f))
                        val part = when {
                            i < page -> 1f
                            i == page && i == filledPage -> filled.value
                            else -> 0f
                        }
                        // Completed segments transition to the active page accent;
                        // the new segment then fills in that same color.
                        drawRect(tint, size = Size(size.width * part, size.height))
                    }
                }
            }
            if (permissionDenied) {
                Text(
                    text = "Storage permission is required to build your library.",
                    color = Color(0xFFFF6B6B),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                )
            }
            WelcomePrimaryButton(
                text = when {
                    permissionDenied -> "Grant permission"
                    last -> "Get started"
                    else -> "Next"
                },
                color = tint,
                onClick = {
                    if (permissionDenied || last) {
                        onStart()
                    } else {
                        userTookOver = true
                        // targetPage keeps quick repeated taps moving forward during the scroll.
                        val next = (pager.targetPage + 1).coerceAtMost(WelcomePages.lastIndex)
                        scope.launch { pager.animateScrollToPage(next) }
                    }
                }
            )
        }
    }
}

/** Steps of the reveal that one item takes to arrive; the next item starts one step after it. */
private const val REVEAL_OVERLAP = 2f
private const val REVEAL_STEP_MILLIS = 190
private val FeatureRowHeight = 30.dp

/**
 * One intro card: the artwork, then the label, the two title lines and the features, which arrive one by one.
 * After that a soft highlight walks down the features. On short screens the card scrolls instead of squeezing.
 */
@Composable
private fun WelcomeIntroPage(
    item: WelcomePage,
    active: Boolean,
    time: State<Float>,
    artModifier: Modifier,
    art: DrawScope.(area: Size, t: Float) -> Unit
) {
    val titleLines = remember(item) { item.title.split("\n") }
    // Label, title lines and features, plus the tail of the last one.
    val steps = 1 + titleLines.size + item.features.size + REVEAL_OVERLAP
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(active) {
        if (active && reveal.value < steps) {
            reveal.animateTo(
                steps,
                tween(((steps - reveal.value) * REVEAL_STEP_MILLIS).toInt(), easing = LinearEasing)
            )
        }
    }
    fun arrived(order: Int): Float {
        val part = ((reveal.value - order) / REVEAL_OVERLAP).coerceIn(0f, 1f)
        return 1f - (1f - part) * (1f - part) * (1f - part)
    }

    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 24.dp, end = 24.dp, bottom = 16.dp)
    ) {
        val textHeight = (100.dp + FeatureRowHeight * item.features.size) * fontScale
        val roomy = maxHeight - textHeight >= 120.dp
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (roomy) Modifier else Modifier.verticalScroll(rememberScrollState()))
        ) {
            Canvas(
                modifier = (if (roomy) Modifier.weight(1f) else Modifier.height(130.dp))
                    .fillMaxWidth()
                    .then(artModifier)
            ) {
                val t = time.value
                inDp { w, h -> translate(0f, 8f) { art(Size(w, h - 16f), t) } }
            }
            Text(
                text = item.label,
                color = item.tint,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 3.sp,
                modifier = Modifier
                    .padding(bottom = 6.dp)
                    .graphicsLayer {
                        val a = arrived(0)
                        alpha = a
                        translationX = -24.dp.toPx() * (1f - a)
                    }
            )
            titleLines.forEachIndexed { line, words ->
                Text(
                    text = words,
                    style = TextStyle(
                        brush = Brush.horizontalGradient(
                            if (line == 0) listOf(Color.White, Color.White)
                            else listOf(Color.White, item.tint)
                        )
                    ),
                    fontSize = 28.sp,
                    lineHeight = 34.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.graphicsLayer {
                        val a = arrived(1 + line)
                        alpha = a
                        translationY = 18.dp.toPx() * (1f - a)
                    }
                )
            }
            Spacer(Modifier.height(10.dp))
            item.features.forEachIndexed { k, feature ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = FeatureRowHeight)
                        .graphicsLayer {
                            val a = arrived(1 + titleLines.size + k)
                            alpha = a
                            translationX = -32.dp.toPx() * (1f - a)
                        }
                        .drawBehind {
                            val t = time.value
                            if (t > 0f && reveal.value >= steps) {
                                val at = (t / 0.9f) % item.features.size
                                val away = abs(at - k - 0.5f)
                                val glow = (1f - min(away, item.features.size - away)).coerceAtLeast(0f)
                                drawRoundRect(
                                    Brush.horizontalGradient(
                                        listOf(item.tint.copy(alpha = 0.18f * glow), Color.Transparent)
                                    ),
                                    cornerRadius = CornerRadius(size.height / 2f)
                                )
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(item.tint.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(feature.icon, contentDescription = null, tint = item.tint, modifier = Modifier.size(15.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.SemiBold)) {
                                append(feature.name)
                            }
                            append("  ")
                            append(feature.detail)
                        },
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Screen 2 - library setup
// ---------------------------------------------------------------------------------------------

@Composable
private fun ScanSetup(
    time: State<Float>,
    folders: List<String>,
    onFullScan: () -> Unit,
    onAddFolder: () -> Unit,
    onRemoveFolder: (String) -> Unit,
    onScanFolders: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .padding(horizontal = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            Canvas(
                modifier = Modifier
                    .padding(top = 20.dp, bottom = 20.dp)
                    .fillMaxWidth()
                    .height(170.dp)
            ) {
                val t = time.value
                inDp { w, h -> drawFinder(Size(w, h), t, PremiumGold) }
            }

            Text(
                text = "Set up your library",
                color = Color.White,
                fontSize = 28.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Choose where Beatraxus should look for your music.",
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 14.sp,
                lineHeight = 20.sp,
                modifier = Modifier.padding(top = 8.dp, bottom = 28.dp)
            )

            ScanOptionCard(
                title = "Scan this device",
                description = "Find every compatible audio file in your device storage.",
                icon = Icons.Rounded.Search,
                color = WelcomeAccent,
                onClick = onFullScan
            )

            Spacer(Modifier.height(12.dp))

            ScanOptionCard(
                title = "Choose folders",
                description = "Pick only the folders you want in your library.",
                icon = Icons.Rounded.CreateNewFolder,
                color = WelcomeAccent,
                onClick = onAddFolder
            )

            if (folders.isNotEmpty()) {
                Spacer(Modifier.height(28.dp))
                Text(
                    text = "SELECTED FOLDERS",
                    color = Color.White.copy(alpha = 0.4f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.5.sp,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                folders.forEach { folder ->
                    FolderRow(
                        name = folder.substringAfterLast("/"),
                        onRemove = { onRemoveFolder(folder) }
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
        }

        if (folders.isNotEmpty()) {
            WelcomePrimaryButton(
                text = if (folders.size == 1) "Scan 1 folder" else "Scan ${folders.size} folders",
                onClick = onScanFolders
            )
        }

        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun FolderRow(name: String, onRemove: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(BxRadius.Md))
            .background(WelcomeSurface)
            .border(1.dp, WelcomeHairline, RoundedCornerShape(BxRadius.Md))
            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.Folder,
            contentDescription = null,
            tint = WelcomeAccent,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = name,
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onRemove, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Remove",
                tint = Color.White.copy(alpha = 0.5f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Screen 3 - scanning
// ---------------------------------------------------------------------------------------------

private const val SCAN_TILES = 8

// Blur of the big scan cover: it is shrunk to this many pixels first, then stack blurred by this radius.
private const val FEATURED_BLUR_PIXELS = 120
private const val FEATURED_BLUR_RADIUS = 6

@Composable
private fun ScanProgress(
    time: State<Float>,
    errorMessage: String?,
    folders: List<String>,
    songs: Int,
    albums: Int,
    artists: Int,
    progress: Float
) {
    val context = LocalContext.current
    // The ring shows the newest cover, which then moves down into a grid tile, so no picture is on screen twice.
    // Covers come from all over the library in random order and repeat only after every album has had a turn.
    val tiles = remember { mutableStateListOf<Cover?>().apply { repeat(SCAN_TILES) { add(null) } } }
    var featured by remember { mutableStateOf<Cover?>(null) }
    LaunchedEffect(folders) {
        val deck = withContext(Dispatchers.IO) { CoverDeck(context, findAlbumArt(context, folders).shuffled()) }
        suspend fun draw(): Cover? {
            val visible = (tiles + featured).mapNotNullTo(HashSet()) { it?.print }
            return withContext(Dispatchers.IO) { deck.draw(visible) }
        }

        for (slot in 0 until SCAN_TILES) {
            tiles[slot] = draw() ?: break
            delay(250)
        }
        featured = draw()

        var order = emptyList<Int>()
        var step = 0
        while (true) {
            delay(900)
            if (step % SCAN_TILES == 0) order = (0 until SCAN_TILES).shuffled()
            val slot = order[step++ % SCAN_TILES]
            val fresh = draw()
            if (fresh != null) {
                tiles[slot] = featured ?: tiles[slot]
                featured = fresh
            } else {
                // A small library: every cover is already visible, so two tiles trade places.
                val other = (slot + 1 + step % (SCAN_TILES - 1)) % SCAN_TILES
                val moved = tiles[slot]
                tiles[slot] = tiles[other]
                tiles[other] = moved
            }
        }
    }
    val done = progress >= 0.99f
    val fraction by animateFloatAsState(progress.coerceIn(0f, 1f), tween(400), label = "scanRing")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // On completion the view model reports a summary here; keep the friendly title for that case.
        Text(
            text = if (done) "Your library is ready" else errorMessage ?: "Syncing your library",
            color = Color.White,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Text(
            text = if (done) "Opening Beatraxus." else "Adding your music. This only takes a moment.",
            color = Color.White.copy(alpha = 0.5f),
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp)
        )

        Spacer(Modifier.height(52.dp))

        // Drawn behind its siblings, so the wave can spread past this box without covering any text.
        Box(modifier = Modifier.size(200.dp).zIndex(-1f), contentAlignment = Alignment.Center) {
            ScanAura(time, Modifier.fillMaxSize())
            Canvas(modifier = Modifier.fillMaxSize()) {
                val width = 7.dp.toPx()
                val inset = Offset(width / 2f, width / 2f)
                val ring = Size(size.width - width, size.height - width)
                drawArc(Color.White.copy(alpha = 0.08f), 0f, 360f, false, inset, ring, style = Stroke(width))
                drawArc(WelcomeAccent, -90f, 360f * fraction, false, inset, ring, style = Stroke(width, cap = StrokeCap.Round))
            }
            // Only this big cover is blurred and dimmed; the same cover stays sharp when it moves to the grid.
            // Blurring the bitmap works on every Android version (Modifier.blur does nothing below Android 12).
            // Use the newest featured artwork, or the first populated tile while the carousel warms up.
            // Keep the original visible immediately; blur is asynchronous and must never leave a black disc.
            val featuredArtwork = featured?.picture ?: tiles.firstOrNull()?.picture
            val blurred by produceState<ImageBitmap?>(featuredArtwork, featuredArtwork) {
                val picture = featuredArtwork
                value = picture?.let {
                    withContext(Dispatchers.Default) {
                        runCatching {
                            val source = it.asAndroidBitmap()
                            val softwareSource = source.copy(Bitmap.Config.ARGB_8888, true)
                                ?: throw IllegalStateException("Unable to create software artwork bitmap")
                            FastBlur.blurArtwork(softwareSource, FEATURED_BLUR_RADIUS, FEATURED_BLUR_PIXELS)
                                .asImageBitmap()
                        }.getOrNull()
                    }
                } ?: picture
            }
            CoverTile(blurred ?: featuredArtwork, Modifier.size(164.dp), CircleShape, showPlaceholder = false)
            Box(Modifier.size(164.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)))
            // Drawn last, so the number stays sharp and at full brightness.
            Text(
                text = "${(progress.coerceIn(0f, 1f) * 100).toInt()}%",
                color = Color.White,
                fontSize = 40.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // Keep the album carousel comfortably clear of the scan aura; leave the aura/ring untouched.
        Spacer(Modifier.height(64.dp))

        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            repeat(SCAN_TILES / 4) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    repeat(4) { column ->
                        val slot = row * 4 + column
                        CoverTile(
                            tiles[slot]?.picture,
                            Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                // The covers rise and fall in turn, so a wave runs across the stack.
                                .graphicsLayer {
                                    val t = time.value
                                    if (t > 0f) {
                                        val lift = sin(t * TAU / 2.4f - column * 0.9f - row * 0.6f)
                                        translationY = -5.dp.toPx() * lift
                                        scaleX = 1f + 0.02f * lift
                                        scaleY = 1f + 0.02f * lift
                                    }
                                },
                            RoundedCornerShape(BxRadius.Md)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(32.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            WelcomeStatItem(Icons.Rounded.MusicNote, songs.toString(), "Songs", WelcomeAccent)
            WelcomeStatItem(Icons.Rounded.Album, albums.toString(), "Albums", WelcomeAccent)
            WelcomeStatItem(Icons.Rounded.Person, artists.toString(), "Artists", WelcomeAccent)
        }

        Spacer(Modifier.height(32.dp))

        MusicLine()
    }
}

/**
 * The scan screen's own backdrop: soft gold waves that turn around the featured cover and ripple outwards.
 * The blur is built from stacked faint strokes, so it looks the same on every Android version.
 */
@Composable
private fun ScanAura(time: State<Float>, modifier: Modifier) {
    val path = remember { Path() }
    Canvas(modifier) {
        val t = time.value
        val unit = 1.dp.toPx()

        fun wave(radius: Float, depth: Float, petals: Int, turn: Float) {
            path.reset()
            for (i in 0..AURA_STEPS) {
                val a = TAU * i / AURA_STEPS
                val r = (radius + depth * (0.72f * sin(petals * a + turn) + 0.28f * sin((petals + 3) * a - turn * 1.6f))) * unit
                val x = center.x + r * cos(a)
                val y = center.y + r * sin(a)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
        }

        fun soft(color: Color, alpha: Float, spread: Float) {
            AuraLayers.forEach { (width, strength) ->
                drawPath(path, color.copy(alpha = alpha * strength), style = Stroke(width * spread * unit))
            }
        }

        val glow = 190f * unit
        drawCircle(
            Brush.radialGradient(
                0.35f to WelcomeAccent.copy(alpha = 0.16f),
                1f to Color.Transparent,
                center = center,
                radius = glow
            ),
            glow,
            center
        )

        // Two ripples, half a cycle apart, widen and fade as they leave the cover.
        repeat(2) { k ->
            val age = (t / 3.6f + k * 0.5f) % 1f
            val fade = (1f - age) * (1f - age) * min(1f, age * 6f)
            wave(102f + 88f * age, 4f + 9f * age, 4, t * 0.5f + k * 2f)
            soft(WelcomeAccent, 0.55f * fade, 0.8f + age)
        }

        wave(128f, 13f, 3, t * 0.9f)
        soft(WelcomeAccent, 0.50f, 1.25f)
        wave(120f, 10f, 4, -t * 1.2f + 2f)
        soft(PremiumGoldSoft, 0.42f, 0.85f)
        wave(113f, 7f, 5, t * 1.5f + 4f)
        soft(PremiumGoldSoft, 0.36f, 0.55f)

        // Keeps the wave from showing through an empty cover slot.
        drawCircle(WelcomeBg, size.minDimension / 2f, center)
    }
}

private const val AURA_STEPS = 144

/** Stroke width in dp and relative strength, widest and faintest first. */
private val AuraLayers = listOf(28f to 0.07f, 19f to 0.10f, 12f to 0.15f, 7f to 0.22f, 3f to 0.34f)

/** Our own short lines about music, shown in turn while the listener waits. */
private val MusicLines = listOf(
    "Every song you love is a place you can go back to.",
    "Silence is the canvas. Music is the colour.",
    "A good song knows what you could not say.",
    "Turn it up. Some memories are quiet.",
    "Your library is the story of who you have been."
)

@Composable
private fun MusicLine() {
    var index by rememberSaveable { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(4000)
            index = (index + 1) % MusicLines.size
        }
    }
    AnimatedContent(
        targetState = index,
        transitionSpec = { fadeIn(tween(600, delayMillis = 300)) togetherWith fadeOut(tween(300)) using null },
        label = "musicLine",
        modifier = Modifier.fillMaxWidth()
    ) { current ->
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "\u266A",
                color = WelcomeAccent,
                fontSize = 20.sp,
                modifier = Modifier.graphicsLayer { translationY = -24.dp.toPx() }
            )
            Text(
                text = MusicLines[current],
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 15.sp,
                lineHeight = 22.sp,
                fontStyle = FontStyle.Italic,
                textAlign = TextAlign.Center,
                minLines = 2,
                modifier = Modifier
                    .padding(start = 12.dp, end = 12.dp, top = 8.dp)
                    .graphicsLayer { translationY = -28.dp.toPx() }
            )
        }
    }
}

/** A slot that shows a music note until a cover arrives; each new cover then dissolves in over the old one. */
@Composable
private fun CoverTile(cover: ImageBitmap?, modifier: Modifier, shape: Shape, showPlaceholder: Boolean = true) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(WelcomeSurface)
            .border(1.dp, WelcomeHairline, shape),
        contentAlignment = Alignment.Center
    ) {
        if (showPlaceholder) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.22f),
                modifier = Modifier.size(24.dp)
            )
        }
        AnimatedContent(
            targetState = cover,
            // The old cover stays solid underneath while the new one fades in, so there is no dark dip or zoom.
            transitionSpec = {
                fadeIn(tween(800)) togetherWith fadeOut(tween(1, delayMillis = 800)) using null
            },
            label = "cover",
            modifier = Modifier.fillMaxSize()
        ) { picture ->
            Box(modifier = Modifier.fillMaxSize()) {
                if (picture != null) {
                    Image(
                        bitmap = picture,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

/** A decoded cover and a fingerprint of its look, so albums that share the same art count once. */
private class Cover(val picture: ImageBitmap, val print: Int)

/** Deals covers one at a time, decoding each only when needed so even a very large library stays light. */
private class CoverDeck(private val context: Context, private val art: List<Uri>) {
    private var position = 0
    private val dealt = HashSet<Int>()

    /** The next cover not yet dealt and not in [visible], or null when there is no such cover. */
    suspend fun draw(visible: Set<Int>): Cover? {
        var looked = 0
        while (looked < art.size) {
            // Leaving the scan screen cancels the loading here.
            currentCoroutineContext().ensureActive()
            if (position == art.size) {
                position = 0
                dealt.clear()
            }
            looked++
            val cover = decodeCover(context, art[position++]) ?: continue
            if (cover.print !in visible && dealt.add(cover.print)) return cover
        }
        return null
    }
}

/**
 * The art address of every album on the device, limited to [folders] when given. Listing is cheap; nothing is
 * decoded here. Empty when the media library cannot be read.
 */
private fun findAlbumArt(context: Context, folders: List<String>): List<Uri> = runCatching {
    val albumIds = LinkedHashSet<Long>()
    @Suppress("DEPRECATION")
    val pathColumn = MediaStore.Audio.Media.DATA
    context.contentResolver.query(
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
        arrayOf(MediaStore.Audio.Media.ALBUM_ID, pathColumn),
        "${MediaStore.Audio.Media.IS_MUSIC} != 0",
        null,
        null
    )?.use { cursor ->
        while (cursor.moveToNext()) {
            val path = cursor.getString(1).orEmpty()
            if (folders.isNotEmpty() && folders.none { path.startsWith(it.trimEnd('/') + "/") }) continue
            albumIds += cursor.getLong(0)
        }
    }
    val base = Uri.parse("content://media/external/audio/albumart")
    albumIds.map { ContentUris.withAppendedId(base, it) }
}.getOrDefault(emptyList())

/** The art at [uri] no larger than [COVER_PIXELS] on its long side, or null when it is not a readable picture. */
private fun decodeCover(context: Context, uri: Uri): Cover? = runCatching {
    fun decode(options: BitmapFactory.Options) =
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    decode(bounds)
    val longSide = maxOf(bounds.outWidth, bounds.outHeight)
    if (longSide <= 0) return@runCatching null
    var sample = 1
    while (longSide / (sample * 2) >= COVER_PIXELS) sample *= 2
    val bitmap = decode(BitmapFactory.Options().apply { inSampleSize = sample }) ?: return@runCatching null
    val scale = COVER_PIXELS.toFloat() / maxOf(bitmap.width, bitmap.height)
    val small = if (scale < 1f) {
        Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * scale).toInt().coerceAtLeast(1),
            (bitmap.height * scale).toInt().coerceAtLeast(1),
            true
        )
    } else {
        bitmap
    }
    // An 8 x 8 thumbnail with coarse colours: the same artwork saved twice gives the same number.
    val thumb = Bitmap.createScaledBitmap(small, 8, 8, true)
    val pixels = IntArray(64)
    thumb.getPixels(pixels, 0, 8, 0, 0, 8, 8)
    Cover(small.asImageBitmap(), IntArray(64) { pixels[it] and 0x00E0E0E0 }.contentHashCode())
}.getOrNull()

private const val COVER_PIXELS = 440

// ---------------------------------------------------------------------------------------------
// Artwork, drawn in dp units
// ---------------------------------------------------------------------------------------------

private const val TAU = (2 * PI).toFloat()

/** Seconds since the welcome flow appeared. Stays at zero when system animations are off. */
@Composable
private fun rememberWelcomeTime(): State<Float> {
    val time = remember { mutableFloatStateOf(0f) }
    val animationsOn = rememberAnimationsOn()
    LaunchedEffect(animationsOn) {
        if (!animationsOn) return@LaunchedEffect
        val start = withFrameNanos { it }
        while (true) withFrameNanos { time.floatValue = (it - start) / 1_000_000_000f }
    }
    return time
}

@Composable
private fun rememberAnimationsOn(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
    }
}

private fun DrawScope.inDp(block: DrawScope.(width: Float, height: Float) -> Unit) {
    val d = density
    val w = size.width / d
    val h = size.height / d
    scale(d, pivot = Offset.Zero) { block(w, h) }
}

private fun white(alpha: Float) = Color.White.copy(alpha = alpha)

private fun DrawScope.ring(center: Offset, radius: Float, color: Color, width: Float = 1f) =
    drawCircle(color, radius, center, style = Stroke(width))

private fun DrawScope.line(x1: Float, y1: Float, x2: Float, y2: Float, color: Color, width: Float) =
    drawLine(color, Offset(x1, y1), Offset(x2, y2), width, StrokeCap.Round)

/** The intro header: three flowing strands of sound that fade out at both ends. */
private fun DrawScope.drawSoundWave(area: Size, t: Float, tint: Color) {
    val mid = area.height / 2f
    val steps = 64
    listOf(1f, 0.6f, 0.35f).forEachIndexed { k, strength ->
        val path = Path()
        for (i in 0..steps) {
            val p = i / steps.toFloat()
            val swell = sin(p * PI.toFloat())
            val y = mid + mid * 0.85f * swell * swell * strength *
                sin(p * TAU * (2.2f + k * 0.7f) - t * (2.4f - k * 0.5f) + k * 2f)
            val x = area.width * p
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path,
            Brush.horizontalGradient(
                listOf(Color.Transparent, tint.copy(alpha = strength), Color.Transparent),
                0f,
                area.width
            ),
            style = Stroke(2.5f - k * 0.6f, cap = StrokeCap.Round)
        )
    }
}

/** Music: a spinning record with its tonearm. */
private fun DrawScope.drawVinyl(area: Size, t: Float, tint: Color) {
    val v = (t / 7f) % 1f
    val m = min(area.width, area.height)
    val c = Offset(area.width / 2f, area.height / 2f)
    val r = m * 0.43f
    val x0 = c.x - m / 2f
    val y0 = c.y - m / 2f
    soundRings(c, r, m * 0.07f, t, tint)
    rotate(v * 360f, c) {
        drawCircle(Color(0xFF101017), r, c)
        ring(c, r, white(0.14f), 1.5f)
        for (k in 1..9) ring(c, r * (0.42f + k * 0.058f), white(0.05f))
        val sheen = r * 0.85f
        listOf(200f, 20f).forEach { start ->
            drawArc(
                white(0.09f), start, 46f, false,
                Offset(c.x - sheen, c.y - sheen), Size(sheen * 2, sheen * 2), style = Stroke(r * 0.22f)
            )
        }
        drawCircle(tint, r * 0.36f, c)
        drawCircle(Color(0xFF101017), r * 0.32f, c)
        drawCircle(Color(0xFFDDDDDD), r * 0.08f, c)
    }
    val sway = sin(v * TAU * 3) * m * 0.006f
    val pivot = Offset(x0 + m * 0.91f, y0 + m * 0.12f)
    val elbow = Offset(x0 + m * 0.88f + sway, y0 + m * 0.45f)
    val head = Offset(x0 + m * 0.74f + sway, y0 + m * 0.62f)
    val arm = Color(0xFFD9DBE3)
    line(pivot.x, pivot.y, elbow.x, elbow.y, arm, 4f)
    line(elbow.x, elbow.y, head.x, head.y, arm, 4f)
    drawCircle(Color(0xFF2A2A35), 13f, pivot)
    drawCircle(arm, 5f, pivot)
    drawCircle(tint, 7f, head)
    repeat(5) { k ->
        val age = (t / 3.2f + k / 5f) % 1f
        val side = if (k % 2 == 0) -1f else 1f
        val x = c.x + side * (r + 14f + 22f * age) + sin(age * TAU + k) * 7f
        val y = c.y + r * 0.55f - age * r * 1.5f
        note(Offset(x, y), 1f + 0.35f * (k % 3), tint.copy(alpha = sin(age * PI.toFloat())))
    }
}

/** Two rings, half a beat apart, that widen and fade as they leave [c]. */
private fun DrawScope.soundRings(c: Offset, from: Float, travel: Float, t: Float, tint: Color) {
    repeat(2) { k ->
        val age = (t / 1.8f + k * 0.5f) % 1f
        ring(c, from + travel * age, tint.copy(alpha = 0.45f * (1f - age)), 2f)
    }
}

/** A single quaver with its head at [at]. */
private fun DrawScope.note(at: Offset, size: Float, color: Color) {
    drawCircle(color, 3.5f * size, at)
    val x = at.x + 3f * size
    line(x, at.y, x, at.y - 13f * size, color, 1.6f * size)
    line(x, at.y - 13f * size, x + 6f * size, at.y - 9f * size, color, 1.6f * size)
}

/** Video: a letterboxed sunset with a play button and a progress line. */
private fun DrawScope.drawFilm(area: Size, t: Float, tint: Color) {
    val v = (t / 6f) % 1f
    val w = area.width
    val frameHeight = min(w / 1.6f, area.height)
    val wave = sin(v * TAU)
    translate(0f, area.height / 2f - frameHeight / 2f) {
        val screen = Path().apply { addRoundRect(RoundRect(0f, 0f, w, frameHeight, CornerRadius(20f))) }
        clipPath(screen) {
            drawRect(
                Brush.verticalGradient(listOf(Color(0xFF1B1830), Color(0xFF8C4A42)), 0f, frameHeight),
                size = Size(w, frameHeight)
            )
            repeat(14) { k ->
                val at = Offset(w * ((k * 0.618f) % 1f), frameHeight * (0.06f + 0.34f * ((k * 0.367f) % 1f)))
                drawCircle(white(0.25f + 0.55f * abs(sin(t * 1.6f + k * 1.9f))), 1.3f, at)
            }
            val shot = (t % 4f) / 0.8f
            if (shot < 1f) {
                val x = w * (0.1f + 0.45f * shot)
                val y = frameHeight * (0.08f + 0.2f * shot)
                line(x - 26f, y - 9f, x, y, white(0.8f * sin(shot * PI.toFloat())), 1.8f)
            }
            drawCircle(Color(0xFFFFD9A0), frameHeight * 0.13f, Offset(w * 0.72f, frameHeight * (0.38f + wave * 0.04f)))
            fun hill(base: Float, lift: Float, shift: Float, color: Color) {
                val path = Path().apply {
                    moveTo(-w * 0.1f, frameHeight)
                    lineTo(-w * 0.1f, frameHeight * base)
                    cubicTo(
                        w * (0.25f + shift), frameHeight * (base - lift),
                        w * (0.45f + shift), frameHeight * (base + lift * 0.4f),
                        w * 0.7f, frameHeight * (base - lift * 0.3f)
                    )
                    quadraticTo(w * 0.9f, frameHeight * (base - lift), w * 1.1f, frameHeight * base)
                    lineTo(w * 1.1f, frameHeight)
                    close()
                }
                drawPath(path, color)
            }
            hill(0.7f, 0.24f, wave * 0.03f, Color(0xFF2A2140))
            hill(0.82f, 0.18f, -wave * 0.05f, Color(0xFF120F1F))
        }
        val c = Offset(w / 2f, frameHeight * 0.46f)
        val pulse = (v * 3) % 1f
        val s = frameHeight * 0.055f
        ring(c, frameHeight * (0.13f + pulse * 0.1f), white(0.35f * (1 - pulse)), 2f)
        drawCircle(Color.Black.copy(alpha = 0.45f), frameHeight * 0.13f, c)
        drawPath(
            Path().apply {
                moveTo(c.x - s * 0.7f, c.y - s)
                lineTo(c.x + s, c.y)
                lineTo(c.x - s * 0.7f, c.y + s)
                close()
            },
            Color.White
        )
        val y = frameHeight - 16f
        val now = 18f + (w - 36f) * v
        line(18f, y, w - 18f, y, white(0.25f), 3f)
        line(18f, y, now, y, tint, 3f)
        drawCircle(Color.White, 5f, Offset(now, y))
    }
}

/**
 * Library: the Beatraxus "sound core". A folder, a cloud and a paper plane circle on three crossed
 * orbits and stream their music into a ring of level bars around a radio beacon.
 */
private fun DrawScope.drawSoundCore(area: Size, t: Float, tint: Color) {
    val m = min(area.width, area.height)
    val c = Offset(area.width / 2f, area.height / 2f)
    val rx = m * 0.46f
    val ry = m * 0.17f

    drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = 0.22f), Color.Transparent), c, m * 0.5f), m * 0.5f, c)

    val satellites = (0..2).map { k ->
        val tilt = (-90f + k * 60f) * TAU / 360f
        rotate(-90f + k * 60f, c) {
            drawOval(white(0.12f), Offset(c.x - rx, c.y - ry), Size(rx * 2, ry * 2), style = Stroke(1f))
        }
        val a = t * 0.55f + k * 2.2f
        val px = rx * cos(a)
        val py = ry * sin(a)
        Offset(c.x + px * cos(tilt) - py * sin(tilt), c.y + px * sin(tilt) + py * cos(tilt))
    }

    // Comets travelling from each source into the core.
    satellites.forEachIndexed { k, from ->
        for (i in 0 until 6) {
            val p = (t * 0.45f + i / 6f + k * 0.11f) % 1f
            val bend = sin(p * PI.toFloat()) * m * 0.07f
            val dot = Offset(
                from.x + (c.x - from.x) * p + bend * cos(k * 2.1f),
                from.y + (c.y - from.y) * p + bend * sin(k * 2.1f)
            )
            drawCircle(tint.copy(alpha = sin(p * PI.toFloat())), 1.2f + 2.3f * (1 - p), dot)
        }
    }

    soundRings(c, m * 0.15f, m * 0.3f, t, tint)

    val inner = m * 0.15f
    for (i in 0 until 48) {
        val a = i * TAU / 48
        val level = abs(sin(t * 2.6f + i * 0.55f) * sin(t * 1.3f + i * 0.21f))
        val outer = inner + m * (0.015f + 0.07f * level)
        line(
            c.x + inner * cos(a), c.y + inner * sin(a),
            c.x + outer * cos(a), c.y + outer * sin(a),
            tint.copy(alpha = 0.45f + 0.55f * level), 2.5f
        )
    }
    drawCircle(Color(0xFF0D1117), m * 0.135f, c)
    radioBeacon(c, m, t, tint)

    val badge = m * 0.082f
    satellites.forEachIndexed { k, at ->
        drawCircle(Color(0xFF10151B), badge, at)
        ring(at, badge, tint, 1.5f)
        sourceGlyph(k, at, badge * 0.5f, Color.White)
    }
}

/** A small mast whose signal arcs light up from the inside outwards, sized for an artwork [m] wide. */
private fun DrawScope.radioBeacon(c: Offset, m: Float, t: Float, tint: Color) {
    val tip = Offset(c.x, c.y - m * 0.02f)
    listOf(0.045f, 0.078f).forEachIndexed { k, part ->
        val radius = m * part
        val glow = 0.35f + 0.65f * (0.5f + 0.5f * sin(t * 4f - k * 1.6f))
        listOf(-40f, 140f).forEach { start ->
            drawArc(
                tint.copy(alpha = glow), start, 80f, false,
                Offset(tip.x - radius, tip.y - radius), Size(radius * 2, radius * 2),
                style = Stroke(m * 0.012f, cap = StrokeCap.Round)
            )
        }
    }
    val foot = c.y + m * 0.085f
    val spread = m * 0.038f
    val leg = m * 0.011f
    line(tip.x, tip.y, c.x - spread, foot, Color.White, leg)
    line(tip.x, tip.y, c.x + spread, foot, Color.White, leg)
    line(c.x - spread * 0.55f, tip.y + (foot - tip.y) * 0.55f, c.x + spread * 0.55f, tip.y + (foot - tip.y) * 0.55f, Color.White, leg)
    drawCircle(Color.White, m * 0.02f, tip)
}

/** 0 = device folder, 1 = cloud drive, 2 = paper plane. */
private fun DrawScope.sourceGlyph(kind: Int, at: Offset, s: Float, color: Color) {
    val x = at.x
    val y = at.y
    when (kind) {
        0 -> drawPath(
            Path().apply {
                moveTo(x - s, y - s * 0.7f)
                lineTo(x - s * 0.25f, y - s * 0.7f)
                lineTo(x, y - s * 0.4f)
                lineTo(x + s, y - s * 0.4f)
                lineTo(x + s, y + s * 0.7f)
                lineTo(x - s, y + s * 0.7f)
                close()
            },
            color
        )
        1 -> {
            drawCircle(color, s * 0.42f, Offset(x - s * 0.55f, y + s * 0.18f))
            drawCircle(color, s * 0.6f, Offset(x, y - s * 0.12f))
            drawCircle(color, s * 0.42f, Offset(x + s * 0.55f, y + s * 0.18f))
            drawRect(color, Offset(x - s * 0.55f, y + s * 0.1f), Size(s * 1.1f, s * 0.5f))
        }
        else -> drawPath(
            Path().apply {
                moveTo(x - s, y - s * 0.1f)
                lineTo(x + s, y - s * 0.8f)
                lineTo(x + s * 0.45f, y + s * 0.8f)
                lineTo(x - s * 0.05f, y + s * 0.3f)
                lineTo(x - s * 0.4f, y + s * 0.65f)
                lineTo(x - s * 0.38f, y + s * 0.15f)
                close()
            },
            color
        )
    }
}

/** Radio: a turning wireframe globe with pulsing stations. */
private fun DrawScope.drawGlobe(area: Size, t: Float) {
    val blue = Color(0xFF5AA9FF)
    val v = (t / 16f) % 1f
    val m = min(area.width, area.height)
    val c = Offset(area.width / 2f, area.height / 2f)
    val r = m * 0.42f
    val turn = v * TAU
    soundRings(c, r, m * 0.07f, t, blue)
    drawCircle(blue.copy(alpha = 0.07f), r, c)
    ring(c, r, blue.copy(alpha = 0.6f), 1.5f)
    for (k in 0 until 6) {
        val half = r * abs(cos(turn + k * TAU / 12))
        drawOval(white(0.16f), Offset(c.x - half, c.y - r), Size(half * 2, r * 2), style = Stroke(1f))
    }
    listOf(-0.9f, -0.45f, 0f, 0.45f, 0.9f).forEach { a ->
        line(c.x - r * cos(a), c.y - r * sin(a), c.x + r * cos(a), c.y - r * sin(a), white(0.16f), 1f)
    }
    GlobeStations.forEachIndexed { k, (latitude, longitude) ->
        val a = longitude + turn
        val depth = cos(a)
        if (depth > 0f) {
            val at = Offset(c.x + r * cos(latitude) * sin(a), c.y - r * sin(latitude))
            val pulse = (v * 10 + k * 0.17f) % 1f
            ring(at, 4f + pulse * 10f, blue.copy(alpha = (1 - pulse) * depth))
            drawCircle(blue.copy(alpha = depth), 3.5f, at)
        }
    }
    // The satellite and its short trail; it dims while passing behind the globe.
    rotate(-18f, c) {
        for (i in 0 until 10) {
            val a = t * 1.1f - i * 0.07f
            val at = Offset(c.x + r * 1.18f * cos(a), c.y + r * 0.34f * sin(a))
            val front = if (sin(a) >= 0f) 1f else 0.3f
            drawCircle(Color.White.copy(alpha = front * (1f - i / 10f)), 4f - i * 0.3f, at)
        }
    }
}

private val GlobeStations = listOf(
    0.19f to 1.4f, 0.35f to 1.36f, 0.9f to 0f, 0.7f to -1.3f, -0.4f to -0.8f,
    0.62f to 2.44f, -0.59f to 2.63f, 0.02f to 0.64f, 0.44f to 0.96f, 1.05f to -2.1f
)

/** Library setup: a radar sweep that lights up the music it passes over. */
private fun DrawScope.drawFinder(area: Size, t: Float, tint: Color) {
    val c = Offset(area.width / 2f, area.height / 2f)
    val r = min(area.width, area.height) / 2f - 2f
    for (k in 1..3) ring(c, r * k / 3f, white(0.1f))
    line(c.x - r, c.y, c.x + r, c.y, white(0.07f), 1f)
    line(c.x, c.y - r, c.x, c.y + r, white(0.07f), 1f)

    val sweep = (t * 100f) % 360f
    rotate(sweep, c) {
        drawCircle(
            Brush.sweepGradient(
                0f to Color.Transparent,
                0.72f to Color.Transparent,
                1f to tint.copy(alpha = 0.45f),
                center = c
            ),
            r,
            c
        )
        line(c.x, c.y, c.x + r, c.y, tint, 2f)
    }
    FinderBlips.forEachIndexed { k, (degrees, distance) ->
        val since = ((sweep - degrees + 360f) % 360f) / 360f
        val glow = (1f - since) * (1f - since)
        val a = degrees * TAU / 360f
        val at = Offset(c.x + r * distance * cos(a), c.y + r * distance * sin(a))
        drawCircle(tint.copy(alpha = 0.18f * glow), 11f, at)
        drawCircle(tint.copy(alpha = 0.25f + 0.75f * glow), if (k % 3 == 0) 4.5f else 3f, at)
    }
    drawCircle(tint, 6f, c)
}

private val FinderBlips = listOf(
    20f to 0.55f, 65f to 0.85f, 112f to 0.4f, 150f to 0.72f,
    205f to 0.9f, 238f to 0.5f, 292f to 0.78f, 335f to 0.35f
)

// ---------------------------------------------------------------------------------------------
// Shared building blocks
// ---------------------------------------------------------------------------------------------

@Composable
private fun WelcomePrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = WelcomeAccent
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.98f else 1f,
        animationSpec = tween(120),
        label = "primaryButtonScale"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(BxRadius.Md))
            .background(color)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = Color.Black,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.3.sp
        )
    }
}

@Composable
fun ScanOptionCard(
    title: String,
    description: String,
    icon: ImageVector,
    color: Color,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.985f else 1f,
        animationSpec = tween(120),
        label = "scanCardScale"
    )
    val borderAlpha by animateFloatAsState(
        targetValue = if (isPressed) 0.3f else 0.1f,
        animationSpec = tween(120),
        label = "scanCardBorder"
    )
    val shape = RoundedCornerShape(BxRadius.Lg)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(WelcomeSurface)
            .border(1.dp, Color.White.copy(alpha = borderAlpha), shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(BxRadius.Md))
                .background(color.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
        }

        Spacer(Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = description,
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                modifier = Modifier.padding(top = 3.dp)
            )
        }

        Spacer(Modifier.width(8.dp))

        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.35f),
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
fun WelcomeStatItem(
    icon: ImageVector,
    value: String,
    label: String,
    color: Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = value,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            fontSize = 20.sp
        )
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.5f),
            fontSize = 12.sp
        )
    }
}

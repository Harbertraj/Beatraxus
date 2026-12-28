package com.beatraxus.app.ui.screens

import com.beatraxus.app.ui.utils.guardedBack
import com.beatraxus.app.ui.theme.BxHairlineColor
import com.beatraxus.app.ui.theme.BxHairlineWidth
import com.beatraxus.app.ui.theme.BxRadius
import com.beatraxus.app.ui.theme.bgTone
import com.beatraxus.app.ui.theme.BgCard
import com.beatraxus.app.ui.theme.BgDialog
import com.beatraxus.app.ui.theme.BgInk
import com.beatraxus.app.ui.theme.BgInkWarm
import com.beatraxus.app.ui.theme.PremiumTeal
import com.beatraxus.app.ui.theme.PremiumTealDeep
import com.beatraxus.app.ui.theme.ThemeTextDim
import com.beatraxus.app.ui.theme.ThemeTextSoft
import android.app.Application
import com.beatraxus.app.theme.ThemeArea
import com.beatraxus.app.theme.themeSubtitle
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import java.util.Locale
import android.graphics.Shader
import android.os.Build
import com.beatraxus.app.ui.utils.FastBlurTransformation
import com.beatraxus.app.ui.utils.RenderEffectHelper
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.EaseInOutCubic
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import com.beatraxus.app.ui.theme.FontRepository
import com.beatraxus.app.ui.theme.FontStore
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import com.beatraxus.app.perf.RefreshRateManager
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.SuccessResult
import android.graphics.drawable.BitmapDrawable
import coil.size.Precision
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.beatraxus.app.R
import androidx.compose.ui.draw.scale
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.beatraxus.app.BuildConfig
import com.beatraxus.app.ui.components.PremiumSwitch
import com.beatraxus.app.ui.components.AlbumArtAnimationSection
import com.beatraxus.app.ui.components.QualityBadgeStyleSection
import com.beatraxus.app.ui.components.info
import com.beatraxus.app.ui.components.ToggleStyleSection
import com.beatraxus.app.ui.components.PremiumSlider
import com.beatraxus.app.ui.components.SliderStyleSection
import com.beatraxus.app.ui.components.BitPerfectUnbypassRow
import com.beatraxus.app.ui.components.glassIconBackground
import com.beatraxus.app.ui.components.seekbars.AppSeekBar
import com.beatraxus.app.model.OutputMode
import com.beatraxus.app.model.DvcMode
import com.beatraxus.app.model.ParametricEqBand
import com.beatraxus.app.model.ResamplerMode
import com.beatraxus.app.model.SoxrPhase
import com.beatraxus.app.model.SoxrQuality
import com.beatraxus.app.model.DitherType
import com.beatraxus.app.model.NowPlayingBackgroundMode
import com.beatraxus.app.model.AlbumArtTransform
import com.beatraxus.app.model.PlayerUiState
import com.beatraxus.app.model.SoxrQuality as SoxrQualityEnum
import com.beatraxus.app.telegram.AuthState
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.beatraxus.app.repository.DriveAccount
import com.beatraxus.app.repository.lyrics.LyricsProviderRegistry
import com.beatraxus.app.subtitles.api.SubtitleApiClientFactory
import com.beatraxus.app.subtitles.data.SubtitleAuthManager
import com.beatraxus.app.subtitles.data.SubtitleCredentialsStore
import com.beatraxus.app.subtitles.data.SubtitleRepositoryImpl
import com.beatraxus.app.subtitles.player.Media3SubtitlePlayerController
import com.beatraxus.app.subtitles.ui.SubtitleSettingsSection
import com.beatraxus.app.subtitles.viewmodel.SubtitleViewModel
import com.beatraxus.app.subtitles.viewmodel.SubtitleViewModelFactory
import com.beatraxus.app.ui.theme.BgDeep
import com.beatraxus.app.ui.transitions.ScreenTransitions
import com.beatraxus.app.viewmodel.PlayerViewModel
import com.beatraxus.app.ui.theme.appFontFamily
import com.beatraxus.app.features.LosslessCheckRunner
import com.beatraxus.app.features.ReportFormat
import com.beatraxus.app.features.reportFileName
import com.beatraxus.app.features.summarizeLosslessCheck
import com.beatraxus.app.ui.theme.Icon

private val PremiumAccent: Color get() = PremiumTeal
private val PrimaryCyan: Color get() = PremiumTeal
private val SecondaryCyan: Color get() = PremiumTealDeep
private val TextWhite: Color get() = ThemeTextSoft
private val SecondaryText: Color get() = ThemeTextDim
private val BgColor: Color get() = BgInk
private val CardSurface: Color get() = BgCard

/** Back-and-forth ramp 0..1..0 with the given period: what a linear Reverse-repeat animation produced. */
private fun pingPong(seconds: Float, period: Float, startAtOne: Boolean): Float {
    val p = ((seconds / period) % 2f + 2f) % 2f
    val v = if (p <= 1f) p else 2f - p
    return if (startAtOne) 1f - v else v
}

@Composable
fun AnimatedMeshBackground() {
    // Driven by the app-wide flow clock, not by a private infinite transition: the glow keeps drifting where it was when
    // you leave and come back, and the loop stops while the screen is sliding in / out (see rememberScreenSettled).
    var now by remember { mutableStateOf(com.beatraxus.app.ui.components.FluidFlowState.seconds()) }
    val settled = com.beatraxus.app.ui.components.rememberScreenSettled()
    LaunchedEffect(settled) {
        if (!settled) return@LaunchedEffect
        while (true) {
            androidx.compose.runtime.withFrameNanos { }
            now = com.beatraxus.app.ui.components.FluidFlowState.seconds()
        }
    }
    Canvas(modifier = Modifier.fillMaxSize()) {
        // Read in the draw phase: a frame redraws the canvas without recomposing anything.
        val t = now
        val x1 = pingPong(t, 12f, false)
        val y1 = pingPong(t, 15f, false)
        val x2 = pingPong(t, 18f, true)
        val y2 = pingPong(t, 11f, true)
        drawRect(Color(0xFF060608))

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(PremiumAccent.copy(alpha = 0.15f), Color.Transparent),
                center = Offset(size.width * x1, size.height * y1),
                radius = size.minDimension * 0.8f
            ),
            center = Offset(size.width * x1, size.height * y1),
            radius = size.minDimension * 0.8f,
            blendMode = BlendMode.Screen
        )

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF0066FF).copy(alpha = 0.1f), Color.Transparent),
                center = Offset(size.width * x2, size.height * y2),
                radius = size.minDimension * 0.7f
            ),
            center = Offset(size.width * x2, size.height * y2),
            radius = size.minDimension * 0.7f,
            blendMode = BlendMode.Screen
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    playerViewModel: PlayerViewModel,
    onBack: () -> Unit,
    onNavigateToDsp: () -> Unit,
    onNavigateToStreamingAddons: () -> Unit,
    onRequestGDriveAccount: () -> Unit
) {
    val uiState by playerViewModel.uiState.collectAsStateWithLifecycle()
    var showInfoPopup by remember { mutableStateOf(false) }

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

    val sectionStack = remember {
        mutableStateListOf<String>().apply {
            com.beatraxus.app.ui.components.SettingsDeepLink.consume()?.let { addAll(it) }
        }
    }
    val currentSection = sectionStack.lastOrNull()
    var recentSettings by remember { mutableStateOf(RecentSettings.load(context)) }
    // The stack as it was, so that only opening a page counts as using it, not coming back to it.
    var recordedDepth by remember { mutableStateOf(0) }
    LaunchedEffect(sectionStack.toList()) {
        if (sectionStack.size > recordedDepth) {
            currentSection?.let {
                val passedThrough = sectionStack.getOrNull(sectionStack.size - 2)
                recentSettings = RecentSettings.record(context, it, passedThrough)
            }
        }
        recordedDepth = sectionStack.size
    }
    val sectionScrollStates = remember { HashMap<String, androidx.compose.foundation.ScrollState>() }
    val previousStack = remember { mutableListOf<String>() }
    // A section that left the stack is forgotten, so opening it again starts at the top; the ones below keep theirs.
    LaunchedEffect(sectionStack.toList()) {
        previousStack.filter { it !in sectionStack }.forEach { sectionScrollStates.remove(it) }
        previousStack.clear()
        previousStack.addAll(sectionStack)
    }
    var editingValue by remember { mutableStateOf<EditingValue?>(null) }

    // Backups are always encrypted: the user picks a passphrase first, then the destination file.
    val backupScope = rememberCoroutineScope()
    var showExportPassphraseDialog by remember { mutableStateOf(false) }
    var exportPassphrase by remember { mutableStateOf<CharArray?>(null) }
    var pendingImportUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var importPassphraseWrong by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val passphrase = exportPassphrase
        exportPassphrase = null
        if (uri != null && passphrase != null) playerViewModel.exportSettings(uri, passphrase) else passphrase?.fill('\u0000')
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            backupScope.launch {
                if (playerViewModel.isBackupEncrypted(uri)) {
                    importPassphraseWrong = false
                    pendingImportUri = uri
                } else {
                    // Older, unencrypted backup: no passphrase to ask for.
                    playerViewModel.importSettings(uri, null)
                }
            }
        }
    }

    if (showExportPassphraseDialog) {
        BackupPassphraseDialog(
            title = "Encrypt backup",
            message = "Your backup holds account data (Last.fm, Telegram, cloud drives), so it is encrypted. " +
                "Choose a passphrase of at least ${com.beatraxus.app.repository.BackupCrypto.MIN_PASSPHRASE_LENGTH} characters. " +
                "There is no way to recover the backup without it.",
            confirmLabel = "EXPORT",
            requireConfirmation = true,
            errorText = null,
            onConfirm = { passphrase ->
                showExportPassphraseDialog = false
                exportPassphrase = passphrase
                exportLauncher.launch("beatraxus_backup.btxbak")
            },
            onDismiss = { showExportPassphraseDialog = false }
        )
    }

    pendingImportUri?.let { importUri ->
        BackupPassphraseDialog(
            title = "Encrypted backup",
            message = "Enter the passphrase you chose when you exported this backup.",
            confirmLabel = "IMPORT",
            requireConfirmation = false,
            errorText = if (importPassphraseWrong) "Wrong passphrase, or the file is damaged." else null,
            onConfirm = { passphrase ->
                importPassphraseWrong = false
                playerViewModel.importSettings(importUri, passphrase) { finished ->
                    if (finished) pendingImportUri = null else importPassphraseWrong = true
                }
            },
            onDismiss = { pendingImportUri = null }
        )
    }

    var lastBackClickTime by remember { mutableStateOf(0L) }
    BackHandler(enabled = sectionStack.isNotEmpty()) {
        val currentTime = System.currentTimeMillis()
        if (currentTime - lastBackClickTime < 500) return@BackHandler
        lastBackClickTime = currentTime

        sectionStack.removeAt(sectionStack.size - 1)
    }

    val settingsBlurEffect = remember(uiState.appearance.settingsBlurIntensity) {
        RenderEffectHelper.createBlurEffect(uiState.appearance.settingsBlurIntensity, uiState.appearance.settingsBlurIntensity)
    }

    val bgGradient = Brush.verticalGradient(listOf(BgInk, BgInkWarm))
    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedMeshBackground()

        val settingsMode = uiState.appearance.settingsBackgroundMode
        val settingsSolidIntensity = uiState.appearance.settingsSolidColorIntensity
        val settingsSolidDarkness = uiState.appearance.settingsSolidColorDarkness
        val settingsBlurDarkness = uiState.appearance.settingsBlurDarkness

        when (settingsMode) {
            NowPlayingBackgroundMode.BLACK -> {
                // Background is already dark from the gradient/bg
            }
            NowPlayingBackgroundMode.SOLID -> {
                if (uiState.currentSong?.albumArtUri != null) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(currentDominantColor.copy(alpha = settingsSolidIntensity))
                    )
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = settingsSolidDarkness))
                    )
                }
            }
            NowPlayingBackgroundMode.BLUR -> {
                if (uiState.currentSong?.albumArtUri != null) {
                    Box(Modifier.fillMaxSize()) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(uiState.currentSong?.albumArtUri)
                                .crossfade(true)
                                .apply {
                                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                                        transformations(FastBlurTransformation(uiState.appearance.settingsBlurIntensity))
                                    }
                                }
                                .build(),
                            contentDescription = null,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                        renderEffect = settingsBlurEffect
                                    }
                                    alpha = 0.1f
                                },
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop
                        )
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = settingsBlurDarkness))
                        )
                    }
                }
            }
        }

        Scaffold(
            // Only while scanning: a 0 dp blur still wraps the whole screen in an extra layer.
            modifier = if (uiState.isFullScanning) Modifier.blur(24.dp) else Modifier,
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.systemBars,
            topBar = {
                CenterAlignedTopAppBar(
                    modifier = Modifier.drawBehind {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                listOf(Color.Transparent, PremiumAccent.copy(alpha = 0.55f), Color.Transparent)
                            ),
                            topLeft = Offset(0f, size.height - 1.dp.toPx()),
                            size = androidx.compose.ui.geometry.Size(size.width, 1.dp.toPx())
                        )
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = BgInk.copy(0.55f),
                        scrolledContainerColor = BgInk.copy(0.8f)
                    ),
                    title = {
                        val displayTitle = if (currentSection != null && currentSection.contains(": ")) {
                            currentSection.substringAfter(": ")
                        } else {
                            currentSection ?: "SETTINGS"
                        }

                        Text(
                            text = displayTitle.uppercase(Locale.getDefault()),
                            color = TextWhite,
                            style = TextStyle(
                                fontFamily = appFontFamily,
                                fontWeight = FontWeight.Black,
                                fontSize = if (currentSection == null) 22.sp else 16.sp,
                                letterSpacing = 2.sp,
                                textAlign = TextAlign.Center
                            ),
                            modifier = Modifier.animateContentSize()
                        )
                    },
                    navigationIcon = {
                        val haptic = LocalHapticFeedback.current
                        IconButton(
                            onClick = guardedBack {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (sectionStack.isNotEmpty()) sectionStack.removeAt(sectionStack.size - 1) else onBack()
                            },
                            modifier = Modifier.padding(start = 12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .glassIconBackground(
                                        backgroundColor = Color.White.copy(alpha = 0.05f),
                                        shape = CircleShape,
                                        borderColor = Color.White.copy(alpha = 0.1f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowBack,
                                    "Back",
                                    tint = TextWhite,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    },
                    actions = {
                        if (currentSection == "About") {
                            // In-app logcat viewer (time-range filter), opened from the About screen's top-right corner.
                            val haptic = LocalHapticFeedback.current
                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    sectionStack.add("About: Logcat")
                                },
                                modifier = Modifier.padding(end = 12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .glassIconBackground(
                                            backgroundColor = Color.White.copy(alpha = 0.05f),
                                            shape = CircleShape,
                                            borderColor = Color.White.copy(alpha = 0.1f)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.Terminal,
                                        "Logcat",
                                        tint = TextWhite,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        } else {
                            Spacer(Modifier.width(60.dp))
                        }
                    }
                )
            }
        )
        { padding ->
            AnimatedContent(
                targetState = currentSection to sectionStack.size,
                modifier = Modifier.padding(padding),
                transitionSpec = {
                    // Same curve as the screen transitions. The sections are see-through, so they still fade; the old
                    // one leaves quickly so the two lists of text do not sit on top of each other.
                    val slide = tween<androidx.compose.ui.unit.IntOffset>(350, easing = ScreenTransitions.Easing)
                    val appear = fadeIn(tween(250))
                    val vanish = fadeOut(tween(150))
                    if (targetState.second > initialState.second) {
                        // Navigating deeper
                        (slideInHorizontally(slide) { it } + appear).togetherWith(
                            slideOutHorizontally(slide) { -it / 2 } + vanish)
                    } else {
                        // Navigating back
                        (slideInHorizontally(slide) { -it / 2 } + appear).togetherWith(
                            slideOutHorizontally(slide) { it } + vanish)
                    }.using(
                        SizeTransform(clip = false)
                    )
                },
                label = "settings_transition"
            ) { (section, _) ->
                // One scroll state per section, kept while the section is on the stack, so Back returns to the
                // spot you left instead of the top.
                val scrollState = sectionScrollStates.getOrPut(section ?: "") { androidx.compose.foundation.ScrollState(0) }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .imePadding()
                        .then(if (section != "Appearance: Home Screen Layout" && section != "Appearance: Lyrics") Modifier.verticalScroll(scrollState) else Modifier)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (section == null) {
                        if (recentSettings.isNotEmpty()) {
                            RecentSettingsChips(recentSettings) { recent ->
                                if (recent == RecentSettings.ADD_ONS) {
                                    recentSettings = RecentSettings.record(context, recent, null)
                                    onNavigateToStreamingAddons()
                                } else {
                                    sectionStack.add(recent)
                                }
                            }
                        }
                        SettingsGroupLabel("ENGINE & UI")
                        SettingMenuItem(
                            title = "Audio",
                            subtitle = "Output, Sample rates, USB Direct, Bit-Perfect, DVC, Limiter",
                            icon = Icons.Rounded.GraphicEq,
                            iconColor = Color(0xFF4CAF50),
                            onClick = { sectionStack.add("Audio") }
                        )
                        SettingMenuItem(
                            title = "Appearance",
                            subtitle = "Main Screen, Now Playing, Home Screen, Studio DSP colours",
                            icon = Icons.Rounded.Palette,
                            iconColor = Color(0xFF9C27B0),
                            onClick = { sectionStack.add("Appearance") }
                        )
                        SettingMenuItem(
                            title = "Replay Gain",
                            subtitle = "Normalize volume across tracks",
                            icon = Icons.AutoMirrored.Rounded.VolumeUp,
                            iconColor = Color(0xFF2196F3),
                            onClick = { sectionStack.add("Replay Gain") }
                        )
                        SettingsGroupLabel("LIBRARY & MEDIA")
                        SettingMenuItem(
                            title = "Library",
                            subtitle = "Manage music folders and scanning",
                            icon = Icons.Rounded.AudioFile,
                            iconColor = Color(0xFFE91E63),
                            onClick = { sectionStack.add("Library") }
                        )
                        SettingMenuItem(
                            title = "Video Settings",
                            subtitle = "Subtitles, Gestures & Controls, Playback & Audio",
                            icon = Icons.Rounded.Movie,
                            iconColor = Color(0xFFFF9800),
                            onClick = { sectionStack.add("Video Settings") }
                        )
                        SettingsGroupLabel("CONNECTED SERVICES")
                        SettingMenuItem(
                            title = "Cloud Account",
                            subtitle = "Cloud, Telegram and Metadata Sync",
                            icon = Icons.Rounded.Cloud,
                            iconColor = Color(0xFF1A73E8),
                            onClick = { sectionStack.add("Cloud") }
                        )
                        SettingMenuItem(
                            title = "Last.fm",
                            subtitle = "Scrobble your music and sync data",
                            icon = Icons.Rounded.MusicNote,
                            iconColor = Color(0xFFD32F2F),
                            onClick = { sectionStack.add("Last.fm") }
                        )
                        SettingMenuItem(
                            title = "Add-ons",
                            subtitle = "Manage your streaming plugins",
                            icon = Icons.Rounded.AddLink,
                            iconColor = PremiumTeal,
                            onClick = {
                                recentSettings = RecentSettings.record(context, RecentSettings.ADD_ONS, null)
                                onNavigateToStreamingAddons()
                            }
                        )
                        SettingsGroupLabel("SYSTEM")
                        SettingMenuItem(
                            title = "Backup & Restore",
                            subtitle = "Export/Import settings and assign to devices",
                            icon = Icons.Rounded.Backup,
                            iconColor = Color(0xFF4CAF50),
                            onClick = { sectionStack.add("Backup & Restore") }
                        )
                        SettingMenuItem(
                            title = "About",
                            subtitle = "App version and information",
                            icon = Icons.Rounded.Info,
                            iconColor = Color(0xFF9C27B0),
                            onClick = { sectionStack.add("About") }
                        )
                    } else {
                        when (section) {
                            "Audio" -> AudioContent(uiState, playerViewModel, onEditValue = { editingValue = it })
                            "Appearance" -> AppearanceContent(uiState, sectionStack)
                            "Appearance: Themes" -> Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                SettingMenuItem(
                                    title = "Overall Icon Style",
                                    subtitle = (com.beatraxus.app.ui.components.overallIconStyle(uiState.appearance)?.label ?: "Mixed") +
                                        " · One icon set for the whole app",
                                    icon = Icons.Rounded.Category,
                                    iconColor = PrimaryCyan,
                                    onClick = { sectionStack.add("Appearance: Overall Icon Style") }
                                )
                                ThemesContent(uiState.appearance)
                            }
                            "Appearance: Main Interface" -> MainScreenAppearanceContent(uiState, playerViewModel, sectionStack)
                            "Appearance: Now Playing Interface" -> NowPlayingAppearanceContent(uiState, playerViewModel, sectionStack)
                            "Appearance: Seekbar Settings" -> SeekbarSettingsContent(uiState, playerViewModel)
                            "Appearance: Home Interface" -> HomeScreenAppearanceContent(uiState, playerViewModel, sectionStack)
                            "Appearance: Home Screen Layout" -> HomeScreenLayoutContent(uiState, playerViewModel)
                            "Appearance: Settings Interface" -> SettingsScreenAppearanceContent(uiState, playerViewModel, sectionStack)
                            "Appearance: Toggle Style" -> ToggleStyleSection(
                                selected = uiState.appearance.toggleStyle,
                                onSelect = { playerViewModel.setToggleStyle(it) }
                            )
                            "Appearance: Slider Style" -> SliderStyleSection(
                                selected = uiState.appearance.sliderStyle,
                                onSelect = { playerViewModel.setSliderStyle(it) }
                            )
                            "Appearance: Dual Colour Palette" -> DspPaletteContent(uiState, playerViewModel,
                                onOpenIconStyle = { sectionStack.add("Appearance: Studio DSP Icon Style") })
                            "Appearance: Surround Screen" -> SurroundAppearanceContent(uiState, playerViewModel)
                            "Appearance: Fonts" -> FontsAppearanceContent(uiState, playerViewModel)
                            "Appearance: Refresh Rate" -> RefreshRateAppearanceContent()
                            "Appearance: Lyric Style" -> LyricsSubtitleContent(uiState, playerViewModel)
                            "Appearance: Album Art Animation" -> AlbumArtAnimationSection(
                                selected = uiState.appearance.albumArtTransform,
                                onSelect = { playerViewModel.setAlbumArtTransform(it) }
                            )
                            "Appearance: Quality Badge Style" -> QualityBadgeStyleSection(
                                selected = uiState.appearance.qualityBadgeStyle,
                                onSelect = { playerViewModel.setQualityBadgeStyle(it) }
                            )
                            "Appearance: Overall Icon Style" -> com.beatraxus.app.ui.components.OverallIconStyleSection(
                                selected = com.beatraxus.app.ui.components.overallIconStyle(uiState.appearance),
                                onSelect = { playerViewModel.setIconStyleWholeApp(it) }
                            )
                            "Appearance: Main Icon Style" -> com.beatraxus.app.ui.components.IconStyleSection(
                                screenName = "Main",
                                scope = com.beatraxus.app.model.IconScope.MAIN,
                                selected = uiState.appearance.mainIconStyle,
                                onSelect = { playerViewModel.setIconStyle(com.beatraxus.app.model.IconScope.MAIN, it) },
                                onApplyToAll = { playerViewModel.setIconStyleEverywhere(it) }
                            )
                            "Appearance: Home Icon Style" -> com.beatraxus.app.ui.components.IconStyleSection(
                                screenName = "Home",
                                scope = com.beatraxus.app.model.IconScope.HOME,
                                selected = uiState.appearance.homeIconStyle,
                                onSelect = { playerViewModel.setIconStyle(com.beatraxus.app.model.IconScope.HOME, it) },
                                onApplyToAll = { playerViewModel.setIconStyleEverywhere(it) }
                            )
                            "Appearance: Settings Icon Style" -> com.beatraxus.app.ui.components.IconStyleSection(
                                screenName = "Settings",
                                scope = com.beatraxus.app.model.IconScope.SETTINGS,
                                selected = uiState.appearance.settingsIconStyle,
                                onSelect = { playerViewModel.setIconStyle(com.beatraxus.app.model.IconScope.SETTINGS, it) },
                                onApplyToAll = { playerViewModel.setIconStyleEverywhere(it) }
                            )
                            "Appearance: Studio DSP Icon Style" -> com.beatraxus.app.ui.components.IconStyleSection(
                                screenName = "Studio DSP (including Surround)",
                                scope = com.beatraxus.app.model.IconScope.DSP,
                                selected = uiState.appearance.dspIconStyle,
                                onSelect = { playerViewModel.setIconStyle(com.beatraxus.app.model.IconScope.DSP, it) },
                                onApplyToAll = { playerViewModel.setIconStyleEverywhere(it) }
                            )
                            "Appearance: Icon Style" -> com.beatraxus.app.ui.components.IconStyleSection(
                                screenName = "Now Playing",
                                scope = com.beatraxus.app.model.IconScope.NOW_PLAYING,
                                selected = uiState.appearance.nowPlayingIconStyle,
                                onSelect = { playerViewModel.setIconStyle(com.beatraxus.app.model.IconScope.NOW_PLAYING, it) },
                                onApplyToAll = { playerViewModel.setIconStyleEverywhere(it) }
                            )
                            "Appearance: Lyrics" -> LyricsDatabaseContent(uiState, playerViewModel)
                            "Replay Gain" -> ReplayGainContent(uiState, playerViewModel, onEditValue = { editingValue = it })
                            "Library" -> LibraryContent(uiState, playerViewModel, onShowInfo = { showInfoPopup = true })
                            "Video Settings" -> com.beatraxus.app.ui.theme.ProvideIconStyle(uiState.appearance.videoIconStyle) { VideoSettingsContent(sectionStack, uiState.appearance.videoIconStyle) }
                            VIDEO_SETTINGS_SUBTITLES -> com.beatraxus.app.ui.theme.ProvideIconStyle(uiState.appearance.videoIconStyle) { VideoSubtitlesSettingsContent() }
                            VIDEO_SETTINGS_GESTURES -> com.beatraxus.app.ui.theme.ProvideIconStyle(uiState.appearance.videoIconStyle) { VideoGesturesSettingsContent() }
                            VIDEO_SETTINGS_PLAYBACK -> com.beatraxus.app.ui.theme.ProvideIconStyle(uiState.appearance.videoIconStyle) { VideoPlaybackSettingsContent() }
                            VIDEO_SETTINGS_ICON_STYLE -> com.beatraxus.app.ui.theme.ProvideIconStyle(uiState.appearance.videoIconStyle) { com.beatraxus.app.ui.components.IconStyleSection(
                                screenName = "Video",
                                scope = com.beatraxus.app.model.IconScope.VIDEO,
                                selected = uiState.appearance.videoIconStyle,
                                onSelect = { playerViewModel.setIconStyle(com.beatraxus.app.model.IconScope.VIDEO, it) }
                            ) }
                            "Cloud" -> CloudContent(
                                uiState,
                                playerViewModel,
                                onRequestGDriveAccount = onRequestGDriveAccount,
                                onNavigateToGDriveSettings = { sectionStack.add("GDrive Settings") },
                                onNavigateToTelegramCloud = { sectionStack.add("Telegram Channels") },
                                onNavigateToDropboxSettings = { sectionStack.add("Dropbox Settings") },
                                onNavigateToBoxSettings = { sectionStack.add("Box Settings") },
                                onNavigateToNextcloudSettings = { sectionStack.add("Nextcloud Settings") }
                            )
                            "Telegram Channels" -> TelegramCloudContent(
                                uiState,
                                playerViewModel,
                                onNavigateToTelegramSettings = { sectionStack.add("Telegram Settings") }
                            )
                            "GDrive Settings" -> MetadataSyncContent(uiState, playerViewModel, provider = com.beatraxus.app.model.CloudProvider.GDRIVE)
                            "Telegram Settings" -> MetadataSyncContent(uiState, playerViewModel, provider = com.beatraxus.app.model.CloudProvider.TELEGRAM)
                            "Dropbox Settings" -> MetadataSyncContent(uiState, playerViewModel, provider = com.beatraxus.app.model.CloudProvider.DROPBOX)
                            "Box Settings" -> MetadataSyncContent(uiState, playerViewModel, provider = com.beatraxus.app.model.CloudProvider.BOX)
                            "Nextcloud Settings" -> MetadataSyncContent(uiState, playerViewModel, provider = com.beatraxus.app.model.CloudProvider.NEXTCLOUD)
                            "Last.fm" -> LastFmContent(uiState, playerViewModel)
                            "About" -> AboutContent()
                            "About: Logcat" -> LogcatContent()
                            "Backup & Restore" -> BackupRestoreContent(
                                playerViewModel = playerViewModel,
                                onExport = { showExportPassphraseDialog = true },
                                onImport = { importLauncher.launch("*/*") }
                            )
                        }
                    }
                }
            }
        }

        if (uiState.isFullScanning) {
            FullScanPopup(
                progress = uiState.scanProgress,
                count = uiState.scanCount,
                albums = uiState.albumCount,
                artists = uiState.artistCount,
                onDismiss = { playerViewModel.cancelScan() }
            )
        }

        if (showInfoPopup) {
            Dialog(
                onDismissRequest = { showInfoPopup = false },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(0.6f)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.85f)
                            .shadow(
                                elevation = 32.dp,
                                shape = RoundedCornerShape(BxRadius.Lg),
                                ambientColor = PremiumAccent.copy(0.2f),
                                spotColor = PremiumAccent.copy(0.25f)
                            )
                            .clip(RoundedCornerShape(BxRadius.Lg))
                            .background(
                                Brush.verticalGradient(
                                    listOf(bgTone(0xFF141E30), bgTone(0xFF0C1018))
                                )
                            )
                            .border(
                                1.dp,
                                Brush.verticalGradient(
                                    listOf(PremiumAccent.copy(0.35f), Color.White.copy(0.05f))
                                ),
                                RoundedCornerShape(BxRadius.Lg)
                            )
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .shadow(12.dp, CircleShape, ambientColor = PremiumAccent.copy(0.3f), spotColor = PremiumAccent.copy(0.3f))
                                    .clip(CircleShape)
                                    .background(Brush.radialGradient(listOf(PremiumAccent.copy(0.22f), Color.Transparent))),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = PremiumAccent,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            Text(
                                "Original Quality Art",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.2.sp
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "If you enable this, the app will store high-resolution album art which increases storage usage.",
                                color = Color.White.copy(0.65f),
                                fontSize = 12.sp,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                lineHeight = 18.sp
                            )
                            Spacer(Modifier.height(20.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(BxRadius.Sm))
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(PremiumAccent.copy(0.9f), Color(0xFF0066FF).copy(0.85f))
                                        )
                                    )
                                    .clickable { showInfoPopup = false }
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Got it", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }

        editingValue?.let { ev ->
            ValueEditDialog(
                initialValue = ev.value,
                range = ev.range,
                label = ev.label,
                onDismiss = { editingValue = null },
                onConfirm = ev.onConfirm
            )
        }
    }
}


data class EditingValue(
    val label: String,
    val value: Float,
    val range: ClosedFloatingPointRange<Float>,
    val onConfirm: (Float) -> Unit
)

@Composable
private fun ValueEditDialog(
    initialValue: Float,
    range: ClosedFloatingPointRange<Float>,
    label: String,
    onDismiss: () -> Unit,
    onConfirm: (Float) -> Unit
) {
    var textValue by remember { mutableStateOf("%.1f".format(initialValue)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = bgTone(0xFF1A1A24),
        titleContentColor = Color.White,
        textContentColor = Color.White,
        title = { Text("Edit $label", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Enter value (${range.start} to ${range.endInclusive})", fontSize = 12.sp, color = Color.White.copy(0.6f))
                OutlinedTextField(
                    value = textValue,
                    onValueChange = { textValue = it },
                    keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        textValue.replace(",", ".").toFloatOrNull()?.let { onConfirm(it.coerceIn(range)) }
                        onDismiss()
                    }),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PremiumAccent,
                        unfocusedBorderColor = Color.White.copy(0.1f),
                        cursorColor = PremiumAccent,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    )
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    textValue.replace(",", ".").toFloatOrNull()?.let { onConfirm(it.coerceIn(range)) }
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = PremiumAccent, contentColor = Color.Black)
            ) { Text("SET VALUE", color = Color.Black) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("CANCEL", color = Color.White.copy(0.6f)) }
        }
    )
}

@Composable
fun AppearanceContent(uiState: PlayerUiState, sectionStack: SnapshotStateList<String>) {
    val appearance = uiState.appearance
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SettingMenuItem(
            title = "Themes",
            subtitle = appearance.activeTheme?.let { "Theme: ${it.name}" } ?: "Browse, install, import and share themes",
            icon = Icons.Rounded.AutoAwesome,
            iconColor = PrimaryCyan,
            onClick = { sectionStack.add("Appearance: Themes") }
        )
        SettingMenuItem(
            title = "Main Interface",
            subtitle = appearance.themeSubtitle("Settings for the main app container", ThemeArea.MAIN, ThemeArea.MINI_PLAYER),
            icon = Icons.Rounded.Smartphone,
            iconColor = PrimaryCyan,
            onClick = { sectionStack.add("Appearance: Main Interface") }
        )
        SettingMenuItem(
            title = "Now Playing Interface",
            subtitle = appearance.themeSubtitle("Customize the player interface and shortcuts", ThemeArea.NOW_PLAYING),
            icon = Icons.Rounded.PlayCircle,
            iconColor = PrimaryCyan,
            onClick = { sectionStack.add("Appearance: Now Playing Interface") }
        )
        SettingMenuItem(
            title = "Home Interface",
            subtitle = appearance.themeSubtitle("Customize visible categories on the home interface", ThemeArea.HOME),
            icon = Icons.Rounded.Dashboard,
            iconColor = PrimaryCyan,
            onClick = { sectionStack.add("Appearance: Home Interface") }
        )
        SettingMenuItem(
            title = "Settings Interface",
            subtitle = appearance.themeSubtitle("Customize background for the settings interface", ThemeArea.SETTINGS),
            icon = Icons.Rounded.Palette,
            iconColor = PrimaryCyan,
            onClick = { sectionStack.add("Appearance: Settings Interface") }
        )
        SettingMenuItem(
            title = "Studio DSP Interface",
            subtitle = appearance.themeSubtitle("Dual Colour Palette", ThemeArea.DSP),
            icon = Icons.Rounded.ColorLens,
            iconColor = PrimaryCyan,
            onClick = { sectionStack.add("Appearance: Dual Colour Palette") }
        )
        SettingMenuItem(
            title = "Surround Screen",
            subtitle = "Stage theme, speaker colours, beams, visualizer",
            icon = Icons.Rounded.SurroundSound,
            iconColor = PrimaryCyan,
            onClick = { sectionStack.add("Appearance: Surround Screen") }
        )
        SettingMenuItem(
            title = "Fonts",
            subtitle = appearance.themeSubtitle(
                "Customize app typography (${FontRepository.getFontItem(uiState.appearance.selectedFontId).name})",
                ThemeArea.FONT
            ),
            icon = Icons.Rounded.FontDownload,
            iconColor = PrimaryCyan,
            onClick = { sectionStack.add("Appearance: Fonts") }
        )
        val selectedRate by RefreshRateManager.selected.collectAsStateWithLifecycle()
        SettingMenuItem(
            title = "Refresh Rate",
            subtitle = if (selectedRate == RefreshRateManager.AUTO) "Auto (highest your screen supports)" else "$selectedRate Hz",
            icon = Icons.Rounded.Speed,
            iconColor = PrimaryCyan,
            onClick = { sectionStack.add("Appearance: Refresh Rate") }
        )
    }
}

/** Settings > Appearance > Refresh Rate: Auto (the panel's highest rate) or a fixed 60 / 90 / 120 / 144 Hz. */
@Composable
fun RefreshRateAppearanceContent() {
    val context = LocalContext.current
    val manager = RefreshRateManager
    val selected by manager.selected.collectAsStateWithLifecycle()
    val supported = remember { manager.supportedRates(context) }
    val peak = supported.max()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "Screen refresh rate used by the whole app. Auto detects the highest rate your screen supports ($peak Hz) and keeps the app on it. " +
                "Rates your screen does not have are greyed out.",
            color = SecondaryText,
            fontSize = 13.sp,
            lineHeight = 18.sp
        )
        val options = listOf(RefreshRateManager.AUTO) + RefreshRateManager.FIXED_OPTIONS
        options.forEach { hz ->
            val isAuto = hz == RefreshRateManager.AUTO
            // A fixed rate counts as available when the panel has a mode within 1 Hz of it.
            val available = isAuto || supported.any { kotlin.math.abs(it - hz) <= 1 }
            val isSelected = selected == hz
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(selected = isSelected, enabled = available, role = Role.RadioButton) { manager.set(context, hz) },
                shape = RoundedCornerShape(BxRadius.Lg),
                color = if (isSelected) PrimaryCyan.copy(alpha = 0.16f) else bgTone(0xFF111216).copy(alpha = 0.70f),
                border = BorderStroke(0.8.dp, if (isSelected) PrimaryCyan else Color.White.copy(alpha = 0.10f))
            ) {
                Row(
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .graphicsLayer(alpha = if (available) 1f else 0.4f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    RadioButton(selected = isSelected, onClick = null, enabled = available)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (isAuto) "Auto" else "$hz Hz",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        Text(
                            when {
                                isAuto -> "Default. Uses $peak Hz on this screen"
                                !available -> "Not supported by this screen"
                                else -> "Fixed at $hz Hz"
                            },
                            color = SecondaryText,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FontsAppearanceContent(uiState: PlayerUiState, playerViewModel: PlayerViewModel) {
    val selectedFontId = uiState.appearance.selectedFontId
    val currentFontItem = remember(selectedFontId) { FontRepository.getFontItem(selectedFontId) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    val context = LocalContext.current
    var offlineNotice by remember {
        mutableStateOf(!com.beatraxus.app.util.NetworkUtils.isOnline(context) && FontStore.hasMissing)
    }
    LaunchedEffect(Unit) { FontStore.retryFailed() }
    com.beatraxus.app.ui.components.NetworkNoticeBar(
        visible = offlineNotice || FontStore.hasFailures,
        onRetry = {
            offlineNotice = !com.beatraxus.app.util.NetworkUtils.isOnline(context)
            FontStore.retryFailed()
            FontStore.request(selectedFontId)
        },
        onDismiss = { offlineNotice = false; FontStore.dismissFailures() }
    )

    val categories = remember {
        listOf("All", "System", "Sans-Serif", "Display", "Serif", "Handwritten", "Monospace", "Retro")
    }

    val filteredFonts = remember(searchQuery, selectedCategory) {
        FontRepository.availableFonts.filter { font ->
            val matchesCategory = when (selectedCategory) {
                "All" -> true
                "System" -> font.category == "System"
                "Sans-Serif" -> font.category == "Sans-Serif"
                "Display" -> font.category == "Display"
                "Serif" -> font.category == "Serif"
                "Handwritten" -> font.category == "Handwritten"
                "Monospace" -> font.category == "Monospace"
                "Retro" -> font.category == "Retro"
                else -> true
            }
            val matchesQuery = searchQuery.isBlank() ||
                    font.name.contains(searchQuery, ignoreCase = true) ||
                    font.category.contains(searchQuery, ignoreCase = true) ||
                    font.description.contains(searchQuery, ignoreCase = true)

            matchesCategory && matchesQuery
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Active Font Preview Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(BxRadius.Lg))
                .background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        listOf(bgTone(0xFF1E1E2C), bgTone(0xFF14141F))
                    )
                )
                .border(
                    1.dp,
                    androidx.compose.ui.graphics.Brush.horizontalGradient(
                        listOf(PrimaryCyan.copy(alpha = 0.5f), PremiumAccent.copy(alpha = 0.3f))
                    ),
                    RoundedCornerShape(BxRadius.Lg)
                )
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "ACTIVE FONT STYLE",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryCyan,
                            letterSpacing = 1.sp
                        )
                        Text(
                            text = currentFontItem.name,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            fontFamily = currentFontItem.fontFamily
                        )
                    }

                    if (selectedFontId != "system") {
                        TextButton(
                            onClick = { playerViewModel.setSelectedFontId("system") },
                            colors = ButtonDefaults.textButtonColors(contentColor = PremiumAccent)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Reset", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Reset Default", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

                // Live Preview box
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(BxRadius.Sm))
                        .background(Color.Black.copy(alpha = 0.3f))
                        .padding(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "The quick brown fox jumps over the lazy dog",
                            fontSize = 15.sp,
                            color = Color.White,
                            fontFamily = currentFontItem.fontFamily
                        )
                        Text(
                            text = "0123456789 • Beatraxus High-Res Audio Player",
                            fontSize = 13.sp,
                            color = Color.White.copy(alpha = 0.7f),
                            fontFamily = currentFontItem.fontFamily
                        )
                    }
                }
            }
        }

        // Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search 57 fonts...", color = Color.White.copy(0.4f), fontSize = 14.sp) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = PrimaryCyan) },
            trailingIcon = if (searchQuery.isNotEmpty()) {
                {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Rounded.Clear, contentDescription = "Clear", tint = Color.White.copy(0.6f))
                    }
                }
            } else null,
            singleLine = true,
            shape = RoundedCornerShape(BxRadius.Md),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = PrimaryCyan,
                unfocusedBorderColor = Color.White.copy(0.12f),
                focusedContainerColor = bgTone(0xFF14141F),
                unfocusedContainerColor = bgTone(0xFF14141F),
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                cursorColor = PrimaryCyan
            )
        )

        // Category Filter Chips
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            categories.forEach { cat ->
                val isCatSelected = selectedCategory == cat
                FilterChip(
                    selected = isCatSelected,
                    onClick = { selectedCategory = cat },
                    label = {
                        Text(
                            text = if (cat == "All") "All (${FontRepository.availableFonts.size})" else cat,
                            fontSize = 12.sp,
                            fontWeight = if (isCatSelected) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PrimaryCyan.copy(alpha = 0.25f),
                        selectedLabelColor = PrimaryCyan,
                        containerColor = bgTone(0xFF1A1A26),
                        labelColor = Color.White.copy(0.7f)
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isCatSelected,
                        borderColor = Color.White.copy(0.1f),
                        selectedBorderColor = PrimaryCyan
                    ),
                    shape = RoundedCornerShape(BxRadius.Sm)
                )
            }
        }

        Text(
            text = "AVAILABLE FONTS (${filteredFonts.size})",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White.copy(0.5f),
            letterSpacing = 0.8.sp
        )

        // Font Cards List
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            filteredFonts.forEach { fontItem ->
                val isSelected = fontItem.id == selectedFontId

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(BxRadius.Md))
                        .background(
                            if (isSelected) PrimaryCyan.copy(alpha = 0.12f) else bgTone(0xFF161622)
                        )
                        .border(
                            1.dp,
                            if (isSelected) PrimaryCyan else Color.White.copy(alpha = 0.08f),
                            RoundedCornerShape(BxRadius.Md)
                        )
                        .clickable {
                            playerViewModel.setSelectedFontId(fontItem.id)
                            FontStore.request(fontItem.id) // also retries a failed download
                        }
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Radio / Check Indicator
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) PrimaryCyan else Color.White.copy(0.1f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = Color.Black,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = fontItem.name,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) PrimaryCyan else Color.White,
                                    fontFamily = fontItem.fontFamily
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color.White.copy(0.08f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = fontItem.category,
                                        fontSize = 10.sp,
                                        color = Color.White.copy(0.6f)
                                    )
                                }
                            }

                            Text(
                                text = fontItem.description,
                                fontSize = 12.sp,
                                color = Color.White.copy(0.5f)
                            )

                            // Live preview of this font
                            Text(
                                text = when {
                                    fontItem.isBuiltIn || fontItem.id == "system" || FontStore.family(fontItem.id) != null ->
                                        "Aa Bb Cc 123 • Beatraxus Music"
                                    FontStore.status(fontItem.id) == FontStore.Status.DOWNLOADING -> "Downloading…"
                                    FontStore.status(fontItem.id) == FontStore.Status.FAILED -> "Download failed, tap to retry"
                                    else -> "Tap to download"
                                },
                                fontSize = 14.sp,
                                color = Color.White.copy(0.85f),
                                fontFamily = fontItem.fontFamily,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}


@Composable
fun MainScreenAppearanceContent(uiState: PlayerUiState, playerViewModel: PlayerViewModel, sectionStack: SnapshotStateList<String>) {
    val isClassic = com.beatraxus.app.utils.DeviceUtils.isClassicDevice()
    val appearance = uiState.appearance

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        val isMainDefault = when (appearance.mainBackgroundMode) {
            NowPlayingBackgroundMode.BLACK -> true
            NowPlayingBackgroundMode.SOLID -> appearance.mainSolidColorIntensity == 0.6f && appearance.mainSolidColorDarkness == 0.4f
            NowPlayingBackgroundMode.BLUR -> appearance.mainBlurIntensity == 120f && appearance.mainBlurDarkness == 0.5f
        }

        BackgroundSettingsSection(
            title = "Background",
            subtitle = "Customize the main screen background style",
            backgroundMode = appearance.mainBackgroundMode,
            solidIntensity = appearance.mainSolidColorIntensity,
            solidDarkness = appearance.mainSolidColorDarkness,
            blurIntensity = appearance.mainBlurIntensity,
            blurDarkness = appearance.mainBlurDarkness,
            isDefault = isMainDefault,
            onModeChange = { playerViewModel.setMainBackgroundMode(it) },
            onSolidIntensityChange = { playerViewModel.setMainSolidColorIntensity(it) },
            onSolidDarknessChange = { playerViewModel.setMainSolidColorDarkness(it) },
            onBlurIntensityChange = { playerViewModel.setMainBlurIntensity(it) },
            onBlurDarknessChange = { playerViewModel.setMainBlurDarkness(it) },
            onReset = { playerViewModel.resetMainBackground() }
        )

        HorizontalDivider(color = Color.White.copy(0.05f))

        SettingMenuItem(
            title = "Icon Style",
            subtitle = appearance.mainIconStyle.label + " · Look of every icon on the Main screen",
            icon = Icons.Rounded.Palette,
            iconColor = PrimaryCyan,
            onClick = { sectionStack.add("Appearance: Main Icon Style") }
        )

        HorizontalDivider(color = Color.White.copy(0.05f))

        val isMiniDefault = when (appearance.miniPlayerBackgroundMode) {
            NowPlayingBackgroundMode.BLACK -> true
            NowPlayingBackgroundMode.SOLID -> appearance.miniPlayerSolidColorIntensity == 0.6f && appearance.miniPlayerSolidColorDarkness == 0.4f
            NowPlayingBackgroundMode.BLUR -> appearance.miniPlayerBlurIntensity == 70f && appearance.miniPlayerBlurDarkness == 0.5f
        }

        BackgroundSettingsSection(
            title = "Mini Player Background",
            subtitle = "Customize the background style for the mini player",
            backgroundMode = appearance.miniPlayerBackgroundMode,
            solidIntensity = appearance.miniPlayerSolidColorIntensity,
            solidDarkness = appearance.miniPlayerSolidColorDarkness,
            blurIntensity = appearance.miniPlayerBlurIntensity,
            blurDarkness = appearance.miniPlayerBlurDarkness,
            isDefault = isMiniDefault,
            onModeChange = { playerViewModel.setMiniPlayerBackgroundMode(it) },
            onSolidIntensityChange = { playerViewModel.setMiniPlayerSolidColorIntensity(it) },
            onSolidDarknessChange = { playerViewModel.setMiniPlayerSolidColorDarkness(it) },
            onBlurIntensityChange = { playerViewModel.setMiniPlayerBlurIntensity(it) },
            onBlurDarknessChange = { playerViewModel.setMiniPlayerBlurDarkness(it) },
            onReset = { playerViewModel.resetMiniPlayerBackground() }
        )

        HorizontalDivider(color = Color.White.copy(0.05f))

        MiniPlayerLayoutSection(appearance = appearance, playerViewModel = playerViewModel)
    }
}

@Composable
private fun MiniPlayerLayoutSection(
    appearance: com.beatraxus.app.model.AppearanceConfig,
    playerViewModel: PlayerViewModel
) {
    val isPill = appearance.miniPlayerStyle == com.beatraxus.app.model.MiniPlayerStyle.PILL

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Mini Player Layout", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "Style and size of the now playing bar",
                color = Color.White.copy(0.5f),
                fontSize = 11.sp
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
        ) {
            com.beatraxus.app.model.MiniPlayerStyle.entries.forEach { style ->
                FilterChip(
                    selected = appearance.miniPlayerStyle == style,
                    onClick = { playerViewModel.setMiniPlayerStyle(style) },
                    label = { Text(if (style == com.beatraxus.app.model.MiniPlayerStyle.PILL) "Pill" else "Classic") }
                )
            }
        }

        MiniPlayerToggleRow(
            title = "Auto-hide in audio mode",
            subtitle = "Tuck the bar to the screen edge; tap the arrow to show it",
            checked = appearance.miniPlayerAutoHideAudio,
            onCheckedChange = { playerViewModel.setMiniPlayerAutoHideAudio(it) }
        )
        MiniPlayerToggleRow(
            title = "Auto-hide in video mode",
            subtitle = "Tuck the bar to the screen edge; tap the arrow to show it",
            checked = appearance.miniPlayerAutoHideVideo,
            onCheckedChange = { playerViewModel.setMiniPlayerAutoHideVideo(it) }
        )

        if (appearance.miniPlayerAutoHideAudio || appearance.miniPlayerAutoHideVideo) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Arrow location", color = Color.White.copy(0.85f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text("Screen edge where the bar hides", color = Color.White.copy(0.5f), fontSize = 11.sp)
                }
                listOf(false to "Left", true to "Right").forEach { (onRight, label) ->
                    FilterChip(
                        selected = appearance.miniPlayerArrowOnRight == onRight,
                        onClick = { playerViewModel.setMiniPlayerArrowOnRight(onRight) },
                        label = { Text(label) }
                    )
                }
            }
        }

        if (isPill) {
            AppearanceSliderRow(
                title = "Height",
                value = appearance.miniPlayerHeight,
                range = 56f..120f,
                defaultValue = 64f,
                onValueChange = { playerViewModel.setMiniPlayerHeight(it) }
            )
            AppearanceSliderRow(
                title = "Corner Radius",
                value = appearance.miniPlayerCornerRadius,
                range = 8f..60f,
                defaultValue = 36f,
                onValueChange = { playerViewModel.setMiniPlayerCornerRadius(it) }
            )
            AppearanceSliderRow(
                title = "Album Art Corner Radius",
                value = appearance.miniPlayerArtCornerRadius,
                range = 0f..40f,
                defaultValue = 18f,
                onValueChange = { playerViewModel.setMiniPlayerArtCornerRadius(it) }
            )
            MiniPlayerToggleRow(
                title = "Progress ring",
                subtitle = "Show playback progress around the play button",
                checked = appearance.miniPlayerShowProgressRing,
                onCheckedChange = { playerViewModel.setMiniPlayerShowProgressRing(it) }
            )
            MiniPlayerToggleRow(
                title = "Show time",
                subtitle = "Elapsed / total time under the artist",
                checked = appearance.miniPlayerShowTime,
                onCheckedChange = { playerViewModel.setMiniPlayerShowTime(it) }
            )
            MiniPlayerToggleRow(
                title = "Tint from album art",
                subtitle = "Time text and progress ring use the album colour",
                checked = appearance.miniPlayerTintFromArt,
                onCheckedChange = { playerViewModel.setMiniPlayerTintFromArt(it) }
            )
            DefaultLookButton(
                text = "Default layout",
                onClick = { playerViewModel.resetMiniPlayerLayout() }
            )
        }
    }
}

/**
 * Full-width "back to default" button. Same look as the Surround page's reset button:
 * soft white fill, thin white outline, rounded 16dp, bold 13sp text.
 */
@Composable
private fun DefaultLookButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(BxRadius.Md))
            .background(Color.White.copy(0.05f))
            .border(1.dp, Color.White.copy(0.12f), RoundedCornerShape(BxRadius.Md))
            .clickable(onClick = onClick)
            .padding(vertical = 13.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Color.White.copy(0.8f), fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun MiniPlayerToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White.copy(0.85f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = Color.White.copy(0.5f), fontSize = 11.sp)
        }
        Spacer(Modifier.width(12.dp))
        PremiumSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

internal fun qualityBadgeStyleLabel(style: com.beatraxus.app.model.QualityBadgeStyle): String = when (style) {
    com.beatraxus.app.model.QualityBadgeStyle.NONE -> "None"
    com.beatraxus.app.model.QualityBadgeStyle.GOLDEN_SHIMMER -> "Golden Shimmer"
    com.beatraxus.app.model.QualityBadgeStyle.MINIMAL_OUTLINE -> "Minimal Outline"
    com.beatraxus.app.model.QualityBadgeStyle.GLASSMORPHIC -> "Glassmorphic"
    com.beatraxus.app.model.QualityBadgeStyle.NEON_PULSE -> "Neon Pulse"
}

internal fun albumArtTransformLabel(t: AlbumArtTransform) = when (t) {
    AlbumArtTransform.NONE -> "None"
    AlbumArtTransform.SOFT_FADE -> "Soft fade"
    AlbumArtTransform.SLIDE -> "Slide"
    AlbumArtTransform.DEPTH -> "Depth"
    AlbumArtTransform.POP -> "Pop"
    AlbumArtTransform.CUBE -> "3D Cube"
    AlbumArtTransform.FLIP -> "Card flip"
    AlbumArtTransform.FLIP_UP -> "Flip up"
    AlbumArtTransform.SPIN -> "Spin"
    AlbumArtTransform.CARD_STACK -> "Card toss"
    AlbumArtTransform.DOOR -> "Open door"
    AlbumArtTransform.SWING -> "Swing"
    AlbumArtTransform.DROP -> "Drop in"
    AlbumArtTransform.ZOOM -> "Zoom through"
    AlbumArtTransform.ROLL -> "Wheel roll"
    AlbumArtTransform.COVER_FLOW -> "Cover flow"
}

@Composable
fun NowPlayingAppearanceContent(uiState: PlayerUiState, playerViewModel: PlayerViewModel, sectionStack: SnapshotStateList<String>) {
    val isClassic = com.beatraxus.app.utils.DeviceUtils.isClassicDevice()
    val appearance = uiState.appearance

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Full Cover Art (on by default). The album-art animation below also animates the full cover.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Full Cover Art", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(
                    "Cover art fills the Now Playing screen and fades into the album colour",
                    color = Color.White.copy(0.6f), fontSize = 12.sp
                )
            }
            PremiumSwitch(
                checked = appearance.nowPlayingFullCoverArt,
                onCheckedChange = { playerViewModel.setNowPlayingFullCoverArt(it) }
            )
        }

        // Animated background: moving blurred cover art. Full Cover Art ON -> it replaces the bottom backdrop
        // behind the cover; Full Cover Art OFF -> it fills the whole Now Playing screen.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Animated Background", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(
                    "Moving, blurred cover-art colours. With Full Cover Art on it animates the bottom background; with it off it animates the whole Now Playing screen. Follows the Background settings below: Blur sets blur and darkness, Solid adds the album colour, Black turns it off. Needs Android 12+",
                    color = Color.White.copy(0.6f), fontSize = 12.sp
                )
            }
            PremiumSwitch(
                checked = appearance.nowPlayingAnimatedBackground,
                onCheckedChange = { playerViewModel.setNowPlayingAnimatedBackground(it) }
            )
        }

        // Only offered while the animated background is on: apply the same slow, smooth movement to the Now Playing bar.
        if (appearance.nowPlayingAnimatedBackground) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Animate Now Playing Bar", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(
                        "Uses the same smooth, slow moving background behind the Now Playing bar (mini player). Needs Android 12+",
                        color = Color.White.copy(0.6f), fontSize = 12.sp
                    )
                }
                PremiumSwitch(
                    checked = appearance.miniPlayerAnimatedBackground,
                    onCheckedChange = { playerViewModel.setMiniPlayerAnimatedBackground(it) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Hide Top Bar", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(
                    "Hides the \"Now Playing\" title, the info icon and the close arrow on the player (works with or without Full Cover Art). Queue and lyrics keep their top bar",
                    color = Color.White.copy(0.6f), fontSize = 12.sp
                )
            }
            PremiumSwitch(
                checked = appearance.nowPlayingHideTopBar,
                onCheckedChange = { playerViewModel.setNowPlayingHideTopBar(it) }
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text("HD Cover", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(
                    "Uses the original embedded cover and sharpens it, on the normal Now Playing art and on Full Cover Art",
                    color = Color.White.copy(0.6f), fontSize = 12.sp
                )
            }
            PremiumSwitch(
                checked = appearance.nowPlayingHdCover,
                onCheckedChange = { playerViewModel.setNowPlayingHdCover(it) }
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Always expand lyrics", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(
                    "Opening the lyrics goes straight to full screen lyrics. On by default",
                    color = Color.White.copy(0.6f), fontSize = 12.sp
                )
            }
            PremiumSwitch(
                checked = appearance.nowPlayingAlwaysExpandLyrics,
                onCheckedChange = { playerViewModel.setNowPlayingAlwaysExpandLyrics(it) }
            )
        }

        HorizontalDivider(color = Color.White.copy(0.05f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Swipe to change track", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(
                    "Swipe left or right on the Now Playing screen to play the next or previous track. On by default",
                    color = Color.White.copy(0.6f), fontSize = 12.sp
                )
            }
            PremiumSwitch(
                checked = appearance.nowPlayingSwipeChangeTrack,
                onCheckedChange = { playerViewModel.setNowPlayingSwipeChangeTrack(it) }
            )
        }

        HorizontalDivider(color = Color.White.copy(0.05f))

        SettingMenuItem(
            title = "Album Art Animation",
            subtitle = albumArtTransformLabel(appearance.albumArtTransform) + " · How the cover changes when the song changes",
            icon = Icons.Rounded.Album,
            iconColor = PrimaryCyan,
            onClick = { sectionStack.add("Appearance: Album Art Animation") }
        )

        HorizontalDivider(color = Color.White.copy(0.05f))

        SettingMenuItem(
            title = "Quality Badge Style",
            subtitle = qualityBadgeStyleLabel(appearance.qualityBadgeStyle) + " · Look of the Hi-Res / Lossless badge",
            icon = Icons.Rounded.WorkspacePremium,
            iconColor = PrimaryCyan,
            onClick = { sectionStack.add("Appearance: Quality Badge Style") }
        )

        HorizontalDivider(color = Color.White.copy(0.05f))

        SettingMenuItem(
            title = "Icon Style",
            subtitle = appearance.nowPlayingIconStyle.label + " · Look of every icon on the Now Playing screen",
            icon = Icons.Rounded.Palette,
            iconColor = PrimaryCyan,
            onClick = { sectionStack.add("Appearance: Icon Style") }
        )

        HorizontalDivider(color = Color.White.copy(0.05f))

        val isNowPlayingDefault = when (appearance.nowPlayingBackgroundMode) {
            NowPlayingBackgroundMode.BLACK -> true
            NowPlayingBackgroundMode.SOLID -> appearance.nowPlayingSolidColorIntensity == 0.6f && appearance.nowPlayingSolidColorDarkness == 0.4f
            NowPlayingBackgroundMode.BLUR -> appearance.nowPlayingBlurIntensity == 210f && appearance.nowPlayingBlurDarkness == 0.3f
        }

        BackgroundSettingsSection(
            title = "Background",
            subtitle = "Customize the player background style",
            backgroundMode = appearance.nowPlayingBackgroundMode,
            solidIntensity = appearance.nowPlayingSolidColorIntensity,
            solidDarkness = appearance.nowPlayingSolidColorDarkness,
            blurIntensity = appearance.nowPlayingBlurIntensity,
            blurDarkness = appearance.nowPlayingBlurDarkness,
            isDefault = isNowPlayingDefault,
            onModeChange = { playerViewModel.setNowPlayingBackgroundMode(it) },
            onSolidIntensityChange = { playerViewModel.setNowPlayingSolidColorIntensity(it) },
            onSolidDarknessChange = { playerViewModel.setNowPlayingSolidColorDarkness(it) },
            onBlurIntensityChange = { playerViewModel.setNowPlayingBlurIntensity(it) },
            onBlurDarknessChange = { playerViewModel.setNowPlayingBlurDarkness(it) },
            onReset = { playerViewModel.resetNowPlayingBackground() }
        )

        HorizontalDivider(color = Color.White.copy(0.05f))

        SettingMenuItem(
            title = "Lyric Style",
            subtitle = appearance.lyricDesign.info().name + " · Choose how the current lyric line looks and moves",
            icon = Icons.Rounded.Lyrics,
            iconColor = PrimaryCyan,
            onClick = { sectionStack.add("Appearance: Lyric Style") }
        )

        HorizontalDivider(color = Color.White.copy(0.05f))

        SettingMenuItem(
            title = "Lyrics",
            subtitle = "Choose lyrics providers and change priority order",
            icon = Icons.Rounded.Lyrics,
            iconColor = PrimaryCyan,
            onClick = { sectionStack.add("Appearance: Lyrics") }
        )

        HorizontalDivider(color = Color.White.copy(0.05f))

        SettingMenuItem(
            title = "Seekbar Design",
            subtitle = appearance.themeSubtitle("Change the look and behavior of the progress bar", ThemeArea.SEEKBAR),
            icon = Icons.Rounded.LinearScale,
            iconColor = PrimaryCyan,
            onClick = { sectionStack.add("Appearance: Seekbar Settings") }
        )
    }
}

@Composable
fun SeekbarSettingsContent(uiState: PlayerUiState, playerViewModel: PlayerViewModel) {
    val currentStyle = uiState.appearance.seekbarStyle
    val styles = com.beatraxus.app.model.SeekbarStyle.entries

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            text = "Select a design for the playback progress bar. Previews use sample data.",
            color = Color.White.copy(0.5f),
            fontSize = 12.sp,
            lineHeight = 18.sp,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        styles.forEach { style ->
            val isSelected = currentStyle == style

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { playerViewModel.setSeekbarStyle(style) },
                shape = RoundedCornerShape(BxRadius.Lg),
                color = if (isSelected) PremiumAccent.copy(alpha = 0.08f) else CardSurface.copy(alpha = 0.6f),
                border = BorderStroke(
                    width = 1.2.dp,
                    brush = if (isSelected)
                        Brush.verticalGradient(listOf(PremiumAccent, PremiumAccent.copy(0.5f)))
                    else
                        Brush.verticalGradient(listOf(Color.White.copy(0.08f), Color.Transparent))
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = style.name.replace("_", " ").lowercase().split(" ").joinToString(" ") { w -> w.replaceFirstChar { c -> c.uppercase() } } + if (style.name.startsWith("BEATRAXUS_")) "  ★ Exclusive" else "",
                            color = if (isSelected) PremiumAccent else Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (isSelected) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                null,
                                tint = PremiumAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // Seekbar Preview
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(BxRadius.Sm))
                            .background(Color.Black.copy(0.3f))
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AppSeekBar(
                            style = style,
                            progress = 0.45f,
                            onProgressChange = {},
                            modifier = Modifier.fillMaxWidth().height(if (style == com.beatraxus.app.model.SeekbarStyle.WAVEFORM) 32.dp else 40.dp),
                            seed = 123,
                            isPlaying = true,
                            dominantColor = PremiumAccent,
                            durationMs = 240000L,
                            loudnessData = FloatArray(100) { (kotlin.math.sin(it.toFloat() / 5f) + 1f) / 2f },
                            spectrumData = FloatArray(64) { (kotlin.math.cos(it.toFloat() / 3f) + 1f) / 2f }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HomeScreenAppearanceContent(uiState: PlayerUiState, playerViewModel: PlayerViewModel, sectionStack: SnapshotStateList<String>) {
    val appearance = uiState.appearance

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            "Layout Settings",
            color = PremiumAccent,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            modifier = Modifier.padding(top = 8.dp)
        )

        SettingMenuItem(
            title = "Section Order",
            subtitle = "Press and hold to reorder sections",
            icon = Icons.Rounded.Layers,
            iconColor = PrimaryCyan,
            onClick = { sectionStack.add("Appearance: Home Screen Layout") }
        )

        HorizontalDivider(color = Color.White.copy(0.05f))

        SettingMenuItem(
            title = "Icon Style",
            subtitle = appearance.homeIconStyle.label + " · Look of every icon on the Home screen",
            icon = Icons.Rounded.Palette,
            iconColor = PrimaryCyan,
            onClick = { sectionStack.add("Appearance: Home Icon Style") }
        )

        HorizontalDivider(color = Color.White.copy(0.05f))

        Text(
            "Visibility Settings",
            color = PremiumAccent,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
        )

        AppearanceToggleRow(
            title = "Greeting Header",
            subtitle = "Show personalized greeting and profile access",
            checked = uiState.appearance.showGreetingHeader,
            onCheckedChange = { playerViewModel.setShowGreetingHeader(it) }
        )
        HorizontalDivider(color = Color.White.copy(0.05f))
        AppearanceToggleRow(
            title = "Browse by Mood",
            subtitle = "Show mood-based category shortcuts",
            checked = uiState.appearance.showBrowseByMood,
            onCheckedChange = { playerViewModel.setShowBrowseByMood(it) }
        )
        HorizontalDivider(color = Color.White.copy(0.05f))
        AppearanceToggleRow(
            title = "Made For You",
            subtitle = "Show personalized mixes and discovery tracks",
            checked = uiState.appearance.showMadeForYou,
            onCheckedChange = { playerViewModel.setShowMadeForYou(it) }
        )
        HorizontalDivider(color = Color.White.copy(0.05f))
        AppearanceToggleRow(
            title = "Listen Again",
            subtitle = "Quick access to your frequently played items",
            checked = uiState.appearance.showListenAgain,
            onCheckedChange = { playerViewModel.setShowListenAgain(it) }
        )
        HorizontalDivider(color = Color.White.copy(0.05f))
        AppearanceToggleRow(
            title = "Recently Added",
            subtitle = "Show the latest additions to your library",
            checked = uiState.appearance.showRecentlyAddedHome,
            onCheckedChange = { playerViewModel.setShowRecentlyAddedHome(it) }
        )
        HorizontalDivider(color = Color.White.copy(0.05f))
        AppearanceToggleRow(
            title = "Your Favorites",
            subtitle = "Show top songs and albums from your favorites",
            checked = uiState.appearance.showYourFavoritesHome,
            onCheckedChange = { playerViewModel.setShowYourFavoritesHome(it) }
        )
        HorizontalDivider(color = Color.White.copy(0.05f))
        AppearanceToggleRow(
            title = "Featured Albums",
            subtitle = "Show selected albums from your collection",
            checked = uiState.appearance.showFeaturedAlbums,
            onCheckedChange = { playerViewModel.setShowFeaturedAlbums(it) }
        )
        HorizontalDivider(color = Color.White.copy(0.05f))
        AppearanceToggleRow(
            title = "Artists You Love",
            subtitle = "Show highlights from your most played artists",
            checked = uiState.appearance.showArtistsYouLove,
            onCheckedChange = { playerViewModel.setShowArtistsYouLove(it) }
        )
        HorizontalDivider(color = Color.White.copy(0.05f))
        AppearanceToggleRow(
            title = "Your Playlists",
            subtitle = "Show shortcuts to your custom playlists",
            checked = uiState.appearance.showYourPlaylists,
            onCheckedChange = { playerViewModel.setShowYourPlaylists(it) }
        )
        (com.beatraxus.app.utils.HomePlaylistKeys.ALL.map { key ->
            Triple(
                key,
                com.beatraxus.app.utils.HomePlaylistKeys.title(key),
                com.beatraxus.app.utils.HomePlaylistKeys.description(key)
            )
        } + listOf(
            Triple(com.beatraxus.app.utils.HomeSectionKeys.GENRES, "Dive into a Genre", "Your top genres with album-art collages"),
            Triple(com.beatraxus.app.utils.HomeSectionKeys.DECADES, "Through the Decades", "Jump into your music decade by decade"),
            Triple(com.beatraxus.app.utils.HomeSectionKeys.HI_RES_VAULT, "Hi-Res Vault", "24-bit and high sample-rate tracks with quality badges"),
            Triple(com.beatraxus.app.utils.HomeSectionKeys.REDISCOVER, "Rediscover", "Songs you haven't played lately, refreshed daily")
        )).forEach { (key, title, subtitle) ->
            HorizontalDivider(color = Color.White.copy(0.05f))
            AppearanceToggleRow(
                title = title,
                subtitle = subtitle,
                checked = key !in uiState.appearance.hiddenHomeSections,
                onCheckedChange = { playerViewModel.setHomeSectionVisible(key, it) }
            )
        }

        HorizontalDivider(color = Color.White.copy(0.05f))

        val isHomeDefault = when (appearance.homeBackgroundMode) {
            NowPlayingBackgroundMode.BLACK -> true
            NowPlayingBackgroundMode.SOLID -> appearance.homeSolidColorIntensity == 0.6f && appearance.homeSolidColorDarkness == 0.4f
            NowPlayingBackgroundMode.BLUR -> appearance.homeBlurIntensity == 120f && appearance.homeBlurDarkness == 0.5f
        }

        BackgroundSettingsSection(
            title = "Background",
            subtitle = "Customize the home screen background style",
            backgroundMode = appearance.homeBackgroundMode,
            solidIntensity = appearance.homeSolidColorIntensity,
            solidDarkness = appearance.homeSolidColorDarkness,
            blurIntensity = appearance.homeBlurIntensity,
            blurDarkness = appearance.homeBlurDarkness,
            isDefault = isHomeDefault,
            onModeChange = { playerViewModel.setHomeBackgroundMode(it) },
            onSolidIntensityChange = { playerViewModel.setHomeSolidColorIntensity(it) },
            onSolidDarknessChange = { playerViewModel.setHomeSolidColorDarkness(it) },
            onBlurIntensityChange = { playerViewModel.setHomeBlurIntensity(it) },
            onBlurDarknessChange = { playerViewModel.setHomeBlurDarkness(it) },
            onReset = { playerViewModel.resetHomeBackground() }
        )
    }
}

@Composable
fun SettingsScreenAppearanceContent(uiState: PlayerUiState, playerViewModel: PlayerViewModel, sectionStack: SnapshotStateList<String>) {
    val isClassic = com.beatraxus.app.utils.DeviceUtils.isClassicDevice()
    val appearance = uiState.appearance

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        val isSettingsDefault = when (appearance.settingsBackgroundMode) {
            NowPlayingBackgroundMode.BLACK -> true
            NowPlayingBackgroundMode.SOLID -> appearance.settingsSolidColorIntensity == 0.6f && appearance.settingsSolidColorDarkness == 0.4f
            NowPlayingBackgroundMode.BLUR -> appearance.settingsBlurIntensity == 120f && appearance.settingsBlurDarkness == 0.5f
        }

        BackgroundSettingsSection(
            title = "Background",
            subtitle = "Customize the settings screen background style",
            backgroundMode = appearance.settingsBackgroundMode,
            solidIntensity = appearance.settingsSolidColorIntensity,
            solidDarkness = appearance.settingsSolidColorDarkness,
            blurIntensity = appearance.settingsBlurIntensity,
            blurDarkness = appearance.settingsBlurDarkness,
            isDefault = isSettingsDefault,
            onModeChange = { playerViewModel.setSettingsBackgroundMode(it) },
            onSolidIntensityChange = { playerViewModel.setSettingsSolidColorIntensity(it) },
            onSolidDarknessChange = { playerViewModel.setSettingsSolidColorDarkness(it) },
            onBlurIntensityChange = { playerViewModel.setSettingsBlurIntensity(it) },
            onBlurDarknessChange = { playerViewModel.setSettingsBlurDarkness(it) },
            onReset = { playerViewModel.resetSettingsBackground() }
        )

        HorizontalDivider(color = Color.White.copy(0.05f))

        SettingMenuItem(
            title = "Toggle Style",
            subtitle = appearance.toggleStyle.label + " · Look of every on/off toggle in the app",
            icon = Icons.Rounded.ToggleOn,
            iconColor = PrimaryCyan,
            onClick = { sectionStack.add("Appearance: Toggle Style") }
        )

        SettingMenuItem(
            title = "Slider Style",
            subtitle = appearance.sliderStyle.label + " · Look of the sliders on the settings screens",
            icon = Icons.Rounded.Tune,
            iconColor = PrimaryCyan,
            onClick = { sectionStack.add("Appearance: Slider Style") }
        )

        SettingMenuItem(
            title = "Icon Style",
            subtitle = appearance.settingsIconStyle.label + " · Look of every icon on the Settings screen",
            icon = Icons.Rounded.Palette,
            iconColor = PrimaryCyan,
            onClick = { sectionStack.add("Appearance: Settings Icon Style") }
        )
    }
}

@Composable
fun HomeScreenLayoutContent(uiState: PlayerUiState, playerViewModel: PlayerViewModel) {
    val appearance = uiState.appearance
    var sections by remember(appearance.homeScreenSectionsOrder) {
        mutableStateOf(appearance.homeScreenSectionsOrder)
    }
    val lazyListState = rememberLazyListState()
    val reorderableLazyListState = rememberReorderableLazyListState(lazyListState) { from, to ->
        sections = sections.toMutableList().apply {
            add(to.index, removeAt(from.index))
        }
        playerViewModel.setHomeScreenSectionsOrder(sections)
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            text = "Press and hold a section to drag and reorder. The new order will be applied to your Home Screen immediately.",
            color = Color.White.copy(0.5f),
            fontSize = 12.sp,
            lineHeight = 18.sp,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        LazyColumn(
            state = lazyListState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            items(items = sections, key = { it }) { sectionKey ->
                ReorderableItem(reorderableLazyListState, key = sectionKey) { isDragging ->
                    val elevation by animateDpAsState(if (isDragging) 12.dp else 0.dp, label = "elevation")
                    val meta = homeScreenSectionMeta[sectionKey] ?: ("Unknown" to "")
                    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(elevation, RoundedCornerShape(BxRadius.Md)),
                        color = if (isDragging) Color.White.copy(0.15f) else CardSurface.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(BxRadius.Md),
                        border = BorderStroke(1.dp, if (isDragging) PremiumAccent.copy(0.5f) else Color.White.copy(0.08f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .longPressDraggableHandle(
                                    onDragStarted = {
                                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                    }
                                )
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.05f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.DragHandle,
                                    null,
                                    tint = if (isDragging) PremiumAccent else Color.White.copy(0.4f),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(Modifier.width(16.dp))
                            Column {
                                Text(
                                    text = meta.first,
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = meta.second,
                                    color = Color.White.copy(0.5f),
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private val homeScreenSectionMeta = com.beatraxus.app.utils.HomePlaylistKeys.ALL.associateWith {
    com.beatraxus.app.utils.HomePlaylistKeys.title(it) to com.beatraxus.app.utils.HomePlaylistKeys.description(it)
} + mapOf(
    "GREETING" to ("Greeting Header" to "Personalized greeting and profile access"),
    "ACTION_CHIPS" to ("Action Chips" to "Quick shuffle, favorites, and recent buttons"),
    "CLOUD_LIBRARY" to ("Cloud Library" to "Status and counts for cloud accounts"),
    "MOODS" to ("Browse by Mood" to "Mood-based category shortcuts"),
    "GENRES" to ("Dive into a Genre" to "Top genres with album-art collages"),
    "DECADES" to ("Through the Decades" to "Your music grouped by decade"),
    "HI_RES_VAULT" to ("Hi-Res Vault" to "24-bit and high sample-rate tracks"),
    "REDISCOVER" to ("Rediscover" to "Songs you haven't played lately"),
    "MADE_FOR_YOU" to ("Made For You" to "Personalized mixes and discovery tracks"),
    "LISTEN_AGAIN" to ("Listen Again" to "Frequently played items"),
    "RECENTLY_ADDED" to ("Recently Added" to "Latest additions to your library"),
    "YOUR_FAVORITES" to ("Your Favorites" to "Top songs and albums from favorites"),
    "FEATURED_ALBUMS" to ("Featured Albums" to "Selected albums from collection"),
    "ARTISTS_YOU_LOVE" to ("Artists You Love" to "Most played artists"),
    "YOUR_PLAYLISTS" to ("Your Playlists" to "Shortcuts to custom playlists")
)

@Composable
private fun AppearanceToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                subtitle,
                color = Color.White.copy(0.5f),
                fontSize = 11.sp
            )
        }
        PremiumSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
fun LastFmContent(uiState: PlayerUiState, viewModel: PlayerViewModel) {
    val uriHandler = LocalUriHandler.current
    val apiKey = BuildConfig.LASTFM_API_KEY

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SettingsSection(
            title = "ACCOUNT",
            icon = Icons.Rounded.Person,
            isActive = uiState.lastFmUsername != null,
            statusDot = if (uiState.lastFmUsername != null) Color(0xFFD32F2F) else null,
            subtitle = if (uiState.lastFmUsername != null) "Logged in as ${uiState.lastFmUsername}" else "Not connected"
        ) {
            if (uiState.lastFmUsername == null) {
                Text(
                    "Connect your Last.fm account to track your listening history and get music recommendations.",
                    color = Color.White.copy(0.6f),
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        viewModel.onLastFmAuthStarted()
                        uriHandler.openUri("https://www.last.fm/api/auth/?api_key=$apiKey&cb=beatraxus://lastfm")
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F), contentColor = Color.Black),
                    shape = RoundedCornerShape(BxRadius.Sm)
                ) {
                    Text("Login with Last.fm", fontWeight = FontWeight.Bold, color = Color.Black)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(uiState.lastFmUsername, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("Session active", color = Color(0xFF4CAF50), fontSize = 12.sp)
                    }
                    TextButton(onClick = { viewModel.logoutLastFm() }) {
                        Text("LOGOUT", color = Color(0xFFD32F2F), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        SettingsSection(
            title = "SCROBBLING",
            icon = Icons.Rounded.Sync,
            isActive = uiState.scrobblingEnabled,
            headerActions = {
                PremiumSwitch(
                    checked = uiState.scrobblingEnabled,
                    onCheckedChange = { viewModel.setScrobblingEnabled(it) }
                )
            }
        ) {
            Text(
                "When enabled, tracks will be scrobbled to Last.fm after 50% or 4 minutes of playback.",
                color = Color.White.copy(0.5f),
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
        }
    }
}


/** The settings pages opened last, newest first, kept across app restarts. */
private object RecentSettings {
    const val ADD_ONS = "Add-ons"
    private const val PREFS = "settings_recent"
    private const val KEY = "pages"
    private const val LIMIT = 5

    fun load(context: android.content.Context): List<String> =
        context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
            .getString(KEY, null)?.split('\n')?.filter { it.isNotBlank() }.orEmpty()

    /** Puts [page] first. [passedThrough], the menu it was opened from, gives up its place if it was just added. */
    fun record(context: android.content.Context, page: String, passedThrough: String?): List<String> {
        var pages = load(context)
        if (pages.firstOrNull() == passedThrough) pages = pages.drop(1)
        pages = (listOf(page) + pages.filter { it != page }).take(LIMIT)
        context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
            .edit().putString(KEY, pages.joinToString("\n")).apply()
        return pages
    }
}

/** Shortcuts to the last used pages, named by the page's own title ("Appearance: Fonts" shows as "Fonts"). */
@Composable
private fun RecentSettingsChips(pages: List<String>, onOpen: (String) -> Unit) {
    val haptic = LocalHapticFeedback.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsGroupLabel("RECENTLY USED")
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            pages.forEach { page ->
                val shape = RoundedCornerShape(50)
                Text(
                    text = page.substringAfter(": "),
                    color = TextWhite,
                    style = TextStyle(fontFamily = appFontFamily, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    modifier = Modifier
                        .clip(shape)
                        .background(PremiumAccent.copy(alpha = 0.18f))
                        .border(1.dp, PremiumAccent.copy(alpha = 0.5f), shape)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onOpen(page)
                        }
                        .padding(horizontal = 14.dp, vertical = 9.dp)
                )
            }
        }
    }
}

@Composable
private fun SettingsGroupLabel(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 6.dp, top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 3.dp, height = 12.dp)
                .background(PremiumAccent, RoundedCornerShape(2.dp))
        )
        Text(
            text,
            color = SecondaryText,
            fontSize = 11.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 2.sp
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(BxHairlineWidth)
                .background(BxHairlineColor)
        )
    }
}

/** Single subtitle colour for every settings row (Home Interface, Studio DSP Interface, ...). */
val SettingSubtitleColor = Color(0xFF9AA5AB)

@Composable
fun SettingMenuItem(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconColor: Color,
    centered: Boolean = false,
    titleFontSize: androidx.compose.ui.unit.TextUnit = 17.sp,
    titleFontWeight: FontWeight = FontWeight.Bold,
    titleLetterSpacing: androidx.compose.ui.unit.TextUnit = 0.3.sp,
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = tween(250, easing = EaseInOutCubic),
        label = "scale"
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (isPressed) 0.6f else 0f,
        animationSpec = tween(250),
        label = "glow"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onClick()
                }
            ),
        shape = RoundedCornerShape(BxRadius.Lg),
        color = bgTone(0xFF111216).copy(alpha = 0.72f),
        border = BorderStroke(
            width = 0.8.dp,
            brush = Brush.linearGradient(
                listOf(
                    iconColor.copy(alpha = 0.35f),
                    Color.White.copy(alpha = 0.04f),
                    Color.White.copy(alpha = 0.10f)
                )
            )
        )
    ) {
        Row(
            modifier = Modifier
                .background(
                    Brush.horizontalGradient(
                        listOf(iconColor.copy(alpha = 0.10f), Color.Transparent)
                    )
                )
                .padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (centered) Arrangement.Center else Arrangement.Start
        ) {
            if (!centered) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(BxRadius.Md))
                        .background(
                            Brush.linearGradient(
                                listOf(iconColor.copy(alpha = 0.32f), iconColor.copy(alpha = 0.08f))
                            )
                        )
                        .border(
                            1.dp,
                            Brush.linearGradient(
                                listOf(iconColor.copy(alpha = 0.65f), iconColor.copy(alpha = 0.10f))
                            ),
                            RoundedCornerShape(BxRadius.Md)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconColor,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(Modifier.width(18.dp))
            }

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start
            ) {
                if (centered) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .glassIconBackground(
                                backgroundColor = iconColor.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(BxRadius.Md),
                                borderColor = iconColor.copy(alpha = 0.25f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = iconColor,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (centered) Arrangement.Center else Arrangement.Start,
                    modifier = if (centered) Modifier.fillMaxWidth() else Modifier
                ) {
                    Text(
                        text = title,
                        color = TextWhite,
                        style = TextStyle(
                            fontFamily = appFontFamily,
                            fontSize = titleFontSize,
                            fontWeight = titleFontWeight,
                            letterSpacing = titleLetterSpacing
                        ),
                        textAlign = if (centered) TextAlign.Center else TextAlign.Start,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    color = SettingSubtitleColor,
                    style = TextStyle(
                        fontFamily = appFontFamily,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    textAlign = if (centered) TextAlign.Center else TextAlign.Start,
                    modifier = if (centered) Modifier.fillMaxWidth() else Modifier
                )
            }

            if (!centered) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .background(Color.White.copy(alpha = 0.05f), CircleShape)
                        .border(0.8.dp, Color.White.copy(alpha = 0.08f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        null,
                        tint = iconColor.copy(alpha = 0.9f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun AudioContent(
    uiState: PlayerUiState,
    viewModel: PlayerViewModel,
    onEditValue: (EditingValue) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        AudioEngineContent(uiState, viewModel, onEditValue)
        
        HorizontalDivider(color = Color.White.copy(0.06f))
        
        DspEnhancementsContent(uiState, viewModel, onEditValue)
    }
}

@Composable
fun AudioEngineContent(
    uiState: PlayerUiState,
    playerViewModel: PlayerViewModel,
    onEditValue: (EditingValue) -> Unit
) {
    val sampleFormats = com.beatraxus.app.model.SampleFormat.entries

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        var showBufferSizeDialog by remember { mutableStateOf(false) }

        // ── 1. Output Configuration ──────────────────────────────────────────
        SettingsSection(
            title = "OUTPUT CONFIGURATION",
            icon = Icons.Rounded.SettingsInputComponent,
            isActive = true
        ) {
            Text(
                "OUTPUT METHOD",
                color = PrimaryCyan.copy(0.8f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutputModeButton(
                    text = "AAudio",
                    selected = uiState.outputMode == OutputMode.AAUDIO.name,
                    onClick = { playerViewModel.setOutputMode(OutputMode.AAUDIO) },
                    modifier = Modifier.weight(1f)
                )
                OutputModeButton(
                    text = "MTK HiFi",
                    selected = uiState.outputMode == OutputMode.HI_RES.name,
                    onClick = { playerViewModel.setOutputMode(OutputMode.HI_RES) },
                    enabled = uiState.hiResDirectSupported,
                    modifier = Modifier.weight(1f)
                )
                OutputModeButton(
                    text = "MMAP",
                    selected = uiState.outputMode == OutputMode.MMAP_EXCLUSIVE.name,
                    onClick = { playerViewModel.setOutputMode(OutputMode.MMAP_EXCLUSIVE) },
                    enabled = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(16.dp))

            val activeMode = OutputMode.fromName(uiState.outputMode)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(activeMode.title, color = PrimaryCyan, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(activeMode.subtitle, color = TextWhite.copy(0.7f), fontSize = 14.sp, lineHeight = 18.sp)
                }

                Button(
                    onClick = { showBufferSizeDialog = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryCyan.copy(0.12f),
                        contentColor = PrimaryCyan
                    ),
                    shape = RoundedCornerShape(BxRadius.Sm),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Icon(Icons.Rounded.SlowMotionVideo, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("BUFFER SIZE", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (showBufferSizeDialog) {
                BufferSizeDialog(
                    uiState = uiState,
                    viewModel = playerViewModel,
                    onDismiss = { showBufferSizeDialog = false }
                )
            }

            if (activeMode == OutputMode.MMAP_EXCLUSIVE) {
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "MMAP BUFFER SIZE (FRAMES)",
                    color = PrimaryCyan.copy(0.8f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp
                )

                val bufferOptions = listOf(64, 96, 128, 192, 256)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    bufferOptions.forEach { frames ->
                        val isSelected = uiState.dsp.config.mmapRequestedBufferSizeFrames == frames
                        PremiumChip(
                            selected = isSelected,
                            onClick = { playerViewModel.setMmapBufferSize(frames) },
                            label = frames.toString()
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = TextWhite.copy(0.05f))
            Spacer(Modifier.height(16.dp))

            Text(
                text = uiState.hiResCapabilitySummary,
                color = if (uiState.hiResDirectSupported) PrimaryCyan.copy(0.8f) else TextWhite.copy(0.4f),
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Medium
            )
        }

        // ── 2. Resampler ────────────────────────────────────────────────────
        // Bit-Perfect mode switches the resampler section off until its unbypass switch (bottom of this section) is on.
        val isResamplerBypassed = uiState.dsp.config.bitPerfectEnabled && !uiState.dsp.config.bitPerfectUnbypassResample
        SettingsSection(
            title = "RESAMPLER",
            icon = Icons.Rounded.Speed,
            isActive = uiState.inputSampleRate != uiState.outputSampleRate,
            headerActions = {
                if (isResamplerBypassed) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(BxRadius.Xs))
                            .background(Color.White.copy(0.05f))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            "BYPASSED",
                            color = TextWhite.copy(0.3f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(BxRadius.Xs))
                            .background(PrimaryCyan.copy(0.15f))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            if (uiState.dsp.config.highQualityResampler) "SOXR" else "SW CUBIC",
                            color = PrimaryCyan,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        ) {
            // Resampler type: SoXR (high quality) or SW Cubic (lightweight). Locked while bypassed by Bit-Perfect mode.
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "RESAMPLER TYPE",
                    color = PrimaryCyan.copy(if (isResamplerBypassed) 0.3f else 0.8f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // While locked, SoXR is what actually runs (see DspPipeline), so show it as the selection.
                    val soxrSelected = isResamplerBypassed || uiState.dsp.config.highQualityResampler
                    PremiumChip(
                        selected = !soxrSelected,
                        onClick = { if (!isResamplerBypassed) playerViewModel.setHighQualityResampler(false) },
                        label = "SW Cubic",
                        modifier = Modifier.graphicsLayer { alpha = if (isResamplerBypassed) 0.35f else 1f }
                    )
                    PremiumChip(
                        selected = soxrSelected,
                        onClick = { if (!isResamplerBypassed) playerViewModel.setHighQualityResampler(true) },
                        label = "SoXR",
                        modifier = Modifier.graphicsLayer { alpha = if (isResamplerBypassed) 0.35f else 1f }
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    when {
                        isResamplerBypassed -> "Bit-Perfect mode: locked to SoXR, used only if the output rate has to differ from the file. Unbypass below to change it."
                        uiState.dsp.config.highQualityResampler -> "SoXR: high-quality, clean resampling (recommended)."
                        else -> "SW Cubic: lightweight, lower quality (adds distortion and dulls the highs)."
                    },
                    color = TextWhite.copy(0.45f),
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    "TARGET SAMPLE RATE",
                    color = PrimaryCyan.copy(if (isResamplerBypassed) 0.3f else 0.8f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ResamplerMode.entries.forEach { mode ->
                        val isSelected = uiState.dsp.config.resamplerMode == mode
                        PremiumChip(
                            selected = isSelected,
                            onClick = { if (!isResamplerBypassed) playerViewModel.setResamplerMode(mode) },
                            label = mode.displayName,
                            modifier = Modifier.graphicsLayer { alpha = if (isResamplerBypassed) 0.35f else 1f }
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            DspSliderRow(
                title = "Cutoff Ratio",
                value = uiState.dsp.config.resamplerCutoffRatio,
                range = 0.5f..1.0f,
                enabled = uiState.dsp.config.highQualityResampler && !isResamplerBypassed,
                valueText = { "${(it * 100).toInt()}%" },
                onValueChange = playerViewModel::setResamplerCutoffRatio,
                onValueClick = {
                    onEditValue(EditingValue("Cutoff Ratio", uiState.dsp.config.resamplerCutoffRatio, 0.5f..1.0f, playerViewModel::setResamplerCutoffRatio))
                }
            )

            // Unbypass switch below the resampler: while Bit-Perfect mode is on, switching it on makes the options above usable.
            Spacer(Modifier.height(12.dp))
            BitPerfectUnbypassRow(
                label = "Resampler",
                bitPerfectEnabled = uiState.dsp.config.bitPerfectEnabled,
                checked = uiState.dsp.config.bitPerfectUnbypassResample,
                onCheckedChange = { playerViewModel.setBitPerfectUnbypassResample(it) }
            )
        }

        // ── 3. Bit Depth & Format ────────────────────────────────────────────
        SettingsSection(
            title = "DATA FORMAT",
            icon = Icons.Rounded.Memory,
            isActive = true
        ) {
            Text(
                "TARGET SAMPLE FORMAT",
                color = PrimaryCyan.copy(0.8f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                sampleFormats.forEach { format ->
                    val isSelected = uiState.dsp.config.sampleFormat == format
                    PremiumChip(
                        selected = isSelected,
                        onClick = { playerViewModel.setSampleFormat(format) },
                        label = format.displayName
                    )
                }
            }
        }

        // Moved from DSP Enhancements
        SoxrQualityCard(uiState = uiState, viewModel = playerViewModel)

        Float64Card(uiState = uiState, viewModel = playerViewModel)

        DitherCard(uiState = uiState, viewModel = playerViewModel)

        // ── 5. System Tweaks ─────────────────────────────────────────────────
        SettingsSection(
            title = "SYSTEM TWEAKS",
            icon = Icons.Rounded.Tune,
            isActive = uiState.dsp.config.dcBlockerEnabled,
            headerActions = {
                PremiumSwitch(
                    checked = uiState.dsp.config.dcBlockerEnabled,
                    onCheckedChange = { playerViewModel.setDcBlockerEnabled(it) }
                )
            }
        ) {
            Text(
                "DC Offset Blocker prevents clicks and pops by centering the audio waveform. Recommended for most setups.",
                color = TextWhite.copy(0.7f),
                fontSize = 14.sp,
                lineHeight = 18.sp
            )
        }
    }
}


@Composable
fun DspEnhancementsContent(
    uiState: PlayerUiState,
    viewModel: PlayerViewModel,
    onEditValue: (EditingValue) -> Unit
) {
    val config = uiState.dsp.config
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        UsbDirectModeCard(uiState = uiState, viewModel = viewModel)

        HardwareVolumeCard(uiState = uiState, viewModel = viewModel)

        BitPerfectCard(uiState = uiState, viewModel = viewModel)

        DvcCard(uiState = uiState, viewModel = viewModel)

        LimiterCard(uiState = uiState, viewModel = viewModel, onEditValue = onEditValue)

        Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
            SettingsSection(
                title = "MONO DOWNMIX",
                icon = Icons.Rounded.Headset,
                isActive = config.monoEnabled,
                headerActions = {
                    PremiumSwitch(
                        checked = config.monoEnabled,
                        onCheckedChange = { viewModel.setMonoEnabled(it) }
                    )
                }
            ) {
                Text(
                    "Sums left and right channels into mono. Applied after EQ but before limiter.",
                    color = TextWhite.copy(0.7f),
                    fontSize = 14.sp,
                    lineHeight = 18.sp
                )
            }

            SettingsSection(
                title = "CROSSFEED",
                icon = Icons.Rounded.Headset,
                isActive = config.crossfeedEnabled,
                headerActions = {
                    PremiumSwitch(
                        checked = config.crossfeedEnabled,
                        onCheckedChange = { viewModel.setCrossfeedEnabled(it) }
                    )
                }
            ) {
                if (config.crossfeedEnabled) {
                    DspSliderRow(
                        title = "Crossfeed Level",
                        value = config.crossfeedLevel,
                        range = 0f..1f,
                        enabled = true,
                        valueText = { "${(it * 100).toInt()}%" },
                        onValueChange = viewModel::setCrossfeedLevel,
                        onValueClick = {
                            onEditValue(EditingValue("Crossfeed Level", config.crossfeedLevel, 0f..1f, viewModel::setCrossfeedLevel))
                        }
                    )
                } else {
                    Text(
                        "Blends left and right channels to reduce listener fatigue on headphones.",
                        color = TextWhite.copy(0.7f),
                        fontSize = 14.sp,
                        lineHeight = 18.sp
                    )
                }
            }

       }
    }
}


@Composable
private fun UsbDirectModeCard(uiState: PlayerUiState, viewModel: PlayerViewModel) {
    val config = uiState.dsp.config
    val isUsbConnected = uiState.outputDevice == "USB DAC"
    val isUsbActive = config.usbExclusiveEnabled && isUsbConnected

    SettingsSection(
        title = "USB DIRECT MODE",
        icon = Icons.Rounded.Usb,
        isActive = isUsbActive,
        enabled = isUsbConnected,
        subtitle = when {
            isUsbActive -> "Bypassing Android mixer — direct to DAC"
            isUsbConnected -> "USB DAC detected — enable to activate"
            else -> "Connect a USB DAC to activate"
        },
        headerActions = {
            PremiumSwitch(
                checked = config.usbExclusiveEnabled,
                enabled = isUsbConnected,
                onCheckedChange = { viewModel.setUsbExclusiveMode(it) }
            )
        }
    ) {
        if (isUsbConnected) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    UsbInfoChip(
                        label = "DEVICE",
                        value = uiState.outputDevice,
                        modifier = Modifier.weight(1f)
                    )
                    UsbInfoChip(
                        label = "PATH",
                        value = if (isUsbActive) "USB Direct" else "AAudio",
                        modifier = Modifier.weight(1f),
                        highlight = isUsbActive
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    UsbInfoChip(
                        label = "RATE",
                        value = "${uiState.outputSampleRate / 1000}kHz",
                        modifier = Modifier.weight(1f),
                        highlight = isUsbActive
                    )
                    UsbInfoChip(
                        label = "BIT DEPTH",
                        value = "${uiState.outputBitDepth}-bit",
                        modifier = Modifier.weight(1f),
                        highlight = isUsbActive
                    )
                }
            }
        }

        if (config.usbExclusiveEnabled && !isUsbConnected) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(BxRadius.Sm))
                    .background(Color(0xFFFF8800).copy(alpha = 0.08f))
                    .border(1.dp, Color(0xFFFF8800).copy(0.15f), RoundedCornerShape(BxRadius.Sm))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Icon(
                    Icons.Rounded.Info,
                    contentDescription = null,
                    tint = Color(0xFFFF8800),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    "No USB DAC detected. Falling back to AAudio.",
                    color = Color(0xFFFF8800).copy(0.9f),
                    fontSize = 12.sp
                )
            }
        }
    }
}


@Composable
private fun HardwareVolumeCard(uiState: PlayerUiState, viewModel: PlayerViewModel) {
    val config = uiState.dsp.config
    val isActive = config.hardwareVolumeEnabled

    SettingsSection(
        title = "HARDWARE VOLUME",
        icon = Icons.Rounded.VolumeUp,
        isActive = isActive,
        subtitle = if (isActive)
            "App-side digital gain disabled — volume handled by the device/DAC"
        else
            "App applies digital volume scaling (DVC)",
        headerActions = {
            PremiumSwitch(
                checked = isActive,
                onCheckedChange = { viewModel.setHardwareVolumeMode(it) }
            )
        }
    ) {
        Text(
            "When enabled, the app never scales the digital signal for volume — " +
                    "it always sends full-scale audio and relies on your device's own " +
                    "volume control (hardware buttons / system volume / DAC volume knob) " +
                    "instead. This avoids any possible digital attenuation of the bitstream. " +
                    "Note: this does not yet route volume through a dedicated hardware " +
                    "volume-control command to external DACs — it only guarantees the app " +
                    "itself applies zero digital gain.",
            color = TextWhite.copy(0.7f),
            fontSize = 12.sp,
            lineHeight = 16.sp
        )
    }
}


@Composable
private fun UsbInfoChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    highlight: Boolean = false
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(BxRadius.Sm))
            .background(
                if (highlight) PrimaryCyan.copy(alpha = 0.1f)
                else Color.White.copy(alpha = 0.04f)
            )
            .border(
                1.dp,
                if (highlight) PrimaryCyan.copy(0.2f) else Color.White.copy(0.07f),
                RoundedCornerShape(BxRadius.Sm)
            )
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                label,
                color = TextWhite.copy(0.4f),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp
            )
            Text(
                value,
                color = if (highlight) PrimaryCyan else TextWhite.copy(0.9f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = appFontFamily
            )
        }
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BitPerfectCard(uiState: PlayerUiState, viewModel: PlayerViewModel) {
    val config = uiState.dsp.config
    val isActive = config.bitPerfectEnabled

    SettingsSection(
        title = "BIT-PERFECT MODE",
        icon = Icons.Rounded.DoneAll,
        isActive = isActive,
        subtitle = if (isActive) "DSP bypassed — pure source signal"
        else "Bypasses all DSP processing",
        headerActions = {
            PremiumSwitch(
                checked = isActive,
                onCheckedChange = { viewModel.setBitPerfectMode(it) }
            )
        }
    ) {
        if (isActive) {
            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatChip("RATE", "${uiState.inputSampleRate / 1000}kHz")
                    StatChip("DEPTH", "${uiState.bitDepth}-bit")
                    StatChip("DSP", if (config.bitPerfectUnbypassEq || config.bitPerfectUnbypassReverb || config.bitPerfectUnbypass3DStage) "HYBRID" else "OFF")
                }

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "SELECTIVE DSP UNBYPASS",
                        color = PremiumAccent.copy(0.7f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.2.sp
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        UnbypassChip(
                            label = "Equalizer",
                            selected = config.bitPerfectUnbypassEq,
                            onToggle = { viewModel.setBitPerfectUnbypassEq(it) }
                        )
                        UnbypassChip(
                            label = "Spatial Audio",
                            selected = config.bitPerfectUnbypass3DStage,
                            onToggle = { viewModel.setBitPerfectUnbypass3DStage(it) }
                        )
                        UnbypassChip(
                            label = "Reverb",
                            selected = config.bitPerfectUnbypassReverb,
                            onToggle = { viewModel.setBitPerfectUnbypassReverb(it) }
                        )
                        UnbypassChip(
                            label = "Limiter",
                            selected = config.bitPerfectUnbypassLimiter,
                            onToggle = { viewModel.setBitPerfectUnbypassLimiter(it) }
                        )
                        UnbypassChip(
                            label = "Resampler",
                            selected = config.bitPerfectUnbypassResample,
                            onToggle = { viewModel.setBitPerfectUnbypassResample(it) }
                        )
                        UnbypassChip(
                            label = "Dither",
                            selected = config.bitPerfectUnbypassDithering,
                            onToggle = { viewModel.setBitPerfectUnbypassDithering(it) }
                        )
                        UnbypassChip(
                            label = "SoXR Quality",
                            selected = config.bitPerfectUnbypassSoxr,
                            onToggle = { viewModel.setBitPerfectUnbypassSoxr(it) }
                        )
                        UnbypassChip(
                            label = "Float64",
                            selected = config.bitPerfectUnbypassFloat64,
                            onToggle = { viewModel.setBitPerfectUnbypassFloat64(it) }
                        )
                    }

                    Text(
                        "Enabling unbypass options allows specific DSP effects to run even in Bit-Perfect mode. If all are enabled, Bit-Perfect mode will automatically turn off.",
                        color = TextWhite.copy(0.45f),
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
            }
        }
    }
}


@Composable
private fun UnbypassChip(
    label: String,
    selected: Boolean,
    onToggle: (Boolean) -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = { onToggle(!selected) },
        label = {
            Text(
                label,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) Color.Black else Color.White.copy(0.6f)
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = PremiumAccent,
            containerColor = Color.White.copy(0.05f)
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = Color.White.copy(0.1f),
            selectedBorderColor = PremiumAccent
        )
    )
}


@Composable
private fun PremiumChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val scale by animateFloatAsState(if (selected) 1.05f else 1f, label = "scale")

    Box(
        modifier = modifier
            .widthIn(min = 64.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(
                if (selected) Brush.verticalGradient(listOf(PrimaryCyan.copy(0.15f), Color.Black.copy(0.8f)))
                else Brush.verticalGradient(listOf(Color.White.copy(0.03f), Color.Transparent))
            )
            .border(
                width = 1.dp,
                brush = if (selected)
                    Brush.verticalGradient(listOf(PrimaryCyan, PrimaryCyan.copy(0.4f)))
                else
                    Brush.verticalGradient(listOf(Color.White.copy(0.08f), Color.Transparent)),
                shape = CircleShape
            )
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) PrimaryCyan else TextWhite.copy(0.45f),
            style = TextStyle(
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Black else FontWeight.Bold,
                fontFamily = appFontFamily,
                letterSpacing = 0.5.sp
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun DvcCard(uiState: PlayerUiState, viewModel: PlayerViewModel) {
    val config = uiState.dsp.config
    val isActive = config.dvcEnabled

    SettingsSection(
        title = "DIRECT VOLUME CONTROL (DVC)",
        icon = Icons.Rounded.VolumeUp,
        isActive = isActive,
        subtitle = if (isActive) "Hardware-level volume control active"
        else "Direct access to device volume",
        headerActions = {
            PremiumSwitch(
                checked = isActive,
                onCheckedChange = { viewModel.setDvcEnabled(it) }
            )
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Hybrid RMS Leveler + 20ms Lookahead Limiter",
                    color = TextWhite.copy(0.7f),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Normal
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "RMS DVC",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "RMS-based dynamic volume leveling",
                            color = Color.White.copy(0.5f),
                            fontSize = 11.sp
                        )
                    }
                    PremiumSwitch(
                        checked = config.rmsDvcEnabled,
                        onCheckedChange = { viewModel.setRmsDvcEnabled(it) }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "RMS LEVELER",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Automatic volume balancing (Gain reduction)",
                            color = Color.White.copy(0.5f),
                            fontSize = 11.sp
                        )
                    }
                    PremiumSwitch(
                        checked = config.rmsLevelerEnabled,
                        onCheckedChange = { viewModel.setRmsLevelerEnabled(it) }
                    )
                }

                HorizontalDivider(color = Color.White.copy(0.05f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Headroom Management",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Prevents digital clipping from EQ/tone gains",
                            color = Color.White.copy(0.5f),
                            fontSize = 11.sp
                        )
                    }
                    PremiumSwitch(
                        checked = config.headroomManagementEnabled,
                        onCheckedChange = { viewModel.setHeadroomManagement(it) }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Compensate DVC Volume",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Enable if you experience unexpectedly low volume on Android 15+ in DVC mode.",
                            color = Color.White.copy(0.5f),
                            fontSize = 11.sp
                        )
                    }
                    PremiumSwitch(
                        checked = config.compensateDvcVolumeEnabled,
                        onCheckedChange = { viewModel.setCompensateDvcVolumeEnabled(it) }
                    )
                }


                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "No Headroom Gain",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Don't reduce output gain when DVC is disabled. May cause distortion for high EQ/tone gains.",
                            color = Color.White.copy(0.5f),
                            fontSize = 11.sp
                        )
                    }
                    PremiumSwitch(
                        checked = config.noHeadroomGainEnabled,
                        onCheckedChange = { viewModel.setNoHeadroomGainEnabled(it) }
                    )
                }
            }

            if (isActive) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "DVC MODE",
                        color = PrimaryCyan.copy(0.8f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DvcMode.entries.forEach { mode ->
                            val isSelected = config.dvcMode == mode
                            PremiumChip(
                                selected = isSelected,
                                onClick = { viewModel.setDvcMode(mode) },
                                label = mode.displayName
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    DspSliderRow(
                        title = "DVC Level",
                        value = config.dvcLevel,
                        range = 0f..1f,
                        enabled = true,
                        valueText = { "${(it * 100).toInt()}%" },
                        onValueChange = viewModel::setDvcLevel
                    )
                }
            }




        }
    }
}


@Composable
private fun SoxrQualityCard(uiState: PlayerUiState, viewModel: PlayerViewModel) {
    val haptic = LocalHapticFeedback.current
    val config = uiState.dsp.config
    val isResamplerOn = config.highQualityResampler
    val isResampling = uiState.inputSampleRate != uiState.outputSampleRate
    val isBypassed = config.bitPerfectEnabled && !config.bitPerfectUnbypassResample && !config.bitPerfectUnbypassSoxr
    val canChange = isResamplerOn && !isBypassed

    SettingsSection(
        title = "SOXR RESAMPLER QUALITY",
        icon = Icons.Rounded.HighQuality,
        isActive = isResampling && canChange,
        subtitle = if (isResampling)
            "${uiState.inputSampleRate / 1000}kHz → ${uiState.outputSampleRate / 1000}kHz active"
        else
            "No resampling — source matches output rate",
        headerActions = {
            if (!canChange) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(BxRadius.Xs))
                        .background(Color.White.copy(0.05f))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        if (isBypassed) "BYPASSED" else "OFF",
                        color = TextWhite.copy(0.3f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(BxRadius.Xs))
                        .background(PrimaryCyan.copy(0.15f))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        config.soxrQuality.displayName.uppercase(),
                        color = PrimaryCyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    ) {
        BitPerfectUnbypassRow(
            label = "SoXR quality",
            bitPerfectEnabled = config.bitPerfectEnabled,
            checked = config.bitPerfectUnbypassSoxr,
            onCheckedChange = { viewModel.setBitPerfectUnbypassSoxr(it) }
        )
        val qualities = SoxrQualityEnum.entries
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            qualities.forEach { quality ->
                val isSelected = config.soxrQuality == quality
                val background = if (isSelected && canChange) {
                    Brush.linearGradient(listOf(Color.Black, Color.Black))
                } else {
                    Brush.linearGradient(listOf(bgTone(0xFF1A232D), bgTone(0xFF1A232D)))
                }

                Box(
                    modifier = Modifier
                        .widthIn(min = 80.dp)
                        .graphicsLayer {
                            scaleX = if (isSelected && canChange) 1.05f else 1f
                            scaleY = if (isSelected && canChange) 1.05f else 1f
                        }
                        .clip(RoundedCornerShape(BxRadius.Lg))
                        .background(
                            if (isSelected && canChange) Brush.verticalGradient(listOf(PrimaryCyan.copy(0.15f), Color.Black.copy(0.8f)))
                            else Brush.verticalGradient(listOf(Color.White.copy(0.03f), Color.Transparent))
                        )
                        .border(
                            width = 1.dp,
                            brush = if (isSelected && canChange)
                                Brush.verticalGradient(listOf(PrimaryCyan, PrimaryCyan.copy(0.4f)))
                            else
                                Brush.verticalGradient(listOf(Color.White.copy(0.08f), Color.Transparent)),
                            shape = RoundedCornerShape(BxRadius.Lg)
                        )
                        .clickable(enabled = canChange) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.setSoxrQuality(quality)
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            quality.displayName.uppercase(),
                            color = if (isSelected && canChange) PrimaryCyan else TextWhite.copy(if (canChange) 0.5f else 0.2f),
                            style = TextStyle(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.5.sp,
                                fontFamily = appFontFamily
                            )
                        )
                        Text(
                            when (quality) {
                                SoxrQualityEnum.QUICK    -> "Lowest CPU"
                                SoxrQualityEnum.LOW      -> "Light"
                                SoxrQualityEnum.MEDIUM   -> "Balanced"
                                SoxrQualityEnum.HIGH     -> "Recommended"
                                SoxrQualityEnum.VERY_HIGH -> "Max quality"
                            },
                            color = if (isSelected && canChange) PrimaryCyan.copy(0.6f) else TextWhite.copy(if (canChange) 0.35f else 0.1f),
                            style = TextStyle(
                                fontFamily = appFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }
        }

        // Filter phase. SoXR's Quick preset is plain cubic interpolation, which has no filter to change.
        val canChangePhase = canChange && config.soxrQuality != SoxrQualityEnum.QUICK
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Filter phase", color = TextWhite.copy(if (canChangePhase) 0.8f else 0.3f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoxrPhase.entries.forEach { phase ->
                    val isSelected = config.soxrPhase == phase && canChangePhase
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(BxRadius.Sm))
                            .background(if (isSelected) PrimaryCyan.copy(0.15f) else Color.White.copy(0.04f))
                            .border(1.dp, if (isSelected) PrimaryCyan else Color.White.copy(0.08f), RoundedCornerShape(BxRadius.Sm))
                            .selectable(selected = isSelected, enabled = canChangePhase, role = Role.RadioButton) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.setSoxrPhase(phase)
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            phase.displayName,
                            color = if (isSelected) PrimaryCyan else TextWhite.copy(if (canChangePhase) 0.6f else 0.2f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
            Text(
                if (config.soxrQuality == SoxrQualityEnum.QUICK) "Quick quality has no filter phase."
                else when (config.soxrPhase) {
                    SoxrPhase.LINEAR -> "Exact timing; faint ringing before and after sharp sounds."
                    SoxrPhase.INTERMEDIATE -> "Less ringing before sharp sounds."
                    SoxrPhase.MINIMUM -> "No ringing before sharp sounds; highs arrive slightly later."
                },
                color = TextWhite.copy(if (canChangePhase) 0.5f else 0.2f),
                fontSize = 11.sp,
                lineHeight = 15.sp
            )
        }

        if (config.soxrQuality == SoxrQualityEnum.VERY_HIGH && isResamplerOn && !config.bitPerfectEnabled) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(BxRadius.Sm))
                    .background(PrimaryCyan.copy(0.05f))
                    .border(1.dp, PrimaryCyan.copy(0.15f), RoundedCornerShape(BxRadius.Sm))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Icon(Icons.Rounded.Info, null, tint = PrimaryCyan, modifier = Modifier.size(16.dp))
                Text(
                    "Very High quality uses significant CPU. Monitor for underruns.",
                    color = TextWhite.copy(0.8f),
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }
        }
    }
}



@Composable
private fun Float64Card(uiState: PlayerUiState, viewModel: PlayerViewModel) {
    val config = uiState.dsp.config
    val isActive = config.float64Enabled
    val isBypassed = config.bitPerfectEnabled && !config.bitPerfectUnbypassFloat64

    SettingsSection(
        title = "FLOAT64 PROCESSING",
        icon = Icons.Rounded.PrecisionManufacturing,
        isActive = isActive && !isBypassed,
        subtitle = when {
            isBypassed -> "Inactive — DSP bypassed in Bit-Perfect mode"
            isActive   -> "64-bit internal precision active"
            else       -> "64-bit math inside DSP chain"
        },
        headerActions = {
            if (isBypassed) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.White.copy(0.05f))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        "BYPASSED",
                        color = Color.White.copy(0.3f),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            } else {
                PremiumSwitch(
                    checked = isActive,
                    onCheckedChange = {
                        viewModel.setFloat64Enabled(it)
                    }
                )
            }
        }
    ) {
        BitPerfectUnbypassRow(
            label = "Float64 processing",
            bitPerfectEnabled = config.bitPerfectEnabled,
            checked = config.bitPerfectUnbypassFloat64,
            onCheckedChange = { viewModel.setBitPerfectUnbypassFloat64(it) }
        )
        if (isActive && !isBypassed) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(BxRadius.Xs))
                    .background(Color(0xFFFF8800).copy(0.07f))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Icon(
                    Icons.Rounded.Info,
                    null,
                    tint = Color(0xFFFF8800),
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    "Doubles CPU load on the DSP chain. Audible mainly on EQ and reverb.",
                    color = Color(0xFFFF8800).copy(0.85f),
                    fontSize = 9.sp
                )
            }
        }
    }
}


@Composable
private fun DitherCard(uiState: PlayerUiState, viewModel: PlayerViewModel) {
    val haptic = LocalHapticFeedback.current
    val config = uiState.dsp.config
    val currentType = config.ditherType
    val isBypassed = config.bitPerfectEnabled && !config.bitPerfectUnbypassDithering
    val isHighBitDepth = uiState.outputBitDepth >= 32

    SettingsSection(
        title = "DITHERING",
        icon = Icons.Rounded.Waves,
        isActive = config.ditherEnabled && !isBypassed,
        subtitle = when {
            isBypassed -> "Inactive — DSP bypassed"
            isHighBitDepth -> "Not required for 32-bit output — will be skipped"
            !config.ditherEnabled || currentType == DitherType.NONE -> "Dither disabled"
            else -> "${currentType.displayName} active (${uiState.outputBitDepth}-bit)"
        },
        headerActions = {
            if (!isBypassed) {
                PremiumSwitch(
                    checked = config.ditherEnabled,
                    onCheckedChange = { viewModel.setDitherEnabled(it) }
                )
            } else {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(BxRadius.Xs))
                        .background(Color.White.copy(0.05f))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        "BYPASSED",
                        color = TextWhite.copy(0.3f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    ) {
        BitPerfectUnbypassRow(
            label = "Dithering",
            bitPerfectEnabled = config.bitPerfectEnabled,
            checked = config.bitPerfectUnbypassDithering,
            onCheckedChange = { viewModel.setBitPerfectUnbypassDithering(it) }
        )
        val types = DitherType.entries.filter { it != DitherType.NONE }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            types.forEach { type ->
                val isSelected = currentType == type
                val canSelect = !isBypassed && config.ditherEnabled

                val background = if (isSelected && canSelect) {
                    Brush.linearGradient(listOf(Color.Black, Color.Black))
                } else {
                    Brush.linearGradient(listOf(bgTone(0xFF1A232D), bgTone(0xFF1A232D)))
                }

                Box(
                    modifier = Modifier
                        .widthIn(min = 80.dp)
                        .graphicsLayer {
                            scaleX = if (isSelected && canSelect) 1.05f else 1f
                            scaleY = if (isSelected && canSelect) 1.05f else 1f
                        }
                        .clip(RoundedCornerShape(BxRadius.Lg))
                        .background(
                            if (isSelected && canSelect) Brush.verticalGradient(listOf(PrimaryCyan.copy(0.15f), Color.Black.copy(0.8f)))
                            else Brush.verticalGradient(listOf(Color.White.copy(0.03f), Color.Transparent))
                        )
                        .border(
                            width = 1.dp,
                            brush = if (isSelected && canSelect)
                                Brush.verticalGradient(listOf(PrimaryCyan, PrimaryCyan.copy(0.4f)))
                            else
                                Brush.verticalGradient(listOf(Color.White.copy(0.08f), Color.Transparent)),
                            shape = RoundedCornerShape(BxRadius.Lg)
                        )
                        .clickable(enabled = canSelect) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.setDitherType(type)
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            type.displayName.uppercase(),
                            color = if (isSelected && canSelect) PrimaryCyan else TextWhite.copy(if (canSelect) 0.5f else 0.2f),
                            style = TextStyle(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.5.sp,
                                fontFamily = appFontFamily
                            )
                        )
                        Text(
                            when (type) {
                                DitherType.TPDF -> "Standard"
                                DitherType.SHAPED -> "Low noise"
                                DitherType.HIGHPASS -> "Optimal"
                                else -> ""
                            },
                            color = if (isSelected && canSelect) PrimaryCyan.copy(0.6f) else TextWhite.copy(if (canSelect) 0.35f else 0.1f),
                            style = TextStyle(
                                fontFamily = appFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }


        }
    }
}


@Composable
private fun LimiterCard(
    uiState: PlayerUiState,
    viewModel: PlayerViewModel,
    onEditValue: (EditingValue) -> Unit
) {
    val config = uiState.dsp.config
    val isBypassed = config.bitPerfectEnabled && !config.bitPerfectUnbypassLimiter
    val isActive = (config.limiterEnabled || config.softLimiterEnabled) && !isBypassed

    val subtitle = when {
        isBypassed -> "Inactive — DSP bypassed"
        config.softLimiterEnabled -> "Soft Saturation active (fatigue-free)"
        config.limiterEnabled -> "Peak Limiter active (protection)"
        else -> "Digital clipping protection"
    }

    SettingsSection(
        title = "LIMITER & SATURATION",
        icon = Icons.Rounded.Security,
        isActive = isActive,
        subtitle = null,
        headerActions = {
            if (isActive) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(BxRadius.Xs))
                        .background(PremiumAccent.copy(0.15f))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        if (config.limiterEnabled) {
                            "%.1f dB · %.0fms".format(config.limiterThresholdDb, config.limiterReleaseMs)
                        } else {
                            "SATURATION"
                        },
                        color = PremiumAccent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            BitPerfectUnbypassRow(
                label = "Limiter",
                bitPerfectEnabled = config.bitPerfectEnabled,
                checked = config.bitPerfectUnbypassLimiter,
                onCheckedChange = { viewModel.setBitPerfectUnbypassLimiter(it) }
            )
            Text(
                "Smooth Soft-Knee + Dynamic Peak Protection",
                color = Color.White.copy(0.5f),
                fontSize = 11.sp,
                fontStyle = FontStyle.Italic
            )

            if (!isBypassed) {
                // 1. Soft Limiter (Saturation)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Soft Limiter", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("Gentle rounding for fatigue-free listening", color = Color.White.copy(0.5f), fontSize = 11.sp)
                    }
                    PremiumSwitch(
                        checked = config.softLimiterEnabled,
                        onCheckedChange = { viewModel.setSoftLimiterEnabled(it) }
                    )
                }

                HorizontalDivider(color = Color.White.copy(0.05f))

                // 2. Peak Limiter
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Peak Limiter", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("Hard lookahead transient protection", color = Color.White.copy(0.5f), fontSize = 11.sp)
                    }
                    PremiumSwitch(
                        checked = config.limiterEnabled,
                        onCheckedChange = { viewModel.setLimiterEnabled(it) }
                    )
                }

                if (config.limiterEnabled) {
                    HorizontalDivider(color = Color.White.copy(0.05f))

                    // 3. Special Mode: disables the soft knee + attack/release
                    // smoothing, so the limiter only clamps true peaks.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Special Mode", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Off = musical soft-knee + smoothed release. On = clamps peaks only, no coloration.",
                                color = Color.White.copy(0.5f),
                                fontSize = 11.sp
                            )
                        }
                        PremiumSwitch(
                            checked = config.limiterHardModeEnabled,
                            onCheckedChange = { viewModel.setLimiterHardModeEnabled(it) }
                        )
                    }
                }

                if (config.limiterEnabled) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(BxRadius.Sm))
                            .background(Color.White.copy(0.03f))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (config.limiterHardModeEnabled) {
                            Text(
                                "Attack/Release are ignored in Special Mode (gain snaps instantly). Threshold still sets the clamp ceiling.",
                                color = Color.White.copy(0.4f),
                                fontSize = 10.sp,
                                fontStyle = FontStyle.Italic
                            )
                        }
                        LimiterSlider(
                            label = "Threshold",
                            value = config.limiterThresholdDb,
                            range = -6f..0f,
                            unit = "dB",
                            onValueChange = viewModel::setLimiterThresholdDb,
                            onLongPress = {
                                onEditValue(EditingValue("Threshold", config.limiterThresholdDb, -6f..0f, viewModel::setLimiterThresholdDb))
                            }
                        )
                        LimiterSlider(
                            label = "Attack",
                            value = config.limiterAttackMs,
                            range = 0.1f..10f,
                            unit = "ms",
                            onValueChange = viewModel::setLimiterAttackMs,
                            onLongPress = {
                                onEditValue(EditingValue("Attack", config.limiterAttackMs, 0.1f..10f, viewModel::setLimiterAttackMs))
                            }
                        )
                        LimiterSlider(
                            label = "Release",
                            value = config.limiterReleaseMs,
                            range = 10f..200f,
                            unit = "ms",
                            onValueChange = viewModel::setLimiterReleaseMs,
                            onLongPress = {
                                onEditValue(EditingValue("Release", config.limiterReleaseMs, 10f..200f, viewModel::setLimiterReleaseMs))
                            }
                        )
                    }
                }
            }

            // Move limiter subtitle below text
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                color = Color.White.copy(0.45f),
                fontSize = 11.sp,
                lineHeight = 15.sp
            )
        }
    }
}


@Composable
private fun LimiterSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    unit: String,
    onValueChange: (Float) -> Unit,
    onLongPress: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 1.02f else 1f,
        animationSpec = tween(220, easing = EaseInOutCubic),
        label = "SliderScale"
    )

    Column(
        modifier = Modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                label.uppercase(Locale.getDefault()),
                color = Color.White.copy(0.5f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                if (unit == "dB") "%.1f %s".format(value, unit) else "%.0f %s".format(value, unit),
                color = PremiumAccent,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { onLongPress() }
            )
        }
        PremiumSlider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            interactionSource = interactionSource,
            accentColor = PremiumAccent,
            modifier = Modifier.height(32.dp)
        )
    }
}


@Composable
fun ReplayGainContent(
    uiState: PlayerUiState,
    viewModel: PlayerViewModel,
    onEditValue: (EditingValue) -> Unit
) {
    val config = uiState.dsp.config
    SettingsSection(
        title = "REPLAY GAIN",
        icon = Icons.AutoMirrored.Rounded.VolumeUp,
        isActive = config.replayGainEnabled,
        headerActions = {
            PremiumSwitch(
                checked = config.replayGainEnabled,
                onCheckedChange = { viewModel.setReplayGainEnabled(it) }
            )
        }
    ) {
        Column(modifier = Modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Column {
                Text(
                    "PROCESSING MODE",
                    color = PrimaryCyan.copy(if (config.replayGainEnabled) 0.8f else 0.3f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    com.beatraxus.app.model.ReplayGainOption.entries.forEach { option ->
                        val isSelected = config.replayGainOption == option
                        PremiumChip(
                            selected = isSelected,
                            onClick = { viewModel.setReplayGainOption(option) },
                            label = option.displayName
                        )
                    }
                }
            }

            Column {
                Text(
                    "SOURCE",
                    color = PrimaryCyan.copy(if (config.replayGainEnabled) 0.8f else 0.3f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    com.beatraxus.app.model.ReplayGainSource.entries.forEach { source ->
                        val isSelected = config.replayGainSource == source
                        Box(modifier = Modifier.weight(1f)) {
                            PremiumChip(
                                selected = isSelected,
                                onClick = { viewModel.setReplayGainSource(source) },
                                label = source.displayName,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            DspSliderRow(
                title = "Pre-amplification",
                value = config.replayGainPreamp,
                range = -15f..15f,
                enabled = config.replayGainEnabled,
                valueText = { String.format(Locale.getDefault(), "%.1f dB", it) },
                onValueChange = viewModel::setReplayGainPreamp,
                onValueClick = {
                    onEditValue(EditingValue("Pre-amplification", config.replayGainPreamp, -15f..15f, viewModel::setReplayGainPreamp))
                }
            )

            if (!config.replayGainEnabled) {
                Text(
                    "Normalizes volume across tracks based on embedded ReplayGain tags. Prevents sudden volume jumps between albums.",
                    color = TextWhite.copy(0.5f),
                    fontSize = 14.sp,
                    lineHeight = 18.sp
                )
            }
        }
    }
}


@Composable
fun FolderManagedItem(
    path: String,
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconColor: Color,
    count: Int? = null,
    onRemove: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(BxRadius.Md),
        color = Color.White.copy(0.04f),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(0.07f)),
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                detectTapGestures(
                    onLongPress = { showMenu = true }
                )
            }
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(BxRadius.Sm))
                    .background(iconColor.copy(0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    null,
                    tint = iconColor,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        title,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (count != null) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "($count)",
                            color = iconColor.copy(alpha = 0.7f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Text(
                    subtitle,
                    color = Color.White.copy(0.35f),
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }

            Box {
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Rounded.MoreVert,
                        null,
                        tint = Color.White.copy(0.4f),
                        modifier = Modifier.size(16.dp)
                    )
                }
                
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                    modifier = Modifier.background(BgDialog)
                ) {
                    DropdownMenuItem(
                        text = { Text("Remove Folder", color = Color.Red) },
                        leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = Color.Red) },
                        onClick = {
                            showMenu = false
                            onRemove()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryStatItem(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    count: Int,
    label: String,
    backgroundColor: Color,
    iconColor: Color
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(BxRadius.Lg))
            .background(Color.White.copy(0.03f))
            .border(
                width = 0.8.dp,
                brush = Brush.verticalGradient(
                    listOf(iconColor.copy(alpha = 0.2f), Color.Transparent)
                ),
                shape = RoundedCornerShape(BxRadius.Lg)
            )
            .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .glassIconBackground(
                    backgroundColor = backgroundColor.copy(alpha = 0.08f),
                    shape = CircleShape,
                    borderColor = backgroundColor.copy(alpha = 0.15f)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = count.toString(),
            color = Color.White,
            style = TextStyle(
                fontSize = 18.sp,
                fontWeight = FontWeight.Black,
                fontFamily = appFontFamily
            )
        )
        Text(
            text = label,
            color = Color.White.copy(0.45f),
            style = TextStyle(
                fontFamily = appFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp
            )
        )
    }
}

@Composable
fun LibraryContent(uiState: PlayerUiState, viewModel: PlayerViewModel, onShowInfo: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(BxRadius.Md))
                .background(
                    Brush.linearGradient(
                        listOf(PremiumAccent.copy(0.12f), Color(0xFF0066FF).copy(0.08f))
                    )
                )
                .border(
                    0.8.dp,
                    Brush.linearGradient(
                        listOf(PremiumAccent.copy(0.4f), Color(0xFF0066FF).copy(0.3f))
                    ),
                    RoundedCornerShape(BxRadius.Md)
                )
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    viewModel.startFullScan()
                }
                .padding(vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.Sync, null, tint = PremiumAccent, modifier = Modifier.size(18.dp))
                Text(
                    "Full Rescan Library",
                    color = PremiumAccent,
                    style = TextStyle(fontFamily = appFontFamily, fontWeight = FontWeight.Black, fontSize = 14.sp, letterSpacing = 0.5.sp)
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(BxRadius.Md))
                    .background(Color.White.copy(0.03f))
                    .border(0.8.dp, Color.White.copy(0.08f), RoundedCornerShape(BxRadius.Md))
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.quickScan()
                    }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.Search, null, tint = Color.White.copy(0.6f), modifier = Modifier.size(18.dp))
                    Text(
                        "Quick Scan",
                        color = Color.White.copy(0.7f),
                        style = TextStyle(fontFamily = appFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    )
                }
            }

            if (uiState.isLoadingLibrary) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .padding(horizontal = 4.dp),
                    color = PremiumAccent,
                    trackColor = Color.Transparent
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LibraryStatItem(
                modifier = Modifier.weight(1f),
                icon = Icons.Rounded.MusicNote,
                count = uiState.scanCount,
                label = "Songs",
                backgroundColor = Color(0xFF0A84FF),
                iconColor = Color(0xFF0A84FF)
            )
            LibraryStatItem(
                modifier = Modifier.weight(1f),
                icon = Icons.Rounded.Album,
                count = uiState.albumCount,
                label = "Albums",
                backgroundColor = Color(0xFFFF2D55),
                iconColor = Color(0xFFFF2D55)
            )
            LibraryStatItem(
                modifier = Modifier.weight(1f),
                icon = Icons.Rounded.Person,
                count = uiState.artistCount,
                label = "Artists",
                backgroundColor = Color(0xFF30D158),
                iconColor = Color(0xFF30D158)
            )
        }

        val error = uiState.errorMessage
        if (error != null) {
            Text(
                error,
                color = if (error.contains("failed", ignoreCase = true)) Color.Red else PremiumAccent,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 8.dp, start = 4.dp)
            )
        }

        Spacer(Modifier.height(16.dp))

        LosslessCheckCard(viewModel)

        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Original Quality Album Art", color = Color.White, fontSize = 16.sp)
                Spacer(Modifier.width(4.dp))
                IconButton(
                    onClick = onShowInfo,
                    modifier = Modifier.size(20.dp)
                ) {
                    Icon(
                        Icons.Rounded.Info,
                        contentDescription = "Info",
                        tint = Color.White.copy(0.4f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            PremiumSwitch(
                checked = uiState.useOriginalQualityArt,
                onCheckedChange = { viewModel.setUseOriginalQualityArt(it) }
            )
        }

        Spacer(Modifier.height(20.dp))

        HorizontalDivider(color = Color.White.copy(0.06f))

        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    "Music Folders",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "${uiState.musicFolders.size} folder${if (uiState.musicFolders.size != 1) "s" else ""} indexed",
                    color = Color.White.copy(0.45f),
                    fontSize = 11.sp
                )
            }
            Surface(
                onClick = { viewModel.openFolderPicker() },
                shape = RoundedCornerShape(BxRadius.Sm),
                color = PremiumAccent.copy(0.12f),
                border = androidx.compose.foundation.BorderStroke(1.dp, PremiumAccent.copy(0.3f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Rounded.CreateNewFolder,
                        null,
                        tint = PremiumAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text("Add Folder", color = PremiumAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        if (uiState.musicFolders.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(BxRadius.Md),
                color = Color.White.copy(0.03f),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(0.06f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        Icons.Rounded.FolderOpen,
                        null,
                        tint = Color.White.copy(0.25f),
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        "No folders added. Tap 'Add Folder' to select your music location.",
                        color = Color.White.copy(0.35f),
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }
            }
        } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                uiState.musicFolders.forEachIndexed { index, folder ->
                    FolderManagedItem(
                        path = folder,
                        title = folder.substringAfterLast("/"),
                        subtitle = folder,
                        icon = Icons.Rounded.Folder,
                        iconColor = PremiumAccent,
                        count = uiState.musicFolderStats[folder],
                        onRemove = { viewModel.removeMusicFolder(folder) }
                    )
                }
            }
        }

        if (uiState.blockedFolders.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            HorizontalDivider(color = Color.White.copy(0.06f))
            Spacer(Modifier.height(16.dp))

            Column {
                Text(
                    "Excluded Folders",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "These folders are ignored during scanning.",
                    color = Color.White.copy(0.45f),
                    fontSize = 11.sp
                )
            }

            Spacer(Modifier.height(12.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                uiState.blockedFolders.forEach { folder ->
                    Surface(
                        shape = RoundedCornerShape(BxRadius.Md),
                        color = Color.White.copy(0.04f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(0.07f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(BxRadius.Sm))
                                    .background(Color.White.copy(0.05f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.FolderOff,
                                    null,
                                    tint = Color.White.copy(0.4f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    folder.substringAfterLast("/"),
                                    color = Color.White.copy(0.6f),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                                Text(
                                    folder,
                                    color = Color.White.copy(0.35f),
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    viewModel.unblockMusicFolder(folder)
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.AddCircleOutline,
                                    null,
                                    tint = PremiumAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Audio feature 13: minimum song length and hidden songs
        Spacer(Modifier.height(24.dp))
        HorizontalDivider(color = Color.White.copy(0.06f))
        Spacer(Modifier.height(16.dp))
        SongFiltersSection(uiState, viewModel)

        // Video Folders Section
        val videoFolders by viewModel.videoFolders.collectAsStateWithLifecycle()
        Spacer(Modifier.height(24.dp))
        HorizontalDivider(color = Color.White.copy(0.06f))
        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    "Video Folders",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "${videoFolders.size} folder${if (videoFolders.size != 1) "s" else ""} containing videos",
                    color = Color.White.copy(0.45f),
                    fontSize = 11.sp
                )
            }
            Surface(
                onClick = { viewModel.openVideoFolderPicker() },
                shape = RoundedCornerShape(BxRadius.Sm),
                color = Color(0xFF00E5FF).copy(0.12f),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF00E5FF).copy(0.3f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Rounded.VideoCall,
                        null,
                        tint = Color(0xFF00E5FF),
                        modifier = Modifier.size(16.dp)
                    )
                    Text("Add Folder", color = Color(0xFF00E5FF), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        if (videoFolders.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(BxRadius.Md),
                color = Color.White.copy(0.03f),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(0.06f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        Icons.Rounded.MovieFilter,
                        null,
                        tint = Color.White.copy(0.25f),
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        "No video folders added. Tap 'Add Folder' to select your video location.",
                        color = Color.White.copy(0.35f),
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                videoFolders.forEach { folder ->
                    FolderManagedItem(
                        path = folder.path,
                        title = folder.name,
                        subtitle = folder.path,
                        icon = Icons.Rounded.Movie,
                        iconColor = Color(0xFF00E5FF),
                        count = folder.videoCount,
                        onRemove = { viewModel.removeVideoFolder(folder.path) }
                    )
                }
            }
        }
    }
}


@Composable
fun CloudContent(
    uiState: PlayerUiState,
    viewModel: PlayerViewModel,
    onRequestGDriveAccount: () -> Unit,
    onNavigateToGDriveSettings: () -> Unit,
    onNavigateToTelegramCloud: () -> Unit,
    onNavigateToDropboxSettings: () -> Unit,
    onNavigateToBoxSettings: () -> Unit,
    onNavigateToNextcloudSettings: () -> Unit
) {
    val driveAccounts = uiState.driveAccounts
    val dropboxAccounts = uiState.dropboxAccounts
    val boxAccounts = uiState.boxAccounts
    val nextcloudAccounts = uiState.nextcloudAccounts

    var dropboxQuery by remember { mutableStateOf("") }
    var boxQuery by remember { mutableStateOf("") }
    var showNextcloudDialog by remember { mutableStateOf(false) }
    var showSmbDialog by remember { mutableStateOf(false) }
    var showFtpDialog by remember { mutableStateOf(false) }
    var showDropboxLoginOptions by remember { mutableStateOf(false) }

    if (showNextcloudDialog) {
        NextcloudLoginDialog(
            onDismiss = { showNextcloudDialog = false },
            onConfirm = { server, user, pass ->
                viewModel.addNextcloudAccount(server, user, pass)
                showNextcloudDialog = false
            }
        )
    }

    if (showDropboxLoginOptions) {
        val dropboxContext = LocalContext.current
        DropboxLoginOptionsDialog(
            onDismiss = { showDropboxLoginOptions = false },
            onChooseEmail = {
                showDropboxLoginOptions = false
                viewModel.startDropboxLogin(dropboxContext, preferGoogle = false)
            },
            onChooseGoogle = {
                showDropboxLoginOptions = false
                viewModel.startDropboxLogin(dropboxContext, preferGoogle = true)
            }
        )
    }

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // --- GOOGLE DRIVE ---
        SettingsSection(
            title = "GOOGLE DRIVE",
            icon = Icons.Rounded.Cloud,
            isActive = true,
            subtitle = "Enrichment rules, network and data saver",
            accentColor = Color(0xFF34A853)
        ) {
            AddCloudAccountButton(
                text = "Add Google Drive Account",
                onClick = onRequestGDriveAccount
            )

            val error = uiState.driveErrorMessage
            val status = uiState.enrichmentStatus

            if (error != null) {
                Text(
                    text = error,
                    color = if (error.contains("failed", ignoreCase = true)) Color.Red else Color(0xFF34A853),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                )
            } else if (status != null && driveAccounts.any { it.email == uiState.selectedCloudEmail }) {
                Text(
                    text = status,
                    color = Color(0xFF34A853),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                )
            }

            if (driveAccounts.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                driveAccounts.forEach { account ->
                    CloudAccountRow(
                        name = account.accountName,
                        email = account.email,
                        enabled = account.enabled,
                        icon = Icons.Rounded.Person,
                        iconColor = Color(0xFF34A853),
                        onSync = { viewModel.scanDriveAccount(account.email) },
                        onToggle = { enabled -> viewModel.toggleDriveAccountEnabled(account.email, enabled) },
                        onRemove = { viewModel.removeDriveAccount(account.email) }
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(0.08f), modifier = Modifier.padding(vertical = 8.dp))

            CloudSettingsButton(
                title = "GDrive Settings",
                subtitle = "Network, data saver and sync options",
                icon = Icons.Rounded.Settings,
                accentColor = Color(0xFF34A853),
                onClick = onNavigateToGDriveSettings
            )
        }

        // --- DROPBOX ---
        SettingsSection(
            title = "DROPBOX",
            icon = Icons.Rounded.CloudQueue,
            isActive = true,
            subtitle = "Enrichment rules, network and data saver",
            accentColor = Color(0xFF0061FF)
        ) {
            AddCloudAccountButton(
                text = "Add Dropbox Account",
                onClick = { showDropboxLoginOptions = true }
            )

            val error = uiState.dropboxErrorMessage
            val status = uiState.enrichmentStatus

            if (error != null) {
                Text(
                    text = error,
                    color = if (error.contains("failed", ignoreCase = true)) Color.Red else Color(0xFF0061FF),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                )
            } else if (status != null && dropboxAccounts.any { it.email == uiState.selectedCloudEmail }) {
                Text(
                    text = status,
                    color = Color(0xFF0061FF),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                )
            }

            if (dropboxAccounts.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                dropboxAccounts.forEach { account ->
                    CloudAccountRow(
                        name = account.accountName,
                        email = account.email,
                        enabled = account.enabled,
                        icon = Icons.Rounded.CloudQueue,
                        iconColor = Color(0xFF0061FF),
                        onSync = { viewModel.scanDropboxAccount(account.email) },
                        onToggle = { enabled -> viewModel.toggleDropboxAccountEnabled(account.email, enabled) },
                        onRemove = { viewModel.removeDropboxAccount(account.email) }
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(0.08f), modifier = Modifier.padding(vertical = 8.dp))

            CloudSettingsButton(
                title = "Dropbox Settings",
                subtitle = "Network, data saver and sync options",
                icon = Icons.Rounded.Settings,
                accentColor = Color(0xFF0061FF),
                onClick = onNavigateToDropboxSettings
            )
        }

        // --- BOX ---
        SettingsSection(
            title = "BOX",
            icon = Icons.Rounded.ViewInAr,
            isActive = true,
            subtitle = "Enrichment rules, network and data saver",
            accentColor = Color(0xFF7B1FA2)
        ) {
            val context = LocalContext.current
            AddCloudAccountButton(
                text = "Add Box Account",
                onClick = {
                    val activity = context.findActivity()
                    if (activity != null) viewModel.startBoxLogin(activity)
                }
            )

            uiState.boxErrorMessage?.let { error ->
                Text(
                    text = error,
                    color = if (error.contains("failed", ignoreCase = true)) Color.Red else Color(0xFF7B1FA2),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                )
            }

            if (boxAccounts.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                boxAccounts.forEach { account ->
                    CloudAccountRow(
                        name = account.accountName,
                        email = account.email,
                        enabled = account.enabled,
                        icon = Icons.Rounded.ViewInAr,
                        iconColor = Color(0xFF7B1FA2),
                        onSync = { viewModel.scanBoxAccount(account.email) },
                        onToggle = { enabled -> viewModel.toggleBoxAccountEnabled(account.email, enabled) },
                        onRemove = { viewModel.removeDriveAccount(account.email) }
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(0.08f), modifier = Modifier.padding(vertical = 8.dp))

            CloudSettingsButton(
                title = "Box Settings",
                subtitle = "Network, data saver and sync options",
                icon = Icons.Rounded.Settings,
                accentColor = Color(0xFF7B1FA2),
                onClick = onNavigateToBoxSettings
            )
        }

        // --- NEXTCLOUD ---
        SettingsSection(
            title = "NEXTCLOUD",
            icon = Icons.Rounded.Storage,
            isActive = true,
            subtitle = "Enrichment rules, network and data saver",
            accentColor = Color(0xFF00CED1)
        ) {
            AddCloudAccountButton(
                text = "Add Nextcloud Account",
                onClick = { showNextcloudDialog = true }
            )

            uiState.nextcloudErrorMessage?.let { error ->
                Text(
                    text = error,
                    color = if (error.contains("failed", ignoreCase = true)) Color.Red else Color(0xFF00CED1),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                )
            }

            if (nextcloudAccounts.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                nextcloudAccounts.forEach { account ->
                    CloudAccountRow(
                        name = account.displayName,
                        email = account.username,
                        enabled = account.enabled,
                        icon = Icons.Rounded.Storage,
                        iconColor = Color(0xFF00CED1),
                        onSync = { viewModel.scanNextcloudAccount(account.serverUrl, account.username) },
                        onToggle = { enabled -> viewModel.toggleNextcloudAccountEnabled(account.serverUrl, account.username, enabled) },
                        onRemove = { viewModel.removeNextcloudAccount(account.serverUrl, account.username) }
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(0.08f), modifier = Modifier.padding(vertical = 8.dp))

            CloudSettingsButton(
                title = "Nextcloud Settings",
                subtitle = "Network, data saver and sync options",
                icon = Icons.Rounded.Settings,
                accentColor = Color(0xFF00CED1),
                onClick = onNavigateToNextcloudSettings
            )
        }

        // --- SMB/NAS ---
        SettingsSection(
            title = "SMB / NAS",
            icon = Icons.Rounded.Storage,
            isActive = true,
            subtitle = "Network attached storage (CIFS/SMB)",
            accentColor = Color(0xFF546E7A)
        ) {
            AddCloudAccountButton(
                text = "Add SMB Server",
                onClick = { showSmbDialog = true }
            )

            if (uiState.smbServers.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                uiState.smbServers.forEach { server ->
                    CloudAccountRow(
                        name = server.displayName,
                        email = "${server.host}/${server.shareName}",
                        enabled = server.enabled,
                        icon = Icons.Rounded.Storage,
                        iconColor = Color(0xFF546E7A),
                        onSync = { /* SMB doesn't have a background scan task yet, it browses live */ },
                        onToggle = { enabled -> viewModel.updateSmbServerEnabled(server.id, enabled) },
                        onRemove = { viewModel.removeSmbServer(server.id) }
                    )
                }
            }
        }

        // --- FTP/SFTP ---
        SettingsSection(
            title = "FTP / SFTP",
            icon = Icons.Rounded.Dns,
            isActive = true,
            subtitle = "File transfer protocol servers",
            accentColor = Color(0xFFE91E63)
        ) {
            AddCloudAccountButton(
                text = "Add FTP/SFTP Server",
                onClick = { showFtpDialog = true }
            )

            if (uiState.ftpServers.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                uiState.ftpServers.forEach { server ->
                    CloudAccountRow(
                        name = server.displayName,
                        email = "${server.protocol.name}://${server.host}:${server.port}",
                        enabled = server.enabled,
                        icon = Icons.Rounded.Dns,
                        iconColor = Color.Magenta,
                        onSync = { /* FTP browses live */ },
                        onToggle = { enabled -> viewModel.updateFtpServerEnabled(server.id, enabled) },
                        onRemove = { viewModel.removeFtpServer(server.id) }
                    )
                }
            }
        }

        SettingMenuItem(
            title = "TELEGRAM CHANNELS",
            subtitle = "Access private channels and login to your account",
            icon = Icons.AutoMirrored.Rounded.Send,
            iconColor = PremiumAccent,
            titleFontSize = 14.sp,
            titleFontWeight = FontWeight.Black,
            titleLetterSpacing = 1.2.sp,
            onClick = onNavigateToTelegramCloud
        )
    }

    if (showSmbDialog) {
        com.beatraxus.app.ui.screens.SmbAddServerDialog(
            onDismiss = { showSmbDialog = false },
            onAdd = { server ->
                viewModel.addSmbServer(server)
                showSmbDialog = false
            }
        )
    }

    if (showFtpDialog) {
        com.beatraxus.app.ui.screens.FtpAddServerDialog(
            onDismiss = { showFtpDialog = false },
            onAdd = { server ->
                viewModel.addFtpServer(server)
                showFtpDialog = false
            }
        )
    }
}

@Composable
private fun TelegramLoginCard(uiState: PlayerUiState, viewModel: PlayerViewModel) {
    var countryCode by remember { mutableStateOf("+") }
    var mobileNumber by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    val authState = uiState.telegramAuthState
    val isSubmitting = uiState.isSubmittingTelegram
    val authError = uiState.telegramAuthError

    // When auth state is LoggedOut or WaitPhoneNumber, we are NOT done with phone
    val isPhoneDone = authState !is AuthState.LoggedOut &&
            authState !is AuthState.WaitPhoneNumber &&
            authState !is AuthState.NotReady

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(BxRadius.Sm))
            .background(Color.White.copy(0.04f))
            .padding(12.dp)
            .animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(
                Icons.Rounded.Lock,
                contentDescription = null,
                tint = Color(0xFF2AABEE),
                modifier = Modifier.size(16.dp)
            )
            Text(
                "Telegram Account",
                color = Color(0xFF2AABEE),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            if (authState is AuthState.NotReady) {
                Spacer(Modifier.weight(1f))
                CircularProgressIndicator(modifier = Modifier.size(14.dp), color = Color(0xFF2AABEE), strokeWidth = 2.dp)
            }
        }

        // Error message at the top
        authError?.let {
            Row(
                modifier = Modifier.padding(bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        if (authState is AuthState.Ready) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = Color(0xFF4CAF50), modifier = Modifier.size(16.dp))
                    Text("Authenticated", color = Color(0xFF4CAF50), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        } else if (!uiState.showTelegramPhoneForm) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Login to access private channels and faster downloads.",
                    color = Color.White.copy(0.6f),
                    fontSize = 12.sp
                )
                Button(
                    onClick = { viewModel.showTelegramLoginForm() },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF2AABEE),
                        contentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(BxRadius.Xs),
                    enabled = !isSubmitting
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.Black, strokeWidth = 2.dp)
                    } else {
                        Text("LOGIN WITH TELEGRAM", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            when (authState) {
                is AuthState.Error -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.ErrorOutline, null, tint = Color.Red, modifier = Modifier.size(24.dp))
                        Text(authState.message, color = Color.Red, fontSize = 12.sp, textAlign = TextAlign.Center)
                        Button(
                            onClick = { viewModel.restartTelegramAuth() },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(0.1f))
                        ) {
                            Text("RETRY", color = Color.White)
                        }
                    }
                }
                AuthState.WaitOtherDeviceConfirmation -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Color(0xFF2AABEE), strokeWidth = 2.dp)
                        Text(
                            "Please confirm login on another device or check your Telegram app.",
                            color = Color.White.copy(0.8f),
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                        TextButton(onClick = { viewModel.restartTelegramAuth() }) {
                            Text("CANCEL", color = Color(0xFF2AABEE))
                        }
                    }
                }
                AuthState.WaitEmailAddress, AuthState.WaitEmailCode -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.Email, null, tint = Color(0xFF2AABEE), modifier = Modifier.size(24.dp))
                        Text(
                            "Email-based login is required. This version mainly supports phone login. Please try again with a phone number if possible.",
                            color = Color.White.copy(0.8f),
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                        Button(onClick = { viewModel.restartTelegramAuth() }) {
                            Text("RETRY WITH PHONE")
                        }
                    }
                }
                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = countryCode,
                                onValueChange = {
                                    if (it.startsWith("+")) {
                                        countryCode = it.filter { char -> char == '+' || char.isDigit() }.take(5)
                                    } else if (it.isEmpty()) {
                                        countryCode = "+"
                                    }
                                },
                                label = { Text("Code", maxLines = 1) },
                                modifier = Modifier
                                    .weight(0.35f)
                                    .fillMaxHeight(),
                                enabled = !isSubmitting,
                                readOnly = isPhoneDone,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Next),
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = if (isPhoneDone) Color.White.copy(0.1f) else Color(0xFF2AABEE),
                                    unfocusedBorderColor = Color.White.copy(0.1f),
                                    disabledBorderColor = Color.White.copy(0.1f),
                                    disabledTextColor = Color.White.copy(0.6f),
                                    focusedTextColor = if (isPhoneDone) Color.White.copy(0.6f) else Color.White,
                                    unfocusedTextColor = if (isPhoneDone) Color.White.copy(0.6f) else Color.White
                                )
                            )

                            OutlinedTextField(
                                value = mobileNumber,
                                onValueChange = { mobileNumber = it.filter { char -> char.isDigit() } },
                                label = { Text("Mobile Number", maxLines = 1) },
                                modifier = Modifier
                                    .weight(0.65f)
                                    .fillMaxHeight(),
                                enabled = !isSubmitting,
                                readOnly = isPhoneDone,
                                trailingIcon = {
                                    if (isPhoneDone) {
                                        TextButton(
                                            onClick = {
                                                viewModel.restartTelegramAuth()
                                                countryCode = "+"
                                                mobileNumber = ""
                                                code = ""
                                                password = ""
                                            },
                                            enabled = !isSubmitting
                                        ) {
                                            Text("EDIT", color = Color(0xFF2AABEE), fontWeight = FontWeight.Bold)
                                        }
                                    }
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = {
                                    if (!isPhoneDone && mobileNumber.isNotBlank()) {
                                        viewModel.submitTelegramPhone(countryCode + mobileNumber)
                                    }
                                }),
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = if (isPhoneDone) Color.White.copy(0.1f) else Color(0xFF2AABEE),
                                    unfocusedBorderColor = Color.White.copy(0.1f),
                                    disabledBorderColor = Color.White.copy(0.1f),
                                    disabledTextColor = Color.White.copy(0.6f),
                                    disabledLabelColor = Color.White.copy(0.4f),
                                    focusedTextColor = if (isPhoneDone) Color.White.copy(0.6f) else Color.White,
                                    unfocusedTextColor = if (isPhoneDone) Color.White.copy(0.6f) else Color.White
                                )
                            )
                        }

                        if (!isPhoneDone) {
                            Button(
                                onClick = { viewModel.submitTelegramPhone(countryCode + mobileNumber) },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = mobileNumber.isNotBlank() && !isSubmitting,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF2AABEE),
                                    contentColor = Color.Black
                                )
                            ) {
                                if (isSubmitting) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.Black, strokeWidth = 2.dp)
                                } else {
                                    Text("SEND CODE", color = Color.Black, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        if (isPhoneDone) {
                            val isCodeDone = authState is AuthState.WaitPassword
                            OutlinedTextField(
                                value = code,
                                onValueChange = { code = it },
                                label = { Text("Verification Code") },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !isCodeDone && !isSubmitting,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = { if (!isCodeDone) viewModel.submitTelegramCode(code) }),
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Color(0xFF2AABEE),
                                    unfocusedBorderColor = Color.White.copy(0.1f),
                                    disabledBorderColor = Color.White.copy(0.05f)
                                )
                            )

                            if (!isCodeDone && authState is AuthState.WaitCode) {
                                Button(
                                    onClick = { viewModel.submitTelegramCode(code) },
                                    modifier = Modifier.fillMaxWidth(),
                                    enabled = code.isNotBlank() && !isSubmitting,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF2AABEE),
                                        contentColor = Color.Black
                                    )
                                ) {
                                    if (isSubmitting) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.Black, strokeWidth = 2.dp)
                                    } else {
                                        Text("SUBMIT CODE", color = Color.Black, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        if (authState is AuthState.WaitPassword) {
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = { Text("2FA Password") },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !isSubmitting,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = { viewModel.submitTelegramPassword(password) }),
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Color(0xFF2AABEE),
                                    unfocusedBorderColor = Color.White.copy(0.1f)
                                )
                            )
                            Button(
                                onClick = { viewModel.submitTelegramPassword(password) },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = password.isNotBlank() && !isSubmitting,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF2AABEE),
                                    contentColor = Color.Black
                                )
                            ) {
                                if (isSubmitting) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.Black, strokeWidth = 2.dp)
                                } else {
                                    Text("SUBMIT PASSWORD", color = Color.Black, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}


@Composable
private fun CloudSettingsButton(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color = Color(0xFF1A73E8),
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(BxRadius.Sm))
            .background(Color.White.copy(0.04f))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(accentColor.copy(0.12f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = accentColor, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Color.White.copy(0.5f), fontSize = 11.sp)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Color.White.copy(0.3f), modifier = Modifier.size(16.dp))
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun TelegramChannelRow(
    channel: com.beatraxus.app.model.TelegramChannel,
    onSync: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onRemove: () -> Unit
) {
    var showDelete by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = { },
                onLongClick = { showDelete = !showDelete }
            )
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .background(Color(0xFF2AABEE).copy(0.15f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = channel.name.take(1).uppercase(),
                color = Color(0xFF2AABEE),
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        }

        Spacer(Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(channel.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text("@${channel.url.substringAfterLast("/")}", color = Color.White.copy(0.5f), fontSize = 12.sp)
        }

        if (showDelete) {
            IconButton(onClick = onRemove) {
                Icon(Icons.Rounded.Delete, "Remove", tint = Color.Red.copy(0.8f))
            }
        } else {
            IconButton(onClick = onSync) {
                Icon(Icons.Rounded.Sync, "Sync", tint = Color.White.copy(0.6f))
            }
            PremiumSwitch(
                checked = channel.enabled,
                onCheckedChange = onToggle
            )
        }
    }
}

@Composable
private fun DropboxLoginOptionsDialog(
    onDismiss: () -> Unit,
    onChooseEmail: () -> Unit,
    onChooseGoogle: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(BxRadius.Md))
                .background(bgTone(0xFF1A1A1A))
                .border(1.dp, Color.White.copy(0.08f), RoundedCornerShape(BxRadius.Md))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Sign in to Dropbox", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(
                "Choose how you'd like to continue. Both open Dropbox's secure sign-in page.",
                color = Color.White.copy(0.55f),
                fontSize = 12.sp
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(BxRadius.Sm))
                    .background(Color(0xFF3D9AE8))
                    .clickable { onChooseEmail() }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Email, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Text("Continue with Email", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(BxRadius.Sm))
                    .background(Color.Black.copy(0.25f))
                    .border(1.dp, Color.White.copy(0.12f), RoundedCornerShape(BxRadius.Sm))
                    .clickable { onChooseGoogle() }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.AccountCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Text("Continue with Google", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }

            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                Text("Cancel", color = Color.White.copy(0.6f), fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun AddCloudAccountButton(
    text: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(BxRadius.Sm))
            .background(Color.Black.copy(0.2f))
            .border(1.dp, Color.White.copy(0.1f), RoundedCornerShape(BxRadius.Sm))
            .clickable { onClick() }
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun CloudAccountRow(
    name: String,
    email: String,
    enabled: Boolean,
    icon: ImageVector,
    iconColor: Color,
    onSync: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onRemove: () -> Unit
) {
    var showDelete by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = { },
                onLongClick = { showDelete = !showDelete }
            )
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .background(iconColor.copy(0.15f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(24.dp))
        }

        Spacer(Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(email, color = Color.White.copy(0.5f), fontSize = 12.sp)
        }

        if (showDelete) {
            IconButton(onClick = onRemove) {
                Icon(Icons.Rounded.Delete, "Remove", tint = Color.Red.copy(0.8f))
            }
        } else {
            IconButton(onClick = onSync) {
                Icon(Icons.Rounded.Sync, "Sync", tint = Color.White.copy(0.6f))
            }
            PremiumSwitch(
                checked = enabled,
                onCheckedChange = onToggle
            )
        }
    }
}


@Composable
private fun parseMarkdown(text: String): AnnotatedString {
    val parts = text.split("**")
    return buildAnnotatedString {
        parts.forEachIndexed { index, part ->
            if (index % 2 == 1) {
                withStyle(style = SpanStyle(fontWeight = FontWeight.Bold, color = Color.White)) {
                    append(part)
                }
            } else {
                append(part)
            }
        }
    }
}


@Composable
private fun WhatsNewSection(title: String, items: List<Pair<String, List<String>>>) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        items.forEach { (subTitle, bulletPoints) ->
            if (subTitle.isNotEmpty()) {
                Text(subTitle, color = Color.White.copy(0.8f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            bulletPoints.forEach { point ->
                Row(modifier = Modifier.padding(start = 8.dp)) {
                    Text("• ", color = PremiumAccent)
                    Text(
                        text = parseMarkdown(point),
                        color = Color.White.copy(0.7f),
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }
            }




        }
    }
}


@Composable
fun FeatureCatalogCard() {
    Surface(
        modifier = Modifier
            .fillMaxWidth(),
        shape = RoundedCornerShape(BxRadius.Xl),
        color = Color.Black.copy(alpha = 0.1f),
        border = BorderStroke(
            0.6.dp,
            Brush.linearGradient(
                listOf(PremiumAccent.copy(0.2f), Color.White.copy(0.01f))
            )
        )
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        listOf(PremiumAccent.copy(0.03f), Color.Transparent)
                    )
                )
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .glassIconBackground(
                            backgroundColor = PremiumAccent.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(BxRadius.Sm),
                            borderColor = PremiumAccent.copy(alpha = 0.2f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = PremiumAccent, modifier = Modifier.size(20.dp))
                }
                Text(
                    "APP FEATURE CATALOG",
                    color = Color.White,
                    style = TextStyle(
                        fontFamily = appFontFamily,
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp,
                        letterSpacing = 1.2.sp
                    )
                )
            }

            Text(
                "Explore the high-fidelity capabilities of the Beatraxus professional audio engine.",
                color = Color.White.copy(0.6f),
                fontSize = 12.sp
            )

            HorizontalDivider(color = Color.White.copy(0.08f))

            WhatsNewSection(
                title = "🎧 Pro-Audio Engine",
                items = listOf(
                    "" to listOf(
                        "**Bit-Perfect Mode**: Direct hardware access bypassing the Android mixer.",
                        "**USB Direct Output**: Full support for external DACs up to 384kHz.",
                        "**64-bit Processing**: Internal double-precision floating point chain.",
                        "**SOXR Resampler**: Ultra-clean industry standard sample rate conversion."
                    )
                )
            )

            WhatsNewSection(
                title = "🎚️ Advanced DSP",
                items = listOf(
                    "" to listOf(
                        "**Parametric EQ**: 10-band high-precision equalizer.",
                        "**Auto-EQ**: Support for over 4,000 headphone calibration profiles.",
                        "**Dithering**: Advanced noise-shaping for reduced quantization error.",
                        "**Peak Limiter**: Dynamic soft-knee protection for fatigue-free audio."
                    )
                )
            )

            WhatsNewSection(
                title = "☁️ Connectivity",
                items = listOf(
                    "" to listOf(
                        "**Cloud Sync**: Stream from GDrive, Dropbox, Box, and Nextcloud.",
                        "**NAS Support**: Direct high-speed streaming via SMB and FTP/SFTP.",
                        "**Telegram**: Access your music library directly from Telegram channels.",
                        "**AI Intelligence**: Automated mood and genre tagging from audio analysis and online lookups."
                    )
                )
            )

            WhatsNewSection(
                title = "✨ Smart Tools",
                items = listOf(
                    "" to listOf(
                        "**AI EQ**: Suggests an EQ curve for each song, on your device.",
                        "**EQ Assistant**: Describe the sound you want and it sets the EQ.",
                        "**Stem Mixer**: Separate and mix vocals, drums and more.",
                        "**Lossless Check**: Finds fake lossless and fake Hi-Res files.",
                        "**Inspector**: Spectrogram and detailed information for any song."
                    )
                )
            )

            WhatsNewSection(
                title = "🔊 Sound Shaping",
                items = listOf(
                    "" to listOf(
                        "**Surround**: 5.1 / 7.1 upmixer and 3D sound stage.",
                        "**Reverb & Crossfeed**: Room presets plus stereo and tone tools.",
                        "**Audio Upscaler**: Optional enhancement stage in the DSP chain.",
                        "**ReplayGain & Crossfade**: Even loudness and smooth transitions."
                    )
                )
            )

            WhatsNewSection(
                title = "📚 Library & Playback",
                items = listOf(
                    "" to listOf(
                        "**Smart Playlists**: Automatic playlists and library grouping.",
                        "**Tools**: Tag editor, ringtone cutter, A-B repeat and sleep timer.",
                        "**Lyrics**: Online search, local LRC files, karaoke highlighting and translation.",
                        "**Backup & Restore**: Export and import your app data."
                    )
                )
            )

            WhatsNewSection(
                title = "🎬 Video Player",
                items = listOf(
                    "" to listOf(
                        "**FPS Booster**: Frame interpolation for smoother motion on supported devices.",
                        "**Picture Tools**: Video upscaler, deinterlacing and color adjustments.",
                        "**Subtitles**: Online search, auto-generation and translation.",
                        "**Picture-in-Picture**: Keep watching while using other apps."
                    )
                )
            )

            WhatsNewSection(
                title = "🌐 Online & Sharing",
                items = listOf(
                    "" to listOf(
                        "**Add-ons**: Navidrome/Subsonic, Jellyfin, Emby, Stremio, Jamendo, Audius, LibriVox, PeerTube and Internet Archive.",
                        "**Radio & Live TV**: Internet radio and your own M3U playlists.",
                        "**Cast**: Google Cast and DLNA devices.",
                        "**Play Together**: Listen in sync with friends.",
                        "**Last.fm**: Scrobble what you play."
                    )
                )
            )

            WhatsNewSection(
                title = "🎨 Personalization",
                items = listOf(
                    "" to listOf(
                        "**Looks**: Themes, fonts, icon styles and seekbar styles.",
                        "**Layout**: Customizable home screen and mini player.",
                        "**Widgets**: Controls on your Android home screen."
                    )
                )
            )

        }
    }
}


@Composable
fun AboutContent() {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val versionName = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    } catch (e: Exception) {
        "Unknown"
    }

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        FeatureCatalogCard()

        UpdateSection()

        Surface(
            modifier = Modifier
                .fillMaxWidth(),
            shape = RoundedCornerShape(BxRadius.Xl),
            color = Color.Black.copy(alpha = 0.12f),
            border = BorderStroke(
                0.6.dp,
                Brush.linearGradient(
                    listOf(PremiumAccent.copy(0.25f), Color.White.copy(0.02f))
                )
            )
        ) {
            Box(
                modifier = Modifier
                    .background(
                        Brush.linearGradient(
                            listOf(
                                PremiumAccent.copy(0.08f),
                                Color(0xFF0066FF).copy(0.05f),
                                Color.Transparent
                            )
                        )
                    )
                    .padding(24.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            "BEATRAXUS",
                            color = Color.White,
                            style = TextStyle(
                                fontFamily = appFontFamily,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 2.sp
                            )
                        )
                        Text(
                            "Professional Audio Engine",
                            color = Color.White.copy(0.4f),
                            style = TextStyle(fontFamily = appFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        )

                        Spacer(Modifier.height(14.dp))

                        Surface(
                            color = PremiumAccent.copy(0.12f),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, PremiumAccent.copy(0.3f))
                        ) {
                            Text(
                                "VERSION $versionName",
                                color = PremiumAccent,
                                style = TextStyle(
                                    fontFamily = appFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 1.sp
                                ),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                    }

                    val haptic = LocalHapticFeedback.current
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            uriHandler.openUri("https://github.com/Harbertraj/Beatraxus")
                        },
                        modifier = Modifier
                            .size(52.dp)
                            .glassIconBackground(
                                backgroundColor = Color.White.copy(0.05f),
                                shape = RoundedCornerShape(BxRadius.Md),
                                borderColor = Color.White.copy(0.1f)
                            )
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_github),
                            contentDescription = "GitHub",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }
    }
}


/** About > Check for updates: a manual check, with the beta program switch underneath. */
@Composable
private fun UpdateSection() {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var betaTester by remember { mutableStateOf(com.beatraxus.app.util.UpdateChecker.isBetaTester(context)) }
    var checking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<com.beatraxus.app.util.ManualCheckResult?>(null) }
    val shape = RoundedCornerShape(BxRadius.Xl)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.Black.copy(alpha = 0.12f))
            .border(0.6.dp, Color.White.copy(0.08f), shape)
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Check for updates", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    when {
                        checking -> "Checking…"
                        result == com.beatraxus.app.util.ManualCheckResult.FOUND -> "Update available"
                        result == com.beatraxus.app.util.ManualCheckResult.UP_TO_DATE -> "No new update found"
                        result == com.beatraxus.app.util.ManualCheckResult.FAILED -> "Could not check. Try again later."
                        else -> "Look for a newer version"
                    },
                    color = Color.White.copy(0.5f),
                    fontSize = 11.sp
                )
            }
            Button(
                enabled = !checking,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    checking = true
                    scope.launch {
                        result = com.beatraxus.app.util.UpdateChecker.checkNow(context)
                        checking = false
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
            ) { Text("Check", color = Color.Black, fontWeight = FontWeight.Bold) }
        }

        HorizontalDivider(color = Color.White.copy(0.08f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Join beta program", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    if (betaTester) "You are in the beta program: you get beta and stable updates"
                    else "You get stable updates only",
                    color = Color.White.copy(0.5f),
                    fontSize = 11.sp
                )
            }
            val toggle = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                betaTester = !betaTester
                result = null
                com.beatraxus.app.util.UpdateChecker.setBetaTester(context, betaTester)
            }
            if (betaTester) {
                OutlinedButton(
                    enabled = !checking,
                    onClick = toggle,
                    border = BorderStroke(1.dp, Color.White.copy(0.3f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                ) { Text("Unjoin", fontWeight = FontWeight.Bold) }
            } else {
                Button(
                    enabled = !checking,
                    onClick = toggle,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
                ) { Text("Join", color = Color.Black, fontWeight = FontWeight.Bold) }
            }
        }
    }
}


@Composable
fun FullScanPopup(progress: Float, count: Int, albums: Int, artists: Int, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.65f)),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.88f)
                    .shadow(
                        elevation = 40.dp,
                        shape = RoundedCornerShape(BxRadius.Xl),
                        ambientColor = PremiumAccent.copy(0.2f),
                        spotColor = PremiumAccent.copy(0.2f)
                    ),
                shape = RoundedCornerShape(BxRadius.Xl),
                color = bgTone(0xFF0E1116),
                border = BorderStroke(
                    0.8.dp,
                    Brush.verticalGradient(
                        listOf(PremiumAccent.copy(0.4f), Color.White.copy(0.02f))
                    )
                )
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .background(
                            Brush.radialGradient(
                                colors = listOf(PremiumAccent.copy(0.05f), Color.Transparent),
                                radius = 400f
                            )
                        )
                        .padding(28.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .glassIconBackground(
                                backgroundColor = PremiumAccent.copy(alpha = 0.12f),
                                shape = CircleShape,
                                borderColor = PremiumAccent.copy(alpha = 0.25f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.LibraryMusic,
                            null,
                            tint = PremiumAccent,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    Spacer(Modifier.height(18.dp))

                    Text(
                        "Synchronizing Library",
                        color = Color.White,
                        style = TextStyle(
                            fontFamily = appFontFamily,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.5.sp
                        )
                    )

                    Spacer(Modifier.height(28.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ScanStatItem(Icons.Rounded.MusicNote, count.toString(), "Tracks", Color(0xFFFF4081), Modifier.weight(1f))
                        ScanStatItem(Icons.Rounded.Album, albums.toString(), "Albums", Color(0xFF00E5FF), Modifier.weight(1f))
                        ScanStatItem(Icons.Rounded.Person, artists.toString(), "Artists", Color(0xFF7C4DFF), Modifier.weight(1f))
                    }

                    Spacer(Modifier.height(32.dp))

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.size(100.dp),
                                color = PremiumAccent,
                                strokeWidth = 8.dp,
                                trackColor = Color.White.copy(0.05f),
                                strokeCap = androidx.compose.ui.graphics.StrokeCap.Round
                            )
                            Text(
                                "${(progress * 100).toInt()}%",
                                color = TextWhite,
                                style = TextStyle(
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Black,
                                    fontFamily = appFontFamily
                                )
                            )
                        }
                    }

                    Spacer(Modifier.height(28.dp))

                    TextButton(
                        onClick = onDismiss,
                        colors = ButtonDefaults.textButtonColors(contentColor = Color.White.copy(0.4f))
                    ) {
                        Text("CANCEL SCAN", style = TextStyle(fontFamily = appFontFamily, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, fontSize = 12.sp))
                    }
                }
            }
        }
    }
}


@Composable
fun ScanStatItem(icon: ImageVector, value: String, label: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(BxRadius.Md))
            .background(color.copy(alpha = 0.06f))
            .border(0.8.dp, color.copy(alpha = 0.15f), RoundedCornerShape(BxRadius.Md))
            .padding(vertical = 12.dp)
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(18.dp))
        Spacer(Modifier.height(6.dp))
        Text(
            value,
            color = Color.White,
            style = TextStyle(fontWeight = FontWeight.Black, fontSize = 15.sp, fontFamily = appFontFamily)
        )
        Text(label, color = Color.White.copy(0.4f), style = TextStyle(fontFamily = appFontFamily, fontWeight = FontWeight.Medium, fontSize = 10.sp))
    }
}

/**
 * Library settings > "Lossless audio check". Runs the Inspector's spectrogram analysis on every lossless song,
 * then shows how many are real / fake, split into lossless and hi-res and by file extension. Fake songs
 * go to Smart Library > Fake Lossless / Fake Hi-Res Audio and leave the genuine Lossless / Hi-Res lists.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LosslessCheckCard(viewModel: PlayerViewModel) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val songs by viewModel.allSongs.collectAsStateWithLifecycle()
    val verdicts by LosslessCheckRunner.verdicts.collectAsStateWithLifecycle()
    val progress by LosslessCheckRunner.progress.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { LosslessCheckRunner.ensureLoaded(context) }
    val summary = remember(songs, verdicts) { summarizeLosslessCheck(songs, verdicts) }

    // Exports: the system "save as" dialog picks where the file goes; the view model writes it.
    val csvReportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) viewModel.exportLosslessReport(uri, ReportFormat.CSV)
    }
    val textReportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) viewModel.exportLosslessReport(uri, ReportFormat.TEXT)
    }
    val songNamesLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) viewModel.exportSongNames(uri)
    }

    val green = Color(0xFF30D158)
    val gold = Color(0xFFFFD54F)
    val red = Color(0xFFFF5252)
    val orange = Color(0xFFFF9800)
    val shape = RoundedCornerShape(BxRadius.Md)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White.copy(0.03f))
            .border(0.8.dp, Color.White.copy(0.08f), shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Rounded.GraphicEq, null, tint = PremiumAccent, modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f)) {
                Text("Lossless audio check", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "Spectrogram-checks every lossless song to find fake lossless and fake hi-res files",
                    color = Color.White.copy(0.45f), fontSize = 11.sp, lineHeight = 15.sp
                )
            }
        }

        // Start / stop
        if (progress.running) {
            Surface(
                onClick = { viewModel.cancelLosslessCheck() },
                shape = RoundedCornerShape(BxRadius.Sm),
                color = red.copy(0.12f),
                border = androidx.compose.foundation.BorderStroke(1.dp, red.copy(0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "Stop check",
                    color = red, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 11.dp)
                )
            }
            val frac = if (progress.total > 0) progress.done.toFloat() / progress.total else 0f
            LinearProgressIndicator(
                progress = { frac },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                color = PremiumAccent,
                trackColor = Color.White.copy(0.08f)
            )
            Text(
                "${progress.done} / ${progress.total}" + if (progress.currentTitle.isNotBlank()) "  ·  ${progress.currentTitle}" else "",
                color = Color.White.copy(0.55f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(
                "Keeps running while the app is open. You can leave this screen.",
                color = Color.White.copy(0.35f), fontSize = 10.sp
            )
        } else {
            Surface(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    viewModel.startLosslessCheck(force = false)
                },
                shape = RoundedCornerShape(BxRadius.Sm),
                color = PremiumAccent.copy(0.12f),
                border = androidx.compose.foundation.BorderStroke(1.dp, PremiumAccent.copy(0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (summary.hasResults) "Check remaining songs" else "Check all songs",
                    color = PremiumAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 11.dp)
                )
            }
            if (progress.finished) {
                Text(
                    if (progress.total == 0) "Nothing new to check." else "Check complete: ${progress.total} songs checked.",
                    color = green, fontSize = 12.sp, fontWeight = FontWeight.Medium
                )
            } else if (progress.cancelled) {
                Text("Check stopped. Tap \"Check remaining songs\" to continue.", color = Color.White.copy(0.5f), fontSize = 12.sp)
            }
            if (summary.hasResults) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(
                        "Re-check all",
                        color = Color.White.copy(0.6f), fontSize = 12.sp, fontWeight = FontWeight.Medium,
                        modifier = Modifier.clip(RoundedCornerShape(BxRadius.Xs)).clickable { viewModel.startLosslessCheck(force = true) }.padding(vertical = 4.dp)
                    )
                    Text(
                        "Clear results",
                        color = Color.White.copy(0.45f), fontSize = 12.sp, fontWeight = FontWeight.Medium,
                        modifier = Modifier.clip(RoundedCornerShape(BxRadius.Xs)).clickable { viewModel.clearLosslessCheck() }.padding(vertical = 4.dp)
                    )
                }
            }
        }

        val autoCheck by viewModel.losslessAutoCheck.collectAsStateWithLifecycle()
        val autoWarn by viewModel.losslessAutoWarn.collectAsStateWithLifecycle()
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Auto-check new songs", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "After a library scan, new lossless songs are checked automatically (after your first full check)",
                    color = Color.White.copy(0.45f), fontSize = 11.sp, lineHeight = 15.sp
                )
            }
            PremiumSwitch(checked = autoCheck, onCheckedChange = { viewModel.setLosslessAutoCheck(it) })
        }
        if (autoCheck) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Warn about new fake files", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Show a message when an automatic check finds fake lossless files",
                        color = Color.White.copy(0.45f), fontSize = 11.sp, lineHeight = 15.sp
                    )
                }
                PremiumSwitch(checked = autoWarn, onCheckedChange = { viewModel.setLosslessAutoWarn(it) })
            }
        }

        HorizontalDivider(color = Color.White.copy(0.06f))
        // Legend for the quality badge icon on the Now Playing screen (only lossless-format songs that were checked).
        Text("Now Playing quality badge icon", color = Color.White.copy(0.6f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(
                Triple(Color(0xFFFFD54F), "Gold", "real lossless"),
                Triple(Color(0xFFCD7F32), "Bronze", "doubtful (possibly upscaled)"),
                Triple(Color(0xFFC0C6CC), "Silver", "fake lossless / fake Hi-Res")
            ).forEach { (dot, name, meaning) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(10.dp).background(dot, CircleShape))
                    Text("$name: $meaning", color = Color.White.copy(0.5f), fontSize = 11.sp)
                }
            }
            Text(
                "Songs that were not checked, and lossy songs, keep the normal badge colour.",
                color = Color.White.copy(0.35f), fontSize = 10.sp, lineHeight = 14.sp
            )
        }

        if (summary.hasResults) {
            HorizontalDivider(color = Color.White.copy(0.06f))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                LosslessResultTile(Modifier.weight(1f), "Real lossless", summary.realLosslessCount, summary.realLossless, green)
                LosslessResultTile(Modifier.weight(1f), "Real Hi-Res", summary.realHiResCount, summary.realHiRes, gold)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                LosslessResultTile(Modifier.weight(1f), "Fake lossless", summary.fakeLosslessCount, summary.fakeLossless, red)
                LosslessResultTile(Modifier.weight(1f), "Fake Hi-Res", summary.fakeHiResCount, summary.fakeHiRes, orange)
            }
            val notes = buildList {
                if (summary.doubtful > 0) add("${summary.doubtful} doubtful (possibly upscaled): not counted above and not in the Lossless / Hi-Res lists")
                if (summary.unjudged > 0) add("${summary.unjudged} could not be judged (too short, too quiet or unreadable)")
                if (summary.notChecked > 0) add("${summary.notChecked} lossless songs not checked yet (cloud songs are skipped)")
                if (summary.lossy > 0) add("${summary.lossy} lossy songs (MP3, AAC, OGG...) need no check")
            }
            notes.forEach { Text(it, color = Color.White.copy(0.45f), fontSize = 11.sp, lineHeight = 15.sp) }
            Text(
                "Fake songs are listed in Smart Library under Fake Lossless and Fake Hi-Res Audio, and are hidden from the Lossless and Hi-Res Audio lists.",
                color = Color.White.copy(0.35f), fontSize = 10.sp, lineHeight = 14.sp
            )
        }

        HorizontalDivider(color = Color.White.copy(0.06f))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (summary.hasResults) {
                Text(
                    "Export report (CSV)",
                    color = PremiumAccent, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.clip(RoundedCornerShape(BxRadius.Xs))
                        .clickable { csvReportLauncher.launch(reportFileName("beatraxus_lossless_report", "csv")) }
                        .padding(vertical = 4.dp)
                )
                Text(
                    "Export report (text)",
                    color = PremiumAccent, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.clip(RoundedCornerShape(BxRadius.Xs))
                        .clickable { textReportLauncher.launch(reportFileName("beatraxus_lossless_report", "txt")) }
                        .padding(vertical = 4.dp)
                )
            }
            Text(
                "Export all song names",
                color = PremiumAccent, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(RoundedCornerShape(BxRadius.Xs))
                    .clickable { songNamesLauncher.launch(reportFileName("beatraxus_song_names", "txt")) }
                    .padding(vertical = 4.dp)
            )
        }
        if (summary.hasResults) {
            Text(
                "The report lists each checked song with its extension, verdict and detected cutoff frequency. " +
                    "Results saved before this update have no cutoff yet; tap Re-check all to fill it in.",
                color = Color.White.copy(0.35f), fontSize = 10.sp, lineHeight = 14.sp
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LosslessResultTile(
    modifier: Modifier,
    label: String,
    count: Int,
    extensions: List<Pair<String, Int>>,
    color: Color
) {
    val shape = RoundedCornerShape(BxRadius.Md)
    Column(
        modifier = modifier
            .clip(shape)
            .background(color.copy(alpha = 0.07f))
            .border(0.8.dp, color.copy(alpha = 0.2f), shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text("$count", color = color, style = TextStyle(fontFamily = appFontFamily, fontWeight = FontWeight.Black, fontSize = 22.sp))
        Text(label, color = Color.White.copy(0.75f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        if (extensions.isEmpty()) {
            Text("None", color = Color.White.copy(0.3f), fontSize = 10.sp)
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                extensions.forEach { (ext, n) ->
                    Text(
                        "$ext $n",
                        color = color.copy(alpha = 0.95f), fontSize = 10.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(color.copy(alpha = 0.14f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun SettingsSection(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isActive: Boolean = false,
    enabled: Boolean = true,
    statusDot: Color? = null,
    subtitle: String? = null,
    headerActions: @Composable (() -> Unit)? = null,
    accentColor: Color = PrimaryCyan,
    content: @Composable ColumnScope.() -> Unit
) {
    val alpha by animateFloatAsState(if (enabled) 1f else 0.4f, label = "alpha")

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer(alpha = alpha),
        shape = RoundedCornerShape(BxRadius.Lg),
        color = bgTone(0xFF111216).copy(alpha = 0.70f),
        border = BorderStroke(
            0.8.dp,
            Brush.linearGradient(
                listOf(
                    accentColor.copy(alpha = if (isActive) 0.55f else 0.20f),
                    Color.White.copy(alpha = 0.04f),
                    Color.White.copy(alpha = 0.08f)
                )
            )
        )
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        listOf(accentColor.copy(alpha = if (isActive) 0.09f else 0.05f), Color.Transparent)
                    )
                )
                .padding(horizontal = 18.dp, vertical = 18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(BxRadius.Md))
                            .background(
                                Brush.linearGradient(
                                    listOf(accentColor.copy(alpha = 0.28f), accentColor.copy(alpha = 0.06f))
                                )
                            )
                            .border(
                                1.dp,
                                Brush.linearGradient(
                                    listOf(accentColor.copy(alpha = 0.55f), accentColor.copy(alpha = 0.08f))
                                ),
                                RoundedCornerShape(BxRadius.Md)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            icon,
                            null,
                            tint = accentColor,
                            modifier = Modifier.size(22.dp)
                        )

                        if (statusDot != null) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .offset(x = 1.dp, y = 1.dp)
                                    .size(10.dp)
                                    .background(BgInk, CircleShape)
                                    .padding(1.5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(statusDot, CircleShape)
                                )
                            }
                        }
                    }
                    Column {
                        Text(
                            title.uppercase(),
                            color = TextWhite,
                            style = TextStyle(
                                fontFamily = appFontFamily,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.2.sp
                            )
                        )
                        if (subtitle != null) {
                            Text(
                                subtitle,
                                color = TextWhite.copy(alpha = 0.45f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
                if (headerActions != null) {
                    headerActions()
                }
            }
            SettingsSectionBody(accentColor, content)
        }
    }
}

/**
 * The part of a settings card below its header. The separator line is drawn only when the card
 * really has something there, so a card that is just a title and a toggle stays clean.
 */
@Composable
private fun SettingsSectionBody(accentColor: Color, content: @Composable ColumnScope.() -> Unit) {
    androidx.compose.ui.layout.Layout(
        content = {
            Box(Modifier.fillMaxWidth().height(1.dp).background(accentColor.copy(alpha = 0.14f)))
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                content = content
            )
        }
    ) { measurables, constraints ->
        val loose = constraints.copy(minHeight = 0)
        val body = measurables[1].measure(loose)
        if (body.height == 0) {
            layout(body.width, 0) {}
        } else {
            val line = measurables[0].measure(loose)
            val gap = 16.dp.roundToPx()
            layout(body.width, gap + line.height + gap + body.height) {
                line.placeRelative(0, gap)
                body.placeRelative(0, gap + line.height + gap)
            }
        }
    }
}


@Composable
fun OutputModeButton(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val scale by animateFloatAsState(if (selected) 1.05f else 1f, label = "scale")

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(
                if (selected) Brush.verticalGradient(listOf(PrimaryCyan.copy(0.15f), Color.Black.copy(0.8f)))
                else Brush.verticalGradient(listOf(Color.White.copy(0.03f), Color.Transparent))
            )
            .border(
                width = 1.dp,
                brush = if (selected)
                    Brush.verticalGradient(listOf(PrimaryCyan, PrimaryCyan.copy(0.4f)))
                else
                    Brush.verticalGradient(listOf(Color.White.copy(0.08f), Color.Transparent)),
                shape = CircleShape
            )
            .clickable(enabled = enabled) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            }
            .padding(vertical = 12.dp, horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = when {
                !enabled -> TextWhite.copy(0.15f)
                selected -> PrimaryCyan
                else -> TextWhite.copy(0.5f)
            },
            style = TextStyle(
                fontWeight = if (selected) FontWeight.Black else FontWeight.Bold,
                fontSize = 12.sp,
                letterSpacing = 0.5.sp,
                fontFamily = appFontFamily
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun DspToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(BxRadius.Md))
            .background(if (checked) PrimaryCyan.copy(0.08f) else TextWhite.copy(0.03f))
            .border(
                1.dp,
                if (checked) PrimaryCyan.copy(0.2f) else TextWhite.copy(0.07f),
                RoundedCornerShape(BxRadius.Md)
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(24.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        if (checked)
                            Brush.verticalGradient(listOf(PrimaryCyan, SecondaryCyan))
                        else
                            Brush.verticalGradient(listOf(TextWhite.copy(0.2f), TextWhite.copy(0.05f)))
                    )
            )
            Spacer(Modifier.width(14.dp))
            Text(
                title,
                color = if (checked) TextWhite else TextWhite.copy(0.7f),
                fontSize = 16.sp,
                fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Medium
            )
        }
        PremiumSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun DspSliderRow(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    steps: Int = 0,
    valueText: (Float) -> String,
    onValueChange: (Float) -> Unit,
    onValueClick: () -> Unit = {}
) {
    val haptic = LocalHapticFeedback.current

    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                title.uppercase(),
                color = if (enabled) TextWhite.copy(0.8f) else TextWhite.copy(alpha = 0.2f),
                style = TextStyle(
                    fontFamily = appFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp
                )
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(BxRadius.Xs))
                    .background(PrimaryCyan.copy(alpha = if (enabled) 0.1f else 0.03f))
                    .clickable(enabled = enabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onValueClick()
                    }
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    valueText(value),
                    color = PrimaryCyan.copy(alpha = if (enabled) 1f else 0.2f),
                    style = TextStyle(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = appFontFamily
                    )
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        PremiumSlider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            steps = steps,
            enabled = enabled,
            accentColor = PrimaryCyan,
            thumbColor = Color.White,
            modifier = Modifier.height(34.dp)
        )
    }
}



@Composable
private fun StatChip(label: String, value: String) {
    Surface(
        color = PrimaryCyan.copy(0.05f),
        shape = RoundedCornerShape(BxRadius.Sm),
        border = BorderStroke(1.2.dp, PrimaryCyan.copy(0.15f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                label.uppercase(),
                color = TextWhite.copy(0.5f),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp
            )
            Text(
                value,
                color = PrimaryCyan,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = appFontFamily
            )
        }
    }
}


/**
 * Asks for the backup passphrase. With [requireConfirmation] (exporting) the passphrase must be
 * long enough and typed twice; when importing, a single field is enough.
 */
@Composable
internal fun BackupPassphraseDialog(
    title: String,
    message: String,
    confirmLabel: String,
    requireConfirmation: Boolean,
    errorText: String?,
    onConfirm: (CharArray) -> Unit,
    onDismiss: () -> Unit
) {
    var passphrase by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    val minLength = com.beatraxus.app.repository.BackupCrypto.MIN_PASSPHRASE_LENGTH
    val tooShort = requireConfirmation && passphrase.isNotEmpty() && passphrase.length < minLength
    val mismatch = requireConfirmation && repeat.isNotEmpty() && repeat != passphrase
    val canConfirm = if (requireConfirmation) passphrase.length >= minLength && passphrase == repeat else passphrase.isNotEmpty()
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = PremiumAccent,
        unfocusedBorderColor = Color.White.copy(0.1f),
        cursorColor = PremiumAccent,
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = bgTone(0xFF1A1A24),
        titleContentColor = Color.White,
        textContentColor = Color.White,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(message, fontSize = 12.sp, color = Color.White.copy(0.6f))
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = { Text("Passphrase") },
                    singleLine = true,
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = if (requireConfirmation) ImeAction.Next else ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = {
                        if (canConfirm) onConfirm(passphrase.toCharArray())
                    }),
                    isError = tooShort,
                    supportingText = if (tooShort) ({ Text("At least $minLength characters") }) else null,
                    colors = fieldColors
                )
                if (requireConfirmation) {
                    OutlinedTextField(
                        value = repeat,
                        onValueChange = { repeat = it },
                        label = { Text("Repeat passphrase") },
                        singleLine = true,
                        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            if (canConfirm) onConfirm(passphrase.toCharArray())
                        }),
                        isError = mismatch,
                        supportingText = if (mismatch) ({ Text("Passphrases do not match") }) else null,
                        colors = fieldColors
                    )
                }
                TextButton(onClick = { visible = !visible }) {
                    Text(if (visible) "HIDE" else "SHOW", color = PremiumAccent)
                }
                if (errorText != null) {
                    Text(errorText, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canConfirm,
                onClick = { onConfirm(passphrase.toCharArray()) }
            ) { Text(confirmLabel, color = if (canConfirm) PremiumAccent else Color.White.copy(0.3f)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("CANCEL", color = Color.White.copy(0.7f)) }
        }
    )
}

@Composable
fun BackupRestoreContent(
    playerViewModel: PlayerViewModel,
    onExport: () -> Unit,
    onImport: () -> Unit
) {
    SettingsSection(
        title = "Backup & Restore",
        icon = Icons.Rounded.Backup
    ) {
        SettingMenuItem(
            title = "Export Settings",
            subtitle = "Save all app settings to a passphrase-encrypted file",
            icon = Icons.Rounded.Upload,
            iconColor = Color.White,
            onClick = onExport
        )
        SettingMenuItem(
            title = "Import Settings",
            subtitle = "Restore settings from an encrypted backup (older plain backups work too)",
            icon = Icons.Rounded.Download,
            iconColor = Color.White,
            onClick = onImport
        )
    }

    FullBackupSection()

    val stemContext = LocalContext.current
    var stemCacheBytes by remember { mutableStateOf(-1L) }
    LaunchedEffect(Unit) {
        stemCacheBytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.beatraxus.app.engine.StemCache.totalSizeBytes(stemContext)
        }
    }
    SettingsSection(
        title = "Stem Cache",
        icon = Icons.Rounded.Storage
    ) {
        val sizeText = if (stemCacheBytes < 0) "Calculating size..." else "Using ${stemCacheBytes / 1_000_000} MB (kept under 3 GB, oldest stems go first)"
        SettingMenuItem(
            title = "Clear stem cache",
            subtitle = sizeText,
            icon = Icons.Rounded.Delete,
            iconColor = Color.White,
            onClick = {
                playerViewModel.clearStemCache()
                stemCacheBytes = 0L
            }
        )
    }

    SettingsSection(
        title = "Device Assignment",
        icon = Icons.Rounded.Devices
    ) {
        SettingMenuItem(
            title = "Assign to All Devices",
            subtitle = "Apply current DSP settings to all known devices",
            icon = Icons.Rounded.Sync,
            iconColor = Color.White,
            onClick = { playerViewModel.applyCurrentConfigToAllDevices() }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MetadataSyncContent(uiState: PlayerUiState, playerViewModel: PlayerViewModel, provider: com.beatraxus.app.model.CloudProvider) {
    val title = when(provider) {
        com.beatraxus.app.model.CloudProvider.GDRIVE -> "GDrive Network"
        com.beatraxus.app.model.CloudProvider.TELEGRAM -> "Telegram Network"
        com.beatraxus.app.model.CloudProvider.DROPBOX -> "Dropbox Network"
        com.beatraxus.app.model.CloudProvider.BOX -> "Box Network"
        com.beatraxus.app.model.CloudProvider.NEXTCLOUD -> "Nextcloud Network"
    }

    val formatSubtitle = when(provider) {
        com.beatraxus.app.model.CloudProvider.GDRIVE -> "Selective GDrive format sync"
        com.beatraxus.app.model.CloudProvider.TELEGRAM -> "Selective Telegram format sync"
        com.beatraxus.app.model.CloudProvider.DROPBOX -> "Selective Dropbox format sync"
        com.beatraxus.app.model.CloudProvider.BOX -> "Selective Box format sync"
        com.beatraxus.app.model.CloudProvider.NEXTCLOUD -> "Selective Nextcloud format sync"
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SettingsSection(
            title = title,
            icon = Icons.Rounded.Wifi
        ) {
            Column(Modifier.padding(horizontal = 4.dp)) {
                listOf(
                    com.beatraxus.app.model.NetworkType.WIFI_ONLY to "Wi-Fi Only",
                    com.beatraxus.app.model.NetworkType.WIFI_MOBILE to "Wi-Fi + Mobile Data",
                    com.beatraxus.app.model.NetworkType.MOBILE_ONLY to "Mobile Data Only",
                    com.beatraxus.app.model.NetworkType.ASK_MOBILE to "Ask Before Mobile Data"
                ).forEach { (type, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { playerViewModel.setMetadataNetworkType(type) }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = uiState.metadataNetworkType == type,
                            onClick = { playerViewModel.setMetadataNetworkType(type) },
                            colors = RadioButtonDefaults.colors(selectedColor = PremiumAccent)
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(label, color = Color.White, fontSize = 15.sp)
                    }
                }
            }
        }

        SettingsSection(
            title = "Format Sections",
            icon = Icons.Rounded.AudioFile,
            subtitle = formatSubtitle
        ) {
            val formats = listOf("FLAC", "ALAC", "WAV", "DSD", "DSF", "DFF", "AIFF", "APE", "WV", "TTA", "MP3", "M4A", "AAC", "OGG", "OPUS", "WMA", "MP4")
            val allowedFormats = if (provider == com.beatraxus.app.model.CloudProvider.TELEGRAM) uiState.telegramAllowedFormats else uiState.gdriveAllowedFormats

            Text(
                "Only sync and enrich selected formats. If none selected, all supported formats are allowed.",
                color = Color.White.copy(0.5f),
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )

            FlowRow(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                formats.forEach { format ->
                    val isSelected = allowedFormats.contains(format)
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            val newSet = if (isSelected) allowedFormats - format else allowedFormats + format
                            if (provider == com.beatraxus.app.model.CloudProvider.TELEGRAM) {
                                playerViewModel.setTelegramAllowedFormats(newSet)
                            } else {
                                playerViewModel.setGdriveAllowedFormats(newSet)
                            }
                        },
                        label = { Text(format, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PremiumAccent.copy(0.15f),
                            selectedLabelColor = PremiumAccent,
                            containerColor = Color.White.copy(0.04f),
                            labelColor = Color.White.copy(0.5f)
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = if (isSelected) PremiumAccent.copy(0.5f) else Color.White.copy(0.1f),
                            selectedBorderColor = PremiumAccent,
                            borderWidth = 1.dp
                        ),
                        shape = RoundedCornerShape(BxRadius.Xs)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        SettingsSection(
            title = "Data Saver",
            icon = Icons.Rounded.DataUsage
        ) {
            DspToggleRow(
                title = "Enable Data Saver",
                checked = uiState.dataSaverEnabled,
                onCheckedChange = { playerViewModel.setDataSaverEnabled(it) }
            )
            Text(
                "Aggressively reuse cache and minimize enrichment requests.",
                color = Color.White.copy(0.5f),
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        SettingsSection(
            title = "Enrichment Options",
            icon = Icons.Rounded.Image
        ) {
            DspToggleRow(
                title = "Album Art Enrichment",
                checked = uiState.artworkEnrichmentEnabled,
                onCheckedChange = { playerViewModel.setArtworkEnrichmentEnabled(it) }
            )

            Text(
                "Sync Quality",
                color = Color.White.copy(0.7f),
                fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                com.beatraxus.app.model.SyncQuality.entries.forEach { quality ->
                    val selected = uiState.syncQuality == quality
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(BxRadius.Xs))
                            .background(if (selected) PremiumAccent.copy(0.2f) else Color.White.copy(0.05f))
                            .border(1.dp, if (selected) PremiumAccent else Color.Transparent, RoundedCornerShape(BxRadius.Xs))
                            .clickable { playerViewModel.setSyncQuality(quality) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(quality.name, color = if (selected) PremiumAccent else Color.White.copy(0.6f), fontSize = 12.sp)
                    }
                }
            }
        }

        SettingsSection(
            title = "Background Sync",
            icon = Icons.Rounded.Autorenew
        ) {
            DspToggleRow(
                title = "Allow Background Sync",
                checked = uiState.backgroundSyncEnabled,
                onCheckedChange = { playerViewModel.setBackgroundSyncEnabled(it) }
            )
        }
    }
}

@Composable
fun BufferSizeDialog(
    uiState: PlayerUiState,
    viewModel: PlayerViewModel,
    onDismiss: () -> Unit
) {
    val config = uiState.dsp.config
    var pendingBufferMs by remember { mutableIntStateOf(config.outputBufferMs) }
    var pendingBufferCount by remember { mutableIntStateOf(config.outputBufferCount) }
    var pendingPostFadeMs by remember { mutableIntStateOf(config.postFadeBufferMs) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgCard,
        title = {
            Column {
                Text("Buffer Size", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                Text("Output buffer options for output device: ${uiState.dsp.activeOutputDeviceLabel}", color = Color.White.copy(0.6f), fontSize = 12.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Column {
                    Text("PRESETS", color = PrimaryCyan.copy(0.8f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Normal", "Fast", "Powersave").forEach { preset ->
                            val isSelected = when (preset) {
                                "Normal" -> pendingBufferMs == 50 && pendingBufferCount == 2 && pendingPostFadeMs == 0
                                "Fast" -> pendingBufferMs == 20 && pendingBufferCount == 2 && pendingPostFadeMs == 0
                                "Powersave" -> pendingBufferMs == 100 && pendingBufferCount == 4 && pendingPostFadeMs == 10
                                else -> false
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(BxRadius.Xs))
                                    .background(if (isSelected) Color.Black else Color.White.copy(0.05f))
                                    .border(1.dp, if (isSelected) PrimaryCyan else Color.White.copy(0.1f), RoundedCornerShape(BxRadius.Xs))
                                    .clickable {
                                        when (preset) {
                                            "Normal" -> { pendingBufferMs = 50; pendingBufferCount = 2; pendingPostFadeMs = 0 }
                                            "Fast" -> { pendingBufferMs = 20; pendingBufferCount = 2; pendingPostFadeMs = 0 }
                                            "Powersave" -> { pendingBufferMs = 100; pendingBufferCount = 4; pendingPostFadeMs = 10 }
                                        }
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = preset,
                                    color = if (isSelected) PrimaryCyan else Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
                BufferSizeSliderRow("Buffer ms", pendingBufferMs.toFloat(), 10f..200f, 0, { "${it.toInt()}ms" }) { pendingBufferMs = it.toInt() }
                BufferSizeSliderRow("Buffers", pendingBufferCount.toFloat(), 2f..4f, 1, { it.toInt().toString() }) { pendingBufferCount = it.toInt() }
                BufferSizeSliderRow("Post-fade", pendingPostFadeMs.toFloat(), 0f..100f, 0, { "${it.toInt()}ms" }) { pendingPostFadeMs = it.toInt() }
            }
        },
        confirmButton = {
            Button(onClick = { viewModel.setOutputBufferMs(pendingBufferMs); viewModel.setOutputBufferCount(pendingBufferCount); viewModel.setPostFadeBufferMs(pendingPostFadeMs); onDismiss() }, colors = ButtonDefaults.buttonColors(containerColor = PrimaryCyan)) {
                Text("OK", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("CANCEL", color = Color.White.copy(0.6f)) } },
        shape = RoundedCornerShape(BxRadius.Lg),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.92f)
    )
}

@Composable
private fun BufferSizeSliderRow(title: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int = 0, valueText: (Float) -> String, onValueChange: (Float) -> Unit) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Color.White.copy(0.7f), fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(valueText(value), color = PrimaryCyan, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        PremiumSlider(value = value, onValueChange = onValueChange, valueRange = range, steps = steps, accentColor = PrimaryCyan, modifier = Modifier.padding(top = 4.dp).height(40.dp))
    }
}

@Composable
fun NextcloudLoginDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String, String) -> Unit
) {
    var server by remember { mutableStateOf("https://") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgCard,
        title = { Text("Nextcloud Login", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = server,
                    onValueChange = { server = it },
                    label = { Text("Server URL") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PremiumAccent, unfocusedBorderColor = Color.White.copy(0.1f))
                )
                OutlinedTextField(
                    value = user,
                    onValueChange = { user = it },
                    label = { Text("Username") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PremiumAccent, unfocusedBorderColor = Color.White.copy(0.1f))
                )
                OutlinedTextField(
                    value = pass,
                    onValueChange = { pass = it },
                    label = { Text("App Password") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PremiumAccent, unfocusedBorderColor = Color.White.copy(0.1f))
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (server.isNotBlank() && user.isNotBlank()) onConfirm(server, user, pass) },
                colors = ButtonDefaults.buttonColors(containerColor = PremiumAccent)
            ) { Text("ADD ACCOUNT", color = Color.Black) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("CANCEL", color = Color.White.copy(0.6f)) }
        }
    )
}

@Composable
private fun AppearanceSliderRow(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    defaultValue: Float,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                title,
                color = Color.White.copy(0.7f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (range.endInclusive > 10) value.toInt().toString() else "%.2f".format(value),
                    color = PremiumAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        PremiumSlider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            accentColor = PremiumAccent,
            modifier = Modifier.height(32.dp)
        )
    }
}

@Composable
fun BackgroundSettingsSection(
    title: String,
    subtitle: String,
    backgroundMode: NowPlayingBackgroundMode,
    solidIntensity: Float,
    solidDarkness: Float,
    blurIntensity: Float,
    blurDarkness: Float,
    isDefault: Boolean = true,
    onModeChange: (NowPlayingBackgroundMode) -> Unit,
    onSolidIntensityChange: (Float) -> Unit,
    onSolidDarknessChange: (Float) -> Unit,
    onBlurIntensityChange: (Float) -> Unit,
    onBlurDarknessChange: (Float) -> Unit,
    onReset: () -> Unit = {}
) {
    var expandedMode by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Text(
                        title,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                    if (!isDefault && backgroundMode != NowPlayingBackgroundMode.BLACK) {
                        Spacer(Modifier.width(10.dp))
                        Surface(
                            onClick = { onReset() },
                            color = PremiumAccent.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, PremiumAccent.copy(alpha = 0.3f))
                        ) {
                            Text(
                                "DEFAULT",
                                color = PremiumAccent,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.5.sp,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    subtitle,
                    color = Color.White.copy(0.5f),
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center
                )
            }
        }

        Box(modifier = Modifier.padding(top = 4.dp)) {
            TextButton(
                onClick = { expandedMode = true },
                colors = ButtonDefaults.textButtonColors(contentColor = PremiumAccent)
            ) {
                Text(
                    backgroundMode.name.lowercase().replaceFirstChar { it.uppercase() },
                    fontWeight = FontWeight.Bold
                )
                Icon(Icons.Rounded.ArrowDropDown, null)
            }
            DropdownMenu(
                expanded = expandedMode,
                onDismissRequest = { expandedMode = false },
                modifier = Modifier.background(CardSurface)
            ) {
                NowPlayingBackgroundMode.entries.forEach { mode ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                mode.name.lowercase().replaceFirstChar { it.uppercase() },
                                color = if (backgroundMode == mode) PremiumAccent else Color.White
                            )
                        },
                        onClick = {
                            onModeChange(mode)
                            expandedMode = false
                        }
                    )
                }
            }
        }

        // Conditional Sliders
        when (backgroundMode) {
            NowPlayingBackgroundMode.BLACK -> { /* No sliders */ }
            NowPlayingBackgroundMode.SOLID -> {
                AppearanceSliderRow(
                    title = "Color Intensity",
                    value = solidIntensity,
                    range = 0f..1f,
                    defaultValue = 0.6f,
                    onValueChange = onSolidIntensityChange
                )
                AppearanceSliderRow(
                    title = "Darkness",
                    value = solidDarkness,
                    range = 0f..1f,
                    defaultValue = 0.4f,
                    onValueChange = onSolidDarknessChange
                )
            }
            NowPlayingBackgroundMode.BLUR -> {
                AppearanceSliderRow(
                    title = "Blur Intensity",
                    value = blurIntensity,
                    range = 10f..250f,
                    defaultValue = 120f,
                    onValueChange = onBlurIntensityChange
                )
                AppearanceSliderRow(
                    title = "Darkness",
                    value = blurDarkness,
                    range = 0f..1f,
                    defaultValue = 0.5f,
                    onValueChange = onBlurDarknessChange
                )
            }
        }
    }
}

fun android.content.Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun TelegramCloudContent(
    uiState: PlayerUiState,
    viewModel: PlayerViewModel,
    onNavigateToTelegramSettings: () -> Unit
) {
    val telegramChannels = uiState.telegramChannels
    var telegramUrl by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.resetTelegramLoginForm()
        }
    }

    val telegramAccent = Color(0xFF2AABEE)

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(BxRadius.Lg),
            colors = CardDefaults.cardColors(
                containerColor = CardSurface.copy(alpha = 0.85f)
            ),
            border = BorderStroke(
                1.2.dp,
                telegramAccent.copy(0.3f)
            )
        ) {
            Column(
                modifier = Modifier
                    .background(telegramAccent.copy(alpha = 0.04f))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = telegramUrl,
                    onValueChange = { telegramUrl = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Channel URL or @username...", color = Color.Gray, fontSize = 14.sp) },
                    trailingIcon = {
                        TextButton(
                            onClick = {
                                if (telegramUrl.isNotBlank()) {
                                    viewModel.addTelegramChannel(telegramUrl)
                                    telegramUrl = ""
                                }
                            }
                        ) {
                            val isExisting = telegramChannels.any { it.url.contains(telegramUrl, true) || it.name.contains(telegramUrl, true) }
                            Text(if (isExisting) "Search" else "Join",
                                color = Color(0xFF2AABEE), fontWeight = FontWeight.Bold)
                        }
                    },
                    shape = RoundedCornerShape(BxRadius.Sm),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF2AABEE).copy(0.5f),
                        unfocusedBorderColor = Color.White.copy(0.1f),
                        focusedContainerColor = Color.Black.copy(0.2f),
                        unfocusedContainerColor = Color.Black.copy(0.2f),
                        cursorColor = Color(0xFF2AABEE)
                    ),
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(fontFamily = appFontFamily, color = Color.White, fontSize = 14.sp)
                )

                val error = uiState.telegramSyncErrorMessage
                val status = uiState.enrichmentStatus

                if (error != null) {
                    Text(
                        text = error,
                        color = if (error.contains("failed", ignoreCase = true)) Color.Red else Color(0xFF2AABEE),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                    )
                } else if (status != null && uiState.selectedTelegramChannelUrl != null) {
                    Text(
                        text = status,
                        color = Color(0xFF2AABEE),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                    )
                }

                if (telegramChannels.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    telegramChannels.forEach { channel ->
                        TelegramChannelRow(
                            channel = channel,
                            onSync = { viewModel.syncTelegramChannel(channel.url) },
                            onToggle = { enabled -> viewModel.toggleTelegramChannelEnabled(channel.url, enabled) },
                            onRemove = { viewModel.removeTelegramChannel(channel.url) }
                        )
                    }
                }

                HorizontalDivider(color = Color.White.copy(0.08f), modifier = Modifier.padding(vertical = 8.dp))

                CloudSettingsButton(
                    title = "Telegram Settings",
                    subtitle = "Network, data saver and sync options",
                    icon = Icons.Rounded.Settings,
                    accentColor = Color(0xFF2AABEE),
                    onClick = onNavigateToTelegramSettings
                )

                Spacer(Modifier.height(8.dp))

                TelegramLoginCard(uiState, viewModel)
            }
        }
    }
}

/**
 * Lyric Style: a live preview, the lyric design grid and that design's options. The lyric providers live in their
 * own "Lyrics" menu.
 */
@Composable
fun LyricsSubtitleContent(uiState: PlayerUiState, playerViewModel: PlayerViewModel) {
    val design = uiState.appearance.lyricDesign
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        com.beatraxus.app.ui.components.LyricDesignPreviewCard(
            design = design,
            albumInk = uiState.appearance.lyricInkAlbumColor,
            brightUnsung = uiState.appearance.lyricInkBrightUnsung
        )

        SettingsGroupLabel("DESIGN")
        com.beatraxus.app.ui.components.LyricDesignPicker(
            selected = design,
            onSelect = { playerViewModel.setLyricDesign(it) }
        )

        if (design != com.beatraxus.app.model.LyricDesign.CLASSIC) {
            SettingsGroupLabel("OPTIONS")
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.White.copy(0.04f))
                    .border(1.dp, Color.White.copy(0.08f), RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (design == com.beatraxus.app.model.LyricDesign.SPECTRAL_INK) {
                    AppearanceToggleRow(
                        title = "Ink from album art",
                        subtitle = "Fills the letters with the exact opposite colour of the album art. Off, or a song with no cover = white ink",
                        checked = uiState.appearance.lyricInkAlbumColor,
                        onCheckedChange = { playerViewModel.setLyricInkAlbumColor(it) }
                    )
                    HorizontalDivider(color = Color.White.copy(0.06f))
                }
                if (design == com.beatraxus.app.model.LyricDesign.SPECTRAL_INK ||
                    design == com.beatraxus.app.model.LyricDesign.WAVEFORM_RIBBON
                ) {
                    AppearanceToggleRow(
                        title = "Brighter unfilled words",
                        subtitle = "Adds a little white to the words of the current line that are not filled yet",
                        checked = uiState.appearance.lyricInkBrightUnsung,
                        onCheckedChange = { playerViewModel.setLyricInkBrightUnsung(it) }
                    )
                    HorizontalDivider(color = Color.White.copy(0.06f))
                }
                if (design == com.beatraxus.app.model.LyricDesign.SOUNDSTAGE) {
                    AppearanceToggleRow(
                        title = "Disconnect lyric from the ball",
                        subtitle = "On: the current line stays still while the ball moves. Off: the line moves with the ball. " +
                            if (uiState.dsp.config.surroundEnabled) "Surround is on now." else "The ball sweeps the stage when Surround is on.",
                        checked = !uiState.appearance.lyricStageFollowBall,
                        onCheckedChange = { playerViewModel.setLyricStageFollowBall(!it) }
                    )
                    HorizontalDivider(color = Color.White.copy(0.06f))
                }
                AppearanceToggleRow(
                    title = "React to the music",
                    subtitle = "The design pulses with the beat and bass and leans with the stereo position of the sound. Off = it only follows the song timing",
                    checked = uiState.appearance.lyricDesignReactive,
                    onCheckedChange = { playerViewModel.setLyricDesignReactive(it) }
                )
            }
        }
    }
}

@Composable
fun LyricsDatabaseContent(uiState: PlayerUiState, playerViewModel: PlayerViewModel) {
    val appearance = uiState.appearance
    var providerOrder by remember(appearance.lyricsProviderOrder) {
        mutableStateOf(appearance.lyricsProviderOrder)
    }
    val lazyListState = rememberLazyListState()
    val reorderableLazyListState = rememberReorderableLazyListState(lazyListState) { from, to ->
        providerOrder = providerOrder.toMutableList().apply {
            add(to.index, removeAt(from.index))
        }
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            text = "Drag ≡ to change priority. The source at the top is tried first. Tick the sources you want to use.",
            color = Color.White.copy(0.5f),
            fontSize = 12.sp,
            lineHeight = 18.sp,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        AppearanceToggleRow(
            title = "Show all lyrics",
            subtitle = "Let me pick from every enabled source in the lyrics view",
            checked = appearance.lyricsShowAll,
            onCheckedChange = { playerViewModel.setLyricsShowAll(it) }
        )

        LazyColumn(
            state = lazyListState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            items(items = providerOrder, key = { it }) { providerId ->
                val provider = LyricsProviderRegistry.providers.find { it.id == providerId }
                if (provider != null) {
                    ReorderableItem(reorderableLazyListState, key = providerId) { isDragging ->
                        val elevation by animateDpAsState(if (isDragging) 12.dp else 0.dp, label = "elevation")
                        val isConfigured = provider.isConfigured
                        val isEnabled = isConfigured && appearance.lyricsEnabledProviders.contains(providerId)
                        val haptic = LocalHapticFeedback.current

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(elevation, RoundedCornerShape(BxRadius.Md))
                                .clickable(enabled = isConfigured) {
                                    val enabledConfiguredCount = appearance.lyricsEnabledProviders.count { id ->
                                        LyricsProviderRegistry.providers.find { it.id == id }?.isConfigured == true
                                    }
                                    if (isEnabled && enabledConfiguredCount == 1) {
                                        // Ignore tap, can't untick last enabled
                                    } else {
                                        playerViewModel.setLyricsProviderEnabled(providerId, !isEnabled)
                                    }
                                },
                            color = if (isDragging) Color.White.copy(0.15f) else CardSurface.copy(alpha = if (isConfigured) 0.6f else 0.3f),
                            shape = RoundedCornerShape(BxRadius.Md),
                            border = BorderStroke(1.dp, if (isDragging) PremiumAccent.copy(0.5f) else Color.White.copy(0.08f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.05f))
                                        .draggableHandle(
                                            onDragStarted = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            },
                                            onDragStopped = {
                                                playerViewModel.setLyricsProviderOrder(providerOrder)
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.DragHandle,
                                        null,
                                        tint = if (isDragging) PremiumAccent else Color.White.copy(0.4f),
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(Modifier.width(16.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = provider.displayName,
                                            color = if (isConfigured) Color.White else Color.White.copy(0.5f),
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (provider.experimental) {
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = "EXPERIMENTAL",
                                                color = Color(0xFFFF8800).copy(0.9f),
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Black,
                                                letterSpacing = 0.5.sp,
                                                modifier = Modifier
                                                    .border(0.5.dp, Color(0xFFFF8800).copy(0.3f), RoundedCornerShape(4.dp))
                                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                                            )
                                        }
                                        if (provider.requiresVideoId) {
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = "VIDEO ID",
                                                color = PrimaryCyan.copy(0.9f),
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Black,
                                                letterSpacing = 0.5.sp,
                                                modifier = Modifier
                                                    .border(0.5.dp, PrimaryCyan.copy(0.3f), RoundedCornerShape(4.dp))
                                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = if (isConfigured) provider.description else "Not available yet",
                                        color = if (isConfigured) Color.White.copy(0.55f) else Color.White.copy(0.35f),
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(16.dp))
                                if (isConfigured && isEnabled) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = PremiumAccent,
                                        modifier = Modifier.size(24.dp)
                                    )
                                } else {
                                    Spacer(Modifier.size(24.dp))
                                }
                            }
                        }
                    }
                }
            }
            // Last row of the list (scrolls with the providers, not pinned to the screen bottom).
            item(key = "default_order_button") {
                DefaultLookButton(
                    text = "Default order",
                    onClick = { playerViewModel.resetLyricsProviderOrder() }
                )
            }
        }
    }
}

/**
 * Audio feature 13: the shortest song kept in the library, and the list of songs the listener hid
 * (with a way to show them again). Sits under the music folders in Settings.
 */
@Composable
private fun SongFiltersSection(uiState: PlayerUiState, viewModel: PlayerViewModel) {
    val hiddenSongs by viewModel.hiddenSongs.collectAsStateWithLifecycle()
    val belowMin by viewModel.songsBelowMinDuration.collectAsStateWithLifecycle()
    var showHidden by remember { mutableStateOf(false) }

    Column {
        Text(
            "Minimum song length",
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            "Songs shorter than this are left out of your library.",
            color = Color.White.copy(0.45f),
            fontSize = 11.sp
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            com.beatraxus.app.model.SongVisibility.MIN_DURATION_CHOICES_SEC.forEach { sec ->
                val selected = uiState.minSongDurationSec == sec
                Surface(
                    onClick = { viewModel.setMinSongDurationSec(sec) },
                    shape = RoundedCornerShape(BxRadius.Sm),
                    color = if (selected) PremiumAccent.copy(0.18f) else Color.White.copy(0.05f),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (selected) PremiumAccent.copy(0.5f) else Color.White.copy(0.08f)
                    )
                ) {
                    Text(
                        com.beatraxus.app.model.SongVisibility.label(sec),
                        color = if (selected) PremiumAccent else Color.White.copy(0.7f),
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }
        if (uiState.minSongDurationSec > 0 && belowMin > 0) {
            Spacer(Modifier.height(8.dp))
            Text(
                "$belowMin song${if (belowMin != 1) "s are" else " is"} left out right now.",
                color = Color.White.copy(0.45f),
                fontSize = 11.sp
            )
        }

        Spacer(Modifier.height(20.dp))
        HorizontalDivider(color = Color.White.copy(0.06f))
        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Hidden songs",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    if (hiddenSongs.isEmpty()) "None. Use Hide in a song's menu to hide one."
                    else "${hiddenSongs.size} song${if (hiddenSongs.size != 1) "s" else ""} hidden",
                    color = Color.White.copy(0.45f),
                    fontSize = 11.sp
                )
            }
            if (hiddenSongs.isNotEmpty()) {
                Surface(
                    onClick = { showHidden = true },
                    shape = RoundedCornerShape(BxRadius.Sm),
                    color = PremiumAccent.copy(0.12f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, PremiumAccent.copy(0.3f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Visibility, null, tint = PremiumAccent, modifier = Modifier.size(16.dp))
                        Text("Manage", color = PremiumAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showHidden) {
        AlertDialog(
            onDismissRequest = { showHidden = false },
            containerColor = bgTone(0xFF1A1A1A),
            titleContentColor = Color.White,
            textContentColor = Color.White.copy(0.7f),
            title = { Text("Hidden songs") },
            text = {
                if (hiddenSongs.isEmpty()) {
                    Text("No hidden songs.")
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                        items(hiddenSongs, key = { it.id }) { song ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        song.title,
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                    Text(
                                        song.artist,
                                        color = Color.White.copy(0.5f),
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { viewModel.unhideSongs(listOf(song.id)) }) {
                                    Icon(
                                        Icons.Rounded.Visibility,
                                        contentDescription = "Show song",
                                        tint = PremiumAccent
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHidden = false }) { Text("Done", color = PremiumAccent) }
            },
            dismissButton = {
                if (hiddenSongs.isNotEmpty()) {
                    TextButton(onClick = { viewModel.unhideAllSongs(); showHidden = false }) {
                        Text("Show all", color = Color.White.copy(0.7f))
                    }
                }
            }
        )
    }
}

package com.beatraxus.app.ui.components.dsp

import com.beatraxus.app.ui.theme.BxRadius
import com.beatraxus.app.ui.theme.BgGradBottom
import com.beatraxus.app.ui.theme.BgGradTop
import com.beatraxus.app.ui.theme.BgInk
import com.beatraxus.app.ui.theme.BgPanel
import com.beatraxus.app.ui.theme.BgPanelDeep
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.lerp
import android.graphics.Shader
import android.os.Build
import androidx.activity.compose.BackHandler
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.math.min
import com.beatraxus.app.model.AUDIO_UPSCALER_SOURCES
import com.beatraxus.app.model.DspConfig
import com.beatraxus.app.model.DspStageState
import com.beatraxus.app.model.SpatialUiMode
import com.beatraxus.app.model.stageStates
import com.beatraxus.app.ui.components.BitPerfectUnbypassRow
import com.beatraxus.app.ui.components.PremiumSwitch
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Rect
import androidx.compose.foundation.relocation.BringIntoViewResponder
import androidx.compose.foundation.relocation.bringIntoViewResponder
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.onFocusChanged
import com.beatraxus.app.utils.PresetExporter
import java.io.OutputStreamWriter
import java.io.InputStreamReader
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.beatraxus.app.model.AutoEqProfileSummary
import com.beatraxus.app.model.ParametricEqBand
import com.beatraxus.app.model.PlayerUiState
import com.beatraxus.app.repository.DspPreferences
import com.beatraxus.app.ui.components.PremiumSwitch
import com.beatraxus.app.viewmodel.PlayerViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.*
import com.beatraxus.app.ui.theme.appFontFamily
import com.beatraxus.app.ui.theme.Icon

// Studio DSP dual colour palette. Defaults to Yellow + Orange ("Solar Flare") and follows
// Settings > Appearance > Dual Colour Palette. All values are derived from two colours and
// read from snapshot state, so the whole screen recolours live.
private val Pal get() = com.beatraxus.app.ui.theme.DspPaletteState.current
private val PremiumSurface get() = Pal.surface           // Tinted obsidian
private val PremiumAccent get() = Pal.accent             // Primary colour
private val PremiumAccentSoft get() = Pal.accentSoft     // Soft glow
private val GraphicGold get() = Pal.graphic              // Graph dots / fill tint
private val DspViolet get() = Pal.secondary              // Secondary colour (name kept for call sites)
private val DspPink get() = Pal.tertiary                 // Tertiary accent (hue-shifted secondary)
private val DspSheet get() = Pal.sheet                   // Dialog / sheet container
private val DspSheetHigh get() = Pal.sheetHigh           // Raised container
private val DspInk get() = Pal.ink                       // Deepest inset background
private val DspBgTop get() = Pal.bgTop
private val DspBgBottom get() = Pal.bgBottom
private val DspPanelDeep get() = Pal.panelDeep
private val DspPanelRaised get() = Pal.panelRaised
private val DspMetalHigh get() = Pal.metalHigh
private val DspMetalMid get() = Pal.metalMid
private val DspMetalLow get() = Pal.metalLow

// Active EQ curve colour: clean white when the EQ is on (inactive stays dim grey).
private val EqLineStart get() = Pal.accent
private val EqLineEnd get() = Pal.secondary

/**
 * "Stage is live" colour: the opposite (complementary) hue of the palette's primary colour, kept bright and saturated
 * so it never matches the rest of the DSP screen and follows the chosen palette. Used ONLY by the pipeline header
 * (page tabs and the lines between them) - no other control on the Studio DSP pages uses it.
 */

/**
 * Shared glass panel used by every DSP card. Same recipe as the Settings cards (SettingsSection):
 * dark neutral glass, hairline rim that only whispers the palette accent, soft top tint.
 */
private fun Modifier.dspPanel(radius: androidx.compose.ui.unit.Dp = 24.dp): Modifier = this
    .clip(RoundedCornerShape(radius))
    .background(Brush.verticalGradient(listOf(BgPanel.copy(alpha = 0.88f), BgPanelDeep.copy(alpha = 0.92f))))
    .background(Brush.radialGradient(listOf(PremiumAccent.copy(alpha = 0.07f), Color.Transparent), radius = 700f))
    .border(
        1.dp,
        Brush.linearGradient(listOf(PremiumAccent.copy(alpha = 0.55f), PremiumAccent.copy(alpha = 0.10f), DspViolet.copy(alpha = 0.45f))),
        RoundedCornerShape(radius)
    )

/**
 * Inner dark card used inside a DSP page. Same recipe as the Surround page's CHANNEL LEVELS / PRESETS cards, so
 * Master and Reverb group their controls the same way.
 */
private fun Modifier.dspSubPanel(): Modifier = this
    .clip(RoundedCornerShape(BxRadius.Md))
    .background(Brush.verticalGradient(listOf(BgGradTop, BgGradBottom)))
    .border(1.dp, Brush.verticalGradient(listOf(PremiumAccent.copy(0.28f), Color.White.copy(0.05f))), RoundedCornerShape(BxRadius.Md))
    .padding(12.dp)

/** Page header shared with the Surround page: icon tile, title with a one-line subtitle, and a trailing control. */
@Composable
private fun DspPageHeader(
    icon: ImageVector,
    title: String,
    subtitle: String,
    trailing: @Composable () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(BxRadius.Md))
                .background(Brush.linearGradient(listOf(PremiumAccent.copy(0.30f), DspViolet.copy(0.14f))))
                .border(1.dp, PremiumAccent.copy(0.55f), RoundedCornerShape(BxRadius.Md)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = PremiumAccent, modifier = Modifier.size(24.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontWeight = FontWeight.Black, fontSize = 14.sp, letterSpacing = 1.5.sp)
            Text(subtitle, color = Color.White.copy(0.55f), fontSize = 10.sp)
        }
        trailing()
    }
}

/** Pill button used for the Reverb preset picker and its quick actions (Surround's layout-button look). */
private fun Modifier.dspPill(enabled: Boolean = true): Modifier = this
    .clip(RoundedCornerShape(50))
    .background(BgPanel.copy(0.9f))
    .border(1.dp, Color.White.copy(if (enabled) 0.12f else 0.06f), RoundedCornerShape(50))

/**
 * Top page switcher. One stage node per page joined by pipeline lines, with larger nodes and 10sp labels so it reads
 * like the rest of the app. A white bar slides with the pager swipe. If a page option is ON, a small white dot appears at the top right of its icon.
 */
@Composable
private fun DspTabBar(
    pagerState: androidx.compose.foundation.pager.PagerState,
    states: List<DspStageState>,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit
) {
    val icons = listOf(Icons.Rounded.GraphicEq, Icons.Rounded.SurroundSound, Icons.Rounded.AutoAwesome, Icons.Rounded.Waves, Icons.Rounded.Layers)
    val labels = listOf("EQ", "SURROUND", "MASTER", "REVERB", "STEMS")
    val current = pagerState.currentPage
    Column(modifier = modifier) {
        Row(modifier = Modifier.fillMaxWidth()) {
            labels.forEachIndexed { i, label ->
                val selected = current == i
                val state = states.getOrElse(i) { DspStageState.OFF }
                val on = state == DspStageState.ON
                val bypassed = state == DspStageState.BYPASS
                val tint by animateColorAsState(
                    when {
                        selected -> PremiumAccent
                        bypassed -> Color.White.copy(alpha = 0.40f)
                        else -> Color.White.copy(alpha = 0.55f)
                    },
                    label = "tab_tint"
                )
                val nodeFill by animateColorAsState(
                    if (selected) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.05f),
                    label = "tab_fill"
                )
                val nodeRim by animateColorAsState(
                    if (selected) PremiumAccent.copy(alpha = 0.85f)
                    else if (bypassed) Color.White.copy(alpha = 0.26f) else Color.White.copy(alpha = 0.14f),
                    label = "tab_rim"
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelect(i) }
                        .padding(top = 4.dp, bottom = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(BxRadius.Sm))
                                .background(nodeFill)
                                .border(1.dp, nodeRim, RoundedCornerShape(BxRadius.Sm)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(icons[i], contentDescription = label, tint = tint, modifier = Modifier.size(17.dp))
                        }
                        if (on) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .align(Alignment.Center)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = 1.dp, y = (-1).dp)
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(Color.White)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = label,
                        color = tint,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.Black else FontWeight.Bold,
                        letterSpacing = 0.6.sp,
                        maxLines = 1
                    )
                }
            }
        }
        Spacer(Modifier.height(2.dp))
        val tabCount = labels.size
        val pagePos: Float = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
            .coerceIn(0f, (tabCount - 1).toFloat())
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
        ) {
            val barH: Float = size.height
            val totalW: Float = size.width
            val tabW: Float = totalW / tabCount.toFloat()
            val inset: Float = tabW * 0.2f
            val startX: Float = pagePos * tabW
            drawRoundRect(
                color = Color.White.copy(alpha = 0.08f),
                size = Size(totalW, barH),
                cornerRadius = CornerRadius(barH / 2f, barH / 2f)
            )
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(PremiumAccent.copy(0.35f), PremiumAccent, PremiumAccent.copy(0.35f)),
                    startX = startX,
                    endX = startX + tabW
                ),
                topLeft = Offset(startX + inset, 0f),
                size = Size(tabW - inset * 2f, barH),
                cornerRadius = CornerRadius(barH / 2f, barH / 2f)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DspScreen(
    viewModel: PlayerViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var isSearchFocused by remember { mutableStateOf(false) }
    var customPresetName by remember { mutableStateOf("") }
    val builtInPresets = remember { builtInEqPresets() }
    var showPresetsSheet by remember { mutableStateOf(false) }
    var showSavedPresetsSheet by remember { mutableStateOf(false) }
    var presetToRename by remember { mutableStateOf<String?>(null) }
    var newPresetName by remember { mutableStateOf("") }
    var showSaveDialog by remember { mutableStateOf(false) }
    var showDevicePicker by remember { mutableStateOf(false) }
    var showDeviceEq by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showAiPopup by remember { mutableStateOf(false) }
    var showTransducerPicker by remember { mutableStateOf(false) }
    var editingValue by remember { mutableStateOf<EditingValue?>(null) }
    var lastBackTime by remember { mutableLongStateOf(0L) }

    val safeBack = {
        val currentTime = System.currentTimeMillis()
        if (currentTime - lastBackTime > 500) {
            lastBackTime = currentTime
            if (editingValue == null && !showMenu && !showSaveDialog) {
                onBack()
            } else {
                editingValue = null
                showMenu = false
                showSaveDialog = false
            }
        }
    }

    // State to hold JSON for export callback
    var exportJson by remember { mutableStateOf("") }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri?.let {
            try {
                context.contentResolver.openOutputStream(it)?.use { outputStream ->
                    OutputStreamWriter(outputStream).use { writer ->
                        writer.write(exportJson)
                    }
                }
                android.widget.Toast.makeText(context, "Presets exported successfully", android.widget.Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                e.printStackTrace()
                android.widget.Toast.makeText(context, "Export failed: ${e.localizedMessage}", android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            try {
                context.contentResolver.openInputStream(it)?.use { inputStream ->
                    InputStreamReader(inputStream).use { reader ->
                        val json = reader.readText()
                        val presets = PresetExporter.parseJson(json)
                        if (presets != null && presets.isNotEmpty()) {
                            viewModel.importEqPresets(presets)
                            val summary = if (presets.size == 1) "'${presets[0].name}'" else "${presets.size} presets"
                            android.widget.Toast.makeText(context, "Imported $summary", android.widget.Toast.LENGTH_SHORT).show()
                        } else {
                            android.widget.Toast.makeText(context, "No valid presets found in file", android.widget.Toast.LENGTH_LONG).show()
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                android.widget.Toast.makeText(context, "Import failed: ${e.localizedMessage}", android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }


    BackHandler(onBack = safeBack)

    // Real-time FFT state for Graphic Response.
    // The capture window keeps returning the LAST buffer after pause, which froze the bars at the
    // paused position. While not playing we now drop the buffer and let the bars fall to rest.
    var liveFftBars by remember { mutableStateOf(FloatArray(32)) }
    val isPlayingState by rememberUpdatedState(uiState.isPlaying)
    LaunchedEffect(viewModel) {
        val fftSize = 512
        val ring = FloatArray(fftSize)
        var ringPos = 0
        var smooth = FloatArray(32)
        while (true) {
            if (!isPlayingState) {
                // Paused / stopped: clear history and release the bars smoothly.
                java.util.Arrays.fill(ring, 0f)
                var anyLeft = false
                val fallen = FloatArray(smooth.size) { i ->
                    val v = smooth[i] * 0.78f
                    if (v > 0.004f) { anyLeft = true; v } else 0f
                }
                smooth = fallen
                if (anyLeft || liveFftBars.any { it > 0f }) liveFftBars = fallen
                if (anyLeft) withFrameNanos { } else delay(120)
                continue
            }
            val capture = viewModel.captureLiveWindow()
            if (capture != null && capture.samples.isNotEmpty()) {
                val ch = capture.channels.coerceAtLeast(1)
                val frames = capture.samples.size / ch
                if (frames > 0) {
                    for (f in 0 until frames) {
                        val l = capture.samples[f * ch]
                        val r = if (ch > 1) capture.samples[f * ch + 1] else l
                        val m = (l + r) * 0.5f
                        ring[ringPos] = if (m - m != 0f) 0f else m // NaN / Infinity would make every bar NaN
                        ringPos = (ringPos + 1) % fftSize
                    }
                    val windowed = FloatArray(fftSize) { idx ->
                        val sample = ring[(ringPos + idx) % fftSize]
                        val hann = 0.5f - 0.5f * cos(2.0 * PI * idx / (fftSize - 1)).toFloat()
                        sample * hann
                    }
                    val mags = fftMagnitude(windowed)
                    val bars = FloatArray(32)
                    val numBins = mags.size
                    val logMin = log10(40.0)
                    val logMax = log10(20000.0)
                    for (b in bars.indices) {
                        val fStart = 10.0.pow(logMin + (b.toDouble() / bars.size) * (logMax - logMin))
                        val fEnd = 10.0.pow(logMin + ((b + 1).toDouble() / bars.size) * (logMax - logMin))
                        val binStart = (fStart * fftSize / 44100.0).toInt().coerceIn(0, numBins - 1)
                        val binEnd = (fEnd * fftSize / 44100.0).toInt().coerceIn(binStart + 1, numBins)
                        var sum = 0f
                        var count = 0
                        for (i in binStart until binEnd) {
                            sum += mags[i]
                            count++
                        }
                        if (count > 0) {
                            val boost = 1.0f + (b.toFloat() / bars.size) * 1.5f
                            val v = sum / count / (fftSize / 8f) * boost
                            bars[b] = if (v - v != 0f) 0f else v.coerceIn(0f, 1f)
                        }
                    }
                    // fast attack, smooth release
                    for (i in bars.indices) {
                        smooth[i] = if (bars[i] > smooth[i]) bars[i] else smooth[i] * 0.82f + bars[i] * 0.18f
                    }
                    liveFftBars = smooth.copyOf()
                }
            }
            withFrameNanos { } // one update per screen frame (120 Hz screens get 120), not a fixed 60 fps
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(BgInk, Color.Black)))
    ) {
        // Faint palette glows only - the base stays neutral black so the screen sits with Settings, Library, Now Playing.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(PremiumAccent.copy(alpha = 0.05f), Color.Transparent),
                        center = Offset(80f, 60f),
                        radius = 1300f
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(DspViolet.copy(alpha = 0.05f), Color.Transparent),
                        center = Offset(1050f, 2300f),
                        radius = 1500f
                    )
                )
        )

        // Pages: 0 EQ, 1 Surround, 2 Master, 3 Reverb, 4 Stems (Stem Mixer replaced the Spatial page)
        val pagerState = rememberPagerState(pageCount = { 5 })
        val pageScope = rememberCoroutineScope()
        // Per stage: ON when something on its page is switched on, BYPASS when the whole chain (A/B bypass) or
        // Bit-Perfect bypasses it, otherwise OFF.
        val stageStates = remember(uiState.dsp.config) { uiState.dsp.config.stageStates() }

        Scaffold(
            containerColor = Color.Transparent,
            modifier = Modifier.background(Color.Transparent),
            contentWindowInsets = WindowInsets.systemBars,
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(BgInk.copy(alpha = 0.55f))
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(bottom = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Same bar as Settings: glass back button on the left, centred black title.
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.05f), CircleShape)
                                .border(1.dp, Color.White.copy(alpha = 0.10f), CircleShape)
                                .clickable(onClick = safeBack),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        Column(
                            modifier = Modifier.padding(horizontal = 52.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "STUDIO DSP",
                                color = Color(0xFFF4F6F8),
                                style = androidx.compose.ui.text.TextStyle(
                                    fontFamily = appFontFamily,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 20.sp,
                                    letterSpacing = 2.sp,
                                    textAlign = TextAlign.Center
                                ),
                                maxLines = 1
                            )
                            val deviceMaxInput = com.beatraxus.app.model.formatDeviceMaxInput(
                                uiState.outputMaxSampleRate, uiState.outputMaxBitDepth
                            )
                            // The full output name ("DAC -> IEM") wraps onto a second line instead of scrolling sideways,
                            // so it is always readable. Tapping it opens the IEM / headphone picker.
                            val canPair = uiState.dsp.outputAcceptsTransducer
                            val detailLine = buildList {
                                if (deviceMaxInput.isNotBlank()) add("Max $deviceMaxInput")
                                if (canPair && uiState.dsp.activeTransducerName.isBlank()) add("Tap to set IEM / headphones")
                            }.joinToString("  \u2022  ")
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(BxRadius.Xs))
                                    .clickable(enabled = canPair) { showTransducerPicker = true }
                            ) {
                                Text(
                                    text = uiState.dsp.activeOutputDeviceLabel,
                                    color = Color.White.copy(alpha = 0.75f),
                                    fontSize = 11.sp,
                                    letterSpacing = 0.3.sp,
                                    lineHeight = 14.sp,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (detailLine.isNotEmpty()) {
                                    Text(
                                        text = detailLine,
                                        color = Color.White.copy(alpha = 0.50f),
                                        fontSize = 10.sp,
                                        letterSpacing = 0.3.sp,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    DspTabBar(
                        pagerState = pagerState,
                        states = stageStates,
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .widthIn(max = 400.dp)
                            .fillMaxWidth(),
                        onSelect = { i -> pageScope.launch { pagerState.animateScrollToPage(i) } }
                    )
                }
                // Hairline under the bar, same accent fade as Settings.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Brush.horizontalGradient(listOf(Color.Transparent, PremiumAccent.copy(alpha = 0.55f), Color.Transparent)))
                )
            }
        ) { paddingValues ->
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                verticalAlignment = Alignment.Top
            ) { page ->
                val pageBody: @Composable ColumnScope.() -> Unit = {
                    if (page == 0) {
                        // Settings text moved to top bar
                        val currentGains = uiState.dsp.config.eqBands.map { it.gainDb }
                        val activePresetName = uiState.dsp.customEqPresets.find { it.bands.map { b -> b.gainDb } == currentGains }?.name
                            ?: builtInPresets.find { it.gains == currentGains }?.name
                            ?: "Custom"

                        val aiProfiles by viewModel.aiEqProfiles.collectAsStateWithLifecycle()
                        val aiDeviceNow by viewModel.aiEqDevice.collectAsStateWithLifecycle()
                        val currentAiProfile = uiState.currentSong?.id?.let { aiProfiles[it] }
                        // What the engine really applies: the song's own EQ merged with the output device's EQ at the
                        // chosen strength. The graph and faders must show this, not the song-only (0 % device) curve.
                        val tasteCfg = uiState.dsp.config
                        val appliedAiGains = remember(currentAiProfile, aiDeviceNow, tasteCfg.aiEqDeviceStrength, tasteCfg.aiEqTasteBass, tasteCfg.aiEqTastePresence, tasteCfg.aiEqTasteAir) {
                            com.beatraxus.app.engine.aieq.AiEqTaste.apply(
                            if (currentAiProfile != null) {
                                com.beatraxus.app.engine.aieq.AiEqBlendCache
                                    .get(currentAiProfile, aiDeviceNow, uiState.dsp.config.aiEqDeviceStrength).gains
                            } else {
                                // No song profile yet: the pipeline applies the device correction alone.
                                com.beatraxus.app.engine.aieq.AiEqBlend
                                    .blend(FloatArray(com.beatraxus.app.engine.aieq.AiEqKnowledge.BAND_COUNT), aiDeviceNow, uiState.dsp.config.aiEqDeviceStrength).gains
                            },
                            tasteCfg.aiEqTasteBass, tasteCfg.aiEqTastePresence, tasteCfg.aiEqTasteAir
                            )
                        }
                        PremiumGraphicCard(
                            uiState = uiState,
                            presetName = activePresetName,
                            aiProfile = currentAiProfile,
                            aiGains = appliedAiGains,
                            fftBars = { liveFftBars }
                        )

                        UnifiedPresetSection(
                            uiState = uiState,
                            viewModel = viewModel,
                            presets = builtInPresets,
                            customPresetName = customPresetName,
                            onNameChange = { customPresetName = it },
                            showSaveDialog = showSaveDialog,
                            onToggleSaveDialog = { showSaveDialog = it },
                            onSave = {
                                if (customPresetName.isNotBlank()) {
                                    viewModel.saveCustomEqPreset(customPresetName)
                                    customPresetName = ""
                                    showSaveDialog = false
                                }
                            },
                            onImport = { importLauncher.launch(arrayOf("application/json")) },
                            onExport = {
                                val currentConfig = uiState.dsp.config
                                val currentGains = currentConfig.eqBands.map { it.gainDb }
                                val activeBuiltIn = builtInPresets.find { it.gains == currentGains }?.name
                                val activeCustom = uiState.dsp.customEqPresets.find { custom ->
                                    custom.bands.map { it.gainDb } == currentGains
                                }?.name

                                val exportName = activeCustom ?: activeBuiltIn ?: "Custom Preset"
                                val safeFileName = exportName.replace(Regex("[^a-zA-Z0-9\\.\\-]"), "_") + ".json"

                                exportJson = PresetExporter.exportToCurrentJson(
                                    name = exportName,
                                    preamp = currentConfig.preampDb,
                                    bands = currentConfig.eqBands
                                )
                                exportLauncher.launch(safeFileName)
                            },
                            showMenu = showMenu,
                            onShowMenuChange = { showMenu = it },
                            onShowSavedPresets = { showSavedPresetsSheet = true },
                            onShowDevicePicker = { showDevicePicker = true },
                            onShowDeviceEq = { showDeviceEq = true }
                        )

                        PremiumEqualizerCard(
                            uiState = uiState,
                            viewModel = viewModel,
                            aiProfile = currentAiProfile,
                            aiGains = appliedAiGains,
                            onShowPresets = { showPresetsSheet = true },
                            onShowAiOptions = { showAiPopup = true },
                            onEditValue = { editingValue = it }
                        )
                    } else if (page == 1) {
                        PremiumSurroundCard(uiState, viewModel)
                    } else if (page == 2) {
                        PremiumMasteringCard(uiState, viewModel, onEditValue = { editingValue = it })
                    } else if (page == 3) {
                        PremiumReverbCard(uiState, viewModel, onEditValue = { editingValue = it })
                    } else {
                        PremiumStemMixerCard(uiState, viewModel)
                    }
                }
                if (page == 0 || page == 2 || page == 3) {
                    // EQ, Master and Reverb scale down a little to fit (never below 85%, so text stays readable);
                    // anything taller than that scrolls instead of shrinking into tiny text.
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .bringIntoViewResponder(PageNoHorizontalReveal)
                    ) {
                        // Freeze the fit-to-height viewport while the keyboard is open. The keyboard shrinks the window
                        // (adjustResize); re-fitting then rescales the whole page under the user's finger and makes the
                        // pager slide sideways ("ghost touches") while the preset name field has focus.
                        val imeVisible = WindowInsets.isImeVisible
                        val stableViewport = remember { intArrayOf(0) }
                        if (!imeVisible || stableViewport[0] == 0) stableViewport[0] = constraints.maxHeight
                        val viewportPx = stableViewport[0]
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                        ) {
                            FitToHeight(
                                viewportHeightPx = viewportPx,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(if (page == 0) 12.dp else 10.dp),
                                    content = pageBody
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        content = pageBody
                    )
                }
            }
        }

        if (showSavedPresetsSheet) {
            ModalBottomSheet(
                onDismissRequest = { showSavedPresetsSheet = false },
                shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                containerColor = DspSheet,
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                dragHandle = {
                    Box(
                        modifier = Modifier
                            .padding(vertical = 12.dp)
                            .size(36.dp, 4.dp)
                            .background(Color.White.copy(alpha = 0.2f), CircleShape)
                    )
                }
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 32.dp)
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item {
                        Text(
                            "MY SAVED PRESETS",
                            color = PremiumAccent,
                            fontWeight = FontWeight.Black,
                            fontSize = 18.sp,
                            letterSpacing = 2.sp
                        )
                    }

                    if (uiState.dsp.customEqPresets.isEmpty()) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(BxRadius.Md),
                                colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.02f))
                            ) {
                                Text(
                                    "No saved presets yet. Create one by adjusting the sliders and using the 'Save' option in the menu.",
                                    modifier = Modifier.padding(24.dp),
                                    color = Color.White.copy(alpha = 0.4f),
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    items(uiState.dsp.customEqPresets) { preset ->
                        val currentGains = uiState.dsp.config.eqBands.map { it.gainDb }
                        val presetGains = preset.bands.map { it.gainDb }
                        val isActive = currentGains == presetGains

                        Card(
                            onClick = {
                                viewModel.applySavedEqPreset(preset.name)
                                showSavedPresetsSheet = false
                            },
                            shape = RoundedCornerShape(BxRadius.Lg),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isActive) PremiumAccent.copy(alpha = 0.1f) else Color.White.copy(alpha = 0.05f)
                            ),
                            border = BorderStroke(1.dp, if (isActive) PremiumAccent.copy(alpha = 0.4f) else Color.White.copy(alpha = 0.1f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            preset.name,
                                            color = if (isActive) PremiumAccent else Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            "PREAMP: ${if (preset.preampDb >= 0) "+" else ""}${preset.preampDb} dB",
                                            color = Color.White.copy(0.4f),
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Black,
                                            letterSpacing = 0.5.sp
                                        )
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (isActive) {
                                            Icon(
                                                Icons.Rounded.CheckCircle,
                                                null,
                                                tint = PremiumAccent,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                        }

                                        var showItemMenu by remember { mutableStateOf(false) }
                                        Box(contentAlignment = Alignment.Center) {
                                            IconButton(
                                                onClick = { showItemMenu = !showItemMenu },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.MoreVert,
                                                    null,
                                                    tint = if (showItemMenu) PremiumAccent else Color.White.copy(0.4f),
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }

                                            androidx.compose.animation.AnimatedVisibility(
                                                visible = showItemMenu,
                                                enter = fadeIn() + expandHorizontally(expandFrom = Alignment.End),
                                                exit = fadeOut() + shrinkHorizontally(shrinkTowards = Alignment.End),
                                                modifier = Modifier.padding(end = 40.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .background(DspSheetHigh, RoundedCornerShape(BxRadius.Sm))
                                                        .border(1.dp, Color.White.copy(0.1f), RoundedCornerShape(BxRadius.Sm))
                                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    IconButton(
                                                        onClick = {
                                                            showItemMenu = false
                                                            presetToRename = preset.name
                                                            newPresetName = preset.name
                                                        },
                                                        modifier = Modifier.size(28.dp)
                                                    ) {
                                                        Icon(Icons.Rounded.Edit, null, tint = PremiumAccent, modifier = Modifier.size(16.dp))
                                                    }
                                                    Box(Modifier.width(1.dp).height(16.dp).background(Color.White.copy(0.1f)))
                                                    IconButton(
                                                        onClick = {
                                                            showItemMenu = false
                                                            viewModel.deleteCustomEqPreset(preset.name)
                                                        },
                                                        modifier = Modifier.size(28.dp)
                                                    ) {
                                                        Icon(Icons.Rounded.DeleteOutline, null, tint = Color.Red.copy(0.7f), modifier = Modifier.size(16.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Graphic Preview below name
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(64.dp)
                                        .clip(RoundedCornerShape(BxRadius.Sm))
                                        .background(Color.Black.copy(0.4f))
                                        .border(1.dp, Color.White.copy(0.05f), RoundedCornerShape(BxRadius.Sm))
                                ) {
                                    EqPreviewGraph(bands = preset.bands, enabled = isActive)
                                }

                                // All Band Values
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    preset.bands.forEach { band ->
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = if (band.frequencyHz >= 1000f) "${(band.frequencyHz / 1000f).toInt()}k" else "${band.frequencyHz.toInt()}",
                                                color = Color.White.copy(0.2f),
                                                fontSize = 7.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "${if (band.gainDb >= 0) "+" else ""}${"%.1f".format(band.gainDb)}",
                                                color = if (isActive) PremiumAccent.copy(0.7f) else Color.White.copy(0.4f),
                                                fontSize = 8.sp,
                                                fontWeight = FontWeight.Bold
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

        if (presetToRename != null) {
            AlertDialog(
                onDismissRequest = { presetToRename = null },
                containerColor = DspSheetHigh,
                title = { Text("Rename Preset", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold) },
                text = {
                    OutlinedTextField(
                        value = newPresetName,
                        onValueChange = { newPresetName = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            cursorColor = PremiumAccent,
                            focusedBorderColor = PremiumAccent,
                            unfocusedBorderColor = Color.White.copy(0.1f)
                        )
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        presetToRename?.let { old ->
                            viewModel.renameCustomEqPreset(old, newPresetName)
                        }
                        presetToRename = null
                    }) {
                        Text("Rename", color = PremiumAccent)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { presetToRename = null }) {
                        Text("Cancel", color = Color.White.copy(0.6f))
                    }
                }
            )
        }

        if (showPresetsSheet) {
            val autoEqListState = rememberLazyListState()
            var isSearchVisible by remember { mutableStateOf(true) }
            val autoEqNestedScrollConnection = remember {
                object : NestedScrollConnection {
                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                        val delta = available.y
                        if (delta > 8f) isSearchVisible = true
                        else if (delta < -8f) isSearchVisible = false
                        return Offset.Zero
                    }
                }
            }

            LaunchedEffect(showPresetsSheet) {
                viewModel.searchAutoEqProfiles()
            }
            Dialog(
                onDismissRequest = { showPresetsSheet = false },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .fillMaxHeight(0.85f)
                        .padding(vertical = 24.dp),
                    shape = RoundedCornerShape(BxRadius.Xl),
                    colors = CardDefaults.cardColors(containerColor = DspSheet),
                    border = BorderStroke(1.dp, Color.White.copy(0.1f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .nestedScroll(autoEqNestedScrollConnection)
                    ) {
                        // Header
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 20.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "AUTO-EQ DATABASE",
                                color = PremiumAccent,
                                fontWeight = FontWeight.Black,
                                fontSize = 16.sp,
                                letterSpacing = 2.sp
                            )
                            IconButton(onClick = { showPresetsSheet = false }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Rounded.Close, null, tint = Color.White.copy(0.4f), modifier = Modifier.size(20.dp))
                            }
                        }

                        BackHandler(enabled = isSearchFocused || showPresetsSheet) {
                            if (isSearchFocused) {
                                focusManager.clearFocus()
                            } else {
                                showPresetsSheet = false
                            }
                        }

                        AnimatedVisibility(
                            visible = isSearchVisible,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Box(modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp)) {
                                OutlinedTextField(
                                    value = uiState.dsp.autoEqQuery,
                                    onValueChange = {
                                        viewModel.setAutoEqQuery(it)
                                        viewModel.searchAutoEqProfiles()
                                    },
                                    placeholder = { Text("Search 1000+ models...", color = Color.White.copy(alpha = 0.3f), fontSize = 12.sp) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(56.dp)
                                        .onFocusChanged { isSearchFocused = it.isFocused },
                                    shape = RoundedCornerShape(BxRadius.Sm),
                                    singleLine = true,
                                    textStyle = androidx.compose.ui.text.TextStyle(fontFamily = appFontFamily, fontSize = 13.sp),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(onSearch = {
                                        viewModel.searchAutoEqProfiles()
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                    }),
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Search, null, tint = Color.White.copy(alpha = 0.4f), modifier = Modifier.size(18.dp))
                                    },
                                    trailingIcon = {
                                        if (uiState.dsp.autoEqQuery.isNotEmpty()) {
                                            IconButton(onClick = {
                                                viewModel.setAutoEqQuery("")
                                                viewModel.searchAutoEqProfiles()
                                            }) {
                                                Icon(Icons.Rounded.Close, null, tint = Color.White.copy(alpha = 0.4f), modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = PremiumAccent,
                                        unfocusedBorderColor = Color.White.copy(alpha = 0.1f),
                                        cursorColor = PremiumAccent,
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        focusedContainerColor = Color.White.copy(alpha = 0.05f),
                                        unfocusedContainerColor = Color.White.copy(alpha = 0.05f)
                                    )
                                )
                            }
                        }

                        LazyColumn(
                            state = autoEqListState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(horizontal = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        "POPULAR MODELS",
                                        color = Color.White.copy(alpha = 0.4f),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = 0.5.sp
                                    )
                                    val popular = listOf("Sony WH-1000XM4", "Sennheiser HD 600", "AirPods Pro", "Bose QC35")
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        popular.forEach { model ->
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(BxRadius.Xs))
                                                    .background(Color.White.copy(alpha = 0.05f))
                                                    .clickable {
                                                        viewModel.setAutoEqQuery(model)
                                                        viewModel.searchAutoEqProfiles()
                                                    }
                                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                                            ) {
                                                Text(model, color = Color.White, fontSize = 11.sp)
                                            }
                                        }
                                    }
                                }
                            }

                            item {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Rounded.Earbuds, null, tint = PremiumAccent, modifier = Modifier.size(16.dp))
                                    val count = uiState.dsp.autoEqResults.size
                                    Text(
                                        if (uiState.dsp.autoEqQuery.isBlank()) "ALL PROFILES ($count)" else "SEARCH RESULTS ($count)",
                                        color = Color.White.copy(alpha = 0.5f),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        letterSpacing = 1.sp
                                    )
                                }
                            }

                            if (uiState.dsp.autoEqLoading) {
                                item {
                                    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(color = PremiumAccent, strokeWidth = 3.dp)
                                    }
                                }
                            }

                            item {
                                uiState.dsp.config.autoEqProfile?.let {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(BxRadius.Sm))
                                            .background(PremiumAccent.copy(alpha = 0.1f))
                                            .border(1.dp, PremiumAccent.copy(alpha = 0.2f), RoundedCornerShape(BxRadius.Sm))
                                            .padding(10.dp)
                                    ) {
                                        Column {
                                            Text("ACTIVE PROFILE", color = PremiumAccent, fontWeight = FontWeight.Black, fontSize = 8.sp)
                                            Text(it.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        }
                                    }
                                }
                            }

                            items(uiState.dsp.autoEqResults) { result ->
                                val isSelected = uiState.dsp.config.autoEqEnabled && uiState.dsp.config.autoEqProfile?.name == result.name
                                AutoEqResultRow(
                                    result = result,
                                    isLoading = uiState.dsp.autoEqLoading,
                                    isSelected = isSelected,
                                    onClick = {
                                        viewModel.applyAutoEqProfile(result)
                                    }
                                )
                            }

                            if (uiState.dsp.autoEqResults.isEmpty() && !uiState.dsp.autoEqLoading) {
                                item {
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(BxRadius.Md),
                                        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.02f))
                                    ) {
                                        Text(
                                            "No profiles found. Try a different search term.",
                                            modifier = Modifier.padding(20.dp),
                                            color = Color.White.copy(alpha = 0.4f),
                                            fontSize = 13.sp,
                                            lineHeight = 18.sp
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(16.dp))
                    }
                }
            }

            LaunchedEffect(showPresetsSheet) {}
        }

        AnimatedVisibility(
            visible = showMenu,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.25f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showMenu = false }
                    .zIndex(10f)
            )
        }

        if (showAiPopup) {
            AiOptionsPopup(
                uiState = uiState,
                viewModel = viewModel,
                onPickDevice = { showTransducerPicker = true },
                onDismiss = { showAiPopup = false }
            )
        }

        if (showTransducerPicker) {
            TransducerPickerSheet(
                uiState = uiState,
                viewModel = viewModel,
                onDismiss = { showTransducerPicker = false }
            )
        }

        if (showDevicePicker) {
            val knownDevices by viewModel.listKnownDevices().collectAsStateWithLifecycle(initialValue = emptySet())

            AlertDialog(
                onDismissRequest = { showDevicePicker = false },
                containerColor = DspSheetHigh,
                title = { Text("Copy Settings From", color = Color.White, fontWeight = FontWeight.Bold) },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (knownDevices.isEmpty()) {
                            Text("No other device settings found.", color = Color.White.copy(0.5f), fontSize = 13.sp)
                        } else {
                            knownDevices.filter { it != viewModel.getCurrentDeviceId() }.forEach { deviceId ->
                                Card(
                                    onClick = {
                                        viewModel.copySettingsFromDevice(deviceId)
                                        showDevicePicker = false
                                    },
                                    colors = CardDefaults.cardColors(containerColor = Color.White.copy(0.05f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        deviceId.substringBeforeLast("_"),
                                        modifier = Modifier.padding(16.dp),
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showDevicePicker = false }) { Text("CANCEL", color = PremiumAccent) }
                }
            )
        }

        if (showDeviceEq) {
            DeviceEqDialog(
                uiState = uiState,
                viewModel = viewModel,
                onDismiss = { showDeviceEq = false }
            )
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

/**
 * Lists every audio output (connected or seen before) and lets the user pick a saved EQ preset for
 * each one. The preset loads automatically whenever that output becomes active.
 */
@Composable
private fun DeviceEqDialog(
    uiState: PlayerUiState,
    viewModel: PlayerViewModel,
    onDismiss: () -> Unit
) {
    val assignments by viewModel.deviceEqAssignments.collectAsStateWithLifecycle(initialValue = emptyMap())
    var devices by remember { mutableStateOf<List<DspPreferences.OutputDeviceInfo>>(emptyList()) }
    LaunchedEffect(Unit) { devices = viewModel.assignableDevices() }
    val presets = uiState.dsp.customEqPresets

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DspSheetHigh,
        title = { Text("Device EQ", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Pick a saved EQ preset for each output. It loads automatically when that output is used.",
                    color = Color.White.copy(0.6f),
                    fontSize = 12.sp
                )
                if (presets.isEmpty()) {
                    Text(
                        "You have no saved presets yet. Shape the EQ, then use menu → Save Preset, and come back here.",
                        color = Color.White.copy(0.5f),
                        fontSize = 13.sp
                    )
                }
                if (devices.isEmpty()) {
                    Text("No audio outputs found.", color = Color.White.copy(0.5f), fontSize = 13.sp)
                }
                devices.forEach { device -> key(device.id) {
                    var expanded by remember { mutableStateOf(false) }
                    val assigned = assignments[device.id]
                    val assignedMissing = assigned != null && presets.none { it.name == assigned }
                    Box {
                        Card(
                            onClick = { if (presets.isNotEmpty() || assigned != null) expanded = true },
                            colors = CardDefaults.cardColors(containerColor = Color.White.copy(0.05f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                Text(
                                    device.label,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    buildString {
                                        append(device.typeLabel)
                                        if (device.active) append(" · in use now")
                                        else if (!device.connected) append(" · not connected")
                                    },
                                    color = Color.White.copy(0.5f),
                                    fontSize = 11.sp
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    when {
                                        assigned == null -> "No preset (keeps its own settings)"
                                        assignedMissing -> "$assigned (preset missing)"
                                        else -> assigned
                                    },
                                    color = if (assigned == null || assignedMissing) Color.White.copy(0.5f) else PremiumAccent,
                                    fontSize = 13.sp
                                )
                            }
                        }
                        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            DropdownMenuItem(
                                text = { Text("None", fontSize = 13.sp) },
                                onClick = {
                                    expanded = false
                                    viewModel.assignEqPresetToDevice(device, null)
                                }
                            )
                            presets.forEach { preset ->
                                DropdownMenuItem(
                                    text = { Text(preset.name, fontSize = 13.sp) },
                                    onClick = {
                                        expanded = false
                                        viewModel.assignEqPresetToDevice(device, preset.name)
                                    }
                                )
                            }
                        }
                    }
                } }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("DONE", color = PremiumAccent) }
        }
    )
}

private data class EditingValue(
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
    val format = when {
        abs(range.endInclusive - range.start) <= 2f -> "%.2f"
        else -> "%.1f"
    }
    var textValue by remember { mutableStateOf(format.format(initialValue)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DspSheetHigh,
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

private const val MIN_FIT_SCALE = 0.85f

/**
 * FitToHeight lays its content out wider than the screen (width / scale) and shrinks it with a graphics layer, so a
 * focused text field's "bring into view" rect pokes past the right edge and the enclosing HorizontalPager scrolls
 * sideways to reveal it, shifting the page and moving every control away from where the user is touching. Pages only
 * ever need vertical reveal (handled by their own verticalScroll), so drop the horizontal part before it reaches the pager.
 */
private val PageNoHorizontalReveal = object : BringIntoViewResponder {
    override fun calculateRectForParent(localRect: Rect): Rect = localRect.copy(left = 0f, right = 0f)
    override suspend fun bringChildIntoView(localRect: () -> Rect?) { /* the inner verticalScroll already did it */ }
}

/**
 * Lays [content] out at its natural size and, if it is taller than the viewport, scales it down uniformly
 * (full width kept) - but never below [MIN_FIT_SCALE]. If it is still taller, the parent vertical scroll takes over.
 * Must be placed inside a verticalScroll; [viewportHeightPx] is the visible height of that scroll area.
 *
 * A Measurable may only be measured once per pass, so the scale is settled over a couple of passes: each pass
 * measures at the current scale's width and then stores the scale the measured height calls for.
 */
@Composable
private fun FitToHeight(viewportHeightPx: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    val settle = remember { longArrayOf(0L, 0L) } // [0] = last (width,height) key, [1] = passes spent on it
    Layout(content = content, modifier = modifier.clipToBounds()) { measurables, constraints ->
        val maxW = constraints.maxWidth
        val availH = (viewportHeightPx - 16.dp.roundToPx()).coerceAtLeast(1) // minus the 8dp top/bottom page padding
        val s = scale.coerceIn(MIN_FIT_SCALE, 1f)
        val w = (maxW / s).toInt().coerceAtLeast(1)
        val placeable = measurables.first().measure(
            Constraints(minWidth = w, maxWidth = w, minHeight = 0, maxHeight = Constraints.Infinity)
        )
        val key = maxW.toLong() * 100_000L + availH
        if (settle[0] != key) { settle[0] = key; settle[1] = 0L }
        val target = if (placeable.height > 0) (availH.toFloat() / placeable.height).coerceIn(MIN_FIT_SCALE, 1f) else 1f
        if (abs(target - scale) > 0.003f && settle[1] < 6L) {
            settle[1]++
            scale = target
        }
        val scaledH = (placeable.height * s).toInt()
        layout(maxW, maxOf(scaledH, availH)) {
            placeable.placeWithLayer(0, 0) {
                scaleX = s
                scaleY = s
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
            }
        }
    }
}

/**
 * "What is plugged into this output?" Android only reports the DAC, never the IEM or headphones on its jack, so the
 * user picks the model once (searched in the bundled AutoEq list, or typed) and it is remembered for that DAC.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TransducerPickerSheet(
    uiState: PlayerUiState,
    viewModel: PlayerViewModel,
    onDismiss: () -> Unit
) {
    val dsp = uiState.dsp
    var query by remember { mutableStateOf("") }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(query) { suggestions = viewModel.searchTransducerNames(query) }
    val typed = query.trim()

    fun choose(name: String?) {
        viewModel.setPairedTransducer(name)
        onDismiss()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = DspSheet,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 5.dp)
                    .size(28.dp, 3.dp)
                    .background(Color.White.copy(alpha = 0.2f), CircleShape)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp)
                .padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column {
                Text("LISTENING ON", color = PremiumAccent, fontWeight = FontWeight.Black, fontSize = 13.sp, letterSpacing = 1.5.sp)
                Text(
                    "What is plugged into ${dsp.activeOutputRouteName}? Android can't tell, so pick it once and it is remembered.",
                    color = Color.White.copy(0.55f),
                    fontSize = 10.sp,
                    lineHeight = 13.sp
                )
            }

            // Search box (BasicTextField so the colours always match the dark sheet)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(BxRadius.Sm))
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(1.dp, PremiumAccent.copy(alpha = 0.25f), RoundedCornerShape(BxRadius.Sm))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                androidx.compose.foundation.text.BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 13.sp),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(PremiumAccent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (typed.isNotEmpty()) choose(typed) }),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        if (query.isEmpty()) {
                            Text("Search IEM or headphone model (e.g. Moondrop Aria)", color = Color.White.copy(0.35f), fontSize = 13.sp)
                        }
                        inner()
                    }
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 340.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (typed.isNotEmpty() && suggestions.none { it.equals(typed, ignoreCase = true) }) {
                    item(key = "typed") {
                        TransducerRow("Use \"$typed\"", "Not in the list - the app uses the name only", false) { choose(typed) }
                    }
                }
                items(suggestions, key = { it }) { name ->
                    TransducerRow(name, null, name.equals(dsp.activeTransducerName, ignoreCase = true)) { choose(name) }
                }
            }

            if (dsp.activeTransducerName.isNotBlank()) {
                OutlinedButton(
                    onClick = { choose(null) },
                    modifier = Modifier.fillMaxWidth().height(36.dp),
                    contentPadding = PaddingValues(vertical = 0.dp),
                    shape = RoundedCornerShape(BxRadius.Sm),
                    border = BorderStroke(1.dp, PremiumAccent.copy(alpha = 0.45f))
                ) {
                    Text("CLEAR  •  ${dsp.activeTransducerName}", color = PremiumAccent, fontWeight = FontWeight.Black, fontSize = 10.sp, letterSpacing = 1.sp)
                }
            }
        }
    }
}

@Composable
private fun TransducerRow(title: String, subtitle: String?, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(BxRadius.Sm))
            .background(if (selected) PremiumAccent.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, color = Color.White.copy(0.45f), fontSize = 9.5.sp)
        }
        if (selected) Icon(Icons.Rounded.Check, null, tint = PremiumAccent, modifier = Modifier.size(16.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AiOptionsPopup(
    uiState: PlayerUiState,
    viewModel: PlayerViewModel,
    onPickDevice: () -> Unit,
    onDismiss: () -> Unit
) {
    val aiProfiles by viewModel.aiEqProfiles.collectAsStateWithLifecycle()
    val aiDevice by viewModel.aiEqDevice.collectAsStateWithLifecycle()
    val config = uiState.dsp.config
    val enabled = config.aiEqEnabled
    val bypassed = config.bitPerfectEnabled
    val song = uiState.currentSong
    val profile = song?.id?.let { aiProfiles[it] }
    val predicting = enabled && song != null && profile == null
    // The song's own EQ merged with the connected output's default EQ: what is really applied.
    val blend = remember(profile, aiDevice, config.aiEqDeviceStrength) {
        if (profile != null) {
            com.beatraxus.app.engine.aieq.AiEqBlendCache.get(profile, aiDevice, config.aiEqDeviceStrength)
        } else {
            // No song profile yet: the pipeline applies the device correction alone, so show that too.
            com.beatraxus.app.engine.aieq.AiEqBlend.blend(
                FloatArray(com.beatraxus.app.engine.aieq.AiEqKnowledge.BAND_COUNT), aiDevice, config.aiEqDeviceStrength
            )
        }
    }
    var showHowItWorks by remember { mutableStateOf(false) }
    // A large system font / display size must not make this sheet taller than the screen: text scale is capped at 1x.
    val baseDensity = LocalDensity.current
    val sheetDensity = remember(baseDensity) {
        androidx.compose.ui.unit.Density(baseDensity.density, fontScale = baseDensity.fontScale.coerceAtMost(1f))
    }

    // The layout is identical whether AI EQ is on or off (only dimmed), so the sheet never changes size.
    val contentAlpha by animateFloatAsState(if (enabled) 1f else 0.4f, tween(250), label = "aiSheetAlpha")
    val dash = "—"
    val genreText = profile?.genre?.takeIf { it.isNotBlank() } ?: if (predicting) "Predicting…" else dash
    val moodText = profile?.mood?.takeIf { it.isNotBlank() } ?: if (predicting) "Predicting…" else dash
    val languageText = profile?.language?.takeIf { it.isNotBlank() } ?: if (predicting) "Predicting…" else dash
    val bpmText = profile?.bpm?.takeIf { it > 0f }?.let { "${it.toInt()} BPM" } ?: if (predicting) "Predicting…" else dash
    val keyText = profile?.key?.takeIf { it.isNotBlank() } ?: if (predicting) "Predicting…" else dash

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = DspSheet,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 5.dp)
                    .size(28.dp, 3.dp)
                    .background(Color.White.copy(alpha = 0.2f), CircleShape)
            )
        }
    ) {
        CompositionLocalProvider(LocalDensity provides sheetDensity) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 12.dp)
                .padding(bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // ── Header: title, status and the on/off switch in one row ───────────────────────────────
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(BxRadius.Sm))
                        .background(Brush.linearGradient(listOf(PremiumAccent.copy(0.30f), DspViolet.copy(0.22f))))
                        .border(1.dp, PremiumAccent.copy(0.35f), RoundedCornerShape(BxRadius.Sm)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Psychology, null, tint = PremiumAccent, modifier = Modifier.size(16.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("AI EQ STUDIO", color = PremiumAccent, fontWeight = FontWeight.Black, fontSize = 12.sp, letterSpacing = 1.2.sp)
                    Text("Per-song intelligent EQ", color = Color.White.copy(0.45f), fontSize = 9.sp)
                }
                val statusText = when {
                    !enabled -> "OFF"
                    bypassed -> "BIT-PERFECT"
                    else -> "ACTIVE"
                }
                val statusColor = if (enabled && !bypassed) PremiumAccent else Color.White.copy(0.45f)
                Text(
                    statusText,
                    color = statusColor,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(statusColor.copy(alpha = 0.12f))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                )
                // PremiumSwitch is a fixed 64x36dp control; scaled down so it fits the compact header.
                Box(modifier = Modifier.size(width = 46.dp, height = 28.dp), contentAlignment = Alignment.Center) {
                    PremiumSwitch(
                        checked = enabled,
                        onCheckedChange = { viewModel.setAiEqEnabled(it) },
                        accentColor = PremiumAccent,
                        modifier = Modifier.requiredSize(64.dp, 36.dp).scale(0.72f)
                    )
                }
            }

            Column(
                modifier = Modifier.graphicsLayer(alpha = contentAlpha),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // ── Now playing + detected traits ───────────────────────────────────────────────────
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .dspPanel(12.dp)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AiSheetLabel("NOW ANALYSING")
                        Spacer(Modifier.weight(1f))
                        // fixed-size progress slot so nothing shifts when prediction finishes
                        Box(modifier = Modifier.width(40.dp).height(2.dp)) {
                            if (predicting) {
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                                    color = PremiumAccent,
                                    trackColor = Color.White.copy(0.08f)
                                )
                            }
                        }
                    }
                    Text(
                        buildString {
                            append(song?.title?.takeIf { it.isNotBlank() } ?: "No song playing")
                            song?.artist?.takeIf { it.isNotBlank() }?.let { append("  ·  ").append(it) }
                        },
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    // Compact chips that wrap, instead of two rows of tall tiles.
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AiStatChip("GENRE", genreText)
                        AiStatChip("MOOD", moodText)
                        AiStatChip("LANG", languageText)
                        AiStatChip("TEMPO", bpmText)
                        AiStatChip("KEY", keyText)
                    }
                }

                // ── Tuned for this output ───────────────────────────────────────────────────────────
                AiDevicePanel(
                    uiState = uiState,
                    device = aiDevice,
                    strengthPercent = config.aiEqDeviceStrength,
                    reasons = blend.reasons,
                    hasSong = true,
                    onStrengthChange = { viewModel.setAiEqDeviceStrength(it) },
                    onPickDevice = onPickDevice
                )

                // ── EQ curve for this song ──────────────────────────────────────────────────────────
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .dspPanel(12.dp)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AiSheetLabel("EQ ON THIS SONG + OUTPUT")
                        Text(
                            when {
                                profile == null -> dash
                                profile.source == com.beatraxus.app.engine.aieq.AiEqProfile.Source.AUDIO ->
                                    "MEASURED · ${(profile.confidence * 100).toInt()}%"
                                else -> "FROM TAGS · ${(profile.confidence * 100).toInt()}%"
                            },
                            color = PremiumAccent,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.5.sp
                        )
                    }
                    AiEqBandBars(
                        gains = com.beatraxus.app.engine.aieq.AiEqTaste
                            .apply(blend.gains, config.aiEqTasteBass, config.aiEqTastePresence, config.aiEqTasteAir).toList(),
                        active = enabled && !bypassed
                    )
                    // What the measurement found in this recording (only for songs the audio of which was analysed).
                    if (profile != null && profile.notes.isNotEmpty()) {
                        Text(
                            profile.notes.take(3).joinToString("  ·  "),
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 9.sp,
                            lineHeight = 12.sp
                        )
                    }
                }

                // ── Your taste ─────────────────────────────────────────────────────────────────────
                AiTastePanel(
                    bass = config.aiEqTasteBass,
                    presence = config.aiEqTastePresence,
                    air = config.aiEqTasteAir,
                    onChange = { b, p, a -> viewModel.setAiEqTaste(b, p, a) }
                )
            }

            // ── How it works (collapsed by default: it is the tallest block and only needed once) ───
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(BxRadius.Sm))
                    .background(PremiumAccent.copy(alpha = 0.05f))
                    .border(1.dp, PremiumAccent.copy(alpha = 0.10f), RoundedCornerShape(BxRadius.Sm))
                    .clickable { showHowItWorks = !showHowItWorks }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Info, null, tint = PremiumAccent, modifier = Modifier.size(12.dp))
                    Text("How it works", color = PremiumAccent, fontWeight = FontWeight.Bold, fontSize = 10.sp, modifier = Modifier.weight(1f))
                    Icon(
                        if (showHowItWorks) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                        null, tint = PremiumAccent.copy(0.8f), modifier = Modifier.size(16.dp)
                    )
                }
                if (showHowItWorks) {
                    Text(
                        "The AI predicts a custom EQ for every song from its genre, mood, language, age and — for files on this device — the real spectrum, loudness and dynamics of the recording. It then merges in the default EQ of the output you are listening on (speaker, the IEM behind your DAC, Bluetooth headphones), so the same song gets a different EQ on each. For files on this device the spectrum is measured in 31 third-octave bands from the body of the song (not its intro), compared with a well-balanced recording of the same kind of music, and only the imbalances are corrected. It runs free, on your device. While AI EQ is on it is the only EQ that runs; turning the EQ off turns AI EQ off too.",
                        color = Color.White.copy(0.6f),
                        fontSize = 9.sp,
                        lineHeight = 12.sp
                    )
                }
            }

            OutlinedButton(
                onClick = { viewModel.resetAiEqPredictions() },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth().height(30.dp),
                contentPadding = PaddingValues(vertical = 0.dp),
                shape = RoundedCornerShape(BxRadius.Sm),
                border = BorderStroke(1.dp, PremiumAccent.copy(alpha = if (enabled) 0.45f else 0.15f))
            ) {
                Text("RE-PREDICT ALL", color = PremiumAccent, fontWeight = FontWeight.Black, fontSize = 9.sp, letterSpacing = 1.sp)
            }
        }
        }
    }
}

/**
 * "Tuned for": which output the AI EQ is shaped for, where that output's default EQ came from, how much of it is
 * merged in, and why this song's EQ looks the way it does on it.
 */
@Composable
private fun AiDevicePanel(
    uiState: PlayerUiState,
    device: com.beatraxus.app.engine.aieq.AiEqDevice,
    strengthPercent: Int,
    reasons: List<String>,
    hasSong: Boolean,
    onStrengthChange: (Int) -> Unit,
    onPickDevice: () -> Unit
) {
    val dsp = uiState.dsp
    val canPair = dsp.outputAcceptsTransducer
    val unpaired = canPair && dsp.activeTransducerName.isBlank()
    var strength by remember(strengthPercent) { mutableStateOf(strengthPercent.toFloat()) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .dspPanel(12.dp)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AiSheetLabel("TUNED FOR")
            Text(
                device.source.label.uppercase(),
                color = if (device.corrects) PremiumAccent else Color.White.copy(0.45f),
                fontSize = 9.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.5.sp
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    dsp.activeOutputDeviceLabel,
                    color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (unpaired) "What is plugged into ${dsp.activeOutputRouteName}? Tell the AI EQ for a sharper match."
                    else device.kind.label,
                    color = Color.White.copy(0.5f), fontSize = 10.sp, lineHeight = 13.sp
                )
            }
            if (canPair) {
                Text(
                    if (unpaired) "SET" else "CHANGE",
                    color = PremiumAccent, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(PremiumAccent.copy(alpha = 0.12f))
                        .clickable(onClick = onPickDevice)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        if (device.corrects) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("DEVICE EQ", color = Color.White.copy(0.55f), fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                Slider(
                    value = strength,
                    onValueChange = {
                        strength = it
                        val pct = it.toInt()
                        if (pct != strengthPercent) onStrengthChange(pct)
                    },
                    valueRange = 0f..100f,
                    modifier = Modifier.weight(1f).height(24.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = PremiumAccent,
                        activeTrackColor = PremiumAccent,
                        inactiveTrackColor = Color.White.copy(alpha = 0.12f)
                    )
                )
                Text("${strength.toInt()}%", color = PremiumAccent, fontSize = 10.sp, fontWeight = FontWeight.Black)
            }
        }

        if (hasSong && reasons.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                reasons.take(2).forEach { reason ->
                    Text("\u2022  $reason", color = Color.White.copy(0.62f), fontSize = 9.sp, lineHeight = 12.sp)
                }
            }
        } else if (!device.corrects) {
            Text(
                "No default EQ is known for this output, so each song keeps its own EQ.",
                color = Color.White.copy(0.45f), fontSize = 10.sp, lineHeight = 13.sp
            )
        }
    }
}

/** Bass / presence / air nudges that stay on top of every song's AI EQ (half-dB steps). */
@Composable
private fun AiTastePanel(bass: Int, presence: Int, air: Int, onChange: (Int, Int, Int) -> Unit) {
    @Composable
    fun StepRow(name: String, steps: Int, set: (Int) -> Unit) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(name, color = Color.White.copy(0.75f), fontSize = 11.sp, modifier = Modifier.weight(1f))
            Text(
                "−",
                color = PremiumAccent,
                fontSize = 18.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.clickable { set(steps - 1) }.padding(horizontal = 12.dp, vertical = 2.dp)
            )
            Text(
                com.beatraxus.app.engine.aieq.AiEqTaste.label(steps),
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(56.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Text(
                "+",
                color = PremiumAccent,
                fontSize = 18.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.clickable { set(steps + 1) }.padding(horizontal = 12.dp, vertical = 2.dp)
            )
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .dspPanel(12.dp)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AiSheetLabel("YOUR TASTE · ON EVERY SONG")
            if (!com.beatraxus.app.engine.aieq.AiEqTaste.isNeutral(bass, presence, air)) {
                Text(
                    "RESET",
                    color = PremiumAccent,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.5.sp,
                    modifier = Modifier.clickable { onChange(0, 0, 0) }
                )
            }
        }
        StepRow("Bass", bass) { onChange(it, presence, air) }
        StepRow("Vocal presence", presence) { onChange(bass, it, air) }
        StepRow("Air", air) { onChange(bass, presence, it) }
    }
}

@Composable
private fun AiSheetLabel(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier
                .size(3.dp, 10.dp)
                .background(PremiumAccent.copy(alpha = 0.7f), CircleShape)
        )
        Text(
            text,
            color = Color.White.copy(0.5f),
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.5.sp
        )
    }
}

@Composable
private fun AiStatChip(label: String, value: String) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(BxRadius.Xs))
            .background(Color.White.copy(alpha = 0.05f))
            .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(BxRadius.Xs))
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(label, color = Color.White.copy(0.4f), fontSize = 7.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
        Text(value, color = PremiumAccent, fontSize = 10.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AiStatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(BxRadius.Sm))
            .background(Color.White.copy(alpha = 0.05f))
            .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(BxRadius.Sm))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Text(label, color = Color.White.copy(0.4f), fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Text(
            value,
            color = PremiumAccent,
            fontSize = 10.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** The ten AI EQ band gains (31 Hz ... 16 kHz, +/-4.5 dB range) of the current song, one bar per band. */
@Composable
private fun AiEqBandBars(gains: List<Float>, active: Boolean) {
    val labels = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")
    val rangeDb = 4.5f
    val positive = if (active) PremiumAccent else Color.White.copy(0.35f)
    val negative = if (active) DspViolet else Color.White.copy(0.25f)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().height(34.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            gains.forEach { gain ->
                Canvas(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    val mid = size.height / 2f
                    val barW = size.width * 0.55f
                    val x = (size.width - barW) / 2f
                    drawRoundRect(
                        color = Color.White.copy(0.06f),
                        topLeft = Offset(x, 0f),
                        size = Size(barW, size.height),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                    )
                    val h = (abs(gain) / rangeDb).coerceIn(0f, 1f) * mid
                    if (h > 0.5f) {
                        drawRoundRect(
                            color = if (gain >= 0f) positive else negative,
                            topLeft = Offset(x, if (gain >= 0f) mid - h else mid),
                            size = Size(barW, h),
                            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                        )
                    }
                    drawLine(
                        color = Color.White.copy(0.25f),
                        start = Offset(0f, mid),
                        end = Offset(size.width, mid),
                        strokeWidth = 1f
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            gains.forEach { gain ->
                Text(
                    text = String.format(Locale.US, "%+.1f", gain),
                    color = if (active) Color.White.copy(0.85f) else Color.White.copy(0.4f),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            labels.forEach { label ->
                Text(
                    text = label,
                    color = Color.White.copy(0.4f),
                    fontSize = 9.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Text(
            "Gains in dB, 31 Hz to 16 kHz",
            color = Color.White.copy(0.3f),
            fontSize = 9.sp,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun AnalysisDetailsRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = Color.White.copy(0.4f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text(value, color = PremiumAccent, fontSize = 10.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun PremiumGraphicCard(
    uiState: PlayerUiState,
    presetName: String,
    aiProfile: com.beatraxus.app.engine.aieq.AiEqProfile?,
    aiGains: FloatArray,
    fftBars: () -> FloatArray = { FloatArray(0) }
) {
    val config = uiState.dsp.config
    // While AI EQ is on it replaces the manual EQ, so the response shown is the AI curve alone.
    val aiActive = config.aiEqEnabled && !config.bitPerfectEnabled
    val baseBands = if (config.eqEnabled && !aiActive) config.eqBands else config.eqBands.map { it.copy(gainDb = 0f) }
    // Every band glides to its new value whenever the AI EQ changes (new song, re-predict, toggle).
    val shownGains = baseBands.mapIndexed { i, band ->
        key(i) {
            val target = band.gainDb + if (aiActive) com.beatraxus.app.engine.aieq.AiEqKnowledge.gainAt(aiGains, band.frequencyHz) else 0f
            animateFloatAsState(
                targetValue = target,
                animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
                label = "graphicBand$i"
            ).value
        }
    }
    val displayBands = baseBands.mapIndexed { i, band -> band.copy(gainDb = shownGains[i]) }
    val displayEnabled = config.eqEnabled || aiActive

    val manualName = presetName.takeIf { config.eqEnabled && !aiActive && !it.equals("FLAT", ignoreCase = true) }
    val titleName = when {
        !aiActive -> presetName.uppercase()
        else -> buildString {
            append("AI EQ")
            aiProfile?.genre?.takeIf { it.isNotBlank() }?.let { append(" · ").append(it.uppercase()) }
            manualName?.let { append(" + ").append(it.uppercase()) }
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .dspPanel()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Rounded.ShowChart, null, tint = PremiumAccent, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    "GRAPHIC RESPONSE",
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    fontSize = 14.sp,
                    letterSpacing = 1.5.sp
                )
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Brush.horizontalGradient(listOf(PremiumAccent.copy(0.14f), DspViolet.copy(0.20f))))
                        .border(1.dp, DspViolet.copy(0.55f), RoundedCornerShape(50))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    if (aiActive) {
                        Icon(Icons.Rounded.Psychology, null, tint = PremiumAccent, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = titleName,
                        color = if (aiActive) PremiumAccent else Color.White.copy(0.9f),
                        fontWeight = FontWeight.Black,
                        fontSize = 11.sp,
                        letterSpacing = 0.8.sp,
                        modifier = Modifier.widthIn(max = 150.dp).basicMarquee(),
                        maxLines = 1
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
                .clip(RoundedCornerShape(BxRadius.Lg))
                .background(Brush.verticalGradient(listOf(BgGradTop, BgGradBottom)))
                .border(1.dp, Brush.verticalGradient(listOf(PremiumAccent.copy(0.30f), Color.White.copy(0.05f))), RoundedCornerShape(BxRadius.Lg))
        ) {
            // dB scale on the left
            Column(
                modifier = Modifier.fillMaxHeight().padding(start = 8.dp, top = 10.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("+12", "0", "-12").forEach {
                    Text(it, color = Color.White.copy(0.55f), fontSize = 10.sp, fontWeight = FontWeight.Medium)
                }
            }
            Box(Modifier.fillMaxSize().padding(start = 26.dp)) {
                EqPreviewGraph(displayBands, displayEnabled, fftBars = fftBars)
            }
        }
        // Frequency labels under the graph, one per band, aligned with the curve points
        Row(modifier = Modifier.fillMaxWidth().padding(start = 38.dp, end = 12.dp)) {
            displayBands.forEachIndexed { i, b ->
                val f = b.frequencyHz
                Text(
                    text = if (f >= 1000f) { val k = f / 1000f; if (k % 1f == 0f) "${k.toInt()}k" else "%.1fk".format(k) } else "${f.toInt()}",
                    color = Color.White.copy(0.65f),
                    fontSize = 10.sp,
                    textAlign = if (i == 0) TextAlign.Start else if (i == displayBands.lastIndex) TextAlign.End else TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun PremiumEqualizerCard(
    uiState: PlayerUiState,
    viewModel: PlayerViewModel,
    aiProfile: com.beatraxus.app.engine.aieq.AiEqProfile?,
    aiGains: FloatArray,
    onShowPresets: () -> Unit,
    onShowAiOptions: () -> Unit,
    onEditValue: (EditingValue) -> Unit
) {
    val config = uiState.dsp.config
    val isLocked = config.settingsLocked
    val isEqBypassed = config.bitPerfectEnabled && !config.bitPerfectUnbypassEq
    // While AI EQ is on, the faders show the EQ the AI set for this song merged with the output device's EQ
    // (they glide when the song or device changes) and are hands-off: any touch opens the AI controller instead.
    val aiActive = config.aiEqEnabled && !config.bitPerfectEnabled
    // Fader height follows the screen so Graphic Response, Presets, the EQ header, Preamp and the faders
    // fit on one screen without scrolling: ~21.5% of the screen height, never below 140dp (still easy to
    // drag) and never above the old fixed 250dp.
    val faderHeight = (LocalConfiguration.current.screenHeightDp * 0.215f).coerceIn(140f, 250f).dp
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .dspPanel()
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.GraphicEq, null, tint = PremiumAccent, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("EQUALIZER", color = Color.White, fontWeight = FontWeight.Black, fontSize = 14.sp, letterSpacing = 1.5.sp)
                    Spacer(Modifier.width(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (config.autoEqEnabled) PremiumAccent.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.06f))
                            .clickable { onShowPresets() }
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Earbuds,
                            null,
                            tint = if (config.autoEqEnabled) PremiumAccent else Color.White.copy(alpha = 0.3f),
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "AUTO-EQ",
                            color = if (config.autoEqEnabled) PremiumAccent else Color.White.copy(alpha = 0.3f),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(Modifier.width(6.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (config.aiEqEnabled) DspViolet.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.06f))
                            .clickable { onShowAiOptions() }
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Psychology,
                            null,
                            tint = if (config.aiEqEnabled) PremiumAccent else Color.White.copy(alpha = 0.3f),
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "AI",
                            color = if (config.aiEqEnabled) PremiumAccent else Color.White.copy(alpha = 0.3f),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            val isEqBypassed = config.bitPerfectEnabled && !config.bitPerfectUnbypassEq
            if (isEqBypassed) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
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
                    checked = config.eqEnabled || aiActive,
                    onCheckedChange = { viewModel.setEqEnabled(it) }, // off also switches AI EQ off
                    accentColor = PremiumAccent
                )
            }
        }

        // Bit-Perfect mode bypasses the equalizer; this switch (below the header) lets it run.
        BitPerfectUnbypassRow(
            label = "Equalizer",
            bitPerfectEnabled = config.bitPerfectEnabled,
            checked = config.bitPerfectUnbypassEq,
            onCheckedChange = { viewModel.setBitPerfectUnbypassEq(it) },
            accentColor = PremiumAccent
        )

        // Custom Premium Preamp Slider
        PremiumPreampSlider(
            value = config.preampDb,
            onValueChange = { viewModel.setPreampDb(it) },
            enabled = !isEqBypassed && (config.eqEnabled || aiActive) && !isLocked,
            onEditValue = {
                onEditValue(EditingValue("PREAMP", config.preampDb, -15f..15f, viewModel::setPreampDb))
            }
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            config.eqBands.forEachIndexed { index, band ->
                val shownBand = if (aiActive) {
                    val ai = com.beatraxus.app.engine.aieq.AiEqKnowledge.gainAt(aiGains, band.frequencyHz)
                    band.copy(gainDb = ai.coerceIn(-12f, 12f), enabled = true)
                } else band
                PremiumVerticalBand(
                    band = shownBand,
                    faderHeight = faderHeight,
                    enabled = if (aiActive) !isEqBypassed else config.eqEnabled && !isEqBypassed && !isLocked,
                    aiControlled = aiActive,
                    onToggle = { if (aiActive) onShowAiOptions() else viewModel.setEqBandEnabled(index, it) },
                    onGainChange = {
                        if (aiActive) onShowAiOptions()
                        else viewModel.setEqBandGain(index, (it * 10f).roundToInt() / 10f)
                    },
                    onLongPress = if (aiActive) onShowAiOptions else {
                        {
                        onEditValue(
                            EditingValue(
                                label = "${band.frequencyHz.toInt()}Hz Band",
                                value = band.gainDb,
                                range = -12f..12f,
                                onConfirm = { viewModel.setEqBandGain(index, it) }
                            )
                        )
                        }
                    },
                    onFrequencyEdit = if (aiActive) onShowAiOptions else {
                        {
                        onEditValue(
                            EditingValue(
                                label = "Band Frequency",
                                value = band.frequencyHz,
                                range = 20f..20000f,
                                onConfirm = { viewModel.setEqBandFrequency(index, it) }
                            )
                        )
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun PremiumPreampSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    enabled: Boolean,
    onEditValue: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(BxRadius.Lg))
            .background(BgGradTop.copy(alpha = 0.75f))
            .border(1.dp, Color.White.copy(0.07f), RoundedCornerShape(BxRadius.Lg))
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, tint = Color.White.copy(0.75f), modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    "PREAMP GAIN",
                    color = Color.White.copy(0.9f),
                    fontWeight = FontWeight.Black,
                    fontSize = 12.sp,
                    letterSpacing = 1.5.sp
                )
            }
            Surface(
                onClick = { if (enabled) onEditValue() },
                color = Color.White.copy(0.04f),
                shape = RoundedCornerShape(50),
                border = BorderStroke(0.8.dp, Color.White.copy(0.14f))
            ) {
                Text(
                    text = if (value >= 0) "+%.1f dB".format(value) else "%.1f dB".format(value),
                    color = if (value != 0f) (if (value > 0) PremiumAccent else DspViolet) else Color.White.copy(0.4f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectDragGestures { change, _ ->
                        change.consume()
                        val pos = (change.position.x / size.width).coerceIn(0f, 1f)
                        onValueChange((pos * 30f) - 15f)
                    }
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures { offset ->
                        val pos = (offset.x / size.width).coerceIn(0f, 1f)
                        onValueChange((pos * 30f) - 15f)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val midX = w / 2f
                val trackH = 6.dp.toPx()
                val corner = CornerRadius(trackH / 2f, trackH / 2f)

                // 1. Recessed Track
                drawRoundRect(
                    color = DspInk.copy(0.7f),
                    topLeft = Offset(0f, (h - trackH) / 2f),
                    size = Size(w, trackH),
                    cornerRadius = corner
                )
                drawRoundRect(
                    color = Color.White.copy(0.05f),
                    topLeft = Offset(0f, (h - trackH) / 2f),
                    size = Size(w, trackH),
                    cornerRadius = corner,
                    style = Stroke(1.dp.toPx())
                )

                // 2. Center Detent (0dB)
                drawLine(
                    color = Color.White.copy(0.2f),
                    start = Offset(midX, (h - 20.dp.toPx()) / 2f),
                    end = Offset(midX, (h + 20.dp.toPx()) / 2f),
                    strokeWidth = 2.dp.toPx()
                )

                // 3. Etched Micro-Ticks
                val tickStep = w / 30f
                for (i in 0..30) {
                    val x = i * tickStep
                    val isMajor = i % 5 == 0
                    val tickH = if (isMajor) 12.dp.toPx() else 6.dp.toPx()
                    drawLine(
                        color = Color.White.copy(if (isMajor) 0.15f else 0.05f),
                        start = Offset(x, (h - tickH) / 2f),
                        end = Offset(x, (h + tickH) / 2f),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                // 4. Bipolar Gradient Fill
                val progressX = ((value + 15f) / 30f) * w
                if (value != 0f) {
                    val startX = midX
                    val endX = progressX
                    val color = if (value > 0) PremiumAccent else DspViolet
                    
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = if (value > 0) listOf(color.copy(0.2f), color) else listOf(color, color.copy(0.2f)),
                            startX = min(startX, endX),
                            endX = max(startX, endX)
                        ),
                        topLeft = Offset(min(startX, endX), (h - trackH) / 2f),
                        size = Size(abs(endX - startX), trackH),
                        cornerRadius = corner
                    )

                    // Active Glow
                    drawRoundRect(
                        color = color.copy(0.15f),
                        topLeft = Offset(min(startX, endX) - 2f, (h - trackH) / 2f - 2f),
                        size = Size(abs(endX - startX) + 4f, trackH + 4f),
                        cornerRadius = corner
                    )
                }

                // 5. Machined Aluminum Thumb
                val thumbW = 42.dp.toPx()
                val thumbH = 28.dp.toPx()
                val thumbX = progressX - thumbW / 2f
                val thumbY = (h - thumbH) / 2f

                // Thumb Body
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(DspMetalHigh, DspMetalMid, DspMetalLow)
                    ),
                    topLeft = Offset(thumbX, thumbY),
                    size = Size(thumbW, thumbH),
                    cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx())
                )
                drawRoundRect(
                    color = Color.White.copy(0.15f),
                    topLeft = Offset(thumbX, thumbY),
                    size = Size(thumbW, thumbH),
                    cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                    style = Stroke(1.dp.toPx())
                )

                // Neon Indicator Line on Thumb
                val indicatorColor = if (value == 0f) Color.White.copy(0.4f) else (if (value > 0) PremiumAccent else DspViolet)
                drawLine(
                    color = indicatorColor,
                    start = Offset(progressX, thumbY + 4.dp.toPx()),
                    end = Offset(progressX, thumbY + thumbH - 4.dp.toPx()),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
                // Glow for indicator
                if (value != 0f) {
                    drawLine(
                        color = indicatorColor.copy(0.4f),
                        start = Offset(progressX, thumbY + 2.dp.toPx()),
                        end = Offset(progressX, thumbY + thumbH - 2.dp.toPx()),
                        strokeWidth = 6.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Thumb Texture (Grip)
                for (j in 0..2) {
                    val gripX = thumbX + (j + 1) * (thumbW / 4f)
                    if (abs(gripX - progressX) > 4.dp.toPx()) {
                        drawLine(
                            color = Color.Black.copy(0.3f),
                            start = Offset(gripX, thumbY + 8.dp.toPx()),
                            end = Offset(gripX, thumbY + thumbH - 8.dp.toPx()),
                            strokeWidth = 1.5.dp.toPx()
                        )
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("-15 dB", color = Color.White.copy(0.55f), fontSize = 10.sp)
            Text("+15 dB", color = Color.White.copy(0.55f), fontSize = 10.sp)
        }
    }
}

@Composable
private fun PremiumVerticalBand(
    band: ParametricEqBand,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    onGainChange: (Float) -> Unit,
    onLongPress: () -> Unit,
    onFrequencyEdit: () -> Unit,
    aiControlled: Boolean = false,
    faderHeight: Dp = 250.dp
) {
    // How far the knob centre travels: the fader height minus the 48dp knob. At the old 250dp this is the
    // original 202dp, and the 0 dB line sits at half of it (was 101dp).
    val knobTravel = faderHeight - 48.dp
    val isActive = enabled && band.enabled
    val gainProgress by animateFloatAsState(
        targetValue = ((band.gainDb + 12f) / 24f).coerceIn(0f, 1f),
        // AI-driven moves glide slowly so a new song's EQ visibly sweeps into place.
        animationSpec = if (aiControlled) tween(durationMillis = 800, easing = FastOutSlowInEasing)
        else spring(stiffness = Spring.StiffnessLow),
        label = "gain_anim"
    )
    // The label follows the animated knob while AI is driving, so number and fader move together.
    val shownGain = if (aiControlled) gainProgress * 24f - 12f else band.gainDb

    val gainColor = when {
        !isActive -> Color.White.copy(0.12f)
        shownGain > 0.1f -> Color(0xFF3CF2A6) // High-end Level Green
        shownGain < -0.1f -> Color(0xFFFF6B88) // Warning Red
        else -> PremiumAccent
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(42.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp) // Increased spacing to prevent knob overlap
    ) {
        Text(
            text = if (shownGain >= 0) "+%.1f".format(shownGain) else "%.1f".format(shownGain),
            color = if (isActive) gainColor else Color.White.copy(0.2f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(38.dp).clickable { onLongPress() }
        )

        Box(
            modifier = Modifier
                .height(faderHeight)
                .width(36.dp)
                .padding(vertical = 12.dp)
                .pointerInput(isActive) {
                    if (!isActive) return@pointerInput
                    detectVerticalDragGestures { change, _ ->
                        change.consume()
                        val pos = 1f - (change.position.y / size.height).coerceIn(0f, 1f)
                        onGainChange((pos * 24f) - 12f)
                    }
                }
                .pointerInput(isActive) {
                    if (!isActive) return@pointerInput
                    detectTapGestures { offset ->
                        val pos = 1f - (offset.y / size.height).coerceIn(0f, 1f)
                        onGainChange((pos * 24f) - 12f)
                    }
                }
                .combinedClickable(
                    onClick = { if (enabled) onToggle(!band.enabled) },
                    onLongClick = onLongPress
                ),
            contentAlignment = Alignment.Center
        ) {
            // Fader Track - Studio Metal Style
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(BxRadius.Lg))
                    .background(
                        Brush.horizontalGradient(
                            listOf(DspInk, DspPanelRaised, DspInk)
                        )
                    )
                    .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(0.10f), Color.White.copy(0.03f))), RoundedCornerShape(BxRadius.Lg))
            )

            // Etched Center Line
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(2.dp)
                    .background(Color.Black.copy(0.6f))
            )

            // Scale Markings
            Canvas(modifier = Modifier.fillMaxSize().padding(vertical = 12.dp)) {
                val step = size.height / 12f
                for (i in 0..12) {
                    val y = i * step
                    val isMajor = i % 3 == 0
                    val isCenter = i == 6
                    
                    drawLine(
                        color = when {
                            isCenter -> PremiumAccent.copy(0.4f)
                            isMajor -> Color.White.copy(0.15f)
                            else -> Color.White.copy(0.05f)
                        },
                        start = Offset(if (isMajor) 4.dp.toPx() else 10.dp.toPx(), y),
                        end = Offset(size.width - (if (isMajor) 4.dp.toPx() else 10.dp.toPx()), y),
                        strokeWidth = if (isMajor) 1.5.dp.toPx() else 1.dp.toPx()
                    )
                }
            }

            // Aurora fill from the 0 dB line to the knob
            if (isActive) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val knobY = knobTravel.toPx() * (1f - gainProgress)
                    val midY = knobTravel.toPx() / 2f
                    val top = min(knobY, midY)
                    val hgt = abs(knobY - midY)
                    if (hgt > 0.5f) {
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = if (knobY < midY) listOf(gainColor, gainColor.copy(0.08f)) else listOf(gainColor.copy(0.08f), gainColor),
                                startY = top,
                                endY = top + hgt
                            ),
                            topLeft = Offset(size.width / 2f - 4.dp.toPx(), top),
                            size = Size(8.dp.toPx(), hgt),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )
                    }
                }
            }

            // Glow from under the knob
            if (isActive) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = (knobTravel * (1f - gainProgress)) - 20.dp)
                        .size(40.dp, 60.dp)
                        .background(
                            Brush.radialGradient(
                                listOf(gainColor.copy(0.28f), Color.Transparent)
                            )
                        )
                )
            }

            // Studio Fader Knob
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = (knobTravel * (1f - gainProgress)))
                    .graphicsLayer { translationY = -24.dp.toPx() }
                    .size(40.dp, 48.dp)
                    .shadow(12.dp, RoundedCornerShape(BxRadius.Md), spotColor = if (isActive) gainColor else Color.Black)
                    .background(
                        Brush.verticalGradient(
                            listOf(DspMetalHigh, DspMetalMid, DspMetalLow)
                        ),
                        RoundedCornerShape(BxRadius.Md)
                    )
                    .border(
                        1.dp,
                        Brush.verticalGradient(
                            listOf(if (isActive) gainColor.copy(0.8f) else Color.White.copy(0.12f), Color.White.copy(0.05f))
                        ),
                        RoundedCornerShape(BxRadius.Md)
                    ),
                contentAlignment = Alignment.Center
            ) {
                // Knob Center Line (Indicator)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(
                            if (isActive) gainColor else Color.White.copy(0.2f),
                            RoundedCornerShape(1.dp)
                        )
                        .shadow(if (isActive) 8.dp else 0.dp, spotColor = gainColor, ambientColor = gainColor)
                )
                
                // Finger Grip Texture
                Column(
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.padding(vertical = 8.dp)
                ) {
                    repeat(3) {
                        Box(Modifier.size(16.dp, 1.dp).background(Color.Black.copy(0.3f)))
                    }
                }
            }
        }

        Text(
            text = if (band.frequencyHz >= 1000f)
                "%.1fk".format(band.frequencyHz / 1000f).removeSuffix(".0")
            else "${band.frequencyHz.toInt()}",
            color = if (isActive) PremiumAccentSoft else Color.White.copy(0.3f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.sp,
            modifier = Modifier.clickable(enabled = isActive) {
                onFrequencyEdit()
            }
        )
    }
}

@Composable
private fun EqPreviewGraph(bands: List<ParametricEqBand>, enabled: Boolean, showDots: Boolean = true, fftBars: () -> FloatArray = { FloatArray(0) }) {
    Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 12.dp)) {
        val w = size.width
        val h = size.height
        val midY = h / 2f
        val dbScale = h / 28f // Scale for +/- 12dB plus margin

        // Draw FFT "Premium Spectral Beam" Spectrum behind the curve. Read here, in the draw phase, so a new
        // spectrum every frame only redraws this canvas instead of recomposing the whole EQ page.
        val spectrum = fftBars()
        if (spectrum.isNotEmpty()) {
            val barGap = 4f
            val barW = (w / spectrum.size) - barGap
            val cornerRadius = CornerRadius(barW / 2f, barW / 2f)

            spectrum.forEachIndexed { i, rawMag ->
                // Brush.verticalGradient throws IllegalArgumentException on NaN / Infinity coordinates.
                val mag = if (rawMag - rawMag != 0f) 0f else rawMag.coerceIn(0f, 1f)
                val x = i * (barW + barGap)
                val barH = (mag * h * 0.45f).coerceAtLeast(2f)

                // Frequency-dependent color selection (Deep Gray -> Medium Gray -> Dim White)
                val colorFraction = i.toFloat() / spectrum.size
                val baseColor = when {
                    colorFraction < 0.5f -> lerp(PremiumAccent, DspViolet, colorFraction / 0.5f)
                    else -> lerp(DspViolet, DspPink, (colorFraction - 0.5f) / 0.5f)
                }

                // 1. Neon Bloom (Glow)
                if (mag > 0.05f) {
                    drawRoundRect(
                        color = baseColor.copy(alpha = 0.15f * mag),
                        topLeft = Offset(x - 4f, midY - barH - 4f),
                        size = Size(barW + 8f, barH + 4f),
                        cornerRadius = cornerRadius
                    )
                }

                // 2. Main Spectral Beam
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            baseColor.copy(alpha = 0.9f),
                            baseColor.copy(alpha = 0.4f)
                        ),
                        startY = midY - barH,
                        endY = midY
                    ),
                    topLeft = Offset(x, midY - barH),
                    size = Size(barW, barH),
                    cornerRadius = cornerRadius
                )

                // 3. High-Intensity Luminous Tip
                if (mag > 0.4f) {
                    drawCircle(
                        color = Color.White.copy(alpha = (mag - 0.4f).coerceIn(0f, 0.8f)),
                        radius = barW / 2.5f,
                        center = Offset(x + barW / 2f, midY - barH + barW / 2f)
                    )
                }

                // 4. Mirrored Studio Glass Reflection
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            baseColor.copy(alpha = 0.3f * mag),
                            Color.Transparent
                        ),
                        startY = midY,
                        endY = midY + barH * 0.8f
                    ),
                    topLeft = Offset(x, midY),
                    size = Size(barW, barH * 0.8f),
                    cornerRadius = cornerRadius
                )
            }
        }

        // Draw professional grid lines
        listOf(-12f, -6f, 0f, 6f, 12f).forEach { db ->
            val y = midY - db * dbScale
            drawLine(
                color = Color.White.copy(alpha = if (db == 0f) 0.15f else 0.04f),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = if (db == 0f) 1.5f else 0.8f
            )
        }
        
        // Frequency grid lines (logarithmic-ish spacing for visual feel)
        val freqLines = listOf(0.1f, 0.25f, 0.5f, 0.75f, 0.9f)
        freqLines.forEach { p ->
            drawLine(
                color = Color.White.copy(alpha = 0.04f),
                start = Offset(w * p, 0f),
                end = Offset(w * p, h),
                strokeWidth = 0.8f
            )
        }

        if (bands.isNotEmpty()) {
            val points = if (bands.size == 1) {
                listOf(Offset(0f, midY - (bands[0].gainDb * dbScale)), Offset(w, midY - (bands[0].gainDb * dbScale)))
            } else {
                bands.mapIndexed { i, band ->
                    val x = (i.toFloat() / (bands.size - 1)) * w
                    val y = midY - (band.gainDb * dbScale)
                    Offset(x, y)
                }
            }

            // Smoothed Curve logic (Cubic Spline interpolation)
            val path = Path()
            path.moveTo(points[0].x, points[0].y)

            for (i in 0 until points.size - 1) {
                val p0 = points[i]
                val p1 = points[i+1]
                val controlX = (p0.x + p1.x) / 2f
                path.cubicTo(controlX, p0.y, controlX, p1.y, p1.x, p1.y)
            }

            // Draw glowing line
            if (enabled) {
                drawPath(
                    path = path,
                    brush = Brush.horizontalGradient(listOf(EqLineStart.copy(0.18f), EqLineEnd.copy(0.18f))),
                    style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
            
            drawPath(
                path = path,
                brush = if (enabled) Brush.horizontalGradient(listOf(EqLineStart, EqLineEnd)) else SolidColor(Color.White.copy(0.2f)),
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Draw gradient fill under curve
            val fillPath = Path()
            fillPath.addPath(path)
            fillPath.lineTo(points.last().x, h) // Fill to bottom instead of midY for more drama
            fillPath.lineTo(points.first().x, h)
            fillPath.close()
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        (if (enabled) EqLineStart else Color.White).copy(alpha = 0.12f),
                        (if (enabled) EqLineStart else Color.White).copy(alpha = 0.02f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = h
                )
            )

            // High-precision Band dots
            if (showDots) {
                points.forEachIndexed { i, pt ->
                    if (i < bands.size) {
                        val band = bands[i]
                        if (band.enabled) {
                            val dotColor = if (enabled) EqLineStart else Color.White.copy(0.4f)
                            // Outer glow
                            drawCircle(color = dotColor.copy(0.30f), radius = 9.dp.toPx(), center = pt)
                            // White ring with accent core
                            drawCircle(color = Color.White, radius = 5.5.dp.toPx(), center = pt)
                            drawCircle(color = dotColor, radius = 3.5.dp.toPx(), center = pt)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UnifiedPresetSection(
    uiState: PlayerUiState,
    viewModel: PlayerViewModel,
    presets: List<BuiltInEqPreset>,
    customPresetName: String,
    onNameChange: (String) -> Unit,
    showSaveDialog: Boolean,
    onToggleSaveDialog: (Boolean) -> Unit,
    onSave: () -> Unit,
    onImport: () -> Unit,
    onExport: () -> Unit,
    showMenu: Boolean,
    onShowMenuChange: (Boolean) -> Unit,
    onShowSavedPresets: () -> Unit,
    onShowDevicePicker: () -> Unit,
    onShowDeviceEq: () -> Unit
) {
    val currentGains = uiState.dsp.config.eqBands.map { it.gainDb }
    val activeBuiltIn = presets.find { it.gains == currentGains }?.name
    val activeCustom = uiState.dsp.customEqPresets.find { custom ->
        custom.bands.map { it.gainDb } == currentGains
    }?.name
    val isTweak = activeBuiltIn == null && activeCustom == null
    // While AI EQ drives the equalizer, the selected preset is not what you hear, so its highlight goes gray.
    val aiDriving = uiState.dsp.config.aiEqEnabled && !uiState.dsp.config.bitPerfectEnabled

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .dspPanel()
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Bookmarks, null, tint = PremiumAccent, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text("AUDIO PRESETS", color = Color.White, fontWeight = FontWeight.Black, fontSize = 14.sp, letterSpacing = 1.5.sp)
                Spacer(Modifier.width(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (activeCustom != null) PremiumAccent.copy(alpha = 0.1f) else Color.White.copy(alpha = 0.05f))
                        .clickable { onShowSavedPresets() }
                        .padding(horizontal = 9.dp, vertical = 3.dp)
                ) {
                    Icon(
                        Icons.Rounded.Tune,
                        null,
                        tint = if (activeCustom != null) PremiumAccent else Color.White.copy(alpha = 0.3f),
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "CUSTOM EQ",
                        color = if (activeCustom != null) PremiumAccent else Color.White.copy(alpha = 0.3f),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Box {
                IconButton(onClick = { onShowMenuChange(true) }, modifier = Modifier.size(20.dp)) {
                    Icon(
                        Icons.Rounded.MoreVert,
                        "Menu",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }

                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { onShowMenuChange(false) },
                    modifier = Modifier.width(180.dp).border(1.dp, Color.White.copy(0.1f), RoundedCornerShape(BxRadius.Md)),
                    shape = RoundedCornerShape(BxRadius.Md),
                    containerColor = DspSheetHigh
                ) {
                    val menuItemPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                    DropdownMenuItem(
                        text = { Text("Import Presets", color = Color.White, fontSize = 12.sp) },
                        onClick = {
                            onShowMenuChange(false)
                            onImport()
                        },
                        leadingIcon = { Icon(Icons.Rounded.FileDownload, null, tint = PremiumAccent, modifier = Modifier.size(16.dp)) },
                        contentPadding = menuItemPadding
                    )
                    DropdownMenuItem(
                        text = { Text("Export Presets", color = Color.White, fontSize = 12.sp) },
                        onClick = {
                            onShowMenuChange(false)
                            onExport()
                        },
                        leadingIcon = { Icon(Icons.Rounded.FileUpload, null, tint = PremiumAccent, modifier = Modifier.size(16.dp)) },
                        contentPadding = menuItemPadding
                    )
                    DropdownMenuItem(
                        text = { Text(if (uiState.dsp.config.settingsLocked) "Unlock Config" else "Lock Config", color = Color.White, fontSize = 12.sp) },
                        onClick = {
                            onShowMenuChange(false)
                            viewModel.setSettingsLocked(!uiState.dsp.config.settingsLocked)
                        },
                        leadingIcon = {
                            Icon(
                                if (uiState.dsp.config.settingsLocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                                null,
                                tint = PremiumAccent,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        contentPadding = menuItemPadding
                    )
                    DropdownMenuItem(
                        text = { Text("Device EQ", color = Color.White, fontSize = 12.sp) },
                        onClick = {
                            onShowMenuChange(false)
                            onShowDeviceEq()
                        },
                        leadingIcon = { Icon(Icons.Rounded.Devices, null, tint = PremiumAccent, modifier = Modifier.size(16.dp)) },
                        contentPadding = menuItemPadding
                    )
                    DropdownMenuItem(
                        text = { Text("Copy from Device", color = Color.White, fontSize = 12.sp) },
                        onClick = {
                            onShowMenuChange(false)
                            onShowDevicePicker()
                        },
                        leadingIcon = { Icon(Icons.Rounded.ContentCopy, null, tint = PremiumAccent, modifier = Modifier.size(16.dp)) },
                        contentPadding = menuItemPadding
                    )
                    DropdownMenuItem(
                        text = { Text("Reset this Device", color = Color.White, fontSize = 12.sp) },
                        onClick = {
                            onShowMenuChange(false)
                            viewModel.resetCurrentDevicePreset()
                        },
                        leadingIcon = { Icon(Icons.Rounded.Refresh, null, tint = PremiumAccent, modifier = Modifier.size(16.dp)) },
                        contentPadding = menuItemPadding
                    )
                    if (isTweak) {
                        DropdownMenuItem(
                            text = { Text("Save Preset", color = Color.White, fontSize = 12.sp) },
                            onClick = {
                                onShowMenuChange(false)
                                onToggleSaveDialog(true)
                            },
                            leadingIcon = { Icon(Icons.Rounded.Save, null, tint = PremiumAccent, modifier = Modifier.size(16.dp)) },
                            contentPadding = menuItemPadding
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            presets.forEach { preset ->
                val isActive = activeBuiltIn == preset.name && activeCustom == null
                val grayActive = isActive && aiDriving
                val chipBg by animateColorAsState(
                    when {
                        grayActive -> Color.White.copy(alpha = 0.14f)
                        isActive -> PremiumAccent.copy(alpha = 0.18f)
                        else -> Color.White.copy(alpha = 0.06f)
                    },
                    tween(250), label = "presetChipBg"
                )
                Card(
                    onClick = { viewModel.setAllEqGains(preset.gains) },
                    shape = RoundedCornerShape(50),
                    colors = CardDefaults.cardColors(containerColor = chipBg),
                    modifier = if (isActive && !grayActive) Modifier.shadow(10.dp, RoundedCornerShape(50), ambientColor = PremiumAccent, spotColor = PremiumAccent) else Modifier,
                    border = BorderStroke(
                        if (isActive) 1.5.dp else 1.dp,
                        when {
                            grayActive -> Color.White.copy(alpha = 0.28f)
                            isActive -> PremiumAccent.copy(alpha = 0.7f)
                            else -> Color.White.copy(alpha = 0.1f)
                        }
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val chipTint = when {
                            grayActive -> Color.White.copy(0.6f)
                            isActive -> PremiumAccent
                            else -> Color.White.copy(0.85f)
                        }
                        Icon(presetIcon(preset.name), null, tint = chipTint, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            preset.name,
                            color = if (isActive && !grayActive) Color.White else chipTint,
                            fontWeight = if (isActive) FontWeight.Black else FontWeight.SemiBold,
                            fontSize = 12.sp,
                            letterSpacing = 0.5.sp
                        )
                    }
                }
            }
        }

        if (showSaveDialog) {
            OutlinedTextField(
                value = customPresetName,
                onValueChange = onNameChange,
                placeholder = { Text("Preset name...", color = Color.White.copy(alpha = 0.3f), fontSize = 11.sp) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(BxRadius.Sm),
                singleLine = true,
                trailingIcon = {
                    if (customPresetName.isNotBlank()) {
                        IconButton(onClick = onSave) {
                            Icon(Icons.Rounded.Check, "Save", tint = PremiumAccent, modifier = Modifier.size(18.dp))
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PremiumAccent,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.1f),
                    cursorColor = PremiumAccent,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedContainerColor = Color.White.copy(alpha = 0.05f),
                    unfocusedContainerColor = Color.White.copy(alpha = 0.05f)
                )
            )
        }
    }
}


@Composable
private fun PremiumSoundStageCard(
    uiState: PlayerUiState,
    viewModel: PlayerViewModel,
    onEditValue: (EditingValue) -> Unit
) {
    val density = LocalDensity.current
    val config = uiState.dsp.config
    val isSpatialBypassed = config.bitPerfectEnabled && !config.bitPerfectUnbypass3DStage
    val spatialActive = config.spatialAudioEnabled && !isSpatialBypassed

    data class StageNode(
        val name: String,
        val icon: ImageVector,
        val az: Float,
        val dist: Float,
        val color: Color
    )

    val nodes = remember {
        listOf(
            StageNode("Vocals", Icons.Rounded.Person, 0f, 2.0f, Color(0xFF42A5F5)),
            StageNode("Drums", Icons.Rounded.LibraryMusic, 45f, 2.8f, Color(0xFFFF7043)),
            StageNode("Keys", Icons.Rounded.Piano, 90f, 1.8f, Color(0xFFEC407A)),
            StageNode("Lead Guitar", Icons.Rounded.MusicNote, 135f, 2.3f, Color(0xFF66BB6A)),
            StageNode("Ambience", Icons.Rounded.GraphicEq, 180f, 3.5f, Color(0xFFAB47BC)),
            StageNode("Backing Vocals", Icons.Rounded.Groups, 225f, 2.5f, Color(0xFFFFEE58)),
            StageNode("Bass", Icons.Rounded.Speaker, 270f, 2.2f, Color(0xFF26C6DA)),
            StageNode("Guitar", Icons.Rounded.MusicNote, 315f, 2.6f, Color(0xFF7E57C2))
        )
    }

    val isModern = config.spatialUiMode == SpatialUiMode.MODERN
    val headerOn = if (isModern) config.spatialAudioEnabled else config.audio3DStageEnabled

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .dspPanel()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header: same icon tile + title + subtitle + switch as the Surround, Master and Reverb pages.
        DspPageHeader(Icons.Rounded.ViewInAr, "SPATIAL", "Sound stage and 3D space. Around you.") {
            if (isSpatialBypassed) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(0.05f))
                        .border(1.dp, Color.White.copy(0.12f), RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text("BYPASSED", color = Color(0xFFFFB74D), fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                }
            } else {
                PremiumSwitch(
                    checked = headerOn,
                    onCheckedChange = {
                        if (isModern) viewModel.setSpatialAudioEnabled(it) else viewModel.setAudio3DStageEnabled(it)
                    },
                    accentColor = PremiumAccent
                )
            }
        }

        // Bit-Perfect mode bypasses Spatial / Sound Stage (Classic and Modern); this switch lets it run.
        BitPerfectUnbypassRow(
            label = "Spatial audio",
            bitPerfectEnabled = config.bitPerfectEnabled,
            checked = config.bitPerfectUnbypass3DStage,
            onCheckedChange = { viewModel.setBitPerfectUnbypass3DStage(it) },
            accentColor = PremiumAccent
        )

        // Spatial mode toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            Row(
                modifier = Modifier
                    .background(DspInk.copy(0.6f), RoundedCornerShape(50))
                    .border(1.dp, Color.White.copy(0.10f), RoundedCornerShape(50))
                    .padding(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SpatialModeChip("CLASSIC", config.spatialUiMode == SpatialUiMode.CLASSIC) {
                    viewModel.setSpatialUiMode(SpatialUiMode.CLASSIC)
                }
                SpatialModeChip("MODERN", config.spatialUiMode == SpatialUiMode.MODERN) {
                    viewModel.setSpatialUiMode(SpatialUiMode.MODERN)
                }
            }
        }

        if (isModern) {
            ModernSpatialAudioContent(uiState, viewModel, onEditValue)
        } else {
            ClassicSpatialAudioCard(uiState, viewModel, onEditValue)
        }
    }
}

@Composable
private fun SpatialModeChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .then(
                if (selected) Modifier.background(Brush.horizontalGradient(listOf(PremiumAccent, DspViolet)))
                else Modifier
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (selected) Color.Black else Color.White.copy(0.5f),
            fontSize = 9.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.sp
        )
    }
}

@Composable
private fun ClassicSpatialAudioCard(
    uiState: PlayerUiState,
    viewModel: PlayerViewModel,
    onEditValue: (EditingValue) -> Unit
) {
    val config = uiState.dsp.config
    val spatialActive = config.audio3DStageEnabled

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ClassicSoundStageView(uiState, viewModel)
        ClassicControlPanel(uiState, viewModel, onEditValue)
    }
}

@Composable
private fun ClassicSoundStageView(
    uiState: PlayerUiState,
    viewModel: PlayerViewModel
) {
    val density = LocalDensity.current
    val config = uiState.dsp.config
    val isSpatialBypassed = config.bitPerfectEnabled && !config.bitPerfectUnbypass3DStage
    val spatialActive = config.audio3DStageEnabled && !isSpatialBypassed
    val realtimeLevels by viewModel.realtimeLevels.collectAsState()
    val levelL = realtimeLevels[0]
    val levelR = realtimeLevels[1]

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 24.dp)
            .aspectRatio(1.0f),
        contentAlignment = Alignment.Center
    ) {
        val viewWidth = with(density) { maxWidth.toPx() }
        val viewHeight = with(density) { maxHeight.toPx() }
        val centerX = viewWidth / 2f
        val centerY = viewHeight / 2f
        val maxOrbitRadius = (min(viewWidth, viewHeight) / 2f) * 0.82f

        Canvas(modifier = Modifier.fillMaxSize()) {
            for (i in 1..4) {
                drawCircle(
                    color = Color.White.copy(0.04f + (i * 0.01f)),
                    radius = maxOrbitRadius * (i / 4f),
                    center = Offset(centerX, centerY),
                    style = Stroke(width = 1.dp.toPx())
                )
            }

            // Real-time Spatial Analyzer Visualizer
            if (spatialActive) {
                val barCount = 48
                val innerRadius = maxOrbitRadius * 0.22f
                for (i in 0 until barCount) {
                    val angle = (i.toFloat() / barCount) * 2f * PI.toFloat() - PI.toFloat() / 2f
                    // Map left half of circle to L level, right half to R level
                    val isLeft = cos(angle) < 0
                    val rawLevel = if (isLeft) levelL else levelR
                    val level = rawLevel.coerceIn(0f, 1.2f)
                    
                    val barLen = 4.dp.toPx() + (level * 24.dp.toPx())
                    val start = Offset(
                        centerX + innerRadius * cos(angle),
                        centerY + innerRadius * sin(angle)
                    )
                    val end = Offset(
                        centerX + (innerRadius + barLen) * cos(angle),
                        centerY + (innerRadius + barLen) * sin(angle)
                    )
                    
                    drawLine(
                        brush = Brush.linearGradient(
                            colors = listOf(PremiumAccent.copy(0.2f), PremiumAccent.copy(0.5f + level * 0.4f)),
                            start = start,
                            end = end
                        ),
                        start = start,
                        end = end,
                        strokeWidth = (2.dp.toPx() + level * 1.5.dp.toPx()),
                        cap = StrokeCap.Round
                    )
                }
            }

            drawLine(Color.White.copy(0.05f), Offset(centerX, centerY - maxOrbitRadius * 1.02f), Offset(centerX, centerY + maxOrbitRadius * 1.02f), 1.dp.toPx())
            drawLine(Color.White.copy(0.05f), Offset(centerX - maxOrbitRadius * 1.02f, centerY), Offset(centerX + maxOrbitRadius * 1.02f, centerY), 1.dp.toPx())
        }

        listOf(0 to "0°", 90 to "90°", 180 to "180°", 270 to "270°").forEach { (deg, label) ->
            val angleRad = (deg - 90f) * PI.toFloat() / 180f
            val labelRadius = if (deg == 90 || deg == 270) maxOrbitRadius * 0.80f else maxOrbitRadius * 0.96f
            Text(
                text = label,
                color = Color.White.copy(0.35f),
                fontSize = 10.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.graphicsLayer {
                    translationX = labelRadius * cos(angleRad)
                    translationY = labelRadius * sin(angleRad)
                }
            )
        }

        Box(
            modifier = Modifier
                .size(120.dp)
                .clip(CircleShape)
                .graphicsLayer { alpha = if (spatialActive) 1f else 0.4f },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.radialGradient(listOf(PremiumAccent.copy(0.15f), Color.Transparent), radius = 400f))
            )

            Surface(
                onClick = { if (!isSpatialBypassed) viewModel.setAudio3DStageEnabled(!config.audio3DStageEnabled) },
                modifier = Modifier.size(80.dp),
                shape = CircleShape,
                color = DspPanelDeep,
                border = BorderStroke(2.dp, if (spatialActive) PremiumAccent.copy(0.8f) else Color.White.copy(0.1f)),
                shadowElevation = if (spatialActive) 32.dp else 0.dp
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (spatialActive) {
                        val infiniteTransition = rememberInfiniteTransition(label = "classic_pulse")
                        val pulseScale by infiniteTransition.animateFloat(
                            initialValue = 0.85f,
                            targetValue = 1.25f,
                            animationSpec = infiniteRepeatable(tween(2500), RepeatMode.Reverse),
                            label = "pulse"
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { 
                                    scaleX = pulseScale
                                    scaleY = pulseScale
                                    alpha = 0.15f + (levelL + levelR) * 0.2f
                                }
                                .background(Brush.radialGradient(listOf(PremiumAccent, Color.Transparent)))
                        )
                    }

                    Icon(
                        Icons.Rounded.GraphicEq, 
                        null, 
                        tint = if (spatialActive) PremiumAccent else Color.White.copy(0.25f), 
                        modifier = Modifier.size(40.dp)
                    )
                }
            }
        }

        val speakerL = config.audio3DSpeakerPositions.find { it.id == "L" } ?: com.beatraxus.app.model.Audio3DSpeakerPosition("L", 270f, 0f, 2.0f)
        val speakerR = config.audio3DSpeakerPositions.find { it.id == "R" } ?: com.beatraxus.app.model.Audio3DSpeakerPosition("R", 90f, 0f, 2.0f)

        listOf(speakerL to PremiumAccent, speakerR to DspViolet).forEach { (speaker, color) ->
            val level = if (speaker.id == "L") levelL else levelR
            ClassicSpeakerBubble(speaker, color, maxOrbitRadius, centerX, centerY, spatialActive, level) { az, dist ->
                viewModel.setSpeakerPosition(speaker.id, az, 0f, dist)
            }
        }
    }
}

@Composable
private fun ClassicSpeakerBubble(
    speaker: com.beatraxus.app.model.Audio3DSpeakerPosition,
    color: Color,
    maxOrbitRadius: Float,
    centerX: Float,
    centerY: Float,
    enabled: Boolean,
    level: Float,
    onPositionChange: (Float, Float) -> Unit
) {
    val minRadiusFactor = 0.35f
    val animAzimuth by animateFloatAsState(targetValue = speaker.azimuthDeg, animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
    val animDistance by animateFloatAsState(targetValue = speaker.distance, animationSpec = spring(stiffness = Spring.StiffnessMediumLow))

    val distNormalized = (minRadiusFactor + (animDistance / 15f) * (1f - minRadiusFactor)).coerceIn(minRadiusFactor, 1.0f)
    val dotRadius = maxOrbitRadius * distNormalized
    val angleRad = (animAzimuth - 90f) * PI.toFloat() / 180f

    val pulseScale by animateFloatAsState(
        targetValue = 1f + (level.coerceIn(0f, 1f) * 0.12f),
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)
    )

    // The drag handler below lives across recompositions; read the live values through these.
    val latestSpeaker by rememberUpdatedState(speaker)
    val latestMaxRadius by rememberUpdatedState(maxOrbitRadius)
    val latestOnPositionChange by rememberUpdatedState(onPositionChange)

    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    (dotRadius * cos(angleRad)).toInt(),
                    (dotRadius * sin(angleRad)).toInt()
                )
            }
            .size(38.dp)
            .graphicsLayer {
                scaleX = if (enabled) pulseScale else 1f
                scaleY = if (enabled) pulseScale else 1f
            }
            .shadow(
                (8 + level * 16).dp, 
                CircleShape, 
                ambientColor = color.copy(alpha = if (enabled) 0.8f else 0.2f), 
                spotColor = color.copy(alpha = if (enabled) 0.8f else 0.2f)
            )
            .background(if (enabled) color else color.copy(0.3f), CircleShape)
            .border(1.5.dp, Color.White.copy(if (enabled) 0.5f else 0.1f), CircleShape)
            .pointerInput(enabled, speaker.id) {
                if (!enabled) return@pointerInput
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    // Start from the speaker's committed position and add the finger delta. The old code
                    // reused the radius/angle captured when the gesture block was first composed, so the
                    // speaker drifted away from the finger as soon as it started to move.
                    val maxR = latestMaxRadius
                    val cur = latestSpeaker
                    val curNorm = (minRadiusFactor + (cur.distance / 15f) * (1f - minRadiusFactor)).coerceIn(minRadiusFactor, 1.0f)
                    val curRadius = maxR * curNorm
                    val curAngle = (cur.azimuthDeg - 90f) * PI.toFloat() / 180f
                    val x = curRadius * cos(curAngle) + dragAmount.x
                    val y = curRadius * sin(curAngle) + dragAmount.y
                    var az = atan2(y.toDouble(), x.toDouble()) * 180.0 / PI + 90.0
                    while (az < 0.0) az += 360.0
                    while (az >= 360.0) az -= 360.0

                    val distPx = sqrt((x * x + y * y).toDouble()).toFloat()
                    val newNorm = (distPx / maxR).coerceIn(minRadiusFactor, 1.0f)
                    val newDistance = (newNorm - minRadiusFactor) / (1f - minRadiusFactor) * 15f
                    latestOnPositionChange(az.toFloat(), newDistance)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(speaker.id, color = Color.White.copy(if (enabled) 1f else 0.4f), fontWeight = FontWeight.Black, fontSize = 14.sp)
    }
}

@Composable
private fun ClassicControlPanel(
    uiState: PlayerUiState,
    viewModel: PlayerViewModel,
    onEditValue: (EditingValue) -> Unit
) {
    val config = uiState.dsp.config
    val isSpatialBypassed = config.bitPerfectEnabled && !config.bitPerfectUnbypass3DStage
    val spatialActive = config.audio3DStageEnabled && !isSpatialBypassed

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .dspSubPanel(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MasteringSectionHeader("SPATIAL ANALYZER", Icons.Rounded.Tune, isActive = spatialActive)

        SoundStageSliderRow(
            title = "Width",
            value = config.audio3DWidth,
            range = 0f..2f,
            valueText = { String.format(Locale.US, "%.2f", it) },
            onValueChange = { viewModel.setAudio3DWidth(it) },
            enabled = spatialActive,
            onEditValue = onEditValue
        )

        SoundStageSliderRow(
            title = "Distance",
            value = config.audio3DDistance,
            range = 0.3f..3f,
            valueText = { String.format(Locale.US, "%.1f m", it) },
            onValueChange = { viewModel.setAudio3DDistance(it) },
            enabled = spatialActive,
            onEditValue = onEditValue
        )

        SoundStageSliderRow(
            title = "Spatial Intensity",
            value = config.audio3DRoomReflections,
            range = 0f..1f,
            valueText = { "${(it * 100).toInt()}%" },
            onValueChange = { viewModel.setAudio3DRoomReflections(it) },
            enabled = spatialActive,
            onEditValue = onEditValue
        )
    }
}

@Composable
private fun ModernSpatialAudioContent(
    uiState: PlayerUiState,
    viewModel: PlayerViewModel,
    onEditValue: (EditingValue) -> Unit
) {
    val density = LocalDensity.current
    val config = uiState.dsp.config
    val isSpatialBypassed = config.bitPerfectEnabled && !config.bitPerfectUnbypass3DStage
    val spatialActive = config.spatialAudioEnabled && !isSpatialBypassed

    data class StageNode(
        val name: String,
        val icon: ImageVector,
        val az: Float,
        val dist: Float,
        val color: Color
    )

    val nodes = remember {
        listOf(
            StageNode("Vocals", Icons.Rounded.Person, 0f, 2.0f, Color(0xFF42A5F5)),
            StageNode("Drums", Icons.Rounded.LibraryMusic, 45f, 2.8f, Color(0xFFFF7043)),
            StageNode("Keys", Icons.Rounded.Piano, 90f, 1.8f, Color(0xFFEC407A)),
            StageNode("Lead Guitar", Icons.Rounded.MusicNote, 135f, 2.3f, Color(0xFF66BB6A)),
            StageNode("Ambience", Icons.Rounded.GraphicEq, 180f, 3.5f, Color(0xFFAB47BC)),
            StageNode("Backing Vocals", Icons.Rounded.Groups, 225f, 2.5f, Color(0xFFFFEE58)),
            StageNode("Bass", Icons.Rounded.Speaker, 270f, 2.2f, Color(0xFF26C6DA)),
            StageNode("Guitar", Icons.Rounded.MusicNote, 315f, 2.6f, Color(0xFF7E57C2))
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 24.dp) // Increased horizontal padding
                .aspectRatio(1.0f), // Square aspect ratio for better radial distribution
            contentAlignment = Alignment.Center
        ) {
            val viewWidth = with(density) { maxWidth.toPx() }
            val viewHeight = with(density) { maxHeight.toPx() }
            val centerX = viewWidth / 2f
            val centerY = viewHeight / 2f
            val maxOrbitRadius = (min(viewWidth, viewHeight) / 2f) * 0.58f // Further reduced to pull in side cards

            // Background Orbits
            Canvas(modifier = Modifier.fillMaxSize()) {
                // Concentric circles
                for (i in 1..4) {
                    drawCircle(
                        color = Color.White.copy(0.04f + (i * 0.01f)),
                        radius = maxOrbitRadius * (i / 4f),
                        center = Offset(centerX, centerY),
                        style = Stroke(width = 1.dp.toPx())
                    )
                }

                // Cross lines
                drawLine(Color.White.copy(0.05f), Offset(centerX, centerY - maxOrbitRadius * 1.02f), Offset(centerX, centerY + maxOrbitRadius * 1.02f), 1.dp.toPx())
                drawLine(Color.White.copy(0.05f), Offset(centerX - maxOrbitRadius * 1.02f, centerY), Offset(centerX + maxOrbitRadius * 1.02f, centerY), 1.dp.toPx())
            }

            // Degree Labels
            listOf(0 to "0°", 90 to "90°", 180 to "180°", 270 to "270°").forEach { (deg, label) ->
                val angleRad = (deg - 90f) * PI.toFloat() / 180f
                // Move 90 and 270 degrees further inside the circle
                val labelRadius = if (deg == 90 || deg == 270) maxOrbitRadius * 0.80f else maxOrbitRadius * 0.96f

                Text(
                    text = label,
                    color = Color.White.copy(0.35f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.graphicsLayer {
                        translationX = labelRadius * cos(angleRad)
                        translationY = labelRadius * sin(angleRad)
                    }
                )
            }

            // Central Listener Area (Stylized 3D Analyzer representation)
            Box(
                modifier = Modifier
                    .size(120.dp)
                    .clip(CircleShape)
                    .graphicsLayer { alpha = if (spatialActive) 1f else 0.4f },
                contentAlignment = Alignment.Center
            ) {
                // Background Glow
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(PremiumAccent.copy(0.15f), Color.Transparent),
                                radius = 400f
                            )
                        )
                )

                Surface(
                    onClick = { if (!isSpatialBypassed) viewModel.setSpatialAudioEnabled(!config.spatialAudioEnabled) },
                    modifier = Modifier.size(80.dp),
                    shape = CircleShape,
                    color = DspPanelDeep,
                    border = BorderStroke(1.5.dp, if (spatialActive) PremiumAccent.copy(0.6f) else Color.White.copy(0.1f)),
                    shadowElevation = 24.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        // Inner Pulse Effect
                        if (spatialActive) {
                            val infiniteTransition = rememberInfiniteTransition(label = "pulse")
                            val scale by infiniteTransition.animateFloat(
                                initialValue = 0.8f,
                                targetValue = 1.2f,
                                animationSpec = infiniteRepeatable(tween(2000), RepeatMode.Reverse),
                                label = "scale"
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { scaleX = scale; scaleY = scale; alpha = 0.2f }
                                    .background(Brush.radialGradient(listOf(PremiumAccent, Color.Transparent)))
                            )
                        }
                        
                        Icon(
                            Icons.Rounded.GraphicEq,
                            null,
                            tint = PremiumAccent,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }
            }

            // Nodes & Dots
            nodes.forEach { nodeTemplate ->
                val nodePos = config.soundStageNodePositions[nodeTemplate.name]
                    ?: com.beatraxus.app.model.SoundStageNodePosition()

                // Animate positions for perfectly smooth movement tracking
                val animAzimuth by animateFloatAsState(
                    targetValue = nodePos.azimuth,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "az_anim"
                )
                val animDistance by animateFloatAsState(
                    targetValue = nodePos.distance,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "dist_anim"
                )

                // Dot Position (Dynamic - moves with animated azimuth/distance)
                val dotAngleRad = (animAzimuth - 90f) * PI.toFloat() / 180f

                // Start from the edge of the center listener area (approx 0.35 of radius)
                val minRadiusFactor = 0.35f
                val distNormalized = (minRadiusFactor + (animDistance / 15f) * (1f - minRadiusFactor)).coerceIn(minRadiusFactor, 1.0f)
                val dotRadius = maxOrbitRadius * distNormalized

                // Card Position (Static - stays at fixed angle around the circle)
                val cardAngleRad = (nodeTemplate.az - 90f) * PI.toFloat() / 180f

                // Premium Dot
                if (spatialActive) {
                    Box(
                        modifier = Modifier
                            .size(11.dp)
                            .graphicsLayer {
                                translationX = dotRadius * cos(dotAngleRad)
                                translationY = dotRadius * sin(dotAngleRad)
                            }
                            .background(nodeTemplate.color, CircleShape)
                            .border(1.5.dp, Color.White.copy(0.4f), CircleShape)
                            .shadow(
                                14.dp,
                                CircleShape,
                                ambientColor = nodeTemplate.color,
                                spotColor = nodeTemplate.color
                            )
                    )
                }

                // Premium Info Card (Static position)
                val isSelected = config.soundStageSelectedNode == nodeTemplate.name

                val cardRadius = maxOrbitRadius + with(density) { 50.dp.toPx() }

                Surface(
                    onClick = { viewModel.selectSoundStageNode(nodeTemplate.name) },
                    enabled = spatialActive,
                    modifier = Modifier
                        .graphicsLayer {
                            translationX = cardRadius * cos(cardAngleRad)
                            translationY = cardRadius * sin(cardAngleRad)
                            alpha = if (spatialActive) 1f else 0.5f
                            if (isSelected) {
                                scaleX = 1.1f
                                scaleY = 1.1f
                            }
                        },
                    shape = RoundedCornerShape(BxRadius.Sm),
                    color = Color.Transparent
                ) {
                    Row(
                        modifier = Modifier
                            .background(
                                brush = Brush.verticalGradient(
                                    listOf(
                                        if (isSelected) DspPanelRaised else DspSheet.copy(0.8f),
                                        if (isSelected) DspPanelDeep else DspInk.copy(0.9f)
                                    )
                                ),
                                shape = RoundedCornerShape(BxRadius.Sm)
                            )
                            .border(
                                width = if (isSelected) 1.5.dp else 0.5.dp,
                                brush = if (isSelected) {
                                    Brush.linearGradient(listOf(PremiumAccent, nodeTemplate.color))
                                } else {
                                    SolidColor(Color.White.copy(0.08f))
                                },
                                shape = RoundedCornerShape(BxRadius.Sm)
                            )
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .background(nodeTemplate.color.copy(0.1f), CircleShape)
                                .border(0.5.dp, nodeTemplate.color.copy(0.4f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                nodeTemplate.icon,
                                null,
                                tint = nodeTemplate.color,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                        Column {
                            Text(
                                text = nodeTemplate.name.uppercase(),
                                color = Color.White.copy(0.5f),
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = String.format(Locale.US, "%.2f m", nodePos.distance),
                                color = if (isSelected) PremiumAccent else Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
        // 3. Position Controls
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .dspSubPanel()
                .graphicsLayer { alpha = if (spatialActive) 1f else 0.4f },
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MasteringSectionHeader("SPATIAL ANALYZER", Icons.Rounded.Tune, isActive = spatialActive, modifier = Modifier.weight(1f))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Compact Text Buttons with Icons
                    SoundStageActionChip("RESET", Icons.Rounded.Refresh, enabled = spatialActive, onClick = { viewModel.resetSoundStagePositions() })
                    SoundStageActionChip("AUTO", Icons.Rounded.AutoAwesome, isAccent = true, enabled = spatialActive, onClick = { viewModel.autoSpreadSoundStageNodes() })
                    SoundStageActionChip("DIST", Icons.Rounded.Straighten, enabled = spatialActive, onClick = { viewModel.setSoundStageDistance(2.0f) })
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val selectedNodePos = config.soundStageNodePositions[config.soundStageSelectedNode] ?: com.beatraxus.app.model.SoundStageNodePosition()

                // Joystick State: Decoupled from VM during interaction
                var displayAzimuth by remember(config.soundStageSelectedNode) { mutableFloatStateOf(selectedNodePos.azimuth) }
                var displayDistance by remember(config.soundStageSelectedNode) { mutableFloatStateOf(selectedNodePos.distance) }
                var interactionCount by remember(config.soundStageSelectedNode) { mutableIntStateOf(0) }

                // Sync VM -> UI (only when idle)
                LaunchedEffect(selectedNodePos.azimuth, selectedNodePos.distance) {
                    if (interactionCount == 0) {
                        displayAzimuth = selectedNodePos.azimuth
                        displayDistance = selectedNodePos.distance
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SoundStageSliderRow(
                        title = "Azimuth (${config.soundStageSelectedNode})",
                        value = selectedNodePos.azimuth,
                        range = 0f..360f,
                        valueText = { "${it.toInt()}°" },
                        onValueChange = viewModel::setSoundStageAzimuth,
                        enabled = spatialActive,
                        onEditValue = onEditValue
                    )
                    SoundStageSliderRow(
                        title = "Distance",
                        value = selectedNodePos.distance,
                        range = 0.3f..15f,
                        valueText = { String.format(Locale.US, "%.2f m", it) },
                        onValueChange = viewModel::setSoundStageDistance,
                        enabled = spatialActive,
                        onEditValue = onEditValue
                    )
                    SoundStageSliderRow(
                        title = "Elevation",
                        value = selectedNodePos.elevation,
                        range = -90f..90f,
                        valueText = { "${it.toInt()}°" },
                        onValueChange = viewModel::setSoundStageElevation,
                        enabled = spatialActive,
                        onEditValue = onEditValue
                    )
                }

                Spacer(Modifier.width(24.dp))

                // Joystick Module
                BoxWithConstraints(
                    modifier = Modifier
                        .size(110.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(0.3f))
                        .border(1.5.dp, Color.White.copy(0.1f), CircleShape)
                        .graphicsLayer { alpha = if (spatialActive) 1f else 0.4f }
                        .pointerInput(spatialActive, config.soundStageSelectedNode) {
                            if (!spatialActive) return@pointerInput
                            val centerX = size.width / 2f
                            val centerY = size.height / 2f
                            val maxRadius = size.width / 2f

                            fun updatePos(px: Float, py: Float) {
                                val dx = px - centerX
                                val dy = py - centerY
                                val angleRad = atan2(dy.toDouble(), dx.toDouble())
                                var az = (angleRad * 180.0 / PI) + 90.0
                                while (az < 0.0) az += 360.0
                                while (az >= 360.0) az -= 360.0
                                val distPx = sqrt(dx * dx + dy * dy)
                                val dist = ((distPx / maxRadius) * 15.0).coerceIn(0.3, 15.0)

                                displayAzimuth = az.toFloat()
                                displayDistance = dist.toFloat()
                                // Commit directly: a tap releases before any effect keyed on the display state could see it.
                                viewModel.setSoundStageAzimuth(displayAzimuth)
                                viewModel.setSoundStageDistance(displayDistance)
                            }
                            detectTapGestures(
                                onPress = {
                                    interactionCount++
                                    tryAwaitRelease()
                                    interactionCount--
                                },
                                onTap = { offset -> updatePos(offset.x, offset.y) }
                            )
                        }
                        .pointerInput(spatialActive, config.soundStageSelectedNode) {
                            if (!spatialActive) return@pointerInput
                            val centerX = size.width / 2f
                            val centerY = size.height / 2f
                            val maxRadius = size.width / 2f
                            detectDragGestures(
                                onDragStart = { interactionCount++ },
                                onDragEnd = { interactionCount-- },
                                onDragCancel = { interactionCount-- },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val pos = change.position
                                    val dx = pos.x - centerX
                                    val dy = pos.y - centerY
                                    val angleRad = atan2(dy.toDouble(), dx.toDouble())
                                    var az = (angleRad * 180.0 / PI) + 90.0
                                    while (az < 0.0) az += 360.0
                                    while (az >= 360.0) az -= 360.0
                                    val distPx = sqrt(dx * dx + dy * dy)
                                    val dist = ((distPx / maxRadius) * 15.0).coerceIn(0.3, 15.0)

                                    displayAzimuth = az.toFloat()
                                    displayDistance = dist.toFloat()
                                    viewModel.setSoundStageAzimuth(displayAzimuth)
                                    viewModel.setSoundStageDistance(displayDistance)
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    // Joystick Grid
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        drawCircle(Color.White.copy(0.05f), radius = size.width / 4f, center = center, style = Stroke(1.dp.toPx()))
                        drawLine(Color.White.copy(0.08f), Offset(0f, size.height/2), Offset(size.width, size.height/2), 1.dp.toPx())
                        drawLine(Color.White.copy(0.08f), Offset(size.width/2, 0f), Offset(size.width/2, size.height), 1.dp.toPx())
                    }

                    // Joystick Thumb
                    val thumbAngleRad = (displayAzimuth - 90f) * PI.toFloat() / 180f
                    val thumbDistNorm = (displayDistance / 15f).coerceIn(0f, 1f)
                    val maxThumbRadius = 55.dp // half of 110dp

                    Box(
                        modifier = Modifier
                            .offset(
                                x = (maxThumbRadius.value * thumbDistNorm * cos(thumbAngleRad)).dp,
                                y = (maxThumbRadius.value * thumbDistNorm * sin(thumbAngleRad)).dp
                            )
                            .size(24.dp)
                            .shadow(8.dp, CircleShape, ambientColor = PremiumAccent, spotColor = PremiumAccent)
                            .background(DspSheetHigh, CircleShape)
                            .border(2.dp, if (spatialActive) PremiumAccent else Color.Gray, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(modifier = Modifier.size(8.dp).background(if (spatialActive) PremiumAccent else Color.Gray, CircleShape))
                    }
                }
            }
        }

        // 5. Global Settings
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .dspSubPanel(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MasteringSectionHeader("3D SPATIAL AUDIO", Icons.Rounded.ViewInAr, isActive = spatialActive)

            Column {
                SoundStageSliderRow(
                    title = "Overall Intensity",
                    value = config.spatialAudioIntensity,
                    range = 0f..1f,
                    valueText = { "${(it * 100).toInt()}%" },
                    onValueChange = viewModel::setSpatialAudioIntensity,
                    enabled = spatialActive,
                    onEditValue = onEditValue
                )
                Text(
                    "Overall blend intensity.",
                    color = if (spatialActive) Color.White.copy(0.4f) else Color.White.copy(0.2f),
                    fontSize = 9.sp,
                    lineHeight = 12.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("HRTF Mode", modifier = Modifier.weight(1f), color = if (spatialActive) Color.White.copy(0.9f) else Color.White.copy(0.3f), fontSize = 12.sp, fontWeight = FontWeight.Bold)

                var expanded by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { if (spatialActive) expanded = it },
                    modifier = Modifier.weight(1.8f)
                ) {
                    Surface(
                        modifier = Modifier.menuAnchor(),
                        shape = RoundedCornerShape(BxRadius.Sm),
                        color = Color.White.copy(0.04f),
                        border = BorderStroke(1.dp, Color.White.copy(if (spatialActive) 0.1f else 0.05f))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(config.hrtfMode.displayName, color = if (spatialActive) Color.White else Color.White.copy(0.3f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                        }
                    }

                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                        modifier = Modifier
                            .background(DspSheetHigh)
                            .border(1.dp, Color.White.copy(0.1f), RoundedCornerShape(BxRadius.Sm))
                    ) {
                        com.beatraxus.app.model.HrtfMode.entries.forEach { mode ->
                            DropdownMenuItem(
                                text = { Text(mode.displayName, color = Color.White, fontSize = 12.sp) },
                                onClick = {
                                    viewModel.setHrtfMode(mode)
                                    expanded = false
                                },
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(0.05f))

            // Retained features
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Center Vocal Lock", color = if (spatialActive) Color.White else Color.White.copy(0.3f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("Keep mono content anchored", color = Color.White.copy(if (spatialActive) 0.5f else 0.2f), fontSize = 10.sp)
                }
                PremiumSwitch(
                    checked = config.soundStageCenterLock > 0.5f,
                    enabled = (spatialActive || config.soundStageEnabled) && !isSpatialBypassed,
                    onCheckedChange = { viewModel.setSoundStageCenterLock(if (it) 1f else 0f) },
                    accentColor = PremiumAccent
                )
            }

            SoundStageSliderRow(
                title = "Stage Width",
                value = if (config.soundStageEnabled) config.soundStageWidth else config.spatialStageWidth,
                range = 0f..2f,
                valueText = { "${(it * 100).toInt()}%" },
                onValueChange = viewModel::setSpatialStageWidth,
                enabled = spatialActive,
                onEditValue = onEditValue
            )

            Text("ROOM ACOUSTICS", color = Color.White.copy(if (spatialActive) 0.4f else 0.2f), fontWeight = FontWeight.Black, fontSize = 10.sp, letterSpacing = 1.sp)

            SoundStageSliderRow(
                title = "Room Size",
                value = config.reverbRoomSize,
                range = 0f..1f,
                valueText = { "${(it * 100).toInt()}%" },
                onValueChange = viewModel::setReverbRoomSize,
                enabled = spatialActive,
                onEditValue = onEditValue
            )

            SoundStageSliderRow(
                title = "Reflection",
                value = config.reverbDamping,
                range = 0f..1f,
                valueText = { "${(it * 100).toInt()}%" },
                onValueChange = viewModel::setReverbDamping,
                enabled = spatialActive,
                onEditValue = onEditValue
            )

            SoundStageSliderRow(
                title = "Ambience",
                value = config.reverbAmount,
                range = 0f..1f,
                valueText = { "${(it * 100).toInt()}%" },
                onValueChange = viewModel::setReverbAmount,
                enabled = spatialActive,
                onEditValue = onEditValue
            )
        }
    }
}

@Composable
private fun SoundStageActionChip(
    text: String,
    icon: ImageVector,
    isAccent: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(50),
        color = if (isAccent) PremiumAccent.copy(0.12f) else Color.White.copy(0.04f),
        border = BorderStroke(
            0.6.dp,
            if (isAccent) PremiumAccent.copy(0.3f) else Color.White.copy(0.1f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                icon,
                null,
                tint = if (isAccent) PremiumAccent else Color.White.copy(0.5f),
                modifier = Modifier.size(10.dp)
            )
            Text(
                text = text,
                color = if (isAccent) PremiumAccent else Color.White.copy(0.8f),
                fontSize = 7.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.4.sp
            )
        }
    }
}

@Composable
private fun SoundStageActionButton(text: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(50),
        color = Color.White.copy(0.06f),
        border = BorderStroke(1.dp, Color.White.copy(0.1f))
    ) {
        Box(modifier = Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
            @OptIn(ExperimentalLayoutApi::class)
            Text(text, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 0.5.sp)
        }
    }
}

@Composable
private fun SoundStageSliderRow(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: (Float) -> String,
    onValueChange: (Float) -> Unit,
    enabled: Boolean = true,
    onEditValue: ((EditingValue) -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }

    // De-couple internal state for absolute stability during and after interaction
    var internalValue by remember(enabled) { mutableFloatStateOf(value) }
    var isDragging by remember { mutableStateOf(false) }

    // ONLY sync from external value when NOT interacting and after a generous "settle" delay
    LaunchedEffect(value, isDragging) {
        if (!isDragging) {
            delay(300) // Increased settle time for janky UI thread
            internalValue = value
        }
    }

    Column(modifier = Modifier.graphicsLayer { alpha = if (enabled) 1f else 0.4f }) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title.uppercase(),
                color = Color.White.copy(0.4f),
                fontSize = 8.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.sp
            )
            Surface(
                onClick = { if (enabled && onEditValue != null) onEditValue.invoke(EditingValue(title, value, range, onValueChange)) },
                color = Color.Transparent,
                shape = RoundedCornerShape(4.dp)
            ) {
                Text(
                    text = valueText(internalValue),
                    color = if (enabled) PremiumAccent else Color.White.copy(0.3f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp),
            contentAlignment = Alignment.Center
        ) {
            // Background Track
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(Color.White.copy(0.05f), CircleShape)
            )

            val progress = ((internalValue - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)

            // Active Track with Glow
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .shadow(if (enabled) 6.dp else 0.dp, CircleShape, ambientColor = PremiumAccent, spotColor = PremiumAccent)
                        .background(
                            Brush.horizontalGradient(listOf(PremiumAccent.copy(0.3f), PremiumAccent)),
                            CircleShape
                        )
                )
            }

            Slider(
                value = internalValue,
                onValueChange = {
                    isDragging = true
                    internalValue = it
                    onValueChange(it)
                },
                onValueChangeFinished = {
                    isDragging = false
                    onValueChange(internalValue) // Force final update
                },
                valueRange = range,
                enabled = enabled,
                interactionSource = interactionSource,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.Transparent,
                    inactiveTrackColor = Color.Transparent,
                    disabledThumbColor = Color.Gray,
                    disabledActiveTrackColor = Color.Transparent,
                    disabledInactiveTrackColor = Color.Transparent
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}




@Composable
private fun PremiumReverbCard(uiState: PlayerUiState, viewModel: PlayerViewModel, onEditValue: (EditingValue) -> Unit) {
    val config = uiState.dsp.config
    val isReverbBypassed = config.bitPerfectEnabled && !config.bitPerfectUnbypassReverb
    val presets = listOf("FLAT", "ROOM", "HALL", "PLATE", "CATHEDRAL", "STUDIO", "CHAMBER")
    var showPresetPicker by remember { mutableStateOf(false) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var newReverbPresetName by remember { mutableStateOf("") }

    val infiniteTransition = rememberInfiniteTransition(label = "reverb_glow")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .dspPanel()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header: same icon tile + title + subtitle + switch as the Surround page.
        DspPageHeader(Icons.Rounded.Waves, "REVERB", "Space and depth. Your room.") {
            if (isReverbBypassed) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(0.05f))
                        .border(1.dp, Color.White.copy(0.12f), RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text("BYPASSED", color = Color(0xFFFFB74D), fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                }
            } else {
                PremiumSwitch(
                    checked = config.reverbEnabled,
                    onCheckedChange = { viewModel.setReverbEnabled(it) },
                    accentColor = PremiumAccent
                )
            }
        }

        // Bit-Perfect mode bypasses reverb; this switch (below the header) lets it run.
        BitPerfectUnbypassRow(
            label = "Reverb",
            bitPerfectEnabled = config.bitPerfectEnabled,
            checked = config.bitPerfectUnbypassReverb,
            onCheckedChange = { viewModel.setBitPerfectUnbypassReverb(it) },
            accentColor = PremiumAccent
        )

        // Environment picker + quick actions, as pills like the Surround layout buttons.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
                    .dspPill(!isReverbBypassed)
                    .clickable(enabled = !isReverbBypassed) { showPresetPicker = true }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.MeetingRoom, null, tint = if (isReverbBypassed) Color.White.copy(0.3f) else PremiumAccent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        config.reverbPreset,
                        color = Color.White.copy(if (isReverbBypassed) 0.4f else 1f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(Icons.Rounded.KeyboardArrowDown, null, tint = Color.White.copy(0.5f), modifier = Modifier.size(18.dp))
            }
            ReverbActionIcon(Icons.Rounded.Save, onClick = { newReverbPresetName = ""; showSavePresetDialog = true }, enabled = !isReverbBypassed)
            ReverbActionIcon(Icons.Rounded.RestartAlt, onClick = { viewModel.resetReverb() }, enabled = !isReverbBypassed)
        }

        val knobSizeSmall = 70.dp
        val reverbActive = config.reverbEnabled && !isReverbBypassed

        // Everything below softly dims while reverb is off or bypassed, like the Surround page.
        Column(
            modifier = Modifier.fillMaxWidth().alpha(if (reverbActive) 1f else 0.6f),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Main mix
            Column(
                modifier = Modifier.fillMaxWidth().dspSubPanel(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MasteringSectionHeader("MIX", Icons.Rounded.WaterDrop, isActive = reverbActive)
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    KnobControl(
                        label = "WET MIX",
                        value = config.reverbAmount,
                        onValueChange = viewModel::setReverbAmount,
                        range = 0f..1f,
                        unit = "x",
                        knobSize = 100.dp,
                        isBipolar = false,
                        enabled = !isReverbBypassed,
                        active = config.reverbEnabled,
                        onToggle = { viewModel.setReverbEnabled(!config.reverbEnabled) },
                        onLongPress = { onEditValue(EditingValue("WET MIX", config.reverbAmount, 0f..1f, viewModel::setReverbAmount)) }
                    )
                }
            }

            // Section: Room Characteristics
            Column(modifier = Modifier.fillMaxWidth().dspSubPanel(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MasteringSectionHeader("ROOM ACOUSTICS", Icons.Rounded.HomeWork, isActive = reverbActive)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                    KnobControl("DAMPING", config.reverbDamping, viewModel::setReverbDamping, 0f..1f, "x", knobSizeSmall, false, !isReverbBypassed, reverbActive, {}, { onEditValue(EditingValue("DAMPING", config.reverbDamping, 0f..1f, viewModel::setReverbDamping)) })
                    KnobControl("WIDTH", config.reverbWidth, viewModel::setReverbWidth, 0f..1f, "x", knobSizeSmall, false, !isReverbBypassed, reverbActive, {}, { onEditValue(EditingValue("WIDTH", config.reverbWidth, 0f..1f, viewModel::setReverbWidth)) })
                    KnobControl("DECAY", config.reverbDecay, viewModel::setReverbDecay, 0f..1f, "x", knobSizeSmall, false, !isReverbBypassed, reverbActive, {}, { onEditValue(EditingValue("DECAY", config.reverbDecay, 0f..1f, viewModel::setReverbDecay)) })
                }
            }

            // Section: Timing & Structure
            Column(modifier = Modifier.fillMaxWidth().dspSubPanel(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MasteringSectionHeader("TIMING & STRUCTURE", Icons.Rounded.Timer, isActive = reverbActive)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                    KnobControl("PRE-DELAY", config.reverbPredelayMs, viewModel::setReverbPredelay, 0f..250f, "ms", knobSizeSmall, false, !isReverbBypassed, reverbActive, {}, { onEditValue(EditingValue("PRE-DELAY", config.reverbPredelayMs, 0f..250f, viewModel::setReverbPredelay)) })
                    KnobControl("DRY/WET", config.reverbPredelayMix, viewModel::setReverbPredelayMix, 0f..1f, "x", knobSizeSmall, false, !isReverbBypassed, reverbActive, {}, { onEditValue(EditingValue("DRY/WET MIX", config.reverbPredelayMix, 0f..1f, viewModel::setReverbPredelayMix)) })
                    KnobControl("SIZE", config.reverbRoomSize, viewModel::setReverbRoomSize, 0f..1f, "x", knobSizeSmall, false, !isReverbBypassed, reverbActive, {}, { onEditValue(EditingValue("SIZE", config.reverbRoomSize, 0f..1f, viewModel::setReverbRoomSize)) })
                }
            }
        }

        // Footer Stats
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            StatChip("REVERB", "${(config.reverbAmount * 100).roundToInt()}%")
            StatChip("DECAY", String.format(Locale.US, "%.1f s", config.reverbDecay * 6f))
            StatChip("STATUS", if (isReverbBypassed) "BYPASSED" else if (config.reverbEnabled) "ACTIVE" else "OFF")
        }

        if (showPresetPicker) {
            AlertDialog(
                onDismissRequest = { showPresetPicker = false },
                containerColor = DspSheetHigh,
                title = { Text("Reverb Environment", color = Color.White, fontWeight = FontWeight.Bold) },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        presets.forEach { preset ->
                            val isSelected = config.reverbPreset == preset
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(BxRadius.Sm))
                                    .background(if (isSelected) PremiumAccent.copy(0.1f) else Color.Transparent)
                                    .clickable {
                                        viewModel.setReverbPreset(preset)
                                        showPresetPicker = false
                                    }
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(preset, color = if (isSelected) PremiumAccent else Color.White)
                                if (isSelected) Icon(Icons.Rounded.Check, null, tint = PremiumAccent, modifier = Modifier.size(18.dp))
                            }
                        }

                        if (config.reverbCustomPresets.isNotEmpty()) {
                            Text(
                                "MY PRESETS",
                                color = Color.White.copy(0.4f),
                                fontWeight = FontWeight.Black,
                                fontSize = 9.sp,
                                letterSpacing = 1.5.sp,
                                modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp)
                            )
                            config.reverbCustomPresets.forEach { saved ->
                                val isSelected = config.reverbPreset == saved.name
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(BxRadius.Sm))
                                        .background(if (isSelected) PremiumAccent.copy(0.1f) else Color.Transparent)
                                        .clickable {
                                            viewModel.loadReverbPreset(saved.name)
                                            showPresetPicker = false
                                        }
                                        .padding(start = 16.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        saved.name,
                                        color = if (isSelected) PremiumAccent else Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = { viewModel.deleteReverbPreset(saved.name) }, modifier = Modifier.size(36.dp)) {
                                        Icon(Icons.Rounded.DeleteOutline, "Delete ${saved.name}", tint = Color.Red.copy(0.7f), modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showPresetPicker = false }) { Text("CLOSE", color = PremiumAccent) }
                }
            )
        }

        if (showSavePresetDialog) {
            AlertDialog(
                onDismissRequest = { showSavePresetDialog = false },
                containerColor = DspSheetHigh,
                title = { Text("Save reverb preset", color = Color.White, fontWeight = FontWeight.Bold) },
                text = {
                    OutlinedTextField(
                        value = newReverbPresetName,
                        onValueChange = { newReverbPresetName = it.take(40) },
                        singleLine = true,
                        label = { Text("Preset name") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PremiumAccent,
                            unfocusedBorderColor = Color.White.copy(0.1f),
                            cursorColor = PremiumAccent,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedLabelColor = PremiumAccent,
                            unfocusedLabelColor = Color.White.copy(0.5f)
                        )
                    )
                },
                confirmButton = {
                    TextButton(
                        enabled = newReverbPresetName.isNotBlank(),
                        onClick = {
                            viewModel.saveReverbPreset(newReverbPresetName)
                            showSavePresetDialog = false
                        }
                    ) { Text("SAVE", color = if (newReverbPresetName.isNotBlank()) PremiumAccent else Color.White.copy(0.3f)) }
                },
                dismissButton = {
                    TextButton(onClick = { showSavePresetDialog = false }) { Text("CANCEL", color = Color.White.copy(0.6f)) }
                }
            )
        }
    }
}

@Composable
private fun ReverbActionIcon(icon: ImageVector, onClick: () -> Unit, enabled: Boolean) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(46.dp)
            .dspPill(enabled)
    ) {
        Icon(icon, null, tint = if (enabled) PremiumAccent else Color.White.copy(0.2f), modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun PremiumMasteringCard(uiState: PlayerUiState, viewModel: PlayerViewModel, onEditValue: (EditingValue) -> Unit) {
    val config = uiState.dsp.config
    val isBypassed = config.bitPerfectEnabled

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .dspPanel()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header: same icon tile + title + subtitle as the Surround page.
        DspPageHeader(Icons.Rounded.AutoAwesome, "MASTERING", "Tone, width and air. Polished.") {
            if (isBypassed) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(0.05f))
                        .border(1.dp, Color.White.copy(0.12f), RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text("BYPASSED", color = Color(0xFFFFB74D), fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                }
            }
        }

        val knobSize = 84.dp
        val controlsEnabled = !isBypassed

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (controlsEnabled) 1f else 0.6f),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Section 1: Tone
            Column(modifier = Modifier.fillMaxWidth().dspSubPanel(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MasteringSectionHeader("TONAL BALANCE", Icons.Rounded.Equalizer, isActive = config.bassEnabled || config.trebleEnabled)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    KnobControl("BASS", config.bassDb, viewModel::setBassDb, -12f..12f, "dB", knobSize, true, controlsEnabled, config.bassEnabled, { viewModel.setBassEnabled(!config.bassEnabled) }, { onEditValue(EditingValue("BASS", config.bassDb, -12f..12f, viewModel::setBassDb)) })
                    KnobControl("TREBLE", config.trebleDb, viewModel::setTrebleDb, -12f..12f, "dB", knobSize, true, controlsEnabled, config.trebleEnabled, { viewModel.setTrebleEnabled(!config.trebleEnabled) }, { onEditValue(EditingValue("TREBLE", config.trebleDb, -12f..12f, viewModel::setTrebleDb)) })
                }
            }

            // Section 2: Space
            Column(modifier = Modifier.fillMaxWidth().dspSubPanel(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MasteringSectionHeader("STEREO IMAGING", Icons.Rounded.CenterFocusWeak, isActive = config.stereoExpansionEnabled || config.balanceEnabled)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    KnobControl("STEREO", config.stereoWidth, viewModel::setStereoWidth, 0.5f..2.0f, "x", knobSize, false, controlsEnabled, config.stereoExpansionEnabled, { viewModel.setStereoExpansionEnabled(!config.stereoExpansionEnabled) }, { onEditValue(EditingValue("STEREO WIDTH", config.stereoWidth, 0.5f..2.0f, viewModel::setStereoWidth)) })
                    KnobControl("BALANCE", config.balance, viewModel::setBalance, -1f..1f, "L/R", knobSize, true, controlsEnabled, config.balanceEnabled, { viewModel.setBalanceEnabled(!config.balanceEnabled) }, { onEditValue(EditingValue("BALANCE", config.balance, -1f..1f, viewModel::setBalance)) })
                }
            }

            // Section 3: Fine Tune
            Column(modifier = Modifier.fillMaxWidth().dspSubPanel(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MasteringSectionHeader("ENHANCEMENTS", Icons.Rounded.AutoFixHigh, isActive = config.airEnabled || config.soundStageEnabled || config.spatialAudioEnabled)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    KnobControl("AIR", config.airDb, viewModel::setAirDb, -12f..12f, "dB", knobSize, true, controlsEnabled, config.airEnabled, { viewModel.setAirEnabled(!config.airEnabled) }, { onEditValue(EditingValue("AIR", config.airDb, -12f..12f, viewModel::setAirDb)) })
                    KnobControl(
                        label = "SOUNDSTAGE",
                        value = config.soundStageWidth - 1f,
                        onValueChange = { viewModel.setSoundStageWidth(it + 1f) },
                        range = -1f..1f,
                        unit = "%",
                        knobSize = knobSize,
                        isBipolar = true,
                        enabled = controlsEnabled,
                        active = config.soundStageEnabled,
                        onToggle = { viewModel.setSoundStageEnabled(!config.soundStageEnabled) },
                        onLongPress = { onEditValue(EditingValue("SOUNDSTAGE", config.soundStageWidth - 1f, -1f..1f, { viewModel.setSoundStageWidth(it + 1f) })) }
                    )
                }
            }

            // Section 4: Upscaler (adds highs a low-bitrate file lost)
            AudioUpscalerSection(config = config, enabled = controlsEnabled, viewModel = viewModel)
        }
    }
}

@Composable
internal fun MasteringSectionHeader(label: String, icon: ImageVector, isActive: Boolean = false, modifier: Modifier = Modifier.fillMaxWidth()) {
    // Same title row as the Surround page's CHANNEL LEVELS / PRESETS cards.
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = if (isActive) PremiumAccent else Color.White.copy(0.35f), modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            label,
            color = if (isActive) Color.White else Color.White.copy(0.55f),
            fontSize = 13.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.5.sp,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
internal fun StatChip(label: String, value: String) {
    Surface(
        color = Color.White.copy(0.06f),
        shape = RoundedCornerShape(BxRadius.Md),
        border = BorderStroke(1.dp, Brush.linearGradient(listOf(PremiumAccent.copy(0.35f), Color.White.copy(0.06f))))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, color = Color.White.copy(0.4f), fontSize = 8.sp, fontWeight = FontWeight.Bold)
            Text(value, color = PremiumAccent, fontSize = 12.sp, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
private fun KnobControl(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float>,
    unit: String,
    knobSize: androidx.compose.ui.unit.Dp = 90.dp,
    isBipolar: Boolean = false,
    enabled: Boolean = true,
    active: Boolean = true,
    onToggle: () -> Unit = {},
    onLongPress: () -> Unit = {}
) {
    var isDragging by remember { mutableStateOf(false) }
    var internalValue by remember { mutableFloatStateOf(value) }

    LaunchedEffect(value, isDragging) {
        if (!isDragging) {
            delay(50)
            internalValue = value
        }
    }

    val progress = ((internalValue - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
    val isActive = enabled && active

    val isNeutralValue = when (unit) {
        "dB", "L/R" -> abs(internalValue) <= 0.05f
        "x" -> abs(internalValue - 1f) <= 0.02f
        else -> abs(internalValue) <= 0.05f
    }

    val sliderColor = when {
        !isActive -> Color.White.copy(0.15f)
        isNeutralValue -> Color.White.copy(0.1f)
        unit == "dB" || unit == "L/R" -> if (internalValue > 0.05f) Color(0xFF3CF2A6) else Color(0xFFFF6B88)
        else -> PremiumAccent
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.width(knobSize + 28.dp)
    ) {
        Box(
            modifier = Modifier
                .size(knobSize)
                .pointerInput(isActive, range) {
                    if (!isActive) return@pointerInput
                    val centerX = size.width / 2f
                    val centerY = size.height / 2f
                    val centerThreshold = (size.width / 2f) * 0.4f

                    detectDragGestures(
                        onDragStart = { offset ->
                            val dist = sqrt((offset.x - centerX).pow(2) + (offset.y - centerY).pow(2))
                            isDragging = dist >= centerThreshold
                        },
                        onDragEnd = {
                            isDragging = false
                            onValueChange(internalValue)
                        },
                        onDragCancel = { isDragging = false },
                        onDrag = { change, _ ->
                            if (isDragging) {
                                change.consume()
                                val pos = change.position
                                val angleRad = atan2(pos.y - centerY, pos.x - centerX)
                                var angleDeg = (angleRad * 180f / PI.toFloat())

                                var normalizedAngle = angleDeg - 135f
                                while (normalizedAngle < 0) normalizedAngle += 360f

                                if (normalizedAngle <= 270f) {
                                    val p = normalizedAngle / 270f
                                    val newValue = range.start + p * (range.endInclusive - range.start)
                                    if (abs(newValue - internalValue) > (range.endInclusive - range.start) / 1000f) {
                                        internalValue = newValue
                                        onValueChange(newValue)
                                    }
                                }
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            // Sophisticated background ring with high-end glow
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val r = size.minDimension / 2f - 10.dp.toPx()

                // Outer ambient glow
                if (isActive) {
                    drawArc(
                        brush = Brush.radialGradient(
                            colors = listOf(sliderColor.copy(0.1f), Color.Transparent),
                            center = center,
                            radius = r + 16.dp.toPx()
                        ),
                        startAngle = 135f,
                        sweepAngle = 270f,
                        useCenter = false,
                        style = Stroke(width = 24.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // Background track with "etched" look
                drawArc(
                    color = Color.Black.copy(0.4f),
                    startAngle = 135f,
                    sweepAngle = 270f,
                    useCenter = false,
                    style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round),
                    topLeft = Offset(center.x - r, center.y - r),
                    size = androidx.compose.ui.geometry.Size(r * 2, r * 2)
                )

                // High-precision Tick marks
                val tickCount = 21
                for (i in 0 until tickCount) {
                    val angle = 135f + (i * 270f / (tickCount - 1))
                    val angleRad = angle * PI.toFloat() / 180f
                    val isMajor = i % 5 == 0
                    val innerR = r - (if (isMajor) 14.dp.toPx() else 10.dp.toPx())
                    val outerR = r - 6.dp.toPx()

                    drawLine(
                        color = if (isActive && progress >= i.toFloat()/(tickCount-1)) sliderColor.copy(0.6f) else Color.White.copy(0.1f),
                        start = Offset(center.x + innerR * cos(angleRad), center.y + innerR * sin(angleRad)),
                        end = Offset(center.x + outerR * cos(angleRad), center.y + outerR * sin(angleRad)),
                        strokeWidth = (if (isMajor) 2.dp.toPx() else 1.dp.toPx()),
                        cap = StrokeCap.Round
                    )
                }

                // Active glowing arc
                val sweepAngle = 270f
                val startAngle = 135f
                val currentSweep = if (isBipolar) sweepAngle * (progress - 0.5f) else sweepAngle * progress
                val arcStart = if (isBipolar) startAngle + (sweepAngle * 0.5f) else startAngle

                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(sliderColor.copy(0.4f), sliderColor, sliderColor.copy(0.4f)),
                        center = center
                    ),
                    startAngle = arcStart,
                    sweepAngle = currentSweep,
                    useCenter = false,
                    style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round),
                    topLeft = Offset(center.x - r, center.y - r),
                    size = androidx.compose.ui.geometry.Size(r * 2, r * 2)
                )
            }

            // High-End Knob Body with Brushed Metal Texture
            Surface(
                modifier = Modifier
                    .size(knobSize * 0.7f)
                    .graphicsLayer {
                        rotationZ = (progress * 270f) - 135f
                    }
                    .shadow(if (isActive) 16.dp else 4.dp, CircleShape, spotColor = if (isActive) sliderColor else Color.Black)
                    .border(1.dp, if (isActive) sliderColor.copy(0.5f) else Color.White.copy(0.08f), CircleShape)
                    .combinedClickable(
                        enabled = enabled,
                        onClick = { onToggle() },
                        onLongClick = { onLongPress() }
                    ),
                shape = CircleShape,
                color = Color.Transparent
            ) {
                Box(contentAlignment = Alignment.TopCenter) {
                    // Brushed Metal Background
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCircle(
                            brush = Brush.linearGradient(
                                listOf(DspMetalHigh, DspMetalLow, DspMetalMid)
                            )
                        )
                        // Circular "Brushed" texture lines
                        for (i in 1..4) {
                            drawCircle(
                                color = Color.White.copy(0.02f),
                                radius = size.minDimension / 2f - (i * 4).dp.toPx(),
                                style = Stroke(width = 0.5.dp.toPx())
                            )
                        }
                    }

                    // Modern indicator dot with glow
                    Box(
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(
                                if (!isActive) Color.White.copy(0.2f)
                                else sliderColor
                            )
                            .shadow(if (isActive) 8.dp else 0.dp, CircleShape, spotColor = sliderColor, ambientColor = sliderColor)
                    )
                }
            }
        }

        // Labels with refined typography
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label.uppercase(),
                color = if (isActive) Color.White else Color.White.copy(0.3f),
                fontWeight = FontWeight.Black,
                fontSize = 10.sp,
                letterSpacing = 2.sp
            )
            Surface(
                onClick = { if (enabled) onLongPress() },
                color = Color.White.copy(0.06f),
                shape = RoundedCornerShape(50),
                border = BorderStroke(0.8.dp, if (isActive) sliderColor.copy(0.45f) else Color.White.copy(0.12f))
            ) {
                Text(
                    text = when (unit) {
                        "dB" -> String.format(Locale.US, "%s%.1f %s", if (internalValue > 0) "+" else "", internalValue, unit)
                        "L/R" -> when {
                            internalValue < -0.05f -> String.format(Locale.US, "L %.2f", -internalValue)
                            internalValue > 0.05f -> String.format(Locale.US, "R %.2f", internalValue)
                            else -> "CENTER"
                        }
                        "x" -> String.format(Locale.US, "%.2fx", internalValue)
                        "%" -> String.format(Locale.US, "%s%.0f%%", if (internalValue > 0.005f) "+" else "", internalValue * 100f)
                        else -> String.format(Locale.US, "%.1f%s", internalValue, unit)
                    },
                    color = if (isActive) sliderColor else Color.White.copy(0.2f),
                    fontWeight = FontWeight.Black,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun AutoEqResultRow(
    result: AutoEqProfileSummary,
    isLoading: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(BxRadius.Sm),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) PremiumAccent.copy(0.08f) else Color.White.copy(alpha = 0.05f)
        ),
        border = if (isSelected) BorderStroke(1.dp, PremiumAccent.copy(0.2f)) else null
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = result.name,
                        color = if (isSelected) PremiumAccent else Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(Modifier.height(2.dp))

                    val isGithub = result.source.startsWith("GITHUB:")
                    val badgeText = if (isGithub) "LIVE" else "BUILT-IN"
                    val badgeColor = if (isSelected) PremiumAccent else (if (isGithub) Color(0xFF3CF2A6).copy(0.8f) else PremiumAccent.copy(0.6f))

                    Surface(
                        color = badgeColor.copy(0.12f),
                        shape = RoundedCornerShape(4.dp),
                        border = BorderStroke(0.5.dp, badgeColor.copy(0.3f))
                    ) {
                        Text(
                            text = badgeText,
                            color = badgeColor,
                            fontSize = 7.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 0.dp)
                        )
                    }
                }

                if (isLoading && result.source.startsWith("GITHUB:")) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        color = PremiumAccent,
                        strokeWidth = 1.5.dp
                    )
                } else {
                    Icon(
                        if (isSelected) Icons.Rounded.Check else Icons.Rounded.Add,
                        null,
                        tint = if (isSelected) PremiumAccent else Color.White.copy(0.3f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (result.bands.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(32.dp)
                        .clip(RoundedCornerShape(BxRadius.Xs))
                        .background(Color.Black.copy(0.2f))
                ) {
                    EqPreviewGraph(result.bands, enabled = true, showDots = false)
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    "Grafic Overview",
                    color = Color.White.copy(0.3f),
                    fontSize = 7.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.align(Alignment.End)
                )
            }
        }
    }
}

private fun presetIcon(name: String): ImageVector = when (name) {
    "FLAT" -> Icons.Rounded.HorizontalRule
    "BASS BOOST" -> Icons.Rounded.Speaker
    "TREBLE" -> Icons.Rounded.MusicNote
    "ROCK" -> Icons.Rounded.Bolt
    "ELECTRONIC" -> Icons.Rounded.Memory
    "POP" -> Icons.Rounded.Star
    "CLASSICAL" -> Icons.Rounded.Piano
    "JAZZ" -> Icons.Rounded.Nightlife
    "DANCE" -> Icons.Rounded.Celebration
    "METAL" -> Icons.Rounded.Whatshot
    "R&B" -> Icons.Rounded.Favorite
    "VOCAL" -> Icons.Rounded.Mic
    "ACOUSTIC" -> Icons.Rounded.Spa
    "DEEP" -> Icons.Rounded.Anchor
    "BRIGHT" -> Icons.Rounded.WbSunny
    else -> Icons.Rounded.LibraryMusic
}

private data class BuiltInEqPreset(val name: String, val gains: List<Float>)

private fun builtInEqPresets() = listOf(
    BuiltInEqPreset("FLAT", List(10) { 0f }),
    BuiltInEqPreset("BASS BOOST", listOf(6f, 5f, 4f, 2f, 1f, 0f, 0f, 0f, 0f, 0f)),
    BuiltInEqPreset("TREBLE", listOf(0f, 0f, 0f, 0f, 0f, 1f, 2f, 4f, 5f, 6f)),
    BuiltInEqPreset("ROCK", listOf(4f, 3f, 2f, 0f, -1f, -1f, 0f, 1f, 3f, 4f)),
    BuiltInEqPreset("ELECTRONIC", listOf(5f, 4f, 2f, 0f, 0f, 2f, 1f, 3f, 5f, 6f)),
    BuiltInEqPreset("POP", listOf(-2f, -1f, 0f, 2f, 4f, 4f, 2f, 0f, -1f, -2f)),
    BuiltInEqPreset("CLASSICAL", listOf(5f, 4f, 3f, 2f, 0f, 0f, 0f, 2f, 4f, 5f)),
    BuiltInEqPreset("JAZZ", listOf(4f, 3f, 1f, 2f, -2f, -2f, 0f, 1f, 3f, 4f)),
    BuiltInEqPreset("DANCE", listOf(4f, 7f, 5f, 0f, 2f, 4f, 6f, 5f, 3f, 0f)),
    BuiltInEqPreset("METAL", listOf(5f, 4f, 3f, 1f, 0f, 1f, 3f, 4f, 5f, 6f)),
    BuiltInEqPreset("R&B", listOf(3f, 6f, 5f, 1f, -2f, -1f, 2f, 3f, 5f, 4f)),
    BuiltInEqPreset("VOCAL", listOf(-2f, -3f, -3f, 1f, 4f, 4f, 3f, 1f, -1f, -2f)),
    BuiltInEqPreset("ACOUSTIC", listOf(4f, 4f, 3f, 2f, 1f, 2f, 3f, 3f, 2f, 1f)),
    BuiltInEqPreset("DEEP", listOf(7f, 5f, 3f, 1f, 0f, -1f, -2f, -3f, -4f, -5f)),
    BuiltInEqPreset("BRIGHT", listOf(-5f, -4f, -3f, -2f, -1f, 1f, 3f, 5f, 7f, 8f))
)

private fun fftMagnitude(real: FloatArray): FloatArray {
    val n = real.size
    val imag = FloatArray(n)
    fftFloat(real, imag)
    val mag = FloatArray(n / 2)
    for (i in 0 until n / 2) {
        mag[i] = sqrt(real[i] * real[i] + imag[i] * imag[i])
    }
    return mag
}

private fun fftFloat(real: FloatArray, imag: FloatArray) {
    val n = real.size
    var j = 0
    for (i in 1 until n) {
        var bit = n shr 1
        while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
        j = j or bit
        if (i < j) {
            val tr = real[i]; real[i] = real[j]; real[j] = tr
            val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
        }
    }
    var len = 2
    while (len <= n) {
        val ang = -2.0 * PI / len
        val wR = cos(ang).toFloat(); val wI = sin(ang).toFloat()
        var i = 0
        while (i < n) {
            var curR = 1.0f; var curI = 0.0f
            for (k in 0 until len / 2) {
                val uR = real[i + k]; val uI = imag[i + k]
                val vR = real[i + k + len / 2] * curR - imag[i + k + len / 2] * curI
                val vI = real[i + k + len / 2] * curI + imag[i + k + len / 2] * curR
                real[i + k] = uR + vR; imag[i + k] = uI + vI
                real[i + k + len / 2] = uR - vR; imag[i + k + len / 2] = uI - vI
                val nextR = curR * wR - curI * wI
                val nextI = curR * wI + curI * wR
                curR = nextR; curI = nextI
            }
            i += len
        }
        len = len shl 1
    }
}

/**
 * Master > UPSCALER. Restores some of the highs a low-bitrate file (MP3 / AAC) lost: a harmonic exciter that only
 * fills in above the point where the file's own highs stop. Off by default; the chips set that point for common bitrates.
 */
@Composable
private fun AudioUpscalerSection(config: DspConfig, enabled: Boolean, viewModel: PlayerViewModel) {
    Column(modifier = Modifier.fillMaxWidth().dspSubPanel(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MasteringSectionHeader(
                "UPSCALER", Icons.Rounded.HighQuality, isActive = config.audioUpscalerEnabled,
                modifier = Modifier.weight(1f)
            )
            PremiumSwitch(
                checked = config.audioUpscalerEnabled,
                onCheckedChange = { viewModel.setAudioUpscaler(it) },
                accentColor = PremiumAccent
            )
        }
        Text(
            "Adds back some of the air a low-bitrate file lost. It never removes anything, and does nothing at " +
                "sample rates under 32 kHz. Pick the file's bitrate, then raise the amount to taste.",
            color = Color.White.copy(0.55f), fontSize = 10.sp, lineHeight = 14.sp
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            AUDIO_UPSCALER_SOURCES.forEach { source ->
                PresetChip(
                    name = source.label,
                    selected = kotlin.math.abs(config.audioUpscalerCutoffHz - source.cutoffHz) < 1f,
                    enabled = enabled,
                    accent = PremiumAccent,
                    modifier = Modifier.weight(1f)
                ) { viewModel.setAudioUpscalerCutoff(source.cutoffHz) }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "AMOUNT", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black,
                letterSpacing = 0.8.sp, modifier = Modifier.weight(1f)
            )
            Text(
                "${(config.audioUpscalerAmount * 100f).toInt()}%  ·  from ${(config.audioUpscalerCutoffHz / 1000f).toInt()} kHz",
                color = PremiumAccent, fontSize = 11.sp, fontWeight = FontWeight.Black
            )
        }
        androidx.compose.material3.Slider(
            value = config.audioUpscalerAmount,
            onValueChange = { viewModel.setAudioUpscalerAmount(it) },
            valueRange = 0f..1f,
            enabled = enabled,
            colors = androidx.compose.material3.SliderDefaults.colors(
                thumbColor = PremiumAccent, activeTrackColor = PremiumAccent,
                inactiveTrackColor = Color.White.copy(0.12f)
            )
        )
    }
}

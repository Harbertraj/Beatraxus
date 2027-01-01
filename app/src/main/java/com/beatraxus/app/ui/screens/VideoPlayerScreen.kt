package com.beatraxus.app.ui.screens

import com.beatraxus.app.ui.utils.guardedBack
import com.beatraxus.app.ui.theme.BxRadius
import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.SurfaceTexture
import android.graphics.Typeface
import android.os.Build
import android.util.TypedValue
import android.view.Surface
import android.view.TextureView
import android.view.WindowManager
import android.app.Application
import android.widget.Toast
import androidx.lifecycle.viewmodel.compose.viewModel
import com.beatraxus.app.subtitles.api.SubtitleApiClientFactory
import com.beatraxus.app.subtitles.data.SubtitleAuthManager
import com.beatraxus.app.subtitles.data.SubtitleCredentialsStore
import com.beatraxus.app.subtitles.data.SubtitleRepositoryImpl
import com.beatraxus.app.subtitles.ui.OpenSubtitlesAuthDialog
import com.beatraxus.app.subtitles.ui.SecondarySubtitleOverlay
import com.beatraxus.app.subtitles.ui.SubtitlePlayerSheetSection
import com.beatraxus.app.subtitles.viewmodel.SubtitleUiEvent
import com.beatraxus.app.subtitles.viewmodel.SubtitleViewModel
import com.beatraxus.app.subtitles.viewmodel.SubtitleViewModelFactory
import androidx.activity.compose.BackHandler
import com.beatraxus.app.cast.CastManager
import com.beatraxus.app.ui.components.CastButton
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.ui.zIndex
import com.beatraxus.app.ui.utils.RenderEffectHelper
import com.beatraxus.app.motionboost.MotionBoostSurfaceView
import com.beatraxus.app.fpsbooster.BoosterEngine
import com.beatraxus.app.fpsbooster.BoosterRecommender
import com.beatraxus.app.fpsbooster.BoosterQuality
import com.beatraxus.app.fpsbooster.BoosterStats
import com.beatraxus.app.fpsbooster.FallbackReason
import com.beatraxus.app.fpsbooster.FpsBoosterSurfaceView
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.beatraxus.app.subtitles.ui.MxFilterChip
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.beatraxus.app.model.DeinterlaceMode
import com.beatraxus.app.model.SavedEqPreset
import com.beatraxus.app.model.Video
import com.beatraxus.app.model.VideoOrientation
import com.beatraxus.app.model.VideoUpscaleMode
import com.beatraxus.app.util.PlaybackGlobalState
import com.beatraxus.app.util.VideoPlayerPrefs
import com.beatraxus.app.viewmodel.VideoAspectRatio
import com.beatraxus.app.viewmodel.VideoPlayerUiState
import com.beatraxus.app.viewmodel.VideoPlayerViewModel
import com.beatraxus.app.viewmodel.VideoTrackInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.*
import kotlin.math.abs
import kotlin.math.roundToInt
import com.beatraxus.app.ui.theme.Icon
import com.beatraxus.app.ui.theme.bgTone
import com.beatraxus.app.ui.theme.themeAccentOr
import com.beatraxus.app.ui.theme.themeAccentSoftOr

enum class GestureType {
    NONE, BRIGHTNESS, VOLUME, SEEK, ZOOM, SUBTITLE
}

/** How far the subtitle layer may be moved (pixels, down is positive) and still be seen on a screen this tall. */
private fun visibleSubtitleShift(shift: Float, screenHeight: Int): Float =
    shift.coerceIn(-screenHeight * 0.7f, screenHeight * 0.05f)

enum class PlayerSheetType {
    NONE, AUDIO, SUBTITLE, SPEED, ALL, EQUALIZER, SLEEP_TIMER, COLOR, AUDIO_DELAY, MOTION_BOOST, SURROUND, ORIENTATION, DEINTERLACE, NIGHT_FILTER, INFO, QUEUE, UPSCALER
}

@UnstableApi
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoPlayerScreen(
    viewModel: VideoPlayerViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val activity = context as? Activity
    // Settings -> Video Settings (gestures, orientation, ...). Read once per player session.
    val playerOptions = remember { VideoPlayerPrefs.read(context) }
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val isInPiP = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        activity?.isInPictureInPictureMode ?: false
    } else false

    // Auto-pause on background
    DisposableEffect(lifecycleOwner, uiState.isBackgroundPlayEnabled, isInPiP) {
        val observer = LifecycleEventObserver { _, event ->
            val isReconfiguring = activity?.isChangingConfigurations == true
            if (event == Lifecycle.Event.ON_START) {
                // Coming back to the player (app switch, screen on): bring the viewer's own brightness back.
                applySavedPlayerBrightness(context, activity?.window)
            } else if (event == Lifecycle.Event.ON_STOP) {
                // Pause only when the player screen actually leaves the foreground.
                // ON_PAUSE also fires for transient focus changes and can stop a newly opened video.
                if (uiState.isPlaying && !uiState.isBackgroundPlayEnabled && !isInPiP && !isReconfiguring && uiState.castDeviceName == null) {
                    viewModel.pauseForBackground()
                }
                if (!isReconfiguring && !isInPiP) {
                    activity?.window?.let { window ->
                        savePlayerBrightness(context, window)
                        val layoutParams = window.attributes
                        layoutParams.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                        window.attributes = layoutParams
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var controlsVisible by remember { mutableStateOf(true) }
    // Measured heights of the top stack (title + tool rows) and the bottom bar (seek bar), in px.
    // The centre transport buttons are centred in the gap between them, so they follow the second tool row.
    var topBarHeightPx by remember { mutableStateOf(0) }
    var bottomBarHeightPx by remember { mutableStateOf(0) }

    // Night filter (feature 17): the local hour is checked once a minute, only needed for the "Auto" mode.
    var localHour by remember { mutableStateOf(java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)) }
    LaunchedEffect(uiState.nightFilter.mode) {
        while (uiState.nightFilter.mode == com.beatraxus.app.model.NightFilterMode.AUTO) {
            localHour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
            delay(60_000)
        }
        localHour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    }
    val nightFilterActive = uiState.nightFilter.isActive(localHour)
    val boostPlan = uiState.fpsBoosterPlan
    val boostActive = boostPlan.active
    var sheetType by remember { mutableStateOf(PlayerSheetType.NONE) }

    val appContext = context.applicationContext as Application
    val api = remember { SubtitleApiClientFactory.createApi() }
    val credStore = remember { SubtitleCredentialsStore(appContext) }
    val authManager = remember { SubtitleAuthManager(api, credStore) }
    val repo = remember { SubtitleRepositoryImpl(appContext, api, authManager) }

    val subtitleViewModel: SubtitleViewModel = viewModel(
        factory = SubtitleViewModelFactory(
            application = appContext,
            repository = repo,
            authManager = authManager,
            subtitleController = viewModel.subtitleController,
            credentialsStore = credStore
        )
    )

    LaunchedEffect(uiState.currentVideo) {
        uiState.currentVideo?.let { v ->
            subtitleViewModel.onVideoChanged(v)
        }
    }

    // A rebuilt player (decoder or effects change) has lost the attached subtitle.
    LaunchedEffect(uiState.playerGeneration) {
        if (uiState.playerGeneration > 0) subtitleViewModel.onPlayerRebuilt()
    }

    // Auto-generated subtitles are made from the video's own audio track the viewer has selected.
    LaunchedEffect(uiState.availableAudioTracks) {
        // Empty while the player reloads (a subtitle was attached): keep the track known so far.
        if (uiState.availableAudioTracks.isEmpty()) return@LaunchedEffect
        val ordinal = uiState.availableAudioTracks.firstOrNull { it.isSelected && !it.isExternal }?.audioOrdinal ?: 0
        subtitleViewModel.setGenerationAudioTrack(ordinal)
    }

    var showAuthDialogInPlayer by remember { mutableStateOf(false) }
    var authDialogNote by remember { mutableStateOf<String?>(null) }

    // The viewer's custom subtitle font (video feature 23); null means the default font.
    val customSubtitleTypeface by subtitleViewModel.customTypeface.collectAsState()

    LaunchedEffect(subtitleViewModel) {
        subtitleViewModel.events.collect { event ->
            when (event) {
                is SubtitleUiEvent.NeedSignIn -> {
                    authDialogNote = "Please sign in to OpenSubtitles to download subtitles."
                    showAuthDialogInPlayer = true
                }
                is SubtitleUiEvent.SignInForHigherLimit -> {
                    val resetMsg = event.resetTime?.let { " (resets in $it)" } ?: ""
                    authDialogNote = "Daily free download limit reached$resetMsg. Sign in for a higher limit."
                    showAuthDialogInPlayer = true
                }
                is SubtitleUiEvent.ShowToast -> {
                    Toast.makeText(context, event.message, Toast.LENGTH_SHORT).show()
                }
                is SubtitleUiEvent.DownloadSuccess -> {
                    Toast.makeText(context, "Subtitle loaded: ${event.subtitleName}", Toast.LENGTH_SHORT).show()
                }
                is SubtitleUiEvent.Error -> {
                    Toast.makeText(context, event.message, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    if (showAuthDialogInPlayer) {
        OpenSubtitlesAuthDialog(
            initialNote = authDialogNote,
            onDismiss = { showAuthDialogInPlayer = false },
            onSignIn = { user, pass -> subtitleViewModel.signIn(user, pass) }
        )
    }

    // Gesture States
    var gestureType by remember { mutableStateOf(GestureType.NONE) }
    var gestureValue by remember { mutableFloatStateOf(0f) }
    var gestureSubText by remember { mutableStateOf<String?>(null) }
    var showGestureOverlay by remember { mutableStateOf(false) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var isFastForwarding by remember { mutableStateOf(false) }
    var speedBeforeHold by remember { mutableFloatStateOf(1f) }
    var doubleTapRipplePos by remember { mutableStateOf<Offset?>(null) }
    var doubleTapRippleText by remember { mutableStateOf("") }

    var showChapterStrip by remember { mutableStateOf(false) }
    // Scenes & Cast panel. It is not an option sheet: the transport controls and the seek bar stay usable beside it.
    var xrayOpen by remember { mutableStateOf(false) }

    // Auto-hide controls. The countdown only runs while no finger is on the screen: touching or scrolling the
    // bottom icons / seek bar keeps the controls up, and the 3 s countdown starts again when the finger lifts.
    var controlsTouched by remember { mutableStateOf(false) }
    var lastTouchReleaseMs by remember { mutableStateOf(0L) }
    LaunchedEffect(
        controlsVisible, uiState.isPlaying, uiState.isLocked, uiState.scrubbingTimeMs == null,
        controlsTouched, lastTouchReleaseMs
    ) {
        if (controlsVisible && !controlsTouched && uiState.scrubbingTimeMs == null && (uiState.isPlaying || uiState.isLocked)) {
            delay(3000)
            controlsVisible = false
        }
    }

    // Gesture overlay timeout
    LaunchedEffect(showGestureOverlay) {
        if (showGestureOverlay) {
            delay(800)
            // gestureType is left as it is: the pill is still on screen while it fades out.
            showGestureOverlay = false
        }
    }

    // Ripple timeout
    LaunchedEffect(doubleTapRipplePos) {
        if (doubleTapRipplePos != null) {
            delay(600)
            doubleTapRipplePos = null
        }
    }

    // Orientation and Fullscreen management
    DisposableEffect(Unit) {
        PlaybackGlobalState.setVideoPlayerOnScreen(true)
        val originalOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = playerOptions.orientationMode.requestedOrientation

        val window = activity?.window
        val originalBrightness = window?.attributes?.screenBrightness
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            // FLAG_KEEP_SCREEN_ON is now driven by the play state (see the LaunchedEffect below),
            // so a paused video lets the device's own screen-timeout apply.
            // The brightness the viewer last set in the player is used again; the system value returns on exit.
            applySavedPlayerBrightness(context, window)
        }

        onDispose {
            viewModel.saveProgressNow()
            PlaybackGlobalState.setVideoPlayerOnScreen(false)
            activity?.requestedOrientation = originalOrientation
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.show(WindowInsetsCompat.Type.systemBars())
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

                savePlayerBrightness(context, window)
                val layoutParams = window.attributes
                layoutParams.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                window.attributes = layoutParams
            }
        }
    }

    // Keep the screen awake only while the video is actually playing (or buffering mid-play).
    // When paused, the flag is cleared so the system screen-timeout set by the user applies,
    // counted from the last touch (the tap that paused the video counts as a touch).
    val keepAwake = playerOptions.keepScreenOn &&
        (uiState.isPlaying || uiState.playbackState == androidx.media3.common.Player.STATE_BUFFERING)
    LaunchedEffect(keepAwake) {
        val window = activity?.window ?: return@LaunchedEffect
        if (keepAwake) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    BackHandler {
        if (sheetType != PlayerSheetType.NONE) {
            sheetType = PlayerSheetType.NONE
        } else if (xrayOpen) {
            xrayOpen = false
        } else if (uiState.isLocked) {
            // Locked
        } else {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            onBack()
        }
    }

    fun openXRay() {
        showChapterStrip = false
        xrayOpen = true
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(uiState.isLocked) {
                if (uiState.isLocked) return@pointerInput
                
                awaitEachGesture {
                    // Initial pass: we see touches BEFORE the tap detector below, so we can
                    // consume swipe movement and stop it being treated as a tap (which was
                    // toggling the controls/title/top-icons on every swipe).
                    val firstDown = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    // Finger is down (on the controls or anywhere): pause the auto-hide countdown until release.
                    controlsTouched = true
                    try {
                    var dragStarted = false
                    var initialDragIntent = GestureType.NONE
                    var cumulativeChange = Offset.Zero
                    // Touch began on the visible control panels (seekbar, buttons, top bar):
                    // leave it entirely to those controls, no screen gestures, no auto-hide.
                    // While Scenes & Cast is open, swipes belong to its lists, not to brightness / volume / seek.
                    val onControls = xrayOpen || controlsVisible && (
                        firstDown.position.y > size.height - maxOf(160.dp.toPx(), bottomBarHeightPx.toFloat()) ||
                        firstDown.position.y < 130.dp.toPx()
                    )
                    var seekStartPos = 0L
                    var volumeAccum = 0f
                    var volumeGestureActive = false
                    
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.all { !it.pressed }) {
                            // Release - hide overlays
                            showGestureOverlay = false
                            
                            if (initialDragIntent == GestureType.SEEK) {
                                val dur = uiState.duration.coerceAtLeast(0L)
                                val target = (seekStartPos + (gestureValue * 1000f).toLong())
                                    .coerceIn(0L, if (dur > 0) dur else Long.MAX_VALUE)
                                viewModel.endScrub(target)
                            }
                            break
                        }

                        if (onControls) continue

                        if (event.changes.size > 1 && playerOptions.gestureZoom) {
                            initialDragIntent = GestureType.ZOOM
                            dragStarted = true
                        }

                        val change = event.changes.first()
                        cumulativeChange += (change.position - change.previousPosition)
                        
                        if (!dragStarted && cumulativeChange.getDistance() > 10.dp.toPx()) {
                            dragStarted = true
                            seekStartPos = viewModel.positionFlow.value
                            
                            initialDragIntent = if (abs(cumulativeChange.x) > abs(cumulativeChange.y)) {
                                GestureType.SEEK
                            } else {
                                val isLeftThird = firstDown.position.x < size.width / 3
                                val isRightThird = firstDown.position.x > size.width * 2 / 3
                                when {
                                    isLeftThird -> GestureType.BRIGHTNESS
                                    isRightThird -> GestureType.VOLUME
                                    else -> GestureType.SUBTITLE
                                }
                            }
                            // Video Settings -> Gestures & Controls: a switched-off gesture is simply ignored.
                            val intentEnabled = when (initialDragIntent) {
                                GestureType.SEEK -> playerOptions.gestureSeek
                                GestureType.BRIGHTNESS -> playerOptions.gestureBrightness
                                GestureType.VOLUME -> playerOptions.gestureVolume
                                GestureType.SUBTITLE -> playerOptions.gestureSubtitleMove
                                else -> true
                            }
                            if (!intentEnabled) initialDragIntent = GestureType.NONE
                        }

                        if (dragStarted && initialDragIntent != GestureType.NONE) {
                            gestureType = initialDragIntent
                            // Show overlay for navigation gestures
                            showGestureOverlay = true

                            if (initialDragIntent != GestureType.ZOOM) {
                                // Swipe in progress: keep player UI hidden and swallow the
                                // touch so it can't register as a tap on release.
                                if (controlsVisible) controlsVisible = false
                                event.changes.forEach { it.consume() }
                            }
                            
                            val delta = change.position - change.previousPosition
                            when (initialDragIntent) {
                                GestureType.BRIGHTNESS -> {
                                    val activity = context as? Activity
                                    val params = activity?.window?.attributes
                                    // Use 0.5f as default if -1f (system default)
                                    val current = if (params?.screenBrightness ?: -1f < 0f) 0.5f else params!!.screenBrightness
                                    // Fix: handle the case where it gets stuck at 0 or doesn't increase
                                    val sensitivity = 1.2f // Slightly higher sensitivity
                                    val next = (current - (delta.y / size.height) * sensitivity).coerceIn(0.01f, 1f)
                                    params?.screenBrightness = next
                                    activity?.window?.attributes = params
                                    gestureValue = next * 100
                                }
                                GestureType.VOLUME -> {
                                    val max = uiState.maxVolume
                                    if (!volumeGestureActive) {
                                        volumeAccum = uiState.volume.toFloat()
                                        volumeGestureActive = true
                                    }
                                    // Float accumulator: sub-step deltas are no longer lost to Int truncation.
                                    // 1.5f = a full-height swipe covers the whole range.
                                    volumeAccum = (volumeAccum - (delta.y / size.height) * max * 1.5f)
                                        .coerceIn(0f, max.toFloat())
                                    viewModel.setVolume(volumeAccum.roundToInt())
                                    gestureValue = (volumeAccum / max) * 100
                                }
                                GestureType.SEEK -> {
                                    val deltaSeconds = (cumulativeChange.x / size.width) * 60f
                                    gestureValue = deltaSeconds
                                    val dur = uiState.duration.coerceAtLeast(0L)
                                    val target = (seekStartPos + (deltaSeconds * 1000f).toLong())
                                        .coerceIn(0L, if (dur > 0) dur else Long.MAX_VALUE)
                                    // Live scrub: the view model keeps one seek in flight and always
                                    // jumps to the newest finger position, so frames follow smoothly.
                                    viewModel.scrubTo(target)
                                    gestureSubText = "${formatTime(target)} / ${formatTime(dur)}"
                                }
                                GestureType.SUBTITLE -> {
                                    // Kept on screen: a subtitle dragged out of sight looks like no subtitles at all.
                                    val preset = uiState.subtitlePositionPreset.offsetDp
                                    val shift = visibleSubtitleShift(preset + uiState.subtitleOffset, size.height)
                                    viewModel.setSubtitleOffset(visibleSubtitleShift(shift + delta.y, size.height) - preset)
                                }
                                else -> {}
                            }
                        }
                    }
                    } finally {
                        // Always released, even if the gesture is cancelled, so the controls can never stay stuck on.
                        controlsTouched = false
                        lastTouchReleaseMs = System.currentTimeMillis()
                    }
                }
            }
            .pointerInput(uiState.isLocked, xrayOpen) {
                detectTapGestures(
                    // Hold to fast-forward: speed up while the finger stays down, restore on release.
                    onPress = {
                        tryAwaitRelease()
                        if (isFastForwarding) {
                            isFastForwarding = false
                            viewModel.setPlaybackSpeed(speedBeforeHold)
                        }
                    },
                    onLongPress = {
                        if (!uiState.isLocked && playerOptions.holdToSpeedEnabled) {
                            speedBeforeHold = uiState.playbackSpeed
                            isFastForwarding = true
                            viewModel.setPlaybackSpeed(playerOptions.holdSpeed)
                        }
                    },
                    onTap = { if (xrayOpen) xrayOpen = false else controlsVisible = !controlsVisible },
                    // No double-tap handler while Scenes & Cast is open (or locked): otherwise every tap, such as the
                    // one that closes the panel, waits ~300 ms to see whether a second tap follows.
                    onDoubleTap = if (uiState.isLocked || xrayOpen) null else ({ offset: Offset ->
                        val isCenter = offset.x > size.width / 3 && offset.x < size.width * 2 / 3
                        if (isCenter) {
                            if (playerOptions.doubleTapPlayPause) viewModel.togglePlayPause()
                        } else {
                            val isLeft = offset.x < size.width / 2
                            val delta = if (isLeft) -playerOptions.doubleTapSeekMs else playerOptions.doubleTapSeekMs
                            viewModel.seekTo(viewModel.positionFlow.value + delta)
                            doubleTapRipplePos = offset
                            doubleTapRippleText = if (isLeft) "-${playerOptions.doubleTapSeekSeconds}s" else "+${playerOptions.doubleTapSeekSeconds}s"
                        }
                    })
                )
            }
            .pointerInput(uiState.isLocked) {
                if (uiState.isLocked || !playerOptions.gestureZoom) return@pointerInput
                // Custom pinch handler: reacts on the very first pixel of movement
                // (detectTransformGestures waits for touch-slop, which felt laggy).
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.count { it.pressed } >= 2) {
                            val zoom = event.calculateZoom()
                            if (zoom != 1f) {
                                zoomScale = (zoomScale * zoom).coerceIn(1f, 4f)
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
    ) {
        // Player View
        var playerViewRef by remember { mutableStateOf<PlayerView?>(null) }

        // HDR window colour mode (API 26+): without it the system can leave the window in SDR and clip an HDR video.
        // It is set while an HDR / Dolby Vision video plays and put back when the video is not HDR or the player closes.
        val hdrWindow = uiState.isHdr || uiState.hdrInfo.isHdr
        DisposableEffect(hdrWindow) {
            val w = activity?.window
            val previous = w?.colorMode
            if (hdrWindow && w != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity?.resources?.configuration?.isScreenHdr == true) {
                w.colorMode = android.content.pm.ActivityInfo.COLOR_MODE_HDR
            }
            onDispose {
                if (w != null && previous != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && w.colorMode != previous) {
                    w.colorMode = previous
                }
            }
        }
        val latestAspect by rememberUpdatedState(uiState.aspectRatio)
        val latestOrientation by rememberUpdatedState(uiState.videoOrientation)

        // PlayerView resets its own frame ratio on every video-size change (new video,
        // rotation, format change). Re-apply ours right after it, on the same callback.
        DisposableEffect(playerViewRef) {
            val pv = playerViewRef
            val exo = viewModel.getPlayer()
            val listener = object : Player.Listener {
                override fun onVideoSizeChanged(videoSize: VideoSize) {
                    pv?.let { applyVideoAspect(it, latestAspect, videoSize, latestOrientation) }
                }
            }
            if (pv != null) exo?.addListener(listener)
            onDispose { exo?.removeListener(listener) }
        }

        // Rotate / flip / mirror on the TextureView (a SurfaceView cannot be transformed; the FPS Booster draws it in GL).
        // The matrix depends on the view's size, which changes with every aspect-ratio or rotation change, so it is
        // applied again after each layout.
        DisposableEffect(playerViewRef, uiState.videoOrientation) {
            val texture = playerViewRef?.videoSurfaceView as? TextureView
            val current = uiState.videoOrientation
            val applyTransform = { v: TextureView ->
                val matrix = android.graphics.Matrix()
                if (v.width > 0 && v.height > 0) {
                    matrix.setValues(current.textureMatrixValues(v.width.toFloat(), v.height.toFloat()))
                }
                v.setTransform(matrix)
            }
            val layoutListener = android.view.View.OnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                (v as? TextureView)?.let(applyTransform)
            }
            if (texture != null) {
                texture.addOnLayoutChangeListener(layoutListener)
                applyTransform(texture)
            }
            onDispose { texture?.removeOnLayoutChangeListener(layoutListener) }
        }

        // Colour grading is applied as a ColorMatrix filter on a TextureView layer (instant, works
        // while playing AND paused, independent of the codec/effect pipeline). A SurfaceView cannot
        // be colour-filtered, so we only use the TextureView variant while grading is in use or the
        // Color Grading sheet is open; otherwise the normal (best quality) SurfaceView is kept.
        val gradingActive = uiState.colorBrightness != 0f ||
            uiState.colorContrast != 1f ||
            uiState.colorSaturation != 1f ||
            uiState.colorHue != 0f ||
            uiState.colorTemperature != 0f
        // FPS Booster: the video is drawn by FpsBoosterSurfaceView (optical flow) or MotionBoostSurfaceView
        // (classic engine). Both do the colour grading themselves, so the TextureView path is not used.
        // HDR streams are excluded by the planner (no tone mapping in the interpolation pipeline).
        val boostPlan = uiState.fpsBoosterPlan
        val boostActive = boostPlan.active
        val boostEngine = boostPlan.engine
        val aiFusionOn = BoosterRecommender.aiFusionEnabled(uiState.fpsBooster, boostPlan)
        // Rotate / flip / mirror also needs the TextureView: a SurfaceView cannot be transformed. (With the FPS Booster
        // the GL renderer does it itself.)
        val orientation = uiState.videoOrientation
        // The night filter multiplies the picture, which a SurfaceView cannot take, so it needs the TextureView too.
        // HDR / Dolby Vision video always stays on the SurfaceView: a TextureView converts HDR to SDR (Android docs), so
        // grading, rotate/flip and the night filter wait until the next non-HDR video.
        val hdrVideo = uiState.isHdr || uiState.hdrInfo.isHdr
        val useTextureSurface = !boostActive && !hdrVideo &&
            (gradingActive || sheetType == PlayerSheetType.COLOR || !orientation.isIdentity || nightFilterActive)

        key(useTextureSurface, boostActive, boostEngine, uiState.playerGeneration) {
        AndroidView(
            factory = { ctx ->
                val pv = when {
                    boostActive -> android.view.LayoutInflater.from(ctx)
                        .inflate(com.beatraxus.app.R.layout.player_view_none, null) as PlayerView
                    useTextureSurface -> android.view.LayoutInflater.from(ctx)
                        .inflate(com.beatraxus.app.R.layout.player_view_texture, null) as PlayerView
                    else -> PlayerView(ctx)
                }
                pv.apply {
                    player = viewModel.getPlayer()
                    useController = false
                    setBackgroundColor(android.graphics.Color.BLACK)
                    if (boostActive) {
                        // Same spot PlayerView uses for its own surface: under the subtitle layer.
                        val frame = findViewById<AspectRatioFrameLayout>(androidx.media3.ui.R.id.exo_content_frame)
                        val boostView: android.view.View = if (boostEngine == BoosterEngine.OPTICAL_FLOW) {
                            FpsBoosterSurfaceView(ctx).apply {
                                this.player = viewModel.getPlayer()
                                listener = object : FpsBoosterSurfaceView.Listener {
                                    override fun onStats(stats: BoosterStats) = viewModel.updateFpsBoosterStats(stats)
                                    override fun onFallback(reason: FallbackReason, detail: String?) {
                                        viewModel.onFpsBoosterFallback(reason)
                                        android.widget.Toast.makeText(ctx, reason.message, android.widget.Toast.LENGTH_LONG).show()
                                    }
                                }
                                configure(boostPlan, uiState.fpsBooster)
                                setAiFusion(aiFusionOn)
                            }
                        } else {
                            MotionBoostSurfaceView(ctx).apply {
                                this.player = viewModel.getPlayer()
                                onStats = { src, out ->
                                    viewModel.updateFpsBoosterStats(
                                        BoosterStats(
                                            running = true, engine = BoosterEngine.CLASSIC, sourceFps = src,
                                            targetFps = boostPlan.targetFps, renderedFps = out
                                        )
                                    )
                                }
                                onError = { _ ->
                                    viewModel.onFpsBoosterFallback(FallbackReason.GPU_ERROR)
                                    android.widget.Toast.makeText(ctx, FallbackReason.GPU_ERROR.message, android.widget.Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                        frame?.addView(
                            boostView,
                            0,
                            android.widget.FrameLayout.LayoutParams(
                                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                                android.view.ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        )
                        tag = boostView
                    } else {
                        videoSurfaceView?.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                            v.post { viewModel.setVideoViewSize(v.width, v.height) }
                        }
                    }
                    playerViewRef = this
                }
            },
            onRelease = { it.player = null },
            update = { view ->
                when (val boostView = view.tag) {
                    is FpsBoosterSurfaceView -> boostView.apply {
                        configure(boostPlan, uiState.fpsBooster)
                        setAiFusion(aiFusionOn)
                        setDeinterlace(uiState.deinterlaceMode)
                        setColorGrade(uiState.colorBrightness, uiState.colorContrast, uiState.colorSaturation)
                        setColorTune(uiState.colorHue, uiState.colorTemperature)
                        setOrientation(orientation)
                    }
                    is MotionBoostSurfaceView -> boostView.apply {
                        setDeinterlace(uiState.deinterlaceMode)
                        setTargetFps(boostPlan.targetFps)
                        setExtreme(boostPlan.quality == BoosterQuality.PERFORMANCE)
                        setColorGrade(uiState.colorBrightness, uiState.colorContrast, uiState.colorSaturation)
                        setColorTune(uiState.colorHue, uiState.colorTemperature)
                        setOrientation(orientation)
                    }
                }
                // Apply brightness / contrast / saturation to the video layer.
                (view.videoSurfaceView as? TextureView)?.setLayerPaint(
                    if (gradingActive) {
                        android.graphics.Paint().apply {
                            colorFilter = android.graphics.ColorMatrixColorFilter(
                                buildColorGradeMatrix(
                                    uiState.colorBrightness,
                                    uiState.colorContrast,
                                    uiState.colorSaturation,
                                    uiState.colorHue,
                                    uiState.colorTemperature
                                )
                            )
                        }
                    } else null
                )

                // NOTE: no player.videoScalingMode changes here. Codec scaling only applies to
                // the NEXT rendered frame, so while paused the new mode appeared "late".
                // The frame layout (resizeMode + aspect ratio) is applied instantly instead.
                applyVideoAspect(view, uiState.aspectRatio, uiState.videoSize, orientation)
                
                // Update Subtitle Styles
                val bgColorWithOpacity = if (uiState.subtitleBackgroundOpacity > 0f) {
                    val alphaByte = (uiState.subtitleBackgroundOpacity * 255).toInt().coerceIn(0, 255)
                    val baseColor = if (uiState.subtitleBackgroundColor == android.graphics.Color.TRANSPARENT) android.graphics.Color.BLACK else uiState.subtitleBackgroundColor
                    android.graphics.Color.argb(alphaByte, android.graphics.Color.red(baseColor), android.graphics.Color.green(baseColor), android.graphics.Color.blue(baseColor))
                } else {
                    uiState.subtitleBackgroundColor
                }

                val baseTypeface = customSubtitleTypeface ?: Typeface.DEFAULT
                val typeface = if (uiState.subtitleBold) Typeface.create(baseTypeface, Typeface.BOLD) else baseTypeface

                @Suppress("WrongConstant")
                val captionStyle = CaptionStyleCompat(
                    uiState.subtitleTextColor,
                    bgColorWithOpacity,
                    uiState.subtitleWindowColor,
                    uiState.subtitleEdgeType,
                    uiState.subtitleOutlineColor,
                    typeface
                )
                view.subtitleView?.setApplyEmbeddedStyles(false)
                view.subtitleView?.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, uiState.subtitleSize)
                view.subtitleView?.setStyle(captionStyle)
                view.subtitleView?.alpha = uiState.subtitleAlpha
                
                // Vertical offset + position preset for subtitles
                val basePresetOffset = uiState.subtitlePositionPreset.offsetDp
                // Limited here too, for a position saved by an earlier version that is off the screen.
                val screenHeight = view.resources.displayMetrics.heightPixels
                view.subtitleView?.translationY =
                    visibleSubtitleShift(basePresetOffset + uiState.subtitleOffset, screenHeight)
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = zoomScale
                    scaleY = zoomScale
                }
                .then(
                    // Never blur / re-saturate the video while the Color Grading or Rotate & Flip sheet is open:
                    // the user must see the REAL picture to judge the change.
                    if (sheetType != PlayerSheetType.NONE &&
                        sheetType != PlayerSheetType.COLOR &&
                        sheetType != PlayerSheetType.ORIENTATION &&
                        sheetType != PlayerSheetType.DEINTERLACE &&
                        sheetType != PlayerSheetType.UPSCALER &&
                        sheetType != PlayerSheetType.NIGHT_FILTER &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    ) {
                        Modifier.graphicsLayer {
                            renderEffect = RenderEffectHelper.createBlurAndSaturationEffect(20f, 1.1f)
                        }
                    } else {
                        Modifier
                    }
                )
        )
        } // key(useTextureSurface)

        OverlaySubtitleEffect(playerViewRef, viewModel)

        // Dual subtitles (video feature 22): the second subtitle, drawn over the video in step with the player position.
        SecondarySubtitleOverlay(
            subtitleViewModel = subtitleViewModel,
            positionProvider = { viewModel.getPlayer()?.currentPosition ?: 0L },
            primarySizeSp = uiState.subtitleSize,
            primaryTranslationY = visibleSubtitleShift(
                uiState.subtitlePositionPreset.offsetDp + uiState.subtitleOffset,
                context.resources.displayMetrics.heightPixels
            ),
            primaryBold = uiState.subtitleBold,
            typeface = customSubtitleTypeface
        )

        // Feature 26: the picture is on the TV; this screen is the remote control.
        uiState.castDeviceName?.let { deviceName ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgTone(0xFF0B0B0F)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Rounded.CastConnected, null, tint = VpAmberSoft, modifier = Modifier.size(56.dp))
                Spacer(Modifier.height(12.dp))
                Text(
                    "Casting to $deviceName",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Play, pause and seek from here. Tap the cast icon to stop.",
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 13.sp
                )
            }
        }

        // Ripple Animation Layer
        doubleTapRipplePos?.let { pos ->
            DoubleTapRipple(pos, doubleTapRippleText)
        }

        // Gesture Overlays: all indicators sit near the top, clear of the middle of the picture. They share one column, so
        // two of them (hold-for-2X speed with a volume or brightness swipe, say) stack instead of drawing on top of each other.
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 72.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AnimatedVisibility(
                    visible = showGestureOverlay,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    GestureOverlay(type = gestureType, value = gestureValue, subText = gestureSubText)
                }

                // Aspect Ratio Overlay
                uiState.aspectRatioMessage?.let { message ->
                    VpIndicatorPill {
                        VpIndicatorIcon(Icons.Rounded.AspectRatio)
                        VpIndicatorText(message)
                    }
                }

                AnimatedVisibility(
                    visible = isFastForwarding,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    VpIndicatorPill {
                        VpIndicatorIcon(Icons.Rounded.FastForward)
                        VpIndicatorText("${VideoPlayerPrefs.formatSpeed(playerOptions.holdSpeed)}X Speed")
                    }
                }
            }
        }

        // UI Layer
        AnimatedVisibility(
            visible = (controlsVisible || showChapterStrip || xrayOpen) && sheetType == PlayerSheetType.NONE && !isInPiP,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val landscape = maxWidth > maxHeight
                val panelWidth = xrayPanelWidth(maxWidth)
                val panelHeight = xrayPanelHeight(maxHeight)
                val panelOpen = xrayOpen && !uiState.isLocked
                // The panel slides in from the left (bottom in portrait) and back out, like the right-hand option sheets;
                // the controls glide into the space it leaves instead of jumping.
                androidx.compose.animation.AnimatedVisibility(
                    visible = panelOpen,
                    enter = (if (landscape) slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) { -it }
                        else slideInVertically(tween(300, easing = FastOutSlowInEasing)) { it }) + fadeIn(tween(300)),
                    // Dismiss toward the left in landscape; slide down naturally in portrait.
                    exit = (if (landscape) {
                        slideOutHorizontally(
                            targetOffsetX = { fullWidth -> -fullWidth },
                            animationSpec = tween(250, easing = FastOutSlowInEasing)
                        )
                    } else {
                        slideOutVertically(
                            targetOffsetY = { fullHeight -> fullHeight },
                            animationSpec = tween(250, easing = FastOutSlowInEasing)
                        )
                    }) + fadeOut(tween(250)),
                    modifier = if (landscape) Modifier.align(Alignment.CenterStart) else Modifier.align(Alignment.BottomCenter)
                ) {
                    CinematicSceneNavigatorPanel(
                        uiState = uiState,
                        positionFlow = viewModel.positionFlow,
                        landscape = landscape,
                        onSeek = { viewModel.seekTo(it) },
                        onRetry = { viewModel.retrySceneIntelligence() },
                        onChooseTitle = { viewModel.chooseSceneCastCandidate(it) },
                        onSearchAgain = { viewModel.searchSceneCastAgain() },
                        loadPerson = { name, id -> viewModel.loadPersonDetails(name, id) },
                        modifier = if (landscape) {
                            Modifier.width(panelWidth + SheetFadeSize).fillMaxHeight()
                        } else {
                            Modifier.fillMaxWidth().height(panelHeight + SheetFadeSize)
                        }
                    )
                }
                // The controls fade out/in with the layer like the other option sheets while Scenes & Cast is open.
                androidx.compose.animation.AnimatedVisibility(
                    visible = !xrayOpen,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.fillMaxSize()
                ) {
                Box(modifier = Modifier.fillMaxSize()) {
                if (!uiState.isLocked) {
                    if (showChapterStrip) {
                        ChapterThumbnailStrip(
                            chapters = uiState.chapters,
                            onChapterClick = { 
                                viewModel.seekTo(it.timestampMs)
                                showChapterStrip = false
                            },
                            onDismiss = { showChapterStrip = false },
                            positionFlow = viewModel.positionFlow,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = vpBottomStackClearance())
                        )
                    }

                    // Top Bar
                    if (!xrayOpen) PlayerTopBar(
                        title = (if (uiState.currentVideo?.source == com.beatraxus.app.model.VideoSource.LIVE_TV) "\u25CF LIVE  " else "") +
                            (uiState.currentVideo?.title ?: ""),
                        isHdr = uiState.isHdr || uiState.hdrInfo.isHdr,
                        hdrLabel = uiState.hdrInfo.badge ?: "HDR",
                        sleepTimerRemainingMs = uiState.sleepTimerRemainingMs,
                        decoderLabel = uiState.videoDecoderMode.label,
                        onInfoClick = { sheetType = PlayerSheetType.INFO },
                        onBack = onBack,
                        onDecoderClick = {
                            val mode = viewModel.cycleVideoDecoderMode()
                            val note = if (uiState.routeAudioToEngine) " (applies next start)" else ""
                            android.widget.Toast.makeText(
                                context,
                                "Decoder: ${mode.label} - ${mode.description}$note",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        },
                        onAudioClick = { sheetType = PlayerSheetType.AUDIO },
                        onSubtitleClick = { sheetType = PlayerSheetType.SUBTITLE },
                        queueSize = viewModel.queue.size,
                        onQueueClick = { sheetType = PlayerSheetType.QUEUE },
                        showCast = CastManager.isConnected || CastManager.availableDevices.isNotEmpty(),
                        castDeviceName = uiState.castDeviceName,
                        onPiPClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                activity?.enterPictureInPictureMode(android.app.PictureInPictureParams.Builder().build())
                            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                                activity?.enterPictureInPictureMode()
                            }
                        },
                        onSnapshotClick = {
                            val pv = playerViewRef
                            val video = uiState.currentVideo
                            val position = viewModel.getPlayer()?.currentPosition ?: 0L
                            val videoHeight = uiState.videoSize.height
                            scope.launch {
                                // On the TextureView path the picture is copied from the window: clear the controls first.
                                val hideControls = com.beatraxus.app.util.VideoSnapshot.needsClearScreen(pv)
                                if (hideControls) {
                                    controlsVisible = false
                                    delay(400)
                                }
                                val result = com.beatraxus.app.util.VideoSnapshot.captureAndSave(
                                    context, pv, video?.title, position, videoHeight
                                )
                                if (hideControls) controlsVisible = true
                                val text = when (result) {
                                    is com.beatraxus.app.util.VideoSnapshot.Result.Saved ->
                                        "Screenshot saved to Gallery (Pictures/${com.beatraxus.app.model.VideoSnapshotSpec.ALBUM})"
                                    is com.beatraxus.app.util.VideoSnapshot.Result.Failed -> result.reason
                                }
                                android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .onSizeChanged { topBarHeightPx = it.height }
                    )

                    if (!xrayOpen && uiState.currentVideo?.source != com.beatraxus.app.model.VideoSource.LIVE_TV) {
                        ScenesAndCastChip(
                            onClick = {
                                openXRay()
                            },
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(
                                    start = 14.dp,
                                    top = (with(LocalDensity.current) { topBarHeightPx.toDp() } - 16.dp).coerceAtLeast(0.dp)
                                )
                        )
                    }

                    // Center transport controls, centred between the top bar and the seek bar.
                    val density = LocalDensity.current
                    val topInset = if (xrayOpen) 0.dp else with(density) { topBarHeightPx.toDp() } - VP_TOP_BAR_BOTTOM_PAD
                    val bottomInset = with(density) { bottomBarHeightPx.toDp() } - VP_BOTTOM_BAR_TOP_PAD
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(
                                top = topInset.coerceAtLeast(0.dp),
                                bottom = bottomInset.coerceAtLeast(0.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        PlayerCenterControls(
                            uiState = uiState,
                            onTogglePlayPause = { viewModel.togglePlayPause() },
                            onPlayNext = { viewModel.playNext() },
                            onPlayPrevious = { viewModel.playPrevious() },
                            onStepFrame = { viewModel.stepFrame(it) },
                            onSeekBy = { forward ->
                                val step = playerOptions.doubleTapSeekMs
                                viewModel.seekTo(viewModel.positionFlow.value + if (forward) step else -step)
                            }
                        )
                    }

                    // Bottom Bar: seek bar, then lock | aspect ratio (tool icons are under the title)
                    PlayerBottomBar(
                        uiState = uiState,
                        positionFlow = viewModel.positionFlow,
                        onSeek = { viewModel.endScrub(it) },
                        onLock = { viewModel.toggleLock() },
                        onTimeClick = { viewModel.toggleTimeDisplay() },
                        onAspectRatioClick = {
                            viewModel.setAspectRatio(uiState.aspectRatio.next())
                        },
                        onScrubbing = {
                            viewModel.updateScrubbingPreview(it)
                            if (it != null) viewModel.scrubTo(it)
                        },
                        onLongPress = { showChapterStrip = true },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .onSizeChanged { bottomBarHeightPx = it.height },
                        showTools = !xrayOpen,
                        toolsContent = {
                            VpToolPanel(
                                uiState = uiState,
                                onSpeedClick = { sheetType = PlayerSheetType.SPEED },
                                onMotionBoostClick = { sheetType = PlayerSheetType.MOTION_BOOST },
                                onAudioDelayClick = { sheetType = PlayerSheetType.AUDIO_DELAY },
                                onEqClick = { sheetType = PlayerSheetType.EQUALIZER },
                                onToggleBoost = { viewModel.toggleVolumeBoost() },
                                onHeadphonesClick = { viewModel.toggleBackgroundPlay() },
                                onSurroundClick = { sheetType = PlayerSheetType.SURROUND },
                                onOrientationClick = { sheetType = PlayerSheetType.ORIENTATION },
                                onDeinterlaceClick = { sheetType = PlayerSheetType.DEINTERLACE },
                                onUpscalerClick = { sheetType = PlayerSheetType.UPSCALER },
                                onNightFilterClick = { sheetType = PlayerSheetType.NIGHT_FILTER },
                                onColorClick = { sheetType = PlayerSheetType.COLOR },
                                onAbRepeatClick = { viewModel.toggleAbRepeat() },
                                onLoopClick = { viewModel.toggleLoop() },
                                onSleepTimerClick = { sheetType = PlayerSheetType.SLEEP_TIMER }
                            )
                        }
                    )

                } else {
                    // Lock Icon only
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(24.dp)
                    ) {
                        VpGlassButton(
                            onClick = { viewModel.toggleLock() },
                            size = 60.dp,
                            active = true
                        ) {
                            Icon(Icons.Rounded.Lock, null, tint = VpAmberSoft, modifier = Modifier.size(30.dp))
                        }
                    }
                }
                }
                }
            }
        }
    }

    // Skip Intro. Outside the controls layer on purpose: it must show while the controls are hidden.
    Box(modifier = Modifier.fillMaxSize()) {
        val segment = uiState.activeSkipSegment
        AnimatedVisibility(
            visible = segment != null && !uiState.isLocked && !isInPiP && !xrayOpen && !showChapterStrip &&
                sheetType == PlayerSheetType.NONE,
            enter = fadeIn() + expandHorizontally(expandFrom = Alignment.End),
            exit = fadeOut() + shrinkHorizontally(shrinkTowards = Alignment.End),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = if (controlsVisible) vpBottomStackClearance() else 36.dp, end = 28.dp)
        ) {
            // Keeps the text while the button animates out, after the segment has become null.
            var label by remember { mutableStateOf("Skip Intro") }
            if (segment != null) label = segment.label
            val shape = RoundedCornerShape(12.dp)
            Row(
                modifier = Modifier
                    .clip(shape)
                    .background(Color(0xE6FFFFFF))
                    .clickable(role = Role.Button) { viewModel.skipIntro() }
                    .padding(start = 20.dp, end = 14.dp, top = 11.dp, bottom = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, color = Color(0xFF101014), fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Spacer(Modifier.width(8.dp))
                Icon(Icons.Rounded.SkipNext, null, tint = Color(0xFF101014), modifier = Modifier.size(20.dp))
            }
        }
    }

    AnimatedVisibility(
        visible = sheetType != PlayerSheetType.NONE,
        enter = fadeIn(animationSpec = tween(250)),
        exit = fadeOut(animationSpec = tween(200))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(100f)
        ) {
            // Full-screen dimming scrim background
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // no dim for Color Grading / Rotate & Flip, so the true picture stays visible
                    .background(Color.Black.copy(alpha = if (sheetType == PlayerSheetType.COLOR || sheetType == PlayerSheetType.ORIENTATION || sheetType == PlayerSheetType.DEINTERLACE || sheetType == PlayerSheetType.UPSCALER || sheetType == PlayerSheetType.NIGHT_FILTER) 0f else 0.20f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        sheetType = PlayerSheetType.NONE
                    }
            )

            // Right-side glass panel
            AnimatedVisibility(
                visible = sheetType != PlayerSheetType.NONE,
                enter = slideInHorizontally(
                    initialOffsetX = { fullWidth -> fullWidth },
                    animationSpec = tween(300, easing = FastOutSlowInEasing)
                ) + fadeIn(animationSpec = tween(300)),
                exit = slideOutHorizontally(
                    targetOffsetX = { fullWidth -> fullWidth },
                    animationSpec = tween(250, easing = FastOutSlowInEasing)
                ) + fadeOut(animationSpec = tween(250)),
                modifier = Modifier.align(Alignment.CenterEnd)
            ) {
                val sheetConfig = androidx.compose.ui.platform.LocalConfiguration.current
                val sheetMaxWidth = com.beatraxus.app.util.AdaptiveLayout
                    .sheetMaxWidthDp(sheetConfig.smallestScreenWidthDp).dp
                // On a narrow (portrait) screen the fade gives way, so the sheet itself keeps its width.
                val sheetFade = (sheetConfig.screenWidthDp.dp - sheetMaxWidth).coerceIn(24.dp, SheetFadeSize)
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .widthIn(min = 260.dp + sheetFade, max = sheetMaxWidth + sheetFade)
                        .optionSheetBackground(SheetFadeEdge.Start, fadeSize = sheetFade)
                        // Before the clickable: a tap on the faded edge falls through to the scrim and closes the sheet.
                        .padding(start = sheetFade)
                        // Side insets only: top and bottom insets are padding inside the scrolling content (see
                        // VideoSettingsSheetContent), so the content slides all the way to the screen edge.
                        .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal))
                        .clickable(enabled = false) {}
                ) {
                    VideoSettingsSheetContent(
                        uiState = uiState,
                        sheetType = sheetType,
                        onSpeedSelect = { viewModel.setPlaybackSpeed(it); sheetType = PlayerSheetType.NONE },
                        onAspectRatioSelect = { viewModel.setAspectRatio(it); sheetType = PlayerSheetType.NONE },
                        onAudioTrackSelect = { viewModel.selectAudioTrack(it); sheetType = PlayerSheetType.NONE },
                        onSubtitleTrackSelect = { viewModel.selectSubtitleTrack(it); sheetType = PlayerSheetType.NONE },
                        viewModel = viewModel,
                        subtitleViewModel = subtitleViewModel,
                        onClose = { sheetType = PlayerSheetType.NONE }
                    )
                }
            }
        }

        // Night filter (feature 17): last child, so it tints the picture, the controls and the sheets alike.
        // It has no pointer handlers, so every touch still reaches the player underneath.
        if (nightFilterActive) {
            if (boostActive) {
                // FPS Booster draws on its own GL surface, which cannot be multiplied: keep the flat veil there.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(uiState.nightFilter.overlayArgb))
                )
            } else {
                // Multiply, not a see-through tint: blue is cut, black stays black, white turns warm (no yellow haze).
                val multiplyColor = Color(uiState.nightFilter.multiplyArgb)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind { drawRect(color = multiplyColor, blendMode = BlendMode.Modulate) }
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
//  Video player UI  —  "Amber Glass" look
//  UI only: every callback, state read and gesture is unchanged.
// ─────────────────────────────────────────────────────────────────────────────
private const val PREF_PLAYER_BRIGHTNESS = "video_player_brightness"

/** Remembers the brightness the viewer set with the swipe gesture (only when the window has its own value). */
private fun savePlayerBrightness(context: android.content.Context, window: android.view.Window?) {
    val brightness = window?.attributes?.screenBrightness ?: return
    if (brightness >= 0f) {
        VideoPlayerPrefs.prefs(context).edit().putFloat(PREF_PLAYER_BRIGHTNESS, brightness).apply()
    }
}

/** Puts the remembered player brightness on the window; does nothing if the viewer never changed it. */
private fun applySavedPlayerBrightness(context: android.content.Context, window: android.view.Window?) {
    if (window == null) return
    val saved = VideoPlayerPrefs.prefs(context).getFloat(PREF_PLAYER_BRIGHTNESS, -1f)
    if (saved < 0f) return
    val params = window.attributes
    params.screenBrightness = saved.coerceIn(0.01f, 1f)
    window.attributes = params
}

private val VpAmber: Color get() = themeAccentOr(Color(0xFFFF8F00))
private val VpAmberSoft: Color get() = themeAccentSoftOr(Color(0xFFFFB347))

/** Round frosted-glass button. [active] lights it up with an amber rim. */
@Composable
private fun VpGlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    active: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "vpGlassScale"
    )
    val fill = if (active) {
        Brush.verticalGradient(listOf(VpAmber.copy(alpha = 0.34f), VpAmber.copy(alpha = 0.14f)))
    } else {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.06f)))
    }
    val rim = if (active) {
        Brush.verticalGradient(listOf(VpAmberSoft.copy(alpha = 0.95f), VpAmber.copy(alpha = 0.30f)))
    } else {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.06f)))
    }
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(fill)
            .border(1.dp, rim, CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center,
        content = content
    )
}

/** One labelled tool of the bottom panel: icon (or a short text glyph such as "A-B") over a small caption. */
private class VpToolItem(
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector?,
    val active: Boolean,
    val description: String,
    val glyph: String? = null,
    val onClick: () -> Unit
)

@Composable
private fun VpPanelTool(item: VpToolItem, width: Dp) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "vpToolScale"
    )
    val activeAmount by animateFloatAsState(
        targetValue = if (item.active) 1f else 0f,
        animationSpec = tween(220),
        label = "vpToolActive"
    )
    val tint = androidx.compose.ui.graphics.lerp(Color.White.copy(alpha = 0.92f), VpAmberSoft, activeAmount)
    Column(
        modifier = Modifier
            .width(width)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(14.dp))
            .background(VpAmber.copy(alpha = 0.16f * activeAmount))
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClickLabel = item.description,
                onClick = item.onClick
            )
            .padding(vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            if (item.glyph != null) {
                Text(item.glyph, color = tint, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
            } else if (item.icon != null) {
                Icon(item.icon, item.description, tint = tint, modifier = Modifier.size(21.dp))
            }
        }
        Text(
            item.label,
            color = tint.copy(alpha = 0.85f),
            fontSize = 9.sp,
            lineHeight = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * All player tools, always visible, in one glass panel under the seek bar: PLAYBACK | AUDIO | PICTURE.
 * The tools share the available width and the panel stays still. On a narrow screen (portrait) the three sections
 * are stacked, one row each; a row scrolls sideways only if its tools do not fit.
 */
@Composable
fun VpToolPanel(
    uiState: VideoPlayerUiState,
    onSpeedClick: () -> Unit,
    onMotionBoostClick: () -> Unit,
    onAudioDelayClick: () -> Unit,
    onEqClick: () -> Unit,
    onToggleBoost: () -> Unit,
    onHeadphonesClick: () -> Unit,
    onSurroundClick: () -> Unit,
    onOrientationClick: () -> Unit,
    onDeinterlaceClick: () -> Unit,
    onUpscalerClick: () -> Unit,
    onNightFilterClick: () -> Unit,
    onColorClick: () -> Unit,
    onAbRepeatClick: () -> Unit,
    onLoopClick: () -> Unit,
    onSleepTimerClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val abRepeatOn = uiState.isAbRepeatActive || uiState.abRepeatPointA != null
    val colorChanged = uiState.colorBrightness != 0f || uiState.colorContrast != 1f || uiState.colorSaturation != 1f ||
        uiState.colorGamma != 1f || uiState.colorHue != 0f || uiState.colorTemperature != 0f || uiState.colorSharpness != 0f
    val booster = uiState.fpsBoosterPlan

    val groups = listOf(
        "PLAYBACK" to listOf(
            VpToolItem("Loop", if (uiState.isLooping) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, uiState.isLooping, "Loop", onClick = onLoopClick),
            VpToolItem("A-B", null, abRepeatOn, "A-B repeat",
                glyph = if (uiState.abRepeatPointA != null && !uiState.isAbRepeatActive) "A-" else "AB", onClick = onAbRepeatClick),
            VpToolItem("Sleep", Icons.Rounded.Bedtime, uiState.sleepTimerMode != com.beatraxus.app.viewmodel.SleepTimerMode.OFF, "Sleep timer", onClick = onSleepTimerClick),
            VpToolItem("Speed", Icons.Rounded.Speed, uiState.playbackSpeed != 1.0f, "Playback speed", onClick = onSpeedClick),
            VpToolItem(if (booster.active) "${booster.targetFps} fps" else "Smooth", Icons.Rounded.FastForward, booster.active, "Motion boost", onClick = onMotionBoostClick)
        ),
        "AUDIO" to listOf(
            VpToolItem("Delay", Icons.Rounded.Schedule, uiState.audioDelayMs != 0, "Audio delay", onClick = onAudioDelayClick),
            VpToolItem("EQ", Icons.Rounded.Tune, uiState.isEqEnabled, "Equalizer", onClick = onEqClick),
            VpToolItem("Boost", if (uiState.isVolumeBoost) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeDown, uiState.isVolumeBoost, "Volume boost", onClick = onToggleBoost),
            VpToolItem("Bg play", Icons.Rounded.Headset, uiState.isBackgroundPlayEnabled, "Background play", onClick = onHeadphonesClick),
            VpToolItem("3D", Icons.Rounded.SurroundSound, uiState.surroundSimulatorEnabled, "Surround simulator", onClick = onSurroundClick)
        ),
        "PICTURE" to listOf(
            VpToolItem("Orient", Icons.Rounded.Flip, !uiState.videoOrientation.isIdentity, "Video orientation", onClick = onOrientationClick),
            VpToolItem("Deint.", Icons.Rounded.Deblur, uiState.deinterlaceMode.isOn, "Deinterlacing", onClick = onDeinterlaceClick),
            VpToolItem("Upscale", Icons.Rounded.AutoFixHigh, uiState.upscaleMode.isOn, "Video upscaler", onClick = onUpscalerClick),
            VpToolItem("Night", Icons.Rounded.Nightlight, uiState.nightFilter.mode != com.beatraxus.app.model.NightFilterMode.OFF, "Night filter", onClick = onNightFilterClick),
            VpToolItem("Color", Icons.Rounded.Palette, colorChanged, "Color adjustments", onClick = onColorClick)
        )
    )

    val shape = RoundedCornerShape(20.dp)
    BoxWithConstraints(
        modifier = modifier
            .clip(shape)
            .background(Color(0xB80C0C11))
            .border(1.dp, Color.White.copy(alpha = 0.08f), shape)
            .pointerInput(Unit) {
                // Taps between the tools must not reach the player (they would hide the controls).
                detectTapGestures { }
            }
    ) {
        val count = groups.sumOf { it.second.size }
        val dividersAndPadding = 30.dp
        val fitWidth = (maxWidth - dividersAndPadding) / count
        val panelWidth = maxWidth
        if (fitWidth >= 40.dp) {
            Row(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                groups.forEachIndexed { index, (title, tools) ->
                    if (index > 0) {
                        Box(
                            Modifier
                                .padding(horizontal = 4.dp)
                                .width(1.dp)
                                .height(46.dp)
                                .background(Color.White.copy(alpha = 0.16f))
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        VpToolSectionTitle(title)
                        Row { tools.forEach { VpPanelTool(it, fitWidth.coerceAtMost(62.dp)) } }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                groups.forEachIndexed { index, (title, tools) ->
                    if (index > 0) {
                        Box(
                            Modifier
                                .padding(vertical = 4.dp)
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(Color.White.copy(alpha = 0.16f))
                        )
                    }
                    VpToolSectionTitle(title)
                    val rowWidth = panelWidth - 12.dp
                    val toolWidth = (rowWidth / tools.size).coerceIn(44.dp, 72.dp)
                    // No scroll modifier at all when the tools fit, so there is no drag or stretch animation.
                    val scrolls = toolWidth * tools.size > rowWidth
                    Row(if (scrolls) Modifier.horizontalScroll(rememberScrollState()) else Modifier) {
                        tools.forEach { VpPanelTool(it, toolWidth) }
                    }
                }
            }
        }
    }
}

@Composable
private fun VpToolSectionTitle(title: String) {
    Text(
        title,
        color = VpAmberSoft,
        fontSize = 8.sp,
        lineHeight = 10.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.6.sp
    )
}

/** Shared look of every player indicator: a slim see-through capsule with an amber hairline. */
@Composable
private fun VpIndicatorPill(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .clip(shape)
            .background(Color.Black.copy(alpha = 0.60f))
            .border(1.dp, VpAmberSoft.copy(alpha = 0.35f), shape)
            .padding(start = 8.dp, end = 18.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

@Composable
private fun VpIndicatorIcon(icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Box(
        modifier = Modifier.size(32.dp).background(VpAmber.copy(alpha = 0.24f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, null, tint = VpAmberSoft, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun VpIndicatorText(text: String, color: Color = Color.White) {
    Text(text, color = color, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
}

@Composable
fun GestureOverlay(type: GestureType, value: Float, subText: String? = null, modifier: Modifier = Modifier) {
    val icon = when (type) {
        GestureType.BRIGHTNESS -> Icons.Rounded.WbSunny
        GestureType.VOLUME -> when {
            value <= 0 -> Icons.Rounded.VolumeOff
            value < 50 -> Icons.Rounded.VolumeDown
            else -> Icons.Rounded.VolumeUp
        }
        GestureType.SEEK -> if (value >= 0) Icons.Rounded.FastForward else Icons.Rounded.FastRewind
        GestureType.SUBTITLE -> Icons.Rounded.Subtitles
        // The touch/finger indicator is reserved for two-finger zoom adjustments.
        GestureType.ZOOM, GestureType.NONE -> Icons.Rounded.TouchApp
    }
    VpIndicatorPill(modifier) {
        VpIndicatorIcon(icon)
        when (type) {
            GestureType.BRIGHTNESS, GestureType.VOLUME -> {
                Box(
                    Modifier.width(120.dp).height(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f))
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth((value / 100f).coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .background(Brush.horizontalGradient(listOf(VpAmber, VpAmberSoft)))
                    )
                }
                VpIndicatorText("${value.toInt()}%")
            }
            GestureType.SEEK -> {
                VpIndicatorText("${if (value >= 0) "+" else ""}${value.toInt()}s")
                if (subText != null) VpIndicatorText(subText, VpAmberSoft)
            }
            GestureType.SUBTITLE -> VpIndicatorText("Move subtitles")
            else -> Unit
        }
    }
}

@Composable
fun DoubleTapRipple(offset: Offset, text: String) {
    val alpha = remember { Animatable(0.9f) }
    val scale = remember { Animatable(0.8f) }

    LaunchedEffect(offset) {
        alpha.snapTo(0.9f)
        scale.snapTo(0.8f)
        launch { alpha.animateTo(0f, animationSpec = tween(600)) }
        launch { scale.animateTo(1.2f, animationSpec = tween(600)) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .offset { IntOffset(offset.x.toInt() - 38.dp.roundToPx(), offset.y.toInt() - 38.dp.roundToPx()) }
                .size(76.dp)
                .graphicsLayer(scaleX = scale.value, scaleY = scale.value, alpha = alpha.value)
                .background(Color.Black.copy(alpha = 0.60f), CircleShape)
                .border(1.dp, VpAmberSoft.copy(alpha = 0.55f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(text, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
    }
}

/** Flat, background-less icon button (MX Player style). [active] tints the content and adds a soft amber disc. */
@Composable
private fun VpFlatButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    active: Boolean = false,
    /** Slot width; [Dp.Unspecified] lets it wrap its content (the codec pill). */
    width: Dp = size,
    content: @Composable BoxScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "vpFlatScale"
    )
    val activeAmount by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(200),
        label = "vpFlatActive"
    )
    Box(
        modifier = modifier
            .height(size)
            .then(if (width == Dp.Unspecified) Modifier else Modifier.width(width))
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(VpAmber.copy(alpha = 0.18f * activeAmount))
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center,
        content = content
    )
}

/** Space the bottom control stack needs, so floating items (Skip Intro, chapter strip) sit above it. */
private fun vpBottomStackClearance(): Dp = 138.dp

// Empty gradient padding inside the top / bottom bars, so the centring uses the visible icons / seek bar edges.
private val VP_TOP_BAR_BOTTOM_PAD = 24.dp
private val VP_BOTTOM_BAR_TOP_PAD = 28.dp

private val VP_EPISODE_REGEX = Regex("""^(.+?)[ ._\-\[(]+[Ss](\d{1,2})[ ._-]*[Ee](\d{1,3})(?!\d)(.*)$""")
private val VP_RELEASE_TAG_REGEX = Regex(
    """(?i)(^|\s)(2160p|1080p|720p|576p|480p|4k|uhd|web-?dl|web-?rip|web|blu-?ray|bdrip|brrip|hdrip|hdtv|x26[45]|h ?26[45]|hevc|nf|amzn|dsnp|hmax|atvp)(\s|$).*"""
)

/** "Harbor.Lights.S01E03.The.Night.Ferry.1080p.mkv" -> ("Harbor Lights", "S1 E3 · The Night Ferry"). */
private fun splitEpisodeTitle(raw: String): Pair<String, String?> {
    val match = VP_EPISODE_REGEX.find(raw) ?: return raw to null
    val (show, season, episode, rest) = match.destructured
    fun clean(text: String) = text.replace('.', ' ').replace('_', ' ').replace(Regex("\\s+"), " ").trim(' ', '-', '[', ']', '(', ')')
    val name = clean(show)
    if (name.isEmpty()) return raw to null
    val withoutExt = rest.replace(Regex("(?i)\\.(mkv|mp4|avi|webm|mov|m4v|ts)$"), "")
    val episodeName = clean(clean(withoutExt).replace(VP_RELEASE_TAG_REGEX, ""))
    val code = "S${season.toInt()} E${episode.toInt()}"
    return name to (if (episodeName.isEmpty()) code else "$code · $episodeName")
}

@Composable
fun PlayerTopBar(
    title: String,
    isHdr: Boolean,
    /** Text of the HDR badge: "HDR10", "HLG", "DV" or plain "HDR" while the format is not known yet. */
    hdrLabel: String = "HDR",
    sleepTimerRemainingMs: Long? = null,
    decoderLabel: String,
    onInfoClick: () -> Unit,
    onBack: () -> Unit,
    onDecoderClick: () -> Unit,
    onAudioClick: () -> Unit,
    onSubtitleClick: () -> Unit,
    onPiPClick: () -> Unit,
    onSnapshotClick: () -> Unit,
    /** Number of videos in the queue; the "Up next" button shows only for 2 or more. */
    queueSize: Int = 0,
    onQueueClick: () -> Unit = {},
    /** Feature 26: a Cast device is around (or connected), so the Cast button is shown. */
    showCast: Boolean = false,
    /** Feature 26: non-null while the video plays on that Cast device (lights the Cast button). */
    castDeviceName: String? = null,
    modifier: Modifier = Modifier
) {
    val (mainTitle, episodeLine) = remember(title) { splitEpisodeTitle(title) }

    @Composable
    fun TitleBlock(rowModifier: Modifier) {
        Column(modifier = rowModifier) {
            Text(
                text = mainTitle,
                color = Color.White,
                fontSize = 16.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (episodeLine != null) {
                Text(
                    text = episodeLine,
                    color = Color.White.copy(alpha = 0.68f),
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    @Composable
    fun Badges() {
        if (sleepTimerRemainingMs != null) {
            Row(
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(VpAmber.copy(alpha = 0.20f))
                    .border(1.dp, VpAmberSoft.copy(alpha = 0.55f), RoundedCornerShape(50))
                    .padding(horizontal = 9.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Timer, null, tint = VpAmberSoft, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(formatTime(sleepTimerRemainingMs), color = VpAmberSoft, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (isHdr) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xFFFFE082), Color(0xFFFFB300))))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(hdrLabel, color = Color.Black, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 0.8.sp)
            }
        }
    }

    @Composable
    fun Actions() {
        // Requested order: Info, Camera, Floating, Codec, Subtitles, Audio, Queue.
        // Slot widths follow each glyph's visible width, so the gaps between the icons look equal.
        VpFlatButton(onClick = onInfoClick) {
            Icon(Icons.Rounded.Info, "Video info", tint = Color.White, modifier = Modifier.size(23.dp))
        }
        VpFlatButton(onClick = onSnapshotClick) {
            Icon(Icons.Rounded.PhotoCamera, "Save a screenshot to the gallery", tint = Color.White, modifier = Modifier.size(22.dp))
        }
        VpFlatButton(onClick = onPiPClick) {
            Icon(Icons.Rounded.PictureInPictureAlt, "Picture in picture", tint = Color.White, modifier = Modifier.size(22.dp))
        }
        // Compact codec pill: as wide as its label (HW / HW+ / SW), so the text is never cut off.
        VpFlatButton(onClick = onDecoderClick, width = Dp.Unspecified) {
            Row(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.88f))
                    .padding(horizontal = 10.dp, vertical = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    Icons.Rounded.Memory,
                    contentDescription = null,
                    tint = Color.Black.copy(alpha = 0.78f),
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    decoderLabel,
                    color = Color.Black.copy(alpha = 0.78f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
        VpFlatButton(onClick = onSubtitleClick, width = 41.dp) {
            Icon(Icons.Rounded.ClosedCaption, "Subtitles", tint = Color.White, modifier = Modifier.size(23.dp))
        }
        VpFlatButton(onClick = onAudioClick, width = 36.dp) {
            Icon(Icons.Rounded.MusicNote, "Audio track", tint = Color.White, modifier = Modifier.size(23.dp))
        }
        if (queueSize > 1) {
            VpFlatButton(onClick = onQueueClick, width = 39.dp) {
                Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, "Up next", tint = Color.White, modifier = Modifier.size(23.dp))
            }
        }
        if (showCast) {
            // Keep Cast available after the requested controls.
            VpFlatButton(onClick = {}, active = castDeviceName != null) {
                CastButton(modifier = Modifier.fillMaxSize(), tint = Color.White)
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(Color.Black.copy(0.78f), Color.Black.copy(0.34f), Color.Transparent)
                )
            )
            .statusBarsPadding()
            .padding(start = 6.dp, end = 8.dp, top = 2.dp, bottom = 24.dp)
    ) {
        if (maxWidth >= 640.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                VpFlatButton(onClick = guardedBack(onBack)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.width(2.dp))
                TitleBlock(Modifier.weight(1f))
                Badges()
                Actions()
            }
        } else {
            // Portrait: title on its own row, the icons below it (scrollable if they still do not fit).
            Column {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    VpFlatButton(onClick = guardedBack(onBack)) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White, modifier = Modifier.size(24.dp))
                    }
                    Spacer(Modifier.width(2.dp))
                    TitleBlock(Modifier.weight(1f))
                    Badges()
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.End)
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically
                ) { Actions() }
            }
        }
    }
}

/** The "Scenes & Cast" pill under the back button. */
@Composable
fun ScenesAndCastChip(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(Color(0xA6101015))
            .border(1.dp, Color.White.copy(alpha = 0.08f), shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.RecentActors, null, tint = Color.White, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(10.dp))
        Text("Scenes & Cast", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/**
 * Transport controls in the middle of the picture: previous, seek back, play/pause, seek forward, next.
 * The frame-step buttons still appear only while paused.
 */
@Composable
fun PlayerCenterControls(
    uiState: VideoPlayerUiState,
    onTogglePlayPause: () -> Unit,
    onPlayNext: () -> Unit,
    onPlayPrevious: () -> Unit,
    onStepFrame: (Boolean) -> Unit,
    onSeekBy: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val gap = (maxWidth / 22).coerceIn(4.dp, 34.dp)
        // Frame-step buttons only for a real pause: not while seeking, scrubbing or buffering (isPlaying is
        // also false then).
        val showFrameStep = !uiState.isPlaying &&
            uiState.playbackState == androidx.media3.common.Player.STATE_READY &&
            uiState.scrubbingTimeMs == null
        // The gaps are NOT Arrangement.spacedBy: it keeps a gap next to a hidden (zero-width) frame-step button, which left an
        // empty slot and shifted the row. Each gap is a Spacer, and the frame-step buttons carry their own gap inside their
        // AnimatedVisibility, so the row is evenly spaced and centred with the buttons shown or hidden, and animates smoothly.
        val stepEnter = fadeIn(tween(240)) + expandHorizontally(tween(280), expandFrom = Alignment.CenterHorizontally)
        val stepExit = fadeOut(tween(180)) + shrinkHorizontally(tween(240), shrinkTowards = Alignment.CenterHorizontally)
        Row(verticalAlignment = Alignment.CenterVertically) {
            VpFlatButton(onClick = onPlayPrevious, size = 48.dp) {
                Icon(Icons.Rounded.SkipPrevious, "Previous", tint = Color.White, modifier = Modifier.size(32.dp))
            }
            Spacer(Modifier.width(gap))
            VpFlatButton(onClick = { onSeekBy(false) }, size = 48.dp) {
                Icon(Icons.Rounded.Replay, "Seek back", tint = Color.White, modifier = Modifier.size(34.dp))
            }
            Spacer(Modifier.width(gap))

            AnimatedVisibility(visible = showFrameStep, enter = stepEnter, exit = stepExit) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    VpGlassButton(onClick = { onStepFrame(false) }, size = 36.dp) {
                        Icon(Icons.Rounded.KeyboardArrowLeft, "Previous frame", tint = Color.White.copy(0.9f), modifier = Modifier.size(25.dp))
                    }
                    Spacer(Modifier.width(gap))
                }
            }

            Box(
                modifier = Modifier
                    .size(68.dp)
                    .shadow(14.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color.White)
                    .clickable(role = Role.Button, onClick = onTogglePlayPause),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (uiState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    if (uiState.isPlaying) "Pause" else "Play",
                    tint = Color(0xFF101014),
                    modifier = Modifier.size(42.dp)
                )
            }

            AnimatedVisibility(visible = showFrameStep, enter = stepEnter, exit = stepExit) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(gap))
                    VpGlassButton(onClick = { onStepFrame(true) }, size = 36.dp) {
                        Icon(Icons.Rounded.KeyboardArrowRight, "Next frame", tint = Color.White.copy(0.9f), modifier = Modifier.size(25.dp))
                    }
                }
            }

            Spacer(Modifier.width(gap))
            VpFlatButton(onClick = { onSeekBy(true) }, size = 48.dp) {
                Icon(
                    Icons.Rounded.Replay, "Seek forward", tint = Color.White,
                    modifier = Modifier.size(34.dp).graphicsLayer { scaleX = -1f }
                )
            }
            Spacer(Modifier.width(gap))
            VpFlatButton(onClick = onPlayNext, size = 48.dp) {
                Icon(Icons.Rounded.SkipNext, "Next", tint = Color.White, modifier = Modifier.size(32.dp))
            }
        }
    }
}

/** Bottom area: seek bar with both times, then one row of  lock | tools | aspect ratio. */
@Composable
fun PlayerBottomBar(
    uiState: VideoPlayerUiState,
    positionFlow: StateFlow<Long>,
    onSeek: (Long) -> Unit,
    onLock: () -> Unit,
    onTimeClick: () -> Unit,
    onAspectRatioClick: () -> Unit,
    onScrubbing: (Long?) -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
    /** False while Scenes & Cast is open: only the seek bar is shown. */
    showTools: Boolean = true,
    /** The tool panel, drawn between the lock and the aspect-ratio buttons. */
    toolsContent: @Composable () -> Unit = {}
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.50f), Color.Black.copy(alpha = 0.84f))
                )
            )
            .padding(top = 28.dp, bottom = 6.dp, start = 14.dp, end = 14.dp)
    ) {
        Column {
            // Scrub Preview Overlay
            uiState.scrubbingTimeMs?.let { timeMs ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    contentAlignment = Alignment.BottomStart
                ) {
                    val progress = if (uiState.duration > 0) timeMs.toFloat() / uiState.duration else 0f

                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val xOffset = this.maxWidth * progress

                        Column(
                            modifier = Modifier
                                .offset(x = xOffset - 80.dp) // center the 160dp wide preview
                                .width(160.dp)
                                .shadow(16.dp, RoundedCornerShape(BxRadius.Sm), ambientColor = Color.Black, spotColor = VpAmber)
                                .clip(RoundedCornerShape(BxRadius.Sm))
                                .background(bgTone(0xE60C0C10))
                                .border(
                                    1.dp,
                                    Brush.verticalGradient(listOf(VpAmberSoft.copy(alpha = 0.7f), Color.White.copy(alpha = 0.08f))),
                                    RoundedCornerShape(BxRadius.Sm)
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (uiState.scrubbingThumbnail != null) {
                                androidx.compose.foundation.Image(
                                    bitmap = uiState.scrubbingThumbnail.asImageBitmap(),
                                    contentDescription = null,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(16f / 9f)
                                        .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(16f / 9f)
                                        .background(Color.DarkGray.copy(0.5f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp, color = VpAmberSoft)
                                }
                            }

                            Text(
                                text = formatTime(timeMs),
                                color = VpAmberSoft,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            // Seek bar:  current time  |  slider  |  total / remaining time
            val currentPosition by positionFlow.collectAsState()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = formatTime(currentPosition),
                    color = VpAmberSoft,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                val mxOrange = VpAmber
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp)
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onLongPress = { onLongPress() }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Slider(
                        value = (uiState.scrubbingTimeMs ?: currentPosition).toFloat(),
                        onValueChange = {
                            onScrubbing(it.toLong())
                        },
                        onValueChangeFinished = {
                            // Always close the scrub, even if the preview time was already cleared.
                            onSeek(uiState.scrubbingTimeMs ?: currentPosition)
                            onScrubbing(null)
                        },
                        valueRange = 0f..uiState.duration.toFloat().coerceAtLeast(1f),
                        modifier = Modifier.fillMaxWidth(),
                        colors = SliderDefaults.colors(
                            thumbColor = mxOrange,
                            activeTrackColor = mxOrange,
                            inactiveTrackColor = Color.White.copy(0.3f)
                        ),
                        thumb = {
                            // Fixed 18dp slot so the track does not shift when the knob grows while scrubbing.
                            val knob = if (uiState.scrubbingTimeMs != null) 18.dp else 13.dp
                            Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                                Box(
                                    modifier = Modifier
                                        .size(knob)
                                        .shadow(8.dp, CircleShape, ambientColor = VpAmber, spotColor = VpAmber)
                                        .background(Color.White, CircleShape)
                                        .border(3.dp, mxOrange, CircleShape)
                                )
                            }
                        },
                        track = { sliderState ->
                            val range = sliderState.valueRange
                            val span = (range.endInclusive - range.start).coerceAtLeast(1f)
                            val fraction = ((sliderState.value - range.start) / span).coerceIn(0f, 1f)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.22f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(fraction)
                                        .fillMaxHeight()
                                        .clip(CircleShape)
                                        .background(Brush.horizontalGradient(listOf(mxOrange, VpAmberSoft)))
                                )
                            }
                        }
                    )

                    // Chapter Ticks & AB Repeat markers (drawn on top of the track, touches pass through)
                    if (uiState.duration > 0) {
                        androidx.compose.foundation.Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 9.dp)
                                .height(6.dp)
                        ) {
                            val trackWidth = size.width

                            // Only intro and end-credit ranges are shown; logo stings and chapter ticks stay hidden.
                            uiState.skipSegments
                                .filter { !it.isLogo && (it.label.contains("intro", true) || it.label.contains("credit", true)) }
                                .forEach { segment ->
                                    val from = (segment.startMs.toFloat() / uiState.duration).coerceIn(0f, 1f) * trackWidth
                                    val to = (segment.endMs.toFloat() / uiState.duration).coerceIn(0f, 1f) * trackWidth
                                    val markerWidth = (to - from).coerceAtLeast(2.dp.toPx())
                                    val markerColor = if (segment.label.contains("credit", true)) Color(0xFFB388FF) else Color(0xFF5CC8FF)
                                    drawRoundRect(
                                        color = markerColor.copy(alpha = 0.9f),
                                        topLeft = Offset(from, size.height * 0.2f),
                                        size = androidx.compose.ui.geometry.Size(markerWidth, size.height * 0.6f),
                                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height * 0.3f)
                                    )
                                }

                            val startX = (uiState.abRepeatPointA?.toFloat() ?: 0f) / uiState.duration.toFloat() * trackWidth
                            val endX = (uiState.abRepeatPointB?.toFloat() ?: uiState.duration.toFloat()) / uiState.duration.toFloat() * trackWidth

                            if (uiState.abRepeatPointA != null && uiState.abRepeatPointB != null) {
                                drawRect(
                                    color = mxOrange.copy(alpha = 0.35f),
                                    topLeft = Offset(startX, 0f),
                                    size = androidx.compose.ui.geometry.Size(endX - startX, size.height)
                                )
                            }

                            uiState.abRepeatPointA?.let {
                                drawRect(
                                    color = Color.White,
                                    topLeft = Offset(startX - 1.dp.toPx(), -3.dp.toPx()),
                                    size = androidx.compose.ui.geometry.Size(2.dp.toPx(), size.height + 6.dp.toPx())
                                )
                            }

                            uiState.abRepeatPointB?.let {
                                drawRect(
                                    color = Color.White,
                                    topLeft = Offset(endX - 1.dp.toPx(), -3.dp.toPx()),
                                    size = androidx.compose.ui.geometry.Size(2.dp.toPx(), size.height + 6.dp.toPx())
                                )
                            }
                        }
                    }
                }
                Text(
                    text = if (uiState.showTotalTime) {
                        "-${formatTime(uiState.duration - currentPosition)}"
                    } else {
                        formatTime(uiState.duration)
                    },
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                    modifier = Modifier
                        .clip(RoundedCornerShape(BxRadius.Xs))
                        .clickable { onTimeClick() }
                        .padding(horizontal = 4.dp, vertical = 6.dp)
                )
            }

            // Landscape: lock | tools | aspect ratio. Portrait: the tools take the full width, lock and aspect ratio sit below.
            // Pulled up under the seek bar: the slider's 48dp touch area leaves a big gap otherwise.
            val portrait = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
                android.content.res.Configuration.ORIENTATION_PORTRAIT
            val lockButton: @Composable () -> Unit = {
                VpFlatButton(onClick = onLock, size = 40.dp, active = uiState.isLocked) {
                    Icon(
                        if (uiState.isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        if (uiState.isLocked) "Unlock screen" else "Lock screen",
                        tint = if (uiState.isLocked) VpAmberSoft else Color.White.copy(0.92f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            val aspectButton: @Composable () -> Unit = {
                VpFlatButton(onClick = onAspectRatioClick, size = 40.dp) {
                    Icon(Icons.Rounded.AspectRatio, "Aspect ratio", tint = Color.White.copy(0.92f), modifier = Modifier.size(22.dp))
                }
            }
            val pullUp = Modifier.layout { measurable, constraints ->
                val pull = 10.dp.roundToPx()
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height - pull) { placeable.placeRelative(0, -pull) }
            }
            if (showTools && portrait) {
                Column(modifier = Modifier.fillMaxWidth().then(pullUp)) {
                    toolsContent()
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        lockButton()
                        aspectButton()
                    }
                }
            } else if (showTools) {
                Row(
                    modifier = Modifier.fillMaxWidth().then(pullUp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    lockButton()
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) { toolsContent() }
                    aspectButton()
                }
            }
        }
    }
}

@UnstableApi
@OptIn(ExperimentalMaterial3Api::class)
/**
 * "Extract which audio track?" view, shown INSIDE the Audio Tracks option sheet (instead of a popup, which got cut
 * off on landscape screens). Same look as the sheet: the audio-track rows (orange when selected) and sheet-style pills.
 * It sits in the sheet's own scrolling column, so every track stays reachable on any screen size.
 */
@Composable
private fun ExtractAudioTrackSheetBody(
    tracks: List<VideoTrackInfo>,
    videoTitle: String,
    selectedOrdinal: Int,
    accent: Color,
    onSelect: (Int) -> Unit,
    onCancel: () -> Unit,
    onChooseFolder: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Extract Audio Track",
                color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onCancel) {
                Icon(Icons.Rounded.Close, "Back to audio tracks", tint = Color.White.copy(0.8f))
            }
        }
        Text(
            "Saved as: [Language] $videoTitle",
            color = Color.White.copy(0.5f), fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(14.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            tracks.forEach { t ->
                val selected = selectedOrdinal == t.audioOrdinal
                val label = com.beatraxus.app.util.VideoAudioExtractor.languageDisplayName(t.language)
                    ?: t.name.takeIf { it.isNotBlank() } ?: "Unknown"
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(BxRadius.Md))
                        .background(if (selected) accent.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.06f))
                        .border(
                            width = 1.dp,
                            color = if (selected) accent.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(BxRadius.Md)
                        )
                        .clickable { onSelect(t.audioOrdinal) }
                        .heightIn(min = 64.dp)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AudioFile,
                        contentDescription = null,
                        tint = if (selected) accent else Color.White.copy(0.7f),
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "[$label]",
                            color = Color.White, fontSize = 15.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            formatAudioTrackSubtitleLine(t),
                            color = Color.White.copy(0.6f), fontSize = 12.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        val canGo = tracks.any { it.audioOrdinal == selectedOrdinal }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .weight(1f).height(44.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(0.08f))
                    .border(1.dp, Color.White.copy(0.14f), RoundedCornerShape(50))
                    .clickable(onClick = onCancel),
                contentAlignment = Alignment.Center
            ) { Text("Cancel", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
            Box(
                modifier = Modifier
                    .weight(1f).height(44.dp)
                    .clip(RoundedCornerShape(50))
                    .background(accent.copy(alpha = if (canGo) 0.22f else 0.08f))
                    .border(1.dp, accent.copy(alpha = if (canGo) 0.7f else 0.2f), RoundedCornerShape(50))
                    .clickable(enabled = canGo, onClick = onChooseFolder),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "Choose folder",
                    color = Color.White.copy(alpha = if (canGo) 1f else 0.35f),
                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1
                )
            }
        }
    }
}

@Composable
fun VideoSettingsSheetContent(
    uiState: VideoPlayerUiState,
    sheetType: PlayerSheetType,
    onSpeedSelect: (Float) -> Unit,
    onAspectRatioSelect: (VideoAspectRatio) -> Unit,
    onAudioTrackSelect: (VideoTrackInfo) -> Unit,
    onSubtitleTrackSelect: (VideoTrackInfo?) -> Unit,
    viewModel: VideoPlayerViewModel,
    subtitleViewModel: SubtitleViewModel,
    onClose: () -> Unit = {}
) {
    val screenActivity = LocalContext.current as? Activity

    Column(
        modifier = Modifier
            .fillMaxWidth()
            // Before the scroll: the keyboard shrinks the visible window, so a text field in the sheet stays above it.
            .imePadding()
            .verticalScroll(rememberScrollState())
            // After the scroll, so this is padding of the content, not a smaller window: content scrolls to the screen edge.
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Vertical))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        val mxOrange = themeAccentOr(Color(0xFFFF8F00))

        val lastActiveSheetTypeState = remember { mutableStateOf(if (sheetType != PlayerSheetType.NONE) sheetType else PlayerSheetType.AUDIO) }
        if (sheetType != PlayerSheetType.NONE) {
            lastActiveSheetTypeState.value = sheetType
        }
        val activeSheetType = lastActiveSheetTypeState.value

        // Feature 25: "Add audio track" opens the system file picker; the chosen file is merged into the video.
        val audioFileContext = LocalContext.current
        val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
        val audioFilePicker = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument()
        ) { picked: android.net.Uri? ->
            if (picked != null) {
                val fileName = runCatching {
                    audioFileContext.contentResolver.query(
                        picked, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null
                    )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
                }.getOrNull() ?: picked.lastPathSegment
                viewModel.addExternalAudio(picked, fileName)
            }
        }
        // "Extract": tapping it swaps this sheet to a track chooser (no popup). After the track and the destination
        // folder are chosen in the system file manager, the sheet goes back to the audio track list and the track is
        // saved there (cancellable, with a progress ring).
        var showExtractTrackDialog by remember { mutableStateOf(false) }
        var extractChoiceOrdinal by remember { mutableStateOf(-1) }
        val extractFolderPicker = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocumentTree()
        ) { tree: android.net.Uri? ->
            val chosen = uiState.availableAudioTracks.firstOrNull { !it.isExternal && it.audioOrdinal == extractChoiceOrdinal }
            if (tree != null && chosen != null) {
                viewModel.extractAudioTrack(tree, chosen)
                showExtractTrackDialog = false // back to the Audio Tracks list, where the progress shows
            }
            // folder picker cancelled: stay on the chooser so the user can try again
        }
        if (showExtractTrackDialog && activeSheetType == PlayerSheetType.AUDIO) {
            ExtractAudioTrackSheetBody(
                tracks = uiState.availableAudioTracks.filter { !it.isExternal },
                videoTitle = uiState.currentVideo?.title.orEmpty(),
                selectedOrdinal = extractChoiceOrdinal,
                accent = mxOrange,
                onSelect = { extractChoiceOrdinal = it },
                onCancel = { showExtractTrackDialog = false },
                onChooseFolder = { extractFolderPicker.launch(null) }
            )
            return@Column
        }
        // Subtitles: "Auto-generate" and "Translate" each swap this sheet to their own option view (no popup), the same
        // way "Extract" does in the Audio Tracks sheet. Starting the job goes back to the Subtitles list.
        var subtitleSubView by remember { mutableStateOf(com.beatraxus.app.subtitles.ui.SubtitleSubView.NONE) }
        if (activeSheetType == PlayerSheetType.SUBTITLE && subtitleSubView != com.beatraxus.app.subtitles.ui.SubtitleSubView.NONE) {
            val subState = subtitleViewModel.uiState.collectAsState().value
            when (subtitleSubView) {
                com.beatraxus.app.subtitles.ui.SubtitleSubView.GENERATE -> com.beatraxus.app.subtitles.ui.AutoSubtitleSheetBody(
                    subUiState = subState, subtitleViewModel = subtitleViewModel, accent = mxOrange,
                    onClose = { subtitleSubView = com.beatraxus.app.subtitles.ui.SubtitleSubView.NONE }
                )
                else -> com.beatraxus.app.subtitles.ui.TranslateSubtitleSheetBody(
                    subUiState = subState, subtitleViewModel = subtitleViewModel, accent = mxOrange,
                    onClose = { subtitleSubView = com.beatraxus.app.subtitles.ui.SubtitleSubView.NONE }
                )
            }
            return@Column
        }
        // EQ is handled by DSP Studio while video audio is routed to the Audio Engine
        val eqLockedByEngine = uiState.routeAudioToEngine || uiState.isConnectingEngineRoute
        
        val eyebrow = when (activeSheetType) {
            PlayerSheetType.AUDIO, PlayerSheetType.AUDIO_DELAY, PlayerSheetType.EQUALIZER, PlayerSheetType.SURROUND -> "AUDIO"
            PlayerSheetType.SUBTITLE -> "CAPTIONS"
            PlayerSheetType.SPEED, PlayerSheetType.MOTION_BOOST -> "PLAYBACK"
            PlayerSheetType.COLOR, PlayerSheetType.ORIENTATION, PlayerSheetType.DEINTERLACE,
            PlayerSheetType.NIGHT_FILTER, PlayerSheetType.UPSCALER -> "PICTURE"
            else -> "PLAYER"
        }
        val title = when (activeSheetType) {
            PlayerSheetType.AUDIO -> "Audio tracks"
            PlayerSheetType.AUDIO_DELAY -> "Audio Delay"
            PlayerSheetType.SUBTITLE -> "Subtitles"
            PlayerSheetType.SPEED -> "Speed"
            PlayerSheetType.MOTION_BOOST -> "FPS Booster"
            PlayerSheetType.EQUALIZER -> "Equalizer"
            PlayerSheetType.SLEEP_TIMER -> "Sleep Timer"
            PlayerSheetType.COLOR -> "Color Grading"
            PlayerSheetType.SURROUND -> "Surround Simulator"
            PlayerSheetType.ORIENTATION -> "Orientation"
            PlayerSheetType.DEINTERLACE -> "Deinterlacing"
            PlayerSheetType.NIGHT_FILTER -> "Night Filter"
            PlayerSheetType.INFO -> "Video Info"
            PlayerSheetType.QUEUE -> "Up next"
            PlayerSheetType.UPSCALER -> "Video Upscaler"
            else -> "Settings"
        }
        
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column {
                    Text(
                        eyebrow,
                        color = mxOrange,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.8.sp
                    )
                    Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
            }
            
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (activeSheetType == PlayerSheetType.AUDIO) {
                    // First icon: extract an audio track of this video (asks which one). While it runs the icon becomes
                    // a cancel button inside a progress ring.
                    val extractProgress = uiState.audioExtractProgress
                    val canExtract = extractProgress == null && uiState.currentVideo?.isCloud == false &&
                        uiState.availableAudioTracks.any { !it.isExternal }
                    if (extractProgress != null) {
                        Text(
                            buildString {
                                append("Cancel")
                                uiState.audioExtractLanguage?.let { append(" [").append(it).append("]") }
                                append(" ").append((extractProgress * 100).toInt()).append("%")
                            },
                            maxLines = 1, softWrap = false,
                            color = mxOrange, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(BxRadius.Xs))
                                .clickable { viewModel.cancelAudioExtraction() }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                        IconButton(onClick = { viewModel.cancelAudioExtraction() }) {
                            Box(contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(
                                    progress = extractProgress,
                                    modifier = Modifier.size(28.dp),
                                    color = mxOrange,
                                    trackColor = Color.White.copy(alpha = 0.15f),
                                    strokeWidth = 2.5.dp
                                )
                                Icon(Icons.Rounded.Close, "Cancel extraction", tint = Color.White, modifier = Modifier.size(15.dp))
                            }
                        }
                    } else {
                        // Round download button (extract an audio track of this video).
                        val extractContentAlpha = if (canExtract) 1f else 0.35f
                        SheetCircleButton(
                            icon = Icons.Rounded.Download,
                            description = "Extract audio track",
                            enabled = canExtract,
                            tint = Color.White.copy(alpha = extractContentAlpha)
                        ) {
                            val native = uiState.availableAudioTracks.filter { !it.isExternal }
                            extractChoiceOrdinal = (native.firstOrNull { it.isSelected } ?: native.firstOrNull())?.audioOrdinal ?: -1
                            showExtractTrackDialog = true
                        }
                    }
                    // Second icon (top right corner): add an external audio track (was a row inside the sheet).
                    SheetCircleButton(
                        icon = Icons.Rounded.Add,
                        description = "Add audio track",
                        tint = if (uiState.externalAudioName != null) mxOrange else Color.White
                    ) {
                        audioFilePicker.launch(arrayOf("audio/*", "application/ogg", "application/octet-stream"))
                    }
                }

                if (activeSheetType == PlayerSheetType.EQUALIZER) {
                    Switch(
                        checked = uiState.isEqEnabled && !eqLockedByEngine,
                        enabled = !eqLockedByEngine,
                        onCheckedChange = { viewModel.toggleEqEnabled() },
                        colors = SwitchDefaults.colors(checkedThumbColor = mxOrange, checkedTrackColor = mxOrange.copy(0.4f))
                    )
                }

                if (activeSheetType == PlayerSheetType.COLOR) {
                    IconButton(onClick = { viewModel.resetColorGrading() }) {
                        Icon(Icons.Rounded.RestartAlt, "Reset", tint = Color.White)
                    }
                }

                if (activeSheetType == PlayerSheetType.INFO) {
                    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
                    val copyContext = LocalContext.current
                    IconButton(
                        onClick = {
                            uiState.videoInfo?.let { info ->
                                val text = com.beatraxus.app.model.VideoInfoReport.toPlainText(
                                    com.beatraxus.app.model.VideoInfoReport.sections(info)
                                )
                                clipboard.setText(androidx.compose.ui.text.AnnotatedString(text))
                                android.widget.Toast.makeText(copyContext, "Video info copied", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        },
                        enabled = uiState.videoInfo != null
                    ) {
                        Icon(
                            Icons.Rounded.ContentCopy,
                            "Copy video info",
                            tint = Color.White.copy(alpha = if (uiState.videoInfo != null) 1f else 0.35f)
                        )
                    }
                }

                if (activeSheetType == PlayerSheetType.ORIENTATION) {
                    IconButton(
                        onClick = { viewModel.resetVideoOrientation() },
                        enabled = !uiState.videoOrientation.isIdentity
                    ) {
                        Icon(
                            Icons.Rounded.RestartAlt,
                            "Reset",
                            tint = Color.White.copy(alpha = if (uiState.videoOrientation.isIdentity) 0.35f else 1f)
                        )
                    }
                }

                SheetCircleButton(icon = Icons.Rounded.Close, description = "Close", onClick = onClose)
            }
        }

        if (activeSheetType == PlayerSheetType.AUDIO) {
            // "Connect to audio mode": the soundtrack goes through the Audio Engine with the Studio DSP chain. The surround
            // simulator (always available from its top icon) is added to that pipeline when it is ON and skipped when OFF.
            val canRoute = uiState.availableAudioTracks.isNotEmpty() && uiState.playbackSpeed == 1.0f && !uiState.isConnectingEngineRoute
            val routedOrConnecting = uiState.routeAudioToEngine || uiState.isConnectingEngineRoute
            val audioModeOn = routedOrConnecting && !uiState.surroundEngineRoute

            // "Connect to audio mode" toggle sits on its own line, below the title
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .clip(RoundedCornerShape(BxRadius.Md))
                    .background(Color.White.copy(alpha = 0.06f))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Connect to audio mode",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Play through the Audio Engine and Studio DSP",
                        color = Color.White.copy(0.6f),
                        fontSize = 12.sp,
                        maxLines = 2
                    )
                }
                if (uiState.isConnectingEngineRoute && !uiState.surroundEngineRoute) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = mxOrange,
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Switch(
                    checked = audioModeOn,
                    enabled = canRoute,
                    onCheckedChange = { viewModel.setAudioMode(it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = mxOrange,
                        checkedTrackColor = mxOrange.copy(0.4f),
                        disabledCheckedThumbColor = mxOrange.copy(0.4f),
                        disabledUncheckedThumbColor = Color.Gray.copy(0.4f)
                    )
                )
            }

            if (uiState.isConnectingEngineRoute) {
                Text(
                    text = "Connecting to Audio Engine...",
                    color = mxOrange,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(top = 4.dp)
                )
            } else if (uiState.routeAudioToEngine) {
                Text(
                    text = when {
                        uiState.surroundEngineRoute -> "Audio is playing through the surround simulator (no DSP effects)"
                        uiState.surroundSimulatorEnabled -> "Audio is playing through the Audio Engine (DSP / Hi-Res) with the surround simulator"
                        else -> "Audio is playing through the Audio Engine (DSP / Hi-Res)"
                    },
                    color = mxOrange,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(top = 4.dp)
                )
                if (uiState.surroundFallback) {
                    Text(
                        text = "This output refused a multichannel stream, so the sound plays in the track's own layout",
                        color = Color.Gray,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            } else if (uiState.playbackSpeed != 1.0f) {
                Text(
                    text = "Audio Engine routing requires 1.0x playback speed",
                    color = Color.Gray,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            uiState.engineRouteError?.let { err ->
                Text(
                    text = err,
                    color = Color(0xFFFF5252),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
        
        Spacer(Modifier.height(14.dp))

        // Equalizer Section
        if (activeSheetType == PlayerSheetType.EQUALIZER) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (eqLockedByEngine) Modifier.blur(10.dp) else Modifier)
                ) {
                // Preset order follows the design: first preset (Cinema), Manual, then the rest.
                val manualPreset = com.beatraxus.app.model.SavedEqPreset("Manual", List(10) { com.beatraxus.app.model.ParametricEqBand(it, true, 1000f, 0f) })
                val eqChips: List<SavedEqPreset> = uiState.availablePresets.toMutableList().also {
                    it.add(minOf(1, it.size), manualPreset)
                }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(eqChips) { preset: SavedEqPreset ->
                        val chipOn = uiState.selectedPreset == preset.name
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(BxRadius.Md))
                                .background(if (chipOn) Color.White else Color.White.copy(alpha = 0.06f))
                                .clickable { viewModel.setEqPreset(preset) }
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                preset.name,
                                color = if (chipOn) Color.Black else Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    val bands = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")
                    uiState.eqGains.forEachIndexed { index, gain ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.width(44.dp)
                        ) {
                            Text(
                                "${gain.toInt()}",
                                color = if (uiState.isEqEnabled) mxOrange else Color.Gray,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black
                            )
                            Spacer(Modifier.height(8.dp))
                            BoxWithConstraints(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Slider(
                                    value = gain,
                                    enabled = uiState.isEqEnabled,
                                    onValueChange = { viewModel.setEqGain(index, it) },
                                    valueRange = -12f..12f,
                                    modifier = Modifier
                                        .requiredWidth(this.maxHeight)
                                        .requiredHeight(this.maxWidth)
                                        .graphicsLayer {
                                            rotationZ = -90f
                                            transformOrigin = TransformOrigin(0.5f, 0.5f)
                                        },
                                    colors = SliderDefaults.colors(
                                        thumbColor = mxOrange,
                                        activeTrackColor = mxOrange,
                                        inactiveTrackColor = Color.White.copy(0.1f)
                                    )
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                bands[index],
                                color = Color.White.copy(0.4f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                }

                if (eqLockedByEngine) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(Color.Black.copy(alpha = 0.35f))
                            .pointerInput(Unit) {
                                // swallow every touch so the blurred EQ can't be used
                                awaitPointerEventScope {
                                    while (true) {
                                        awaitPointerEvent().changes.forEach { it.consume() }
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = when {
                                uiState.surroundEngineRoute -> "Audio track connected with the surround simulator"
                                uiState.surroundSimulatorEnabled -> "Audio track connected with DSP Studio (Audio mode) and the surround simulator"
                                else -> "Audio track connected with DSP Studio (Audio mode)"
                            },
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 32.dp)
                        )
                    }
                }
            }
        }

        // Color Grading Section
        if (activeSheetType == PlayerSheetType.COLOR) {
            ColorGradingSection(uiState, viewModel)
        }

        // Surround Simulator Section
        if (activeSheetType == PlayerSheetType.SURROUND) {
            VideoSurroundSection(
                uiState = uiState,
                onEnabled = { viewModel.setSurroundSimulatorEnabled(it) },
                onLayout = { viewModel.setSurroundLayout(it) },
                onMode = { viewModel.setSurroundMode(it) },
                onPreset = { viewModel.applySurroundPreset(it) },
                onTrim = { index, db -> viewModel.setSurroundChannelTrim(index, db) },
                onResetTrims = { viewModel.resetSurroundTrims() },
                onSaveCustom = { viewModel.saveSurroundCustomPreset() },
                viewModel = viewModel
            )
        }

        // HDR format card (replaces the old "Force SDR" switch, which was not connected to anything)
        if ((uiState.isHdr || uiState.hdrInfo.isHdr) && (activeSheetType == PlayerSheetType.COLOR || activeSheetType == PlayerSheetType.ALL)) {
            val hdr = uiState.hdrInfo
            val missingDv = hdr.needsDolbyVisionDecoder && !viewModel.hasDolbyVisionDecoder
            Spacer(Modifier.height(16.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(BxRadius.Sm))
                    .background(Color.White.copy(0.05f))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    if (hdr.isHdr) "HDR video: ${hdr.label}" else "HDR video",
                    color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold
                )
                hdr.profileNote?.let { Text(it, color = Color.White.copy(0.7f), fontSize = 12.sp) }
                Text("Your screen: ${viewModel.displayHdrSupport}", color = Color.White.copy(0.7f), fontSize = 12.sp)
                if (hdr.kind == com.beatraxus.app.model.HdrKind.DOLBY_VISION) {
                    Text(
                        "Dolby Vision decoder: " + if (viewModel.hasDolbyVisionDecoder) "available" else "not on this device",
                        color = Color.White.copy(0.7f), fontSize = 12.sp
                    )
                }
                if (missingDv) {
                    Text(
                        "This video may show wrong colours (purple / green) on this device.",
                        color = mxOrange, fontSize = 12.sp, fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    "HDR10+ files show as HDR10 here, because Android does not report their extra scene data. " +
                        "On a screen without HDR, Android converts HDR to SDR by itself.",
                    color = Color.White.copy(0.5f), fontSize = 11.sp
                )
            }
            Spacer(Modifier.height(16.dp))
        }

        // Audio Tracks
        if (activeSheetType == PlayerSheetType.AUDIO || activeSheetType == PlayerSheetType.ALL) {
            // Feature 25: the "Add audio track" button is the top-right icon of this sheet; loaded files are listed below
            // like the video's own audio tracks (tap to switch, X to remove).
            Spacer(Modifier.height(12.dp))
            if (uiState.availableAudioTracks.any { it.isExternal }) {
                Text(
                    "Long-press an ADDED track to remove it",
                    color = Color.White.copy(0.45f), fontSize = 11.sp,
                    modifier = Modifier.padding(bottom = 8.dp, start = 4.dp)
                )
            }

            if (uiState.availableAudioTracks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(BxRadius.Sm))
                        .background(Color.White.copy(0.05f))
                        .padding(16.dp)
                ) {
                    Text("No audio tracks found", color = Color.Gray, fontSize = 14.sp)
                }
            } else {
                Text(
                    "${uiState.availableAudioTracks.size} TRACKS",
                    color = Color.White.copy(0.5f), fontSize = 12.sp, fontWeight = FontWeight.Medium,
                    letterSpacing = 1.5.sp, modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    uiState.availableAudioTracks.forEach { track ->
                        val isDolby = track.format == MimeTypes.AUDIO_E_AC3 || track.format == MimeTypes.AUDIO_AC3
                        val line2Text = formatAudioTrackSubtitleLine(track)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(BxRadius.Md))
                                .background(
                                    if (track.isSelected) mxOrange.copy(alpha = 0.2f)
                                    else Color.White.copy(alpha = 0.06f)
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (track.isSelected) mxOrange.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.08f),
                                    shape = RoundedCornerShape(BxRadius.Md)
                                )
                                // Tap = switch to this track; long-press on an added track = remove it.
                                .pointerInput(track.audioOrdinal, track.isExternal, track.externalIndex) {
                                    detectTapGestures(
                                        onTap = { onAudioTrackSelect(track) },
                                        onLongPress = {
                                            if (track.isExternal) {
                                                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                                viewModel.removeExternalAudio(track.externalIndex)
                                                android.widget.Toast.makeText(
                                                    audioFileContext, "Removed ${track.name}", android.widget.Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    )
                                }
                                .heightIn(min = 64.dp)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(BxRadius.Sm))
                                        .background(if (track.isSelected) mxOrange.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.08f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        audioTrackBadge(track),
                                        color = if (track.isSelected) mxOrange else Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(Modifier.width(14.dp))
                                @OptIn(ExperimentalFoundationApi::class)
                                Column(
                                    modifier = Modifier.weight(1f).clipToBounds()
                                ) {
                                    Text(
                                        text = audioTrackTitle(track),
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = if (track.isSelected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE)
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = line2Text,
                                        color = Color.White.copy(0.6f),
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (isDolby) {
                                    Spacer(Modifier.width(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.CenterVertically)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color(0xFFFFD54F))
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            "DOLBY",
                                            color = Color.Black,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                                if (track.isExternal) {
                                    Spacer(Modifier.width(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.CenterVertically)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color.White.copy(0.18f))
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                    ) {
                                        Text("ADDED", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                                    }
                                }
                                if (track.isSelected && uiState.routeAudioToEngine) {
                                    Spacer(Modifier.width(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.CenterVertically)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(mxOrange)
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            "ENGINE",
                                            color = Color.Black,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                            }
                            if (track.isSelected) {
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = mxOrange,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Audio delay (opened from the top bar)
        if (activeSheetType == PlayerSheetType.AUDIO_DELAY || activeSheetType == PlayerSheetType.ALL) {
            Spacer(Modifier.height(16.dp))
            AudioDelaySection(uiState = uiState, viewModel = viewModel)
        }

        // Subtitle Section
        if (activeSheetType == PlayerSheetType.SUBTITLE) {
            SubtitlePlayerSheetSection(
                videoUiState = uiState,
                videoViewModel = viewModel,
                subtitleViewModel = subtitleViewModel,
                onOpenAuthDialog = { },
                onOpenGenerate = { subtitleSubView = com.beatraxus.app.subtitles.ui.SubtitleSubView.GENERATE },
                onOpenTranslate = { subtitleSubView = com.beatraxus.app.subtitles.ui.SubtitleSubView.TRANSLATE }
            )
        }

        // Playback Speed Section: big value card with a slider (0.25x to 4x), then preset tiles
        if (activeSheetType == PlayerSheetType.SPEED) {
            val presets = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 3.0f)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(BxRadius.Lg))
                    .background(Color.White.copy(alpha = 0.06f))
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = formatSpeedValue(uiState.playbackSpeed),
                        color = Color.White,
                        fontSize = 56.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "\u00D7",
                        color = mxOrange,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 2.dp, bottom = 12.dp)
                    )
                }
                Slider(
                    value = uiState.playbackSpeed.coerceIn(0.25f, 4f),
                    onValueChange = { raw ->
                        val snapped = (Math.round(raw * 20f) / 20f).coerceIn(0.25f, 4f)
                        if (snapped != uiState.playbackSpeed) viewModel.setPlaybackSpeed(snapped)
                    },
                    valueRange = 0.25f..4f,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = mxOrange,
                        inactiveTrackColor = Color.White.copy(0.15f)
                    )
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("0.25\u00D7", color = Color.White.copy(0.5f), fontSize = 12.sp)
                    Text("4\u00D7", color = Color.White.copy(0.5f), fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                presets.chunked(4).forEach { rowSpeeds ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        rowSpeeds.forEach { speed ->
                            val isSelected = kotlin.math.abs(uiState.playbackSpeed - speed) < 0.001f
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(BxRadius.Md))
                                    .background(if (isSelected) Color.White else Color.White.copy(alpha = 0.06f))
                                    .clickable { viewModel.setPlaybackSpeed(speed) }
                                    .padding(vertical = 18.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = formatSpeedValue(speed) + "\u00D7",
                                    color = if (isSelected) Color.Black else Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // FPS Booster Section
        if (activeSheetType == PlayerSheetType.MOTION_BOOST) {
            FpsBoosterSheetContent(
                uiState = uiState,
                onSettingsChange = { viewModel.setFpsBoosterSettings(it) },
                onRunBenchmark = { viewModel.startFpsBoosterBenchmark() },
                onSkipBenchmark = { viewModel.skipFpsBoosterBenchmark() }
            )
        }

        // Rotate & Flip Section
        if (activeSheetType == PlayerSheetType.ORIENTATION) {
            VideoOrientationSection(
                uiState = uiState,
                viewModel = viewModel,
                onScreenRotationClick = { screenActivity?.let { viewModel.toggleOrientation(it) } }
            )
        }

        // Video Info Section
        if (activeSheetType == PlayerSheetType.INFO) {
            VideoInfoSection(uiState = uiState, viewModel = viewModel)
        }

        // Up next (queue) Section
        if (activeSheetType == PlayerSheetType.QUEUE) {
            VideoQueueSection(uiState = uiState, viewModel = viewModel)
        }

        // Night Filter Section
        if (activeSheetType == PlayerSheetType.NIGHT_FILTER) {
            VideoNightFilterSection(uiState = uiState, viewModel = viewModel)
        }

        // Upscaler Section
        if (activeSheetType == PlayerSheetType.UPSCALER) {
            VideoUpscalerSection(uiState = uiState, viewModel = viewModel)
        }

        // Deinterlacing Section
        if (activeSheetType == PlayerSheetType.DEINTERLACE) {
            VideoDeinterlaceSection(uiState = uiState, viewModel = viewModel)
        }

        // Sleep Timer Section
        if (activeSheetType == PlayerSheetType.SLEEP_TIMER) {
            SleepTimerSheetContent(
                uiState = uiState,
                viewModel = viewModel
            )
        }
    }
}

/**
 * "Up next" sheet: the video that is playing, then everything queued after it, then the videos played earlier.
 * Tapping a row jumps to that video.
 */
@Composable
fun VideoQueueSection(uiState: VideoPlayerUiState, viewModel: VideoPlayerViewModel) {
    val queue = viewModel.queue
    val currentId = uiState.currentVideo?.id
    val currentIndex = queue.indexOfFirst { it.id == currentId }.coerceAtLeast(0)
    val accent = themeAccentOr(Color(0xFFFF8F00))

    @Composable
    fun QueueRow(index: Int, video: Video, isCurrent: Boolean) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .clip(RoundedCornerShape(BxRadius.Md))
                .background(if (isCurrent) accent.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.06f))
                .border(1.dp, if (isCurrent) accent.copy(alpha = 0.8f) else Color.Transparent, RoundedCornerShape(BxRadius.Md))
                .clickable(enabled = !isCurrent) { viewModel.playQueueItem(video.id) }
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.width(30.dp), contentAlignment = Alignment.Center) {
                if (isCurrent) {
                    Icon(Icons.Rounded.PlayArrow, null, tint = accent, modifier = Modifier.size(20.dp))
                } else {
                    Text("${index + 1}", color = Color.White.copy(0.5f), fontSize = 12.sp)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    video.title.ifBlank { video.displayName },
                    color = if (isCurrent) accent else Color.White,
                    fontSize = 14.sp,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                val resolution = if (video.resolutionHeight > 0) "  \u2022  ${video.resolutionHeight}p" else ""
                Text(
                    formatTime(video.durationMs) + resolution,
                    color = Color.White.copy(0.55f),
                    fontSize = 11.sp
                )
            }
        }
    }

    if (queue.isEmpty()) {
        Text("The queue is empty", color = Color.Gray, fontSize = 14.sp, modifier = Modifier.padding(16.dp))
        return
    }

    SettingSectionHeader("Now playing")
    QueueRow(currentIndex, queue[currentIndex], isCurrent = true)

    val upNext = queue.drop(currentIndex + 1)
    if (upNext.isNotEmpty()) {
        SettingSectionHeader("Up next (${upNext.size})")
        upNext.forEachIndexed { i, v -> key(v.id) { QueueRow(currentIndex + 1 + i, v, isCurrent = false) } }
    }

    val earlier = queue.take(currentIndex)
    if (earlier.isNotEmpty()) {
        SettingSectionHeader("Played earlier (${earlier.size})")
        earlier.forEachIndexed { i, v -> key(v.id) { QueueRow(i, v, isCurrent = false) } }
    }
}

/** Video info panel (feature 20): codec, resolution, frame rate, bitrate, decoder and audio facts. Updates every second. */
@Composable
fun VideoInfoSection(uiState: VideoPlayerUiState, viewModel: VideoPlayerViewModel) {
    // Only runs while this section is on screen; dropped frames change as the video plays.
    LaunchedEffect(Unit) {
        while (true) {
            viewModel.refreshVideoInfo()
            delay(1000)
        }
    }
    val info = uiState.videoInfo
    val sections = remember(info) { info?.let { com.beatraxus.app.model.VideoInfoReport.sections(it) }.orEmpty() }
    Column(modifier = Modifier.fillMaxWidth()) {
        if (sections.isEmpty()) {
            Text("Reading video info...", color = Color.White.copy(0.6f), fontSize = 13.sp)
        }
        sections.forEach { section ->
            SettingSectionHeader(section.title)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
                    .clip(RoundedCornerShape(BxRadius.Md))
                    .background(Color.White.copy(0.06f))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                section.rows.forEach { row ->
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
                        Text(row.label, color = Color.White.copy(0.55f), fontSize = 12.sp, modifier = Modifier.width(92.dp))
                        Text(row.value, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/** Night / blue-light filter choices (feature 17). The tint over the player changes live while this sheet is open. */
@Composable
fun VideoNightFilterSection(uiState: VideoPlayerUiState, viewModel: VideoPlayerViewModel) {
    val mxOrange = themeAccentOr(Color(0xFFFF8F00))
    val filter = uiState.nightFilter
    Column(modifier = Modifier.fillMaxWidth()) {
        SettingSectionHeader("When")
        com.beatraxus.app.model.NightFilterMode.entries.forEach { mode ->
            val selected = filter.mode == mode
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(BxRadius.Md))
                    .background(if (selected) mxOrange.copy(0.2f) else Color.White.copy(0.06f))
                    .border(1.dp, if (selected) mxOrange.copy(0.8f) else Color.Transparent, RoundedCornerShape(BxRadius.Md))
                    .clickable { viewModel.setNightFilterMode(mode) }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = selected,
                    onClick = { viewModel.setNightFilterMode(mode) },
                    colors = RadioButtonDefaults.colors(selectedColor = mxOrange, unselectedColor = Color.White.copy(0.6f))
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(mode.label, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(mode.description, color = Color.White.copy(0.6f), fontSize = 12.sp)
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        SettingSectionHeader("Strength")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Slider(
                value = filter.strength.toFloat(),
                onValueChange = { viewModel.setNightFilterStrength(it.toInt()) },
                onValueChangeFinished = { viewModel.commitNightFilterStrength() },
                valueRange = 0f..100f,
                enabled = filter.mode != com.beatraxus.app.model.NightFilterMode.OFF,
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(
                    thumbColor = mxOrange,
                    activeTrackColor = mxOrange,
                    inactiveTrackColor = Color.White.copy(0.3f)
                )
            )
            Spacer(Modifier.width(8.dp))
            Text("${filter.strength}%", color = Color.White.copy(0.8f), fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Cuts blue light across the whole player for easier night viewing. Saved for all videos.",
            color = Color.White.copy(0.55f),
            fontSize = 12.sp
        )
    }
}

/** Deinterlacing choices (feature 15). The picture changes as soon as a row is tapped. */
@Composable
fun VideoDeinterlaceSection(uiState: VideoPlayerUiState, viewModel: VideoPlayerViewModel) {
    val mxOrange = themeAccentOr(Color(0xFFFF8F00))
    Column(modifier = Modifier.fillMaxWidth()) {
        SettingSectionHeader("Interlaced video")
        DeinterlaceMode.entries.forEach { mode ->
            val selected = uiState.deinterlaceMode == mode
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(BxRadius.Md))
                    .background(if (selected) mxOrange.copy(0.2f) else Color.White.copy(0.06f))
                    .border(1.dp, if (selected) mxOrange.copy(0.8f) else Color.Transparent, RoundedCornerShape(BxRadius.Md))
                    .clickable { viewModel.setDeinterlaceMode(mode) }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = selected,
                    onClick = { viewModel.setDeinterlaceMode(mode) },
                    colors = RadioButtonDefaults.colors(selectedColor = mxOrange, unselectedColor = Color.White.copy(0.6f))
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(mode.label, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(mode.description, color = Color.White.copy(0.6f), fontSize = 12.sp)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Removes the comb-like lines that moving objects show in interlaced video (old TV, DVD, 1080i). " +
                "Saved for all videos.",
            color = Color.White.copy(0.55f),
            fontSize = 12.sp
        )
    }
}

/** Upscaler choices. The picture changes as soon as a row is tapped. */
@Composable
fun VideoUpscalerSection(uiState: VideoPlayerUiState, viewModel: VideoPlayerViewModel) {
    val mxOrange = themeAccentOr(Color(0xFFFF8F00))
    Column(modifier = Modifier.fillMaxWidth()) {
        SettingSectionHeader("Upscaler")
        if (uiState.upscaleMode.isOn) {
            var status by remember { mutableStateOf("") }
            LaunchedEffect(uiState.upscaleMode) {
                while (true) {
                    status = viewModel.upscaleStatus()
                    kotlinx.coroutines.delay(1000)
                }
            }
            Text(status, color = mxOrange, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp))
        }
        VideoUpscaleMode.entries.forEach { mode ->
            val selected = uiState.upscaleMode == mode
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(BxRadius.Md))
                    .background(if (selected) mxOrange.copy(0.2f) else Color.White.copy(0.06f))
                    .border(1.dp, if (selected) mxOrange.copy(0.8f) else Color.Transparent, RoundedCornerShape(BxRadius.Md))
                    .clickable { viewModel.setUpscaleMode(mode) }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = selected,
                    onClick = { viewModel.setUpscaleMode(mode) },
                    colors = RadioButtonDefaults.colors(selectedColor = mxOrange, unselectedColor = Color.White.copy(0.6f))
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(mode.label, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(mode.description, color = Color.White.copy(0.6f), fontSize = 12.sp)
                }
            }
        }
        if (uiState.upscaleMode.isOn) {
            Spacer(Modifier.height(4.dp))
            ColorSliderRow(
                label = "Sharpening",
                value = uiState.upscaleStrength,
                valueRange = 0f..1f,
                onValueChange = { viewModel.setUpscaleStrength(it) },
                mxOrange = mxOrange
            )
            Row(
                modifier = Modifier.fillMaxWidth().clickable { viewModel.setUpscaleCompare(!uiState.upscaleCompare) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Compare (left: off, right: on)", color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Switch(checked = uiState.upscaleCompare, onCheckedChange = { viewModel.setUpscaleCompare(it) })
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Redraws each frame on the GPU at your screen's size and sharpens it. The difference is clearest on " +
                "480p and 720p video; a sharp 1080p file has little left to gain. " +
                "Uses more battery, and is not used while the FPS Booster is on. Saved for all videos.",
            color = Color.White.copy(0.55f),
            fontSize = 12.sp
        )
    }
}

/** Video rotation, mirroring and device screen-rotation controls in the Orientation sheet. */
@Composable
fun VideoOrientationSection(
    uiState: VideoPlayerUiState,
    viewModel: VideoPlayerViewModel,
    onScreenRotationClick: () -> Unit
) {
    val mxOrange = themeAccentOr(Color(0xFFFF8F00))
    val o = uiState.videoOrientation
    val switchColors = SwitchDefaults.colors(checkedThumbColor = mxOrange, checkedTrackColor = mxOrange.copy(0.4f))

    Column(modifier = Modifier.fillMaxWidth()) {
        SettingSectionHeader("Picture")

        OrientationActionRow(
            icon = Icons.Rounded.ScreenRotation,
            title = "Screen rotation",
            subtitle = "Toggle device screen orientation",
            onClick = onScreenRotationClick
        ) {
            Text(
                "Auto",
                color = Color.White.copy(0.7f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.height(8.dp))
        OrientationActionRow(
            icon = Icons.Rounded.RotateRight,
            title = "Rotate",
            subtitle = "Turn the picture 90° clockwise",
            onClick = { viewModel.rotateVideo() }
        ) {
            Text(
                text = "${o.rotationDegrees}°",
                color = if (o.turns != 0) mxOrange else Color.White.copy(0.7f),
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }

        Spacer(Modifier.height(8.dp))
        OrientationActionRow(
            icon = Icons.Rounded.Flip,
            title = "Mirror",
            subtitle = "Swap left and right",
            onClick = { viewModel.toggleVideoMirror() }
        ) {
            Switch(checked = o.flipHorizontal, onCheckedChange = { viewModel.toggleVideoMirror() }, colors = switchColors)
        }

        Spacer(Modifier.height(8.dp))
        OrientationActionRow(
            icon = Icons.Rounded.SwapVert,
            title = "Flip vertically",
            subtitle = "Swap top and bottom",
            onClick = { viewModel.toggleVideoFlipVertical() }
        ) {
            Switch(checked = o.flipVertical, onCheckedChange = { viewModel.toggleVideoFlipVertical() }, colors = switchColors)
        }

        Spacer(Modifier.height(12.dp))
        Text(
            text = "Applies to every video in this session. Subtitles stay upright.",
            color = Color.White.copy(0.55f),
            fontSize = 12.sp
        )
    }
}

@Composable
private fun OrientationActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(BxRadius.Md))
            .background(Color.White.copy(0.06f))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = Color.White.copy(0.9f), modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Color.White.copy(0.6f), fontSize = 12.sp)
        }
        trailing()
    }
}


@androidx.media3.common.util.UnstableApi
@Composable
fun SleepTimerSheetContent(
    uiState: VideoPlayerUiState,
    viewModel: VideoPlayerViewModel
) {
    val mxOrange = themeAccentOr(Color(0xFFFF8F00))
    
    Column(modifier = Modifier.fillMaxWidth()) {
        SettingSectionHeader("Auto-Stop Playback")
        
        com.beatraxus.app.viewmodel.SleepTimerMode.entries.forEach { mode ->
            val isSelected = uiState.sleepTimerMode == mode
            
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(BxRadius.Md))
                    .background(if (isSelected) mxOrange.copy(0.2f) else Color.White.copy(0.06f))
                    .border(1.dp, if (isSelected) mxOrange.copy(0.8f) else Color.Transparent, RoundedCornerShape(BxRadius.Md))
                    .clickable { viewModel.setSleepTimer(mode) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = isSelected,
                    onClick = { viewModel.setSleepTimer(mode) },
                    colors = RadioButtonDefaults.colors(selectedColor = mxOrange, unselectedColor = Color.White)
                )
                Text(
                    text = mode.label,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = Color.White.copy(0.5f), fontSize = 13.sp)
        Text(value, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun SubtitleColorRow(label: String, currentColor: Int, onColorChange: (Int) -> Unit, accent: Color) {
    Column {
        Text(label, color = Color.White.copy(0.7f), fontSize = 14.sp)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val colors = listOf(android.graphics.Color.WHITE, android.graphics.Color.YELLOW, android.graphics.Color.GREEN, android.graphics.Color.CYAN, android.graphics.Color.BLUE, android.graphics.Color.MAGENTA, android.graphics.Color.RED, android.graphics.Color.BLACK, android.graphics.Color.TRANSPARENT)
            colors.forEach { colorInt ->
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color(colorInt))
                        .border(if (currentColor == colorInt) 2.dp else 0.dp, accent, CircleShape)
                        .clickable { onColorChange(colorInt) }
                )
            }
        }
    }
}

@Composable
fun SettingSectionHeader(title: String) {
    Text(
        text = title.uppercase(),
        color = Color.White.copy(0.5f),
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 1.5.sp,
        modifier = Modifier.padding(start = 6.dp, top = 10.dp, bottom = 8.dp)
    )
}

@Composable
fun ChapterThumbnailStrip(
    chapters: List<com.beatraxus.app.model.VideoChapterEntity>,
    onChapterClick: (com.beatraxus.app.model.VideoChapterEntity) -> Unit,
    onDismiss: () -> Unit,
    /** Playback position; marks the current chapter and keeps it in view (never while the viewer is scrolling the strip). */
    positionFlow: StateFlow<Long>? = null,
    modifier: Modifier = Modifier
) {
    if (chapters.isEmpty()) return

    val accent = themeAccentOr(Color(0xFFFF8F00))
    val listState = rememberLazyListState()
    val scrollGuard = rememberUserScrollGuard(listState)
    val activeIndex by produceState(-1, chapters, positionFlow) {
        val flow = positionFlow ?: return@produceState
        // The last chapter that has started; half a second of slack so a seek to a chapter marks that chapter.
        flow.map { pos -> chapters.indexOfLast { it.timestampMs <= pos + 500L } }.distinctUntilChanged().collect { value = it }
    }
    var placed by remember { mutableStateOf(false) }
    LaunchedEffect(activeIndex) {
        if (activeIndex < 0) return@LaunchedEffect
        if (!placed) {
            // Opening the strip starts at the current chapter; after that it only follows when the viewer is idle.
            listState.scrollToItem((activeIndex - 1).coerceAtLeast(0))
            placed = true
        } else {
            listState.followItem(scrollGuard, activeIndex, activeIndex - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .optionSheetBackground(SheetFadeEdge.Top)
            .padding(top = SheetFadeSize)
            .padding(vertical = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Chapters", color = Color.White, fontWeight = FontWeight.Bold)
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, null, tint = Color.White)
            }
        }
        
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(chapters, key = { _, c -> c.id }) { index, chapter ->
                val isCurrent = index == activeIndex
                Column(
                    modifier = Modifier
                        .width(140.dp)
                        .clickable { onChapterClick(chapter) }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(BxRadius.Md))
                            .background(Color.White.copy(alpha = 0.1f))
                            .then(if (isCurrent) Modifier.border(2.dp, accent, RoundedCornerShape(BxRadius.Md)) else Modifier)
                    ) {
                        if (chapter.thumbnailPath != null) {
                            androidx.compose.foundation.Image(
                                painter = coil.compose.rememberAsyncImagePainter(java.io.File(chapter.thumbnailPath)),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        
                        Text(
                            text = formatTime(chapter.timestampMs),
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .background(Color.Black.copy(0.6f), RoundedCornerShape(topStart = 4.dp))
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = chapter.label,
                        color = if (isCurrent) accent else Color.White,
                        fontSize = 12.sp,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format("%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}

/**
 * Builds the 4x5 colour matrix for brightness (-1..1, additive), contrast (0..2, around mid-grey)
 * and saturation (0..2). Same order as the old shader: brightness -> contrast -> saturation.
 */
private fun buildColorGradeMatrix(
    brightness: Float,
    contrast: Float,
    saturation: Float,
    hueDegrees: Float = 0f,
    temperature: Float = 0f
): android.graphics.ColorMatrix {
    val b = brightness * 255f
    val brightnessM = android.graphics.ColorMatrix(floatArrayOf(
        1f, 0f, 0f, 0f, b,
        0f, 1f, 0f, 0f, b,
        0f, 0f, 1f, 0f, b,
        0f, 0f, 0f, 1f, 0f
    ))
    val t = 127.5f * (1f - contrast)
    val contrastM = android.graphics.ColorMatrix(floatArrayOf(
        contrast, 0f, 0f, 0f, t,
        0f, contrast, 0f, 0f, t,
        0f, 0f, contrast, 0f, t,
        0f, 0f, 0f, 1f, 0f
    ))
    val saturationM = android.graphics.ColorMatrix().apply { setSaturation(saturation) }

    return android.graphics.ColorMatrix(brightnessM).apply {
        postConcat(contrastM)
        postConcat(saturationM)
        if (!com.beatraxus.app.colorgrade.ColorTune.isIdentity(hueDegrees, temperature)) {
            // Same hue + temperature matrix the FPS Booster shaders use, so both paths give the same picture.
            val m = com.beatraxus.app.colorgrade.ColorTune.matrix(hueDegrees, temperature)
            postConcat(android.graphics.ColorMatrix(floatArrayOf(
                m[0], m[1], m[2], 0f, 0f,
                m[3], m[4], m[5], 0f, 0f,
                m[6], m[7], m[8], 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )))
        }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun ColorGradingSection(uiState: VideoPlayerUiState, viewModel: VideoPlayerViewModel) {
    val mxOrange = themeAccentOr(Color(0xFFFF8F00))
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ColorSliderRow(
            label = "Brightness",
            value = uiState.colorBrightness,
            valueRange = -1f..1f,
            onValueChange = { viewModel.setColorGrading(it, uiState.colorContrast, uiState.colorSaturation) },
            mxOrange = mxOrange
        )
        ColorSliderRow(
            label = "Contrast",
            value = uiState.colorContrast,
            valueRange = 0f..2f,
            onValueChange = { viewModel.setColorGrading(uiState.colorBrightness, it, uiState.colorSaturation) },
            mxOrange = mxOrange
        )
        ColorSliderRow(
            label = "Saturation",
            value = uiState.colorSaturation,
            valueRange = 0f..2f,
            onValueChange = { viewModel.setColorGrading(uiState.colorBrightness, uiState.colorContrast, it) },
            mxOrange = mxOrange
        )
        ColorSliderRow(
            label = "Gamma",
            value = uiState.colorGamma,
            valueRange = 0.5f..2f,
            onValueChange = { viewModel.setColorExtras(it, uiState.colorHue, uiState.colorTemperature, uiState.colorSharpness) },
            mxOrange = mxOrange
        )
        ColorSliderRow(
            label = "Hue",
            value = uiState.colorHue,
            valueRange = -180f..180f,
            onValueChange = { viewModel.setColorExtras(uiState.colorGamma, it, uiState.colorTemperature, uiState.colorSharpness) },
            mxOrange = mxOrange,
            format = "%.0f\u00B0"
        )
        ColorSliderRow(
            label = "Color temperature (cool \u2194 warm)",
            value = uiState.colorTemperature,
            valueRange = -1f..1f,
            onValueChange = { viewModel.setColorExtras(uiState.colorGamma, uiState.colorHue, it, uiState.colorSharpness) },
            mxOrange = mxOrange
        )
        ColorSliderRow(
            label = "Sharpness",
            value = uiState.colorSharpness,
            valueRange = 0f..1f,
            onValueChange = { viewModel.setColorExtras(uiState.colorGamma, uiState.colorHue, uiState.colorTemperature, it) },
            mxOrange = mxOrange
        )
    }
}

@Composable
fun ColorSliderRow(label: String, value: Float, valueRange: ClosedFloatingPointRange<Float>, onValueChange: (Float) -> Unit, mxOrange: Color, format: String = "%.2f") {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Color.White.copy(0.7f), fontSize = 14.sp)
            Text(String.format(format, value), color = mxOrange, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(thumbColor = mxOrange, activeTrackColor = mxOrange, inactiveTrackColor = Color.White.copy(0.1f))
        )
    }
}

private fun formatAudioTrackSubtitleLine(track: VideoTrackInfo): String {
    val langStr = if (!track.language.isNullOrBlank()) {
        val loc = try { Locale.forLanguageTag(track.language) } catch (_: Exception) { null }
        val display = loc?.getDisplayLanguage(Locale.US)?.takeIf { it.isNotBlank() && !it.equals(track.language, ignoreCase = true) }
        display ?: track.language.uppercase(Locale.US)
    } else {
        null
    }

    val codecStr = when {
        track.format == MimeTypes.AUDIO_E_AC3 || track.format == MimeTypes.AUDIO_E_AC3_JOC -> "E-AC-3"
        track.format == MimeTypes.AUDIO_AC3 -> "AC-3"
        track.format == MimeTypes.AUDIO_DTS || track.format == MimeTypes.AUDIO_DTS_HD -> "DTS"
        track.format == MimeTypes.AUDIO_TRUEHD -> "TrueHD"
        track.format?.contains("flac", ignoreCase = true) == true -> "FLAC"
        track.format?.contains("alac", ignoreCase = true) == true -> "ALAC"
        track.format?.contains("mp4a", ignoreCase = true) == true || track.format?.contains("aac", ignoreCase = true) == true -> "AAC"
        track.format?.contains("opus", ignoreCase = true) == true -> "Opus"
        track.format?.contains("mpeg", ignoreCase = true) == true || track.format?.contains("mp3", ignoreCase = true) == true -> "MP3"
        !track.format.isNullOrBlank() -> track.format.substringAfter("/").uppercase(Locale.US)
        else -> null
    }

    val channelStr = when (track.channelCount) {
        6 -> "5.1"
        8 -> "7.1"
        2 -> "Stereo"
        1 -> "Mono"
        in 3..5, 7, in 9..16 -> "${track.channelCount} ch"
        else -> null
    }

    // The language is the row title now, so this line reads "E-AC-3 \u00B7 5.1 \u00B7 640 kbps" (or just the language when nothing else is known).
    val bitrateStr = track.bitrate.takeIf { it > 0 }?.let { "${it / 1000} kbps" }
    val parts = listOfNotNull(codecStr, channelStr, bitrateStr)
    return when {
        parts.isNotEmpty() -> parts.joinToString(" \u00B7 ")
        langStr != null -> langStr
        else -> "Audio Track"
    }
}

/**
 * Draws the auto-generated subtitle on the PlayerView's own subtitle layer, so it has the viewer's size, style and
 * position, while the player itself is never reloaded.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun OverlaySubtitleEffect(playerView: PlayerView?, viewModel: VideoPlayerViewModel) {
    val overlay by viewModel.subtitleController.overlaySubtitle.collectAsState()
    val player = viewModel.getPlayer()

    LaunchedEffect(playerView, player, overlay) {
        val subtitleView = playerView?.subtitleView ?: return@LaunchedEffect
        val current = overlay ?: return@LaunchedEffect
        val exo = player ?: return@LaunchedEffect

        var cues = emptyList<androidx.media3.common.text.Cue>()
        fun onItsVideo() = exo.currentMediaItem?.mediaId == current.videoId

        // The player sends an empty cue list after a seek; the overlay's line is put straight back.
        val listener = object : Player.Listener {
            override fun onCues(cueGroup: androidx.media3.common.text.CueGroup) {
                if (onItsVideo()) subtitleView.setCues(cues)
            }
        }
        exo.addListener(listener)
        android.util.Log.i(
            "SubtitleGen",
            "Drawing ${current.timeline.size} lines: onItsVideo=${onItsVideo()} view=${subtitleView.width}x${subtitleView.height} " +
                "shiftY=${subtitleView.translationY} alpha=${subtitleView.alpha}"
        )
        try {
            while (true) {
                val text = if (onItsVideo()) current.timeline.textAt(exo.currentPosition) else null
                val had = cues.isNotEmpty()
                cues = text?.let { listOf(androidx.media3.common.text.Cue.Builder().setText(it).build()) }.orEmpty()
                if (onItsVideo() || had) subtitleView.setCues(cues)
                kotlinx.coroutines.delay(100)
            }
        } finally {
            exo.removeListener(listener)
            subtitleView.setCues(emptyList<androidx.media3.common.text.Cue>())
        }
    }
}

/**
 * Applies the chosen aspect-ratio mode directly to PlayerView's content frame.
 * FIT / FILL / ZOOM use the video's real ratio; every mode with a [VideoAspectRatio.forcedRatio]
 * (4:3, 16:9, 16:10, 21:9, 2.35:1) forces the frame to that ratio. When the picture is rotated by 90 / 270 degrees
 * the video's real ratio is inverted first, so the same modes still fit / fill / zoom the rotated picture.
 */
@UnstableApi
private fun applyVideoAspect(view: PlayerView, mode: VideoAspectRatio, size: VideoSize, orientation: VideoOrientation) {
    val frame = view.findViewById<AspectRatioFrameLayout>(androidx.media3.ui.R.id.exo_content_frame)
        ?: return

    var natural = if (size.width > 0 && size.height > 0) {
        size.width * size.pixelWidthHeightRatio / size.height
    } else 0f
    if (natural > 0f && (size.unappliedRotationDegrees == 90 || size.unappliedRotationDegrees == 270)) {
        natural = 1f / natural
    }
    // A picture turned by 90 / 270 degrees is as tall as it was wide: the frame follows the rotated shape.
    if (natural > 0f && orientation.swapsAxes) {
        natural = 1f / natural
    }

    when (mode) {
        VideoAspectRatio.FIT -> {
            view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            if (natural > 0f) frame.setAspectRatio(natural)
        }
        VideoAspectRatio.FILL -> {
            // "Fill screen" must cover the complete PlayerView while preserving the source
            // aspect ratio. RESIZE_MODE_FILL stretches the picture (and can still expose
            // letterboxing from a constrained content frame); ZOOM scales past the bounds
            // and crops only the excess edges, like the fill/cover mode in modern players.
            view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            if (natural > 0f) frame.setAspectRatio(natural)
        }
        VideoAspectRatio.ZOOM -> {
            view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            if (natural > 0f) frame.setAspectRatio(natural)
        }
        VideoAspectRatio.FOUR_THREE,
        VideoAspectRatio.SIXTEEN_NINE,
        VideoAspectRatio.SIXTEEN_TEN,
        VideoAspectRatio.TWENTY_ONE_NINE,
        VideoAspectRatio.CINEMASCOPE -> {
            view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            mode.forcedRatio?.let { frame.setAspectRatio(it) }
        }
    }
}

private fun formatAudioDelay(delayMs: Int): String = if (delayMs > 0) "+$delayMs ms" else "$delayMs ms"

/** Shifts the sound against the picture: positive values play the audio later. */
@Composable
private fun AudioDelaySection(
    uiState: VideoPlayerUiState,
    viewModel: VideoPlayerViewModel
) {
    val enabled = !uiState.routeAudioToEngine && !uiState.isConnectingEngineRoute
    val delayMs = uiState.audioDelayMs
    val step = com.beatraxus.app.engine.VideoPlaybackTuning.AUDIO_DELAY_STEP_MS
    val active = delayMs != 0 && enabled
    val sliderRange = 2000f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(BxRadius.Lg))
            .background(Color.White.copy(alpha = 0.06f))
            .padding(horizontal = 20.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            if (enabled) "Positive = sound later than the picture"
            else "Not available while audio plays through the Audio Engine",
            color = Color.White.copy(0.6f),
            fontSize = 12.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))

        // Big read-out: always one line.
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = if (delayMs > 0) "+$delayMs" else "$delayMs",
                color = if (active) VpAmberSoft else Color.White,
                fontSize = 40.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                softWrap = false
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "ms",
                color = Color.White.copy(0.6f),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(bottom = 7.dp)
            )
        }
        Text(
            text = when {
                delayMs > 0 -> "Audio plays later"
                delayMs < 0 -> "Audio plays earlier"
                else -> "In sync"
            },
            color = Color.White.copy(0.55f),
            fontSize = 12.sp,
            maxLines = 1
        )

        Spacer(Modifier.height(6.dp))
        Slider(
            value = delayMs.toFloat().coerceIn(-sliderRange, sliderRange),
            onValueChange = { v ->
                if (enabled) viewModel.setAudioDelayMs((v / step).roundToInt() * step)
            },
            valueRange = -sliderRange..sliderRange,
            steps = (sliderRange * 2 / step).toInt() - 1,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = VpAmber,
                inactiveTrackColor = Color.White.copy(0.16f),
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DelayStepButton("-500", enabled, Modifier.weight(1f)) { viewModel.adjustAudioDelayMs(-500) }
            DelayStepButton("-$step", enabled, Modifier.weight(1f)) { viewModel.adjustAudioDelayMs(-step) }
            DelayStepButton(null, enabled && delayMs != 0, Modifier.weight(1f), highlight = true) {
                viewModel.setAudioDelayMs(0)
            }
            DelayStepButton("+$step", enabled, Modifier.weight(1f)) { viewModel.adjustAudioDelayMs(step) }
            DelayStepButton("+500", enabled, Modifier.weight(1f)) { viewModel.adjustAudioDelayMs(500) }
        }
    }
}

/** One fixed-height pill of the delay row. A null [label] draws the reset icon. Text never wraps. */
@Composable
private fun DelayStepButton(
    label: String?,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(BxRadius.Md)
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(shape)
            .background(if (highlight && enabled) VpAmber.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f))
            .border(
                1.dp,
                if (highlight && enabled) VpAmberSoft.copy(alpha = 0.7f) else Color.Transparent,
                shape
            )
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (label == null) {
            Icon(
                Icons.Rounded.RestartAlt,
                contentDescription = "Reset audio delay",
                tint = if (highlight && enabled) VpAmberSoft else Color.White,
                modifier = Modifier.size(22.dp)
            )
        } else {
            Text(
                text = label,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip
            )
        }
    }
}


/** Round 44dp glass button used in the option-sheet header (extract, add, close). */
@Composable
private fun SheetCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = Color.White,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.08f))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(22.dp))
    }
}

/** 1.25 -> "1.25", 1.0 -> "1", 0.5 -> "0.5" (no trailing zeros). */
private fun formatSpeedValue(speed: Float): String =
    String.format(Locale.US, "%.2f", speed).trimEnd('0').trimEnd('.')

/** Language display name of an audio track ("Tamil"), falling back to the track's own name. */
private fun audioTrackTitle(track: VideoTrackInfo): String {
    if (track.isExternal || track.language.isNullOrBlank()) return track.name
    val loc = try { Locale.forLanguageTag(track.language) } catch (_: Exception) { null }
    return loc?.getDisplayLanguage(Locale.getDefault())?.takeIf { it.isNotBlank() && !it.equals(track.language, ignoreCase = true) }
        ?: track.name
}

/** Two-letter badge for an audio track: language code (TA, EN, HI) or the first letters of its name. */
private fun audioTrackBadge(track: VideoTrackInfo): String {
    val code = track.language?.takeIf { it.isNotBlank() && !track.isExternal }
        ?.substringBefore('-')?.take(2)
    return (code ?: track.name.filter { it.isLetter() }.take(2)).uppercase(Locale.getDefault()).ifBlank { "AU" }
}

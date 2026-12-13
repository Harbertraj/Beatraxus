package com.beatraxus.app

import android.Manifest
import android.app.Activity
import android.content.ComponentName

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Bundle
import android.os.IBinder
import android.os.SystemClock
import android.view.Display
import android.view.Choreographer
import android.util.Log
import java.security.MessageDigest
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import com.beatraxus.app.perf.RefreshRateManager
import kotlinx.coroutines.launch
import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.zIndex
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.google.api.services.drive.DriveScopes

import com.beatraxus.app.R
import com.beatraxus.app.theme.themeAccent
import com.beatraxus.app.theme.themeAccentSecondary
import com.beatraxus.app.repository.DriveAccount
import com.beatraxus.app.service.AudioPlaybackService
import com.beatraxus.app.ui.screens.APP_OPEN_EXIT_FADE_MS
import com.beatraxus.app.ui.screens.AppOpenScreen
import com.beatraxus.app.ui.screens.AppOpenSplashState
import com.beatraxus.app.ui.screens.MainScreen
import com.beatraxus.app.ui.screens.SettingsScreen
import com.beatraxus.app.ui.screens.WelcomeScreen
import com.beatraxus.app.ui.screens.VideoPlayerScreen
import com.beatraxus.app.viewmodel.VideoPlayerViewModel
import com.beatraxus.app.viewmodel.VideoPlayerViewModelFactory
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.util.UnstableApi

import com.beatraxus.app.ui.components.dsp.DspScreen
import androidx.compose.ui.Modifier
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalView
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.beatraxus.app.addons.AddonManager
import com.beatraxus.app.addons.MediaServerAddon
import com.beatraxus.app.perf.FrameJankMonitor
import com.beatraxus.app.ui.theme.BeatraxusTheme
import com.beatraxus.app.viewmodel.PlayerViewModel
import com.beatraxus.app.viewmodel.PlayerViewModelFactory

/** Upper bound on how long the system splash screen may wait for the initial library load. */
private const val SPLASH_MAX_WAIT_MS = 3_000L

class MainActivity : FragmentActivity() {

    private val viewModel: PlayerViewModel by viewModels {
        PlayerViewModelFactory(application)
    }

    private var serviceBound = false
    // True from a successful bindService() until unbindService(), even before onServiceConnected
    // fires. Tracking only serviceBound leaked the connection when the activity was stopped before
    // the service answered (e.g. the user repeatedly re-opening a slow-starting app).
    private var bindRequested = false
    private lateinit var frameJankMonitor: FrameJankMonitor

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val localBinder = binder as? AudioPlaybackService.LocalBinder
            localBinder?.getService()?.let { service ->
                viewModel.attachService(service)
                serviceBound = true
                // AudioPlaybackService.onCreate (a big main-thread job) is done: the app-open animation may start.
                AppOpenSplashState.serviceReady = true
            }
        }
        override fun onServiceDisconnected(name: ComponentName?) {
            serviceBound = false
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        val videoPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_VIDEO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

        if (results[audioPermission] == true || results[videoPermission] == true) {
            Log.d("MainActivity", "Storage permissions granted, loading library")
            val action = viewModel.pendingPermissionAction
            if (action == null) {
                viewModel.loadLibrary()
                viewModel.loadVideos()
            } else {
                action.invoke()
            }
        } else {
            viewModel.onPermissionDenied()
        }
        viewModel.pendingPermissionAction = null
    }

    /**
     * Pins the window to the refresh rate chosen in Settings > Appearance > Refresh Rate (default: the panel's
     * highest rate at its current resolution). Without this many devices (ColorOS/OxygenOS in particular) keep an
     * app that does not request it at 60 Hz even on a 120 Hz screen, which made every animation look like it was
     * running on a 60 Hz display.
     */
    private fun requestHighestRefreshRate() {
        RefreshRateManager.applyTo(window, this)
    }

    // Some systems move the panel back to a lower mode (power saver, screen on/off, another app). When the display
    // changes, the window asks for its mode again; applyTo() does nothing if the request is already in place.
    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) {}
        override fun onDisplayRemoved(displayId: Int) {}
        override fun onDisplayChanged(displayId: Int) {
            if (displayId == Display.DEFAULT_DISPLAY) requestHighestRefreshRate()
        }
    }
    private var displayListenerRegistered = false

    override fun onStart() {
        super.onStart()
        requestHighestRefreshRate()
        if (!displayListenerRegistered) {
            (getSystemService(DISPLAY_SERVICE) as? DisplayManager)?.registerDisplayListener(displayListener, Handler(Looper.getMainLooper()))
            displayListenerRegistered = true
        }
        // The jank logger posts a frame callback on every frame; it is only useful (and only paid for) in debuggable builds.
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) frameJankMonitor.start()
        // AudioPlaybackService.onCreate() runs on the main thread (audio engine, media session, ...).
        // Doing that during the first frames makes the app-open animation stutter, so start it once
        // the first frames are on screen. A few frames later is still far inside the system's
        // 5 s startForeground() window.
        serviceStartPending = true
        window.decorView.post {
            Choreographer.getInstance().postFrameCallback {
                Choreographer.getInstance().postFrameCallback { startAudioServiceIfNeeded() }
            }
        }
        
        viewModel.reloadVideosIfEmpty()
    }

    override fun onResume() {
        super.onResume()
        viewModel.handleDropboxAuth()
    }

    /**
     * Logs the SHA-1 / SHA-256 fingerprint of the certificate that actually signed
     * THIS running build (whatever that is — local debug key, local release key, a
     * CI-built key, or a key Google Play re-signed the app with). Google Sign-In
     * (used for Drive) fails with ApiException status 10 (DEVELOPER_ERROR) unless
     * this exact fingerprint is registered as an "Android" OAuth 2.0 Client ID for
     * package `com.beatraxus.app` in Google Cloud Console. Telegram (API ID/hash)
     * and Last.fm (custom URI scheme callback) do NOT check this at all, which is
     * exactly why they can work while Drive alone fails.
     *
     * Filter Logcat for tag "SigningCert" (works in release builds too — logcat
     * isn't gated by isDebuggable).
     */
    private fun logSigningCertFingerprints() {
        try {
            @Suppress("DEPRECATION")
            val signatures: Array<android.content.pm.Signature>? =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val info = packageManager.getPackageInfo(
                        packageName, PackageManager.GET_SIGNING_CERTIFICATES
                    ).signingInfo
                    if (info?.hasMultipleSigners() == true) info.apkContentsSigners else info?.signingCertificateHistory
                } else {
                    packageManager.getPackageInfo(packageName, PackageManager.GET_SIGNATURES).signatures
                }

            signatures?.forEachIndexed { index, signature ->
                val certBytes = signature.toByteArray()
                val sha1 = MessageDigest.getInstance("SHA-1").digest(certBytes)
                    .joinToString(":") { "%02X".format(it) }
                val sha256 = MessageDigest.getInstance("SHA-256").digest(certBytes)
                    .joinToString(":") { "%02X".format(it) }
                Log.i("SigningCert", "── signer #$index for $packageName ──")
                Log.i("SigningCert", "SHA-1:   $sha1")
                Log.i("SigningCert", "SHA-256: $sha256")
            }
            if (signatures.isNullOrEmpty()) {
                Log.w("SigningCert", "No signing certificates found for $packageName")
            }
        } catch (e: Exception) {
            Log.e("SigningCert", "Failed to read signing certificate", e)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)

        // A brand-new Activity (savedInstanceState == null) means the app was opened fresh: first
        // launch, or reopened after being swiped away from recents. The process can survive that
        // swipe because AudioPlaybackService has stopWithTask="false", so the process-wide flag
        // would still say "already shown". Reset it so the app-open screen plays again. Rotation /
        // config changes and process-death restores come with a non-null bundle and are left alone.
        if (savedInstanceState == null) AppOpenSplashState.reset()
        
        // See Logcat tag "SigningCert" — compare against Google Cloud Console. Runs on a background
        // thread: it is a PackageManager IPC plus hashing and must not delay the first frame.
        Thread({ logSigningCertFingerprints() }, "SigningCertLog").start()
        frameJankMonitor = FrameJankMonitor("BeatraxusFrameMonitor")

        // The system splash is NOT held while the library loads any more. Holding it (up to 3 s) kept the static logo
        // on screen and made the app feel stuck before the app-open animation even started. The library now loads in
        // the background while the app-open animation plays, so the animation starts on the first frame.

        // Remove splash screen exit animation so app opens immediately without logo scale/fade animation
        splashScreen.setOnExitAnimationListener { splashProvider ->
            splashProvider.remove()
        }

        // Tablets and unfolded foldables are not locked to portrait (the manifest lock is for phones).
        applyLargeScreenOrientationPolicy()

        // Enable edge-to-edge
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT

        // Only on a fresh launch: after a recreation the same intent would start the file again.
        if (savedInstanceState == null) handleIntent(intent)

        // A refresh rate picked in Settings applies at once; the saved choice is loaded off the main thread at startup.
        lifecycleScope.launch {
            RefreshRateManager.selected.collect { requestHighestRefreshRate() }
        }

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val currentFontFamily = remember(uiState.appearance.selectedFontId) {
                com.beatraxus.app.ui.theme.FontRepository.getFontFamily(uiState.appearance.selectedFontId)
            }
            BeatraxusTheme(
                fontFamily = currentFontFamily,
                themeAccent = uiState.appearance.themeAccent,
                themeAccentSecondary = uiState.appearance.themeAccentSecondary,
                activeTheme = uiState.appearance.activeTheme
            ) {
                androidx.compose.runtime.CompositionLocalProvider(
                    com.beatraxus.app.ui.components.LocalToggleStyle provides uiState.appearance.toggleStyle,
                    com.beatraxus.app.ui.components.LocalSliderStyle provides uiState.appearance.sliderStyle
                ) {
                    BeatraxusApp(
                        viewModel = viewModel,
                        onRequestPermissions = { action -> requestPermissions(action) }
                    )
                    val pendingThemeLink by com.beatraxus.app.theme.ThemeInbox.pending.collectAsStateWithLifecycle()
                    pendingThemeLink?.let { com.beatraxus.app.ui.screens.ThemeImportDialog(it) }
                    com.beatraxus.app.ui.components.UpdateAvailableHost()
                }
            }
        }

        // Start library loading after the first frame is drawn to avoid UI jank on startup
        window.decorView.post {
            // Cast discovery is heavy: start it once the app-open screen is done + 5s delay.
            lifecycleScope.launch {
                AppOpenSplashState.awaitMainScreen(settleMs = 5000L)
                com.beatraxus.app.cast.CastManager.initialize(this@MainActivity) { error ->
                    viewModel.setCastErrorMessage(error)
                }
            }
            if (!viewModel.uiState.value.isFirstRun) {
                // Immediately check permissions and load library to let splash screen dismiss as soon as DB is ready
                checkAndRequestPermissions()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // A song or video sent from another app while Beatraxus is already running: play the app-open screen
        // first, as a normal launch does (it is reset before the intent is handled, so Now Playing waits for it).
        if (isExternalMediaIntent(intent)) AppOpenSplashState.requestReplay()
        handleIntent(intent)
    }

    /** The address an ACTION_VIEW / ACTION_SEND intent points to, or null for any other intent. */
    private fun intentUri(intent: Intent?): Uri? {
        if (intent == null) return null
        if (intent.action != Intent.ACTION_VIEW && intent.action != Intent.ACTION_SEND) return null
        return if (intent.action == Intent.ACTION_SEND) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
            }
        } else {
            intent.data
        }
    }

    /** True when another app asked Beatraxus to play an audio or video file. */
    private fun isExternalMediaIntent(intent: Intent?): Boolean {
        val uri = intentUri(intent) ?: return false
        if (uri.scheme == "beatraxus") return false
        val type = intent?.type ?: contentResolver.getType(uri)
        val text = uri.toString()
        return type?.startsWith("audio/") == true || type?.startsWith("video/") == true ||
            listOf(".mp3", ".flac", ".wav", ".m4a", ".mp4", ".mkv", ".avi", ".mov", ".webm").any { text.endsWith(it, true) }
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getBooleanExtra("open_now_playing", false) == true) {
            viewModel.setShowFullPlayer(true)
        }

        // Handle Last.fm auth callback and external audio VIEW/SEND intents
        if (intent?.action == Intent.ACTION_VIEW || intent?.action == Intent.ACTION_SEND) {
            val uri = intentUri(intent)

            if (uri != null) {
                if (uri.scheme == "beatraxus" && uri.host == "lastfm") {
                    val token = uri.getQueryParameter("token")
                    if (token != null && viewModel.isPendingLastFmAuthRequest()) {
                        viewModel.fetchLastFmSession(token)
                    } else {
                        Log.w("MainActivity", "Ignoring unsolicited lastfm callback intent")
                    }
                } else if (uri.scheme == "beatraxus" && uri.host == "theme") {
                    // Shared theme. Never applied silently: the UI shows a preview and asks first.
                    com.beatraxus.app.theme.ThemeInbox.offer(uri.toString())
                } else {
                    // Check if it's an audio file/content
                    val type = intent.type ?: contentResolver.getType(uri)
                    if (type?.startsWith("audio/") == true ||
                        uri.toString().endsWith(".mp3", true) ||
                        uri.toString().endsWith(".flac", true) ||
                        uri.toString().endsWith(".wav", true) ||
                        uri.toString().endsWith(".m4a", true)) {
                        viewModel.playExternalUri(uri)
                    } else if (type?.startsWith("video/") == true ||
                        uri.toString().endsWith(".mp4", true) ||
                        uri.toString().endsWith(".mkv", true) ||
                        uri.toString().endsWith(".avi", true) ||
                        uri.toString().endsWith(".mov", true) ||
                        uri.toString().endsWith(".webm", true)) {
                        viewModel.playExternalVideoUri(uri, type)
                    } else if (type == "application/json" || uri.toString().endsWith(".json", true)) {
                        try {
                            contentResolver.openInputStream(uri)?.use { input ->
                                val json = input.bufferedReader().readText()
                                val presets = com.beatraxus.app.utils.PresetExporter.parseJson(json)
                                if (presets != null && presets.isNotEmpty()) {
                                    viewModel.importEqPresets(presets)
                                }
                            }
                        } catch (e: Exception) {
                            Log.e("MainActivity", "JSON import failed", e)
                        }
                    }
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) requestHighestRefreshRate()
    }

    override fun onStop() {
        super.onStop()
        frameJankMonitor.stop()
        if (displayListenerRegistered) {
            (getSystemService(DISPLAY_SERVICE) as? DisplayManager)?.unregisterDisplayListener(displayListener)
            displayListenerRegistered = false
        }
        serviceStartPending = false
        if (bindRequested) {
            try {
                unbindService(serviceConnection)
            } catch (e: IllegalArgumentException) {
                Log.w("MainActivity", "unbindService: connection was not registered", e)
            }
            bindRequested = false
            serviceBound = false
        }
    }

    private var serviceStartPending = false

    private fun startAudioServiceIfNeeded() {
        if (!serviceStartPending || isFinishing || isDestroyed) return
        if (!lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) return
        serviceStartPending = false
        startAudioService()
        bindAudioService()
    }

    private fun startAudioService() {
        val intent = Intent(this, AudioPlaybackService::class.java)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
        } catch (e: Exception) {
            // e.g. ForegroundServiceStartNotAllowedException when the system decides the app is
            // not allowed to start a foreground service right now. bindService() below still
            // creates the service, so the UI keeps working instead of the app crashing.
            Log.e("MainActivity", "Could not start AudioPlaybackService as a foreground service", e)
        }
    }

    private fun bindAudioService() {
        if (bindRequested) return
        val intent = Intent(this, AudioPlaybackService::class.java)
        bindRequested = bindService(intent, serviceConnection, BIND_AUTO_CREATE)
        // No service is going to answer: do not make the app-open animation wait for it.
        if (!bindRequested) AppOpenSplashState.serviceReady = true
    }

    fun requestPermissions(onPermissionGranted: (() -> Unit)? = null) {
        val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        val videoPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_VIDEO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

        val hasAudio = ContextCompat.checkSelfPermission(this, audioPermission) == PackageManager.PERMISSION_GRANTED
        val hasVideo = ContextCompat.checkSelfPermission(this, videoPermission) == PackageManager.PERMISSION_GRANTED

        // If BOTH are already granted, just trigger actions and return
        if (hasAudio && hasVideo) {
            if (onPermissionGranted == null) {
                viewModel.loadLibrary()
                viewModel.loadVideos()
            } else {
                onPermissionGranted()
            }
            return
        }

        viewModel.pendingPermissionAction = onPermissionGranted

        val permissions = mutableListOf<String>()
        if (!hasAudio) permissions.add(audioPermission)
        if (!hasVideo) permissions.add(videoPermission)
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                permissions.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.NEARBY_WIFI_DEVICES) != PackageManager.PERMISSION_GRANTED) {
                permissions.add(Manifest.permission.NEARBY_WIFI_DEVICES)
            }
        }
        
        if (permissions.isNotEmpty()) {
            permissionLauncher.launch(permissions.toTypedArray())
        } else {
            // This case handles if permissions were somehow granted between the checks
            if (onPermissionGranted == null) {
                viewModel.loadLibrary()
                viewModel.loadVideos()
            } else {
                onPermissionGranted()
            }
        }
    }

    private fun checkAndRequestPermissions() {
        val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        val videoPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_VIDEO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

        val hasAudio = ContextCompat.checkSelfPermission(this, audioPermission) == PackageManager.PERMISSION_GRANTED
        val hasVideo = ContextCompat.checkSelfPermission(this, videoPermission) == PackageManager.PERMISSION_GRANTED

        if (hasAudio && hasVideo) {
            viewModel.loadLibrary()
            viewModel.loadVideos()
        } else {
            requestPermissions()
        }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        // A foldable was opened or closed: the screen may have crossed the phone / tablet line.
        applyLargeScreenOrientationPolicy()
    }

    /**
     * The manifest locks the app to portrait, which is right for phones but leaves a narrow strip on a tablet or an
     * unfolded foldable. On a large screen the lock is lifted; folding back to a phone-sized screen restores it.
     * Only the two states this function itself sets are touched, so the video player's own orientation is left alone.
     */
    private fun applyLargeScreenOrientationPolicy() {
        val large = com.beatraxus.app.util.AdaptiveLayout.isLargeScreen(resources.configuration.smallestScreenWidthDp)
        val current = requestedOrientation
        if (large && current == android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT) {
            requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        } else if (!large && current == android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) {
            requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
    }
}

fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

sealed class Screen(val route: String) {
    object Main      : Screen("main")
    object Settings  : Screen("settings")
    object Dsp             : Screen("dsp")
    object PlayTogether    : Screen("play_together")
    object Inspector       : Screen("inspector")
    object StreamingAddons : Screen("streaming_addons")
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun BeatraxusApp(
    viewModel: PlayerViewModel,
    onRequestPermissions: (onGranted: () -> Unit) -> Unit
) {
    val navController = rememberNavController()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        uri?.let {
            context.contentResolver.takePersistableUriPermission(
                it,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            viewModel.addMusicFolder(it.toString())
        }
        viewModel.consumeFolderPickerTrigger()
    }

    val videoFolderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        uri?.let {
            context.contentResolver.takePersistableUriPermission(
                it,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            viewModel.addVideoFolder(it.toString())
        }
        viewModel.consumeVideoFolderPickerTrigger()
    }

    val driveSignInOptions = remember {
        // NOTE: requestIdToken() intentionally removed. It requires a separate
        // "Web application" type OAuth client ID (GOOGLE_WEB_CLIENT_ID) that is
        // easy to misconfigure or leave inconsistent across machines/CI (it lives
        // in the gitignored local.properties), and it was causing DEVELOPER_ERROR
        // (status 10) failures independent of the SHA-1/package-based Android
        // OAuth client check. Drive access here only needs the account email and
        // the Drive scopes below — no ID token is required for that.
        GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestScopes(Scope(DriveScopes.DRIVE_READONLY), Scope(DriveScopes.DRIVE_METADATA_READONLY))
            .build()
    }

    val googleSignInClient = remember(context, driveSignInOptions) {
        val activity = context.findActivity()
        if (activity != null) {
            GoogleSignIn.getClient(activity, driveSignInOptions)
        } else {
            // Fallback for non-activity context, though it shouldn't happen in MainActivity
            GoogleSignIn.getClient(context, driveSignInOptions)
        }
    }

    val driveAccountLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        Log.i("MainActivity", "Drive account launcher result: ${result.resultCode}")

        // Even if not RESULT_OK, try to get the account/task to see if there's an error status
        val task = result.data?.let { GoogleSignIn.getSignedInAccountFromIntent(it) }

        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            try {
                val account = task?.getResult(ApiException::class.java)
                Log.d("MainActivity", "Google sign in success: ${account?.email}")
                if (account != null && account.email != null) {
                    viewModel.addDriveAccount(DriveAccount(
                        account.email!!,
                        account.displayName ?: "Google Drive",
                        account.photoUrl?.toString(),
                        true
                    ))
                } else {
                    Log.e("MainActivity", "Google account or email is null")
                    viewModel.setErrorMessage("Sign in failed: Account information missing")
                }
            } catch (e: ApiException) {
                Log.e("MainActivity", "Google sign in failed: status code = ${e.statusCode}", e)
                viewModel.setErrorMessage("Google sign in failed: status code ${e.statusCode}")
            } catch (e: Exception) {
                Log.e("MainActivity", "Unexpected error during Google sign in", e)
                viewModel.setErrorMessage("Sign in error: ${e.localizedMessage}")
            }
        } else {
            // Handle failure/cancel
            if (task != null) {
                try {
                    task.getResult(ApiException::class.java)
                } catch (e: ApiException) {
                    Log.e("MainActivity", "Google sign in error status: ${e.statusCode}")
                    val message = if (e.statusCode == com.google.android.gms.common.api.CommonStatusCodes.DEVELOPER_ERROR) {
                        "Sign in failed (DEVELOPER_ERROR). The SHA-1 fingerprint of the certificate signing THIS build " +
                                "isn't registered as an Android OAuth client in Google Cloud Console for com.beatraxus.app. " +
                                "If this build was installed from Play, register the SHA-1 shown under Play Console > " +
                                "Setup > App integrity (Play App Signing key) — it differs from your local upload/release key."
                    } else {
                        "Sign in failed: Status code ${e.statusCode}."
                    }
                    viewModel.setErrorMessage(message)
                    return@rememberLauncherForActivityResult
                } catch (e: Exception) {
                    Log.e("MainActivity", "Error parsing sign in result", e)
                }
            }

            if (result.resultCode == Activity.RESULT_CANCELED) {
                Log.d("MainActivity", "Google sign in canceled by user or failed internally")
            } else {
                Log.e("MainActivity", "Google sign in failed. Code: ${result.resultCode}")
                viewModel.setErrorMessage("Google sign in failed (Code: ${result.resultCode})")
            }
        }
    }

    val authRecoveryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        Log.d("MainActivity", "Auth recovery result: ${result.resultCode}")
        if (result.resultCode == Activity.RESULT_OK) {
            // Retry scan for all enabled accounts
            uiState.driveAccounts.filter { it.enabled }.forEach { account ->
                viewModel.scanDriveAccount(account.email)
            }
        } else {
            Log.e("MainActivity", "Auth recovery failed or canceled. Code: ${result.resultCode}")
        }
        viewModel.consumeAuthRecoveryIntent()
    }

    LaunchedEffect(uiState.authRecoveryIntent) {
        uiState.authRecoveryIntent?.let { intent ->
            authRecoveryLauncher.launch(intent)
        }
    }

    LaunchedEffect(uiState.triggerFolderPicker) {
        if (uiState.triggerFolderPicker) {
            folderPickerLauncher.launch(null)
        }
    }

    LaunchedEffect(uiState.triggerVideoFolderPicker) {
        if (uiState.triggerVideoFolderPicker) {
            videoFolderPickerLauncher.launch(null)
        }
    }

    // The first frame must be cheap: the system splash (logo) stays up until it is drawn. Composing the
    // whole main screen is the biggest main-thread job of a cold start, so it must not happen while the
    // app-open animation is moving. The animation eases to rest at its "calm point" and asks for the main UI
    // (onReachedCalm below); the animation then waits, parked on a still frame, until the composition has been
    // laid out and drawn (AppOpenSplashState.contentSettled) and only then fades out. Library loading, the audio
    // service and everything else keep running in the background the whole time.
    // (First run and warm starts skip the animation, so they compose the content immediately.)
    val playAppOpen = remember { !AppOpenSplashState.shown && !uiState.isFirstRun }
    var contentReady by remember { mutableStateOf(!playAppOpen) }

    // A video opened from a file manager arrives while the app-open screen is still showing (cold start), i.e.
    // before the NavHost has a graph. Navigating then threw and closed the app, so wait for the graph first.
    LaunchedEffect(uiState.navigateToVideoPlayer, contentReady) {
        val videoId = uiState.navigateToVideoPlayer ?: return@LaunchedEffect
        if (!contentReady) return@LaunchedEffect
        val graphReady = kotlinx.coroutines.withTimeoutOrNull(5000L) {
            while (navController.currentBackStackEntry == null) kotlinx.coroutines.delay(50L)
            true
        } == true
        if (graphReady) {
            try {
                navController.navigate("video_player/$videoId")
            } catch (e: Exception) {
                Log.e("MainActivity", "Could not open the video player", e)
            }
        }
        viewModel.consumeVideoNavigation()
    }
    if (!contentReady) {
        // Safety net: if the animation never reaches its calm point, still show the app.
        LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(7000L)
            contentReady = true
        }
        LaunchedEffect(AppOpenSplashState.shown) {
            if (AppOpenSplashState.shown) {
                contentReady = true
            }
        }
    }
    if (contentReady) {
        LaunchedEffect(Unit) {
            // NavHost + MainScreen were composed in the frame that just ran. Let their first measure / layout /
            // draw frames go by, then tell the app-open screen the heavy part is over.
            androidx.compose.runtime.withFrameNanos { }
            androidx.compose.runtime.withFrameNanos { }
            AppOpenSplashState.contentSettled = true
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (contentReady) NavHost(
            navController = navController,
            startDestination = if (uiState.isFirstRun) "welcome" else Screen.Main.route
        ) {
            composable(
                "welcome",
                exitTransition = {
                    fadeOut(tween(500)) + scaleOut(targetScale = 0.9f, animationSpec = tween(500))
                }
            ) {
                WelcomeScreen(
                    viewModel = viewModel,
                    onEnterFlow = onRequestPermissions,
                    onFinish = {
                        if (navController.currentBackStackEntry?.destination?.route == "welcome") {
                            viewModel.setFirstRunComplete()
                            navController.navigate(Screen.Main.route) {
                                popUpTo("welcome") { inclusive = true }
                            }
                        }
                    }
                )
            }
            composable(
                Screen.Main.route,
                enterTransition = {
                    if (initialState.destination.route == "welcome") {
                        fadeIn(tween(800, easing = FastOutSlowInEasing)) +
                                scaleIn(initialScale = 1.1f, animationSpec = tween(800, easing = FastOutSlowInEasing))
                    } else {
                        fadeIn(tween(400, easing = FastOutSlowInEasing)) +
                                slideIntoContainer(
                                    towards = AnimatedContentTransitionScope.SlideDirection.End,
                                    animationSpec = tween(400, easing = FastOutSlowInEasing)
                                )
                    }
                },
                exitTransition = {
                    val toSettings = targetState.destination.route == Screen.Settings.route
                    val toDsp = targetState.destination.route == Screen.Dsp.route
                    if (toSettings || toDsp) {
                        // Settings and Dsp slide over Main, so Main stays still and fades slightly
                        fadeOut(tween(400))
                    } else {
                        fadeOut(tween(400, easing = FastOutSlowInEasing)) +
                                slideOutOfContainer(
                                    towards = AnimatedContentTransitionScope.SlideDirection.Start,
                                    animationSpec = tween(400, easing = FastOutSlowInEasing)
                                )
                    }
                },
                popEnterTransition = {
                    val fromSettings = initialState.destination.route == Screen.Settings.route
                    val fromDsp = initialState.destination.route == Screen.Dsp.route
                    if (fromSettings || fromDsp) {
                        // Main just fades back in, sitting still
                        fadeIn(tween(400))
                    } else {
                        fadeIn(tween(400, easing = FastOutSlowInEasing)) +
                                slideIntoContainer(
                                    towards = AnimatedContentTransitionScope.SlideDirection.End,
                                    animationSpec = tween(400, easing = FastOutSlowInEasing)
                                )
                    }
                }
            ) {
                com.beatraxus.app.ui.theme.ProvideIconStyle(uiState.appearance.mainIconStyle) {
                    MainScreen(
                    viewModel            = viewModel,
                    onNavigateToSettings = { navController.navigate(Screen.Settings.route) },
                    onNavigateToDsp      = { navController.navigate(Screen.Dsp.route) },
                    onNavigateToPlayTogether = { navController.navigate(Screen.PlayTogether.route) },
                    onNavigateToInspector = { songId -> navController.navigate("inspector/$songId") },
                    onRequestPermissions = onRequestPermissions
                )
                }
            }
            composable(
                Screen.PlayTogether.route,
                enterTransition = {
                    slideIntoContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.Start,
                        animationSpec = tween(400, easing = FastOutSlowInEasing)
                    ) + fadeIn(tween(400))
                },
                exitTransition = {
                    slideOutOfContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.Start,
                        animationSpec = tween(400, easing = FastOutSlowInEasing)
                    ) + fadeOut(tween(400))
                },
                popEnterTransition = {
                    slideIntoContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.End,
                        animationSpec = tween(400, easing = FastOutSlowInEasing)
                    ) + fadeIn(tween(400))
                },
                popExitTransition = {
                    slideOutOfContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.End,
                        animationSpec = tween(400, easing = FastOutSlowInEasing)
                    ) + fadeOut(tween(400))
                }
            ) {
                com.beatraxus.app.ui.screens.PlayTogetherScreen(
                    viewModel = viewModel,
                    onBack = { navController.safePopBack() }
                )
            }
            composable(
                Screen.Settings.route,
                enterTransition = {
                    // Opens from the RIGHT edge
                    slideIntoContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.Start,
                        animationSpec = tween(400, easing = FastOutSlowInEasing)
                    ) + fadeIn(tween(400))
                },
                exitTransition = {
                    slideOutOfContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.Start,
                        animationSpec = tween(400, easing = FastOutSlowInEasing)
                    ) + fadeOut(tween(400))
                },
                popEnterTransition = {
                    slideIntoContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.End,
                        animationSpec = tween(400, easing = FastOutSlowInEasing)
                    ) + fadeIn(tween(400))
                },
                popExitTransition = {
                    // Closes back out through the RIGHT edge
                    slideOutOfContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.End,
                        animationSpec = tween(400, easing = FastOutSlowInEasing)
                    ) + fadeOut(tween(400))
                }
            ) {
                com.beatraxus.app.ui.theme.ProvideIconStyle(uiState.appearance.settingsIconStyle) {
                    SettingsScreen(
                    playerViewModel = viewModel,
                    onBack    = { navController.safePopBack() },
                    onNavigateToDsp = { navController.navigate(Screen.Dsp.route) },
                    onNavigateToStreamingAddons = { navController.navigate(Screen.StreamingAddons.route) },
                    onRequestGDriveAccount = {
                        googleSignInClient.signOut().addOnCompleteListener {
                            try {
                                driveAccountLauncher.launch(googleSignInClient.signInIntent)
                            } catch (e: Exception) {
                                Log.e("MainActivity", "Failed to launch sign-in intent", e)
                                viewModel.setErrorMessage("Could not start Google Sign-In")
                            }
                        }
                    }
                )
                }
            }
            composable(
                Screen.Dsp.route,
                enterTransition = {
                    slideIntoContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.Start,
                        animationSpec = tween(400, easing = FastOutSlowInEasing)
                    ) + fadeIn(tween(400))
                },
                exitTransition = {
                    slideOutOfContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.Start,
                        animationSpec = tween(400, easing = FastOutSlowInEasing)
                    ) + fadeOut(tween(400))
                },
                popEnterTransition = {
                    slideIntoContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.End,
                        animationSpec = tween(400, easing = FastOutSlowInEasing)
                    ) + fadeIn(tween(400))
                },
                popExitTransition = {
                    slideOutOfContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.End,
                        animationSpec = tween(400, easing = FastOutSlowInEasing)
                    ) + fadeOut(tween(400))
                }
            ) {
                com.beatraxus.app.ui.theme.ProvideIconStyle(uiState.appearance.dspIconStyle) {
                    DspScreen(
                    viewModel = viewModel,
                    onBack = {
                        navController.safePopBack()
                    }
                )
                }
            }
            composable(
                Screen.StreamingAddons.route,
                enterTransition = {
                    slideIntoContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.Start,
                        animationSpec = tween(400, easing = FastOutSlowInEasing)
                    ) + fadeIn(tween(400))
                },
                exitTransition = {
                    slideOutOfContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.Start,
                        animationSpec = tween(400, easing = FastOutSlowInEasing)
                    ) + fadeOut(tween(400))
                },
                popEnterTransition = {
                    slideIntoContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.End,
                        animationSpec = tween(400, easing = FastOutSlowInEasing)
                    ) + fadeIn(tween(400))
                },
                popExitTransition = {
                    slideOutOfContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.End,
                        animationSpec = tween(400, easing = FastOutSlowInEasing)
                    ) + fadeOut(tween(400))
                }
            ) {
                com.beatraxus.app.ui.screens.StreamingAddonsScreen(
                    playerViewModel = viewModel,
                    onBack = { navController.safePopBack() },
                    onNavigateToBrowse = { addonId -> navController.navigate("addon_browse/$addonId") }
                )
            }
            composable(
                "addon_browse/{addonId}",
                arguments = listOf(navArgument("addonId") { type = NavType.StringType }),
                enterTransition = {
                    slideIntoContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.Start,
                        animationSpec = tween(400, easing = FastOutSlowInEasing)
                    ) + fadeIn(tween(400))
                },
                exitTransition = {
                    slideOutOfContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.Start,
                        animationSpec = tween(400, easing = FastOutSlowInEasing)
                    ) + fadeOut(tween(400))
                },
                popEnterTransition = {
                    slideIntoContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.End,
                        animationSpec = tween(400, easing = FastOutSlowInEasing)
                    ) + fadeIn(tween(400))
                },
                popExitTransition = {
                    slideOutOfContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.End,
                        animationSpec = tween(400, easing = FastOutSlowInEasing)
                    ) + fadeOut(tween(400))
                }
            ) { backStackEntry ->
                val addonId = backStackEntry.arguments?.getString("addonId") ?: return@composable
                val addedAddons by AddonManager.addedAddons.collectAsStateWithLifecycle()
                val found = addedAddons.find { it.id == addonId }
                val addon = found as? MediaServerAddon
                if (found is com.beatraxus.app.addons.StremioAddon) {
                    com.beatraxus.app.ui.screens.OttHomeScreen(
                        addon = found,
                        playerViewModel = viewModel,
                        onBack = { navController.safePopBack() }
                    )
                } else if (addon != null) {
                    com.beatraxus.app.ui.screens.AddonBrowseScreen(
                        addon = addon,
                        playerViewModel = viewModel,
                        onBack = { navController.safePopBack() }
                    )
                } else {
                    navController.safePopBack()
                }
            }
            composable(
                "inspector/{songId}",
                arguments = listOf(navArgument("songId") { type = NavType.StringType }),
                enterTransition = {
                    slideIntoContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.Start,
                        animationSpec = tween(400, easing = FastOutSlowInEasing)
                    ) + fadeIn(tween(400))
                },
                exitTransition = {
                    slideOutOfContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.Start,
                        animationSpec = tween(400, easing = FastOutSlowInEasing)
                    ) + fadeOut(tween(400))
                },
                popEnterTransition = {
                    slideIntoContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.End,
                        animationSpec = tween(400, easing = FastOutSlowInEasing)
                    ) + fadeIn(tween(400))
                },
                popExitTransition = {
                    slideOutOfContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.End,
                        animationSpec = tween(400, easing = FastOutSlowInEasing)
                    ) + fadeOut(tween(400))
                }
            ) { backStackEntry ->
                val songId = backStackEntry.arguments?.getString("songId") ?: return@composable
                com.beatraxus.app.ui.screens.MusicDetailInspectorScreen(
                    songId = songId,
                    viewModel = viewModel,
                    onBack = {
                        val uiState = viewModel.uiState.value
                        if (uiState.pendingInspectorReturnSong == null) {
                            // Opened from the Now Playing screen's own info icon: return there.
                            // We set showFullPlayer to ensure we land on the player screen,
                            // but we no longer call setShowSongInfo(true) so the dialog
                            // doesn't immediately reopen and cover the player.
                            viewModel.setShowFullPlayer(true)
                        } else {
                            // Opened from a song's options sheet: keep the pending song so MainScreen
                            // restores that sheet (already open, no re-animation) when it is re-entered;
                            // MainScreen clears it after consuming.
                        }
                        navController.safePopBack()
                    }
                )
            }
            composable(
                "video_player/{videoId}",
                arguments = listOf(navArgument("videoId") { type = NavType.StringType }),
                enterTransition = {
                    slideIntoContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.Up,
                        animationSpec = tween(400, easing = FastOutSlowInEasing)
                    ) + fadeIn(tween(400))
                },
                exitTransition = {
                    slideOutOfContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.Down,
                        animationSpec = tween(400, easing = FastOutSlowInEasing)
                    ) + fadeOut(tween(400))
                }
            ) { backStackEntry ->
                val videoId = backStackEntry.arguments?.getString("videoId") ?: return@composable
                val videoQueue = uiState.activeVideoQueue
                
                val videoPlayerViewModel: VideoPlayerViewModel = viewModel(
                    factory = VideoPlayerViewModelFactory(
                        application = context.applicationContext as android.app.Application,
                        videoQueue = videoQueue,
                        initialVideoId = videoId
                    )
                )
                
                VideoPlayerScreen(
                    viewModel = videoPlayerViewModel,
                    onBack = { navController.safePopBack() }
                )
            }
        }

        // "Set as" (ringtone cutter): a normal full screen above the navigation host, like the Inspector.
        com.beatraxus.app.features.RingtoneCutterOverlay(onPauseLocalPlayback = { viewModel.pausePlayback() })

        // App-open screen: cold start only, once per process; lasts APP_OPEN_DURATION_MS in total, the
        // last APP_OPEN_EXIT_FADE_MS of which is this fade-out.
        var showAppOpen by remember { mutableStateOf(playAppOpen) }
        // A song opened from another app while the app is already running plays the screen again (onNewIntent).
        val appOpenReplay = AppOpenSplashState.replayToken.intValue
        var handledReplay by remember { mutableIntStateOf(appOpenReplay) }
        if (appOpenReplay != handledReplay) {
            // Applied in the same composition (not in an effect one frame later), so the old screen never shows first.
            handledReplay = appOpenReplay
            showAppOpen = true
        }
        AnimatedVisibility(
            visible = showAppOpen,
            modifier = Modifier.fillMaxSize().zIndex(1000f),
            enter = EnterTransition.None,
            exit = fadeOut(tween(APP_OPEN_EXIT_FADE_MS))
        ) {
            // Keyed on the replay counter so a replay always starts the animation from the beginning.
            androidx.compose.runtime.key(appOpenReplay) {
                AppOpenScreen(
                    onReachedCalm = { contentReady = true },
                    onFinished = {
                        AppOpenSplashState.shown = true
                        showAppOpen = false
                    }
                )
            }
        }
    }
}


/**
 * popBackStack() that never pops the last real destination. A fast double tap on a back button
 * used to pop Main as well, leaving an empty NavHost - a black screen.
 */
fun androidx.navigation.NavController.safePopBack(): Boolean =
    if (previousBackStackEntry != null) popBackStack() else false

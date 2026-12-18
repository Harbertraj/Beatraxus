package com.beatraxus.app.cast

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import com.beatraxus.app.model.Song
import com.beatraxus.app.model.Video
import com.beatraxus.app.model.VideoSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaSeekOptions
import com.google.android.gms.cast.MediaStatus
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.cast.framework.media.RemoteMediaClient
import com.google.android.gms.common.images.WebImage

object CastManager {
    private const val TAG = "CastManager"
    var castContext: CastContext? = null
    val availableDevices = mutableStateListOf<MediaRouter.RouteInfo>()
    var isConnected by mutableStateOf(false)
    var connectedDeviceName by mutableStateOf<String?>(null)

    private val _castMediaStatus = MutableStateFlow<MediaStatus?>(null)
    val castMediaStatus = _castMediaStatus.asStateFlow()

    private val mediaClientCallback = object : RemoteMediaClient.Callback() {
        override fun onStatusUpdated() {
            _castMediaStatus.value = castContext?.sessionManager?.currentCastSession?.remoteMediaClient?.mediaStatus
        }
    }

    private var pendingSongToCast: Pair<Song, String>? = null

    /**
     * Feature 26: set by the video player while it is open. When a Cast session becomes ready and a host is
     * registered, the host's video is cast to the TV instead of the song that is playing in the music player.
     */
    var videoHost: VideoCastHost? = null

    /** True while a video is being cast (so other parts of the app, e.g. the music service, can stay out of it). */
    var isVideoCasting by mutableStateOf(false)
        private set

    private var lastVideoCastPositionMs = 0L

    private var onErrorMessage: ((String) -> Unit)? = null

    /**
     * Set by AudioPlaybackService. Lets CastManager know what is currently playing locally
     * (song + position in ms) so that if the user connects to a TV via the system Cast icon
     * (which does not go through castSong()), we still have something to load automatically.
     */
    var nowPlayingProvider: (() -> Pair<Song, Long>?)? = null

    private val selector = MediaRouteSelector.Builder()
        .addControlCategory(
            CastMediaControlIntent.categoryForCast(com.beatraxus.app.CastOptionsProvider.CAST_APP_ID)
        )
        .build()

    fun initialize(context: Context, onError: (String) -> Unit) {
        this.onErrorMessage = onError
        try {
            castContext = CastContext.getSharedInstance(context)
            val mediaRouter = MediaRouter.getInstance(context)
            
            mediaRouter.addCallback(selector, object : MediaRouter.Callback() {
                override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) {
                    if (route.matchesSelector(selector)) {
                        if (availableDevices.none { it.id == route.id }) {
                            availableDevices.add(route)
                        }
                    }
                }

                override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) {
                    availableDevices.removeAll { it.id == route.id }
                }

                override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) {
                    val index = availableDevices.indexOfFirst { it.id == route.id }
                    if (index != -1) {
                        availableDevices[index] = route
                    }
                }
            }, MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN)

            castContext?.sessionManager?.addSessionManagerListener(object : SessionManagerListener<CastSession> {
                override fun onSessionStarting(session: CastSession) {
                    Log.d(TAG, "onSessionStarting: ${session.castDevice?.friendlyName}")
                }
                override fun onSessionStarted(session: CastSession, sessionId: String) {
                    Log.d(TAG, "onSessionStarted: sessionId=$sessionId, device=${session.castDevice?.friendlyName}")
                    isConnected = true
                    connectedDeviceName = session.castDevice?.friendlyName
                    
                    session.remoteMediaClient?.registerCallback(mediaClientCallback)
                    _castMediaStatus.value = session.remoteMediaClient?.mediaStatus

                    LocalCastServer.start(context)

                    if (handleVideoSession(context, session)) return

                    val explicitPending = pendingSongToCast?.first
                    val (songToLoad, startPositionMs) = when {
                        explicitPending != null -> explicitPending to 0L
                        else -> nowPlayingProvider?.invoke() ?: (null to 0L)
                    }

                    if (songToLoad != null) {
                        Log.d(TAG, "Casting song on session start: ${songToLoad.title}")
                        LocalCastServer.currentSong = songToLoad
                        val urlToCast = LocalCastServer.start(context) ?: songToLoad.uri.toString()
                        performLoad(context, session, songToLoad, urlToCast, startPositionMs)
                    }
                }
                override fun onSessionStartFailed(session: CastSession, error: Int) {
                    val errorReason = when(error) {
                        0 -> "SUCCESS"
                        2000 -> "AUTHENTICATION_FAILED"
                        2002 -> "CANCELED"
                        2005 -> "INTERNAL_ERROR"
                        2100 -> "NETWORK_ERROR"
                        2101 -> "TCP_PROBER_TIMEOUT"
                        2102 -> "NOT_ALLOWED_BY_USER"
                        2103 -> "TIMEOUT"
                        2150 -> "CAST_CANCELLED"
                        2151 -> "CAST_NOT_AVAILABLE"
                        else -> "UNKNOWN ($error)"
                    }
                    Log.e(TAG, "onSessionStartFailed: $errorReason ($error)")
                    
                    if (error != 2002 && error != 2150) { // Don't show error if user cancelled
                        val deviceName = session.castDevice?.friendlyName ?: "device"
                        onErrorMessage?.invoke("Couldn't reach $deviceName — make sure your phone and TV are on the same Wi‑Fi network")
                    }

                    isConnected = false
                    pendingSongToCast = null
                    LocalCastServer.stop()
                }
                override fun onSessionEnding(session: CastSession) {
                    Log.d(TAG, "onSessionEnding")
                    if (isVideoCasting) {
                        // The remote client is still valid here; after onSessionEnded it is gone.
                        lastVideoCastPositionMs = session.remoteMediaClient?.approximateStreamPosition ?: 0L
                    }
                }
                override fun onSessionEnded(session: CastSession, error: Int) {
                    Log.d(TAG, "onSessionEnded: error code $error")
                    isConnected = false
                    connectedDeviceName = null
                    session.remoteMediaClient?.unregisterCallback(mediaClientCallback)
                    _castMediaStatus.value = null
                    LocalCastServer.stop()
                    if (isVideoCasting) {
                        isVideoCasting = false
                        LocalCastServer.currentVideo = null
                        videoHost?.onCastSessionEnded(lastVideoCastPositionMs)
                        lastVideoCastPositionMs = 0L
                    }
                }
                override fun onSessionResuming(session: CastSession, sessionId: String) {
                    Log.d(TAG, "onSessionResuming: $sessionId")
                }
                override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) {
                    Log.d(TAG, "onSessionResumed: wasSuspended=$wasSuspended, device=${session.castDevice?.friendlyName}")
                    isConnected = true
                    connectedDeviceName = session.castDevice?.friendlyName

                    // A resumed session needs the status callback again too, or the play / pause state and the
                    // progress of the TV stop reaching the app after a reconnect or an app restart.
                    session.remoteMediaClient?.unregisterCallback(mediaClientCallback)
                    session.remoteMediaClient?.registerCallback(mediaClientCallback)
                    _castMediaStatus.value = session.remoteMediaClient?.mediaStatus

                    LocalCastServer.start(context)

                    // Only a short drop (Wi-Fi blip, screen off): the TV kept playing, so carry on with what it has
                    // instead of reloading the media from the phone's old position.
                    if (wasSuspended) return
                    if (handleVideoSession(context, session)) return

                    val explicitPending = pendingSongToCast?.first
                    val (songToLoad, startPositionMs) = when {
                        explicitPending != null -> explicitPending to 0L
                        else -> nowPlayingProvider?.invoke() ?: (null to 0L)
                    }

                    if (songToLoad != null) {
                        LocalCastServer.currentSong = songToLoad
                        val urlToCast = LocalCastServer.start(context) ?: songToLoad.uri.toString()
                        performLoad(context, session, songToLoad, urlToCast, startPositionMs)
                    }
                }
                override fun onSessionResumeFailed(session: CastSession, error: Int) {
                    Log.e(TAG, "onSessionResumeFailed: error code $error")
                    isConnected = false
                }
                override fun onSessionSuspended(session: CastSession, reason: Int) {
                    Log.d(TAG, "onSessionSuspended: $reason")
                    isConnected = false
                }
            }, CastSession::class.java)
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing CastManager", e)
        }
    }

    fun castSong(context: Context, route: MediaRouter.RouteInfo, song: Song, streamUrl: String) {
        val mediaRouter = MediaRouter.getInstance(context)
        val currentSession = castContext?.sessionManager?.currentCastSession
        
        if (currentSession?.isConnected == true && mediaRouter.selectedRoute.id == route.id) {
            LocalCastServer.currentSong = song
            val urlToCast = LocalCastServer.start(context) ?: song.uri.toString()
            performLoad(context, currentSession, song, urlToCast)
        } else {
            pendingSongToCast = Pair(song, streamUrl)
            mediaRouter.selectRoute(route)
        }
    }

    private fun performLoad(
        context: Context,
        session: CastSession,
        song: Song,
        streamUrl: String,
        startPositionMs: Long = 0L
    ) {
        val remoteMediaClient = session.remoteMediaClient ?: run {
            Log.e(TAG, "RemoteMediaClient is null")
            return
        }

        Log.d(TAG, "Attempting to load media: $streamUrl (startPositionMs=$startPositionMs)")

        val musicMetadata = MediaMetadata(MediaMetadata.MEDIA_TYPE_MUSIC_TRACK).apply {
            putString(MediaMetadata.KEY_TITLE, song.title)
            putString(MediaMetadata.KEY_ARTIST, song.artist)
            putString(MediaMetadata.KEY_ALBUM_TITLE, song.album)

            // getArtUrl() now returns a URL tagged with the song id (?sid=...), so each new
            // song gets a distinct URL and the receiver's image cache can't serve stale art.
            LocalCastServer.getArtUrl(context)?.let { artUrl ->
                if (song.albumArtUri != null) {
                    addImage(WebImage(Uri.parse(artUrl)))
                }
            }
        }

        val mime = when (song.format.uppercase()) {
            "M4A", "ALAC" -> "audio/mp4"
            "" -> "audio/mpeg"
            else -> "audio/${song.format.lowercase()}"
        }

        val mediaInfo = MediaInfo.Builder(streamUrl)
            .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
            .setContentType(mime)
            .setMetadata(musicMetadata)
            .build()

        val loadRequest = MediaLoadRequestData.Builder()
            .setMediaInfo(mediaInfo)
            .setAutoplay(true)
            .setCurrentTime(startPositionMs.coerceAtLeast(0L))
            .build()

        remoteMediaClient.load(loadRequest)
            .setResultCallback { result ->
                if (result.status.isSuccess) {
                    Log.d(TAG, "Media load command sent successfully")
                } else {
                    Log.e(TAG, "Failed to load media: ${result.status.statusMessage} (Code: ${result.status.statusCode})")
                    val deviceName = session.castDevice?.friendlyName ?: "device"
                    onErrorMessage?.invoke("Couldn't reach $deviceName — make sure your phone and TV are on the same Wi‑Fi network")
                }
            }
        pendingSongToCast = null
    }

    // ---- Feature 26: cast a video ----

    /** @return true when the video player owns this session (the song path must then stay out of it). */
    private fun handleVideoSession(context: Context, session: CastSession): Boolean {
        val host = videoHost ?: return false
        val request = host.onCastSessionReady(session.castDevice?.friendlyName)
        if (request == null) {
            // The current video can't be cast: don't leave the TV connected to nothing.
            castContext?.sessionManager?.endCurrentSession(true)
            return true
        }
        isVideoCasting = true
        if (!loadVideo(context, session, request.video, request.startPositionMs)) {
            Log.e(TAG, "Couldn't start casting ${request.video.title}")
        }
        return true
    }

    /** Loads [video] on the connected Cast device (also used to move on to the next video of the queue). */
    fun loadVideo(context: Context, video: Video, startPositionMs: Long = 0L): Boolean {
        val session = castContext?.sessionManager?.currentCastSession ?: return false
        return loadVideo(context, session, video, startPositionMs)
    }

    private fun loadVideo(context: Context, session: CastSession, video: Video, startPositionMs: Long): Boolean {
        val remoteMediaClient = session.remoteMediaClient ?: run {
            Log.e(TAG, "RemoteMediaClient is null")
            return false
        }

        val route = VideoCastSupport.routeFor(video.uri.scheme)
        val url = when (route) {
            VideoCastSupport.Route.LOCAL_SERVER -> LocalCastServer.startForVideo(context, video)
            VideoCastSupport.Route.DIRECT -> video.uri.toString()
            VideoCastSupport.Route.UNSUPPORTED -> null
        }
        if (url == null) {
            onErrorMessage?.invoke("Couldn't prepare this video for casting")
            return false
        }

        val isLive = video.source == VideoSource.LIVE_TV
        val metadata = MediaMetadata(MediaMetadata.MEDIA_TYPE_MOVIE).apply {
            putString(MediaMetadata.KEY_TITLE, video.title)
        }
        val contentType = VideoCastSupport.contentType(
            video.mimeType,
            if (route == VideoCastSupport.Route.DIRECT) video.uri.toString() else video.displayName
        )
        val mediaInfo = MediaInfo.Builder(url)
            .setStreamType(if (isLive) MediaInfo.STREAM_TYPE_LIVE else MediaInfo.STREAM_TYPE_BUFFERED)
            .setContentType(contentType)
            .setMetadata(metadata)
            .apply { if (!isLive && video.durationMs > 0) setStreamDuration(video.durationMs) }
            .build()

        val loadRequest = MediaLoadRequestData.Builder()
            .setMediaInfo(mediaInfo)
            .setAutoplay(true)
            .setCurrentTime(if (isLive) 0L else startPositionMs.coerceAtLeast(0L))
            .build()

        Log.d(TAG, "Casting video: $url ($contentType, start=$startPositionMs)")
        remoteMediaClient.load(loadRequest).setResultCallback { result ->
            if (!result.status.isSuccess) {
                Log.e(TAG, "Failed to load video: ${result.status.statusMessage} (Code: ${result.status.statusCode})")
                onErrorMessage?.invoke("The TV couldn't play this video. Its format may not be supported by Chromecast.")
            }
        }
        return true
    }

    fun stopCast() {
        castContext?.sessionManager?.endCurrentSession(true)
        LocalCastServer.stop()
    }

    fun play() {
        castContext?.sessionManager?.currentCastSession?.remoteMediaClient?.play()
    }

    fun pause() {
        castContext?.sessionManager?.currentCastSession?.remoteMediaClient?.pause()
    }

    fun seek(position: Long) {
        val options = MediaSeekOptions.Builder()
            .setPosition(position)
            .build()
        castContext?.sessionManager?.currentCastSession?.remoteMediaClient?.seek(options)
    }

    /**
     * The TV's real playback position (interpolated by the Cast SDK between status updates).
     * Use this instead of the local player's position whenever isConnected == true, or the
     * on-screen progress bar / runtime will show the phone's frozen local position instead
     * of what's actually happening on the TV.
     */
    fun currentPositionMs(): Long {
        return castContext?.sessionManager?.currentCastSession?.remoteMediaClient?.approximateStreamPosition ?: 0L
    }

    fun next() {
        // Cast SDK doesn't have a direct "next" on RemoteMediaClient if we are just loading single items
        // We'll need to handle this in AudioPlaybackService by calling castSong with the next song
    }
}

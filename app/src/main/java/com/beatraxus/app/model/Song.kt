package com.beatraxus.app.model

import android.net.Uri
import com.beatraxus.app.model.OutputMode
import com.beatraxus.app.repository.LyricsCandidate
import com.beatraxus.app.repository.LyricsSource
import com.beatraxus.app.telegram.AuthState
import com.beatraxus.app.utils.DeviceUtils

enum class SongSource { LOCAL, GDRIVE, WEB, TELEGRAM, DROPBOX, BOX, NEXTCLOUD, SMB, FTP }

data class Song(
    val id: String,
    val uri: Uri,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val format: String,
    val sampleRateHz: Int,
    val bitDepth: Int = 16,
    val bitrate: Int = 0,
    val fileSizeBytes: Long = 0L,
    val albumArtUri: Uri? = null,
    val year: Int = 0,
    val genre: String = "Unknown",
    val albumArtist: String? = null,
    val composer: String? = null,
    val trackNumber: Int? = null,
    val discNumber: Int? = null,
    val lyrics: String? = null,
    val folder: String = "",
    val dateAdded: Long = 0,
    val replayGainTrackDb: Float? = null,
    val replayGainAlbumDb: Float? = null,
    val replayGainTrackPeak: Float? = null,
    val replayGainAlbumPeak: Float? = null,
    val isFavorite: Boolean = false,
    val source: SongSource = SongSource.LOCAL,
    val driveFileId: String? = null,
    val driveAccountEmail: String? = null,
    val dropboxFileId: String? = null,
    val dropboxAccountEmail: String? = null,
    val boxFileId: String? = null,
    val boxAccountEmail: String? = null,
    val nextcloudFileId: String? = null,
    val nextcloudAccountEmail: String? = null,
    val telegramChannelUrl: String? = null,
    val telegramChatId: Long? = null,
    val telegramMessageId: Long? = null,
    val telegramFileId: Int? = null,
    val isEnriched: Boolean = false,
    val albumArtFetchAttempted: Boolean = false,
    val lastSyncTimestamp: Long = 0L,
    val lyricsOffsetMs: Long = 0L,
    val isFromVideo: Boolean = false,
    val videoUri: Uri? = null
) {
    fun isCloud(): Boolean = source in setOf(
        SongSource.GDRIVE, SongSource.TELEGRAM,
        SongSource.DROPBOX, SongSource.BOX, SongSource.NEXTCLOUD
    )
}

/**
 * True when the song has no cover, or only a remote link (for example Google Drive's thumbnail, which can expire).
 * Cloud enrichment then reads the real embedded cover from the file and keeps the remote link only as a fallback.
 */
fun Song.artNeedsEmbeddedFetch(): Boolean {
    val art = albumArtUri ?: return true
    return art.scheme == "http" || art.scheme == "https"
}

fun Song.toEntity() = SongEntity(
    id = id,
    uriString = uri.toString(),
    title = title,
    artist = artist,
    album = album,
    durationMs = durationMs,
    format = format,
    sampleRateHz = sampleRateHz,
    bitDepth = bitDepth,
    bitrate = bitrate,
    fileSizeBytes = fileSizeBytes,
    albumArtUriString = albumArtUri?.toString(),
    year = year,
    genre = genre,
    albumArtist = albumArtist,
    composer = composer,
    trackNumber = trackNumber,
    discNumber = discNumber,
    lyrics = lyrics,
    folder = folder,
    dateAdded = dateAdded,
    replayGainTrackDb = replayGainTrackDb,
    replayGainAlbumDb = replayGainAlbumDb,
    replayGainTrackPeak = replayGainTrackPeak,
    replayGainAlbumPeak = replayGainAlbumPeak,
    source = source.name,
    driveFileId = driveFileId,
    driveAccountEmail = driveAccountEmail,
    dropboxFileId = dropboxFileId,
    dropboxAccountEmail = dropboxAccountEmail,
    boxFileId = boxFileId,
    boxAccountEmail = boxAccountEmail,
    nextcloudFileId = nextcloudFileId,
    nextcloudAccountEmail = nextcloudAccountEmail,
    telegramChannelUrl = telegramChannelUrl,
    telegramChatId = telegramChatId,
    telegramMessageId = telegramMessageId,
    telegramFileId = telegramFileId,
    isEnriched = isEnriched,
    albumArtFetchAttempted = albumArtFetchAttempted,
    lastSyncTimestamp = lastSyncTimestamp,
    lyricsOffsetMs = lyricsOffsetMs,
    isFromVideo = isFromVideo,
    videoUriString = videoUri?.toString()
)

fun SongEntity.toSong() = Song(
    id = id,
    uri = Uri.parse(uriString),
    title = title,
    artist = artist,
    album = album,
    durationMs = durationMs,
    format = format,
    sampleRateHz = sampleRateHz,
    bitDepth = bitDepth,
    bitrate = bitrate,
    fileSizeBytes = fileSizeBytes,
    albumArtUri = albumArtUriString?.let { Uri.parse(it) },
    year = year,
    genre = genre,
    albumArtist = albumArtist,
    composer = composer,
    trackNumber = trackNumber,
    discNumber = discNumber,
    lyrics = lyrics,
    folder = folder,
    dateAdded = dateAdded,
    replayGainTrackDb = replayGainTrackDb,
    replayGainAlbumDb = replayGainAlbumDb,
    replayGainTrackPeak = replayGainTrackPeak,
    replayGainAlbumPeak = replayGainAlbumPeak,
    source = runCatching { SongSource.valueOf(source) }.getOrDefault(SongSource.LOCAL),
    driveFileId = driveFileId,
    driveAccountEmail = driveAccountEmail,
    dropboxFileId = dropboxFileId,
    dropboxAccountEmail = dropboxAccountEmail,
    boxFileId = boxFileId,
    boxAccountEmail = boxAccountEmail,
    nextcloudFileId = nextcloudFileId,
    nextcloudAccountEmail = nextcloudAccountEmail,
    telegramChannelUrl = telegramChannelUrl,
    telegramChatId = telegramChatId,
    telegramMessageId = telegramMessageId,
    telegramFileId = telegramFileId,
    isEnriched = isEnriched,
    albumArtFetchAttempted = albumArtFetchAttempted,
    lastSyncTimestamp = lastSyncTimestamp,
    lyricsOffsetMs = lyricsOffsetMs,
    isFromVideo = isFromVideo,
    videoUri = videoUriString?.let { Uri.parse(it) }
)

data class Playlist(
    val id: String,
    val name: String,
    val songIds: List<String> = emptyList()
)

enum class NowPlayingBackgroundMode { BLACK, SOLID, BLUR }

/** Layout of the bottom now-playing (mini player) bar. */
enum class MiniPlayerStyle { PILL, CLASSIC }

/**
 * Structure of the full Now Playing screen, chosen by a theme (`layout.nowPlaying`). CLASSIC is the
 * original layout and what every theme without a layout gets.
 */
enum class NowPlayingLayout { CLASSIC, VINYL, POSTER, AURA }

/** Home screen structure a theme can ask for (`layout.home`). CLASSIC = the user's own Home settings. */
enum class HomeLayout { CLASSIC, VINYL, PRO }

/** How the current lyric line looks and moves on the Now Playing lyrics view. CLASSIC = the original look. */
enum class LyricDesign { CLASSIC, SPECTRAL_INK, SHOCKWAVE, SUSTAIN_STRETCH, SOUNDSTAGE, WAVEFORM_RIBBON }

enum class AlbumArtTransform {
    NONE, SOFT_FADE, SLIDE, DEPTH, POP,
    CUBE, FLIP, FLIP_UP, SPIN, CARD_STACK, DOOR, SWING, DROP, ZOOM, ROLL, COVER_FLOW
}

enum class QualityBadgeStyle { NONE, GOLDEN_SHIMMER, MINIMAL_OUTLINE, GLASSMORPHIC, NEON_PULSE }

/** Look of every slider on the settings screens. CLASSIC is the original slim-track slider and the default. */
enum class SliderStyle(val label: String) {
    CLASSIC("Classic"),
    HAIRLINE("Hairline"),
    PILL_FILL("Pill Fill"),
    GLOW("Neon Glow"),
    GRADIENT("Gradient"),
    ONYX("Onyx"),
    BARS("Equalizer Bars"),
    DOTS("Dots"),
    LED_METER("LED Meter"),
    DIAMOND("Diamond"),
    RULER("Ruler"),
    WAVE("Wave"),
    CAPSULE("Capsule")
}

/** Look of every on/off toggle in the app. ONYX is the original Beatraxus toggle and the default. */
enum class ToggleStyle(val label: String) {
    ONYX("Onyx"),
    IOS("Classic Pill"),
    MATERIAL("Material Check"),
    NEON("Neon Glow"),
    GLASS("Frosted Glass"),
    MINIMAL("Minimal Line"),
    SEGMENTED("Segmented"),
    GRADIENT("Gradient Pill"),
    LED("Retro LED"),
    RING("Ring"),
    DAY_NIGHT("Day / Night"),
    ROCKER("Power Rocker"),
    FILL_BAR("Fill Bar")
}

/**
 * Which screen's interface settings an [IconStyle] belongs to. Every screen offers its OWN set of styles ([styles]):
 * no style appears on two screens, and none of them is the plain default icon (DEFAULT is only the "off" choice),
 * so choosing a look on one screen never looks the same as on another.
 */
enum class IconScope(val label: String) {
    MAIN("Main"), NOW_PLAYING("Now Playing"), HOME("Home"), SETTINGS("Settings"), DSP("Studio DSP");

    /** The choices shown in this screen's Icon Style section, DEFAULT first. */
    val styles: List<IconStyle>
        get() = listOf(IconStyle.DEFAULT) + when (this) {
            MAIN -> listOf(IconStyle.SOFT_TILE, IconStyle.SQUIRCLE, IconStyle.LIFTED)
            NOW_PLAYING -> listOf(IconStyle.NEON_GLOW, IconStyle.GLASS_DISC, IconStyle.CAPSULE)
            HOME -> listOf(IconStyle.ROUND_BADGE, IconStyle.CORNER_DOT, IconStyle.ACCENT_BAR)
            SETTINGS -> listOf(IconStyle.RING, IconStyle.UNDERLINE, IconStyle.ORBIT)
            DSP -> listOf(IconStyle.GRADIENT, IconStyle.BRACKETS, IconStyle.SPECTRUM)
        }
}

/**
 * Look of the icons on one screen (chosen per screen in Settings > Appearance). DEFAULT leaves icons exactly as they are.
 * Which styles a screen offers is decided by [IconScope.styles]; every non-default style belongs to exactly one screen.
 * Each style is drawn from the icon's own colour, so it adapts to whatever tint the icon has on that screen.
 */
enum class IconStyle(val label: String) {
    DEFAULT("Default"),
    // Main
    SOFT_TILE("Soft Tile"),
    SQUIRCLE("Squircle Outline"),
    LIFTED("Lifted Tile"),
    // Now Playing
    NEON_GLOW("Neon Glow"),
    GLASS_DISC("Glass Disc"),
    CAPSULE("Glow Capsule"),
    // Home
    ROUND_BADGE("Round Badge"),
    CORNER_DOT("Corner Dot"),
    ACCENT_BAR("Accent Bar"),
    // Settings
    RING("Ring"),
    UNDERLINE("Underline"),
    ORBIT("Orbit"),
    // Studio DSP
    GRADIENT("Gradient"),
    BRACKETS("Brackets"),
    SPECTRUM("Spectrum Bars")
}

enum class SeekbarStyle {
    // Animated frosted-glass wave seekbar
    WAVY_GLASS,
    // Beatraxus exclusive styles
    BEATRAXUS_PULSE,
    BEATRAXUS_THREAD,
    BEATRAXUS_PRISM,
    BEATRAXUS_MATRIX,
    BEATRAXUS_COMET,
    // Classic styles
    WAVEFORM,
    SPECTRUM_TIMELINE,
    LIVE_WAVEFORM
}

data class AppearanceConfig(
    val nowPlayingBackgroundMode: NowPlayingBackgroundMode = if (DeviceUtils.isClassicDevice()) NowPlayingBackgroundMode.SOLID else NowPlayingBackgroundMode.BLUR,
    val nowPlayingSolidColorIntensity: Float = 0.6f,
    val nowPlayingSolidColorDarkness: Float = 0.4f,
    val nowPlayingBlurIntensity: Float = 210f,
    val nowPlayingBlurDarkness: Float = 0.3f,
    val albumArtTransform: AlbumArtTransform = AlbumArtTransform.SOFT_FADE,
    /** Full-screen cover art on the Now Playing screen (on by default). */
    val nowPlayingFullCoverArt: Boolean = true,
    /** Full Cover Art: load the original embedded cover, sharpen/upscale it (on by default). */
    val nowPlayingHdCover: Boolean = true,
    // Opening the lyrics goes straight to full screen lyrics. Off by default.
    val nowPlayingAlwaysExpandLyrics: Boolean = false,
    /** Lyric design (Settings > Appearance > Now Playing > Lyric Style). */
    val lyricDesign: LyricDesign = LyricDesign.CLASSIC,
    /** Lyric designs react to the live audio (beat, bass, stereo pan). Off = they only follow the song timeline. */
    val lyricDesignReactive: Boolean = true,
    /** 3D Soundstage: while Surround is on, the current line travels from side to side with the ball. */
    val lyricStageFollowBall: Boolean = true,
    /** Spectral Ink uses the opposite colour of the album art. Off, or a song with no cover = white ink. */
    val lyricInkAlbumColor: Boolean = true,
    // Swipe left / right on the Now Playing screen to change the track. On by default.
    val nowPlayingSwipeChangeTrack: Boolean = true,
    /** Full Cover Art: hide the "Now Playing" title, info icon and close arrow on the main player (not on queue / lyrics). */
    val nowPlayingHideTopBar: Boolean = true,
    /** Animated (moving, blurred cover-art) Now Playing background. With Full Cover Art on it replaces the bottom backdrop; off, it fills the whole screen. */
    val nowPlayingAnimatedBackground: Boolean = true,
    /** Also apply the animated background to the Now Playing bar (mini player). Only used while [nowPlayingAnimatedBackground] is on. */
    val miniPlayerAnimatedBackground: Boolean = true,
    val qualityBadgeStyle: QualityBadgeStyle = QualityBadgeStyle.GLASSMORPHIC,

    val seekbarStyle: SeekbarStyle = SeekbarStyle.BEATRAXUS_MATRIX,

    /** Look of every on/off toggle in the app (chosen in Settings Interface). */
    val toggleStyle: ToggleStyle = ToggleStyle.ROCKER,

    /** Look of every slider on the settings screens (chosen in Settings Interface). */
    val sliderStyle: SliderStyle = SliderStyle.RULER,

    /** Icon look per screen (chosen in each screen's interface settings). */
    val mainIconStyle: IconStyle = IconStyle.DEFAULT,
    val nowPlayingIconStyle: IconStyle = IconStyle.DEFAULT,
    val homeIconStyle: IconStyle = IconStyle.DEFAULT,
    val settingsIconStyle: IconStyle = IconStyle.DEFAULT,
    val dspIconStyle: IconStyle = IconStyle.DEFAULT,

    // Main Screen Background
    val mainBackgroundMode: NowPlayingBackgroundMode = if (DeviceUtils.isClassicDevice()) NowPlayingBackgroundMode.BLACK else NowPlayingBackgroundMode.BLUR,
    val mainSolidColorIntensity: Float = 0.6f,
    val mainSolidColorDarkness: Float = 0.4f,
    val mainBlurIntensity: Float = 120f,
    val mainBlurDarkness: Float = 0.5f,

    // Home Screen Background
    val homeBackgroundMode: NowPlayingBackgroundMode = if (DeviceUtils.isClassicDevice()) NowPlayingBackgroundMode.BLACK else NowPlayingBackgroundMode.BLUR,
    val homeSolidColorIntensity: Float = 0.6f,
    val homeSolidColorDarkness: Float = 0.4f,
    val homeBlurIntensity: Float = 120f,
    val homeBlurDarkness: Float = 0.5f,

    // Settings Screen Background
    val settingsBackgroundMode: NowPlayingBackgroundMode = if (DeviceUtils.isClassicDevice()) NowPlayingBackgroundMode.BLACK else NowPlayingBackgroundMode.BLUR,
    val settingsSolidColorIntensity: Float = 0.6f,
    val settingsSolidColorDarkness: Float = 0.4f,
    val settingsBlurIntensity: Float = 120f,
    val settingsBlurDarkness: Float = 0.5f,

    // Mini Player Background
    val miniPlayerBackgroundMode: NowPlayingBackgroundMode = if (DeviceUtils.isClassicDevice()) NowPlayingBackgroundMode.SOLID else NowPlayingBackgroundMode.BLUR,
    val miniPlayerSolidColorIntensity: Float = 0.6f,
    val miniPlayerSolidColorDarkness: Float = 0.4f,
    val miniPlayerBlurIntensity: Float = 70f,
    val miniPlayerBlurDarkness: Float = 0.5f,
    val miniPlayerStyle: MiniPlayerStyle = MiniPlayerStyle.PILL,
    val miniPlayerHeight: Float = 64f,   // same as the Classic mini player bar
    val miniPlayerCornerRadius: Float = 36f,
    val miniPlayerArtCornerRadius: Float = 18f,
    val miniPlayerShowProgressRing: Boolean = true,
    val miniPlayerShowTime: Boolean = true,
    val miniPlayerTintFromArt: Boolean = true,
    /** Tuck the Now Playing bar into an arrow tab at the screen edge while in audio mode. */
    val miniPlayerAutoHideAudio: Boolean = false,
    /** Same as [miniPlayerAutoHideAudio], for video mode. */
    val miniPlayerAutoHideVideo: Boolean = true,
    /** Which screen edge the hidden bar's arrow tab sits on: false = left (default), true = right. */
    val miniPlayerArrowOnRight: Boolean = false,

    // Home Screen Sections
    val showGreetingHeader: Boolean = true,
    val showBrowseByMood: Boolean = true,
    val showMadeForYou: Boolean = true,
    val showListenAgain: Boolean = true,
    val showRecentlyAddedHome: Boolean = true,
    val showYourFavoritesHome: Boolean = true,
    val showFeaturedAlbums: Boolean = true,
    val showArtistsYouLove: Boolean = true,
    val showYourPlaylists: Boolean = true,
    // Keys (see HomeSectionKeys) of the extra home sections the user switched off in Settings
    val hiddenHomeSections: Set<String> = emptySet(),

    // Home Screen Layout
    val homeScreenSectionsOrder: List<String> = listOf(
        "GREETING", "ACTION_CHIPS", "CLOUD_LIBRARY", "STREAMING_ADDONS", "MOODS",
        "GENRES", "DECADES", "HI_RES_VAULT", "REDISCOVER",
        "MADE_FOR_YOU", "LISTEN_AGAIN", "RECENTLY_ADDED",
        "YOUR_FAVORITES", "FEATURED_ALBUMS", "ARTISTS_YOU_LOVE", "YOUR_PLAYLISTS"
    ),

    // Lyrics Providers
    val lyricsProviderOrder: List<String> = emptyList(),
    val lyricsEnabledProviders: Set<String> = emptySet(),
    val lyricsShowAll: Boolean = false,
    val alignLyricsBySinger: Boolean = true,
    // Translate lyrics: original line on top, translation below
    val lyricsTranslateEnabled: Boolean = false,
    val lyricsTranslateLanguage: String = "en",

    // Studio DSP interface dual colour palette
    val dspPaletteId: String = "beatraxus_amber",
    val dspCustomPrimary: Int = 0xFFFFD60A.toInt(),
    val dspCustomSecondary: Int = 0xFFFF7A00.toInt(),

    // Studio DSP > Surround screen (Settings > Appearance > Surround Screen). A colour of 0 means "follow the dual palette".
    val surroundRoomTheme: String = "dark",          // a SurroundRoomTheme id (dark, studio, living, cinema, ...)
    val surroundVisualizerEnabled: Boolean = true,
    val surroundVisualizerStyle: String = "wave",    // wave | spectrum | circle
    val surroundShowSpeakerIcons: Boolean = true,
    val surroundShowLabels: Boolean = true,
    val surroundColorFront: Int = 0,
    val surroundColorSurround: Int = 0,
    val surroundColorRear: Int = 0,
    val surroundColorSub: Int = 0,
    val surroundColorGlow: Int = 0,               // also the accent of the whole Surround screen
    val surroundShowBeams: Boolean = true,
    val surroundAnimated: Boolean = true,
    val surroundShowArcs: Boolean = true,            // sound arcs radiating from active speakers
    val surroundShowScreen: Boolean = true,          // screen bar and sweet-spot halo

    // Fonts
    val selectedFontId: String = "system",

    // Theme currently applied from Settings > Appearance > Themes (null = none / fully manual).
    val activeTheme: com.beatraxus.app.theme.ThemeSpec? = null
)

enum class AudioOutputDevice(val displayName: String) {
    SPEAKER("Speaker"),
    WIRED("Headphones"),
    BLUETOOTH("Bluetooth"),
    USB_DAC("USB DAC"),
    UNKNOWN("Unknown")
}

enum class LibraryView {
    HOME, ALL_SONGS, ALBUMS, ARTISTS, FOLDERS, YEARS, GENRES, FAVORITES, RECENTLY_PLAYED, RECENTLY_ADDED,
    ALBUM_DETAIL, ARTIST_DETAIL, FOLDER_DETAIL, YEAR_DETAIL, GENRE_DETAIL, PLAYLISTS, PLAYLIST_DETAIL,
    CLOUD, RADIO, SMB_NAS, FTP_SFTP,
    VIDEO_ALL, VIDEO_FOLDERS, VIDEO_RECENTLY_ADDED, VIDEO_RECENTLY_PLAYED, VIDEO_FOLDER_DETAIL,
    ADDONS,
    SMART_PLAYLISTS,
    LIVE_TV
}

data class RadioStation(
    val id: String,
    val name: String,
    val streamUrl: String,
    val country: String,
    val band: String,   // "FM" or "AM"
    val favicon: String? = null
)

fun RadioStation.toSong() = Song(
    id = "radio_$id",
    uri = android.net.Uri.parse(streamUrl),
    title = name,
    artist = "$band Radio • $country",
    album = "Live Radio",
    durationMs = 0L,
    format = "MP3",
    sampleRateHz = 44100,
    albumArtUri = favicon?.let { android.net.Uri.parse(it) },
    source = SongSource.WEB
)

/** True for a Song created by [RadioStation.toSong], i.e. a live radio stream (no duration, no seeking). */
val Song.isRadioStream: Boolean
    get() = id.startsWith("radio_")

enum class SortType {
    NAME, DATE_ADDED, FILE_SIZE, DURATION
}

enum class ViewMode {
    LIST, GRID_2, GRID_3, GRID_4
}

enum class LibraryMode {
    LOCAL, CLOUD, COMBINED, ADDONS
}

enum class PlaybackMode {
    AUDIO, VIDEO
}

enum class NetworkType {
    WIFI_ONLY, WIFI_MOBILE, MOBILE_ONLY, ASK_MOBILE
}

enum class SyncQuality {
    LOW, MEDIUM, HIGH
}

enum class CloudProvider {
    GDRIVE, TELEGRAM, DROPBOX, BOX, NEXTCLOUD
}

/**
 * Short label for the highest input a connected output device takes, e.g. "16-bit / 48 kHz" or "24-bit / 192 kHz".
 * Unknown parts are left out; returns "" when nothing is known.
 */
fun formatDeviceMaxInput(maxSampleRate: Int, maxBitDepth: Int): String {
    val rate = when {
        maxSampleRate <= 0 -> null
        maxSampleRate % 1000 == 0 -> "${maxSampleRate / 1000} kHz"
        else -> String.format(java.util.Locale.US, "%.1f kHz", maxSampleRate / 1000f)
    }
    val depth = if (maxBitDepth > 0) "$maxBitDepth-bit" else null
    return listOfNotNull(depth, rate).joinToString(" / ")
}

data class PlayerUiState(
    val currentSong: Song? = null,
    val isPlaying: Boolean = false,
    val progressMs: Long = 0L,
    val isBuffering: Boolean = false,
    val inputSampleRate: Int = 44_100,
    val outputSampleRate: Int = 44_100,
    val outputBitDepth: Int = 16,
    val outputDevice: String = AudioOutputDevice.SPEAKER.displayName,
    val outputMode: String = OutputMode.HI_RES.name,
    val hiResDirectSupported: Boolean = false,
    val hiResCapabilitySummary: String = "Direct hi-res not available on this route",
    val usbExclusiveActive: Boolean = false,
    val usbDeviceName: String = "",
    /** Highest sample rate / bit depth the connected output device takes as input (0 = unknown). */
    val outputMaxSampleRate: Int = 0,
    val outputMaxBitDepth: Int = 0,
    val isLoadingLibrary: Boolean = false,
    val isScanning: Boolean = false,
    val isFullScanning: Boolean = false,
    val isCloudScanning: Boolean = false,
    val scanProgress: Float = 0f,
    val scanCount: Int = 0,
    val albumCount: Int = 0,
    val artistCount: Int = 0,
    val cloudSongCount: Int = 0,
    val cloudAlbumCount: Int = 0,
    val cloudArtistCount: Int = 0,
    val showSyncStatusOnHome: Boolean = false,
    val isSyncFinishedRecently: Boolean = false,
    val permissionDenied: Boolean = false,
    val errorMessage: String? = null,
    val driveErrorMessage: String? = null,
    val dropboxErrorMessage: String? = null,
    val boxErrorMessage: String? = null,
    val nextcloudErrorMessage: String? = null,
    val telegramSyncErrorMessage: String? = null,
    val shuffleMode: Boolean = false,
    val repeatMode: Int = 0, // 0: Off, 1: One, 2: All
    val currentView: LibraryView = LibraryView.HOME,
    val selectedItemName: String? = null, // For Album name, Artist name etc.
    val showFullPlayer: Boolean = false,
    val showQueue: Boolean = false,
    val showSongInfo: Boolean = false, // one-shot "sink" flag: tells NowPlayingScreen to reopen its info dialog
    val pendingInspectorReturnSong: Song? = null, // set when Inspector was opened from a song's options sheet (list context), so back-navigation reopens that sheet's info overlay instead of the Now Playing screen
    val previousSongs: List<Song> = emptyList(),
    val upcomingSongs: List<Song> = emptyList(),
    val searchQuery: String = "",
    val authRecoveryIntent: android.content.Intent? = null,
    val isMultiSelectMode: Boolean = false,
    val selectedIds: Set<String> = emptySet(),
    val sortType: SortType = SortType.NAME,
    val isAscending: Boolean = true,
    // Recently Played keeps its own sort, reset on every open. null = play history, newest first.
    val recentSortType: SortType? = null,
    val recentSortAscending: Boolean = false,
    // Video library sort (video library feature 21): kept apart from the music sort above and remembered between sessions
    val videoSortType: SortType = SortType.NAME,
    val videoSortAscending: Boolean = true,
    // Audio feature 13: songs the listener hid, and the shortest song (in seconds, 0 = off) that stays in the library
    val hiddenSongIds: Set<String> = emptySet(),
    val minSongDurationSec: Int = 0,
    val qualityTierFilter: String? = null, // null = "All"; else "Excellent"/"Good"/"Fair"/"Poor"
    val viewMode: ViewMode = ViewMode.LIST,
    val isSearchActive: Boolean = false,
    val bitDepth: Int = 16,
    val lyricsProviderId: String? = null,
    val lyricsCandidates: List<LyricsCandidate> = emptyList(),
    val isLoadingLyricsCandidates: Boolean = false,
    val bitrate: Int = 0,
    val format: String = "",
    val pipelineOutputPath: String = "AudioTrack",
    val pipelineDvcEnabled: Boolean = false,
    val pipelineResamplerEnabled: Boolean = false,
    val pipelineResamplerType: String = "SW",
    val pipelineActiveEffects: List<String> = emptyList(),
    val isOnline: Boolean = true,
    val pipelineSummary: String = "",
    val autoEqProfileName: String? = null,
    val underrunCount: Int = 0,
    val dsp: DspUiState = DspUiState(),
    val appearance: AppearanceConfig = AppearanceConfig(),
    val resamplingEnabled: Boolean = true,
    val currentFolderPath: String? = null,
    val isFirstRun: Boolean = true,
    val musicFolderStats: Map<String, Int> = emptyMap(),
    val videoFolderStats: Map<String, Int> = emptyMap(),
    val triggerVideoFolderPicker: Boolean = false,
    val previousView: LibraryView? = null,
    val wasSearchingBeforeDetail: Boolean = false,
    val useOriginalQualityArt: Boolean = false,
    val showLyrics: Boolean = false,
    val cameFromNowPlaying: Boolean = false,

    // Online Metadata (Last.fm etc)
    val lastFmTrackInfo: com.beatraxus.app.repository.lastfm.LastFmTrack? = null,
    val lastFmArtistInfo: com.beatraxus.app.repository.lastfm.LastFmArtistDetail? = null,
    val lastFmAlbumInfo: com.beatraxus.app.repository.lastfm.LastFmAlbum? = null,
    val isLoadingOnlineInfo: Boolean = false,

    // Online Metadata for selected song (in lists/popups)
    val selectedLastFmTrackInfo: com.beatraxus.app.repository.lastfm.LastFmTrack? = null,
    val selectedLastFmArtistInfo: com.beatraxus.app.repository.lastfm.LastFmArtistDetail? = null,
    val selectedLastFmAlbumInfo: com.beatraxus.app.repository.lastfm.LastFmAlbum? = null,
    val isSelectedLoadingOnlineInfo: Boolean = false,

    val lyrics: List<LrcLine> = emptyList(),
    val lyricsCurrentIndex: Int = -1,
    val lyricsOffsetMs: Long = 0L,
    val isLoadingLyrics: Boolean = false,
    val lyricsCurrentSongId: String? = null,
    val lyricsSource: LyricsSource? = null,
    val lyricsErrorMessage: String? = null, // surfaced to UI on a failed manual "search online" (was previously swallowed silently)
    val sleepTimerRemainingSeconds: Int = 0,
    val isSleepTimerActive: Boolean = false,
    val sleepTimerFinishTrack: Boolean = false,
    val sleepTimerPlayCount: Int = 0, // 0 means play count timer inactive
    val sleepTimerRemainingPlayCount: Int = 0,
    val musicFolders: List<String> = emptyList(),
    val blockedFolders: List<String> = emptyList(),
    val triggerFolderPicker: Boolean = false,
    val showScanOptions: Boolean = false,
    val showVolumeOverlay: Boolean = false,
    val settingsIconX: Float = 0f,
    val settingsIconY: Float = 0f,
    val selectedCloudEmail: String? = null,
    val selectedTelegramChannelUrl: String? = null,
    val libraryMode: LibraryMode = LibraryMode.LOCAL,
    val playbackMode: PlaybackMode = PlaybackMode.AUDIO,
    // Cloud
    val driveAccounts: List<com.beatraxus.app.repository.DriveAccount> = emptyList(),
    val dropboxAccounts: List<com.beatraxus.app.repository.DropboxAccount> = emptyList(),
    val boxAccounts: List<com.beatraxus.app.repository.BoxAccount> = emptyList(),
    val nextcloudAccounts: List<com.beatraxus.app.repository.NextcloudAccount> = emptyList(),
    val telegramChannels: List<TelegramChannel> = emptyList(),
    val smbServers: List<com.beatraxus.app.repository.SmbServer> = emptyList(),
    val ftpServers: List<com.beatraxus.app.repository.FtpServer> = emptyList(),
    // Last.fm
    val lastFmUsername: String? = null,
    val scrobblingEnabled: Boolean = true,
    // Sync Settings
    val metadataNetworkType: NetworkType = NetworkType.ASK_MOBILE,
    val dataSaverEnabled: Boolean = false,
    val artworkEnrichmentEnabled: Boolean = true,
    val syncQuality: SyncQuality = SyncQuality.MEDIUM,
    val backgroundSyncEnabled: Boolean = true,
    val isEnrichmentPaused: Boolean = false,
    val enrichmentStatus: String? = null,
    val telegramAuthState: AuthState = AuthState.NotReady,
    val isSubmittingTelegram: Boolean = false,
    val telegramAuthError: String? = null,
    val castErrorMessage: String? = null,
    val showTelegramPhoneForm: Boolean = false,
    val isIgnoringBatteryOptimizations: Boolean = false,
    val isOemBatteryManagerDetected: Boolean = false,
    val gdriveAllowedFormats: Set<String> = emptySet(),
    val telegramAllowedFormats: Set<String> = emptySet(),

    val chapters: List<ChapterEntity> = emptyList(),
    val highlights: List<HighlightEntity> = emptyList(),
    val bookmarks: List<BookmarkEntity> = emptyList(),
    val loudnessData: FloatArray? = null,
    val spectrumData: FloatArray? = null,
    val bufferedProgress: Float = 0f,

    // Videos
    val videos: List<com.beatraxus.app.model.Video> = emptyList(),
    val videoFolders: List<com.beatraxus.app.model.VideoFolder> = emptyList(),
    val isLoadingVideos: Boolean = false,
    val activeVideoQueue: List<com.beatraxus.app.model.Video> = emptyList(),
    val navigateToVideoPlayer: String? = null,
    val bgVideoActive: Boolean = false,
    val bgVideoId: String? = null,
    val bgVideoPos: Long = 0L,

    // Continue Watching
    val continueWatching: List<Pair<Video, VideoRecentlyPlayedEntity>> = emptyList(),

    // Source chip (Telegram, Google Drive, ...) filtering the cloud / combined video library. null = all sources.
    val selectedVideoSource: VideoSource? = null
)
{
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PlayerUiState) return false
        if (lyricsProviderId != other.lyricsProviderId) return false
        if (lyricsCandidates != other.lyricsCandidates) return false
        if (isLoadingLyricsCandidates != other.isLoadingLyricsCandidates) return false
        return currentSong == other.currentSong &&
                isPlaying == other.isPlaying &&
                progressMs == other.progressMs &&
                isBuffering == other.isBuffering &&
                inputSampleRate == other.inputSampleRate &&
                outputSampleRate == other.outputSampleRate &&
                outputBitDepth == other.outputBitDepth &&
                outputDevice == other.outputDevice &&
                outputMode == other.outputMode &&
                hiResDirectSupported == other.hiResDirectSupported &&
                hiResCapabilitySummary == other.hiResCapabilitySummary &&
                usbExclusiveActive == other.usbExclusiveActive &&
                usbDeviceName == other.usbDeviceName &&
                outputMaxSampleRate == other.outputMaxSampleRate &&
                outputMaxBitDepth == other.outputMaxBitDepth &&
                isLoadingLibrary == other.isLoadingLibrary &&
                isScanning == other.isScanning &&
                isFullScanning == other.isFullScanning &&
                isCloudScanning == other.isCloudScanning &&
                scanProgress == other.scanProgress &&
                scanCount == other.scanCount &&
                albumCount == other.albumCount &&
                artistCount == other.artistCount &&
                cloudSongCount == other.cloudSongCount &&
                cloudAlbumCount == other.cloudAlbumCount &&
                cloudArtistCount == other.cloudArtistCount &&
                showSyncStatusOnHome == other.showSyncStatusOnHome &&
                isSyncFinishedRecently == other.isSyncFinishedRecently &&
                permissionDenied == other.permissionDenied &&
                errorMessage == other.errorMessage &&
                driveErrorMessage == other.driveErrorMessage &&
                dropboxErrorMessage == other.dropboxErrorMessage &&
                boxErrorMessage == other.boxErrorMessage &&
                nextcloudErrorMessage == other.nextcloudErrorMessage &&
                telegramSyncErrorMessage == other.telegramSyncErrorMessage &&
                shuffleMode == other.shuffleMode &&
                repeatMode == other.repeatMode &&
                currentView == other.currentView &&
                selectedItemName == other.selectedItemName &&
                showFullPlayer == other.showFullPlayer &&
                showQueue == other.showQueue &&
                showSongInfo == other.showSongInfo &&
                pendingInspectorReturnSong == other.pendingInspectorReturnSong &&
                previousSongs == other.previousSongs &&
                upcomingSongs == other.upcomingSongs &&
                searchQuery == other.searchQuery &&
                authRecoveryIntent == other.authRecoveryIntent &&
                isMultiSelectMode == other.isMultiSelectMode &&
                selectedIds == other.selectedIds &&
                sortType == other.sortType &&
                isAscending == other.isAscending &&
                recentSortType == other.recentSortType &&
                recentSortAscending == other.recentSortAscending &&
                videoSortType == other.videoSortType &&
                videoSortAscending == other.videoSortAscending &&
                hiddenSongIds == other.hiddenSongIds &&
                minSongDurationSec == other.minSongDurationSec &&
                qualityTierFilter == other.qualityTierFilter &&
                viewMode == other.viewMode &&
                isSearchActive == other.isSearchActive &&
                bitDepth == other.bitDepth &&
                bitrate == other.bitrate &&
                format == other.format &&
                pipelineOutputPath == other.pipelineOutputPath &&
                pipelineDvcEnabled == other.pipelineDvcEnabled &&
                pipelineResamplerEnabled == other.pipelineResamplerEnabled &&
                pipelineResamplerType == other.pipelineResamplerType &&
                pipelineActiveEffects == other.pipelineActiveEffects &&
                isOnline == other.isOnline &&
                pipelineSummary == other.pipelineSummary &&
                autoEqProfileName == other.autoEqProfileName &&
                dsp == other.dsp &&
                appearance == other.appearance &&
                resamplingEnabled == other.resamplingEnabled &&
                currentFolderPath == other.currentFolderPath &&
                isFirstRun == other.isFirstRun &&
                previousView == other.previousView &&
                wasSearchingBeforeDetail == other.wasSearchingBeforeDetail &&
                useOriginalQualityArt == other.useOriginalQualityArt &&
                showLyrics == other.showLyrics &&
                cameFromNowPlaying == other.cameFromNowPlaying &&
                lastFmTrackInfo == other.lastFmTrackInfo &&
                lastFmArtistInfo == other.lastFmArtistInfo &&
                lastFmAlbumInfo == other.lastFmAlbumInfo &&
                isLoadingOnlineInfo == other.isLoadingOnlineInfo &&
                selectedLastFmTrackInfo == other.selectedLastFmTrackInfo &&
                selectedLastFmArtistInfo == other.selectedLastFmArtistInfo &&
                selectedLastFmAlbumInfo == other.selectedLastFmAlbumInfo &&
                isSelectedLoadingOnlineInfo == other.isSelectedLoadingOnlineInfo &&
                lyrics == other.lyrics &&
                lyricsCurrentIndex == other.lyricsCurrentIndex &&
                lyricsOffsetMs == other.lyricsOffsetMs &&
                isLoadingLyrics == other.isLoadingLyrics &&
                lyricsCurrentSongId == other.lyricsCurrentSongId &&
                lyricsSource == other.lyricsSource &&
                lyricsErrorMessage == other.lyricsErrorMessage &&
                sleepTimerRemainingSeconds == other.sleepTimerRemainingSeconds &&
                isSleepTimerActive == other.isSleepTimerActive &&
                sleepTimerFinishTrack == other.sleepTimerFinishTrack &&
                sleepTimerPlayCount == other.sleepTimerPlayCount &&
                sleepTimerRemainingPlayCount == other.sleepTimerRemainingPlayCount &&
                musicFolders == other.musicFolders &&
                blockedFolders == other.blockedFolders &&
                triggerFolderPicker == other.triggerFolderPicker &&
                // Without these two, StateFlow treats the new state as unchanged and drops the update.
                triggerVideoFolderPicker == other.triggerVideoFolderPicker &&
                musicFolderStats == other.musicFolderStats &&
                showScanOptions == other.showScanOptions &&
                selectedCloudEmail == other.selectedCloudEmail &&
                selectedTelegramChannelUrl == other.selectedTelegramChannelUrl &&
                libraryMode == other.libraryMode &&
                playbackMode == other.playbackMode &&
                driveAccounts == other.driveAccounts &&
                dropboxAccounts == other.dropboxAccounts &&
                boxAccounts == other.boxAccounts &&
                nextcloudAccounts == other.nextcloudAccounts &&
                telegramChannels == other.telegramChannels &&
                smbServers == other.smbServers &&
                ftpServers == other.ftpServers &&
                lastFmUsername == other.lastFmUsername &&
                scrobblingEnabled == other.scrobblingEnabled &&
                metadataNetworkType == other.metadataNetworkType &&
                dataSaverEnabled == other.dataSaverEnabled &&
                artworkEnrichmentEnabled == other.artworkEnrichmentEnabled &&
                syncQuality == other.syncQuality &&
                backgroundSyncEnabled == other.backgroundSyncEnabled &&
                isEnrichmentPaused == other.isEnrichmentPaused &&
                enrichmentStatus == other.enrichmentStatus &&
                telegramAuthState == other.telegramAuthState &&
                isSubmittingTelegram == other.isSubmittingTelegram &&
                telegramAuthError == other.telegramAuthError &&
                castErrorMessage == other.castErrorMessage &&
                showTelegramPhoneForm == other.showTelegramPhoneForm &&
                isIgnoringBatteryOptimizations == other.isIgnoringBatteryOptimizations &&
                isOemBatteryManagerDetected == other.isOemBatteryManagerDetected &&
                gdriveAllowedFormats == other.gdriveAllowedFormats &&
                telegramAllowedFormats == other.telegramAllowedFormats &&
                chapters == other.chapters &&
                highlights == other.highlights &&
                bookmarks == other.bookmarks &&
                (loudnessData contentEquals other.loudnessData) &&
                (spectrumData contentEquals other.spectrumData) &&
                bufferedProgress == other.bufferedProgress &&
                videos == other.videos &&
                videoFolders == other.videoFolders &&
                isLoadingVideos == other.isLoadingVideos &&
                activeVideoQueue == other.activeVideoQueue &&
                continueWatching == other.continueWatching &&
                selectedVideoSource == other.selectedVideoSource &&
                navigateToVideoPlayer == other.navigateToVideoPlayer
    }

    override fun hashCode(): Int {
        var result = currentSong?.hashCode() ?: 0
        result = 31 * result + continueWatching.hashCode()
        result = 31 * result + (selectedVideoSource?.hashCode() ?: 0)
        result = 31 * result + (lyricsProviderId?.hashCode() ?: 0)
        result = 31 * result + lyricsCandidates.hashCode()
        result = 31 * result + isLoadingLyricsCandidates.hashCode()
        result = 31 * result + isPlaying.hashCode()
        result = 31 * result + progressMs.hashCode()
        result = 31 * result + isBuffering.hashCode()
        result = 31 * result + inputSampleRate
        result = 31 * result + outputSampleRate
        result = 31 * result + outputBitDepth
        result = 31 * result + outputDevice.hashCode()
        result = 31 * result + outputMode.hashCode()
        result = 31 * result + hiResDirectSupported.hashCode()
        result = 31 * result + hiResCapabilitySummary.hashCode()
        result = 31 * result + usbExclusiveActive.hashCode()
        result = 31 * result + usbDeviceName.hashCode()
        result = 31 * result + outputMaxSampleRate
        result = 31 * result + outputMaxBitDepth
        result = 31 * result + isLoadingLibrary.hashCode()
        result = 31 * result + isScanning.hashCode()
        result = 31 * result + isFullScanning.hashCode()
        result = 31 * result + isCloudScanning.hashCode()
        result = 31 * result + scanProgress.hashCode()
        result = 31 * result + scanCount
        result = 31 * result + albumCount
        result = 31 * result + artistCount
        result = 31 * result + cloudSongCount
        result = 31 * result + cloudAlbumCount
        result = 31 * result + cloudArtistCount
        result = 31 * result + showSyncStatusOnHome.hashCode()
        result = 31 * result + isSyncFinishedRecently.hashCode()
        result = 31 * result + permissionDenied.hashCode()
        result = 31 * result + (errorMessage?.hashCode() ?: 0)
        result = 31 * result + (driveErrorMessage?.hashCode() ?: 0)
        result = 31 * result + (dropboxErrorMessage?.hashCode() ?: 0)
        result = 31 * result + (boxErrorMessage?.hashCode() ?: 0)
        result = 31 * result + (nextcloudErrorMessage?.hashCode() ?: 0)
        result = 31 * result + (telegramSyncErrorMessage?.hashCode() ?: 0)
        result = 31 * result + shuffleMode.hashCode()
        result = 31 * result + repeatMode
        result = 31 * result + currentView.hashCode()
        result = 31 * result + (selectedItemName?.hashCode() ?: 0)
        result = 31 * result + showFullPlayer.hashCode()
        result = 31 * result + showQueue.hashCode()
        result = 31 * result + showSongInfo.hashCode()
        result = 31 * result + (pendingInspectorReturnSong?.hashCode() ?: 0)
        result = 31 * result + previousSongs.hashCode()
        result = 31 * result + upcomingSongs.hashCode()
        result = 31 * result + searchQuery.hashCode()
        result = 31 * result + (authRecoveryIntent?.hashCode() ?: 0)
        result = 31 * result + isMultiSelectMode.hashCode()
        result = 31 * result + selectedIds.hashCode()
        result = 31 * result + sortType.hashCode()
        result = 31 * result + isAscending.hashCode()
        result = 31 * result + (recentSortType?.hashCode() ?: 0)
        result = 31 * result + recentSortAscending.hashCode()
        result = 31 * result + videoSortType.hashCode()
        result = 31 * result + videoSortAscending.hashCode()
        result = 31 * result + hiddenSongIds.hashCode()
        result = 31 * result + minSongDurationSec
        result = 31 * result + (qualityTierFilter?.hashCode() ?: 0)
        result = 31 * result + viewMode.hashCode()
        result = 31 * result + isSearchActive.hashCode()
        result = 31 * result + bitDepth
        result = 31 * result + bitrate
        result = 31 * result + format.hashCode()
        result = 31 * result + pipelineOutputPath.hashCode()
        result = 31 * result + pipelineDvcEnabled.hashCode()
        result = 31 * result + pipelineResamplerEnabled.hashCode()
        result = 31 * result + pipelineResamplerType.hashCode()
        result = 31 * result + pipelineActiveEffects.hashCode()
        result = 31 * result + isOnline.hashCode()
        result = 31 * result + pipelineSummary.hashCode()
        result = 31 * result + (autoEqProfileName?.hashCode() ?: 0)
        result = 31 * result + dsp.hashCode()
        result = 31 * result + appearance.hashCode()
        result = 31 * result + resamplingEnabled.hashCode()
        result = 31 * result + (currentFolderPath?.hashCode() ?: 0)
        result = 31 * result + isFirstRun.hashCode()
        result = 31 * result + (previousView?.hashCode() ?: 0)
        result = 31 * result + wasSearchingBeforeDetail.hashCode()
        result = 31 * result + useOriginalQualityArt.hashCode()
        result = 31 * result + showLyrics.hashCode()
        result = 31 * result + cameFromNowPlaying.hashCode()
        result = 31 * result + (lastFmTrackInfo?.hashCode() ?: 0)
        result = 31 * result + (lastFmArtistInfo?.hashCode() ?: 0)
        result = 31 * result + (lastFmAlbumInfo?.hashCode() ?: 0)
        result = 31 * result + isLoadingOnlineInfo.hashCode()
        result = 31 * result + (selectedLastFmTrackInfo?.hashCode() ?: 0)
        result = 31 * result + (selectedLastFmArtistInfo?.hashCode() ?: 0)
        result = 31 * result + (selectedLastFmAlbumInfo?.hashCode() ?: 0)
        result = 31 * result + isSelectedLoadingOnlineInfo.hashCode()
        result = 31 * result + (lyrics?.hashCode() ?: 0)
        result = 31 * result + lyricsCurrentIndex
        result = 31 * result + lyricsOffsetMs.hashCode()
        result = 31 * result + isLoadingLyrics.hashCode()
        result = 31 * result + (lyricsCurrentSongId?.hashCode() ?: 0)
        result = 31 * result + (lyricsSource?.hashCode() ?: 0)
        result = 31 * result + (lyricsErrorMessage?.hashCode() ?: 0)
        result = 31 * result + sleepTimerRemainingSeconds
        result = 31 * result + isSleepTimerActive.hashCode()
        result = 31 * result + sleepTimerFinishTrack.hashCode()
        result = 31 * result + sleepTimerPlayCount
        result = 31 * result + sleepTimerRemainingPlayCount
        result = 31 * result + musicFolders.hashCode()
        result = 31 * result + blockedFolders.hashCode()
        result = 31 * result + triggerFolderPicker.hashCode()
        result = 31 * result + triggerVideoFolderPicker.hashCode()
        result = 31 * result + musicFolderStats.hashCode()
        result = 31 * result + showScanOptions.hashCode()
        result = 31 * result + (selectedCloudEmail?.hashCode() ?: 0)
        result = 31 * result + (selectedTelegramChannelUrl?.hashCode() ?: 0)
        result = 31 * result + libraryMode.hashCode()
        result = 31 * result + playbackMode.hashCode()
        result = 31 * result + driveAccounts.hashCode()
        result = 31 * result + dropboxAccounts.hashCode()
        result = 31 * result + boxAccounts.hashCode()
        result = 31 * result + nextcloudAccounts.hashCode()
        result = 31 * result + telegramChannels.hashCode()
        result = 31 * result + smbServers.hashCode()
        result = 31 * result + ftpServers.hashCode()
        result = 31 * result + (lastFmUsername?.hashCode() ?: 0)
        result = 31 * result + scrobblingEnabled.hashCode()
        result = 31 * result + metadataNetworkType.hashCode()
        result = 31 * result + dataSaverEnabled.hashCode()
        result = 31 * result + artworkEnrichmentEnabled.hashCode()
        result = 31 * result + syncQuality.hashCode()
        result = 31 * result + backgroundSyncEnabled.hashCode()
        result = 31 * result + isEnrichmentPaused.hashCode()
        result = 31 * result + (enrichmentStatus?.hashCode() ?: 0)
        result = 31 * result + telegramAuthState.hashCode()
        result = 31 * result + isSubmittingTelegram.hashCode()
        result = 31 * result + (telegramAuthError?.hashCode() ?: 0)
        result = 31 * result + (castErrorMessage?.hashCode() ?: 0)
        result = 31 * result + showTelegramPhoneForm.hashCode()
        result = 31 * result + isIgnoringBatteryOptimizations.hashCode()
        result = 31 * result + isOemBatteryManagerDetected.hashCode()
        result = 31 * result + gdriveAllowedFormats.hashCode()
        result = 31 * result + telegramAllowedFormats.hashCode()
        result = 31 * result + chapters.hashCode()
        result = 31 * result + highlights.hashCode()
        result = 31 * result + bookmarks.hashCode()
        result = 31 * result + (loudnessData?.contentHashCode() ?: 0)
        result = 31 * result + (spectrumData?.contentHashCode() ?: 0)
        result = 31 * result + bufferedProgress.hashCode()
        result = 31 * result + videos.hashCode()
        result = 31 * result + videoFolders.hashCode()
        result = 31 * result + isLoadingVideos.hashCode()
        result = 31 * result + activeVideoQueue.hashCode()
        result = 31 * result + (navigateToVideoPlayer?.hashCode() ?: 0)
        result = 31 * result + showSongInfo.hashCode()
        result = 31 * result + (pendingInspectorReturnSong?.hashCode() ?: 0)
        result = 31 * result + upcomingSongs.hashCode()
        result = 31 * result + searchQuery.hashCode()
        result = 31 * result + isMultiSelectMode.hashCode()
        result = 31 * result + selectedIds.hashCode()
        result = 31 * result + sortType.hashCode()
        result = 31 * result + isAscending.hashCode()
        result = 31 * result + viewMode.hashCode()
        result = 31 * result + isSearchActive.hashCode()
        result = 31 * result + bitDepth
        result = 31 * result + bitrate
        result = 31 * result + format.hashCode()
        result = 31 * result + pipelineOutputPath.hashCode()
        result = 31 * result + pipelineDvcEnabled.hashCode()
        result = 31 * result + pipelineResamplerEnabled.hashCode()
        result = 31 * result + pipelineResamplerType.hashCode()
        result = 31 * result + pipelineActiveEffects.hashCode()
        result = 31 * result + pipelineSummary.hashCode()
        result = 31 * result + (autoEqProfileName?.hashCode() ?: 0)
        result = 31 * result + dsp.hashCode()
        result = 31 * result + appearance.hashCode()
        result = 31 * result + resamplingEnabled.hashCode()
        result = 31 * result + (currentFolderPath?.hashCode() ?: 0)
        result = 31 * result + isFirstRun.hashCode()
        result = 31 * result + (previousView?.hashCode() ?: 0)
        result = 31 * result + wasSearchingBeforeDetail.hashCode()
        result = 31 * result + useOriginalQualityArt.hashCode()
        result = 31 * result + showLyrics.hashCode()
        result = 31 * result + cameFromNowPlaying.hashCode()
        result = 31 * result + (lastFmTrackInfo?.hashCode() ?: 0)
        result = 31 * result + (lastFmArtistInfo?.hashCode() ?: 0)
        result = 31 * result + (lastFmAlbumInfo?.hashCode() ?: 0)
        result = 31 * result + isLoadingOnlineInfo.hashCode()
        result = 31 * result + (selectedLastFmTrackInfo?.hashCode() ?: 0)
        result = 31 * result + (selectedLastFmArtistInfo?.hashCode() ?: 0)
        result = 31 * result + (selectedLastFmAlbumInfo?.hashCode() ?: 0)
        result = 31 * result + isSelectedLoadingOnlineInfo.hashCode()
        result = 31 * result + lyrics.hashCode()
        result = 31 * result + lyricsCurrentIndex
        result = 31 * result + lyricsOffsetMs.hashCode()
        result = 31 * result + isLoadingLyrics.hashCode()
        result = 31 * result + (lyricsCurrentSongId?.hashCode() ?: 0)
        result = 31 * result + (lyricsSource?.hashCode() ?: 0)
        result = 31 * result + (lyricsErrorMessage?.hashCode() ?: 0)
        result = 31 * result + sleepTimerRemainingSeconds
        result = 31 * result + isSleepTimerActive.hashCode()
        result = 31 * result + sleepTimerFinishTrack.hashCode()
        result = 31 * result + sleepTimerPlayCount
        result = 31 * result + sleepTimerRemainingPlayCount
        result = 31 * result + musicFolders.hashCode()
        result = 31 * result + blockedFolders.hashCode()
        result = 31 * result + triggerFolderPicker.hashCode()
        result = 31 * result + showScanOptions.hashCode()
        result = 31 * result + (selectedCloudEmail?.hashCode() ?: 0)
        result = 31 * result + (selectedTelegramChannelUrl?.hashCode() ?: 0)
        result = 31 * result + libraryMode.hashCode()
        result = 31 * result + playbackMode.hashCode()
        result = 31 * result + driveAccounts.hashCode()
        result = 31 * result + dropboxAccounts.hashCode()
        result = 31 * result + boxAccounts.hashCode()
        result = 31 * result + nextcloudAccounts.hashCode()
        result = 31 * result + telegramChannels.hashCode()
        result = 31 * result + smbServers.hashCode()
        result = 31 * result + ftpServers.hashCode()
        result = 31 * result + (lastFmUsername?.hashCode() ?: 0)
        result = 31 * result + scrobblingEnabled.hashCode()
        result = 31 * result + metadataNetworkType.hashCode()
        result = 31 * result + dataSaverEnabled.hashCode()
        result = 31 * result + artworkEnrichmentEnabled.hashCode()
        result = 31 * result + syncQuality.hashCode()
        result = 31 * result + backgroundSyncEnabled.hashCode()
        result = 31 * result + isEnrichmentPaused.hashCode()
        result = 31 * result + (enrichmentStatus?.hashCode() ?: 0)
        result = 31 * result + telegramAuthState.hashCode()
        result = 31 * result + isSubmittingTelegram.hashCode()
        result = 31 * result + (telegramAuthError?.hashCode() ?: 0)
        result = 31 * result + (castErrorMessage?.hashCode() ?: 0)
        result = 31 * result + showTelegramPhoneForm.hashCode()
        result = 31 * result + isIgnoringBatteryOptimizations.hashCode()
        result = 31 * result + isOemBatteryManagerDetected.hashCode()
        result = 31 * result + gdriveAllowedFormats.hashCode()
        result = 31 * result + telegramAllowedFormats.hashCode()
        result = 31 * result + videos.hashCode()
        result = 31 * result + videoFolders.hashCode()
        result = 31 * result + isLoadingVideos.hashCode()
        return result
    }
}
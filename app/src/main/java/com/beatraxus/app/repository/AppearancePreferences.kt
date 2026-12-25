package com.beatraxus.app.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.beatraxus.app.model.AppearanceConfig
import com.beatraxus.app.model.NowPlayingBackgroundMode
import com.beatraxus.app.model.MiniPlayerStyle
import com.beatraxus.app.model.AlbumArtTransform
import com.beatraxus.app.model.QualityBadgeStyle
import com.beatraxus.app.model.SeekbarStyle
import com.beatraxus.app.model.ToggleStyle
import com.beatraxus.app.model.IconStyle
import com.beatraxus.app.model.IconScope
import com.beatraxus.app.model.SliderStyle
import com.beatraxus.app.repository.lyrics.LyricsProviderRegistry
import com.beatraxus.app.theme.ThemeCodec
import com.beatraxus.app.theme.ThemeHome
import com.beatraxus.app.theme.ThemeSpec
import com.beatraxus.app.theme.ThemeSurface
import com.beatraxus.app.theme.backgroundFor
import com.beatraxus.app.ui.theme.DspPalette
import com.beatraxus.app.utils.DeviceUtils
import com.beatraxus.app.utils.HomePlaylistKeys
import com.beatraxus.app.utils.HomeSectionKeys
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "appearance_settings")

class AppearancePreferences(context: Context) {
    private val dataStore = context.dataStore

    /** For the full data backup. */
    val rawStore get() = dataStore

    val appearanceConfig: Flow<AppearanceConfig> = dataStore.data.map { preferences ->
        val isClassic = DeviceUtils.isClassicDevice()
        val defaultMode = if (isClassic) NowPlayingBackgroundMode.BLACK.name else NowPlayingBackgroundMode.BLUR.name
        val defaultNowPlayingMode = if (isClassic) NowPlayingBackgroundMode.SOLID.name else NowPlayingBackgroundMode.BLUR.name

        AppearanceConfig(
            nowPlayingBackgroundMode = NowPlayingBackgroundMode.valueOf(
                preferences[NOW_PLAYING_BACKGROUND_MODE] ?: defaultNowPlayingMode
            ),
            nowPlayingSolidColorIntensity = preferences[SOLID_COLOR_INTENSITY] ?: 0.6f,
            nowPlayingSolidColorDarkness = preferences[SOLID_COLOR_DARKNESS] ?: 0.4f,
            nowPlayingBlurIntensity = preferences[BLUR_INTENSITY] ?: 210f,
            nowPlayingBlurDarkness = preferences[BLUR_DARKNESS] ?: 0.3f,
            nowPlayingFullCoverArt = preferences[NOW_PLAYING_FULL_COVER_ART] ?: true,
            nowPlayingHdCover = preferences[NOW_PLAYING_HD_COVER] ?: true,
            nowPlayingAlwaysExpandLyrics = preferences[NOW_PLAYING_ALWAYS_EXPAND_LYRICS] ?: true,
            lyricDesign = runCatching { com.beatraxus.app.model.LyricDesign.valueOf(preferences[LYRIC_DESIGN] ?: "") }
                .getOrDefault(com.beatraxus.app.model.LyricDesign.SOUNDSTAGE),
            lyricDesignReactive = preferences[LYRIC_DESIGN_REACTIVE] ?: true,
            lyricStageFollowBall = preferences[LYRIC_STAGE_FOLLOW_BALL] ?: false,
            lyricInkAlbumColor = preferences[LYRIC_INK_ALBUM_COLOR] ?: true,
            lyricInkBrightUnsung = preferences[LYRIC_INK_BRIGHT_UNSUNG] ?: false,
            nowPlayingSwipeChangeTrack = preferences[NOW_PLAYING_SWIPE_CHANGE_TRACK] ?: true,
            nowPlayingHideTopBar = preferences[NOW_PLAYING_HIDE_TOP_BAR] ?: true,
            // On by default, except on classic (low-end) devices, which already default to plain backgrounds.
            nowPlayingAnimatedBackground = preferences[NOW_PLAYING_ANIMATED_BG] ?: !isClassic,
            miniPlayerAnimatedBackground = preferences[MINI_PLAYER_ANIMATED_BG] ?: !isClassic,
            // Animations removed in older versions fall back to the soft fade.
            albumArtTransform = runCatching {
                AlbumArtTransform.valueOf(preferences[ALBUM_ART_TRANSFORM] ?: AlbumArtTransform.SOFT_FADE.name)
            }.getOrDefault(AlbumArtTransform.SOFT_FADE),
            qualityBadgeStyle = QualityBadgeStyle.valueOf(
                preferences[QUALITY_BADGE_STYLE] ?: QualityBadgeStyle.GLASSMORPHIC.name
            ),
            // Removed styles saved by older versions safely fall back to Beatraxus Pulse.
            seekbarStyle = runCatching {
                SeekbarStyle.valueOf(preferences[SEEKBAR_STYLE] ?: SeekbarStyle.BEATRAXUS_MATRIX.name)
            }.getOrDefault(SeekbarStyle.BEATRAXUS_MATRIX),
            toggleStyle = runCatching {
                ToggleStyle.valueOf(preferences[TOGGLE_STYLE] ?: ToggleStyle.ROCKER.name)
            }.getOrDefault(ToggleStyle.ROCKER),
            sliderStyle = runCatching {
                SliderStyle.valueOf(preferences[SLIDER_STYLE] ?: SliderStyle.RULER.name)
            }.getOrDefault(SliderStyle.RULER),
            mainIconStyle = readIconStyle(preferences, IconScope.MAIN),
            nowPlayingIconStyle = readIconStyle(preferences, IconScope.NOW_PLAYING),
            homeIconStyle = readIconStyle(preferences, IconScope.HOME),
            settingsIconStyle = readIconStyle(preferences, IconScope.SETTINGS),
            dspIconStyle = readIconStyle(preferences, IconScope.DSP),
            videoIconStyle = readIconStyle(preferences, IconScope.VIDEO),

            // Home Screen Sections
            showGreetingHeader = preferences[SHOW_GREETING_HEADER] ?: true,
            showBrowseByMood = preferences[SHOW_BROWSE_BY_MOOD] ?: true,
            showMadeForYou = preferences[SHOW_MADE_FOR_YOU] ?: true,
            showListenAgain = preferences[SHOW_LISTEN_AGAIN] ?: true,
            showRecentlyAddedHome = preferences[SHOW_RECENTLY_ADDED_HOME] ?: true,
            showYourFavoritesHome = preferences[SHOW_YOUR_FAVORITES_HOME] ?: true,
            showFeaturedAlbums = preferences[SHOW_FEATURED_ALBUMS] ?: true,
            showArtistsYouLove = preferences[SHOW_ARTISTS_YOU_LOVE] ?: true,
            showYourPlaylists = preferences[SHOW_YOUR_PLAYLISTS] ?: true,
            hiddenHomeSections = preferences[HIDDEN_HOME_SECTIONS] ?: emptySet(),

            // Main Screen Background
            mainBackgroundMode = NowPlayingBackgroundMode.valueOf(
                preferences[MAIN_BACKGROUND_MODE] ?: defaultMode
            ),
            mainSolidColorIntensity = preferences[MAIN_SOLID_COLOR_INTENSITY] ?: 0.6f,
            mainSolidColorDarkness = preferences[MAIN_SOLID_COLOR_DARKNESS] ?: 0.4f,
            mainBlurIntensity = preferences[MAIN_BLUR_INTENSITY] ?: 120f,
            mainBlurDarkness = preferences[MAIN_BLUR_DARKNESS] ?: 0.5f,

            // Home Screen Background
            homeBackgroundMode = NowPlayingBackgroundMode.valueOf(
                preferences[HOME_BACKGROUND_MODE] ?: defaultMode
            ),
            homeSolidColorIntensity = preferences[HOME_SOLID_COLOR_INTENSITY] ?: 0.6f,
            homeSolidColorDarkness = preferences[HOME_SOLID_COLOR_DARKNESS] ?: 0.4f,
            homeBlurIntensity = preferences[HOME_BLUR_INTENSITY] ?: 120f,
            homeBlurDarkness = preferences[HOME_BLUR_DARKNESS] ?: 0.5f,

            // Settings Screen Background
            settingsBackgroundMode = NowPlayingBackgroundMode.valueOf(
                preferences[SETTINGS_BACKGROUND_MODE] ?: defaultMode
            ),
            settingsSolidColorIntensity = preferences[SETTINGS_SOLID_COLOR_INTENSITY] ?: 0.6f,
            settingsSolidColorDarkness = preferences[SETTINGS_SOLID_COLOR_DARKNESS] ?: 0.4f,
            settingsBlurIntensity = preferences[SETTINGS_BLUR_INTENSITY] ?: 120f,
            settingsBlurDarkness = preferences[SETTINGS_BLUR_DARKNESS] ?: 0.5f,

            // Mini Player Background
            miniPlayerBackgroundMode = NowPlayingBackgroundMode.valueOf(
                preferences[MINI_PLAYER_BACKGROUND_MODE] ?: defaultNowPlayingMode
            ),
            miniPlayerSolidColorIntensity = preferences[MINI_PLAYER_SOLID_COLOR_INTENSITY] ?: 0.6f,
            miniPlayerSolidColorDarkness = preferences[MINI_PLAYER_SOLID_COLOR_DARKNESS] ?: 0.4f,
            miniPlayerBlurIntensity = preferences[MINI_PLAYER_BLUR_INTENSITY] ?: 70f,
            miniPlayerBlurDarkness = preferences[MINI_PLAYER_BLUR_DARKNESS] ?: 0.5f,
            miniPlayerStyle = runCatching {
                MiniPlayerStyle.valueOf(preferences[MINI_PLAYER_STYLE] ?: MiniPlayerStyle.PILL.name)
            }.getOrDefault(MiniPlayerStyle.PILL),
            miniPlayerHeight = preferences[MINI_PLAYER_HEIGHT] ?: 64f,
            miniPlayerCornerRadius = preferences[MINI_PLAYER_CORNER_RADIUS] ?: 36f,
            miniPlayerArtCornerRadius = preferences[MINI_PLAYER_ART_CORNER_RADIUS] ?: 18f,
            miniPlayerShowProgressRing = preferences[MINI_PLAYER_SHOW_PROGRESS_RING] ?: true,
            miniPlayerShowTime = preferences[MINI_PLAYER_SHOW_TIME] ?: true,
            miniPlayerTintFromArt = preferences[MINI_PLAYER_TINT_FROM_ART] ?: true,
            miniPlayerAutoHideAudio = preferences[MINI_PLAYER_AUTO_HIDE_AUDIO] ?: false,
            miniPlayerAutoHideVideo = preferences[MINI_PLAYER_AUTO_HIDE_VIDEO] ?: true,
            miniPlayerArrowOnRight = preferences[MINI_PLAYER_ARROW_ON_RIGHT] ?: false,

            // Orders saved before the extra sections existed get them inserted right after MOODS.
            homeScreenSectionsOrder = preferences[HOME_SCREEN_SECTIONS_ORDER]?.split(",")?.filter { it.isNotBlank() }
                ?.let { HomeSectionKeys.mergeNewSections(it) }
                ?.let { HomeSectionKeys.mergeNewSections(it, HomePlaylistKeys.ALL) } ?: listOf(
                "GREETING", "ACTION_CHIPS", "CLOUD_LIBRARY", "MOODS",
                "PL_CLASSICS", "PL_ULTRA_HD", "PL_COMPOSERS", "PL_ARTISTS", "PL_DUETS", "PL_MOMENTS",
                "GENRES", "DECADES", "HI_RES_VAULT", "REDISCOVER",
                "MADE_FOR_YOU", "LISTEN_AGAIN", "RECENTLY_ADDED",
                "YOUR_FAVORITES", "FEATURED_ALBUMS", "ARTISTS_YOU_LOVE", "YOUR_PLAYLISTS"
            ),
            
            lyricsProviderOrder = run {
                val storedOrder = preferences[LYRICS_PROVIDER_ORDER]?.split(",")?.filter { it.isNotBlank() }
                if (storedOrder != null) {
                    val knownIds = LyricsProviderRegistry.providers.map { it.id }.toSet()
                    val order = storedOrder.filter { it in knownIds }.toMutableList()
                    val missing = LyricsProviderRegistry.defaultOrder.filter { it !in order && it in knownIds }
                    missing.forEach { m -> 
                        val defIdx = LyricsProviderRegistry.defaultOrder.indexOf(m)
                        if (defIdx in 0..order.size) order.add(defIdx, m) else order.add(m)
                    }
                    order
                } else {
                    LyricsProviderRegistry.defaultOrder
                }
            },
            
            lyricsEnabledProviders = run {
                val storedEnabled = preferences[LYRICS_PROVIDERS_ENABLED]?.split(",")?.filter { it.isNotBlank() }?.toSet()
                var finalEnabled = storedEnabled ?: LyricsProviderRegistry.defaultEnabled
                if (finalEnabled.isEmpty()) {
                    finalEnabled = setOf("lrclib")
                }
                finalEnabled
            },
            
            lyricsShowAll = preferences[LYRICS_SHOW_ALL] ?: true,
            alignLyricsBySinger = preferences[ALIGN_LYRICS_BY_SINGER] ?: true,
            lyricsTranslateEnabled = preferences[LYRICS_TRANSLATE_ENABLED] ?: false,
            lyricsTranslateLanguage = preferences[LYRICS_TRANSLATE_LANGUAGE] ?: "en",

            dspPaletteId = preferences[DSP_PALETTE_ID] ?: "beatraxus_amber",
            dspCustomPrimary = preferences[DSP_CUSTOM_PRIMARY] ?: 0xFFFFD60A.toInt(),
            dspCustomSecondary = preferences[DSP_CUSTOM_SECONDARY] ?: 0xFFFF7A00.toInt(),
            surroundRoomTheme = preferences[SURROUND_ROOM_THEME] ?: "dark",
            surroundVisualizerEnabled = preferences[SURROUND_VISUALIZER_ENABLED] ?: true,
            surroundVisualizerStyle = preferences[SURROUND_VISUALIZER_STYLE] ?: "wave",
            surroundShowSpeakerIcons = preferences[SURROUND_SHOW_ICONS] ?: true,
            surroundShowLabels = preferences[SURROUND_SHOW_LABELS] ?: true,
            surroundColorFront = preferences[SURROUND_COLOR_FRONT] ?: 0,
            surroundColorSurround = preferences[SURROUND_COLOR_SURROUND] ?: 0,
            surroundColorRear = preferences[SURROUND_COLOR_REAR] ?: 0,
            surroundColorSub = preferences[SURROUND_COLOR_SUB] ?: 0,
            surroundColorGlow = preferences[SURROUND_COLOR_GLOW] ?: 0,
            surroundShowBeams = preferences[SURROUND_SHOW_BEAMS] ?: true,
            surroundAnimated = preferences[SURROUND_ANIMATED] ?: true,
            surroundShowArcs = preferences[SURROUND_SHOW_ARCS] ?: true,
            surroundShowScreen = preferences[SURROUND_SHOW_SCREEN] ?: true,
            selectedFontId = preferences[SELECTED_FONT_ID] ?: "system",
            activeTheme = preferences[ACTIVE_THEME_JSON]
                ?.let { runCatching { ThemeCodec.parseTheme(it).getOrThrow() }.getOrNull() }
        )
    }

    /**
     * Applies a theme in one atomic edit, so the UI never shows a half-applied look. Every value
     * in [ThemeSpec] was already validated and clamped by [ThemeCodec].
     */
    suspend fun applyTheme(spec: ThemeSpec) {
        dataStore.edit { p ->
            // Drop what only the previous theme set, so it doesn't leak into this one.
            p[ACTIVE_THEME_JSON]
                ?.let { runCatching { ThemeCodec.parseTheme(it).getOrThrow() }.getOrNull() }
                ?.let { removeThemeExtras(p, it) }
            applyThemeHome(p, spec.home)

            p[SEEKBAR_STYLE] = spec.seekbarStyle
            p[SELECTED_FONT_ID] = spec.fontId

            p[DSP_PALETTE_ID] = spec.dspPaletteId
            if (spec.dspPaletteId == DspPalette.CUSTOM_ID) {
                p[DSP_CUSTOM_PRIMARY] = spec.dspPrimary
                p[DSP_CUSTOM_SECONDARY] = spec.dspSecondary
            }

            spec.backgroundFor(ThemeSurface.MAIN).let {
                p[MAIN_BACKGROUND_MODE] = it.mode.name
                p[MAIN_BLUR_INTENSITY] = it.blurIntensity
                p[MAIN_BLUR_DARKNESS] = it.blurDarkness
                p[MAIN_SOLID_COLOR_INTENSITY] = it.solidIntensity
                p[MAIN_SOLID_COLOR_DARKNESS] = it.solidDarkness
            }
            spec.backgroundFor(ThemeSurface.HOME).let {
                p[HOME_BACKGROUND_MODE] = it.mode.name
                p[HOME_BLUR_INTENSITY] = it.blurIntensity
                p[HOME_BLUR_DARKNESS] = it.blurDarkness
                p[HOME_SOLID_COLOR_INTENSITY] = it.solidIntensity
                p[HOME_SOLID_COLOR_DARKNESS] = it.solidDarkness
            }
            spec.backgroundFor(ThemeSurface.SETTINGS).let {
                p[SETTINGS_BACKGROUND_MODE] = it.mode.name
                p[SETTINGS_BLUR_INTENSITY] = it.blurIntensity
                p[SETTINGS_BLUR_DARKNESS] = it.blurDarkness
                p[SETTINGS_SOLID_COLOR_INTENSITY] = it.solidIntensity
                p[SETTINGS_SOLID_COLOR_DARKNESS] = it.solidDarkness
            }
            spec.backgroundFor(ThemeSurface.NOW_PLAYING).let {
                p[NOW_PLAYING_BACKGROUND_MODE] = it.mode.name
                p[BLUR_INTENSITY] = it.blurIntensity
                p[BLUR_DARKNESS] = it.blurDarkness
                p[SOLID_COLOR_INTENSITY] = it.solidIntensity
                p[SOLID_COLOR_DARKNESS] = it.solidDarkness
            }
            spec.backgroundFor(ThemeSurface.MINI_PLAYER).let {
                p[MINI_PLAYER_BACKGROUND_MODE] = it.mode.name
                p[MINI_PLAYER_BLUR_INTENSITY] = it.blurIntensity
                p[MINI_PLAYER_BLUR_DARKNESS] = it.blurDarkness
                p[MINI_PLAYER_SOLID_COLOR_INTENSITY] = it.solidIntensity
                p[MINI_PLAYER_SOLID_COLOR_DARKNESS] = it.solidDarkness
            }

            // Optional sections: only what the theme actually names is written, the rest stays the user's own.
            spec.player?.let { pl ->
                pl.albumArt?.let { p[ALBUM_ART_TRANSFORM] = it }
                pl.qualityBadge?.let { p[QUALITY_BADGE_STYLE] = it }
                pl.miniStyle?.let { p[MINI_PLAYER_STYLE] = it }
                pl.miniHeight?.let { p[MINI_PLAYER_HEIGHT] = it }
                pl.miniCorner?.let { p[MINI_PLAYER_CORNER_RADIUS] = it }
                pl.miniArtCorner?.let { p[MINI_PLAYER_ART_CORNER_RADIUS] = it }
                pl.miniProgressRing?.let { p[MINI_PLAYER_SHOW_PROGRESS_RING] = it }
                pl.miniShowTime?.let { p[MINI_PLAYER_SHOW_TIME] = it }
                pl.miniTintFromArt?.let { p[MINI_PLAYER_TINT_FROM_ART] = it }
            }
            spec.surround?.let { sr ->
                sr.room?.let { p[SURROUND_ROOM_THEME] = it }
                sr.visualizer?.let { p[SURROUND_VISUALIZER_STYLE] = it }
                sr.visualizerEnabled?.let { p[SURROUND_VISUALIZER_ENABLED] = it }
                sr.speakerIcons?.let { p[SURROUND_SHOW_ICONS] = it }
                sr.labels?.let { p[SURROUND_SHOW_LABELS] = it }
                sr.beams?.let { p[SURROUND_SHOW_BEAMS] = it }
                sr.animated?.let { p[SURROUND_ANIMATED] = it }
                sr.arcs?.let { p[SURROUND_SHOW_ARCS] = it }
                sr.screen?.let { p[SURROUND_SHOW_SCREEN] = it }
                sr.colorFront?.let { p[SURROUND_COLOR_FRONT] = it }
                sr.colorSurround?.let { p[SURROUND_COLOR_SURROUND] = it }
                sr.colorRear?.let { p[SURROUND_COLOR_REAR] = it }
                sr.colorSub?.let { p[SURROUND_COLOR_SUB] = it }
                sr.colorGlow?.let { p[SURROUND_COLOR_GLOW] = it }
            }

            spec.style?.let { st ->
                st.toggle?.let { p[TOGGLE_STYLE] = it }
                st.slider?.let { p[SLIDER_STYLE] = it }
                st.iconSet?.let { set -> IconScope.entries.forEach { p[iconStyleKey(it)] = set } }
                st.lyrics?.let { p[LYRIC_DESIGN] = it }
                st.fullCoverArt?.let { p[NOW_PLAYING_FULL_COVER_ART] = it }
                st.animatedBackground?.let {
                    p[NOW_PLAYING_ANIMATED_BG] = it
                    p[MINI_PLAYER_ANIMATED_BG] = it
                }
                st.miniAnimatedBackground?.let { p[MINI_PLAYER_ANIMATED_BG] = it }
                IconScope.entries.forEach { scope ->
                    st.screenIconSets[scope.name.lowercase()]?.let { p[iconStyleKey(scope)] = it }
                }
                st.hideTopBar?.let { p[NOW_PLAYING_HIDE_TOP_BAR] = it }
                st.expandLyrics?.let { p[NOW_PLAYING_ALWAYS_EXPAND_LYRICS] = it }
                st.lyricReactive?.let { p[LYRIC_DESIGN_REACTIVE] = it }
                st.lyricFollowBall?.let { p[LYRIC_STAGE_FOLLOW_BALL] = it }
                st.lyricAlbumInk?.let { p[LYRIC_INK_ALBUM_COLOR] = it }
            }

            p[ACTIVE_THEME_JSON] = ThemeCodec.toJson(spec)
        }
    }

    /**
     * Stops following the theme. The settings it applied stay exactly as they are (they simply
     * become the user's own), only the accent override and the "Theme" tags go away.
     */
    suspend fun clearActiveTheme() {
        dataStore.edit { it.remove(ACTIVE_THEME_JSON) }
    }

    /**
     * Built-in "Default" theme: puts the whole app look (UI only) back to the app's own defaults.
     * It removes every setting [applyTheme] writes (including the optional player/Surround ones), so each one falls back to the default the app
     * ships with (no copy of those numbers to keep in sync), and drops the active theme so the accent
     * override and the "Theme" tags go away too. Audio/DSP settings and the user's data are untouched.
     */
    suspend fun resetThemeToDefault() {
        dataStore.edit { p ->
            p.remove(SEEKBAR_STYLE)
            p.remove(TOGGLE_STYLE)
            p.remove(SLIDER_STYLE)
            IconScope.entries.forEach { p.remove(iconStyleKey(it)) }
            p.remove(SELECTED_FONT_ID)

            p.remove(DSP_PALETTE_ID)
            p.remove(DSP_CUSTOM_PRIMARY)
            p.remove(DSP_CUSTOM_SECONDARY)

            p.remove(MAIN_BACKGROUND_MODE)
            p.remove(MAIN_BLUR_INTENSITY)
            p.remove(MAIN_BLUR_DARKNESS)
            p.remove(MAIN_SOLID_COLOR_INTENSITY)
            p.remove(MAIN_SOLID_COLOR_DARKNESS)

            p.remove(HOME_BACKGROUND_MODE)
            p.remove(HOME_BLUR_INTENSITY)
            p.remove(HOME_BLUR_DARKNESS)
            p.remove(HOME_SOLID_COLOR_INTENSITY)
            p.remove(HOME_SOLID_COLOR_DARKNESS)

            p.remove(SETTINGS_BACKGROUND_MODE)
            p.remove(SETTINGS_BLUR_INTENSITY)
            p.remove(SETTINGS_BLUR_DARKNESS)
            p.remove(SETTINGS_SOLID_COLOR_INTENSITY)
            p.remove(SETTINGS_SOLID_COLOR_DARKNESS)

            p.remove(NOW_PLAYING_BACKGROUND_MODE)
            p.remove(BLUR_INTENSITY)
            p.remove(BLUR_DARKNESS)
            p.remove(SOLID_COLOR_INTENSITY)
            p.remove(SOLID_COLOR_DARKNESS)

            p.remove(MINI_PLAYER_BACKGROUND_MODE)
            p.remove(MINI_PLAYER_BLUR_INTENSITY)
            p.remove(MINI_PLAYER_BLUR_DARKNESS)
            p.remove(MINI_PLAYER_SOLID_COLOR_INTENSITY)
            p.remove(MINI_PLAYER_SOLID_COLOR_DARKNESS)

            // Extras a theme may have set (mini player shape, album art, badge, Surround screen).
            p.remove(ALBUM_ART_TRANSFORM)
            p.remove(QUALITY_BADGE_STYLE)
            p.remove(MINI_PLAYER_STYLE)
            p.remove(MINI_PLAYER_HEIGHT)
            p.remove(MINI_PLAYER_CORNER_RADIUS)
            p.remove(MINI_PLAYER_ART_CORNER_RADIUS)
            p.remove(MINI_PLAYER_SHOW_PROGRESS_RING)
            p.remove(MINI_PLAYER_SHOW_TIME)
            p.remove(MINI_PLAYER_TINT_FROM_ART)
            p.remove(SURROUND_ROOM_THEME)
            p.remove(SURROUND_VISUALIZER_STYLE)
            p.remove(SURROUND_VISUALIZER_ENABLED)
            p.remove(SURROUND_SHOW_ICONS)
            p.remove(SURROUND_SHOW_LABELS)
            p.remove(SURROUND_SHOW_BEAMS)
            p.remove(SURROUND_ANIMATED)
            p.remove(SURROUND_SHOW_ARCS)
            p.remove(SURROUND_SHOW_SCREEN)

            p.remove(LYRIC_DESIGN)
            p.remove(NOW_PLAYING_FULL_COVER_ART)
            p.remove(NOW_PLAYING_ANIMATED_BG)
            p.remove(MINI_PLAYER_ANIMATED_BG)

            // The theme-only extras, and the Home sections the user had before a theme rearranged them.
            listOf(SURROUND_COLOR_FRONT, SURROUND_COLOR_SURROUND, SURROUND_COLOR_REAR, SURROUND_COLOR_SUB, SURROUND_COLOR_GLOW)
                .forEach { p.remove(it) }
            p.remove(NOW_PLAYING_HIDE_TOP_BAR)
            p.remove(NOW_PLAYING_ALWAYS_EXPAND_LYRICS)
            p.remove(LYRIC_DESIGN_REACTIVE)
            p.remove(LYRIC_STAGE_FOLLOW_BALL)
            p.remove(LYRIC_INK_ALBUM_COLOR)
            applyThemeHome(p, null)

            p.remove(ACTIVE_THEME_JSON)
        }
    }

    /** Removes the settings that exist only because [old] set them. */
    private fun removeThemeExtras(p: MutablePreferences, old: ThemeSpec) {
        old.surround?.let { s ->
            if (s.colorFront != null) p.remove(SURROUND_COLOR_FRONT)
            if (s.colorSurround != null) p.remove(SURROUND_COLOR_SURROUND)
            if (s.colorRear != null) p.remove(SURROUND_COLOR_REAR)
            if (s.colorSub != null) p.remove(SURROUND_COLOR_SUB)
            if (s.colorGlow != null) p.remove(SURROUND_COLOR_GLOW)
        }
        old.style?.let { st ->
            if (st.hideTopBar != null) p.remove(NOW_PLAYING_HIDE_TOP_BAR)
            if (st.expandLyrics != null) p.remove(NOW_PLAYING_ALWAYS_EXPAND_LYRICS)
            if (st.lyricReactive != null) p.remove(LYRIC_DESIGN_REACTIVE)
            if (st.lyricFollowBall != null) p.remove(LYRIC_STAGE_FOLLOW_BALL)
            if (st.lyricAlbumInk != null) p.remove(LYRIC_INK_ALBUM_COLOR)
        }
    }

    /**
     * Applies a theme's Home arrangement. The user's own order and hidden sections are kept aside the
     * first time, and put back when the next theme (or Default) says nothing about Home.
     */
    private fun applyThemeHome(p: MutablePreferences, home: ThemeHome?) {
        if (p[HOME_THEMED] == true) {
            val order = p[HOME_BACKUP_ORDER]
            if (order != null) p[HOME_SCREEN_SECTIONS_ORDER] = order else p.remove(HOME_SCREEN_SECTIONS_ORDER)
            val hidden = p[HOME_BACKUP_HIDDEN]
            if (hidden != null) p[HIDDEN_HOME_SECTIONS] = hidden else p.remove(HIDDEN_HOME_SECTIONS)
            forgetHomeBackup(p)
        }
        if (home == null) return
        p[HOME_SCREEN_SECTIONS_ORDER]?.let { p[HOME_BACKUP_ORDER] = it }
        p[HIDDEN_HOME_SECTIONS]?.let { p[HOME_BACKUP_HIDDEN] = it }
        p[HOME_THEMED] = true
        home.order?.let { p[HOME_SCREEN_SECTIONS_ORDER] = it.joinToString(",") }
        home.hidden?.let { p[HIDDEN_HOME_SECTIONS] = it }
    }

    /** Once the user edits Home by hand, what's on screen is theirs and nothing older is restored. */
    private fun forgetHomeBackup(p: MutablePreferences) {
        p.remove(HOME_THEMED)
        p.remove(HOME_BACKUP_ORDER)
        p.remove(HOME_BACKUP_HIDDEN)
    }

    suspend fun setSurroundRoomTheme(id: String) { dataStore.edit { it[SURROUND_ROOM_THEME] = id } }
    suspend fun setSurroundVisualizerEnabled(v: Boolean) { dataStore.edit { it[SURROUND_VISUALIZER_ENABLED] = v } }
    suspend fun setSurroundVisualizerStyle(id: String) { dataStore.edit { it[SURROUND_VISUALIZER_STYLE] = id } }
    suspend fun setSurroundShowSpeakerIcons(v: Boolean) { dataStore.edit { it[SURROUND_SHOW_ICONS] = v } }
    suspend fun setSurroundShowLabels(v: Boolean) { dataStore.edit { it[SURROUND_SHOW_LABELS] = v } }

    suspend fun setSurroundShowBeams(v: Boolean) { dataStore.edit { it[SURROUND_SHOW_BEAMS] = v } }
    suspend fun setSurroundAnimated(v: Boolean) { dataStore.edit { it[SURROUND_ANIMATED] = v } }
    suspend fun setSurroundShowArcs(v: Boolean) { dataStore.edit { it[SURROUND_SHOW_ARCS] = v } }
    suspend fun setSurroundShowScreen(v: Boolean) { dataStore.edit { it[SURROUND_SHOW_SCREEN] = v } }

    /** Back to the default look of the Surround screen. */
    suspend fun resetSurroundAppearance() {
        dataStore.edit {
            listOf(
                SURROUND_ROOM_THEME, SURROUND_VISUALIZER_ENABLED, SURROUND_VISUALIZER_STYLE, SURROUND_SHOW_ICONS,
                SURROUND_SHOW_LABELS, SURROUND_COLOR_FRONT, SURROUND_COLOR_SURROUND, SURROUND_COLOR_REAR,
                SURROUND_COLOR_SUB, SURROUND_COLOR_GLOW, SURROUND_SHOW_BEAMS, SURROUND_ANIMATED,
                SURROUND_SHOW_ARCS, SURROUND_SHOW_SCREEN
            ).forEach { key -> it.remove(key) }
        }
    }

    /** [group]: front | surround | rear | sub | glow. [argb] 0 = follow the palette. */
    suspend fun setSurroundColor(group: String, argb: Int) {
        val key = when (group) {
            "front" -> SURROUND_COLOR_FRONT
            "surround" -> SURROUND_COLOR_SURROUND
            "rear" -> SURROUND_COLOR_REAR
            "sub" -> SURROUND_COLOR_SUB
            "glow" -> SURROUND_COLOR_GLOW
            else -> return
        }
        dataStore.edit { it[key] = argb }
    }

    suspend fun setNowPlayingBackgroundMode(mode: NowPlayingBackgroundMode) {
        dataStore.edit { it[NOW_PLAYING_BACKGROUND_MODE] = mode.name }
    }

    suspend fun setNowPlayingSolidColorIntensity(value: Float) {
        dataStore.edit { it[SOLID_COLOR_INTENSITY] = value }
    }

    suspend fun setNowPlayingSolidColorDarkness(value: Float) {
        dataStore.edit { it[SOLID_COLOR_DARKNESS] = value }
    }

    suspend fun setNowPlayingFullCoverArt(enabled: Boolean) {
        dataStore.edit {
            it[NOW_PLAYING_FULL_COVER_ART] = enabled
            // Hide Top Bar follows Full Cover Art when that is switched; it can still be changed on its own afterwards.
            it[NOW_PLAYING_HIDE_TOP_BAR] = enabled
        }
    }

    suspend fun setNowPlayingHdCover(enabled: Boolean) {
        dataStore.edit { it[NOW_PLAYING_HD_COVER] = enabled }
    }

    suspend fun setNowPlayingAlwaysExpandLyrics(enabled: Boolean) {
        dataStore.edit { it[NOW_PLAYING_ALWAYS_EXPAND_LYRICS] = enabled }
    }

    suspend fun setLyricDesign(design: com.beatraxus.app.model.LyricDesign) {
        dataStore.edit { it[LYRIC_DESIGN] = design.name }
    }

    suspend fun setLyricStageFollowBall(enabled: Boolean) {
        dataStore.edit { it[LYRIC_STAGE_FOLLOW_BALL] = enabled }
    }

    suspend fun setLyricDesignReactive(enabled: Boolean) {
        dataStore.edit { it[LYRIC_DESIGN_REACTIVE] = enabled }
    }

    suspend fun setLyricInkAlbumColor(enabled: Boolean) {
        dataStore.edit { it[LYRIC_INK_ALBUM_COLOR] = enabled }
    }

    suspend fun setLyricInkBrightUnsung(enabled: Boolean) {
        dataStore.edit { it[LYRIC_INK_BRIGHT_UNSUNG] = enabled }
    }

    suspend fun setNowPlayingSwipeChangeTrack(enabled: Boolean) {
        dataStore.edit { it[NOW_PLAYING_SWIPE_CHANGE_TRACK] = enabled }
    }

    suspend fun setNowPlayingHideTopBar(enabled: Boolean) {
        dataStore.edit { it[NOW_PLAYING_HIDE_TOP_BAR] = enabled }
    }

    suspend fun setNowPlayingAnimatedBackground(enabled: Boolean) {
        dataStore.edit { it[NOW_PLAYING_ANIMATED_BG] = enabled }
    }

    suspend fun setMiniPlayerAnimatedBackground(enabled: Boolean) {
        dataStore.edit { it[MINI_PLAYER_ANIMATED_BG] = enabled }
    }

    suspend fun setNowPlayingBlurIntensity(value: Float) {
        dataStore.edit { it[BLUR_INTENSITY] = value }
    }

    suspend fun setNowPlayingBlurDarkness(value: Float) {
        dataStore.edit { it[BLUR_DARKNESS] = value }
    }

    suspend fun setAlbumArtTransform(transform: AlbumArtTransform) {
        dataStore.edit { it[ALBUM_ART_TRANSFORM] = transform.name }
    }

    suspend fun setSeekbarStyle(style: SeekbarStyle) {
        dataStore.edit { it[SEEKBAR_STYLE] = style.name }
    }

    suspend fun setSliderStyle(style: SliderStyle) {
        dataStore.edit { it[SLIDER_STYLE] = style.name }
    }

    suspend fun setIconStyle(scope: IconScope, style: IconStyle) {
        if (style !in scope.styles) return
        dataStore.edit { it[iconStyleKey(scope)] = style.name }
    }

    suspend fun setToggleStyle(style: ToggleStyle) {
        dataStore.edit { it[TOGGLE_STYLE] = style.name }
    }

    suspend fun setQualityBadgeStyle(style: QualityBadgeStyle) {
        dataStore.edit { it[QUALITY_BADGE_STYLE] = style.name }
    }

    // Home Screen Sections Setters
    suspend fun setShowGreetingHeader(value: Boolean) {
        dataStore.edit { it[SHOW_GREETING_HEADER] = value }
    }

    suspend fun setShowBrowseByMood(value: Boolean) {
        dataStore.edit { it[SHOW_BROWSE_BY_MOOD] = value }
    }

    suspend fun setShowMadeForYou(value: Boolean) {
        dataStore.edit { it[SHOW_MADE_FOR_YOU] = value }
    }

    suspend fun setShowListenAgain(value: Boolean) {
        dataStore.edit { it[SHOW_LISTEN_AGAIN] = value }
    }

    suspend fun setShowRecentlyAddedHome(value: Boolean) {
        dataStore.edit { it[SHOW_RECENTLY_ADDED_HOME] = value }
    }

    suspend fun setShowYourFavoritesHome(value: Boolean) {
        dataStore.edit { it[SHOW_YOUR_FAVORITES_HOME] = value }
    }

    suspend fun setShowFeaturedAlbums(value: Boolean) {
        dataStore.edit { it[SHOW_FEATURED_ALBUMS] = value }
    }

    suspend fun setShowArtistsYouLove(value: Boolean) {
        dataStore.edit { it[SHOW_ARTISTS_YOU_LOVE] = value }
    }

    suspend fun setShowYourPlaylists(value: Boolean) {
        dataStore.edit { it[SHOW_YOUR_PLAYLISTS] = value }
    }

    // Main Screen Background Setters
    suspend fun setMainBackgroundMode(mode: NowPlayingBackgroundMode) {
        dataStore.edit { it[MAIN_BACKGROUND_MODE] = mode.name }
    }

    suspend fun setMainSolidColorIntensity(value: Float) {
        dataStore.edit { it[MAIN_SOLID_COLOR_INTENSITY] = value }
    }

    suspend fun setMainSolidColorDarkness(value: Float) {
        dataStore.edit { it[MAIN_SOLID_COLOR_DARKNESS] = value }
    }

    suspend fun setMainBlurIntensity(value: Float) {
        dataStore.edit { it[MAIN_BLUR_INTENSITY] = value }
    }

    suspend fun setMainBlurDarkness(value: Float) {
        dataStore.edit { it[MAIN_BLUR_DARKNESS] = value }
    }

    // Home Screen Background Setters
    suspend fun setHomeBackgroundMode(mode: NowPlayingBackgroundMode) {
        dataStore.edit { it[HOME_BACKGROUND_MODE] = mode.name }
    }

    suspend fun setHomeSolidColorIntensity(value: Float) {
        dataStore.edit { it[HOME_SOLID_COLOR_INTENSITY] = value }
    }

    suspend fun setHomeSolidColorDarkness(value: Float) {
        dataStore.edit { it[HOME_SOLID_COLOR_DARKNESS] = value }
    }

    suspend fun setHomeBlurIntensity(value: Float) {
        dataStore.edit { it[HOME_BLUR_INTENSITY] = value }
    }

    suspend fun setHomeBlurDarkness(value: Float) {
        dataStore.edit { it[HOME_BLUR_DARKNESS] = value }
    }

    // Settings Screen Background Setters
    suspend fun setSettingsBackgroundMode(mode: NowPlayingBackgroundMode) {
        dataStore.edit { it[SETTINGS_BACKGROUND_MODE] = mode.name }
    }

    suspend fun setSettingsSolidColorIntensity(value: Float) {
        dataStore.edit { it[SETTINGS_SOLID_COLOR_INTENSITY] = value }
    }

    suspend fun setSettingsSolidColorDarkness(value: Float) {
        dataStore.edit { it[SETTINGS_SOLID_COLOR_DARKNESS] = value }
    }

    suspend fun setSettingsBlurIntensity(value: Float) {
        dataStore.edit { it[SETTINGS_BLUR_INTENSITY] = value }
    }

    suspend fun setSettingsBlurDarkness(value: Float) {
        dataStore.edit { it[SETTINGS_BLUR_DARKNESS] = value }
    }

    // Mini Player Background Setters
    suspend fun setMiniPlayerBackgroundMode(mode: NowPlayingBackgroundMode) {
        dataStore.edit { it[MINI_PLAYER_BACKGROUND_MODE] = mode.name }
    }

    suspend fun setMiniPlayerSolidColorIntensity(value: Float) {
        dataStore.edit { it[MINI_PLAYER_SOLID_COLOR_INTENSITY] = value }
    }

    suspend fun setMiniPlayerSolidColorDarkness(value: Float) {
        dataStore.edit { it[MINI_PLAYER_SOLID_COLOR_DARKNESS] = value }
    }

    suspend fun setMiniPlayerBlurIntensity(value: Float) {
        dataStore.edit { it[MINI_PLAYER_BLUR_INTENSITY] = value }
    }

    suspend fun setMiniPlayerBlurDarkness(value: Float) {
        dataStore.edit { it[MINI_PLAYER_BLUR_DARKNESS] = value }
    }

    suspend fun setMiniPlayerAutoHideAudio(enabled: Boolean) {
        dataStore.edit { it[MINI_PLAYER_AUTO_HIDE_AUDIO] = enabled }
    }

    suspend fun setMiniPlayerAutoHideVideo(enabled: Boolean) {
        dataStore.edit { it[MINI_PLAYER_AUTO_HIDE_VIDEO] = enabled }
    }

    suspend fun setMiniPlayerArrowOnRight(onRight: Boolean) {
        dataStore.edit { it[MINI_PLAYER_ARROW_ON_RIGHT] = onRight }
    }

    suspend fun setMiniPlayerStyle(style: MiniPlayerStyle) {
        dataStore.edit { it[MINI_PLAYER_STYLE] = style.name }
    }

    suspend fun setMiniPlayerHeight(value: Float) {
        dataStore.edit { it[MINI_PLAYER_HEIGHT] = value }
    }

    suspend fun setMiniPlayerCornerRadius(value: Float) {
        dataStore.edit { it[MINI_PLAYER_CORNER_RADIUS] = value }
    }

    suspend fun setMiniPlayerArtCornerRadius(value: Float) {
        dataStore.edit { it[MINI_PLAYER_ART_CORNER_RADIUS] = value }
    }

    suspend fun setMiniPlayerShowProgressRing(show: Boolean) {
        dataStore.edit { it[MINI_PLAYER_SHOW_PROGRESS_RING] = show }
    }

    suspend fun setMiniPlayerShowTime(show: Boolean) {
        dataStore.edit { it[MINI_PLAYER_SHOW_TIME] = show }
    }

    suspend fun setMiniPlayerTintFromArt(tint: Boolean) {
        dataStore.edit { it[MINI_PLAYER_TINT_FROM_ART] = tint }
    }

    suspend fun resetMiniPlayerLayout() {
        dataStore.edit {
            it[MINI_PLAYER_STYLE] = MiniPlayerStyle.PILL.name
            it[MINI_PLAYER_HEIGHT] = 64f
            it[MINI_PLAYER_CORNER_RADIUS] = 36f
            it[MINI_PLAYER_ART_CORNER_RADIUS] = 18f
            it[MINI_PLAYER_SHOW_PROGRESS_RING] = true
            it[MINI_PLAYER_SHOW_TIME] = true
            it[MINI_PLAYER_TINT_FROM_ART] = true
        }
    }

    /** Shows/hides one of the extra home sections (HI_RES_VAULT, DECADES, GENRES, REDISCOVER). */
    suspend fun setHomeSectionVisible(sectionKey: String, visible: Boolean) {
        dataStore.edit {
            val hidden = it[HIDDEN_HOME_SECTIONS] ?: emptySet()
            it[HIDDEN_HOME_SECTIONS] = if (visible) hidden - sectionKey else hidden + sectionKey
            forgetHomeBackup(it)
        }
    }

    suspend fun setHomeScreenSectionsOrder(order: List<String>) {
        dataStore.edit {
            it[HOME_SCREEN_SECTIONS_ORDER] = order.joinToString(",")
            forgetHomeBackup(it)
        }
    }

    suspend fun setLyricsProviderOrder(order: List<String>) {
        dataStore.edit { it[LYRICS_PROVIDER_ORDER] = order.joinToString(",") }
    }

    suspend fun setLyricsProviderEnabled(id: String, enabled: Boolean) {
        dataStore.edit { preferences ->
            val storedEnabled = preferences[LYRICS_PROVIDERS_ENABLED]?.split(",")?.filter { it.isNotBlank() }?.toSet()
            val currentEnabled = storedEnabled ?: LyricsProviderRegistry.defaultEnabled
            
            val newEnabled = if (enabled) currentEnabled + id else currentEnabled - id
            
            if (newEnabled.isEmpty()) {
                preferences[LYRICS_PROVIDERS_ENABLED] = "lrclib"
            } else {
                preferences[LYRICS_PROVIDERS_ENABLED] = newEnabled.joinToString(",")
            }
        }
    }

    suspend fun setLyricsShowAll(showAll: Boolean) {
        dataStore.edit { it[LYRICS_SHOW_ALL] = showAll }
    }

    suspend fun setDspPalette(id: String) {
        dataStore.edit { it[DSP_PALETTE_ID] = id }
    }

    suspend fun setDspCustomColors(primary: Int, secondary: Int) {
        dataStore.edit {
            it[DSP_CUSTOM_PRIMARY] = primary
            it[DSP_CUSTOM_SECONDARY] = secondary
            it[DSP_PALETTE_ID] = "custom"
        }
    }

    suspend fun setLyricsTranslation(enabled: Boolean, language: String) {
        dataStore.edit {
            it[LYRICS_TRANSLATE_ENABLED] = enabled
            it[LYRICS_TRANSLATE_LANGUAGE] = language
        }
    }

    suspend fun setAlignLyricsBySinger(align: Boolean) {
        dataStore.edit { it[ALIGN_LYRICS_BY_SINGER] = align }
    }

    suspend fun setSelectedFontId(fontId: String) {
        dataStore.edit { it[SELECTED_FONT_ID] = fontId }
    }

    suspend fun resetLyricsProviderOrder() {
        dataStore.edit { preferences ->
            preferences.remove(LYRICS_PROVIDER_ORDER)
        }
    }

    suspend fun resetNowPlayingBackground() {
        dataStore.edit {
            it[SOLID_COLOR_INTENSITY] = 0.6f
            it[SOLID_COLOR_DARKNESS] = 0.4f
            it[BLUR_INTENSITY] = 210f
            it[BLUR_DARKNESS] = 0.3f
        }
    }

    suspend fun resetMainBackground() {
        dataStore.edit {
            it[MAIN_SOLID_COLOR_INTENSITY] = 0.6f
            it[MAIN_SOLID_COLOR_DARKNESS] = 0.4f
            it[MAIN_BLUR_INTENSITY] = 120f
            it[MAIN_BLUR_DARKNESS] = 0.5f
        }
    }

    suspend fun resetHomeBackground() {
        dataStore.edit {
            it[HOME_SOLID_COLOR_INTENSITY] = 0.6f
            it[HOME_SOLID_COLOR_DARKNESS] = 0.4f
            it[HOME_BLUR_INTENSITY] = 120f
            it[HOME_BLUR_DARKNESS] = 0.5f
        }
    }

    suspend fun resetSettingsBackground() {
        dataStore.edit {
            it[SETTINGS_SOLID_COLOR_INTENSITY] = 0.6f
            it[SETTINGS_SOLID_COLOR_DARKNESS] = 0.4f
            it[SETTINGS_BLUR_INTENSITY] = 120f
            it[SETTINGS_BLUR_DARKNESS] = 0.5f
        }
    }

    suspend fun resetMiniPlayerBackground() {
        dataStore.edit {
            it[MINI_PLAYER_SOLID_COLOR_INTENSITY] = 0.6f
            it[MINI_PLAYER_SOLID_COLOR_DARKNESS] = 0.4f
            it[MINI_PLAYER_BLUR_INTENSITY] = 70f
            it[MINI_PLAYER_BLUR_DARKNESS] = 0.5f
        }
    }

    companion object {
        private val NOW_PLAYING_BACKGROUND_MODE = stringPreferencesKey("now_playing_background_mode")
        private val SOLID_COLOR_INTENSITY = floatPreferencesKey("solid_color_intensity")
        private val SOLID_COLOR_DARKNESS = floatPreferencesKey("solid_color_darkness")
        private val BLUR_INTENSITY = floatPreferencesKey("blur_intensity")
        private val BLUR_DARKNESS = floatPreferencesKey("blur_darkness")
        private val ALBUM_ART_TRANSFORM = stringPreferencesKey("album_art_transform")
        private val NOW_PLAYING_FULL_COVER_ART = booleanPreferencesKey("now_playing_full_cover_art")
        private val NOW_PLAYING_HD_COVER = booleanPreferencesKey("now_playing_hd_cover")
        private val NOW_PLAYING_ALWAYS_EXPAND_LYRICS = booleanPreferencesKey("now_playing_always_expand_lyrics")
        private val LYRIC_DESIGN = stringPreferencesKey("lyric_design")
        private val LYRIC_DESIGN_REACTIVE = booleanPreferencesKey("lyric_design_reactive")
        private val LYRIC_STAGE_FOLLOW_BALL = booleanPreferencesKey("lyric_stage_follow_ball")
        private val LYRIC_INK_ALBUM_COLOR = booleanPreferencesKey("lyric_ink_album_color")
        private val LYRIC_INK_BRIGHT_UNSUNG = booleanPreferencesKey("lyric_ink_bright_unsung")
        private val NOW_PLAYING_SWIPE_CHANGE_TRACK = booleanPreferencesKey("now_playing_swipe_change_track")
        private val NOW_PLAYING_HIDE_TOP_BAR = booleanPreferencesKey("now_playing_hide_top_bar")
        private val NOW_PLAYING_ANIMATED_BG = booleanPreferencesKey("now_playing_animated_bg")
        private val MINI_PLAYER_ANIMATED_BG = booleanPreferencesKey("mini_player_animated_bg")
        private val QUALITY_BADGE_STYLE = stringPreferencesKey("quality_badge_style")
        private val SEEKBAR_STYLE = stringPreferencesKey("seekbar_style")
        private val TOGGLE_STYLE = stringPreferencesKey("toggle_style")
        private val SLIDER_STYLE = stringPreferencesKey("slider_style")

        private fun iconStyleKey(scope: IconScope) = stringPreferencesKey("icon_style_" + scope.name.lowercase())
        /** The set a screen uses until the user picks one: Bubbly on Now Playing, Lucide everywhere else. */
        private fun defaultIconStyle(scope: IconScope): IconStyle =
            if (scope == IconScope.NOW_PLAYING) IconStyle.BUBBLY else IconStyle.LUCIDE
        private fun readIconStyle(p: androidx.datastore.preferences.core.Preferences, scope: IconScope): IconStyle =
            // A style saved from an older version that this screen no longer offers falls back to the screen's default.
            runCatching { IconStyle.valueOf(p[iconStyleKey(scope)] ?: defaultIconStyle(scope).name) }
                .getOrDefault(defaultIconStyle(scope))
                .takeIf { it in scope.styles } ?: defaultIconStyle(scope)

        // Home Screen Sections
        private val SHOW_GREETING_HEADER = booleanPreferencesKey("show_greeting_header")
        private val SHOW_BROWSE_BY_MOOD = booleanPreferencesKey("show_browse_by_mood")
        private val SHOW_MADE_FOR_YOU = booleanPreferencesKey("show_made_for_you")
        private val SHOW_LISTEN_AGAIN = booleanPreferencesKey("show_listen_again")
        private val SHOW_RECENTLY_ADDED_HOME = booleanPreferencesKey("show_recently_added_home")
        private val SHOW_YOUR_FAVORITES_HOME = booleanPreferencesKey("show_your_favorites_home")
        private val SHOW_FEATURED_ALBUMS = booleanPreferencesKey("show_featured_albums")
        private val SHOW_ARTISTS_YOU_LOVE = booleanPreferencesKey("show_artists_you_love")
        private val SHOW_YOUR_PLAYLISTS = booleanPreferencesKey("show_your_playlists")

        // Main Screen Background
        private val MAIN_BACKGROUND_MODE = stringPreferencesKey("main_background_mode")
        private val MAIN_SOLID_COLOR_INTENSITY = floatPreferencesKey("main_solid_color_intensity")
        private val MAIN_SOLID_COLOR_DARKNESS = floatPreferencesKey("main_solid_color_darkness")
        private val MAIN_BLUR_INTENSITY = floatPreferencesKey("main_blur_intensity")
        private val MAIN_BLUR_DARKNESS = floatPreferencesKey("main_blur_darkness")

        // Home Screen Background
        private val HOME_BACKGROUND_MODE = stringPreferencesKey("home_background_mode")
        private val HOME_SOLID_COLOR_INTENSITY = floatPreferencesKey("home_solid_color_intensity")
        private val HOME_SOLID_COLOR_DARKNESS = floatPreferencesKey("home_solid_color_darkness")
        private val HOME_BLUR_INTENSITY = floatPreferencesKey("home_blur_intensity")
        private val HOME_BLUR_DARKNESS = floatPreferencesKey("home_blur_darkness")

        // Settings Screen Background
        private val SETTINGS_BACKGROUND_MODE = stringPreferencesKey("settings_background_mode")
        private val SETTINGS_SOLID_COLOR_INTENSITY = floatPreferencesKey("settings_solid_color_intensity")
        private val SETTINGS_SOLID_COLOR_DARKNESS = floatPreferencesKey("settings_solid_color_darkness")
        private val SETTINGS_BLUR_INTENSITY = floatPreferencesKey("settings_blur_intensity")
        private val SETTINGS_BLUR_DARKNESS = floatPreferencesKey("settings_blur_darkness")

        // Mini Player Background
        private val MINI_PLAYER_BACKGROUND_MODE = stringPreferencesKey("mini_player_background_mode")
        private val MINI_PLAYER_SOLID_COLOR_INTENSITY = floatPreferencesKey("mini_player_solid_color_intensity")
        private val MINI_PLAYER_SOLID_COLOR_DARKNESS = floatPreferencesKey("mini_player_solid_color_darkness")
        private val MINI_PLAYER_BLUR_INTENSITY = floatPreferencesKey("mini_player_blur_intensity")
        private val MINI_PLAYER_BLUR_DARKNESS = floatPreferencesKey("mini_player_blur_darkness")
        private val MINI_PLAYER_AUTO_HIDE_AUDIO = booleanPreferencesKey("mini_player_auto_hide_audio")
        private val MINI_PLAYER_AUTO_HIDE_VIDEO = booleanPreferencesKey("mini_player_auto_hide_video")
        private val MINI_PLAYER_ARROW_ON_RIGHT = booleanPreferencesKey("mini_player_arrow_on_right")
        private val MINI_PLAYER_STYLE = stringPreferencesKey("mini_player_style")
        private val MINI_PLAYER_HEIGHT = floatPreferencesKey("mini_player_height")
        private val MINI_PLAYER_CORNER_RADIUS = floatPreferencesKey("mini_player_corner_radius")
        private val MINI_PLAYER_ART_CORNER_RADIUS = floatPreferencesKey("mini_player_art_corner_radius")
        private val MINI_PLAYER_SHOW_PROGRESS_RING = booleanPreferencesKey("mini_player_show_progress_ring")
        private val MINI_PLAYER_SHOW_TIME = booleanPreferencesKey("mini_player_show_time")
        private val MINI_PLAYER_TINT_FROM_ART = booleanPreferencesKey("mini_player_tint_from_art")

        private val HOME_SCREEN_SECTIONS_ORDER = stringPreferencesKey("home_screen_sections_order")
        private val HIDDEN_HOME_SECTIONS = stringSetPreferencesKey("hidden_home_sections")
        private val HOME_THEMED = booleanPreferencesKey("home_arranged_by_theme")
        private val HOME_BACKUP_ORDER = stringPreferencesKey("home_sections_order_before_theme")
        private val HOME_BACKUP_HIDDEN = stringSetPreferencesKey("hidden_home_sections_before_theme")
        
        private val LYRICS_PROVIDER_ORDER = stringPreferencesKey("lyrics_provider_order")
        private val LYRICS_PROVIDERS_ENABLED = stringPreferencesKey("lyrics_providers_enabled")
        private val LYRICS_SHOW_ALL = booleanPreferencesKey("lyrics_show_all")
        private val ALIGN_LYRICS_BY_SINGER = booleanPreferencesKey("align_lyrics_by_singer")
        private val LYRICS_TRANSLATE_ENABLED = booleanPreferencesKey("lyrics_translate_enabled")
        private val LYRICS_TRANSLATE_LANGUAGE = stringPreferencesKey("lyrics_translate_language")

        // Studio DSP dual colour palette
        private val DSP_PALETTE_ID = stringPreferencesKey("dsp_palette_id")
        private val DSP_CUSTOM_PRIMARY = intPreferencesKey("dsp_custom_primary")
        private val DSP_CUSTOM_SECONDARY = intPreferencesKey("dsp_custom_secondary")

        // Studio DSP > 5.1/7.1 screen
        private val SURROUND_ROOM_THEME = stringPreferencesKey("surround_room_theme")
        private val SURROUND_VISUALIZER_ENABLED = booleanPreferencesKey("surround_visualizer_enabled")
        private val SURROUND_VISUALIZER_STYLE = stringPreferencesKey("surround_visualizer_style")
        private val SURROUND_SHOW_ICONS = booleanPreferencesKey("surround_show_icons")
        private val SURROUND_SHOW_LABELS = booleanPreferencesKey("surround_show_labels")
        private val SURROUND_COLOR_FRONT = intPreferencesKey("surround_color_front")
        private val SURROUND_COLOR_SURROUND = intPreferencesKey("surround_color_surround")
        private val SURROUND_COLOR_REAR = intPreferencesKey("surround_color_rear")
        private val SURROUND_COLOR_SUB = intPreferencesKey("surround_color_sub")
        private val SURROUND_COLOR_GLOW = intPreferencesKey("surround_color_glow")
        private val SURROUND_SHOW_BEAMS = booleanPreferencesKey("surround_show_beams")
        private val SURROUND_ANIMATED = booleanPreferencesKey("surround_animated")
        private val SURROUND_SHOW_ARCS = booleanPreferencesKey("surround_show_arcs")
        private val SURROUND_SHOW_SCREEN = booleanPreferencesKey("surround_show_screen")

        private val SELECTED_FONT_ID = stringPreferencesKey("selected_font_id")

        // Themes: the full spec of the applied theme (see com.beatraxus.app.theme)
        private val ACTIVE_THEME_JSON = stringPreferencesKey("active_theme_json")
    }
}
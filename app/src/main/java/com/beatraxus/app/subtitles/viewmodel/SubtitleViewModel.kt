package com.beatraxus.app.subtitles.viewmodel

import kotlinx.coroutines.coroutineScope
import com.beatraxus.app.subtitles.generate.AudioChunkProvider
import com.beatraxus.app.subtitles.generate.SpeechTranscriber
import com.beatraxus.app.subtitles.generate.WhisperTranscript
import com.beatraxus.app.subtitles.generate.LocalWhisperTranscriber
import com.beatraxus.app.subtitles.generate.MlKitTextTranslator
import com.beatraxus.app.subtitles.generate.WhisperModel
import com.beatraxus.app.subtitles.generate.WhisperModelStore
import java.io.Closeable
import android.app.Application
import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.beatraxus.app.model.Video
import com.beatraxus.app.subtitles.data.CachedSubtitle
import com.beatraxus.app.subtitles.data.GroqKeyStore
import com.beatraxus.app.subtitles.data.SiblingSubtitleFinder
import com.beatraxus.app.subtitles.data.SubtitleAuthManager
import com.beatraxus.app.subtitles.data.SubtitleCache
import com.beatraxus.app.subtitles.data.SubtitleCredentialsStore
import com.beatraxus.app.subtitles.data.SubtitleFileImporter
import com.beatraxus.app.subtitles.data.SubtitleFontStore
import com.beatraxus.app.subtitles.data.SubtitleSource
import com.beatraxus.app.util.NetworkUtils
import com.beatraxus.app.subtitles.generate.ChatCompletionsTranslator
import com.beatraxus.app.subtitles.generate.FfmpegChunkProvider
import com.beatraxus.app.subtitles.generate.GenerationException
import com.beatraxus.app.subtitles.generate.GenerationCheckpointStore
import com.beatraxus.app.subtitles.generate.GenerationService
import com.beatraxus.app.subtitles.generate.GroqConfig
import com.beatraxus.app.subtitles.generate.FailoverSpeechTranscriber
import com.beatraxus.app.subtitles.generate.FailoverTextTranslator
import com.beatraxus.app.subtitles.generate.OpenAiSpeechTranscriber
import com.beatraxus.app.subtitles.generate.SpeechProviderConfig
import com.beatraxus.app.subtitles.generate.PartialSubtitle
import com.beatraxus.app.subtitles.generate.PartialSubtitleScheduler
import com.beatraxus.app.subtitles.generate.SrtWriter
import com.beatraxus.app.subtitles.generate.SubtitleTranslator
import com.beatraxus.app.subtitles.generate.TranslationCheckpointStore
import com.beatraxus.app.subtitles.generate.WhisperLanguages
import com.beatraxus.app.subtitles.domain.AutoSubtitlePicker
import com.beatraxus.app.subtitles.domain.EncodingNormalizer
import com.beatraxus.app.subtitles.domain.FilenameParser
import com.beatraxus.app.subtitles.domain.MediaKey
import com.beatraxus.app.subtitles.domain.ScoredSubtitle
import com.beatraxus.app.subtitles.domain.SubtitleChoicePrefs
import com.beatraxus.app.subtitles.domain.SecondarySubtitlePlacement
import com.beatraxus.app.subtitles.domain.SecondarySubtitlePrefs
import com.beatraxus.app.subtitles.domain.SecondarySubtitleStyle
import com.beatraxus.app.subtitles.domain.SubtitleCue
import com.beatraxus.app.subtitles.domain.SubtitleCueParser
import com.beatraxus.app.subtitles.domain.SubtitleCueTimeline
import com.beatraxus.app.subtitles.domain.SubtitleTapSync
import com.beatraxus.app.subtitles.domain.SubtitleEncodingPrefs
import com.beatraxus.app.subtitles.domain.SubtitleEncodings
import com.beatraxus.app.subtitles.domain.SubtitleError
import com.beatraxus.app.subtitles.domain.SubtitleException
import com.beatraxus.app.subtitles.domain.SubtitleMatchScorer
import com.beatraxus.app.subtitles.domain.SubtitlePreferences
import com.beatraxus.app.subtitles.domain.SubtitleQueryBuilder
import com.beatraxus.app.subtitles.domain.SubtitleRepository
import com.beatraxus.app.subtitles.domain.SubtitleResult
import com.beatraxus.app.subtitles.domain.SubtitleSearchQuery
import com.beatraxus.app.subtitles.domain.SubtitleSourcePrefs
import com.beatraxus.app.subtitles.domain.SubtitleValidator
import com.beatraxus.app.subtitles.domain.VideoHashCalculator
import com.beatraxus.app.subtitles.player.SubtitlePlayerController
import com.beatraxus.app.subtitles.util.SubtitleErrorMapper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File

class SubtitleViewModel(
    application: Application,
    private val repository: SubtitleRepository,
    private val authManager: SubtitleAuthManager,
    val subtitleController: SubtitlePlayerController,
    private val credentialsStore: SubtitleCredentialsStore,
    private val subtitleCache: SubtitleCache = SubtitleCache(application),
    private val groqKeys: GroqKeyStore = GroqKeyStore(application)
) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("beatraxus", Context.MODE_PRIVATE)
    private val fileImporter = SubtitleFileImporter(application, subtitleCache)
    private val siblingFinder = SiblingSubtitleFinder(application)
    private val fontStore = SubtitleFontStore(application, prefs)

    private val _uiState = MutableStateFlow(SubtitleUiState())
    val uiState: StateFlow<SubtitleUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<SubtitleUiEvent>()
    val events: SharedFlow<SubtitleUiEvent> = _events.asSharedFlow()

    /** Cues of the second subtitle (video feature 22), or null when none is loaded for the current video. */
    private val _secondaryTimeline = MutableStateFlow<SubtitleCueTimeline?>(null)
    val secondaryTimeline: StateFlow<SubtitleCueTimeline?> = _secondaryTimeline.asStateFlow()

    /** The viewer's custom subtitle font (video feature 23), or null for the default one. */
    private val _customTypeface = MutableStateFlow<Typeface?>(null)
    val customTypeface: StateFlow<Typeface?> = _customTypeface.asStateFlow()

    /** Where each subtitle the viewer loaded from a file came from, so a new text encoding can re-read it. */
    private val sourceUris = mutableMapOf<String, Uri>()
    private var secondarySourceUri: Uri? = null

    /** The second subtitle's cues as they are in its file, and the saved subtitle it came from (null when loaded as a file). */
    private var secondaryRawCues: List<SubtitleCue> = emptyList()
    private var secondaryCachedId: String? = null

    private var currentVideo: Video? = null
    private var currentMediaKey: String = ""
    private var searchJob: Job? = null
    private val autoSearchedVideoIds = mutableSetOf<String>()
    /** An automatic download that fails says why once, not on every video the viewer opens. */
    private var autoDownloadFailureShown = false

    init {
        loadSettings()
        loadLanguages()
        loadCustomFont()
        observeControllerState()
    }

    private fun loadSettings() {
        prefs.edit().putBoolean(KEY_GENERATE, false).apply()
        val enabled = prefs.getBoolean("video_subtitle_enabled", true)
        val prefLangsString = prefs.getString("video_subtitle_preferred_languages", "en") ?: "en"
        val prefLangs = prefLangsString.split(",").map { it.trim() }.filter { it.isNotBlank() }
        val autoSearchModeName = prefs.getString("video_subtitle_auto_search_mode", AutoSearchMode.OFF.name)
        val autoSearchMode = AutoSearchMode.entries.find { it.name == autoSearchModeName } ?: AutoSearchMode.OFF

        val isSignedIn = credentialsStore.isSignedIn()
        val username = credentialsStore.getUsername()
        val remaining = repository.getLastKnownRemainingDownloads().takeIf { it >= 0 }
        val resetTime = repository.getLastKnownResetTime()
        WhisperModelStore.deleteRetired(getApplication<Application>())

        _uiState.update {
            it.copy(
                enabled = enabled,
                dualEnabled = SecondarySubtitlePrefs.isEnabled(prefs),
                // Auto-generate is always off when the player opens; the viewer switches it on in the subtitle sheet.
                generateEnabled = false,
                generateTranslateTo = prefs.getString(KEY_GENERATE_TRANSLATE_TO, null)?.takeIf { it.isNotBlank() },
                generateOffline = prefs.getBoolean(KEY_GENERATE_OFFLINE, true),
                hasGroqKey = groqKeys.get().isNotEmpty(),
                offlineModel = WhisperModel.entries.firstOrNull { it.name == prefs.getString(KEY_GENERATE_MODEL, null) }
                    ?: WhisperModel.SMALL,
                encodingId = SubtitleEncodingPrefs.read(prefs),
                secondaryStyle = SecondarySubtitlePrefs.readStyle(prefs),
                selectedLanguages = prefLangs,
                autoSearchMode = autoSearchMode,
                autoDownload = autoSearchMode != AutoSearchMode.OFF && prefs.getBoolean(KEY_AUTO_DOWNLOAD, false),
                isSignedIn = isSignedIn,
                username = username,
                downloadsRemaining = remaining,
                downloadsResetTime = resetTime
            )
        }
    }

    private fun loadLanguages() {
        viewModelScope.launch {
            val result = repository.getLanguages()
            if (result.isSuccess) {
                val apiLangs = result.getOrDefault(emptyList())
                _uiState.update { it.copy(languages = apiLangs) }
            }
        }
    }

    private fun observeControllerState() {
        viewModelScope.launch {
            subtitleController.activeExternalSubtitleName.collect { name ->
                _uiState.update {
                    it.copy(
                        selectedSubtitleName = name,
                        selectedSubtitleType = if (name != null) SelectedSubtitleType.EXTERNAL else it.selectedSubtitleType
                    )
                }
            }
        }
        viewModelScope.launch {
            subtitleController.isDelaySupported.collect { supported ->
                _uiState.update { it.copy(delaySupported = supported) }
            }
        }
        viewModelScope.launch {
            subtitleController.currentDelayMs.collect { delay ->
                _uiState.update { it.copy(delayMs = delay) }
            }
        }
    }

    fun onVideoChanged(video: Video) {
        // A run belongs to the video it was started for. Left running, its progress showed on the next video and
        // Generate did nothing there. What it recognised is saved, so it can be continued later.
        val previousId = currentVideo?.id
        // The same video handed over again (the screen was recomposed, or its details were updated) is not a new video:
        // restoring the saved choice here would take a subtitle that is still being generated off the screen.
        if (previousId == video.id) {
            currentVideo = video
            return
        }
        if (previousId != null) {
            generationJob?.cancel()
            showLiveSubtitles = null
            _uiState.value.liveSubtitleId?.let { leaveGenerated(it) }
            _uiState.update { it.copy(generationStatus = null) }
        }
        currentVideo = video
        // The second subtitle belongs to the video it was picked for.
        clearSecondarySubtitle()
        viewModelScope.launch(Dispatchers.IO) {
            val hash = VideoHashCalculator.calculateHash(video.id, video.uri, getApplication<Application>().contentResolver)
            val mediaKey = MediaKey.of(video, hash)
            currentMediaKey = mediaKey

            val cachedList = subtitleCache.getCachedSubtitles(mediaKey)
            withContext(Dispatchers.Main) {
                _uiState.update { it.copy(cachedSubtitles = cachedList, results = emptyList(), bestMatchId = null, error = null, errorMessage = null) }
            }

            // The subtitle the viewer picked last for this video comes back (a generated or translated one too);
            // before that, the first downloaded/imported one. Choosing the video's own subtitle is remembered as well.
            val choice = SubtitleChoicePrefs.recall(prefs, mediaKey)
            val activeCached = SubtitleChoicePrefs.pickToRestore(cachedList, choice)
            if (activeCached != null && _uiState.value.enabled) {
                val file = File(activeCached.localPath)
                if (file.exists()) {
                    val label = savedLabel(activeCached)
                    subtitleController.attachExternalSubtitle(
                        videoId = video.id,
                        file = file,
                        language = activeCached.language,
                        label = label,
                        subtitleId = activeCached.subtitleId
                    )
                    _uiState.update {
                        it.copy(
                            selectedSubtitleId = activeCached.subtitleId,
                            selectedSubtitleType = SelectedSubtitleType.EXTERNAL,
                            selectedSubtitleName = label
                        )
                    }
                    return@launch
                }
            }

            // Nothing to put back: a subtitle left attached to this video's queue entry (from an earlier visit) must not
            // show on its own, because it would win over the video's own subtitle.
            subtitleController.removeExternalSubtitle(video.id)
            if (choice == SubtitleChoicePrefs.EMBEDDED) return@launch

            // A subtitle file next to the video (video feature 21) comes before any online search.
            if (_uiState.value.enabled && SiblingSubtitleFinder.isAutoLoadEnabled(prefs)) {
                if (autoLoadSiblingSubtitle(video, mediaKey)) return@launch
            }

            // Auto-generated subtitles never start by themselves: the viewer taps "Generate subtitles" (so opening a video
            // offline, or without a speech service, shows no message).

            // Auto-search logic
            val autoMode = _uiState.value.autoSearchMode
            if (autoMode != AutoSearchMode.OFF && !autoSearchedVideoIds.contains(video.id)) {
                autoSearchedVideoIds.add(video.id)
                searchOnline(autoDownload = _uiState.value.autoDownload)
            }
        }
    }

    /** The label a saved subtitle carries in the player; the subtitle sheet lists it under the same name. */
    private fun savedLabel(entry: CachedSubtitle): String =
        entry.releaseName?.takeIf { it.isNotBlank() }
            ?: if (SubtitleSourcePrefs.isMadeHere(entry.subtitleId)) "Auto subtitles" else "External Subtitle"

    /** Remembers what the viewer picked for the current video, so it is put back the next time the video opens. */
    private fun rememberChoice(choice: String) {
        val video = currentVideo ?: return
        SubtitleChoicePrefs.remember(prefs, currentMediaKey.ifBlank { MediaKey.of(video) }, choice)
    }

    /**
     * Video feature 21: loads the subtitle that sits next to the video, if there is one. The best match is imported
     * through the normal importer (so encoding and format handling are the same as "Select file") and saved in the
     * subtitle cache, which means later plays of this video find it there without looking at the folder again.
     * Returns true when a subtitle was attached. Failures are silent: the caller carries on to online search.
     */
    private suspend fun autoLoadSiblingSubtitle(video: Video, mediaKey: String): Boolean {
        val languages = _uiState.value.selectedLanguages
        val found = try {
            siblingFinder.find(video, languages)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        // Forced-only tracks (foreign dialogue only) stay available for a manual pick but are never loaded on their own.
        for (sibling in found.filter { !it.candidate.isForced }.take(MAX_SIBLING_ATTEMPTS)) {
            val language = sibling.candidate.languageCode ?: languages.firstOrNull() ?: "en"
            val cached = fileImporter.importSubtitleFromUri(mediaKey, sibling.uri, language, currentCharset()).getOrNull() ?: continue
            sourceUris[cached.subtitleId] = sibling.uri
            // The viewer may have moved on to another video while the file was being read.
            if (currentVideo?.id != video.id) return false

            val label = cached.releaseName ?: sibling.candidate.fileName
            subtitleController.attachExternalSubtitle(
                videoId = video.id,
                file = File(cached.localPath),
                language = cached.language,
                label = label,
                subtitleId = cached.subtitleId
            )
            val updatedList = subtitleCache.getCachedSubtitles(mediaKey)
            _uiState.update {
                it.copy(
                    cachedSubtitles = updatedList,
                    selectedSubtitleId = cached.subtitleId,
                    selectedSubtitleType = SelectedSubtitleType.EXTERNAL,
                    selectedSubtitleName = label
                )
            }
            _events.emit(SubtitleUiEvent.DownloadSuccess(label))
            return true
        }
        return false
    }

    /** @param autoDownload true only for the search that starts by itself when a video opens (video feature 19). */
    fun searchOnline(manualQuery: String? = null, autoDownload: Boolean = false) {
        val video = currentVideo ?: return
        searchJob?.cancel()

        searchJob = viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) {
                _uiState.update { it.copy(isSearching = true, error = null, errorMessage = null) }
            }

            val hash = VideoHashCalculator.calculateHash(video.id, video.uri, getApplication<Application>().contentResolver)
            val preferredLangs = _uiState.value.selectedLanguages

            val query = if (!manualQuery.isNullOrBlank()) {
                SubtitleSearchQuery(
                    query = manualQuery,
                    movieHash = hash,
                    languages = preferredLangs
                )
            } else {
                SubtitleQueryBuilder.build(video, hash, preferredLangs)
            }

            val res = repository.searchSubtitles(query)

            withContext(Dispatchers.Main) {
                if (res.isSuccess) {
                    val rawResults = res.getOrDefault(emptyList())
                    val parsedMedia = FilenameParser.parse(video.displayName.ifBlank { video.title })
                    val scoredList = SubtitleMatchScorer.scoreAndSort(
                        rawResults,
                        query,
                        parsedMedia,
                        SubtitlePreferences(preferredLanguages = preferredLangs)
                    )
                    val bestId = scoredList.firstOrNull { it.isBestMatch }?.subtitle?.id

                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            results = scoredList,
                            bestMatchId = bestId
                        )
                    }
                    if (autoDownload) autoDownloadBestMatch(video, scoredList)
                } else {
                    val ex = res.exceptionOrNull()
                    val error = (ex as? SubtitleException)?.error ?: SubtitleError.Unknown(ex)
                    val message = SubtitleErrorMapper.toUserMessage(error)

                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            error = error,
                            errorMessage = message
                        )
                    }
                    _events.emit(SubtitleUiEvent.Error(message))
                }
            }
        }
    }

    /**
     * Video feature 19: downloads the search result that is safe to take without asking, if there is one.
     * Does nothing when subtitles are switched off, the viewer has already moved to another video, or no result
     * passes [AutoSubtitlePicker]; the list stays in the sheet for a manual pick either way.
     */
    private fun autoDownloadBestMatch(video: Video, scored: List<ScoredSubtitle>) {
        if (!_uiState.value.enabled || currentVideo?.id != video.id || isShowingGenerated()) return
        val pick = AutoSubtitlePicker.pick(scored, _uiState.value.selectedLanguages) ?: return
        downloadAndApply(pick.subtitle, auto = true)
    }

    /**
     * @param auto true when the app picked this subtitle itself. Such a download never opens the sign-in dialog or
     * shows an error banner; a failure is reported by one short toast per session (the viewer did not ask for it).
     */
    fun downloadAndApply(result: SubtitleResult, auto: Boolean = false) {
        val video = currentVideo ?: return
        val mediaKey = currentMediaKey.ifBlank { MediaKey.of(video) }

        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) {
                _uiState.update { it.copy(isDownloading = result.id) }
            }

            // An automatic download reports its failure quietly and leaves the sheet's error state alone.
            suspend fun failAuto(error: SubtitleError) {
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(isDownloading = null) }
                    if (!autoDownloadFailureShown) {
                        autoDownloadFailureShown = true
                        _events.emit(SubtitleUiEvent.ShowToast("Auto-download skipped: " + SubtitleErrorMapper.toUserMessage(error)))
                    }
                }
            }

            // Check if already cached
            val cachedList = subtitleCache.getCachedSubtitles(mediaKey)
            val existing = cachedList.firstOrNull { it.subtitleId == result.id || it.subtitleId == result.fileId.toString() }

            // The viewer loaded a subtitle by hand while the search ran: theirs stays.
            if (auto && existing == null && cachedList.isNotEmpty()) {
                withContext(Dispatchers.Main) { _uiState.update { it.copy(isDownloading = null) } }
                return@launch
            }

            if (existing != null) {
                val file = File(existing.localPath)
                if (file.exists()) {
                    // Same name the saved-subtitle chip is listed under, so the chip and the loaded track match.
                    val existingLabel = savedLabel(existing)
                    subtitleController.attachExternalSubtitle(
                        videoId = video.id,
                        file = file,
                        language = existing.language,
                        label = existingLabel,
                        subtitleId = existing.subtitleId
                    )
                    if (!auto) {
                        rememberChoice(existing.subtitleId)
                        prefs.edit().putBoolean("video_subtitle_enabled", true).apply()
                    }
                    withContext(Dispatchers.Main) {
                        _uiState.update {
                            it.copy(
                                isDownloading = null,
                                // A subtitle the viewer just picked is showing, so the sheet must treat subtitles as on
                                // (otherwise its chip never gets the orange selected look after "None" was chosen).
                                enabled = if (auto) it.enabled else true,
                                selectedSubtitleId = existing.subtitleId,
                                selectedSubtitleType = SelectedSubtitleType.EXTERNAL,
                                selectedSubtitleName = existingLabel
                            )
                        }
                        _events.emit(SubtitleUiEvent.DownloadSuccess(existingLabel))
                    }
                    return@launch
                }
            }

            val requestRes = repository.requestDownload(result.fileId)
            if (requestRes.isFailure) {
                val ex = requestRes.exceptionOrNull()
                val error = (ex as? SubtitleException)?.error ?: SubtitleError.Unknown(ex)
                val msg = SubtitleErrorMapper.toUserMessage(error)

                if (auto) {
                    failAuto(error)
                    return@launch
                }
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(isDownloading = null, error = error, errorMessage = msg) }
                    when (error) {
                        is SubtitleError.NotSignedIn, is SubtitleError.InvalidCredentials -> _events.emit(SubtitleUiEvent.NeedSignIn)
                        is SubtitleError.ApiQuotaExceeded -> _events.emit(SubtitleUiEvent.SignInForHigherLimit(error.resetTime))
                        else -> _events.emit(SubtitleUiEvent.Error(msg))
                    }
                }
                return@launch
            }

            val downloadInfo = requestRes.getOrThrow()
            val tempFile = File.createTempFile("sub_dl_", ".tmp", getApplication<Application>().cacheDir)
            tempFile.deleteOnExit()

            val dlFileRes = repository.downloadToFile(downloadInfo.link, tempFile)
            if (dlFileRes.isFailure) {
                if (auto) {
                    failAuto(SubtitleError.DownloadFailed("File write failed"))
                    return@launch
                }
                withContext(Dispatchers.Main) {
                    val msg = SubtitleErrorMapper.toUserMessage(SubtitleError.DownloadFailed("File write failed"))
                    _uiState.update { it.copy(isDownloading = null, error = SubtitleError.DownloadFailed("File write failed"), errorMessage = msg) }
                    _events.emit(SubtitleUiEvent.Error(msg))
                }
                return@launch
            }

            val bytes = tempFile.readBytes()
            val normalized = EncodingNormalizer.normalizeToUtf8(bytes, result.language)
            val validRes = SubtitleValidator.validate(normalized)
            if (validRes.isFailure) {
                if (auto) {
                    failAuto(SubtitleError.InvalidSubtitle)
                    return@launch
                }
                withContext(Dispatchers.Main) {
                    val msg = SubtitleErrorMapper.toUserMessage(SubtitleError.InvalidSubtitle)
                    _uiState.update { it.copy(isDownloading = null, error = SubtitleError.InvalidSubtitle, errorMessage = msg) }
                    _events.emit(SubtitleUiEvent.Error(msg))
                }
                return@launch
            }

            val subId = result.id.ifBlank { result.fileId.toString() }
            val cachedSub = CachedSubtitle(
                subtitleId = subId,
                language = result.language,
                format = "SRT",
                releaseName = result.fileName,
                localPath = ""
            )

            val savedFile = subtitleCache.saveSubtitle(mediaKey, cachedSub, normalized)
            val updatedCachedList = subtitleCache.getCachedSubtitles(mediaKey)

            // The viewer moved on (or asked for generated subtitles) while an automatic download ran. The file is cached
            // for that video's next play, but it must not be attached to what is on screen now.
            if (auto && (currentVideo?.id != video.id || isShowingGenerated())) {
                withContext(Dispatchers.Main) { _uiState.update { it.copy(isDownloading = null) } }
                return@launch
            }

            subtitleController.attachExternalSubtitle(
                videoId = video.id,
                file = savedFile,
                language = result.language,
                label = result.fileName,
                subtitleId = subId
            )
            if (!auto) {
                rememberChoice(subId)
                prefs.edit().putBoolean("video_subtitle_enabled", true).apply()
            }

            withContext(Dispatchers.Main) {
                _uiState.update {
                    it.copy(
                        isDownloading = null,
                        // The downloaded subtitle is now showing, so subtitles are on (see the cached branch above).
                        enabled = if (auto) it.enabled else true,
                        cachedSubtitles = updatedCachedList,
                        selectedSubtitleId = subId,
                        selectedSubtitleType = SelectedSubtitleType.EXTERNAL,
                        selectedSubtitleName = result.fileName,
                        downloadsRemaining = downloadInfo.remaining,
                        downloadsResetTime = downloadInfo.resetTime
                    )
                }
                _events.emit(SubtitleUiEvent.DownloadSuccess(result.fileName))
            }
        }
    }

    fun importLocalSubtitle(uri: Uri) {
        val video = currentVideo ?: return
        val mediaKey = currentMediaKey.ifBlank { MediaKey.of(video) }

        viewModelScope.launch {
            val res = fileImporter.importSubtitleFromUri(mediaKey, uri, _uiState.value.selectedLanguages.firstOrNull() ?: "en", currentCharset())
            if (res.isSuccess) {
                val cached = res.getOrThrow()
                sourceUris[cached.subtitleId] = uri
                val file = File(cached.localPath)
                subtitleController.attachExternalSubtitle(
                    videoId = video.id,
                    file = file,
                    language = cached.language,
                    label = cached.releaseName ?: "Local Subtitle",
                    subtitleId = cached.subtitleId
                )
                rememberChoice(cached.subtitleId)
                val updatedList = subtitleCache.getCachedSubtitles(mediaKey)
                _uiState.update {
                    it.copy(
                        cachedSubtitles = updatedList,
                        selectedSubtitleId = cached.subtitleId,
                        selectedSubtitleType = SelectedSubtitleType.EXTERNAL,
                        selectedSubtitleName = cached.releaseName ?: "Local Subtitle"
                    )
                }
                _events.emit(SubtitleUiEvent.DownloadSuccess(cached.releaseName ?: "Local Subtitle"))
            } else {
                val ex = res.exceptionOrNull()
                val error = (ex as? SubtitleException)?.error ?: SubtitleError.Unknown(ex)
                val msg = SubtitleErrorMapper.toUserMessage(error)
                _uiState.update { it.copy(error = error, errorMessage = msg) }
                _events.emit(SubtitleUiEvent.Error(msg))
            }
        }
    }

    fun selectEmbeddedTrack(groupIndex: Int) {
        subtitleController.selectEmbeddedTrack(groupIndex)
        rememberChoice(SubtitleChoicePrefs.EMBEDDED)
        _uiState.update {
            it.copy(
                selectedSubtitleId = "embedded_$groupIndex",
                selectedSubtitleType = SelectedSubtitleType.EMBEDDED,
                selectedSubtitleName = "Embedded Track ${groupIndex + 1}"
            )
        }
    }

    fun disableSubtitles() {
        subtitleController.disableSubtitles()
        prefs.edit().putBoolean("video_subtitle_enabled", false).apply()
        _uiState.update {
            it.copy(
                enabled = false,
                selectedSubtitleId = "none",
                selectedSubtitleType = SelectedSubtitleType.NONE,
                selectedSubtitleName = null
            )
        }
    }

    fun enableSubtitles() {
        prefs.edit().putBoolean("video_subtitle_enabled", true).apply()
        _uiState.update { it.copy(enabled = true) }
    }

    fun setSubtitleDelay(delayMs: Long) {
        val video = currentVideo ?: return
        // A subtitle that is still being generated has no saved file to shift yet.
        if (_uiState.value.run { liveSubtitleId != null && liveSubtitleId == selectedSubtitleId }) return
        val mediaKey = currentMediaKey.ifBlank { MediaKey.of(video) }
        val activeSubId = _uiState.value.selectedSubtitleId
            ?.takeIf { it != "none" && it.isNotBlank() }

        subtitleController.setSubtitleDelay(video.id, delayMs) {
            val cachedList: List<CachedSubtitle> = runBlocking { subtitleCache.getCachedSubtitles(mediaKey) }
            val item: CachedSubtitle? = cachedList.firstOrNull { it.subtitleId == activeSubId } ?: cachedList.firstOrNull()
            item?.let { File(it.localPath) }?.takeIf { it.exists() }
        }

        if (activeSubId != null) {
            viewModelScope.launch(Dispatchers.IO) {
                subtitleCache.updateDelay(mediaKey, activeSubId, delayMs)
            }
        }
    }

    fun resetSubtitleDelay() {
        setSubtitleDelay(0L)
    }

    // ---- Custom font and text encoding (video feature 23) ----

    /** The charset to force when reading a subtitle file, or null for auto-detect. */
    private fun currentCharset() = SubtitleEncodings.charsetFor(_uiState.value.encodingId)

    /**
     * Sets the text encoding for subtitle files and re-reads the subtitles the viewer already loaded from a file
     * (the main one, and the second one of a dual pair) so the change shows straight away.
     */
    fun setEncoding(encodingId: String) {
        if (encodingId == _uiState.value.encodingId) return
        SubtitleEncodingPrefs.write(prefs, encodingId)
        _uiState.update { it.copy(encodingId = encodingId) }
        reloadMainSubtitleWithEncoding()
        reloadSecondarySubtitleWithEncoding()
    }

    private fun reloadMainSubtitleWithEncoding() {
        val video = currentVideo ?: return
        val state = _uiState.value
        val oldId = state.selectedSubtitleId ?: return
        val uri = sourceUris[oldId] ?: return
        if (state.selectedSubtitleType != SelectedSubtitleType.EXTERNAL) return

        val mediaKey = currentMediaKey.ifBlank { MediaKey.of(video) }
        val language = state.selectedLanguages.firstOrNull() ?: "en"
        val delayMs = state.delayMs

        viewModelScope.launch {
            val res = fileImporter.importSubtitleFromUri(mediaKey, uri, language, currentCharset())
            val cached = res.getOrNull()
            if (cached == null) {
                val error = (res.exceptionOrNull() as? SubtitleException)?.error ?: SubtitleError.Unknown(res.exceptionOrNull())
                _events.emit(SubtitleUiEvent.Error(SubtitleErrorMapper.toUserMessage(error)))
                return@launch
            }
            // The viewer may have moved on to another video while the file was being read.
            if (currentVideo?.id != video.id) return@launch

            val label = cached.releaseName ?: "Local Subtitle"
            subtitleController.attachExternalSubtitle(
                videoId = video.id,
                file = File(cached.localPath),
                language = cached.language,
                label = label,
                subtitleId = cached.subtitleId
            )
            rememberChoice(cached.subtitleId)
            // Only now is the previous copy (decoded with the old encoding) out of use.
            subtitleCache.deleteSubtitle(mediaKey, oldId)
            sourceUris.remove(oldId)
            sourceUris[cached.subtitleId] = uri

            val updatedList = subtitleCache.getCachedSubtitles(mediaKey)
            _uiState.update {
                it.copy(
                    cachedSubtitles = updatedList,
                    selectedSubtitleId = cached.subtitleId,
                    selectedSubtitleType = SelectedSubtitleType.EXTERNAL,
                    selectedSubtitleName = label
                )
            }
            // The new file has no delay applied; put back the one the viewer had set.
            if (delayMs != 0L) setSubtitleDelay(delayMs)
        }
    }

    private fun reloadSecondarySubtitleWithEncoding() {
        val video = currentVideo ?: return
        val uri = secondarySourceUri ?: return
        if (_secondaryTimeline.value == null) return
        val language = _uiState.value.selectedLanguages.firstOrNull() ?: "en"

        viewModelScope.launch {
            val read = fileImporter.readSubtitleFromUri(uri, language, currentCharset()).getOrNull() ?: return@launch
            val cues = SubtitleCueParser.parse(read.srtContent)
            if (currentVideo?.id != video.id || cues.isEmpty()) return@launch
            // Same subtitle, new encoding: the delay the viewer set stays.
            applySecondary(cues, read.displayName, _uiState.value.secondaryDelayMs)
        }
    }

    private fun loadCustomFont() {
        viewModelScope.launch {
            val font = fontStore.load() ?: return@launch
            _customTypeface.value = font.typeface
            _uiState.update { it.copy(customFontName = font.displayName) }
        }
    }

    /** Copies the picked TTF/OTF file into the app and uses it for subtitles. */
    fun importCustomFont(uri: Uri) {
        viewModelScope.launch {
            val res = fontStore.import(uri)
            val font = res.getOrNull()
            if (font != null) {
                _customTypeface.value = font.typeface
                _uiState.update { it.copy(customFontName = font.displayName) }
                _events.emit(SubtitleUiEvent.ShowToast("Subtitle font: ${font.displayName}"))
            } else {
                val error = (res.exceptionOrNull() as? SubtitleFontStore.FontImportException)?.error
                _events.emit(SubtitleUiEvent.Error(SubtitleErrorMapper.toFontMessage(error)))
            }
        }
    }

    /** Goes back to the default subtitle font. */
    fun clearCustomFont() {
        viewModelScope.launch {
            fontStore.clear()
            _customTypeface.value = null
            _uiState.update { it.copy(customFontName = null) }
        }
    }

    // ---- Dual subtitles (video feature 22) ----

    fun setDualSubtitlesEnabled(enabled: Boolean) {
        SecondarySubtitlePrefs.setEnabled(prefs, enabled)
        _uiState.update { it.copy(dualEnabled = enabled) }
        if (!enabled) clearSecondarySubtitle()
    }

    /** Uses one of the subtitles already saved for this video as the second subtitle. */
    fun selectSecondaryFromCache(cached: CachedSubtitle) {
        val video = currentVideo ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val cues = readCues(File(cached.localPath))
            withContext(Dispatchers.Main) {
                if (currentVideo?.id != video.id) return@withContext
                if (cues.isEmpty()) {
                    _events.emit(SubtitleUiEvent.Error("Could not read that subtitle."))
                } else {
                    secondarySourceUri = null
                    secondaryCachedId = cached.subtitleId
                    applySecondary(cues, cached.releaseName ?: "Subtitle")
                }
            }
        }
    }

    /** The cues of a saved subtitle file (always UTF-8 SRT), or an empty list when it is missing or unreadable. */
    private fun readCues(file: File): List<SubtitleCue> = try {
        if (file.exists()) SubtitleCueParser.parse(file.readText(Charsets.UTF_8)) else emptyList()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }

    /** Loads a subtitle file picked by the viewer as the second subtitle. It is not saved to the video's subtitle list. */
    fun importSecondarySubtitle(uri: Uri) {
        val video = currentVideo ?: return
        viewModelScope.launch {
            val language = _uiState.value.selectedLanguages.firstOrNull() ?: "en"
            val res = fileImporter.readSubtitleFromUri(uri, language, currentCharset())
            if (currentVideo?.id != video.id) return@launch
            val read = res.getOrNull()
            val cues = read?.let { SubtitleCueParser.parse(it.srtContent) }.orEmpty()
            if (read != null && cues.isNotEmpty()) {
                secondarySourceUri = uri
                secondaryCachedId = null
                applySecondary(cues, read.displayName)
            } else {
                val error = (res.exceptionOrNull() as? SubtitleException)?.error ?: SubtitleError.InvalidSubtitle
                _events.emit(SubtitleUiEvent.Error(SubtitleErrorMapper.toUserMessage(error)))
            }
        }
    }

    fun clearSecondarySubtitle() {
        secondarySourceUri = null
        secondaryCachedId = null
        secondaryRawCues = emptyList()
        _secondaryTimeline.value = null
        _uiState.update { it.copy(secondarySubtitleName = null, secondaryDelayMs = 0L) }
    }

    fun setSecondaryPlacement(placement: SecondarySubtitlePlacement) =
        updateSecondaryStyle { it.copy(placement = placement) }

    fun setSecondaryTextColor(color: Int) = updateSecondaryStyle { it.copy(textColor = color) }

    fun setSecondarySizePercent(percent: Int) = updateSecondaryStyle {
        it.copy(sizePercent = percent.coerceIn(SecondarySubtitleStyle.MIN_SIZE_PERCENT, SecondarySubtitleStyle.MAX_SIZE_PERCENT))
    }

    /** Shows [cues] as the second subtitle, moved by [delayMs]. The cues are kept as they are in the file. */
    private fun applySecondary(cues: List<SubtitleCue>, name: String, delayMs: Long = 0L) {
        secondaryRawCues = cues
        _secondaryTimeline.value = SubtitleCueTimeline(SubtitleTapSync.shift(cues, delayMs))
        _uiState.update { it.copy(secondarySubtitleName = name, secondaryDelayMs = delayMs) }
    }

    /** Moves the second subtitle against the video, the way the delay buttons move the main one (video feature 20). */
    fun setSecondaryDelay(delayMs: Long) {
        if (secondaryRawCues.isEmpty()) return
        _secondaryTimeline.value = SubtitleCueTimeline(SubtitleTapSync.shift(secondaryRawCues, delayMs))
        _uiState.update { it.copy(secondaryDelayMs = delayMs) }
    }

    // ---- Swap and tap-to-sync (video feature 20) ----

    /**
     * Makes the second subtitle the main one and the main one the second, each keeping its delay.
     * Needs a main subtitle from a file (built-in tracks have no cues to read) and a loaded second subtitle.
     * A second subtitle that was only picked as a file is saved to this video's list first, because the player
     * can only show a saved file as the main subtitle.
     */
    fun swapSubtitles() {
        val video = currentVideo ?: return
        val state = _uiState.value
        val primaryId = state.selectedSubtitleId
        if (!state.dualEnabled || _secondaryTimeline.value == null ||
            state.selectedSubtitleType != SelectedSubtitleType.EXTERNAL || primaryId == null
        ) {
            viewModelScope.launch(Dispatchers.IO) {
                _events.emit(SubtitleUiEvent.ShowToast("Load a main subtitle from a file and a second subtitle to swap them"))
            }
            return
        }

        val mediaKey = currentMediaKey.ifBlank { MediaKey.of(video) }
        val primaryDelay = state.delayMs
        val secondaryDelay = state.secondaryDelayMs
        val language = state.selectedLanguages.firstOrNull() ?: "en"

        viewModelScope.launch(Dispatchers.IO) {
            val saved = subtitleCache.getCachedSubtitles(mediaKey)
            val oldPrimary = saved.firstOrNull { it.subtitleId == primaryId }
            val oldPrimaryCues = oldPrimary?.let { readCues(File(it.localPath)) }.orEmpty()

            var newPrimary = secondaryCachedId?.let { id -> saved.firstOrNull { it.subtitleId == id } }
            if (newPrimary == null) {
                val uri = secondarySourceUri
                if (uri != null) {
                    newPrimary = fileImporter.importSubtitleFromUri(mediaKey, uri, language, currentCharset()).getOrNull()
                        ?.also { sourceUris[it.subtitleId] = uri }
                }
            }

            val promoted = newPrimary
            if (oldPrimary == null || oldPrimaryCues.isEmpty() || promoted == null || promoted.subtitleId == oldPrimary.subtitleId) {
                _events.emit(SubtitleUiEvent.Error("Could not swap the subtitles."))
                return@launch
            }

            withContext(Dispatchers.Main) {
                // The viewer may have moved on to another video while the files were being read.
                if (currentVideo?.id != video.id) return@withContext

                val label = promoted.releaseName ?: "External Subtitle"
                subtitleController.attachExternalSubtitle(
                    videoId = video.id,
                    file = File(promoted.localPath),
                    language = promoted.language,
                    label = label,
                    subtitleId = promoted.subtitleId
                )
                rememberChoice(promoted.subtitleId)
                val updatedList = subtitleCache.getCachedSubtitles(mediaKey)
                _uiState.update {
                    it.copy(
                        cachedSubtitles = updatedList,
                        selectedSubtitleId = promoted.subtitleId,
                        selectedSubtitleType = SelectedSubtitleType.EXTERNAL,
                        selectedSubtitleName = label
                    )
                }

                secondarySourceUri = null
                secondaryCachedId = oldPrimary.subtitleId
                applySecondary(oldPrimaryCues, oldPrimary.releaseName ?: "Subtitle", primaryDelay)

                // The new main subtitle carries the delay the second one had. The player keeps showing the old delay
                // until it is told otherwise, so this also runs when only the old main subtitle had one.
                if (primaryDelay != 0L || secondaryDelay != 0L) setSubtitleDelay(secondaryDelay)
            }
        }
    }

    /**
     * The cues of the chosen subtitle as they are in its file, for the "tap the line you hear" list.
     * Empty when there is nothing to list (no file-based subtitle loaded).
     */
    suspend fun loadCuesForSync(target: SyncTarget): List<SubtitleCue> = when (target) {
        SyncTarget.SECOND -> secondaryRawCues
        SyncTarget.MAIN -> withContext(Dispatchers.IO) {
            val video = currentVideo ?: return@withContext emptyList<SubtitleCue>()
            val state = _uiState.value
            val id = state.selectedSubtitleId
            if (state.selectedSubtitleType != SelectedSubtitleType.EXTERNAL || id == null) {
                emptyList<SubtitleCue>()
            } else {
                val mediaKey = currentMediaKey.ifBlank { MediaKey.of(video) }
                val item = subtitleCache.getCachedSubtitles(mediaKey).firstOrNull { it.subtitleId == id }
                item?.let { readCues(File(it.localPath)) }.orEmpty()
            }
        }
    }

    /**
     * Syncs [target] so that [cue] appears at [playerPositionMs]: the viewer tapped the line they are hearing right now.
     * The cue must come from [loadCuesForSync], i.e. carry its time from the file, because the delay is set from that.
     */
    fun syncToCue(target: SyncTarget, cue: SubtitleCue, playerPositionMs: Long) {
        val delay = SubtitleTapSync.delayFor(cue, playerPositionMs)
        when (target) {
            SyncTarget.MAIN -> {
                if (!_uiState.value.delaySupported) return
                setSubtitleDelay(delay)
            }
            SyncTarget.SECOND -> setSecondaryDelay(delay)
        }
        val seconds = delay / 1000f
        val shown = if (delay > 0L) "+%.1f s".format(seconds) else "%.1f s".format(seconds)
        viewModelScope.launch(Dispatchers.IO) { _events.emit(SubtitleUiEvent.ShowToast("Subtitles synced ($shown)")) }
    }

    private fun updateSecondaryStyle(change: (SecondarySubtitleStyle) -> SecondarySubtitleStyle) {
        val updated = change(_uiState.value.secondaryStyle)
        SecondarySubtitlePrefs.writeStyle(prefs, updated)
        _uiState.update { it.copy(secondaryStyle = updated) }
    }

    fun signIn(username: String, password: String) {
        viewModelScope.launch {
            val res = authManager.login(username, password)
            if (res.isSuccess) {
                _uiState.update { it.copy(isSignedIn = true, username = username) }
                _events.emit(SubtitleUiEvent.ShowToast("Signed in as $username"))
            } else {
                val msg = SubtitleErrorMapper.toUserMessage(SubtitleError.InvalidCredentials)
                _events.emit(SubtitleUiEvent.Error(msg))
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            authManager.logout()
            _uiState.update { it.copy(isSignedIn = false, username = null) }
            _events.emit(SubtitleUiEvent.ShowToast("Signed out"))
        }
    }

    fun setPreferredLanguages(languages: List<String>) {
        val str = languages.joinToString(",")
        prefs.edit().putString("video_subtitle_preferred_languages", str).apply()
        _uiState.update { it.copy(selectedLanguages = languages) }
    }

    fun setAutoSearchMode(mode: AutoSearchMode) {
        // Downloading what the automatic search finds makes no sense without the search.
        val keepAutoDownload = mode != AutoSearchMode.OFF && _uiState.value.autoDownload
        prefs.edit()
            .putString("video_subtitle_auto_search_mode", mode.name)
            .putBoolean(KEY_AUTO_DOWNLOAD, keepAutoDownload)
            .apply()
        _uiState.update { it.copy(autoSearchMode = mode, autoDownload = keepAutoDownload) }
    }

    /** Video feature 19. Turning it on also turns the automatic search on, since the download is that search's result. */
    fun setAutoDownload(enabled: Boolean) {
        val mode = if (enabled && _uiState.value.autoSearchMode == AutoSearchMode.OFF) {
            AutoSearchMode.ON_PREFERRED_LANGUAGE
        } else {
            _uiState.value.autoSearchMode
        }
        prefs.edit()
            .putString("video_subtitle_auto_search_mode", mode.name)
            .putBoolean(KEY_AUTO_DOWNLOAD, enabled)
            .apply()
        _uiState.update { it.copy(autoSearchMode = mode, autoDownload = enabled) }
    }

    fun clearSubtitleCache() {
        viewModelScope.launch(Dispatchers.IO) {
            subtitleCache.clearCache()
            withContext(Dispatchers.Main) {
                _uiState.update { it.copy(cachedSubtitles = emptyList(), selectedSubtitleId = null, selectedSubtitleType = SelectedSubtitleType.NONE, selectedSubtitleName = null) }
                _events.emit(SubtitleUiEvent.ShowToast("Subtitle cache cleared"))
            }
        }
    }

    // ---- Auto-generated subtitles from the audio track ----

    /** Position of the video's own audio track the subtitles are made from (the one the viewer is listening to). */
    private var generationAudioOrdinal = 0

    fun setGenerationAudioTrack(audioOrdinal: Int) {
        generationAudioOrdinal = audioOrdinal.coerceAtLeast(0)
    }

    fun setGenerateEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_GENERATE, enabled).apply()
        _uiState.update { it.copy(generateEnabled = enabled) }
    }

    /** The language to translate the generated subtitles into, or null to keep the spoken language. */
    fun setGenerateTranslateTo(languageCode: String?) {
        prefs.edit().putString(KEY_GENERATE_TRANSLATE_TO, languageCode).apply()
        _uiState.update { it.copy(generateTranslateTo = languageCode) }
    }

    /** True: recognise (and translate) on the phone. False: use Groq with the viewer's own key. */
    fun setGenerateOffline(offline: Boolean) {
        prefs.edit().putBoolean(KEY_GENERATE_OFFLINE, offline).apply()
        _uiState.update { it.copy(generateOffline = offline, generationStatus = null) }
    }

    fun setOfflineModel(model: WhisperModel) {
        prefs.edit().putString(KEY_GENERATE_MODEL, model.name).apply()
        _uiState.update { it.copy(offlineModel = model) }
    }

    fun saveGroqKey(key: String) {
        if (groqKeys.save(key)) {
            _uiState.update { it.copy(hasGroqKey = true, generationStatus = null, translationStatus = null) }
        } else {
            viewModelScope.launch { _events.emit(SubtitleUiEvent.Error("The key could not be saved on this phone.")) }
        }
    }

    fun removeGroqKey() {
        groqKeys.clear()
        _uiState.update { it.copy(hasGroqKey = false) }
    }

    private var generationJob: Job? = null

    /** Puts the newest part of the running (or stopped) generation on screen, when the viewer has it selected. */
    private var showLiveSubtitles: (suspend () -> Unit)? = null

    private fun isFollowing(subtitleId: String): Boolean =
        _uiState.value.let { it.enabled && it.selectedSubtitleId == subtitleId }

    private fun isShowingGenerated(): Boolean =
        _uiState.value.selectedSubtitleId?.let { SubtitleSourcePrefs.isGenerated(it) } == true

    /**
     * The player was rebuilt on the same video (a decoder or effects change). The new one knows nothing of the attached
     * subtitle and would show the video's own, so the chosen one is put back.
     */
    fun onPlayerRebuilt() {
        val video = currentVideo ?: return
        val state = _uiState.value
        if (!state.enabled) {
            subtitleController.disableSubtitles()
            return
        }
        if (state.selectedSubtitleType != SelectedSubtitleType.EXTERNAL) return
        val id = state.selectedSubtitleId ?: return

        // Keeps the video's own subtitle off while the chosen one is loaded again.
        subtitleController.disableSubtitles()
        viewModelScope.launch(Dispatchers.IO) {
            if (id == state.liveSubtitleId) {
                showLiveSubtitles?.invoke()
                return@launch
            }
            val mediaKey = currentMediaKey.ifBlank { MediaKey.of(video) }
            val saved = subtitleCache.getCachedSubtitles(mediaKey).firstOrNull { it.subtitleId == id } ?: return@launch
            val file = File(saved.localPath)
            if (!file.exists() || currentVideo?.id != video.id) return@launch
            subtitleController.attachExternalSubtitle(
                videoId = video.id,
                file = file,
                language = saved.language,
                label = savedLabel(saved),
                subtitleId = saved.subtitleId
            )
        }
    }

    /**
     * The "Auto generated" chip: the video's own subtitle is hidden at once, and the generated lines appear as soon as
     * there are some. Picking any other subtitle (or None) stops following; the generation itself carries on.
     */
    fun selectAutoGenerated() {
        val id = _uiState.value.liveSubtitleId ?: return
        if (isFollowing(id)) return
        followGenerated(id)
        viewModelScope.launch(Dispatchers.IO) { showLiveSubtitles?.invoke() }
    }

    /** Must be called on the main thread (it changes the player's track selection). */
    private fun followGenerated(subtitleId: String) {
        enableSubtitles()
        subtitleController.disableSubtitles()
        _uiState.update {
            it.copy(
                liveSubtitleId = subtitleId,
                selectedSubtitleId = subtitleId,
                selectedSubtitleType = SelectedSubtitleType.EXTERNAL,
                selectedSubtitleName = "Auto subtitles (preparing…)"
            )
        }
    }

    /**
     * Gives the video's own subtitle back when the generated one was selected but never got on screen (the run stopped,
     * failed or the video changed first). Must be called on the main thread.
     */
    private fun leaveGenerated(subtitleId: String) {
        if (_uiState.value.selectedSubtitleId == subtitleId) {
            subtitleController.selectEmbeddedTrack(-1)
            _uiState.update {
                it.copy(selectedSubtitleId = null, selectedSubtitleType = SelectedSubtitleType.NONE, selectedSubtitleName = null)
            }
        }
        _uiState.update { it.copy(liveSubtitleId = null) }
    }

    private fun generatedLabel(target: String?): String =
        if (target == null) "Auto subtitles" else "Auto subtitles (${WhisperLanguages.displayName(target)})"

    /** Shorter pieces on the phone, so the first subtitles do not wait for three minutes of audio to be recognised. */
    private fun chunkLengthMs(offline: Boolean): Long =
        if (offline) OFFLINE_CHUNK_MS else GroqConfig.CHUNK_MS

    /** Each engine keeps its own progress, so a stopped run is never continued with another one. */
    private fun generationCheckpointFile(mediaKey: String, ordinal: Int): File {
        val state = _uiState.value
        val engine = if (state.generateOffline) "_${state.offlineModel.name}" else ""
        return File(
            File(getApplication<Application>().cacheDir, "subtitle_gen_checkpoint"),
            "${mediaKey}_a${ordinal}_c${chunkLengthMs(state.generateOffline)}$engine.ckpt"
        )
    }

    private fun translationCheckpointFile(mediaKey: String, translatedId: String): File =
        File(
            File(getApplication<Application>().cacheDir, "subtitle_translate_checkpoint"),
            "${mediaKey}_${translatedId}".replace(Regex("[^A-Za-z0-9_.-]"), "_") + ".ckpt"
        )

    /** True when the subtitle that "Generate" would make (this audio track, this language) is already saved. */
    fun hasGenerated(cached: List<CachedSubtitle>, target: String?): Boolean {
        val id = SubtitleSourcePrefs.generatedId(generationAudioOrdinal, target)
        return cached.any { it.subtitleId == id }
    }

    /**
     * Makes the auto subtitles again from scratch: the saved result and what was recognised before are thrown away, so
     * the speech is recognised (and translated) anew. Used by the "Regenerate" button once a subtitle was already made.
     */
    fun regenerateSubtitles() {
        val video = currentVideo ?: return
        if (_uiState.value.isGenerating) return
        val target = _uiState.value.generateTranslateTo
        val ordinal = generationAudioOrdinal
        val subtitleId = SubtitleSourcePrefs.generatedId(ordinal, target)
        viewModelScope.launch(Dispatchers.IO) {
            val mediaKey = currentMediaKey.ifBlank { MediaKey.of(video) }
            removeMadeSubtitle(video, mediaKey, subtitleId)
            generationCheckpointFile(mediaKey, ordinal).delete()
            _uiState.update { it.copy(generationStatus = null) }
            withContext(Dispatchers.Main) { generateSubtitles() }
        }
    }

    /**
     * Deletes a saved subtitle of this video (long press in the track list): downloaded, picked from a file,
     * auto-generated or translated. When it is the one on screen it is taken off the player first.
     */
    fun deleteSavedSubtitle(subtitleId: String) {
        val video = currentVideo ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val mediaKey = currentMediaKey.ifBlank { MediaKey.of(video) }
            removeMadeSubtitle(video, mediaKey, subtitleId)
            sourceUris.remove(subtitleId)
            if (SubtitleSourcePrefs.isTranslated(subtitleId)) TranslationCheckpointStore.clear(translationCheckpointFile(mediaKey, subtitleId))
            _uiState.update {
                it.copy(
                    generationStatus = if (SubtitleSourcePrefs.isGenerated(subtitleId)) null else it.generationStatus,
                    translationStatus = if (SubtitleSourcePrefs.isTranslated(subtitleId)) null else it.translationStatus
                )
            }
            _events.emit(SubtitleUiEvent.ShowToast("Subtitle deleted"))
        }
    }

    private suspend fun removeMadeSubtitle(video: Video, mediaKey: String, subtitleId: String) {
        if (_uiState.value.selectedSubtitleId == subtitleId) {
            subtitleController.removeExternalSubtitle(video.id)
            withContext(Dispatchers.Main) {
                _uiState.update { it.copy(selectedSubtitleId = null, selectedSubtitleType = SelectedSubtitleType.NONE, selectedSubtitleName = null) }
            }
        }
        subtitleCache.deleteSubtitle(mediaKey, subtitleId)
        refreshCachedList(mediaKey)
    }

    /** Stops a running generation. What was recognised so far stays on screen and is kept, so the next run continues from there. */
    fun stopGeneration() {
        if (generationJob?.isActive == true) _uiState.update { it.copy(generationStatus = "Stopping…") }
        generationJob?.cancel()
    }

    /**
     * Makes subtitles from the speech in the video's audio track, translated when a language was chosen. The result is
     * saved in the subtitle cache like a downloaded file, so a later play of this video (same track, same language)
     * shows it at once without recognising the speech again.
     *
     * The audio is recognised in short 30-second parts, starting with the part the viewer is watching and carrying on
     * from there, so the subtitles for what is on screen are ready first. Every finished part is eligible for an early
     * partial update while the rest of the video continues to be recognised.
     * Every recognised part is also saved, so a run that stops (a speech-service limit, no connection) is continued
     * rather than started over.
     */
    fun generateSubtitles() {
        val video = currentVideo ?: return
        if (_uiState.value.isGenerating) return
        val offline = _uiState.value.generateOffline
        val model = _uiState.value.offlineModel
        if (offline && !WhisperModelStore.isDownloaded(getApplication<Application>(), model)) {
            viewModelScope.launch { _events.emit(SubtitleUiEvent.Error("Download the offline model first.")) }
            return
        }
        val groqKey = if (offline) "" else groqKeys.get()
        if (!offline && groqKey.isEmpty()) {
            viewModelScope.launch { _events.emit(SubtitleUiEvent.Error("Add your Groq API key to use the online model.")) }
            return
        }
        // Asking for generated subtitles means the viewer wants to see them.
        if (!_uiState.value.enabled) enableSubtitles()

        val target = _uiState.value.generateTranslateTo
        val ordinal = generationAudioOrdinal
        val mediaKey = currentMediaKey.ifBlank { MediaKey.of(video) }
        val subtitleId = SubtitleSourcePrefs.generatedId(ordinal, target)
        val label = generatedLabel(target)

        generationJob = viewModelScope.launch(Dispatchers.IO) {
            val saved = subtitleCache.getCachedSubtitles(mediaKey).firstOrNull { it.subtitleId == subtitleId }
            if (saved != null && File(saved.localPath).exists()) {
                // Already made: it is in the track list, nothing to generate again.
                _uiState.update { it.copy(generationStatus = "Already generated.") }
                showGenerated(video, mediaKey, saved, label)
                return@launch
            }
            if (!offline && !NetworkUtils.isOnline(getApplication<Application>())) {
                val message = "No internet connection, so subtitles could not be generated."
                _uiState.update { it.copy(generationStatus = message) }
                _events.emit(SubtitleUiEvent.Error(message))
                return@launch
            }

            val app = getApplication<Application>()
            val workDir = File(app.cacheDir, "subtitle_gen")
            // What was heard (before translation) is kept per video and audio track, to continue a stopped run.
            val checkpointFile = generationCheckpointFile(mediaKey, ordinal)
            val resume = GenerationCheckpointStore.load(checkpointFile)

            // Unfinished subtitles live outside the subtitle cache, so a stopped run is never mistaken for a finished one.
            val partialDir = File(app.cacheDir, "subtitle_gen_partial").apply { mkdirs() }
            val liveTrackId = "bx_ext_$subtitleId"
            var shownPartials = 0
            // Asking for generated subtitles selects them: the video's own track must not stay on screen meanwhile.
            withContext(Dispatchers.Main) { followGenerated(subtitleId) }
            var shownChunks: Set<Int> = emptySet()
            var lastPartial: File? = null
            var latest: PartialSubtitle? = null
            val showLock = Mutex()

            /**
             * Puts the subtitles recognised so far in front of the player while the rest is still being made, as long
             * as the viewer has the generated subtitle selected, so a track picked meanwhile is never taken away.
             */
            suspend fun showLatestIfNeeded() {
                val p = latest ?: return
                if (currentVideo?.id != video.id) return
                showLock.withLock {
                    if (!isFollowing(subtitleId)) return
                    val position = subtitleController.currentPositionMs()
                    val onScreen = subtitleController.activeExternalTrackId.value == liveTrackId
                    if (!onScreen || PartialSubtitleScheduler.shouldShow(p.doneChunks, shownChunks, position, p.chunkLengthMs)) {
                        try {
                            val file = File(partialDir, "${mediaKey}_${subtitleId}_${p.chunksDone}.srt")
                            file.writeText(p.srt, Charsets.UTF_8)
                            subtitleController.attachExternalSubtitle(
                                videoId = video.id,
                                file = file,
                                language = p.languageCode,
                                label = "$label (in progress)",
                                subtitleId = subtitleId
                            )
                            if (lastPartial != file) lastPartial?.delete()
                            lastPartial = file
                            _uiState.update {
                                if (it.selectedSubtitleId == subtitleId) it.copy(selectedSubtitleName = "$label (in progress)") else it
                            }
                            shownChunks = p.doneChunks
                            shownPartials++
                            Log.i(TAG, "Showing ${p.doneChunks.size} ready parts at ${position}ms")
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w(TAG, "Could not show the partial subtitles", e)
                        }
                    }
                }
            }

            showLiveSubtitles = { showLatestIfNeeded() }

            // The viewer may seek while the next part is still being recognised: look again every few seconds.
            val ticker = launch {
                while (isActive) {
                    delay(4_000)
                    showLatestIfNeeded()
                }
            }

            readyLine = ""
            _uiState.update { it.copy(isGenerating = true, generationStatus = "Reading the audio…") }
            val engines = ArrayList<Closeable>()
            Log.i(TAG, "Generating subtitles: audioTrack=$ordinal target=$target video=${video.id} resumedParts=${resume?.doneChunks?.size ?: 0}")
            try {
                val cutter = FfmpegChunkProvider(app, video.uri, ordinal, workDir)
                val duration = video.durationMs.takeIf { it > 0L } ?: cutter.durationMs()
                val startAt = subtitleController.currentPositionMs()
                Log.i(TAG, "Audio ready, duration=${duration}ms, startAt=${startAt}ms, engine=${if (offline) model.name else "Groq"}")

                val audio = object : AudioChunkProvider {
                    override suspend fun extract(startMs: Long, lengthMs: Long): File? =
                        withStage("reading the audio") { cutter.extract(startMs, lengthMs) }
                }

                val service = if (offline) buildOfflineService(model, target, engines) else buildGenerationService(groqKey)
                val generated = service.generate(
                    audio = audio,
                    mediaDurationMs = duration,
                    targetLanguageCode = target,
                    startFromMs = startAt,
                    resume = resume,
                    onProgress = { done, total ->
                        Log.i(TAG, "Recognising part ${done + 1} of ${total ?: "?"}")
                        currentPart = progressText(done, total)
                        _uiState.update { it.copy(generationStatus = currentPart) }
                    },
                    onChunkStats = { index, extractMs, recogniseMs ->
                        // Tells a slow FFmpeg cut (grows with the position in the file) from a slow or limited speech service.
                        Log.i(TAG, "Part ${index + 1}: cut audio ${extractMs}ms, recognised ${recogniseMs}ms")
                    },
                    onChunkDone = { chunk ->
                        try {
                            GenerationCheckpointStore.append(checkpointFile, chunk)
                        } catch (e: Exception) {
                            Log.w(TAG, "Could not save the progress", e)
                        }
                    },
                    onPartial = { p ->
                        Log.i(TAG, "Part ${p.chunksDone} done, subtitles cover ${p.coveredUntilMs}ms")
                        latest = p
                        // On the phone a part can take longer than it plays: say which part of the video has lines.
                        if (offline) readyLine = readyText(p, startAt, subtitleController.currentPositionMs())
                        _uiState.update {
                            it.copy(generationStatus = "Recognised ${p.chunksDone} of ${p.chunksTotal ?: "?"} parts$readyLine")
                        }
                        // Subtitles appear on the video as soon as the first part is ready, not after the whole run.
                        showLatestIfNeeded()
                    }
                )
                ticker.cancel()
                Log.i(TAG, "Done: ${generated.cueCount} cues, language=${generated.languageCode}, untranslated=${generated.untranslatedLines}")

                subtitleCache.saveSubtitle(
                    mediaKey,
                    CachedSubtitle(
                        subtitleId = subtitleId,
                        language = generated.languageCode,
                        format = "SRT",
                        releaseName = label,
                        localPath = "",
                        source = SubtitleSource.LOCAL
                    ),
                    generated.srt
                )

                val note = when {
                    generated.untranslatedLines > 0 -> "Done. ${generated.untranslatedLines} lines could not be translated and stay in the spoken language."
                    generated.translated -> "Done. Translated to ${WhisperLanguages.displayName(target)}."
                    else -> "Done. ${generated.cueCount} lines."
                }
                val following = isFollowing(subtitleId) && currentVideo?.id == video.id
                showLiveSubtitles = null
                _uiState.update { it.copy(liveSubtitleId = null) }
                if (following) {
                    // The live (in progress) subtitle is on screen: swap in the finished one so every part is covered.
                    val entry = subtitleCache.getCachedSubtitles(mediaKey).first { it.subtitleId == subtitleId }
                    _uiState.update { it.copy(isGenerating = false, generationStatus = note) }
                    showGenerated(video, mediaKey, entry, label)
                } else {
                    _uiState.update { it.copy(isGenerating = false, generationStatus = "$note Select \"$label\" under Embedded Tracks.") }
                    refreshCachedList(mediaKey)
                    _events.emit(SubtitleUiEvent.ShowToast("Auto subtitles ready. Select them under Embedded Tracks."))
                }
                partialDir.deleteRecursively()
            } catch (e: CancellationException) {
                Log.i(TAG, "Generation cancelled")
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        generationStatus = when {
                            currentVideo?.id != video.id -> null
                            shownPartials > 0 -> "Stopped. Subtitles made so far stay on screen; Generate continues from there."
                            else -> "Stopped. Generate continues from where it left off."
                        }
                    )
                }
                if (shownPartials == 0) viewModelScope.launch { leaveGenerated(subtitleId) }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Generating subtitles failed", e)
                if (shownPartials == 0) withContext(Dispatchers.Main) { leaveGenerated(subtitleId) }
                val message = generationMessage(e)
                _uiState.update { it.copy(isGenerating = false, generationStatus = message) }
                _events.emit(SubtitleUiEvent.Error(message))
            } finally {
                ticker.cancel()
                engines.forEach { it.close() }
                workDir.deleteRecursively()
            }
        }
    }

    /**
     * Switches to the subtitles stored in the video file. The generated subtitle is taken off the player (it stays saved),
     * a running generation stops, and [embeddedTrackGroupIndex] (the first embedded track, normally) is selected.
     * Null means the video has none, so no subtitle is shown.
     */
    fun useVideoSubtitles(embeddedTrackGroupIndex: Int?) {
        stopGeneration()
        setGenerateEnabled(false)
        enableSubtitles()
        val video = currentVideo
        viewModelScope.launch {
            if (video != null) subtitleController.removeExternalSubtitle(video.id)
            if (embeddedTrackGroupIndex != null) {
                selectEmbeddedTrack(embeddedTrackGroupIndex)
            } else {
                _uiState.update { it.copy(selectedSubtitleId = null, selectedSubtitleType = SelectedSubtitleType.NONE, selectedSubtitleName = null) }
            }
        }
    }

    /** Opens the auto-generate options. Nothing is put on screen: a generated subtitle is picked from the track list. */
    fun useAutoGenerate() {
        setGenerateEnabled(true)
    }

    /**
     * Puts a saved subtitle of this video on the player. Every saved subtitle is listed with the embedded tracks (downloaded
     * from the internet, picked from a file, auto-generated or translated), and this is what tapping one does.
     */
    fun selectCachedSubtitle(subtitleId: String) {
        val video = currentVideo ?: return
        enableSubtitles()
        viewModelScope.launch(Dispatchers.IO) {
            val mediaKey = currentMediaKey.ifBlank { MediaKey.of(video) }
            val saved = subtitleCache.getCachedSubtitles(mediaKey).firstOrNull { it.subtitleId == subtitleId }
            if (saved == null || !File(saved.localPath).exists()) {
                // The file is gone (cache cleaned): drop the stale entry from the list instead of leaving a dead button.
                refreshCachedList(mediaKey)
                _events.emit(SubtitleUiEvent.Error("That subtitle is no longer saved."))
                return@launch
            }
            showGenerated(video, mediaKey, saved, savedLabel(saved))
        }
    }

    private suspend fun refreshCachedList(mediaKey: String) {
        val list = subtitleCache.getCachedSubtitles(mediaKey)
        withContext(Dispatchers.Main) { _uiState.update { it.copy(cachedSubtitles = list) } }
    }

    private var translationJob: Job? = null

    fun stopTranslation() {
        translationJob?.cancel()
    }

    /**
     * Translates a saved subtitle of this video (downloaded, imported, generated or an earlier translation) into
     * [targetLanguageCode]. Every line keeps its start and end time, so the translation stays in step. The result is
     * saved like any other subtitle and listed with the embedded tracks; nothing is shown until the viewer picks it.
     */
    fun translateSubtitle(sourceSubtitleId: String, targetLanguageCode: String) {
        val video = currentVideo ?: return
        if (_uiState.value.isTranslating) return

        fun fail(message: String) {
            _uiState.update { it.copy(isTranslating = false, translationStatus = message) }
            viewModelScope.launch { _events.emit(SubtitleUiEvent.Error(message)) }
        }
        val groqKey = groqKeys.get()
        if (groqKey.isEmpty()) { fail("Add your Groq API key to translate subtitles."); return }

        translationJob = viewModelScope.launch(Dispatchers.IO) {
            val mediaKey = currentMediaKey.ifBlank { MediaKey.of(video) }
            val source = subtitleCache.getCachedSubtitles(mediaKey).firstOrNull { it.subtitleId == sourceSubtitleId }
            if (source == null || !File(source.localPath).exists()) { fail("That subtitle is no longer saved."); return@launch }

            val targetName = WhisperLanguages.displayName(targetLanguageCode)
            val newId = SubtitleSourcePrefs.translatedId(sourceSubtitleId, targetLanguageCode)
            val label = "${(source.releaseName ?: "Subtitle").substringBefore(" \u2192 ")} \u2192 $targetName"
            if (subtitleCache.getCachedSubtitles(mediaKey).any { it.subtitleId == newId && File(it.localPath).exists() }) {
                refreshCachedList(mediaKey)
                _uiState.update { it.copy(translationStatus = "Already translated. Select \"$label\" under Embedded Tracks.") }
                return@launch
            }
            if (!NetworkUtils.isOnline(getApplication<Application>())) {
                fail("No internet connection, so the subtitles could not be translated.")
                return@launch
            }

            _uiState.update { it.copy(isTranslating = true, translationStatus = "Reading the subtitle\u2026") }
            val checkpointFile = translationCheckpointFile(mediaKey, newId)
            try {
                val cues = SubtitleCueParser.parse(File(source.localPath).readText(Charsets.UTF_8))
                if (cues.isEmpty()) { fail("This subtitle has no lines that can be translated."); return@launch }
                val translator = groqTranslator(groqKey) { leftMs ->
                    // Free plans cap tokens per minute: past that the service asks to wait. Show it and carry on after.
                    _uiState.update {
                        it.copy(
                            translationStatus = if (leftMs > 0L) "Translation service limit reached. Continuing in ${clock(leftMs)}."
                            else "Translating to $targetName\u2026"
                        )
                    }
                }
                val sourceLanguage = source.language.takeIf { it.isNotBlank() && !it.equals("und", true) }
                val signature = TranslationCheckpointStore.signature(cues)
                val resume = TranslationCheckpointStore.load(checkpointFile, signature)
                if (resume.isNotEmpty()) {
                    Log.i(TAG, "Translating: continuing, ${resume.size} of ${cues.size} lines were already done")
                    _uiState.update { it.copy(translationStatus = "Continuing where it stopped: ${resume.size} of ${cues.size} lines are done.") }
                }
                val result = SubtitleTranslator(translator).translate(
                    cues = cues,
                    fromLanguageName = sourceLanguage?.let { WhisperLanguages.displayName(it) },
                    toLanguageName = targetName,
                    toLanguageCode = targetLanguageCode,
                    resume = resume,
                    onBatchDone = { lines ->
                        try {
                            TranslationCheckpointStore.append(checkpointFile, signature, lines)
                        } catch (e: Exception) {
                            Log.w(TAG, "Could not save the translation progress", e)
                        }
                    },
                    onProgress = { done, total ->
                        // Several parts are translated at once, so this counts the parts that are finished.
                        _uiState.update { it.copy(translationStatus = "Translating to $targetName: ${minOf(done, total)} of $total parts done") }
                    }
                )
                subtitleCache.saveSubtitle(
                    mediaKey,
                    CachedSubtitle(
                        subtitleId = newId,
                        language = targetLanguageCode,
                        format = "SRT",
                        releaseName = label,
                        localPath = "",
                        source = SubtitleSource.LOCAL
                    ),
                    SrtWriter.toSrt(result.cues)
                )
                // Finished: nothing is left to continue.
                TranslationCheckpointStore.clear(checkpointFile)
                val note = if (result.untranslated > 0) "Done. ${result.untranslated} lines could not be translated and stay as they were." else "Done."
                _uiState.update { it.copy(isTranslating = false, translationStatus = "$note Select \"$label\" under Embedded Tracks.") }
                refreshCachedList(mediaKey)
                _events.emit(SubtitleUiEvent.ShowToast("Translated subtitles ready. Select them under Embedded Tracks."))
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isTranslating = false, translationStatus = "Stopped. Translate continues from where it left off.") }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Translating subtitles failed", e)
                fail(translationMessage(e))
            }
        }
    }

    /** Whisper and ML Kit on the phone; [engines] collects what has to be closed after the run. */
    private fun buildOfflineService(model: WhisperModel, target: String?, engines: MutableList<Closeable>): GenerationService {
        val app = getApplication<Application>()
        val transcriber = LocalWhisperTranscriber(WhisperModelStore.file(app, model), WhisperModelStore.vadModel(app))
        engines.add(transcriber)
        val staged = object : SpeechTranscriber {
            override suspend fun transcribe(audio: File, languageCode: String?): WhisperTranscript =
                withStage("recognising", { transcriber.progress() }) { transcriber.transcribe(audio, languageCode) }
        }
        val translator = target?.let { MlKitTextTranslator(app, it) }?.also { engines.add(it) }
        return GenerationService(staged, translator, OFFLINE_CHUNK_MS)
    }

    private fun buildGenerationService(groqKey: String): GenerationService {
        // Each model is a provider. One that hits its free-plan limit is set aside and the next takes over at once.
        val providers = SpeechProviderConfig.parse(groqKey, GroqConfig.SPEECH_ENDPOINT, GroqConfig.SPEECH_MODELS)
        val transcriber = FailoverSpeechTranscriber(
            providers = providers.map { config ->
                val online = OpenAiSpeechTranscriber(config.endpoint, config.apiKey, config.model, failOnRateLimit = true)
                object : SpeechTranscriber {
                    override suspend fun transcribe(audio: File, languageCode: String?): WhisperTranscript =
                        withStage("uploading and recognising") { online.transcribe(audio, languageCode) }
                }
            },
            onSwitch = { from, to ->
                Log.w(TAG, "Speech provider ${from + 1} is limited or unusable, continuing with provider ${to + 1} of ${providers.size} (${providers[to].model})")
            },
            onRateLimited = { leftMs, totalMs ->
                // Every provider is limited: the free plans cap the audio seconds per hour, so wait for the soonest one.
                if (leftMs == totalMs) Log.w(TAG, "All speech providers are at their limit, waiting ${totalMs / 1000}s before the next part")
                _uiState.update {
                    it.copy(
                        generationStatus = if (leftMs > 0L) "Speech service limit reached. Continuing in ${clock(leftMs)}."
                        else "Recognising speech…"
                    )
                }
            }
        )
        val translator = groqTranslator(groqKey) { leftMs ->
            if (leftMs > 0L) _uiState.update { it.copy(generationStatus = "Translation limit reached. Continuing in ${clock(leftMs)}.") }
        }
        return GenerationService(transcriber, translator, GroqConfig.CHUNK_MS)
    }

    private fun groqTranslator(groqKey: String, onWait: (leftMs: Long) -> Unit) = FailoverTextTranslator(
        GroqConfig.CHAT_MODELS.mapIndexed { i, model ->
            val onRateLimited = { leftMs: Long, _: Long -> onWait(leftMs) }
            if (i == GroqConfig.CHAT_MODELS.lastIndex) {
                ChatCompletionsTranslator(GroqConfig.CHAT_ENDPOINT, groqKey, model, onRateLimited)
            } else {
                ChatCompletionsTranslator(GroqConfig.CHAT_ENDPOINT, groqKey, model, onRateLimited, GroqConfig.SWITCH_AFTER_WAIT_MS)
            }
        }
    )

    /** "Recognising speech: part 3 of 132", shown above the step that is running. */
    @Volatile
    private var currentPart = ""

    /** Shows which step of the part is running and for how long, so a slow step can be told from a stuck one. */
    private suspend fun <T> withStage(stage: String, percent: () -> Int = { 0 }, block: suspend () -> T): T = coroutineScope {
        val started = System.currentTimeMillis()
        Log.i(TAG, "$currentPart: $stage")
        val clockJob = launch {
            var seconds = 0
            while (isActive) {
                // Leaves a trace in logcat while a step is slow, so the log shows where a run is waiting.
                if (seconds > 0 && seconds % 15 == 0) Log.i(TAG, "$currentPart: still $stage after ${seconds}s (${percent()}%)")
                seconds++
                val done = percent().takeIf { it > 0 }?.let { " $it%" }.orEmpty()
                val time = clock(System.currentTimeMillis() - started)
                // The bigger offline models can need minutes for one part on a phone: say so instead of looking stuck.
                val slow = seconds > SLOW_PART_SECONDS && _uiState.value.run { generateOffline && offlineModel != WhisperModel.BASE }
                val hint = if (slow) "\nThis model is slow on this phone. Tap Stop and use Flash or Online." else ""
                _uiState.update { it.copy(generationStatus = "$currentPart\n$stage$done · $time$readyLine$hint") }
                delay(1_000)
            }
        }
        try {
            block()
        } finally {
            clockJob.cancel()
        }
    }

    /** Which stretch of the video has lines, from where this run started. Empty until that first part is ready. */
    @Volatile
    private var readyLine = ""

    private fun readyText(p: PartialSubtitle, startAtMs: Long, positionMs: Long): String {
        if (p.chunkLengthMs <= 0L) return ""
        val first = (startAtMs / p.chunkLengthMs).toInt()
        var next = first
        while (next in p.doneChunks) next++
        if (next == first) return ""
        val until = next * p.chunkLengthMs
        val behind = if (positionMs >= until) "\nThe video is ahead of this. Pause to let it catch up, or seek back." else ""
        return "\nSubtitles ready ${clock(first * p.chunkLengthMs)} – ${clock(until)}$behind"
    }

    private fun progressText(done: Int, total: Int?): String {
        val part = done + 1
        return if (total != null && total > 0) "Recognising speech: part ${minOf(part, total)} of $total" else "Recognising speech: part $part"
    }

    /** The same kinds of failure as [generationMessage], worded for translating a saved subtitle. */
    private fun translationMessage(e: Throwable): String {
        val kind = (e as? GenerationException)?.kind
        val detail = e.message?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
        return when (kind) {
            GenerationException.Kind.RATE_LIMITED ->
                "The translation service's limit was reached$detail. What was translated is saved: tap Translate again to continue from where it stopped."
            GenerationException.Kind.AUTH -> "Groq rejected your API key. Change it under Auto-generate > Online model."
            GenerationException.Kind.NETWORK -> "No internet connection. What was translated is saved: tap Translate again to continue from where it stopped."
            GenerationException.Kind.NOT_CONFIGURED -> "Add your Groq API key to translate subtitles."
            else -> "Translating failed: ${e.message?.take(160) ?: "try again"}. What was translated is saved: tap Translate again to continue."
        }
    }

    private fun generationMessage(e: Throwable): String {
        val kind = (e as? GenerationException)?.kind
        return when (kind) {
            GenerationException.Kind.NOT_CONFIGURED ->
                if (_uiState.value.generateOffline) e.message.orEmpty() else "Add your Groq API key to translate subtitles."
            GenerationException.Kind.AUTH -> "Groq rejected your API key. Change it under Auto-generate > Online model."
            GenerationException.Kind.RATE_LIMITED -> "The speech service's limit was reached" +
                (e.message?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: "") + ". What was recognised is saved: tap Generate later to continue."
            GenerationException.Kind.NETWORK -> "No internet connection, so subtitles could not be generated."
            GenerationException.Kind.NO_AUDIO -> "This video has no audio track to read."
            GenerationException.Kind.NO_SPEECH -> "No speech was found in this audio track."
            GenerationException.Kind.UNSUPPORTED_SOURCE -> "Could not read the audio of this video. ${e.message.orEmpty()}".trim()
            // The service's own words ("model not found", "HTTP 400" …) are what tells the viewer what to fix.
            else -> "Generating subtitles failed: ${e.message?.take(160) ?: "try again"}"
        }
    }

    /** 75 000 ms -> "1:15", 4 000 000 ms -> "1:06:40". */
    private fun clock(ms: Long): String {
        val total = (ms / 1000).coerceAtLeast(0)
        val h = total / 3600
        val m = (total / 60) % 60
        val sec = total % 60
        return if (h > 0) String.format(java.util.Locale.ROOT, "%d:%02d:%02d", h, m, sec)
        else String.format(java.util.Locale.ROOT, "%d:%02d", m, sec)
    }

    /** Attaches a generated subtitle to the player and lists it with the others for this video. */
    private suspend fun showGenerated(video: Video, mediaKey: String, entry: CachedSubtitle, label: String) {
        if (currentVideo?.id != video.id) return
        subtitleController.attachExternalSubtitle(
            videoId = video.id,
            file = File(entry.localPath),
            language = entry.language,
            label = label,
            subtitleId = entry.subtitleId
        )
        rememberChoice(entry.subtitleId)
        val list = subtitleCache.getCachedSubtitles(mediaKey)
        withContext(Dispatchers.Main) {
            _uiState.update {
                it.copy(
                    cachedSubtitles = list,
                    selectedSubtitleId = entry.subtitleId,
                    selectedSubtitleType = SelectedSubtitleType.EXTERNAL,
                    selectedSubtitleName = label
                )
            }
            _events.emit(SubtitleUiEvent.DownloadSuccess(label))
        }
    }

    private companion object {
        /** How many matching files next to a video are tried before giving up (an unreadable one moves on to the next). */
        const val MAX_SIBLING_ATTEMPTS = 3

        const val TAG = "SubtitleGen"
        const val KEY_AUTO_DOWNLOAD = "video_subtitle_auto_download"
        const val KEY_GENERATE = SubtitleSourcePrefs.KEY_GENERATE
        const val KEY_GENERATE_TRANSLATE_TO = "video_subtitle_generate_translate_to"
        const val KEY_GENERATE_OFFLINE = "video_subtitle_generate_offline"
        const val KEY_GENERATE_MODEL = "video_subtitle_generate_model"
        const val OFFLINE_CHUNK_MS = 30_000L
        const val SLOW_PART_SECONDS = 60
    }
}

class SubtitleViewModelFactory(
    private val application: Application,
    private val repository: SubtitleRepository,
    private val authManager: SubtitleAuthManager,
    private val subtitleController: SubtitlePlayerController,
    private val credentialsStore: SubtitleCredentialsStore
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return SubtitleViewModel(application, repository, authManager, subtitleController, credentialsStore) as T
    }
}

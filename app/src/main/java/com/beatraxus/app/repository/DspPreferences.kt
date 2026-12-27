package com.beatraxus.app.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.beatraxus.app.model.StemQuality
import com.beatraxus.app.model.*
import kotlinx.coroutines.flow.*
import org.json.JSONArray
import org.json.JSONObject

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "dsp_settings")

class DspPreferences(private val context: Context) {

    private val dataStore = context.dataStore

    /** For the full data backup. */
    val rawStore get() = dataStore
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager

    private val _deviceIdFlow = MutableStateFlow(getCurrentDeviceId())
    val deviceIdFlow: Flow<String> = _deviceIdFlow.asStateFlow()

    init {
        audioManager.registerAudioDeviceCallback(object : android.media.AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out android.media.AudioDeviceInfo>?) {
                _deviceIdFlow.value = getCurrentDeviceId()
            }
            override fun onAudioDevicesRemoved(removedDevices: Array<out android.media.AudioDeviceInfo>?) {
                _deviceIdFlow.value = getCurrentDeviceId()
            }
        }, null)
    }

    /** The output the audio goes to right now (wired > USB > Bluetooth > HDMI > speaker), or null when none. */
    fun currentOutputDevice(): android.media.AudioDeviceInfo? {
        val devices = audioManager.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS)
        return devices.filter { it.isSink }.minByOrNull { dev ->
            when (dev.type) {
                android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES, android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET -> 0
                android.media.AudioDeviceInfo.TYPE_USB_DEVICE, android.media.AudioDeviceInfo.TYPE_USB_HEADSET -> 1
                android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> 2
                android.media.AudioDeviceInfo.TYPE_HDMI -> 3
                android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> 9
                else -> 10
            }
        }
    }

    fun getCurrentDeviceId(): String {
        val best = currentOutputDevice()
        return best?.let { "${it.productName}_${it.type}" } ?: "default"
    }

    /** Name of the route itself: "This Device" for the speaker, otherwise what Android calls the output (DAC, headset...). */
    fun getCurrentRouteName(): String {
        val best = currentOutputDevice()
        return when (best?.type) {
            null, android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "This Device"
            else -> best.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Connected Device"
        }
    }

    /** True when the user can tell the app what is plugged into the current output (not the speaker / HDMI). */
    fun currentOutputAcceptsTransducer(): Boolean = when (currentOutputDevice()?.type) {
        null, android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, android.media.AudioDeviceInfo.TYPE_HDMI -> false
        else -> true
    }

    // ---- IEM / headphone paired with an output (Android cannot see what is plugged into a DAC) -------------
    private val transducers = DeviceTransducerStore.getInstance(context)

    /** deviceId -> paired IEM / headphone name. Emits whenever the user pairs, changes or clears one. */
    val transducerPairings: StateFlow<Map<String, String>> get() = transducers.pairings

    /** The IEM / headphone paired with the current output, or "" when none (or the output can't have one). */
    fun getPairedTransducer(): String =
        if (currentOutputAcceptsTransducer()) transducers.get(getCurrentDeviceId()).orEmpty() else ""

    /** Pairs [name] with [deviceId]; null or blank clears the pairing. */
    fun setPairedTransducer(deviceId: String, name: String?) = transducers.set(deviceId, name)

    /** Full name of the current output, for example "FiiO KA3 -> Moondrop Aria" or just "FiiO KA3". */
    fun getCurrentDeviceLabel(): String = OutputDeviceLabels.compose(getCurrentRouteName(), getPairedTransducer())

    val dspConfig: Flow<DspConfig> = combine(dataStore.data, deviceIdFlow) { preferences, deviceId ->
        mapPreferencesToConfig(preferences, deviceId)
    }

    fun dspConfigForDevice(deviceId: String): Flow<DspConfig> = dataStore.data.map { preferences ->
        mapPreferencesToConfig(preferences, deviceId)
    }

    private fun mapPreferencesToConfig(preferences: Preferences, deviceId: String? = null): DspConfig {
        fun <T> pref(key: Preferences.Key<T>, def: T): T {
            if (deviceId != null) {
                @Suppress("UNCHECKED_CAST")
                val k = when (def) {
                    is String -> stringPreferencesKey("dev_${deviceId}_${key.name}")
                    is Boolean -> booleanPreferencesKey("dev_${deviceId}_${key.name}")
                    is Float -> floatPreferencesKey("dev_${deviceId}_${key.name}")
                    is Int -> intPreferencesKey("dev_${deviceId}_${key.name}")
                    is Long -> longPreferencesKey("dev_${deviceId}_${key.name}")
                    is Double -> doublePreferencesKey("dev_${deviceId}_${key.name}")
                    else -> null
                } as? Preferences.Key<T>
                if (k != null) return preferences[k] ?: preferences[key] ?: def
            }
            return preferences[key] ?: def
        }

        fun <T> prefNullable(key: Preferences.Key<T>, def: T? = null): T? {
            if (deviceId != null) {
                // For nullable keys, we mostly have Strings (like EQ_BANDS)
                val k = stringPreferencesKey("dev_${deviceId}_${key.name}")
                @Suppress("UNCHECKED_CAST")
                return (preferences[k] as? T) ?: preferences[key] ?: def
            }
            return preferences[key] ?: def
        }

        return DspConfig(
            outputMode = OutputMode.fromName(prefNullable(OUTPUT_MODE)),
            usbExclusiveEnabled = pref(USB_EXCLUSIVE_ENABLED, false),
            bitPerfectEnabled = pref(BIT_PERFECT_ENABLED, false),
            monoEnabled = pref(MONO_ENABLED, false),
            bitPerfectUnbypassEq = pref(BIT_PERFECT_UNBYPASS_EQ, false),
            bitPerfectUnbypassResample = pref(BIT_PERFECT_UNBYPASS_RESAMPLE, false),
            bitPerfectUnbypassSoxr = pref(BIT_PERFECT_UNBYPASS_SOXR, false),
            bitPerfectUnbypassReverb = pref(BIT_PERFECT_UNBYPASS_REVERB, false),
            bitPerfectUnbypass3DStage = pref(BIT_PERFECT_UNBYPASS_3D_STAGE, false),
            bitPerfectUnbypassDithering = pref(BIT_PERFECT_UNBYPASS_DITHERING, false),
            bitPerfectUnbypassFloat64 = pref(BIT_PERFECT_UNBYPASS_FLOAT64, false),
            bitPerfectUnbypassLimiter = pref(BIT_PERFECT_UNBYPASS_LIMITER, false),
            mmapRequestedBufferSizeFrames = pref(MMAP_BUFFER_FRAMES, 96),
            highQualityResampler = pref(HIGH_QUALITY_RESAMPLER, false),
            soxrQuality = runCatching {
                SoxrQuality.valueOf(prefNullable(SOXR_QUALITY) ?: SoxrQuality.HIGH.name)
            }.getOrDefault(SoxrQuality.HIGH),
            soxrPhase = runCatching {
                SoxrPhase.valueOf(prefNullable(SOXR_PHASE) ?: SoxrPhase.LINEAR.name)
            }.getOrDefault(SoxrPhase.LINEAR),
            float64Enabled = pref(FLOAT64_ENABLED, false),
            resamplerMode = ResamplerMode.valueOf(prefNullable(RESAMPLER_MODE) ?: ResamplerMode.AUTO.name),
            resamplerCutoffRatio = pref(RESAMPLER_CUTOFF, 0.97f),
            sampleFormat = SampleFormat.valueOf(prefNullable(SAMPLE_FORMAT) ?: SampleFormat.AUTO.name),
            preampEnabled = pref(PREAMP_ENABLED, false),
            preampDb = pref(PREAMP_DB, 0f),
            eqEnabled = pref(EQ_ENABLED, false),
            aiEqEnabled = pref(AI_EQ_ENABLED, false),
            aiEqDeviceStrength = pref(AI_EQ_DEVICE_STRENGTH, 100),
            aiEqTasteBass = pref(AI_EQ_TASTE_BASS, 0),
            aiEqTastePresence = pref(AI_EQ_TASTE_PRESENCE, 0),
            aiEqTasteAir = pref(AI_EQ_TASTE_AIR, 0),
            eqBands = deserializeBands(prefNullable(EQ_BANDS)),
            eqMasterGainDb = pref(EQ_MASTER_GAIN, 0f),
            eqPhaseMode = runCatching {
                EqPhaseMode.valueOf(prefNullable(EQ_PHASE_MODE) ?: EqPhaseMode.MINIMUM_PHASE.name)
            }.getOrDefault(EqPhaseMode.MINIMUM_PHASE),
            autoEqEnabled = pref(AUTO_EQ_ENABLED, false),
            autoEqProfile = deserializeAutoEqProfile(prefNullable(AUTO_EQ_PROFILE)),
            bassEnabled = pref(BASS_ENABLED, false),
            bassDb = pref(BASS_DB, 0f),
            trebleEnabled = pref(TREBLE_ENABLED, false),
            trebleDb = pref(TREBLE_DB, 0f),
            airEnabled = pref(AIR_ENABLED, false),
            airDb = pref(AIR_DB, 0f),
            balanceEnabled = pref(BALANCE_ENABLED, false),
            balance = pref(BALANCE, 0f),
            stereoExpansionEnabled = pref(STEREO_EXP_ENABLED, false),
            stereoWidth = pref(STEREO_WIDTH, 1f),
            crossfeedEnabled = pref(CROSSFEED_ENABLED, false),
            crossfeedLevel = pref(CROSSFEED_LEVEL, 0.4f),
            spatialAudioEnabled = pref(SPATIAL_AUDIO_ENABLED, false),
            soundStageEnabled = pref(SOUND_STAGE_ENABLED, false),
            spatialTouchEnabled = pref(SPATIAL_TOUCH_ENABLED, false),
            spatialAudioIntensity = pref(SPATIAL_AUDIO_INTENSITY, 0.6f),
            soundStageSelectedNode = pref(SOUND_STAGE_SELECTED_NODE, "Vocals"),
            soundStageNodePositions = deserializeNodePositions(prefNullable(SOUND_STAGE_NODE_POSITIONS)),
            soundStageWidth = pref(SOUND_STAGE_WIDTH, 1.0f),
            spatialStageWidth = pref(SPATIAL_STAGE_WIDTH, 1.0f),
            soundStageCenterLock = pref(SOUND_STAGE_CENTER_LOCK, 0f),
            hrtfMode = runCatching {
                HrtfMode.valueOf(prefNullable(HRTF_MODE) ?: HrtfMode.NATURAL_BALANCED.name)
            }.getOrDefault(HrtfMode.NATURAL_BALANCED),
            spatialUiMode = runCatching {
                SpatialUiMode.valueOf(prefNullable(SPATIAL_UI_MODE) ?: SpatialUiMode.MODERN.name)
            }.getOrDefault(SpatialUiMode.MODERN),
            audio3DStageEnabled = pref(AUDIO3D_STAGE_ENABLED, false),
            audio3DWidth = pref(AUDIO3D_WIDTH, 1.0f),
            audio3DDepth = pref(AUDIO3D_DEPTH, 1.0f),
            audio3DHeight = pref(AUDIO3D_HEIGHT, 0.0f),
            audio3DDistance = pref(AUDIO3D_DISTANCE, 1.0f),
            audio3DCenterFocus = pref(AUDIO3D_CENTER_FOCUS, 0.0f),
            audio3DRoomReflections = pref(AUDIO3D_ROOM_REFLECTIONS, 0.6f),
            audio3DSpeakerPositions = deserializeSpeakerPositions(prefNullable(AUDIO3D_SPEAKER_POSITIONS)),
            audio3DPresets = deserializeAudio3DPresets(prefNullable(AUDIO3D_PRESETS)),
            reverbEnabled = pref(REVERB_ENABLED, false),
            reverbAmount = pref(REVERB_AMOUNT, 0f),
            reverbPreset = pref(REVERB_PRESET, "FLAT"),
            reverbPredelayMs = pref(REVERB_PREDELAY, 0f),
            reverbWidth = pref(REVERB_WIDTH, 1.0f),
            reverbDamping = pref(REVERB_DAMPING, 0.5f),
            reverbRoomSize = pref(REVERB_ROOM_SIZE, 0.5f),
            reverbDecay = pref(REVERB_DECAY, 0.5f),
            reverbPredelayMix = pref(REVERB_PREDELAY_MIX, 0.62f),
            reverbCustomPresets = deserializeReverbPresets(prefNullable(REVERB_CUSTOM_PRESETS)),
            dcBlockerEnabled = pref(DC_BLOCKER_ENABLED, false),
            replayGainEnabled = pref(REPLAY_GAIN_ENABLED, false),
            replayGainOption = ReplayGainOption.valueOf(prefNullable(REPLAY_GAIN_OPTION) ?: ReplayGainOption.APPLY_GAIN.name),
            replayGainSource = ReplayGainSource.valueOf(prefNullable(REPLAY_GAIN_SOURCE) ?: ReplayGainSource.TRACK.name),
            replayGainPreamp = pref(REPLAY_GAIN_PREAMP, 0f),
            dvcEnabled = pref(DVC_ENABLED, true),
            dvcBluetoothEnabled = pref(DVC_BT_ENABLED, false),
            rmsDvcEnabled = pref(RMS_DVC_ENABLED, false),
            rmsLevelerEnabled = pref(RMS_LEVELER_ENABLED, false),
            dvcMode = DvcMode.valueOf(prefNullable(DVC_MODE) ?: DvcMode.DAC.name),
            dvcLevel = pref(DVC_LEVEL, 1f),
            compensateDvcVolumeEnabled = pref(COMPENSATE_DVC_VOLUME, false),
            dvcCompensationDb = pref(COMPENSATE_DVC_VOLUME_DB, 3.5f),
            ditherEnabled = pref(DITHER_ENABLED, false),
            ditherType = runCatching {
                DitherType.valueOf(prefNullable(DITHER_TYPE) ?: DitherType.SHAPED.name)
            }.getOrDefault(DitherType.SHAPED),
            limiterEnabled = pref(LIMITER_ENABLED, false) && !pref(SOFT_LIMITER_ENABLED, false),
            softLimiterEnabled = pref(SOFT_LIMITER_ENABLED, false),
            limiterThresholdDb = pref(LIMITER_THRESHOLD_DB, -1.0f),
            limiterAttackMs = pref(LIMITER_ATTACK_MS, 0.5f),
            limiterReleaseMs = pref(LIMITER_RELEASE_MS, 80f),
            limiterHardModeEnabled = pref(LIMITER_HARD_MODE_ENABLED, false),
            settingsLocked = pref(SETTINGS_LOCKED, false),
            playbackSpeed = pref(PLAYBACK_SPEED, 1.0f),
            preservePitch = pref(PRESERVE_PITCH, true),
            crossfadeDurationS = pref(CROSSFADE_DURATION, 0),
            headroomManagementEnabled = pref(HEADROOM_MANAGEMENT, true),
            noHeadroomGainEnabled = pref(NO_HEADROOM_GAIN, false),
            hardwareVolumeEnabled = pref(HARDWARE_VOLUME, false),
            headphoneSimulationEnabled = pref(HEADPHONE_SIM_ENABLED, false),
            headphoneSimulationProfile = deserializeAutoEqProfile(prefNullable(HEADPHONE_SIM_PROFILE)),
            customUsbDriverEnabled = pref(CUSTOM_USB_DRIVER, false),
            surroundEnabled = pref(SURROUND_ENABLED, false),
            surroundLayout = runCatching {
                SurroundLayout.valueOf(prefNullable(SURROUND_LAYOUT) ?: SurroundLayout.FIVE_ONE.name)
            }.getOrDefault(SurroundLayout.FIVE_ONE),
            surroundMode = runCatching {
                SurroundMode.valueOf(prefNullable(SURROUND_MODE) ?: SurroundMode.MOVIE.name)
            }.getOrDefault(SurroundMode.MOVIE),
            surroundChannelTrimsDb = deserializeSurroundTrims(prefNullable(SURROUND_TRIMS)) ?: DEFAULT_SURROUND_TRIMS_DB,
            surroundActivePreset = pref(SURROUND_ACTIVE_PRESET, "Default"),
            surroundCustomTrimsDb = deserializeSurroundTrims(prefNullable(SURROUND_CUSTOM_TRIMS)),
            surroundCustomMode = runCatching {
                SurroundMode.valueOf(prefNullable(SURROUND_CUSTOM_MODE) ?: SurroundMode.CUSTOM.name)
            }.getOrDefault(SurroundMode.CUSTOM),
            surroundMoveEnabled = pref(SURROUND_MOVE_ENABLED, false),
            surroundPositionAngleDeg = normalizeSurroundAngle(pref(SURROUND_POSITION_ANGLE, SURROUND_POSITION_DEFAULT_ANGLE_DEG)),
            surroundPositionDistance = sanitizeSurroundDistance(pref(SURROUND_POSITION_DISTANCE, SURROUND_POSITION_DEFAULT_DISTANCE)),
            surroundTuneEnabled = pref(SURROUND_TUNE_ENABLED, false),
            surroundTune = deserializeSurroundTuning(prefNullable(SURROUND_TUNE)),
            // Headphone surround was removed from the UI; a value saved earlier must not keep silently rendering.
            surroundHeadphoneMode = false,
            surroundSmartSteering = pref(SURROUND_SMART_STEERING, false),
            surroundSmartSteeringAmount = sanitizeSmartSteeringAmount(pref(SURROUND_SMART_AMOUNT, SURROUND_SMART_DEFAULT_AMOUNT)),
            surroundBassManagement = pref(SURROUND_BASS_MANAGEMENT, false),
            surroundCalibrationEnabled = pref(SURROUND_CALIBRATION_ENABLED, false),
            surroundSpeakerDistancesM = deserializeSurroundDistances(prefNullable(SURROUND_DISTANCES)) ?: DEFAULT_SURROUND_DISTANCES_M,
            surroundSlotPresets = deserializeSurroundSlots(prefNullable(SURROUND_SLOT_PRESETS)),
            audioUpscalerEnabled = pref(AUDIO_UPSCALER_ENABLED, false),
            audioUpscalerAmount = sanitizeUpscalerAmount(pref(AUDIO_UPSCALER_AMOUNT, AUDIO_UPSCALER_AMOUNT_DEFAULT)),
            audioUpscalerCutoffHz = sanitizeUpscalerCutoff(pref(AUDIO_UPSCALER_CUTOFF, AUDIO_UPSCALER_CUTOFF_DEFAULT_HZ)),
            stemMixerEnabled = pref(STEM_MIXER_ENABLED, false),
            stemGainsDb = deserializeStemGains(prefNullable(STEM_GAINS)),
            stemMuteMask = sanitizeStemMask(pref(STEM_MUTE_MASK, 0)),
            stemSoloMask = sanitizeStemMask(pref(STEM_SOLO_MASK, 0)),
            // New keys: missing (every install before Max) reads as Fast / not combined. The older stem keys keep
            // their names, so nobody loses a level, mute or solo; a 4-value gains string is widened by deserializeStemGains.
            stemQuality = StemQuality.fromStored(pref(STEM_QUALITY, StemQuality.FAST.name)),
            stemCombineOther = pref(STEM_COMBINE_OTHER, false),
            stemAutoSeparate = pref(STEM_AUTO_SEPARATE, false)
        )
    }

    suspend fun saveConfig(config: DspConfig, deviceId: String? = null) {
        dataStore.edit { preferences ->
            if (deviceId != null) {
                val knownDevices = (preferences[KNOWN_DEVICE_IDS] ?: emptySet()) + deviceId
                preferences[KNOWN_DEVICE_IDS] = knownDevices
            }
            fun <T> set(key: Preferences.Key<T>, value: Any?) {
                if (value == null) return
                val k = if (deviceId != null) {
                    @Suppress("UNCHECKED_CAST")
                    when (value) {
                        is String -> stringPreferencesKey("dev_${deviceId}_${key.name}")
                        is Boolean -> booleanPreferencesKey("dev_${deviceId}_${key.name}")
                        is Float -> floatPreferencesKey("dev_${deviceId}_${key.name}")
                        is Int -> intPreferencesKey("dev_${deviceId}_${key.name}")
                        is Long -> longPreferencesKey("dev_${deviceId}_${key.name}")
                        is Double -> doublePreferencesKey("dev_${deviceId}_${key.name}")
                        else -> null
                    } as? Preferences.Key<T>
                } else key
                
                if (k != null) {
                    @Suppress("UNCHECKED_CAST")
                    preferences[k] = value as T
                }
            }

            set(OUTPUT_MODE, config.outputMode.name)
            set(USB_EXCLUSIVE_ENABLED, config.usbExclusiveEnabled)
            set(BIT_PERFECT_ENABLED, config.bitPerfectEnabled)
            set(MONO_ENABLED, config.monoEnabled)
            set(BIT_PERFECT_UNBYPASS_EQ, config.bitPerfectUnbypassEq)
            set(BIT_PERFECT_UNBYPASS_RESAMPLE, config.bitPerfectUnbypassResample)
            set(BIT_PERFECT_UNBYPASS_SOXR, config.bitPerfectUnbypassSoxr)
            set(BIT_PERFECT_UNBYPASS_REVERB, config.bitPerfectUnbypassReverb)
            set(BIT_PERFECT_UNBYPASS_3D_STAGE, config.bitPerfectUnbypass3DStage)
            set(BIT_PERFECT_UNBYPASS_DITHERING, config.bitPerfectUnbypassDithering)
            set(BIT_PERFECT_UNBYPASS_FLOAT64, config.bitPerfectUnbypassFloat64)
            set(BIT_PERFECT_UNBYPASS_LIMITER, config.bitPerfectUnbypassLimiter)
            set(MMAP_BUFFER_FRAMES, config.mmapRequestedBufferSizeFrames)
            set(HIGH_QUALITY_RESAMPLER, config.highQualityResampler)
            set(SOXR_QUALITY, config.soxrQuality.name)
            set(SOXR_PHASE, config.soxrPhase.name)
            set(FLOAT64_ENABLED, config.float64Enabled)
            set(RESAMPLER_MODE, config.resamplerMode.name)
            set(RESAMPLER_CUTOFF, config.resamplerCutoffRatio)
            set(SAMPLE_FORMAT, config.sampleFormat.name)
            set(PREAMP_ENABLED, config.preampEnabled)
            set(PREAMP_DB, config.preampDb)
            set(EQ_ENABLED, config.eqEnabled)
            set(AI_EQ_ENABLED, config.aiEqEnabled)
            set(AI_EQ_DEVICE_STRENGTH, config.aiEqDeviceStrength)
            set(AI_EQ_TASTE_BASS, config.aiEqTasteBass)
            set(AI_EQ_TASTE_PRESENCE, config.aiEqTastePresence)
            set(AI_EQ_TASTE_AIR, config.aiEqTasteAir)
            set(EQ_BANDS, serializeBands(config.eqBands))
            set(EQ_MASTER_GAIN, config.eqMasterGainDb)
            set(EQ_PHASE_MODE, config.eqPhaseMode.name)
            set(AUTO_EQ_ENABLED, config.autoEqEnabled)
            set(AUTO_EQ_PROFILE, serializeAutoEqProfile(config.autoEqProfile))
            set(BASS_ENABLED, config.bassEnabled)
            set(BASS_DB, config.bassDb)
            set(TREBLE_ENABLED, config.trebleEnabled)
            set(TREBLE_DB, config.trebleDb)
            set(AIR_ENABLED, config.airEnabled)
            set(AIR_DB, config.airDb)
            set(BALANCE_ENABLED, config.balanceEnabled)
            set(BALANCE, config.balance)
            set(STEREO_EXP_ENABLED, config.stereoExpansionEnabled)
            set(STEREO_WIDTH, config.stereoWidth)
            set(CROSSFEED_ENABLED, config.crossfeedEnabled)
            set(CROSSFEED_LEVEL, config.crossfeedLevel)
            set(SPATIAL_AUDIO_ENABLED, config.spatialAudioEnabled)
            set(SOUND_STAGE_ENABLED, config.soundStageEnabled)
            set(SPATIAL_TOUCH_ENABLED, config.spatialTouchEnabled)
            set(SPATIAL_AUDIO_INTENSITY, config.spatialAudioIntensity)
            set(SOUND_STAGE_SELECTED_NODE, config.soundStageSelectedNode)
            set(SOUND_STAGE_NODE_POSITIONS, serializeNodePositions(config.soundStageNodePositions))
            set(SOUND_STAGE_WIDTH, config.soundStageWidth)
            set(SPATIAL_STAGE_WIDTH, config.spatialStageWidth)
            set(SOUND_STAGE_CENTER_LOCK, config.soundStageCenterLock)
            set(HRTF_MODE, config.hrtfMode.name)
            set(SPATIAL_UI_MODE, config.spatialUiMode.name)
            set(AUDIO3D_STAGE_ENABLED, config.audio3DStageEnabled)
            set(AUDIO3D_WIDTH, config.audio3DWidth)
            set(AUDIO3D_DEPTH, config.audio3DDepth)
            set(AUDIO3D_HEIGHT, config.audio3DHeight)
            set(AUDIO3D_DISTANCE, config.audio3DDistance)
            set(AUDIO3D_CENTER_FOCUS, config.audio3DCenterFocus)
            set(AUDIO3D_ROOM_REFLECTIONS, config.audio3DRoomReflections)
            set(AUDIO3D_SPEAKER_POSITIONS, serializeSpeakerPositions(config.audio3DSpeakerPositions))
            set(AUDIO3D_PRESETS, serializeAudio3DPresets(config.audio3DPresets))
            set(REVERB_ENABLED, config.reverbEnabled)
            set(REVERB_AMOUNT, config.reverbAmount)
            set(REVERB_PRESET, config.reverbPreset)
            set(REVERB_PREDELAY, config.reverbPredelayMs)
            set(REVERB_WIDTH, config.reverbWidth)
            set(REVERB_DAMPING, config.reverbDamping)
            set(REVERB_ROOM_SIZE, config.reverbRoomSize)
            set(REVERB_DECAY, config.reverbDecay)
            set(REVERB_PREDELAY_MIX, config.reverbPredelayMix)
            set(REVERB_CUSTOM_PRESETS, serializeReverbPresets(config.reverbCustomPresets))
            set(DC_BLOCKER_ENABLED, config.dcBlockerEnabled)
            set(REPLAY_GAIN_ENABLED, config.replayGainEnabled)
            set(REPLAY_GAIN_OPTION, config.replayGainOption.name)
            set(REPLAY_GAIN_SOURCE, config.replayGainSource.name)
            set(REPLAY_GAIN_PREAMP, config.replayGainPreamp)
            set(DVC_ENABLED, config.dvcEnabled)
            set(DVC_BT_ENABLED, config.dvcBluetoothEnabled)
            set(RMS_DVC_ENABLED, config.rmsDvcEnabled)
            set(RMS_LEVELER_ENABLED, config.rmsLevelerEnabled)
            set(DVC_MODE, config.dvcMode.name)
            set(DVC_LEVEL, config.dvcLevel)
            set(COMPENSATE_DVC_VOLUME, config.compensateDvcVolumeEnabled)
            set(COMPENSATE_DVC_VOLUME_DB, config.dvcCompensationDb)
            set(DITHER_ENABLED, config.ditherEnabled)
            set(DITHER_TYPE, config.ditherType.name)
            set(LIMITER_ENABLED, config.limiterEnabled)
            set(LIMITER_THRESHOLD_DB, config.limiterThresholdDb)
            set(LIMITER_ATTACK_MS, config.limiterAttackMs)
            set(LIMITER_RELEASE_MS, config.limiterReleaseMs)
            set(SOFT_LIMITER_ENABLED, config.softLimiterEnabled)
            set(LIMITER_HARD_MODE_ENABLED, config.limiterHardModeEnabled)
            set(SETTINGS_LOCKED, config.settingsLocked)
            set(PLAYBACK_SPEED, config.playbackSpeed)
            set(PRESERVE_PITCH, config.preservePitch)
            set(CROSSFADE_DURATION, config.crossfadeDurationS)
            set(HEADROOM_MANAGEMENT, config.headroomManagementEnabled)
            set(NO_HEADROOM_GAIN, config.noHeadroomGainEnabled)
            set(HARDWARE_VOLUME, config.hardwareVolumeEnabled)
            set(HEADPHONE_SIM_ENABLED, config.headphoneSimulationEnabled)
            set(HEADPHONE_SIM_PROFILE, serializeAutoEqProfile(config.headphoneSimulationProfile))
            set(CUSTOM_USB_DRIVER, config.customUsbDriverEnabled)
            set(SURROUND_ENABLED, config.surroundEnabled)
            set(SURROUND_LAYOUT, config.surroundLayout.name)
            set(SURROUND_MODE, config.surroundMode.name)
            set(SURROUND_TRIMS, serializeSurroundTrims(config.surroundChannelTrimsDb))
            set(SURROUND_ACTIVE_PRESET, config.surroundActivePreset)
            set(SURROUND_CUSTOM_TRIMS, serializeSurroundTrims(config.surroundCustomTrimsDb))
            set(SURROUND_CUSTOM_MODE, config.surroundCustomMode.name)
            set(SURROUND_MOVE_ENABLED, config.surroundMoveEnabled)
            set(SURROUND_POSITION_ANGLE, config.surroundPositionAngleDeg)
            set(SURROUND_POSITION_DISTANCE, config.surroundPositionDistance)
            set(SURROUND_TUNE_ENABLED, config.surroundTuneEnabled)
            set(SURROUND_TUNE, serializeSurroundTuning(config.surroundTune))
            set(SURROUND_HEADPHONE_MODE, config.surroundHeadphoneMode)
            set(SURROUND_SMART_STEERING, config.surroundSmartSteering)
            set(SURROUND_SMART_AMOUNT, config.surroundSmartSteeringAmount)
            set(SURROUND_BASS_MANAGEMENT, config.surroundBassManagement)
            set(SURROUND_CALIBRATION_ENABLED, config.surroundCalibrationEnabled)
            set(SURROUND_DISTANCES, serializeSurroundDistances(config.surroundSpeakerDistancesM))
            set(SURROUND_SLOT_PRESETS, serializeSurroundSlots(config.surroundSlotPresets))
            set(AUDIO_UPSCALER_ENABLED, config.audioUpscalerEnabled)
            set(AUDIO_UPSCALER_AMOUNT, config.audioUpscalerAmount)
            set(AUDIO_UPSCALER_CUTOFF, config.audioUpscalerCutoffHz)
            set(STEM_MIXER_ENABLED, config.stemMixerEnabled)
            set(STEM_GAINS, serializeStemGains(config.stemGainsDb))
            set(STEM_MUTE_MASK, sanitizeStemMask(config.stemMuteMask))
            set(STEM_SOLO_MASK, sanitizeStemMask(config.stemSoloMask))
            set(STEM_QUALITY, config.stemQuality.name)
            set(STEM_COMBINE_OTHER, config.stemCombineOther)
            set(STEM_AUTO_SEPARATE, config.stemAutoSeparate)
        }
    }

    suspend fun exportPreferences(): Map<String, Any> {
        return dataStore.data.first().asMap().mapKeys { it.key.name }.filterValues { it != null } as Map<String, Any>
    }

    suspend fun importPreferences(map: Map<String, Any>) {
        dataStore.edit { preferences ->
            map.forEach { (keyName, value) ->
                when (value) {
                    is String -> preferences[stringPreferencesKey(keyName)] = value
                    is Boolean -> preferences[booleanPreferencesKey(keyName)] = value
                    is Float -> preferences[floatPreferencesKey(keyName)] = value
                    is Int -> preferences[intPreferencesKey(keyName)] = value
                    is Long -> preferences[longPreferencesKey(keyName)] = value
                    is Double -> {
                        // Gson deserializes all numbers as Double. 
                        // We need to be careful. Most of our numbers are Float or Int.
                        if (keyName.contains("duration") || keyName.contains("frames") || keyName.contains("count")) {
                            preferences[intPreferencesKey(keyName)] = value.toInt()
                        } else {
                            preferences[floatPreferencesKey(keyName)] = value.toFloat()
                        }
                    }
                    is List<*> -> {
                        if (value.all { it is String }) {
                            @Suppress("UNCHECKED_CAST")
                            preferences[stringSetPreferencesKey(keyName)] = (value as List<String>).toSet()
                        }
                    }
                }
            }
        }
    }

    suspend fun clearDeviceOverrides(deviceId: String) {
        dataStore.edit { preferences ->
            val prefix = "dev_${deviceId}_"
            preferences.asMap().keys.filter { it.name.startsWith(prefix) }.forEach { preferences.remove(it) }
        }
    }

    suspend fun applyConfigToAllDevices(config: DspConfig) {
        dataStore.edit { preferences ->
            val knownDevices = preferences[KNOWN_DEVICE_IDS] ?: emptySet()
            knownDevices.forEach { deviceId ->
                fun <T> set(key: Preferences.Key<T>, value: Any?) {
                    if (value == null) return
                    @Suppress("UNCHECKED_CAST")
                    val k = when (value) {
                        is String -> stringPreferencesKey("dev_${deviceId}_${key.name}")
                        is Boolean -> booleanPreferencesKey("dev_${deviceId}_${key.name}")
                        is Float -> floatPreferencesKey("dev_${deviceId}_${key.name}")
                        is Int -> intPreferencesKey("dev_${deviceId}_${key.name}")
                        is Long -> longPreferencesKey("dev_${deviceId}_${key.name}")
                        is Double -> doublePreferencesKey("dev_${deviceId}_${key.name}")
                        else -> null
                    } as? Preferences.Key<T>

                    if (k != null) {
                        @Suppress("UNCHECKED_CAST")
                        preferences[k] = value as T
                    }
                }

                set(OUTPUT_MODE, config.outputMode.name)
                set(USB_EXCLUSIVE_ENABLED, config.usbExclusiveEnabled)
                set(BIT_PERFECT_ENABLED, config.bitPerfectEnabled)
                set(MONO_ENABLED, config.monoEnabled)
                set(BIT_PERFECT_UNBYPASS_EQ, config.bitPerfectUnbypassEq)
                set(BIT_PERFECT_UNBYPASS_RESAMPLE, config.bitPerfectUnbypassResample)
                set(BIT_PERFECT_UNBYPASS_SOXR, config.bitPerfectUnbypassSoxr)
                set(BIT_PERFECT_UNBYPASS_REVERB, config.bitPerfectUnbypassReverb)
                set(BIT_PERFECT_UNBYPASS_3D_STAGE, config.bitPerfectUnbypass3DStage)
                set(BIT_PERFECT_UNBYPASS_DITHERING, config.bitPerfectUnbypassDithering)
                set(BIT_PERFECT_UNBYPASS_FLOAT64, config.bitPerfectUnbypassFloat64)
                set(BIT_PERFECT_UNBYPASS_LIMITER, config.bitPerfectUnbypassLimiter)
                set(MMAP_BUFFER_FRAMES, config.mmapRequestedBufferSizeFrames)
                set(HIGH_QUALITY_RESAMPLER, config.highQualityResampler)
                set(SOXR_QUALITY, config.soxrQuality.name)
                set(SOXR_PHASE, config.soxrPhase.name)
                set(FLOAT64_ENABLED, config.float64Enabled)
                set(RESAMPLER_MODE, config.resamplerMode.name)
                set(RESAMPLER_CUTOFF, config.resamplerCutoffRatio)
                set(SAMPLE_FORMAT, config.sampleFormat.name)
                set(PREAMP_ENABLED, config.preampEnabled)
                set(PREAMP_DB, config.preampDb)
                set(EQ_ENABLED, config.eqEnabled)
                set(AI_EQ_ENABLED, config.aiEqEnabled)
                set(AI_EQ_DEVICE_STRENGTH, config.aiEqDeviceStrength)
                set(AI_EQ_TASTE_BASS, config.aiEqTasteBass)
                set(AI_EQ_TASTE_PRESENCE, config.aiEqTastePresence)
                set(AI_EQ_TASTE_AIR, config.aiEqTasteAir)
                set(EQ_BANDS, serializeBands(config.eqBands))
                set(EQ_MASTER_GAIN, config.eqMasterGainDb)
                set(EQ_PHASE_MODE, config.eqPhaseMode.name)
                set(AUTO_EQ_ENABLED, config.autoEqEnabled)
                set(AUTO_EQ_PROFILE, serializeAutoEqProfile(config.autoEqProfile))
                set(BASS_ENABLED, config.bassEnabled)
                set(BASS_DB, config.bassDb)
                set(TREBLE_ENABLED, config.trebleEnabled)
                set(TREBLE_DB, config.trebleDb)
                set(AIR_ENABLED, config.airEnabled)
                set(AIR_DB, config.airDb)
                set(BALANCE_ENABLED, config.balanceEnabled)
                set(BALANCE, config.balance)
                set(STEREO_EXP_ENABLED, config.stereoExpansionEnabled)
                set(STEREO_WIDTH, config.stereoWidth)
                set(CROSSFEED_ENABLED, config.crossfeedEnabled)
                set(CROSSFEED_LEVEL, config.crossfeedLevel)
                set(SPATIAL_AUDIO_ENABLED, config.spatialAudioEnabled)
                set(SOUND_STAGE_ENABLED, config.soundStageEnabled)
                set(SPATIAL_TOUCH_ENABLED, config.spatialTouchEnabled)
                set(SPATIAL_AUDIO_INTENSITY, config.spatialAudioIntensity)
                set(SOUND_STAGE_SELECTED_NODE, config.soundStageSelectedNode)
                set(SOUND_STAGE_NODE_POSITIONS, serializeNodePositions(config.soundStageNodePositions))
                set(SOUND_STAGE_WIDTH, config.soundStageWidth)
                set(SPATIAL_STAGE_WIDTH, config.spatialStageWidth)
                set(SOUND_STAGE_CENTER_LOCK, config.soundStageCenterLock)
                set(HRTF_MODE, config.hrtfMode.name)
                set(SPATIAL_UI_MODE, config.spatialUiMode.name)
                set(AUDIO3D_STAGE_ENABLED, config.audio3DStageEnabled)
                set(AUDIO3D_WIDTH, config.audio3DWidth)
                set(AUDIO3D_DEPTH, config.audio3DDepth)
                set(AUDIO3D_HEIGHT, config.audio3DHeight)
                set(AUDIO3D_DISTANCE, config.audio3DDistance)
                set(AUDIO3D_CENTER_FOCUS, config.audio3DCenterFocus)
                set(AUDIO3D_ROOM_REFLECTIONS, config.audio3DRoomReflections)
                set(AUDIO3D_SPEAKER_POSITIONS, serializeSpeakerPositions(config.audio3DSpeakerPositions))
                set(AUDIO3D_PRESETS, serializeAudio3DPresets(config.audio3DPresets))
                set(REVERB_ENABLED, config.reverbEnabled)
                set(REVERB_AMOUNT, config.reverbAmount)
                set(REVERB_PRESET, config.reverbPreset)
                set(REVERB_PREDELAY, config.reverbPredelayMs)
                set(REVERB_WIDTH, config.reverbWidth)
                set(REVERB_DAMPING, config.reverbDamping)
                set(REVERB_ROOM_SIZE, config.reverbRoomSize)
                set(REVERB_DECAY, config.reverbDecay)
                set(REVERB_PREDELAY_MIX, config.reverbPredelayMix)
                set(REVERB_CUSTOM_PRESETS, serializeReverbPresets(config.reverbCustomPresets))
                set(DC_BLOCKER_ENABLED, config.dcBlockerEnabled)
                set(REPLAY_GAIN_ENABLED, config.replayGainEnabled)
                set(REPLAY_GAIN_OPTION, config.replayGainOption.name)
                set(REPLAY_GAIN_SOURCE, config.replayGainSource.name)
                set(REPLAY_GAIN_PREAMP, config.replayGainPreamp)
                set(DVC_ENABLED, config.dvcEnabled)
                set(DVC_BT_ENABLED, config.dvcBluetoothEnabled)
                set(RMS_DVC_ENABLED, config.rmsDvcEnabled)
                set(RMS_LEVELER_ENABLED, config.rmsLevelerEnabled)
                set(DVC_MODE, config.dvcMode.name)
                set(DVC_LEVEL, config.dvcLevel)
                set(COMPENSATE_DVC_VOLUME, config.compensateDvcVolumeEnabled)
                set(DITHER_ENABLED, config.ditherEnabled)
                set(DITHER_TYPE, config.ditherType.name)
                set(LIMITER_ENABLED, config.limiterEnabled)
                set(LIMITER_THRESHOLD_DB, config.limiterThresholdDb)
                set(LIMITER_ATTACK_MS, config.limiterAttackMs)
                set(LIMITER_RELEASE_MS, config.limiterReleaseMs)
                set(SOFT_LIMITER_ENABLED, config.softLimiterEnabled)
                set(LIMITER_HARD_MODE_ENABLED, config.limiterHardModeEnabled)
                set(SETTINGS_LOCKED, config.settingsLocked)
                set(PLAYBACK_SPEED, config.playbackSpeed)
                set(PRESERVE_PITCH, config.preservePitch)
                set(CROSSFADE_DURATION, config.crossfadeDurationS)
                set(HEADROOM_MANAGEMENT, config.headroomManagementEnabled)
                set(NO_HEADROOM_GAIN, config.noHeadroomGainEnabled)
                set(HARDWARE_VOLUME, config.hardwareVolumeEnabled)
                set(HEADPHONE_SIM_ENABLED, config.headphoneSimulationEnabled)
                set(HEADPHONE_SIM_PROFILE, serializeAutoEqProfile(config.headphoneSimulationProfile))
                set(CUSTOM_USB_DRIVER, config.customUsbDriverEnabled)
                set(SURROUND_ENABLED, config.surroundEnabled)
                set(SURROUND_LAYOUT, config.surroundLayout.name)
                set(SURROUND_MODE, config.surroundMode.name)
                set(SURROUND_TRIMS, serializeSurroundTrims(config.surroundChannelTrimsDb))
                set(SURROUND_ACTIVE_PRESET, config.surroundActivePreset)
                set(SURROUND_CUSTOM_TRIMS, serializeSurroundTrims(config.surroundCustomTrimsDb))
                set(SURROUND_CUSTOM_MODE, config.surroundCustomMode.name)
                set(SURROUND_MOVE_ENABLED, config.surroundMoveEnabled)
                set(SURROUND_POSITION_ANGLE, config.surroundPositionAngleDeg)
                set(SURROUND_POSITION_DISTANCE, config.surroundPositionDistance)
                set(SURROUND_TUNE_ENABLED, config.surroundTuneEnabled)
                set(SURROUND_TUNE, serializeSurroundTuning(config.surroundTune))
                set(SURROUND_HEADPHONE_MODE, config.surroundHeadphoneMode)
                set(SURROUND_SMART_STEERING, config.surroundSmartSteering)
                set(SURROUND_SMART_AMOUNT, config.surroundSmartSteeringAmount)
                set(SURROUND_BASS_MANAGEMENT, config.surroundBassManagement)
                set(SURROUND_CALIBRATION_ENABLED, config.surroundCalibrationEnabled)
                set(SURROUND_DISTANCES, serializeSurroundDistances(config.surroundSpeakerDistancesM))
                set(SURROUND_SLOT_PRESETS, serializeSurroundSlots(config.surroundSlotPresets))
                set(AUDIO_UPSCALER_ENABLED, config.audioUpscalerEnabled)
                set(AUDIO_UPSCALER_AMOUNT, config.audioUpscalerAmount)
                set(AUDIO_UPSCALER_CUTOFF, config.audioUpscalerCutoffHz)
                set(STEM_MIXER_ENABLED, config.stemMixerEnabled)
                set(STEM_GAINS, serializeStemGains(config.stemGainsDb))
                set(STEM_MUTE_MASK, sanitizeStemMask(config.stemMuteMask))
                set(STEM_SOLO_MASK, sanitizeStemMask(config.stemSoloMask))
                set(STEM_QUALITY, config.stemQuality.name)
                set(STEM_COMBINE_OTHER, config.stemCombineOther)
                set(STEM_AUTO_SEPARATE, config.stemAutoSeparate)
            }
        }
    }

    fun listKnownDeviceIds(): Flow<Set<String>> = dataStore.data.map { it[KNOWN_DEVICE_IDS] ?: emptySet() }

    // ---- Per-device EQ preset assignment (Poweramp-style "output device presets") ----

    /** An audio output the user can assign an EQ preset to. */
    data class OutputDeviceInfo(
        val id: String,
        val label: String,
        val typeLabel: String,
        val connected: Boolean,
        val active: Boolean
    )

    /** deviceId -> name of the saved EQ preset that should load whenever that device becomes the output. */
    val deviceEqAssignments: Flow<Map<String, String>> =
        dataStore.data.map { parseStringMap(it[DEVICE_EQ_ASSIGNMENTS]) }

    suspend fun getDeviceEqAssignment(deviceId: String): String? =
        parseStringMap(dataStore.data.first()[DEVICE_EQ_ASSIGNMENTS])[deviceId]

    /** Assigns [presetName] to [deviceId], or removes the assignment when [presetName] is null. */
    suspend fun setDeviceEqAssignment(deviceId: String, presetName: String?, label: String? = null) {
        dataStore.edit { preferences ->
            val assignments = parseStringMap(preferences[DEVICE_EQ_ASSIGNMENTS]).toMutableMap()
            if (presetName == null) assignments.remove(deviceId) else assignments[deviceId] = presetName
            preferences[DEVICE_EQ_ASSIGNMENTS] = JSONObject(assignments).toString()
            if (label != null) {
                val labels = parseStringMap(preferences[DEVICE_LABELS]).toMutableMap()
                labels[deviceId] = label
                preferences[DEVICE_LABELS] = JSONObject(labels).toString()
            }
        }
    }

    /** Keeps assignments pointing at the right preset when the user renames it. */
    suspend fun renameAssignedPreset(oldName: String, newName: String) {
        dataStore.edit { preferences ->
            val assignments = parseStringMap(preferences[DEVICE_EQ_ASSIGNMENTS])
            if (assignments.containsValue(oldName)) {
                val renamed = assignments.mapValues { if (it.value == oldName) newName else it.value }
                preferences[DEVICE_EQ_ASSIGNMENTS] = JSONObject(renamed).toString()
            }
        }
    }

    /** Drops every assignment that points at a preset the user deleted. */
    suspend fun clearAssignmentsForPreset(presetName: String) {
        dataStore.edit { preferences ->
            val assignments = parseStringMap(preferences[DEVICE_EQ_ASSIGNMENTS])
            if (assignments.containsValue(presetName)) {
                val kept = assignments.filterValues { it != presetName }
                preferences[DEVICE_EQ_ASSIGNMENTS] = JSONObject(kept).toString()
            }
        }
    }

    /**
     * Every output the user may want to assign a preset to: outputs connected right now, plus ones
     * seen before (known DSP profiles or existing assignments) that are currently unplugged.
     * Labels of connected devices are remembered so they still read nicely once unplugged.
     */
    suspend fun assignableDevices(): List<OutputDeviceInfo> {
        val currentId = getCurrentDeviceId()
        val connected = audioManager.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS)
            .filter { it.isSink && it.type in ASSIGNABLE_OUTPUT_TYPES }
            .associateBy { "${it.productName}_${it.type}" }

        val connectedLabels = connected.mapValues { (_, dev) -> outputDeviceLabel(dev) }

        var storedLabels = emptyMap<String, String>()
        var offlineIds = emptySet<String>()
        dataStore.edit { preferences ->
            val labels = parseStringMap(preferences[DEVICE_LABELS]).toMutableMap()
            val before = labels.toMap()
            labels.putAll(connectedLabels)
            if (labels != before) preferences[DEVICE_LABELS] = JSONObject(labels).toString()
            storedLabels = labels
            offlineIds = ((preferences[KNOWN_DEVICE_IDS] ?: emptySet()) +
                parseStringMap(preferences[DEVICE_EQ_ASSIGNMENTS]).keys) - connected.keys
        }

        val live = connected.map { (id, dev) ->
            OutputDeviceInfo(id, connectedLabels.getValue(id), outputTypeLabel(dev.type), connected = true, active = id == currentId)
        }.sortedWith(compareByDescending<OutputDeviceInfo> { it.active }.thenBy { it.label.lowercase() })

        val offline = offlineIds.map { id ->
            OutputDeviceInfo(
                id = id,
                label = storedLabels[id] ?: id.substringBeforeLast("_"),
                typeLabel = outputTypeLabel(id.substringAfterLast("_").toIntOrNull() ?: -1),
                connected = false,
                active = false
            )
        }.sortedBy { it.label.lowercase() }

        return live + offline
    }

    private fun outputDeviceLabel(dev: android.media.AudioDeviceInfo): String =
        if (dev.type == android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) {
            "This Device"
        } else {
            dev.productName?.toString()?.takeIf { it.isNotBlank() } ?: outputTypeLabel(dev.type)
        }

    private fun outputTypeLabel(type: Int): String = when (type) {
        android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired"
        android.media.AudioDeviceInfo.TYPE_USB_DEVICE,
        android.media.AudioDeviceInfo.TYPE_USB_HEADSET -> "USB"
        android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth"
        android.media.AudioDeviceInfo.TYPE_HDMI -> "HDMI"
        android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Speaker"
        else -> "Audio output"
    }

    private fun parseStringMap(json: String?): Map<String, String> {
        if (json.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(json)
            obj.keys().asSequence().associateWith { obj.getString(it) }
        }.getOrDefault(emptyMap())
    }

    private fun serializeBands(bands: List<ParametricEqBand>): String {
        val array = JSONArray()
        bands.forEach { band ->
            val obj = JSONObject()
            obj.put("id", band.id)
            obj.put("enabled", band.enabled)
            obj.put("freq", band.frequencyHz)
            obj.put("gain", band.gainDb)
            obj.put("q", band.q)
            obj.put("type", band.type.name)
            array.put(obj)
        }
        return array.toString()
    }

    private fun deserializeBands(json: String?): List<ParametricEqBand> {
        if (json.isNullOrBlank()) return defaultEqBands()
        return runCatching {
            val array = JSONArray(json)
            val bands = List(array.length()) { i ->
                val obj = array.getJSONObject(i)
                ParametricEqBand(
                    id = obj.getInt("id"),
                    enabled = obj.getBoolean("enabled"),
                    frequencyHz = obj.getDouble("freq").toFloat(),
                    gainDb = obj.getDouble("gain").toFloat(),
                    q = obj.getDouble("q").toFloat(),
                    type = runCatching {
                        EqBandType.valueOf(obj.optString("type", EqBandType.PEAKING.name))
                    }.getOrDefault(EqBandType.PEAKING)
                )
            }
            // Migration: Only truncate if it's the specific old default pattern (32 bands, all 1k)
            if (bands.size == 32 && bands.count { it.frequencyHz == 1000f } > 30) {
                bands.take(10)
            } else {
                bands
            }
        }.getOrDefault(defaultEqBands())
    }

    private fun serializeAutoEqProfile(profile: AutoEqProfile?): String {
        if (profile == null) return ""
        val obj = JSONObject()
        obj.put("name", profile.name)
        obj.put("source", profile.source)
        obj.put("path", profile.relativePath)
        obj.put("preamp", profile.preampDb)
        obj.put("bands", serializeBands(profile.bands))
        return obj.toString()
    }

    private fun deserializeAutoEqProfile(json: String?): AutoEqProfile? {
        if (json.isNullOrBlank()) return null
        return runCatching {
            val obj = JSONObject(json)
            AutoEqProfile(
                name = obj.getString("name"),
                source = obj.getString("source"),
                relativePath = obj.getString("path"),
                preampDb = obj.getDouble("preamp").toFloat(),
                bands = deserializeBands(obj.getString("bands"))
            )
        }.getOrNull()
    }

    private fun serializeNodePositions(positions: Map<String, SoundStageNodePosition>): String {
        val obj = JSONObject()
        positions.forEach { (name, pos) ->
            val nodeObj = JSONObject()
            nodeObj.put("az", pos.azimuth)
            nodeObj.put("el", pos.elevation)
            nodeObj.put("dist", pos.distance)
            obj.put(name, nodeObj)
        }
        return obj.toString()
    }

    private fun deserializeNodePositions(json: String?): Map<String, SoundStageNodePosition> {
        val defaultPositions = DEFAULT_SOUND_STAGE_NODE_POSITIONS
        if (json.isNullOrBlank()) return defaultPositions
        return runCatching {
            val obj = JSONObject(json)
            val map = mutableMapOf<String, SoundStageNodePosition>()
            obj.keys().forEach { name ->
                val nodeObj = obj.getJSONObject(name)
                map[name] = SoundStageNodePosition(
                    azimuth = nodeObj.getDouble("az").toFloat(),
                    elevation = nodeObj.getDouble("el").toFloat(),
                    distance = nodeObj.getDouble("dist").toFloat()
                )
            }
            map
        }.getOrDefault(defaultPositions)
    }

    private fun serializeReverbPresets(presets: List<SavedReverbPreset>): String {
        val arr = JSONArray()
        presets.forEach { p ->
            arr.put(JSONObject().apply {
                put("name", p.name)
                put("room", p.room.toDouble())
                put("decay", p.decay.toDouble())
                put("damping", p.damping.toDouble())
                put("width", p.width.toDouble())
                put("predelay", p.predelayMs.toDouble())
                put("mix", p.mix.toDouble())
            })
        }
        return arr.toString()
    }

    private fun deserializeReverbPresets(json: String?): List<SavedReverbPreset> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                SavedReverbPreset(
                    name = o.getString("name"),
                    room = o.getDouble("room").toFloat(),
                    decay = o.getDouble("decay").toFloat(),
                    damping = o.getDouble("damping").toFloat(),
                    width = o.getDouble("width").toFloat(),
                    predelayMs = o.getDouble("predelay").toFloat(),
                    mix = o.getDouble("mix").toFloat()
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun serializeSpeakerPositions(positions: List<Audio3DSpeakerPosition>): String {
        val arr = JSONArray()
        positions.forEach { pos ->
            arr.put(JSONObject().apply {
                put("id", pos.id)
                put("az", pos.azimuthDeg.toDouble())
                put("el", pos.elevationDeg.toDouble())
                put("dist", pos.distance.toDouble())
            })
        }
        return arr.toString()
    }

    private fun deserializeSpeakerPositions(json: String?): List<Audio3DSpeakerPosition> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Audio3DSpeakerPosition(
                    id = o.getString("id"),
                    azimuthDeg = o.getDouble("az").toFloat(),
                    elevationDeg = o.getDouble("el").toFloat(),
                    distance = o.getDouble("dist").toFloat()
                )
            }
        }.getOrDefault(emptyList())
    }

    /** Comma separated dB values; null is stored as "" and read back as null. */
    private fun serializeSurroundTrims(trims: List<Float>?): String =
        trims?.let { sanitizeSurroundTrims(it).joinToString(",") } ?: ""

    private fun deserializeSurroundTrims(raw: String?): List<Float>? {
        if (raw.isNullOrBlank()) return null
        val values = raw.split(',').mapNotNull { it.trim().toFloatOrNull() }
        if (values.isEmpty()) return null
        return sanitizeSurroundTrims(values)
    }

    private fun serializeAudio3DPresets(presets: List<Audio3DStagePreset>): String {
        val arr = JSONArray()
        presets.forEach { p ->
            arr.put(JSONObject().apply {
                put("name", p.name)
                put("width", p.width.toDouble())
                put("depth", p.depth.toDouble())
                put("height", p.height.toDouble())
                put("distance", p.distance.toDouble())
                put("centerFocus", p.centerFocus.toDouble())
                put("roomReflections", p.roomReflections.toDouble())
                put("speakers", JSONArray(serializeSpeakerPositions(p.speakerPositions)))
            })
        }
        return arr.toString()
    }

    private fun deserializeAudio3DPresets(json: String?): List<Audio3DStagePreset> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Audio3DStagePreset(
                    name = o.getString("name"),
                    width = o.getDouble("width").toFloat(),
                    depth = o.getDouble("depth").toFloat(),
                    height = o.getDouble("height").toFloat(),
                    distance = o.getDouble("distance").toFloat(),
                    centerFocus = o.getDouble("centerFocus").toFloat(),
                    roomReflections = o.getDouble("roomReflections").toFloat(),
                    speakerPositions = deserializeSpeakerPositions(o.optJSONArray("speakers")?.toString())
                )
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private val OUTPUT_MODE = stringPreferencesKey("output_mode")
        private val USB_EXCLUSIVE_ENABLED = booleanPreferencesKey("usb_exclusive_enabled")
        private val BIT_PERFECT_ENABLED = booleanPreferencesKey("bit_perfect_enabled")
        private val BIT_PERFECT_UNBYPASS_EQ = booleanPreferencesKey("bit_perfect_unbypass_eq")
        private val BIT_PERFECT_UNBYPASS_RESAMPLE = booleanPreferencesKey("bit_perfect_unbypass_resample")
        private val BIT_PERFECT_UNBYPASS_SOXR = booleanPreferencesKey("bit_perfect_unbypass_soxr")
        private val BIT_PERFECT_UNBYPASS_REVERB = booleanPreferencesKey("bit_perfect_unbypass_reverb")
        private val BIT_PERFECT_UNBYPASS_3D_STAGE = booleanPreferencesKey("bit_perfect_unbypass_3d_stage")
        private val BIT_PERFECT_UNBYPASS_DITHERING = booleanPreferencesKey("bit_perfect_unbypass_dithering")
        private val BIT_PERFECT_UNBYPASS_FLOAT64 = booleanPreferencesKey("bit_perfect_unbypass_float64")
        private val BIT_PERFECT_UNBYPASS_LIMITER = booleanPreferencesKey("bit_perfect_unbypass_limiter")
        private val MMAP_BUFFER_FRAMES = intPreferencesKey("mmap_buffer_frames")
        private val SOXR_QUALITY = stringPreferencesKey("soxr_quality")
        private val SOXR_PHASE = stringPreferencesKey("soxr_phase")
        private val FLOAT64_ENABLED = booleanPreferencesKey("float64_enabled")
        private val HIGH_QUALITY_RESAMPLER = booleanPreferencesKey("high_quality_resampler")
        private val RESAMPLER_MODE = stringPreferencesKey("resampler_mode")
        private val RESAMPLER_CUTOFF = floatPreferencesKey("resampler_cutoff")
        private val SAMPLE_FORMAT = stringPreferencesKey("sample_format")
        private val PREAMP_ENABLED = booleanPreferencesKey("preamp_enabled")
        private val PREAMP_DB = floatPreferencesKey("preamp_db")
        private val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        private val AI_EQ_ENABLED = booleanPreferencesKey("ai_eq_enabled")
        private val AI_EQ_DEVICE_STRENGTH = intPreferencesKey("ai_eq_device_strength")
        private val AI_EQ_TASTE_BASS = intPreferencesKey("ai_eq_taste_bass")
        private val AI_EQ_TASTE_PRESENCE = intPreferencesKey("ai_eq_taste_presence")
        private val AI_EQ_TASTE_AIR = intPreferencesKey("ai_eq_taste_air")
        private val EQ_BANDS = stringPreferencesKey("eq_bands")
        private val EQ_MASTER_GAIN = floatPreferencesKey("eq_master_gain")
        private val EQ_PHASE_MODE = stringPreferencesKey("eq_phase_mode")
        private val AUTO_EQ_ENABLED = booleanPreferencesKey("auto_eq_enabled")
        private val AUTO_EQ_PROFILE = stringPreferencesKey("auto_eq_profile")
        private val BASS_ENABLED = booleanPreferencesKey("bass_enabled")
        private val BASS_DB = floatPreferencesKey("bass_db")
        private val TREBLE_ENABLED = booleanPreferencesKey("treble_enabled")
        private val TREBLE_DB = floatPreferencesKey("treble_db")
        private val AIR_ENABLED = booleanPreferencesKey("air_enabled")
        private val AIR_DB = floatPreferencesKey("air_db")
        private val BALANCE_ENABLED = booleanPreferencesKey("balance_enabled")
        private val BALANCE = floatPreferencesKey("balance")
        private val STEREO_EXP_ENABLED = booleanPreferencesKey("stereo_exp_enabled")
        private val STEREO_WIDTH = floatPreferencesKey("stereo_width")
        private val CROSSFEED_ENABLED = booleanPreferencesKey("crossfeed_enabled")
        private val CROSSFEED_LEVEL = floatPreferencesKey("crossfeed_level")
        private val SPATIAL_AUDIO_ENABLED = booleanPreferencesKey("spatial_audio_enabled")
        private val SOUND_STAGE_ENABLED = booleanPreferencesKey("sound_stage_enabled")
        private val SPATIAL_TOUCH_ENABLED = booleanPreferencesKey("spatial_touch_enabled")
        private val SPATIAL_AUDIO_INTENSITY = floatPreferencesKey("spatial_audio_intensity")
        private val SOUND_STAGE_SELECTED_NODE = stringPreferencesKey("sound_stage_selected_node")
        private val SOUND_STAGE_NODE_POSITIONS = stringPreferencesKey("sound_stage_node_positions")
        private val SOUND_STAGE_WIDTH = floatPreferencesKey("sound_stage_width")
        private val SPATIAL_STAGE_WIDTH = floatPreferencesKey("spatial_stage_width")
        private val SOUND_STAGE_CENTER_LOCK = floatPreferencesKey("sound_stage_center_lock")
        private val HRTF_MODE = stringPreferencesKey("hrtf_mode")
        private val SPATIAL_UI_MODE = stringPreferencesKey("spatial_ui_mode")
        private val AUDIO3D_STAGE_ENABLED = booleanPreferencesKey("audio3d_stage_enabled")
        private val AUDIO3D_WIDTH = floatPreferencesKey("audio3d_width")
        private val AUDIO3D_DEPTH = floatPreferencesKey("audio3d_depth")
        private val AUDIO3D_HEIGHT = floatPreferencesKey("audio3d_height")
        private val AUDIO3D_DISTANCE = floatPreferencesKey("audio3d_distance")
        private val AUDIO3D_CENTER_FOCUS = floatPreferencesKey("audio3d_center_focus")
        private val AUDIO3D_ROOM_REFLECTIONS = floatPreferencesKey("audio3d_room_reflections")
        private val AUDIO3D_SPEAKER_POSITIONS = stringPreferencesKey("audio3d_speaker_positions")
        private val AUDIO3D_PRESETS = stringPreferencesKey("audio3d_presets")
        private val SURROUND_ENABLED = booleanPreferencesKey("surround_enabled")
        private val SURROUND_LAYOUT = stringPreferencesKey("surround_layout")
        private val SURROUND_MODE = stringPreferencesKey("surround_mode")
        private val SURROUND_TRIMS = stringPreferencesKey("surround_trims_db")
        private val SURROUND_ACTIVE_PRESET = stringPreferencesKey("surround_active_preset")
        private val SURROUND_CUSTOM_TRIMS = stringPreferencesKey("surround_custom_trims_db")
        private val SURROUND_CUSTOM_MODE = stringPreferencesKey("surround_custom_mode")
        private val SURROUND_MOVE_ENABLED = booleanPreferencesKey("surround_move_enabled")
        private val SURROUND_POSITION_ANGLE = floatPreferencesKey("surround_position_angle_deg")
        private val SURROUND_POSITION_DISTANCE = floatPreferencesKey("surround_position_distance")
        private val SURROUND_TUNE_ENABLED = booleanPreferencesKey("surround_tune_enabled")
        private val SURROUND_TUNE = stringPreferencesKey("surround_tune")
        private val SURROUND_HEADPHONE_MODE = booleanPreferencesKey("surround_headphone_mode")
        private val SURROUND_SMART_STEERING = booleanPreferencesKey("surround_smart_steering")
        private val SURROUND_SMART_AMOUNT = floatPreferencesKey("surround_smart_amount")
        private val SURROUND_BASS_MANAGEMENT = booleanPreferencesKey("surround_bass_management")
        private val SURROUND_CALIBRATION_ENABLED = booleanPreferencesKey("surround_calibration_enabled")
        private val SURROUND_DISTANCES = stringPreferencesKey("surround_distances_m")
        private val SURROUND_SLOT_PRESETS = stringPreferencesKey("surround_slot_presets")
        private val AUDIO_UPSCALER_ENABLED = booleanPreferencesKey("audio_upscaler_enabled")
        private val AUDIO_UPSCALER_AMOUNT = floatPreferencesKey("audio_upscaler_amount")
        private val AUDIO_UPSCALER_CUTOFF = floatPreferencesKey("audio_upscaler_cutoff_hz")
        private val STEM_MIXER_ENABLED = booleanPreferencesKey("stem_mixer_enabled")
        private val STEM_GAINS = stringPreferencesKey("stem_gains_db")
        private val STEM_MUTE_MASK = intPreferencesKey("stem_mute_mask")
        private val STEM_SOLO_MASK = intPreferencesKey("stem_solo_mask")
        private val STEM_QUALITY = stringPreferencesKey("stem_quality")
        private val STEM_COMBINE_OTHER = booleanPreferencesKey("stem_combine_other")
        // Off by default. New key name: the old "stem_auto_separate" was saved as true just because that was the default.
        private val STEM_AUTO_SEPARATE = booleanPreferencesKey("stem_auto_separate_opt_in")
        private val REVERB_ENABLED = booleanPreferencesKey("reverb_enabled")
        private val REVERB_AMOUNT = floatPreferencesKey("reverb_amount")
        private val REVERB_PRESET = stringPreferencesKey("reverb_preset")
        private val REVERB_PREDELAY = floatPreferencesKey("reverb_predelay")
        private val REVERB_WIDTH = floatPreferencesKey("reverb_width")
        private val REVERB_DAMPING = floatPreferencesKey("reverb_damping")
        private val REVERB_ROOM_SIZE = floatPreferencesKey("reverb_room_size")
        private val REVERB_DECAY = floatPreferencesKey("reverb_decay")
        private val REVERB_PREDELAY_MIX = floatPreferencesKey("reverb_predelay_mix")
        private val REVERB_CUSTOM_PRESETS = stringPreferencesKey("reverb_custom_presets")
        private val DC_BLOCKER_ENABLED = booleanPreferencesKey("dc_blocker_enabled")
        private val REPLAY_GAIN_ENABLED = booleanPreferencesKey("replay_gain_enabled")
        private val REPLAY_GAIN_OPTION = stringPreferencesKey("replay_gain_option")
        private val REPLAY_GAIN_SOURCE = stringPreferencesKey("replay_gain_source")
        private val REPLAY_GAIN_PREAMP = floatPreferencesKey("replay_gain_preamp")
        private val DVC_ENABLED = booleanPreferencesKey("dvc_enabled")
        private val DVC_BT_ENABLED = booleanPreferencesKey("dvc_bt_enabled")
        private val RMS_DVC_ENABLED = booleanPreferencesKey("rms_dvc_enabled")
        private val RMS_LEVELER_ENABLED = booleanPreferencesKey("rms_leveler_enabled")
        private val DVC_MODE = stringPreferencesKey("dvc_mode")
        private val DVC_LEVEL = floatPreferencesKey("dvc_level")
        private val COMPENSATE_DVC_VOLUME = booleanPreferencesKey("compensate_dvc_volume")
        private val COMPENSATE_DVC_VOLUME_DB = floatPreferencesKey("compensate_dvc_volume_db")
        private val DITHER_ENABLED = booleanPreferencesKey("dither_enabled")
        private val DITHER_TYPE = stringPreferencesKey("dither_type")
        private val LIMITER_ENABLED = booleanPreferencesKey("limiter_enabled")
        private val LIMITER_THRESHOLD_DB = floatPreferencesKey("limiter_threshold_db")
        private val LIMITER_ATTACK_MS = floatPreferencesKey("limiter_attack_ms")
        private val LIMITER_RELEASE_MS = floatPreferencesKey("limiter_release_ms")
        private val LIMITER_HARD_MODE_ENABLED = booleanPreferencesKey("limiter_hard_mode_enabled")
        private val MONO_ENABLED = booleanPreferencesKey("mono_enabled")
        private val SOFT_LIMITER_ENABLED = booleanPreferencesKey("soft_limiter_enabled")
        private val SETTINGS_LOCKED = booleanPreferencesKey("settings_locked")
        private val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        private val PRESERVE_PITCH = booleanPreferencesKey("preserve_pitch")
        private val CROSSFADE_DURATION = intPreferencesKey("crossfade_duration")
        private val HEADROOM_MANAGEMENT = booleanPreferencesKey("headroom_management")
        private val NO_HEADROOM_GAIN = booleanPreferencesKey("no_headroom_gain")
        private val HARDWARE_VOLUME = booleanPreferencesKey("hardware_volume")
        private val HEADPHONE_SIM_ENABLED = booleanPreferencesKey("headphone_sim_enabled")
        private val HEADPHONE_SIM_PROFILE = stringPreferencesKey("headphone_sim_profile")
        private val CUSTOM_USB_DRIVER = booleanPreferencesKey("custom_usb_driver")
        private val KNOWN_DEVICE_IDS = stringSetPreferencesKey("known_device_ids")
        private val DEVICE_EQ_ASSIGNMENTS = stringPreferencesKey("device_eq_assignments")
        private val DEVICE_LABELS = stringPreferencesKey("device_labels")

        /** Output types the per-device EQ list offers; mirrors the ones getCurrentDeviceId() ranks. */
        private val ASSIGNABLE_OUTPUT_TYPES = setOf(
            android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET,
            android.media.AudioDeviceInfo.TYPE_USB_DEVICE,
            android.media.AudioDeviceInfo.TYPE_USB_HEADSET,
            android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            android.media.AudioDeviceInfo.TYPE_HDMI,
            android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
        )
    }
}

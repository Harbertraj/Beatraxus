package com.beatraxus.app.model

import kotlin.math.abs

val PLAYBACK_SPEED_RANGE = 0.5f..2.0f

enum class EqBandType(val displayName: String, val nativeValue: Int) {
    PEAKING("Peaking", 0),
    LOW_SHELF("Low Shelf", 1),
    HIGH_SHELF("High Shelf", 2),
    LOW_PASS("Low Pass", 3),
    HIGH_PASS("High Pass", 4),
    NOTCH("Notch", 5),
    BAND_PASS("Band Pass", 6),
    ALL_PASS("All Pass", 7)
}

enum class EqPhaseMode(val displayName: String, val nativeValue: Int) {
    MINIMUM_PHASE("Minimum Phase", 0),   // zero-latency biquad IIR
    LINEAR_PHASE("Linear Phase", 1)      // FIR convolution, symmetric — adds latency
}

data class ParametricEqBand(
    val id: Int,
    val enabled: Boolean = true,
    val frequencyHz: Float,
    val gainDb: Float = 0f,
    val q: Float = 1.0f,
    val type: EqBandType = EqBandType.PEAKING
)

data class AutoEqProfileSummary(
    val name: String,
    val relativePath: String,
    val source: String = "",
    val bands: List<ParametricEqBand> = emptyList(),
    /** True for in-ear monitors (the bundled list marks them), so the AI EQ knows what kind of device it is. */
    val inEar: Boolean = false
)

data class AutoEqProfile(
    val name: String,
    val source: String = "",
    val relativePath: String,
    val preampDb: Float = 0f,
    val bands: List<ParametricEqBand> = emptyList(),
    val inEar: Boolean = false
)

data class SavedEqPreset(
    val name: String,
    val bands: List<ParametricEqBand>,
    val preampDb: Float = 0f
)

data class SoundStagePreset(
    val name: String,
    val soundStageWidth: Float = 1.0f,
    val spatialStageWidth: Float = 1.0f,
    val soundStageCenterLock: Float = 0f,
    val nodePositions: Map<String, SoundStageNodePosition> = emptyMap()
)

data class SoundStageNodePosition(
    val azimuth: Float = 0f,
    val elevation: Float = 0f,
    val distance: Float = 2.0f
)

/** Single source of truth for the Spatial tab's default node layout (used by config defaults, prefs and RESET). */
val DEFAULT_SOUND_STAGE_NODE_POSITIONS: Map<String, SoundStageNodePosition> = mapOf(
    "Vocals" to SoundStageNodePosition(0f, 0f, 2.0f),
    "Drums" to SoundStageNodePosition(45f, 0f, 2.8f),
    "Keys" to SoundStageNodePosition(90f, 0f, 1.8f),
    "Lead Guitar" to SoundStageNodePosition(135f, 0f, 2.3f),
    "Ambience" to SoundStageNodePosition(180f, 0f, 3.5f),
    "Backing Vocals" to SoundStageNodePosition(225f, 0f, 2.5f),
    "Bass" to SoundStageNodePosition(270f, 0f, 2.2f),
    "Guitar" to SoundStageNodePosition(315f, 0f, 2.6f)
)

/** Values of one named reverb environment. [type] is the native preset id. */
data class ReverbPresetValues(
    val type: Int,
    val room: Float,
    val damping: Float,
    val width: Float,
    val predelayMs: Float
)

/** A reverb setting the user saved under their own name (appears in the reverb environment picker). */
data class SavedReverbPreset(
    val name: String,
    val room: Float,
    val decay: Float,
    val damping: Float,
    val width: Float,
    val predelayMs: Float,
    val mix: Float
)

/** Named reverb environments shared by the engine (DspPipeline) and the UI/ViewModel. */
val REVERB_NAMED_PRESETS: Map<String, ReverbPresetValues> = mapOf(
    "ROOM" to ReverbPresetValues(1, 0.45f, 0.40f, 0.60f, 15f),
    "HALL" to ReverbPresetValues(2, 0.75f, 0.25f, 0.85f, 35f),
    "PLATE" to ReverbPresetValues(3, 0.60f, 0.10f, 0.70f, 5f),
    "CATHEDRAL" to ReverbPresetValues(4, 0.90f, 0.20f, 1.00f, 55f),
    "STUDIO" to ReverbPresetValues(5, 0.25f, 0.60f, 0.40f, 8f),
    "CHAMBER" to ReverbPresetValues(6, 0.40f, 0.30f, 0.50f, 12f)
)

data class Audio3DSpeakerPosition(
    val id: String,
    val azimuthDeg: Float = 0f,
    val elevationDeg: Float = 0f,
    val distance: Float = 1.0f
)

data class Audio3DStagePreset(
    val name: String,
    val width: Float = 1.0f,
    val depth: Float = 1.0f,
    val height: Float = 0.0f,
    val distance: Float = 1.0f,
    val centerFocus: Float = 0.0f,
    val roomReflections: Float = 0.0f,
    val speakerPositions: List<Audio3DSpeakerPosition> = emptyList()
)

enum class SampleFormat(val displayName: String, val bitDepth: Int) {
    AUTO("Auto", 0),
    PCM_16BIT("16-bit", 16),
    PCM_24BIT("24-bit", 24),
    PCM_32BIT("32-bit", 32),
    FLOAT_32BIT("Float 32-bit", 32)
}

enum class ResamplerType(val displayName: String) {
    SW("SW"),
    SOXR("SOXR")
}

enum class SoxrQuality(val displayName: String, val nativeValue: Int) {
    QUICK("Quick", 0),
    LOW("Low", 1),
    MEDIUM("Medium", 2),
    HIGH("High", 3),
    VERY_HIGH("Very High", 4)
}

/** SoXR filter phase: how the filter's ringing is spread around a sharp sound. [nativeValue] is SoXR's recipe bits. */
enum class SoxrPhase(val displayName: String, val nativeValue: Int) {
    LINEAR("Linear", 0x00),
    INTERMEDIATE("Intermediate", 0x10),
    MINIMUM("Minimum", 0x30)
}

enum class DitherType(val displayName: String, val nativeValue: Int) {
    NONE("None", 0),
    TPDF("TPDF", 1),          // Triangular PDF — standard, flat noise spectrum
    SHAPED("Shaped", 2),       // Noise-shaped — psychoacoustically optimized (pushes noise to 15–20kHz)
    HIGHPASS("High-Pass", 3)   // Simple HP-filtered TPDF — lighter than shaped
}

enum class ResamplerMode(val displayName: String, val rate: Int) {
    AUTO("Auto", 0),
    SR_44100("44.1 kHz", 44100),
    SR_48000("48 kHz", 48000),
    SR_88200("88.2 kHz", 88200),
    SR_96000("96 kHz", 96000),
    SR_176400("176.4 kHz", 176400),
    SR_192000("192 kHz", 192000)
}

enum class DvcMode(val displayName: String) {
    DAC("DAC Volume"),
    BLUETOOTH("Bluetooth Volume"),
    SYSTEM("System Fallback")
}

enum class ReplayGainOption(val displayName: String) {
    APPLY_GAIN("Apply Gain"),
    APPLY_GAIN_PREVENT_CLIPPING("Apply Gain & Prevent Clipping")
}

enum class ReplayGainSource(val displayName: String) {
    TRACK("Track"),
    ALBUM("Album")
}

enum class OutputMode(val title: String, val subtitle: String) {
    AAUDIO("AAudio", "Default low-latency Android path"),
    HI_RES("MTK HiFi", "Direct high-resolution path"),
    MMAP_EXCLUSIVE("MMAP Exclusive", "Ultra-low latency kernel bypass via AAudio MMAP");

    companion object {
        fun fromName(value: String?): OutputMode {
            return entries.firstOrNull { it.name == value } ?: HI_RES
        }
    }
}

enum class HrtfMode(val displayName: String) {
    NATURAL_BALANCED("Natural (Balanced)"),
    NATURAL_WIDE("Natural (Wide)"),
    CINEMATIC("Cinematic"),
    STUDIO("Studio (Reference)")
}

enum class SpatialUiMode {
    MODERN,
    CLASSIC
}

data class DspConfig(
    val outputMode: OutputMode = OutputMode.HI_RES,
    val highQualityResampler: Boolean = false,   // false = SW Cubic (default), true = SoXR
    val soxrQuality: SoxrQuality = SoxrQuality.HIGH,
    val soxrPhase: SoxrPhase = SoxrPhase.LINEAR,
    val float64Enabled: Boolean = false,
    val resamplerMode: ResamplerMode = ResamplerMode.AUTO,
    val resamplerCutoffRatio: Float = 0.99f,
    val sampleFormat: SampleFormat = SampleFormat.AUTO,
    val preampEnabled: Boolean = false,
    val preampDb: Float = 0f,
    val eqEnabled: Boolean = false,
    val eqBands: List<ParametricEqBand> = defaultEqBands(),
    val eqMasterGainDb: Float = 0f,
    val eqPhaseMode: EqPhaseMode = EqPhaseMode.MINIMUM_PHASE,
    val autoEqEnabled: Boolean = false,
    val autoEqProfile: AutoEqProfile? = null,
    val aiEqEnabled: Boolean = false, // New AI EQ
    /** How much of the output device's default EQ is merged into each song's AI EQ, 0..100 (%). */
    val aiEqDeviceStrength: Int = 100,
    /** The listener's taste on top of every song's AI EQ, in half-dB steps (-6..6): bass, vocal presence, air. */
    val aiEqTasteBass: Int = 0,
    val aiEqTastePresence: Int = 0,
    val aiEqTasteAir: Int = 0,
    val bassEnabled: Boolean = false,
    val bassDb: Float = 0f,
    val trebleEnabled: Boolean = false,
    val trebleDb: Float = 0f,
    val airEnabled: Boolean = false,
    val airDb: Float = 0f,
    val dcBlockerEnabled: Boolean = false,
    val balanceEnabled: Boolean = false,
    val balance: Float = 0f,
    val stereoExpansionEnabled: Boolean = false,
    val stereoWidth: Float = 1f,
    val crossfeedEnabled: Boolean = false,
    val crossfeedLevel: Float = 0.4f,
    val spatialAudioEnabled: Boolean = false,
    val soundStageEnabled: Boolean = false,
    val spatialTouchEnabled: Boolean = false,
    val spatialAudioIntensity: Float = 0.6f,
    val soundStageSelectedNode: String = "Vocals",
    val soundStageNodePositions: Map<String, SoundStageNodePosition> = DEFAULT_SOUND_STAGE_NODE_POSITIONS,
    val soundStageWidth: Float = 1.0f,
    val spatialStageWidth: Float = 1.0f,
    val soundStageCenterLock: Float = 0f,
    val hrtfMode: HrtfMode = HrtfMode.NATURAL_BALANCED,
    val spatialUiMode: SpatialUiMode = SpatialUiMode.MODERN,

    val reverbEnabled: Boolean = false,
    val reverbAmount: Float = 0f,
    val reverbPreset: String = "FLAT",
    val reverbPredelayMs: Float = 0f,
    val reverbWidth: Float = 1.0f,
    val reverbDamping: Float = 0.5f,
    val reverbRoomSize: Float = 0.5f,
    val reverbDecay: Float = 0.5f,
    val reverbPredelayMix: Float = 0.62f,
    val reverbCustomPresets: List<SavedReverbPreset> = emptyList(),

    // Replay Gain
    val replayGainEnabled: Boolean = false,
    val replayGainOption: ReplayGainOption = ReplayGainOption.APPLY_GAIN,
    val replayGainSource: ReplayGainSource = ReplayGainSource.TRACK,
    val replayGainPreamp: Float = 0f,

    // DVC (Direct Volume Control)
    val dvcEnabled: Boolean = true,
    val dvcBluetoothEnabled: Boolean = false,
    val rmsDvcEnabled: Boolean = false,
    val rmsLevelerEnabled: Boolean = false,
    val dvcMode: DvcMode = DvcMode.DAC,
    val dvcLevel: Float = 1f,
    val compensateDvcVolumeEnabled: Boolean = false,
    val dvcCompensationDb: Float = 3.5f,

    // USB
    val usbExclusiveEnabled: Boolean = false,
    val bitPerfectEnabled: Boolean = false,
    val monoEnabled: Boolean = false,

    // Bit-Perfect Unbypass
    val bitPerfectUnbypassEq: Boolean = false,
    val bitPerfectUnbypassResample: Boolean = false,
    val bitPerfectUnbypassSoxr: Boolean = false,
    val bitPerfectUnbypassReverb: Boolean = false,
    val bitPerfectUnbypass3DStage: Boolean = false,
    val bitPerfectUnbypassDithering: Boolean = false,
    val bitPerfectUnbypassFloat64: Boolean = false,
    val bitPerfectUnbypassLimiter: Boolean = false,

    // Sound Stage Presets
    val soundStagePresets: List<SoundStagePreset> = emptyList(),

    // Audio 3D Stage
    val audio3DStageEnabled: Boolean = false,
    val audio3DWidth: Float = 1.0f,
    val audio3DDepth: Float = 1.0f,
    val audio3DHeight: Float = 0.0f,
    val audio3DDistance: Float = 1.0f,
    val audio3DCenterFocus: Float = 0.0f,
    val audio3DRoomReflections: Float = 0.6f,
    val audio3DSpeakerPositions: List<Audio3DSpeakerPosition> = emptyList(),
    val audio3DPresets: List<Audio3DStagePreset> = emptyList(),

    // MMAP — enabled state is derived from outputMode == MMAP_EXCLUSIVE
    // mmapExclusiveEnabled field removed to avoid dual source-of-truth conflict
    val outputBufferMs: Int = 50,
    val outputBufferCount: Int = 2,   // slider/setter range is 2..4
    val postFadeBufferMs: Int = 0,
    val mmapRequestedBufferSizeFrames: Int = 512,  // Safer default for high-load DSP (Atmos/Hi-Res)

    // Limiter
    val softLimiterEnabled: Boolean = false,
    val limiterEnabled: Boolean = false,
    val limiterThresholdDb: Float = -1.0f,   // More headroom before knee engages
    val limiterAttackMs: Float = 0.5f,        // Slightly longer — avoids transient shaving
    val limiterReleaseMs: Float = 80f,        // Longer release = no micro-pumping
    // When true: no soft knee (sharp threshold right at the ceiling) and no
    // attack/release envelope smoothing (gain snaps instantly instead of
    // ramping over time) — i.e. a plain peak-only clamp, like a power-amp/
    // basic music player limiter, instead of the default "musical" limiter.
    val limiterHardModeEnabled: Boolean = false,

    // Dither
    val ditherEnabled: Boolean = false,
    val ditherType: DitherType = DitherType.SHAPED,
    val settingsLocked: Boolean = false,

    // Phase 2.1: Tempo/Speed
    val playbackSpeed: Float = 1.0f,
    val preservePitch: Boolean = true,

    // Phase 2.2: Crossfade
    val crossfadeDurationS: Int = 0,

    // Phase 2.7: Headroom Management
    val headroomManagementEnabled: Boolean = false,
    val noHeadroomGainEnabled: Boolean = true,

    // Phase 3.4: Hardware Volume
    val hardwareVolumeEnabled: Boolean = false,

    // Phase 3.5: Headphone Simulation
    val headphoneSimulationEnabled: Boolean = false,
    val headphoneSimulationProfile: AutoEqProfile? = null,

    // Phase 3.1: Custom USB Driver (Decision Point)
    val customUsbDriverEnabled: Boolean = false,

    // Phase 4.2: A/B Bypass
    val bypassAll: Boolean = false,

    // 5.1 / 7.1 Surround Simulator (Studio DSP > 5.1/7.1). Off by default: output is untouched.
    val surroundEnabled: Boolean = false,
    val surroundLayout: SurroundLayout = SurroundLayout.FIVE_ONE,
    val surroundMode: SurroundMode = SurroundMode.MOVIE,
    /** dB trim per speaker in [SurroundChannel] order: L R C SL SR BL BR SW. */
    val surroundChannelTrimsDb: List<Float> = DEFAULT_SURROUND_TRIMS_DB,
    val surroundActivePreset: String = "Default",
    /** Trims saved into the user slot ("Custom 1"); null = slot empty. */
    val surroundCustomTrimsDb: List<Float>? = null,
    val surroundCustomMode: SurroundMode = SurroundMode.CUSTOM,
    /** 360° move: on = the sound position below rebalances the speakers on top of the channel levels. */
    val surroundMoveEnabled: Boolean = false,
    /** Where the sound sits around the listener, degrees clockwise from straight ahead (0..360). */
    val surroundPositionAngleDeg: Float = SURROUND_POSITION_DEFAULT_ANGLE_DEG,
    /** 0.15 = close to the listener (even spread), 1 = out on the speaker ring (focused, wide). */
    val surroundPositionDistance: Float = SURROUND_POSITION_DEFAULT_DISTANCE,
    /** Upmix Lab: on = [surroundTune] replaces the matrix of the chosen surround mode. Off = the mode's own tuning. */
    val surroundTuneEnabled: Boolean = false,
    /** The user's Upmix Lab values; only used while [surroundTuneEnabled] is on. */
    val surroundTune: SurroundTuning? = null,
    /**
     * Headphone surround: the 5.1 / 7.1 mix is folded back to two ears with a head model, so it works on headphones,
     * earbuds and Bluetooth, where a real multichannel output does not exist. See [resolveSurroundBinauralChannels].
     */
    val surroundHeadphoneMode: Boolean = false,
    /** Smart steering: the upmix follows the song (centred voices to the centre, loose ambience to the surrounds). */
    val surroundSmartSteering: Boolean = false,
    val surroundSmartSteeringAmount: Float = SURROUND_SMART_DEFAULT_AMOUNT,
    /** Bass management: the main speakers are high-passed at the bass cutoff, the subwoofer carries the low end. */
    val surroundBassManagement: Boolean = false,
    /** Distance calibration: on = every speaker is delayed so all arrive together, from [surroundSpeakerDistancesM]. */
    val surroundCalibrationEnabled: Boolean = false,
    /** Distance in metres per speaker in [SurroundChannel] order: L R C SL SR BL BR SW. */
    val surroundSpeakerDistancesM: List<Float> = DEFAULT_SURROUND_DISTANCES_M,
    /** User slots "Custom 2".."Custom 4" ("Custom 1" stays in [surroundCustomTrimsDb]). */
    val surroundSlotPresets: List<SurroundSlotPreset> = emptyList(),
    /** Speaker index whose test noise is playing, -1 = none. Never saved. */
    val surroundTestChannel: Int = -1,
    /** True while the A/B button is held: plain stereo instead of the surround mix. Never saved. */
    val surroundHoldOriginal: Boolean = false,
    /** Audio upscaler (Studio DSP > Master): restores some of the highs a low-bitrate file lost. Off by default. */
    val audioUpscalerEnabled: Boolean = false,
    val audioUpscalerAmount: Float = AUDIO_UPSCALER_AMOUNT_DEFAULT,
    /** Where the file's own highs stop (Hz); the upscaler fills in above it. */
    val audioUpscalerCutoffHz: Float = AUDIO_UPSCALER_CUTOFF_DEFAULT_HZ,
    /** Stem Mixer page switch. Off = the song is played as it is. */
    val stemMixerEnabled: Boolean = false,
    /** Level per stem in dB, [StemChannel] order (Vocals, Drums, Bass, Guitar, Piano, Other). */
    val stemGainsDb: List<Float> = DEFAULT_STEM_GAINS_DB,
    /** Bit i set = stem i is muted. */
    val stemMuteMask: Int = 0,
    /** Bit i set = stem i is soloed; while any bit is set, every other stem is silent. */
    val stemSoloMask: Int = 0,
    /** Separation engine: Fast (SCNet, 4 stems) or Max (HTDemucs 6-stem). Decides which stems the mixer reads. */
    val stemQuality: StemQuality = StemQuality.FAST,
    /** Max only: one "Other + Guitar + Piano" strip instead of three, so Max can be mixed like the 4-stem Fast engine. */
    val stemCombineOther: Boolean = false,
    /** On = every new song starts separating by itself. Off = only when the user taps "Separate this song". */
    val stemAutoSeparate: Boolean = false
) {
    fun activeEffects(): List<String> = buildList {
        if (outputMode == OutputMode.HI_RES) add("MTK HiFi")
        if (outputMode == OutputMode.MMAP_EXCLUSIVE) add("MMAP Exclusive")
        add(if (highQualityResampler) "SOXR ${soxrQuality.displayName}" else "Cubic")
        if (preampEnabled && abs(preampDb) > 0.05f) add("Preamp")
        if (eqEnabled) {
            if (abs(eqMasterGainDb) > 0.05f) add("EQ Gain")
            if (autoEqEnabled && autoEqProfile != null && autoEqProfile.bands.isNotEmpty()) {
                add("AutoEQ")
            } else if (eqBands.any { it.enabled && abs(it.gainDb) > 0.05f }) {
                add(if (eqPhaseMode == EqPhaseMode.LINEAR_PHASE) "EQ (LP)" else "EQ")
            }
        }
        if (bassEnabled && abs(bassDb) > 0.05f) add("Bass")
        if (trebleEnabled && abs(trebleDb) > 0.05f) add("Treble")
        if (airEnabled && abs(airDb) > 0.05f) add("Air")
        if (dcBlockerEnabled) add("DC Block")
        if (balanceEnabled && abs(balance) > 0.01f) add("Balance")
        if (stereoExpansionEnabled && abs(stereoWidth - 1f) > 0.01f) add("Stereo")
        if (crossfeedEnabled) add("Crossfeed")
        if (spatialAudioEnabled) add("Spatial")
        if (soundStageEnabled) add("Soundstage")
        if (reverbEnabled && reverbAmount > 0.01f) add("Reverb")
        if (dvcEnabled) add("DVC")
        if (usbExclusiveEnabled) add("USB Direct")
        if (aiEqEnabled) add("AI EQ")
        if (headphoneSimulationEnabled) add("Sim")
        if (bitPerfectEnabled) add("Bit-Perfect")
        if (monoEnabled) add("Mono")
        if (surroundEnabled && !bypassAll && !bitPerfectEnabled && surroundLayout != SurroundLayout.STEREO) {
            add(
                when (surroundLayout) {
                    SurroundLayout.SEVEN_ONE -> "7.1 Surround"
                    SurroundLayout.FIVE_ONE -> "5.1 Surround"
                    else -> "Surround"
                }
            )
            if (surroundHeadphoneMode) add("Headphone Surround")
        }
        if (audioUpscalerEnabled && !bypassAll && !bitPerfectEnabled) add("Upscaler")
        if (float64Enabled) add("Float64")
        if (limiterEnabled) add("Limiter")
        if (noHeadroomGainEnabled) add("No Headroom Gain")
        if (ditherEnabled && ditherType != DitherType.NONE) add(ditherType.displayName)
    }
}

/** State of one Studio DSP stage (page): ON, OFF, or BYPASS when the whole chain or Bit-Perfect bypasses it. */
enum class DspStageState { ON, OFF, BYPASS }

/**
 * One state per Studio DSP page, in page order: EQ, Surround, Master, Reverb, Stems. A page is ON when something on
 * it is switched on, BYPASS when the whole chain (A/B bypass) or Bit-Perfect bypasses it, otherwise OFF.
 */
fun DspConfig.stageStates(): List<DspStageState> {
    val c = this
    fun stage(enabled: Boolean, bypassed: Boolean) = when {
        c.bypassAll || bypassed -> DspStageState.BYPASS
        enabled -> DspStageState.ON
        else -> DspStageState.OFF
    }
    return listOf(
        stage(c.eqEnabled || c.autoEqEnabled || c.aiEqEnabled, c.bitPerfectEnabled && !c.bitPerfectUnbypassEq),
        stage(c.surroundEnabled, c.bitPerfectEnabled),
        stage(c.bassEnabled || c.trebleEnabled || c.airEnabled || c.balanceEnabled || c.stereoExpansionEnabled || c.audioUpscalerEnabled, c.bitPerfectEnabled),
        stage(c.reverbEnabled, c.bitPerfectEnabled && !c.bitPerfectUnbypassReverb),
        stage(c.stemMixerEnabled, c.bitPerfectEnabled)
    )
}

/** True when at least one Studio DSP page is really processing audio. The Now Playing Equalizer icon is filled then. */
fun DspConfig.anyDspStageOn(): Boolean = stageStates().any { it == DspStageState.ON }

data class DspUiState(
    val config: DspConfig = DspConfig(),
    val customEqPresets: List<SavedEqPreset> = emptyList(),
    val autoEqQuery: String = "",
    val autoEqLoading: Boolean = false,
    val autoEqError: String? = null,
    val autoEqResults: List<AutoEqProfileSummary> = emptyList(),
    val currentHeadroomDb: Float = 0f,
    val currentLatencyFrames: Int = 0,
    val currentDitherType: String = "None",
    val currentEqMode: String = "IIR",
    val activeOutputDeviceLabel: String = "This Device",
    /** The route on its own (speaker, DAC, Bluetooth headset) - [activeOutputDeviceLabel] without the paired IEM. */
    val activeOutputRouteName: String = "This Device",
    /** IEM / headphone the user paired with the current output (e.g. the one plugged into a DAC); "" when none. */
    val activeTransducerName: String = "",
    /** True when the current output can have an IEM / headphone paired with it (not the built-in speaker or HDMI). */
    val outputAcceptsTransducer: Boolean = false,
    /** Channel count the audio output is really opened with right now (2 = stereo, 6 = 5.1, 8 = 7.1). */
    val surroundOutputChannels: Int = 2,
    /** True when the surround simulator is switched on but the output device refused a multichannel stream. */
    val surroundFallbackActive: Boolean = false
)

fun defaultEqBands(): List<ParametricEqBand> {
    val standardFreqs = listOf(31.25f, 62.5f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
    return standardFreqs.mapIndexed { index, freq ->
        ParametricEqBand(
            id = index,
            enabled = true,
            frequencyHz = freq,
            gainDb = 0f,
            q = 1.41f, // Q=1.41 is standard for 1-octave spacing to minimize overlap/muffling
            type = EqBandType.PEAKING // All peaking is standard for graphic EQ
        )
    }
}

fun getBuiltInEqPresets(): List<SavedEqPreset> {
    val standardFreqs = listOf(31.25f, 62.5f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
    fun buildPreset(name: String, gains: List<Float>): SavedEqPreset {
        val bands = gains.mapIndexed { index, gain ->
            ParametricEqBand(
                id = index,
                enabled = true,
                frequencyHz = standardFreqs[index],
                gainDb = gain,
                q = 1.41f,
                type = EqBandType.PEAKING
            )
        }
        return SavedEqPreset(name = name, bands = bands, preampDb = 0f)
    }

    return listOf(
        buildPreset("FLAT", List(10) { 0f }),
        buildPreset("BASS BOOST", listOf(6f, 5f, 4f, 2f, 1f, 0f, 0f, 0f, 0f, 0f)),
        buildPreset("TREBLE", listOf(0f, 0f, 0f, 0f, 0f, 1f, 2f, 4f, 5f, 6f)),
        buildPreset("ROCK", listOf(4f, 3f, 2f, 0f, -1f, -1f, 0f, 1f, 3f, 4f)),
        buildPreset("ELECTRONIC", listOf(5f, 4f, 2f, 0f, 0f, 2f, 1f, 3f, 5f, 6f)),
        buildPreset("POP", listOf(-2f, -1f, 0f, 2f, 4f, 4f, 2f, 0f, -1f, -2f)),
        buildPreset("CLASSICAL", listOf(5f, 4f, 3f, 2f, 0f, 0f, 0f, 2f, 4f, 5f)),
        buildPreset("JAZZ", listOf(4f, 3f, 1f, 2f, -2f, -2f, 0f, 1f, 3f, 4f)),
        buildPreset("DANCE", listOf(4f, 7f, 5f, 0f, 2f, 4f, 6f, 5f, 3f, 0f)),
        buildPreset("METAL", listOf(5f, 4f, 3f, 1f, 0f, 1f, 3f, 4f, 5f, 6f)),
        buildPreset("R&B", listOf(3f, 6f, 5f, 1f, -2f, -1f, 2f, 3f, 5f, 4f)),
        buildPreset("VOCAL", listOf(-2f, -3f, -3f, 1f, 4f, 4f, 3f, 1f, -1f, -2f)),
        buildPreset("ACOUSTIC", listOf(4f, 4f, 3f, 2f, 1f, 2f, 3f, 3f, 2f, 1f)),
        buildPreset("DEEP", listOf(7f, 5f, 3f, 1f, 0f, -1f, -2f, -3f, -4f, -5f)),
        buildPreset("BRIGHT", listOf(-5f, -4f, -3f, -2f, -1f, 1f, 3f, 5f, 7f, 8f))
    )
}
package com.beatraxus.app.engine.aieq

/**
 * Per-song AI EQ prediction. Ten gains in dB for 31 Hz ... 16 kHz ([AiEqKnowledge.BAND_FREQUENCIES]).
 *
 * Profiles live in [AiEqStore] (a small JSON file), NOT in the Room database, so saving one can never fail
 * because the song is missing from the `songs` table (cloud / streamed / add-on songs).
 */
data class AiEqProfile(
    val songId: String,
    val genre: String,
    val mood: String,
    val language: String,
    val gains: FloatArray,
    /** 0..1 - how much evidence the prediction is based on (audio measured > tags > guess). */
    val confidence: Float,
    val source: Source,
    /** Estimated tempo in BPM; 0 when it could not be measured reliably. */
    val bpm: Float = 0f,
    /** Estimated musical key such as "A minor"; empty when unknown. */
    val key: String = "",
    /** Measured loudness in LUFS; 0 when the audio was not measured. Limits how far an output's EQ may boost. */
    val lufs: Float = 0f,
    /** Measured dynamic range in dB; 0 when unknown. */
    val dynamicRangeDb: Float = 0f,
    /** Low-bitrate lossy file (little real treble): an output's EQ must not add air to it. */
    val lowBitrate: Boolean = false,
    /** Why this curve looks the way it does ("Too much energy around 6.3 kHz: -1.8 dB"); most important first. */
    val notes: List<String> = emptyList(),
    val version: Int = AiEqKnowledge.ENGINE_VERSION,
    val createdAt: Long = System.currentTimeMillis()
) {
    enum class Source { AUDIO, METADATA }

    init {
        require(gains.size == AiEqKnowledge.BAND_COUNT) { "AI EQ needs ${AiEqKnowledge.BAND_COUNT} gains" }
    }

    /** What the output-device merge needs to know about this recording ([AiEqBlend]). */
    fun blendTraits() = AiEqBlend.SongTraits(lufs = lufs, dynamicRangeDb = dynamicRangeDb, lowBitrate = lowBitrate)

    override fun equals(other: Any?): Boolean =
        other is AiEqProfile && songId == other.songId && genre == other.genre && mood == other.mood &&
            language == other.language && gains.contentEquals(other.gains) && source == other.source &&
            bpm == other.bpm && key == other.key &&
            version == other.version

    override fun hashCode(): Int {
        var h = songId.hashCode()
        h = 31 * h + gains.contentHashCode()
        h = 31 * h + version
        return h
    }
}

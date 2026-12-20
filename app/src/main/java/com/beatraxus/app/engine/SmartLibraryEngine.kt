package com.beatraxus.app.engine

import com.beatraxus.app.model.AiAnalysisEntity
import com.beatraxus.app.model.SongQualityEntity
import java.util.Locale
import kotlin.math.exp
import kotlin.math.sqrt

enum class EnergyLevel {
    HIGH, MEDIUM, LOW
}

data class SimilarSongResult(
    val songId: String,
    val similarityScore: Float // 0.0 to 1.0
)

data class QualityWarning(
    val title: String,
    val description: String,
    val isCritical: Boolean
)

object SmartLibraryEngine {

    /**
     * Filters songs for an auto-playlist matching a given mood or mood tag.
     */
    fun getSongsByMood(mood: String, analyses: List<AiAnalysisEntity>): List<String> {
        val targetLower = mood.lowercase()
        return analyses.filter { item ->
            item.mood.lowercase() == targetLower ||
                    item.moodTags.lowercase().split(",").any { it.trim() == targetLower }
        }.map { it.songId }
    }

    /**
     * Filters songs for an auto-playlist within a BPM range (e.g. 120-140 BPM for Workout).
     */
    fun getSongsByBpmRange(minBpm: Float, maxBpm: Float, analyses: List<AiAnalysisEntity>): List<String> {
        return analyses.filter { it.tempoBpm in minBpm..maxBpm }.map { it.songId }
    }

    /**
     * Filters songs by acoustic energy level (HIGH, MEDIUM, LOW).
     */
    fun getSongsByEnergy(energyLevel: EnergyLevel, analyses: List<AiAnalysisEntity>): List<String> {
        return analyses.filter { item ->
            when (energyLevel) {
                EnergyLevel.HIGH -> item.tempoBpm >= 120f || (item.bassScore > 0.40f && item.lufs > -10f)
                EnergyLevel.MEDIUM -> item.tempoBpm in 85f..120f
                EnergyLevel.LOW -> item.tempoBpm < 85f || item.mood == "Calm" || item.mood == "Sleep"
            }
        }.map { it.songId }
    }

    /**
     * Finds similar songs. The score blends what the song sounds like (loudness, dynamics, tone balance, stereo
     * width and tempo), the moods the AI gave it, and its genre. A part that
     * is unknown for either song is left out and the rest are re-weighted, so a song with no mood tags is not
     * punished for it.
     */
    fun findSimilarSongs(
        targetSongId: String,
        allAnalyses: List<AiAnalysisEntity>,
        topK: Int = 10
    ): List<SimilarSongResult> {
        val target = allAnalyses.find { it.songId == targetSongId } ?: return emptyList()

        val results = mutableListOf<SimilarSongResult>()
        for (candidate in allAnalyses) {
            if (candidate.songId == targetSongId) continue
            results.add(SimilarSongResult(candidate.songId, similarity(target, candidate).coerceIn(0.0f, 1.0f)))
        }

        return results.sortedByDescending { it.similarityScore }.take(topK)
    }

    internal fun similarity(a: AiAnalysisEntity, b: AiAnalysisEntity): Float {
        var total = 0f
        var weight = 0f

        // Sound: 1 for identical features, falling smoothly as they drift apart.
        val va = soundVector(a)
        val vb = soundVector(b)
        var sq = 0f
        for (i in va.indices) { val d = va[i] - vb[i]; sq += d * d }
        val rms = sqrt(sq / va.size)
        total += AUDIO_WEIGHT * exp(-(rms * rms) / (2f * AUDIO_SPREAD * AUDIO_SPREAD)); weight += AUDIO_WEIGHT

        // Moods: how much of the two mood lists is shared.
        val ma = moodSet(a)
        val mb = moodSet(b)
        if (ma.isNotEmpty() && mb.isNotEmpty()) {
            total += MOOD_WEIGHT * (ma.intersect(mb).size.toFloat() / ma.union(mb).size); weight += MOOD_WEIGHT
        }

        // Genre: same main genre = 1, one genre shared with the other's second genre = 0.5.
        val ga = a.genre.trim().lowercase()
        val gb = b.genre.trim().lowercase()
        if (ga.isNotEmpty() && gb.isNotEmpty() && ga != "unknown" && gb != "unknown") {
            val sa = a.secondaryGenre?.trim()?.lowercase()
            val sb = b.secondaryGenre?.trim()?.lowercase()
            val g = when {
                ga == gb -> 1f
                ga == sb || gb == sa -> 0.5f
                else -> 0f
            }
            total += GENRE_WEIGHT * g; weight += GENRE_WEIGHT
        }
        return if (weight <= 0f) 0f else total / weight
    }

    private fun moodSet(e: AiAnalysisEntity): Set<String> =
        e.moodTags.split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()

    private const val AUDIO_WEIGHT = 0.60f
    private const val MOOD_WEIGHT = 0.25f
    private const val GENRE_WEIGHT = 0.15f
    private const val AUDIO_SPREAD = 0.25f

    /**
     * Evaluates audio quality indicators and generates warnings for low bitrate, digital clipping, or dynamic compression.
     */
    fun getQualityWarnings(
        quality: SongQualityEntity?,
        analysis: AiAnalysisEntity?
    ): List<QualityWarning> {
        val warnings = mutableListOf<QualityWarning>()

        if (quality != null) {
            if (quality.bitrateKbps in 1..127) {
                warnings.add(
                    QualityWarning(
                        title = "Low Bitrate (${quality.bitrateKbps} kbps)",
                        description = "Lossy compression artifacting may reduce high-frequency detail.",
                        isCritical = true
                    )
                )
            }
            if (quality.clippedSamplePct > 0.5f || quality.truePeakDb > 0.1f) {
                warnings.add(
                    QualityWarning(
                        title = "Digital Clipping Detected",
                        description = "${String.format(Locale.US, "%.2f", quality.clippedSamplePct)}% clipped samples (True Peak: ${String.format(
                            Locale.US, "%.1f", quality.truePeakDb)} dBFS).",
                        isCritical = true
                    )
                )
            }
            if (quality.dynamicRange in 0.1f..6.0f) {
                warnings.add(
                    QualityWarning(
                        title = "Loudness War Compression",
                        description = "Low dynamic range (${String.format(Locale.US, "%.1f", quality.dynamicRange)} dB) indicates heavy peak limiting.",
                        isCritical = false
                    )
                )
            }
        } else if (analysis != null) {
            if (analysis.dynamicRange in 0.1f..6.0f) {
                warnings.add(
                    QualityWarning(
                        title = "Low Dynamic Range",
                        description = "Dynamic range is ${String.format(Locale.US, "%.1f", analysis.dynamicRange)} dB.",
                        isCritical = false
                    )
                )
            }
        }

        return warnings
    }

    /**
     * 0..1 features of how a song sounds. The old vector also held 8 EQ-curve values, but the analysis no longer
     * produces an EQ (those columns are 0 for every new song), so they only watered the comparison down.
     */
    private fun soundVector(e: AiAnalysisEntity): FloatArray {
        return floatArrayOf(
            ((e.lufs + 30f) / 30f).coerceIn(0f, 1f),
            (e.dynamicRange / 30f).coerceIn(0f, 1f),
            e.bassScore.coerceIn(0f, 1f),
            e.midScore.coerceIn(0f, 1f),
            e.trebleScore.coerceIn(0f, 1f),
            (e.stereoWidth / 2f).coerceIn(0f, 1f),
            (e.tempoBpm / 200f).coerceIn(0f, 1f)
        )
    }
}

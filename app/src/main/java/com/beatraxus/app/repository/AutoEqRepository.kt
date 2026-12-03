package com.beatraxus.app.repository

import android.content.Context
import com.beatraxus.app.model.AutoEqProfile
import com.beatraxus.app.model.AutoEqProfileSummary
import com.beatraxus.app.model.EqBandType
import com.beatraxus.app.model.ParametricEqBand
import org.json.JSONArray
import java.util.Locale

class AutoEqRepository(private val context: Context) {

    // Loaded once and cached — no network calls
    // The measured AutoEq list plus a small file of ESTIMATED curves for popular models it lacks (boAt, Noise,
    // Boult, pTron, Oppo Enco, realme...). A measured entry always wins over an estimated one with the same name.
    private val profiles: List<AutoEqProfile> by lazy {
        val measured = loadFromAssets("autoeq_profiles.json")
        val known = measured.mapTo(HashSet()) { it.name.lowercase(Locale.US) }
        val estimated = loadFromAssets("autoeq_extra_profiles.json").filter { known.add(it.name.lowercase(Locale.US)) }
        (measured + estimated).sortedBy { it.name.lowercase(Locale.US) }
    }

    fun searchProfiles(query: String, limit: Int = 10000): List<AutoEqProfileSummary> {
        val normalized = query.trim().lowercase(Locale.US)
        if (normalized.isBlank()) return profiles.map {
            AutoEqProfileSummary(it.name, it.relativePath, it.source, it.bands, it.inEar)
        }.take(limit)

        return profiles
            .filter { it.name.lowercase(Locale.US).contains(normalized) }
            .map { AutoEqProfileSummary(it.name, it.relativePath, it.source, it.bands, it.inEar) }
            .take(limit)
    }

    // Returns immediately — no suspend needed since it's from assets (fast)
    fun loadProfile(summary: AutoEqProfileSummary): AutoEqProfile {
        return profiles.firstOrNull { it.name == summary.name }
            ?: AutoEqProfile(name = summary.name, relativePath = summary.relativePath)
    }

    private fun loadFromAssets(fileName: String): List<AutoEqProfile> {
        return try {
            val json = context.assets.open(fileName)
                .bufferedReader().use { it.readText() }
            val array = JSONArray(json)
            val result = mutableListOf<AutoEqProfile>()
            for (i in 0 until array.length()) {
                try {
                    val obj = array.getJSONObject(i)
                    val bandsArray = obj.getJSONArray("bands")
                    val bands = List(bandsArray.length()) { j ->
                        val band = bandsArray.getJSONObject(j)
                        ParametricEqBand(
                            id = j,
                            enabled = true,
                            frequencyHz = band.optDouble("freq", 0.0).toFloat(),
                            gainDb = band.optDouble("gain", 0.0).toFloat(),
                            q = band.optDouble("q", 1.0).toFloat(),
                            // Newer entries mark shelf filters ("LS" / "HS"); older ones are all peaking.
                            type = when (band.optString("type")) {
                                "LS" -> EqBandType.LOW_SHELF
                                "HS" -> EqBandType.HIGH_SHELF
                                else -> EqBandType.PEAKING
                            }
                        )
                    }
                    result.add(
                        AutoEqProfile(
                            name = obj.optString("name", "Unknown"),
                            source = "LOCAL",
                            relativePath = obj.optString("name", ""),
                            preampDb = obj.optDouble("preampDb", 0.0).toFloat(),
                            bands = bands,
                            inEar = obj.optString("cat") == "in-ear"
                        )
                    )
                } catch (e: Exception) {
                    // Skip malformed entries
                    continue
                }
            }
            result
        } catch (e: Exception) {
            emptyList()
        }
    }
}

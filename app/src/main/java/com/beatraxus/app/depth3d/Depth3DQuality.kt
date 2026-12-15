package com.beatraxus.app.depth3d

/**
 * AI quality of the depth model: the size of the picture it is given. Both sides are multiples of 14 (the model's
 * patch size). A larger input gives finer depth edges and takes longer.
 */
enum class Depth3DQuality(val label: String, val inputWidth: Int, val inputHeight: Int) {
    PERFORMANCE("Performance", 252, 140),
    BALANCED("Balanced", 448, 252),
    QUALITY("Quality", 518, 294);

    companion object {
        const val PREF_KEY = "video_depth3d_quality"

        fun fromName(name: String?): Depth3DQuality = entries.firstOrNull { it.name == name } ?: BALANCED
    }
}

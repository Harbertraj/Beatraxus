package com.beatraxus.app.depth3d

/**
 * How the depth map is shown. [CINEMA] and [PARALLAX] are made for the phone's own screen. The other three are
 * stereoscopic formats that only look 3D on matching equipment: a 3D display or viewer for [SBS] and
 * [TOP_AND_BOTTOM], red/cyan glasses for [ANAGLYPH].
 */
enum class Depth3DMode(val label: String, val stereoscopic: Boolean, val shaderId: Int) {
    CINEMA("Cinema 3D", false, 0),
    PARALLAX("Motion Parallax", false, 1),
    SBS("Side-by-Side", true, 2),
    TOP_AND_BOTTOM("Top-and-Bottom", true, 3),
    ANAGLYPH("Anaglyph", true, 4);

    companion object {
        fun fromName(name: String?): Depth3DMode = entries.firstOrNull { it.name == name } ?: CINEMA
    }
}

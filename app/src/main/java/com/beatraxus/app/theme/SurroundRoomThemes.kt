package com.beatraxus.app.theme

import androidx.compose.ui.graphics.Color

/**
 * Colours of the Surround room (Studio DSP > Surround, and the preview in Settings > Surround Screen).
 *
 * A room is described by three colours: the [wall] (far wall, the lightest big surface), the [floor] and the [rib]
 * (the thin light lines on the side walls). Ceiling, side walls and seats are derived from them, so every preset
 * stays consistent and a new one is a single line in [all]. The accent / glow colour is still the user's own.
 */
class SurroundRoomTheme(val id: String, val name: String, wallArgb: Long, floorArgb: Long, ribArgb: Long) {
    val wall = Color(wallArgb)
    val floor = Color(floorArgb)
    val rib = Color(ribArgb)

    val base = wall.scale(0.19f)          // behind everything
    val ceilingTop = wall.scale(0.28f)
    val ceilingBottom = wall.scale(0.68f)
    val wallTop = wall.scale(0.68f)
    val wallBottom = wall
    val sideEdge = wall.scale(0.26f)      // outer edge of a side wall
    val sideLit = wall.scale(0.75f)       // edge next to the far wall
    val floorFar = floor.scale(0.60f)
    val floorMid = floor
    val floorNear = floor.scale(0.45f)
    val seatBackTop = wall.scale(1.55f)
    val seatBackBottom = wall.scale(0.76f)
    val seatCushionTop = wall.scale(1.18f)
    val seatCushionBottom = wall.scale(0.58f)
    val body = wall.scale(0.72f)          // listener's body and head

    companion object {
        const val DEFAULT_ID = "dark"

        val all: List<SurroundRoomTheme> = listOf(
            SurroundRoomTheme("dark", "Dark", 0xFF1B2535, 0xFF162233, 0xFF78AADC),
            SurroundRoomTheme("studio", "Studio", 0xFF2B3340, 0xFF202833, 0xFF8FA6C4),
            SurroundRoomTheme("living", "Living Room", 0xFF3A2A1E, 0xFF3B2616, 0xFFD9A066),
            SurroundRoomTheme("cinema", "Red Cinema", 0xFF3A1218, 0xFF2A0E12, 0xFFE05A5A),
            SurroundRoomTheme("midnight", "Midnight", 0xFF14214A, 0xFF101A3A, 0xFF6C8CFF),
            SurroundRoomTheme("forest", "Forest", 0xFF14301F, 0xFF10261A, 0xFF6FD08C),
            SurroundRoomTheme("ocean", "Ocean", 0xFF0F3440, 0xFF0C2A35, 0xFF5AD1E0),
            SurroundRoomTheme("sunset", "Sunset", 0xFF40203A, 0xFF2F1A2E, 0xFFFF8A5B),
            SurroundRoomTheme("concert", "Concert Hall", 0xFF351822, 0xFF2C1A12, 0xFFE3B65A),
            SurroundRoomTheme("club", "Neon Club", 0xFF2A1250, 0xFF1E0E3A, 0xFFC26BFF),
            SurroundRoomTheme("graphite", "Graphite", 0xFF23262B, 0xFF1A1C20, 0xFFB0B6C0),
            SurroundRoomTheme("arctic", "Arctic", 0xFF2A4558, 0xFF20384A, 0xFFA6E3FF)
        )

        val ids: Set<String> = all.map { it.id }.toSet()

        /** The room for a saved id; an unknown id (for example from a newer shared theme) falls back to Dark. */
        fun resolve(id: String?): SurroundRoomTheme = all.firstOrNull { it.id == id } ?: all.first()
    }
}

private fun Color.scale(f: Float) = Color(
    red = (red * f).coerceIn(0f, 1f),
    green = (green * f).coerceIn(0f, 1f),
    blue = (blue * f).coerceIn(0f, 1f),
    alpha = alpha
)

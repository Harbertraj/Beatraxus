package com.beatraxus.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.beatraxus.app.model.LrcLine
import com.beatraxus.app.model.WordTiming
import com.beatraxus.app.model.LyricDesign
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Display text for each [LyricDesign], shown in Settings > Lyrics Subtitle. */
data class LyricDesignInfo(val name: String, val description: String, val color: Color)

fun LyricDesign.info(): LyricDesignInfo = when (this) {
    LyricDesign.CLASSIC -> LyricDesignInfo(
        "Classic", "The original look: white words fill in as they are sung.", Color.White
    )
    LyricDesign.SPECTRAL_INK -> LyricDesignInfo(
        "Spectral Ink", "Every letter fills like liquid with its own slice of the live spectrum, so bass lights the first letters and treble the last. The ink is the exact opposite colour of the album art.", Color(0xFFB9A8FF)
    )
    LyricDesign.SHOCKWAVE -> LyricDesignInfo(
        "Shockwave", "Each kick sends a ring through the line. Letters jump, split into red and cyan, and every sung word bursts into sparks.", Color(0xFFFF9EC7)
    )
    LyricDesign.SUSTAIN_STRETCH -> LyricDesignInfo(
        "Sustain Stretch", "Held notes stretch and wobble like vibrato, with a live wire growing under them. Short words barely move.", Color(0xFF8EF5DF)
    )
    LyricDesign.SOUNDSTAGE -> LyricDesignInfo(
        "3D Soundstage", "Lyrics sit in a 3D room. The line slides with the stereo position of the sound, leaves reverb echoes and a glowing source moves along the floor.", Color(0xFFFFC38A)
    )
    LyricDesign.WAVEFORM_RIBBON -> LyricDesignInfo(
        "Waveform Ribbon", "The words ride the real waveform of the song and tilt along its slope, as if printed on a vibrating string.", Color(0xFF9AD7FF)
    )
}

/** Colour of the sung (filled) part of the current line. */
fun LyricDesign.fillColor(): Color = info().color

private fun lineEnd(line: LrcLine): Long {
    val last = line.wordTimings?.lastOrNull()
    return if (last != null) last.startTime + last.duration else line.startTime + 3000L
}

/**
 * Per-design motion for one lyric line. It runs inside graphicsLayer, so the live playback position and the
 * [LyricSignal] are read at layer time and nothing recomposes per frame. Without a [signal] (reactive mode off, or
 * nothing playing) each design falls back to a gentle motion that follows the song timeline only.
 */
fun Modifier.lyricDesignMotion(
    design: LyricDesign,
    isCurrent: Boolean,
    distance: Int,
    line: LrcLine,
    progressMs: () -> Long,
    signal: LyricSignal? = null,
    /** The design is drawn letter by letter by [DesignLyricText]; no whole-line motion on top. */
    perLetter: Boolean = false,
    /** The line comes before the current one. */
    isPast: Boolean = false
): Modifier {
    if (design == LyricDesign.CLASSIC || perLetter) return this
    return graphicsLayer {
        val t = progressMs()
        signal?.frame?.floatValue // new audio frame -> redraw this layer
        val beat = signal?.beat?.floatValue ?: 0f
        val bass = signal?.bass?.floatValue ?: 0f
        val mid = signal?.mid?.floatValue ?: 0f
        when (design) {
            LyricDesign.SPECTRAL_INK -> if (isCurrent) {
                val s = 1f + 0.03f * bass + 0.02f * beat
                scaleX = s
                scaleY = s
            }
            LyricDesign.SHOCKWAVE -> if (isCurrent) {
                val dt = (t - line.startTime).coerceAtLeast(0L)
                var sc = 1f + 0.06f * beat
                if (dt < 450L) {
                    val k = 1f - dt / 450f
                    sc += 0.10f * k * k
                }
                scaleX = sc
                scaleY = sc
                translationY = -beat * 5f * density
            }
            LyricDesign.SUSTAIN_STRETCH -> if (isCurrent && t in line.startTime until lineEnd(line)) {
                val word = line.wordTimings?.firstOrNull { t >= it.startTime && t < it.startTime + it.duration }
                val held = word?.let { ((it.duration - 400L) / 1600f).coerceIn(0f, 1f) } ?: 0f
                scaleX = 1f + held * (0.15f * (0.55f + 0.45f * sin(t / 90f)) + 0.05f * mid)
                translationY = sin(t / 45f) * held * (1.5f + 5f * mid) * density
                rotationZ = sin(t / 70f) * held * (0.4f + 1.2f * mid)
            }
            LyricDesign.SOUNDSTAGE -> {
                cameraDistance = 14f * density
                // Real stereo position when the music is analysed, a slow sway otherwise.
                val p = if (signal != null) signal.pan.floatValue else sin(t / 1800f)
                if (isCurrent) {
                    translationX += p * 16f * density
                    rotationY = p * 12f
                    val s = 1f + 0.02f * bass
                    scaleX = s
                    scaleY = s
                } else {
                    // Every line that is not playing, above or below, is the same size and brightness (the list sets
                    // the brightness); only a light tilt and sway tell the room's depth.
                    val d = distance.coerceIn(1, 4)
                    scaleX = 1.08f
                    scaleY = 1.08f
                    if (isPast) {
                        translationY = -6f * density
                    } else {
                        rotationX = -3f * d
                        translationX += -p * 4f * density * d.coerceAtMost(3)
                    }
                }
            }
            LyricDesign.WAVEFORM_RIBBON -> if (isCurrent) {
                val amp = 2f + 4f * mid + 2f * bass
                translationY += sin(t / 900f) * amp * density
                rotationZ = cos(t / 1000f) * (0.3f + 0.8f * mid)
            } else {
                translationY += sin(t / 1200f + distance) * 1.5f * density
            }
            else -> Unit
        }
    }
}

/**
 * Colour Spectral Ink fills with, taken from the playing song's album art (see [complementaryInkColor]).
 * Null when the song has no usable art; Spectral Ink then keeps its original rainbow.
 */
val LocalLyricInkColor = compositionLocalOf<Color?> { null }

/** Hue (0..360), saturation (0..1) and lightness (0..1) of [c]. Plain Kotlin, so it also runs in unit tests. */
internal fun colorHsl(c: Color): FloatArray {
    val r = c.red
    val g = c.green
    val b = c.blue
    val mx = max(r, max(g, b))
    val mn = min(r, min(g, b))
    val l = (mx + mn) / 2f
    val d = mx - mn
    if (d < 1e-6f) return floatArrayOf(0f, 0f, l)
    val s = (d / (1f - abs(2f * l - 1f))).coerceIn(0f, 1f)
    val sector = when (mx) {
        r -> ((g - b) / d) % 6f
        g -> (b - r) / d + 2f
        else -> (r - g) / d + 4f
    }
    return floatArrayOf(((sector * 60f) % 360f + 360f) % 360f, s, l)
}

/**
 * The exact opposite of an album-art colour: the same colour turned 180 degrees round the colour wheel, so the lyric
 * fill always contrasts with the cover it sits on. Saturation is kept high enough to stay vivid on the dark lyric
 * background. A grey cover has no hue to oppose, so it stays neutral instead of getting an invented colour.
 */
fun complementaryInkColor(art: Color): Color {
    val hsl = colorHsl(art)
    val hue = (hsl[0] + 180f) % 360f
    val sat = if (hsl[1] < 0.10f) hsl[1] else hsl[1].coerceIn(0.55f, 1f)
    return Color.hsl(hue, sat, 0.58f)
}

/**
 * Spectral Ink colours across a line. With an album-art [ink] colour it is one hue whose brightness follows the live
 * spectrum; without it, the original violet to cyan sweep.
 */
fun spectralInkColors(signal: LyricSignal?, alpha: Float, shift: Float = 0f, ink: Color? = null): List<Color> {
    val hs = ink?.let { colorHsl(it) }
    return List(6) { i ->
        val f = i / 5f
        val b = signal?.bandAt(f) ?: 0.4f
        if (hs != null) Color.hsv(hs[0], hs[1].coerceIn(0f, 1f), 0.78f + 0.22f * b, alpha)
        else Color.hsv(((255f + 105f * f + shift) % 360f + 360f) % 360f, 0.42f + 0.25f * b, 1f, alpha)
    }
}

/** Design chooser: a row of chips plus a one-line description of the selected design. */
@Composable
fun LyricDesignPicker(selected: LyricDesign, onSelect: (LyricDesign) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Lyric design", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LyricDesign.entries.forEach { design ->
                val info = design.info()
                val isSelected = design == selected
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isSelected) info.color.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.06f),
                    border = BorderStroke(1.dp, if (isSelected) info.color else Color.White.copy(alpha = 0.12f)),
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onSelect(design) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(info.color))
                        Text(info.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        val current = selected.info()
        Text(current.description, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, lineHeight = 18.sp)
        Text(
            "Live preview",
            color = Color.White.copy(alpha = 0.35f), fontSize = 11.sp
        )
        LyricDesignPreview(selected, Modifier.padding(vertical = 14.dp))
    }
}

internal val PREVIEW_LINE = LrcLine(
    startTime = 0L,
    text = "Feel the bass climb under my skin",
    wordTimings = listOf(
        WordTiming(0L, 500L, "Feel"), WordTiming(500L, 300L, "the"), WordTiming(800L, 500L, "bass"),
        WordTiming(1300L, 600L, "climb"), WordTiming(1900L, 500L, "under"), WordTiming(2400L, 300L, "my"),
        WordTiming(2700L, 1900L, "skin")
    )
)

package com.beatraxus.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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

/** Display text for each [LyricDesign], shown in Settings > Lyric Style. */
data class LyricDesignInfo(val name: String, val description: String, val color: Color)

fun LyricDesign.info(): LyricDesignInfo = when (this) {
    LyricDesign.CLASSIC -> LyricDesignInfo(
        "Classic", "The original look: white words fill in as they are sung.", Color.White
    )
    LyricDesign.SPECTRAL_INK -> LyricDesignInfo(
        "Liquid Ink", "Ink in the colour of the album art pours into the letters as they are sung, with a moving wave at its front and a wet shine that brightens on the beat. The ink never leaves the letters.", Color(0xFFB9A8FF)
    )
    LyricDesign.SHOCKWAVE -> LyricDesignInfo(
        "Shockwave", "Each kick sends a ring through the line. Letters jump, split into red and cyan, and every sung word bursts into sparks.", Color(0xFFFF9EC7)
    )
    LyricDesign.SUSTAIN_STRETCH -> LyricDesignInfo(
        "Sustain Lift", "The letters of a held word float up one by one and ride a soft crest, over a gentle light and a line that grows with the note.", Color(0xFF8EF5DF)
    )
    LyricDesign.SOUNDSTAGE -> LyricDesignInfo(
        "3D Soundstage", "Lyrics sit in a 3D room in the colour of the album art. The line slides with the stereo position of the sound, leaves reverb echoes and a glowing source moves along the floor.", Color(0xFFFFC38A)
    )
    LyricDesign.WAVEFORM_RIBBON -> LyricDesignInfo(
        "Waveform Ribbon", "A silk ribbon shaped by the live sound flows under the words. It takes colour as they are sung, and a ripple of light moves with the voice.", Color(0xFF9AD7FF)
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
    isPast: Boolean = false,
    /** 3D Soundstage: the current line does not move or turn with the sound source. */
    stageStill: Boolean = false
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
            LyricDesign.SOUNDSTAGE -> {
                cameraDistance = 14f * density
                // Real stereo position when the music is analysed, a slow sway otherwise.
                // Zero when disconnected: the ball follows this same stereo position, so using it would still tie them together.
                val p = if (stageStill) 0f else if (signal != null) signal.pan.floatValue else sin(t / 1800f)
                if (isCurrent) {
                    translationX += p * 16f * density
                    rotationY = p * 12f
                    rotationX = 9f // leans back like a standing sign: the 3D look of the current line
                    // Smaller than the other lines' 1.08: the 3D sides and glow make it read larger. No bass pulse.
                    scaleX = 0.95f
                    scaleY = 0.95f
                } else {
                    // Every line that is not playing, above or below, is the same size and brightness (the list sets
                    // the brightness); only a fixed light tilt tells the room's depth. Only the ACTIVE line follows the
                    // sound-source ball (stereo pan), so the lines below it stay still instead of swaying with it.
                    val d = distance.coerceIn(1, 4)
                    scaleX = 1.08f
                    scaleY = 1.08f
                    if (isPast) {
                        translationY = -6f * density
                    } else {
                        rotationX = -3f * d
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
 * Colour Spectral Ink fills with, taken from the playing song's album art (see [albumMatchColor]).
 * Null when the song has no usable art; Spectral Ink then keeps its original rainbow.
 */
val LocalLyricInkColor = compositionLocalOf<Color?> { null }

/** Liquid Ink and Waveform Ribbon: add a touch of white to the words of the current line that are not filled yet. */
val LocalLyricInkBrightUnsung = compositionLocalOf { false }

/** Brightness of Liquid Ink's unfilled words on the current line. */
internal fun inkUnsungAlpha(bright: Boolean): Float = if (bright) 0.42f else 0.32f

/** Below this saturation an ink colour counts as white/grey: it has no hue, so it is drawn bright instead of tinted. */
internal const val NEUTRAL_INK_SAT = 0.10f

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
    val sat = if (hsl[1] < NEUTRAL_INK_SAT) hsl[1] else hsl[1].coerceIn(0.55f, 1f)
    return Color.hsl(hue, sat, 0.58f)
}

/**
 * The album-art colour itself, made soft and light for the dark lyric screen: the same hue, saturation kept in a
 * pleasant range. Spectral Ink and the 3D Soundstage take their colour from it, so both match the cover. A grey
 * cover has no hue, so it stays neutral instead of getting an invented colour.
 */
fun albumMatchColor(art: Color): Color {
    val hsl = colorHsl(art)
    val sat = if (hsl[1] < NEUTRAL_INK_SAT) hsl[1] else hsl[1].coerceIn(0.5f, 0.9f)
    return Color.hsl(hsl[0], sat, 0.62f)
}

/**
 * The album colour for the 3D Soundstage (ball, floor, echoes and the lyric itself), set by the Now Playing screen.
 * Null when the song has no usable cover: the stage then keeps its warm amber.
 */
val LocalLyricAlbumColor = compositionLocalOf<Color?> { null }

/** [tint] (an [albumMatchColor]) at the given [light]ness, or [fallback] when there is no album colour. */
internal fun albumTone(tint: Color?, light: Float, fallback: Color): Color {
    if (tint == null) return fallback
    val hsl = colorHsl(tint)
    return Color.hsl(hsl[0], hsl[1], light)
}

/**
 * Spectral Ink colours across a line. With an album-art [ink] colour it is one hue whose brightness follows the live
 * spectrum; without it, the original violet to cyan sweep.
 */
fun spectralInkColors(signal: LyricSignal?, alpha: Float, shift: Float = 0f, ink: Color? = null): List<Color> {
    val hs = ink?.let { colorHsl(it) }
    // White ink (setting off, or no cover) is plain white; there is no hue for the spectrum to brighten.
    if (hs != null && hs[1] < NEUTRAL_INK_SAT) return List(6) { Color.White.copy(alpha = alpha) }
    return List(6) { i ->
        val f = i / 5f
        val b = signal?.bandAt(f) ?: 0.4f
        if (hs != null) Color.hsv(hs[0], hs[1].coerceIn(0f, 1f), 0.78f + 0.22f * b, alpha)
        else Color.hsv(((255f + 105f * f + shift) % 360f + 360f) % 360f, 0.42f + 0.25f * b, 1f, alpha)
    }
}

/** Design chooser: a grid of cards (three per row) plus a panel that describes the selected design. */
@Composable
fun LyricDesignPicker(selected: LyricDesign, onSelect: (LyricDesign) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LyricDesign.entries.chunked(3).forEach { rowItems ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                rowItems.forEach { design ->
                    LyricDesignCard(design, design == selected, { onSelect(design) }, Modifier.weight(1f))
                }
                repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        val info = selected.info()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.04f))
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(Modifier.width(3.dp).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(info.color))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(info.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(info.description, color = Color.White.copy(alpha = 0.62f), fontSize = 12.sp, lineHeight = 18.sp)
            }
        }
    }
}

@Composable
private fun LyricDesignCard(design: LyricDesign, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val info = design.info()
    val borderColor by animateColorAsState(
        if (selected) info.color else Color.White.copy(alpha = 0.10f), label = "designBorder"
    )
    val fillColor by animateColorAsState(
        if (selected) info.color.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.05f), label = "designFill"
    )
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .height(66.dp)
            .clip(shape)
            .background(fillColor)
            .border(if (selected) 1.5.dp else 1.dp, borderColor, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(info.color))
        Spacer(Modifier.height(7.dp))
        Text(
            info.name,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.78f),
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 2
        )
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

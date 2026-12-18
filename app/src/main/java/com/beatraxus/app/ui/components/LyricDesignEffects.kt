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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.beatraxus.app.model.LrcLine
import com.beatraxus.app.model.LyricDesign
import kotlin.math.cos
import kotlin.math.sin

/** Display text for each [LyricDesign], shown in Settings > Lyrics Subtitle. */
data class LyricDesignInfo(val name: String, val description: String, val color: Color)

fun LyricDesign.info(): LyricDesignInfo = when (this) {
    LyricDesign.CLASSIC -> LyricDesignInfo(
        "Classic", "The original look: white words fill in as they are sung.", Color.White
    )
    LyricDesign.SPECTRAL_INK -> LyricDesignInfo(
        "Spectral Ink", "Sung words fill with glowing violet ink instead of plain white.", Color(0xFFB9A8FF)
    )
    LyricDesign.SHOCKWAVE -> LyricDesignInfo(
        "Shockwave", "Every new line punches in with a quick pop and a pink glow.", Color(0xFFFF9EC7)
    )
    LyricDesign.SUSTAIN_STRETCH -> LyricDesignInfo(
        "Sustain Stretch", "Held words stretch and wobble like a voice with vibrato. Short words barely move.", Color(0xFF8EF5DF)
    )
    LyricDesign.SOUNDSTAGE -> LyricDesignInfo(
        "3D Soundstage", "Lines sit in a 3D room: the current one sways side to side, the others tilt away.", Color(0xFFFFC38A)
    )
    LyricDesign.WAVEFORM_RIBBON -> LyricDesignInfo(
        "Waveform Ribbon", "The current line rides a gentle wave, as if printed on a vibrating string.", Color(0xFF9AD7FF)
    )
}

/** Colour of the sung (filled) part of the current line. */
fun LyricDesign.fillColor(): Color = info().color

private fun lineEnd(line: LrcLine): Long {
    val last = line.wordTimings?.lastOrNull()
    return if (last != null) last.startTime + last.duration else line.startTime + 3000L
}

/**
 * Per-design motion for one lyric line. It runs inside graphicsLayer, so the live playback position is read
 * at layer time and nothing recomposes per frame. The effects follow the song timeline (line and word timing);
 * they do not read the audio signal.
 */
fun Modifier.lyricDesignMotion(
    design: LyricDesign,
    isCurrent: Boolean,
    distance: Int,
    line: LrcLine,
    progressMs: () -> Long
): Modifier {
    if (design == LyricDesign.CLASSIC || design == LyricDesign.SPECTRAL_INK) return this
    return graphicsLayer {
        val t = progressMs()
        when (design) {
            LyricDesign.SHOCKWAVE -> if (isCurrent) {
                val dt = (t - line.startTime).coerceAtLeast(0L)
                if (dt < 450L) {
                    val k = 1f - dt / 450f
                    val pop = 1f + 0.10f * k * k
                    scaleX = pop
                    scaleY = pop
                }
            }
            LyricDesign.SUSTAIN_STRETCH -> if (isCurrent && t in line.startTime until lineEnd(line)) {
                val word = line.wordTimings?.firstOrNull { t >= it.startTime && t < it.startTime + it.duration }
                val held = word?.let { ((it.duration - 400L) / 1600f).coerceIn(0f, 1f) } ?: 0f
                scaleX = 1f + 0.07f * held * (0.5f + 0.5f * sin(t / 90f))
            }
            LyricDesign.SOUNDSTAGE -> {
                cameraDistance = 14f * density
                if (isCurrent) {
                    val sway = sin(t / 1800f)
                    translationX += sway * 14f * density
                    rotationY = sway * 8f
                } else {
                    val d = distance.coerceAtMost(4)
                    rotationX = -6f * d
                    val s = 1f - 0.03f * d
                    scaleX = s
                    scaleY = s
                }
            }
            LyricDesign.WAVEFORM_RIBBON -> if (isCurrent) {
                translationY += sin(t / 220f) * 5f * density
                rotationZ = cos(t / 220f) * 0.8f
            }
            else -> Unit
        }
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
            "Sample line",
            color = Color.White.copy(alpha = 0.35f), fontSize = 11.sp
        )
        Text(
            "Feel the bass climb under my skin",
            color = current.color, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold
        )
    }
}

package com.beatraxus.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.beatraxus.app.model.LrcLine
import com.beatraxus.app.model.LyricDesign
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * Letter-by-letter renderers for the lyric designs. They are a port of the "Lyric FX Lab" preview, so the numbers
 * below (levels, ring speed, stretch, wobble, ribbon amplitude) match that preview. They draw the current line only;
 * other lines keep the normal look. A "letter" is a whole grapheme cluster, so Tamil, Hindi and other Indic syllables
 * (consonant + vowel sign, conjuncts joined by a virama) are drawn as one piece and never split. Right-to-left scripts
 * (Arabic, Hebrew) join their letters, so they keep the whole-line version of each design.
 */

/** Designs drawn letter by letter by [DesignLyricText]. */
fun LyricDesign.isPerLetter(): Boolean =
    this == LyricDesign.SPECTRAL_INK || this == LyricDesign.SHOCKWAVE ||
        this == LyricDesign.SUSTAIN_STRETCH || this == LyricDesign.WAVEFORM_RIBBON

/** Side room a 3D Soundstage line keeps free so its scale, pan slide and echoes are never cut off at the edges. */
internal val STAGE_SIDE_MARGIN: Dp = 28.dp

private const val LONG_WORD_MS = 1100L
private const val DIM = 0.2f // brightness of the words not sung yet, same as the preview
// Spectral Ink colour: light and not fully saturated. A deep saturated blue or purple is dark and harsh on the dark lyric screen.
private const val INK_MAX_SAT = 0.78f
private const val INK_LIGHTNESS = 0.72f

/** True when the text has right-to-left letters, which are never drawn one at a time. */
fun hasRtlLetters(text: String): Boolean = text.any {
    val d = Character.getDirectionality(it)
    d == Character.DIRECTIONALITY_RIGHT_TO_LEFT || d == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC
}

/** Grapheme clusters of [text] as character ranges; a virama joins the next cluster to it (conjuncts stay whole). */
private fun clusterRanges(text: String): List<IntRange> {
    val out = ArrayList<IntRange>()
    if (text.isEmpty()) return out
    val bi = android.icu.text.BreakIterator.getCharacterInstance()
    bi.setText(text)
    var s = bi.first()
    var e = bi.next()
    while (e != android.icu.text.BreakIterator.DONE) {
        val last = out.lastOrNull()
        val prevEndsInVirama = last != null &&
            android.icu.lang.UCharacter.getCombiningClass(text.codePointBefore(s)) == 9 && !text[s].isWhitespace()
        if (prevEndsInVirama) out[out.lastIndex] = last!!.first until e else out.add(s until e)
        s = e
        e = bi.next()
    }
    return out
}

private class DWord(val start: Long, val dur: Long, val s: Int, val e: Int) {
    val isLong get() = dur >= LONG_WORD_MS
}

private val T0 = System.nanoTime()

private class Spark(var x: Float, var y: Float, var vx: Float, var vy: Float, var life: Float, val hue: Float)

private class FxState {
    var lastT = Long.MIN_VALUE
    var lastNs = 0L
    val sparks = ArrayList<Spark>()
    var lvl = FloatArray(0) // per-letter glow level, rises only after the letter is completely filled (Ink, Ribbon)
    var wave = 0f // smoothed energy that sets how tall the Waveform Ribbon is
    var kickNs = 0L // when the last kick was heard (Shockwave)
    var lastBeat = 0f
    var prog = FloatArray(0) // this frame's fill (0..1) of every letter, filled left to right (see gateFill)
    // Reused every frame (rewind keeps the buffer) so drawing allocates no path.
    val wire = Path()
}

private class DCtx(
    val line: LrcLine,
    val words: List<DWord>,
    val glyphs: List<TextLayoutResult?>,
    val boxes: List<Rect>,
    val layout: TextLayoutResult,
    val units: List<IntRange>,
    val t: Long,
    val signal: LyricSignal?,
    val a: Float,
    val u: Float,   // pixels per preview pixel (font size / 30)
    val fsPx: Float,
    val nowS: Float,
    val fx: FxState,
    val ns: Long,
    /** Album-art ink colour as hue (0..360) and saturation; a negative hue means no art colour (rainbow ink). */
    val inkHue: Float = -1f,
    val inkSat: Float = 1f,
    /** Fill of every letter at [t], already gated so letters fill strictly left to right. Read it, do not call charProg. */
    val prog: FloatArray = FloatArray(0)
)

/**
 * Where the timed word [word] starts in [text], searching from [from], the place the previous word ended.
 *
 * Timed words are not always separated by a space: "paravasamaaga-paravasamaaga" can be timed as paravasa / maaga / - /
 * paravasa / maaga. The search therefore has to start exactly where the previous word ended. Starting one character
 * later (to step over a space that is not there) skips the real start and lands on a LATER repeat of the same letters,
 * and that repeat then lights up before it is sung.
 */
internal fun locateWordStart(text: String, word: String, from: Int): Int {
    val i = text.indexOf(word, from.coerceIn(0, text.length))
    return if (i != -1) i else from
}

/** Spaces and punctuation: the characters that sit between words and are not part of any of them. */
private fun isWordGap(c: Char): Boolean = c.isWhitespace() || Character.getType(c) in WORD_GAP_TYPES

private val WORD_GAP_TYPES: Set<Int> = setOf(
    Character.DASH_PUNCTUATION, Character.START_PUNCTUATION, Character.END_PUNCTUATION,
    Character.CONNECTOR_PUNCTUATION, Character.OTHER_PUNCTUATION,
    Character.INITIAL_QUOTE_PUNCTUATION, Character.FINAL_QUOTE_PUNCTUATION
).map { it.toInt() }.toSet()

private fun buildWords(line: LrcLine, units: List<IntRange>): List<DWord> {
    val text = line.text
    val wt = line.wordTimings
    val out = ArrayList<DWord>()
    if (!wt.isNullOrEmpty()) {
        var idx = 0
        for (w in wt) {
            val start = locateWordStart(text, w.text, idx)
            val end = (start + w.text.length).coerceAtMost(text.length)
            if (end > start) {
                // A word with no length (the last word of some lyric files) would light up all at once; give it the
                // time until the line ends so it fills like every other word.
                val dur = if (w.duration > 0L) w.duration else {
                    val lineEnd = if (line.duration > 0L) line.startTime + line.duration else w.startTime + 1500L
                    (lineEnd - w.startTime).coerceIn(300L, 4000L)
                }
                // Line-synced lyrics arrive as ONE timed "word" holding the whole line. Treated as a single word the whole
                // line stretched, glowed and lit together. Split it at the spaces and share the time by length, so each
                // word is lit, stretched and underlined on its own, one after the other.
                val parts = Regex("\\S+").findAll(text.substring(start, end)).toList()
                if (parts.size <= 1) {
                    out.add(DWord(w.startTime, dur, start, end))
                } else {
                    val weights = parts.map { (it.range.last - it.range.first + 2).toFloat() }
                    val sum = weights.sum()
                    var t = w.startTime
                    parts.forEachIndexed { k, m ->
                        val d = if (k == parts.lastIndex) w.startTime + dur - t else (dur * weights[k] / sum).toLong()
                        out.add(DWord(t, d, start + m.range.first, start + m.range.last + 1))
                        t += d
                    }
                }
            }
            // The next word starts at or after this word's end (not one later, see locateWordStart).
            idx = end
        }
    } else {
        // Line-synced lyrics: split on spaces and share the line time by word length, like the preview does.
        val dur = if (line.duration > 0) line.duration else 3000L
        val span = (dur * 0.92f).toLong()
        val ranges = Regex("\\S+").findAll(text).map { it.range }.toList()
        val weights = ranges.map { (it.last - it.first + 2).toFloat() }
        val sum = weights.sum().coerceAtLeast(1f)
        var t = line.startTime
        ranges.forEachIndexed { k, r ->
            val d = (span * weights[k] / sum).toLong()
            out.add(DWord(t, d, r.first, r.last + 1))
            t += d
        }
    }
    // Character ranges -> cluster (unit) ranges.
    val mapped = out.mapNotNull { w ->
        val us = units.indexOfFirst { it.first >= w.s }
        val ue = units.indexOfLast { it.first < w.e } + 1
        if (us < 0 || ue <= us) null else DWord(w.start, w.dur, us, ue)
    }.toMutableList()
    if (mapped.isEmpty()) return mapped

    // Safety net: a letter that no timed word covers (the timings and the text disagree) used to be treated like a space
    // and lit as soon as the word before it finished, so it looked pre-filled. Let the nearest earlier word carry it
    // instead (the first word, for a letter in front of it), so it fills together with its neighbours.
    val covered = BooleanArray(units.size)
    for (w in mapped) for (k in w.s until w.e.coerceAtMost(units.size)) covered[k] = true
    for (i in units.indices) {
        if (covered[i]) continue
        val piece = text.substring(units[i].first, (units[i].last + 1).coerceAtMost(text.length))
        if (piece.all { isWordGap(it) }) continue
        val prev = mapped.indexOfLast { it.e <= i }
        if (prev >= 0) {
            val p = mapped[prev]
            mapped[prev] = DWord(p.start, p.dur, p.s, i + 1)
        } else {
            val f = mapped[0]
            mapped[0] = DWord(f.start, f.dur, minOf(f.s, i), f.e)
        }
        covered[i] = true
    }
    return mapped
}

private fun charProg(i: Int, t: Long, words: List<DWord>): Float {
    for (w in words) {
        if (i >= w.s && i < w.e) {
            val n = w.e - w.s
            val wp = if (w.dur <= 0L) (if (t >= w.start) 1f else 0f) else ((t - w.start).toFloat() / w.dur).coerceIn(0f, 1f)
            return (wp * n - (i - w.s)).coerceIn(0f, 1f)
        }
    }
    // Spaces and punctuation between words: lit once the previous word has finished.
    var done = false
    for (w in words) if (w.e <= i) done = t >= w.start + w.dur
    return if (done) 1f else 0f
}

/**
 * Makes the fill run strictly left to right, in place. [p] holds each letter's own fill (0..1) and [gap] marks spaces and
 * punctuation. A letter stays empty until every letter before it is completely filled, so only one letter is ever
 * part-filled and nothing after it shows any colour.
 *
 * Each letter's own timing can run ahead of the letters before it: timed words can overlap, and a repeated word (for
 * example "paravasamaaga-paravasamaaga") can be timed to start before the first copy has finished. Drawn straight from
 * those timings, the second copy started to colour while the first was still being sung. Spaces and punctuation never
 * hold the fill back (a line that starts with a bracket would otherwise never fill).
 */
internal fun gateFill(p: FloatArray, gap: BooleanArray) {
    var open = true
    for (i in p.indices) {
        val own = p[i]
        if (!open) p[i] = 0f
        if (!gap[i] && own < 1f) open = false
    }
}

/** The current lyric line drawn letter by letter in one of the audio-reactive designs. */
@Composable
fun DesignLyricText(
    line: LrcLine,
    design: LyricDesign,
    progressMs: () -> Long,
    style: TextStyle,
    baseLayout: TextLayoutResult,
    filledAlpha: Float,
    signal: LyricSignal?,
    modifier: Modifier = Modifier,
    topOffsetPx: Float = 0f
) {
    val measurer = rememberTextMeasurer()
    val words = remember(line) { buildWords(line, clusterRanges(line.text)) }
    val units = remember(line.text) { clusterRanges(line.text) }
    val glyphs = remember(baseLayout, line.text, style) {
        units.map { r ->
            val piece = line.text.substring(r.first, r.last + 1)
            if (piece.isBlank()) null else measurer.measure(piece, style, softWrap = false, maxLines = 1)
        }
    }
    val boxes = remember(baseLayout, line.text) {
        val last = (baseLayout.layoutInput.text.length - 1).coerceAtLeast(0)
        units.map { r ->
            var b = baseLayout.getBoundingBox(r.first.coerceAtMost(last))
            for (k in r.first + 1..r.last) {
                val o = baseLayout.getBoundingBox(k.coerceAtMost(last))
                if (o.width > 0f) b = Rect(min(b.left, o.left), min(b.top, o.top), max(b.right, o.right), max(b.bottom, o.bottom))
            }
            b
        }
    }
    // Spaces and punctuation: they take no part in deciding which letter is next to fill.
    val gap = remember(line.text, units) {
        BooleanArray(units.size) { k ->
            val r = units[k]
            line.text.substring(r.first, (r.last + 1).coerceAtMost(line.text.length)).all { isWordGap(it) }
        }
    }
    val fx = remember(line) { FxState() }
    // Spectral Ink takes its colour from the album art; hue and saturation are worked out once, not per frame.
    val inkColor = LocalLyricInkColor.current
    val inkHs = remember(inkColor) { inkColor?.let { colorHsl(it) } }

    Canvas(modifier) {
        signal?.frame?.floatValue // new audio frame -> redraw
        val ns = System.nanoTime()
        val fsPx = style.fontSize.toPx()
        val now = progressMs()
        // One fill value per letter for this frame, filled strictly left to right.
        if (fx.prog.size != units.size) fx.prog = FloatArray(units.size)
        for (i in units.indices) fx.prog[i] = charProg(i, now, words)
        gateFill(fx.prog, gap)
        val c = DCtx(
            line, words, glyphs, boxes, baseLayout, units, now, signal, filledAlpha,
            fsPx / 30f, fsPx, (ns - T0) / 1e9f, fx, ns,
            inkHue = inkHs?.get(0) ?: -1f, inkSat = inkHs?.get(1) ?: 1f,
            prog = fx.prog
        )
        withTransform({ translate(0f, topOffsetPx) }) {
            when (design) {
                LyricDesign.SPECTRAL_INK -> drawInk(c)
                LyricDesign.SHOCKWAVE -> drawShock(c)
                LyricDesign.SUSTAIN_STRETCH -> drawStretch(c)
                LyricDesign.WAVEFORM_RIBBON -> drawRibbon(c)
                else -> Unit
            }
        }
        fx.lastT = c.t
        fx.lastNs = ns
    }
}

/** One letter with an optional move, rotation, scale, brush/colour, glow and left-to-right clip. */
private fun DrawScope.glyph(
    c: DCtx, i: Int,
    dx: Float = 0f, dy: Float = 0f, sx: Float = 1f, sy: Float = 1f, rot: Float = 0f,
    color: Color = Color.White, brush: Brush? = null, alpha: Float = 1f,
    shadow: Shadow? = null, clipFrac: Float = 1f, drawStyle: DrawStyle? = null,
    clip: Path? = null
) {
    val gl = c.glyphs[i] ?: return
    val b = c.boxes[i]
    val pivot = Offset((b.left + b.right) / 2f, (b.top + b.bottom) / 2f)
    // A soft, feathered left-to-right fill. A hard clip cut the letter's ink at both ends and chopped its glow,
    // which is what looked like glitching and cut-off text.
    val feather = c.fsPx * 0.18f
    val fillBrush = if (clipFrac < 1f && brush == null) {
        // drawText paints the brush in the letter's own coordinates (0 .. its width), not in canvas coordinates.
        val sweep = -feather + (gl.size.width + 3f * feather) * lyEase(clipFrac)
        Brush.horizontalGradient(
            colorStops = arrayOf(0f to color, 1f to color.copy(alpha = 0f)),
            startX = sweep - feather, endX = sweep + feather
        )
    } else brush
    withTransform({
        translate(dx, dy)
        if (rot != 0f) rotate(rot, pivot)
        if (sx != 1f || sy != 1f) scale(sx, sy, pivot)
    }) {
        if (clip != null) {
            clipPath(clip) { paintGlyph(gl, b, fillBrush, color, alpha, shadow, drawStyle) }
        } else {
            paintGlyph(gl, b, fillBrush, color, alpha, shadow, drawStyle)
        }
    }
}

/**
 * One letter filled like ink soaking into paper: the fill moves left to right, its front edge is a soft wobbling line
 * (never a straight cut), and the freshly soaked part just behind the edge is a little deeper ([wet]) and dries to
 * the settled [color] a short way behind it. Everything is clipped to the filled side, so nothing is coloured ahead.
 */
private fun DrawScope.inkGlyph(c: DCtx, i: Int, color: Color, wet: Color, p: Float) {
    val gl = c.glyphs[i] ?: return
    val b = c.boxes[i]
    if (p >= 1f) {
        drawText(gl, color = color, topLeft = Offset(b.left, b.top), alpha = c.a)
        return
    }
    val w = max(1f, b.right - b.left)
    val amp = c.fsPx * 0.07f
    val edge = b.left - amp * 2f + (w + amp * 4f) * lyEase(p)
    val top = b.top - c.fsPx * 0.3f
    val bottom = b.bottom + c.fsPx * 0.3f
    val ph = c.nowS
    val clip = Path().apply {
        moveTo(b.left - c.fsPx, top)
        var y = top
        while (y <= bottom) {
            lineTo(edge + amp * sin(y * 0.30f / c.u + ph * 3.2f) + amp * 0.55f * sin(y * 0.71f / c.u - ph * 2.1f), y)
            y += 3f * c.u
        }
        lineTo(b.left - c.fsPx, bottom)
        close()
    }
    // drawText paints a brush in the letter's own coordinates (0 .. its width).
    val local = edge - b.left
    val wetW = c.fsPx * 0.55f
    val brush = Brush.horizontalGradient(
        colorStops = arrayOf(0f to color, 1f to wet),
        startX = local - wetW, endX = local + amp
    )
    clipPath(clip) { drawText(gl, brush = brush, topLeft = Offset(b.left, b.top), alpha = c.a) }
}

private fun DrawScope.paintGlyph(
    gl: TextLayoutResult, b: Rect, fillBrush: Brush?, color: Color, alpha: Float, shadow: Shadow?, drawStyle: DrawStyle?
) {
    if (fillBrush != null) drawText(gl, brush = fillBrush, topLeft = Offset(b.left, b.top), alpha = alpha, shadow = shadow, drawStyle = drawStyle)
    else drawText(gl, color = color, topLeft = Offset(b.left, b.top), alpha = alpha, shadow = shadow, drawStyle = drawStyle)
}

/** Smoothstep 0..1. */
private fun lyEase(p: Float): Float { val x = p.coerceIn(0f, 1f); return x * x * (3f - 2f * x) }

/** How lit a letter is: eases in over the first third of its own fill so it never pops from dim to bright. */
private fun lyLit(p: Float): Float = lyEase(p / 0.35f)

private fun lyMix(a: Color, b: Color, t: Float): Color = androidx.compose.ui.graphics.lerp(a, b, t.coerceIn(0f, 1f))

private fun hsl(h: Float, s: Float, l: Float, a: Float = 1f) =
    Color.hsl(((h % 360f) + 360f) % 360f, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f), a.coerceIn(0f, 1f))

/** Seconds since the last frame, kept between 1 ms and 50 ms. */
private fun frameDt(c: DCtx): Float =
    if (c.fx.lastNs == 0L) 0.016f else ((c.ns - c.fx.lastNs) / 1e9f).coerceIn(0.001f, 0.05f)

/**
 * Glow level of letter [i] (0..1). It stays 0 until the letter is COMPLETELY filled and then fades in, so no glow or
 * colour is ever drawn ahead of the fill. Going back (a seek) drops it to 0 at once.
 */
private fun settledGlow(c: DCtx, i: Int, p: Float, dt: Float): Float {
    val fx = c.fx
    if (fx.lvl.size != c.glyphs.size) fx.lvl = FloatArray(c.glyphs.size)
    val cur = fx.lvl[i]
    val next = if (p >= 1f) cur + (1f - cur) * (1f - exp(-6f * dt)) else 0f
    fx.lvl[i] = next
    return next
}

/* ---------- Spectral Ink: each letter fills from left to right with one soft, light colour ---------- */
private fun DrawScope.drawInk(c: DCtx) {
    val n = c.glyphs.size
    val dt = frameDt(c)
    for (i in 0 until n) {
        if (c.glyphs[i] == null) continue
        val f = i / max(1, n - 1).toFloat()
        val e = c.signal?.bandAt(f) ?: 0.5f
        val p = c.prog[i]
        // Album-art ink: one hue, the colour of the cover. Without art colour it is a soft violet-to-cyan sweep.
        val fromArt = c.inkHue >= 0f
        val neutral = fromArt && c.inkSat < NEUTRAL_INK_SAT
        val hue = if (fromArt) c.inkHue else 190f + f * 170f + (c.t / 1000f) * 18f
        val sat = if (fromArt) min(c.inkSat, INK_MAX_SAT) else INK_MAX_SAT
        // The live spectrum only shimmers the brightness a little; the colour itself stays steady.
        val ink = if (neutral) Color.White else hsl(hue, sat, INK_LIGHTNESS + 0.05f * min(1f, e * 1.3f))
        // The part of a letter that is not sung yet is always plain and dim. Colour exists only where the fill has passed.
        glyph(c, i, color = Color.White, alpha = DIM * c.a)
        if (p <= 0f) continue
        // The ink soaks across the letter from left to right: a wobbling edge with a slightly deeper wet front.
        val wet = if (neutral) Color.White else hsl(hue, min(1f, sat + 0.14f), INK_LIGHTNESS - 0.09f)
        inkGlyph(c, i, ink, wet, p)
        // A soft glow, only once the letter is completely filled (never ahead of the fill).
        val glow = settledGlow(c, i, p, dt)
        if (glow > 0.02f) {
            glyph(c, i, color = ink, alpha = c.a, shadow = Shadow(ink.copy(alpha = 0.5f * glow), blurRadius = 10f * c.u))
        }
    }
}

/* ---------- Shockwave: a ring on every kick, letters jump and split into red and cyan, sparks on every word ---------- */
private fun DrawScope.drawShock(c: DCtx) {
    val beat = c.signal?.beat?.floatValue ?: 0f
    val bass = c.signal?.bass?.floatValue ?: 0f
    // The wave starts the moment a kick is heard and then grows on the screen clock, so it moves smoothly.
    if (beat > 0.9f && c.fx.lastBeat <= 0.9f) c.fx.kickNs = c.ns
    c.fx.lastBeat = beat
    val age = if (c.fx.kickNs == 0L) 1f else min(1f, (c.ns - c.fx.kickNs) / 1e9f)
    val ws = size.width / 360f
    val ringR = 20f * c.u + age * 420f * ws
    val kk = if (age < 1f) exp(-age * 4f) else 0f
    val center = Offset(size.width / 2f, size.height / 2f)
    val shake = beat * 3f * c.u
    // Smooth, deterministic shake: per-frame random offsets looked like the text was glitching.
    val shakeX = sin(c.nowS * 61f) * shake * 0.5f
    val shakeY = sin(c.nowS * 47f + 1.3f) * shake * 0.5f
    withTransform({ translate(shakeX, shakeY) }) {
        // A soft ring that breathes with the bass of the song, and on every kick a brighter one that travels outwards.
        if (bass > 0.04f) soundRing(c, center, size.width / 2f * (0.3f + 0.35f * bass), 12f * c.u * bass, 0.45f * bass, 1.5f * c.u)
        if (kk > 0.02f) soundRing(c, center, ringR, 18f * c.u, kk * 0.8f, (1.5f + 2f * kk) * c.u)
        val n = c.glyphs.size
        for (i in 0 until n) {
            if (c.glyphs[i] == null) continue
            val b = c.boxes[i]
            val d = hypot((b.left + b.right) / 2f - center.x, (b.top + b.bottom) / 2f - center.y)
            val z = (d - ringR) / (70f * ws)
            val k = exp(-z * z) * kk
            val off = -k * 24f * c.u
            val sc = 1f + k * 0.35f
            val p = c.prog[i]
            if (k > 0.03f) {
                val ka = ((k - 0.03f) / 0.1f).coerceIn(0f, 1f) * 0.8f * c.a
                glyph(c, i, dx = -k * 7f * c.u, dy = off, sx = sc, sy = sc, color = Color(0xFFFF2864), alpha = ka)
                glyph(c, i, dx = k * 7f * c.u, dy = off, sx = sc, sy = sc, color = Color(0xFF28E6FF), alpha = ka)
            }
            val on = lyLit(p)
            val blur = (26f - 16f * lyEase(p)) * on * c.u
            glyph(
                c, i, dy = off, sx = sc, sy = sc,
                color = lyMix(Color.White, Color(0xFFFFD1EC), lyEase(p)), alpha = (DIM + (1f - DIM) * on) * c.a,
                shadow = if (blur > 0.5f) Shadow(Color(0xFFFF4DA6), blurRadius = blur) else null
            )
        }
        sparks(c, ws)
    }
}

/**
 * A ring whose edge is shaped by the live spectrum of the song ([wobble] is how far a full-level band pushes it out).
 * It fades to nothing before it reaches the sides of the line, so it is never cut off with a straight edge.
 */
private fun DrawScope.soundRing(c: DCtx, center: Offset, radius: Float, wobble: Float, alpha: Float, width: Float) {
    val reach = ((radius + wobble) / (size.width / 2f) - 0.6f) / 0.4f
    val x = reach.coerceIn(0f, 1f)
    val a = alpha * (1f - x * x * (3f - 2f * x)) * c.a
    if (a <= 0.01f) return
    val path = c.fx.wire
    path.rewind()
    val points = 96
    for (i in 0 until points) {
        val angle = i * (2f * PI.toFloat() / points)
        // Low notes at the top, high notes at the bottom, mirrored so the ring closes without a step.
        val band = c.signal?.bandAt(1f - kotlin.math.abs(i - points / 2) / (points / 2f)) ?: 0f
        val r = radius + band * wobble
        val px = center.x + sin(angle) * r
        val py = center.y - kotlin.math.cos(angle) * r
        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close()
    drawPath(path, hsl(330f, 1f, 0.7f, a), style = Stroke(width))
}

private fun DrawScope.sparks(c: DCtx, ws: Float) {
    val fx = c.fx
    val dt = if (fx.lastNs == 0L) 0f else ((c.ns - fx.lastNs) / 1e9f).coerceIn(0f, 0.05f)
    if (c.t < fx.lastT) fx.sparks.clear() // seeked back
    if (fx.lastT != Long.MIN_VALUE) {
        for (w in c.words) {
            if (w.start > fx.lastT && w.start <= c.t && c.t - w.start < 400L && w.e > w.s) {
                val first = c.boxes[w.s]
                val last = c.boxes[(w.e - 1).coerceAtMost(c.boxes.lastIndex)]
                val x = (first.left + last.right) / 2f
                val y = (first.top + first.bottom) / 2f
                repeat(16) {
                    val ang = Random.nextFloat() * (2f * PI.toFloat())
                    val sp = (40f + Random.nextFloat() * 160f) * ws
                    fx.sparks.add(Spark(x, y, kotlin.math.cos(ang) * sp, sin(ang) * sp - 60f * ws, 1f, 300f + Random.nextFloat() * 80f))
                }
            }
        }
    }
    val iter = fx.sparks.iterator()
    while (iter.hasNext()) {
        val q = iter.next()
        q.x += q.vx * dt; q.y += q.vy * dt; q.vy += 260f * ws * dt; q.life -= dt * 1.1f
        if (q.life <= 0f) { iter.remove(); continue }
        drawCircle(hsl(q.hue, 1f, 0.65f, q.life * c.a), radius = (1.5f + q.life * 2.5f) * c.u, center = Offset(q.x, q.y), blendMode = BlendMode.Plus)
    }
}

/* ---------- Sustain Stretch: held words stretch and wobble, with a live wire growing under them ---------- */
private fun DrawScope.drawStretch(c: DCtx) {
    val n = c.glyphs.size
    if (n == 0) return
    val mid = c.signal?.mid?.floatValue ?: 0f
    val wob = 0.3f + mid * 1.6f
    val margin = c.fsPx * 0.12f

    // 1. How much each letter stretches (all letters of a word share it), plus its wobble and glow.
    val sArr = FloatArray(n)
    val ampArr = FloatArray(n)
    val glowArr = FloatArray(n)
    val assigned = BooleanArray(n)
    val wpArr = FloatArray(c.words.size)
    val liveArr = FloatArray(c.words.size)
    val ampW = FloatArray(c.words.size)
    c.words.forEachIndexed { wi, w ->
        if (w.e <= w.s) return@forEachIndexed
        val end = w.start + w.dur
        val wp = if (w.dur <= 0L) 1f else ((c.t - w.start).toFloat() / w.dur).coerceIn(0f, 1f)
        val act = c.t >= w.start && c.t <= end
        // After the word ends it relaxes back over ~0.3 s instead of snapping to its normal size.
        val relax = if (c.t > end) lyEase(1f - (c.t - end) / 320f) else 0f
        val live = if (act) 1f else relax
        val sRaw = when {
            c.t < w.start -> 0f
            w.isLong -> 0.45f * sqrt(wp)
            else -> 0.1f * sin(PI.toFloat() * wp)
        }
        val amp = (if (w.isLong) 7f else 2f) * wob * c.u * live
        val glowK = if (c.t < w.start) 0f else if (act) 1f else relax
        wpArr[wi] = wp; liveArr[wi] = live; ampW[wi] = amp
        for (i in w.s until min(w.e, n)) {
            assigned[i] = true
            sArr[i] = sRaw * live
            ampArr[i] = amp
            glowArr[i] = glowK
        }
    }

    // 2. Lay every text row out again with the stretched widths. Letters beside a stretched word are pushed aside
    // instead of being overlapped, and a row that would be wider than the view is eased back so that nothing is ever
    // cut off at the left or right edge (words that wrap onto a second row are handled row by row).
    val maxOff = (c.layout.layoutInput.text.length - 1).coerceAtLeast(0)
    val rowOf = IntArray(n) { c.layout.getLineForOffset(c.units[it].first.coerceAtMost(maxOff)) }
    val align = c.layout.layoutInput.style.textAlign
    val sK = FloatArray(n)
    val dxArr = FloatArray(n)
    val nl = FloatArray(n)
    val nr = FloatArray(n)
    val off = FloatArray(n)
    var r0 = 0
    while (r0 < n) {
        var r1 = r0
        while (r1 + 1 < n && rowOf[r1 + 1] == rowOf[r0]) r1++
        var rowLeft0 = Float.MAX_VALUE
        var rowRight0 = -Float.MAX_VALUE
        for (j in r0..r1) { rowLeft0 = min(rowLeft0, c.boxes[j].left); rowRight0 = max(rowRight0, c.boxes[j].right) }
        val w0 = rowRight0 - rowLeft0
        fun rowWidth(k: Float): Float {
            var wMax = 0f
            for (j in r0..r1) {
                off[j] = if (j == r0) c.boxes[j].left - rowLeft0
                else off[j - 1] + (c.boxes[j].left - c.boxes[j - 1].left) * (1f + k * sArr[j - 1])
                wMax = max(wMax, off[j] + (c.boxes[j].right - c.boxes[j].left).coerceAtLeast(0f) * (1f + k * sArr[j]))
            }
            return wMax
        }
        val wFull = rowWidth(1f)
        val avail = max(size.width - 2f * margin, w0)
        val k = when {
            wFull <= avail -> 1f
            wFull - w0 < 0.001f -> 0f
            else -> ((avail - w0) / (wFull - w0)).coerceIn(0f, 1f)
        }
        val wk = rowWidth(k)
        var left = when (align) {
            TextAlign.Center -> rowLeft0 + w0 / 2f - wk / 2f
            TextAlign.End, TextAlign.Right -> rowLeft0 + w0 - wk
            else -> rowLeft0
        }
        val lo = min(margin, rowLeft0)
        val hi = max(size.width - margin, rowRight0) - wk
        left = if (hi < lo) lo else left.coerceIn(lo, hi)
        for (j in r0..r1) {
            sK[j] = k * sArr[j]
            val wj = (c.boxes[j].right - c.boxes[j].left).coerceAtLeast(0f) * (1f + sK[j])
            nl[j] = left + off[j]
            nr[j] = nl[j] + wj
            dxArr[j] = (nl[j] + nr[j]) / 2f - (c.boxes[j].left + c.boxes[j].right) / 2f
        }
        r0 = r1 + 1
    }

    // 3. Letters: dim base, then the lit part filling left to right.
    for (i in 0 until n) {
        if (c.glyphs[i] == null) continue
        if (!assigned[i]) {
            val on = lyLit(c.prog[i])
            glyph(c, i, dx = dxArr[i], color = lyMix(Color.White, Color(0xFF7EF7DC), on), alpha = (DIM + (1f - DIM) * on) * c.a)
            continue
        }
        val s = sK[i]
        val dy = sin(c.nowS * 22f + i * 0.7f) * ampArr[i]
        val p = c.prog[i]
        val glowK = glowArr[i]
        glyph(c, i, dx = dxArr[i], dy = dy, sx = 1f + s, sy = 1f + s * 0.25f, color = Color.White, alpha = DIM * c.a)
        if (p > 0f) {
            glyph(
                c, i, dx = dxArr[i], dy = dy, sx = 1f + s, sy = 1f + s * 0.25f,
                color = lyMix(Color(0xFF7EF7DC), Color(0xFFE6FFF9), glowK), alpha = c.a,
                shadow = if (glowK > 0.02f) Shadow(Color(0xFF2EF2C9).copy(alpha = lyEase(p)), blurRadius = 24f * c.u * glowK) else null,
                clipFrac = p
            )
        }
    }

    // 4. The live wire under a held word: one piece under every row the word touches, each kept inside its row.
    c.words.forEachIndexed { wi, w ->
        if (!w.isLong || w.e <= w.s || liveArr[wi] <= 0.01f || c.t < w.start) return@forEachIndexed
        val last = min(w.e, n) - 1
        if (last < w.s) return@forEachIndexed
        var total = 0f
        var a = w.s
        while (a <= last) {
            var z = a
            while (z + 1 <= last && rowOf[z + 1] == rowOf[a]) z++
            total += (nr[z] - nl[a]).coerceAtLeast(0f)
            a = z + 1
        }
        var remaining = total * wpArr[wi]
        a = w.s
        while (a <= last && remaining > 0f) {
            var z = a
            while (z + 1 <= last && rowOf[z + 1] == rowOf[a]) z++
            val seg = (nr[z] - nl[a]).coerceAtLeast(0f)
            val len = min(seg, remaining)
            remaining -= seg
            val row = rowOf[a]
            val rowMid = (c.layout.getLineTop(row) + c.layout.getLineBottom(row)) / 2f
            val y0 = min(rowMid + c.fsPx * 0.68f, c.layout.getLineBottom(row) - 2f * c.u)
            val path = c.fx.wire
            path.rewind()
            var xx = 0f
            while (xx <= len) {
                val yy = y0 + sin(xx * 0.25f - c.nowS * 26f) * ampW[wi] * 0.7f
                if (xx == 0f) path.moveTo(nl[a], yy) else path.lineTo(nl[a] + xx, yy)
                xx += 3f * c.u
            }
            drawPath(path, Color(0xFF2EF2C9).copy(alpha = 0.25f * c.a * liveArr[wi]), style = Stroke(9f * c.u))
            drawPath(path, Color(0xFF2EF2C9).copy(alpha = c.a * liveArr[wi]), style = Stroke(3f * c.u))
            a = z + 1
        }
    }
}

/* ---------- Waveform Ribbon: the words ride the real waveform and tilt along its slope ---------- */
private fun DrawScope.drawRibbon(c: DCtx) {
    // A slow, gentle wave: two sine waves drifting at different speeds. The music only changes how tall it is, and
    // that follows a smoothed level, so the line stays easy to read (the raw waveform was big and fast).
    val fx = c.fx
    val dt = frameDt(c)
    val energy = (c.signal?.bass?.floatValue ?: 0f) * 0.6f + (c.signal?.mid?.floatValue ?: 0f) * 0.4f
    fx.wave += (energy - fx.wave) * (1f - exp(-2.5f * dt))
    val amp = c.fsPx * (0.2f + fx.wave.coerceIn(0f, 1f) * 0.25f)
    val w = size.width
    fun wv(x: Float, row: Int): Float {
        val a = sin(x * 0.011f + c.nowS * 0.9f + row * 1.7f)
        val b = sin(x * 0.023f - c.nowS * 0.6f + row * 0.9f)
        return (a * 0.7f + b * 0.3f) * amp
    }
    val rows = c.layout.lineCount
    if (rows == 0) return
    val n = c.glyphs.size

    // How far the fill has got in each row of text: the wave line is coloured only up to there, so no colour shows
    // ahead of the fill. A row that is completely filled is coloured along its whole width.
    val fillTo = FloatArray(rows)
    val rowDone = BooleanArray(rows) { true }
    for (i in 0 until n) {
        if (c.glyphs[i] == null) continue
        val row = c.layout.getLineForOffset(c.units[i].first).coerceIn(0, rows - 1)
        val b = c.boxes[i]
        val p = c.prog[i]
        if (p < 1f) rowDone[row] = false
        if (p > 0f) fillTo[row] = max(fillTo[row], b.left + (b.right - b.left) * p)
    }

    val ribbon = Brush.horizontalGradient(listOf(Color(0xFF8ED6FF), Color(0xFFB4A8FF), Color(0xFF8EF0DC)), startX = 0f, endX = w)
    for (r in 0 until rows) {
        val ry = (c.layout.getLineTop(r) + c.layout.getLineBottom(r)) / 2f + c.fsPx * 0.62f
        val path = Path()
        var x = 0f
        while (x <= w) {
            val y = ry + wv(x, r)
            if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
            x += 4f * c.u
        }
        // The wave itself is plain until the fill reaches it.
        drawPath(path, Color.White, alpha = 0.08f * c.a, style = Stroke(7f * c.u))
        drawPath(path, Color.White, alpha = 0.28f * c.a, style = Stroke(2.5f * c.u))
        val to = if (rowDone[r] && fillTo[r] > 0f) w else fillTo[r]
        if (to > 0f) {
            clipRect(0f, -c.fsPx * 3f, to, size.height + c.fsPx * 3f) {
                drawPath(path, ribbon, alpha = 0.25f * c.a, style = Stroke(7f * c.u))
                drawPath(path, ribbon, alpha = c.a, style = Stroke(2.5f * c.u))
            }
        }
    }
    for (i in 0 until n) {
        if (c.glyphs[i] == null) continue
        val b = c.boxes[i]
        val row = c.layout.getLineForOffset(c.units[i].first)
        val x = (b.left + b.right) / 2f
        val dy = wv(x, row)
        val ang = atan2(wv(x + 7f * c.u, row) - wv(x - 7f * c.u, row), 14f * c.u) * (180f / PI.toFloat())
        val p = c.prog[i]
        val tint = hsl(200f + (x / w) * 80f, 0.75f, 0.78f)
        // The unsung part of a letter is plain and dim; colour exists only where the fill has passed, left to right.
        glyph(c, i, dy = dy, rot = ang, color = Color.White, alpha = DIM * c.a)
        if (p <= 0f) continue
        glyph(c, i, dy = dy, rot = ang, color = tint, alpha = c.a, clipFrac = p)
        // A soft glow, only once the letter is completely filled (never ahead of the fill).
        val glow = settledGlow(c, i, p, dt)
        if (glow > 0.02f) {
            glyph(c, i, dy = dy, rot = ang, color = tint, alpha = c.a, shadow = Shadow(tint.copy(alpha = 0.5f * glow), blurRadius = 10f * c.u))
        }
    }
}

/* ---------- 3D Soundstage extras: the room behind the list ---------- */

/** Motion state of the sound-source ball; plain fields, only touched while drawing. */
private class OrbState {
    var x = 0f              // smoothed stereo position, -1..1
    var lastNs = 0L
    var lastBeat = 0f
    val trail = FloatArray(12)   // recent x positions (px), newest first
    var trailClock = 0f
    val ripple = FloatArray(3) { -1f } // age in seconds of each floor ripple, -1 = idle
    // floor grid lines, kept here so they are not allocated again on every frame
    val rows = Array(14) { Path() }
    val columns = Array(37) { Path() }
    val mesh = Path()
}

/** A radial light lying flat on the floor: [stops] run from [center] out to [radius], squashed like the floor itself. */
private fun floorLight(center: Offset, radius: Float, stops: Array<out Pair<Float, Color>>): Brush {
    val shader = android.graphics.RadialGradient(
        center.x, center.y, radius,
        IntArray(stops.size) { stops[it].second.toArgb() }, FloatArray(stops.size) { stops[it].first },
        android.graphics.Shader.TileMode.CLAMP
    )
    shader.setLocalMatrix(android.graphics.Matrix().apply { setScale(1f, 0.28f, center.x, center.y) })
    return ShaderBrush(shader)
}

/**
 * A 3D wire-grid floor and the "sound source": a lit glass ball hovering above the floor. It glides with the
 * stereo position (springy, leaves a short comet trail), swells with the bass, sends a ripple across the floor on every
 * kick, throws a reflection and shadow on the floor and has sparks orbiting it that follow the treble. A thin stereo
 * field line under it shows where the sound sits between left and right.
 */
@Composable
fun LyricStageBackdrop(
    signal: LyricSignal?, modifier: Modifier = Modifier,
    tint: Color? = LocalLyricAlbumColor.current,
    /** Ball position -1..1 given by the lyrics view (so the current line can move with it); null = stereo position. */
    ballX: (() -> Float)? = null
) {
    val orb = remember { OrbState() }
    // The warm amber of the room, or the album colour at the same lightness when the song has a cover.
    val amberLo = albumTone(tint, 0.65f, Color(0xFFFFA64D))
    val amberMid = albumTone(tint, 0.67f, Color(0xFFFFB45A))
    val amber = albumTone(tint, 0.75f, Color(0xFFFFC878))
    val amberHi = albumTone(tint, 0.83f, Color(0xFFFFE2A8))
    val amberCore = albumTone(tint, 0.82f, Color(0xFFFFE0A6))
    val amberDeep = albumTone(tint, 0.62f, Color(0xFFFF9A3C))
    Canvas(modifier) {
        signal?.frame?.floatValue
        val bass = signal?.bass?.floatValue ?: 0f
        val beat = signal?.beat?.floatValue ?: 0f
        val pan = signal?.pan?.floatValue ?: 0f
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val now = System.nanoTime()
        val tS = (now - T0) / 1e9f
        val dt = if (orb.lastNs == 0L) 0.016f else ((now - orb.lastNs) / 1e9f).coerceIn(0.001f, 0.05f)
        orb.lastNs = now
        // The floor lies along the bottom of the lyrics view, below the current line, so the words being sung stay clear
        // of the grid. It gets shallower when the view is small (not full screen).
        val floorDepth = min(146.dp.toPx(), h * 0.24f)
        val squeeze = floorDepth / 146.dp.toPx()
        val orbY = h - 56.dp.toPx() * squeeze
        val vy = h - floorDepth
        // --- motion ---
        orb.x = if (ballX != null) ballX() else orb.x + (pan - orb.x) * (1f - exp(-7f * dt))
        orb.trailClock += dt
        if (orb.trailClock >= 0.035f) {
            orb.trailClock = 0f
            for (k in orb.trail.size - 1 downTo 1) orb.trail[k] = orb.trail[k - 1]
            orb.trail[0] = cx + orb.x * w * 0.38f
        }
        if (beat > 0.6f && orb.lastBeat <= 0.6f) {
            val free = orb.ripple.indexOfFirst { it < 0f }
            orb.ripple[if (free >= 0) free else orb.ripple.indices.minByOrNull { -orb.ripple[it] }!!] = 0f
        }
        orb.lastBeat = beat

        val bob = sin(tS * 2.1f) * 3.dp.toPx()
        val ox = cx + orb.x * w * 0.38f
        val hover = 24.dp.toPx() + bass * 6.dp.toPx()
        val floorY = orbY + 20.dp.toPx() * squeeze
        val oy = floorY - hover + bob
        val r = 9.dp.toPx() + bass * 11.dp.toPx() + beat * 4.dp.toPx()

        // --- the floor: a perspective wire grid that scrolls towards the listener. It stays flat under the ball, rises into
        // hills at the sides with the bass, is lit by the ball and carries the light of each kick ripple along its lines. ---
        val floorEnd = h
        val depth = floorEnd - vy
        val phase = tS * 0.7f % 1f
        val zMax = 8f
        val waveAmp = 2.5.dp.toPx() + bass * 16.dp.toPx()

        // Adds the floor point at world position (wx, z) to [path]; z = 1 is the front edge, larger is further away.
        fun vertex(path: Path, wx: Float, z: Float, first: Boolean) {
            val x = cx + wx / z
            val y = vy + depth / z
            val s = ((kotlin.math.abs(wx) / w - 0.12f) / 0.55f).coerceIn(0f, 1f)
            val side = s * s * (3f - 2f * s)
            var lift = waveAmp * side * (0.6f * sin(wx / w * 7f + tS * 1.7f) + 0.4f * sin(z * 1.9f - tS * 2.6f + wx / w * 3f))
            for (age in orb.ripple) {
                if (age < 0f) continue
                val life = (age / 1.1f).coerceAtMost(1f)
                val off = kotlin.math.abs(hypot(x - ox, (y - floorY) / 0.28f) - (r * 1.2f + life * 120.dp.toPx())) / 36.dp.toPx()
                if (off < 1f) lift += (1f - off * off) * (1f - off * off) * (1f - life) * 7.dp.toPx()
            }
            val py = y - lift / sqrt(z)
            if (first) path.moveTo(x, py) else path.lineTo(x, py)
        }

        val mesh = orb.mesh
        mesh.reset()
        // cross lines: nearer ones are brighter and a little thicker
        for (j in orb.rows.indices) {
            val z = 1f + (j + 1 - phase) * 0.5f
            val path = orb.rows[j]
            path.reset()
            for (k in 0..48) {
                val x = -0.05f * w + k / 48f * 1.1f * w
                vertex(path, (x - cx) * z, z, k == 0)
            }
            val near = 1f - (z - 1f) / (zMax - 1f)
            val c = amber.copy(alpha = ((0.07f + 0.36f * near * near + bass * 0.1f * near) * min(1f, (z - 1f) / 0.45f)).coerceIn(0f, 1f))
            drawPath(
                path,
                Brush.horizontalGradient(0f to Color.Transparent, 0.22f to c, 0.78f to c, 1f to Color.Transparent, startX = 0f, endX = w),
                style = Stroke((0.6f + near).dp.toPx())
            )
            mesh.addPath(path)
        }
        // depth lines, running to the vanishing point; the outer ones are fainter
        val half = orb.columns.size / 2
        for (n in orb.columns.indices) {
            val i = n - half
            val path = orb.columns[n]
            path.reset()
            for (k in 0..30) {
                val z = 1f / (1f - k / 30f * (1f - 1f / zMax))
                vertex(path, i * w * 0.155f, z, k == 0)
            }
            val a = (0.36f + bass * 0.12f) / (1f + kotlin.math.abs(i) * 0.11f)
            drawPath(
                path,
                Brush.verticalGradient(
                    0f to Color.Transparent, 0.3f to amber.copy(alpha = a * 0.45f), 0.8f to amber.copy(alpha = a),
                    1f to Color.Transparent, startY = vy, endY = floorEnd
                ),
                style = Stroke(1.1.dp.toPx())
            )
            mesh.addPath(path)
        }
        // light falling on the grid lines: a pool under the ball, then one ring per kick
        fun light(radius: Float, width: Float, vararg stops: Pair<Float, Color>) =
            drawPath(mesh, floorLight(Offset(ox, floorY), radius, stops), style = Stroke(width))
        light(
            105.dp.toPx() + bass * 30.dp.toPx(), 1.5.dp.toPx(),
            0f to amberHi.copy(alpha = (0.55f + beat * 0.25f).coerceAtMost(1f)),
            0.45f to amberHi.copy(alpha = 0.35f),
            1f to Color.Transparent
        )
        for (age in orb.ripple) {
            if (age < 0f) continue
            val life = (age / 1.1f).coerceAtMost(1f)
            val outer = r * 1.2f + life * 120.dp.toPx() + 28.dp.toPx()
            light(
                outer, 2.2.dp.toPx(),
                0f to Color.Transparent,
                (1f - 56.dp.toPx() / outer).coerceAtLeast(0f) to Color.Transparent,
                (1f - 28.dp.toPx() / outer).coerceAtLeast(0f) to amberHi.copy(alpha = (1f - life) * 0.9f),
                1f to Color.Transparent
            )
        }

        // The ball sits behind the lyrics, so everything about it is kept soft and dim: it should give the room some
        // light without ever competing with the words.
        val lineY = floorY + 12.dp.toPx() * squeeze
        if (lineY < h) {
            drawLine(amber.copy(alpha = 0.09f), Offset(w * 0.1f, lineY), Offset(w * 0.9f, lineY), strokeWidth = 1.5f)
            drawLine(amberHi.copy(alpha = 0.3f), Offset(cx, lineY), Offset(ox, lineY), strokeWidth = 2f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        }
        for (k in orb.ripple.indices) {
            val age = orb.ripple[k]
            if (age < 0f) continue
            val life = age / 1.1f
            if (life >= 1f) { orb.ripple[k] = -1f; continue }
            orb.ripple[k] = age + dt
            val rr = (r * 1.2f + life * 120.dp.toPx())
            withTransform({ scale(1f, 0.28f, Offset(ox, floorY)) }) {
                drawCircle(amber.copy(alpha = (1f - life) * (1f - life) * 0.2f), radius = rr, center = Offset(ox, floorY), style = Stroke(5.dp.toPx() * (1f - life) + 1f))
            }
        }
        val shadowR = r * 2.2f
        withTransform({ scale(1f, 0.28f, Offset(ox, floorY)) }) {
            drawCircle(
                Brush.radialGradient(listOf(amberMid.copy(alpha = 0.14f + 0.1f * bass), Color.Transparent), center = Offset(ox, floorY), radius = shadowR * 2.6f),
                radius = shadowR * 2.6f, center = Offset(ox, floorY)
            )
        }

        // --- soft trail ---
        for (k in orb.trail.indices.reversed()) {
            val tx = orb.trail[k]
            if (tx == 0f) continue
            val f = 1f - k / orb.trail.size.toFloat()
            drawCircle(amberMid.copy(alpha = 0.035f * f), radius = r * (0.9f + 0.9f * f), center = Offset(tx, oy + k * 0.6f))
        }

        // --- the ball: a wide, out-of-focus glow with a faint warm core, no hard edge or highlight ---
        val bloom = r * (5.2f + 1.2f * beat)
        drawCircle(
            Brush.radialGradient(
                0f to amber.copy(alpha = 0.16f + 0.1f * bass),
                0.35f to amberLo.copy(alpha = 0.09f + 0.05f * bass),
                1f to Color.Transparent,
                center = Offset(ox, oy), radius = bloom
            ),
            radius = bloom, center = Offset(ox, oy)
        )
        val core = r * 2.0f
        drawCircle(
            Brush.radialGradient(
                0f to amberCore.copy(alpha = 0.34f + 0.1f * beat),
                0.6f to amberDeep.copy(alpha = 0.12f),
                1f to Color.Transparent,
                center = Offset(ox, oy), radius = core
            ),
            radius = core, center = Offset(ox, oy)
        )
    }
}

/**
 * The Settings preview: the real renderers on a made-up line and a made-up beat, so what you pick is exactly what the
 * lyrics view will draw.
 */
@Composable
fun LyricDesignPreview(design: LyricDesign, modifier: Modifier = Modifier) {
    val signal = rememberSimulatedLyricSignal()
    val start = remember { System.currentTimeMillis() }
    val elapsed = { (System.currentTimeMillis() - start) % 5000L }
    val style = remember {
        TextStyle(fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val perLetter = design.isPerLetter()
    val pad: Dp = if (design == LyricDesign.WAVEFORM_RIBBON) 16.dp else 0.dp
    val density = LocalDensity.current
    Box(modifier.fillMaxWidth().padding(horizontal = if (design == LyricDesign.SOUNDSTAGE) STAGE_SIDE_MARGIN else 0.dp).lyricDesignMotion(design, true, 0, PREVIEW_LINE, elapsed, signal, perLetter)) {
        Text(
            text = PREVIEW_LINE.text,
            style = style,
            color = Color.White.copy(alpha = if (perLetter) 0f else 0.6f),
            modifier = Modifier.fillMaxWidth().padding(vertical = pad),
            onTextLayout = { layout = it }
        )
        val bl = layout
        if (bl != null) {
            if (perLetter) {
                DesignLyricText(
                    line = PREVIEW_LINE, design = design, progressMs = elapsed, style = style, baseLayout = bl,
                    filledAlpha = 1f, signal = signal, modifier = Modifier.matchParentSize(),
                    topOffsetPx = with(density) { pad.toPx() }
                )
            } else {
                KaraokeText(
                    line = PREVIEW_LINE, isCurrent = true, progressMs = elapsed, style = style, baseLayout = bl,
                    filledAlpha = 1f, modifier = Modifier.fillMaxWidth(), fillColor = design.fillColor(),
                    design = design, signal = signal
                )
            }
        }
    }
}

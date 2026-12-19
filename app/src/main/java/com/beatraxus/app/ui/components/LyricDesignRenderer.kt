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
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.DrawStyle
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

private const val LONG_WORD_MS = 1100L
private const val DIM = 0.2f // brightness of the words not sung yet, same as the preview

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
    val ns: Long
)

private fun buildWords(line: LrcLine, units: List<IntRange>): List<DWord> {
    val text = line.text
    val wt = line.wordTimings
    val out = ArrayList<DWord>()
    if (!wt.isNullOrEmpty()) {
        var idx = 0
        for (w in wt) {
            val start = text.indexOf(w.text, idx).let { if (it != -1) it else idx }
            val end = (start + w.text.length).coerceAtMost(text.length)
            if (end > start) out.add(DWord(w.startTime, w.duration, start, end))
            idx = (end + 1).coerceAtMost(text.length)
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
    return out.mapNotNull { w ->
        val us = units.indexOfFirst { it.first >= w.s }
        val ue = units.indexOfLast { it.first < w.e } + 1
        if (us < 0 || ue <= us) null else DWord(w.start, w.dur, us, ue)
    }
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
    val fx = remember(line) { FxState() }

    Canvas(modifier) {
        signal?.frame?.floatValue // new audio frame -> redraw
        val ns = System.nanoTime()
        val fsPx = style.fontSize.toPx()
        val c = DCtx(
            line, words, glyphs, boxes, baseLayout, units, progressMs(), signal, filledAlpha,
            fsPx / 30f, fsPx, (ns - T0) / 1e9f, fx, ns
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
    shadow: Shadow? = null, clipFrac: Float = 1f, drawStyle: DrawStyle? = null
) {
    val gl = c.glyphs[i] ?: return
    val b = c.boxes[i]
    val pivot = Offset((b.left + b.right) / 2f, (b.top + b.bottom) / 2f)
    withTransform({
        translate(dx, dy)
        if (rot != 0f) rotate(rot, pivot)
        if (sx != 1f || sy != 1f) scale(sx, sy, pivot)
    }) {
        val draw: DrawScope.() -> Unit = {
            if (brush != null) drawText(gl, brush = brush, topLeft = Offset(b.left, b.top), alpha = alpha, shadow = shadow, drawStyle = drawStyle)
            else drawText(gl, color = color, topLeft = Offset(b.left, b.top), alpha = alpha, shadow = shadow, drawStyle = drawStyle)
        }
        if (clipFrac < 1f) {
            clipRect(b.left - 1f, b.top - c.fsPx, b.left + (b.right - b.left) * clipFrac + 1f, b.bottom + c.fsPx) { draw() }
        } else draw()
    }
}

private fun hsl(h: Float, s: Float, l: Float, a: Float = 1f) =
    Color.hsl(((h % 360f) + 360f) % 360f, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f), a.coerceIn(0f, 1f))

/* ---------- Spectral Ink: each letter is a tank of colour filled by its own slice of the spectrum ---------- */
private fun DrawScope.drawInk(c: DCtx) {
    val n = c.glyphs.size
    for (i in 0 until n) {
        if (c.glyphs[i] == null) continue
        val f = i / max(1, n - 1).toFloat()
        val e = c.signal?.bandAt(f) ?: 0.5f
        val p = charProg(i, c.t, c.words)
        val b = c.boxes[i]
        val cy = (b.top + b.bottom) / 2f
        val cx = (b.left + b.right) / 2f
        val hue = 190f + f * 170f + (c.t / 1000f) * 18f
        val lvl = if (p > 0f) min(1f, 0.22f + e * 0.95f + (if (p < 1f) 0.15f else 0f)) else 0f
        val lift = if (p > 0f) e * 7f * c.u else 0f
        val g = Brush.linearGradient(
            colorStops = arrayOf(
                0f to hsl(hue, 1f, 0.58f),
                max(0f, lvl - 0.04f) to hsl(hue + 40f, 1f, 0.74f),
                lvl to Color.White.copy(alpha = DIM),
                1f to Color.White.copy(alpha = DIM)
            ),
            start = Offset(cx, cy + c.fsPx * 0.45f),
            end = Offset(cx, cy - c.fsPx * 0.55f)
        )
        val glow = if (p > 0f && p < 1f) Shadow(hsl(hue, 1f, 0.6f), blurRadius = 22f * c.u) else null
        glyph(c, i, dy = -lift, brush = g, alpha = c.a, shadow = glow)
    }
}

/* ---------- Shockwave: a ring on every kick, letters jump and split into red and cyan, sparks on every word ---------- */
private fun DrawScope.drawShock(c: DCtx) {
    val beat = c.signal?.beat?.floatValue ?: 0f
    val age = if (beat > 0.01f) min(1f, -ln(beat) / 5.28f) else 1f // seconds since the kick (beat decays 0.84 per 33 ms)
    val ws = size.width / 360f
    val ringR = age * 900f * ws
    val kk = exp(-age * 4f)
    val center = Offset(size.width / 2f, size.height / 2f)
    val shake = beat * 3f * c.u
    withTransform({ translate((Random.nextFloat() - 0.5f) * shake, (Random.nextFloat() - 0.5f) * shake) }) {
        if (kk > 0.02f && beat > 0.01f) {
            drawCircle(hsl(330f, 1f, 0.7f, kk * 0.6f * c.a), radius = ringR, center = center, style = Stroke(2f * c.u))
        }
        val n = c.glyphs.size
        for (i in 0 until n) {
            if (c.glyphs[i] == null) continue
            val b = c.boxes[i]
            val d = hypot((b.left + b.right) / 2f - center.x, (b.top + b.bottom) / 2f - center.y)
            val z = (d - ringR) / (70f * ws)
            val k = exp(-z * z) * kk * (if (beat > 0.01f) 1f else 0f)
            val off = -k * 24f * c.u
            val sc = 1f + k * 0.35f
            val p = charProg(i, c.t, c.words)
            if (k > 0.06f) {
                glyph(c, i, dx = -k * 7f * c.u, dy = off, sx = sc, sy = sc, color = Color(0xFFFF2864), alpha = 0.8f * c.a)
                glyph(c, i, dx = k * 7f * c.u, dy = off, sx = sc, sy = sc, color = Color(0xFF28E6FF), alpha = 0.8f * c.a)
            }
            if (p > 0f) {
                glyph(
                    c, i, dy = off, sx = sc, sy = sc,
                    color = if (p < 1f) Color.White else Color(0xFFFFD1EC), alpha = c.a,
                    shadow = Shadow(Color(0xFFFF4DA6), blurRadius = (if (p < 1f) 26f else 10f) * c.u)
                )
            } else glyph(c, i, dy = off, sx = sc, sy = sc, color = Color.White, alpha = DIM * c.a)
        }
        sparks(c, ws)
    }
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
    val mid = c.signal?.mid?.floatValue ?: 0f
    val wob = 0.3f + mid * 1.6f
    val assigned = BooleanArray(c.glyphs.size)
    for (w in c.words) {
        if (w.e <= w.s) continue
        val wp = if (w.dur <= 0L) 1f else ((c.t - w.start).toFloat() / w.dur).coerceIn(0f, 1f)
        val act = c.t >= w.start && c.t <= w.start + w.dur
        val s = when {
            !act -> 0f
            w.isLong -> 0.45f * sqrt(wp)
            else -> 0.1f * sin(PI.toFloat() * wp)
        }
        val amp = if (act) (if (w.isLong) 7f else 2f) * wob * c.u else 0f
        val firstB = c.boxes[w.s]
        val lastB = c.boxes[(w.e - 1).coerceAtMost(c.boxes.lastIndex)]
        val wcx = (firstB.left + lastB.right) / 2f
        for (i in w.s until w.e) {
            assigned[i] = true
            if (c.glyphs[i] == null) continue
            val b = c.boxes[i]
            val cx = (b.left + b.right) / 2f
            val dx = (cx - wcx) * s
            val dy = sin(c.nowS * 22f + (i - w.s) * 0.7f) * amp
            val p = charProg(i, c.t, c.words)
            glyph(c, i, dx = dx, dy = dy, sx = 1f + s, sy = 1f + s * 0.25f, color = Color.White, alpha = DIM * c.a)
            if (p > 0f) {
                glyph(
                    c, i, dx = dx, dy = dy, sx = 1f + s, sy = 1f + s * 0.25f,
                    color = if (act) Color(0xFFE6FFF9) else Color(0xFF7EF7DC), alpha = c.a,
                    shadow = if (act) Shadow(Color(0xFF2EF2C9), blurRadius = 24f * c.u) else null,
                    clipFrac = p
                )
            }
        }
        if (act && w.isLong) {
            val x0 = firstB.left + (firstB.left - wcx) * s
            val len = (lastB.right - firstB.left) * (1f + s) * wp
            val y0 = (firstB.top + firstB.bottom) / 2f + c.fsPx * 0.68f
            val path = Path()
            var xx = 0f
            while (xx <= len) {
                val yy = y0 + sin(xx * 0.25f - c.nowS * 26f) * amp * 0.7f
                if (xx == 0f) path.moveTo(x0, yy) else path.lineTo(x0 + xx, yy)
                xx += 3f * c.u
            }
            drawPath(path, Color(0xFF2EF2C9).copy(alpha = 0.25f * c.a), style = Stroke(9f * c.u))
            drawPath(path, Color(0xFF2EF2C9).copy(alpha = c.a), style = Stroke(3f * c.u))
        }
    }
    for (i in assigned.indices) {
        if (assigned[i] || c.glyphs[i] == null) continue
        val p = charProg(i, c.t, c.words)
        glyph(c, i, color = if (p > 0f) Color(0xFF7EF7DC) else Color.White, alpha = (if (p > 0f) 1f else DIM) * c.a)
    }
}

/* ---------- Waveform Ribbon: the words ride the real waveform and tilt along its slope ---------- */
private fun DrawScope.drawRibbon(c: DCtx) {
    val beat = c.signal?.beat?.floatValue ?: 0f
    val amp = c.fsPx * (0.7f + beat * 0.9f)
    val w = size.width
    fun wv(x: Float, row: Int): Float {
        val s = c.signal
        val v = if (s != null) s.waveAt(x / w * 0.47f + row * 0.21f)
        else sin(x * 0.03f + c.nowS * 4f) * 0.15f // no live audio: a calm wave
        return v * amp
    }
    val rows = c.layout.lineCount
    val ribbon = Brush.horizontalGradient(listOf(Color(0xFF5EC8FF), Color(0xFF9B8CFF), Color(0xFF5EEAD4)), startX = 0f, endX = w)
    for (r in 0 until rows) {
        val ry = (c.layout.getLineTop(r) + c.layout.getLineBottom(r)) / 2f + c.fsPx * 0.62f
        val path = Path()
        var x = 0f
        while (x <= w) {
            val y = ry + wv(x, r)
            if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
            x += 4f * c.u
        }
        drawPath(path, ribbon, alpha = 0.25f * c.a, style = Stroke(7f * c.u))
        drawPath(path, ribbon, alpha = c.a, style = Stroke(2.5f * c.u))
    }
    val n = c.glyphs.size
    for (i in 0 until n) {
        if (c.glyphs[i] == null) continue
        val b = c.boxes[i]
        val row = c.layout.getLineForOffset(c.units[i].first)
        val x = (b.left + b.right) / 2f
        val dy = wv(x, row)
        val ang = atan2(wv(x + 7f * c.u, row) - wv(x - 7f * c.u, row), 14f * c.u) * (180f / PI.toFloat())
        val p = charProg(i, c.t, c.words)
        if (p > 0f) {
            glyph(
                c, i, dy = dy, rot = ang,
                color = if (p < 1f) Color.White else hsl(200f + (x / w) * 80f, 1f, 0.8f), alpha = c.a,
                shadow = Shadow(Color(0xFF7AB8FF), blurRadius = (if (p < 1f) 24f else 8f) * c.u)
            )
        } else glyph(c, i, dy = dy, rot = ang, color = Color.White, alpha = DIM * c.a)
    }
}

/* ---------- 3D Soundstage extras: reverb-style echoes behind the line, and the room behind the list ---------- */

/** Four outlined copies of the current line fading backwards, spread along the stereo position of the sound. */
@Composable
fun StageEchoes(baseLayout: TextLayoutResult, signal: LyricSignal?, filledAlpha: Float, fontPx: Float, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        signal?.frame?.floatValue
        val pan = signal?.pan?.floatValue ?: 0f
        val beat = signal?.beat?.floatValue ?: 0f
        val u = fontPx / 30f
        val pivot = Offset(size.width / 2f, size.height / 2f)
        val panSpreadPx = 26.dp.toPx()
        for (k in 4 downTo 1) {
            withTransform({
                translate(pan * panSpreadPx * 0.35f * k, -9f * k * u)
                scale(1f - 0.06f * k, 1f - 0.06f * k, pivot)
            }) {
                drawText(
                    baseLayout, color = hsl(30f + 14f * k, 1f, 0.65f), alpha = (0.28f / k * (0.5f + beat) * filledAlpha).coerceIn(0f, 1f),
                    drawStyle = Stroke(1.2f * u)
                )
            }
        }
    }
}

/** A perspective floor grid and a glowing "sound source" that slides left and right with the stereo position. */
@Composable
fun LyricStageBackdrop(signal: LyricSignal?, anchorFraction: Float = 0.35f, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        signal?.frame?.floatValue
        val bass = signal?.bass?.floatValue ?: 0f
        val pan = signal?.pan?.floatValue ?: 0f
        val w = size.width
        val h = size.height
        val cx = w / 2f
        // The room sits right under the current line (which the list keeps at [anchorFraction] of its height),
        // so the grid and the sound source stay clear of the player controls at the bottom.
        val orbY = min(h - 26.dp.toPx(), h * anchorFraction + 170.dp.toPx())
        val vy = orbY - 90.dp.toPx()
        val gridColor = hsl(30f, 1f, 0.6f, 0.12f + bass * 0.2f)
        val floorEnd = min(h, orbY + 40.dp.toPx())
        for (i in -8..8) drawLine(gridColor, Offset(cx + i * w * 0.04f, vy), Offset(cx + i * w * 0.34f, floorEnd), strokeWidth = 1f)
        val phase = ((System.nanoTime() - T0) / 1e9f * 0.8f) % 1f
        for (j in 0 until 7) {
            val q = (j + phase) / 7f
            val y = vy + Math.pow(q.toDouble(), 2.1).toFloat() * (floorEnd - vy)
            drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
        }
        val ox = cx + pan * w * 0.38f
        val oy = orbY
        val r = 7.dp.toPx() + bass * 14.dp.toPx()
        drawCircle(
            Brush.radialGradient(listOf(Color(0xFFFFC878), Color.Transparent), center = Offset(ox, oy), radius = r * 2.6f),
            radius = r * 2.6f, center = Offset(ox, oy)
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
    Box(modifier.fillMaxWidth().lyricDesignMotion(design, true, 0, PREVIEW_LINE, elapsed, signal, perLetter)) {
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
                if (design == LyricDesign.SOUNDSTAGE) {
                    StageEchoes(bl, signal, 1f, with(density) { style.fontSize.toPx() }, Modifier.matchParentSize())
                }
                KaraokeText(
                    line = PREVIEW_LINE, isCurrent = true, progressMs = elapsed, style = style, baseLayout = bl,
                    filledAlpha = 1f, modifier = Modifier.fillMaxWidth(), fillColor = design.fillColor(),
                    design = design, signal = signal
                )
            }
        }
    }
}

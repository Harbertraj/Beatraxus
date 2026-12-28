package com.beatraxus.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.beatraxus.app.engine.AudioOutput
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

private val Trace = Color(0xFF67DDF5)
private val TraceOld = Color(0xFF8B7BFF)
private const val TRAIL_FRAMES = 5
private const val MAX_POINTS = 420

/** One reading of the live signal. [points] are (side, mid) pairs in -1..1, already auto-scaled. */
private class SoundFieldFrame(
    val points: List<Offset>,
    val correlation: Float,
    val widthPercent: Float,
    /** -1 all left, 0 centred, +1 all right. */
    val balance: Float,
    val stereo: Boolean
)

private fun analyze(capture: AudioOutput.LiveCapture, previousGain: Float): Pair<SoundFieldFrame, Float>? {
    val channels = capture.channels.coerceAtLeast(1)
    val frames = capture.samples.size / channels
    if (frames <= 0) return null
    var sumLR = 0.0
    var sumLL = 0.0
    var sumRR = 0.0
    var sumMid = 0.0
    var sumSide = 0.0
    var reach = 0f
    val stride = maxOf(1, (frames + MAX_POINTS - 1) / MAX_POINTS)
    val raw = ArrayList<Offset>(frames / stride + 1)
    for (i in 0 until frames) {
        val l = capture.samples[i * channels].coerceIn(-1f, 1f)
        val r = if (channels > 1) capture.samples[i * channels + 1].coerceIn(-1f, 1f) else l
        val mid = (l + r) * 0.5f
        val side = (r - l) * 0.5f // right channel leans right on screen
        sumLR += l.toDouble() * r
        sumLL += l.toDouble() * l
        sumRR += r.toDouble() * r
        sumMid += mid.toDouble() * mid
        sumSide += side.toDouble() * side
        reach = maxOf(reach, abs(mid) + abs(side))
        if (i % stride == 0) raw.add(Offset(side, mid))
    }
    // Auto zoom so quiet music still fills the scope: shrinks at once, grows back slowly.
    val wanted = if (reach > 0.001f) (0.92f / reach).coerceAtMost(8f) else previousGain
    val gain = if (wanted < previousGain) wanted else previousGain + (wanted - previousGain) * 0.08f
    val correlation = if (sumLL > 1e-12 && sumRR > 1e-12) {
        (sumLR / sqrt(sumLL * sumRR)).toFloat().coerceIn(-1f, 1f)
    } else 0f
    val width = (sqrt(sumSide / frames) / sqrt(sumMid / frames).coerceAtLeast(1e-9) * 100.0).toFloat().coerceIn(0f, 200f)
    val left = sqrt(sumLL / frames)
    val right = sqrt(sumRR / frames)
    val balance = if (left + right > 1e-6) ((right - left) / (right + left)).toFloat() else 0f
    val points = raw.map { Offset(it.x * gain, it.y * gain) }
    return SoundFieldFrame(points, correlation, width, balance, channels > 1) to gain
}

/** Live stereo sound field: a vectorscope with a fading trail, a phase correlation bar, width and balance. */
@Composable
fun SoundFieldPanel(
    captureLiveWindow: () -> AudioOutput.LiveCapture?,
    modifier: Modifier = Modifier
) {
    val capture by rememberUpdatedState(captureLiveWindow)
    // Newest first.
    var trail by remember { mutableStateOf<List<SoundFieldFrame>>(emptyList()) }

    LaunchedEffect(Unit) {
        var gain = 1f
        while (isActive) {
            val window = runCatching { capture() }.getOrNull()
            if (window != null) {
                analyze(window, gain)?.let { (frame, newGain) ->
                    gain = newGain
                    trail = (listOf(frame) + trail).take(TRAIL_FRAMES)
                }
            }
            delay(50)
        }
    }

    val now = trail.firstOrNull()
    val correlation by animateFloatAsState(now?.correlation ?: 0f, tween(140), label = "soundFieldCorrelation")

    val panelShape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(panelShape)
            .background(Color.White.copy(0.04f))
            .border(0.6.dp, Color.White.copy(0.08f), panelShape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("SOUND FIELD", color = Color.White.copy(0.4f), fontSize = 10.sp, fontWeight = FontWeight.Bold)

        // Small scope on the left, the readings beside it.
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            val scopeShape = RoundedCornerShape(12.dp)
            Box(
                modifier = Modifier
                    .size(124.dp)
                    .clip(scopeShape)
                    .background(Brush.radialGradient(listOf(Color(0xFF132436), Color(0xFF05070B))))
                    .border(0.6.dp, Trace.copy(alpha = 0.18f), scopeShape)
            ) {
                Canvas(Modifier.fillMaxSize().padding(14.dp)) {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val radius = size.minDimension / 2f
                    val grid = Color.White.copy(alpha = 0.10f)
                    val thin = 1.dp.toPx()
                    fun diamond(r: Float) = Path().apply {
                        moveTo(c.x, c.y - r)
                        lineTo(c.x + r, c.y)
                        lineTo(c.x, c.y + r)
                        lineTo(c.x - r, c.y)
                        close()
                    }
                    drawPath(diamond(radius), grid, style = Stroke(thin))
                    drawPath(diamond(radius * 0.5f), grid.copy(alpha = 0.06f), style = Stroke(thin))
                    // Mono and side axes, then the left-only and right-only diagonals.
                    drawLine(grid, Offset(c.x, c.y - radius), Offset(c.x, c.y + radius), thin)
                    drawLine(grid, Offset(c.x - radius, c.y), Offset(c.x + radius, c.y), thin)
                    val d = radius * 0.5f
                    drawLine(grid, Offset(c.x - d, c.y - d), Offset(c.x + d, c.y + d), thin)
                    drawLine(grid, Offset(c.x + d, c.y - d), Offset(c.x - d, c.y + d), thin)

                    // Oldest first, so the newest reading is on top.
                    for (age in trail.indices.reversed()) {
                        val strength = 1f - age / TRAIL_FRAMES.toFloat()
                        val color = if (age < 2) Trace else TraceOld
                        val dots = trail[age].points.map { Offset(c.x + it.x * radius, c.y - it.y * radius) }
                        if (age == 0) {
                            drawPoints(dots, PointMode.Points, color.copy(alpha = 0.10f), 6.dp.toPx(), StrokeCap.Round)
                        }
                        drawPoints(dots, PointMode.Points, color.copy(alpha = 0.75f * strength * strength), 1.8.dp.toPx(), StrokeCap.Round)
                    }
                }
                ScopeLabel("L", Modifier.align(Alignment.TopStart).padding(start = 4.dp))
                ScopeLabel("R", Modifier.align(Alignment.TopEnd).padding(end = 4.dp))
                if (now == null) {
                    Text(
                        "No signal",
                        color = Color.White.copy(0.55f),
                        fontSize = 11.sp,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }

            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FieldStat("Width", now?.let { "${it.widthPercent.roundToInt()}%" } ?: "—")
                FieldStat("Balance", now?.let { balanceText(it.balance) } ?: "—")
                FieldStat("Channels", now?.let { if (it.stereo) "L / R" else "Mono" } ?: "—")
                FieldStat("Phase", now?.let { String.format(Locale.US, "%+.2f", it.correlation) } ?: "—")
            }
        }

        // Phase correlation: -1 (out of phase) at the left, +1 (in phase) at the right.
        Canvas(Modifier.fillMaxWidth().height(8.dp)) {
            val y = size.height / 2f
            val inset = size.height / 2f
            val span = size.width - inset * 2f
            drawLine(
                Brush.horizontalGradient(listOf(Color(0xFFFF5B6E), Color(0xFFF6C94C), Color(0xFF43E97B))),
                Offset(inset, y), Offset(inset + span, y), 3.dp.toPx(), StrokeCap.Round
            )
            drawLine(Color.Black.copy(alpha = 0.6f), Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), 1.dp.toPx())
            if (now != null) {
                val x = inset + span * (correlation + 1f) / 2f
                drawCircle(Color.White, size.height / 2f, Offset(x, y))
            }
        }
    }
}

private fun balanceText(balance: Float): String {
    val percent = (abs(balance) * 100).roundToInt()
    return when {
        percent < 2 -> "Center"
        balance < 0 -> "L $percent%"
        else -> "R $percent%"
    }
}

@Composable
private fun ScopeLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, color = Color.White.copy(0.45f), fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = modifier.padding(4.dp))
}

@Composable
private fun FieldStat(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White.copy(0.45f), fontSize = 11.sp)
        Text(value, color = Trace, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

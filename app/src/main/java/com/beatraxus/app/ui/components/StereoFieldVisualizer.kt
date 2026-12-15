package com.beatraxus.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.beatraxus.app.engine.AudioOutput
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.Locale
import kotlin.math.sqrt

private data class StereoFieldFrame(
    val points: FloatArray,
    val correlation: Float,
    val widthPercent: Float,
    val stereo: Boolean
)

@Composable
fun StereoFieldVisualizerDialog(
    captureLiveWindow: () -> AudioOutput.LiveCapture?,
    onDismiss: () -> Unit
) {
    var frame by remember { mutableStateOf<StereoFieldFrame?>(null) }

    LaunchedEffect(captureLiveWindow) {
        while (isActive) {
            val capture = runCatching { captureLiveWindow() }.getOrNull()
            if (capture != null && capture.samples.isNotEmpty()) {
                val channels = capture.channels.coerceAtLeast(1)
                val frameCount = capture.samples.size / channels
                if (frameCount > 0) {
                    val stride = maxOf(1, frameCount / 280)
                    val points = FloatArray(((frameCount + stride - 1) / stride) * 2)
                    var pointIndex = 0
                    var sumLR = 0.0
                    var sumLL = 0.0
                    var sumRR = 0.0
                    var sumMid = 0.0
                    var sumSide = 0.0
                    for (i in 0 until frameCount) {
                        val left = capture.samples[i * channels].coerceIn(-1f, 1f)
                        val right = if (channels > 1) capture.samples[i * channels + 1].coerceIn(-1f, 1f) else left
                        val mid = (left + right) * 0.5f
                        val side = (left - right) * 0.5f
                        sumLR += left.toDouble() * right
                        sumLL += left.toDouble() * left
                        sumRR += right.toDouble() * right
                        sumMid += mid.toDouble() * mid
                        sumSide += side.toDouble() * side
                        if (i % stride == 0 && pointIndex + 1 < points.size) {
                            points[pointIndex++] = mid
                            points[pointIndex++] = side
                        }
                    }
                    val correlation = if (sumLL > 1e-12 && sumRR > 1e-12) {
                        (sumLR / sqrt(sumLL * sumRR)).toFloat().coerceIn(-1f, 1f)
                    } else 0f
                    val midRms = sqrt(sumMid / frameCount).coerceAtLeast(1e-9)
                    val sideRms = sqrt(sumSide / frameCount)
                    val width = (sideRms / midRms * 100.0).toFloat().coerceIn(0f, 200f)
                    frame = StereoFieldFrame(points.copyOf(pointIndex), correlation, width, channels > 1)
                }
            }
            delay(50)
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.94f),
            color = Color(0xFF101319),
            shape = RoundedCornerShape(28.dp),
            tonalElevation = 8.dp
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("STEREO FIELD", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Black, letterSpacing = 1.1.sp)
                        Text("Live mid / side vectorscope", color = Color.White.copy(0.55f), fontSize = 12.sp)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White.copy(0.8f))
                    }
                }

                Canvas(
                    modifier = Modifier.fillMaxWidth().height(270.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF080B10))
                ) {
                    val center = Offset(size.width * 0.5f, size.height * 0.5f)
                    val radius = size.minDimension * 0.39f
                    drawCircle(Color.White.copy(alpha = 0.08f), radius, center, style = Stroke(1.dp.toPx()))
                    drawCircle(Color.White.copy(alpha = 0.045f), radius * 0.55f, center, style = Stroke(1.dp.toPx()))
                    drawLine(Color.White.copy(alpha = 0.10f), Offset(center.x - radius, center.y), Offset(center.x + radius, center.y), 1.dp.toPx())
                    drawLine(Color.White.copy(alpha = 0.10f), Offset(center.x, center.y - radius), Offset(center.x, center.y + radius), 1.dp.toPx())
                    frame?.points?.let { points ->
                        for (i in points.indices step 2) {
                            val x = center.x + points[i] * radius
                            val y = center.y - points[i + 1] * radius
                            drawCircle(Color(0xFF67DDF5).copy(alpha = 0.42f), 1.8.dp.toPx(), Offset(x, y))
                        }
                    }
                    drawCircle(Color(0xFF67DDF5).copy(alpha = 0.65f), 2.dp.toPx(), center)
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("MID  ← →  MID", color = Color.White.copy(0.38f), fontSize = 9.sp, letterSpacing = 0.8.sp)
                    Text("SIDE  ↑ ↓  SIDE", color = Color.White.copy(0.38f), fontSize = 9.sp, letterSpacing = 0.8.sp)
                }

                if (frame == null) {
                    Text("Waiting for playback signal…", color = Color.White.copy(0.55f), fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    StereoStat("CORRELATION", frame?.let { String.format(Locale.US, "%.2f", it.correlation) } ?: "—", Modifier.weight(1f))
                    StereoStat("STEREO WIDTH", frame?.let { "${it.widthPercent.toInt()}%" } ?: "—", Modifier.weight(1f))
                    StereoStat("CHANNELS", frame?.let { if (it.stereo) "L / R" else "MONO" } ?: "—", Modifier.weight(1f))
                }
                Text(
                    "Measured from the live PCM output. Correlation near +1 is centered; values below 0 indicate out-of-phase content.",
                    color = Color.White.copy(0.43f), fontSize = 10.sp, lineHeight = 14.sp
                )
            }
        }
    }
}

@Composable
private fun StereoStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(0.055f)).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(label, color = Color.White.copy(0.42f), fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
        Text(value, color = Color(0xFF78E4F8), fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

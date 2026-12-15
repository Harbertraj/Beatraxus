package com.beatraxus.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.beatraxus.app.depth3d.Depth3DQuality
import com.beatraxus.app.depth3d.ai.DepthBenchmark
import com.beatraxus.app.depth3d.ai.DepthModel
import com.beatraxus.app.depth3d.ai.DepthModelManager
import com.beatraxus.app.depth3d.ai.DepthModelState
import com.beatraxus.app.ui.theme.themeAccentOr

/**
 * The "AI 3D" panel. For now it manages the depth model and measures its speed on this phone; the 3D picture itself
 * is not drawn yet, and the panel says so.
 */
@Composable
internal fun VideoDepth3DSection(quality: Depth3DQuality, onQuality: (Depth3DQuality) -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val accent = themeAccentOr(Color(0xFFFF8F00))
    val states = DepthModel.entries.associateWith { model -> DepthModelManager.state(model).collectAsState().value }
    val benchmark by DepthBenchmark.state.collectAsState()
    val anyInstalled = states.values.any { it == DepthModelState.Installed }

    LaunchedEffect(Unit) { DepthModelManager.refresh(context) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.ViewInAr, null, tint = accent)
            Spacer(Modifier.width(10.dp))
            Text("Transform ordinary videos into immersive depth", color = Color.White.copy(0.7f), fontSize = 13.sp)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "The 3D picture is not available yet. This version downloads the AI model and measures how fast your " +
                "phone runs it. Your video plays as normal.",
            color = Color.White,
            fontSize = 13.sp,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(0.10f))
                .border(1.dp, accent.copy(0.5f), RoundedCornerShape(12.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp)
        )

        SettingSectionHeader("AI model")
        DepthModel.entries.forEach { model ->
            DepthModelRow(
                model = model,
                state = states.getValue(model),
                accent = accent,
                deleteEnabled = benchmark.running == null,
                onDownload = { DepthModelManager.download(context, model) },
                onCancel = { DepthModelManager.cancel(model) },
                onDelete = { DepthModelManager.delete(context, model) }
            )
        }
        Text(
            "Start with Standard. The other two are only needed to compare speed. Downloads use your current " +
                "connection, including mobile data.",
            color = Color.White.copy(0.55f),
            fontSize = 12.sp
        )

        SettingSectionHeader("AI quality")
        Depth3DQuality.entries.forEach { option ->
            Row(
                modifier = Modifier.fillMaxWidth().clickable { onQuality(option) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = quality == option,
                    onClick = { onQuality(option) },
                    colors = RadioButtonDefaults.colors(selectedColor = accent, unselectedColor = Color.White.copy(0.6f))
                )
                Text(option.label, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Text("${option.inputWidth}×${option.inputHeight}", color = Color.White.copy(0.55f), fontSize = 12.sp)
            }
        }

        SettingSectionHeader("Status")
        val fastest = benchmark.fastest(quality)
        InfoRow("Model", if (anyInstalled) "Installed" else "Not installed")
        InfoRow("Fastest provider", fastest?.provider?.label ?: "Not measured yet")
        InfoRow("Time per depth map", fastest?.medianMs?.let { "${it.toInt()} ms" } ?: "Not measured yet")
        InfoRow("Processing", benchmark.running?.let { "Benchmarking" } ?: "Idle")

        Spacer(Modifier.height(8.dp))
        val running = benchmark.running
        if (running != null) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = accent)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(running, color = Color.White.copy(0.7f), fontSize = 12.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = { DepthBenchmark.cancel() }) { Text("Stop", color = accent) }
            }
        } else {
            TextButton(onClick = { DepthBenchmark.start(context, quality) }, enabled = anyInstalled) {
                Text(
                    if (anyInstalled) "Run benchmark (${quality.label})" else "Download a model to run the benchmark",
                    color = if (anyInstalled) accent else Color.White.copy(0.35f),
                    fontWeight = FontWeight.Bold
                )
            }
        }
        benchmark.message?.let { Text(it, color = Color(0xFFFF6E6E), fontSize = 12.sp) }
        benchmark.results.forEach { r ->
            Text(
                "${r.quality.label} · ${r.model.label} · ${r.provider.label}: " +
                    (r.medianMs?.let { "${it.toInt()} ms" } ?: "failed (${r.error})"),
                color = Color.White.copy(0.8f),
                fontSize = 12.sp,
                modifier = Modifier.padding(vertical = 2.dp)
            )
        }
        if (benchmark.results.isNotEmpty()) {
            TextButton(onClick = { clipboard.setText(AnnotatedString(benchmark.report())) }) {
                Text("Copy results", color = accent)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "Pause the video first for steadier numbers. A full run can take a few minutes and uses battery and " +
                "may warm the phone.",
            color = Color.White.copy(0.55f),
            fontSize = 12.sp
        )
    }
}

@Composable
private fun DepthModelRow(
    model: DepthModel,
    state: DepthModelState,
    accent: Color,
    deleteEnabled: Boolean,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(0.05f))
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(model.label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                val status = when (state) {
                    DepthModelState.NotInstalled -> "Not installed · ${model.sizeLabel}"
                    is DepthModelState.Downloading -> "Downloading ${(state.progress * 100).toInt()}%"
                    DepthModelState.Installed -> "Installed · ${model.sizeLabel}"
                    is DepthModelState.Failed -> state.reason
                }
                Text(
                    status,
                    color = if (state is DepthModelState.Failed) Color(0xFFFF6E6E) else Color.White.copy(0.6f),
                    fontSize = 12.sp
                )
            }
            when (state) {
                is DepthModelState.Downloading -> TextButton(onClick = onCancel) { Text("Cancel", color = accent) }
                DepthModelState.Installed -> TextButton(onClick = onDelete, enabled = deleteEnabled) {
                    Text("Delete", color = if (deleteEnabled) accent else Color.White.copy(0.35f))
                }
                else -> TextButton(onClick = onDownload) { Text("Download", color = accent) }
            }
        }
        if (state is DepthModelState.Downloading) {
            LinearProgressIndicator(
                progress = { state.progress },
                modifier = Modifier.fillMaxWidth(),
                color = accent
            )
        }
    }
}

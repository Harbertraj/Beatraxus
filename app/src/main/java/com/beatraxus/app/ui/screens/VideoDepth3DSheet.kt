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
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.beatraxus.app.depth3d.Depth3DQuality
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.beatraxus.app.depth3d.Depth3DBlock
import com.beatraxus.app.depth3d.Depth3DMode
import com.beatraxus.app.depth3d.Depth3DSettings
import com.beatraxus.app.depth3d.ai.Depth3DRuntime
import com.beatraxus.app.depth3d.ai.Depth3DStatus
import com.beatraxus.app.depth3d.sensor.DeviceMotionController
import com.beatraxus.app.viewmodel.VideoPlayerUiState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.runtime.rememberUpdatedState
import com.beatraxus.app.depth3d.ai.DepthBenchmark
import com.beatraxus.app.depth3d.ai.DepthModel
import com.beatraxus.app.depth3d.ai.DepthModelManager
import com.beatraxus.app.depth3d.ai.DepthModelRecommender
import com.beatraxus.app.depth3d.ai.DeviceProfile
import com.beatraxus.app.depth3d.ai.DepthModelState
import com.beatraxus.app.ui.theme.themeAccentOr

/**
 * The "AI 3D" panel: on/off, the five output modes, the depth sliders, and the AI model with its status. The title
 * and the close button belong to the sheet it sits in, like for every other player sheet.
 */
@Composable
internal fun VideoDepth3DSection(
    uiState: VideoPlayerUiState,
    onSettings: (Depth3DSettings) -> Unit,
    onPauseBooster: () -> Unit
) {
    val context = LocalContext.current
    val accent = themeAccentOr(Color(0xFFFF8F00))
    val settings = uiState.depth3d
    val states = DepthModel.entries.associateWith { model -> DepthModelManager.state(model).collectAsState().value }
    val anyInstalled = states.values.any { it == DepthModelState.Installed }
    val status by Depth3DRuntime.status.collectAsState()
    var advanced by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { DepthModelManager.refresh(context) }

    Column(modifier = Modifier.fillMaxWidth()) {
        // Header: what it is, and the switch.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(if (settings.enabled) accent.copy(0.16f) else Color.White.copy(0.05f))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.ViewInAr, null, tint = accent)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    if (settings.enabled) "AI 3D is on" else "AI 3D is off",
                    color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold
                )
                Text("Transform ordinary videos into immersive depth", color = Color.White.copy(0.6f), fontSize = 12.sp)
            }
            Switch(
                checked = settings.enabled,
                enabled = anyInstalled,
                onCheckedChange = { onSettings(settings.copy(enabled = it)) },
                colors = SwitchDefaults.colors(checkedThumbColor = accent, checkedTrackColor = accent.copy(0.4f))
            )
        }

        if (!anyInstalled) {
            DepthNotice(
                "AI 3D is unavailable until the AI depth model is installed. Standard (50 MB) is the one to start " +
                    "with. Downloads use your current connection, including mobile data.",
                accent
            )
            val standard = states.getValue(DepthModel.FP16)
            DepthModelRow(
                model = DepthModel.FP16,
                state = standard,
                accent = accent,
                deleteEnabled = false,
                onDownload = { DepthModelManager.download(context, DepthModel.FP16) },
                onCancel = { DepthModelManager.cancel(DepthModel.FP16) },
                onDelete = {}
            )
        } else {
            if (settings.enabled) {
                val message = when (uiState.depth3dBlock) {
                    // Switched on but no depth map yet: the model is loading or the first picture is being made.
                    Depth3DBlock.NONE -> when (val st = status) {
                        is Depth3DStatus.Loading -> "Starting AI 3D: loading ${st.model.label}. The 3D effect appears in a few seconds."
                        Depth3DStatus.Idle -> "Starting AI 3D. The 3D effect appears after the first picture is processed. Keep the video playing."
                        else -> null
                    }
                    Depth3DBlock.HDR ->
                        "AI 3D is unavailable for HDR and Dolby Vision video. This video plays in its original quality."
                    Depth3DBlock.FPS_BOOSTER ->
                        "The FPS Booster is on. It and AI 3D both draw the video, and cannot do it together yet."
                    Depth3DBlock.REPLAY ->
                        "Starting AI 3D: switching the player over from the FPS Booster. The video carries on from the same spot."
                }
                if (message != null) {
                    DepthNotice(message, accent)
                    if (uiState.depth3dBlock == Depth3DBlock.FPS_BOOSTER && uiState.fpsBooster.isOn) {
                        TextButton(onClick = onPauseBooster) {
                            Text("Pause FPS Booster for AI 3D", color = accent, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            "AI 3D starts right away, no need to open the video again. The booster comes back when you switch AI 3D off.",
                            color = Color.White.copy(0.55f), fontSize = 12.sp
                        )
                    }
                }
            }
            if (uiState.depth3dSuspendedBooster && uiState.depth3dBlock != Depth3DBlock.FPS_BOOSTER) {
                Text(
                    "FPS Booster is paused for AI 3D. It comes back when you switch AI 3D off.",
                    color = Color.White.copy(0.6f), fontSize = 12.sp,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            Spacer(Modifier.height(10.dp))
            DepthPreviewCard(settings.mode, accent)

            SettingSectionHeader("For your phone screen")
            Depth3DMode.entries.filter { !it.stereoscopic }.forEach { mode ->
                DepthModeRow(mode, settings.mode == mode, accent) { onSettings(settings.copy(mode = mode)) }
            }
            if (settings.mode == Depth3DMode.PARALLAX) {
                val hasSensor = remember { DeviceMotionController.isAvailable(context) }
                SwitchRow(
                    title = "Motion tracking",
                    subtitle = if (hasSensor) "The picture follows how you tilt the phone"
                    else "This phone has no motion sensor, so the view stays centred",
                    checked = settings.motionTracking && hasSensor,
                    enabled = hasSensor,
                    accent = accent
                ) { onSettings(settings.copy(motionTracking = it)) }
            }

            SettingSectionHeader("Stereoscopic (needs 3D equipment)")
            Text(
                "These three make a left-eye and a right-eye picture. They only look 3D on a matching 3D display or " +
                    "viewer, or with red/cyan glasses. On a normal screen they look like a doubled picture.",
                color = Color.White.copy(0.55f), fontSize = 12.sp,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            Depth3DMode.entries.filter { it.stereoscopic }.forEach { mode ->
                DepthModeRow(mode, settings.mode == mode, accent) { onSettings(settings.copy(mode = mode)) }
            }

            SettingSectionHeader("Depth")
            DepthSlider("Depth Strength", settings.depthStrength, accent) { onSettings(settings.copy(depthStrength = it)) }
            DepthSlider("Foreground Separation", settings.foregroundSeparation, accent) {
                onSettings(settings.copy(foregroundSeparation = it))
            }
            DepthSlider("Background Depth", settings.backgroundDepth, accent) {
                onSettings(settings.copy(backgroundDepth = it))
            }
            DepthSlider("Edge Protection", settings.edgeProtection, accent) {
                onSettings(settings.copy(edgeProtection = it))
            }
            if (settings.mode == Depth3DMode.PARALLAX && settings.motionTracking) {
                DepthSlider("Motion Sensitivity", settings.motionSensitivity, accent) {
                    onSettings(settings.copy(motionSensitivity = it))
                }
            }

            SettingSectionHeader("AI quality")
            Depth3DQuality.entries.forEach { option ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { onSettings(settings.copy(quality = option)) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = settings.quality == option,
                        onClick = { onSettings(settings.copy(quality = option)) },
                        colors = RadioButtonDefaults.colors(selectedColor = accent, unselectedColor = Color.White.copy(0.6f))
                    )
                    Text(option.label, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Text(qualityHint(option), color = Color.White.copy(0.55f), fontSize = 12.sp)
                }
            }

            DepthModelPicker(
                selected = settings.model,
                states = states,
                quality = settings.quality,
                accent = accent,
                onSelect = { onSettings(settings.copy(model = it)) }
            )

            SettingSectionHeader("Status")
            InfoRow("AI model in use", modelInUse(status, settings.enabled))
            InfoRow("Installed models", installedModelsLabel(states))
            InfoRow("Inference provider", providerInUse(status))
            InfoRow("Processing", statusLabel(status, settings.enabled))
        }

        // Advanced: model management and the speed test. Always reachable, also when nothing is installed yet.
        Row(
            modifier = Modifier.fillMaxWidth().clickable { advanced = !advanced }.padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Advanced settings", color = Color.White.copy(0.7f), fontSize = 14.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f))
            Icon(if (advanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = Color.White.copy(0.7f))
        }
        if (advanced) DepthAdvanced(settings.quality, states, accent)

        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "AI processing can use more battery, warm the phone and lower performance on slower phones. " +
                    "The video plays normally if it cannot keep up.",
                color = Color.White.copy(0.55f), fontSize = 12.sp, modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { onSettings(settings.resetSliders()) }) { Text("Reset", color = accent) }
        }
    }
}

/**
 * Which AI model AI 3D runs. Auto (the default) uses the best installed model for this phone. Picking a model by hand
 * overrides that; when the pick differs from what suits the phone, the recommended models are listed below it.
 */
@Composable
private fun DepthModelPicker(
    selected: DepthModel?,
    states: Map<DepthModel, DepthModelState>,
    quality: Depth3DQuality,
    accent: Color,
    onSelect: (DepthModel?) -> Unit
) {
    val context = LocalContext.current
    val device = remember { DeviceProfile.from(context) }
    val benchmark by DepthBenchmark.state.collectAsState()
    val installed = states.filterValues { it == DepthModelState.Installed }.keys
    val recommendation = DepthModelRecommender.recommend(device, benchmark.fastest(quality)?.model?.takeIf { it in installed })
    val autoModel = DepthModelRecommender.resolve(null, installed, recommendation)
    // A pick that is no longer installed behaves like Auto, so it is shown as Auto.
    val manual = selected?.takeIf { it in installed }

    SettingSectionHeader("AI model")
    Text(
        "${device.tier.label} detected. ${recommendation.reason}.",
        color = Color.White.copy(0.55f), fontSize = 12.sp
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        RadioButton(
            selected = manual == null,
            onClick = { onSelect(null) },
            colors = RadioButtonDefaults.colors(selectedColor = accent, unselectedColor = Color.White.copy(0.6f))
        )
        Column(modifier = Modifier.weight(1f)) {
            Text("Auto", color = Color.White, fontSize = 15.sp)
            Text(
                autoModel?.let { "Uses ${it.label}, the best for this phone" } ?: "Uses the best model for this phone",
                color = Color.White.copy(0.55f), fontSize = 12.sp
            )
        }
    }
    installed.sortedBy { it.ordinal }.forEach { model ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(
                selected = manual == model,
                onClick = { onSelect(model) },
                colors = RadioButtonDefaults.colors(selectedColor = accent, unselectedColor = Color.White.copy(0.6f))
            )
            Text(model.label, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Text(model.sizeLabel, color = Color.White.copy(0.55f), fontSize = 12.sp)
        }
    }
    if (installed.size < DepthModel.entries.size) {
        Text(
            "Other models can be downloaded under Advanced settings.",
            color = Color.White.copy(0.55f), fontSize = 12.sp
        )
    }

    // Changed by hand to something other than what suits the phone: show what is recommended.
    if (manual != null && manual != autoModel) {
        Spacer(Modifier.height(6.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White.copy(0.05f))
                .padding(12.dp)
        ) {
            Text("Recommended for this phone", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            recommendation.ranked.forEachIndexed { index, model ->
                val note = when {
                    model == manual -> "in use"
                    model !in installed -> "not installed"
                    else -> null
                }
                Text(
                    "${index + 1}. ${model.label}" + (note?.let { " · $it" } ?: ""),
                    color = if (index == 0) accent else Color.White.copy(0.75f),
                    fontSize = 13.sp,
                    fontWeight = if (index == 0) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}

private fun qualityHint(quality: Depth3DQuality) = when (quality) {
    Depth3DQuality.PERFORMANCE -> "Fastest, coarse edges"
    Depth3DQuality.BALANCED -> "Recommended"
    Depth3DQuality.QUALITY -> "Finest, slowest"
}

private fun installedModelsLabel(states: Map<DepthModel, DepthModelState>): String {
    val installed = states.filterValues { it == DepthModelState.Installed }.keys
    return if (installed.isEmpty()) "Not installed" else installed.joinToString(", ") { it.label }
}

private fun modelInUse(status: Depth3DStatus, enabled: Boolean): String = when {
    !enabled -> "Off"
    status is Depth3DStatus.Running -> status.model.label
    status is Depth3DStatus.Loading -> "${status.model.label} (loading)"
    else -> "Not started"
}

private fun providerInUse(status: Depth3DStatus): String = when (status) {
    is Depth3DStatus.Running -> status.provider.label
    is Depth3DStatus.Loading -> status.provider.label
    else -> "Not started"
}

private fun statusLabel(status: Depth3DStatus, enabled: Boolean): String = when {
    !enabled -> "Off"
    else -> when (status) {
        Depth3DStatus.Idle -> "Waiting for the video"
        Depth3DStatus.NoModel -> "No model installed"
        is Depth3DStatus.Loading -> "Loading the model"
        is Depth3DStatus.Running -> "Running, ${status.millis} ms per depth map"
        is Depth3DStatus.Failed -> "Stopped: ${status.reason}. The video plays normally."
    }
}

@Composable
private fun DepthNotice(text: String, accent: Color) {
    Text(
        text,
        color = Color.White,
        fontSize = 13.sp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(0.10f))
            .border(1.dp, accent.copy(0.5f), RoundedCornerShape(12.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp)
    )
}

@Composable
private fun DepthModeRow(mode: Depth3DMode, selected: Boolean, accent: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) accent.copy(0.16f) else Color.White.copy(0.05f))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(selectedColor = accent, unselectedColor = Color.White.copy(0.6f))
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(mode.label, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(modeDescription(mode), color = Color.White.copy(0.6f), fontSize = 12.sp)
        }
    }
}

private fun modeDescription(mode: Depth3DMode) = when (mode) {
    Depth3DMode.CINEMA -> "Glasses-free. The AI separates near from far; the far side softens and cools, the near side stands out"
    Depth3DMode.PARALLAX -> "Glasses-free. Near and far move at different rates as you tilt the phone"
    Depth3DMode.SBS -> "Left-eye and right-eye pictures side by side, for 3D displays and viewers"
    Depth3DMode.TOP_AND_BOTTOM -> "Left-eye picture above the right-eye one, for 3D displays and viewers"
    Depth3DMode.ANAGLYPH -> "Red/cyan picture. Needs red/cyan glasses"
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    accent: Color,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(0.05f))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Color.White.copy(0.6f), fontSize = 12.sp)
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = accent, checkedTrackColor = accent.copy(0.4f))
        )
    }
}

@Composable
private fun DepthSlider(label: String, value: Float, accent: Color, onChange: (Float) -> Unit) {
    ColorSliderRow(
        label = label,
        value = value * 100f,
        valueRange = 0f..100f,
        onValueChange = { onChange((it / 100f).coerceIn(0f, 1f)) },
        mxOrange = accent,
        format = "%.0f%%"
    )
}

@Composable
private fun DepthAdvanced(
    quality: Depth3DQuality,
    states: Map<DepthModel, DepthModelState>,
    accent: Color
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val benchmark by DepthBenchmark.state.collectAsState()
    val anyInstalled = states.values.any { it == DepthModelState.Installed }
    Column(modifier = Modifier.fillMaxWidth()) {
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
            "Start with Standard. The other two are only needed to compare speed. Model: Depth Anything V2 Small " +
                "(Apache-2.0). Downloads use your current connection, including mobile data.",
            color = Color.White.copy(0.55f),
            fontSize = 12.sp
        )

        SettingSectionHeader("Speed test")
        val fastest = benchmark.fastest(quality)
        InfoRow("Fastest provider", fastest?.provider?.label ?: "Not measured yet")
        InfoRow("Time per depth map", fastest?.medianMs?.let { "${it.toInt()} ms" } ?: "Not measured yet")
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
        Text(
            "The test picks the fastest model and provider for AI 3D. Pause the video first for steadier numbers; a " +
                "full run can take a few minutes and may warm the phone.",
            color = Color.White.copy(0.55f),
            fontSize = 12.sp
        )
    }
}

/**
 * A fixed drawing of what depth separation means: a far layer, a near layer and a depth bar, laid out the way the
 * chosen mode shows them. It is not the video and not the AI's output, and it says so.
 */
@Composable
private fun DepthPreviewCard(mode: Depth3DMode, accent: Color) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(0.05f))
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(mode.label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text("Illustration, not your video", color = Color.White.copy(0.5f), fontSize = 11.sp)
        }
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth().height(96.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(8.dp))) {
                when (mode) {
                    Depth3DMode.CINEMA -> drawScene(Offset.Zero, size, 0f, hazy = true)
                    Depth3DMode.PARALLAX -> drawScene(Offset.Zero, size, size.width * 0.04f, hazy = false)
                    Depth3DMode.SBS -> {
                        val half = Size(size.width / 2f - 2f, size.height)
                        drawScene(Offset.Zero, half, -half.width * 0.05f, hazy = false)
                        drawScene(Offset(size.width / 2f + 2f, 0f), half, half.width * 0.05f, hazy = false)
                    }
                    Depth3DMode.TOP_AND_BOTTOM -> {
                        val half = Size(size.width, size.height / 2f - 2f)
                        drawScene(Offset.Zero, half, -half.width * 0.03f, hazy = false)
                        drawScene(Offset(0f, size.height / 2f + 2f), half, half.width * 0.03f, hazy = false)
                    }
                    Depth3DMode.ANAGLYPH -> {
                        drawScene(Offset.Zero, size, -size.width * 0.03f, hazy = false, tint = Color(0xFFFF3B30))
                        drawScene(Offset.Zero, size, size.width * 0.03f, hazy = false, tint = Color(0xFF00E5FF), alpha = 0.6f)
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            // Depth bar: near at the top, far at the bottom.
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Near", color = Color.White.copy(0.6f), fontSize = 10.sp)
                Canvas(modifier = Modifier.width(10.dp).weight(1f).padding(vertical = 4.dp)) {
                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(accent, accent.copy(0.15f))),
                        cornerRadius = CornerRadius(5.dp.toPx())
                    )
                }
                Text("Far", color = Color.White.copy(0.6f), fontSize = 10.sp)
            }
        }
    }
}

/** One picture of the illustration: a far layer with a ridge, and a near layer shifted by [shift]. */
private fun DrawScope.drawScene(
    origin: Offset,
    area: Size,
    shift: Float,
    hazy: Boolean,
    tint: Color? = null,
    alpha: Float = 1f
) {
    val far = tint?.copy(alpha = 0.35f * alpha) ?: Color(0xFF2B3A55).copy(alpha = alpha)
    val mid = tint?.copy(alpha = 0.5f * alpha) ?: Color(0xFF3F5A7A).copy(alpha = alpha)
    val near = tint?.copy(alpha = alpha) ?: Color(0xFFFFB74D).copy(alpha = alpha)
    drawRoundRect(far, topLeft = origin, size = area, cornerRadius = CornerRadius(8f))
    if (hazy) {
        drawRect(
            Brush.verticalGradient(listOf(Color(0x33FFFFFF), Color.Transparent), startY = origin.y, endY = origin.y + area.height),
            topLeft = origin, size = area
        )
    }
    drawRect(
        mid,
        topLeft = Offset(origin.x + shift * 0.4f, origin.y + area.height * 0.55f),
        size = Size(area.width, area.height * 0.45f)
    )
    val radius = area.height * 0.2f
    drawCircle(near, radius, Offset(origin.x + area.width * 0.5f + shift, origin.y + area.height * 0.5f))
    drawRoundRect(
        near,
        topLeft = Offset(origin.x + area.width * 0.5f - radius * 0.8f + shift, origin.y + area.height * 0.62f),
        size = Size(radius * 1.6f, area.height * 0.38f),
        cornerRadius = CornerRadius(radius * 0.5f)
    )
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

/**
 * Feeds the phone's tilt to Motion Parallax. The sensor is only on while that mode is drawing and the screen is
 * showing the player; nothing here draws anything.
 */
@Composable
internal fun Depth3DMotionHost(uiState: VideoPlayerUiState, onView: (Float, Float) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val settings = uiState.depth3d
    val wanted = settings.enabled && settings.mode == Depth3DMode.PARALLAX && settings.motionTracking &&
        uiState.depth3dBlock == Depth3DBlock.NONE
    val latest = rememberUpdatedState(onView)
    DisposableEffect(wanted, lifecycleOwner) {
        if (!wanted) return@DisposableEffect onDispose { }
        val controller = DeviceMotionController(context) { x, y -> latest.value(x, y) }
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) controller.start()
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> controller.start()
                Lifecycle.Event.ON_STOP -> controller.stop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            controller.stop()
        }
    }
}

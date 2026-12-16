package com.beatraxus.app.ui.screens

import com.beatraxus.app.ui.theme.BxRadius
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.beatraxus.app.fpsbooster.BenchmarkState
import com.beatraxus.app.fpsbooster.BoosterEngine
import com.beatraxus.app.fpsbooster.AiFusionVerdict
import com.beatraxus.app.fpsbooster.BoosterMode
import com.beatraxus.app.fpsbooster.BoosterStyle
import com.beatraxus.app.fpsbooster.MultipleMode
import com.beatraxus.app.fpsbooster.SourceRate
import com.beatraxus.app.fpsbooster.BoosterQuality
import com.beatraxus.app.fpsbooster.BoosterRecommender
import com.beatraxus.app.fpsbooster.BoosterTargets
import com.beatraxus.app.fpsbooster.FpsBoosterSettings
import com.beatraxus.app.motionboost.DisplayRefreshRate
import com.beatraxus.app.motionboost.MotionBoostTiming
import com.beatraxus.app.viewmodel.VideoPlayerUiState

private val Orange = Color(0xFFFF8F00)

/**
 * FPS Booster settings and live statistics (opened from the video player's tool row).
 *
 * Only implemented options are shown: Off/On/Auto, targets the panel can pace evenly, the Optical flow and
 * Classic engines, three quality presets, adaptive resolution, battery saver, and the AI fusion switch. There is no "motion strength" slider because it does not exist. The display refresh rate is shown separately from the
 * generated frame rate on purpose: they are different things.
 */
@Composable
fun FpsBoosterSheetContent(
    uiState: VideoPlayerUiState,
    onSettingsChange: (FpsBoosterSettings) -> Unit,
    onRunBenchmark: () -> Unit = {},
    onSkipBenchmark: () -> Unit = {}
) {
    val context = LocalContext.current
    val panelRates = remember { DisplayRefreshRate.supportedRates(context) }
    val peakHz = panelRates.max().toInt()
    val s = uiState.fpsBooster
    val plan = uiState.fpsBoosterPlan
    val stats = uiState.fpsBoosterStats
    val bench = uiState.fpsBoosterBenchmark
    // The Quality presets only exist for Optical flow; Classic has a single fixed pipeline.
    val classicEngine = s.engine == BoosterEngine.CLASSIC || (plan.active && plan.engine == BoosterEngine.CLASSIC)

    // No device test on opening: the sheet goes straight to the options. A fresh install starts at the strongest clean
    // target and the Quality preset; Adaptive resolution lowers the analysis size on its own if the device cannot keep up.

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Generates in-between frames from motion estimation so low-FPS video (e.g. 24 FPS films) looks smoother.",
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 13.sp
        )

        // Only a failed test is shown next to the options (so it can be retried); a finished or skipped test is hidden.
        if (bench is BenchmarkState.Failed) DeviceTestCard(bench, onRunBenchmark, onSkipBenchmark)

        // The booster can only deliver its target if the panel is really running that fast right now.
        val nowHz = DisplayRefreshRate.currentRate(context)
        if (plan.active && nowHz + 1f < plan.targetFps) {
            Text(
                text = "Display is running at %.0f Hz right now, below the %d FPS target (it can reach %d Hz). ".format(nowHz, plan.targetFps, peakHz) +
                    "Set the phone's screen refresh rate to High / 120 Hz and turn off battery saver; the system decides, so this is not guaranteed.",
                color = Color(0xFFFFB74D),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }

        // Status: what is actually happening for this video
        val status = when {
            uiState.fpsBoosterSuspended != null -> uiState.fpsBoosterSuspended
            plan.active -> plan.note ?: "Running: ${plan.engine.label}, ${plan.targetFps} FPS"
            s.isOn -> plan.note
            else -> null
        }
        if (status != null) {
            Text(
                text = status,
                color = if (plan.active && uiState.fpsBoosterSuspended == null) Orange else Color(0xFFFFB74D),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }

        SectionLabel("Method")
        ChipRow {
            BoosterStyle.entries.forEach { st ->
                Chip(st.label, s.style == st) { onSettingsChange(s.copy(style = st)) }
            }
        }
        Hint(
            if (s.style == BoosterStyle.MULTIPLE)
                "Multiple: you pick the output rate and the app shows the exact multiplier for this video (24 FPS to 60 FPS is 2.50x, 25 FPS to 120 FPS is 4.80x). Output frames are evenly spaced in time and each new frame is placed by its exact time between two real ones; real frames stay untouched where the two clocks meet. A little more delay, the steadiest look. If the video is unknown or already at the target, Generate is used and you are told."
            else
                "Generate: any target frame rate you choose (24 FPS to 60 FPS, etc.). Every output frame is generated at its own point in time."
        )

        SectionLabel("FPS Booster")
        ChipRow {
            BoosterMode.entries.forEach { m ->
                Chip(m.label, s.mode == m) { onSettingsChange(s.copy(mode = m)) }
            }
        }

        if (s.style == BoosterStyle.MULTIPLE) {
            SectionLabel("Multiple")
            // Multipliers are computed here from the video's CURRENT rate on every recomposition (never remembered), so a new
            // video or a measured rate can never leave a stale "2.40x" next to a target.
            val nominalFps = SourceRate.snap(uiState.sourceFps)
            val ceiling = if (s.batterySaver) 60 else BoosterTargets.ALL.max()
            val options = MultipleMode.options(nominalFps, panelRates, ceiling)
            val auto = s.mode == BoosterMode.AUTO || s.multipleTarget == 0
            ChipRow {
                Chip("Auto", auto, enabled = s.mode != BoosterMode.AUTO) { onSettingsChange(s.copy(multipleTarget = 0)) }
                BoosterTargets.ALL.forEach { fps ->
                    val option = options.firstOrNull { it.targetFps == fps }
                    Chip(
                        option?.label ?: "$fps FPS",
                        !auto && s.multipleTarget == fps,
                        enabled = option != null && s.mode != BoosterMode.AUTO
                    ) { onSettingsChange(s.copy(multipleTarget = fps)) }
                }
            }
            Hint(
                when {
                    nominalFps <= 0f -> "The video's frame rate is not known yet: the multipliers appear as soon as it is."
                    options.isEmpty() -> "No target above this video's ${"%.3g".format(nominalFps)} FPS fits the display (${panelRates.map { it.toInt() }.distinct().sorted().joinToString(" / ")} Hz) evenly."
                    s.mode == BoosterMode.AUTO || s.multipleTarget == 0 ->
                        "Auto picks the highest target the display shows evenly (${options.last().label}) and lowers it when the phone cannot keep up, then raises it again gradually."
                    else -> "Output frames are spaced evenly and placed by exact time between real frames, so 25 FPS to 60 FPS (2.40x) alternates 2 and 3 new frames per real one. " +
                        "Your display runs at ${panelRates.map { it.toInt() }.distinct().sorted().joinToString(" / ")} Hz; a target that does not fit it, or this video, is greyed out. The phone may still not sustain every target."
                }
            )
        } else {
        SectionLabel("Target FPS")
        ChipRow {
            BoosterTargets.ALL.forEach { fps ->
                val ok = MotionBoostTiming.isCleanRate(panelRates, fps)
                Chip("$fps", s.targetFps == fps && s.mode != BoosterMode.AUTO, enabled = ok && s.mode != BoosterMode.AUTO) {
                    onSettingsChange(s.copy(targetFps = fps))
                }
            }
        }
        Hint(
            if (s.mode == BoosterMode.AUTO) "Auto starts at 60 FPS (or where this phone last settled), then moves up to the highest rate it can sustain, up to the display's best, and steps down when it cannot."
            else "Your display runs at ${panelRates.map { it.toInt() }.distinct().sorted().joinToString(" / ")} Hz. " +
                "Only targets it can show evenly are selectable: a target must divide one of these rates into whole frames " +
                "(45 and 90 need a 90 Hz mode), otherwise motion judders."
        )
        }

        SectionLabel("Engine")
        ChipRow {
            BoosterEngine.entries.forEach { e ->
                Chip(e.label, s.engine == e) { onSettingsChange(s.copy(engine = e)) }
            }
        }
        Hint(s.engine.description)
        if (s.engine == BoosterEngine.AI_RIFE) {
            Hint(
                "RIFE AI stays on RIFE: if your phone is too slow for real time it lowers the size RIFE works at, it does not " +
                    "switch engine. It makes one AI frame per real pair (2x); for other targets Hybrid is smoother."
            )
        }

        SectionLabel("Quality")
        ChipRow {
            BoosterQuality.entries.forEach { q ->
                Chip(q.label, s.quality == q && !classicEngine, enabled = !classicEngine) { onSettingsChange(s.copy(quality = q)) }
            }
        }
        Hint(
            if (classicEngine) "Quality presets apply to the Optical flow engine only. The Classic engine has no quality levels."
            else "Higher quality analyses motion on a larger image: fewer artifacts, more GPU and battery. The picture itself always keeps the original video resolution."
        )

        // AI fusion: offered for the engines built on the optical-flow renderer (Auto, Hybrid, Optical flow) and always
        // switchable. RIFE AI alone and Classic have no flow candidates to fuse, so no switch is shown for them (a switch that
        // did nothing would be fake). The device test only adds a hint when it expects this GPU to struggle.
        if (!classicEngine && s.engine != BoosterEngine.AI_RIFE) {
            val gateResult = (bench as? BenchmarkState.Done)?.result
            val verdict = BoosterRecommender.aiFusionVerdict(
                gateResult,
                if (plan.active) plan.quality else s.quality,
                if (plan.active) plan.targetFps else s.targetFps
            )
            ToggleRow(
                "AI fusion (experimental)",
                "A small neural network, built into the shader, decides per pixel which candidate picture to show. " +
                    "Works with Optical flow and Hybrid (in Hybrid it also sees the RIFE frames). " +
                    "Fewer ghosting and stretching artifacts on fast motion; uses more GPU.",
                s.aiFusion
            ) { onSettingsChange(s.copy(aiFusion = it)) }
            verdict.message?.let { Hint(it) }
        } else {
            Hint(
                if (s.engine == BoosterEngine.AI_RIFE) {
                    "AI fusion is for Optical flow and Hybrid. Choose Hybrid to use RIFE and AI fusion together."
                } else {
                    "AI fusion is for Optical flow and Hybrid; the Classic engine has no motion field to fuse."
                }
            )
        }
        ToggleRow(
            "Adaptive resolution",
            "Off: always uses the quality you chose. On: may lower the motion-analysis size when the device is struggling. The booster stays on either way.",
            s.adaptiveResolution
        ) { onSettingsChange(s.copy(adaptiveResolution = it)) }
        ToggleRow(
            "Battery saver",
            "Caps the target at 60 FPS and uses Performance quality.",
            s.batterySaver
        ) { onSettingsChange(s.copy(batterySaver = it)) }
        ToggleRow(
            "Keep sound in sync",
            "The booster holds each picture back a few tens of milliseconds. On: the sound is moved by the same amount, " +
                "so lips and voice stay together. Your own audio delay stays on top.",
            s.avSync
        ) { onSettingsChange(s.copy(avSync = it)) }
        ToggleRow("Live statistics", null, s.showStats) { onSettingsChange(s.copy(showStats = it)) }

        if (s.showStats) {
            SectionLabel("Live statistics")
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(BxRadius.Sm))
                    .background(Color.White.copy(alpha = 0.06f))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!plan.active || !stats.running && stats.sourceFps <= 0f) {
                    StatLine("Status", if (plan.active) "Waiting for playback…" else "Not running")
                } else {
                    StatLine("Engine", stats.engine.label + if (stats.qualityLabel.isNotEmpty()) " · ${stats.qualityLabel}" else "")
                    StatLine("Method", when {
                        stats.multipleActive -> "Multiple · %s%s".format(
                            MultipleMode.formatMultiplier(stats.multiplier),
                            if (stats.patternSources > 1) " (${stats.patternOutputs} outputs per ${stats.patternSources} source frames)" else ""
                        )
                        stats.multipleRequested -> "Generate (Multiple not applied: needs the Optical flow engine, a known source rate below the target)"
                        else -> "Generate"
                    })
                    StatLine("Source", "%.1f FPS".format(stats.sourceFps))
                    // The running target (the governor may be below what was asked for), never the plan's own number.
                    StatLine("Target", when {
                        stats.autoTarget && stats.requestedTargetFps > 0 -> "${stats.targetFps} FPS (Auto, up to ${stats.requestedTargetFps})"
                        stats.requestedTargetFps > 0 && stats.targetFps != stats.requestedTargetFps ->
                            "${stats.targetFps} FPS (${stats.requestedTargetFps} selected)"
                        else -> "${stats.targetFps} FPS"
                    })
                    stats.targetNote?.let { StatLine("Target change", it) }
                    StatLine("Generated (new frames)", "%.1f frames/s".format(stats.generatedFps))
                    StatLine("Original (real frames)", "%.1f frames/s".format(stats.originalFps))
                    StatLine("Repeated (no new picture)", "%.1f frames/s".format(stats.repeatedFps))
                    StatLine("Interpolated share", "%.0f %%".format(stats.interpolationPct))
                    if (stats.motionComplexity.isNotEmpty()) StatLine("Motion", stats.motionComplexity)
                    StatLine("Missed vsyncs", "%d".format(stats.missedVsyncs))
                    if (stats.deadlineShedFrames > 0) StatLine("Deadline-shed frames", "%d".format(stats.deadlineShedFrames))
                    if (stats.thermalState.isNotEmpty()) {
                        StatLine("Thermal", if (stats.thermalHeadroom >= 0f) "%s (headroom %.2f)".format(stats.thermalState, stats.thermalHeadroom) else stats.thermalState)
                    }
                    StatLine("Rendered", "%.1f FPS".format(stats.renderedFps))
                    if (stats.cadenceVsyncs > 0) {
                        StatLine(
                            "Display cadence",
                            "%.0f Hz, a frame every %d vsync = %.0f FPS%s".format(
                                stats.displayHz, stats.cadenceVsyncs, stats.cadenceFps,
                                if (stats.cadenceExact) "" else " (target not possible evenly)"
                            )
                        )
                    }
                    StatLine("Dropped frames", stats.droppedFrames.toString())
                    if (stats.engine == BoosterEngine.OPTICAL_FLOW || stats.engine == BoosterEngine.AI_RIFE || stats.engine == BoosterEngine.HYBRID) {
                        StatLine("Processing latency", "%.1f ms / frame pair".format(stats.estimateLatencyMs))
                        StatLine("Motion analysis size", "${stats.workEdge} px")
                        StatLine("Video delay", "%.0f ms%s".format(stats.addedDelayMs, if (s.avSync) " (sound follows)" else ""))
                    }
                }
                StatLine("Display refresh", "%.0f Hz (not a generated rate)".format(DisplayRefreshRate.currentRate(context)))
            }
        }

        Hint(
            "Uses extra GPU and battery. Fast scenes and scene cuts can show small artifacts. " +
                "Not available for HDR videos. Does nothing for videos already at the chosen rate."
        )
        Spacer(Modifier.height(4.dp))
    }
}

/** First-run / re-runnable CPU + GPU test with its result and the settings it chose. */
@Composable
private fun DeviceTestCard(state: BenchmarkState, onRun: () -> Unit, onSkip: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(BxRadius.Sm))
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Orange.copy(alpha = 0.35f), RoundedCornerShape(BxRadius.Sm))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when (state) {
            is BenchmarkState.Running -> {
                Text("Testing your device…", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                LinearProgressIndicator(
                    progress = { state.progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    color = Orange,
                    trackColor = Color.White.copy(alpha = 0.1f)
                )
                Text("${state.stage}. Playback pauses for a few seconds.", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
                Chip("Skip", false) { onSkip() }
            }
            is BenchmarkState.Done -> {
                val r = state.result
                Text("Device test", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                StatLine("CPU score", "${r.cpuScore}  ·  ${r.cores} cores")
                StatLine("GPU score", if (r.gpuScore > 0) r.gpuScore.toString() else "Optical flow not supported")
                StatLine("Device class", state.recommendation.tier.label)
                Text(state.recommendation.summary, color = Orange, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Hint("These options were applied. You can still change them below.")
                Chip("Test again", false) { onRun() }
            }
            is BenchmarkState.Failed -> {
                Text(state.message, color = Color(0xFFFFB74D), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Chip("Try again", false) { onRun() }
            }
            BenchmarkState.Idle -> {
                Text("Device test", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Hint("Measures your CPU and GPU once and picks the engine, quality and FPS target your phone can keep up with.")
                Chip("Run device test", false) { onRun() }
            }
        }
    }
}

@Composable private fun SectionLabel(text: String) =
    Text(text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))

@Composable private fun Hint(text: String) =
    Text(text, color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp)

@Composable private fun StatLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
        Text(value, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable private fun ChipRow(content: @Composable () -> Unit) =
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) { content() }

@Composable
private fun Chip(label: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Text(
        text = label,
        color = Color.White.copy(alpha = if (enabled) 1f else 0.35f),
        fontSize = 14.sp,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(BxRadius.Sm))
            .background(if (selected) Orange.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.06f))
            .border(1.dp, if (selected) Orange.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.08f), RoundedCornerShape(BxRadius.Sm))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp)
    )
}

@Composable
private fun ToggleRow(
    title: String, subtitle: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(BxRadius.Sm))
            .background(if (checked) Orange.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.06f))
            .border(1.dp, if (checked) Orange.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.08f), RoundedCornerShape(BxRadius.Sm))
            .clickable(enabled = enabled) { onChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White.copy(alpha = if (enabled) 1f else 0.4f), fontSize = 15.sp, fontWeight = if (checked) FontWeight.Bold else FontWeight.Medium)
            if (subtitle != null) Text(subtitle, color = Color.White.copy(alpha = if (enabled) 0.55f else 0.3f), fontSize = 12.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(checkedThumbColor = Orange, checkedTrackColor = Orange.copy(0.4f))
        )
    }
}

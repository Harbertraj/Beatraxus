package com.beatraxus.app.smoothexport

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.beatraxus.app.model.Video
import com.beatraxus.app.ui.theme.AccentBlue
import com.beatraxus.app.ui.theme.BgDeep
import com.beatraxus.app.ui.theme.Icon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private class Probe(val info: VideoInfo?, val sizes: Map<Int, EncodeSize?>)

/** The "Upgrade FPS" sheet: same bottom sheet, colours and font as the rest of the library. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmoothExportScreen(video: Video, onClose: () -> Unit) {
    val context = LocalContext.current
    var probe by remember(video.id) { mutableStateOf<Probe?>(null) }
    var chosen by remember(video.id) { mutableIntStateOf(0) }
    var best by remember(video.id) { mutableStateOf(true) }

    LaunchedEffect(video.id) {
        if (video.isCloud) {   // nothing to read until it is downloaded
            chosen = ExportMath.TARGETS.first()
            return@LaunchedEffect
        }
        probe = withContext(Dispatchers.IO) {
            val info = VideoProbe.probe(context, video.uri)
            val sizes = if (info == null) emptyMap() else ExportMath.TARGETS.associateWith {
                if (!ExportMath.worthUpgrading(info.fps, it)) null else {
                    // HDR: the 10-bit size, or the SDR one it would fall back to
                    (if (info.isHdr) VideoProbe.encodeSize(info.width, info.height, it, info.transfer) else null)
                        ?: VideoProbe.encodeSize(info.width, info.height, it)
                }
            }
            Probe(info, sizes)
        }
        chosen = probe?.sizes?.entries?.firstOrNull { it.value != null }?.key ?: 0
    }

    fun begin() {
        val request = SmoothExportManager.Request(
            video.id, video.uri, video.title.ifBlank { video.displayName.substringBeforeLast('.') }, chosen, best,
            video.isCloud, video.sizeBytes
        )
        if (SmoothExportManager.start(context, request)) {
            Toast.makeText(context, "Upgrade started. Watch it on the video home screen.", Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(context, "Another upgrade is already running", Toast.LENGTH_SHORT).show()
        }
        onClose()
    }
    // The conversion runs with or without the permission; without it only the notification is hidden.
    val askNotification = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { begin() }

    val info = probe?.info
    val reading = !video.isCloud && probe == null
    val unreadable = !video.isCloud && probe != null && info == null
    val alreadySmooth = info != null && ExportMath.TARGETS.none { ExportMath.worthUpgrading(info.fps, it) }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = BgDeep,
        scrimColor = Color.Black.copy(0.6f)
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = AccentBlue, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Upgrade FPS", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(video.title, color = Color.White.copy(0.55f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(18.dp))

            when {
                reading -> Message("Reading the video…")
                unreadable -> Message("This video cannot be read.")
                alreadySmooth -> {
                    Message("Already ${Math.round(info?.fps ?: 0f)} FPS. There is nothing to upgrade.")
                    Spacer(Modifier.height(16.dp))
                    MainButton("Close", enabled = true, onClick = onClose)
                }
                else -> {
                    // Scrolls on short screens; the button below stays in reach.
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                        val now = if (info == null) {
                            "Cloud video · downloaded first" +
                                (if (video.sizeBytes > 0) " (${video.sizeBytes / 1_000_000} MB)" else "")
                        } else {
                            val fpsText = if (info.fps > 0f) "${Math.round(info.fps)} FPS" else "unknown FPS"
                            "Now ${info.width}×${info.height} · $fpsText" + (if (info.isHdr) " · HDR" else "")
                        }
                        Text(now, color = Color.White.copy(0.7f), fontSize = 13.sp)
                        Spacer(Modifier.height(16.dp))
                        SectionTitle("Target")
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ExportMath.TARGETS.forEach { fps ->
                                val enabled = info == null || probe?.sizes?.get(fps) != null
                                Choice("$fps", "FPS", selected = chosen == fps, enabled = enabled) { chosen = fps }
                            }
                        }
                        val size = probe?.sizes?.get(chosen)
                        if (info != null && size != null) {
                            val rate = ExportMath.bitrate(info.bitrate, info.fps, chosen, size.width, size.height)
                            val mb = ExportMath.estimatedBytes(rate, info.durationUs / 1000, 0L) / 1_000_000
                            Spacer(Modifier.height(8.dp))
                            Text("${size.width}×${size.height} · about $mb MB", color = AccentBlue, fontSize = 13.sp)
                        } else if (info != null && chosen == 0) {
                            Spacer(Modifier.height(8.dp))
                            Text("This phone's encoder cannot do it.", color = Color.White.copy(0.7f), fontSize = 13.sp)
                        }
                        Spacer(Modifier.height(18.dp))
                        SectionTitle("Picture")
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Choice("Best quality", "Takes longer", best, true) { best = true }
                            Choice("Faster", "Finishes sooner", !best, true) { best = false }
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            "Saves a new copy with audio and subtitles in Movies/Beatraxus. The original is not changed. " +
                                "Keep the phone charging for long videos.",
                            color = Color.White.copy(0.5f), fontSize = 12.sp
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    MainButton(if (chosen != 0) "Upgrade to $chosen FPS" else "Not available", enabled = chosen != 0) {
                        val needsPermission = Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                            context, Manifest.permission.POST_NOTIFICATIONS
                        ) != PackageManager.PERMISSION_GRANTED
                        if (needsPermission) askNotification.launch(Manifest.permission.POST_NOTIFICATIONS) else begin()
                    }
                }
            }
        }
    }
}

@Composable
private fun Message(text: String) {
    Text(text, color = Color.White.copy(0.8f), fontSize = 15.sp, modifier = Modifier.padding(vertical = 8.dp))
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun MainButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = AccentBlue,
            contentColor = if (AccentBlue.luminance() > 0.5f) Color.Black else Color.White
        ),
        modifier = Modifier.fillMaxWidth().height(52.dp)
    ) {
        // Coloured on the Text itself, so the theme's text style cannot override it.
        Text(text, color = if (enabled) Color.Black else Color.White.copy(0.5f), fontWeight = FontWeight.Bold)
    }
}

/** One of the side-by-side choices of a row. */
@Composable
private fun RowScope.Choice(title: String, detail: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.weight(1f).clip(shape)
            .background(if (selected) AccentBlue.copy(0.18f) else Color.White.copy(0.05f))
            .border(1.dp, if (selected) AccentBlue else Color.White.copy(0.08f), shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, color = Color.White.copy(if (enabled) 1f else 0.3f), fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(detail, color = Color.White.copy(if (enabled) 0.55f else 0.25f), fontSize = 12.sp)
    }
}

/** Progress / result card at the top of the video home. Draws nothing when there is no job. */
@Composable
fun SmoothExportBanner() {
    val state by SmoothExportManager.state.collectAsState()
    val current = state ?: return
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(18.dp)).background(Color(0xFF14203A)).padding(14.dp)
    ) {
        when (current) {
            is SmoothExportManager.State.Running -> {
                val percent = (current.progress * 100).toInt()
                Text("✨ ${current.stage.label} · ${current.targetFps} FPS · $percent%", color = Color.White, fontWeight = FontWeight.Bold)
                Text(current.title, color = Color.White.copy(0.7f), fontSize = 13.sp, maxLines = 1)
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { current.progress }, modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50)),
                    color = AccentBlue, trackColor = Color.White.copy(0.15f)
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        ExportMath.formatEta(current.etaSeconds), color = Color.White.copy(0.55f), fontSize = 12.sp,
                        modifier = Modifier.padding(top = 14.dp)
                    )
                    TextButton(onClick = { SmoothExportManager.cancel() }) { Text("Cancel", color = AccentBlue) }
                }
            }
            is SmoothExportManager.State.Done -> {
                Text("✅ ${current.targetFps} FPS video ready", color = Color.White, fontWeight = FontWeight.Bold)
                Text("Movies/Beatraxus · ${current.fileName}", color = Color.White.copy(0.7f), fontSize = 13.sp)
                TextButton(onClick = { SmoothExportManager.dismiss() }) { Text("OK", color = AccentBlue) }
            }
            is SmoothExportManager.State.Failed -> {
                Text("Upgrade failed", color = Color(0xFFFF8A80), fontWeight = FontWeight.Bold)
                Text("${current.title}: ${current.reason}", color = Color.White.copy(0.7f), fontSize = 13.sp)
                TextButton(onClick = { SmoothExportManager.dismiss() }) { Text("Dismiss", color = AccentBlue) }
            }
        }
    }
}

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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.beatraxus.app.model.Video
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Accent = Color(0xFF38BDF8)
private val Background = Color(0xFF0B0F1A)

private class Probe(val info: VideoInfo?, val sizes: Map<Int, EncodeSize?>)

/** Full-screen setup of "Upgrade to Ultra Smooth". */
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

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxSize().background(Background).statusBarsPadding().navigationBarsPadding()
                .verticalScroll(rememberScrollState()).padding(20.dp)
        ) {
            Row(Modifier.fillMaxWidth()) {
                Text("Ultra Smooth ✨", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Close", tint = Color.White) }
            }
            Text(video.title, color = Color.White.copy(0.6f), fontSize = 14.sp, maxLines = 2)
            Spacer(Modifier.height(20.dp))

            val p = probe
            val info = p?.info
            when {
                !video.isCloud && p == null -> Text("Reading the video…", color = Color.White.copy(0.7f))
                !video.isCloud && info == null -> Text("This video cannot be read.", color = Color.White)
                else -> {
                    val now = if (info == null) {
                        "Cloud video: downloaded first" +
                            (if (video.sizeBytes > 0) " (${video.sizeBytes / 1_000_000} MB)" else "")
                    } else {
                        val fpsText = if (info.fps > 0f) "${Math.round(info.fps)} FPS" else "unknown FPS"
                        "Now: ${info.width}×${info.height} · $fpsText" + (if (info.isHdr) " · HDR" else "")
                    }
                    Text(now, color = Color.White.copy(0.8f), fontSize = 14.sp)
                    Spacer(Modifier.height(16.dp))
                    Text("Upgrade to", color = Color.White, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    ExportMath.TARGETS.forEach { fps ->
                        val size = p?.sizes?.get(fps)
                        val detail = when {
                            info == null -> "Size is checked after the download"
                            !ExportMath.worthUpgrading(info.fps, fps) -> "The video is already this smooth"
                            size == null -> "This phone's encoder cannot do it"
                            else -> {
                                val rate = ExportMath.bitrate(info.bitrate, info.fps, fps, size.width, size.height)
                                val mb = ExportMath.estimatedBytes(rate, info.durationUs / 1000, 0L) / 1_000_000
                                "${size.width}×${size.height} · about $mb MB"
                            }
                        }
                        Choice("$fps FPS", detail, selected = chosen == fps, enabled = info == null || size != null) { chosen = fps }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("Picture", color = Color.White, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Choice("Best quality", "Finer motion detail, takes longer", best, true) { best = true }
                    Choice("Faster", "Finishes sooner", !best, true) { best = false }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "A new copy with all audio tracks and subtitles is saved in Movies/Beatraxus (MP4 or MKV); your " +
                            "original stays as it is. Long videos take a while, so keep the phone charging.",
                        color = Color.White.copy(0.55f), fontSize = 13.sp
                    )
                    Spacer(Modifier.height(20.dp))
                    Button(
                        onClick = {
                            val needsPermission = Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                                context, Manifest.permission.POST_NOTIFICATIONS
                            ) != PackageManager.PERMISSION_GRANTED
                            if (needsPermission) askNotification.launch(Manifest.permission.POST_NOTIFICATIONS) else begin()
                        },
                        enabled = chosen != 0,
                        colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.Black),
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    ) { Text(if (chosen != 0) "Upgrade to $chosen FPS" else "Nothing to upgrade", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

@Composable
private fun Choice(title: String, detail: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(shape)
            .background(if (selected) Accent.copy(0.16f) else Color.White.copy(0.05f))
            .border(1.dp, if (selected) Accent else Color.White.copy(0.08f), shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(14.dp)
    ) {
        Text(title, color = Color.White.copy(if (enabled) 1f else 0.35f), fontWeight = FontWeight.SemiBold)
        Text(detail, color = Color.White.copy(if (enabled) 0.55f else 0.3f), fontSize = 12.sp)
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
                    color = Accent, trackColor = Color.White.copy(0.15f)
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        ExportMath.formatEta(current.etaSeconds), color = Color.White.copy(0.55f), fontSize = 12.sp,
                        modifier = Modifier.padding(top = 14.dp)
                    )
                    TextButton(onClick = { SmoothExportManager.cancel() }) { Text("Cancel", color = Accent) }
                }
            }
            is SmoothExportManager.State.Done -> {
                Text("✅ ${current.targetFps} FPS video ready", color = Color.White, fontWeight = FontWeight.Bold)
                Text("Movies/Beatraxus · ${current.fileName}", color = Color.White.copy(0.7f), fontSize = 13.sp)
                TextButton(onClick = { SmoothExportManager.dismiss() }) { Text("OK", color = Accent) }
            }
            is SmoothExportManager.State.Failed -> {
                Text("Upgrade failed", color = Color(0xFFFF8A80), fontWeight = FontWeight.Bold)
                Text("${current.title}: ${current.reason}", color = Color.White.copy(0.7f), fontSize = 13.sp)
                TextButton(onClick = { SmoothExportManager.dismiss() }) { Text("Dismiss", color = Accent) }
            }
        }
    }
}

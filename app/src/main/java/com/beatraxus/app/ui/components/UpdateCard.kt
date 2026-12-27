package com.beatraxus.app.ui.components

import com.beatraxus.app.ui.theme.BxRadius
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import com.beatraxus.app.ui.theme.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.beatraxus.app.BuildConfig
import com.beatraxus.app.ui.utils.DialogBlurBehind
import com.beatraxus.app.ui.utils.rememberWindowBlurSupported
import com.beatraxus.app.util.AppUpdate
import com.beatraxus.app.util.UpdateChecker
import com.beatraxus.app.util.UpdateInstaller
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

// Palette taken from the "Update available" design.
private val CardTop = Color(0xFF1F2D4F)
private val CardMid = Color(0xFF181A2A)
private val CardBottom = Color(0xFF13141D)
private val CardBorder = Color(0xFF2A2A48)
private val AccentBlue = Color(0xFF4F8DFF)
private val AccentViolet = Color(0xFF7B68EE)
private val IconTileEnd = Color(0xFF9D86F5)
private val TitleColor = Color(0xFFF2F2FA)
private val MutedText = Color(0xFF8A8AA8)
private val BodyText = Color(0xFFC9CAD9)
private val PanelBg = Color(0xFF1D1E2F)
private val OldPillBg = Color(0xFF1C1D2B)
private val OldPillText = Color(0xFF8C8CA6)
private val NewPillBg = Color(0xFF1E2A48)
private val NewPillText = Color(0xFF8DB4FF)
private val LinkColor = Color(0xFF7FB0FF)

/**
 * Checks GitHub once when the app opens. When a newer release exists, shows the "Update available"
 * card (version pills, What's new list, Download / Later / View on GitHub). Everything behind the
 * card, status bar included, is blurred (Android 12+) and dimmed.
 */
@Composable
fun UpdateAvailableHost() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var update by remember { mutableStateOf<AppUpdate?>(null) }
    // While a patch update is being downloaded/built: what is happening and how far along (0..1).
    var workLabel by remember { mutableStateOf<String?>(null) }
    var workFraction by remember { mutableStateOf(0f) }
    var message by remember { mutableStateOf<String?>(null) }
    // Saved across activity re-creation (theme change etc.), so that is not counted as another open.
    var openRecorded by rememberSaveable { mutableStateOf(false) }
    val channelChanges by UpdateChecker.channelChanges.collectAsState()
    LaunchedEffect(channelChanges) {
        if (!openRecorded) {
            UpdateChecker.recordOpen(context)
            openRecorded = true
        }
        update = UpdateChecker.check(context)
    }
    // Found by "Check for updates" on the About screen: show it now.
    val requestedUpdate by UpdateChecker.requestedUpdate.collectAsState()
    LaunchedEffect(requestedUpdate) {
        requestedUpdate?.let {
            message = null
            update = it
            UpdateChecker.consumeRequestedUpdate()
        }
    }

    val u = update ?: return
    val busy = workLabel != null
    val dismiss = { UpdateChecker.dismiss(context, u); update = null }

    // Patch update (usePatch) or in-app full download, then Android's installer.
    fun startUpdate(usePatch: Boolean) {
        if (busy) return
        if (!UpdateInstaller.canInstall(context)) {
            // Android asks once per app. Open that screen; the user comes back and taps Update again.
            message = "Allow Beatraxus to install updates in the screen that just opened, then come back and tap Update again."
            runCatching { UpdateInstaller.openInstallPermissionSettings(context) }
            return
        }
        message = null
        workLabel = "Starting"
        workFraction = 0f
        scope.launch {
            try {
                val onProgress = { label: String, fraction: Float ->
                    workLabel = label
                    workFraction = fraction
                }
                val apk = if (usePatch) {
                    UpdateInstaller.preparePatched(context, u, onProgress)
                } else {
                    UpdateInstaller.prepareFull(context, u, onProgress)
                }
                UpdateInstaller.launchInstall(context, apk)
                workLabel = null
                update = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: UpdateInstaller.UpdateException) {
                workLabel = null
                message = (e.message ?: "The update failed.") +
                    if (usePatch) " You can download the full APK instead." else " Try again, or use View on GitHub."
            } catch (e: Exception) {
                workLabel = null
                message = if (usePatch) "The patch update failed. You can download the full APK instead."
                else "The download failed. Try again, or use View on GitHub."
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!busy) dismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = !busy,
            dismissOnClickOutside = !busy,
        ),
    ) {
        // Blur + dim the whole screen behind the dialog window (covers the status bar too).
        // Without cross-window blur (Android < 12, battery saver…) fall back to a deeper dim.
        val blurSupported = rememberWindowBlurSupported()
        DialogBlurBehind(
            radiusDp = if (blurSupported) 28 else 0,
            dimAmount = if (blurSupported) 0.45f else 0.72f,
        )

        UpdateCard(
            update = u,
            workLabel = workLabel,
            workFraction = workFraction,
            message = message,
            onPatchUpdate = { startUpdate(true) },
            onDownload = {
                if (u.canDownloadInApp) {
                    startUpdate(false)
                } else {
                    // No APK file in the release: open the release page instead.
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.downloadUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                    update = null
                }
            },
            onLater = { if (!busy) dismiss() },
            onViewOnGithub = {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.releasePageUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            },
        )
    }
}

@Composable
private fun UpdateCard(
    update: AppUpdate,
    workLabel: String?,
    workFraction: Float,
    message: String?,
    onPatchUpdate: () -> Unit,
    onDownload: () -> Unit,
    onLater: () -> Unit,
    onViewOnGithub: () -> Unit,
) {
    // Version and release type, for example "3.4.1.1 Beta" -> "3.4.1.2 Beta".
    val currentVersion = remember { UpdateChecker.displayVersion(BuildConfig.VERSION_NAME) }
    // A rebuilt release has the same version number, so the pill says it is a new build of it.
    val newVersion = remember(update.versionName, update.isRebuild) {
        UpdateChecker.displayVersion(update.versionName) + if (update.isRebuild) " · new build" else ""
    }
    val notes = remember(update.notes) { parseReleaseNotes(update.notes) }
    val showVersionLabels = notes.size > 1

    // Small pop-in: scale + fade.
    val scale = remember { Animatable(0.92f) }
    val fade = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { fade.animateTo(1f, tween(180)) }
        scale.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow))
    }

    val shape = RoundedCornerShape(BxRadius.Xl)
    Column(
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .widthIn(max = 420.dp)
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                alpha = fade.value
            }
            .clip(shape)
            .background(Brush.verticalGradient(0f to CardTop, 0.35f to CardMid, 1f to CardBottom))
            .border(1.dp, CardBorder, shape)
            .padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Gradient icon tile
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(BxRadius.Lg))
                .background(Brush.linearGradient(listOf(Color(0xFF5B8CFF), IconTileEnd))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(34.dp))
        }

        Spacer(Modifier.height(18.dp))
        Text("Update available", color = TitleColor, fontSize = 23.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(
            if (update.isRebuild) "A new build of this version is ready" else "A new version of Beatraxus is ready",
            color = MutedText,
            fontSize = 13.5.sp,
            textAlign = TextAlign.Center,
        )

        // Version pills: current → new
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            VersionPill(currentVersion, OldPillBg, OldPillText)
            Text("→", color = Color(0xFF6A6A85), fontSize = 14.sp, modifier = Modifier.padding(horizontal = 14.dp))
            VersionPill(newVersion, NewPillBg, NewPillText)
        }

        // What's new
        if (notes.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(BxRadius.Lg))
                    .background(PanelBg)
                    .padding(horizontal = 16.dp, vertical = 16.dp),
            ) {
                Text("What's new", color = TitleColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .heightIn(max = 220.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    notes.forEach { group ->
                        if (showVersionLabels && group.label != null) {
                            Text(UpdateChecker.displayVersion(group.label), color = NewPillText, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                        group.lines.forEach { line ->
                            Row(verticalAlignment = Alignment.Top) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = AccentBlue,
                                    modifier = Modifier.padding(top = 1.dp).size(18.dp),
                                )
                                Spacer(Modifier.size(12.dp))
                                Text(line, color = BodyText, fontSize = 14.5.sp, lineHeight = 20.sp)
                            }
                        }
                    }
                }
            }
        }

        // Primary gradient button (patch update when one exists for the installed build)
        Spacer(Modifier.height(20.dp))
        val fullLabel = if (update.sizeBytes > 0) " · %.1f MB".format(update.sizeBytes / 1_048_576.0) else ""
        val patch = update.patch
        if (workLabel != null) {
            // Progress while the patch is downloaded and applied
            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    workLabel + "  " + (workFraction * 100).toInt() + "%",
                    color = TitleColor, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(OldPillBg),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(workFraction.coerceIn(0.02f, 1f))
                            .clip(CircleShape)
                            .background(Brush.horizontalGradient(listOf(AccentBlue, AccentViolet))),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text("Please keep the app open", color = MutedText, fontSize = 12.5.sp)
            }
        } else {
            val primaryText = if (patch != null) {
                "Update now · %.1f MB".format(patch.sizeBytes / 1_048_576.0)
            } else {
                "Download update$fullLabel"
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(AccentBlue, AccentViolet)))
                    .clickable(role = Role.Button, onClick = if (patch != null) onPatchUpdate else onDownload),
                contentAlignment = Alignment.Center,
            ) {
                Text(primaryText, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            if (patch != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Small patch update. The full app is %.1f MB.".format(update.sizeBytes / 1_048_576.0),
                    color = MutedText, fontSize = 12.5.sp, textAlign = TextAlign.Center,
                )
                TextButton(onClick = onDownload) {
                    Text("Download full APK$fullLabel", color = LinkColor, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        if (message != null) {
            Spacer(Modifier.height(8.dp))
            Text(message, color = Color(0xFFFFB4A9), fontSize = 13.sp, lineHeight = 18.sp, textAlign = TextAlign.Center)
        }

        // Secondary actions
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onLater) {
                Text("Later", color = MutedText, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
            }
            TextButton(onClick = onViewOnGithub) {
                Text("View on GitHub", color = LinkColor, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun VersionPill(text: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .padding(horizontal = 16.dp, vertical = 7.dp),
    ) {
        Text(text, color = fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Release notes of one version (or, when several releases are combined, one group per version). */
private class NotesGroup(val label: String?, val lines: List<String>)

/**
 * Reads the notes text built by [UpdateChecker]: "## version" starts a group, other lines are the items.
 * Plain markdown (a single block with bullets) also works: headings are skipped, bullet marks and links cleaned.
 */
private fun parseReleaseNotes(markdown: String): List<NotesGroup> {
    val groups = ArrayList<NotesGroup>()
    var label: String? = null
    var current = ArrayList<String>()
    fun flush() {
        if (current.isNotEmpty()) groups.add(NotesGroup(label, current))
        current = ArrayList()
    }
    for (raw in markdown.lines()) {
        val line = raw.trim()
        if (line.isEmpty()) continue
        if (line.startsWith("## ")) {
            flush()
            label = line.removePrefix("## ").trim()
            continue
        }
        if (line.startsWith("#") || line.startsWith("---")) continue
        val text = line.replace(Regex("""^([-*+•]|\d+[.)])\s+"""), "")
            .replace(Regex("""\[([^\]]+)]\([^)]*\)"""), "$1")
            .replace("**", "")
            .replace("__", "")
            .replace("`", "")
            .trim()
        if (text.isNotEmpty()) current.add(text)
    }
    flush()
    return groups
}

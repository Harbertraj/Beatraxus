package com.beatraxus.app.ui.components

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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
    var update by remember { mutableStateOf<AppUpdate?>(null) }
    LaunchedEffect(Unit) { update = UpdateChecker.check(context) }

    val u = update ?: return
    val dismiss = { UpdateChecker.dismiss(context, u); update = null }

    Dialog(
        onDismissRequest = dismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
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
            onDownload = {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.downloadUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                update = null
            },
            onLater = dismiss,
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
    onDownload: () -> Unit,
    onLater: () -> Unit,
    onViewOnGithub: () -> Unit,
) {
    val currentVersion = remember {
        UpdateChecker.parseVersion(BuildConfig.VERSION_NAME)?.joinToString(".") ?: BuildConfig.VERSION_NAME
    }
    val newVersion = remember(update.versionName) {
        UpdateChecker.parseVersion(update.versionName)?.joinToString(".") ?: update.versionName
    }
    val notes = remember(update.notes) { parseReleaseNotes(update.notes) }

    // Small pop-in: scale + fade.
    val scale = remember { Animatable(0.92f) }
    val fade = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { fade.animateTo(1f, tween(180)) }
        scale.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow))
    }

    val shape = RoundedCornerShape(30.dp)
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
                .clip(RoundedCornerShape(20.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF5B8CFF), IconTileEnd))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(34.dp))
        }

        Spacer(Modifier.height(18.dp))
        Text("Update available", color = TitleColor, fontSize = 23.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(
            "A new version of Beatraxus is ready",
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
                    .clip(RoundedCornerShape(20.dp))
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
                    notes.forEach { line ->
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

        // Primary gradient button
        Spacer(Modifier.height(20.dp))
        val sizeLabel = if (update.sizeBytes > 0) " · %.1f MB".format(update.sizeBytes / 1_048_576.0) else ""
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(CircleShape)
                .background(Brush.horizontalGradient(listOf(AccentBlue, AccentViolet)))
                .clickable(role = Role.Button, onClick = onDownload),
            contentAlignment = Alignment.Center,
        ) {
            Text("Download update$sizeLabel", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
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

/**
 * Turns GitHub release markdown into short checklist lines: drops headings and blank lines,
 * strips bullet markers, bold/code marks and link URLs.
 */
private fun parseReleaseNotes(markdown: String): List<String> =
    markdown.lines()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith("---") }
        .map { line ->
            line.replace(Regex("""^([-*+•]|\d+[.)])\s+"""), "")
                .replace(Regex("""\[([^\]]+)]\([^)]*\)"""), "$1")
                .replace("**", "")
                .replace("__", "")
                .replace("`", "")
                .trim()
        }
        .filter { it.isNotEmpty() }

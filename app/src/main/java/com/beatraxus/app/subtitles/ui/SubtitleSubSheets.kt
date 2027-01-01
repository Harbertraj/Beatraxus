package com.beatraxus.app.subtitles.ui

import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import com.beatraxus.app.subtitles.generate.WhisperDownloadState
import com.beatraxus.app.subtitles.generate.WhisperModel
import com.beatraxus.app.subtitles.generate.WhisperModelStore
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Translate
import com.beatraxus.app.ui.theme.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.beatraxus.app.subtitles.data.CachedSubtitle
import com.beatraxus.app.subtitles.data.SubtitleRepositoryImpl
import com.beatraxus.app.subtitles.domain.SubtitleSourcePrefs
import com.beatraxus.app.subtitles.viewmodel.SubtitleUiState
import com.beatraxus.app.subtitles.viewmodel.SubtitleViewModel

/** Which "next option sheet" the Subtitles sheet is showing in place of its own list. */
enum class SubtitleSubView { NONE, GENERATE, TRANSLATE }

/**
 * The "Auto-generate subtitles" and "Translate subtitles" views. Same look as the "Extract Audio Track" view of the
 * Audio Tracks sheet: a title with a close button, rounded option cards (orange when chosen) and Cancel / action pills.
 * They are shown INSIDE the Subtitles sheet (not as popups), so every option stays reachable on any screen size.
 */
@Composable
fun AutoSubtitleSheetBody(
    subUiState: SubtitleUiState,
    subtitleViewModel: SubtitleViewModel,
    accent: Color,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val offline = subUiState.generateOffline
    val downloads = WhisperModel.entries.associateWith { WhisperModelStore.stateFor(it).collectAsState().value }
    // Collected so that a delete redraws the sheet (a finished download changes the states above).
    WhisperModelStore.revision.collectAsState().value
    val modelReady = WhisperModelStore.isDownloaded(context, subUiState.offlineModel)
    val configured = if (offline) modelReady else subUiState.hasGroqKey
    var askKey by remember { mutableStateOf(false) }
    if (askKey) {
        GroqKeyDialog(accent, onDismiss = { askKey = false }, onSave = { subtitleViewModel.saveGroqKey(it) })
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        SubSheetHeader("Auto-generate Subtitles", "Back to subtitles", onClose)
        Text(
            "Subtitles appear on the video as each short section of speech is recognised. " +
                "Generation continues in the background until the full track is covered.",
            color = Color.White.copy(0.5f), fontSize = 12.sp
        )
        Spacer(Modifier.height(14.dp))
        Text("Where to generate", color = Color.White.copy(0.7f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ChoiceCard(
                selected = offline, accent = accent, icon = Icons.Rounded.Subtitles,
                title = "Offline model", line = "Runs on this phone. No API key, audio stays here",
                onClick = { subtitleViewModel.setGenerateOffline(true) }
            )
            ChoiceCard(
                selected = !offline, accent = accent, icon = Icons.Rounded.Translate,
                title = "Online model", line = "Sends the audio to Groq with your own key",
                onClick = {
                    subtitleViewModel.setGenerateOffline(false)
                    if (!subUiState.hasGroqKey) askKey = true
                }
            )
        }
        if (!offline) {
            Row {
                TextButton(onClick = { askKey = true }) {
                    Text(if (subUiState.hasGroqKey) "Change Groq key" else "Add Groq key", color = accent, fontWeight = FontWeight.Bold)
                }
                if (subUiState.hasGroqKey) {
                    TextButton(enabled = !subUiState.isGenerating, onClick = { subtitleViewModel.removeGroqKey() }) {
                        Text("Remove key", color = Color.White.copy(0.6f))
                    }
                }
            }
        }
        if (offline) {
            Spacer(Modifier.height(14.dp))
            Text("Offline model", color = Color.White.copy(0.7f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                WhisperModel.entries.forEach { model ->
                    val state = downloads.getValue(model)
                    val downloaded = WhisperModelStore.isDownloaded(context, model)
                    ChoiceCard(
                        selected = subUiState.offlineModel == model, accent = accent, icon = Icons.Rounded.Subtitles,
                        title = "${model.title} (${model.sizeLabel})",
                        line = when {
                            state is WhisperDownloadState.Downloading -> "Downloading ${(state.progress * 100).toInt()}%"
                            downloaded -> "Downloaded. ${model.note}"
                            state is WhisperDownloadState.Failed -> state.message
                            else -> model.note
                        },
                        onClick = { subtitleViewModel.setOfflineModel(model) }
                    )
                    if (subUiState.offlineModel == model) {
                        val busy = state is WhisperDownloadState.Downloading
                        TextButton(
                            enabled = !subUiState.isGenerating,
                            onClick = {
                                when {
                                    busy -> WhisperModelStore.cancel(model)
                                    downloaded -> WhisperModelStore.delete(context, model)
                                    else -> WhisperModelStore.download(context, model)
                                }
                            }
                        ) {
                            Text(
                                when {
                                    busy -> "Cancel download"
                                    downloaded -> "Delete model"
                                    else -> "Download ${model.sizeLabel}"
                                },
                                color = accent, fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Offline is slower than online and uses more battery. Translation is by Google Translate (ML Kit); " +
                    "its language packs download the first time they are used.",
                color = Color.White.copy(0.5f), fontSize = 12.sp
            )
        }
        Spacer(Modifier.height(14.dp))
        Text("Subtitle language", color = Color.White.copy(0.7f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ChoiceCard(
                selected = subUiState.generateTranslateTo == null, accent = accent, icon = Icons.Rounded.Subtitles,
                title = "Spoken language", line = "Keep the language that is spoken",
                onClick = { subtitleViewModel.setGenerateTranslateTo(null) }
            )
            SubtitleRepositoryImpl.BUILT_IN_LANGUAGES.forEach { lang ->
                ChoiceCard(
                    selected = subUiState.generateTranslateTo == lang.code, accent = accent, icon = Icons.Rounded.Translate,
                    title = lang.name, line = "Translate the speech into ${lang.name}",
                    onClick = { subtitleViewModel.setGenerateTranslateTo(lang.code) }
                )
            }
        }
        subUiState.generationStatus?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, color = Color.White.copy(0.6f), fontSize = 12.sp)
        }
        // Once the subtitle for this audio track and language exists, the action becomes "Regenerate": it throws the old
        // one away and recognises the speech again.
        val alreadyMade = subtitleViewModel.hasGenerated(subUiState.cachedSubtitles, subUiState.generateTranslateTo)
        if (alreadyMade && !subUiState.isGenerating) {
            Spacer(Modifier.height(10.dp))
            Text(
                "Already generated for this audio track and language. Regenerate replaces it with a new one.",
                color = Color.White.copy(0.6f), fontSize = 12.sp
            )
        }
        Spacer(Modifier.height(16.dp))
        SubSheetPills(
            actionLabel = when {
                subUiState.isGenerating -> "Generating…"
                !offline && !subUiState.hasGroqKey -> "Add Groq key"
                alreadyMade -> "Regenerate"
                else -> "Generate"
            },
            actionEnabled = (configured || !offline) && !subUiState.isGenerating,
            accent = accent,
            onCancel = onClose,
            onAction = {
                if (!offline && !subUiState.hasGroqKey) {
                    askKey = true
                } else {
                    if (alreadyMade) subtitleViewModel.regenerateSubtitles() else subtitleViewModel.generateSubtitles()
                    onClose() // back to the Subtitles list, where the progress shows
                }
            }
        )
    }
}

@Composable
fun TranslateSubtitleSheetBody(
    subUiState: SubtitleUiState,
    subtitleViewModel: SubtitleViewModel,
    accent: Color,
    onClose: () -> Unit
) {
    val configured = subUiState.hasGroqKey
    var askKey by remember { mutableStateOf(false) }
    if (askKey) {
        GroqKeyDialog(accent, onDismiss = { askKey = false }, onSave = { subtitleViewModel.saveGroqKey(it) })
    }
    val sources = subUiState.cachedSubtitles
    var sourceId by remember(sources.size) {
        mutableStateOf((sources.firstOrNull { SubtitleSourcePrefs.isGenerated(it.subtitleId) } ?: sources.firstOrNull())?.subtitleId)
    }
    var targetCode by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxWidth()) {
        SubSheetHeader("Translate Subtitles", "Back to subtitles", onClose)
        Text(
            "Translates a saved subtitle of this video. Every line keeps its timing. The result appears under Embedded Tracks to select.",
            color = Color.White.copy(0.5f), fontSize = 12.sp
        )
        if (!configured) {
            Spacer(Modifier.height(6.dp))
            Text("Translation uses your own free Groq key.", color = Color(0xFFFFB74D), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(14.dp))

        Text("Translate from", color = Color.White.copy(0.7f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(8.dp))
        if (sources.isEmpty()) {
            Text(
                "No downloaded, imported or generated subtitle for this video yet. Subtitles stored inside the video file cannot be translated.",
                color = Color.White.copy(0.5f), fontSize = 12.sp
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                sources.forEach { s ->
                    ChoiceCard(
                        selected = sourceId == s.subtitleId, accent = accent, icon = Icons.Rounded.Subtitles,
                        title = s.releaseName ?: "Subtitle", line = sourceLine(s),
                        onClick = { sourceId = s.subtitleId }
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Text("Translate to", color = Color.White.copy(0.7f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SubtitleRepositoryImpl.BUILT_IN_LANGUAGES.forEach { lang ->
                ChoiceCard(
                    selected = targetCode == lang.code, accent = accent, icon = Icons.Rounded.Translate,
                    title = lang.name, line = null,
                    onClick = { targetCode = lang.code }
                )
            }
        }

        subUiState.translationStatus?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, color = Color.White.copy(0.6f), fontSize = 12.sp)
        }
        Spacer(Modifier.height(16.dp))
        val canGo = !configured || (!subUiState.isTranslating && sourceId != null && targetCode != null)
        SubSheetPills(
            actionLabel = when {
                !configured -> "Add Groq key"
                subUiState.isTranslating -> "Translating…"
                else -> "Translate"
            },
            actionEnabled = canGo,
            accent = accent,
            onCancel = onClose,
            onAction = {
                val src = sourceId
                val tgt = targetCode
                if (!configured) {
                    askKey = true
                } else if (src != null && tgt != null) {
                    subtitleViewModel.translateSubtitle(src, tgt)
                    onClose() // back to the Subtitles list, where the progress shows
                }
            }
        )
    }
}

private fun sourceLine(s: CachedSubtitle): String {
    val kind = when {
        SubtitleSourcePrefs.isGenerated(s.subtitleId) -> "Auto-generated"
        SubtitleSourcePrefs.isTranslated(s.subtitleId) -> "Translated"
        else -> "Downloaded / imported"
    }
    return "$kind · ${s.language.uppercase()}"
}

@Composable
private fun SubSheetHeader(title: String, closeDescription: String, onClose: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onClose) {
            Icon(Icons.Rounded.Close, closeDescription, tint = Color.White.copy(0.8f))
        }
    }
}

@Composable
private fun ChoiceCard(
    selected: Boolean,
    accent: Color,
    icon: ImageVector,
    title: String,
    line: String?,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) accent.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.06f))
            .border(
                width = 1.dp,
                color = if (selected) accent.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.08f),
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = if (selected) accent else Color.White.copy(0.7f), modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title, color = Color.White, fontSize = 15.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (line != null) {
                Spacer(Modifier.height(2.dp))
                Text(line, color = Color.White.copy(0.6f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun SubSheetPills(
    actionLabel: String,
    actionEnabled: Boolean,
    accent: Color,
    onCancel: () -> Unit,
    onAction: () -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            modifier = Modifier
                .weight(1f).height(44.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(0.08f))
                .border(1.dp, Color.White.copy(0.14f), RoundedCornerShape(50))
                .clickable(onClick = onCancel),
            contentAlignment = Alignment.Center
        ) { Text("Cancel", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
        Box(
            modifier = Modifier
                .weight(1f).height(44.dp)
                .clip(RoundedCornerShape(50))
                .background(accent.copy(alpha = if (actionEnabled) 0.22f else 0.08f))
                .border(1.dp, accent.copy(alpha = if (actionEnabled) 0.7f else 0.2f), RoundedCornerShape(50))
                .clickable(enabled = actionEnabled, onClick = onAction),
            contentAlignment = Alignment.Center
        ) {
            Text(
                actionLabel,
                color = Color.White.copy(alpha = if (actionEnabled) 1f else 0.35f),
                fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1
            )
        }
    }
}

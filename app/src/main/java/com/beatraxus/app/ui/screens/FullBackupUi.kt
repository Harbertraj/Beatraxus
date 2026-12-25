package com.beatraxus.app.ui.screens

import android.net.Uri
import android.provider.DocumentsContract
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.beatraxus.app.repository.AutoBackup
import com.beatraxus.app.repository.BackupCrypto
import com.beatraxus.app.repository.BackupFolder
import com.beatraxus.app.repository.BackupSection
import com.beatraxus.app.repository.FullBackup
import com.beatraxus.app.ui.components.PremiumSwitch
import com.beatraxus.app.ui.theme.PremiumTeal
import com.beatraxus.app.ui.theme.bgTone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val EXPORT_NAME = "beatraxus_data.btxdata"

/** The folder picker opens at Documents, where the Beatraxus folder is normally kept. */
private fun documentsFolder(): Uri =
    DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Documents")

@Composable
private fun BusyDialog(message: String) {
    AlertDialog(
        onDismissRequest = {},
        containerColor = bgTone(0xFF1A1A24),
        confirmButton = {},
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(28.dp), color = PremiumTeal)
                Spacer(Modifier.width(16.dp))
                Text(message, color = Color.White)
            }
        }
    )
}

/** Restores [blob] with [passphrase] and restarts the app. Returns a message when that is not possible. */
private suspend fun restoreAndRestart(
    context: android.content.Context,
    blob: ByteArray,
    passphrase: CharArray,
    folder: Uri?,
    onProgress: (String) -> Unit
): String? = try {
    FullBackup(context).restore(blob, passphrase, onProgress)
    // Restored from the backup folder: keep backing up to it with the same password.
    if (folder != null) runCatching { AutoBackup.enable(context, folder, passphrase) }
    passphrase.fill('\u0000')
    FullBackup.restartApp(context.applicationContext)
    null
} catch (e: BackupCrypto.WrongPassphraseException) {
    "Wrong password. Try again, or cancel."
} catch (e: Exception) {
    e.message ?: "Restore failed"
}

/**
 * Asked once when the first scan is started: restore from the Beatraxus folder, or go on with the scan.
 * Cancelling at any step runs [onSkip], which starts the scan the user had chosen.
 */
@Composable
fun RestoreBackupOffer(visible: Boolean, onSkip: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var blob by remember { mutableStateOf<ByteArray?>(null) }
    var folder by remember { mutableStateOf<Uri?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree != null) scope.launch {
            busy = "Looking for your backup"
            val found = withContext(Dispatchers.IO) { runCatching { BackupFolder.read(context, tree) }.getOrNull() }
            busy = null
            folder = tree
            blob = found
            error = if (found == null) "No backup found there. Pick the Beatraxus folder." else null
        }
    }

    val busyMessage = busy
    val found = blob
    when {
        busyMessage != null -> BusyDialog(busyMessage)
        found != null -> BackupPassphraseDialog(
            title = "Backup found",
            message = "Enter your backup password to bring back your songs and settings.",
            confirmLabel = "RESTORE",
            requireConfirmation = false,
            errorText = error,
            onConfirm = { passphrase ->
                scope.launch {
                    busy = "Restoring your backup"
                    error = restoreAndRestart(context, found, passphrase, folder) { busy = it }
                    busy = null
                }
            },
            onDismiss = {
                blob = null
                error = null
                onSkip()
            }
        )
        visible -> AlertDialog(
            onDismissRequest = onSkip,
            containerColor = bgTone(0xFF1A1A24),
            titleContentColor = Color.White,
            title = { Text("Restore a backup?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    error ?: "If you used Beatraxus before, pick your Beatraxus folder to restore everything.",
                    color = Color.White.copy(0.7f)
                )
            },
            confirmButton = {
                TextButton(onClick = { picker.launch(documentsFolder()) }) { Text("CHOOSE FOLDER", color = PremiumTeal) }
            },
            dismissButton = {
                TextButton(onClick = { error = null; onSkip() }) { Text("SKIP", color = Color.White.copy(0.7f)) }
            }
        )
    }
}

/** Settings > Backup & Restore: export with tick boxes, import, and the daily backup switch. */
@Composable
fun FullBackupSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var sections by remember { mutableStateOf(AutoBackup.sections(context)) }
    var enabled by remember { mutableStateOf(AutoBackup.isEnabled(context)) }
    var lastBackup by remember { mutableStateOf(AutoBackup.lastBackup(context)) }
    var showExport by rememberSaveable { mutableStateOf(false) }
    var askExportPassword by remember { mutableStateOf(false) }
    var exportPassword by remember { mutableStateOf<CharArray?>(null) }
    var askAutoPassword by remember { mutableStateOf(false) }
    var autoPassword by remember { mutableStateOf<CharArray?>(null) }
    var importBlob by remember { mutableStateOf<ByteArray?>(null) }
    var importError by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }

    fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_LONG).show()

    fun backUpNow() {
        scope.launch {
            busy = "Backing up"
            val result = runCatching { AutoBackup.runNow(context) }
            busy = null
            lastBackup = AutoBackup.lastBackup(context)
            toast(result.fold({ "Backup saved" }, { "Backup failed: ${it.message}" }))
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val password = exportPassword
        exportPassword = null
        if (uri != null && password != null) scope.launch {
            busy = "Exporting"
            val result = runCatching {
                val bytes = FullBackup(context).create(sections, password)
                withContext(Dispatchers.IO) {
                    checkNotNull(context.contentResolver.openOutputStream(uri)).use { it.write(bytes) }
                }
            }
            password.fill('\u0000')
            busy = null
            toast(result.fold({ "Export saved" }, { "Export failed: ${it.message}" }))
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            importError = null
            importBlob = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
            }
        }
    }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        val password = autoPassword
        autoPassword = null
        if (tree != null && password != null) {
            val result = runCatching { AutoBackup.enable(context, tree, password) }
            password.fill('\u0000')
            enabled = result.isSuccess
            if (result.isSuccess) backUpNow() else toast("Could not use that folder")
        }
    }

    SettingsSection(title = "Songs, Data & Daily Backup", icon = Icons.Rounded.Backup) {
        SettingMenuItem(
            title = "Export Data",
            subtitle = "Choose what to save: settings, songs, cloud data and more",
            icon = Icons.Rounded.Upload,
            iconColor = Color.White,
            onClick = { showExport = true }
        )
        SettingMenuItem(
            title = "Import Data",
            subtitle = "Restore an exported or daily backup file",
            icon = Icons.Rounded.Download,
            iconColor = Color.White,
            onClick = { importLauncher.launch(arrayOf("*/*")) }
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Daily automatic backup", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(
                    when {
                        !enabled -> "Saves to a Beatraxus folder that stays after uninstalling"
                        AutoBackup.lastError(context) != null -> "Last backup failed: ${AutoBackup.lastError(context)}"
                        lastBackup > 0 -> "Last backup " + DateUtils.getRelativeTimeSpanString(lastBackup)
                        else -> "On"
                    },
                    color = Color.White.copy(0.6f), fontSize = 12.sp
                )
            }
            PremiumSwitch(
                checked = enabled,
                onCheckedChange = {
                    if (it) askAutoPassword = true else {
                        AutoBackup.disable(context)
                        enabled = false
                    }
                }
            )
        }
        if (enabled) {
            SettingMenuItem(
                title = "Back Up Now",
                subtitle = "Update the file in the Beatraxus folder",
                icon = Icons.Rounded.Sync,
                iconColor = Color.White,
                onClick = { backUpNow() }
            )
        }
    }

    if (showExport) {
        AlertDialog(
            onDismissRequest = { showExport = false },
            containerColor = bgTone(0xFF1A1A24),
            titleContentColor = Color.White,
            title = { Text("What to back up", fontWeight = FontWeight.Bold) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("The daily backup saves the same ticked items.", color = Color.White.copy(0.6f), fontSize = 12.sp)
                    BackupSection.entries.forEach { section ->
                        fun toggle() {
                            sections = if (section in sections) sections - section else sections + section
                            AutoBackup.setSections(context, sections)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { toggle() },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = section in sections,
                                onCheckedChange = { toggle() },
                                colors = CheckboxDefaults.colors(checkedColor = PremiumTeal)
                            )
                            Column(Modifier.padding(vertical = 4.dp)) {
                                Text(section.label, color = Color.White, fontSize = 14.sp)
                                Text(section.detail, color = Color.White.copy(0.5f), fontSize = 11.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = sections.isNotEmpty(),
                    onClick = { showExport = false; askExportPassword = true }
                ) { Text("EXPORT", color = PremiumTeal) }
            },
            dismissButton = {
                TextButton(onClick = { showExport = false }) { Text("CLOSE", color = Color.White.copy(0.7f)) }
            }
        )
    }

    if (askExportPassword) {
        BackupPassphraseDialog(
            title = "Protect this export",
            message = "Choose a password of at least ${BackupCrypto.MIN_PASSPHRASE_LENGTH} characters. " +
                "Without it the file cannot be opened.",
            confirmLabel = "EXPORT",
            requireConfirmation = true,
            errorText = null,
            onConfirm = {
                askExportPassword = false
                exportPassword = it
                exportLauncher.launch(EXPORT_NAME)
            },
            onDismiss = { askExportPassword = false }
        )
    }

    if (askAutoPassword) {
        BackupPassphraseDialog(
            title = "Set a backup password",
            message = "You will need it to restore after reinstalling, and it cannot be recovered. " +
                "Next, choose where to keep the ${BackupFolder.FOLDER_NAME} folder (Documents is a good place).",
            confirmLabel = "CHOOSE FOLDER",
            requireConfirmation = true,
            errorText = null,
            onConfirm = {
                askAutoPassword = false
                autoPassword = it
                folderPicker.launch(documentsFolder())
            },
            onDismiss = { askAutoPassword = false }
        )
    }

    importBlob?.let { blob ->
        if (busy == null) BackupPassphraseDialog(
            title = "Import data",
            message = "Enter the file's password. The app restarts after restoring.",
            confirmLabel = "IMPORT",
            requireConfirmation = false,
            errorText = importError,
            onConfirm = { password ->
                scope.launch {
                    busy = "Restoring"
                    importError = restoreAndRestart(context, blob, password, null) { busy = it }
                    busy = null
                }
            },
            onDismiss = { importBlob = null }
        )
    }

    busy?.let { BusyDialog(it) }
}

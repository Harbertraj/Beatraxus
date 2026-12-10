package com.beatraxus.app.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.beatraxus.app.util.AppUpdate
import com.beatraxus.app.util.UpdateChecker

/**
 * Checks GitHub once when the app opens. When a newer release exists, shows a "What's new" card with
 * Download (opens the APK for this phone) and Later.
 */
@Composable
fun UpdateAvailableHost() {
    val context = LocalContext.current
    var update by remember { mutableStateOf<AppUpdate?>(null) }
    LaunchedEffect(Unit) { update = UpdateChecker.check(context) }

    val u = update ?: return
    AlertDialog(
        onDismissRequest = { UpdateChecker.dismiss(context, u); update = null },
        icon = { Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Update available", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text("Version ${u.versionName}", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                if (u.sizeBytes > 0) {
                    Text("%.1f MB".format(u.sizeBytes / 1_048_576.0), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (u.notes.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text("What's new", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Spacer(Modifier.height(4.dp))
                    Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                        // Light clean-up so GitHub markdown reads well as plain text.
                        Text(
                            u.notes.replace(Regex("(?m)^#{1,6}\\s*"), "").replace("**", ""),
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.downloadUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                update = null
            }) { Text("Download", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.releasePageUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }) { Text("View on GitHub") }
                TextButton(onClick = { UpdateChecker.dismiss(context, u); update = null }) { Text("Later") }
            }
        },
    )
}

package com.beatraxus.app.subtitles.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.beatraxus.app.subtitles.data.GroqKeyStore
import com.beatraxus.app.subtitles.generate.GroqConfig

/** Asks the viewer for their own Groq API key, when they choose the online service. */
@Composable
fun GroqKeyDialog(accent: Color, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var key by remember { mutableStateOf("") }
    val uriHandler = LocalUriHandler.current
    val usable = GroqKeyStore.clean(key).isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1E1E1E),
        shape = RoundedCornerShape(16.dp),
        title = { Text("Your Groq API key", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(
                    "The online model uses your own Groq account, which has a free plan. The key is stored encrypted " +
                        "on this phone and sent only to Groq.",
                    color = Color.White.copy(0.7f), fontSize = 13.sp
                )
                // A phone without a browser cannot open the page; the address is shown so it can be typed elsewhere.
                TextButton(onClick = { runCatching { uriHandler.openUri(GroqConfig.KEYS_URL) } }) {
                    Text("Get a free key: console.groq.com/keys", color = accent, fontSize = 13.sp)
                }
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    label = { Text("Paste key (gsk_…)", color = Color.White.copy(0.6f)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = accent,
                        unfocusedBorderColor = Color.White.copy(0.3f)
                    )
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(key); onDismiss() },
                enabled = usable,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = Color.Black,
                    disabledContainerColor = accent.copy(alpha = 0.5f),
                    disabledContentColor = Color.Black
                )
            ) { Text("Save", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = Color.White.copy(0.7f)) }
        }
    )
}

package com.beatraxus.app.subtitles.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.beatraxus.app.subtitles.data.GroqKeyStore
import com.beatraxus.app.subtitles.generate.GroqConfig

/**
 * Asks for the viewer's own Groq API key inside the option sheet, with the steps to get one.
 * [onCancel] is null when there is no saved key to go back to.
 */
@Composable
fun GroqKeyPanel(accent: Color, onSave: (String) -> Unit, onCancel: (() -> Unit)? = null) {
    var key by remember { mutableStateOf("") }
    val uriHandler = LocalUriHandler.current
    val focusManager = LocalFocusManager.current
    val inView = remember { BringIntoViewRequester() }
    val usable = GroqKeyStore.clean(key).isNotEmpty()
    val save = {
        if (usable) {
            focusManager.clearFocus()
            onSave(key)
        }
    }
    // The panel opens below what was tapped, which can be off screen on a phone held sideways.
    LaunchedEffect(Unit) { inView.bringIntoView() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(inView)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Enter your Groq API key", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(
            "1. Open console.groq.com/keys and sign in (there is a free plan).\n" +
                "2. Tap Create API Key and copy it.\n" +
                "3. Paste it here, tap Save, then Generate.",
            color = Color.White.copy(0.7f), fontSize = 12.sp
        )
        // A phone without a browser cannot open the page; the address is in the steps above.
        TextButton(onClick = { runCatching { uriHandler.openUri(GroqConfig.KEYS_URL) } }) {
            Text("Get a free key", color = accent, fontWeight = FontWeight.Bold)
        }
        OutlinedTextField(
            value = key,
            onValueChange = { key = it },
            label = { Text("Paste key (gsk_…)", color = Color.White.copy(0.6f)) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { save() }),
            modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = accent,
                unfocusedBorderColor = Color.White.copy(0.3f)
            )
        )
        Text("The key is stored encrypted on this phone and sent only to Groq.", color = Color.White.copy(0.5f), fontSize = 11.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { save() },
                enabled = usable,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = Color.Black,
                    disabledContainerColor = accent.copy(alpha = 0.4f),
                    disabledContentColor = Color.Black
                )
            ) { Text("Save key", fontWeight = FontWeight.Bold) }
            if (onCancel != null) {
                TextButton(onClick = onCancel) { Text("Keep old key", color = Color.White.copy(0.7f)) }
            }
        }
    }
}

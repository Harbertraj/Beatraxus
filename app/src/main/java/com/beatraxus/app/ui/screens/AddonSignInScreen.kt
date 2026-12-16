package com.beatraxus.app.ui.screens

import com.beatraxus.app.ui.theme.BxRadius
import com.beatraxus.app.ui.theme.bgTone
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.beatraxus.app.addons.EmbyAddon
import com.beatraxus.app.addons.JamendoAddon
import com.beatraxus.app.addons.MediaServerAddon
import com.beatraxus.app.addons.StremioAddon
import com.beatraxus.app.addons.SubsonicAddon
import com.beatraxus.app.ui.components.glassIconBackground
import kotlinx.coroutines.launch
import com.beatraxus.app.ui.theme.appFontFamily
import com.beatraxus.app.ui.theme.Icon

private val SheetBg: Color get() = bgTone(0xFF121316)
private val TextWhite = Color(0xFFF4F6F8)
private val ErrorRed = Color(0xFFFF5252)

@Composable
fun AddonSignInScreen(
    addon: MediaServerAddon,
    onDismiss: () -> Unit,
    onSuccess: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val isOtt = addon is StremioAddon
    var serverUrl by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var apiKey by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(addon) {
        if (addon.authType == "none") {
            val result = addon.login("", "", "")
            if (result.isSuccess) {
                onSuccess()
            } else {
                errorMessage = "Failed to auto-login"
            }
        }
    }

    if (addon.authType == "none") {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Color.White)
        }
        return
    }

    val brand = addon.brandColor
    val needsCredentials = !isOtt && addon.authType == "server_credentials"
    val needsApiKey = !isOtt && addon.authType == "api_key"

    val urlLabel = when {
        isOtt -> "Add-on manifest URL"
        else -> "Server address"
    }
    val hint = when {
        isOtt -> "Paste the add-on's manifest link (stremio:// or https://). Only streams with a direct link can play in Beatraxus."
        addon is SubsonicAddon -> "Works with Navidrome, Airsonic, Gonic and other Subsonic servers. Example: music.example.com or 192.168.1.20:4533"
        addon is EmbyAddon -> "Example: 192.168.1.20:8096. Use your Emby username and password."
        addon is JamendoAddon -> "Jamendo needs a free client ID. Create a Jamendo developer account at devportal.jamendo.com, add an application, and paste its Client ID here. It is stored encrypted on this device."
        else -> "Example: https://jellyfin.example.com or 192.168.1.20:8096"
    }

    val canSubmit = !isLoading && when {
        needsApiKey -> apiKey.isNotBlank()
        needsCredentials -> serverUrl.isNotBlank() && username.isNotBlank()
        else -> serverUrl.isNotBlank()
    }

    fun submit() {
        if (!canSubmit) return
        coroutineScope.launch {
            isLoading = true
            errorMessage = null
            val result = when {
                isOtt -> addon.login(serverUrl, "", "")
                needsCredentials -> addon.login(serverUrl, username, password)
                else -> addon.login(serverUrl, "", apiKey) // password param carries the API key
            }
            isLoading = false
            if (result.isSuccess) {
                onSuccess()
            } else {
                errorMessage = result.exceptionOrNull()?.message ?: "Login failed"
            }
        }
    }

    Dialog(onDismissRequest = { if (!isLoading) onDismiss() }) {
        Surface(
            shape = RoundedCornerShape(BxRadius.Lg),
            color = SheetBg,
            border = BorderStroke(
                width = 0.8.dp,
                brush = Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.14f),
                        Color.White.copy(alpha = 0.02f),
                        brand.copy(alpha = 0.3f)
                    )
                )
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .glassIconBackground(
                                backgroundColor = brand.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(BxRadius.Md),
                                borderColor = brand.copy(alpha = 0.25f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(addon.icon, contentDescription = null, tint = brand, modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(
                            text = "SIGN IN",
                            color = brand,
                            style = TextStyle(fontFamily = appFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                        )
                        Text(
                            text = addon.displayName,
                            color = TextWhite,
                            style = TextStyle(fontFamily = appFontFamily, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        )
                    }
                }

                Text(
                    text = hint,
                    color = TextWhite.copy(alpha = 0.55f),
                    style = TextStyle(fontFamily = appFontFamily, fontSize = 12.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium)
                )

                errorMessage?.let { msg ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(BxRadius.Sm))
                            .background(ErrorRed.copy(alpha = 0.12f))
                            .border(0.8.dp, ErrorRed.copy(alpha = 0.35f), RoundedCornerShape(BxRadius.Sm))
                            .padding(12.dp)
                    ) {
                        Text(
                            text = msg,
                            color = ErrorRed,
                            style = TextStyle(fontFamily = appFontFamily, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        )
                    }
                }

                // API-key add-ons (Jamendo) have no server address to enter.
                if (!needsApiKey) {
                    GlassField(
                        value = serverUrl,
                        onValueChange = { serverUrl = it },
                        label = urlLabel,
                        brand = brand,
                        keyboardType = KeyboardType.Uri,
                        imeAction = if (isOtt) ImeAction.Done else ImeAction.Next,
                        onDone = ::submit
                    )
                }

                if (needsCredentials) {
                    GlassField(
                        value = username,
                        onValueChange = { username = it },
                        label = "Username",
                        brand = brand,
                        imeAction = ImeAction.Next
                    )
                    GlassField(
                        value = password,
                        onValueChange = { password = it },
                        label = "Password",
                        brand = brand,
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                        onDone = ::submit,
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailing = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                    contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                    tint = TextWhite.copy(alpha = 0.6f)
                                )
                            }
                        }
                    )
                } else if (needsApiKey) {
                    GlassField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = if (addon is JamendoAddon) "Jamendo client ID" else "API key",
                        brand = brand,
                        imeAction = ImeAction.Done,
                        onDone = ::submit
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss, enabled = !isLoading) {
                        Text(
                            "CANCEL",
                            color = TextWhite.copy(alpha = 0.7f),
                            style = TextStyle(fontFamily = appFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = ::submit,
                        enabled = canSubmit,
                        shape = RoundedCornerShape(BxRadius.Sm),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = brand,
                            contentColor = Color.White,
                            disabledContainerColor = brand.copy(alpha = 0.25f),
                            disabledContentColor = Color.White.copy(alpha = 0.5f)
                        ),
                        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp)
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(
                                "SIGN IN",
                                style = TextStyle(fontFamily = appFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    brand: Color,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onDone: () -> Unit = {},
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: @Composable (() -> Unit)? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        shape = RoundedCornerShape(BxRadius.Md),
        visualTransformation = visualTransformation,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        trailingIcon = trailing,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = TextWhite,
            unfocusedTextColor = TextWhite,
            cursorColor = brand,
            focusedBorderColor = brand,
            unfocusedBorderColor = Color.White.copy(alpha = 0.12f),
            focusedLabelColor = brand,
            unfocusedLabelColor = TextWhite.copy(alpha = 0.55f),
            focusedContainerColor = Color.White.copy(alpha = 0.04f),
            unfocusedContainerColor = Color.White.copy(alpha = 0.04f)
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

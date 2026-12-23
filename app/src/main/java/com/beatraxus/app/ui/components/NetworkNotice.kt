package com.beatraxus.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import com.beatraxus.app.ui.theme.PremiumTeal
import com.beatraxus.app.util.NetworkUtils

/** The notice pinned to the bottom of the screen, above whatever is showing. Not for use inside dialogs. */
@Composable
fun NetworkNoticeBar(visible: Boolean, onRetry: () -> Unit, onDismiss: () -> Unit) {
    if (!visible) return
    val density = LocalDensity.current
    val bottomGap = WindowInsets.navigationBars.getBottom(density) + with(density) { 12.dp.roundToPx() }
    val position = remember(bottomGap) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize
            ) = IntOffset(
                (windowSize.width - popupContentSize.width) / 2,
                windowSize.height - popupContentSize.height - bottomGap
            )
        }
    }
    Popup(popupPositionProvider = position) {
        Box(Modifier.padding(horizontal = 14.dp).widthIn(max = 520.dp)) {
            NetworkNoticeCard(onRetry, onDismiss)
        }
    }
}

/** Says why a download didn't happen (no network, or network on but unreachable) and offers to try again. */
@Composable
fun NetworkNoticeCard(onRetry: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val online = remember { NetworkUtils.isOnline(context) }
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color(0xF2181A20))
            .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
            .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(PremiumTeal.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (online) Icons.Rounded.CloudOff else Icons.Rounded.WifiOff,
                contentDescription = null, tint = PremiumTeal, modifier = Modifier.size(20.dp)
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                if (online) "Couldn't connect" else "No internet connection",
                color = Color.White, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold
            )
            Text(
                if (online) "Your network is on, but the download didn't go through."
                else "Turn on Wi-Fi or mobile data, then try again.",
                color = Color.White.copy(alpha = 0.65f), fontSize = 11.5.sp, lineHeight = 15.sp
            )
        }
        TextButton(onClick = onRetry) {
            Text("Try again", color = PremiumTeal, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Rounded.Close, "Dismiss", tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(16.dp))
        }
    }
}

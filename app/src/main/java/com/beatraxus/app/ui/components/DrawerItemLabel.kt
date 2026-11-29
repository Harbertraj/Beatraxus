package com.beatraxus.app.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp

/** One font size for every side-menu row, so "All Songs" and "Smart Playlists" look the same. */
private const val DRAWER_LABEL_SP = 15f

/**
 * Label of a side-menu (drawer) row.
 *
 * Every label uses the same text size. A label that does not fit on one line (for example "Smart Playlists",
 * "Recently Played") is not shrunk: it is stacked on two lines instead, one word under the other
 * ("Smart" / "Playlists"). The decision is made once per label from the real text layout.
 */
@Composable
fun DrawerItemLabel(
    label: String,
    color: Color,
    fontWeight: FontWeight,
    modifier: Modifier = Modifier,
) {
    var stacked by remember(label) { mutableStateOf(false) }
    Text(
        text = if (stacked) stackWords(label) else label,
        color = color,
        fontSize = DRAWER_LABEL_SP.sp,
        lineHeight = (DRAWER_LABEL_SP + 2f).sp,
        fontWeight = fontWeight,
        maxLines = if (stacked) 2 else 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { result ->
            if (!stacked && result.didOverflowWidth && label.contains(' ')) stacked = true
        },
        modifier = modifier
    )
}

/** Puts a line break at the space closest to the middle, e.g. "Smart Playlists" -> "Smart\nPlaylists". */
private fun stackWords(label: String): String {
    val middle = label.length / 2
    var best = -1
    for (i in label.indices) {
        if (label[i] == ' ' && (best == -1 || kotlin.math.abs(i - middle) < kotlin.math.abs(best - middle))) best = i
    }
    if (best == -1) return label
    return label.substring(0, best) + "\n" + label.substring(best + 1)
}

package com.beatraxus.app.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp

/** One font size for every side-menu row, so "All Songs" and "Smart Playlists" look the same. */
private const val DRAWER_LABEL_SP = 15f

/**
 * Label of a side-menu (drawer) row.
 *
 * Every label uses the same text size. A label that does not fit on one line (for example "Smart Playlists",
 * "Recently Played") is not shrunk and not cut with "...": it is stacked on two lines, one word under the other
 * ("Smart" / "Playlists"), so the whole text is always readable.
 *
 * Whether it fits is decided by measuring the text itself against the width this row really has. (The previous
 * version relied on TextLayoutResult.didOverflowWidth, which is never true once the text has been ellipsized, so long
 * labels stayed on one line and ended in "...".)
 */
@Composable
fun DrawerItemLabel(
    label: String,
    color: Color,
    fontWeight: FontWeight,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val style: TextStyle = LocalTextStyle.current.merge(
        TextStyle(
            color = color,
            fontSize = DRAWER_LABEL_SP.sp,
            lineHeight = (DRAWER_LABEL_SP + 2f).sp,
            fontWeight = fontWeight,
        )
    )
    BoxWithConstraints(modifier = modifier) {
        val availablePx = constraints.maxWidth
        val stacked = remember(label, style, availablePx) {
            label.contains(' ') && availablePx != androidx.compose.ui.unit.Constraints.Infinity &&
                measurer.measure(text = label, style = style, softWrap = false, maxLines = 1).size.width > availablePx
        }
        Text(
            text = if (stacked) stackWords(label) else label,
            style = style,
            maxLines = if (stacked) 2 else 1,
            softWrap = false,
            overflow = if (stacked) TextOverflow.Clip else TextOverflow.Ellipsis,
        )
    }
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

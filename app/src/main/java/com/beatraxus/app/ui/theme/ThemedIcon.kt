package com.beatraxus.app.ui.theme

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import com.beatraxus.app.model.IconStyle
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.beatraxus.app.theme.ThemeCodec
import com.beatraxus.app.theme.ThemeIconKeys
import com.beatraxus.app.theme.ThemeSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.material3.Icon as M3Icon

/**
 * How icons look right now, as set by the applied theme. [None] (no theme, or a theme without an
 * icons section) makes [Icon] behave exactly like the Material one.
 */
@Immutable
class IconTheme(
    /** Replaces every light (near-white) icon colour. Coloured icons (red delete, green ok) are left alone. */
    val color: Color?,
    val scale: Float,
    /** Theme-supplied images by icon key (see [ThemeIconKeys]). */
    val pack: Map<String, ImageBitmap>,
    val packTint: Boolean
) {
    fun recolor(tint: Color): Color {
        if (color == null || tint == Color.Unspecified) return tint
        return if (tint.luminance() > 0.8f) color.copy(alpha = tint.alpha) else tint
    }

    companion object {
        val None = IconTheme(color = null, scale = 1f, pack = emptyMap(), packTint = true)
    }
}

val LocalIconTheme = staticCompositionLocalOf { IconTheme.None }

/** Icon look of the screen being drawn. Each screen provides its own (Settings > Appearance > <screen> Interface > Icon Style). */
val LocalIconStyle = staticCompositionLocalOf { IconStyle.DEFAULT }

/**
 * Draws the chosen [IconStyle] around/over an icon without changing its layout size. Large decorative
 * icons (over 44dp) are left plain so hero artwork never gets a badge behind it.
 */
private fun Modifier.iconStyleEffect(style: IconStyle, tint: Color): Modifier {
    if (style == IconStyle.DEFAULT || tint == Color.Unspecified) return this
    return when (style) {
        IconStyle.GRADIENT -> this
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val hsv = FloatArray(3)
                android.graphics.Color.colorToHSV(tint.toArgb(), hsv)
                hsv[0] = (hsv[0] + 55f) % 360f
                hsv[1] = hsv[1].coerceAtLeast(0.35f)
                hsv[2] = hsv[2].coerceAtLeast(0.85f)
                val end = Color(android.graphics.Color.HSVToColor(hsv)).copy(alpha = tint.alpha)
                drawRect(Brush.linearGradient(listOf(tint, end), Offset.Zero, Offset(size.width, size.height)), blendMode = BlendMode.SrcIn)
            }
        else -> this.drawBehind {
            val m = size.minDimension
            if (m <= 0f || m > 44.dp.toPx()) return@drawBehind
            val w = size.width
            val h = size.height
            val c = Offset(w / 2f, h / 2f)
            val r = m / 2f
            val a = tint.alpha
            val hair = 1.2.dp.toPx()
            when (style) {
                // ── Main ──
                IconStyle.SOFT_TILE -> {
                    val pad = m * 0.28f
                    drawRoundRect(tint.copy(alpha = a * 0.16f), Offset(-pad, -pad), Size(w + 2 * pad, h + 2 * pad), CornerRadius(m * 0.5f))
                }
                IconStyle.SQUIRCLE -> {
                    val pad = m * 0.26f
                    drawRoundRect(tint.copy(alpha = a * 0.6f), Offset(-pad, -pad), Size(w + 2 * pad, h + 2 * pad), CornerRadius(m * 0.3f), style = Stroke(hair))
                }
                IconStyle.LIFTED -> {
                    val pad = m * 0.24f
                    val shape = Size(w + 2 * pad, h + 2 * pad)
                    drawRoundRect(tint.copy(alpha = a * 0.18f), Offset(-pad, -pad + m * 0.14f), shape, CornerRadius(m * 0.35f))
                    drawRoundRect(tint.copy(alpha = a * 0.10f), Offset(-pad, -pad), shape, CornerRadius(m * 0.35f))
                }
                // ── Now Playing ──
                IconStyle.NEON_GLOW -> drawCircle(
                    Brush.radialGradient(listOf(tint.copy(alpha = a * 0.5f), Color.Transparent), c, r * 2.1f), r * 2.1f, c
                )
                IconStyle.GLASS_DISC -> {
                    drawCircle(Color.White.copy(alpha = a * 0.10f), r * 1.5f, c)
                    drawCircle(Color.White.copy(alpha = a * 0.28f), r * 1.5f, c, style = Stroke(1.dp.toPx()))
                }
                IconStyle.CAPSULE -> {
                    val padX = m * 0.5f
                    val padY = m * 0.2f
                    drawRoundRect(
                        Brush.horizontalGradient(listOf(tint.copy(alpha = a * 0.28f), tint.copy(alpha = a * 0.05f)), -padX, w + padX),
                        Offset(-padX, -padY), Size(w + 2 * padX, h + 2 * padY), CornerRadius((h + 2 * padY) / 2f)
                    )
                }
                // ── Home ──
                IconStyle.ROUND_BADGE -> drawCircle(tint.copy(alpha = a * 0.16f), r * 1.45f, c)
                IconStyle.CORNER_DOT -> {
                    val dot = m * 0.12f
                    drawCircle(tint.copy(alpha = a * 0.25f), dot * 1.9f, Offset(w + m * 0.06f, -m * 0.06f))
                    drawCircle(tint, dot, Offset(w + m * 0.06f, -m * 0.06f))
                }
                IconStyle.ACCENT_BAR -> {
                    val bar = 2.dp.toPx()
                    drawRoundRect(tint.copy(alpha = a * 0.85f), Offset(-m * 0.34f, h * 0.12f), Size(bar, h * 0.76f), CornerRadius(bar / 2f))
                }
                // ── Settings ──
                IconStyle.RING -> drawCircle(tint.copy(alpha = a * 0.55f), r * 1.4f, c, style = Stroke(hair))
                IconStyle.UNDERLINE -> {
                    val bar = 2.dp.toPx()
                    drawRoundRect(tint.copy(alpha = a * 0.8f), Offset(w * 0.2f, h + m * 0.14f), Size(w * 0.6f, bar), CornerRadius(bar / 2f))
                }
                IconStyle.ORBIT -> {
                    val orbit = r * 1.5f
                    drawCircle(tint.copy(alpha = a * 0.35f), orbit, c, style = Stroke(1.dp.toPx()))
                    drawCircle(tint, 2.dp.toPx(), Offset(c.x + orbit * 0.7071f, c.y - orbit * 0.7071f))
                }
                // ── Studio DSP ──
                IconStyle.BRACKETS -> {
                    val pad = m * 0.22f
                    val len = m * 0.3f
                    val col = tint.copy(alpha = a * 0.7f)
                    val sw = 1.4.dp.toPx()
                    val l = -pad; val t = -pad; val rt = w + pad; val bt = h + pad
                    drawLine(col, Offset(l, t), Offset(l + len, t), sw); drawLine(col, Offset(l, t), Offset(l, t + len), sw)
                    drawLine(col, Offset(rt, t), Offset(rt - len, t), sw); drawLine(col, Offset(rt, t), Offset(rt, t + len), sw)
                    drawLine(col, Offset(l, bt), Offset(l + len, bt), sw); drawLine(col, Offset(l, bt), Offset(l, bt - len), sw)
                    drawLine(col, Offset(rt, bt), Offset(rt - len, bt), sw); drawLine(col, Offset(rt, bt), Offset(rt, bt - len), sw)
                }
                IconStyle.SPECTRUM -> {
                    val barW = 2.dp.toPx()
                    val gap = 2.dp.toPx()
                    val base = h + m * 0.22f
                    val x0 = c.x - (3 * barW + 2 * gap) / 2f
                    floatArrayOf(0.5f, 1f, 0.7f).forEachIndexed { i, k ->
                        val bh = m * 0.2f * k
                        drawRoundRect(tint.copy(alpha = a * 0.8f), Offset(x0 + i * (barW + gap), base - bh), Size(barW, bh), CornerRadius(barW / 2f))
                    }
                }
                else -> Unit
            }
        }
    }
}

/**
 * Drop-in replacement for Material 3's `Icon`. Every screen imports this one, so a theme can
 * recolour, resize or swap icons everywhere without touching the 700+ call sites.
 */
@Composable
fun Icon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current
) {
    val theme = LocalIconTheme.current
    val style = LocalIconStyle.current
    if (theme === IconTheme.None) {
        M3Icon(imageVector, contentDescription, modifier.iconStyleEffect(style, tint), tint)
        return
    }
    val shown = theme.recolor(tint)
    val sized = (if (theme.scale != 1f) modifier.scale(theme.scale) else modifier).iconStyleEffect(style, shown)
    val packed = ThemeIconKeys.keyForVectorName(imageVector.name)?.let { theme.pack[it] }
    if (packed == null) {
        M3Icon(imageVector, contentDescription, sized, shown)
    } else {
        PackIcon(packed, contentDescription, sized, shown, theme.packTint)
    }
}

@Composable
fun Icon(
    painter: Painter,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current
) {
    val shown = LocalIconTheme.current.recolor(tint)
    M3Icon(painter, contentDescription, modifier.iconStyleEffect(LocalIconStyle.current, shown), shown)
}

@Composable
fun Icon(
    bitmap: ImageBitmap,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current
) {
    val shown = LocalIconTheme.current.recolor(tint)
    M3Icon(bitmap, contentDescription, modifier.iconStyleEffect(LocalIconStyle.current, shown), shown)
}

/** A theme-supplied icon image. It is 24dp unless the caller sets a size, like a Material icon. */
@Composable
fun PackIcon(
    bitmap: ImageBitmap,
    contentDescription: String?,
    modifier: Modifier,
    tint: Color,
    tinted: Boolean
) {
    val painter = remember(bitmap) { BitmapPainter(bitmap) }
    val sized = modifier.size(24.dp)
    if (tinted) M3Icon(painter, contentDescription, sized, tint)
    else Image(painter, contentDescription, sized)
}

/**
 * Decodes the icon images of a theme from the phone (they were downloaded when the theme was
 * installed, see ThemeRepository.ensureIconPack). Anything missing, oversized or not a real image
 * is skipped, so a bad pack only means those icons stay the app's own.
 */
object IconPackLoader {
    fun dir(context: Context, themeId: String): File =
        File(File(File(context.applicationContext.filesDir, "themes"), "icons"), themeId)

    fun load(context: Context, spec: ThemeSpec, onlyKeys: Set<String>? = null): Map<String, ImageBitmap> {
        val icons = spec.icons ?: return emptyMap()
        if (icons.pack.isEmpty() || !ThemeCodec.isValidId(spec.id)) return emptyMap()
        val folder = dir(context, spec.id)
        val out = LinkedHashMap<String, ImageBitmap>()
        for ((key, file) in icons.pack) {
            if (onlyKeys != null && key !in onlyKeys) continue
            if (!ThemeCodec.isValidIconFile(file)) continue
            val f = File(folder, file)
            if (!f.isFile || f.length() > ThemeCodec.MAX_ICON_BYTES) continue
            val bmp = runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(f.path, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
                if (bounds.outWidth > ThemeCodec.MAX_ICON_PIXELS || bounds.outHeight > ThemeCodec.MAX_ICON_PIXELS) return@runCatching null
                BitmapFactory.decodeFile(f.path)?.asImageBitmap()
            }.getOrNull()
            if (bmp != null) out[key] = bmp
        }
        return out
    }
}

/**
 * The icon images of [spec], decoded off the main thread. Empty until ready, and always empty for
 * themes without an icon pack, so callers can use it without checking.
 */
@Composable
fun rememberPackIcons(spec: ThemeSpec?, onlyKeys: Set<String>? = null): State<Map<String, ImageBitmap>> {
    val context = LocalContext.current
    return produceState<Map<String, ImageBitmap>>(emptyMap(), spec?.id, spec?.version, spec?.icons?.pack, onlyKeys) {
        value = if (spec?.icons?.pack.isNullOrEmpty()) emptyMap()
        else withContext(Dispatchers.IO) { IconPackLoader.load(context, spec!!, onlyKeys) }
    }
}

/** Gives every [Icon] inside [content] the chosen look; each screen wraps itself with its own style. */
@Composable
fun ProvideIconStyle(style: IconStyle, content: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(LocalIconStyle provides style, content = content)
}

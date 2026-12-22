package com.beatraxus.app.ui.theme

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import com.beatraxus.app.model.IconStyle
import org.json.JSONObject

/**
 * The icon sets in assets/iconpacks. Each file maps the name of a Material icon ("PlayArrow") to that set's own
 * drawing, so call sites keep naming Material icons. Only used from composition (main thread).
 */
object IconPacks {
    private val files = HashMap<String, JSONObject>()
    private val built = HashMap<String, ImageVector>()

    /** [original] as drawn by [style], or [original] itself for the classic set and for icons a set does not have. */
    fun styled(context: Context, style: IconStyle, original: ImageVector): ImageVector {
        val pack = style.pack ?: return original
        val name = original.name.substringAfterLast('.')
        val key = "$pack/$name/${original.autoMirror}"
        built[key]?.let { return it }
        val icons = files.getOrPut(pack) {
            runCatching {
                context.applicationContext.assets.open("iconpacks/$pack.json").bufferedReader().use { JSONObject(it.readText()) }
            }.getOrDefault(JSONObject())
        }
        val icon = icons.optJSONObject(name) ?: return original
        return runCatching { build(original, icon) }.getOrDefault(original).also { built[key] = it }
    }

    private fun build(original: ImageVector, icon: JSONObject): ImageVector {
        val box = icon.getJSONArray("v")
        val minX = box.getDouble(0).toFloat()
        val minY = box.getDouble(1).toFloat()
        val builder = ImageVector.Builder(
            name = original.name,
            defaultWidth = original.defaultWidth,
            defaultHeight = original.defaultHeight,
            viewportWidth = box.getDouble(2).toFloat(),
            viewportHeight = box.getDouble(3).toFloat(),
            autoMirror = original.autoMirror
        )
        val paths = icon.getJSONArray("p")
        for (i in 0 until paths.length()) {
            val p = paths.getJSONObject(i)
            val shift = p.optJSONArray("t")
            // Material Symbols use a view box that starts above zero, so every path is moved back by its origin.
            builder.addGroup(
                translationX = (shift?.getDouble(0)?.toFloat() ?: 0f) - minX,
                translationY = (shift?.getDouble(1)?.toFloat() ?: 0f) - minY
            )
            // Black only marks the shape: Icon paints it with the tint, keeping these alphas.
            val alpha = p.optDouble("a", 1.0).toFloat()
            val width = p.optDouble("w", 0.0).toFloat()
            builder.addPath(
                pathData = PathParser().parsePathString(p.getString("d")).toNodes(),
                pathFillType = if (p.has("e")) PathFillType.EvenOdd else PathFillType.NonZero,
                fill = if (p.has("f")) SolidColor(Color.Black) else null,
                fillAlpha = alpha,
                stroke = if (width > 0f) SolidColor(Color.Black) else null,
                strokeAlpha = alpha,
                strokeLineWidth = width,
                strokeLineCap = when (p.optString("c")) {
                    "round" -> StrokeCap.Round
                    "square" -> StrokeCap.Square
                    else -> StrokeCap.Butt
                },
                strokeLineJoin = when (p.optString("j")) {
                    "round" -> StrokeJoin.Round
                    "bevel" -> StrokeJoin.Bevel
                    else -> StrokeJoin.Miter
                }
            )
            builder.clearGroup()
        }
        return builder.build()
    }
}

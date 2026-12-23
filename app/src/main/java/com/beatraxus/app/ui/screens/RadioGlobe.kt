package com.beatraxus.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.beatraxus.app.ui.theme.appFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** A tappable spot on the globe: a country, or an Indian state when [state] is not blank. */
internal data class GlobePlace(
    val name: String, val countryCode: String, val state: String,
    val lat: Float, val lon: Float,
    /** Bigger places are labelled first when labels would overlap. */
    val rank: Int
)

/** Where the globe is looking. Kept by the radio library so it is the same after visiting a station list. */
internal data class GlobeCamera(val lat: Float = 15f, val lon: Float = 80f, val zoom: Float = 1.4f, val spin: Boolean = true)

private class GlobeData(val dots: FloatArray, val places: List<GlobePlace>)

private const val RAD = (PI / 180.0).toFloat()

/** Unit vector of a latitude / longitude, written into [out] at [i]. */
private fun toVector(lat: Float, lon: Float, out: FloatArray, i: Int) {
    val c = cos(lat * RAD)
    out[i] = c * sin(lon * RAD)
    out[i + 1] = sin(lat * RAD)
    out[i + 2] = c * cos(lon * RAD)
}

/** Orthographic view of the globe. */
private class Projection(camera: GlobeCamera, width: Float, height: Float) {
    val radius = min(width, height) * 0.44f * camera.zoom
    val cx = width / 2f
    val cy = height / 2f
    private val sinLon = sin(camera.lon * RAD)
    private val cosLon = cos(camera.lon * RAD)
    private val sinLat = sin(camera.lat * RAD)
    private val cosLat = cos(camera.lat * RAD)

    /** Screen position and depth (1 = facing the viewer, below 0 = far side). */
    inline fun <T> project(x: Float, y: Float, z: Float, block: (sx: Float, sy: Float, depth: Float) -> T): T {
        val x1 = x * cosLon - z * sinLon
        val z1 = x * sinLon + z * cosLon
        val y2 = y * cosLat - z1 * sinLat
        val z2 = y * sinLat + z1 * cosLat
        return block(cx + x1 * radius, cy - y2 * radius, z2)
    }
}

private fun loadGlobe(json: String): GlobeData {
    val o = JSONObject(json)
    val d = o.getJSONArray("dots")
    val dots = FloatArray(d.length() / 2 * 3)
    for (k in 0 until d.length() / 2) {
        toVector(d.getDouble(k * 2).toFloat(), d.getDouble(k * 2 + 1).toFloat(), dots, k * 3)
    }
    val p = o.getJSONArray("places")
    val places = (0 until p.length()).map { i ->
        val e = p.getJSONObject(i)
        GlobePlace(
            e.getString("n"), e.getString("c"), e.getString("s"),
            e.getDouble("a").toFloat(), e.getDouble("o").toFloat(), e.getInt("r")
        )
    }.sortedByDescending { it.rank }
    return GlobeData(dots, places)
}

/**
 * A 3D world to choose radio from: drag to turn it, pinch to zoom, tap a country (or an Indian state) to open
 * its stations. Land is drawn as dots from the bundled Natural Earth data (assets/radio_globe.json).
 */
@Composable
internal fun RadioGlobe(
    camera: MutableState<GlobeCamera>,
    accent: Color,
    onPlace: (GlobePlace) -> Unit,
    shortcuts: List<Pair<String, () -> Unit>>,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var data by remember { mutableStateOf<GlobeData?>(null) }
    LaunchedEffect(Unit) {
        data = withContext(Dispatchers.IO) {
            loadGlobe(context.assets.open("radio_globe.json").bufferedReader().use { it.readText() })
        }
    }
    // Turns slowly until the first touch.
    LaunchedEffect(camera.value.spin) {
        var last = 0L
        while (camera.value.spin) {
            withFrameNanos { now ->
                if (last != 0L) {
                    val c = camera.value
                    camera.value = c.copy(lon = c.lon + (now - last) / 1e9f * 3f)
                }
                last = now
            }
        }
    }
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(fontFamily = appFontFamily, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)

    Column(modifier.fillMaxSize().padding(bottom = 110.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            shortcuts.forEach { (label, action) ->
                val shape = RoundedCornerShape(50)
                Box(
                    Modifier.clip(shape).background(accent.copy(alpha = 0.16f))
                        .border(1.dp, accent.copy(alpha = 0.45f), shape)
                        .clickable(onClick = action).padding(horizontal = 14.dp, vertical = 8.dp)
                ) { Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
            }
        }
        Canvas(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clipToBounds()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val c = camera.value
                        val z = (c.zoom * zoom).coerceIn(0.8f, 6f)
                        val degrees = 1f / (min(size.width, size.height) * 0.44f * z) / RAD
                        camera.value = GlobeCamera(
                            lat = (c.lat + pan.y * degrees).coerceIn(-80f, 80f),
                            lon = c.lon - pan.x * degrees,
                            zoom = z,
                            spin = false
                        )
                    }
                }
                .pointerInput(data) {
                    detectTapGestures { tap ->
                        val globe = data ?: return@detectTapGestures
                        camera.value = camera.value.copy(spin = false)
                        nearestPlace(globe.places, camera.value, size, tap, 30.dp.toPx())?.let(onPlace)
                    }
                }
        ) {
            val view = Projection(camera.value, size.width, size.height)
            val centre = Offset(view.cx, view.cy)
            val r = view.radius
            // Atmosphere, then the ocean sphere lit from the upper left.
            drawCircle(
                Brush.radialGradient(
                    0.82f to accent.copy(alpha = 0.35f), 1f to Color.Transparent, center = centre, radius = r * 1.2f
                ),
                radius = r * 1.2f, center = centre
            )
            drawCircle(
                Brush.radialGradient(
                    listOf(Color(0xFF173A52), Color(0xFF0B1C2C), Color(0xFF050B12)),
                    center = centre + Offset(-r * 0.35f, -r * 0.4f), radius = r * 1.7f
                ),
                radius = r, center = centre
            )
            drawCircle(accent.copy(alpha = 0.5f), radius = r, center = centre, style = Stroke(1.dp.toPx()))

            val globe = data ?: return@Canvas
            // Land dots, in three brightness bands by depth so the ball looks round.
            val bands = List(3) { ArrayList<Offset>() }
            val dots = globe.dots
            var i = 0
            while (i < dots.size) {
                view.project(dots[i], dots[i + 1], dots[i + 2]) { sx, sy, depth ->
                    if (depth > 0.02f && sx >= 0f && sx <= size.width && sy >= 0f && sy <= size.height) {
                        bands[if (depth > 0.75f) 2 else if (depth > 0.4f) 1 else 0].add(Offset(sx, sy))
                    }
                }
                i += 3
            }
            val dot = (r * 0.017f).coerceAtLeast(1.5f)
            bands.forEachIndexed { b, points ->
                drawPoints(points, PointMode.Points, Color(0xFF7FE3C0).copy(alpha = 0.28f + 0.27f * b), dot, StrokeCap.Round)
            }

            // Markers and as many names as fit without covering each other.
            val used = ArrayList<Rect>()
            val v = FloatArray(3)
            for (place in globe.places) {
                // Indian states appear once India is big enough to tell them apart.
                if (place.state.isNotBlank() && place.state != "Tamil Nadu" && camera.value.zoom < 2.2f) continue
                toVector(place.lat, place.lon, v, 0)
                view.project(v[0], v[1], v[2]) { sx, sy, depth ->
                    if (depth > 0.15f && sx >= 0f && sx <= size.width && sy >= 0f && sy <= size.height) {
                        val at = Offset(sx, sy)
                        val home = place.state == "Tamil Nadu"
                        val color = if (home) Color(0xFFFFC23C) else Color.White
                        drawCircle(color.copy(alpha = 0.22f * depth), radius = 7.dp.toPx(), center = at)
                        drawCircle(color.copy(alpha = depth.coerceAtLeast(0.4f)), radius = 3.dp.toPx(), center = at)
                        if (depth > 0.45f) {
                            val text = measurer.measure(place.name, labelStyle)
                            val box = Rect(
                                Offset(sx - text.size.width / 2f, sy + 6.dp.toPx()),
                                androidx.compose.ui.geometry.Size(text.size.width.toFloat(), text.size.height.toFloat())
                            )
                            if (used.none { it.overlaps(box) }) {
                                used.add(box)
                                drawText(text, color = color, topLeft = box.topLeft, alpha = depth)
                            }
                        }
                    }
                }
            }
        }
        Text(
            "Drag to turn  ·  Pinch to zoom  ·  Tap a place",
            color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp, modifier = Modifier.padding(bottom = 8.dp)
        )
    }
}

/** The visible marker closest to [tap], if one is within [reach] pixels. */
private fun nearestPlace(places: List<GlobePlace>, camera: GlobeCamera, size: IntSize, tap: Offset, reach: Float): GlobePlace? {
    val view = Projection(camera, size.width.toFloat(), size.height.toFloat())
    val v = FloatArray(3)
    var best: GlobePlace? = null
    var bestDistance = reach
    for (place in places) {
        if (place.state.isNotBlank() && place.state != "Tamil Nadu" && camera.zoom < 2.2f) continue
        toVector(place.lat, place.lon, v, 0)
        view.project(v[0], v[1], v[2]) { sx, sy, depth ->
            val distance = (Offset(sx, sy) - tap).getDistance()
            if (depth > 0.15f && distance < bestDistance) {
                best = place
                bestDistance = distance
            }
        }
    }
    return best
}

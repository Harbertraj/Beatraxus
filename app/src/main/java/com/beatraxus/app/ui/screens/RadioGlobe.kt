package com.beatraxus.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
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
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** A tappable spot on the globe: a country, or an Indian state when [state] is not blank. */
internal data class GlobePlace(
    val name: String, val countryCode: String, val state: String,
    val lat: Float, val lon: Float,
    /** Bigger places are labelled first when labels would overlap. */
    val rank: Int
)

/** Where the globe is looking. Kept by the radio library so it is the same after visiting a station list. */
internal data class GlobeCamera(val lat: Float = 15f, val lon: Float = 80f, val zoom: Float = 1.4f, val spin: Boolean = true)

private class GlobeData(val dots: FloatArray, val coast: List<FloatArray>, val places: List<GlobePlace>)

/** The globe's centre, as a share of the screen height: a little high, so the mini player leaves it in view. */
private const val CENTRE_Y = 0.46f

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
    val cy = height * CENTRE_Y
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
    val c = o.getJSONArray("coast")
    val coast = (0 until c.length()).map { k ->
        val line = c.getJSONArray(k)
        FloatArray(line.length() / 2 * 3).also { out ->
            for (j in 0 until line.length() / 2) {
                toVector(line.getDouble(j * 2).toFloat(), line.getDouble(j * 2 + 1).toFloat(), out, j * 3)
            }
        }
    }
    val p = o.getJSONArray("places")
    val places = (0 until p.length()).map { i ->
        val e = p.getJSONObject(i)
        GlobePlace(
            e.getString("n"), e.getString("c"), e.getString("s"),
            e.getDouble("a").toFloat(), e.getDouble("o").toFloat(), e.getInt("r")
        )
    }.sortedByDescending { it.rank }
    return GlobeData(dots, coast, places)
}

/**
 * A 3D world to choose radio from: drag to turn it, pinch to zoom, tap a country (or an Indian state) to open
 * its stations. Coastlines and land dots come from the bundled Natural Earth data (assets/radio_globe.json).
 * The globe fills the whole screen and carries on underneath the mini player, also when zoomed in.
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
    var screenSize by remember { mutableStateOf(IntSize.Zero) }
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
    // Seconds since the globe opened: drives the station beacons and the twinkling stars.
    val clock = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { clock.floatValue = (it - start) / 1e9f }
    }
    // x, y (0..1) and brightness of each star; the same sky every time.
    val stars = remember {
        val random = Random(7)
        FloatArray(150 * 3) { random.nextFloat() }
    }
    val graticule = remember { graticuleLines() }
    // Speed of the globe after a flick, in pixels per second.
    var fling by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(fling) {
        if (fling == Offset.Zero) return@LaunchedEffect
        var speed = fling
        var last = withFrameNanos { it }
        while (speed.getDistance() > 30f) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1e9f).coerceIn(0f, 0.05f)
            last = now
            camera.value = camera.value.turned(speed * dt, screenSize)
            speed *= exp(-3.2f * dt)
        }
    }

    Box(modifier.fillMaxSize()) {
        Canvas(
            Modifier
                .fillMaxSize()
                .clipToBounds()
                .onSizeChanged { screenSize = it }
                // Stops a flick as soon as the globe is touched, and starts one when a drag ends quickly.
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        fling = Offset.Zero
                        val tracker = VelocityTracker()
                        tracker.addPosition(down.uptimeMillis, down.position)
                        var pinched = false
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.changes.count { it.pressed } > 1) pinched = true
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            tracker.addPosition(change.uptimeMillis, change.position)
                            if (!change.pressed) break
                        }
                        val velocity = tracker.calculateVelocity()
                        val speed = Offset(velocity.x, velocity.y)
                        if (!pinched && speed.getDistance() > 300f) fling = speed
                    }
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val c = camera.value
                        val z = (c.zoom * zoom).coerceIn(0.8f, 6f)
                        camera.value = c.copy(zoom = z, spin = false).turned(pan, size)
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
            val time = clock.floatValue
            val view = Projection(camera.value, size.width, size.height)
            val centre = Offset(view.cx, view.cy)
            val r = view.radius

            // Stars drift a little as the globe turns.
            val drift = camera.value.lon / 720f
            for (s in stars.indices step 3) {
                val x = (stars[s] - drift).mod(1f) * size.width
                val twinkle = 0.75f + 0.25f * sin(time * 1.6f + s)
                drawCircle(
                    Color.White.copy(alpha = (0.1f + 0.5f * stars[s + 2]) * twinkle),
                    radius = (0.5f + stars[s + 2]) * 0.8.dp.toPx(), center = Offset(x, stars[s + 1] * size.height)
                )
            }
            // Atmosphere, then the ocean sphere lit from the upper left.
            drawCircle(
                Brush.radialGradient(
                    0.74f to Color.Transparent, 0.8f to accent.copy(alpha = 0.55f), 0.87f to accent.copy(alpha = 0.16f),
                    1f to Color.Transparent, center = centre, radius = r * 1.25f
                ),
                radius = r * 1.25f, center = centre
            )
            drawCircle(
                Brush.radialGradient(
                    listOf(Color(0xFF1E5C86), Color(0xFF0C2942), Color(0xFF040B14)),
                    center = centre + Offset(-r * 0.35f, -r * 0.4f), radius = r * 1.7f
                ),
                radius = r, center = centre
            )

            val globe = data ?: return@Canvas
            drawPoints(
                globeSegments(view, graticule, size), PointMode.Lines,
                Color(0xFF6FC8FF).copy(alpha = 0.13f), 0.6.dp.toPx()
            )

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
            val dot = (r * 0.011f).coerceIn(1.5f, 7.dp.toPx())
            bands.forEachIndexed { b, points ->
                drawPoints(points, PointMode.Points, Color(0xFF52E0B0).copy(alpha = 0.22f + 0.22f * b), dot, StrokeCap.Round)
            }
            // Coastlines: a soft glow with a crisp line over it.
            val coast = globeSegments(view, globe.coast, size)
            drawPoints(coast, PointMode.Lines, Color(0xFF4DF0D0).copy(alpha = 0.18f), 4.dp.toPx())
            drawPoints(coast, PointMode.Lines, Color(0xFFB8FFEA).copy(alpha = 0.85f), 1.dp.toPx(), StrokeCap.Round)

            // Shade towards the edge, a highlight where the light falls, and a bright rim.
            drawCircle(
                Brush.radialGradient(
                    0.55f to Color.Transparent, 1f to Color(0xFF01040A).copy(alpha = 0.7f),
                    center = centre + Offset(-r * 0.12f, -r * 0.14f), radius = r * 1.18f
                ),
                radius = r, center = centre
            )
            val light = centre + Offset(-r * 0.42f, -r * 0.48f)
            drawCircle(
                Brush.radialGradient(listOf(Color.White.copy(alpha = 0.13f), Color.Transparent), center = light, radius = r * 0.7f),
                radius = r * 0.7f, center = light
            )
            drawCircle(accent.copy(alpha = 0.75f), radius = r, center = centre, style = Stroke(1.2.dp.toPx()))

            // Beacons and as many names as fit without covering each other.
            val used = ArrayList<Rect>()
            val v = FloatArray(3)
            var index = 0
            for (place in globe.places) {
                index++
                // Indian states appear once India is big enough to tell them apart.
                if (place.state.isNotBlank() && place.state != "Tamil Nadu" && camera.value.zoom < 2.2f) continue
                toVector(place.lat, place.lon, v, 0)
                view.project(v[0], v[1], v[2]) { sx, sy, depth ->
                    if (depth > 0.15f && sx >= 0f && sx <= size.width && sy >= 0f && sy <= size.height) {
                        val at = Offset(sx, sy)
                        val home = place.state == "Tamil Nadu"
                        val color = if (home) Color(0xFFFFC23C) else Color.White
                        // A ring that spreads out like a radio signal.
                        val wave = (time * 0.55f + index * 0.137f) % 1f
                        drawCircle(
                            color.copy(alpha = (1f - wave) * 0.55f * depth),
                            radius = (3f + wave * if (home) 18f else 10f).dp.toPx(), center = at, style = Stroke(1.dp.toPx())
                        )
                        drawCircle(color.copy(alpha = 0.25f * depth), radius = 6.dp.toPx(), center = at)
                        drawCircle(color.copy(alpha = depth.coerceAtLeast(0.4f)), radius = 2.8.dp.toPx(), center = at)
                        if (depth > 0.45f) {
                            val text = measurer.measure(place.name, labelStyle)
                            val box = Rect(
                                Offset(sx - text.size.width / 2f, sy + 8.dp.toPx()),
                                Size(text.size.width.toFloat(), text.size.height.toFloat())
                            ).inflate(3.dp.toPx())
                            if (used.none { it.overlaps(box) }) {
                                used.add(box)
                                drawRoundRect(
                                    Color(0xFF04101C).copy(alpha = 0.62f * depth), box.topLeft, box.size,
                                    CornerRadius(box.height / 2f)
                                )
                                drawText(text, color = color, topLeft = box.topLeft + Offset(3.dp.toPx(), 3.dp.toPx()), alpha = depth)
                            }
                        }
                    }
                }
            }
        }
        // The shortcuts float over the globe.
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                shortcuts.forEach { (label, action) ->
                    val shape = RoundedCornerShape(50)
                    Box(
                        Modifier.clip(shape).background(Color(0xCC06121F)).background(accent.copy(alpha = 0.18f))
                            .border(1.dp, accent.copy(alpha = 0.5f), shape)
                            .clickable(onClick = action).padding(horizontal = 14.dp, vertical = 8.dp)
                    ) { Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                }
            }
            Text("Drag to turn  ·  Pinch to zoom  ·  Tap a place", color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp)
        }
    }
}

/** The camera after the globe is dragged by [pan] pixels on a screen of [size]. */
private fun GlobeCamera.turned(pan: Offset, size: IntSize): GlobeCamera {
    val side = min(size.width, size.height)
    if (side <= 0) return this
    val degrees = 1f / (side * 0.44f * zoom) / RAD
    return copy(lat = (lat + pan.y * degrees).coerceIn(-80f, 80f), lon = lon - pan.x * degrees, spin = false)
}

/** Lines of latitude and longitude every 30 degrees, as unit vectors. */
private fun graticuleLines(): List<FloatArray> {
    fun line(count: Int, at: (Int) -> Pair<Float, Float>) = FloatArray(count * 3).also { out ->
        for (i in 0 until count) {
            val (lat, lon) = at(i)
            toVector(lat, lon, out, i * 3)
        }
    }
    val parallels = (-60..60 step 30).map { lat -> line(91) { lat.toFloat() to it * 4f - 180f } }
    val meridians = (-180 until 180 step 30).map { lon -> line(41) { it * 4f - 80f to lon.toFloat() } }
    return parallels + meridians
}

/** The parts of [lines] on the near side of the globe and on screen, as pairs of end points. */
private fun globeSegments(view: Projection, lines: List<FloatArray>, size: Size): List<Offset> {
    val segments = ArrayList<Offset>()
    for (line in lines) {
        var previous = Offset.Unspecified
        var i = 0
        while (i < line.size) {
            view.project(line[i], line[i + 1], line[i + 2]) { sx, sy, depth ->
                val point = if (depth > 0.02f) Offset(sx, sy) else Offset.Unspecified
                if (previous != Offset.Unspecified && point != Offset.Unspecified &&
                    maxOf(previous.x, sx) >= 0f && minOf(previous.x, sx) <= size.width &&
                    maxOf(previous.y, sy) >= 0f && minOf(previous.y, sy) <= size.height
                ) {
                    segments.add(previous)
                    segments.add(point)
                }
                previous = point
            }
            i += 3
        }
    }
    return segments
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

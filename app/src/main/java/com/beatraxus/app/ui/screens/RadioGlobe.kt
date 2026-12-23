package com.beatraxus.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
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
import kotlin.math.sqrt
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

private const val MIN_ZOOM = 0.8f
private const val MAX_ZOOM = 8f

/** Where the light on the globe comes from (unit vector: left, up, towards the viewer). */
private const val LIGHT_X = -0.48f
private const val LIGHT_Y = 0.52f
private const val LIGHT_Z = 0.706f

/** Land colours from the night side to where the light falls, in small steps so no bands show. */
private val LandShades: List<Color> = listOf(
    Color(0xFF12564F), Color(0xFF177064), Color(0xFF1F9178),
    Color(0xFF30B08A), Color(0xFF52D09C), Color(0xFF96EDB8)
).let { keys ->
    List(20) { i ->
        val at = i / 19f * (keys.size - 1)
        val from = at.toInt().coerceAtMost(keys.size - 2)
        lerp(keys[from], keys[from + 1], at - from)
    }
}

/** Point and line coordinates, reused every frame so turning and zooming do not allocate. */
private class PointBuffer(capacity: Int) {
    val values = FloatArray(capacity)
    var size = 0
    fun add(a: Float, b: Float) {
        values[size++] = a
        values[size++] = b
    }
}

private fun DrawScope.drawDots(points: PointBuffer, paint: android.graphics.Paint, color: Color, width: Float) {
    paint.color = color.toArgb()
    paint.strokeWidth = width
    drawIntoCanvas { it.nativeCanvas.drawPoints(points.values, 0, points.size, paint) }
}

private fun DrawScope.drawSegments(lines: PointBuffer, paint: android.graphics.Paint, color: Color, width: Float) {
    paint.color = color.toArgb()
    paint.strokeWidth = width
    drawIntoCanvas { it.nativeCanvas.drawLines(lines.values, 0, lines.size, paint) }
}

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
    // Turns slowly until the first touch. Derived, so moving the camera redraws the canvas without recomposing.
    val spinning by remember(camera) { derivedStateOf { camera.value.spin } }
    LaunchedEffect(spinning) {
        var last = 0L
        while (camera.value.spin) {
            withFrameNanos { now ->
                val c = camera.value
                if (last != 0L && c.spin) camera.value = c.copy(lon = c.lon + (now - last) / 1e9f * 3f)
                last = now
            }
        }
    }
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(fontFamily = appFontFamily, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    // Place names are measured once, not on every frame.
    val labels = remember(data, labelStyle) {
        data?.places.orEmpty().associateWith { measurer.measure(it.name, labelStyle) }
    }
    // Seconds since the globe opened: drives the station beacons, the satellite and the twinkling stars.
    val clock = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { clock.floatValue = (it - start) / 1e9f }
    }
    // x, y (0..1) and brightness of each star; the same sky every time.
    val stars = remember {
        val random = Random(7)
        FloatArray(190 * 3) { random.nextFloat() }
    }
    val graticule = remember { graticuleLines() }
    val landPoints = remember(data) { List(LandShades.size) { PointBuffer((data?.dots?.size ?: 0) / 3 * 2) } }
    val coastLines = remember(data) { PointBuffer((data?.coast?.sumOf { it.size / 3 } ?: 0) * 4) }
    val gridLines = remember(graticule) { PointBuffer(graticule.sumOf { it.size / 3 } * 4) }
    val paint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
            strokeCap = android.graphics.Paint.Cap.ROUND
        }
    }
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
    val currentOnPlace by rememberUpdatedState(onPlace)

    Box(modifier.fillMaxSize()) {
        Canvas(
            Modifier
                .fillMaxSize()
                .clipToBounds()
                .onSizeChanged { screenSize = it }
                // One handler for drag, pinch, flick and tap, so that none of them can cancel another. Every movement
                // is consumed, which keeps scrollable parents from taking the fingers half way through a pinch.
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        fling = Offset.Zero
                        camera.value = camera.value.copy(spin = false)
                        val tracker = VelocityTracker()
                        tracker.addPosition(down.uptimeMillis, down.position)
                        var travel = Offset.Zero
                        var moved = false
                        var pinched = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val fingers = event.changes.count { it.pressed }
                            if (fingers > 1) pinched = true
                            if (!pinched) {
                                event.changes.firstOrNull { it.id == down.id }
                                    ?.let { tracker.addPosition(it.uptimeMillis, it.position) }
                            }
                            if (fingers == 0) break
                            // Both only count fingers that were already down, so adding or lifting one does not jump.
                            var pan = event.calculatePan()
                            val zoom = event.calculateZoom()
                            travel += pan
                            if (!moved && (pinched || travel.getDistance() > viewConfiguration.touchSlop)) {
                                moved = true
                                if (!pinched) pan = travel
                            }
                            if (moved) {
                                camera.value = camera.value.moved(pan, zoom, event.calculateCentroid(), size)
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                        if (!moved && !pinched) {
                            data?.let { globe ->
                                nearestPlace(globe.places, camera.value, size, down.position, 30.dp.toPx())
                                    ?.let(currentOnPlace)
                            }
                        } else if (!pinched) {
                            val velocity = tracker.calculateVelocity()
                            val speed = Offset(velocity.x, velocity.y)
                            if (speed.getDistance() > 300f) fling = speed
                        }
                    }
                }
        ) {
            val time = clock.floatValue
            val view = Projection(camera.value, size.width, size.height)
            val centre = Offset(view.cx, view.cy)
            val r = view.radius

            // Deep space with two faint clouds of colour.
            drawRect(Brush.verticalGradient(listOf(Color(0xFF02040C), Color(0xFF061126), Color(0xFF02040C))))
            listOf(
                Triple(Offset(size.width * 0.1f, size.height * 0.2f), accent, 0.16f),
                Triple(Offset(size.width * 0.95f, size.height * 0.72f), Color(0xFF7A4DFF), 0.14f)
            ).forEach { (at, color, alpha) ->
                val reach = size.width * 0.85f
                drawCircle(
                    Brush.radialGradient(listOf(color.copy(alpha = alpha), Color.Transparent), center = at, radius = reach),
                    radius = reach, center = at
                )
            }
            // Stars drift a little as the globe turns; the brightest ones glint.
            val drift = camera.value.lon / 720f
            for (s in stars.indices step 3) {
                val x = (stars[s] - drift).mod(1f) * size.width
                val at = Offset(x, stars[s + 1] * size.height)
                val twinkle = 0.75f + 0.25f * sin(time * 1.6f + s)
                val bright = stars[s + 2]
                drawCircle(
                    Color.White.copy(alpha = (0.1f + 0.55f * bright) * twinkle),
                    radius = (0.4f + bright * 0.8f) * 0.9.dp.toPx(), center = at
                )
                if (bright > 0.95f) {
                    val arm = 5.dp.toPx() * twinkle
                    val glint = Color(0xFFBFE4FF).copy(alpha = 0.45f * twinkle)
                    drawLine(glint, at - Offset(arm, 0f), at + Offset(arm, 0f), 0.7.dp.toPx())
                    drawLine(glint, at - Offset(0f, arm), at + Offset(0f, arm), 0.7.dp.toPx())
                }
            }
            // The orbit fades out when zooming in, so it never crosses a place being looked at.
            val orbit = ((1.9f - camera.value.zoom) / 0.5f).coerceIn(0f, 1f)
            if (orbit > 0f) drawOrbit(centre, r, accent, time, orbit, front = false)
            // Atmosphere: a wide soft halo and a tight bright one.
            drawCircle(
                Brush.radialGradient(
                    0.66f to accent.copy(alpha = 0.32f), 0.8f to accent.copy(alpha = 0.09f), 1f to Color.Transparent,
                    center = centre, radius = r * 1.5f
                ),
                radius = r * 1.5f, center = centre
            )
            drawCircle(
                Brush.radialGradient(
                    0.86f to Color(0xFF6FD6FF).copy(alpha = 0.75f), 0.9f to Color(0xFF3B9BFF).copy(alpha = 0.28f),
                    1f to Color.Transparent, center = centre, radius = r * 1.14f
                ),
                radius = r * 1.14f, center = centre
            )
            // The ocean sphere, lit from the upper left.
            drawCircle(
                Brush.radialGradient(
                    0f to Color(0xFF2C86C4), 0.3f to Color(0xFF155A8C), 0.62f to Color(0xFF09294A), 1f to Color(0xFF020914),
                    center = centre + Offset(-r * 0.38f, -r * 0.42f), radius = r * 1.75f
                ),
                radius = r, center = centre
            )

            val globe = data ?: return@Canvas
            projectLines(view, graticule, size, gridLines)
            drawSegments(gridLines, paint, Color(0xFF8FD6FF).copy(alpha = 0.12f), 0.6.dp.toPx())

            // Land dots, shaded by how directly each one faces the light.
            landPoints.forEach { it.size = 0 }
            val dot = (r * 0.0175f).coerceIn(1.5f, 15.dp.toPx())
            val dots = globe.dots
            var i = 0
            while (i < dots.size) {
                view.project(dots[i], dots[i + 1], dots[i + 2]) { sx, sy, depth ->
                    if (depth > 0.02f && sx >= -dot && sx <= size.width + dot && sy >= -dot && sy <= size.height + dot) {
                        val light = LIGHT_X * (sx - view.cx) / r + LIGHT_Y * (view.cy - sy) / r + LIGHT_Z * depth
                        val shade = (light.coerceIn(0f, 0.999f) * LandShades.size).toInt()
                        landPoints[shade].add(sx, sy)
                    }
                }
                i += 3
            }
            // A shadow just below and to the right lifts the land off the water.
            val lift = (r * 0.006f).coerceIn(1f, 5.dp.toPx())
            drawIntoCanvas { it.nativeCanvas.save(); it.nativeCanvas.translate(lift, lift) }
            landPoints.forEach { drawDots(it, paint, Color.Black.copy(alpha = 0.38f), dot) }
            drawIntoCanvas { it.nativeCanvas.restore() }
            landPoints.forEachIndexed { shade, points -> drawDots(points, paint, LandShades[shade], dot) }

            // Coastlines: a soft glow with a crisp line over it.
            projectLines(view, globe.coast, size, coastLines)
            drawSegments(coastLines, paint, Color(0xFF5CF2E0).copy(alpha = 0.16f), 4.dp.toPx())
            drawSegments(coastLines, paint, Color(0xFFD2FFF2).copy(alpha = 0.72f), 0.9.dp.toPx())

            // Night towards the lower right, blue air along the limb, a glint of sun and a bright rim.
            drawCircle(
                Brush.radialGradient(
                    0.45f to Color.Transparent, 0.8f to Color(0xFF01040C).copy(alpha = 0.38f),
                    1f to Color(0xFF01040C).copy(alpha = 0.82f),
                    center = centre + Offset(-r * 0.2f, -r * 0.23f), radius = r * 1.32f
                ),
                radius = r, center = centre
            )
            drawCircle(
                Brush.radialGradient(
                    0.78f to Color.Transparent, 0.95f to Color(0xFF4FC3FF).copy(alpha = 0.2f),
                    1f to Color(0xFFBDEBFF).copy(alpha = 0.55f), center = centre, radius = r
                ),
                radius = r, center = centre
            )
            val light = centre + Offset(-r * 0.42f, -r * 0.48f)
            drawCircle(
                Brush.radialGradient(
                    0f to Color.White.copy(alpha = 0.24f), 0.35f to Color.White.copy(alpha = 0.08f),
                    1f to Color.Transparent, center = light, radius = r * 0.55f
                ),
                radius = r * 0.55f, center = light
            )
            drawCircle(accent.copy(alpha = 0.6f), radius = r, center = centre, style = Stroke(1.dp.toPx()))
            if (orbit > 0f) drawOrbit(centre, r, accent, time, orbit, front = true)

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
                        drawCircle(color.copy(alpha = depth.coerceAtLeast(0.4f)), radius = 3.dp.toPx(), center = at)
                        drawCircle(Color.White.copy(alpha = depth), radius = 1.2.dp.toPx(), center = at)
                        if (depth > 0.45f) {
                            val text = labels[place] ?: return@project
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
                                drawRoundRect(
                                    color.copy(alpha = 0.4f * depth), box.topLeft, box.size,
                                    CornerRadius(box.height / 2f), style = Stroke(0.8.dp.toPx())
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

/** Writes into [out] the parts of [lines] on the near side of the globe and on screen, four numbers per piece. */
private fun projectLines(view: Projection, lines: List<FloatArray>, size: Size, out: PointBuffer) {
    out.size = 0
    for (line in lines) {
        var drawing = false
        var px = 0f
        var py = 0f
        var i = 0
        while (i < line.size) {
            view.project(line[i], line[i + 1], line[i + 2]) { sx, sy, depth ->
                val near = depth > 0.02f
                if (drawing && near &&
                    maxOf(px, sx) >= 0f && minOf(px, sx) <= size.width &&
                    maxOf(py, sy) >= 0f && minOf(py, sy) <= size.height
                ) {
                    out.add(px, py)
                    out.add(sx, sy)
                }
                drawing = near
                px = sx
                py = sy
            }
            i += 3
        }
    }
}

/** A tilted ring with a satellite on it. Its far half is drawn before the globe and its near half after. */
private fun DrawScope.drawOrbit(centre: Offset, r: Float, accent: Color, time: Float, alpha: Float, front: Boolean) {
    val wide = r * 1.34f
    val high = r * 0.36f
    val tilt = -18f * RAD
    fun at(angle: Float): Offset {
        val x = cos(angle) * wide
        val y = sin(angle) * high
        return centre + Offset(x * cos(tilt) - y * sin(tilt), x * sin(tilt) + y * cos(tilt))
    }
    // Angles 0..PI are the near half (lower on screen).
    val start = if (front) 0f else PI.toFloat()
    val steps = 48
    var from = at(start)
    for (k in 1..steps) {
        val to = at(start + k * PI.toFloat() / steps)
        drawLine(accent.copy(alpha = (if (front) 0.4f else 0.18f) * alpha), from, to, 1.dp.toPx())
        from = to
    }
    val angle = (time * 0.35f) % (2f * PI.toFloat())
    if ((angle < PI) == front) {
        val satellite = at(angle)
        drawCircle(accent.copy(alpha = 0.35f * alpha), radius = 8.dp.toPx(), center = satellite)
        drawCircle(Color.White.copy(alpha = alpha), radius = 2.6.dp.toPx(), center = satellite)
    }
}

/** The camera after fingers move by [pan] and spread by [zoom] around [centroid]. */
private fun GlobeCamera.moved(pan: Offset, zoom: Float, centroid: Offset, size: IntSize): GlobeCamera {
    val next = (this.zoom * zoom).coerceIn(MIN_ZOOM, MAX_ZOOM)
    var shift = pan
    if (next != this.zoom && centroid != Offset.Unspecified) {
        // Turn a little as well, so that what is between the fingers stays there.
        val w = size.width.toFloat()
        val h = size.height.toFloat()
        var fromCentre = centroid - Offset(w / 2f, h * CENTRE_Y)
        val radius = min(w, h) * 0.44f * this.zoom
        val distance = sqrt(fromCentre.x * fromCentre.x + fromCentre.y * fromCentre.y)
        if (distance > radius) fromCentre *= radius / distance
        shift += fromCentre * (1f - next / this.zoom)
    }
    return copy(zoom = next, spin = false).turned(shift, size)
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

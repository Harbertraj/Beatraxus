package com.beatraxus.app.engine

import kotlin.math.floor

/**
 * Measured head-related impulse responses, read from an OpenAL Soft "MinPHR03" (.mhr) file.
 *
 * The file holds minimum-phase impulse responses of the LEFT ear only, on a grid of elevations (evenly spread from
 * -90 to +90 degrees) with a different number of azimuths per elevation, plus the arrival delay of every response
 * (6.2 fixed point, in samples of the file's rate). The right ear of a source at azimuth A is the left ear of a source
 * at -A. Azimuth grows clockwise seen from above: 90 is the listener's right, 270 (= -90) the left.
 *
 * Pure Kotlin, no Android dependencies. Parsing allocates; [leftEar] does not.
 */
internal class HrtfDataset private constructor(
    /** Sample rate the responses were measured / stored at. */
    val sampleRate: Int,
    /** Taps per response. */
    val irSize: Int,
    private val azCount: IntArray,
    private val evStart: IntArray,
    private val taps: FloatArray,
    private val delays: FloatArray
) {

    val elevations: Int get() = azCount.size

    /**
     * Writes the left-ear response for a source at [elevationDeg] / [azimuthDeg] (clockwise positive, 0 = straight ahead)
     * into [out] (at least [irSize] values) and returns its arrival delay in samples of [sampleRate]. The four nearest
     * measurements are blended bilinearly: the shapes by weight, the delays by weight too.
     */
    fun leftEar(elevationDeg: Float, azimuthDeg: Float, out: FloatArray): Float {
        out.fill(0f, 0, irSize)
        val evPos = ((elevationDeg.coerceIn(-90f, 90f) + 90f) / 180f) * (elevations - 1)
        val ev0 = floor(evPos).toInt().coerceIn(0, elevations - 1)
        val ev1 = (ev0 + 1).coerceAtMost(elevations - 1)
        val evFrac = evPos - ev0
        var delay = 0f
        delay += accumulate(ev0, azimuthDeg, 1f - evFrac, out)
        if (evFrac > 0f && ev1 != ev0) delay += accumulate(ev1, azimuthDeg, evFrac, out)
        return delay
    }

    private fun accumulate(ev: Int, azimuthDeg: Float, weight: Float, out: FloatArray): Float {
        if (weight <= 0f) return 0f
        val n = azCount[ev]
        var a = azimuthDeg % 360f
        if (a < 0f) a += 360f
        val pos = a / 360f * n
        val i0 = floor(pos).toInt() % n
        val i1 = (i0 + 1) % n
        val frac = pos - floor(pos)
        val w0 = weight * (1f - frac)
        val w1 = weight * frac
        var delay = 0f
        if (w0 > 0f) delay += blend(evStart[ev] + i0, w0, out)
        if (w1 > 0f) delay += blend(evStart[ev] + i1, w1, out)
        return delay
    }

    private fun blend(index: Int, w: Float, out: FloatArray): Float {
        val base = index * irSize
        for (k in 0 until irSize) out[k] += w * taps[base + k]
        return w * delays[index]
    }

    companion object {
        private const val MAGIC = "MinPHR03"

        /** Set once at start-up from the app's assets. Null until then (the binauralizer falls back to its head model). */
        @Volatile var shared: HrtfDataset? = null

        /** Parses a MinPHR03 file; null when it is not one (or is cut short / has values this reader does not handle). */
        fun parse(bytes: ByteArray): HrtfDataset? {
            try {
                if (bytes.size < 37 || String(bytes, 0, 8, Charsets.US_ASCII) != MAGIC) return null
                var p = 8
                fun u8(): Int = bytes[p++].toInt() and 0xFF
                fun u16(): Int = u8() or (u8() shl 8)
                val rate = u16() or (u16() shl 16)
                val channelType = u8()
                val irSize = u8()
                val fields = u8()
                // Only the single-distance, left-ear-only layout of the bundled file is read.
                if (channelType != 0 || fields != 1 || irSize !in 8..256 || rate !in 8_000..384_000) return null
                u16() // field distance (mm)
                val evCount = u8()
                if (evCount < 2) return null
                val az = IntArray(evCount)
                val start = IntArray(evCount)
                var total = 0
                for (e in 0 until evCount) {
                    az[e] = u8()
                    if (az[e] < 1) return null
                    start[e] = total
                    total += az[e]
                }
                val need = p + total * irSize * 3 + total
                if (bytes.size < need) return null
                val taps = FloatArray(total * irSize)
                for (i in taps.indices) {
                    var v = (bytes[p].toInt() and 0xFF) or ((bytes[p + 1].toInt() and 0xFF) shl 8) or
                        ((bytes[p + 2].toInt() and 0xFF) shl 16)
                    if (v and 0x800000 != 0) v -= 0x1000000
                    taps[i] = v / 8_388_608f
                    p += 3
                }
                val delays = FloatArray(total)
                for (i in 0 until total) delays[i] = u8() / 4f // 6.2 fixed point
                return HrtfDataset(rate, irSize, az, start, taps, delays)
            } catch (_: Exception) {
                return null
            }
        }
    }
}

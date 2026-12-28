package com.beatraxus.app.engine

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Places the virtual 5.1 / 7.1 speakers around a listener on headphones.
 *
 * Each speaker reaches both ears the way it would reach a real head: the far ear hears it later (interaural time
 * difference, Woodworth's formula) and duller (head shadow), and speakers behind the listener lose some treble at
 * both ears (the outer ear shades them). Early wall reflections are added from the sides and back, which is what
 * moves the sound out of the head.
 *
 * Kept clean on purpose: the centre speaker goes to both ears untouched and the near ear hears the front pair
 * unfiltered, so voices and instruments have the tone of the recording. A spherical-head model is used instead of a
 * measured HRTF for the same reason. Pure Kotlin, allocation-free in [render].
 */
internal class BinauralRoom(private val sr: Double) {

    /** 0..1, how much of the room (early reflections) is heard. */
    var room = 0f

    /** Stereo result of the last [render] call. */
    var left = 0f
        private set
    var right = 0f
        private set

    // Front pair (30 degrees): only the far ear is processed.
    private val frontFar = Array(2) { FarEar(sr, FRONT_ITD_SECONDS, 1_600.0, -9.0, 0.32f, 200.0) }
    // Sides (100 degrees).
    private val sideNear = Array(2) { Biquad.highShelf(sr, 3_000.0, 2.5) }
    private val sideFar = Array(2) { FarEar(sr, SIDE_ITD_SECONDS, 1_500.0, -15.0, 0.62f, 0.0) }
    // Back (145 degrees).
    private val backNear = Array(2) { Biquad.highShelf(sr, 4_500.0, -7.0) }
    private val backNotch = Array(2) { Biquad.peaking(sr, 8_500.0, 2.0, -6.0) }
    private val backFar = Array(2) { FarEar(sr, BACK_ITD_SECONDS, 1_400.0, -13.0, 0.62f, 0.0) }

    // Early reflections.
    private val ringLen = (sr * 0.05).toInt() + 4
    private val ringL = FloatArray(ringLen)
    private val ringR = FloatArray(ringLen)
    private var wp = 0
    private val tapDelay = IntArray(TAPS) { (TAP_MS[it] * sr / 1000.0).toInt().coerceIn(1, ringLen - 1) }
    private val highPassCoef = (1.0 - exp(-2.0 * PI * 250.0 / sr)).toFloat()
    private val lowPassCoef = (1.0 - exp(-2.0 * PI * 5_500.0 / sr)).toFloat()
    private var lowL = 0f
    private var lowR = 0f
    private var softL = 0f
    private var softR = 0f
    private val tap = FloatArray(TAPS)

    // Short diffuse tail (a small room, about 0.3 s): four delay lines with a Hadamard feedback matrix.
    private val lines = Array(4) { FloatArray((TAIL_MS[it] * sr / 1000.0).toInt().coerceAtLeast(1)) }
    private val linePos = IntArray(4)
    private val lineGain = FloatArray(4) { 10.0.pow(-3.0 * (TAIL_MS[it] / 1000.0) / TAIL_SECONDS).toFloat() }

    /**
     * One multichannel frame starting at [frame] [base]: FL FR FC LFE then SL SR (6 channels) or BL BR SL SR (8).
     * The LFE slot is not rendered here.
     */
    fun render(frame: FloatArray, base: Int, sevenOne: Boolean) {
        val fl = frame[base]
        val fr = frame[base + 1]
        val c = frame[base + 2] * MINUS_3_DB

        // --- walls: a short, soft copy of the front stage, coming back from the sides and behind ---
        var sendL = fl + CENTRE_SEND * c
        var sendR = fr + CENTRE_SEND * c
        lowL += highPassCoef * (sendL - lowL)
        lowR += highPassCoef * (sendR - lowR)
        sendL -= lowL
        sendR -= lowR
        softL += lowPassCoef * (sendL - softL)
        softR += lowPassCoef * (sendR - softR)
        ringL[wp] = softL
        ringR[wp] = softR
        for (i in 0 until TAPS) {
            var at = wp - tapDelay[i]
            if (at < 0) at += ringLen
            // Alternates the source so each wall hears mostly its own speaker and a bit of the other.
            tap[i] = (if (TAP_SOURCE[i] == 0) ringL[at] else ringR[at]) * TAP_GAIN[i] * room
        }
        wp = if (wp + 1 == ringLen) 0 else wp + 1

        val d0 = lines[0][linePos[0]] * lineGain[0]
        val d1 = lines[1][linePos[1]] * lineGain[1]
        val d2 = lines[2][linePos[2]] * lineGain[2]
        val d3 = lines[3][linePos[3]] * lineGain[3]
        feed(0, softL + 0.5f * (d0 + d1 + d2 + d3))
        feed(1, softR + 0.5f * (d0 - d1 + d2 - d3))
        feed(2, softL + 0.5f * (d0 + d1 - d2 - d3))
        feed(3, softR + 0.5f * (d0 - d1 - d2 + d3))
        val tail = TAIL_LEVEL * room

        val surroundSlot = if (sevenOne) 6 else 4
        val sl = frame[base + surroundSlot] + tap[0] + tap[3] + tail * d0
        val sr2 = frame[base + surroundSlot + 1] + tap[1] + tap[2] + tail * d1
        val bl = (if (sevenOne) frame[base + 4] else 0f) + tap[4] + tail * d2
        val br = (if (sevenOne) frame[base + 5] else 0f) + tap[5] + tail * d3

        var l = fl + c
        var r = fr + c
        r += frontFar[0].process(fl)
        l += frontFar[1].process(fr)

        l += sideNear[0].process(sl) * MINUS_3_DB
        r += sideFar[0].process(sl) * MINUS_3_DB
        r += sideNear[1].process(sr2) * MINUS_3_DB
        l += sideFar[1].process(sr2) * MINUS_3_DB

        l += backNotch[0].process(backNear[0].process(bl)) * MINUS_3_DB
        r += backFar[0].process(bl) * MINUS_3_DB
        r += backNotch[1].process(backNear[1].process(br)) * MINUS_3_DB
        l += backFar[1].process(br) * MINUS_3_DB

        left = l
        right = r
    }

    private fun feed(line: Int, v: Float) {
        val buffer = lines[line]
        buffer[linePos[line]] = if (abs(v) < 1e-18f) 0f else v
        linePos[line] = if (linePos[line] + 1 == buffer.size) 0 else linePos[line] + 1
    }

    fun reset() {
        lines.forEach { it.fill(0f) }
        linePos.fill(0)
        frontFar.forEach { it.reset() }
        sideNear.forEach { it.reset() }
        sideFar.forEach { it.reset() }
        backNear.forEach { it.reset() }
        backNotch.forEach { it.reset() }
        backFar.forEach { it.reset() }
        ringL.fill(0f); ringR.fill(0f)
        lowL = 0f; lowR = 0f; softL = 0f; softR = 0f
        wp = 0
    }

    private companion object {
        const val MINUS_3_DB = 0.70710677f
        const val CENTRE_SEND = 0.5f
        val TAIL_MS = doubleArrayOf(29.3, 37.1, 43.7, 53.9)
        const val TAIL_SECONDS = 0.3
        const val TAIL_LEVEL = 0.45f
        const val FRONT_ITD_SECONDS = 0.00026
        const val SIDE_ITD_SECONDS = 0.00061
        const val BACK_ITD_SECONDS = 0.00040
        const val TAPS = 6
        /** side L, side R, side R (cross), side L (cross), back L, back R. */
        val TAP_MS = doubleArrayOf(11.3, 13.7, 19.1, 23.3, 29.9, 34.7)
        val TAP_SOURCE = intArrayOf(0, 1, 0, 1, 0, 1)
        val TAP_GAIN = floatArrayOf(0.62f, 0.60f, 0.42f, 0.40f, 0.36f, 0.34f)
    }
}

/** The ear on the far side of the head: delayed (fractional sample), shadowed and quieter. */
private class FarEar(
    sr: Double,
    delaySeconds: Double,
    shadowHz: Double,
    shadowDb: Double,
    private val gain: Float,
    highPassHz: Double
) {
    private val delay = (delaySeconds * sr).toFloat()
    private val whole = delay.toInt()
    private val fraction = delay - whole
    private val ring = FloatArray(whole + 3)
    private var wp = 0
    private val shadow = Biquad.highShelf(sr, shadowHz, shadowDb)
    private val highPass = if (highPassHz > 0.0) (1.0 - exp(-2.0 * PI * highPassHz / sr)).toFloat() else 0f
    private var low = 0f

    fun process(x: Float): Float {
        var v = x
        if (highPass > 0f) {
            low += highPass * (x - low)
            v = x - low
        }
        ring[wp] = v
        var a = wp - whole
        if (a < 0) a += ring.size
        var b = a - 1
        if (b < 0) b += ring.size
        val delayed = ring[a] + (ring[b] - ring[a]) * fraction
        wp = if (wp + 1 == ring.size) 0 else wp + 1
        return shadow.process(delayed) * gain
    }

    fun reset() {
        ring.fill(0f)
        shadow.reset()
        low = 0f
        wp = 0
    }
}

/** RBJ biquad, double precision state. */
private class Biquad(
    private val b0: Double,
    private val b1: Double,
    private val b2: Double,
    private val a1: Double,
    private val a2: Double
) {
    private var x1 = 0.0
    private var x2 = 0.0
    private var y1 = 0.0
    private var y2 = 0.0

    fun process(v: Float): Float {
        val x = v.toDouble()
        var y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        if (abs(y) < 1e-25) y = 0.0 // keeps silent tails out of denormal range
        x2 = x1; x1 = x; y2 = y1; y1 = y
        return y.toFloat()
    }

    fun reset() {
        x1 = 0.0; x2 = 0.0; y1 = 0.0; y2 = 0.0
    }

    companion object {
        fun highShelf(sr: Double, hz: Double, db: Double): Biquad {
            val a = 10.0.pow(db / 40.0)
            val w = 2.0 * PI * hz.coerceAtMost(sr * 0.45) / sr
            val c = cos(w)
            val t = 2.0 * sqrt(a) * (sin(w) / 2.0 * sqrt(2.0))
            val a0 = (a + 1) - (a - 1) * c + t
            return Biquad(
                a * ((a + 1) + (a - 1) * c + t) / a0,
                -2 * a * ((a - 1) + (a + 1) * c) / a0,
                a * ((a + 1) + (a - 1) * c - t) / a0,
                2 * ((a - 1) - (a + 1) * c) / a0,
                ((a + 1) - (a - 1) * c - t) / a0
            )
        }

        fun peaking(sr: Double, hz: Double, q: Double, db: Double): Biquad {
            val a = 10.0.pow(db / 40.0)
            val w = 2.0 * PI * hz.coerceAtMost(sr * 0.45) / sr
            val alpha = sin(w) / (2.0 * q)
            val c = cos(w)
            val a0 = 1 + alpha / a
            return Biquad((1 + alpha * a) / a0, -2 * c / a0, (1 - alpha * a) / a0, -2 * c / a0, (1 - alpha / a) / a0)
        }
    }
}

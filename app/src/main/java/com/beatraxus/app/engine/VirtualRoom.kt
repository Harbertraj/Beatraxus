package com.beatraxus.app.engine

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow

/**
 * A small, pleasant listening room for headphone surround: a handful of early reflections that arrive from the sides
 * (this lateral energy is the main cue that moves a sound out of the head) and a short, dark, decorrelated tail
 * (4-line feedback delay network, Hadamard mixed, about 0.35 s to -60 dB).
 *
 * Input is one send per side (what the left / right half of the room hears); the output pair [wetL] / [wetR] is meant
 * to be added to the direct HRTF signal. Allocation-free after construction; one instance per sample rate.
 */
internal class VirtualRoom(sampleRate: Double) {

    private val sr = sampleRate.coerceAtLeast(8_000.0)

    @JvmField var wetL = 0f
    @JvmField var wetR = 0f

    private var amount = SurroundBinauralizer.DEFAULT_ROOM_AMOUNT
    private var amountSmoothed = amount
    private val smoothing: Float = (1.0 - exp(-1.0 / (0.03 * sr))).toFloat()

    // Sends ring (also read by the pre-delay of the tail).
    private val ringLen = (sr * 0.06).toInt() + 8
    private val ringL = FloatArray(ringLen)
    private val ringR = FloatArray(ringLen)
    private var wp = 0

    // Early reflections: [ms, gain, fromRight(0 / 1)] per ear.
    private val erDelayL = IntArray(ER_L.size) { (ER_L[it][0] * sr / 1000.0).toInt().coerceIn(1, ringLen - 1) }
    private val erGainL = FloatArray(ER_L.size) { ER_L[it][1].toFloat() }
    private val erRightL = BooleanArray(ER_L.size) { ER_L[it][2] > 0.5 }
    private val erDelayR = IntArray(ER_R.size) { (ER_R[it][0] * sr / 1000.0).toInt().coerceIn(1, ringLen - 1) }
    private val erGainR = FloatArray(ER_R.size) { ER_R[it][1].toFloat() }
    private val erRightR = BooleanArray(ER_R.size) { ER_R[it][2] > 0.5 }
    private val wallCoef: Float = (1.0 - exp(-2.0 * PI * WALL_LOWPASS_HZ / sr)).toFloat()
    private var wallL = 0f
    private var wallR = 0f
    private val preDelay = (PRE_DELAY_SECONDS * sr).toInt().coerceIn(1, ringLen - 1)

    // Tail.
    private val lineLen = IntArray(LINE_MS.size) { oddAround(LINE_MS[it] * sr / 1000.0) }
    private val lines = Array(LINE_MS.size) { FloatArray(lineLen[it]) }
    private val linePos = IntArray(LINE_MS.size)
    private val lineGain = FloatArray(LINE_MS.size) { 10.0.pow(-3.0 * (lineLen[it] / sr) / RT60_SECONDS).toFloat() }
    private val lineDamp = FloatArray(LINE_MS.size)
    private val dampCoef: Float = (1.0 - exp(-2.0 * PI * TAIL_LOWPASS_HZ / sr)).toFloat()

    fun setAmount(a: Float) {
        amount = a
    }

    fun reset() {
        ringL.fill(0f)
        ringR.fill(0f)
        for (l in lines) l.fill(0f)
        lineDamp.fill(0f)
        linePos.fill(0)
        wp = 0
        wallL = 0f
        wallR = 0f
        wetL = 0f
        wetR = 0f
        amountSmoothed = amount
    }

    fun process(sendL: Float, sendR: Float) {
        ringL[wp] = sendL
        ringR[wp] = sendR

        var erL = 0f
        for (i in erDelayL.indices) {
            var idx = wp - erDelayL[i]
            if (idx < 0) idx += ringLen
            erL += erGainL[i] * (if (erRightL[i]) ringR[idx] else ringL[idx])
        }
        var erR = 0f
        for (i in erDelayR.indices) {
            var idx = wp - erDelayR[i]
            if (idx < 0) idx += ringLen
            erR += erGainR[i] * (if (erRightR[i]) ringR[idx] else ringL[idx])
        }
        wallL += wallCoef * (erL - wallL)
        wallR += wallCoef * (erR - wallR)

        // Tail input: the sends after the pre-delay, left into lines 0 and 2, right into 1 and 3.
        var pi = wp - preDelay
        if (pi < 0) pi += ringLen
        val inL = ringL[pi] * TAIL_INPUT
        val inR = ringR[pi] * TAIL_INPUT

        val o0 = lines[0][linePos[0]]
        val o1 = lines[1][linePos[1]]
        val o2 = lines[2][linePos[2]]
        val o3 = lines[3][linePos[3]]
        lineDamp[0] += dampCoef * (o0 - lineDamp[0])
        lineDamp[1] += dampCoef * (o1 - lineDamp[1])
        lineDamp[2] += dampCoef * (o2 - lineDamp[2])
        lineDamp[3] += dampCoef * (o3 - lineDamp[3])
        val a = lineDamp[0] * lineGain[0]
        val b = lineDamp[1] * lineGain[1]
        val c = lineDamp[2] * lineGain[2]
        val d = lineDamp[3] * lineGain[3]
        // Hadamard feedback matrix (orthogonal: it keeps the energy, the line gains set the decay).
        write(0, 0.5f * (a + b + c + d) + inL)
        write(1, 0.5f * (a - b + c - d) + inR)
        write(2, 0.5f * (a + b - c - d) + inL)
        write(3, 0.5f * (a - b - c + d) + inR)

        val tailL = (lineDamp[0] - lineDamp[1] + lineDamp[2] - lineDamp[3]) * 0.5f
        val tailR = (lineDamp[0] + lineDamp[1] - lineDamp[2] - lineDamp[3]) * 0.5f

        amountSmoothed += smoothing * (amount - amountSmoothed)
        val g = amountSmoothed
        wetL = g * ROOM_GAIN * (wallL + TAIL_LEVEL * tailL)
        wetR = g * ROOM_GAIN * (wallR + TAIL_LEVEL * tailR)

        wp++
        if (wp == ringLen) wp = 0
    }

    private fun write(line: Int, v: Float) {
        val buf = lines[line]
        // Flush tiny values: a decaying recursive tail would otherwise end in denormals, which are slow on some CPUs.
        buf[linePos[line]] = if (abs(v) < 1e-20f) 0f else v
        var p = linePos[line] + 1
        if (p == buf.size) p = 0
        linePos[line] = p
    }

    private fun oddAround(samples: Double): Int {
        var n = samples.toInt().coerceAtLeast(16)
        if (n % 2 == 0) n++
        return n
    }

    companion object {
        // [ms, gain, 1 = comes from the right half of the room]. The left ear hears the left wall first, the right wall
        // later and fainter, and the other way round for the right ear: lateral reflections, no two taps alike.
        private val ER_L = arrayOf(
            doubleArrayOf(5.9, 0.15, 0.0), doubleArrayOf(11.3, 0.11, 1.0),
            doubleArrayOf(16.7, 0.08, 0.0), doubleArrayOf(23.1, 0.06, 1.0)
        )
        private val ER_R = arrayOf(
            doubleArrayOf(7.1, 0.15, 1.0), doubleArrayOf(12.9, 0.11, 0.0),
            doubleArrayOf(18.3, 0.08, 1.0), doubleArrayOf(25.3, 0.06, 0.0)
        )
        private const val WALL_LOWPASS_HZ = 5_500.0
        private const val PRE_DELAY_SECONDS = 0.012
        private val LINE_MS = doubleArrayOf(23.3, 29.9, 37.7, 43.1)
        private const val RT60_SECONDS = 0.35
        private const val TAIL_LOWPASS_HZ = 4_500.0
        private const val TAIL_INPUT = 0.5f
        private const val TAIL_LEVEL = 0.30f

        /** Whole room level at amount 1; at the default 0.5 the room sits about 16 dB under the direct sound. */
        private const val ROOM_GAIN = 2.6f
    }
}

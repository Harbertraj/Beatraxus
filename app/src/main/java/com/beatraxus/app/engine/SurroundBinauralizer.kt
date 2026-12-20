package com.beatraxus.app.engine

import com.beatraxus.app.model.discreteChannelTrimIndex
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Headphone surround: folds a 5.1 / 7.1 stream (the output of [SurroundUpmixer]) down to two ears so the speakers are
 * heard in their own directions on headphones, earbuds or any stereo output.
 *
 * With a measured [HrtfDataset] (the bundled "Default HRTF.mhr") every virtual speaker is convolved with the real
 * left / right ear responses of its direction, so the head shadow, the pinna and the torso shape the sound the way
 * they do for a real speaker. That is what lets the ear tell front from back and keeps the speakers outside the
 * head. A small virtual room (early reflections + a soft diffuse tail, see [VirtualRoom]) is added on top, because a
 * dry binaural signal is heard "in the head" on in-ear monitors.
 *
 * Without a dataset (not loaded yet / unreadable file) it falls back to a parametric head model, which is cheap,
 * allocation-free and the same on every device. Each virtual speaker then reaches both ears with
 *  - a level split that grows with how far to the side it stands (constant power, so a centred sound stays centred),
 *  - the interaural time difference of a head (Woodworth model, up to about 0.66 ms) on the far ear,
 *  - head shadow: the far ear loses high frequencies, the more so the further to the side the speaker is,
 *  - a pinna cue: speakers behind the listener lose some highs before they reach either ear.
 * The subwoofer feeds both ears equally.
 *
 * Input order is the Android channel mask order of [SurroundUpmixer]: 6 ch = FL FR FC LFE SL SR, 8 ch = FL FR FC LFE BL BR SL SR.
 * Pure Kotlin, no Android dependencies.
 */
internal class SurroundBinauralizer(
    sampleRate: Int,
    private val hrtfSource: HrtfDataset? = HrtfDataset.shared,
    roomEnabled: Boolean = true
) {

    private val sr: Double = sampleRate.coerceAtLeast(8_000).toDouble()

    var inChannels: Int = 6
        private set

    // Per speaker, UI order L R C SL SR BL BR SW.
    private val nearGain = FloatArray(SPEAKERS)
    private val farGain = FloatArray(SPEAKERS)
    private val farDelaySamples = FloatArray(SPEAKERS)
    private val farLpCoef = FloatArray(SPEAKERS) { 1f }
    private val pinnaGain = FloatArray(SPEAKERS) { 1f }
    private val leftSide = BooleanArray(SPEAKERS)

    private val delayLen = (sr * MAX_ITD_SECONDS).toInt() + 8
    private val delayBuf = Array(SPEAKERS) { FloatArray(delayLen) }
    private var writePos = 0
    private val pinnaLp = FloatArray(SPEAKERS)
    private val farLp = FloatArray(SPEAKERS)
    private val pinnaCoef: Float = (1.0 - exp(-2.0 * PI * PINNA_CORNER_HZ / sr)).toFloat()

    private var slotToUi: IntArray = discreteChannelTrimIndex(6)!!

    // Measured-HRTF path (null = parametric fallback above) and the virtual room mixed on top of it.
    private var bank: HrtfBank? = null
    private var triedDataset: HrtfDataset? = null
    private val room: VirtualRoom? = if (roomEnabled) VirtualRoom(sr) else null
    private val speakerFrame = FloatArray(SPEAKERS)

    // The bundled responses lose about 11 dB below 150 Hz (the measurement could not reach that low); one low shelf per ear
    // puts the bass back so the measured path is as full as the parametric one.
    private val bassShelfL = LowShelf(sr, LF_SHELF_HZ, LF_SHELF_DB, LF_SHELF_SLOPE)
    private val bassShelfR = LowShelf(sr, LF_SHELF_HZ, LF_SHELF_DB, LF_SHELF_SLOPE)

    /** True while the measured HRTF is in use (false = parametric head model). */
    val usesMeasuredHrtf: Boolean get() = bank != null

    /** True when the measured HRTF became available after this stage was set up without it: configure again to use it. */
    val hrtfUpgradeAvailable: Boolean get() {
        val data = hrtfSource ?: HrtfDataset.shared
        return configured && data != null && data !== triedDataset
    }

    /** Loudness of the virtual room, 0 (dry) .. 1 (full). */
    fun setRoomAmount(amount: Float) {
        room?.setAmount(if (amount.isNaN()) DEFAULT_ROOM_AMOUNT else amount.coerceIn(0f, 1f))
    }

    // A/B hold: crossfade to the plain stereo the stage was fed with.
    private var holdWanted = 0f
    private var holdBlend = 0f
    private val holdSmoothing: Float = (1.0 - exp(-1.0 / (HOLD_SMOOTH_SECONDS * sr))).toFloat()

    /** Sets the virtual layout: 6 (5.1) or 8 (7.1). Clears the filter memory when the layout changes. */
    fun configure(channels: Int) {
        require(channels == 6 || channels == 8) { "Unsupported binaural channel count: $channels" }
        if (channels != inChannels || !configured) reset()
        inChannels = channels
        slotToUi = discreteChannelTrimIndex(channels)!!
        val sevenOne = channels == 8
        // Azimuth in degrees, clockwise from straight ahead. 5.1 surrounds stand a little behind the side (ITU 110°).
        val az = floatArrayOf(
            -30f, 30f, 0f,
            if (sevenOne) -90f else -110f, if (sevenOne) 90f else 110f,
            -150f, 150f,
            0f
        )
        for (i in 0 until SPEAKERS) {
            if (i == IDX_SW) continue
            val a = az[i]
            val lateral = asin(abs(sin(Math.toRadians(a.toDouble())))) // 0 (front / back) .. PI/2 (side)
            val side = sin(lateral).toFloat() // 0..1
            // Constant power split: centre is 0.707 / 0.707, a speaker at 90° is ~0.98 near / ~0.19 far.
            val phi = (PI / 4.0) * (1.0 + 0.75 * side)
            nearGain[i] = sin(phi).toFloat()
            farGain[i] = cos(phi).toFloat()
            val itd = HEAD_RADIUS_M / SPEED_OF_SOUND * (lateral + sin(lateral))
            farDelaySamples[i] = (itd * sr).toFloat().coerceIn(0f, (delayLen - 3).toFloat())
            farLpCoef[i] = if (side < 0.01f) 1f else {
                val fc = FAR_EAR_TOP_HZ * Math.pow(FAR_EAR_SIDE_HZ / FAR_EAR_TOP_HZ, side.toDouble())
                (1.0 - exp(-2.0 * PI * fc / sr)).toFloat().coerceIn(0.01f, 1f)
            }
            val absAz = abs(a)
            pinnaGain[i] = if (absAz <= 30f) 1f else (1f - 0.38f * ((absAz - 30f) / 120f)).coerceIn(0.5f, 1f)
            leftSide[i] = a < 0f
        }
        val data = hrtfSource ?: HrtfDataset.shared
        triedDataset = data
        bank = data?.let { HrtfBank.build(it, sr, sevenOne) }
        room?.reset()
        configured = true
    }

    private var configured = false

    /** True while the A/B button is held: fades to the plain stereo input. */
    fun setHold(hold: Boolean) {
        holdWanted = if (hold) 1f else 0f
    }

    fun reset() {
        for (b in delayBuf) b.fill(0f)
        pinnaLp.fill(0f)
        farLp.fill(0f)
        writePos = 0
        bank?.reset()
        room?.reset()
        bassShelfL.reset()
        bassShelfR.reset()
    }

    /**
     * Folds [frames] frames of [input] ([inChannels] wide, interleaved) into [output] (stereo, interleaved, at least
     * frames * 2 values). [dry] is the stereo signal the upmixer was fed with; it is only read while the A/B hold is
     * (fading) on. [input], [output] and [dry] must be different arrays.
     */
    fun process(input: FloatArray, frames: Int, output: FloatArray, dry: FloatArray?) {
        if (!configured || frames <= 0) return
        val ch = inChannels
        val map = slotToUi
        val measured = bank
        if (measured != null) {
            processMeasured(measured, input, frames, output, dry)
            return
        }
        var wp = writePos

        for (f in 0 until frames) {
            val base = f * ch
            var earL = 0f
            var earR = 0f
            for (slot in 0 until ch) {
                val ui = map[slot]
                val x = input[base + slot]
                if (ui == IDX_SW) {
                    earL += x * LFE_EAR_GAIN
                    earR += x * LFE_EAR_GAIN
                    continue
                }
                // Pinna: attenuate the highs of rear speakers (below the corner the signal passes untouched).
                val pl = pinnaLp[ui] + pinnaCoef * (x - pinnaLp[ui])
                pinnaLp[ui] = pl
                val s = pl + (x - pl) * pinnaGain[ui]

                val buf = delayBuf[ui]
                buf[wp] = s
                val d = farDelaySamples[ui]
                val whole = floor(d).toInt()
                val frac = d - whole
                var i0 = wp - whole
                if (i0 < 0) i0 += delayLen
                var i1 = i0 - 1
                if (i1 < 0) i1 += delayLen
                val a = buf[i0]
                val b = buf[i1]
                val far = a + (b - a) * frac

                val fl = farLp[ui] + farLpCoef[ui] * (far - farLp[ui])
                farLp[ui] = fl

                val nearSig = s * nearGain[ui]
                val farSig = fl * farGain[ui]
                if (leftSide[ui]) {
                    earL += nearSig
                    earR += farSig
                } else {
                    earR += nearSig
                    earL += farSig
                }
            }
            wp++
            if (wp == delayLen) wp = 0

            var outL = softClip(earL * OUTPUT_GAIN)
            var outR = softClip(earR * OUTPUT_GAIN)

            if (holdBlend != holdWanted) {
                holdBlend += holdSmoothing * (holdWanted - holdBlend)
                if (abs(holdWanted - holdBlend) < HOLD_SNAP) holdBlend = holdWanted
            }
            val h = holdBlend
            if (h > 0f && dry != null) {
                outL = outL * (1f - h) + dry[f * 2] * h
                outR = outR * (1f - h) + dry[f * 2 + 1] * h
            }
            output[f * 2] = outL
            output[f * 2 + 1] = outR
        }
        writePos = wp
    }

    /** Measured-HRTF path: 5 (5.1) or 7 (7.1) short convolutions, plus the virtual room. */
    private fun processMeasured(b: HrtfBank, input: FloatArray, frames: Int, output: FloatArray, dry: FloatArray?) {
        val ch = inChannels
        val map = slotToUi
        val u = speakerFrame
        val sevenOne = ch == 8
        val room = room
        for (f in 0 until frames) {
            u.fill(0f)
            val base = f * ch
            for (slot in 0 until ch) u[map[slot]] = input[base + slot]

            // Mirror pairs share one filter on their sum and one on their difference (see HrtfBank).
            b.push(0, u[IDX_C])
            b.push(1, u[IDX_L] + u[IDX_R])
            b.push(2, u[IDX_L] - u[IDX_R])
            b.push(3, u[IDX_SL] + u[IDX_SR])
            b.push(4, u[IDX_SL] - u[IDX_SR])
            if (sevenOne) {
                b.push(5, u[IDX_BL] + u[IDX_BR])
                b.push(6, u[IDX_BL] - u[IDX_BR])
            }

            val c = b.convolve(0)
            var earL = c
            var earR = c
            for (pair in 0 until b.pairs) {
                val p = b.convolve(1 + 2 * pair)
                val d = b.convolve(2 + 2 * pair)
                earL += p + d
                earR += p - d
            }
            b.advance()
            earL = bassShelfL.process(earL)
            earR = bassShelfR.process(earR)
            val lfe = u[IDX_SW] * LFE_EAR_GAIN
            earL += lfe
            earR += lfe

            if (room != null) {
                // What each side of the room hears: the left speakers on the left, the right ones on the right.
                val sendL = ROOM_SEND_FRONT * u[IDX_L] + ROOM_SEND_CENTRE * u[IDX_C] +
                    ROOM_SEND_SIDE * u[IDX_SL] + ROOM_SEND_BACK * u[IDX_BL]
                val sendR = ROOM_SEND_FRONT * u[IDX_R] + ROOM_SEND_CENTRE * u[IDX_C] +
                    ROOM_SEND_SIDE * u[IDX_SR] + ROOM_SEND_BACK * u[IDX_BR]
                room.process(sendL, sendR)
                earL += room.wetL
                earR += room.wetR
            }

            var outL = softClip(earL)
            var outR = softClip(earR)
            if (holdBlend != holdWanted) {
                holdBlend += holdSmoothing * (holdWanted - holdBlend)
                if (abs(holdWanted - holdBlend) < HOLD_SNAP) holdBlend = holdWanted
            }
            val h = holdBlend
            if (h > 0f && dry != null) {
                outL = outL * (1f - h) + dry[f * 2] * h
                outR = outR * (1f - h) + dry[f * 2 + 1] * h
            }
            output[f * 2] = outL
            output[f * 2 + 1] = outR
        }
    }

    private fun softClip(v: Float): Float {
        val a = abs(v)
        if (a <= SOFT_KNEE) return v
        val y = SOFT_KNEE + (1f - SOFT_KNEE) * tanh((a - SOFT_KNEE) / (1f - SOFT_KNEE))
        return if (v < 0f) -y else y
    }

    companion object {
        private const val SPEAKERS = 8
        private const val IDX_L = 0
        private const val IDX_R = 1
        private const val IDX_C = 2
        private const val IDX_SL = 3
        private const val IDX_SR = 4
        private const val IDX_BL = 5
        private const val IDX_BR = 6
        private const val IDX_SW = 7

        /** Room loudness when nobody asked for another one (0..1). */
        const val DEFAULT_ROOM_AMOUNT = 0.5f
        private const val ROOM_SEND_FRONT = 0.7f
        private const val ROOM_SEND_CENTRE = 0.5f
        private const val ROOM_SEND_SIDE = 0.7f
        private const val ROOM_SEND_BACK = 0.6f

        private const val HEAD_RADIUS_M = 0.0875
        private const val SPEED_OF_SOUND = 343.0
        private const val MAX_ITD_SECONDS = 0.0009

        /** Far-ear low-pass: wide open for a speaker straight ahead, closing towards 1.8 kHz for one at the side. */
        private const val FAR_EAR_TOP_HZ = 20_000.0
        private const val FAR_EAR_SIDE_HZ = 1_800.0
        private const val PINNA_CORNER_HZ = 3_500.0

        /** Every speaker reaches both ears; this keeps a mono-compatible upmix at the level of the plain stereo. */
        private const val OUTPUT_GAIN = 0.78f
        private const val LF_SHELF_HZ = 140.0
        private const val LF_SHELF_DB = 11.0
        private const val LF_SHELF_SLOPE = 0.6
        private const val LFE_EAR_GAIN = 0.707f
        private const val SOFT_KNEE = 0.85f
        private const val HOLD_SMOOTH_SECONDS = 0.008
        private const val HOLD_SNAP = 1e-4f
    }
}

/** RBJ low shelf, one channel, double precision (a 140 Hz section at 48 kHz+ is too tight for float state). */
internal class LowShelf(sampleRate: Double, hz: Double, gainDb: Double, slope: Double) {
    private val b0: Double
    private val b1: Double
    private val b2: Double
    private val a1: Double
    private val a2: Double
    private var x1 = 0.0
    private var x2 = 0.0
    private var y1 = 0.0
    private var y2 = 0.0

    init {
        val a = Math.pow(10.0, gainDb / 40.0)
        val w0 = 2.0 * PI * hz / sampleRate
        val cosW = cos(w0)
        val alpha = sin(w0) / 2.0 * Math.sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
        val tsa = 2.0 * Math.sqrt(a) * alpha
        val a0 = (a + 1) + (a - 1) * cosW + tsa
        b0 = a * ((a + 1) - (a - 1) * cosW + tsa) / a0
        b1 = 2 * a * ((a - 1) - (a + 1) * cosW) / a0
        b2 = a * ((a + 1) - (a - 1) * cosW - tsa) / a0
        a1 = -2 * ((a - 1) + (a + 1) * cosW) / a0
        a2 = ((a + 1) + (a - 1) * cosW - tsa) / a0
    }

    fun process(v: Float): Float {
        val x = v.toDouble()
        val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        x2 = x1; x1 = x; y2 = y1; y1 = y
        return y.toFloat()
    }

    fun reset() {
        x1 = 0.0; x2 = 0.0; y1 = 0.0; y2 = 0.0
    }
}

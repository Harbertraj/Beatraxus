package com.beatraxus.app.engine.aieq

/** What kind of sound source the AI EQ is tuning for. */
enum class AiEqDeviceKind(val label: String) {
    SPEAKER("Speaker"),
    IEM("IEM"),
    HEADPHONE("Headphones"),
    OPEN_BACK("Open-back headphones"),
    BLUETOOTH("Bluetooth"),
    HDMI("HDMI"),
    UNKNOWN("Unknown")
}

/** Where the device's default correction curve came from. */
enum class AiEqCurveSource(val label: String) {
    /** Nothing is known about the device, so the song's own EQ is used as is. */
    NONE("No device correction"),
    /** A typical curve for this kind of device (speaker, IEM, open-back, Bluetooth...). */
    CLASS_DEFAULT("Typical for this kind of device"),
    /** The device's measured correction from the bundled AutoEq database. */
    AUTOEQ_MATCH("AutoEq measurement"),
    /** The AutoEq profile the user chose for this output themselves. */
    USER_PROFILE("Your AutoEq profile")
}

/** How the audio leaves the phone. */
enum class AiEqRoute { SPEAKER, WIRED, USB, BLUETOOTH, HDMI, OTHER }

/**
 * The output the AI EQ is tuning for right now, and that output's default EQ.
 *
 * [curve] is the device's default correction in dB on the ten AI EQ bands
 * ([AiEqKnowledge.BAND_FREQUENCIES]). [AiEqBlend] adds it to each song's own curve, so one song gets a
 * different EQ on a speaker, on IEMs behind a DAC and on Bluetooth headphones.
 */
class AiEqDevice(
    /** Stable key of this output + pairing + curve; changes whenever the correction would change. */
    val key: String,
    /** Full name for display, e.g. "FiiO KA3 -> Moondrop Aria". */
    val label: String,
    /** The route itself (speaker, DAC, Bluetooth headset). */
    val routeName: String,
    /** The IEM / headphone paired with the output, "" when none. */
    val transducerName: String,
    val kind: AiEqDeviceKind,
    val curve: FloatArray,
    val source: AiEqCurveSource,
    /** Name of the AutoEq profile behind the curve, "" when it isn't one. */
    val matchedName: String
) {
    init {
        require(curve.size == AiEqKnowledge.BAND_COUNT) { "Device curve needs ${AiEqKnowledge.BAND_COUNT} values" }
    }

    /** True when this device changes the song's EQ at all. */
    val corrects: Boolean get() = source != AiEqCurveSource.NONE && curve.any { it != 0f }

    override fun equals(other: Any?): Boolean =
        other is AiEqDevice && key == other.key && label == other.label && kind == other.kind &&
            source == other.source && matchedName == other.matchedName && curve.contentEquals(other.curve)

    override fun hashCode(): Int = 31 * key.hashCode() + curve.contentHashCode()

    companion object {
        /** Nothing known about the output yet: no correction. */
        val NONE = AiEqDevice(
            key = "none", label = "This Device", routeName = "This Device", transducerName = "",
            kind = AiEqDeviceKind.UNKNOWN, curve = FloatArray(AiEqKnowledge.BAND_COUNT),
            source = AiEqCurveSource.NONE, matchedName = ""
        )
    }
}

/**
 * Process-wide holder of the current output's [AiEqDevice]. The ViewModel updates it when the output or the
 * pairing changes; the audio pipeline reads it whenever it (re)applies the AI EQ, so a profile that was
 * predicted earlier is always combined with the device that is playing now.
 */
object AiEqDeviceHub {
    @Volatile
    var device: AiEqDevice = AiEqDevice.NONE
        private set

    /** Publishes [next]; returns true when the correction actually changed. */
    fun update(next: AiEqDevice): Boolean {
        val changed = next != device
        device = next
        return changed
    }
}

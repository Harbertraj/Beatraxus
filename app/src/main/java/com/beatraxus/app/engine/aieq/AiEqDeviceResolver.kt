package com.beatraxus.app.engine.aieq

import android.media.AudioDeviceInfo
import com.beatraxus.app.engine.aieq.AiEqDeviceCorrection.Band
import com.beatraxus.app.engine.aieq.AiEqDeviceCorrection.BandType
import com.beatraxus.app.model.AutoEqProfile
import com.beatraxus.app.model.EqBandType
import com.beatraxus.app.model.ParametricEqBand
import com.beatraxus.app.repository.AutoEqRepository

/**
 * Android side of the device-aware AI EQ: turns the connected output (+ the IEM / headphone the user paired with it)
 * into an [AiEqDevice] using the bundled AutoEq database. The decisions themselves live in [AiEqDeviceCorrection].
 */
class AiEqDeviceResolver(private val autoEqRepository: AutoEqRepository) {

    private val summaries by lazy { autoEqRepository.searchProfiles("") }
    private val names by lazy { summaries.map { it.name } }

    fun resolve(
        output: AudioDeviceInfo?,
        deviceId: String,
        routeName: String,
        pairedName: String,
        userProfile: AutoEqProfile?
    ): AiEqDevice = AiEqDeviceCorrection.resolve(
        deviceId = deviceId,
        route = routeOf(output),
        routeName = routeName,
        pairedName = pairedName,
        userProfileName = userProfile?.name,
        userProfileBands = userProfile?.bands?.let(::toBands),
        candidateNames = names,
        candidateBands = { toBands(summaries[it].bands) },
        candidateInEar = { summaries[it].inEar }
    )

    private fun routeOf(output: AudioDeviceInfo?): AiEqRoute = when (output?.type) {
        null, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> AiEqRoute.SPEAKER
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> AiEqRoute.WIRED
        AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_ACCESSORY -> AiEqRoute.USB
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> AiEqRoute.BLUETOOTH
        AudioDeviceInfo.TYPE_HDMI, AudioDeviceInfo.TYPE_HDMI_ARC -> AiEqRoute.HDMI
        else -> AiEqRoute.OTHER
    }

    private fun toBands(bands: List<ParametricEqBand>): List<Band> = bands.mapNotNull { b ->
        if (!b.enabled) return@mapNotNull null
        val type = when (b.type) {
            EqBandType.PEAKING -> BandType.PEAK
            EqBandType.LOW_SHELF -> BandType.LOW_SHELF
            EqBandType.HIGH_SHELF -> BandType.HIGH_SHELF
            else -> return@mapNotNull null // filters that don't boost or cut a region have no place in a 10-band curve
        }
        Band(b.frequencyHz, b.gainDb, b.q, type)
    }
}

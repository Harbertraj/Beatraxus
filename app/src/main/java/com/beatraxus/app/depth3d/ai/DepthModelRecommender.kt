package com.beatraxus.app.depth3d.ai

import android.app.ActivityManager
import android.content.Context

/** What the recommendation is based on. Plain values, so the rules can be tested without a phone. */
data class DeviceProfile(
    val totalRamBytes: Long,
    val cpuCores: Int,
    val lowRamDevice: Boolean
) {
    val tier: Tier
        get() = when {
            lowRamDevice || totalRamBytes < 4L * GIB -> Tier.ENTRY
            totalRamBytes < 6L * GIB || cpuCores < 8 -> Tier.MID
            else -> Tier.HIGH
        }

    enum class Tier(val label: String) {
        ENTRY("Entry-level phone"),
        MID("Mid-range phone"),
        HIGH("High-end phone")
    }

    companion object {
        private const val GIB = 1024L * 1024 * 1024

        fun from(context: Context): DeviceProfile {
            val manager = context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val info = ActivityManager.MemoryInfo().also { manager?.getMemoryInfo(it) }
            return DeviceProfile(
                totalRamBytes = info.totalMem,
                cpuCores = Runtime.getRuntime().availableProcessors(),
                lowRamDevice = manager?.isLowRamDevice == true
            )
        }
    }
}

/** The models in the order they suit a device, best first, and why. */
data class DepthModelRecommendation(
    val ranked: List<DepthModel>,
    val reason: String
) {
    val best: DepthModel get() = ranked.first()
}

/**
 * Picks the AI depth model that suits a phone. A speed test (Advanced settings) is the real measurement and always
 * wins; without one the phone's memory and core count decide.
 *
 * - Entry: the 8-bit model is the lightest and the only one that is likely to keep up.
 * - Mid-range: the full model first (ONNX Runtime's CPU kernels are made for fp32, so fp16 is usually slower),
 *   with the 8-bit model as the fast fallback.
 * - High-end: the full model for the best depth, then Standard, then Compact.
 */
object DepthModelRecommender {

    fun recommend(device: DeviceProfile, measuredFastest: DepthModel? = null): DepthModelRecommendation {
        val byDevice = when (device.tier) {
            DeviceProfile.Tier.ENTRY -> listOf(DepthModel.INT8, DepthModel.FP32, DepthModel.FP16)
            DeviceProfile.Tier.MID -> listOf(DepthModel.FP32, DepthModel.INT8, DepthModel.FP16)
            DeviceProfile.Tier.HIGH -> listOf(DepthModel.FP32, DepthModel.FP16, DepthModel.INT8)
        }
        if (measuredFastest != null) {
            return DepthModelRecommendation(
                ranked = (listOf(measuredFastest) + byDevice).distinct(),
                reason = "Fastest in the speed test on this phone"
            )
        }
        val reason = when (device.tier) {
            DeviceProfile.Tier.ENTRY -> "Light on memory and processing, for a phone with limited resources"
            DeviceProfile.Tier.MID -> "Best balance of depth detail and speed for a mid-range phone"
            DeviceProfile.Tier.HIGH -> "This phone has the memory and cores for the most detailed depth"
        }
        return DepthModelRecommendation(byDevice, reason)
    }

    /**
     * The model AI 3D should run: the user's own choice when it is installed, otherwise the best recommended model
     * that is installed. Null when nothing is installed.
     */
    fun resolve(
        userChoice: DepthModel?,
        installed: Collection<DepthModel>,
        recommendation: DepthModelRecommendation
    ): DepthModel? {
        if (userChoice != null && userChoice in installed) return userChoice
        return recommendation.ranked.firstOrNull { it in installed }
    }
}

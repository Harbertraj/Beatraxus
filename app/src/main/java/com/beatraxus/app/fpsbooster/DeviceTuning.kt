package com.beatraxus.app.fpsbooster

import android.content.Context
import android.os.Build

/**
 * What the booster has learned about THIS phone, kept between sessions (separate file, tied to the system build so a
 * system update starts the learning again).
 *
 *  1. Which quality rung the phone could sustain for a given engine / target ([learnedLevel] / [rememberLevel]), so a
 *     new session starts where the last one settled instead of walking down from the top and stuttering on the way.
 *  2. Which output target the phone sustained ([learnedTarget] / [rememberTarget]).
 */
object DeviceTuning {
    private const val PREFS = "fpsb_device_tuning"

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun build() = Build.FINGERPRINT.hashCode().toString()

    // ---- 1. Learned quality rung -----------------------------------------------------------------------------------

    private fun levelKey(plan: BoosterPlan) = "lvl_${build()}_${plan.engine.name}_${plan.targetFps}_${plan.quality.name}"

    /** Rung (index into [AdaptiveQualityController.LADDER]) the last session of this kind settled on, or null. */
    fun learnedLevel(context: Context, plan: BoosterPlan): Int? = runCatching {
        val p = prefs(context)
        val key = levelKey(plan)
        if (p.contains(key)) p.getInt(key, 0).coerceIn(0, AdaptiveQualityController.LADDER.lastIndex) else null
    }.getOrNull()

    fun rememberLevel(context: Context, plan: BoosterPlan, index: Int) {
        runCatching { prefs(context).edit().putInt(levelKey(plan), index).apply() }
    }

    // ---- 2. Learned output target ----------------------------------------------------------------------------------

    /** Keyed by what stays fixed for a session: device, engine, quality and the ceiling (Auto, or the user's chosen target). */
    private fun targetKey(plan: BoosterPlan) =
        "tgt_${build()}_${plan.engine.name}_${plan.quality.name}_${if (plan.auto) "auto" else "max${plan.ceilingFps}"}"

    /** The output target the last session of this kind ended on (what the phone sustained), or null. */
    fun learnedTarget(context: Context, plan: BoosterPlan): Int? = runCatching {
        val p = prefs(context)
        val key = targetKey(plan)
        if (p.contains(key)) p.getInt(key, 0).takeIf { it > 0 } else null
    }.getOrNull()

    fun rememberTarget(context: Context, plan: BoosterPlan, target: Int) {
        runCatching { prefs(context).edit().putInt(targetKey(plan), target).apply() }
    }
}

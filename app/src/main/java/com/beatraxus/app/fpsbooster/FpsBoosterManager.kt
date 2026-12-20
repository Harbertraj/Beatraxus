package com.beatraxus.app.fpsbooster

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import com.beatraxus.app.motionboost.DisplayRefreshRate
import java.util.Locale

/**
 * Lifecycle + policy glue for one running booster session. Main thread only.
 *
 * Owns the [AdaptiveQualityController], listens for device thermal status, turns each statistics window from
 * the GL thread into (a) a [QualityLevel] decision for the renderer and (b) a [BoosterStats] snapshot for the UI,
 * and reports a [FallbackReason] when standard playback must take over.
 */
class FpsBoosterManager(
    context: Context,
    @Volatile private var plan: BoosterPlan,
    settings: FpsBoosterSettings,
    private val panelRates: List<Float>,
    private val listener: Listener
) {
    interface Listener {
        fun onQualityLevel(level: QualityLevel)
        fun onStats(stats: BoosterStats)
        fun onFallback(reason: FallbackReason)
        /** The run-time governor moved the output target (see [TargetGovernor]); apply it to the renderer and the display mode. */
        fun onTargetFps(fps: Int) {}
    }

    private val appContext = runCatching { context.applicationContext }.getOrDefault(context)
    /** Run-time output-target selection (60 / 90 / 120): starts where this phone last settled, see [TargetGovernor]. */
    private var governor = buildGovernor(plan)
    /** What the user selected (manual) or the Auto ceiling; the plan's own target is the one running now. */
    /** Multiple is the chosen method (it may still not be applied: see [BoosterStats.multipleActive]). */
    @Volatile private var multipleRequested: Boolean = settings.style == BoosterStyle.MULTIPLE
    private var requestedTarget = plan.ceilingFps.let { if (plan.auto) it else plan.targetFps }
    private var targetNote: String? = null
    private val adaptive = settings.adaptiveResolution
    /** The Multiple toggle: decides when Multiple takes over from Generate (see [MultipleFallback]). */
    private var multipleFb = MultipleFallback(plan.multipleFallback)
    /** The plan's own phase-lock flag, restored when the fallback hands back to Generate. */
    private var phaseLockBeforeFallback = plan.phaseLock
    init { this.plan = plan.copy(targetFps = governor.target); noteInitialTarget() }

    // Starts where the last session on this phone settled, so a heavy preset does not stutter through the same
    // step-downs on every video. It still climbs back up on its own when the phone has headroom.
    private val controller = AdaptiveQualityController(
        plan.quality, settings.adaptiveResolution, settings.batterySaver, DeviceTuning.learnedLevel(appContext, this.plan)
    )
    private var thermal = ThermalLevel.NONE
    private var droppedTotal = 0L
    private var finished = false
    /**
     * Windows to skip after anything that disturbs the pipeline (new session, target change, quality step).
     * Reallocating GPU resources and re-pacing output make the next one or two windows look overloaded even
     * on a healthy device; judging them used to trigger "could not keep up" right after a setting change.
     */
    private var graceWindows = START_GRACE_WINDOWS
    private val main = runCatching { Handler(Looper.getMainLooper()) }.getOrNull()

    private val power: PowerManager? = runCatching {
        appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
    }.getOrNull()
    private var thermalListener: PowerManager.OnThermalStatusChangedListener? = null
    /** Look-ahead thermal forecast combined with the OS status (see [ThermalTracker]). */
    private val thermalTracker = ThermalTracker()
    private var thermalHeadroom = -1f
    private var thermalState = ThermalLevel.NONE
    private var missedTotal = 0L
    private var shedTotal = 0L

    /** Rung the renderer should start with. */
    val initialLevel: QualityLevel get() = controller.level

    /** The output target running now (the renderers and the display mode must use this, not the plan the UI built). */
    val currentTarget: Int get() = plan.targetFps

    /** Whether the presenter must place frames by exact timestamps now (Multiple): the plan's own choice, or the fallback. */
    val currentPhaseLock: Boolean get() = plan.phaseLock

    private fun buildGovernor(p: BoosterPlan): TargetGovernor =
        TargetGovernor.forPlan(p, DeviceTuning.learnedTarget(appContext, p))

    private fun noteInitialTarget() {
        targetNote = if (!plan.auto && plan.targetFps < requestedTarget) {
            "${requestedTarget} FPS selected: starting at ${plan.targetFps} FPS, which is what this device sustained last time"
        } else null
    }

    init {
        val pm = power
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pm != null) {
            runCatching {
                val l = PowerManager.OnThermalStatusChangedListener { status -> thermal = ThermalLevel.fromAndroidStatus(status) }
                thermal = ThermalLevel.fromAndroidStatus(pm.currentThermalStatus)
                pm.addThermalStatusListener({ r -> main?.post(r) }, l)
                thermalListener = l
            }.onFailure { Log.w(TAG, "thermal listener unavailable", it) }
        }
    }

    /** One finished statistics window from the renderer (already posted to the main thread). */
    fun onWindow(w: WindowStats, sourceFps: Float, workEdge: Int, addedDelayMs: Float) {
        if (finished) return
        droppedTotal += w.dropped
        shedTotal += w.shed
        missedTotal += w.missedVsyncs   // real late frames reported by the presenter; not "target minus rendered"
        // Pause, seek or a stalled source produce almost no frames: that says nothing about load.
        var evaluate = w.sourceFrames >= 3
        if (graceWindows > 0) { graceWindows--; evaluate = false }
        var fallback: FallbackReason? = null
        if (evaluate) {
            // The presenter can never show more frames than the panel is refreshing right now (the system may be
            // running 60 Hz while the target is 120): that is not GPU overload and must not be judged as such.
            val currentRate = runCatching { DisplayRefreshRate.currentRate(appContext) }.getOrDefault(60f)
            // When the presenter measured its own cadence, that is the rate it is trying to show (it may be below the
            // target if the system did not grant the display mode): judge it against that, not against the target.
            val expected = if (w.cadenceFps > 0f) minOf(w.cadenceFps, plan.targetFps.toFloat()) else minOf(
                FramePacing.achievableFps(plan.targetFps, panelRates).toFloat(),
                currentRate
            )
            // Thermal: OS status plus the 10 s forecast (once per window, as the API asks). 90 / 120 react at lower headroom.
            thermalHeadroom = readThermalHeadroom()
            thermalState = thermalTracker.update(thermal, thermalHeadroom, TargetBudget.isHighRate(expected))
            val d = controller.onWindow(w, sourceFps, expected, thermalState)
            if (d.changed) {
                graceWindows = CHANGE_GRACE_WINDOWS
                DeviceTuning.rememberLevel(appContext, plan, controller.index)
                listener.onQualityLevel(d.level)
            }
            fallback = d.fallback
            // The Multiple toggle gets the first word: when it owns the target this window, the governor does not move it.
            if (fallback == null && !stepMultipleFallback(w, sourceFps, expected)) applyTargetDecision(
                governor.onWindow(controller.verdict, controller.index, adaptive, thermalState, w)
            )
        }
        listener.onStats(
            BoosterStats(
                running = fallback == null,
                engine = plan.engine,
                sourceFps = sourceFps,
                targetFps = plan.targetFps,
                requestedTargetFps = requestedTarget,
                autoTarget = plan.auto,
                targetNote = targetNote,
                multipleActive = plan.phaseLock && plan.engine == BoosterEngine.OPTICAL_FLOW,
                multipleRequested = multipleRequested,
                patternOutputs = MultipleMode.ratio(plan.targetFps, SourceRate.snap(sourceFps))?.outputs ?: 0,
                patternSources = MultipleMode.ratio(plan.targetFps, SourceRate.snap(sourceFps))?.sources ?: 0,
                multipleFallbackOn = multipleFb.enabled,
                multipleFallbackActive = multipleFb.active,
                renderedFps = w.renderedFps,
                generatedFps = w.generatedFps,
                originalFps = w.originalFps,
                repeatedFps = w.repeatedFps,
                interpolationPct = w.interpolationPct,
                motionComplexity = MotionComplexity.fromOrdinal(w.motionComplexity).takeIf { it != MotionComplexity.UNKNOWN }?.label ?: "",
                droppedFrames = droppedTotal,
                missedVsyncs = missedTotal,
                deadlineShedFrames = shedTotal,
                thermalState = thermalState.label,
                thermalHeadroom = thermalHeadroom,
                estimateLatencyMs = w.avgEstimateMs,
                drawMs = w.avgDrawMs,
                addedDelayMs = addedDelayMs,
                workEdge = workEdge,
                qualityLabel = controller.level.label,
                fallbackReason = fallback?.message,
                cadenceVsyncs = w.cadenceVsyncs,
                displayHz = w.displayHz,
                cadenceExact = w.cadenceFps <= 0f || kotlin.math.abs(w.cadenceFps - plan.targetFps) < 0.5f
            )
        )
        if (fallback != null) {
            finished = true
            listener.onFallback(fallback)
        }
    }

    /**
     * The Multiple toggle (see [MultipleFallback]). Returns true when it holds the target in this window (it is running, or it
     * just engaged), so the [TargetGovernor] stays frozen and cannot fight it; the governor's own target is where Generate resumes.
     */
    private fun stepMultipleFallback(w: WindowStats, sourceFps: Float, expected: Float): Boolean {
        if (!multipleFb.enabled) return false
        val base = governor.target
        // The original target must be presentable again and its draw must fit its own budget before it is tried a second time.
        val presentable = w.displayHz <= 0f || base <= w.displayHz + 0.5f
        val fits = w.avgDrawMs <= TargetBudget.periodMs(base.toFloat()) * TargetBudget.DRAW_SHARE * TargetGovernor.UP_PROBE_MARGIN
        val action = multipleFb.onWindow(
            renderedFps = w.renderedFps,
            expectedFps = expected,
            verdict = controller.verdict,
            ladderAtFloor = !adaptive || controller.index >= TargetGovernor.STEP_DOWN_RUNG,
            thermalCalm = thermalState == ThermalLevel.NONE,
            canReturn = presentable && fits
        )
        when (action) {
            FallbackAction.ENGAGE -> {
                val target = MultipleFallback.pickTarget(sourceFps, panelRates, plan.targetFps, w.renderedFps)
                if (target == null || target >= plan.targetFps) multipleFb.declined() else enterMultiple(target, sourceFps)
            }
            FallbackAction.RELEASE -> leaveMultiple()
            FallbackAction.NONE -> {}
        }
        return multipleFb.active
    }

    /** Multiple takes over at [target]: a reachable multiple of the video's rate, placed by exact timestamps. */
    private fun enterMultiple(target: Int, sourceFps: Float) {
        val old = plan.targetFps
        val rungBefore = controller.index
        phaseLockBeforeFallback = plan.phaseLock
        plan = plan.copy(targetFps = target, phaseLock = true)
        multipleFb.engaged()
        controller.onTargetChanged(true)
        graceWindows = CHANGE_GRACE_WINDOWS
        val nominal = SourceRate.snap(sourceFps)
        targetNote = String.format(
            Locale.US, "Multiple: %d FPS was not reached, running %.1f FPS x %s = %d FPS",
            old, nominal, MultipleMode.formatMultiplier(MultipleMode.multiplier(target, nominal)), target
        )
        runCatching { Log.i(TAG, "multiple fallback $old -> $target FPS, rung ${controller.index}") }
        if (controller.index != rungBefore) listener.onQualityLevel(controller.level)
        listener.onTargetFps(target)
    }

    /** The device is calm again: Generate and the original target return. */
    private fun leaveMultiple() {
        val rungBefore = controller.index
        val base = governor.target
        plan = plan.copy(targetFps = base, phaseLock = phaseLockBeforeFallback)
        multipleFb.released()
        controller.onTargetChanged(false)
        graceWindows = CHANGE_GRACE_WINDOWS
        noteInitialTarget()
        runCatching { Log.i(TAG, "multiple fallback released -> $base FPS") }
        if (controller.index != rungBefore) listener.onQualityLevel(controller.level)
        listener.onTargetFps(base)
    }

    /** Applies a [TargetGovernor] decision: new target for the renderers, a fresh ladder position, a note for the user. */
    private fun applyTargetDecision(gd: TargetDecision) {
        if (!gd.changed || gd.target == plan.targetFps) return
        val old = plan.targetFps
        val lowered = gd.target < old
        val rungBefore = controller.index
        plan = plan.copy(targetFps = gd.target)
        controller.onTargetChanged(lowered)
        graceWindows = CHANGE_GRACE_WINDOWS
        DeviceTuning.rememberTarget(appContext, plan, gd.target)
        DeviceTuning.rememberLevel(appContext, plan, controller.index)
        targetNote = when {
            plan.auto && lowered -> "Auto: stepped down from $old to ${gd.target} FPS because ${gd.reason?.text}"
            plan.auto -> "Auto: raised from $old to ${gd.target} FPS because ${gd.reason?.text}"
            gd.target < requestedTarget -> "$requestedTarget FPS selected: running at ${gd.target} FPS because ${gd.reason?.text}"
            else -> null
        }
        runCatching { Log.i(TAG, "target $old -> ${gd.target} FPS (${gd.reason}), rung ${controller.index}") }
        if (controller.index != rungBefore) listener.onQualityLevel(controller.level)
        listener.onTargetFps(gd.target)
    }

    /** `getThermalHeadroom(10 s)` (API 30+); negative when the device does not report it. */
    private fun readThermalHeadroom(): Float {
        val pm = power ?: return -1f
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return -1f
        val h = runCatching { pm.getThermalHeadroom(THERMAL_FORECAST_S) }.getOrDefault(Float.NaN)
        return if (h.isFinite() && h >= 0f) h else -1f
    }

    /** Call after a settings change that re-paces or reallocates the pipeline without creating a new manager. */
    fun restartGrace() { graceWindows = START_GRACE_WINDOWS }

    /** Updates the plan (e.g. on target FPS change) and resets grace windows. */
    fun updatePlan(newPlan: BoosterPlan, multipleRequested: Boolean = this.multipleRequested) {
        this.multipleRequested = multipleRequested
        governor = buildGovernor(newPlan)
        requestedTarget = if (newPlan.auto) newPlan.ceilingFps else newPlan.targetFps
        plan = newPlan.copy(targetFps = governor.target)
        // A new plan (target, engine or toggle changed) starts in Generate again with a fresh fallback.
        multipleFb = MultipleFallback(newPlan.multipleFallback)
        phaseLockBeforeFallback = newPlan.phaseLock
        noteInitialTarget()
        restartGrace()
    }

    fun release() {
        finished = true
        val pm = power
        val l = thermalListener
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pm != null && l != null) {
            runCatching { pm.removeThermalStatusListener(l) }
        }
        thermalListener = null
    }

    private companion object {
        const val TAG = "FpsBoosterMgr"
        const val START_GRACE_WINDOWS = 3
        const val CHANGE_GRACE_WINDOWS = 2
        const val THERMAL_FORECAST_S = 10
    }
}

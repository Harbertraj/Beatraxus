package com.beatraxus.app.fpsbooster

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.Window
import com.beatraxus.app.model.DeinterlaceMode
import com.beatraxus.app.model.VideoOrientation
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import com.beatraxus.app.motionboost.BoosterDisplaySession
import com.beatraxus.app.motionboost.DisplayRefreshRate

/**
 * Video output used while the optical-flow or classic FPS Booster is running.
 * ExoPlayer is pointed at the renderer's input surface and the active renderer presents the (interpolated) frames here.
 */
class FpsBoosterSurfaceView(context: Context) : SurfaceView(context), SurfaceHolder.Callback {

    interface Listener {
        fun onStats(stats: BoosterStats)
        /** Main thread. The caller must switch back to standard playback. */
        fun onFallback(reason: FallbackReason, detail: String?)
    }

    var player: Player? = null
    var listener: Listener? = null

    private val main = Handler(Looper.getMainLooper())
    private var renderer: OpticalFlowRenderer? = null
    private var manager: FpsBoosterManager? = null
    private var inputSurface: Surface? = null
    private var plan: BoosterPlan? = null
    private var settings = FpsBoosterSettings()
    private var applied: Pair<BoosterPlan, FpsBoosterSettings>? = null
    private var brightness = 0f
    private var contrast = 1f
    private var saturation = 1f
    private var hue = 0f
    private var temperature = 0f
    private var orientation = VideoOrientation.NONE
    private var deinterlace = DeinterlaceMode.OFF
    private var aiFusion = false
    /** False while the manager's load shedding has the AI fusion pass switched off (the user's own switch is [aiFusion]). */
    private var fusionAllowedByLoad = true
    private val displaySession = BoosterDisplaySession(context, { findWindow() }, { holder.surface })

    private val playerListener = object : Player.Listener {
        override fun onVideoSizeChanged(videoSize: VideoSize) {
            renderer?.setSourceSize(videoSize.width, videoSize.height)
        }
    }

    init { holder.addCallback(this) }

    fun configure(plan: BoosterPlan, settings: FpsBoosterSettings) {
        val key = plan to settings
        if (key == applied) return
        renderer?.setTurbo(settings.turbo) // TURBO
        // Engine switched while a renderer is live (OPTICAL_FLOW <-> CLASSIC): the old renderer
        // must be fully torn down and a new one built for the new engine, otherwise the stale renderer
        // keeps the surface and the new one fights it.
        val engineChanged = applied != null && applied!!.first.engine != plan.engine
        if (engineChanged && holder.surface?.isValid == true &&
            renderer != null) {
            applied = key
            this.plan = plan
            this.settings = settings
            surfaceDestroyed(holder)
            surfaceCreated(holder)
            return
        }
        val needsNewSession = applied == null ||
            applied!!.first.quality != plan.quality ||
            applied!!.second.adaptiveResolution != settings.adaptiveResolution ||
            applied!!.second.batterySaver != settings.batterySaver
        // ANY plan change must reach the manager, not only a new target: the governor's candidates and the stats can change
        // while the target stays the same.
        val planChanged = applied?.first != plan
        this.plan = plan
        this.settings = settings
        applied = key
        if (needsNewSession && renderer != null) {
            startManager()
            manager?.let { mgr ->
                renderer?.setLevel(mgr.initialLevel)
            }
        } else if (planChanged) {
            manager?.updatePlan(plan)
        }
        // The target the renderers and the display run at is the governor's (it may be below the plan's), not the plan's own.
        applyTarget(manager?.currentTarget ?: plan.targetFps)
    }

    /** Output target to use for a new renderer: the run-time governor's current one, else the plan's. */
    private fun effectiveTarget(p: BoosterPlan) = manager?.currentTarget ?: p.targetFps

    /** Applies an output target (initial, or chosen at run time by the governor) to every live renderer and the display mode. */
    private fun applyTarget(fps: Int) {
        renderer?.setTargetFps(fps)
        applyDisplayMode()
    }

    fun setColorGrade(brightness: Float, contrast: Float, saturation: Float) {
        this.brightness = brightness; this.contrast = contrast; this.saturation = saturation
        renderer?.setColorGrade(brightness, contrast, saturation)
    }

    fun setColorTune(hueDegrees: Float, temperature: Float) {
        if (hueDegrees == hue && temperature == this.temperature) return
        hue = hueDegrees
        this.temperature = temperature
        renderer?.setColorTune(hueDegrees, temperature)
    }

    fun setOrientation(orientation: VideoOrientation) {
        this.orientation = orientation
        renderer?.setOrientation(orientation)
    }

    fun setDeinterlace(mode: DeinterlaceMode) {
        if (mode == deinterlace) return
        deinterlace = mode
        renderer?.setDeinterlace(mode.shaderValue)
    }

    fun setAiFusion(enabled: Boolean) {
        if (enabled == aiFusion) return
        aiFusion = enabled
        renderer?.setAiFusion(enabled && fusionAllowedByLoad)
    }

    private fun startManager() {
        manager?.release()
        val p = plan ?: return
        // A new manager starts with nothing shed: bring the fusion pass back to what the user asked for.
        if (!fusionAllowedByLoad) { fusionAllowedByLoad = true; renderer?.setAiFusion(aiFusion) }
        lateinit var created: FpsBoosterManager
        created = FpsBoosterManager(context, p, settings, DisplayRefreshRate.supportedRates(context), object : FpsBoosterManager.Listener {
            override fun onQualityLevel(level: QualityLevel) {
                if (manager === created) {
                    renderer?.setLevel(level)
                }
            }
            override fun onStats(stats: BoosterStats) { if (manager === created) listener?.onStats(stats) }
            override fun onTargetFps(fps: Int) { if (manager === created) applyTarget(fps) }
            override fun onAiFusionAllowed(allowed: Boolean) {
                if (manager !== created) return
                fusionAllowedByLoad = allowed
                renderer?.setAiFusion(aiFusion && allowed)
            }
            override fun onFallback(reason: FallbackReason) { if (manager === created) listener?.onFallback(reason, null) }
        })
        manager = created
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        val p = plan ?: return
        if (manager == null) startManager()
        FramePts.attach(player)

        lateinit var created: OpticalFlowRenderer
        created = OpticalFlowRenderer(holder.surface, object : OpticalFlowRenderer.Callbacks {
            override fun onInputSurfaceReady(surface: Surface) {
                main.post { if (renderer === created) { inputSurface = surface; player?.setVideoSurface(surface) } }
            }

            override fun onWindow(stats: WindowStats, sourceFps: Float, workEdge: Int, addedDelayMs: Float) {
                main.post { if (renderer === created) manager?.onWindow(stats, sourceFps, workEdge, addedDelayMs) }
            }

            override fun onError(reason: FallbackReason, message: String) {
                Log.e(TAG, "FPS Booster failed: $message")
                main.post { if (renderer === created) listener?.onFallback(reason, message) }
            }
        }, context.applicationContext)
        renderer = created
        created.setTargetFps(effectiveTarget(p))
        manager?.let { created.setLevel(it.initialLevel) }
        created.setColorGrade(brightness, contrast, saturation)
        created.setColorTune(hue, temperature)
        created.setOrientation(orientation)
        created.setDeinterlace(deinterlace.shaderValue)
        if (aiFusion && fusionAllowedByLoad) created.setAiFusion(true)
        created.setTurbo(settings.turbo) // TURBO
        player?.let { pl ->
            pl.addListener(playerListener)
            val size = pl.videoSize
            if (size.width > 0 && size.height > 0) created.setSourceSize(size.width, size.height)
        }
        created.start()
        applyDisplayMode()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = displaySession.onSurfaceChanged()

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        val pl = player
        FramePts.detach(pl)
        pl?.removeListener(playerListener)
        inputSurface?.let { pl?.clearVideoSurface(it) }
        inputSurface = null
        renderer?.release()
        renderer = null
        manager?.release()
        manager = null
        clearDisplayMode()
    }

    private fun findWindow(): Window? {
        var c: Context? = context
        while (c is ContextWrapper) { if (c is Activity) return c.window; c = c.baseContext }
        return null
    }

    /**
     * Keeps the panel on a refresh rate that shows the target evenly, votes for it on the video surface and watches
     * that the system keeps it (see [BoosterDisplaySession]). The window keeps the refresh rate chosen in Settings >
     * Refresh Rate unless the target needs another mode (45 / 90 FPS on a 120 Hz window, 120 FPS on a 60 Hz one).
     */
    private fun applyDisplayMode() {
        val target = manager?.currentTarget ?: plan?.targetFps ?: return
        displaySession.start(target)
    }

    private fun clearDisplayMode() = displaySession.stop()

    private companion object { const val TAG = "FpsBoosterView" }
}

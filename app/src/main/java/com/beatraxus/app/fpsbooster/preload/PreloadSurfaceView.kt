package com.beatraxus.app.fpsbooster.preload

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.Window
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.beatraxus.app.fpsbooster.BoosterEngine
import com.beatraxus.app.fpsbooster.BoosterPlan
import com.beatraxus.app.fpsbooster.BoosterStats
import com.beatraxus.app.motionboost.BoosterDisplaySession

/**
 * Video output of the FPS Booster with "Preload frames" on. The player keeps playing the sound and the clock.
 * While frames are being prepared it also draws the original video here; then the surface is handed to the
 * [PreloadSession]. It goes back to the original video on a seek or when the prepared frames run out, and to
 * the live booster ([Listener.onUnavailable]) when the phone keeps failing to get ahead.
 */
class PreloadSurfaceView(context: Context) : SurfaceView(context), SurfaceHolder.Callback {

    interface Listener {
        fun onStats(stats: BoosterStats)
        fun onUnavailable(reason: String)
    }

    var player: Player? = null
    var listener: Listener? = null

    private val main = Handler(Looper.getMainLooper())
    private var plan: BoosterPlan? = null
    private var aiFusion = false
    /** AI fusion was too heavy to stay ahead with: preload goes on without it. */
    private var fusionDropped = false
    private var session: PreloadSession? = null
    /** The last session, running or stopped: the next one waits for its codecs. */
    private var lastSession: PreloadSession? = null
    private var clock: PreloadClock? = null
    private var startUs = 0L
    private var surfaceReady = false
    /** True: the original video is on the surface. False: the prepared one is (or nothing yet). */
    private var playerAttached = false
    private var presenting = false
    private var waitedMs = 0L
    private val underruns = ArrayDeque<Long>()
    private var statsAtMs = 0L
    private var statsShown = 0L
    private val displaySession = BoosterDisplaySession(context, { findWindow() }, { holder.surface })

    private val restartRunnable = Runnable { startSession() }

    private val playerListener = object : Player.Listener {
        override fun onPositionDiscontinuity(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK || reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT ||
                reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION
            ) restart()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            underruns.clear()
            fusionDropped = false
            restart()
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            onTick()
            main.postDelayed(this, TICK_MS)
        }
    }

    init { holder.addCallback(this) }

    fun configure(plan: BoosterPlan, aiFusion: Boolean) {
        val changed = this.plan?.targetFps != plan.targetFps || this.plan?.quality != plan.quality || this.aiFusion != aiFusion
        this.plan = plan
        this.aiFusion = aiFusion
        if (surfaceReady && changed) {
            underruns.clear()
            fusionDropped = false
            displaySession.start(plan.targetFps)
            restart()
        }
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        surfaceReady = true
        showOriginal()
        player?.addListener(playerListener)
        plan?.let { displaySession.start(it.targetFps) }
        startSession()
        main.post(tick)
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = displaySession.onSurfaceChanged()

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        surfaceReady = false
        main.removeCallbacks(tick)
        main.removeCallbacks(restartRunnable)
        player?.removeListener(playerListener)
        stopSession()
        if (playerAttached) player?.clearVideoSurface(holder.surface)
        playerAttached = false
        displaySession.stop()
    }

    private fun showOriginal() {
        session?.stopPresenting()
        presenting = false
        if (surfaceReady && !playerAttached) {
            player?.setVideoSurface(holder.surface)
            playerAttached = true
        }
    }

    private fun showPrepared(s: PreloadSession) {
        // Blocks until the player's decoder has been told to leave the surface.
        player?.clearVideoSurface(holder.surface)
        playerAttached = false
        presenting = true
        s.startPresenting(holder.surface)
    }

    private fun stopSession() {
        session?.stop()
        session = null
        presenting = false
    }

    /** Debounced, so that scrubbing does not start a session for every step. */
    private fun restart() {
        stopSession()
        showOriginal()
        main.removeCallbacks(restartRunnable)
        main.postDelayed(restartRunnable, 250)
    }

    private fun startSession() {
        val pl = player ?: return
        val p = plan ?: return
        if (!surfaceReady) return
        val uri: Uri = pl.currentMediaItem?.localConfiguration?.uri ?: return
        val positionUs = pl.currentPosition.coerceAtLeast(0L) * 1000L
        startUs = positionUs + PreloadPolicy.LEAD_US
        val newClock = PreloadClock(positionUs)
        stopSession()
        showOriginal()
        var created: PreloadSession? = null
        created = PreloadSession(
            context.applicationContext, uri, p.targetFps, p.quality, aiFusion && !fusionDropped, startUs, newClock, lastSession
        ) { message -> main.post { if (session === created) listener?.onUnavailable(message) } }
        clock = newClock
        session = created
        lastSession = created
        waitedMs = 0
        statsShown = 0
        statsAtMs = SystemClock.elapsedRealtime()
        created.start()
    }

    private fun onTick() {
        val pl = player ?: return
        val s = session ?: return
        val c = clock ?: return
        val positionUs = pl.currentPosition * 1000L
        c.set(positionUs, pl.playbackParameters.speed, pl.isPlaying)

        val readyUs = s.readyUntilUs
        if (presenting) {
            if (PreloadPolicy.ranOut(positionUs, readyUs, s.finished)) {
                if (PreloadPolicy.onUnderrun(underruns, SystemClock.elapsedRealtime())) giveUp() else restart()
                return
            }
        } else if (PreloadPolicy.shouldSwitch(positionUs, startUs, readyUs, s.finished, pl.isPlaying)) {
            showPrepared(s)
        } else if (pl.isPlaying && !s.finished) {
            waitedMs += TICK_MS
            if (waitedMs >= PreloadPolicy.GIVE_UP_MS) {
                giveUp()
                return
            }
        }
        report(s, readyUs - positionUs)
    }

    /** The phone cannot stay ahead: first without AI fusion, and if that fails too, the live booster. */
    private fun giveUp() {
        if (aiFusion && !fusionDropped) {
            fusionDropped = true
            underruns.clear()
            restart()
        } else {
            val speed = session?.generationFps?.toInt() ?: 0
            val reached = if (speed > 0) " (it managed $speed FPS)" else ""
            stopSession()
            listener?.onUnavailable("this phone cannot prepare frames fast enough at ${plan?.targetFps} FPS$reached")
        }
    }

    private fun report(s: PreloadSession, aheadUs: Long) {
        val now = SystemClock.elapsedRealtime()
        if (now - statsAtMs < 1_000) return
        val fps = if (presenting) (s.shown - statsShown) * 1000f / (now - statsAtMs) else s.sourceFps
        statsShown = s.shown
        statsAtMs = now
        val state = if (presenting) "preload" else "preparing"
        val ready = "%.1f s ready".format(aheadUs.coerceAtLeast(0L) / 1_000_000f)
        val speed = if (s.generationFps > 0f) ", generating ${s.generationFps.toInt()} FPS" else ""
        val noFusion = if (fusionDropped) ", AI fusion off" else ""
        listener?.onStats(
            BoosterStats(
                running = true, engine = BoosterEngine.OPTICAL_FLOW, sourceFps = s.sourceFps,
                targetFps = plan?.targetFps ?: 0, renderedFps = fps,
                qualityLabel = "${plan?.quality?.label.orEmpty()} · $state, $ready$speed$noFusion",
                presetLabel = plan?.quality?.label.orEmpty()
            )
        )
    }

    private fun findWindow(): Window? {
        var c: Context? = context
        while (c is ContextWrapper) { if (c is Activity) return c.window; c = c.baseContext }
        return null
    }

    private companion object { const val TICK_MS = 40L }
}

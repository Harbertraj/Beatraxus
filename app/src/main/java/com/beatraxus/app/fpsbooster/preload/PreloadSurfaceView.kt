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
import androidx.media3.ui.AspectRatioFrameLayout
import com.beatraxus.app.fpsbooster.BoosterEngine
import com.beatraxus.app.fpsbooster.BoosterPlan
import com.beatraxus.app.fpsbooster.BoosterStats
import com.beatraxus.app.motionboost.BoosterDisplaySession

/**
 * Video output of the FPS Booster with "Preload frames" on. The player keeps playing the sound and the clock;
 * it gets no video surface, the picture comes from a [PreloadSession]. Playback waits when the prepared frames
 * run out, and hands back to the live booster ([Listener.onUnavailable]) when that keeps happening.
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
    private var session: PreloadSession? = null
    private var clock: PreloadClock? = null
    private var surfaceReady = false
    private var holding = false
    /** Waiting after a start or a seek is expected and does not count against the phone. */
    private var filling = true
    private var resumedByUserAtMs = 0L
    private val underruns = ArrayDeque<Long>()
    private var statsAtMs = 0L
    private var statsShown = 0L
    private val displaySession = BoosterDisplaySession(context, { findWindow() }, { holder.surface })

    private val restartRunnable = Runnable { startSession() }

    private val playerListener = object : Player.Listener {
        override fun onPositionDiscontinuity(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK || reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT) restart()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            underruns.clear()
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
            displaySession.start(plan.targetFps)
            restart()
        }
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        surfaceReady = true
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
        session?.stop()
        // The presenter must let go of the surface before it is gone.
        session?.awaitStopped(1_000)
        session = null
        displaySession.stop()
    }

    /** Debounced, so that scrubbing does not start a session for every step. */
    private fun restart() {
        session?.stop()
        main.removeCallbacks(restartRunnable)
        main.postDelayed(restartRunnable, 250)
    }

    private fun startSession() {
        val pl = player ?: return
        val p = plan ?: return
        if (!surfaceReady) return
        val uri: Uri = pl.currentMediaItem?.localConfiguration?.uri ?: return
        val startUs = pl.currentPosition.coerceAtLeast(0L) * 1000L
        val newClock = PreloadClock(startUs)
        val old = session
        old?.stop()
        var created: PreloadSession? = null
        created = PreloadSession(
            context.applicationContext, uri, holder.surface, p.targetFps, p.quality, aiFusion, startUs, newClock, old
        ) { message -> main.post { if (session === created) listener?.onUnavailable(message) } }
        clock = newClock
        session = created
        filling = true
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
        keepAspect(pl)

        val aheadUs = s.readyUntilUs - positionUs
        val now = SystemClock.elapsedRealtime()
        if (holding) {
            if (pl.playWhenReady) {
                // the user pressed play while we were waiting
                holding = false
                resumedByUserAtMs = now
            } else if (PreloadPolicy.canResume(aheadUs, s.finished)) {
                holding = false
                filling = false
                pl.play()
            }
        } else if (pl.playWhenReady && now - resumedByUserAtMs > 2_000 && PreloadPolicy.shouldHold(aheadUs, s.finished)) {
            if (!filling && PreloadPolicy.onUnderrun(underruns, now)) {
                listener?.onUnavailable("this phone cannot prepare frames fast enough at ${plan?.targetFps} FPS")
                return
            }
            holding = true
            pl.pause()
        }
        if (!s.finished && aheadUs >= PreloadPolicy.RESUME_US) filling = false

        if (now - statsAtMs >= 1_000) {
            val fps = (s.shown - statsShown) * 1000f / (now - statsAtMs)
            statsShown = s.shown
            statsAtMs = now
            listener?.onStats(
                BoosterStats(
                    running = true, engine = BoosterEngine.OPTICAL_FLOW, sourceFps = s.sourceFps,
                    targetFps = plan?.targetFps ?: 0, renderedFps = fps,
                    addedDelayMs = aheadUs.coerceAtLeast(0L) / 1000f,
                    qualityLabel = "${plan?.quality?.label.orEmpty()} · preload", presetLabel = plan?.quality?.label.orEmpty()
                )
            )
        }
    }

    /** Without a video surface the player may not report the picture size: take it from the track. */
    private fun keepAspect(pl: Player) {
        if (pl.videoSize.width > 0) return
        val format = pl.currentTracks.groups.firstOrNull { it.type == androidx.media3.common.C.TRACK_TYPE_VIDEO && it.isSelected }
            ?.getTrackFormat(0) ?: return
        if (format.width <= 0 || format.height <= 0) return
        var ratio = format.width * format.pixelWidthHeightRatio / format.height
        if (format.rotationDegrees == 90 || format.rotationDegrees == 270) ratio = 1f / ratio
        (parent as? AspectRatioFrameLayout)?.setAspectRatio(ratio)
    }

    private fun findWindow(): Window? {
        var c: Context? = context
        while (c is ContextWrapper) { if (c is Activity) return c.window; c = c.baseContext }
        return null
    }

    private companion object { const val TICK_MS = 40L }
}

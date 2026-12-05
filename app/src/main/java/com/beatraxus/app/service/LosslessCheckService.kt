package com.beatraxus.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.beatraxus.app.R
import com.beatraxus.app.features.LosslessCheckRunner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Keeps the "Lossless audio check" alive after the user leaves the app or locks the phone.
 *
 * Why the check used to stop: [LosslessCheckRunner] runs in a plain process-wide coroutine scope. Once the app is in
 * the background with no foreground service (nothing playing), Android 12+ (and ColorOS / OxygenOS even harder)
 * freezes or kills the cached process, and with the screen off the CPU goes to sleep because nothing holds a wake
 * lock. This service puts the process at foreground priority and holds a PARTIAL wake lock while the check runs, then
 * stops itself as soon as the runner reports it is no longer running.
 */
class LosslessCheckService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watcher: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            LosslessCheckRunner.cancel()
            shutdown()
            return START_NOT_STICKY
        }
        ensureChannel()
        val p = LosslessCheckRunner.progress.value
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIFICATION_ID, buildNotification(p), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            } else {
                startForeground(NOTIFICATION_ID, buildNotification(p))
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not start as a foreground service: ${e.message}")
            stopSelf()
            return START_NOT_STICKY
        }
        acquireWakeLock()
        if (watcher == null) {
            watcher = scope.launch {
                LosslessCheckRunner.progress
                    .map { Triple(it.running, it.done, it.total) }
                    .distinctUntilChanged()
                    .collectLatest { (running, _, _) ->
                        if (!running) {
                            // Either the check ended (the runner flips running=false inside its finally block) or
                            // this is the stale state from before the job set it. Wait until the job is really
                            // finished (final flush to disk); a newer progress emission cancels this wait.
                            LosslessCheckRunner.awaitIdle()
                            if (!LosslessCheckRunner.progress.value.running) shutdown()
                        } else {
                            getSystemService(NotificationManager::class.java)
                                ?.notify(NOTIFICATION_ID, buildNotification(LosslessCheckRunner.progress.value))
                        }
                    }
            }
        }
        return START_NOT_STICKY
    }

    /** Android 15+: dataSync services get ~6 h per day; stop cleanly instead of crashing. Progress is saved in
     *  batches, so the next "Check" resumes where this one stopped. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        LosslessCheckRunner.cancel()
        shutdown()
    }

    override fun onDestroy() {
        releaseWakeLock()
        scope.cancel()
        super.onDestroy()
    }

    private fun shutdown() {
        releaseWakeLock()
        try { stopForeground(STOP_FOREGROUND_REMOVE) } catch (_: Exception) {}
        stopSelf()
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(PowerManager::class.java) ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Beatraxus:LosslessCheck").apply {
            setReferenceCounted(false)
            acquire(MAX_WAKE_LOCK_MS) // safety net; released as soon as the check ends
        }
    }

    private fun releaseWakeLock() {
        try { wakeLock?.takeIf { it.isHeld }?.release() } catch (_: Exception) {}
        wakeLock = null
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Lossless audio check", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    private fun buildNotification(p: LosslessCheckRunner.Progress): Notification {
        val cancel = PendingIntent.getService(
            this, 2, Intent(this, LosslessCheckService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val openApp = packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(this, 3, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        val b = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_search_notification)
            .setContentTitle("Checking lossless files")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .addAction(0, "Cancel", cancel)
        if (openApp != null) b.setContentIntent(openApp)
        if (p.total > 0) {
            val pct = (p.done * 100 / p.total).coerceIn(0, 100)
            b.setContentText("${p.done} / ${p.total}  ·  $pct%")
            b.setProgress(p.total, p.done, false)
        } else {
            b.setProgress(0, 0, true)
        }
        return b.build()
    }

    companion object {
        private const val TAG = "LosslessCheckService"
        private const val CHANNEL_ID = "lossless_check"
        private const val NOTIFICATION_ID = 7422
        private const val ACTION_CANCEL = "com.beatraxus.app.action.CANCEL_LOSSLESS_CHECK"
        private const val MAX_WAKE_LOCK_MS = 6L * 60 * 60 * 1000

        /** Best effort: background-start limits can forbid it (e.g. an auto-check fired while the app is in the
         *  background); the check still runs, it just isn't protected from the system in that case. */
        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, LosslessCheckService::class.java))
            } catch (e: Exception) {
                Log.w(TAG, "Foreground service not started: ${e.message}")
            }
        }
    }
}

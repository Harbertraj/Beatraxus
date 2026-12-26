package com.beatraxus.app.smoothexport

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
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.beatraxus.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Keeps the conversion alive outside the app and shows its progress in the notification shade. */
class SmoothExportService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watcher: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            SmoothExportManager.cancel()
            return START_NOT_STICKY
        }
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Smooth video upgrade", NotificationManager.IMPORTANCE_LOW))
        }
        val first = build(SmoothExportManager.state.value)
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICATION_ID, first, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            else startForeground(NOTIFICATION_ID, first)
        } catch (e: Exception) {
            Log.w(TAG, "Could not start as a foreground service: ${e.message}")
            stopSelf()
            return START_NOT_STICKY
        }
        watcher?.cancel()
        watcher = scope.launch {
            SmoothExportManager.state.collect { state ->
                if (state is SmoothExportManager.State.Running) {
                    nm.notify(NOTIFICATION_ID, build(state))
                } else {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    // the result gets its own, dismissible notification
                    if (state != null) nm.notify(RESULT_ID, build(state))
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    /** Android 15+: dataSync services have a time limit; stop cleanly when it is reached. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        SmoothExportManager.cancel()
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun build(state: SmoothExportManager.State?): Notification {
        val b = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_search_notification)
            .setOnlyAlertOnce(true)
        packageManager.getLaunchIntentForPackage(packageName)?.let {
            b.setContentIntent(PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE))
        }
        when (state) {
            is SmoothExportManager.State.Running -> {
                val percent = (state.progress * 100).toInt()
                val cancel = PendingIntent.getService(
                    this, 1, Intent(this, SmoothExportService::class.java).setAction(ACTION_CANCEL),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                b.setContentTitle("${state.stage.label} · ${state.targetFps} FPS · $percent%")
                    .setContentText("${state.title} · ${ExportMath.formatEta(state.etaSeconds)}")
                    .setProgress(100, percent, false)
                    .setOngoing(true)
                    .addAction(0, "Cancel", cancel)
            }
            is SmoothExportManager.State.Done -> b.setContentTitle("Your ${state.targetFps} FPS video is ready ✨")
                .setContentText("Saved in Movies/Beatraxus: ${state.fileName}").setAutoCancel(true)
            is SmoothExportManager.State.Failed -> b.setContentTitle("Upgrade failed")
                .setContentText("${state.title}: ${state.reason}").setAutoCancel(true)
            null -> b.setContentTitle("Smooth video upgrade")
        }
        return b.build()
    }

    companion object {
        private const val TAG = "SmoothExportService"
        private const val CHANNEL_ID = "smooth_export"
        private const val NOTIFICATION_ID = 7431
        private const val RESULT_ID = 7432
        private const val ACTION_CANCEL = "com.beatraxus.app.action.CANCEL_SMOOTH_EXPORT"

        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, SmoothExportService::class.java))
            } catch (e: Exception) {
                Log.w(TAG, "Foreground service not started: ${e.message}")
            }
        }
    }
}

package com.example.data.ops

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
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Foreground dataSync service keeping active file, archive, and remote transfers alive
 * when the app is minimized or hidden to the background. Exposes Pause/Resume and Cancel actions.
 */
class FileOperationService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observerJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE_PAUSE -> {
                intent.getStringExtra(EXTRA_JOB_ID)?.let { jobId ->
                    OperationQueueManager.togglePause(jobId)
                }
            }
            ACTION_CANCEL_JOB -> {
                intent.getStringExtra(EXTRA_JOB_ID)?.let { jobId ->
                    OperationQueueManager.cancelJob(jobId)
                }
            }
            ACTION_STOP -> {
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }
        }

        val active = OperationQueueManager.primaryActiveJob()
        if (active == null) {
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        val started = runCatching { startForegroundCompat(buildNotification(active)) }
            .onFailure { err ->
                OperationLog.error("OpsService", "Failed to start foreground notification service", err)
            }
            .isSuccess
        if (!started) {
            stopSelf()
            return START_NOT_STICKY
        }
        OperationLog.debug("OpsService", "Foreground service active", detail = "job=${active.kind}:${active.title}")
        startObservingQueue()
        return START_NOT_STICKY
    }

    private fun startObservingQueue() {
        if (observerJob?.isActive == true) return
        observerJob = scope.launch {
            OperationQueueManager.jobs.collectLatest {
                val active = OperationQueueManager.primaryActiveJob()
                if (active == null) {
                    stopForegroundCompat()
                    stopSelf()
                } else {
                    val nm = getSystemService(NotificationManager::class.java)
                    runCatching { nm?.notify(NOTIFICATION_ID, buildNotification(active)) }
                }
            }
        }
    }

    private fun buildNotification(job: OperationJobItem): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            100,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(
                if (job.status == OperationJobStatus.PAUSED) "Paused · ${job.title}" else job.title
            )
            .setContentText(job.detail)
            .setContentIntent(openPending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setProgress(
                100,
                (job.progressFraction * 100f).toInt().coerceIn(0, 100),
                job.isIndeterminate
            )

        if (job.canPause) {
            val pauseIntent = Intent(this, FileOperationService::class.java).apply {
                action = ACTION_TOGGLE_PAUSE
                putExtra(EXTRA_JOB_ID, job.id)
            }
            val pausePending = PendingIntent.getService(
                this,
                101,
                pauseIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val label = if (job.status == OperationJobStatus.PAUSED) "Resume" else "Pause"
            builder.addAction(0, label, pausePending)
        }

        if (job.canCancel) {
            val cancelIntent = Intent(this, FileOperationService::class.java).apply {
                action = ACTION_CANCEL_JOB
                putExtra(EXTRA_JOB_ID, job.id)
            }
            val cancelPending = PendingIntent.getService(
                this,
                102,
                cancelIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Cancel", cancelPending)
        }

        val activeCount = OperationQueueManager.activeCount()
        if (activeCount > 1) {
            builder.setSubText("$activeCount active jobs")
        }

        return builder.build()
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            }
            startForeground(NOTIFICATION_ID, notification, type)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun stopForegroundCompat() {
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "File Operations",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows progress, pause, and cancel controls for active file and archive jobs."
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        observerJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "panevault_file_ops"
        const val NOTIFICATION_ID = 4201
        const val ACTION_TOGGLE_PAUSE = "com.aistudio.panevault.xktqrm.ops.TOGGLE_PAUSE"
        const val ACTION_CANCEL_JOB = "com.aistudio.panevault.xktqrm.ops.CANCEL_JOB"
        const val ACTION_STOP = "com.aistudio.panevault.xktqrm.ops.STOP"
        const val EXTRA_JOB_ID = "extra_job_id"

        fun syncWithQueue(context: Context, enabled: Boolean = true) {
            val appCtx = context.applicationContext
            val hasActive = enabled && OperationQueueManager.activeCount() > 0
            runCatching {
                val intent = Intent(appCtx, FileOperationService::class.java)
                if (hasActive) {
                    ContextCompat.startForegroundService(appCtx, intent)
                } else {
                    appCtx.stopService(intent)
                }
            }.onFailure { err ->
                OperationLog.warn("OpsService", "syncWithQueue failed", err.message)
            }
        }
    }
}

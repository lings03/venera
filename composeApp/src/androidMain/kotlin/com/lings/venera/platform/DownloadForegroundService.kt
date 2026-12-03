package com.lings.venera.platform

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.lings.venera.shared.R

class DownloadForegroundService : Service() {
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        wakeLock =
            (getSystemService(POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "$packageName:downloads")
                .apply { acquire() }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        val title = intent?.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { applicationLabel() }
        val completed = intent?.getLongExtra(EXTRA_COMPLETED, 0L) ?: 0L
        val total = intent?.getLongExtra(EXTRA_TOTAL, 0L) ?: 0L
        val queued = intent?.getIntExtra(EXTRA_QUEUED, 1)?.coerceAtLeast(1) ?: 1
        val speed = intent?.getLongExtra(EXTRA_SPEED, 0L) ?: 0L
        val maximum = if (total > Int.MAX_VALUE) SCALED_PROGRESS_MAX else total.toInt()
        val progress =
            when {
                total <= 0L -> {
                    0
                }

                total > Int.MAX_VALUE -> {
                    ((completed.coerceAtMost(total).toDouble() / total) * SCALED_PROGRESS_MAX).toInt()
                }

                else -> {
                    completed.coerceAtMost(total).toInt()
                }
            }
        val content =
            buildString {
                if (total > 0) {
                    append("$completed/$total")
                } else {
                    append(getString(R.string.download_preparing))
                }
                if (speed > 0) append(" · ${formatBytes(speed)}/s")
                if (queued > 1) append(" · +${queued - 1}")
            }
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        val pendingIntent =
            launchIntent?.let { value ->
                PendingIntent.getActivity(
                    this,
                    0,
                    value.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            }
        val notification =
            NotificationCompat
                .Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .setContentText(content)
                .setOnlyAlertOnce(true)
                .setOngoing(true)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .setContentIntent(pendingIntent)
                .setLiveUpdateProgress(maximum, progress, total <= 0)
                .build()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        wakeLock?.takeIf(PowerManager.WakeLock::isHeld)?.release()
        wakeLock = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val channel =
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.download_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.download_channel_description)
                setShowBadge(false)
            }
        manager.createNotificationChannel(channel)
    }

    private fun applicationLabel(): String = applicationInfo.loadLabel(packageManager).toString()

    private fun formatBytes(bytes: Long): String =
        when {
            bytes >= 1_073_741_824L -> "${formatOneDecimal(bytes / 1_073_741_824.0)} GB"
            bytes >= 1_048_576L -> "${formatOneDecimal(bytes / 1_048_576.0)} MB"
            bytes >= 1_024L -> "${formatOneDecimal(bytes / 1_024.0)} KB"
            else -> "$bytes B"
        }

    private fun formatOneDecimal(value: Double): String = ((value * 10).toLong() / 10.0).toString()

    companion object {
        const val EXTRA_TITLE = "title"
        const val EXTRA_COMPLETED = "completed"
        const val EXTRA_TOTAL = "total"
        const val EXTRA_QUEUED = "queued"
        const val EXTRA_SPEED = "speed"

        private const val CHANNEL_ID = "comic_downloads"
        private const val NOTIFICATION_ID = 21_041
        private const val SCALED_PROGRESS_MAX = 10_000
    }
}

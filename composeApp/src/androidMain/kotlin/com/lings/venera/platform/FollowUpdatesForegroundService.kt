package com.lings.venera.platform

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.lings.venera.core.AppLogger
import com.lings.venera.data.FollowUpdatesTaskPhase
import com.lings.venera.data.FollowUpdatesTaskState
import com.lings.venera.shared.R
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds

/** Owns the foreground lifetime, not the scan. The process-owned coordinator owns cancellation. */
class FollowUpdatesForegroundService : Service() {
    private var token: String? = null
    private var finished = false
    private var terminalNotified = false
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.follow_updates_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply { setShowBadge(false) },
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            val request = synchronized(lock) { active?.takeIf { it.token == intent.getStringExtra(EXTRA_TOKEN) } }
            if (request != null) {
                request.onStop(null)
            } else if (token == null) {
                stopSelf(startId)
            }
            return START_NOT_STICKY
        }
        val requestedToken = intent?.getStringExtra(EXTRA_TOKEN)
        val request = synchronized(lock) { active?.takeIf { it.token == requestedToken } }
        if (request == null && synchronized(lock) { service === this && active?.token == token && !finished }) {
            // A replacement is already foreground. A late old start must not reset its progress.
            return START_NOT_STICKY
        }
        if (request != null) {
            token = request.token
            terminalNotified = false
        }
        // Even an already-cancelled startForegroundService request must be acknowledged promptly.
        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification(FollowUpdatesTaskState(phase = FollowUpdatesTaskPhase.Starting)),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
            if (request == null) {
                // A cancelled start can arrive after a replacement has been requested. It must
                // acknowledge foreground startup without stopping the replacement's service.
                if (synchronized(lock) { active == null }) finish(null, startId)
            } else {
                finished = false
                wakeLock =
                    (getSystemService(POWER_SERVICE) as PowerManager)
                        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "$packageName:follow-updates")
                        .apply { acquire(6 * 60 * 60 * 1000L) }
                synchronized(lock) { service = this }
                request.ready.complete(Unit)
            }
        } catch (exception: Exception) {
            request?.ready?.completeExceptionally(exception)
            if (request != null || synchronized(lock) { active == null }) finish(null, startId)
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onTimeout(startId: Int, fgsType: Int) {
        val request = synchronized(lock) { active?.takeIf { it.token == token } }
        val reason = getString(R.string.follow_updates_timeout)
        request?.onStop?.invoke(reason)
        // Android allows only seconds here; do not wait for a remote request or coroutine cleanup.
        finish(FollowUpdatesTaskState(phase = FollowUpdatesTaskPhase.Failed, error = reason))
    }

    override fun onDestroy() {
        val interrupted =
            synchronized(lock) {
                if (service === this) service = null
                if (!finished) active?.takeIf { it.token == token } else null
            }
        if (interrupted != null) {
            val reason = getString(R.string.follow_updates_interrupted)
            interrupted.onStop(reason)
            postResult(FollowUpdatesTaskState(phase = FollowUpdatesTaskPhase.Failed, error = reason))
        }
        releaseWakeLock()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun render(status: FollowUpdatesTaskState) {
        if (!finished) postNotification(NOTIFICATION_ID, status)
    }

    private fun finish(status: FollowUpdatesTaskState?, startId: Int? = null) {
        finished = true
        releaseWakeLock()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        try {
            if (status != null) postResult(status)
        } finally {
            if (startId == null) stopSelf() else stopSelf(startId)
        }
    }

    private fun postResult(status: FollowUpdatesTaskState) {
        if (terminalNotified) return
        terminalNotified = true
        postNotification(RESULT_NOTIFICATION_ID, status)
    }

    @SuppressLint("MissingPermission") // areNotificationsEnabled covers denied POST_NOTIFICATIONS.
    private fun postNotification(id: Int, status: FollowUpdatesTaskState) {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (!manager.areNotificationsEnabled()) return
        runCatching { manager.notify(id, notification(status)) }.onFailure { throwable ->
            AppLogger.warning("FollowUpdates", "Could not post notification", throwable)
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
    }

    private fun notification(status: FollowUpdatesTaskState): Notification {
        val activeState = status.isActive
        val progress = followUpdatesNotificationProgress(status.progress?.current, status.progress?.total)
        val report = status.report
        val title = getString(R.string.follow_updates_title)
        val text =
            when (status.phase) {
                FollowUpdatesTaskPhase.Starting, FollowUpdatesTaskPhase.Idle -> {
                    getString(R.string.follow_updates_preparing)
                }

                FollowUpdatesTaskPhase.Running -> {
                    status.progress?.let {
                        getString(R.string.follow_updates_progress, it.current, it.total)
                    } ?: getString(R.string.follow_updates_preparing)
                }

                FollowUpdatesTaskPhase.Cancelling -> {
                    getString(R.string.follow_updates_cancelling)
                }

                FollowUpdatesTaskPhase.Completed -> {
                    getString(
                        R.string.follow_updates_complete,
                        report?.checked ?: 0,
                        report?.updated ?: 0,
                        report?.failed ?: 0,
                    )
                }

                FollowUpdatesTaskPhase.Cancelled -> {
                    getString(R.string.follow_updates_cancelled)
                }

                FollowUpdatesTaskPhase.Failed -> {
                    getString(R.string.follow_updates_failed)
                }
            }
        val launch =
            packageManager.getLaunchIntentForPackage(packageName)?.apply {
                action = Intent.ACTION_VIEW
                data = "venera://follow-updates".toUri()
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
        val contentIntent =
            launch?.let {
                PendingIntent.getActivity(
                    this,
                    NOTIFICATION_ID,
                    it,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            }
        val taskToken = synchronized(lock) { active?.token } ?: token
        val cancelIntent =
            PendingIntent.getService(
                this,
                NOTIFICATION_ID,
                Intent(this, FollowUpdatesForegroundService::class.java)
                    .setAction(ACTION_CANCEL)
                    .setData("venera-internal://follow-updates/cancel/$taskToken".toUri())
                    .putExtra(EXTRA_TOKEN, taskToken),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val builder =
            NotificationCompat
                .Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(contentIntent)
                .setOngoing(activeState)
                .setAutoCancel(!activeState)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        if (activeState) {
            builder
                .setLiveUpdateProgress(100, progress.value, progress.indeterminate)
                .addAction(0, getString(R.string.follow_updates_cancel), cancelIntent)
        }
        return builder.build()
    }

    companion object {
        const val CHANNEL_ID = "follow_updates"
        private const val NOTIFICATION_ID = 21_042
        private const val RESULT_NOTIFICATION_ID = 21_043
        private const val ACTION_CANCEL = "com.lings.venera.CANCEL_FOLLOW_UPDATES"
        private const val EXTRA_TOKEN = "follow_updates_token"
        private val lock = Any()
        private var active: Request? = null
        private var service: FollowUpdatesForegroundService? = null
        private val main = Handler(Looper.getMainLooper())

        private class Request(
            val token: String,
            val onStop: (String?) -> Unit,
        ) {
            val ready = CompletableDeferred<Unit>()
            var latestState: FollowUpdatesTaskState? = null
            var updateQueued = false
        }

        suspend fun begin(context: Context, onStop: (String?) -> Unit) =
            withContext(Dispatchers.Main.immediate) {
                val request = Request(UUID.randomUUID().toString(), onStop)
                synchronized(lock) {
                    check(active == null) { "An update check is already running" }
                    active = request
                }
                try {
                    val manager = context.getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                    manager.cancel(RESULT_NOTIFICATION_ID)
                    ContextCompat.startForegroundService(
                        context,
                        Intent(context, FollowUpdatesForegroundService::class.java)
                            .putExtra(EXTRA_TOKEN, request.token),
                    )
                    withTimeout(10_000.milliseconds) { request.ready.await() }
                } catch (exception: Exception) {
                    synchronized(lock) { if (active === request) active = null }
                    context.stopService(Intent(context, FollowUpdatesForegroundService::class.java))
                    if (exception is TimeoutCancellationException) {
                        throw IllegalStateException(context.getString(R.string.follow_updates_start_failed), exception)
                    }
                    throw exception
                }
            }

        fun update(status: FollowUpdatesTaskState) {
            val request =
                synchronized(lock) {
                    val request = active ?: return
                    request.latestState = status
                    if (request.updateQueued) return
                    request.updateQueued = true
                    request
                }
            // Coalesce fast source responses to avoid flooding the notification manager.
            main.postDelayed({
                val update =
                    synchronized(lock) {
                        request.updateQueued = false
                        val target = service?.takeIf { active === request && it.token == request.token }
                        target?.let { it to request.latestState }
                    }
                update?.second?.let { update.first.render(it) }
            }, 250)
        }

        suspend fun end(context: Context, status: FollowUpdatesTaskState) =
            withContext(Dispatchers.Main.immediate) {
                val request = synchronized(lock) { active.also { active = null } } ?: return@withContext
                val target = synchronized(lock) { service?.takeIf { it.token == request.token } }
                if (target != null) {
                    target.finish(status)
                } else if (synchronized(lock) { active == null }) {
                    context.stopService(Intent(context, FollowUpdatesForegroundService::class.java))
                }
            }
    }
}

internal data class FollowUpdatesNotificationProgress(
    val value: Int,
    val indeterminate: Boolean,
)

internal fun followUpdatesNotificationProgress(current: Int?, total: Int?): FollowUpdatesNotificationProgress =
    if (current == null || total == null || total <= 0) {
        FollowUpdatesNotificationProgress(0, true)
    } else {
        FollowUpdatesNotificationProgress(((current.coerceIn(0, total).toLong() * 100) / total).toInt(), false)
    }

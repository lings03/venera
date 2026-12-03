package com.lings.venera.platform

import android.os.Build
import androidx.core.app.NotificationCompat

/** Keep a normal progress notification on older devices; promotion is controlled by the system. */
internal fun NotificationCompat.Builder.setLiveUpdateProgress(
    maximum: Int,
    progress: Int,
    indeterminate: Boolean,
): NotificationCompat.Builder =
    apply {
        val total = maximum.coerceAtLeast(1)
        val current = progress.coerceIn(0, total)
        setProgress(total, current, indeterminate)
        setShowWhen(false)
        if (Build.VERSION.SDK_INT >= 36) {
            setRequestPromotedOngoing(true)
            setShortCriticalText(if (indeterminate) null else "${current.toLong() * 100 / total}%")
            setStyle(
                NotificationCompat
                    .ProgressStyle()
                    .addProgressSegment(NotificationCompat.ProgressStyle.Segment(total))
                    .setProgress(current)
                    .setProgressIndeterminate(indeterminate),
            )
        }
    }

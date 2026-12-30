package com.quietshield.app.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.quietshield.app.MainActivity
import com.quietshield.app.R
import com.quietshield.app.engine.Verdict

/**
 * The silent post-block summary.
 *
 * Android's own "missed call" alert is suppressed for rejected calls
 * (`setSkipNotification(true)`), so this low-importance, soundless notification
 * is the only trace — tapping it opens the caller report.
 */
class BlockNotifier(private val context: Context) {

    fun ensureChannel() {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notif_channel_blocks_name),
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            description = context.getString(R.string.notif_channel_blocks_desc)
            setShowBadge(true)
            enableVibration(false)
            setSound(null, null)
        }
        manager.createNotificationChannel(channel)
    }

    fun notify(entry: CallLogEntry) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return

        val titleRes = when {
            entry.verdict == Verdict.REJECT -> R.string.notif_blocked_title
            entry.verdict == Verdict.SILENCE -> R.string.notif_silenced_title
            else -> R.string.notif_warned_title
        }
        val caller = entry.displayName?.takeIf { it.isNotEmpty() }
            ?: entry.displayNumber.takeIf { it.isNotEmpty() }
            ?: context.getString(R.string.report_unknown_caller)

        val contentIntent = PendingIntent.getActivity(
            context,
            entry.id.hashCode(),
            MainActivity.intent(context, entry.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_shield)
            .setContentTitle(context.getString(titleRes))
            .setContentText(context.getString(R.string.notif_body, caller, entry.riskScore))
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setSilent(true)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(contentIntent)
            .build()

        try {
            manager.notify(entry.id.hashCode(), notification)
        } catch (e: SecurityException) {
            // POST_NOTIFICATIONS was denied; the log entry is still recorded.
        }
    }

    companion object {
        const val CHANNEL_ID = "quiet_blocks"
    }
}

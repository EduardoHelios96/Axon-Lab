package com.example.core.notify

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.R

/**
 * Offline BroadcastReceiver displaying a bilingual daily cognitive streak reminder.
 */
class DailyReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (!DailyReminderScheduler.hasNotificationPermission(context)) return

        val isSpanish = intent?.getBooleanExtra(DailyReminderScheduler.EXTRA_IS_SPANISH, true) ?: true
        DailyReminderScheduler.ensureChannel(context, isSpanish)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (isSpanish) "AXON-LAB · Protocolo diario" else "AXON-LAB · Daily protocol"
        val body = if (isSpanish) {
            "5 min para mantener viva tu racha."
        } else {
            "5 min to keep your streak alive."
        }

        val notification = NotificationCompat.Builder(context, DailyReminderScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_axon)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(
                DailyReminderScheduler.NOTIFICATION_ID,
                notification
            )
        }
    }
}

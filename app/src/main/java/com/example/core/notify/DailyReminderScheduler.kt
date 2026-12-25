package com.example.core.notify

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import java.util.Calendar

/**
 * Offline daily reminder scheduler backed by AlarmManager.setInexactRepeating
 * (zero SCHEDULE_EXACT_ALARM permission bloat, safe across API 26–35).
 */
object DailyReminderScheduler {

    const val CHANNEL_ID = "axon_daily_reminder"
    const val NOTIFICATION_ID = 1004
    const val EXTRA_IS_SPANISH = "extra_is_spanish"
    private const val REQUEST_CODE = 2004

    fun ensureChannel(context: Context, isSpanish: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val name = if (isSpanish) "Recordatorio diario" else "Daily reminder"
        val description = if (isSpanish) {
            "Aviso diario offline para tu protocolo cognitivo de 5 min."
        } else {
            "Offline daily nudge for your 5-min cognitive protocol."
        }
        val channel = NotificationChannel(
            CHANNEL_ID,
            name,
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            this.description = description
        }
        manager.createNotificationChannel(channel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun schedule(
        context: Context,
        hour: Int,
        minute: Int,
        isSpanish: Boolean
    ) {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        ensureChannel(context, isSpanish)

        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val pendingIntent = buildPendingIntent(context, isSpanish)
        val triggerAtMs = nextTriggerTimeMillis(safeHour, safeMinute)

        alarmManager.setInexactRepeating(
            AlarmManager.RTC_WAKEUP,
            triggerAtMs,
            AlarmManager.INTERVAL_DAY,
            pendingIntent
        )
    }

    fun cancel(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val pendingIntent = buildPendingIntent(context, isSpanish = true)
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    fun nextTriggerTimeMillis(
        hour: Int,
        minute: Int,
        nowMs: Long = System.currentTimeMillis()
    ): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= nowMs) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return cal.timeInMillis
    }

    private fun buildPendingIntent(context: Context, isSpanish: Boolean): PendingIntent {
        val intent = Intent(context, DailyReminderReceiver::class.java).apply {
            putExtra(EXTRA_IS_SPANISH, isSpanish)
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

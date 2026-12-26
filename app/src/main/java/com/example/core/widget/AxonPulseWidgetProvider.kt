package com.example.core.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.core.data.LabPreferencesRepository
import com.example.core.engine.CalibrationEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.util.Locale

/**
 * Zero-dependency home screen widget using standard AppWidgetProvider + RemoteViews.
 * No Jetpack Glance, WorkManager, or network calls.
 */
class AxonPulseWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        Thread {
            try {
                AxonWidgetUpdater.updateWidgetsSync(context, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }.start()
    }

    companion object {
        const val EXTRA_LAUNCH_ACTION = "com.example.axon.EXTRA_LAUNCH_ACTION"
        const val ACTION_ROULETTE = "ROULETTE"
        const val ACTION_BLIND_SPOT = "BLIND_SPOT"
        const val ACTION_DASHBOARD = "DASHBOARD"
        const val ACTION_DAILY_5M = "DAILY_5M"
    }
}

object AxonWidgetUpdater {

    fun updateAll(context: Context) {
        runCatching {
            val appCtx = context.applicationContext
            val manager = AppWidgetManager.getInstance(appCtx) ?: return
            val component = ComponentName(appCtx, AxonPulseWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            updateWidgetsSync(appCtx, manager, ids)
        }
    }

    internal fun updateWidgetsSync(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (appWidgetIds.isEmpty()) return
        val snapshot = runCatching {
            runBlocking {
                LabPreferencesRepository(context.applicationContext).stateFlow.first()
            }
        }.getOrNull()

        val isSpanish = snapshot?.language?.isSpanish ?: true
        val streak = snapshot?.streakDays ?: 0
        val streakLabel = if (isSpanish) {
            if (streak == 1) "1 día" else "$streak días"
        } else {
            if (streak == 1) "1 day" else "$streak days"
        }

        val calRecords = snapshot?.calibrationRecords.orEmpty()
        val brier = if (calRecords.size >= 3) CalibrationEngine.brierScore(calRecords) else null
        val brierText = brier?.let { String.format(Locale.US, "%.3f", it) } ?: "—"
        val hasBlindSpot = CalibrationEngine.extractBlindSpots(calRecords).isNotEmpty()

        val rouletteLabel = if (isSpanish) "Ruleta 3m" else "Roulette 3m"
        val blindSpotLabel = if (hasBlindSpot) {
            if (isSpanish) "Punto Ciego" else "Blind Spot"
        } else {
            if (isSpanish) "Panel" else "Dashboard"
        }
        val blindSpotAction = if (hasBlindSpot) {
            AxonPulseWidgetProvider.ACTION_BLIND_SPOT
        } else {
            AxonPulseWidgetProvider.ACTION_DASHBOARD
        }

        val rootIntent = buildLaunchPendingIntent(context, AxonPulseWidgetProvider.ACTION_DASHBOARD, 100)
        val rouletteIntent = buildLaunchPendingIntent(context, AxonPulseWidgetProvider.ACTION_ROULETTE, 101)
        val blindSpotIntent = buildLaunchPendingIntent(context, blindSpotAction, 102)

        for (widgetId in appWidgetIds) {
            runCatching {
                val views = RemoteViews(context.packageName, R.layout.widget_axon_pulse).apply {
                    setTextViewText(R.id.widget_streak_text, streakLabel)
                    setTextViewText(R.id.widget_brier_value, brierText)
                    setTextViewText(R.id.widget_btn_roulette, rouletteLabel)
                    setTextViewText(R.id.widget_btn_blindspot, blindSpotLabel)
                    setOnClickPendingIntent(R.id.widget_root, rootIntent)
                    setOnClickPendingIntent(R.id.widget_btn_roulette, rouletteIntent)
                    setOnClickPendingIntent(R.id.widget_btn_blindspot, blindSpotIntent)
                }
                appWidgetManager.updateAppWidget(widgetId, views)
            }
        }
    }

    private fun buildLaunchPendingIntent(
        context: Context,
        launchAction: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AxonPulseWidgetProvider.EXTRA_LAUNCH_ACTION, launchAction)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

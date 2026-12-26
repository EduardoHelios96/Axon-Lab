package com.example.core.tile

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.MainActivity
import com.example.core.widget.AxonPulseWidgetProvider
import java.util.Locale

/**
 * Offline Quick Settings Tile launching AXON-LAB's 3-minute Anti-Autopilot Roulette.
 * API 34+ compliant: uses immutable PendingIntent + unlockAndRun { startActivityAndCollapse(pi) }.
 */
class AxonQuickTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        val tile = qsTile ?: return
        val isSpanish = Locale.getDefault().language.lowercase().startsWith("es")
        tile.label = if (isSpanish) "Ruleta 3m" else "AXON 3m"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (isSpanish) "Anti-Autopiloto" else "Anti-Autopilot"
        }
        tile.state = Tile.STATE_INACTIVE
        tile.updateTile()
    }

    override fun onClick() {
        super.onClick()
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AxonPulseWidgetProvider.EXTRA_LAUNCH_ACTION, AxonPulseWidgetProvider.ACTION_ROULETTE)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                REQUEST_CODE_QS_TILE,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            unlockAndRun {
                startActivityAndCollapse(pendingIntent)
            }
        } else {
            unlockAndRun {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(launchIntent)
            }
        }
    }

    private companion object {
        const val REQUEST_CODE_QS_TILE = 204
    }
}

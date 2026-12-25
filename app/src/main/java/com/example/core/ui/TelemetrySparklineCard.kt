package com.example.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.core.engine.DailyTelemetryPoint
import com.example.core.engine.FatigueReason
import com.example.core.engine.FatigueStatus
import com.example.ui.theme.LabAmber
import com.example.ui.theme.LabCyan
import com.example.ui.theme.LabEmerald
import kotlin.math.roundToInt

/**
 * 7-day Accuracy vs. Reaction Time (ms) mini sparkline card with fatigue warning banner.
 * Handles 1-2 session fallback gracefully with centered data points and clean axis labels.
 * Zero heap allocations inside Canvas DrawScope.
 */
@Composable
fun TelemetrySparklineCard(
    points: List<DailyTelemetryPoint>,
    fatigue: FatigueStatus,
    isSpanish: Boolean,
    modifier: Modifier = Modifier
) {
    val accPath = remember { Path() }
    val rtPath = remember { Path() }
    val accStroke = remember { Stroke(width = 2.6f, cap = StrokeCap.Round) }
    val rtStroke = remember { Stroke(width = 2.2f, cap = StrokeCap.Round) }
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val maxRt = remember(points) { (points.mapNotNull { it.avgReactionMs }.maxOrNull() ?: 1200).coerceAtLeast(600) }
    val activeIndices = remember(points) { points.indices.filter { points[it].sessionCount > 0 } }
    val hasData = activeIndices.isNotEmpty()
    val latestAcc = remember(points) { points.lastOrNull { it.sessionCount > 0 }?.avgAccuracyPercent?.roundToInt() }
    val latestRt = remember(points) { points.lastOrNull { it.avgReactionMs != null }?.avgReactionMs }
    val sparseMode = activeIndices.size in 1..2

    val leftAxisLabel = remember(sparseMode, isSpanish) {
        if (sparseMode) {
            if (isSpanish) "Base" else "Base"
        } else {
            if (isSpanish) "D-6" else "D-6"
        }
    }
    val midAxisLabel = remember(activeIndices.size, isSpanish) {
        when (activeIndices.size) {
            1 -> if (isSpanish) "Sesión 1" else "Session 1"
            2 -> if (isSpanish) "1–2 días" else "1–2 days"
            else -> if (isSpanish) "D-3" else "D-3"
        }
    }
    val rightAxisLabel = remember(isSpanish) { if (isSpanish) "Hoy" else "Today" }

    LabSurfaceCard(modifier = modifier.fillMaxWidth(), borderColor = LabEmerald.copy(alpha = 0.30f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isSpanish) "TELEMETRÍA 7 DÍAS · PRECISIÓN / RT" else "7-DAY TELEMETRY · ACC / RT",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (hasData) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${latestAcc ?: 0}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = LabEmerald
                    )
                    Text(
                        text = if (latestRt != null) "${latestRt}ms" else "—",
                        style = MaterialTheme.typography.labelSmall,
                        color = LabCyan
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Clean Y-axis fallback bounds
            Column(
                modifier = Modifier.width(38.dp).height(68.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text("100%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f))
                Text("${maxRt}ms", style = MaterialTheme.typography.labelSmall, color = LabCyan.copy(alpha = 0.72f))
            }

            Spacer(modifier = Modifier.width(4.dp))

            Canvas(modifier = Modifier.weight(1f).height(68.dp)) {
                val w = size.width
                val h = size.height
                val padX = 12f
                val padY = 10f
                val usableW = (w - padX * 2f).coerceAtLeast(1f)
                val usableH = (h - padY * 2f).coerceAtLeast(1f)

                drawLine(gridColor, Offset(padX, padY), Offset(w - padX, padY), strokeWidth = 1f)
                drawLine(gridColor, Offset(padX, h * 0.5f), Offset(w - padX, h * 0.5f), strokeWidth = 1f)
                drawLine(gridColor, Offset(padX, h - padY), Offset(w - padX, h - padY), strokeWidth = 1f)

                if (activeIndices.isEmpty()) return@Canvas

                fun xForActivePos(slot: Int, indexInPoints: Int): Float {
                    return when {
                        activeIndices.size == 1 -> w * 0.5f
                        activeIndices.size == 2 -> if (slot == 0) padX + usableW * 0.30f else padX + usableW * 0.70f
                        points.size < 2 -> w * 0.5f
                        else -> padX + (indexInPoints.toFloat() / (points.size - 1).toFloat()) * usableW
                    }
                }

                accPath.reset()
                var accStarted = false
                for (slot in activeIndices.indices) {
                    val idx = activeIndices[slot]
                    val p = points[idx]
                    val x = xForActivePos(slot, idx)
                    val y = (h - padY) - ((p.avgAccuracyPercent / 100.0).toFloat().coerceIn(0f, 1f) * usableH)
                    if (!accStarted) {
                        accPath.moveTo(x, y)
                        accStarted = true
                    } else {
                        accPath.lineTo(x, y)
                    }
                    drawCircle(color = LabEmerald.copy(alpha = 0.28f), radius = if (sparseMode) 11f else 7f, center = Offset(x, y))
                    drawCircle(color = LabEmerald, radius = if (sparseMode) 5f else 3.6f, center = Offset(x, y))
                }
                if (accStarted && activeIndices.size >= 2) {
                    drawPath(accPath, color = LabEmerald, style = accStroke)
                }

                rtPath.reset()
                var rtStarted = false
                for (slot in activeIndices.indices) {
                    val idx = activeIndices[slot]
                    val rt = points[idx].avgReactionMs ?: continue
                    val x = xForActivePos(slot, idx)
                    val normRt = (rt.toFloat() / maxRt.toFloat()).coerceIn(0f, 1f)
                    val y = (h - padY) - (normRt * usableH)
                    if (!rtStarted) {
                        rtPath.moveTo(x, y)
                        rtStarted = true
                    } else {
                        rtPath.lineTo(x, y)
                    }
                    drawCircle(color = LabCyan.copy(alpha = 0.26f), radius = if (sparseMode) 10f else 6.5f, center = Offset(x, y))
                    drawCircle(color = LabCyan, radius = if (sparseMode) 4.4f else 3.2f, center = Offset(x, y))
                }
                if (rtStarted && activeIndices.size >= 2) {
                    drawPath(rtPath, color = LabCyan, style = rtStroke)
                }
            }
        }

        // Clean X-axis labels
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 42.dp, top = 4.dp, end = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(leftAxisLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f))
            Text(midAxisLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f))
            Text(rightAxisLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f))
        }

        if (!hasData) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (isSpanish) {
                    "Sin registros recientes. Completa una sesión para graficar precisión y tiempo de reacción."
                } else {
                    "No recent runs yet. Complete a session to plot accuracy and reaction time."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else if (sparseMode) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (isSpanish) {
                    "Vista inicial (${activeIndices.size} día${if (activeIndices.size == 1) "" else "s"}). Suma más sesiones para ver la tendencia."
                } else {
                    "Initial baseline (${activeIndices.size} day${if (activeIndices.size == 1) "" else "s"}). Add more runs to chart trend."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (fatigue.shouldRest) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = LabAmber.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, LabAmber.copy(alpha = 0.55f))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = LabAmber, modifier = Modifier.size(18.dp))
                    Text(
                        text = when (fatigue.reason) {
                            FatigueReason.SESSION_CHAIN -> if (isSpanish) {
                                "Llevas ${fatigue.recentSessionCount} sesiones seguidas. Toma una pausa de 10 min para consolidar."
                            } else {
                                "You chained ${fatigue.recentSessionCount} sessions. Take a 10-min break to consolidate."
                            }
                            else -> if (isSpanish) {
                                "Fatiga detectada (RT +${fatigue.rtSpikePercent.roundToInt()}%, precisión −${fatigue.accuracyDropPercent.roundToInt()}%). Descansa y vuelve fresco."
                            } else {
                                "Fatigue signal (RT +${fatigue.rtSpikePercent.roundToInt()}%, accuracy −${fatigue.accuracyDropPercent.roundToInt()}%). Rest and return fresh."
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
        }
    }
}

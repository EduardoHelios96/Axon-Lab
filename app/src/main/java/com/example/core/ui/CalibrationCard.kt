package com.example.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.engine.BlindSpot
import com.example.core.engine.CalibrationSummary
import com.example.core.engine.StemLabId
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.util.Locale

/**
 * Metacognitive calibration telemetry card with a pre-allocated Canvas Reliability Curve,
 * Brier Score badge, Bias indicator, retired concept counter, and tappable Top-3 Blind Spots.
 */
@Composable
fun CalibrationCard(
    summary: CalibrationSummary,
    retiredCount: Int,
    isSpanish: Boolean,
    onOpenBlindSpot: (BlindSpot) -> Unit,
    modifier: Modifier = Modifier
) {
    val cyan = MaterialTheme.colorScheme.primary
    val emerald = MaterialTheme.colorScheme.secondary
    val amber = MaterialTheme.colorScheme.tertiary
    val coral = MaterialTheme.colorScheme.error
    val outline = MaterialTheme.colorScheme.outline
    val gridColor = remember(outline) { outline.copy(alpha = 0.25f) }
    val diagColor = remember(emerald) { emerald.copy(alpha = 0.58f) }
    val amberSparseHalo = remember(amber) { amber.copy(alpha = 0.42f * 0.28f) }
    val amberSparseCore = remember(amber) { amber.copy(alpha = 0.42f) }
    val cyanNodeHalo = remember(cyan) { cyan.copy(alpha = 0.28f) }
    val curvePath = remember { Path() }
    val areaPath = remember { Path() }
    val curveStroke = remember { Stroke(width = 3.5f, cap = StrokeCap.Round) }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f) }
    val areaBrush = remember(cyan) {
        Brush.verticalGradient(listOf(cyan.copy(alpha = 0.20f), cyan.copy(alpha = 0.02f)))
    }

    val brierColor = when {
        summary.brierScore == null -> MaterialTheme.colorScheme.onSurfaceVariant
        summary.brierScore <= 0.12 -> emerald
        summary.brierScore <= 0.20 -> cyan
        summary.brierScore <= 0.25 -> amber
        else -> coral
    }

    val brierLabel = remember(summary.brierScore) {
        summary.brierScore?.let { "BS ${"%.3f".format(Locale.US, it)}" } ?: "BS —"
    }

    val biasText = remember(summary.bias, isSpanish) {
        when {
            summary.bias == null -> "—"
            summary.bias > 0.05 -> if (isSpanish) "+${"%.2f".format(Locale.US, summary.bias)} sobre" else "+${"%.2f".format(Locale.US, summary.bias)} over"
            summary.bias < -0.05 -> if (isSpanish) "${"%.2f".format(Locale.US, summary.bias)} sub" else "${"%.2f".format(Locale.US, summary.bias)} under"
            else -> if (isSpanish) "Calibrado" else "Balanced"
        }
    }

    val biasColor = when {
        summary.bias == null -> MaterialTheme.colorScheme.onSurfaceVariant
        summary.bias > 0.05 -> coral
        summary.bias < -0.05 -> amber
        else -> emerald
    }

    LabSurfaceCard(
        modifier = modifier.fillMaxWidth().testTag("calibration_card"),
        borderColor = brierColor.copy(alpha = 0.42f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Insights, contentDescription = null, tint = cyan, modifier = Modifier.size(20.dp))
                Column {
                    Text(
                        text = if (isSpanish) "CALIBRACIÓN & BRIER" else "CALIBRATION & BRIER",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (isSpanish) {
                            "${summary.sampleCount} muestras · $retiredCount retirados (7/21/60d)"
                        } else {
                            "${summary.sampleCount} samples · $retiredCount retired (7/21/60d)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = brierColor.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, brierColor.copy(alpha = 0.48f))
            ) {
                Text(
                    text = brierLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = brierColor,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MetricPill(
                label = if (isSpanish) "SESGO" else "BIAS",
                value = biasText,
                accent = biasColor,
                modifier = Modifier.weight(1f)
            )
            MetricPill(
                label = if (isSpanish) "RETIRADOS" else "RETIRED",
                value = "$retiredCount",
                accent = emerald,
                modifier = Modifier.weight(1f)
            )
            MetricPill(
                label = if (isSpanish) "CIEGOS" else "BLIND",
                value = "${summary.blindSpots.size}",
                accent = if (summary.blindSpots.isNotEmpty()) coral else cyan,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (!summary.hasEnoughSamples) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isSpanish) {
                        "Curva de fiabilidad pendiente: completa al menos 3 respuestas en modo Examen STEM (confianza 50–100%)."
                    } else {
                        "Reliability curve pending: submit at least 3 STEM Exam responses (50–100% confidence)."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp)
                )
            }
        } else {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp)
                    .testTag("reliability_curve_canvas")
            ) {
                val padLeft = 18f
                val padRight = 14f
                val padTop = 12f
                val padBottom = 18f
                val w = (size.width - padLeft - padRight).coerceAtLeast(1f)
                val h = (size.height - padTop - padBottom).coerceAtLeast(1f)

                // Horizontal reference grid lines (0%, 50%, 100%)
                drawLine(gridColor, Offset(padLeft, padTop), Offset(padLeft + w, padTop), strokeWidth = 1f)
                drawLine(gridColor, Offset(padLeft, padTop + h * 0.5f), Offset(padLeft + w, padTop + h * 0.5f), strokeWidth = 1f)
                drawLine(gridColor, Offset(padLeft, padTop + h), Offset(padLeft + w, padTop + h), strokeWidth = 1.5f)

                // Dashed perfect-calibration diagonal: confidence [0.5..1.0] -> accuracy [0.5..1.0]
                drawLine(
                    color = diagColor,
                    start = Offset(padLeft, padTop + h),
                    end = Offset(padLeft + w, padTop),
                    strokeWidth = 2.5f,
                    pathEffect = dashEffect,
                    cap = StrokeCap.Round
                )

                // Connect populated bins (reusing pre-allocated Path objects).
                curvePath.reset()
                areaPath.reset()
                var started = false
                var firstX = padLeft
                var lastX = padLeft
                for (i in summary.bins.indices) {
                    val bin = summary.bins[i]
                    if (bin.count <= 0) continue
                    val x = padLeft + (((bin.meanConf - 0.50) / 0.50).toFloat().coerceIn(0f, 1f)) * w
                    val y = padTop + (1f - (bin.accuracy.toFloat().coerceIn(0f, 1f))) * h
                    if (!started) {
                        curvePath.moveTo(x, y)
                        areaPath.moveTo(x, padTop + h)
                        areaPath.lineTo(x, y)
                        firstX = x
                        lastX = x
                        started = true
                    } else {
                        curvePath.lineTo(x, y)
                        areaPath.lineTo(x, y)
                        lastX = x
                    }
                }
                if (started) {
                    if (lastX > firstX) {
                        areaPath.lineTo(lastX, padTop + h)
                        areaPath.close()
                        drawPath(path = areaPath, brush = areaBrush)
                    }
                    drawPath(
                        path = curvePath,
                        color = cyan,
                        style = curveStroke
                    )
                }

                // Draw nodes with alpha scaled by bin sample count
                for (i in summary.bins.indices) {
                    val bin = summary.bins[i]
                    if (bin.count <= 0) continue
                    val x = padLeft + (((bin.meanConf - 0.50) / 0.50).toFloat().coerceIn(0f, 1f)) * w
                    val y = padTop + (1f - (bin.accuracy.toFloat().coerceIn(0f, 1f))) * h
                    drawCircle(
                        color = if (bin.isSparse) amberSparseHalo else cyanNodeHalo,
                        radius = 12f,
                        center = Offset(x, y)
                    )
                    drawCircle(
                        color = if (bin.isSparse) amberSparseCore else cyan,
                        radius = 6f,
                        center = Offset(x, y)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("50%", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(if (isSpanish) "Diagonal = calibración ideal" else "Diagonal = ideal calibration", style = MaterialTheme.typography.labelSmall, color = emerald.copy(alpha = 0.85f))
                Text("100%", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        val top3 = summary.blindSpots.take(3)
        if (top3.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = if (isSpanish) "TOP PUNTOS CIEGOS (≥80% y fallo)" else "TOP BLIND SPOTS (≥80% & miss)",
                style = MaterialTheme.typography.labelSmall,
                color = coral
            )
            Spacer(modifier = Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                top3.forEach { spot ->
                    val labLabel = StemLabId.fromRegistryId(spot.moduleId)?.code ?: spot.moduleId
                    Surface(
                        onClick = { onOpenBlindSpot(spot) },
                        shape = RoundedCornerShape(12.dp),
                        color = coral.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, coral.copy(alpha = 0.36f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("blind_spot_row_${spot.conceptTag}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = coral, modifier = Modifier.size(18.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "$labLabel · ${spot.conceptTag}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (isSpanish) {
                                        "${spot.count}× fallo · BS máx ${"%.2f".format(Locale.US, spot.maxBrierPenalty)}"
                                    } else {
                                        "${spot.count}× miss · max BS ${"%.2f".format(Locale.US, spot.maxBrierPenalty)}"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = if (isSpanish) "Practicar punto ciego" else "Practice blind spot", tint = coral)
                        }
                    }
                }
            }
        }
    }
}

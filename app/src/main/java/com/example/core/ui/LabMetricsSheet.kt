package com.example.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.engine.BestWindowResult
import com.example.core.engine.ChronotypeAnalyzer
import com.example.core.engine.ChronotypeReport
import com.example.core.engine.LabRegistry
import com.example.core.engine.SessionResult
import com.example.core.engine.TimeBucket
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LabAmber
import com.example.ui.theme.LabCyan
import com.example.ui.theme.LabEmerald
import com.example.ui.theme.LabSky
import com.example.ui.theme.LabViolet
import kotlin.math.roundToInt

private data class LabMetricSpec(
    val moduleId: String,
    val titleEs: String,
    val titleEn: String,
    val subtitleEs: String,
    val subtitleEn: String,
    val unit: String,
    val accent: Color,
    val lowerIsBetter: Boolean,
    val fixedMin: Float? = null,
    val fixedMax: Float? = null,
    val extractor: (SessionResult) -> Double?
)

private val labMetricSpecs: List<LabMetricSpec> = listOf(
    LabMetricSpec(
        moduleId = LabRegistry.ID_FLANKER_STROOP,
        titleEs = "Flanker / Stroop · Interferencia",
        titleEn = "Flanker / Stroop · Interference",
        subtitleEs = "Incongruente − congruente (menor es mejor)",
        subtitleEn = "Incongruent − congruent (lower is better)",
        unit = "ms",
        accent = LabEmerald,
        lowerIsBetter = true,
        extractor = { it.interferenceMs?.toDouble() }
    ),
    LabMetricSpec(
        moduleId = LabRegistry.ID_TASK_SWITCH,
        titleEs = "Task-Switch · Coste de cambio",
        titleEn = "Task-Switch · Switch Cost",
        subtitleEs = "Cambio − repetición (menor es mejor)",
        subtitleEn = "Switch − repeat (lower is better)",
        unit = "ms",
        accent = LabViolet,
        lowerIsBetter = true,
        extractor = { it.interferenceMs?.toDouble() }
    ),
    LabMetricSpec(
        moduleId = LabRegistry.ID_SPEED_SCAN,
        titleEs = "Speed Scan · Umbral de exposición",
        titleEn = "Speed Scan · Exposure Threshold",
        subtitleEs = "Duración mínima UFOV (menor es mejor)",
        subtitleEn = "Minimum UFOV flash duration (lower is better)",
        unit = "ms",
        accent = LabAmber,
        lowerIsBetter = true,
        extractor = { it.meanReactionMs?.toDouble() }
    ),
    LabMetricSpec(
        moduleId = LabRegistry.ID_CORSI_SPAN,
        titleEs = "Corsi-Span · Span máximo",
        titleEn = "Corsi-Span · Max Span",
        subtitleEs = "Secuencia espacial alcanzada (2–9)",
        subtitleEn = "Spatial sequence span reached (2–9)",
        unit = "",
        accent = LabSky,
        lowerIsBetter = false,
        fixedMin = 2f,
        fixedMax = 9f,
        extractor = { it.endLevel.coerceIn(2, 9).toDouble() }
    ),
    LabMetricSpec(
        moduleId = LabRegistry.ID_SPATIAL_N_BACK,
        titleEs = "N-Back Espacial · Nivel N máximo",
        titleEn = "Spatial N-Back · Max N Level",
        subtitleEs = "Profundidad de actualización (1–6)",
        subtitleEn = "Updating depth reached (1–6)",
        unit = "N",
        accent = LabCyan,
        lowerIsBetter = false,
        fixedMin = 1f,
        fixedMax = 6f,
        extractor = { it.endLevel.coerceIn(1, 6).toDouble() }
    )
)

/**
 * Compact Chronotype card showing 4 local time-of-day bars + correlational insight.
 */
@Composable
fun ChronotypeCard(
    report: ChronotypeReport,
    isSpanish: Boolean,
    modifier: Modifier = Modifier,
    onOpenLabMetrics: (() -> Unit)? = null
) {
    val optimalBucket = (report.bestWindow as? BestWindowResult.OptimalWindow)?.bucket
    val insightText = remember(report.bestWindow, isSpanish) {
        when (val w = report.bestWindow) {
            BestWindowResult.InsufficientData -> if (isSpanish) {
                "Datos insuficientes: se requieren al menos ${ChronotypeAnalyzer.MIN_BUCKET_SAMPLES} sesiones en una franja para estimar tu ventana."
            } else {
                "Insufficient data: at least ${ChronotypeAnalyzer.MIN_BUCKET_SAMPLES} sessions in one window are required before estimating."
            }
            is BestWindowResult.OptimalWindow -> {
                val acc = (w.stats.meanAccuracyPercent ?: 0.0).roundToInt()
                val label = w.bucket.label(isSpanish)
                if (isSpanish) {
                    "Tu precisión media más alta se observó en $label ($acc%, n=${w.stats.sampleCount}); correlación ≠ causalidad."
                } else {
                    "Highest mean accuracy occurred in $label ($acc%, n=${w.stats.sampleCount}); correlation ≠ causation."
                }
            }
        }
    }

    LabSurfaceCard(
        modifier = modifier.fillMaxWidth().testTag("chronotype_card"),
        borderColor = LabCyan.copy(alpha = 0.34f)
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
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = if (isSpanish) "Cronotipo" else "Chronotype",
                    tint = LabCyan,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (isSpanish) "CRONOTIPO COGNITIVO" else "COGNITIVE CHRONOTYPE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "n=${report.totalSessions}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = LabCyan
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            TimeBucket.entries.forEach { bucket ->
                val stats = report.statsFor(bucket)
                val isBest = optimalBucket == bucket
                val accRatio = ((stats.meanAccuracyPercent ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f)
                val barColor = when {
                    isBest -> LabEmerald
                    stats.sampleCount >= ChronotypeAnalyzer.MIN_BUCKET_SAMPLES -> LabCyan
                    stats.sampleCount > 0 -> LabSky.copy(alpha = 0.6f)
                    else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (stats.meanAccuracyPercent != null) "${stats.meanAccuracyPercent.roundToInt()}%" else "—",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = if (isBest) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isBest) LabEmerald else MaterialTheme.colorScheme.onBackground,
                        maxLines = 1
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        val barFraction = if (stats.sampleCount > 0) accRatio.coerceAtLeast(0.10f) else 0f
                        if (barFraction > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height((52f * barFraction).dp)
                                    .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                    .background(barColor)
                            )
                        }
                    }
                    Text(
                        text = bucket.label(isSpanish),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isBest) LabEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${bucket.rangeLabel} · n=${stats.sampleCount}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                        maxLines = 1
                    )
                    Text(
                        text = if (stats.meanReactionMs != null) "${stats.meanReactionMs}ms" else "—",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = LabCyan.copy(alpha = if (stats.meanReactionMs != null) 0.85f else 0.4f),
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (optimalBucket != null) LabEmerald.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        ) {
            Text(
                text = insightText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)
            )
        }

        if (onOpenLabMetrics != null) {
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onOpenLabMetrics,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("open_lab_metrics_button"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, LabCyan.copy(alpha = 0.5f))
            ) {
                Icon(
                    imageVector = Icons.Rounded.Analytics,
                    contentDescription = null,
                    tint = LabCyan,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isSpanish) "Ver curvas experimentales (5)" else "View lab metric curves (5)",
                    style = MaterialTheme.typography.labelLarge,
                    color = LabCyan
                )
            }
        }
    }
}

/**
 * Modal sheet showing Chronotype summary + per-module experimental metric sparklines (last 10 runs).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabMetricsSheet(
    sessions: List<SessionResult>,
    chronotypeReport: ChronotypeReport,
    isSpanish: Boolean,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.testTag("lab_metrics_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isSpanish) "Métricas de Laboratorio" else "Lab Metric Curves",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isSpanish) "Últimas 10 sesiones por protocolo · Telemetría local" else "Last 10 runs per protocol · Local telemetry",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_lab_metrics_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = if (isSpanish) "Cerrar" else "Close",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            ChronotypeCard(report = chronotypeReport, isSpanish = isSpanish)

            labMetricSpecs.forEach { spec ->
                val values = remember(sessions, spec.moduleId) {
                    sessions
                        .asSequence()
                        .filter { it.moduleId == spec.moduleId }
                        .sortedBy { it.timestampMs }
                        .mapNotNull(spec.extractor)
                        .toList()
                        .takeLast(10)
                }
                LabMetricSparklineCard(
                    spec = spec,
                    values = values,
                    isSpanish = isSpanish
                )
            }
        }
    }
}

@Composable
private fun LabMetricSparklineCard(
    spec: LabMetricSpec,
    values: List<Double>,
    isSpanish: Boolean
) {
    val linePath = remember { Path() }
    val lineStroke = remember { Stroke(width = 2.8f, cap = StrokeCap.Round, join = StrokeJoin.Round) }
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.30f)

    val minVal = remember(values, spec.fixedMin) {
        spec.fixedMin ?: (values.minOrNull()?.toFloat() ?: 0f)
    }
    val maxVal = remember(values, spec.fixedMax) {
        spec.fixedMax ?: (values.maxOrNull()?.toFloat() ?: 1f)
    }
    val latest = values.lastOrNull()
    val best = remember(values, spec.lowerIsBetter) {
        if (values.isEmpty()) null
        else if (spec.lowerIsBetter) values.minOrNull() else values.maxOrNull()
    }

    fun formatValue(v: Double?): String {
        if (v == null) return "—"
        val rounded = v.roundToInt()
        return when (spec.unit) {
            "ms" -> "${if (spec.moduleId == LabRegistry.ID_FLANKER_STROOP || spec.moduleId == LabRegistry.ID_TASK_SWITCH) {
                if (rounded > 0) "+" else ""
            } else ""}${rounded}ms"
            "N" -> "N=$rounded"
            else -> "$rounded"
        }
    }

    LabSurfaceCard(
        modifier = Modifier.fillMaxWidth().testTag("lab_metric_card_${spec.moduleId}"),
        borderColor = spec.accent.copy(alpha = 0.32f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = if (isSpanish) spec.titleEs else spec.titleEn,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isSpanish) spec.subtitleEs else spec.subtitleEn,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatValue(latest),
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = spec.accent,
                    fontWeight = FontWeight.Bold
                )
                if (best != null) {
                    Text(
                        text = if (isSpanish) "Mejor ${formatValue(best)}" else "Best ${formatValue(best)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.width(44.dp).height(58.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (values.isNotEmpty() || spec.fixedMax != null) formatValue(maxVal.toDouble()) else "—",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    maxLines = 1
                )
                Text(
                    text = if (values.isNotEmpty() || spec.fixedMin != null) formatValue(minVal.toDouble()) else "—",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    maxLines = 1
                )
            }

            Spacer(modifier = Modifier.width(4.dp))

            Canvas(modifier = Modifier.weight(1f).height(58.dp)) {
                val w = size.width
                val h = size.height
                val padX = 10f
                val padY = 9f
                val usableW = (w - padX * 2f).coerceAtLeast(1f)
                val usableH = (h - padY * 2f).coerceAtLeast(1f)

                drawLine(gridColor, Offset(padX, padY), Offset(w - padX, padY), strokeWidth = 1f)
                drawLine(gridColor, Offset(padX, h * 0.5f), Offset(w - padX, h * 0.5f), strokeWidth = 1f)
                drawLine(gridColor, Offset(padX, h - padY), Offset(w - padX, h - padY), strokeWidth = 1f)

                if (values.isEmpty()) return@Canvas

                val range = (maxVal - minVal).takeIf { it > 0.0001f } ?: 1f
                linePath.reset()
                for (i in values.indices) {
                    val x = if (values.size == 1) {
                        w * 0.5f
                    } else {
                        padX + (i.toFloat() / (values.size - 1).toFloat()) * usableW
                    }
                    val norm = if (maxVal - minVal <= 0.0001f) {
                        0.5f
                    } else {
                        ((values[i].toFloat() - minVal) / range).coerceIn(0f, 1f)
                    }
                    val y = (h - padY) - (norm * usableH)
                    if (i == 0) linePath.moveTo(x, y) else linePath.lineTo(x, y)
                    drawCircle(
                        color = spec.accent.copy(alpha = if (values.size == 1) 0.30f else 0.24f),
                        radius = if (values.size == 1) 10f else 6.5f,
                        center = Offset(x, y)
                    )
                    drawCircle(
                        color = spec.accent,
                        radius = if (values.size == 1) 4.8f else 3.4f,
                        center = Offset(x, y)
                    )
                }
                if (values.size >= 2) {
                    drawPath(linePath, color = spec.accent, style = lineStroke)
                }
            }
        }

        if (values.isEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (isSpanish) "Sin sesiones registradas aún." else "No lab runs recorded yet.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else if (values.size == 1) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (isSpanish) "Punto base (n=1). Suma más sesiones para trazar la curva." else "Baseline point (n=1). Add runs to plot trend.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

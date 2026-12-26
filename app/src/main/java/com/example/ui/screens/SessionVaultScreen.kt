package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.engine.CalibrationRecord
import com.example.core.engine.EffectKind
import com.example.core.engine.EffectResult
import com.example.core.engine.SelfExpEngine
import com.example.core.engine.SelfExpReport
import com.example.core.engine.SessionResult
import com.example.core.engine.SessionVaultEngine
import com.example.core.engine.StemLabId
import com.example.core.engine.VaultEntryKind
import com.example.core.engine.VaultFilter
import com.example.core.engine.VaultSort
import com.example.core.ui.LabSurfaceCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Post-Mortem History Vault + N=1 Self-Lab diverging effect-size Canvas chart.
 * Zero onDraw allocations; >=48dp touch targets; Dark & Pure Black OLED compatible.
 */
@Composable
fun SessionVaultScreen(
    isSpanish: Boolean,
    sessions: List<SessionResult>,
    calibrationRecords: List<CalibrationRecord>,
    onReplayStemSeed: (StemLabId, Long) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val cyan = MaterialTheme.colorScheme.primary
    val emerald = MaterialTheme.colorScheme.secondary
    val amber = MaterialTheme.colorScheme.tertiary
    val coral = MaterialTheme.colorScheme.error
    val slate = MaterialTheme.colorScheme.onSurfaceVariant

    var activeFilter by remember { mutableStateOf(VaultFilter.ALL) }
    var activeSort by remember { mutableStateOf(VaultSort.NEWEST) }
    var query by remember { mutableStateOf("") }

    val allEntries = remember(sessions, calibrationRecords) {
        SessionVaultEngine.buildEntries(sessions, calibrationRecords)
    }
    val visibleEntries = remember(allEntries, activeFilter, query, activeSort) {
        SessionVaultEngine.filterAndSort(allEntries, activeFilter, query, activeSort)
    }
    val selfExpReport = remember(sessions, calibrationRecords) {
        SelfExpEngine.analyze(sessions, calibrationRecords)
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 620.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("vault_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = if (isSpanish) "Volver" else "Back",
                            tint = cyan
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isSpanish) "Bóveda de Sesiones" else "History Vault",
                            style = MaterialTheme.typography.titleLarge,
                            color = cyan,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isSpanish) {
                                "Post-mortem, N=1 observacional y replay por semilla"
                            } else {
                                "Post-mortem, observational N=1 & seeded replay"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = slate
                        )
                    }
                }
            }

            item {
                SelfExpCard(
                    report = selfExpReport,
                    isSpanish = isSpanish
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        placeholder = {
                            Text(if (isSpanish) "Buscar módulo o etiqueta..." else "Search module or concept tag...")
                        },
                        modifier = Modifier.fillMaxWidth().testTag("vault_search_input"),
                        shape = RoundedCornerShape(14.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VaultFilter.entries.forEach { f ->
                            FilterChip(
                                selected = activeFilter == f,
                                onClick = { activeFilter = f },
                                label = { Text(f.label(isSpanish)) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("vault_filter_${f.name.lowercase()}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = cyan.copy(alpha = 0.22f),
                                    selectedLabelColor = cyan
                                )
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = null, tint = slate, modifier = Modifier.size(18.dp))
                        VaultSort.entries.forEach { s ->
                            FilterChip(
                                selected = activeSort == s,
                                onClick = { activeSort = s },
                                label = { Text(s.label(isSpanish)) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("vault_sort_${s.name.lowercase()}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = amber.copy(alpha = 0.22f),
                                    selectedLabelColor = amber
                                )
                            )
                        }
                    }
                }
            }

            if (visibleEntries.isEmpty()) {
                item {
                    LabSurfaceCard(modifier = Modifier.testTag("vault_empty_card")) {
                        Text(
                            text = if (isSpanish) "Sin entradas para este filtro." else "No entries match this filter.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = slate
                        )
                    }
                }
            }

            items(visibleEntries, key = { it.id }, contentType = { it.kind.name }) { entry ->
                val accent = when {
                    entry.isBlindSpot -> coral
                    entry.kind == VaultEntryKind.STEM -> emerald
                    else -> cyan
                }
                val stemLab = if (entry.kind == VaultEntryKind.STEM) {
                    StemLabId.fromRegistryId(entry.moduleId)
                } else null
                LabSurfaceCard(
                    borderColor = accent.copy(alpha = if (entry.isBlindSpot) 0.65f else 0.35f),
                    modifier = Modifier.testTag("vault_row_${entry.id}")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = entry.moduleId,
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onBackground,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = accent.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = when {
                                        entry.isBlindSpot -> if (isSpanish) "Punto Ciego" else "Blind Spot"
                                        entry.kind == VaultEntryKind.STEM -> "STEM"
                                        else -> if (isSpanish) "Cognitivo" else "Cognitive"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        if (!entry.conceptTag.isNullOrBlank()) {
                            Text(
                                text = entry.conceptTag,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = slate
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${entry.accuracyPercent.roundToInt()}%",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = accent,
                                fontWeight = FontWeight.Bold
                            )
                            entry.meanReactionMs?.let { rt ->
                                Text(
                                    text = "${rt}ms",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = slate
                                )
                            }
                            entry.confidence?.let { c ->
                                Text(
                                    text = "Conf ${(c * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = slate
                                )
                            }
                            entry.brierPenalty?.let { b ->
                                Text(
                                    text = "Brier ${String.format(Locale.US, "%.2f", b)}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = if (entry.isBlindSpot) coral else amber
                                )
                            }
                        }

                        entry.context?.let { ctx ->
                            val chips = buildList {
                                ctx.sleepBucket?.let { add(it.label(isSpanish)) }
                                ctx.alertness?.let { add(if (isSpanish) "Alerta $it" else "Alert $it") }
                                ctx.exercisedToday?.let { add(if (it) (if (isSpanish) "Ejercicio ✓" else "Ex ✓") else (if (isSpanish) "Ejercicio ✗" else "Ex ✗")) }
                                ctx.caffeineRecent?.let { add(if (it) (if (isSpanish) "Cafeína ✓" else "Caf ✓") else (if (isSpanish) "Cafeína ✗" else "Caf ✗")) }
                            }
                            if (chips.isNotEmpty()) {
                                Text(
                                    text = chips.joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        val seed = entry.replaySeed
                        if (stemLab != null && seed != null) {
                            OutlinedButton(
                                onClick = { onReplayStemSeed(stemLab, seed) },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("vault_replay_${entry.id}"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.size(18.dp), tint = cyan)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isSpanish) "Repetir Semilla #$seed" else "Replay Seed #$seed",
                                    color = cyan
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelfExpCard(
    report: SelfExpReport,
    isSpanish: Boolean
) {
    val cyan = MaterialTheme.colorScheme.primary
    val emerald = MaterialTheme.colorScheme.secondary
    val coral = MaterialTheme.colorScheme.error
    val amber = MaterialTheme.colorScheme.tertiary
    val slate = MaterialTheme.colorScheme.onSurfaceVariant

    val positiveBrush = remember(emerald, cyan) {
        Brush.horizontalGradient(listOf(cyan.copy(alpha = 0.7f), emerald))
    }
    val negativeBrush = remember(coral, amber) {
        Brush.horizontalGradient(listOf(coral, amber.copy(alpha = 0.75f)))
    }
    val cornerRadius = remember { CornerRadius(6f, 6f) }
    val centerLineColor = remember(slate) { slate.copy(alpha = 0.4f) }

    LabSurfaceCard(borderColor = cyan.copy(alpha = 0.42f)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = if (isSpanish) "Auto-Laboratorio N=1" else "N=1 Self-Lab",
                style = MaterialTheme.typography.titleMedium,
                color = cyan,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${report.disclaimer(isSpanish)} α_adj = ${String.format(Locale.US, "%.4f", report.bonferroniAlpha)} (k=${report.covariatesEvaluated}).",
                style = MaterialTheme.typography.labelSmall,
                color = amber
            )

            if (!report.hasAnyValue) {
                Text(
                    text = if (isSpanish) {
                        "Datos insuficientes: activa el check-in opcional en Ajustes (n≥10 para r, n≥5 por grupo para d)."
                    } else {
                        "Insufficient data: enable optional check-in in Settings (n≥10 for r, n≥5 per group for d)."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = slate
                )
            } else {
                report.items.forEach { item ->
                    val res = item.result
                    if (res is EffectResult.Value) {
                        val symbol = if (item.kind == EffectKind.PEARSON_R) "r" else "d"
                        val sign = if (res.estimate >= 0.0) "+" else ""
                        val maxAbs = if (item.kind == EffectKind.PEARSON_R) 1.0 else 1.5
                        val norm = (res.estimate / maxAbs).toFloat().coerceIn(-1f, 1f)
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = item.label(isSpanish),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = "$symbol=$sign${String.format(Locale.US, "%.2f", res.estimate)}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = if (res.estimate >= 0.0) emerald else coral,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Canvas(
                                modifier = Modifier.fillMaxWidth().height(12.dp)
                            ) {
                                val midX = size.width * 0.5f
                                drawLine(
                                    color = centerLineColor,
                                    start = Offset(midX, 0f),
                                    end = Offset(midX, size.height),
                                    strokeWidth = 2f
                                )
                                val barW = abs(norm) * (size.width * 0.48f)
                                if (norm >= 0f) {
                                    drawRoundRect(
                                        brush = positiveBrush,
                                        topLeft = Offset(midX, 1f),
                                        size = Size(barW, size.height - 2f),
                                        cornerRadius = cornerRadius
                                    )
                                } else {
                                    drawRoundRect(
                                        brush = negativeBrush,
                                        topLeft = Offset(midX - barW, 1f),
                                        size = Size(barW, size.height - 2f),
                                        cornerRadius = cornerRadius
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

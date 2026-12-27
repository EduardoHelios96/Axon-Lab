package com.example.core.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.engine.CapstoneCaseEngine
import com.example.core.engine.CapstoneCaseRecord
import com.example.core.engine.CapstoneDossier
import com.example.core.engine.CapstoneStepOutcome
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LabViolet
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Interactive Multi-Lab Capstone Dossier runner.
 * Chains 4 existing STEM labs sequentially per case without altering Global AXON EMA%.
 */
@Composable
fun CapstoneCaseScreen(
    isSpanish: Boolean,
    records: List<CapstoneCaseRecord>,
    onCaseCompleted: (CapstoneCaseRecord) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeDossier by remember { mutableStateOf<CapstoneDossier?>(null) }
    var currentStepIndex by remember { mutableIntStateOf(0) }
    var selectedOption by remember { mutableStateOf<Int?>(null) }
    var stepStartMs by remember { mutableLongStateOf(0L) }
    var finishedRecord by remember { mutableStateOf<CapstoneCaseRecord?>(null) }
    val outcomes = remember { mutableStateListOf<CapstoneStepOutcome>() }

    BackHandler {
        if (activeDossier != null) {
            activeDossier = null
            finishedRecord = null
            outcomes.clear()
            selectedOption = null
        } else {
            onBack()
        }
    }

    val cyan = MaterialTheme.colorScheme.primary
    val emerald = MaterialTheme.colorScheme.secondary
    val amber = MaterialTheme.colorScheme.tertiary
    val coral = MaterialTheme.colorScheme.error
    val slate = MaterialTheme.colorScheme.onSurfaceVariant

    val summaries = remember(records) { CapstoneCaseEngine.summarizeAll(records) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val dossier = activeDossier
        if (dossier == null) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().widthIn(max = 620.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("capstone_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = if (isSpanish) "Volver" else "Back",
                                tint = cyan
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isSpanish) "Expedientes Capstone" else "Capstone Dossiers",
                                style = MaterialTheme.typography.titleLarge,
                                color = cyan,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isSpanish) {
                                    "Casos encadenados de 4 labs · Aislados de EMA global"
                                } else {
                                    "4-lab chained cases · Isolated from Global EMA"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = slate
                            )
                        }
                    }
                }

                item {
                    LabSurfaceCard(
                        borderColor = LabViolet.copy(alpha = 0.45f),
                        backgroundColor = LabViolet.copy(alpha = 0.08f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.Info, contentDescription = null, tint = LabViolet, modifier = Modifier.size(20.dp))
                            Text(
                                text = if (isSpanish) {
                                    "Cada expediente evalúa precisión por paso y tiempo total por separado sin modificar tu Índice Global AXON."
                                } else {
                                    "Each dossier tracks step accuracy and total time separately without affecting your Global AXON Index."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }

                items(CapstoneCaseEngine.dossiers, key = { it.id }) { itemDossier ->
                    val summary = summaries[itemDossier.id]
                    val completed = summary?.completed == true
                    val accent = if (completed) emerald else cyan
                    LabSurfaceCard(
                        borderColor = accent.copy(alpha = if (completed) 0.55f else 0.35f),
                        onClick = {
                            activeDossier = itemDossier
                            currentStepIndex = 0
                            selectedOption = null
                            finishedRecord = null
                            outcomes.clear()
                            stepStartMs = System.currentTimeMillis()
                        },
                        modifier = Modifier.testTag("capstone_card_${itemDossier.id}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                modifier = Modifier.size(48.dp),
                                shape = RoundedCornerShape(14.dp),
                                color = accent.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (completed) Icons.Rounded.CheckCircle else Icons.Rounded.FolderSpecial,
                                        contentDescription = null,
                                        tint = accent
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = itemDossier.code,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = amber,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = itemDossier.title(isSpanish),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = itemDossier.subtitle(isSpanish),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = accent
                                )
                                Text(
                                    text = itemDossier.scenario(isSpanish),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = slate
                                )
                                if (summary != null && summary.completed) {
                                    val sec = (summary.bestElapsedMs ?: 0L) / 1000.0
                                    Text(
                                        text = if (isSpanish) {
                                            "Mejor: ${summary.bestAccuracyPercent.roundToInt()}% · ${String.format(Locale.US, "%.1fs", sec)} · ${summary.attempts} intento(s)"
                                        } else {
                                            "Best: ${summary.bestAccuracyPercent.roundToInt()}% · ${String.format(Locale.US, "%.1fs", sec)} · ${summary.attempts} run(s)"
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = emerald
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = if (isSpanish) "Abrir expediente" else "Open dossier",
                                tint = accent
                            )
                        }
                    }
                }
            }
        } else {
            val done = finishedRecord
            LazyColumn(
                modifier = Modifier.fillMaxSize().widthIn(max = 620.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = {
                                activeDossier = null
                                finishedRecord = null
                                outcomes.clear()
                                selectedOption = null
                            },
                            modifier = Modifier.testTag("capstone_runner_back")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = if (isSpanish) "Volver" else "Back",
                                tint = cyan
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${dossier.code} · ${dossier.title(isSpanish)}",
                                style = MaterialTheme.typography.titleMedium,
                                color = cyan,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = dossier.subtitle(isSpanish),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = slate
                            )
                        }
                    }
                }

                if (done != null) {
                    item {
                        val totalSec = done.totalElapsedMs / 1000.0
                        val badgeColor = if (done.accuracyPercent >= 75.0) emerald else amber
                        LabSurfaceCard(borderColor = badgeColor.copy(alpha = 0.55f)) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = if (isSpanish) "Expediente Completado" else "Dossier Completed",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = badgeColor,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (isSpanish) "Precisión" else "Accuracy",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = slate
                                    )
                                    Text(
                                        text = "${done.stepsCorrect}/${done.stepsTotal} (${done.accuracyPercent.roundToInt()}%)",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = badgeColor,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Rounded.Timer, contentDescription = null, tint = cyan, modifier = Modifier.size(18.dp))
                                        Text(
                                            text = if (isSpanish) "Tiempo total" else "Total time",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = slate
                                        )
                                    }
                                    Text(
                                        text = String.format(Locale.US, "%.1f s", totalSec),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = cyan,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                dossier.steps.forEachIndexed { idx, step ->
                                    val hit = done.stepCorrectFlags.getOrNull(idx) == true
                                    val rowColor = if (hit) emerald else coral
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${step.labId.name} · ${step.title(isSpanish)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onBackground
                                        )
                                        Text(
                                            text = if (hit) "✓" else "✗",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                            color = rowColor,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            currentStepIndex = 0
                                            selectedOption = null
                                            finishedRecord = null
                                            outcomes.clear()
                                            stepStartMs = System.currentTimeMillis()
                                        },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("capstone_retry_button"),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text(if (isSpanish) "Repetir" else "Retry")
                                    }
                                    Button(
                                        onClick = {
                                            activeDossier = null
                                            finishedRecord = null
                                            outcomes.clear()
                                            selectedOption = null
                                        },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("capstone_done_button"),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text(if (isSpanish) "Expedientes" else "Dossiers")
                                    }
                                }
                            }
                        }
                    }
                } else {
                    val step = dossier.steps[currentStepIndex]
                    item {
                        LinearProgressIndicator(
                            progress = { (currentStepIndex + 1).toFloat() / dossier.steps.size.toFloat() },
                            modifier = Modifier.fillMaxWidth().height(6.dp),
                            color = cyan,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }
                    item {
                        LabSurfaceCard(borderColor = cyan.copy(alpha = 0.40f)) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = step.title(isSpanish),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = amber.copy(alpha = 0.16f),
                                        border = BorderStroke(1.dp, amber.copy(alpha = 0.45f))
                                    ) {
                                        Text(
                                            text = step.labId.name,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                            color = amber,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = step.formulaAnchor,
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = cyan
                                )
                                Text(
                                    text = step.brief(isSpanish),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = step.question(isSpanish),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    val options = step.options(isSpanish)
                    items(options.size) { idx ->
                        val isChosen = selectedOption == idx
                        val isAnswer = idx == step.correctOptionIndex
                        val answered = selectedOption != null
                        val border = when {
                            !answered -> MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                            isAnswer -> emerald
                            isChosen -> coral
                            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
                        }
                        val fill = when {
                            !answered -> MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                            isAnswer -> emerald.copy(alpha = 0.14f)
                            isChosen -> coral.copy(alpha = 0.14f)
                            else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.50f)
                        }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .testTag("capstone_option_$idx")
                                .clickable(enabled = !answered) {
                                    val elapsed = (System.currentTimeMillis() - stepStartMs).coerceAtLeast(100L)
                                    selectedOption = idx
                                    outcomes.add(
                                        CapstoneStepOutcome(
                                            stepIndex = step.stepIndex,
                                            labId = step.labId,
                                            selectedOptionIndex = idx,
                                            correct = idx == step.correctOptionIndex,
                                            elapsedMs = elapsed
                                        )
                                    )
                                },
                            shape = RoundedCornerShape(14.dp),
                            color = fill,
                            border = BorderStroke(1.dp, border)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = ('A' + idx).toString(),
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = if (answered && isAnswer) emerald else cyan,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = options[idx],
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    if (selectedOption != null) {
                        val hit = selectedOption == step.correctOptionIndex
                        item {
                            LabSurfaceCard(
                                borderColor = (if (hit) emerald else coral).copy(alpha = 0.55f),
                                backgroundColor = (if (hit) emerald else coral).copy(alpha = 0.08f)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = if (hit) {
                                            if (isSpanish) "Paso verificado" else "Step verified"
                                        } else {
                                            if (isSpanish) "Revisión requerida" else "Revision needed"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (hit) emerald else coral,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = step.explanation(isSpanish),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    val isLast = currentStepIndex >= dossier.steps.lastIndex
                                    Button(
                                        onClick = {
                                            if (isLast) {
                                                val rec = CapstoneCaseEngine.evaluateRun(
                                                    dossier = dossier,
                                                    outcomes = outcomes.toList(),
                                                    completedAtMs = System.currentTimeMillis()
                                                )
                                                finishedRecord = rec
                                                onCaseCompleted(rec)
                                            } else {
                                                currentStepIndex++
                                                selectedOption = null
                                                stepStartMs = System.currentTimeMillis()
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("capstone_next_button"),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text(
                                            if (isLast) {
                                                if (isSpanish) "Finalizar expediente" else "Finish dossier"
                                            } else {
                                                if (isSpanish) "Siguiente lab" else "Next lab"
                                            }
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
}

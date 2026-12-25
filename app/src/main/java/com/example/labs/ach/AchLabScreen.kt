package com.example.labs.ach

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.audio.ProceduralAudioEngine
import com.example.core.engine.CalibrationRecord
import com.example.core.engine.ChaosMutator
import com.example.core.engine.MutatorEngine
import com.example.core.engine.StemExamSessionRecord
import com.example.core.engine.StemLabId
import com.example.core.engine.StemMode
import com.example.core.engine.StemProgressEngine
import com.example.core.engine.StemReadoutScale
import com.example.core.ui.ConfidenceSlider
import com.example.core.ui.LabSurfaceCard
import com.example.core.ui.MetricPill
import com.example.core.ui.MutatorBadge
import com.example.core.ui.StemExamSummaryCard
import com.example.core.ui.StemFormulaSheet
import com.example.core.ui.StemLabModeBar
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay

/**
 * ACH-DEDUCE: Heuer Analysis of Competing Hypotheses interactive matrix lab.
 * Emphasizes falsification (-- coral, - amber, 0 slate, +/++ muted emerald),
 * row diagnosticity bars, confirmation-bias gap warning, and ConfidenceSlider Exam mode.
 */
@Composable
fun AchLabScreen(
    isSpanish: Boolean,
    audioEngine: ProceduralAudioEngine,
    readoutScale: StemReadoutScale,
    onExamCompleted: (StemExamSessionRecord) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onCalibrationRecorded: (CalibrationRecord) -> Unit = {},
    activeMutator: ChaosMutator = ChaosMutator.NONE,
    startInExamMode: Boolean = false,
    hideFormulasUntilSubmit: Boolean = false
) {
    BackHandler(onBack = onBack)

    val coral = MaterialTheme.colorScheme.error // #FB7185
    val amber = MaterialTheme.colorScheme.tertiary // #FBBF24
    val emerald = MaterialTheme.colorScheme.secondary // #34D399
    val cyan = MaterialTheme.colorScheme.primary
    val slate = MaterialTheme.colorScheme.onSurfaceVariant

    var mode by remember(startInExamMode) {
        mutableStateOf(if (startInExamMode) StemMode.EXAM else StemMode.SANDBOX)
    }
    var showFormulas by remember { mutableStateOf(false) }
    var hasSubmittedOnce by remember(startInExamMode) { mutableStateOf(false) }

    // Sandbox editable case state
    var selectedDomain by remember { mutableStateOf(AchDomain.FORENSIC) }
    var sandboxCase by remember(selectedDomain) {
        mutableStateOf(AchEngine.generateCase(selectedDomain, seed = 101L + selectedDomain.ordinal * 17L))
    }
    val sandboxEval = remember(sandboxCase) { AchEngine.evaluate(sandboxCase) }

    // Exam state
    var examRunKey by remember { mutableIntStateOf(0) }
    val examSet = remember(examRunKey) {
        AchEngine.generateExamSet(StemProgressEngine.EXAM_QUESTION_COUNT, seed = System.currentTimeMillis() + examRunKey * 43L)
    }
    val baseTimerSec = remember(activeMutator) { MutatorEngine.adjustedTimerSec(140, activeMutator) }
    var examIdx by remember(examRunKey) { mutableIntStateOf(0) }
    var examCorrect by remember(examRunKey) { mutableIntStateOf(0) }
    var examStreak by remember(examRunKey) { mutableIntStateOf(0) }
    var examBestStreak by remember(examRunKey) { mutableIntStateOf(0) }
    var examRemainingSec by remember(examRunKey, baseTimerSec) { mutableIntStateOf(baseTimerSec) }
    var examFinished by remember(examRunKey) { mutableStateOf(false) }
    var questionStartMs by remember(examRunKey) { mutableLongStateOf(System.currentTimeMillis()) }
    var pendingOptionIdx by remember(examRunKey, examIdx) { mutableStateOf<Int?>(null) }
    var lastDerivation by remember(examRunKey) { mutableStateOf<String?>(null) }
    val solveTimes = remember(examRunKey) { mutableStateListOf<Long>() }
    val missedHints = remember(examRunKey) { mutableStateListOf<String>() }

    LaunchedEffect(mode, examRunKey, examFinished) {
        if (mode != StemMode.EXAM || examFinished) return@LaunchedEffect
        questionStartMs = System.currentTimeMillis()
        while (examRemainingSec > 0 && !examFinished) {
            delay(1_000L)
            examRemainingSec -= 1
            if (examRemainingSec in 1..10) audioEngine.playExamTick()
        }
        if (examRemainingSec == 0 && !examFinished) {
            examFinished = true
            val avgMs = if (solveTimes.isNotEmpty()) solveTimes.average().toLong() else 0L
            onExamCompleted(
                StemExamSessionRecord(
                    labId = StemLabId.ACH,
                    timestampMs = System.currentTimeMillis(),
                    totalQuestions = examSet.size,
                    correctAnswers = examCorrect,
                    bestStreak = examBestStreak,
                    avgSolveMs = avgMs
                )
            )
        }
    }

    fun submitExamOption(optionIdx: Int, confidence: Double) {
        val problem = examSet.getOrNull(examIdx) ?: return
        val correct = optionIdx == problem.correctOptionIndex
        hasSubmittedOnce = true
        pendingOptionIdx = null

        val solveMs = (System.currentTimeMillis() - questionStartMs).coerceAtLeast(100L)
        solveTimes.add(solveMs)
        questionStartMs = System.currentTimeMillis()

        onCalibrationRecorded(
            CalibrationRecord(
                id = "cal_${problem.id}_${System.currentTimeMillis()}",
                moduleId = StemLabId.ACH.registryId,
                conceptTag = problem.conceptTag,
                confidence = confidence,
                correct = correct,
                timestampMs = System.currentTimeMillis()
            )
        )

        if (correct) {
            audioEngine.playStemExactMatch()
            examCorrect += 1
            examStreak += 1
            if (examStreak > examBestStreak) examBestStreak = examStreak
            lastDerivation = null
        } else {
            audioEngine.playMiss()
            examStreak = 0
            missedHints.add("${problem.achCase.title(isSpanish)}: ${problem.derivation(isSpanish)}")
            lastDerivation = problem.derivation(isSpanish)
        }

        if (examIdx + 1 >= examSet.size) {
            examFinished = true
            val avgMs = if (solveTimes.isNotEmpty()) solveTimes.average().toLong() else 0L
            onExamCompleted(
                StemExamSessionRecord(
                    labId = StemLabId.ACH,
                    timestampMs = System.currentTimeMillis(),
                    totalQuestions = examSet.size,
                    correctAnswers = examCorrect,
                    bestStreak = examBestStreak,
                    avgSolveMs = avgMs
                )
            )
        } else {
            examIdx += 1
        }
    }

    val currentProblem = examSet.getOrNull(examIdx)

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("ach_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = if (isSpanish) "Volver" else "Back", tint = coral)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ACH-DEDUCE",
                            style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                            color = coral
                        )
                        Text(
                            text = if (isSpanish) "Hipótesis en Competencia (Heuer)" else "Competing Hypotheses (Heuer)",
                            style = MaterialTheme.typography.bodySmall,
                            color = slate
                        )
                    }
                    if (activeMutator.isActive && mode == StemMode.EXAM) {
                        MutatorBadge(mutator = activeMutator, isSpanish = isSpanish)
                    }
                }
            }

            item {
                StemLabModeBar(
                    labId = StemLabId.ACH,
                    mode = mode,
                    accent = coral,
                    isSpanish = isSpanish,
                    examRemainingSec = if (mode == StemMode.EXAM && !examFinished) examRemainingSec else null,
                    examProgressText = if (mode == StemMode.EXAM && !examFinished) "${examIdx + 1}/${examSet.size}" else null,
                    onModeChange = { next ->
                        mode = next
                        pendingOptionIdx = null
                        if (next == StemMode.EXAM) examRunKey += 1
                    },
                    onOpenFormulaSheet = {
                        if (!hideFormulasUntilSubmit || hasSubmittedOnce || mode == StemMode.SANDBOX) {
                            showFormulas = true
                        }
                    }
                )
            }

            if (mode == StemMode.SANDBOX) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AchDomain.entries.forEach { domain ->
                            FilterChip(
                                selected = selectedDomain == domain,
                                onClick = { selectedDomain = domain },
                                label = { Text(domain.label(isSpanish)) },
                                modifier = Modifier.heightIn(min = 48.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = coral.copy(alpha = 0.22f),
                                    selectedLabelColor = coral
                                )
                            )
                        }
                    }
                }

                item {
                    AchMatrixCard(
                        achCase = sandboxCase,
                        eval = sandboxEval,
                        editable = true,
                        showDiagnosticityBars = true,
                        coral = coral,
                        amber = amber,
                        emerald = emerald,
                        cyan = cyan,
                        slate = slate,
                        isSpanish = isSpanish,
                        onCellTap = { eIdx, hIdx ->
                            val next = sandboxCase.matrix[eIdx][hIdx].next()
                            sandboxCase = sandboxCase.withRating(eIdx, hIdx, next)
                        }
                    )
                }

                item {
                    val surv = sandboxEval.rankedHypotheses.first()
                    val topConf = sandboxEval.rankedHypotheses.firstOrNull { it.index == sandboxEval.topConfirmedHypothesisIndex }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricPill(
                            label = if (isSpanish) "SUPERVIVIENTE" else "SURVIVOR",
                            value = "H${surv.index + 1} (${surv.inconsistencyScore}p)",
                            accent = emerald,
                            modifier = Modifier.weight(1f)
                        )
                        MetricPill(
                            label = if (isSpanish) "RUIDO (D=0)" else "NOISE (D=0)",
                            value = "${sandboxEval.nonDiagnosticIndices.size}/${sandboxCase.evidenceEs.size}",
                            accent = amber,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (sandboxEval.confirmationBiasGap && topConf != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = coral.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, coral.copy(alpha = 0.50f)),
                            modifier = Modifier.fillMaxWidth().testTag("ach_bias_warning")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Warning, contentDescription = null, tint = coral, modifier = Modifier.size(18.dp))
                                Text(
                                    text = if (isSpanish) {
                                        "Alerta de sesgo de confirmación: H${topConf.index + 1} tiene más apoyo (+/++), pero H${surv.index + 1} tiene menor inconsistencia."
                                    } else {
                                        "Confirmation-bias gap: H${topConf.index + 1} has most support (+/++), yet H${surv.index + 1} has lower inconsistency."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }
                    }
                }
            } else {
                if (examFinished) {
                    item {
                        val avgMs = if (solveTimes.isNotEmpty()) solveTimes.average().toLong() else 0L
                        StemExamSummaryCard(
                            labCode = StemLabId.ACH.code,
                            correctCount = examCorrect,
                            totalCount = examSet.size,
                            avgSolveMs = avgMs,
                            missedHints = missedHints.toList(),
                            accent = coral,
                            isSpanish = isSpanish,
                            onRetryExam = { examRunKey += 1 },
                            onBackToSandbox = { mode = StemMode.SANDBOX }
                        )
                    }
                } else if (currentProblem != null) {
                    item {
                        AchMatrixCard(
                            achCase = currentProblem.achCase,
                            eval = currentProblem.evaluation,
                            editable = false,
                            showDiagnosticityBars = hasSubmittedOnce && lastDerivation != null,
                            coral = coral,
                            amber = amber,
                            emerald = emerald,
                            cyan = cyan,
                            slate = slate,
                            isSpanish = isSpanish,
                            onCellTap = { _, _ -> }
                        )
                    }

                    if (lastDerivation != null) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = coral.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, coral.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = lastDerivation ?: "",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }

                    item {
                        LabSurfaceCard(borderColor = amber.copy(alpha = 0.48f)) {
                            Text(
                                text = "#${examIdx + 1}/${examSet.size} · ${currentProblem.achCase.domain.label(isSpanish).uppercase()}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                                color = amber
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = currentProblem.prompt(isSpanish),
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = (15f * readoutScale.multiplier).sp),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                currentProblem.options(isSpanish).forEachIndexed { optIdx, label ->
                                    val selected = pendingOptionIdx == optIdx
                                    Button(
                                        onClick = { pendingOptionIdx = optIdx },
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ach_option_$optIdx"),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (selected) coral else MaterialTheme.colorScheme.surfaceVariant,
                                            contentColor = if (selected) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onBackground
                                        )
                                    ) {
                                        Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                            if (pendingOptionIdx != null) {
                                Spacer(modifier = Modifier.height(12.dp))
                                ConfidenceSlider(
                                    accent = coral,
                                    isSpanish = isSpanish,
                                    onConfirm = { conf -> submitExamOption(pendingOptionIdx!!, conf) },
                                    onCancel = { pendingOptionIdx = null },
                                    tagPrefix = "ach_conf"
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFormulas) {
        StemFormulaSheet(
            labId = StemLabId.ACH,
            isSpanish = isSpanish,
            onDismiss = { showFormulas = false }
        )
    }
}

@Composable
private fun AchMatrixCard(
    achCase: AchCase,
    eval: AchEvaluation,
    editable: Boolean,
    showDiagnosticityBars: Boolean,
    coral: Color,
    amber: Color,
    emerald: Color,
    cyan: Color,
    slate: Color,
    isSpanish: Boolean,
    onCellTap: (Int, Int) -> Unit
) {
    val barCorner = remember { CornerRadius(6f, 6f) }
    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)

    LabSurfaceCard(borderColor = coral.copy(alpha = 0.42f)) {
        Text(
            text = achCase.title(isSpanish),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = if (editable) {
                if (isSpanish) "Toca celdas (≥48dp) para ciclar: ++, +, 0, −, −−" else "Tap cells (≥48dp) to cycle: ++, +, 0, −, −−"
            } else {
                if (isSpanish) "Falsación: −− (2 pts), − (1 pt), 0/+/++ (0 pts)" else "Falsification: −− (2 pts), − (1 pt), 0/+/++ (0 pts)"
            },
            style = MaterialTheme.typography.labelSmall,
            color = slate
        )
        Spacer(modifier = Modifier.height(10.dp))

        Column(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Header row
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(modifier = Modifier.width(136.dp)) {
                    Text(
                        text = if (isSpanish) "Evidencia" else "Evidence",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = cyan,
                        fontWeight = FontWeight.Bold
                    )
                }
                achCase.hypothesesEs.indices.forEach { hIdx ->
                    Box(modifier = Modifier.width(52.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = "H${hIdx + 1}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
                if (showDiagnosticityBars) {
                    Box(modifier = Modifier.width(52.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = "D",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                            color = amber
                        )
                    }
                }
            }

            // Matrix rows
            achCase.evidence(isSpanish).forEachIndexed { eIdx, eLabel ->
                val diag = eval.evidenceDiagnosticity.getOrNull(eIdx)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Column(modifier = Modifier.width(136.dp)) {
                        Text(
                            text = eLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    achCase.matrix[eIdx].forEachIndexed { hIdx, rating ->
                        val bg = when (rating) {
                            AchRating.STRONGLY_INCONSISTENT -> coral.copy(alpha = 0.28f)
                            AchRating.INCONSISTENT -> amber.copy(alpha = 0.24f)
                            AchRating.NEUTRAL -> slate.copy(alpha = 0.14f)
                            AchRating.CONSISTENT -> emerald.copy(alpha = 0.14f)
                            AchRating.STRONGLY_CONSISTENT -> emerald.copy(alpha = 0.22f)
                        }
                        val fg = when (rating) {
                            AchRating.STRONGLY_INCONSISTENT -> coral
                            AchRating.INCONSISTENT -> amber
                            AchRating.NEUTRAL -> slate
                            AchRating.CONSISTENT, AchRating.STRONGLY_CONSISTENT -> emerald.copy(alpha = 0.85f)
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = bg,
                            border = BorderStroke(1.dp, fg.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .size(width = 52.dp, height = 48.dp)
                                .clickable(enabled = editable) { onCellTap(eIdx, hIdx) }
                                .testTag("ach_cell_${eIdx}_$hIdx")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = rating.symbol,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = fg
                                )
                            }
                        }
                    }
                    if (showDiagnosticityBars && diag != null) {
                        val ratio = (diag.spread / 2f).coerceIn(0f, 1f)
                        val barColor = if (diag.isNonDiagnostic) slate.copy(alpha = 0.45f) else cyan
                        Column(modifier = Modifier.width(52.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "${diag.spread}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                                color = if (diag.isNonDiagnostic) slate else cyan
                            )
                            Canvas(modifier = Modifier.fillMaxWidth().height(8.dp)) {
                                drawRoundRect(color = trackColor, topLeft = Offset.Zero, size = size, cornerRadius = barCorner)
                                if (ratio > 0f) {
                                    drawRoundRect(color = barColor, topLeft = Offset.Zero, size = Size(size.width * ratio, size.height), cornerRadius = barCorner)
                                }
                            }
                        }
                    }
                }
            }

            // Legend of hypotheses below grid
            Spacer(modifier = Modifier.height(6.dp))
            achCase.hypotheses(isSpanish).forEachIndexed { hIdx, hLabel ->
                val score = eval.rankedHypotheses.firstOrNull { it.index == hIdx }
                Text(
                    text = if (showDiagnosticityBars && score != null) {
                        "$hLabel  [−:${score.inconsistencyScore} | +:${score.confirmationCount}]"
                    } else {
                        hLabel
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = if (showDiagnosticityBars && hIdx == eval.survivingHypothesisIndex) emerald else slate
                )
            }
        }
    }
}

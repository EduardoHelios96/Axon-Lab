package com.example.labs.fermi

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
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
import com.example.core.ui.LabSurfaceCard
import com.example.core.ui.MetricPill
import com.example.core.ui.MutatorBadge
import com.example.core.ui.StemExamSummaryCard
import com.example.core.ui.StemFormulaSheet
import com.example.core.ui.StemLabModeBar
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * FERMI-BENCH: 120Hz Log-Scale Interval Slider Canvas with strictly proper
 * Winkler Interval Score (log10), declared 80%/90% CI Brier calibration,
 * factor decomposition steppers, and SI Dimensional Consistency Checker.
 */
@Composable
fun FermiLabScreen(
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

    val amber = MaterialTheme.colorScheme.tertiary
    val cyan = MaterialTheme.colorScheme.primary
    val emerald = MaterialTheme.colorScheme.secondary
    val errorColor = MaterialTheme.colorScheme.error

    var mode by remember(startInExamMode) {
        mutableStateOf(if (startInExamMode) StemMode.EXAM else StemMode.SANDBOX)
    }
    var showFormulas by remember { mutableStateOf(false) }
    var hasSubmittedOnce by remember(startInExamMode) { mutableStateOf(false) }

    // Sandbox: factor decomposition + SI dimensional checker
    var factorA by remember { mutableIntStateOf(50) }
    var factorB by remember { mutableIntStateOf(200) }
    var factorC by remember { mutableIntStateOf(30) }
    var selectedEq by remember { mutableStateOf(FermiEngine.DIMENSIONAL_PRESETS.first()) }

    // Exam state
    var examRunKey by remember { mutableIntStateOf(0) }
    val examSet = remember(examRunKey) {
        FermiEngine.generateExamSet(StemProgressEngine.EXAM_QUESTION_COUNT, seed = System.currentTimeMillis() + examRunKey * 83L)
    }
    val baseTimerSec = remember(activeMutator) { MutatorEngine.adjustedTimerSec(150, activeMutator) }
    var examIdx by remember(examRunKey) { mutableIntStateOf(0) }
    var examCorrect by remember(examRunKey) { mutableIntStateOf(0) }
    var examStreak by remember(examRunKey) { mutableIntStateOf(0) }
    var examBestStreak by remember(examRunKey) { mutableIntStateOf(0) }
    var examRemainingSec by remember(examRunKey, baseTimerSec) { mutableIntStateOf(baseTimerSec) }
    var examFinished by remember(examRunKey) { mutableStateOf(false) }
    var questionStartMs by remember(examRunKey) { mutableLongStateOf(System.currentTimeMillis()) }
    var ciConfidence by remember(examRunKey, examIdx) { mutableDoubleStateOf(0.80) }
    var lastEval by remember(examRunKey) { mutableStateOf<Pair<FermiCase, FermiIntervalEvaluation>?>(null) }
    val solveTimes = remember(examRunKey) { mutableStateListOf<Long>() }
    val missedHints = remember(examRunKey) { mutableStateListOf<String>() }

    val currentCase = examSet.getOrNull(examIdx)
    var lowLog by remember(examRunKey, examIdx) {
        mutableFloatStateOf(((currentCase?.minLog10 ?: 1.0) + 1.0).toFloat())
    }
    var highLog by remember(examRunKey, examIdx) {
        mutableFloatStateOf(((currentCase?.maxLog10 ?: 5.0) - 1.0).toFloat())
    }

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
                    labId = StemLabId.FERMI,
                    timestampMs = System.currentTimeMillis(),
                    totalQuestions = examSet.size,
                    correctAnswers = examCorrect,
                    bestStreak = examBestStreak,
                    avgSolveMs = avgMs
                )
            )
        }
    }

    fun submitExamInterval() {
        val item = examSet.getOrNull(examIdx) ?: return
        val lo = 10.0.pow(minOf(lowLog, highLog).toDouble())
        val hi = 10.0.pow(maxOf(lowLog, highLog).toDouble())
        val eval = FermiEngine.evaluateInterval(lo, hi, item.referenceValue, ciConfidence)
        hasSubmittedOnce = true

        val solveMs = (System.currentTimeMillis() - questionStartMs).coerceAtLeast(100L)
        solveTimes.add(solveMs)
        questionStartMs = System.currentTimeMillis()

        // Strictly proper binary hit o in {0,1} at declared confidence p in {0.80, 0.90}
        onCalibrationRecorded(
            CalibrationRecord(
                id = "cal_${item.id}_${System.currentTimeMillis()}",
                moduleId = StemLabId.FERMI.registryId,
                conceptTag = item.domain.name.lowercase(),
                confidence = ciConfidence,
                correct = eval.hitInterval,
                timestampMs = System.currentTimeMillis()
            )
        )

        lastEval = item to eval
        if (eval.hitInterval) {
            audioEngine.playStemExactMatch()
            examCorrect += 1
            examStreak += 1
            if (examStreak > examBestStreak) examBestStreak = examStreak
        } else {
            audioEngine.playMiss()
            examStreak = 0
            val wFmt = ((eval.winklerScoreLog10 * 100.0).roundToInt() / 100.0)
            missedHints.add("${item.domain.label(isSpanish)}: ref=${FermiEngine.formatScientific(item.referenceValue)} ${item.unit}, S_α=$wFmt")
        }

        if (examIdx + 1 >= examSet.size) {
            examFinished = true
            val avgMs = if (solveTimes.isNotEmpty()) solveTimes.average().toLong() else 0L
            onExamCompleted(
                StemExamSessionRecord(
                    labId = StemLabId.FERMI,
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
                    IconButton(onClick = onBack, modifier = Modifier.testTag("fermi_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = if (isSpanish) "Volver" else "Back", tint = amber)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "FERMI-BENCH",
                            style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                            color = amber
                        )
                        Text(
                            text = if (isSpanish) "Orden de Magnitud, Winkler CI y SI" else "Order of Magnitude, Winkler CI & SI",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (activeMutator.isActive && mode == StemMode.EXAM) {
                        MutatorBadge(mutator = activeMutator, isSpanish = isSpanish)
                    }
                }
            }

            item {
                StemLabModeBar(
                    labId = StemLabId.FERMI,
                    mode = mode,
                    accent = amber,
                    isSpanish = isSpanish,
                    examRemainingSec = if (mode == StemMode.EXAM && !examFinished) examRemainingSec else null,
                    examProgressText = if (mode == StemMode.EXAM && !examFinished) "${examIdx + 1}/${examSet.size}" else null,
                    onModeChange = { next ->
                        mode = next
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
                    val product = factorA.toDouble() * factorB.toDouble() * factorC.toDouble()
                    LabSurfaceCard(borderColor = amber.copy(alpha = 0.42f)) {
                        Text(
                            text = if (isSpanish) "DESCOMPOSICIÓN EN FACTORES (a × b × c)" else "FACTOR DECOMPOSITION (a × b × c)",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                            color = amber
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FactorStepper("a", factorA, Modifier.weight(1f)) { factorA = it }
                            FactorStepper("b", factorB, Modifier.weight(1f)) { factorB = it }
                            FactorStepper("c", factorC, Modifier.weight(1f)) { factorC = it }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        MetricPill(
                            label = if (isSpanish) "PRODUCTO ESTIMADO" else "PRODUCT ESTIMATE",
                            value = "${FermiEngine.formatScientific(product)}  (10^${((log10(product) * 10).roundToInt() / 10.0)})",
                            accent = cyan,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                item {
                    LabSurfaceCard(borderColor = if (selectedEq.isConsistent) emerald.copy(alpha = 0.45f) else errorColor.copy(alpha = 0.50f)) {
                        Text(
                            text = if (isSpanish) "VERIFICADOR DIMENSIONAL SI [M, L, T, I, Θ]" else "SI DIMENSIONAL CHECKER [M, L, T, I, Θ]",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                            color = emerald
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FermiEngine.DIMENSIONAL_PRESETS.forEach { eq ->
                                FilterChip(
                                    selected = selectedEq.id == eq.id,
                                    onClick = { selectedEq = eq },
                                    label = { Text(eq.formula) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "LHS: ${selectedEq.lhs.format()}   |   RHS: ${selectedEq.rhs.format()}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (selectedEq.isConsistent) {
                                if (isSpanish) "✓ Consistente dimensionalmente" else "✓ Dimensionally consistent"
                            } else {
                                if (isSpanish) "✗ Inconsistencia dimensional (LHS ≠ RHS)" else "✗ Dimensional mismatch (LHS ≠ RHS)"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selectedEq.isConsistent) emerald else errorColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else {
                if (examFinished) {
                    item {
                        val avgMs = if (solveTimes.isNotEmpty()) solveTimes.average().toLong() else 0L
                        StemExamSummaryCard(
                            labCode = StemLabId.FERMI.code,
                            correctCount = examCorrect,
                            totalCount = examSet.size,
                            avgSolveMs = avgMs,
                            missedHints = missedHints.toList(),
                            accent = amber,
                            isSpanish = isSpanish,
                            onRetryExam = { examRunKey += 1 },
                            onBackToSandbox = { mode = StemMode.SANDBOX }
                        )
                    }
                } else if (currentCase != null) {
                    if (lastEval != null) {
                        val (prevCase, ev) = lastEval!!
                        item {
                            val tColor = Color(ev.tier.colorHex)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = tColor.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, tColor.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "${if (ev.hitInterval) "✓ HIT" else "✗ MISS"} · ${ev.tier.label(isSpanish)} · S_α=${((ev.winklerScoreLog10 * 100).roundToInt() / 100.0)}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                                        color = tColor
                                    )
                                    Text(
                                        text = "${prevCase.assumption(isSpanish)} (ref ${FermiEngine.formatScientific(prevCase.referenceValue)} ${prevCase.unit})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                }
                            }
                        }
                    }

                    item {
                        LabSurfaceCard(borderColor = amber.copy(alpha = 0.48f)) {
                            Text(
                                text = "#${examIdx + 1}/${examSet.size} · ${currentCase.domain.label(isSpanish).uppercase()}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                                color = amber
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = currentCase.prompt(isSpanish),
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = (15f * readoutScale.multiplier).sp),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            if (activeMutator != ChaosMutator.NO_HINTS) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "${if (isSpanish) "Pista:" else "Hint:"} ${currentCase.factorsHint(isSpanish)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cyan
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))

                            LogIntervalCanvas(
                                minLog = currentCase.minLog10.toFloat(),
                                maxLog = currentCase.maxLog10.toFloat(),
                                lowLog = minOf(lowLog, highLog),
                                highLog = maxOf(lowLog, highLog),
                                accent = amber,
                                cyan = cyan
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            val loVal = 10.0.pow(minOf(lowLog, highLog).toDouble())
                            val hiVal = 10.0.pow(maxOf(lowLog, highLog).toDouble())
                            Text(
                                text = "[ ${FermiEngine.formatScientific(loVal)}  —  ${FermiEngine.formatScientific(hiVal)} ] ${currentCase.unit}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                                color = amber
                            )
                            Slider(
                                value = lowLog,
                                onValueChange = { lowLog = it.coerceAtMost(highLog - 0.1f) },
                                valueRange = currentCase.minLog10.toFloat()..currentCase.maxLog10.toFloat(),
                                colors = SliderDefaults.colors(thumbColor = cyan, activeTrackColor = cyan)
                            )
                            Slider(
                                value = highLog,
                                onValueChange = { highLog = it.coerceAtLeast(lowLog + 0.1f) },
                                valueRange = currentCase.minLog10.toFloat()..currentCase.maxLog10.toFloat(),
                                colors = SliderDefaults.colors(thumbColor = amber, activeTrackColor = amber)
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = ciConfidence == 0.80,
                                    onClick = { ciConfidence = 0.80 },
                                    label = { Text("CI 80% (α=0.2)") },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("fermi_ci_80")
                                )
                                FilterChip(
                                    selected = ciConfidence == 0.90,
                                    onClick = { ciConfidence = 0.90 },
                                    label = { Text("CI 90% (α=0.1)") },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("fermi_ci_90")
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = ::submitExamInterval,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("fermi_submit_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = amber,
                                    contentColor = MaterialTheme.colorScheme.background
                                )
                            ) {
                                Text(
                                    text = if (isSpanish) "Confirmar Intervalo (Winkler)" else "Submit Interval (Winkler)",
                                    fontWeight = FontWeight.Bold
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
            labId = StemLabId.FERMI,
            isSpanish = isSpanish,
            onDismiss = { showFormulas = false }
        )
    }
}

@Composable
private fun FactorStepper(label: String, value: Int, modifier: Modifier = Modifier, onChange: (Int) -> Unit) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f))
    ) {
        Column(modifier = Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                value.toString(),
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedButton(
                    onClick = { onChange((value / 2).coerceAtLeast(1)) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = PaddingValues(0.dp)
                ) { Text("÷2") }
                OutlinedButton(
                    onClick = { onChange((value * 2).coerceAtMost(100_000)) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = PaddingValues(0.dp)
                ) { Text("×2") }
            }
        }
    }
}

@Composable
private fun LogIntervalCanvas(
    minLog: Float,
    maxLog: Float,
    lowLog: Float,
    highLog: Float,
    accent: Color,
    cyan: Color
) {
    val barCorner = remember { CornerRadius(12f, 12f) }
    val track = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    val tickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    val span = (maxLog - minLog).coerceAtLeast(0.5f)

    Canvas(modifier = Modifier.fillMaxWidth().height(38.dp).testTag("fermi_log_canvas")) {
        drawRoundRect(color = track, topLeft = Offset.Zero, size = size, cornerRadius = barCorner)
        val loFrac = ((lowLog - minLog) / span).coerceIn(0f, 1f)
        val hiFrac = ((highLog - minLog) / span).coerceIn(loFrac, 1f)
        drawRoundRect(
            color = accent.copy(alpha = 0.35f),
            topLeft = Offset(size.width * loFrac, 0f),
            size = Size((size.width * (hiFrac - loFrac)).coerceAtLeast(4f), size.height),
            cornerRadius = barCorner
        )
        val startTick = minLog.toInt()
        val endTick = maxLog.toInt()
        for (t in startTick..endTick) {
            val f = ((t - minLog) / span).coerceIn(0f, 1f)
            val x = size.width * f
            drawLine(tickColor, Offset(x, size.height * 0.65f), Offset(x, size.height), strokeWidth = 2f)
        }
        drawCircle(cyan, radius = 10f, center = Offset(size.width * loFrac, size.height / 2f))
        drawCircle(accent, radius = 10f, center = Offset(size.width * hiFrac, size.height / 2f))
    }
}

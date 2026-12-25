package com.example.labs.bayes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.example.core.ui.ConfidenceSlider
import com.example.core.ui.LabSurfaceCard
import com.example.core.ui.MetricPill
import com.example.core.ui.MutatorBadge
import com.example.core.ui.StemExamSummaryCard
import com.example.core.ui.StemFormulaSheet
import com.example.core.ui.StemLabModeBar
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * BAYES-LAB: Dark Neuro-Lab Bayesian inference trainer with a 10x10 Natural Frequency
 * Icon Grid Canvas (TP/FP/FN/TN), prior-to-posterior bar, live Sandbox sliders,
 * and strictly proper binary-call Exam mode gated by ConfidenceSlider.
 */
@Composable
fun BayesLabScreen(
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

    val accent = MaterialTheme.colorScheme.primary
    val emerald = MaterialTheme.colorScheme.secondary
    val amber = MaterialTheme.colorScheme.tertiary
    val errorColor = MaterialTheme.colorScheme.error
    val slateColor = MaterialTheme.colorScheme.onSurfaceVariant

    var mode by remember(startInExamMode) {
        mutableStateOf(if (startInExamMode) StemMode.EXAM else StemMode.SANDBOX)
    }
    var showFormulas by remember { mutableStateOf(false) }
    var hasSubmittedOnce by remember(startInExamMode) { mutableStateOf(false) }

    // Sandbox live sliders
    var priorPct by remember { mutableFloatStateOf(5f) }
    var sensPct by remember { mutableFloatStateOf(95f) }
    var specPct by remember { mutableFloatStateOf(90f) }

    val sandboxResult = remember(priorPct, sensPct, specPct) {
        BayesEngine.compute(
            prior = priorPct / 100.0,
            sensitivity = sensPct / 100.0,
            specificity = specPct / 100.0
        )
    }

    // Exam state
    var examRunKey by remember { mutableIntStateOf(0) }
    val examSet = remember(examRunKey) {
        BayesEngine.generateExamSet(StemProgressEngine.EXAM_QUESTION_COUNT, seed = System.currentTimeMillis() + examRunKey * 97L)
    }
    val baseTimerSec = remember(activeMutator) { MutatorEngine.adjustedTimerSec(150, activeMutator) }
    var examIdx by remember(examRunKey) { mutableIntStateOf(0) }
    var examCorrect by remember(examRunKey) { mutableIntStateOf(0) }
    var examStreak by remember(examRunKey) { mutableIntStateOf(0) }
    var examBestStreak by remember(examRunKey) { mutableIntStateOf(0) }
    var examRemainingSec by remember(examRunKey, baseTimerSec) { mutableIntStateOf(baseTimerSec) }
    var examFinished by remember(examRunKey) { mutableStateOf(false) }
    var questionStartMs by remember(examRunKey) { mutableLongStateOf(System.currentTimeMillis()) }
    var estPosteriorPct by remember(examRunKey, examIdx) { mutableFloatStateOf(50f) }
    var predictedOver50 by remember(examRunKey, examIdx) { mutableStateOf(false) }
    var awaitingConfidence by remember(examRunKey, examIdx) { mutableStateOf(false) }
    var lastDerivation by remember(examRunKey) { mutableStateOf<String?>(null) }
    var lastPassed by remember(examRunKey) { mutableStateOf<Boolean?>(null) }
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
                    labId = StemLabId.BAYES,
                    timestampMs = System.currentTimeMillis(),
                    totalQuestions = examSet.size,
                    correctAnswers = examCorrect,
                    bestStreak = examBestStreak,
                    avgSolveMs = avgMs
                )
            )
        }
    }

    fun submitExamAnswer(confidence: Double) {
        val problem = examSet.getOrNull(examIdx) ?: return
        val eval = BayesEngine.evaluate(problem, estPosteriorPct / 100.0, predictedOver50)
        hasSubmittedOnce = true
        awaitingConfidence = false

        val solveMs = (System.currentTimeMillis() - questionStartMs).coerceAtLeast(100L)
        solveTimes.add(solveMs)
        questionStartMs = System.currentTimeMillis()

        // Strictly proper Brier outcome o_i in {0,1} tied to binary threshold call (P(H|E) >= 50%?)
        onCalibrationRecorded(
            CalibrationRecord(
                id = "cal_${problem.id}_${System.currentTimeMillis()}",
                moduleId = StemLabId.BAYES.registryId,
                conceptTag = problem.conceptTag,
                confidence = confidence,
                correct = eval.binaryCallCorrect,
                timestampMs = System.currentTimeMillis()
            )
        )

        lastPassed = eval.fullPass
        if (eval.fullPass) {
            audioEngine.playStemExactMatch()
            examCorrect += 1
            examStreak += 1
            if (examStreak > examBestStreak) examBestStreak = examStreak
            lastDerivation = null
        } else {
            audioEngine.playMiss()
            examStreak = 0
            val errPct = (eval.posteriorErrorAbs * 100.0).roundToInt()
            val hint = "${problem.domain.label(isSpanish)}: Δ=$errPct% · ${problem.derivation(isSpanish)}"
            missedHints.add(hint)
            lastDerivation = problem.derivation(isSpanish)
        }

        if (examIdx + 1 >= examSet.size) {
            examFinished = true
            val avgMs = if (solveTimes.isNotEmpty()) solveTimes.average().toLong() else 0L
            onExamCompleted(
                StemExamSessionRecord(
                    labId = StemLabId.BAYES,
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

    val currentExamProblem = examSet.getOrNull(examIdx)
    val visualResult = if (mode == StemMode.EXAM && currentExamProblem != null && !examFinished) {
        remember(currentExamProblem) {
            BayesEngine.compute(
                prior = currentExamProblem.prior,
                sensitivity = currentExamProblem.sensitivity,
                specificity = currentExamProblem.specificity
            )
        }
    } else {
        sandboxResult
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
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("bayes_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = if (isSpanish) "Volver" else "Back",
                            tint = accent
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "BAYES-LAB",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = accent
                        )
                        Text(
                            text = if (isSpanish) "Inferencia Bayesiana y Frecuencias Naturales" else "Bayesian Inference & Natural Frequencies",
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
                    labId = StemLabId.BAYES,
                    mode = mode,
                    accent = accent,
                    isSpanish = isSpanish,
                    examRemainingSec = if (mode == StemMode.EXAM && !examFinished) examRemainingSec else null,
                    examProgressText = if (mode == StemMode.EXAM && !examFinished) "${examIdx + 1}/${examSet.size}" else null,
                    onModeChange = { next ->
                        mode = next
                        awaitingConfidence = false
                        if (next == StemMode.EXAM) {
                            examRunKey += 1
                        }
                    },
                    onOpenFormulaSheet = {
                        if (!hideFormulasUntilSubmit || hasSubmittedOnce || mode == StemMode.SANDBOX) {
                            showFormulas = true
                        }
                    }
                )
            }

            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accent.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Info, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                        Text(
                            text = if (isSpanish) {
                                "Uso estrictamente educativo — modelado probabilístico sin fines de diagnóstico ni consejo médico."
                            } else {
                                "Educational modeling only — NOT for medical diagnosis, treatment, or clinical advice."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (mode == StemMode.SANDBOX) {
                item {
                    NaturalFrequencyGridCard(
                        grid = visualResult.grid100,
                        prior = visualResult.prior,
                        posterior = visualResult.posteriorGivenPositive,
                        tpColor = emerald,
                        fpColor = errorColor,
                        fnColor = amber,
                        tnColor = slateColor.copy(alpha = 0.28f),
                        accent = accent,
                        isSpanish = isSpanish,
                        hidePosteriorNumeric = false
                    )
                }

                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricPill(
                            label = "P(H|+)",
                            value = BayesEngine.formatPercent(sandboxResult.posteriorGivenPositive, 1),
                            accent = accent,
                            modifier = Modifier.weight(1f)
                        )
                        MetricPill(
                            label = "LR+",
                            value = BayesEngine.formatRatio(sandboxResult.lrPositive),
                            accent = emerald,
                            modifier = Modifier.weight(1f)
                        )
                        MetricPill(
                            label = "LR−",
                            value = BayesEngine.formatRatio(sandboxResult.lrNegative),
                            accent = amber,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item {
                    LabSurfaceCard(borderColor = accent.copy(alpha = 0.35f)) {
                        val fs = (13f * readoutScale.multiplier).sp
                        BayesSliderRow(
                            label = if (isSpanish) "Prevalencia P(H)" else "Prior P(H)",
                            valuePct = priorPct,
                            range = 1f..80f,
                            accent = accent,
                            fontSize = fs,
                            onChange = { priorPct = it }
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        BayesSliderRow(
                            label = if (isSpanish) "Sensibilidad P(+|H)" else "Sensitivity P(+|H)",
                            valuePct = sensPct,
                            range = 50f..99f,
                            accent = emerald,
                            fontSize = fs,
                            onChange = { sensPct = it }
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        BayesSliderRow(
                            label = if (isSpanish) "Especificidad P(−|¬H)" else "Specificity P(−|¬H)",
                            valuePct = specPct,
                            range = 50f..99f,
                            accent = amber,
                            fontSize = fs,
                            onChange = { specPct = it }
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (isSpanish) {
                                "Odds previas: ${BayesEngine.formatRatio(sandboxResult.priorOdds)}  →  Odds post: ${BayesEngine.formatRatio(sandboxResult.posteriorOdds)}  |  P(H|−): ${BayesEngine.formatPercent(sandboxResult.posteriorGivenNegative, 1)}"
                            } else {
                                "Prior odds: ${BayesEngine.formatRatio(sandboxResult.priorOdds)}  →  Post odds: ${BayesEngine.formatRatio(sandboxResult.posteriorOdds)}  |  P(H|−): ${BayesEngine.formatPercent(sandboxResult.posteriorGivenNegative, 1)}"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                if (examFinished) {
                    item {
                        val avgMs = if (solveTimes.isNotEmpty()) solveTimes.average().toLong() else 0L
                        StemExamSummaryCard(
                            labCode = StemLabId.BAYES.code,
                            correctCount = examCorrect,
                            totalCount = examSet.size,
                            avgSolveMs = avgMs,
                            missedHints = missedHints.toList(),
                            accent = accent,
                            isSpanish = isSpanish,
                            onRetryExam = { examRunKey += 1 },
                            onBackToSandbox = { mode = StemMode.SANDBOX }
                        )
                    }
                } else if (currentExamProblem != null) {
                    item {
                        LabSurfaceCard(borderColor = amber.copy(alpha = 0.50f)) {
                            Text(
                                text = "${currentExamProblem.domain.label(isSpanish).uppercase()} · #${examIdx + 1}/${examSet.size}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = amber
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = currentExamProblem.prompt(isSpanish),
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = (15f * readoutScale.multiplier).sp
                                ),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            if (activeMutator == ChaosMutator.DISTRACTOR_NOISE) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = if (isSpanish) {
                                        "Distractor: tamaño de muestra nominal N=${MutatorEngine.distractorValue(examRunKey * 19L + examIdx, 400)} (irrelevante para P(H|+))."
                                    } else {
                                        "Distractor: nominal batch size N=${MutatorEngine.distractorValue(examRunKey * 19L + examIdx, 400)} (irrelevant to P(H|+))."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = amber
                                )
                            }
                        }
                    }

                    if (!currentExamProblem.isSequential) {
                        item {
                            NaturalFrequencyGridCard(
                                grid = visualResult.grid100,
                                prior = visualResult.prior,
                                posterior = estPosteriorPct / 100.0,
                                tpColor = emerald,
                                fpColor = errorColor,
                                fnColor = amber,
                                tnColor = slateColor.copy(alpha = 0.28f),
                                accent = accent,
                                isSpanish = isSpanish,
                                hidePosteriorNumeric = true
                            )
                        }
                    }

                    if (lastDerivation != null && lastPassed == false) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = errorColor.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, errorColor.copy(alpha = 0.45f)),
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
                        LabSurfaceCard(borderColor = accent.copy(alpha = 0.45f)) {
                            BayesSliderRow(
                                label = if (isSpanish) "Tu estimación P(H|E)" else "Your estimate P(H|E)",
                                valuePct = estPosteriorPct,
                                range = 0f..100f,
                                accent = accent,
                                fontSize = (13f * readoutScale.multiplier).sp,
                                onChange = { estPosteriorPct = it }
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = if (isSpanish) "Llamada binaria (calibración Brier): ¿P(H|E) ≥ 50%?" else "Binary call (Brier calibration): Is P(H|E) ≥ 50%?",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = !predictedOver50,
                                    onClick = { predictedOver50 = false },
                                    label = { Text(if (isSpanish) "No (< 50%)" else "No (< 50%)") },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("bayes_call_no"),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = amber.copy(alpha = 0.22f),
                                        selectedLabelColor = amber
                                    )
                                )
                                FilterChip(
                                    selected = predictedOver50,
                                    onClick = { predictedOver50 = true },
                                    label = { Text(if (isSpanish) "Sí (≥ 50%)" else "Yes (≥ 50%)") },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("bayes_call_yes"),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = emerald.copy(alpha = 0.22f),
                                        selectedLabelColor = emerald
                                    )
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            if (!awaitingConfidence) {
                                Button(
                                    onClick = { awaitingConfidence = true },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("bayes_submit_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = accent,
                                        contentColor = MaterialTheme.colorScheme.background
                                    )
                                ) {
                                    Text(
                                        text = if (isSpanish) "Registrar respuesta (±2% tol.)" else "Lock Answer (±2% tol.)",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            } else {
                                ConfidenceSlider(
                                    accent = accent,
                                    isSpanish = isSpanish,
                                    promptLabel = if (isSpanish) "Confianza en tu llamada ≥50%" else "Confidence in your ≥50% call",
                                    onConfirm = ::submitExamAnswer,
                                    onCancel = { awaitingConfidence = false },
                                    tagPrefix = "bayes_conf"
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
            labId = StemLabId.BAYES,
            isSpanish = isSpanish,
            onDismiss = { showFormulas = false }
        )
    }
}

@Composable
private fun BayesSliderRow(
    label: String,
    valuePct: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    fontSize: androidx.compose.ui.unit.TextUnit,
    onChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = label, style = MaterialTheme.typography.labelMedium.copy(fontSize = fontSize), color = MaterialTheme.colorScheme.onBackground)
            Text(
                text = "${valuePct.roundToInt()}%",
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = fontSize, fontWeight = FontWeight.Bold),
                color = accent
            )
        }
        Slider(
            value = valuePct,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        )
    }
}

@Composable
private fun NaturalFrequencyGridCard(
    grid: NaturalFrequencyGrid,
    prior: Double,
    posterior: Double,
    tpColor: Color,
    fpColor: Color,
    fnColor: Color,
    tnColor: Color,
    accent: Color,
    isSpanish: Boolean,
    hidePosteriorNumeric: Boolean
) {
    val cellCorner = remember { CornerRadius(6f, 6f) }
    val barCorner = remember { CornerRadius(10f, 10f) }
    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)

    LabSurfaceCard(borderColor = accent.copy(alpha = 0.40f)) {
        Text(
            text = if (isSpanish) "MATRIZ 10×10 DE FRECUENCIAS NATURALES (N=100)" else "10×10 NATURAL FREQUENCY GRID (N=100)",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
            color = accent
        )
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Zero-allocation Canvas drawing 100 rounded cells
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .aspectRatio(1f)
                    .testTag("bayes_frequency_grid")
            ) {
                val gap = size.width * 0.018f
                val cellSize = (size.width - gap * 9f) / 10f
                val tpEnd = grid.tp
                val fnEnd = tpEnd + grid.fn
                val fpEnd = fnEnd + grid.fp

                for (idx in 0 until 100) {
                    val row = idx / 10
                    val col = idx % 10
                    val color = when {
                        idx < tpEnd -> tpColor
                        idx < fnEnd -> fnColor
                        idx < fpEnd -> fpColor
                        else -> tnColor
                    }
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(col * (cellSize + gap), row * (cellSize + gap)),
                        size = Size(cellSize, cellSize),
                        cornerRadius = cellCorner
                    )
                }
            }

            Column(
                modifier = Modifier.weight(0.75f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LegendRow("TP", "${grid.tp}", tpColor)
                LegendRow("FN", "${grid.fn}", fnColor)
                LegendRow("FP", "${grid.fp}", fpColor)
                LegendRow("TN", "${grid.tn}", MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = if (hidePosteriorNumeric) {
                if (isSpanish) "Prior → Tu estimación visual" else "Prior → Your estimate bar"
            } else {
                if (isSpanish) {
                    "Prior ${BayesEngine.formatPercent(prior, 0)} → Posterior ${BayesEngine.formatPercent(posterior, 1)}"
                } else {
                    "Prior ${BayesEngine.formatPercent(prior, 0)} → Posterior ${BayesEngine.formatPercent(posterior, 1)}"
                }
            },
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(6.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
        ) {
            val halfH = (size.height - 4f) / 2f
            drawRoundRect(color = trackColor, topLeft = Offset.Zero, size = Size(size.width, halfH), cornerRadius = barCorner)
            drawRoundRect(
                color = fnColor.copy(alpha = 0.85f),
                topLeft = Offset.Zero,
                size = Size((size.width * prior.toFloat().coerceIn(0f, 1f)), halfH),
                cornerRadius = barCorner
            )
            val y2 = halfH + 4f
            drawRoundRect(color = trackColor, topLeft = Offset(0f, y2), size = Size(size.width, halfH), cornerRadius = barCorner)
            drawRoundRect(
                color = accent,
                topLeft = Offset(0f, y2),
                size = Size((size.width * posterior.toFloat().coerceIn(0f, 1f)), halfH),
                cornerRadius = barCorner
            )
        }
    }
}

@Composable
private fun LegendRow(tag: String, value: String, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(modifier = Modifier.size(10.dp), shape = RoundedCornerShape(3.dp), color = color) {}
            Text(
                text = tag,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
            color = color
        )
    }
}

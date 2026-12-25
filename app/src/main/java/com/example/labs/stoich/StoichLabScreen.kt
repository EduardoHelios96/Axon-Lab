package com.example.labs.stoich

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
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
import androidx.compose.ui.draw.clip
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
import com.example.core.ui.MutatorBadge
import com.example.core.ui.StemExamSummaryCard
import com.example.core.ui.StemFormulaSheet
import com.example.core.ui.StemLabModeBar
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay

@Composable
fun StoichLabScreen(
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

    var mode by remember(startInExamMode) { mutableStateOf(if (startInExamMode) StemMode.EXAM else StemMode.SANDBOX) }
    var showFormulas by remember { mutableStateOf(false) }
    var hasSubmittedOnce by remember(startInExamMode) { mutableStateOf(false) }
    var awaitingConfidence by remember { mutableStateOf(false) }

    var equationIdx by remember { mutableIntStateOf(0) }
    var examRunKey by remember { mutableIntStateOf(0) }
    val examQueue = remember(examRunKey) {
        StoichEngine.equations.shuffled().take(StemProgressEngine.EXAM_QUESTION_COUNT)
    }
    val baseTimerSec = remember(activeMutator) { MutatorEngine.adjustedTimerSec(180, activeMutator) }
    var examIdx by remember(examRunKey) { mutableIntStateOf(0) }
    var examCorrect by remember(examRunKey) { mutableIntStateOf(0) }
    var examStreak by remember(examRunKey) { mutableIntStateOf(0) }
    var examBestStreak by remember(examRunKey) { mutableIntStateOf(0) }
    var examRemainingSec by remember(examRunKey, baseTimerSec) { mutableIntStateOf(baseTimerSec) }
    var examFinished by remember(examRunKey) { mutableStateOf(false) }
    var qStartMs by remember(examRunKey) { mutableLongStateOf(System.currentTimeMillis()) }
    val solveTimes = remember(examRunKey) { mutableStateListOf<Long>() }
    val missedHints = remember(examRunKey) { mutableStateListOf<String>() }

    val equation = if (mode == StemMode.EXAM) examQueue[examIdx] else StoichEngine.equations[equationIdx]
    val stateKey = "${mode.name}_${examRunKey}_${examIdx}_${equation.id}"

    val coeffs = remember(stateKey) {
        mutableStateListOf<Int>().apply { repeat(equation.totalTerms) { add(1) } }
    }
    val evaluation = remember(stateKey, coeffs.toList()) {
        StoichEngine.evaluate(equation, coeffs.toList())
    }

    var prevBalanced by remember(stateKey) { mutableStateOf(false) }
    val exactNow = evaluation.status == StoichStatus.BALANCED_EXACT
    LaunchedEffect(exactNow) {
        if (exactNow && !prevBalanced) audioEngine.playStemExactMatch()
        prevBalanced = exactNow
    }

    LaunchedEffect(mode, examRunKey, examFinished) {
        if (mode != StemMode.EXAM || examFinished) return@LaunchedEffect
        qStartMs = System.currentTimeMillis()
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
                    labId = StemLabId.STOICH,
                    timestampMs = System.currentTimeMillis(),
                    totalQuestions = examQueue.size,
                    correctAnswers = examCorrect,
                    bestStreak = examBestStreak,
                    avgSolveMs = avgMs
                )
            )
        }
    }

    if (showFormulas) {
        StemFormulaSheet(StemLabId.STOICH, isSpanish = isSpanish, onDismiss = { showFormulas = false })
    }

    val emerald = MaterialTheme.colorScheme.secondary
    val amber = MaterialTheme.colorScheme.tertiary
    val coral = MaterialTheme.colorScheme.error
    val statusColor = when (evaluation.status) {
        StoichStatus.BALANCED_EXACT -> emerald
        StoichStatus.VALID_NOT_REDUCED -> amber
        StoichStatus.UNBALANCED -> coral
    }
    val readoutSp = (13f * readoutScale.multiplier).sp

    fun commitExamStep(confidence: Double) {
        val nowMs = System.currentTimeMillis()
        val elapsed = (nowMs - qStartMs).coerceAtLeast(100L)
        solveTimes.add(elapsed)
        hasSubmittedOnce = true
        awaitingConfidence = false
        onCalibrationRecorded(
            CalibrationRecord(
                id = "stoich_${nowMs}_$examIdx",
                moduleId = StemLabId.STOICH.registryId,
                conceptTag = equation.id,
                confidence = confidence,
                correct = exactNow,
                timestampMs = nowMs
            )
        )
        if (exactNow) {
            examCorrect += 1
            examStreak += 1
            if (examStreak > examBestStreak) examBestStreak = examStreak
            audioEngine.playStemExactMatch()
        } else {
            examStreak = 0
            missedHints.add("${equation.reactants.joinToString("+")} → ${equation.solution.joinToString(",")}")
            audioEngine.playMiss()
        }
        if (examIdx < examQueue.lastIndex) {
            examIdx += 1
            qStartMs = System.currentTimeMillis()
        } else {
            examFinished = true
            val avgMs = if (solveTimes.isNotEmpty()) solveTimes.average().toLong() else 0L
            onExamCompleted(
                StemExamSessionRecord(
                    labId = StemLabId.STOICH,
                    timestampMs = nowMs,
                    totalQuestions = examQueue.size,
                    correctAnswers = examCorrect,
                    bestStreak = examBestStreak,
                    avgSolveMs = avgMs
                )
            )
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 620.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("stoich_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = if (isSpanish) "Volver" else "Back",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                        Text(
                            text = "STOICH-LAB · ${if (isSpanish) "Estequiometría" else "Stoichiometry"}",
                            style = MaterialTheme.typography.titleMedium,
                            color = emerald,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (mode == StemMode.EXAM) {
                                "${examIdx + 1}/${examQueue.size} · ${equation.difficulty.label(isSpanish)}"
                            } else {
                                "${equationIdx + 1}/${StoichEngine.equations.size} · ${if (isSpanish) equation.categoryEs else equation.categoryEn} · ${equation.difficulty.label(isSpanish)}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (mode == StemMode.SANDBOX) {
                        Row {
                            IconButton(
                                onClick = {
                                    equationIdx = (equationIdx - 1 + StoichEngine.equations.size) % StoichEngine.equations.size
                                },
                                modifier = Modifier.testTag("stoich_prev_button")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.NavigateBefore, contentDescription = if (isSpanish) "Anterior" else "Previous")
                            }
                            IconButton(
                                onClick = { equationIdx = (equationIdx + 1) % StoichEngine.equations.size },
                                modifier = Modifier.testTag("stoich_next_button")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.NavigateNext, contentDescription = if (isSpanish) "Siguiente" else "Next")
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.widthIn(min = 48.dp))
                    }
                }
            }

            item {
                StemLabModeBar(
                    labId = StemLabId.STOICH,
                    mode = mode,
                    accent = emerald,
                    isSpanish = isSpanish,
                    examRemainingSec = if (mode == StemMode.EXAM && !examFinished) examRemainingSec else null,
                    examProgressText = "${examIdx + 1}/${examQueue.size}",
                    onModeChange = { next ->
                        mode = next
                        awaitingConfidence = false
                        if (next == StemMode.EXAM) examRunKey += 1
                    },
                    onOpenFormulaSheet = {
                        if (!hideFormulasUntilSubmit || hasSubmittedOnce || examFinished || mode == StemMode.SANDBOX) {
                            showFormulas = true
                        }
                    }
                )
            }

            if (mode == StemMode.EXAM && examFinished) {
                item {
                    val avgMs = if (solveTimes.isNotEmpty()) solveTimes.average().toLong() else 0L
                    StemExamSummaryCard(
                        labCode = StemLabId.STOICH.code,
                        correctCount = examCorrect,
                        totalCount = examQueue.size,
                        avgSolveMs = avgMs,
                        missedHints = missedHints,
                        accent = emerald,
                        isSpanish = isSpanish,
                        onRetryExam = { examRunKey += 1 },
                        onBackToSandbox = { mode = StemMode.SANDBOX }
                    )
                }
            } else {
                item {
                    LabSurfaceCard(borderColor = statusColor.copy(alpha = 0.45f)) {
                        val lhsText = equation.reactants.mapIndexed { i, f ->
                            val c = coeffs[i]
                            "${if (c > 1) "$c " else ""}${StoichEngine.formatSubscripts(f)}"
                        }.joinToString(" + ")
                        val offset = equation.reactants.size
                        val rhsText = equation.products.mapIndexed { i, f ->
                            val c = coeffs[offset + i]
                            "${if (c > 1) "$c " else ""}${StoichEngine.formatSubscripts(f)}"
                        }.joinToString(" + ")

                        Text(
                            text = "$lhsText  →  $rhsText",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = readoutSp * 1.25f
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (exactNow) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = statusColor
                                )
                                Text(
                                    text = if (mode == StemMode.EXAM && activeMutator == ChaosMutator.NO_HINTS && !hasSubmittedOnce) {
                                        if (isSpanish) "Pistas ocultas hasta confirmar." else "Hints hidden until submit."
                                    } else {
                                        if (isSpanish) evaluation.hintEs else evaluation.hintEn
                                    },
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = readoutSp),
                                    color = if (mode == StemMode.EXAM && activeMutator == ChaosMutator.NO_HINTS && !hasSubmittedOnce) MaterialTheme.colorScheme.tertiary else statusColor
                                )
                            }
                            if (mode == StemMode.EXAM) MutatorBadge(activeMutator, isSpanish)
                        }
                        if (mode == StemMode.EXAM && activeMutator == ChaosMutator.DISTRACTOR_NOISE) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (isSpanish) "Dato ruido (ignorar): T=${298 + examIdx * 20}K, P=${MutatorEngine.distractorValue(examIdx * 13L)}atm" else "Noise (ignore): T=${298 + examIdx * 20}K, P=${MutatorEngine.distractorValue(examIdx * 13L)}atm",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (mode == StemMode.EXAM) {
                            Spacer(modifier = Modifier.height(10.dp))
                            if (!awaitingConfidence) {
                                Button(
                                    onClick = { awaitingConfidence = true },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("stoich_exam_submit")
                                ) {
                                    Text(if (isSpanish) "Validar y continuar" else "Check & Next")
                                }
                            } else {
                                ConfidenceSlider(
                                    accent = emerald,
                                    isSpanish = isSpanish,
                                    onConfirm = { conf -> commitExamStep(conf) },
                                    onCancel = { awaitingConfidence = false },
                                    tagPrefix = "stoich_conf"
                                )
                            }
                        }
                    }
                }

                item {
                    LabSurfaceCard {
                        Text(
                            text = if (isSpanish) "REACTIVOS (LHS)" else "REACTANTS (LHS)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            equation.reactants.forEachIndexed { idx, formula ->
                                CoefficientStepperRow(
                                    formula = formula,
                                    value = coeffs[idx],
                                    isSpanish = isSpanish,
                                    readoutSp = readoutSp,
                                    tagPrefix = "stoich_r_$idx",
                                    onDecrement = { if (coeffs[idx] > 1) coeffs[idx] = coeffs[idx] - 1 },
                                    onIncrement = { if (coeffs[idx] < 20) coeffs[idx] = coeffs[idx] + 1 }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = if (isSpanish) "PRODUCTOS (RHS)" else "PRODUCTS (RHS)",
                            style = MaterialTheme.typography.labelSmall,
                            color = emerald
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        val offset = equation.reactants.size
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            equation.products.forEachIndexed { idx, formula ->
                                val cIdx = offset + idx
                                CoefficientStepperRow(
                                    formula = formula,
                                    value = coeffs[cIdx],
                                    isSpanish = isSpanish,
                                    readoutSp = readoutSp,
                                    tagPrefix = "stoich_p_$idx",
                                    onDecrement = { if (coeffs[cIdx] > 1) coeffs[cIdx] = coeffs[cIdx] - 1 },
                                    onIncrement = { if (coeffs[cIdx] < 20) coeffs[cIdx] = coeffs[cIdx] + 1 }
                                )
                            }
                        }
                    }
                }

                item {
                    LabSurfaceCard {
                        Text(
                            text = if (isSpanish) "CONSERVACIÓN POR ELEMENTO (IZQ vs DER)" else "ATOM CONSERVATION (LHS vs RHS)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        val maxCount = evaluation.elementBalances
                            .maxOfOrNull { maxOf(it.leftCount, it.rightCount) }
                            ?.coerceAtLeast(1) ?: 1

                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            evaluation.elementBalances.forEach { el ->
                                val barColor = when {
                                    el.isBalanced && evaluation.gcdOfCoefficients == 1 -> emerald
                                    el.isBalanced -> amber
                                    else -> coral
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            text = el.symbol,
                                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = readoutSp),
                                            color = barColor,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${el.leftCount}  vs  ${el.rightCount}",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = readoutSp),
                                            color = MaterialTheme.colorScheme.onBackground
                                        )
                                    }
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Box(
                                            modifier = Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                                        ) {
                                            Box(
                                                modifier = Modifier.fillMaxWidth((el.leftCount.toFloat() / maxCount).coerceIn(0f, 1f)).height(8.dp).clip(RoundedCornerShape(4.dp)).background(barColor)
                                            )
                                        }
                                        Box(
                                            modifier = Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                                        ) {
                                            Box(
                                                modifier = Modifier.fillMaxWidth((el.rightCount.toFloat() / maxCount).coerceIn(0f, 1f)).height(8.dp).clip(RoundedCornerShape(4.dp)).background(barColor.copy(alpha = 0.78f))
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
}

@Composable
private fun CoefficientStepperRow(
    formula: String,
    value: Int,
    isSpanish: Boolean,
    readoutSp: androidx.compose.ui.unit.TextUnit,
    tagPrefix: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = StoichEngine.formatSubscripts(formula),
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = readoutSp * 1.15f),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(start = 8.dp)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDecrement, enabled = value > 1, modifier = Modifier.testTag("${tagPrefix}_dec")) {
                    Icon(Icons.Rounded.Remove, contentDescription = if (isSpanish) "Reducir $formula" else "Decrease $formula")
                }
                Text(
                    text = value.toString(),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = readoutSp * 1.15f
                    ),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.widthIn(min = 28.dp)
                )
                IconButton(onClick = onIncrement, enabled = value < 20, modifier = Modifier.testTag("${tagPrefix}_inc")) {
                    Icon(Icons.Rounded.Add, contentDescription = if (isSpanish) "Aumentar $formula" else "Increase $formula")
                }
            }
        }
    }
}

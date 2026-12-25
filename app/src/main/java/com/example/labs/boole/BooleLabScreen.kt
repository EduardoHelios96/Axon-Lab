package com.example.labs.boole

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import com.example.ui.theme.LabViolet
import kotlinx.coroutines.delay

@Composable
fun BooleLabScreen(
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
    var pendingAnswer by remember { mutableStateOf<Boolean?>(null) }

    // Sandbox state
    var selectedGate by remember { mutableStateOf(LogicGate.AND) }
    var inputA by remember { mutableStateOf(true) }
    var inputB by remember { mutableStateOf(false) }

    // Exam state (5 randomized challenges, soft timer adjusted by SPEED_PRESSURE)
    var examRunKey by remember { mutableIntStateOf(0) }
    val examSet = remember(examRunKey) { BooleEngine.generateExamSet(StemProgressEngine.EXAM_QUESTION_COUNT) }
    val baseTimerSec = remember(activeMutator) { MutatorEngine.adjustedTimerSec(60, activeMutator) }
    var examIdx by remember(examRunKey) { mutableIntStateOf(0) }
    var examCorrect by remember(examRunKey) { mutableIntStateOf(0) }
    var examStreak by remember(examRunKey) { mutableIntStateOf(0) }
    var examBestStreak by remember(examRunKey) { mutableIntStateOf(0) }
    var examRemainingSec by remember(examRunKey, baseTimerSec) { mutableIntStateOf(baseTimerSec) }
    var examFinished by remember(examRunKey) { mutableStateOf(false) }
    var questionStartMs by remember(examRunKey) { mutableLongStateOf(System.currentTimeMillis()) }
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
                    labId = StemLabId.BOOLE,
                    timestampMs = System.currentTimeMillis(),
                    totalQuestions = examSet.size,
                    correctAnswers = examCorrect,
                    bestStreak = examBestStreak,
                    avgSolveMs = avgMs
                )
            )
        }
    }

    if (showFormulas) {
        StemFormulaSheet(
            labId = StemLabId.BOOLE,
            isSpanish = isSpanish,
            onDismiss = { showFormulas = false }
        )
    }

    val emerald = MaterialTheme.colorScheme.secondary
    val coral = MaterialTheme.colorScheme.error
    val scaledSp = (16f * readoutScale.multiplier).sp

    fun commitExamAnswer(answer: Boolean, confidence: Double) {
        if (examFinished) return
        val current = examSet[examIdx]
        val nowMs = System.currentTimeMillis()
        val elapsed = (nowMs - questionStartMs).coerceAtLeast(100L)
        solveTimes.add(elapsed)
        val isCorrect = answer == current.expectedOutput
        hasSubmittedOnce = true
        pendingAnswer = null
        val conceptTag = current.expression.take(18).replace(" ", "_").ifBlank { "boole_expr" }
        onCalibrationRecorded(
            CalibrationRecord(
                id = "boole_${nowMs}_$examIdx",
                moduleId = StemLabId.BOOLE.registryId,
                conceptTag = conceptTag,
                confidence = confidence,
                correct = isCorrect,
                timestampMs = nowMs
            )
        )
        if (isCorrect) {
            examCorrect += 1
            examStreak += 1
            if (examStreak > examBestStreak) examBestStreak = examStreak
            audioEngine.playStemExactMatch()
        } else {
            examStreak = 0
            missedHints.add("${current.expression}: ${if (isSpanish) current.hintEs else current.hintEn}")
            audioEngine.playMiss()
        }
        if (examIdx < examSet.lastIndex) {
            examIdx += 1
            questionStartMs = System.currentTimeMillis()
        } else {
            examFinished = true
            val avgMs = if (solveTimes.isNotEmpty()) solveTimes.average().toLong() else 0L
            onExamCompleted(
                StemExamSessionRecord(
                    labId = StemLabId.BOOLE,
                    timestampMs = nowMs,
                    totalQuestions = examSet.size,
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
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("boole_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = if (isSpanish) "Volver" else "Back"
                        )
                    }
                    Text(
                        text = "BOOLE · ${if (isSpanish) "Lógica Booleana" else "Boolean Logic"}",
                        style = MaterialTheme.typography.titleMedium,
                        color = LabViolet,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            item {
                StemLabModeBar(
                    labId = StemLabId.BOOLE,
                    mode = mode,
                    accent = LabViolet,
                    isSpanish = isSpanish,
                    examRemainingSec = if (mode == StemMode.EXAM && !examFinished) examRemainingSec else null,
                    examProgressText = "${examIdx + 1}/${examSet.size}",
                    onModeChange = { next ->
                        mode = next
                        pendingAnswer = null
                        if (next == StemMode.EXAM) examRunKey += 1
                    },
                    onOpenFormulaSheet = {
                        if (!hideFormulasUntilSubmit || hasSubmittedOnce || examFinished || mode == StemMode.SANDBOX) {
                            showFormulas = true
                        }
                    }
                )
            }

            if (mode == StemMode.SANDBOX) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LogicGate.entries.forEach { g ->
                            FilterChip(
                                selected = selectedGate == g,
                                onClick = { selectedGate = g },
                                label = { Text(g.symbol) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("boole_gate_${g.symbol.lowercase()}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = LabViolet.copy(alpha = 0.24f),
                                    selectedLabelColor = LabViolet
                                )
                            )
                        }
                    }
                }

                item {
                    val out = selectedGate.evaluate(inputA, inputB)
                    val outColor = if (out) emerald else coral
                    LabSurfaceCard(borderColor = outColor.copy(alpha = 0.5f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("A = ${if (inputA) 1 else 0}", style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = scaledSp))
                            Switch(checked = inputA, onCheckedChange = { inputA = it })
                        }
                        if (selectedGate != LogicGate.NOT) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("B = ${if (inputB) 1 else 0}", style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = scaledSp))
                                Switch(checked = inputB, onCheckedChange = { inputB = it })
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = outColor.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, outColor.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val expr = if (selectedGate == LogicGate.NOT) {
                                "NOT(${if (inputA) 1 else 0}) = ${if (out) 1 else 0}"
                            } else {
                                "${if (inputA) 1 else 0} ${selectedGate.symbol} ${if (inputB) 1 else 0} = ${if (out) 1 else 0}"
                            }
                            Text(
                                text = expr,
                                style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = scaledSp * 1.25f),
                                color = outColor,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }

                item {
                    LabSurfaceCard {
                        Text(
                            text = if (isSpanish) "TABLA DE VERDAD (${selectedGate.symbol})" else "TRUTH TABLE (${selectedGate.symbol})",
                            style = MaterialTheme.typography.labelSmall,
                            color = LabViolet
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        BooleEngine.truthTable(selectedGate).forEach { (a, b, r) ->
                            val rowText = if (selectedGate == LogicGate.NOT) {
                                "A=${if (a) 1 else 0}  →  ${if (r) 1 else 0}"
                            } else {
                                "A=${if (a) 1 else 0}   B=${if (b) 1 else 0}  →  ${if (r) 1 else 0}"
                            }
                            Text(
                                text = rowText,
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = scaledSp),
                                color = if (r) emerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 3.dp)
                            )
                        }
                    }
                }
            } else if (examFinished) {
                item {
                    val avgMs = if (solveTimes.isNotEmpty()) solveTimes.average().toLong() else 0L
                    StemExamSummaryCard(
                        labCode = StemLabId.BOOLE.code,
                        correctCount = examCorrect,
                        totalCount = examSet.size,
                        avgSolveMs = avgMs,
                        missedHints = missedHints,
                        accent = LabViolet,
                        isSpanish = isSpanish,
                        onRetryExam = { examRunKey += 1 },
                        onBackToSandbox = { mode = StemMode.SANDBOX }
                    )
                }
            } else {
                item {
                    val q = examSet[examIdx]
                    LabSurfaceCard(borderColor = LabViolet.copy(alpha = 0.5f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isSpanish) "Evalúa la expresión (${examIdx + 1}/${examSet.size})" else "Evaluate expression (${examIdx + 1}/${examSet.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = LabViolet
                            )
                            MutatorBadge(mutator = activeMutator, isSpanish = isSpanish)
                        }
                        if (activeMutator == ChaosMutator.DISTRACTOR_NOISE) {
                            Spacer(modifier = Modifier.height(6.dp))
                            val noise = MutatorEngine.distractorValue(examIdx * 31L + examRunKey)
                            Text(
                                text = if (isSpanish) "Dato ruido (ignorar): C=$noise, k=${noise % 3}" else "Noise distractor (ignore): C=$noise, k=${noise % 3}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (activeMutator == ChaosMutator.REVERSE_CONSTRAINT) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (isSpanish) "¿La expresión produce salida 1 o 0?" else "Does this expression yield output 1 or 0?",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = q.expression,
                            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = scaledSp * 1.25f),
                            color = MaterialTheme.colorScheme.onBackground,
                            fontWeight = FontWeight.Bold
                        )
                        if (activeMutator == ChaosMutator.NO_HINTS && !hasSubmittedOnce) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (isSpanish) "Pistas bloqueadas hasta confirmar." else "Hints locked until submit.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        val chosen = pendingAnswer
                        if (chosen == null) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Button(
                                    onClick = { pendingAnswer = false },
                                    colors = ButtonDefaults.buttonColors(containerColor = coral),
                                    modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("boole_ans_0")
                                ) { Text("0 (FALSE)", fontWeight = FontWeight.Bold) }
                                Button(
                                    onClick = { pendingAnswer = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = emerald),
                                    modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("boole_ans_1")
                                ) { Text("1 (TRUE)", fontWeight = FontWeight.Bold) }
                            }
                        } else {
                            ConfidenceSlider(
                                accent = LabViolet,
                                isSpanish = isSpanish,
                                promptLabel = if (isSpanish) "Confianza en: ${if (chosen) "1 (TRUE)" else "0 (FALSE)"}" else "Confidence in: ${if (chosen) "1 (TRUE)" else "0 (FALSE)"}",
                                onConfirm = { conf -> commitExamAnswer(chosen, conf) },
                                onCancel = { pendingAnswer = null },
                                tagPrefix = "boole_conf"
                            )
                        }
                    }
                }
            }
        }
    }
}

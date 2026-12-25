package com.example.labs.dialectica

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

/**
 * DIALECTICA: Formal Propositional Validity Solver (interactive truth-table strip)
 * + Structural Fallacy Dissector (28 bilingual excerpts + steel-man valid controls).
 */
@Composable
fun DialecticaLabScreen(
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

    val emerald = MaterialTheme.colorScheme.secondary
    val amber = MaterialTheme.colorScheme.tertiary
    val errorColor = MaterialTheme.colorScheme.error
    val cyan = MaterialTheme.colorScheme.primary

    var mode by remember(startInExamMode) {
        mutableStateOf(if (startInExamMode) StemMode.EXAM else StemMode.SANDBOX)
    }
    var showFormulas by remember { mutableStateOf(false) }
    var hasSubmittedOnce by remember(startInExamMode) { mutableStateOf(false) }

    // Sandbox Layer A state
    var selectedPreset by remember { mutableStateOf(DialecticaEngine.FORMAL_PRESETS.first()) }
    var valP by remember { mutableStateOf(true) }
    var valQ by remember { mutableStateOf(false) }
    var valR by remember { mutableStateOf(true) }
    val validity = remember(selectedPreset) { DialecticaEngine.solveValidity(selectedPreset) }

    // Exam state
    var examRunKey by remember { mutableIntStateOf(0) }
    val examSet = remember(examRunKey) {
        DialecticaEngine.generateExamSet(StemProgressEngine.EXAM_QUESTION_COUNT, seed = System.currentTimeMillis() + examRunKey * 61L)
    }
    val baseTimerSec = remember(activeMutator) { MutatorEngine.adjustedTimerSec(135, activeMutator) }
    var examIdx by remember(examRunKey) { mutableIntStateOf(0) }
    var examCorrect by remember(examRunKey) { mutableIntStateOf(0) }
    var examStreak by remember(examRunKey) { mutableIntStateOf(0) }
    var examBestStreak by remember(examRunKey) { mutableIntStateOf(0) }
    var examRemainingSec by remember(examRunKey, baseTimerSec) { mutableIntStateOf(baseTimerSec) }
    var examFinished by remember(examRunKey) { mutableStateOf(false) }
    var questionStartMs by remember(examRunKey) { mutableLongStateOf(System.currentTimeMillis()) }
    var pendingValidVerdict by remember(examRunKey, examIdx) { mutableStateOf<Boolean?>(null) }
    var pendingDefectTag by remember(examRunKey, examIdx) { mutableStateOf<DefectTag?>(null) }
    var lastRefutation by remember(examRunKey) { mutableStateOf<String?>(null) }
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
                    labId = StemLabId.DIALECTICA,
                    timestampMs = System.currentTimeMillis(),
                    totalQuestions = examSet.size,
                    correctAnswers = examCorrect,
                    bestStreak = examBestStreak,
                    avgSolveMs = avgMs
                )
            )
        }
    }

    fun submitExamVerdict(confidence: Double) {
        val problem = examSet.getOrNull(examIdx) ?: return
        val verdict = pendingValidVerdict ?: return
        val binaryCorrect = verdict == problem.isCorrectValid
        val tagOk = problem.isCorrectValid || pendingDefectTag == null || pendingDefectTag == problem.excerpt.defectTag
        val fullPass = binaryCorrect && tagOk

        hasSubmittedOnce = true
        pendingValidVerdict = null
        pendingDefectTag = null

        val solveMs = (System.currentTimeMillis() - questionStartMs).coerceAtLeast(100L)
        solveTimes.add(solveMs)
        questionStartMs = System.currentTimeMillis()

        // Strictly proper binary calibration outcome o in {0,1} (Valid vs Invalid/Fallacious)
        onCalibrationRecorded(
            CalibrationRecord(
                id = "cal_${problem.id}_${System.currentTimeMillis()}",
                moduleId = StemLabId.DIALECTICA.registryId,
                conceptTag = problem.conceptTag,
                confidence = confidence,
                correct = binaryCorrect,
                timestampMs = System.currentTimeMillis()
            )
        )

        if (fullPass) {
            audioEngine.playStemExactMatch()
            examCorrect += 1
            examStreak += 1
            if (examStreak > examBestStreak) examBestStreak = examStreak
            lastRefutation = null
        } else {
            audioEngine.playMiss()
            examStreak = 0
            val hint = "${problem.excerpt.defectTag.label(isSpanish)}: ${problem.excerpt.refutation(isSpanish)}"
            missedHints.add(hint)
            lastRefutation = hint
        }

        if (examIdx + 1 >= examSet.size) {
            examFinished = true
            val avgMs = if (solveTimes.isNotEmpty()) solveTimes.average().toLong() else 0L
            onExamCompleted(
                StemExamSessionRecord(
                    labId = StemLabId.DIALECTICA,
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
                    IconButton(onClick = onBack, modifier = Modifier.testTag("dial_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = if (isSpanish) "Volver" else "Back", tint = LabViolet)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "DIALECTICA",
                            style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                            color = LabViolet
                        )
                        Text(
                            text = if (isSpanish) "Lógica Formal y Falacias Estructurales" else "Formal Logic & Structural Fallacies",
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
                    labId = StemLabId.DIALECTICA,
                    mode = mode,
                    accent = LabViolet,
                    isSpanish = isSpanish,
                    examRemainingSec = if (mode == StemMode.EXAM && !examFinished) examRemainingSec else null,
                    examProgressText = if (mode == StemMode.EXAM && !examFinished) "${examIdx + 1}/${examSet.size}" else null,
                    onModeChange = { next ->
                        mode = next
                        pendingValidVerdict = null
                        pendingDefectTag = null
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
                        DialecticaEngine.FORMAL_PRESETS.forEach { preset ->
                            FilterChip(
                                selected = selectedPreset.id == preset.id,
                                onClick = { selectedPreset = preset },
                                label = { Text(preset.name(isSpanish)) },
                                modifier = Modifier.heightIn(min = 48.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = LabViolet.copy(alpha = 0.24f),
                                    selectedLabelColor = LabViolet
                                )
                            )
                        }
                    }
                }

                item {
                    val env = mapOf("P" to valP, "Q" to valQ, "R" to valR)
                    val premVals = selectedPreset.premises.map { it.eval(env) }
                    val concVal = selectedPreset.conclusion.eval(env)
                    val rowIsCe = premVals.all { it } && !concVal

                    LabSurfaceCard(borderColor = if (validity.isValid) emerald.copy(alpha = 0.50f) else errorColor.copy(alpha = 0.50f)) {
                        Text(
                            text = "${selectedPreset.name(isSpanish)} · ${if (validity.isValid) (if (isSpanish) "VÁLIDO" else "VALID") else (if (isSpanish) "INVÁLIDO" else "INVALID")}",
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                            color = if (validity.isValid) emerald else errorColor
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        selectedPreset.premises.forEachIndexed { idx, prem ->
                            Text(
                                text = "P${idx + 1}: ${prem.format()}   [${if (premVals[idx]) "T" else "F"}]",
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = if (premVals[idx]) emerald else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "⊢  ${selectedPreset.conclusion.format()}   [${if (concVal) "T" else "F"}]",
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                            color = if (concVal) cyan else errorColor
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (isSpanish) "Valuación atómica interactiva:" else "Interactive truth valuation:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = valP,
                                onClick = { valP = !valP },
                                label = { Text("P = ${if (valP) "T" else "F"}") },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("dial_toggle_p")
                            )
                            FilterChip(
                                selected = valQ,
                                onClick = { valQ = !valQ },
                                label = { Text("Q = ${if (valQ) "T" else "F"}") },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("dial_toggle_q")
                            )
                            if ("R" in selectedPreset.vars) {
                                FilterChip(
                                    selected = valR,
                                    onClick = { valR = !valR },
                                    label = { Text("R = ${if (valR) "T" else "F"}") },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("dial_toggle_r")
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        if (rowIsCe) {
                            Text(
                                text = if (isSpanish) "¡Contraejemplo hallado! Todas las premisas son T y la conclusión es F." else "Counterexample hit! All premises are T while conclusion is F.",
                                style = MaterialTheme.typography.labelSmall,
                                color = errorColor,
                                fontWeight = FontWeight.Bold
                            )
                        } else if (validity.counterexampleRow != null) {
                            val ceStr = validity.counterexampleRow.valuation.entries.joinToString { "${it.key}=${if (it.value) "T" else "F"}" }
                            Text(
                                text = if (isSpanish) "Contraejemplo exacto en tabla 2^k: ($ceStr)" else "Exact 2^k counterexample row: ($ceStr)",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = amber
                            )
                        } else {
                            Text(
                                text = if (isSpanish) "Verificado sobre las ${validity.rows.size} filas: sin contraejemplos." else "Verified across all ${validity.rows.size} truth rows: zero counterexamples.",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = emerald
                            )
                        }
                    }
                }
            } else {
                if (examFinished) {
                    item {
                        val avgMs = if (solveTimes.isNotEmpty()) solveTimes.average().toLong() else 0L
                        StemExamSummaryCard(
                            labCode = StemLabId.DIALECTICA.code,
                            correctCount = examCorrect,
                            totalCount = examSet.size,
                            avgSolveMs = avgMs,
                            missedHints = missedHints.toList(),
                            accent = LabViolet,
                            isSpanish = isSpanish,
                            onRetryExam = { examRunKey += 1 },
                            onBackToSandbox = { mode = StemMode.SANDBOX }
                        )
                    }
                } else if (currentProblem != null) {
                    if (lastRefutation != null) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = errorColor.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, errorColor.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = lastRefutation ?: "",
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
                                text = "#${examIdx + 1}/${examSet.size} · ${currentProblem.excerpt.domain(isSpanish).uppercase()}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                                color = amber
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = currentProblem.excerpt.text(isSpanish),
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = (15f * readoutScale.multiplier).sp),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            if (activeMutator == ChaosMutator.DISTRACTOR_NOISE) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = if (isSpanish) {
                                        "Nota añadida: el memorando enfatiza consenso unánime de la sala (irrelevante para la validez formal)."
                                    } else {
                                        "Added remark: the memo highlights unanimous committee applause (irrelevant to logical validity)."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = amber
                                )
                            } else if (activeMutator == ChaosMutator.REVERSE_CONSTRAINT) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = if (isSpanish) {
                                        "Modo inverso: clasifica la etiqueta estructural exacta para justificar el arreglo mínimo."
                                    } else {
                                        "Reverse mode: pinpoint the exact defect label needed for the minimal fix."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cyan
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        pendingValidVerdict = true
                                        pendingDefectTag = DefectTag.VALID_ARGUMENT
                                    },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("dial_verdict_valid"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (pendingValidVerdict == true) emerald else MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = if (pendingValidVerdict == true) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onBackground
                                    )
                                ) {
                                    Text(if (isSpanish) "Válido" else "Valid", fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = { pendingValidVerdict = false },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("dial_verdict_invalid"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (pendingValidVerdict == false) errorColor else MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = if (pendingValidVerdict == false) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onBackground
                                    )
                                ) {
                                    Text(if (isSpanish) "Inválido / Falacia" else "Invalid / Fallacy", fontWeight = FontWeight.Bold)
                                }
                            }

                            if (pendingValidVerdict == false && !currentProblem.isCorrectValid) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = if (isSpanish) "Etiqueta estructural (opcional o modo inverso):" else "Defect tag (classification):",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val tagChoices = remember(currentProblem) {
                                    (listOf(currentProblem.excerpt.defectTag) + currentProblem.distractorTags)
                                        .distinct()
                                        .sortedBy { it.name }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    tagChoices.forEach { tag ->
                                        FilterChip(
                                            selected = pendingDefectTag == tag,
                                            onClick = { pendingDefectTag = tag },
                                            label = { Text(tag.label(isSpanish)) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        )
                                    }
                                }
                            }

                            if (pendingValidVerdict != null) {
                                Spacer(modifier = Modifier.height(12.dp))
                                ConfidenceSlider(
                                    accent = LabViolet,
                                    isSpanish = isSpanish,
                                    onConfirm = ::submitExamVerdict,
                                    onCancel = {
                                        pendingValidVerdict = null
                                        pendingDefectTag = null
                                    },
                                    tagPrefix = "dial_conf"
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
            labId = StemLabId.DIALECTICA,
            isSpanish = isSpanish,
            onDismiss = { showFormulas = false }
        )
    }
}

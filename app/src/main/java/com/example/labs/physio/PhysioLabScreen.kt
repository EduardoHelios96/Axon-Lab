package com.example.labs.physio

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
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
 * PHYSIO-LAB: Quantitative Human Physiology & Biophysics simulator.
 * Strictly educational modeling — NO medical diagnosis, prescribing, or clinical advice.
 * Features live Canvas Davenport plot, Nernst gradient bar, PK decay curve, and reflex chips.
 */
@Composable
fun PhysioLabScreen(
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
    val cyan = MaterialTheme.colorScheme.primary
    val amber = MaterialTheme.colorScheme.tertiary
    val errorColor = MaterialTheme.colorScheme.error

    var mode by remember(startInExamMode) {
        mutableStateOf(if (startInExamMode) StemMode.EXAM else StemMode.SANDBOX)
    }
    var showFormulas by remember { mutableStateOf(false) }
    var hasSubmittedOnce by remember(startInExamMode) { mutableStateOf(false) }
    var activeSub by remember { mutableStateOf(PhysioSubmodule.ACID_BASE) }

    // Sandbox states
    var hco3 by remember { mutableFloatStateOf(24f) }
    var paCo2 by remember { mutableFloatStateOf(40f) }
    var na by remember { mutableFloatStateOf(140f) }
    var cl by remember { mutableFloatStateOf(104f) }

    var selectedIon by remember { mutableStateOf(IonSpecies.K) }
    var ionOut by remember { mutableFloatStateOf(4f) }

    var selectedPert by remember { mutableStateOf(HemoPerturbation.ACUTE_BLOOD_LOSS) }
    var sbp by remember { mutableFloatStateOf(120f) }
    var dbp by remember { mutableFloatStateOf(80f) }

    var glucose by remember { mutableFloatStateOf(95f) }
    var bun by remember { mutableFloatStateOf(14f) }

    var vdL by remember { mutableFloatStateOf(40f) }
    var clLph by remember { mutableFloatStateOf(5f) }
    var selectedInh by remember { mutableStateOf(InhibitorType.COMPETITIVE) }

    // Exam state
    var examRunKey by remember { mutableIntStateOf(0) }
    val examSet = remember(examRunKey) {
        PhysioEngine.generateExamSet(StemProgressEngine.EXAM_QUESTION_COUNT, seed = System.currentTimeMillis() + examRunKey * 71L)
    }
    val baseTimerSec = remember(activeMutator) { MutatorEngine.adjustedTimerSec(130, activeMutator) }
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
                    labId = StemLabId.PHYSIO,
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
                moduleId = StemLabId.PHYSIO.registryId,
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
            val hint = "${problem.submodule.label(isSpanish)}: ${problem.derivation(isSpanish)}"
            missedHints.add(hint)
            lastDerivation = problem.derivation(isSpanish)
        }

        if (examIdx + 1 >= examSet.size) {
            examFinished = true
            val avgMs = if (solveTimes.isNotEmpty()) solveTimes.average().toLong() else 0L
            onExamCompleted(
                StemExamSessionRecord(
                    labId = StemLabId.PHYSIO,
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
                    IconButton(onClick = onBack, modifier = Modifier.testTag("physio_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = if (isSpanish) "Volver" else "Back",
                            tint = emerald
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "PHYSIO-LAB",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = emerald
                        )
                        Text(
                            text = if (isSpanish) "Fisiología Cuantitativa y Biofísica" else "Quantitative Physiology & Biophysics",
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
                    labId = StemLabId.PHYSIO,
                    mode = mode,
                    accent = emerald,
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

            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = emerald.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, emerald.copy(alpha = 0.30f)),
                    modifier = Modifier.fillMaxWidth().testTag("physio_disclaimer_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Info, contentDescription = null, tint = emerald, modifier = Modifier.size(16.dp))
                        Text(
                            text = if (isSpanish) {
                                "Aviso educativo: simulador biofísico. NO realiza diagnóstico, prescripción ni consejo clínico."
                            } else {
                                "Educational biophysics simulator only — NO diagnosis, prescribing, or clinical advice."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (mode == StemMode.SANDBOX) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PhysioSubmodule.entries.forEach { sub ->
                            FilterChip(
                                selected = activeSub == sub,
                                onClick = { activeSub = sub },
                                label = { Text(sub.label(isSpanish)) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("physio_sub_${sub.id}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = emerald.copy(alpha = 0.24f),
                                    selectedLabelColor = emerald
                                )
                            )
                        }
                    }
                }

                when (activeSub) {
                    PhysioSubmodule.ACID_BASE -> {
                        val abg = PhysioEngine.computeAbg(hco3.toDouble(), paCo2.toDouble(), na.toDouble(), cl.toDouble())
                        item {
                            DavenportPlotCard(abg = abg, emerald = emerald, cyan = cyan, amber = amber, errorColor = errorColor, isSpanish = isSpanish)
                        }
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MetricPill("pH", PhysioEngine.fmt(abg.pH, 2), if (abg.pH in 7.35..7.45) emerald else amber, Modifier.weight(1f))
                                MetricPill("AG", "${PhysioEngine.fmt(abg.anionGap, 0)} mEq/L", if (abg.isHighAnionGap) errorColor else cyan, Modifier.weight(1f))
                                MetricPill("Winter", abg.wintersExpectedPaCo2?.let { "${PhysioEngine.fmt(it, 0)}±2" } ?: "—", emerald, Modifier.weight(1f))
                            }
                        }
                        item {
                            LabSurfaceCard(borderColor = emerald.copy(alpha = 0.35f)) {
                                Text(
                                    text = "${abg.primaryDisorder.label(isSpanish)} · ${abg.wintersStatus.label(isSpanish)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = emerald,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                PhysioSlider("HCO₃⁻ (mEq/L)", hco3, 8f..40f, cyan) { hco3 = it }
                                PhysioSlider("PaCO₂ (mmHg)", paCo2, 16f..75f, amber) { paCo2 = it }
                                PhysioSlider("Na⁺ (mEq/L)", na, 125f..155f, emerald) { na = it }
                                PhysioSlider("Cl⁻ (mEq/L)", cl, 90f..118f, emerald) { cl = it }
                            }
                        }
                    }

                    PhysioSubmodule.NERNST -> {
                        val res = PhysioEngine.computeNernst(selectedIon, ionOut.toDouble(), selectedIon.defaultInMm)
                        item {
                            NernstGradientCard(result = res, cyan = cyan, emerald = emerald, amber = amber, isSpanish = isSpanish)
                        }
                        item {
                            LabSurfaceCard(borderColor = cyan.copy(alpha = 0.35f)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    IonSpecies.entries.forEach { ion ->
                                        FilterChip(
                                            selected = selectedIon == ion,
                                            onClick = {
                                                selectedIon = ion
                                                ionOut = ion.defaultOutMm.toFloat()
                                            },
                                            label = { Text(ion.symbol) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                val maxOut = when (selectedIon) {
                                    IonSpecies.K -> 12f
                                    IonSpecies.NA -> 180f
                                    IonSpecies.CL -> 140f
                                    IonSpecies.CA -> 4f
                                }
                                val minOut = when (selectedIon) {
                                    IonSpecies.K -> 2f
                                    IonSpecies.NA -> 80f
                                    IonSpecies.CL -> 70f
                                    IonSpecies.CA -> 0.4f
                                }
                                PhysioSlider("[${selectedIon.symbol}] out (mM)", ionOut.coerceIn(minOut, maxOut), minOut..maxOut, cyan) { ionOut = it }
                                Text(
                                    text = "${if (isSpanish) "Potencial Nernst:" else "Nernst potential:"} ${PhysioEngine.fmt(res.equilibriumMv, 1)} mV · ${res.shiftFromRest.label(isSpanish)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = emerald
                                )
                            }
                        }
                    }

                    PhysioSubmodule.HEMODYNAMICS -> {
                        val hemo = PhysioEngine.computeHemodynamics(sbp.toDouble(), dbp.toDouble(), 75.0, 70.0)
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MetricPill("MAP", "${PhysioEngine.fmt(hemo.mapMmHg, 0)} mmHg", emerald, Modifier.weight(1f))
                                MetricPill("CO", "${PhysioEngine.fmt(hemo.cardiacOutputLpm, 2)} L/m", cyan, Modifier.weight(1f))
                                MetricPill("TPR", "${PhysioEngine.fmt(hemo.tprPru, 1)} PRU", amber, Modifier.weight(1f))
                            }
                        }
                        item {
                            LabSurfaceCard(borderColor = emerald.copy(alpha = 0.40f)) {
                                PhysioSlider("SBP (mmHg)", sbp, 80f..190f, cyan) { sbp = it.coerceAtLeast(dbp + 10f) }
                                PhysioSlider("DBP (mmHg)", dbp, 45f..120f, amber) { dbp = it.coerceAtMost(sbp - 10f) }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = if (isSpanish) "Vectores reflejos (↑/↓/↔)" else "Reflex causal vectors (↑/↓/↔)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    HemoPerturbation.entries.forEach { pert ->
                                        FilterChip(
                                            selected = selectedPert == pert,
                                            onClick = { selectedPert = pert },
                                            label = { Text(pert.label(isSpanish)) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    ReflexChip("HR", selectedPert.hr.arrow, cyan, Modifier.weight(1f))
                                    ReflexChip("SV", selectedPert.sv.arrow, emerald, Modifier.weight(1f))
                                    ReflexChip("CO", selectedPert.co.arrow, cyan, Modifier.weight(1f))
                                    ReflexChip("TPR", selectedPert.tpr.arrow, amber, Modifier.weight(1f))
                                    ReflexChip("MAP", selectedPert.map.arrow, errorColor, Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    PhysioSubmodule.RENAL -> {
                        val osm = PhysioEngine.computeOsmolarity(na.toDouble(), glucose.toDouble(), bun.toDouble())
                        val clr = PhysioEngine.computeClearance(120.0, 1.5, 1.5)
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MetricPill("OSM", "${PhysioEngine.fmt(osm, 1)} mOsm/kg", emerald, Modifier.weight(1.3f))
                                MetricPill("Cₓ (ref)", "${PhysioEngine.fmt(clr, 0)} mL/min", cyan, Modifier.weight(1f))
                            }
                        }
                        item {
                            LabSurfaceCard(borderColor = cyan.copy(alpha = 0.35f)) {
                                PhysioSlider("Na⁺ (mEq/L)", na, 120f..160f, cyan) { na = it }
                                PhysioSlider("Glucose (mg/dL)", glucose, 60f..450f, amber) { glucose = it }
                                PhysioSlider("BUN (mg/dL)", bun, 5f..80f, emerald) { bun = it }
                            }
                        }
                    }

                    PhysioSubmodule.PK_ENZYME -> {
                        val pk = PhysioEngine.computePk(c0 = 100.0, vdL = vdL.toDouble(), clLph = clLph.toDouble())
                        item {
                            PkDecayCard(pk = pk, inhibitor = selectedInh, cyan = cyan, emerald = emerald, amber = amber, isSpanish = isSpanish)
                        }
                        item {
                            LabSurfaceCard(borderColor = emerald.copy(alpha = 0.35f)) {
                                PhysioSlider("Vd (L)", vdL, 10f..120f, cyan) { vdL = it }
                                PhysioSlider("CL (L/h)", clLph, 1f..20f, amber) { clLph = it }
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                    InhibitorType.entries.forEach { inh ->
                                        FilterChip(
                                            selected = selectedInh == inh,
                                            onClick = { selectedInh = inh },
                                            label = { Text(inh.label(isSpanish)) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (examFinished) {
                    item {
                        val avgMs = if (solveTimes.isNotEmpty()) solveTimes.average().toLong() else 0L
                        StemExamSummaryCard(
                            labCode = StemLabId.PHYSIO.code,
                            correctCount = examCorrect,
                            totalCount = examSet.size,
                            avgSolveMs = avgMs,
                            missedHints = missedHints.toList(),
                            accent = emerald,
                            isSpanish = isSpanish,
                            onRetryExam = { examRunKey += 1 },
                            onBackToSandbox = { mode = StemMode.SANDBOX }
                        )
                    }
                } else if (currentProblem != null) {
                    if (lastDerivation != null) {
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
                        LabSurfaceCard(borderColor = amber.copy(alpha = 0.48f)) {
                            Text(
                                text = "#${examIdx + 1}/${examSet.size} · ${currentProblem.submodule.label(isSpanish).uppercase()}",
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
                            val options = currentProblem.options(isSpanish)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                options.forEachIndexed { idx, label ->
                                    val selected = pendingOptionIdx == idx
                                    Button(
                                        onClick = { pendingOptionIdx = idx },
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("physio_option_$idx"),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (selected) emerald else MaterialTheme.colorScheme.surfaceVariant,
                                            contentColor = if (selected) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onBackground
                                        )
                                    ) {
                                        Text(label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                                    }
                                }
                            }
                            if (pendingOptionIdx != null) {
                                Spacer(modifier = Modifier.height(12.dp))
                                ConfidenceSlider(
                                    accent = emerald,
                                    isSpanish = isSpanish,
                                    onConfirm = { conf -> submitExamOption(pendingOptionIdx!!, conf) },
                                    onCancel = { pendingOptionIdx = null },
                                    tagPrefix = "physio_conf"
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
            labId = StemLabId.PHYSIO,
            isSpanish = isSpanish,
            onDismiss = { showFormulas = false }
        )
    }
}

@Composable
private fun PhysioSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, accent: Color, onChange: (Float) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onBackground)
            Text(
                PhysioEngine.fmt(value.toDouble(), if (range.endInclusive <= 5f) 1 else 0),
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                color = accent
            )
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
        )
    }
}

@Composable
private fun ReflexChip(label: String, arrow: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.42f))
    ) {
        Column(modifier = Modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(arrow, style = MaterialTheme.typography.titleMedium, color = accent, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily), color = MaterialTheme.colorScheme.onBackground)
        }
    }
}

@Composable
private fun DavenportPlotCard(
    abg: AbgResult,
    emerald: Color,
    cyan: Color,
    amber: Color,
    errorColor: Color,
    isSpanish: Boolean
) {
    val curve20 = remember { Path() }
    val curve40 = remember { Path() }
    val curve60 = remember { Path() }
    val lineStroke = remember { Stroke(width = 3f, cap = StrokeCap.Round, join = StrokeJoin.Round) }
    val outlineVariant = MaterialTheme.colorScheme.outlineVariant
    val gridColor = remember(outlineVariant) { outlineVariant.copy(alpha = 0.25f) }
    val normalBandColor = remember(emerald) { emerald.copy(alpha = 0.14f) }
    val iso20Color = remember(cyan) { cyan.copy(alpha = 0.55f) }
    val iso40Color = remember(emerald) { emerald.copy(alpha = 0.85f) }
    val iso60Color = remember(amber) { amber.copy(alpha = 0.65f) }
    val emeraldPtHalo = remember(emerald) { emerald.copy(alpha = 0.28f) }
    val errorPtHalo = remember(errorColor) { errorColor.copy(alpha = 0.28f) }

    LabSurfaceCard(borderColor = emerald.copy(alpha = 0.40f)) {
        Text(
            text = if (isSpanish) "DIAGRAMA DE DAVENPORT (pH vs HCO₃⁻)" else "DAVENPORT DIAGRAM (pH vs HCO₃⁻)",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
            color = emerald
        )
        Spacer(modifier = Modifier.height(8.dp))
        Canvas(modifier = Modifier.fillMaxWidth().height(150.dp).testTag("physio_davenport_canvas")) {
            val pad = 12f
            val w = size.width - pad * 2f
            val h = size.height - pad * 2f
            val minPh = 7.0
            val maxPh = 7.7
            val maxHco3 = 45.0

            // Normal pH band 7.35 - 7.45
            val x1 = pad + (((7.35 - minPh) / (maxPh - minPh)).toFloat()) * w
            val x2 = pad + (((7.45 - minPh) / (maxPh - minPh)).toFloat()) * w
            drawRect(color = normalBandColor, topLeft = Offset(x1, pad), size = Size(x2 - x1, h))
            drawLine(gridColor, Offset(pad, pad + h), Offset(pad + w, pad + h), strokeWidth = 1.5f)
            drawLine(gridColor, Offset(pad, pad), Offset(pad, pad + h), strokeWidth = 1.5f)

            fun plotIsobar(path: Path, pco2: Double, color: Color) {
                path.reset()
                var started = false
                for (step in 0..28) {
                    val ph = minPh + (step / 28.0) * (maxPh - minPh)
                    val valH = PhysioEngine.davenportHco3(ph, pco2).coerceIn(0.0, maxHco3)
                    val x = pad + ((ph - minPh) / (maxPh - minPh)).toFloat() * w
                    val y = pad + h - (valH / maxHco3).toFloat() * h
                    if (!started) {
                        path.moveTo(x, y)
                        started = true
                    } else {
                        path.lineTo(x, y)
                    }
                }
                drawPath(path, color, style = lineStroke)
            }

            plotIsobar(curve20, 20.0, iso20Color)
            plotIsobar(curve40, 40.0, iso40Color)
            plotIsobar(curve60, 60.0, iso60Color)

            // Current point
            val px = pad + ((abg.pH.coerceIn(minPh, maxPh) - minPh) / (maxPh - minPh)).toFloat() * w
            val py = pad + h - (abg.hco3.coerceIn(0.0, maxHco3) / maxHco3).toFloat() * h
            val isNormalPh = abg.pH in 7.35..7.45
            val ptColor = if (isNormalPh) emerald else errorColor
            drawCircle(if (isNormalPh) emeraldPtHalo else errorPtHalo, radius = 16f, center = Offset(px, py))
            drawCircle(ptColor, radius = 7f, center = Offset(px, py))
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "pH 7.0 → 7.7  ·  Isobars: 20 (cyan) · 40 (emerald) · 60 (amber) mmHg",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun NernstGradientCard(result: NernstResult, cyan: Color, emerald: Color, amber: Color, isSpanish: Boolean) {
    val corner = remember { CornerRadius(12f, 12f) }
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val track = remember(surfaceVariant) { surfaceVariant.copy(alpha = 0.55f) }
    val zeroLineColor = remember(emerald) { emerald.copy(alpha = 0.6f) }
    LabSurfaceCard(borderColor = cyan.copy(alpha = 0.40f)) {
        Text(
            text = if (isSpanish) "GRADIENTE NERNST (${result.ion.symbol} · −110 a +140 mV)" else "NERNST POTENTIAL BAR (${result.ion.symbol} · −110 to +140 mV)",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
            color = cyan
        )
        Spacer(modifier = Modifier.height(10.dp))
        Canvas(modifier = Modifier.fillMaxWidth().height(34.dp).testTag("physio_nernst_canvas")) {
            val minMv = -110f
            val maxMv = 140f
            drawRoundRect(color = track, topLeft = Offset.Zero, size = size, cornerRadius = corner)
            val restX = ((-70f - minMv) / (maxMv - minMv)).coerceIn(0f, 1f) * size.width
            val zeroX = ((0f - minMv) / (maxMv - minMv)).coerceIn(0f, 1f) * size.width
            val ionX = ((result.equilibriumMv.toFloat() - minMv) / (maxMv - minMv)).coerceIn(0f, 1f) * size.width
            drawLine(amber, Offset(restX, 0f), Offset(restX, size.height), strokeWidth = 4f)
            drawLine(zeroLineColor, Offset(zeroX, 0f), Offset(zeroX, size.height), strokeWidth = 2f)
            drawCircle(cyan, radius = 12f, center = Offset(ionX, size.height / 2f))
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Rest −70 mV (amber)  ·  ${result.ion.symbol} = ${PhysioEngine.fmt(result.equilibriumMv, 1)} mV (cyan)",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PkDecayCard(pk: PkResult, inhibitor: InhibitorType, cyan: Color, emerald: Color, amber: Color, isSpanish: Boolean) {
    val curve = remember { Path() }
    val stroke = remember { Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round) }
    val grid = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
    LabSurfaceCard(borderColor = emerald.copy(alpha = 0.40f)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = "PK 1ST-ORDER · t½ = ${PhysioEngine.fmt(pk.halfLifeHours, 1)} h",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                color = emerald
            )
            Text(
                text = "Km ${inhibitor.kmEffect.arrow} · Vmax ${inhibitor.vmaxEffect.arrow}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                color = amber
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Canvas(modifier = Modifier.fillMaxWidth().height(110.dp).testTag("physio_pk_canvas")) {
            val pad = 10f
            val w = size.width - pad * 2f
            val h = size.height - pad * 2f
            val maxT = (pk.halfLifeHours * 4.0).coerceAtLeast(4.0)
            drawLine(grid, Offset(pad, pad + h), Offset(pad + w, pad + h), strokeWidth = 1.5f)
            drawLine(grid, Offset(pad, pad + h / 2f), Offset(pad + w, pad + h / 2f), strokeWidth = 1.5f)
            curve.reset()
            for (i in 0..32) {
                val t = (i / 32.0) * maxT
                val frac = (pk.concentrationAt(t) / pk.c0.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
                val x = pad + (i / 32f) * w
                val y = pad + h - frac * h
                if (i == 0) curve.moveTo(x, y) else curve.lineTo(x, y)
            }
            drawPath(curve, cyan, style = stroke)
            val halfX = pad + (pk.halfLifeHours / maxT).toFloat().coerceIn(0f, 1f) * w
            drawCircle(amber, radius = 7f, center = Offset(halfX, pad + h / 2f))
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (isSpanish) "k = ${PhysioEngine.fmt(pk.kPerHour, 2)} h⁻¹ · Punto ámbar = t½ (50% C₀)" else "k = ${PhysioEngine.fmt(pk.kPerHour, 2)} h⁻¹ · Amber dot = t½ (50% C₀)",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

package com.example.labs.truss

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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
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
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private data class TrussExamItem(
    val model: TrussModel,
    val memberId: String,
    val expectedKind: ForceKind,
    val forceKn: Double
)

@Composable
fun TrussLabScreen(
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
    var pendingGuess by remember { mutableStateOf<ForceKind?>(null) }

    var geoIdx by remember { mutableIntStateOf(0) }
    var examRunKey by remember { mutableIntStateOf(0) }
    val examQueue = remember(examRunKey) {
        val pool = TrussEngine.geometries.flatMap { g ->
            val sol = TrussEngine.solve(g, listOf(PointLoad(g.defaultLoadJointId, g.defaultLoadKn, -90.0)))
            sol.memberForces.map { mf -> TrussExamItem(g, mf.memberId, mf.kind, mf.forceKn) }
        }.shuffled()
        pool.take(StemProgressEngine.EXAM_QUESTION_COUNT)
    }
    val baseTimerSec = remember(activeMutator) { MutatorEngine.adjustedTimerSec(90, activeMutator) }
    var examIdx by remember(examRunKey) { mutableIntStateOf(0) }
    var examCorrect by remember(examRunKey) { mutableIntStateOf(0) }
    var examStreak by remember(examRunKey) { mutableIntStateOf(0) }
    var examBestStreak by remember(examRunKey) { mutableIntStateOf(0) }
    var examRemainingSec by remember(examRunKey, baseTimerSec) { mutableIntStateOf(baseTimerSec) }
    var examFinished by remember(examRunKey) { mutableStateOf(false) }
    var qStartMs by remember(examRunKey) { mutableLongStateOf(System.currentTimeMillis()) }
    val solveTimes = remember(examRunKey) { mutableStateListOf<Long>() }
    val missedHints = remember(examRunKey) { mutableStateListOf<String>() }

    val model = if (mode == StemMode.EXAM) examQueue[examIdx].model else TrussEngine.geometries[geoIdx]

    var loadKn by remember(model.id, mode, examRunKey) { mutableFloatStateOf(model.defaultLoadKn.toFloat()) }
    var loadAngleDeg by remember(model.id, mode, examRunKey) { mutableFloatStateOf(model.defaultLoadAngleDeg.toFloat()) }
    var quizMode by remember { mutableStateOf(false) }
    var revealQuiz by remember(model.id, quizMode) { mutableStateOf(false) }
    val guesses = remember(model.id) { mutableStateMapOf<String, ForceKind>() }

    val solution = remember(model.id, loadKn, loadAngleDeg) {
        TrussEngine.solve(
            model = model,
            loads = listOf(PointLoad(model.defaultLoadJointId, loadKn.toDouble(), loadAngleDeg.toDouble()))
        )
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
                    labId = StemLabId.TRUSS,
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
        StemFormulaSheet(StemLabId.TRUSS, isSpanish = isSpanish, onDismiss = { showFormulas = false })
    }

    val emerald = MaterialTheme.colorScheme.secondary
    val coral = MaterialTheme.colorScheme.error
    val slate = MaterialTheme.colorScheme.onSurfaceVariant
    val cyan = MaterialTheme.colorScheme.primary
    val amber = MaterialTheme.colorScheme.tertiary
    val bgDeep = MaterialTheme.colorScheme.background
    val readoutSp = (12f * readoutScale.multiplier).sp

    val textMeasurer = rememberTextMeasurer()
    val labelStyle = remember(bgDeep) {
        TextStyle(color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = JetBrainsMonoFontFamily)
    }
    val jointLabels = remember(model.id, textMeasurer, labelStyle) {
        model.joints.associate { j -> j.id to textMeasurer.measure(j.id, style = labelStyle) }
    }
    val pinPath = remember { Path() }
    val supportStroke = remember { Stroke(width = 2.5f) }
    val hiddenMemberColor = remember(cyan) { cyan.copy(alpha = 0.55f) }
    val zeroForceColor = remember(slate) { slate.copy(alpha = 0.55f) }
    val pinFillColor = remember(cyan) { cyan.copy(alpha = 0.25f) }
    val rollerFillColor = remember(amber) { amber.copy(alpha = 0.25f) }
    val jointMap = remember(model) { model.joints.associateBy { it.id } }
    val trussMinX = remember(model) { model.joints.minOf { it.x }.toFloat() }
    val trussMaxX = remember(model) { model.joints.maxOf { it.x }.toFloat() }
    val trussMinY = remember(model) { model.joints.minOf { it.y }.toFloat() }
    val trussMaxY = remember(model) { model.joints.maxOf { it.y }.toFloat() }
    val trussSpanX = (trussMaxX - trussMinX).coerceAtLeast(1f)
    val trussSpanY = (trussMaxY - trussMinY).coerceAtLeast(1f)

    fun commitExamGuess(choice: ForceKind, confidence: Double) {
        val current = examQueue[examIdx]
        val nowMs = System.currentTimeMillis()
        val elapsed = (nowMs - qStartMs).coerceAtLeast(100L)
        solveTimes.add(elapsed)
        val isCorrect = choice == current.expectedKind
        hasSubmittedOnce = true
        pendingGuess = null
        onCalibrationRecorded(
            CalibrationRecord(
                id = "truss_${nowMs}_$examIdx",
                moduleId = StemLabId.TRUSS.registryId,
                conceptTag = "${current.model.id}_${current.memberId}",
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
            missedHints.add("${current.model.nameEn} · ${current.memberId}: ${"%+.2f".format(current.forceKn)} kN (${current.expectedKind.code})")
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
                    labId = StemLabId.TRUSS,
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
                    IconButton(onClick = onBack, modifier = Modifier.testTag("truss_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = if (isSpanish) "Volver" else "Back",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                        Text(
                            text = "TRUSS-2D · ${if (isSpanish) "Estática y Cerchas" else "Statics & Trusses"}",
                            style = MaterialTheme.typography.titleMedium,
                            color = coral,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "m+r=${model.members.size + model.reactionCount} = 2j=${2 * model.joints.size} · ${if (solution.isEquilibriumSatisfied) "ΣF=0 ✓" else "Check"}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = if (solution.isEquilibriumSatisfied) emerald else coral
                        )
                    }
                    Spacer(modifier = Modifier.widthIn(min = 48.dp))
                }
            }

            item {
                StemLabModeBar(
                    labId = StemLabId.TRUSS,
                    mode = mode,
                    accent = coral,
                    isSpanish = isSpanish,
                    examRemainingSec = if (mode == StemMode.EXAM && !examFinished) examRemainingSec else null,
                    examProgressText = "${examIdx + 1}/${examQueue.size}",
                    onModeChange = { next ->
                        mode = next
                        pendingGuess = null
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
                        labCode = StemLabId.TRUSS.code,
                        correctCount = examCorrect,
                        totalCount = examQueue.size,
                        avgSolveMs = avgMs,
                        missedHints = missedHints,
                        accent = coral,
                        isSpanish = isSpanish,
                        onRetryExam = { examRunKey += 1 },
                        onBackToSandbox = { mode = StemMode.SANDBOX }
                    )
                }
            } else {
                if (mode == StemMode.SANDBOX) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TrussEngine.geometries.forEachIndexed { idx, g ->
                                FilterChip(
                                    selected = idx == geoIdx,
                                    onClick = { geoIdx = idx; revealQuiz = false },
                                    label = { Text(if (isSpanish) g.nameEs else g.nameEn) },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("truss_geo_$idx")
                                )
                            }
                            FilterChip(
                                selected = !quizMode,
                                onClick = { quizMode = false },
                                label = { Text(if (isSpanish) "Inspección" else "Inspect") },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("truss_mode_inspect"),
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = cyan.copy(alpha = 0.22f), selectedLabelColor = cyan)
                            )
                            FilterChip(
                                selected = quizMode,
                                onClick = { quizMode = true; revealQuiz = false },
                                label = { Text("Quiz T/C/0") },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("truss_mode_quiz"),
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = amber.copy(alpha = 0.22f), selectedLabelColor = amber)
                            )
                        }
                    }
                }

                item {
                    val activeExamMemberId = if (mode == StemMode.EXAM) examQueue[examIdx].memberId else null
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = bgDeep,
                        border = BorderStroke(1.dp, cyan.copy(alpha = 0.38f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.45f)
                                .testTag("truss_canvas")
                        ) {
                            val padX = size.width * 0.14f
                            val padY = size.height * 0.22f
                            val scale = minOf((size.width - 2f * padX) / trussSpanX, (size.height - 2f * padY) / trussSpanY)
                            val offsetX = (size.width - trussSpanX * scale) / 2f
                            val offsetY = (size.height - trussSpanY * scale) / 2f + size.height * 0.04f

                            fun toScreen(x: Double, y: Double): Offset = Offset(
                                x = offsetX + (x.toFloat() - trussMinX) * scale,
                                y = offsetY + (trussMaxY - y.toFloat()) * scale
                            )

                            val hideForces = (mode == StemMode.EXAM) || (quizMode && !revealQuiz)

                            solution.memberForces.forEach { mf ->
                                val j1 = jointMap[mf.from] ?: return@forEach
                                val j2 = jointMap[mf.to] ?: return@forEach
                                val p1 = toScreen(j1.x, j1.y)
                                val p2 = toScreen(j2.x, j2.y)
                                val isTarget = mf.memberId == activeExamMemberId
                                val mColor = when {
                                    isTarget -> amber
                                    hideForces -> hiddenMemberColor
                                    mf.kind == ForceKind.TENSION -> emerald
                                    mf.kind == ForceKind.COMPRESSION -> coral
                                    else -> zeroForceColor
                                }
                                drawLine(
                                    color = mColor,
                                    start = p1,
                                    end = p2,
                                    strokeWidth = if (isTarget) 12f else if (mf.kind == ForceKind.ZERO_FORCE && !hideForces) 4f else 8f,
                                    cap = StrokeCap.Round
                                )
                            }

                            model.joints.forEach { j ->
                                val p = toScreen(j.x, j.y)
                                when (j.support) {
                                    SupportType.PIN -> {
                                        pinPath.reset()
                                        pinPath.moveTo(p.x, p.y + 4f)
                                        pinPath.lineTo(p.x - 16f, p.y + 28f)
                                        pinPath.lineTo(p.x + 16f, p.y + 28f)
                                        pinPath.close()
                                        drawPath(pinPath, pinFillColor)
                                        drawPath(pinPath, cyan, style = supportStroke)
                                    }
                                    SupportType.ROLLER_Y, SupportType.ROLLER_X -> {
                                        pinPath.reset()
                                        pinPath.moveTo(p.x, p.y + 4f)
                                        pinPath.lineTo(p.x - 16f, p.y + 24f)
                                        pinPath.lineTo(p.x + 16f, p.y + 24f)
                                        pinPath.close()
                                        drawPath(pinPath, rollerFillColor)
                                        drawPath(pinPath, amber, style = supportStroke)
                                        drawCircle(amber, radius = 4f, center = Offset(p.x - 8f, p.y + 30f))
                                        drawCircle(amber, radius = 4f, center = Offset(p.x + 8f, p.y + 30f))
                                    }
                                    SupportType.NONE -> Unit
                                }
                            }

                            val loadJoint = jointMap[model.defaultLoadJointId]
                            if (loadJoint != null) {
                                val lj = toScreen(loadJoint.x, loadJoint.y)
                                val rad = Math.toRadians(loadAngleDeg.toDouble())
                                val arrowLen = 58f
                                val dx = cos(rad).toFloat() * arrowLen
                                val dy = -sin(rad).toFloat() * arrowLen
                                val tip = Offset(lj.x, lj.y)
                                val tail = Offset(lj.x - dx, lj.y - dy)
                                drawLine(amber, tail, tip, strokeWidth = 6f, cap = StrokeCap.Round)
                                drawCircle(amber, radius = 7f, center = tip)
                            }

                            model.joints.forEach { j ->
                                val p = toScreen(j.x, j.y)
                                drawCircle(bgDeep, radius = 12f, center = p)
                                drawCircle(Color.White, radius = 11f, center = p, style = supportStroke)
                                val measured = jointLabels[j.id]
                                if (measured != null) {
                                    drawText(
                                        textLayoutResult = measured,
                                        topLeft = Offset(p.x - measured.size.width / 2f, p.y - measured.size.height / 2f)
                                    )
                                }
                            }
                        }
                    }
                }

                if (mode == StemMode.EXAM) {
                    item {
                        val itemQ = examQueue[examIdx]
                        LabSurfaceCard(borderColor = amber.copy(alpha = 0.55f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isSpanish) {
                                        "Clasifica barra ${itemQ.memberId} (${itemQ.model.nameEs}):"
                                    } else {
                                        "Classify member ${itemQ.memberId} (${itemQ.model.nameEn}):"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                MutatorBadge(activeMutator, isSpanish)
                            }
                            if (activeMutator == ChaosMutator.DISTRACTOR_NOISE) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (isSpanish) "Ruido (ignorar): E=${200 + examIdx * 10}GPa" else "Noise (ignore): E=${200 + examIdx * 10}GPa",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            val chosen = pendingGuess
                            if (chosen == null) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ForceKind.entries.forEach { kind ->
                                        Button(
                                            onClick = { pendingGuess = kind },
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("truss_exam_${kind.code}")
                                        ) {
                                            Text(kind.code, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            } else {
                                ConfidenceSlider(
                                    accent = coral,
                                    isSpanish = isSpanish,
                                    promptLabel = if (isSpanish) "Confianza en: ${chosen.label(true)} (${chosen.code})" else "Confidence in: ${chosen.label(false)} (${chosen.code})",
                                    onConfirm = { conf -> commitExamGuess(chosen, conf) },
                                    onCancel = { pendingGuess = null },
                                    tagPrefix = "truss_conf"
                                )
                            }
                        }
                    }
                } else {
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricPill("ΣFx", "%.1e".format(solution.residualFxKn), emerald, Modifier.weight(1f))
                            MetricPill("ΣFy", "%.1e".format(solution.residualFyKn), cyan, Modifier.weight(1f))
                            MetricPill("ΣM", "%.1e".format(solution.residualMomentKnM), amber, Modifier.weight(1f))
                        }
                    }

                    item {
                        LabSurfaceCard {
                            Text(
                                text = if (isSpanish) "Carga en ${model.defaultLoadJointId}: ${loadKn.roundToInt()} kN  (${loadAngleDeg.roundToInt()}°)" else "Load at ${model.defaultLoadJointId}: ${loadKn.roundToInt()} kN  (${loadAngleDeg.roundToInt()}°)",
                                style = MaterialTheme.typography.labelMedium.copy(fontSize = readoutSp),
                                color = amber
                            )
                            Slider(
                                value = loadKn,
                                onValueChange = { loadKn = it },
                                valueRange = 2f..50f,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("truss_load_slider"),
                                colors = SliderDefaults.colors(thumbColor = amber, activeTrackColor = amber)
                            )
                            Text(
                                text = if (isSpanish) "Ángulo de carga (-90° = vertical)" else "Load angle (-90° = vertical)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Slider(
                                value = loadAngleDeg,
                                onValueChange = { loadAngleDeg = it },
                                valueRange = -150f..-30f,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("truss_angle_slider"),
                                colors = SliderDefaults.colors(thumbColor = cyan, activeTrackColor = cyan)
                            )
                        }
                    }

                    item {
                        LabSurfaceCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (quizMode) {
                                        if (isSpanish) "PREDICE: T / C / 0" else "PREDICT: T / C / 0"
                                    } else {
                                        if (isSpanish) "FUERZAS AXIALES (kN)" else "AXIAL FORCES (kN)"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (quizMode) {
                                    FilterChip(
                                        selected = revealQuiz,
                                        onClick = {
                                            revealQuiz = !revealQuiz
                                            if (revealQuiz) audioEngine.playStemExactMatch()
                                        },
                                        label = { Text(if (revealQuiz) (if (isSpanish) "Ocultar" else "Hide") else (if (isSpanish) "Revelar" else "Reveal")) },
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("truss_reveal_button")
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                solution.memberForces.forEach { mf ->
                                    val kColor = when (mf.kind) {
                                        ForceKind.TENSION -> emerald
                                        ForceKind.COMPRESSION -> coral
                                        ForceKind.ZERO_FORCE -> slate
                                    }
                                    if (!quizMode || revealQuiz) {
                                        val guess = guesses[mf.memberId]
                                        val matchTag = if (quizMode && guess != null) (if (guess == mf.kind) " ✓" else " ✗") else ""
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "${mf.memberId}$matchTag",
                                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = readoutSp),
                                                color = MaterialTheme.colorScheme.onBackground,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "${"%+.2f".format(mf.forceKn)} kN · ${mf.kind.label(isSpanish)}",
                                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = readoutSp),
                                                color = kColor
                                            )
                                        }
                                    } else {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = mf.memberId,
                                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = readoutSp),
                                                color = MaterialTheme.colorScheme.onBackground,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                ForceKind.entries.forEach { k ->
                                                    FilterChip(
                                                        selected = guesses[mf.memberId] == k,
                                                        onClick = { guesses[mf.memberId] = k },
                                                        label = { Text(k.code) },
                                                        modifier = Modifier.heightIn(min = 48.dp)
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
    }
}

package com.example.labs.dynsys

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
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
import java.util.Locale
import kotlin.math.abs

/**
 * DYN-SYS: Dynamical Systems, ODEs & Chaos Lab (Dark/OLED Neuro-Lab, 120Hz Canvas).
 * Zero onDraw allocations; >=48dp touch targets; strictly isolated from Global AXON EMA%.
 */
@Composable
fun DynSysLabScreen(
    isSpanish: Boolean,
    audioEngine: ProceduralAudioEngine,
    readoutScale: StemReadoutScale,
    onExamCompleted: (StemExamSessionRecord) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onCalibrationRecorded: (CalibrationRecord) -> Unit = {},
    activeMutator: ChaosMutator = ChaosMutator.NONE,
    startInExamMode: Boolean = false,
    hideFormulasUntilSubmit: Boolean = false,
    replaySeed: Long? = null
) {
    BackHandler(onBack = onBack)

    val cyan = MaterialTheme.colorScheme.primary
    val emerald = MaterialTheme.colorScheme.secondary
    val amber = MaterialTheme.colorScheme.tertiary
    val coral = MaterialTheme.colorScheme.error
    val slate = MaterialTheme.colorScheme.onSurfaceVariant

    var mode by remember { mutableStateOf(if (startInExamMode) StemMode.EXAM else StemMode.SANDBOX) }
    var showFormulas by remember { mutableStateOf(false) }

    // --- Sandbox state ---
    var showLogisticView by remember { mutableStateOf(false) }
    var preset by remember { mutableStateOf(DynSysPreset.HARMONIC_CENTER) }
    var stepSizeH by remember { mutableFloatStateOf(0.18f) }
    var paramDamping by remember { mutableFloatStateOf(0.25f) }
    var paramMu by remember { mutableFloatStateOf(1.2f) }
    var paramA by remember { mutableFloatStateOf(-0.4f) }
    var paramD by remember { mutableFloatStateOf(-0.4f) }
    var logisticR by remember { mutableFloatStateOf(3.55f) }

    val params = remember(preset, paramDamping, paramMu, paramA, paramD) {
        DynSysParams(
            preset = preset,
            a = paramA.toDouble(),
            b = 1.0,
            c = -1.0,
            d = paramD.toDouble(),
            damping = paramDamping.toDouble(),
            gOverL = 1.0,
            mu = paramMu.toDouble()
        )
    }

    val rk4Traj = remember(params, stepSizeH) {
        DynSysEngine.integrateRk4(1.4, 0.0, stepSizeH.toDouble(), 110, params)
    }
    val eulerTraj = remember(params, stepSizeH) {
        DynSysEngine.integrateEuler(1.4, 0.0, stepSizeH.toDouble(), 110, params)
    }
    val linClass = remember(params) {
        DynSysEngine.classifyLinear(
            if (params.preset == DynSysPreset.HARMONIC_CENTER) 0.0 else params.a,
            1.0,
            -1.0,
            if (params.preset == DynSysPreset.HARMONIC_CENTER) 0.0 else params.d
        )
    }
    val lyap = remember(logisticR) { DynSysEngine.logisticLyapunov(logisticR.toDouble(), 0.27, 160, 260) }
    val bifurcation = remember { DynSysEngine.buildBifurcationBuffers(2.5, 4.0, 120, 100, 10, seed = 17L) }

    // Pre-allocated Canvas objects outside onDraw
    val rk4Path = remember { Path() }
    val eulerPath = remember { Path() }
    val cobwebPath = remember { Path() }
    val eulerDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f) }
    val rk4Stroke = remember { Stroke(width = 4f) }
    val eulerStroke = remember(eulerDashEffect) { Stroke(width = 3f, pathEffect = eulerDashEffect) }
    val cobwebStroke = remember { Stroke(width = 2.2f) }
    val axisColor = remember(slate) { slate.copy(alpha = 0.3f) }
    val vectorColor = remember(slate) { slate.copy(alpha = 0.28f) }
    val diagColor = remember(slate) { slate.copy(alpha = 0.4f) }
    val eulerColor = remember(coral) { coral.copy(alpha = 0.9f) }
    val bifDotColor = remember(cyan) { cyan.copy(alpha = 0.48f) }

    // --- Exam state ---
    val baseSeed = replaySeed ?: 2026_17L
    var examSeed by remember(baseSeed) { mutableLongStateOf(baseSeed) }
    var examQuestions by remember(examSeed) { mutableStateOf(DynSysEngine.generateExamSet(examSeed, StemProgressEngine.EXAM_QUESTION_COUNT)) }
    var qIndex by remember(examSeed) { mutableIntStateOf(0) }
    var selectedOpt by remember(examSeed, qIndex) { mutableStateOf<Int?>(null) }
    var submitted by remember(examSeed, qIndex) { mutableStateOf(false) }
    var correctCount by remember(examSeed) { mutableIntStateOf(0) }
    var streak by remember(examSeed) { mutableIntStateOf(0) }
    var bestStreak by remember(examSeed) { mutableIntStateOf(0) }
    var totalSolveMs by remember(examSeed) { mutableLongStateOf(0L) }
    var qStartMs by remember(examSeed, qIndex) { mutableLongStateOf(System.currentTimeMillis()) }
    var examDone by remember(examSeed) { mutableStateOf(false) }
    val missedHints = remember(examSeed) { mutableStateListOf<String>() }

    val baseTimerSec = if (activeMutator == ChaosMutator.SPEED_PRESSURE) {
        MutatorEngine.adjustedTimerSec(45, activeMutator)
    } else 45
    var remainingSec by remember(examSeed, qIndex, mode) { mutableIntStateOf(baseTimerSec) }

    LaunchedEffect(mode, submitted, examDone, qIndex) {
        if (mode == StemMode.EXAM && !submitted && !examDone) {
            while (remainingSec > 0) {
                delay(1_000L)
                remainingSec--
                if (remainingSec in 1..5) audioEngine.playExamTick()
            }
            if (!submitted) {
                submitted = true
                streak = 0
                val q = examQuestions[qIndex]
                missedHints.add(q.derivation(isSpanish))
                totalSolveMs += (System.currentTimeMillis() - qStartMs).coerceAtLeast(0L)
                audioEngine.playMiss()
            }
        }
    }

    fun restartExam() {
        examSeed = System.currentTimeMillis()
        examQuestions = DynSysEngine.generateExamSet(examSeed, StemProgressEngine.EXAM_QUESTION_COUNT)
        qIndex = 0
        correctCount = 0
        streak = 0
        bestStreak = 0
        totalSolveMs = 0L
        examDone = false
        missedHints.clear()
        selectedOpt = null
        submitted = false
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 620.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("dynsys_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = if (isSpanish) "Volver" else "Back",
                            tint = cyan
                        )
                    }
                    Column {
                        Text(
                            text = "DYN-SYS",
                            style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = cyan,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isSpanish) "ODEs, Retratos de Fase y Caos" else "ODEs, Phase Portraits & Chaos",
                            style = MaterialTheme.typography.labelSmall,
                            color = slate
                        )
                    }
                }
                if (activeMutator.isActive) {
                    MutatorBadge(mutator = activeMutator, isSpanish = isSpanish)
                }
            }

            StemLabModeBar(
                labId = StemLabId.DYN_SYS,
                mode = mode,
                accent = cyan,
                isSpanish = isSpanish,
                examRemainingSec = if (mode == StemMode.EXAM && !examDone) remainingSec else null,
                examProgressText = if (mode == StemMode.EXAM && !examDone) "${qIndex + 1}/${examQuestions.size}" else null,
                onModeChange = { next ->
                    mode = next
                    if (next == StemMode.EXAM) restartExam()
                },
                onOpenFormulaSheet = {
                    if (!hideFormulasUntilSubmit || submitted || mode == StemMode.SANDBOX) showFormulas = true
                }
            )

            if (mode == StemMode.SANDBOX) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !showLogisticView,
                        onClick = { showLogisticView = false },
                        label = { Text(if (isSpanish) "Retrato de Fase" else "Phase Portrait") },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("dynsys_view_phase"),
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = cyan.copy(alpha = 0.2f), selectedLabelColor = cyan)
                    )
                    FilterChip(
                        selected = showLogisticView,
                        onClick = { showLogisticView = true },
                        label = { Text(if (isSpanish) "Bifurcación / Cobweb" else "Bifurcation / Cobweb") },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("dynsys_view_logistic"),
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = amber.copy(alpha = 0.2f), selectedLabelColor = amber)
                    )
                }

                if (!showLogisticView) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DynSysPreset.entries.forEach { p ->
                            FilterChip(
                                selected = preset == p,
                                onClick = { preset = p },
                                label = {
                                    Text(
                                        text = when (p) {
                                            DynSysPreset.HARMONIC_CENTER -> "H₀"
                                            DynSysPreset.DAMPED_PENDULUM -> if (isSpanish) "Pénd." else "Pend."
                                            DynSysPreset.VAN_DER_POL -> "VdP"
                                            DynSysPreset.LINEAR_2X2 -> "2×2"
                                        },
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = emerald.copy(alpha = 0.2f), selectedLabelColor = emerald)
                            )
                        }
                    }

                    LabSurfaceCard(borderColor = cyan.copy(alpha = 0.4f)) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(250.dp)
                        ) {
                            val w = size.width
                            val h = size.height
                            val cx = w / 2f
                            val cy = h / 2f
                            val scale = (minOf(w, h) / 6.2f)

                            // Axes
                            drawLine(axisColor, Offset(0f, cy), Offset(w, cy), strokeWidth = 1.5f)
                            drawLine(axisColor, Offset(cx, 0f), Offset(cx, h), strokeWidth = 1.5f)

                            // Vector field arrows (coarse grid, zero allocations)
                            val grid = -2..2
                            for (gx in grid) {
                                for (gy in grid) {
                                    val vx = DynSysEngine.derivativeX(gx.toDouble(), gy.toDouble(), params).toFloat()
                                    val vy = DynSysEngine.derivativeY(gx.toDouble(), gy.toDouble(), params).toFloat()
                                    val mag = kotlin.math.sqrt(vx * vx + vy * vy).coerceAtLeast(1e-3f)
                                    val nx = (vx / mag) * 0.28f
                                    val ny = (vy / mag) * 0.28f
                                    val sx = cx + gx * scale
                                    val sy = cy - gy * scale
                                    drawLine(
                                        color = vectorColor,
                                        start = Offset(sx, sy),
                                        end = Offset(sx + nx * scale, sy - ny * scale),
                                        strokeWidth = 1.6f,
                                        cap = StrokeCap.Round
                                    )
                                }
                            }

                            // Euler dashed coral trajectory
                            eulerPath.reset()
                            for (i in 0 until eulerTraj.count) {
                                val px = (cx + eulerTraj.xs[i] * scale).coerceIn(-w, 2f * w)
                                val py = (cy - eulerTraj.ys[i] * scale).coerceIn(-h, 2f * h)
                                if (i == 0) eulerPath.moveTo(px, py) else eulerPath.lineTo(px, py)
                            }
                            drawPath(
                                path = eulerPath,
                                color = eulerColor,
                                style = eulerStroke
                            )

                            // RK4 crisp cyan trajectory
                            rk4Path.reset()
                            for (i in 0 until rk4Traj.count) {
                                val px = (cx + rk4Traj.xs[i] * scale).coerceIn(-w, 2f * w)
                                val py = (cy - rk4Traj.ys[i] * scale).coerceIn(-h, 2f * h)
                                if (i == 0) rk4Path.moveTo(px, py) else rk4Path.lineTo(px, py)
                            }
                            drawPath(path = rk4Path, color = cyan, style = rk4Stroke)

                            // Initial point
                            drawCircle(color = emerald, radius = 7f, center = Offset(cx + 1.4f * scale, cy))
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val factor = remember(stepSizeH) { DynSysEngine.eulerHarmonicEnergyFactor(stepSizeH.toDouble(), 40) }
                        val rk4EnergyText = remember(rk4Traj.diverged, rk4Traj.finalEnergy) {
                            if (rk4Traj.diverged) "DIV" else String.format(Locale.US, "%.3f", rk4Traj.finalEnergy)
                        }
                        val eulerText = remember(preset, factor, eulerTraj.diverged, eulerTraj.finalEnergy) {
                            if (preset == DynSysPreset.HARMONIC_CENTER) String.format(Locale.US, "%.2f×", factor)
                            else if (eulerTraj.diverged) "DIV"
                            else String.format(Locale.US, "%.2f", eulerTraj.finalEnergy)
                        }
                        MetricPill(
                            label = "RK4 H_final",
                            value = rk4EnergyText,
                            accent = cyan,
                            modifier = Modifier.weight(1f)
                        )
                        MetricPill(
                            label = "Euler (1+h²)⁴⁰",
                            value = eulerText,
                            accent = coral,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (preset == DynSysPreset.LINEAR_2X2) {
                        val linText = remember(linClass, isSpanish) {
                            "${linClass.stabilityClass.label(isSpanish)} (τ=${String.format(Locale.US, "%.2f", linClass.trace)}, Δ=${String.format(Locale.US, "%.2f", linClass.determinant)})"
                        }
                        Text(
                            text = linText,
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = (12f * readoutScale.multiplier).sp),
                            color = emerald
                        )
                    }

                    LabSurfaceCard {
                        Text(
                            text = "h = ${String.format(Locale.US, "%.2f", stepSizeH)}  (cyan=RK4, coral=Euler)",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Slider(value = stepSizeH, onValueChange = { stepSizeH = it }, valueRange = 0.04f..0.40f)

                        if (preset == DynSysPreset.DAMPED_PENDULUM) {
                            Text("b = ${String.format(Locale.US, "%.2f", paramDamping)}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily), color = amber)
                            Slider(value = paramDamping, onValueChange = { paramDamping = it }, valueRange = 0f..1.5f)
                        } else if (preset == DynSysPreset.VAN_DER_POL) {
                            Text("μ = ${String.format(Locale.US, "%.2f", paramMu)}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily), color = amber)
                            Slider(value = paramMu, onValueChange = { paramMu = it }, valueRange = 0.1f..3.0f)
                        } else if (preset == DynSysPreset.LINEAR_2X2) {
                            Text("a = ${String.format(Locale.US, "%.2f", paramA)} · d = ${String.format(Locale.US, "%.2f", paramD)}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily), color = amber)
                            Slider(value = paramA, onValueChange = { paramA = it }, valueRange = -2.0f..2.0f)
                            Slider(value = paramD, onValueChange = { paramD = it }, valueRange = -2.0f..2.0f)
                        }
                    }
                } else {
                    // Bifurcation + Cobweb Canvas
                    LabSurfaceCard(borderColor = amber.copy(alpha = 0.42f)) {
                        Canvas(modifier = Modifier.fillMaxWidth().height(230.dp)) {
                            val w = size.width
                            val h = size.height
                            for (i in 0 until bifurcation.count) {
                                val rx = ((bifurcation.rPoints[i] - 2.5f) / 1.5f) * w
                                val xy = (1f - bifurcation.xPoints[i]) * h
                                drawCircle(color = bifDotColor, radius = 1.6f, center = Offset(rx, xy))
                            }
                            val markerX = ((logisticR - 2.5f) / 1.5f).coerceIn(0f, 1f) * w
                            drawLine(amber, Offset(markerX, 0f), Offset(markerX, h), strokeWidth = 2.5f)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        // Mini Cobweb trajectory
                        Canvas(modifier = Modifier.fillMaxWidth().height(110.dp)) {
                            val w = size.width
                            val h = size.height
                            drawLine(diagColor, Offset(0f, h), Offset(w, 0f), strokeWidth = 1.5f)
                            cobwebPath.reset()
                            var x = 0.27
                            cobwebPath.moveTo((x * w).toFloat(), h)
                            repeat(24) {
                                val y = DynSysEngine.logisticStep(logisticR.toDouble(), x)
                                cobwebPath.lineTo((x * w).toFloat(), ((1.0 - y) * h).toFloat())
                                cobwebPath.lineTo((y * w).toFloat(), ((1.0 - y) * h).toFloat())
                                x = y
                            }
                            drawPath(cobwebPath, color = if (lyap.isChaotic) coral else emerald, style = cobwebStroke)
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricPill(
                            label = "r",
                            value = String.format(Locale.US, "%.2f", logisticR),
                            accent = amber,
                            modifier = Modifier.weight(1f)
                        )
                        MetricPill(
                            label = "Lyapunov λ",
                            value = if (lyap.isSuperstable) "−∞" else String.format(Locale.US, "%.3f", lyap.exponent),
                            accent = if (lyap.isChaotic) coral else emerald,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    LabSurfaceCard {
                        Text(
                            text = if (isSpanish) "Parámetro r ∈ [2.50, 4.00]" else "Parameter r ∈ [2.50, 4.00]",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Slider(value = logisticR, onValueChange = { logisticR = it }, valueRange = 2.50f..4.00f)
                    }
                }
            } else if (examDone) {
                val avgMs = if (examQuestions.isNotEmpty()) totalSolveMs / examQuestions.size else 0L
                StemExamSummaryCard(
                    labCode = "DYN-SYS",
                    correctCount = correctCount,
                    totalCount = examQuestions.size,
                    avgSolveMs = avgMs,
                    missedHints = missedHints,
                    accent = cyan,
                    isSpanish = isSpanish,
                    onRetryExam = { restartExam() },
                    onBackToSandbox = { mode = StemMode.SANDBOX }
                )
            } else {
                val q = examQuestions[qIndex]
                LabSurfaceCard(borderColor = cyan.copy(alpha = 0.45f)) {
                    Text(
                        text = q.prompt(isSpanish),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                q.options(isSpanish).forEachIndexed { idx, opt ->
                    val isSel = selectedOpt == idx
                    val isOk = idx == q.correctOptionIndex
                    val border = when {
                        submitted && isOk -> emerald
                        submitted && isSel && !isOk -> coral
                        isSel -> cyan
                        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                    }
                    Surface(
                        onClick = { if (!submitted) selectedOpt = idx },
                        enabled = !submitted,
                        shape = RoundedCornerShape(12.dp),
                        color = border.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, border),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("dynsys_exam_opt_$idx")
                    ) {
                        Text(
                            text = opt,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        )
                    }
                }

                if (selectedOpt != null && !submitted) {
                    ConfidenceSlider(
                        accent = cyan,
                        isSpanish = isSpanish,
                        onConfirm = { conf ->
                            val ok = selectedOpt == q.correctOptionIndex
                            submitted = true
                            totalSolveMs += (System.currentTimeMillis() - qStartMs).coerceAtLeast(0L)
                            if (ok) {
                                correctCount++
                                streak++
                                if (streak > bestStreak) bestStreak = streak
                                audioEngine.playStemExactMatch()
                            } else {
                                streak = 0
                                missedHints.add(q.derivation(isSpanish))
                                audioEngine.playMiss()
                            }
                            onCalibrationRecorded(
                                CalibrationRecord(
                                    id = "dyn_${examSeed}_$qIndex",
                                    moduleId = StemLabId.DYN_SYS.registryId,
                                    conceptTag = q.conceptTag,
                                    confidence = conf,
                                    correct = ok,
                                    timestampMs = System.currentTimeMillis(),
                                    replaySeed = if (ok) null else q.replaySeed
                                )
                            )
                        },
                        onCancel = { selectedOpt = null }
                    )
                }

                if (submitted) {
                    val ok = selectedOpt == q.correctOptionIndex
                    LabSurfaceCard(borderColor = (if (ok) emerald else coral).copy(alpha = 0.55f)) {
                        Text(
                            text = if (ok) (if (isSpanish) "Exacto" else "Exact") else (if (isSpanish) "Derivación:" else "Derivation:"),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (ok) emerald else coral,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = q.derivation(isSpanish),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Button(
                        onClick = {
                            if (qIndex < examQuestions.lastIndex) {
                                qIndex++
                                selectedOpt = null
                                submitted = false
                                remainingSec = baseTimerSec
                                qStartMs = System.currentTimeMillis()
                            } else {
                                examDone = true
                                val avgMs = if (examQuestions.isNotEmpty()) totalSolveMs / examQuestions.size else 0L
                                onExamCompleted(
                                    StemExamSessionRecord(
                                        labId = StemLabId.DYN_SYS,
                                        timestampMs = System.currentTimeMillis(),
                                        totalQuestions = examQuestions.size,
                                        correctAnswers = correctCount,
                                        bestStreak = bestStreak,
                                        avgSolveMs = avgMs
                                    )
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text(if (qIndex < examQuestions.lastIndex) (if (isSpanish) "Siguiente" else "Next") else (if (isSpanish) "Ver resumen" else "View summary"))
                    }
                }
            }
        }
    }

    if (showFormulas) {
        StemFormulaSheet(
            labId = StemLabId.DYN_SYS,
            isSpanish = isSpanish,
            onDismiss = { showFormulas = false },
            onCalibrationRecorded = onCalibrationRecorded
        )
    }
}

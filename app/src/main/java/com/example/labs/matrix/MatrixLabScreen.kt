package com.example.labs.matrix

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Refresh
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
import kotlin.math.roundToInt

@Composable
fun MatrixLabScreen(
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

    var challengeIdx by remember { mutableIntStateOf(0) }
    var examRunKey by remember { mutableIntStateOf(0) }
    val examQueue = remember(examRunKey) {
        MatrixEngine.challenges.shuffled().take(StemProgressEngine.EXAM_QUESTION_COUNT)
    }
    val baseTimerSec = remember(activeMutator) { MutatorEngine.adjustedTimerSec(150, activeMutator) }
    var examIdx by remember(examRunKey) { mutableIntStateOf(0) }
    var examCorrect by remember(examRunKey) { mutableIntStateOf(0) }
    var examStreak by remember(examRunKey) { mutableIntStateOf(0) }
    var examBestStreak by remember(examRunKey) { mutableIntStateOf(0) }
    var examRemainingSec by remember(examRunKey, baseTimerSec) { mutableIntStateOf(baseTimerSec) }
    var examFinished by remember(examRunKey) { mutableStateOf(false) }
    var qStartMs by remember(examRunKey) { mutableLongStateOf(System.currentTimeMillis()) }
    val solveTimes = remember(examRunKey) { mutableStateListOf<Long>() }
    val missedHints = remember(examRunKey) { mutableStateListOf<String>() }

    val challenge = if (mode == StemMode.EXAM) examQueue[examIdx] else MatrixEngine.challenges[challengeIdx]
    val stateKey = "${mode.name}_${examRunKey}_${examIdx}_${challenge.id}"

    var a by remember(stateKey) { mutableFloatStateOf(challenge.start.a.toFloat()) }
    var b by remember(stateKey) { mutableFloatStateOf(challenge.start.b.toFloat()) }
    var c by remember(stateKey) { mutableFloatStateOf(challenge.start.c.toFloat()) }
    var d by remember(stateKey) { mutableFloatStateOf(challenge.start.d.toFloat()) }

    val animA by animateFloatAsState(a, spring(stiffness = Spring.StiffnessMediumLow), label = "mat_a")
    val animB by animateFloatAsState(b, spring(stiffness = Spring.StiffnessMediumLow), label = "mat_b")
    val animC by animateFloatAsState(c, spring(stiffness = Spring.StiffnessMediumLow), label = "mat_c")
    val animD by animateFloatAsState(d, spring(stiffness = Spring.StiffnessMediumLow), label = "mat_d")

    val currentMat = remember(a, b, c, d) { Mat2(a.toDouble(), b.toDouble(), c.toDouble(), d.toDouble()) }
    val eigen = remember(currentMat) { currentMat.eigenvalues() }
    val error = remember(currentMat, challenge.target) { MatrixEngine.maxPolygonError(currentMat, challenge.target) }
    val solved = error <= Mat2.MATCH_TOLERANCE

    var prevSolved by remember(stateKey) { mutableStateOf(false) }
    LaunchedEffect(solved) {
        if (solved && !prevSolved) audioEngine.playStemExactMatch()
        prevSolved = solved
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
                    labId = StemLabId.MATRIX,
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
        StemFormulaSheet(StemLabId.MATRIX, isSpanish = isSpanish, onDismiss = { showFormulas = false })
    }

    val cyan = MaterialTheme.colorScheme.primary
    val emerald = MaterialTheme.colorScheme.secondary
    val amber = MaterialTheme.colorScheme.tertiary
    val coral = MaterialTheme.colorScheme.error
    val bgDeep = MaterialTheme.colorScheme.background
    val baseGridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
    val morphedGridColor = cyan.copy(alpha = 0.22f)
    val readoutSp = (12f * readoutScale.multiplier).sp

    val polyPath = remember { Path() }
    val targetPath = remember { Path() }
    val targetDash = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 9f), 0f) }
    val targetStroke = remember(targetDash) { Stroke(width = 3.5f, pathEffect = targetDash) }
    val polyStroke = remember { Stroke(width = 2.5f) }
    val axisWhiteColor = remember { Color.White.copy(alpha = 0.35f) }
    val targetLineColor = remember(amber) { amber.copy(alpha = 0.85f) }
    val cyanPolyFill = remember(cyan) { cyan.copy(alpha = 0.22f) }
    val emeraldPolyFill = remember(emerald) { emerald.copy(alpha = 0.22f) }

    fun commitExamStep(confidence: Double) {
        val nowMs = System.currentTimeMillis()
        val elapsed = (nowMs - qStartMs).coerceAtLeast(100L)
        solveTimes.add(elapsed)
        hasSubmittedOnce = true
        awaitingConfidence = false
        onCalibrationRecorded(
            CalibrationRecord(
                id = "matrix_${nowMs}_$examIdx",
                moduleId = StemLabId.MATRIX.registryId,
                conceptTag = challenge.id,
                confidence = confidence,
                correct = solved,
                timestampMs = nowMs
            )
        )
        if (solved) {
            examCorrect += 1
            examStreak += 1
            if (examStreak > examBestStreak) examBestStreak = examStreak
            audioEngine.playStemExactMatch()
        } else {
            examStreak = 0
            val t = challenge.target
            missedHints.add("${if (isSpanish) challenge.titleEs else challenge.titleEn}: [${t.a}, ${t.b}; ${t.c}, ${t.d}]")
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
                    labId = StemLabId.MATRIX,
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
                    IconButton(onClick = onBack, modifier = Modifier.testTag("matrix_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = if (isSpanish) "Volver" else "Back",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                        Text(
                            text = "MATRIX-GEN · ${if (isSpanish) "Álgebra Lineal 2D" else "2D Linear Algebra"}",
                            style = MaterialTheme.typography.titleMedium,
                            color = cyan,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (mode == StemMode.EXAM && activeMutator == ChaosMutator.NO_HINTS && !hasSubmittedOnce) {
                                if (isSpanish) "Pista bloqueada hasta confirmar" else "Hint locked until submit"
                            } else {
                                if (isSpanish) challenge.hintEs else challenge.hintEn
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { a = 1f; b = 0f; c = 0f; d = 1f },
                        modifier = Modifier.testTag("matrix_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = if (isSpanish) "Identidad" else "Reset",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                StemLabModeBar(
                    labId = StemLabId.MATRIX,
                    mode = mode,
                    accent = cyan,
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
                        labCode = StemLabId.MATRIX.code,
                        correctCount = examCorrect,
                        totalCount = examQueue.size,
                        avgSolveMs = avgMs,
                        missedHints = missedHints,
                        accent = cyan,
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
                            MatrixEngine.challenges.forEachIndexed { idx, item ->
                                FilterChip(
                                    selected = idx == challengeIdx,
                                    onClick = { challengeIdx = idx },
                                    label = { Text(if (isSpanish) item.titleEs else item.titleEn) },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("matrix_challenge_$idx"),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = cyan.copy(alpha = 0.22f),
                                        selectedLabelColor = cyan
                                    )
                                )
                            }
                        }
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = bgDeep,
                        border = BorderStroke(1.dp, (if (solved) emerald else cyan).copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.15f)
                                .testTag("matrix_canvas")
                        ) {
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val unit = minOf(size.width, size.height) / 6.4f

                            fun toScreen(wx: Float, wy: Float): Offset =
                                Offset(cx + wx * unit, cy - wy * unit)

                            for (g in -3..3) {
                                val stroke = if (g == 0) 2.5f else 1f
                                val col = if (g == 0) axisWhiteColor else baseGridColor
                                drawLine(col, toScreen(g.toFloat(), -3f), toScreen(g.toFloat(), 3f), strokeWidth = stroke)
                                drawLine(col, toScreen(-3f, g.toFloat()), toScreen(3f, g.toFloat()), strokeWidth = stroke)
                            }

                            for (g in -2..2) {
                                val vx0 = animA * g + animB * -2.5f
                                val vy0 = animC * g + animD * -2.5f
                                val vx1 = animA * g + animB * 2.5f
                                val vy1 = animC * g + animD * 2.5f
                                drawLine(morphedGridColor, toScreen(vx0, vy0), toScreen(vx1, vy1), strokeWidth = 1.6f)

                                val hx0 = animA * -2.5f + animB * g
                                val hy0 = animC * -2.5f + animD * g
                                val hx1 = animA * 2.5f + animB * g
                                val hy1 = animC * 2.5f + animD * g
                                drawLine(morphedGridColor, toScreen(hx0, hy0), toScreen(hx1, hy1), strokeWidth = 1.6f)
                            }

                            val tgt = challenge.target
                            targetPath.reset()
                            val t0 = toScreen(0f, 0f)
                            val t1 = toScreen(tgt.a.toFloat(), tgt.c.toFloat())
                            val t2 = toScreen((tgt.a + tgt.b).toFloat(), (tgt.c + tgt.d).toFloat())
                            val t3 = toScreen(tgt.b.toFloat(), tgt.d.toFloat())
                            targetPath.moveTo(t0.x, t0.y)
                            targetPath.lineTo(t1.x, t1.y)
                            targetPath.lineTo(t2.x, t2.y)
                            targetPath.lineTo(t3.x, t3.y)
                            targetPath.close()
                            drawPath(targetPath, targetLineColor, style = targetStroke)

                            polyPath.reset()
                            val p0 = toScreen(0f, 0f)
                            val p1 = toScreen(animA, animC)
                            val p2 = toScreen(animA + animB, animC + animD)
                            val p3 = toScreen(animB, animD)
                            polyPath.moveTo(p0.x, p0.y)
                            polyPath.lineTo(p1.x, p1.y)
                            polyPath.lineTo(p2.x, p2.y)
                            polyPath.lineTo(p3.x, p3.y)
                            polyPath.close()
                            val fillColor = if (solved) emerald else cyan
                            drawPath(polyPath, if (solved) emeraldPolyFill else cyanPolyFill)
                            drawPath(polyPath, fillColor, style = polyStroke)

                            drawLine(cyan, p0, p1, strokeWidth = 6f, cap = StrokeCap.Round)
                            drawCircle(cyan, radius = 8f, center = p1)
                            drawLine(emerald, p0, p3, strokeWidth = 6f, cap = StrokeCap.Round)
                            drawCircle(emerald, radius = 8f, center = p3)
                            drawCircle(Color.White, radius = 5f, center = p0)
                        }
                    }
                }

                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricPill("det(A)", "%.2f".format(currentMat.determinant), if (currentMat.isSingular) coral else cyan, Modifier.weight(1f))
                        MetricPill("tr(A)", "%.2f".format(currentMat.trace), emerald, Modifier.weight(1f))
                        MetricPill(if (isSpanish) "ÁREA |det|" else "AREA |det|", "%.2f×".format(currentMat.areaScale), amber, Modifier.weight(1f))
                    }
                }

                item {
                    LabSurfaceCard(borderColor = (if (solved) emerald else cyan).copy(alpha = 0.45f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (solved) Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = emerald)
                                Text(
                                    text = when {
                                        solved -> if (isSpanish) "¡Polígono exacto!" else "Target matched!"
                                        currentMat.isSingular -> if (isSpanish) "Singular (no invertible)" else "Singular (non-invertible)"
                                        else -> if (isSpanish) "Invertible · A⁻¹ existe" else "Invertible · A⁻¹ exists"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = when {
                                        solved -> emerald
                                        currentMat.isSingular -> coral
                                        else -> cyan
                                    },
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "err ${"%.2f".format(error)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = readoutSp),
                                color = if (solved) emerald else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        val eigenText = if (eigen.hasRealEigenvalues) {
                            "λ₁ = ${"%.2f".format(eigen.lambda1 ?: 0.0)}, λ₂ = ${"%.2f".format(eigen.lambda2 ?: 0.0)}  (Δ = ${"%.2f".format(eigen.discriminant)})"
                        } else {
                            if (isSpanish) "Autovalores complejos (Δ = ${"%.2f".format(eigen.discriminant)} < 0)" else "Complex eigenvalues (Δ = ${"%.2f".format(eigen.discriminant)} < 0)"
                        }
                        Text(
                            text = eigenText,
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = readoutSp),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        if (mode == StemMode.EXAM) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                MutatorBadge(activeMutator, isSpanish)
                                if (activeMutator == ChaosMutator.DISTRACTOR_NOISE) {
                                    Text(
                                        text = if (isSpanish) "Ruido: γ=${MutatorEngine.distractorValue(examIdx * 17L)}" else "Noise: γ=${MutatorEngine.distractorValue(examIdx * 17L)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            if (!awaitingConfidence) {
                                Button(
                                    onClick = { awaitingConfidence = true },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("matrix_exam_submit")
                                ) {
                                    Text(if (isSpanish) "Validar matriz y continuar" else "Check & Next")
                                }
                            } else {
                                ConfidenceSlider(
                                    accent = cyan,
                                    isSpanish = isSpanish,
                                    onConfirm = { conf -> commitExamStep(conf) },
                                    onCancel = { awaitingConfidence = false },
                                    tagPrefix = "matrix_conf"
                                )
                            }
                        }
                    }
                }

                item {
                    LabSurfaceCard {
                        Text(
                            text = "A = [ ${"%.1f".format(a)}  ${"%.1f".format(b)} ; ${"%.1f".format(c)}  ${"%.1f".format(d)} ]",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = readoutSp * 1.1f),
                            color = MaterialTheme.colorScheme.onBackground,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        MatrixEntrySlider("a (îₓ)", a, cyan, "matrix_slider_a", readoutSp) { a = snapHalf(it) }
                        MatrixEntrySlider("b (ĵₓ)", b, emerald, "matrix_slider_b", readoutSp) { b = snapHalf(it) }
                        MatrixEntrySlider("c (îᵧ)", c, cyan, "matrix_slider_c", readoutSp) { c = snapHalf(it) }
                        MatrixEntrySlider("d (ĵᵧ)", d, emerald, "matrix_slider_d", readoutSp) { d = snapHalf(it) }
                    }
                }
            }
        }
    }
}

private fun snapHalf(v: Float): Float = (v * 2f).roundToInt() / 2f

@Composable
private fun MatrixEntrySlider(
    label: String,
    value: Float,
    color: Color,
    tag: String,
    readoutSp: androidx.compose.ui.unit.TextUnit,
    onChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "$label = ${"%+.1f".format(value)}",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = readoutSp),
            color = color,
            modifier = Modifier.widthIn(min = 104.dp)
        )
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = -2.0f..2.0f,
            steps = 7,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag(tag),
            colors = SliderDefaults.colors(thumbColor = color, activeTrackColor = color)
        )
    }
}

package com.example.labs.optik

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
fun OptikLabScreen(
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
        List(StemProgressEngine.EXAM_QUESTION_COUNT) { i ->
            OptikEngine.challenges[i % OptikEngine.challenges.size]
        }.shuffled()
    }
    val baseTimerSec = remember(activeMutator) { MutatorEngine.adjustedTimerSec(120, activeMutator) }
    var examIdx by remember(examRunKey) { mutableIntStateOf(0) }
    var examCorrect by remember(examRunKey) { mutableIntStateOf(0) }
    var examStreak by remember(examRunKey) { mutableIntStateOf(0) }
    var examBestStreak by remember(examRunKey) { mutableIntStateOf(0) }
    var examRemainingSec by remember(examRunKey, baseTimerSec) { mutableIntStateOf(baseTimerSec) }
    var examFinished by remember(examRunKey) { mutableStateOf(false) }
    var qStartMs by remember(examRunKey) { mutableLongStateOf(System.currentTimeMillis()) }
    val solveTimes = remember(examRunKey) { mutableStateListOf<Long>() }
    val missedHints = remember(examRunKey) { mutableStateListOf<String>() }

    val challenge = if (mode == StemMode.EXAM) examQueue[examIdx] else OptikEngine.challenges[challengeIdx]
    val challengeKey = "${mode.name}_${examRunKey}_${examIdx}_${challenge.id}"

    var sourceAngle by remember(challengeKey) { mutableFloatStateOf(challenge.defaultSourceAngleDeg.toFloat()) }
    var surfaceAngle by remember(challengeKey) { mutableFloatStateOf(challenge.defaultSurfaceAngleDeg.toFloat()) }
    var medium1Idx by remember(challengeKey) {
        mutableIntStateOf(OpticalMedium.entries.indexOf(challenge.defaultMedium1))
    }
    var medium2Idx by remember(challengeKey) {
        mutableIntStateOf(OpticalMedium.entries.indexOf(challenge.defaultMedium2))
    }

    val medium1 = OpticalMedium.entries[medium1Idx]
    val medium2 = OpticalMedium.entries[medium2Idx]

    val surfaces = remember(challenge.id, medium1, medium2, surfaceAngle) {
        OptikEngine.buildSceneSurfaces(challenge, medium1, medium2, surfaceAngle.toDouble())
    }
    val trace = remember(sourceAngle, surfaces, medium1, challenge.id) {
        OptikEngine.trace(
            origin = OptikEngine.SOURCE_ORIGIN,
            initialDir = OptikEngine.directionFromAngleDeg(sourceAngle.toDouble()),
            surfaces = surfaces,
            initialRefractiveIndex = medium1.refractiveIndex,
            maxBounces = OptikEngine.DEFAULT_MAX_BOUNCES,
            targetCenter = challenge.targetCenter,
            targetRadius = challenge.targetRadius
        )
    }

    val bounce = trace.primaryBounce
    var prevLockState by remember(challengeKey) { mutableStateOf(false) }
    val lockedNow = trace.hitTarget || (bounce?.isTir == true)
    LaunchedEffect(lockedNow) {
        if (lockedNow && !prevLockState) {
            audioEngine.playOptikLock()
        }
        prevLockState = lockedNow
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
                    labId = StemLabId.OPTIK,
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
        StemFormulaSheet(StemLabId.OPTIK, isSpanish = isSpanish, onDismiss = { showFormulas = false })
    }

    val rayColor = MaterialTheme.colorScheme.tertiary
    val cyan = MaterialTheme.colorScheme.primary
    val emerald = MaterialTheme.colorScheme.secondary
    val coral = MaterialTheme.colorScheme.error
    val bgDeep = MaterialTheme.colorScheme.background
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
    val normalDash = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f) }
    val targetStroke = remember { Stroke(width = 4f) }
    val normalLineColor = remember(cyan) { cyan.copy(alpha = 0.72f) }
    val rayGlowColor = remember(rayColor) { rayColor.copy(alpha = 0.25f) }
    val origGlowColor = remember(rayColor) { rayColor.copy(alpha = 0.35f) }
    val hitHaloColor = remember(emerald) { emerald.copy(alpha = 0.2f) }
    val missHaloColor = remember(coral) { coral.copy(alpha = 0.2f) }
    val boundaryTintColor = remember(cyan, medium2.refractiveIndex) {
        cyan.copy(alpha = 0.08f + (medium2.refractiveIndex.toFloat() - 1f) * 0.06f)
    }
    val bgBrush = remember(bgDeep, cyan) {
        Brush.radialGradient(colors = listOf(cyan.copy(alpha = 0.08f), bgDeep))
    }
    val readoutSp = (12f * readoutScale.multiplier).sp

    fun commitExamStep(confidence: Double) {
        val nowMs = System.currentTimeMillis()
        val elapsed = (nowMs - qStartMs).coerceAtLeast(100L)
        solveTimes.add(elapsed)
        hasSubmittedOnce = true
        awaitingConfidence = false
        onCalibrationRecorded(
            CalibrationRecord(
                id = "optik_${nowMs}_$examIdx",
                moduleId = StemLabId.OPTIK.registryId,
                conceptTag = challenge.id,
                confidence = confidence,
                correct = trace.hitTarget,
                timestampMs = nowMs
            )
        )
        if (trace.hitTarget) {
            examCorrect += 1
            examStreak += 1
            if (examStreak > examBestStreak) examBestStreak = examStreak
            audioEngine.playStemExactMatch()
        } else {
            examStreak = 0
            missedHints.add("${if (isSpanish) challenge.titleEs else challenge.titleEn}: ${OptikEngine.snellDerivation(bounce, isSpanish)}")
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
                    labId = StemLabId.OPTIK,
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
                    IconButton(onClick = onBack, modifier = Modifier.testTag("optik_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = if (isSpanish) "Volver" else "Back",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                        Text(
                            text = "OPTIK-0 · ${if (isSpanish) "Óptica Geométrica" else "Geometric Optics"}",
                            style = MaterialTheme.typography.titleMedium,
                            color = rayColor,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isSpanish) challenge.promptEs else challenge.promptEn,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = {
                            sourceAngle = challenge.defaultSourceAngleDeg.toFloat()
                            surfaceAngle = challenge.defaultSurfaceAngleDeg.toFloat()
                            medium1Idx = OpticalMedium.entries.indexOf(challenge.defaultMedium1)
                            medium2Idx = OpticalMedium.entries.indexOf(challenge.defaultMedium2)
                        },
                        modifier = Modifier.testTag("optik_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = if (isSpanish) "Reiniciar" else "Reset",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                StemLabModeBar(
                    labId = StemLabId.OPTIK,
                    mode = mode,
                    accent = rayColor,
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
                        labCode = StemLabId.OPTIK.code,
                        correctCount = examCorrect,
                        totalCount = examQueue.size,
                        avgSolveMs = avgMs,
                        missedHints = missedHints,
                        accent = rayColor,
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
                            OptikEngine.challenges.forEachIndexed { idx, item ->
                                FilterChip(
                                    selected = idx == challengeIdx,
                                    onClick = { challengeIdx = idx },
                                    label = { Text(if (isSpanish) item.titleEs else item.titleEn) },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("optik_challenge_$idx"),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = rayColor.copy(alpha = 0.2f),
                                        selectedLabelColor = rayColor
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
                        border = BorderStroke(1.dp, (if (trace.hitTarget) emerald else rayColor).copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.2f)
                                .testTag("optik_canvas")
                        ) {
                            val sx = size.width / OptikEngine.WORLD_WIDTH.toFloat()
                            val sy = size.height / OptikEngine.WORLD_HEIGHT.toFloat()

                            drawRect(brush = bgBrush)

                            if (challenge.isBoundaryMode) {
                                val primary = surfaces.first()
                                drawRect(
                                    color = boundaryTintColor,
                                    topLeft = Offset(0f, primary.a.y.toFloat() * sy),
                                    size = Size(size.width, size.height)
                                )
                            }

                            for (g in 1..9) {
                                drawLine(gridColor, Offset(g * sx, 0f), Offset(g * sx, size.height), strokeWidth = 1f)
                                drawLine(gridColor, Offset(0f, g * sy), Offset(size.width, g * sy), strokeWidth = 1f)
                            }

                            val mainSurf = surfaces.first()
                            val aPt = Offset(mainSurf.a.x.toFloat() * sx, mainSurf.a.y.toFloat() * sy)
                            val bPt = Offset(mainSurf.b.x.toFloat() * sx, mainSurf.b.y.toFloat() * sy)
                            drawLine(
                                color = if (mainSurf.kind == SurfaceKind.MIRROR) Color.White else cyan,
                                start = aPt,
                                end = bPt,
                                strokeWidth = if (mainSurf.kind == SurfaceKind.MIRROR) 7f else 4f,
                                cap = StrokeCap.Round
                            )

                            trace.bounces.forEach { ev ->
                                val px = ev.point.x.toFloat() * sx
                                val py = ev.point.y.toFloat() * sy
                                val nx = ev.normal.x.toFloat() * 1.9f * sx
                                val ny = ev.normal.y.toFloat() * 1.9f * sy
                                drawLine(
                                    color = normalLineColor,
                                    start = Offset(px - nx, py - ny),
                                    end = Offset(px + nx, py + ny),
                                    strokeWidth = 2.5f,
                                    pathEffect = normalDash
                                )
                            }

                            val tc = challenge.targetCenter
                            val tCenter = Offset(tc.x.toFloat() * sx, tc.y.toFloat() * sy)
                            val tRad = challenge.targetRadius.toFloat() * minOf(sx, sy)
                            val targetColor = if (trace.hitTarget) emerald else coral
                            drawCircle(color = if (trace.hitTarget) hitHaloColor else missHaloColor, radius = tRad * 1.35f, center = tCenter)
                            drawCircle(color = targetColor, radius = tRad, center = tCenter, style = targetStroke)
                            drawCircle(color = targetColor, radius = 6f, center = tCenter)

                            trace.segments.forEach { seg ->
                                val p0 = Offset(seg.start.x.toFloat() * sx, seg.start.y.toFloat() * sy)
                                val p1 = Offset(seg.end.x.toFloat() * sx, seg.end.y.toFloat() * sy)
                                drawLine(
                                    color = rayGlowColor,
                                    start = p0,
                                    end = p1,
                                    strokeWidth = 14f,
                                    cap = StrokeCap.Round
                                )
                                drawLine(
                                    color = rayColor,
                                    start = p0,
                                    end = p1,
                                    strokeWidth = 4f,
                                    cap = StrokeCap.Round
                                )
                            }

                            val orig = Offset(OptikEngine.SOURCE_ORIGIN.x.toFloat() * sx, OptikEngine.SOURCE_ORIGIN.y.toFloat() * sy)
                            drawCircle(color = origGlowColor, radius = 16f, center = orig)
                            drawCircle(color = Color.White, radius = 7f, center = orig)
                        }
                    }
                }

                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricPill(
                            label = "θi",
                            value = bounce?.let { "${"%.1f".format(it.thetaIDeg)}°" } ?: "—",
                            accent = rayColor,
                            modifier = Modifier.weight(1f)
                        )
                        MetricPill(
                            label = when {
                                bounce?.kind == SurfaceKind.MIRROR -> "θr"
                                bounce?.isTir == true -> "TIR θr"
                                else -> "θt"
                            },
                            value = when {
                                bounce == null -> "—"
                                bounce.kind == SurfaceKind.MIRROR || bounce.isTir -> "${"%.1f".format(bounce.thetaRDeg)}°"
                                else -> bounce.thetaTDeg?.let { "${"%.1f".format(it)}°" } ?: "—"
                            },
                            accent = if (bounce?.isTir == true) coral else emerald,
                            modifier = Modifier.weight(1f)
                        )
                        MetricPill(
                            label = "θc",
                            value = bounce?.criticalAngleDeg?.let { "${"%.1f".format(it)}°" } ?: "N/A",
                            accent = cyan,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item {
                    val statusColor = if (trace.hitTarget) emerald else coral
                    LabSurfaceCard(borderColor = statusColor.copy(alpha = 0.5f)) {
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
                                    imageVector = if (trace.hitTarget) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = statusColor
                                )
                                Text(
                                    text = if (mode == StemMode.EXAM && activeMutator == ChaosMutator.NO_HINTS && !hasSubmittedOnce) {
                                        if (isSpanish) "Modo sin pistas activo" else "No-hints mutator active"
                                    } else if (trace.hitTarget) {
                                        if (isSpanish) "¡Receptor alcanzado! (${trace.bounces.size} rebote(s))" else "Target hit! (${trace.bounces.size} bounce(s))"
                                    } else {
                                        if (isSpanish) "Fuera del receptor · Derivación:" else "Missed receiver · Derivation:"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (mode == StemMode.EXAM && activeMutator == ChaosMutator.NO_HINTS && !hasSubmittedOnce) MaterialTheme.colorScheme.tertiary else statusColor,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (mode == StemMode.EXAM) MutatorBadge(activeMutator, isSpanish)
                        }
                        if (mode == StemMode.EXAM && activeMutator == ChaosMutator.DISTRACTOR_NOISE) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (isSpanish) "Ruido (ignorar): λ=${520 + (examIdx * 35)}nm" else "Noise (ignore): λ=${520 + (examIdx * 35)}nm",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        if (!(mode == StemMode.EXAM && activeMutator == ChaosMutator.NO_HINTS && !hasSubmittedOnce)) {
                            Text(
                                text = OptikEngine.snellDerivation(bounce, isSpanish),
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = readoutSp),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        if (mode == StemMode.EXAM) {
                            Spacer(modifier = Modifier.height(10.dp))
                            if (!awaitingConfidence) {
                                Button(
                                    onClick = { awaitingConfidence = true },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("optik_exam_submit")
                                ) {
                                    Text(if (isSpanish) "Registrar y continuar" else "Lock & Next")
                                }
                            } else {
                                ConfidenceSlider(
                                    accent = rayColor,
                                    isSpanish = isSpanish,
                                    onConfirm = { conf -> commitExamStep(conf) },
                                    onCancel = { awaitingConfidence = false },
                                    tagPrefix = "optik_conf"
                                )
                            }
                        }
                    }
                }

                item {
                    LabSurfaceCard {
                        Text(
                            text = if (isSpanish) "Ángulo de haz: ${sourceAngle.roundToInt()}°" else "Beam angle: ${sourceAngle.roundToInt()}°",
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = readoutSp),
                            color = rayColor
                        )
                        Slider(
                            value = sourceAngle,
                            onValueChange = { sourceAngle = it },
                            valueRange = 12f..82f,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("optik_beam_slider"),
                            colors = SliderDefaults.colors(thumbColor = rayColor, activeTrackColor = rayColor)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (isSpanish) "Inclinación superficie: ${surfaceAngle.roundToInt()}°" else "Surface tilt: ${surfaceAngle.roundToInt()}°",
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = readoutSp),
                            color = cyan
                        )
                        Slider(
                            value = surfaceAngle,
                            onValueChange = { surfaceAngle = it },
                            valueRange = -25f..25f,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("optik_surface_slider"),
                            colors = SliderDefaults.colors(thumbColor = cyan, activeTrackColor = cyan)
                        )
                        if (challenge.isBoundaryMode && mode == StemMode.SANDBOX) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = if (isSpanish) "Medio 1 (n₁ = ${medium1.refractiveIndex})" else "Medium 1 (n₁ = ${medium1.refractiveIndex})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OpticalMedium.entries.forEachIndexed { idx, m ->
                                    FilterChip(
                                        selected = idx == medium1Idx,
                                        onClick = { medium1Idx = idx },
                                        label = { Text("${m.label(isSpanish)} (${m.refractiveIndex})") },
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("optik_m1_$idx")
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (isSpanish) "Medio 2 (n₂ = ${medium2.refractiveIndex})" else "Medium 2 (n₂ = ${medium2.refractiveIndex})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OpticalMedium.entries.forEachIndexed { idx, m ->
                                    FilterChip(
                                        selected = idx == medium2Idx,
                                        onClick = { medium2Idx = idx },
                                        label = { Text("${m.label(isSpanish)} (${m.refractiveIndex})") },
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("optik_m2_$idx")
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

package com.example.labs.gametheory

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
import androidx.compose.material.icons.rounded.Refresh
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
import com.example.ui.theme.LabViolet
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * GAME-THEORY: Interactive 2x2 Normal-Form Game Solver (PSNE cyan halo, Pareto emerald ring,
 * dominance strikethrough), Iterated Dilemma Arena (10-20 rounds sparkline + optional noise),
 * and ConfidenceSlider Exam mode.
 */
@Composable
fun GameTheoryLabScreen(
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

    val cyan = MaterialTheme.colorScheme.primary
    val emerald = MaterialTheme.colorScheme.secondary
    val amber = MaterialTheme.colorScheme.tertiary
    val errorColor = MaterialTheme.colorScheme.error

    var mode by remember(startInExamMode) {
        mutableStateOf(if (startInExamMode) StemMode.EXAM else StemMode.SANDBOX)
    }
    var showFormulas by remember { mutableStateOf(false) }
    var hasSubmittedOnce by remember(startInExamMode) { mutableStateOf(false) }

    // Sandbox matrix state
    var selectedMatrix by remember { mutableStateOf(GameTheoryEngine.PRISONERS_DILEMMA) }
    val sandboxSolution = remember(selectedMatrix) { GameTheoryEngine.solve(selectedMatrix) }

    // Iterated Dilemma Arena state
    var playerStrat by remember { mutableStateOf(IteratedStrategy.TIT_FOR_TAT) }
    var oppStrat by remember { mutableStateOf(IteratedStrategy.ALWAYS_DEFECT) }
    var roundCount by remember { mutableIntStateOf(14) }
    var noiseEnabled by remember { mutableStateOf(activeMutator.isActive) }
    var matchSeed by remember { mutableLongStateOf(42L) }
    val matchResult = remember(playerStrat, oppStrat, roundCount, noiseEnabled, matchSeed) {
        GameTheoryEngine.simulateIteratedMatch(
            playerStrategy = playerStrat,
            opponentStrategy = oppStrat,
            rounds = roundCount,
            noiseRate = if (noiseEnabled) 0.08 else 0.0,
            seed = matchSeed
        )
    }

    // Exam state
    var examRunKey by remember { mutableIntStateOf(0) }
    val examSet = remember(examRunKey) {
        GameTheoryEngine.generateExamSet(StemProgressEngine.EXAM_QUESTION_COUNT, seed = System.currentTimeMillis() + examRunKey * 53L)
    }
    val baseTimerSec = remember(activeMutator) { MutatorEngine.adjustedTimerSec(120, activeMutator) }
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
                    labId = StemLabId.GAME_THEORY,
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
                moduleId = StemLabId.GAME_THEORY.registryId,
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
            val hint = "${problem.matrix.name(isSpanish)}: ${problem.derivation(isSpanish)}"
            missedHints.add(hint)
            lastDerivation = problem.derivation(isSpanish)
        }

        if (examIdx + 1 >= examSet.size) {
            examFinished = true
            val avgMs = if (solveTimes.isNotEmpty()) solveTimes.average().toLong() else 0L
            onExamCompleted(
                StemExamSessionRecord(
                    labId = StemLabId.GAME_THEORY,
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
                    IconButton(onClick = onBack, modifier = Modifier.testTag("gt_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = if (isSpanish) "Volver" else "Back",
                            tint = LabViolet
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "GAME-THEORY",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = LabViolet
                        )
                        Text(
                            text = if (isSpanish) "Equilibrios de Nash 2×2 y Dilema Iterado" else "2×2 Nash Equilibria & Iterated Dilemma",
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
                    labId = StemLabId.GAME_THEORY,
                    mode = mode,
                    accent = LabViolet,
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

            if (mode == StemMode.SANDBOX) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GameTheoryEngine.PRESETS.forEach { preset ->
                            FilterChip(
                                selected = selectedMatrix.id == preset.id,
                                onClick = { selectedMatrix = preset },
                                label = { Text(preset.name(isSpanish)) },
                                modifier = Modifier.heightIn(min = 48.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = LabViolet.copy(alpha = 0.24f),
                                    selectedLabelColor = LabViolet
                                )
                            )
                        }
                        OutlinedButton(
                            onClick = { selectedMatrix = GameTheoryEngine.generateAsymmetricMatrix(System.currentTimeMillis()) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(if (isSpanish) "Aleatoria" else "Random")
                        }
                    }
                }

                item {
                    PayoffMatrixCard(
                        matrix = selectedMatrix,
                        solution = sandboxSolution,
                        showHighlights = true,
                        cyan = cyan,
                        emerald = emerald,
                        errorColor = errorColor,
                        isSpanish = isSpanish
                    )
                }

                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricPill(
                            label = "PSNE",
                            value = sandboxSolution.pureNashEquilibria.size.toString(),
                            accent = cyan,
                            modifier = Modifier.weight(1f)
                        )
                        MetricPill(
                            label = "MSNE (p*,q*)",
                            value = sandboxSolution.mixedNash?.let {
                                "${GameTheoryEngine.fmt(it.pRow1)}, ${GameTheoryEngine.fmt(it.qCol1)}"
                            } ?: "—",
                            accent = LabViolet,
                            modifier = Modifier.weight(1.3f)
                        )
                        MetricPill(
                            label = "PARETO",
                            value = sandboxSolution.paretoOptimalCells.size.toString(),
                            accent = emerald,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item {
                    IteratedArenaCard(
                        playerStrat = playerStrat,
                        oppStrat = oppStrat,
                        roundCount = roundCount,
                        noiseEnabled = noiseEnabled,
                        matchResult = matchResult,
                        cyan = cyan,
                        amber = amber,
                        accent = LabViolet,
                        isSpanish = isSpanish,
                        onPlayerStrat = { playerStrat = it },
                        onOppStrat = { oppStrat = it },
                        onRoundsChange = { roundCount = it },
                        onNoiseToggle = {
                            noiseEnabled = it
                            matchSeed = System.currentTimeMillis()
                        },
                        onReroll = { matchSeed = System.currentTimeMillis() }
                    )
                }
            } else {
                if (examFinished) {
                    item {
                        val avgMs = if (solveTimes.isNotEmpty()) solveTimes.average().toLong() else 0L
                        StemExamSummaryCard(
                            labCode = StemLabId.GAME_THEORY.code,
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
                    item {
                        PayoffMatrixCard(
                            matrix = currentProblem.matrix,
                            solution = currentProblem.solution,
                            showHighlights = false,
                            cyan = cyan,
                            emerald = emerald,
                            errorColor = errorColor,
                            isSpanish = isSpanish
                        )
                    }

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
                        LabSurfaceCard(borderColor = amber.copy(alpha = 0.45f)) {
                            Text(
                                text = "#${examIdx + 1}/${examSet.size} · ${currentProblem.matrix.name(isSpanish)}",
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
                                options.forEachIndexed { optIdx, label ->
                                    val selected = pendingOptionIdx == optIdx
                                    Button(
                                        onClick = { pendingOptionIdx = optIdx },
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("gt_option_$optIdx"),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (selected) LabViolet else MaterialTheme.colorScheme.surfaceVariant,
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
                                    accent = LabViolet,
                                    isSpanish = isSpanish,
                                    onConfirm = { conf -> submitExamOption(pendingOptionIdx!!, conf) },
                                    onCancel = { pendingOptionIdx = null },
                                    tagPrefix = "gt_conf"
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
            labId = StemLabId.GAME_THEORY,
            isSpanish = isSpanish,
            onDismiss = { showFormulas = false }
        )
    }
}

@Composable
private fun PayoffMatrixCard(
    matrix: GameMatrix,
    solution: GameSolution,
    showHighlights: Boolean,
    cyan: Color,
    emerald: Color,
    errorColor: Color,
    isSpanish: Boolean
) {
    val cellBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    val cellCorner = remember { CornerRadius(18f, 18f) }
    val neStroke = remember { Stroke(width = 6f) }
    val paretoStroke = remember { Stroke(width = 3.5f) }

    LabSurfaceCard(borderColor = LabViolet.copy(alpha = 0.45f)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = matrix.name(isSpanish),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "(A, B) · ${matrix.colLabels.first} / ${matrix.colLabels.second}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(10.dp))

        Box(modifier = Modifier.fillMaxWidth().height(168.dp)) {
            // Canvas layer: zero onDraw allocations for NE cyan halo, Pareto emerald ring & dominance strikethrough
            Canvas(modifier = Modifier.fillMaxSize().testTag("gt_payoff_canvas")) {
                val padX = size.width * 0.02f
                val gap = 14f
                val cw = (size.width - padX * 2f - gap) / 2f
                val ch = (size.height - gap) / 2f

                for (r in 0..1) {
                    for (c in 0..1) {
                        val x = padX + c * (cw + gap)
                        val y = r * (ch + gap)
                        val coord = CellCoord(r, c)
                        val isNe = showHighlights && coord in solution.pureNashEquilibria
                        val isPareto = showHighlights && coord in solution.paretoOptimalCells
                        val eliminated = showHighlights && (r in solution.dominance.eliminatedRows || c in solution.dominance.eliminatedCols)

                        drawRoundRect(
                            color = if (isNe) cyan.copy(alpha = 0.14f) else cellBg,
                            topLeft = Offset(x, y),
                            size = Size(cw, ch),
                            cornerRadius = cellCorner
                        )
                        if (isNe) {
                            drawRoundRect(
                                color = cyan,
                                topLeft = Offset(x + 2f, y + 2f),
                                size = Size(cw - 4f, ch - 4f),
                                cornerRadius = cellCorner,
                                style = neStroke
                            )
                        }
                        if (isPareto) {
                            drawRoundRect(
                                color = emerald,
                                topLeft = Offset(x + 10f, y + 10f),
                                size = Size(cw - 20f, ch - 20f),
                                cornerRadius = cellCorner,
                                style = paretoStroke
                            )
                        }
                        if (eliminated) {
                            drawLine(
                                color = errorColor.copy(alpha = 0.65f),
                                start = Offset(x + 12f, y + ch / 2f),
                                end = Offset(x + cw - 12f, y + ch / 2f),
                                strokeWidth = 4f,
                                cap = StrokeCap.Round
                            )
                        }
                    }
                }
            }

            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (r in 0..1) {
                    Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (c in 0..1) {
                            val rLabel = if (r == 0) matrix.rowLabels.first else matrix.rowLabels.second
                            val cLabel = if (c == 0) matrix.colLabels.first else matrix.colLabels.second
                            Box(modifier = Modifier.weight(1f).fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "$rLabel, $cLabel",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "(${GameTheoryEngine.fmt(matrix.rowPayoff(r, c))}, ${GameTheoryEngine.fmt(matrix.colPayoff(r, c))})",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showHighlights) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (isSpanish) {
                    "Halo cian = PSNE  ·  Borde esmeralda = Pareto óptimo  ·  Tachado = eliminada por IESDS"
                } else {
                    "Cyan halo = PSNE  ·  Emerald ring = Pareto optimal  ·  Strike = IESDS eliminated"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun IteratedArenaCard(
    playerStrat: IteratedStrategy,
    oppStrat: IteratedStrategy,
    roundCount: Int,
    noiseEnabled: Boolean,
    matchResult: IteratedMatchResult,
    cyan: Color,
    amber: Color,
    accent: Color,
    isSpanish: Boolean,
    onPlayerStrat: (IteratedStrategy) -> Unit,
    onOppStrat: (IteratedStrategy) -> Unit,
    onRoundsChange: (Int) -> Unit,
    onNoiseToggle: (Boolean) -> Unit,
    onReroll: () -> Unit
) {
    val pPath = remember { Path() }
    val oPath = remember { Path() }
    val lineStroke = remember { Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round) }
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)

    LabSurfaceCard(borderColor = accent.copy(alpha = 0.40f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isSpanish) "ARENA ITERADA (${roundCount} RONDAS)" else "ITERATED ARENA ($roundCount ROUNDS)",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                color = accent
            )
            Text(
                text = "P1 ${matchResult.playerTotal} : ${matchResult.opponentTotal} P2",
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                color = cyan
            )
        }
        Spacer(modifier = Modifier.height(8.dp))

        // Zero-allocation cumulative score trajectory sparkline
        Canvas(modifier = Modifier.fillMaxWidth().height(92.dp).testTag("gt_sparkline")) {
            val rounds = matchResult.rounds
            if (rounds.isEmpty()) return@Canvas
            val maxScore = max(1, max(matchResult.playerTotal, matchResult.opponentTotal)).toFloat()
            val pad = 8f
            val w = size.width - pad * 2f
            val h = size.height - pad * 2f

            drawLine(gridColor, Offset(pad, pad + h), Offset(pad + w, pad + h), strokeWidth = 1.5f)
            drawLine(gridColor, Offset(pad, pad + h / 2f), Offset(pad + w, pad + h / 2f), strokeWidth = 1.5f)

            pPath.reset()
            oPath.reset()
            rounds.forEachIndexed { idx, r ->
                val x = pad + (idx.toFloat() / max(1, rounds.size - 1)) * w
                val yp = pad + h - (r.playerCumulative.toFloat() / maxScore) * h
                val yo = pad + h - (r.opponentCumulative.toFloat() / maxScore) * h
                if (idx == 0) {
                    pPath.moveTo(x, yp)
                    oPath.moveTo(x, yo)
                } else {
                    pPath.lineTo(x, yp)
                    oPath.lineTo(x, yo)
                }
            }
            drawPath(pPath, cyan, style = lineStroke)
            drawPath(oPath, amber, style = lineStroke)
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (isSpanish) "Tu estrategia (P1, cian)" else "Player strategy (P1, cyan)",
            style = MaterialTheme.typography.labelSmall,
            color = cyan
        )
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            IteratedStrategy.entries.forEach { st ->
                FilterChip(
                    selected = playerStrat == st,
                    onClick = { onPlayerStrat(st) },
                    label = { Text(st.label(isSpanish)) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (isSpanish) "Oponente (P2, ámbar)" else "Opponent (P2, amber)",
            style = MaterialTheme.typography.labelSmall,
            color = amber
        )
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            IteratedStrategy.entries.forEach { st ->
                FilterChip(
                    selected = oppStrat == st,
                    onClick = { onOppStrat(st) },
                    label = { Text(st.label(isSpanish)) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (isSpanish) "Rondas: $roundCount" else "Rounds: $roundCount",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.onBackground
            )
            Slider(
                value = roundCount.toFloat(),
                onValueChange = { onRoundsChange(it.roundToInt()) },
                valueRange = 10f..20f,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (isSpanish) "Ruido de mano temblorosa (8%)" else "Trembling-hand noise (8%)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Switch(checked = noiseEnabled, onCheckedChange = onNoiseToggle)
                if (noiseEnabled) {
                    IconButton(onClick = onReroll) {
                        Icon(Icons.Rounded.Refresh, contentDescription = if (isSpanish) "Resimular" else "Reroll", tint = amber)
                    }
                }
            }
        }
    }
}

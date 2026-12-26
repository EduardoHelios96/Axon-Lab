package com.example.labs.graph

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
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
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private enum class GraphAlgoTab { DIJKSTRA, KAHN, MAX_FLOW }

/**
 * GRAPH-LAB: Exact Graph Algorithms & Network Flow lab (Dark/OLED Neuro-Lab).
 * Zero onDraw allocations; >=48dp touch targets; isolated from Global AXON EMA%.
 */
@Composable
fun GraphLabScreen(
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
    var sandboxSeed by remember { mutableLongStateOf(replaySeed ?: 2026L) }
    var algoTab by remember { mutableStateOf(GraphAlgoTab.DIJKSTRA) }
    var forceCycle by remember { mutableStateOf(false) }
    var traceStep by remember { mutableIntStateOf(0) }

    val sandboxGraph = remember(sandboxSeed, forceCycle) {
        GraphEngine.generateSeededGraph(sandboxSeed, directed = true, forceCycle = forceCycle)
    }
    val dijkstraRes = remember(sandboxGraph) { GraphEngine.dijkstra(sandboxGraph) }
    val kahnRes = remember(sandboxGraph) { GraphEngine.topologicalSortKahn(sandboxGraph) }
    val maxFlowRes = remember(sandboxGraph) { GraphEngine.edmondsKarp(sandboxGraph) }

    // --- Exam state ---
    val totalQuestions = StemProgressEngine.EXAM_QUESTION_COUNT
    val baseTimerSec = remember(activeMutator) { MutatorEngine.adjustedTimerSec(45, activeMutator) }
    var examIndex by remember { mutableIntStateOf(0) }
    var examCorrect by remember { mutableIntStateOf(0) }
    var examStreak by remember { mutableIntStateOf(0) }
    var examBestStreak by remember { mutableIntStateOf(0) }
    var examFinished by remember { mutableStateOf(false) }
    var questionSeed by remember { mutableLongStateOf(replaySeed ?: System.currentTimeMillis()) }
    var questionStartMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var solveTimesMs by remember { mutableStateOf(emptyList<Long>()) }
    var missedHints by remember { mutableStateOf(emptyList<String>()) }
    var pendingOption by remember { mutableStateOf<Int?>(null) }
    var submittedCorrect by remember { mutableStateOf<Boolean?>(null) }
    var remainingSec by remember { mutableIntStateOf(baseTimerSec) }

    val question = remember(questionSeed, activeMutator) {
        GraphEngine.generateExamQuestion(
            seed = questionSeed,
            reverseConstraint = activeMutator == ChaosMutator.REVERSE_CONSTRAINT
        )
    }

    LaunchedEffect(mode, examIndex, examFinished, submittedCorrect) {
        if (mode == StemMode.EXAM && !examFinished && submittedCorrect == null) {
            remainingSec = baseTimerSec
            while (remainingSec > 0) {
                delay(1000L)
                remainingSec--
                if (remainingSec in 1..5) audioEngine.playExamTick()
            }
            if (submittedCorrect == null) {
                submittedCorrect = false
                examStreak = 0
                missedHints = missedHints + question.derivation(isSpanish)
                solveTimesMs = solveTimesMs + (System.currentTimeMillis() - questionStartMs).coerceAtLeast(100L)
                audioEngine.playMiss()
            }
        }
    }

    fun startFreshExam(seedOverride: Long? = null) {
        examIndex = 0
        examCorrect = 0
        examStreak = 0
        examBestStreak = 0
        examFinished = false
        solveTimesMs = emptyList()
        missedHints = emptyList()
        pendingOption = null
        submittedCorrect = null
        questionSeed = seedOverride ?: System.currentTimeMillis()
        questionStartMs = System.currentTimeMillis()
        remainingSec = baseTimerSec
    }

    val readoutSp = (14f * readoutScale.multiplier).sp

    if (showFormulas) {
        StemFormulaSheet(
            labId = StemLabId.GRAPH,
            isSpanish = isSpanish,
            onDismiss = { showFormulas = false }
        )
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("graph_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = if (isSpanish) "Volver" else "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "GRAPH-LAB",
                        style = MaterialTheme.typography.titleLarge,
                        color = cyan,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isSpanish) "Dijkstra, Kahn DAG y Flujo Máx / Corte Mín" else "Dijkstra, Kahn DAG & Max-Flow / Min-Cut",
                        style = MaterialTheme.typography.labelSmall,
                        color = slate
                    )
                }
                if (activeMutator != ChaosMutator.NONE) {
                    MutatorBadge(mutator = activeMutator, isSpanish = isSpanish)
                }
            }

            if (replaySeed != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = amber.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, amber.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = if (isSpanish) "Repetición de semilla #$replaySeed" else "Replaying Seed #$replaySeed",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = amber,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            StemLabModeBar(
                labId = StemLabId.GRAPH,
                mode = mode,
                accent = cyan,
                isSpanish = isSpanish,
                examRemainingSec = if (mode == StemMode.EXAM && !examFinished) remainingSec else null,
                examProgressText = if (mode == StemMode.EXAM && !examFinished) "${examIndex + 1}/$totalQuestions" else null,
                onModeChange = { next ->
                    mode = next
                    if (next == StemMode.EXAM) startFreshExam(replaySeed)
                },
                onOpenFormulaSheet = {
                    val locked = hideFormulasUntilSubmit && mode == StemMode.EXAM && submittedCorrect == null
                    if (!locked) showFormulas = true
                }
            )

            if (mode == StemMode.SANDBOX) {
                LabSurfaceCard(borderColor = cyan.copy(alpha = 0.4f)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GraphAlgoTab.entries.forEach { tab ->
                                FilterChip(
                                    selected = algoTab == tab,
                                    onClick = {
                                        algoTab = tab
                                        traceStep = 0
                                    },
                                    label = {
                                        Text(
                                            when (tab) {
                                                GraphAlgoTab.DIJKSTRA -> "Dijkstra"
                                                GraphAlgoTab.KAHN -> "Kahn DAG"
                                                GraphAlgoTab.MAX_FLOW -> "Max-Flow"
                                            }
                                        )
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = cyan.copy(alpha = 0.22f),
                                        selectedLabelColor = cyan
                                    )
                                )
                            }
                        }

                        val activeEdges = remember(algoTab, dijkstraRes, maxFlowRes) {
                            when (algoTab) {
                                GraphAlgoTab.DIJKSTRA -> {
                                    val p = (dijkstraRes as? DijkstraResult.Success)?.path.orEmpty()
                                    p.zipWithNext().toSet()
                                }
                                GraphAlgoTab.MAX_FLOW -> maxFlowRes.cutEdges.map { it.u to it.v }.toSet()
                                GraphAlgoTab.KAHN -> emptySet()
                            }
                        }

                        GraphCanvas(
                            graph = sandboxGraph,
                            activeEdges = activeEdges,
                            cutEdges = if (algoTab == GraphAlgoTab.MAX_FLOW) maxFlowRes.cutEdges.map { it.u to it.v }.toSet() else emptySet(),
                            minCutS = if (algoTab == GraphAlgoTab.MAX_FLOW) maxFlowRes.minCutS else emptySet(),
                            cyan = cyan,
                            emerald = emerald,
                            coral = coral,
                            slate = slate
                        )

                        when (algoTab) {
                            GraphAlgoTab.DIJKSTRA -> {
                                val res = dijkstraRes
                                if (res is DijkstraResult.Success) {
                                    val pathStr = res.path.joinToString("→") { sandboxGraph.nodes[it].label }
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        MetricPill(
                                            label = "S→T",
                                            value = "${res.distances[sandboxGraph.sink]}",
                                            accent = cyan,
                                            modifier = Modifier.weight(1f)
                                        )
                                        MetricPill(
                                            label = if (isSpanish) "PASO" else "STEP",
                                            value = "${traceStep.coerceAtMost(res.trace.lastIndex.coerceAtLeast(0)) + 1}/${res.trace.size.coerceAtLeast(1)}",
                                            accent = emerald,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Text(
                                        text = "${if (isSpanish) "Ruta" else "Path"}: $pathStr",
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = readoutSp),
                                        color = cyan
                                    )
                                } else {
                                    Text(
                                        text = if (isSpanish) "Peso negativo rechazado por Dijkstra." else "Negative weight rejected by Dijkstra.",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = coral
                                    )
                                }
                            }
                            GraphAlgoTab.KAHN -> {
                                when (val res = kahnRes) {
                                    is KahnResult.Success -> Text(
                                        text = "${if (isSpanish) "DAG válido" else "Valid DAG"}: ${res.order.joinToString("→") { sandboxGraph.nodes[it].label }}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = readoutSp),
                                        color = emerald
                                    )
                                    is KahnResult.CycleDetected -> Text(
                                        text = if (isSpanish) {
                                            "Ciclo detectado (${res.processed.size}/${sandboxGraph.nodes.size} procesados)"
                                        } else {
                                            "Cycle detected (${res.processed.size}/${sandboxGraph.nodes.size} processed)"
                                        },
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = coral
                                    )
                                }
                            }
                            GraphAlgoTab.MAX_FLOW -> {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    MetricPill(
                                        label = "MAX-FLOW",
                                        value = "${maxFlowRes.maxFlow}",
                                        accent = cyan,
                                        modifier = Modifier.weight(1f)
                                    )
                                    MetricPill(
                                        label = "MIN-CUT",
                                        value = "${maxFlowRes.minCutCapacity}",
                                        accent = coral,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Text(
                                    text = "S={${maxFlowRes.minCutS.sorted().joinToString(",") { sandboxGraph.nodes[it].label }}}  |  " +
                                        "T={${maxFlowRes.minCutT.sorted().joinToString(",") { sandboxGraph.nodes[it].label }}}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = coral
                                )
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    audioEngine.playTick()
                                    sandboxSeed += 17L
                                    traceStep = 0
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text(if (isSpanish) "Nuevo grafo" else "New graph")
                            }
                            OutlinedButton(
                                onClick = {
                                    audioEngine.playTick()
                                    forceCycle = !forceCycle
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text(
                                    if (forceCycle) {
                                        if (isSpanish) "Quitar ciclo" else "Remove cycle"
                                    } else {
                                        if (isSpanish) "Forzar ciclo" else "Force cycle"
                                    }
                                )
                            }
                        }
                        if (algoTab == GraphAlgoTab.DIJKSTRA && dijkstraRes is DijkstraResult.Success && dijkstraRes.trace.isNotEmpty()) {
                            OutlinedButton(
                                onClick = {
                                    audioEngine.playTick()
                                    traceStep = (traceStep + 1) % dijkstraRes.trace.size
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text(if (isSpanish) "Avanzar traza de relajación" else "Step relaxation trace")
                            }
                        }
                    }
                }
            } else if (examFinished) {
                val avgMs = if (solveTimesMs.isNotEmpty()) solveTimesMs.average().toLong() else 0L
                StemExamSummaryCard(
                    labCode = StemLabId.GRAPH.code,
                    correctCount = examCorrect,
                    totalCount = totalQuestions,
                    avgSolveMs = avgMs,
                    missedHints = missedHints,
                    accent = cyan,
                    isSpanish = isSpanish,
                    onRetryExam = { startFreshExam(null) },
                    onBackToSandbox = { mode = StemMode.SANDBOX }
                )
            } else {
                LabSurfaceCard(borderColor = cyan.copy(alpha = 0.5f)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = question.prompt(isSpanish),
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = readoutSp),
                            color = MaterialTheme.colorScheme.onBackground,
                            fontWeight = FontWeight.Bold
                        )

                        GraphCanvas(
                            graph = question.graph,
                            activeEdges = emptySet(),
                            cutEdges = emptySet(),
                            minCutS = emptySet(),
                            cyan = cyan,
                            emerald = emerald,
                            coral = coral,
                            slate = slate
                        )

                        Text(
                            text = question.graph.edges.joinToString("  ·  ") { e ->
                                val u = question.graph.nodes[e.u].label
                                val v = question.graph.nodes[e.v].label
                                val metric = if (question.kind == GraphChallengeKind.MIN_CUT_CAPACITY) "c=${e.capacity}" else "w=${e.weight}"
                                "$u→$v($metric)"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = slate
                        )

                        question.options(isSpanish).forEachIndexed { idx, label ->
                            val isSelected = pendingOption == idx
                            val isRight = idx == question.correctOptionIndex
                            val border = when {
                                submittedCorrect != null && isRight -> emerald
                                submittedCorrect != null && isSelected && !isRight -> coral
                                isSelected -> cyan
                                else -> slate.copy(alpha = 0.45f)
                            }
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    if (submittedCorrect == null) {
                                        audioEngine.playTick()
                                        pendingOption = idx
                                    }
                                },
                                label = { Text(label, modifier = Modifier.padding(vertical = 4.dp)) },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("graph_opt_$idx"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = border.copy(alpha = 0.22f),
                                    selectedLabelColor = border
                                )
                            )
                        }

                        if (pendingOption != null && submittedCorrect == null) {
                            ConfidenceSlider(
                                accent = cyan,
                                isSpanish = isSpanish,
                                tagPrefix = "graph_conf",
                                onConfirm = { conf ->
                                    val ok = pendingOption == question.correctOptionIndex
                                    submittedCorrect = ok
                                    solveTimesMs = solveTimesMs + (System.currentTimeMillis() - questionStartMs).coerceAtLeast(100L)
                                    if (ok) {
                                        examCorrect++
                                        examStreak++
                                        examBestStreak = maxOf(examBestStreak, examStreak)
                                        audioEngine.playStemExactMatch()
                                    } else {
                                        examStreak = 0
                                        missedHints = missedHints + question.derivation(isSpanish)
                                        audioEngine.playMiss()
                                    }
                                    onCalibrationRecorded(
                                        CalibrationRecord(
                                            id = "graph_${question.seed}_$examIndex",
                                            moduleId = StemLabId.GRAPH.registryId,
                                            conceptTag = question.conceptTag,
                                            confidence = conf,
                                            correct = ok,
                                            timestampMs = System.currentTimeMillis(),
                                            replaySeed = question.seed
                                        )
                                    )
                                }
                            )
                        }

                        submittedCorrect?.let { ok ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = (if (ok) emerald else coral).copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, (if (ok) emerald else coral).copy(alpha = 0.5f))
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = if (ok) {
                                            if (isSpanish) "Correcto" else "Correct"
                                        } else {
                                            if (isSpanish) "Error · Derivación paso a paso" else "Miss · Step-by-step derivation"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (ok) emerald else coral,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (!ok || activeMutator != ChaosMutator.NO_HINTS) {
                                        Text(
                                            text = question.derivation(isSpanish),
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                            color = MaterialTheme.colorScheme.onBackground
                                        )
                                    }
                                }
                            }
                            Button(
                                onClick = {
                                    if (examIndex + 1 >= totalQuestions) {
                                        examFinished = true
                                        val avgMs = if (solveTimesMs.isNotEmpty()) solveTimesMs.average().toLong() else 0L
                                        onExamCompleted(
                                            StemExamSessionRecord(
                                                labId = StemLabId.GRAPH,
                                                timestampMs = System.currentTimeMillis(),
                                                totalQuestions = totalQuestions,
                                                correctAnswers = examCorrect,
                                                bestStreak = examBestStreak,
                                                avgSolveMs = avgMs
                                            )
                                        )
                                    } else {
                                        examIndex++
                                        pendingOption = null
                                        submittedCorrect = null
                                        questionSeed = System.currentTimeMillis() + examIndex * 43L
                                        questionStartMs = System.currentTimeMillis()
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("graph_next_btn")
                            ) {
                                Text(
                                    if (examIndex + 1 >= totalQuestions) {
                                        if (isSpanish) "Finalizar Examen" else "Finish Exam"
                                    } else {
                                        if (isSpanish) "Siguiente" else "Next"
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GraphCanvas(
    graph: GraphModel,
    activeEdges: Set<Pair<Int, Int>>,
    cutEdges: Set<Pair<Int, Int>>,
    minCutS: Set<Int>,
    cyan: Color,
    emerald: Color,
    coral: Color,
    slate: Color
) {
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f) }
    val arrowPath = remember { Path() }
    val nodeStroke = remember { Stroke(width = 3f) }

    Canvas(modifier = Modifier.fillMaxWidth().height(180.dp)) {
        val w = size.width
        val h = size.height

        for (e in graph.edges) {
            val u = graph.nodes[e.u]
            val v = graph.nodes[e.v]
            val start = Offset(u.x * w, u.y * h)
            val end = Offset(v.x * w, v.y * h)
            val key = e.u to e.v
            val isCut = key in cutEdges
            val isActive = key in activeEdges
            val edgeColor = when {
                isCut -> coral
                isActive -> cyan
                else -> slate.copy(alpha = 0.55f)
            }
            drawLine(
                color = edgeColor,
                start = start,
                end = end,
                strokeWidth = if (isActive || isCut) 5f else 2.5f,
                pathEffect = if (isCut) dashEffect else null
            )

            // Arrowhead near target node
            val angle = atan2((end.y - start.y).toDouble(), (end.x - start.x).toDouble())
            val tipX = end.x - (18f * cos(angle)).toFloat()
            val tipY = end.y - (18f * sin(angle)).toFloat()
            arrowPath.reset()
            arrowPath.moveTo(tipX, tipY)
            arrowPath.lineTo(tipX - (10f * cos(angle - 0.45)).toFloat(), tipY - (10f * sin(angle - 0.45)).toFloat())
            arrowPath.lineTo(tipX - (10f * cos(angle + 0.45)).toFloat(), tipY - (10f * sin(angle + 0.45)).toFloat())
            arrowPath.close()
            drawPath(arrowPath, color = edgeColor)
        }

        for (node in graph.nodes) {
            val center = Offset(node.x * w, node.y * h)
            val fill = when {
                node.id == graph.source -> cyan
                node.id == graph.sink -> emerald
                node.id in minCutS -> coral.copy(alpha = 0.45f)
                else -> slate.copy(alpha = 0.30f)
            }
            drawCircle(color = fill, radius = 16f, center = center)
            drawCircle(color = if (node.id in minCutS) coral else cyan, radius = 16f, center = center, style = nodeStroke)
        }
    }
}

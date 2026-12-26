package com.example.labs.shannon

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import kotlin.math.roundToInt

/**
 * SHANNON-LAB: Information Theory & Error-Correction lab (Dark/OLED Neuro-Lab).
 * Zero onDraw allocations; >=48dp touch targets; isolated from Global AXON EMA%.
 */
@Composable
fun ShannonLabScreen(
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
    var w0 by remember { mutableFloatStateOf(4f) }
    var w1 by remember { mutableFloatStateOf(2f) }
    var w2 by remember { mutableFloatStateOf(1f) }
    var w3 by remember { mutableFloatStateOf(1f) }
    var bscP by remember { mutableFloatStateOf(0.11f) }
    val dataBits = remember { mutableStateListOf(1, 0, 1, 1) }
    var flippedBitIdx by remember { mutableIntStateOf(-1) } // 0..6, or -1 = clean

    val pDist = remember(w0, w1, w2, w3) {
        ShannonEngine.normalize(doubleArrayOf(w0.toDouble(), w1.toDouble(), w2.toDouble(), w3.toDouble()))
    }
    val qDist = remember { doubleArrayOf(0.25, 0.25, 0.25, 0.25) }
    val ent = remember(pDist) { ShannonEngine.entropy(pDist) }
    val klPQ = remember(pDist, qDist) { ShannonEngine.klDivergence(pDist, qDist) }
    val klQP = remember(pDist, qDist) { ShannonEngine.klDivergence(qDist, pDist) }
    val huffman = remember(pDist) { ShannonEngine.buildHuffman(listOf("A", "B", "C", "D"), pDist) }
    val capacity = remember(bscP) { ShannonEngine.bscCapacity(bscP.toDouble()) }

    val encoded7 = remember(dataBits.toList()) {
        ShannonEngine.encodeHamming74(dataBits.toIntArray())
    }
    val received7 = remember(encoded7, flippedBitIdx) {
        encoded7.copyOf().also { arr ->
            if (flippedBitIdx in 0..6) arr[flippedBitIdx] = arr[flippedBitIdx] xor 1
        }
    }
    val hammingDec = remember(received7) { ShannonEngine.decodeHamming74(received7) }

    // --- Exam state ---
    val totalQuestions = StemProgressEngine.EXAM_QUESTION_COUNT
    val baseTimerSec = remember(activeMutator) { MutatorEngine.adjustedTimerSec(40, activeMutator) }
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
        ShannonEngine.generateExamQuestion(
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

    val barBrushP = remember(cyan, emerald) { Brush.horizontalGradient(listOf(cyan, emerald)) }
    val barBrushQ = remember(amber) { Brush.horizontalGradient(listOf(amber.copy(alpha = 0.45f), amber)) }
    val barCorner = remember { CornerRadius(8f, 8f) }

    val readoutSp = (14f * readoutScale.multiplier).sp

    if (showFormulas) {
        StemFormulaSheet(
            labId = StemLabId.SHANNON,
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
                IconButton(onClick = onBack, modifier = Modifier.testTag("shannon_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = if (isSpanish) "Volver" else "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "SHANNON-LAB",
                        style = MaterialTheme.typography.titleLarge,
                        color = cyan,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isSpanish) "Entropía, KL, Huffman y Hamming (7,4)" else "Entropy, KL, Huffman & Hamming (7,4)",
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
                labId = StemLabId.SHANNON,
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
                // Entropy & KL Divergence Card with zero-allocation Canvas
                LabSurfaceCard(borderColor = cyan.copy(alpha = 0.4f)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isSpanish) "Distribución P vs. Q (Uniforme)" else "Distribution P vs. Q (Uniform)",
                            style = MaterialTheme.typography.titleSmall,
                            color = cyan,
                            fontWeight = FontWeight.Bold
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricPill(
                                label = "H(X)",
                                value = "${String.format(Locale.US, "%.2f", ent.entropyBits)} b",
                                accent = cyan,
                                modifier = Modifier.weight(1f)
                            )
                            MetricPill(
                                label = if (isSpanish) "EFIC." else "EFF.",
                                value = "${(ent.normalizedEfficiency * 100.0).roundToInt()}%",
                                accent = emerald,
                                modifier = Modifier.weight(1f)
                            )
                            MetricPill(
                                label = "C(BSC)",
                                value = String.format(Locale.US, "%.2f", capacity),
                                accent = amber,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Text(
                            text = "D_KL(P‖Q)=${String.format(Locale.US, "%.3f", klPQ)} b  ·  D_KL(Q‖P)=${String.format(Locale.US, "%.3f", klQP)} b",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = readoutSp),
                            color = MaterialTheme.colorScheme.onBackground
                        )

                        Canvas(modifier = Modifier.fillMaxWidth().height(92.dp)) {
                            val rowH = size.height / 4f
                            val maxW = size.width * 0.88f
                            for (i in 0 until 4) {
                                val y = i * rowH + 3f
                                val h = (rowH - 6f) * 0.48f
                                val wp = (pDist[i].toFloat() * maxW).coerceAtLeast(4f)
                                val wq = (qDist[i].toFloat() * maxW).coerceAtLeast(4f)
                                drawRoundRect(
                                    brush = barBrushP,
                                    topLeft = Offset(0f, y),
                                    size = Size(wp, h),
                                    cornerRadius = barCorner
                                )
                                drawRoundRect(
                                    brush = barBrushQ,
                                    topLeft = Offset(0f, y + h + 2f),
                                    size = Size(wq, h),
                                    cornerRadius = barCorner
                                )
                            }
                        }

                        val weights = listOf(w0, w1, w2, w3)
                        val setters = listOf<(Float) -> Unit>(
                            { w0 = it }, { w1 = it }, { w2 = it }, { w3 = it }
                        )
                        val names = listOf("A", "B", "C", "D")
                        weights.forEachIndexed { idx, v ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "${names[idx]}:${(pDist[idx] * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = cyan,
                                    modifier = Modifier.width(56.dp)
                                )
                                Slider(
                                    value = v,
                                    onValueChange = setters[idx],
                                    valueRange = 0.05f..8f,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "p=${String.format(Locale.US, "%.2f", bscP)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = amber,
                                modifier = Modifier.width(56.dp)
                            )
                            Slider(
                                value = bscP,
                                onValueChange = { bscP = it },
                                valueRange = 0f..0.5f,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Huffman Tree Card
                LabSurfaceCard(borderColor = emerald.copy(alpha = 0.4f)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isSpanish) "Árbol Huffman Exacto (Kraft ≤ 1)" else "Exact Huffman Tree (Kraft ≤ 1)",
                            style = MaterialTheme.typography.titleSmall,
                            color = emerald,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "L=${String.format(Locale.US, "%.3f", huffman.expectedLengthBits)} b  ·  " +
                                "H=${String.format(Locale.US, "%.3f", huffman.entropyBits)} b  ·  " +
                                "Kraft=${String.format(Locale.US, "%.2f", huffman.kraftSum)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        HuffmanTreeCanvas(
                            root = huffman.root,
                            edgeColor = cyan,
                            leafColor = emerald,
                            internalColor = amber
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            huffman.codes.forEach { item ->
                                Text(
                                    text = "${item.symbol}:${item.bits}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = emerald,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Interactive Hamming (7,4) Register Card
                LabSurfaceCard(borderColor = amber.copy(alpha = 0.4f)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isSpanish) "Hamming (7,4) · Toca un bit para inyectar error" else "Hamming (7,4) · Tap any bit to flip error",
                            style = MaterialTheme.typography.titleSmall,
                            color = amber,
                            fontWeight = FontWeight.Bold
                        )
                        val slotLabels = listOf("p1", "p2", "d1", "p4", "d2", "d3", "d4")
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (i in 0 until 7) {
                                val isFlipped = flippedBitIdx == i
                                val isParity = i == 0 || i == 1 || i == 3
                                val tileColor = when {
                                    isFlipped -> coral
                                    isParity -> amber
                                    else -> cyan
                                }
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clickable {
                                            audioEngine.playTick()
                                            flippedBitIdx = if (flippedBitIdx == i) -1 else i
                                        }
                                        .testTag("hamming_bit_${i + 1}"),
                                    shape = RoundedCornerShape(10.dp),
                                    color = tileColor.copy(alpha = if (isFlipped) 0.30f else 0.14f),
                                    border = BorderStroke(1.dp, tileColor.copy(alpha = 0.7f))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = slotLabels[i],
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tileColor
                                        )
                                        Text(
                                            text = "${received7[i]}",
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
                        Text(
                            text = if (hammingDec.syndromePos1Based == 0) {
                                if (isSpanish) "Síndrome (s4,s2,s1)=(0,0,0) → Trama limpia" else "Syndrome (s4,s2,s1)=(0,0,0) → Clean word"
                            } else {
                                if (isSpanish) {
                                    "Síndrome (${hammingDec.s4},${hammingDec.s2},${hammingDec.s1}) → Error en bit ${hammingDec.syndromePos1Based}"
                                } else {
                                    "Syndrome (${hammingDec.s4},${hammingDec.s2},${hammingDec.s1}) → Error at bit ${hammingDec.syndromePos1Based}"
                                }
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = if (hammingDec.syndromePos1Based == 0) emerald else coral,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedButton(
                            onClick = {
                                audioEngine.playTick()
                                flippedBitIdx = -1
                                dataBits[0] = dataBits[0] xor 1
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text(if (isSpanish) "Invertir dato d1 y limpiar error" else "Toggle data d1 & clear fault")
                        }
                    }
                }
            } else if (examFinished) {
                val avgMs = if (solveTimesMs.isNotEmpty()) solveTimesMs.average().toLong() else 0L
                StemExamSummaryCard(
                    labCode = StemLabId.SHANNON.code,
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

                        val options = question.options(isSpanish)
                        options.forEachIndexed { idx, label ->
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
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("shannon_opt_$idx"),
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
                                tagPrefix = "shannon_conf",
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
                                            id = "shannon_${question.seed}_$examIndex",
                                            moduleId = StemLabId.SHANNON.registryId,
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
                                                labId = StemLabId.SHANNON,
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
                                        questionSeed = System.currentTimeMillis() + examIndex * 31L
                                        questionStartMs = System.currentTimeMillis()
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("shannon_next_btn")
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
private fun HuffmanTreeCanvas(
    root: HuffmanNode?,
    edgeColor: Color,
    leafColor: Color,
    internalColor: Color
) {
    if (root == null) return
    val lines = remember(root) {
        val out = mutableListOf<Triple<Offset, Offset, Boolean>>()
        val nodes = mutableListOf<Pair<Offset, Boolean>>()
        fun layout(node: HuffmanNode, depth: Int, xMin: Float, xMax: Float): Offset {
            val pos = Offset((xMin + xMax) * 0.5f, 0.14f + depth * 0.27f)
            nodes.add(pos to node.isLeaf)
            node.left?.let {
                val c = layout(it, depth + 1, xMin, pos.x)
                out.add(Triple(pos, c, false))
            }
            node.right?.let {
                val c = layout(it, depth + 1, pos.x, xMax)
                out.add(Triple(pos, c, true))
            }
            return pos
        }
        layout(root, 0, 0.06f, 0.94f)
        out to nodes
    }

    Canvas(modifier = Modifier.fillMaxWidth().height(128.dp)) {
        val w = size.width
        val h = size.height
        lines.first.forEach { (a, b, isRight) ->
            drawLine(
                color = if (isRight) edgeColor else edgeColor.copy(alpha = 0.65f),
                start = Offset(a.x * w, a.y * h),
                end = Offset(b.x * w, b.y * h),
                strokeWidth = 3f
            )
        }
        lines.second.forEach { (pos, isLeaf) ->
            drawCircle(
                color = if (isLeaf) leafColor else internalColor,
                radius = if (isLeaf) 11f else 8f,
                center = Offset(pos.x * w, pos.y * h)
            )
        }
    }
}

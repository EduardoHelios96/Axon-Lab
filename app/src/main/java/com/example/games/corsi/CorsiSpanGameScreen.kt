package com.example.games.corsi

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.core.audio.ProceduralAudioEngine
import com.example.core.engine.AdaptiveDifficultyEngine
import com.example.core.engine.ModuleDifficultyState
import com.example.core.engine.SemanticHapticType
import com.example.core.engine.SessionResult
import com.example.core.ui.EdgePulseKind
import com.example.core.ui.MetricPill
import com.example.core.ui.rememberSemanticHaptics
import com.example.ui.theme.LabAmber
import com.example.ui.theme.LabCoral
import com.example.ui.theme.LabEmerald
import com.example.ui.theme.LabSky
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private enum class CorsiPhase { SHOWING, INPUT, FEEDBACK }

@Composable
fun CorsiSpanGameScreen(
    difficulty: ModuleDifficultyState,
    durationSec: Int,
    isSpanish: Boolean,
    audioEngine: ProceduralAudioEngine,
    onRemainingSecChanged: (Int) -> Unit,
    onSessionFinished: (SessionResult) -> Unit,
    modifier: Modifier = Modifier,
    hapticsEnabled: Boolean = true,
    oneHandedMode: Boolean = false,
    onEdgePulse: (EdgePulseKind) -> Unit = {}
) {
    val semanticHaptics = rememberSemanticHaptics(hapticsEnabled)
    var span by remember { mutableIntStateOf(difficulty.corsiSpan.coerceIn(2, 9)) }
    var backwardMode by remember { mutableStateOf(difficulty.corsiSpan >= 6) }
    var consecutiveHits by remember { mutableIntStateOf(0) }
    var consecutiveMisses by remember { mutableIntStateOf(0) }

    var sequence by remember { mutableStateOf(CorsiSpanEngine.generateSequence(span)) }
    var phase by remember { mutableStateOf(CorsiPhase.SHOWING) }
    var litBlockId by remember { mutableIntStateOf(-1) }
    var inputStartNs by remember { mutableLongStateOf(System.nanoTime()) }
    var roundTrigger by remember { mutableIntStateOf(0) }
    var lastRoundCorrect by remember { mutableStateOf<Boolean?>(null) }
    var totalSequences by remember { mutableIntStateOf(0) }
    var correctSequences by remember { mutableIntStateOf(0) }
    var remainingSec by remember { mutableIntStateOf(durationSec) }
    var finished by remember { mutableStateOf(false) }

    val tapped = remember { mutableStateListOf<Int>() }
    val responseTimes = remember { mutableStateListOf<Int>() }

    LaunchedEffect(durationSec) {
        var left = durationSec
        while (left > 0 && !finished) {
            onRemainingSecChanged(left)
            delay(1000L)
            left--
            remainingSec = left
        }
        onRemainingSecChanged(0)
        if (!finished) {
            finished = true
            onSessionFinished(
                CorsiSpanEngine.buildSessionResult(
                    difficulty = difficulty,
                    durationSec = durationSec,
                    totalSequences = totalSequences,
                    correctSequences = correctSequences,
                    endSpan = span,
                    responseTimesMs = responseTimes.toList(),
                    backward = backwardMode
                )
            )
        }
    }

    LaunchedEffect(roundTrigger) {
        if (finished) return@LaunchedEffect
        phase = CorsiPhase.SHOWING
        tapped.clear()
        lastRoundCorrect = null
        litBlockId = -1
        delay(550L)

        for (id in sequence) {
            if (finished) return@LaunchedEffect
            litBlockId = id
            audioEngine.playLetterIndex(id % 8)
            delay(540L)
            litBlockId = -1
            delay(230L)
        }
        phase = CorsiPhase.INPUT
        inputStartNs = System.nanoTime()
    }

    val expected = remember(sequence, backwardMode) {
        CorsiSpanEngine.expectedOrder(sequence, backwardMode)
    }

    fun onBlockTapped(blockId: Int) {
        if (finished || phase != CorsiPhase.INPUT) return
        audioEngine.playTick()
        semanticHaptics.play(SemanticHapticType.TICK)
        tapped.add(blockId)

        val idx = tapped.lastIndex
        val expectedId = expected.getOrNull(idx)
        val isStepWrong = expectedId != blockId

        if (isStepWrong || tapped.size == expected.size) {
            val rt = (((System.nanoTime() - inputStartNs) / 1_000_000L).toInt()).coerceIn(200, 15000)
            responseTimes.add(rt)
            totalSequences++
            val roundHit = !isStepWrong && tapped.size == expected.size
            if (roundHit) {
                correctSequences++
                consecutiveHits++
                consecutiveMisses = 0
                audioEngine.playHit()
                semanticHaptics.play(SemanticHapticType.HIT)
                onEdgePulse(EdgePulseKind.HIT)
            } else {
                consecutiveMisses++
                consecutiveHits = 0
                audioEngine.playMiss()
                semanticHaptics.play(SemanticHapticType.MISS_OR_ERROR)
                onEdgePulse(EdgePulseKind.ERROR)
            }
            val (nextSpan, newHits, newMisses) = AdaptiveDifficultyEngine.stepCorsiSpan(
                currentSpan = span,
                consecutiveHits = consecutiveHits,
                consecutiveMisses = consecutiveMisses
            )
            span = nextSpan
            consecutiveHits = newHits
            consecutiveMisses = newMisses
            lastRoundCorrect = roundHit
            phase = CorsiPhase.FEEDBACK
            sequence = CorsiSpanEngine.generateSequence(span)
            roundTrigger++
        }
    }

    val acc = if (totalSequences > 0) (correctSequences * 100) / totalSequences else 100

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
            ) {
                FilterChip(
                    selected = !backwardMode,
                    onClick = { backwardMode = false },
                    label = { Text(if (isSpanish) "Directo" else "Forward") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = LabSky.copy(alpha = 0.22f),
                        selectedLabelColor = LabSky
                    )
                )
                FilterChip(
                    selected = backwardMode,
                    onClick = { backwardMode = true },
                    label = { Text(if (isSpanish) "Inverso" else "Backward") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = LabAmber.copy(alpha = 0.22f),
                        selectedLabelColor = LabAmber
                    )
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { (remainingSec.toFloat() / durationSec.coerceAtLeast(1)).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)),
                color = LabSky,
                trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
            )

            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricPill(label = "SPAN", value = "$span", accent = LabSky, modifier = Modifier.weight(1f))
                MetricPill(
                    label = if (isSpanish) "PROGRESO" else "TAP",
                    value = "${tapped.size}/${expected.size}",
                    accent = LabAmber,
                    modifier = Modifier.weight(1f)
                )
                MetricPill(
                    label = if (isSpanish) "PRECISIÓN" else "ACCURACY",
                    value = "$acc%",
                    accent = if (acc >= 75) LabEmerald else LabCoral,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = when (phase) {
                    CorsiPhase.SHOWING -> if (isSpanish) "Observa la secuencia..." else "Watch the sequence..."
                    CorsiPhase.INPUT -> if (backwardMode) {
                        if (isSpanish) "Toca en orden INVERSO" else "Tap in REVERSE order"
                    } else {
                        if (isSpanish) "Reproduce la secuencia" else "Repeat the sequence"
                    }
                    CorsiPhase.FEEDBACK -> if (lastRoundCorrect == true) {
                        if (isSpanish) "Secuencia exacta" else "Exact sequence"
                    } else {
                        if (isSpanish) "Reajustando span ($span)" else "Adjusting span ($span)"
                    }
                },
                style = MaterialTheme.typography.titleMedium,
                color = when (phase) {
                    CorsiPhase.FEEDBACK -> if (lastRoundCorrect == true) LabEmerald else LabCoral
                    CorsiPhase.INPUT -> if (backwardMode) LabAmber else LabSky
                    CorsiPhase.SHOWING -> MaterialTheme.colorScheme.onBackground
                }
            )
        }

        // Irregular 9-block Corsi Spatial Field
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 380.dp)
                .weight(1f)
                .padding(
                    top = if (oneHandedMode) 76.dp else 10.dp,
                    bottom = if (oneHandedMode) 24.dp else 10.dp
                )
        ) {
            val fieldW = constraints.maxWidth.toFloat()
            val fieldH = constraints.maxHeight.toFloat()
            val blockSizePx = (minOf(fieldW, fieldH) * 0.19f).coerceIn(130f, 180f)
            val halfBlock = blockSizePx / 2f

            CorsiSpanEngine.BLOCK_LAYOUT.forEach { block ->
                val isLit = phase == CorsiPhase.SHOWING && litBlockId == block.id
                val tapIndex = tapped.indexOf(block.id)
                val isTapped = tapIndex >= 0

                val bg by animateColorAsState(
                    targetValue = when {
                        isLit -> LabSky
                        phase == CorsiPhase.FEEDBACK && lastRoundCorrect == true && isTapped -> LabEmerald.copy(alpha = 0.72f)
                        phase == CorsiPhase.FEEDBACK && lastRoundCorrect == false && isTapped -> LabCoral.copy(alpha = 0.72f)
                        isTapped -> LabSky.copy(alpha = 0.30f)
                        else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                    },
                    animationSpec = tween(durationMillis = if (isLit) 80 else 180),
                    label = "corsi_block_${block.id}"
                )
                val border by animateColorAsState(
                    targetValue = when {
                        isLit -> Color.White
                        isTapped -> LabSky
                        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.75f)
                    },
                    animationSpec = tween(120),
                    label = "corsi_border_${block.id}"
                )

                val px = (block.normX * fieldW - halfBlock).roundToInt().coerceIn(0, (fieldW - blockSizePx).toInt().coerceAtLeast(0))
                val py = (block.normY * fieldH - halfBlock).roundToInt().coerceIn(0, (fieldH - blockSizePx).toInt().coerceAtLeast(0))

                Surface(
                    modifier = Modifier
                        .offset { IntOffset(px, py) }
                        .size(56.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .semantics { contentDescription = "Block ${block.id + 1}" }
                        .testTag("corsi_block_${block.id}")
                        .clickable(enabled = phase == CorsiPhase.INPUT) { onBlockTapped(block.id) },
                    shape = RoundedCornerShape(14.dp),
                    color = bg,
                    border = BorderStroke(if (isLit) 2.2.dp else 1.3.dp, border)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isTapped && phase == CorsiPhase.INPUT) {
                            Text(
                                text = "${tapIndex + 1}",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
    }
}

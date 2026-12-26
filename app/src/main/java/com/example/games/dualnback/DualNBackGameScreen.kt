package com.example.games.dualnback

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.audio.ProceduralAudioEngine
import com.example.core.engine.ModuleDifficultyState
import com.example.core.engine.SessionResult
import com.example.core.ui.MetricPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay
import kotlin.math.abs

@Composable
fun DualNBackGameScreen(
    difficulty: ModuleDifficultyState,
    durationSec: Int,
    isSpanish: Boolean,
    audioEngine: ProceduralAudioEngine,
    onRemainingSecChanged: (Int) -> Unit,
    onSessionFinished: (SessionResult) -> Unit,
    modifier: Modifier = Modifier,
    mode: NBackMode = NBackMode.DUAL,
    hapticsEnabled: Boolean = true
) {
    val haptic = LocalHapticFeedback.current
    val usePos = mode != NBackMode.AUDIO
    val useAudio = mode != NBackMode.SPATIAL
    val nBack = difficulty.nBack.coerceIn(1, 6)
    val intervalMs = difficulty.stimIntervalMs.coerceIn(1800, 3000)
    val totalTrials = remember(durationSec, intervalMs) {
        ((durationSec * 1000) / intervalMs).coerceAtLeast(nBack + 6)
    }
    val sequence = remember(totalTrials, nBack) {
        DualNBackEngine.generateSequence(totalTrials = totalTrials, nBack = nBack)
    }

    var currentIndex by remember { mutableIntStateOf(-1) }
    var flashVisible by remember { mutableStateOf(false) }
    var pressedPosition by remember { mutableStateOf(false) }
    var pressedAudio by remember { mutableStateOf(false) }
    var posFeedback by remember { mutableStateOf<Boolean?>(null) }
    var audioFeedback by remember { mutableStateOf<Boolean?>(null) }

    // Toggleable mini history ring (enabled by default on low N <= 2, auto-faded at higher N)
    var showHistoryRing by remember(nBack) { mutableStateOf(nBack <= 2) }

    var posHits by remember { mutableIntStateOf(0) }
    var posFalseAlarms by remember { mutableIntStateOf(0) }
    var posMisses by remember { mutableIntStateOf(0) }
    var audioHits by remember { mutableIntStateOf(0) }
    var audioFalseAlarms by remember { mutableIntStateOf(0) }
    var audioMisses by remember { mutableIntStateOf(0) }
    var eligibleTrials by remember { mutableIntStateOf(0) }

    var lastEvalMessage by remember { mutableStateOf<String?>(null) }
    var finished by remember { mutableStateOf(false) }

    val cyan = MaterialTheme.colorScheme.primary
    val emerald = MaterialTheme.colorScheme.secondary
    val coral = MaterialTheme.colorScheme.error
    val waveHeights = remember { floatArrayOf(0.28f, 0.56f, 0.92f, 0.64f, 0.85f, 0.48f, 0.30f) }

    LaunchedEffect(sequence) {
        var remaining = durationSec
        onRemainingSecChanged(remaining)
        delay(550L)

        for (i in sequence.indices) {
            currentIndex = i
            pressedPosition = false
            pressedAudio = false
            posFeedback = null
            audioFeedback = null
            flashVisible = true
            if (useAudio) {
                audioEngine.playLetterIndex(sequence[i].letterIndex)
            }

            val flashDuration = (intervalMs * 0.42).toLong().coerceIn(500L, 1050L)
            delay(flashDuration)
            flashVisible = false

            val waitRest = (intervalMs - flashDuration).coerceAtLeast(600L)
            delay(waitRest)

            val eval = DualNBackEngine.evaluateTrial(
                sequence = sequence,
                trialIndex = i,
                nBack = nBack,
                pressedPosition = pressedPosition,
                pressedAudio = pressedAudio
            )
            if (eval != null) {
                eligibleTrials++
                if (usePos) {
                    if (eval.posHit) posHits++
                    if (eval.posFalseAlarm) posFalseAlarms++
                    if (eval.posMiss) posMisses++
                }
                if (useAudio) {
                    if (eval.audioHit) audioHits++
                    if (eval.audioFalseAlarm) audioFalseAlarms++
                    if (eval.audioMiss) audioMisses++
                }

                val anyError = (usePos && (eval.posFalseAlarm || eval.posMiss)) ||
                    (useAudio && (eval.audioFalseAlarm || eval.audioMiss))
                val anyHit = (usePos && eval.posHit) || (useAudio && eval.audioHit)
                if (anyError) {
                    posFeedback = if (usePos && (eval.posFalseAlarm || eval.posMiss)) false else if (usePos && eval.posHit) true else null
                    audioFeedback = if (useAudio && (eval.audioFalseAlarm || eval.audioMiss)) false else if (useAudio && eval.audioHit) true else null
                    audioEngine.playMiss()
                    if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    lastEvalMessage = if (isSpanish) "Fallo en paso ${i + 1}" else "Miss on step ${i + 1}"
                } else if (anyHit) {
                    audioEngine.playHit()
                    if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    lastEvalMessage = if (isSpanish) "Coincidencia exacta" else "Exact match"
                } else {
                    lastEvalMessage = if (isSpanish) "Sin coincidencia" else "No match"
                }
            }

            val elapsedSec = ((i + 1) * intervalMs) / 1000
            remaining = (durationSec - elapsedSec).coerceAtLeast(0)
            onRemainingSecChanged(remaining)
        }

        if (!finished) {
            finished = true
            onSessionFinished(
                DualNBackEngine.buildSessionResult(
                    difficulty = difficulty,
                    durationSec = durationSec,
                    posHits = posHits,
                    posFalseAlarms = posFalseAlarms,
                    posMisses = posMisses,
                    audioHits = audioHits,
                    audioFalseAlarms = audioFalseAlarms,
                    audioMisses = audioMisses,
                    eligibleTrials = eligibleTrials,
                    mode = mode
                )
            )
        }
    }

    val activeTrial = if (currentIndex in sequence.indices) sequence[currentIndex] else null
    val trailTrial = if (currentIndex - 1 in sequence.indices) sequence[currentIndex - 1] else null
    val canRespond = currentIndex >= nBack
    val liveAcc = DualNBackEngine.computeCombinedAccuracy(
        posHits, posFalseAlarms, posMisses,
        audioHits, audioFalseAlarms, audioMisses,
        mode = mode
    )
    val pulseScale by animateFloatAsState(
        targetValue = if (flashVisible) 1f else 0f,
        animationSpec = tween(durationMillis = if (flashVisible) 240 else 320, easing = FastOutSlowInEasing),
        label = "nback_pulse"
    )
    val historyAlpha = when {
        !showHistoryRing -> 0f
        nBack <= 2 -> 1f
        nBack == 3 -> 0.55f
        else -> 0.25f
    }
    val cellPulseStroke = remember { Stroke(width = 3.2f) }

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
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricPill(
                    label = "N-BACK",
                    value = "N=$nBack",
                    accent = cyan,
                    modifier = Modifier.weight(1f)
                )
                MetricPill(
                    label = if (isSpanish) "PASO" else "STEP",
                    value = "${(currentIndex + 1).coerceAtLeast(0)}/${sequence.size}",
                    accent = emerald,
                    modifier = Modifier.weight(1f)
                )
                MetricPill(
                    label = if (isSpanish) "PRECISIÓN" else "ACCURACY",
                    value = "${liveAcc.toInt()}%",
                    accent = if (liveAcc >= 80) emerald else if (liveAcc >= 50) cyan else coral,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { ((currentIndex + 1).toFloat() / sequence.size.coerceAtLeast(1)).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(99.dp)),
                color = cyan,
                trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
            )

            Spacer(modifier = Modifier.height(10.dp))
            // Letter + procedural audio waveform visualizer bar + history toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
                    border = BorderStroke(
                        1.dp,
                        if (flashVisible) emerald.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Compact animated audio waveform visualizer
                        Canvas(modifier = Modifier.width(30.dp).height(20.dp)) {
                            val barW = size.width / (waveHeights.size * 1.7f)
                            val gap = barW * 0.7f
                            val seedOffset = (activeTrial?.letterIndex ?: 0)
                            for (b in waveHeights.indices) {
                                val mod = ((seedOffset + b) % 4) * 0.12f
                                val ratio = if (flashVisible) (waveHeights[b] * (0.65f + mod)).coerceIn(0.22f, 1f) else 0.16f
                                val bh = size.height * ratio
                                val x = b * (barW + gap)
                                drawRoundRect(
                                    color = if (flashVisible) emerald else emerald.copy(alpha = 0.35f),
                                    topLeft = Offset(x, (size.height - bh) / 2f),
                                    size = Size(barW, bh),
                                    cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                                )
                            }
                        }
                        Text(
                            text = activeTrial?.letter?.toString() ?: "—",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 23.sp
                            ),
                            color = if (flashVisible) emerald else MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = when {
                                !canRespond -> if (isSpanish) "Memoriza ($nBack)" else "Memorize ($nBack)"
                                lastEvalMessage != null -> lastEvalMessage!!
                                else -> if (isSpanish) "¿Hace $nBack pasos?" else "Match $nBack back?"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    onClick = { showHistoryRing = !showHistoryRing },
                    shape = RoundedCornerShape(14.dp),
                    color = if (showHistoryRing) cyan.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                    border = BorderStroke(1.dp, cyan.copy(alpha = if (showHistoryRing) 0.65f else 0.3f)),
                    modifier = Modifier.height(48.dp).testTag("nback_history_toggle")
                ) {
                    Box(modifier = Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = if (isSpanish) "Alternar anillo historial" else "Toggle history ring",
                            tint = if (showHistoryRing) cyan else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // N-Back Mini History Ring (fades out at higher N to prevent cognitive crutching)
            if (showHistoryRing) {
                Row(
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .alpha(historyAlpha),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isSpanish) "HISTORIAL" else "BUFFER",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val windowSize = nBack + 1
                    for (offsetBack in (windowSize - 1) downTo 0) {
                        val idx = currentIndex - offsetBack
                        val isTargetBack = offsetBack == nBack
                        val item = if (idx in sequence.indices) sequence[idx] else null
                        Surface(
                            shape = CircleShape,
                            color = when {
                                isTargetBack -> cyan.copy(alpha = 0.24f)
                                offsetBack == 0 -> emerald.copy(alpha = 0.20f)
                                else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
                            },
                            border = BorderStroke(
                                if (isTargetBack) 1.5.dp else 1.dp,
                                when {
                                    isTargetBack -> cyan
                                    offsetBack == 0 -> emerald
                                    else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                }
                            ),
                            modifier = Modifier.size(30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = item?.letter?.toString() ?: "·",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = if (isTargetBack) cyan else MaterialTheme.colorScheme.onBackground,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3x3 Tactile Grid with glowing pulse ring & fading previous trail
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 328.dp)
                .aspectRatio(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            for (row in 0..2) {
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    for (col in 0..2) {
                        val cellIndex = row * 3 + col
                        val isLit = flashVisible && activeTrial?.positionIndex == cellIndex
                        val isTrail = !isLit && trailTrial?.positionIndex == cellIndex && currentIndex >= 1
                        val bgColor by animateColorAsState(
                            targetValue = when {
                                isLit -> cyan
                                isTrail -> cyan.copy(alpha = 0.14f)
                                else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.80f)
                            },
                            animationSpec = tween(durationMillis = if (isLit) 90 else 220),
                            label = "cell_$cellIndex"
                        )
                        val borderColor by animateColorAsState(
                            targetValue = when {
                                isLit -> Color.White.copy(alpha = 0.85f)
                                isTrail -> cyan.copy(alpha = 0.42f)
                                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
                            },
                            animationSpec = tween(durationMillis = 150),
                            label = "cell_border_$cellIndex"
                        )
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize(),
                            shape = RoundedCornerShape(18.dp),
                            color = bgColor,
                            border = BorderStroke(if (isLit) 2.dp else 1.dp, borderColor)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (isLit) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val r = size.minDimension * (0.24f + pulseScale * 0.24f)
                                        drawCircle(
                                            color = Color.White.copy(alpha = (1f - abs(pulseScale - 0.5f)) * 0.45f),
                                            radius = r,
                                            center = Offset(size.width / 2f, size.height / 2f),
                                            style = cellPulseStroke
                                        )
                                    }
                                } else if (cellIndex == 4 && !isTrail) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .background(
                                                MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                                                CircleShape
                                            )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Dual Response Buttons (>= 56dp height)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val posColor = when {
                posFeedback == false -> coral
                pressedPosition -> cyan
                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
            }
            Button(
                onClick = {
                    if (canRespond && !pressedPosition) {
                        pressedPosition = true
                        audioEngine.playTick()
                    }
                },
                enabled = canRespond && usePos,
                modifier = Modifier
                    .weight(1f)
                    .height(64.dp)
                    .testTag("nback_position_button"),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(
                    1.5.dp,
                    if (pressedPosition) cyan else cyan.copy(alpha = if (canRespond && usePos) 0.55f else 0.16f)
                ),
                colors = ButtonDefaults.buttonColors(
                    containerColor = posColor,
                    contentColor = if (pressedPosition) MaterialTheme.colorScheme.background else cyan,
                    disabledContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.42f),
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                )
            ) {
                Icon(imageVector = Icons.Rounded.GridView, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = if (isSpanish) "POSICIÓN" else "POSITION",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }

            val audioColor = when {
                audioFeedback == false -> coral
                pressedAudio -> emerald
                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
            }
            Button(
                onClick = {
                    if (canRespond && useAudio && !pressedAudio) {
                        pressedAudio = true
                        audioEngine.playTick()
                    }
                },
                enabled = canRespond && useAudio,
                modifier = Modifier
                    .weight(1f)
                    .height(64.dp)
                    .testTag("nback_audio_button"),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(
                    1.5.dp,
                    if (pressedAudio) emerald else emerald.copy(alpha = if (canRespond && useAudio) 0.55f else 0.16f)
                ),
                colors = ButtonDefaults.buttonColors(
                    containerColor = audioColor,
                    contentColor = if (pressedAudio) MaterialTheme.colorScheme.background else emerald,
                    disabledContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.42f),
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                )
            ) {
                Icon(imageVector = Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = "AUDIO",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

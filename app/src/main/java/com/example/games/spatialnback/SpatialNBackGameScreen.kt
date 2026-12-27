package com.example.games.spatialnback

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.audio.LocalAxonSound
import com.example.core.audio.SoundCue
import com.example.core.engine.ModuleDifficultyState
import com.example.core.engine.SemanticHapticType
import com.example.core.engine.SessionResult
import com.example.core.ui.EdgePulseKind
import com.example.core.ui.rememberSemanticHaptics
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LabCyan
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * 100% visual 120Hz OLED Spatial N-Back screen.
 * Scoring and timing have zero dependency on audio; LocalAxonSound provides optional ornamental cues.
 * Zero onDraw allocations on the 3x3 Canvas grid.
 */
@Composable
fun SpatialNBackGameScreen(
    difficulty: ModuleDifficultyState,
    durationSec: Int,
    isSpanish: Boolean,
    onRemainingSecChanged: (Int) -> Unit,
    onSessionFinished: (SessionResult) -> Unit,
    modifier: Modifier = Modifier,
    hapticsEnabled: Boolean = true,
    oneHandedMode: Boolean = false,
    onEdgePulse: (EdgePulseKind) -> Unit = {},
    mutator: SpatialNBackMutatorConfig = SpatialNBackMutatorConfig(),
    sessionSeed: Long = remember { System.currentTimeMillis() }
) {
    val axonSound = LocalAxonSound.current
    val semanticHaptics = rememberSemanticHaptics(hapticsEnabled)
    val nBack = difficulty.nBack.coerceIn(SpatialNBackEngine.MIN_N, SpatialNBackEngine.MAX_N)
    val sequence = remember(nBack, sessionSeed, mutator) {
        SpatialNBackEngine.generateSequence(
            nBack = nBack,
            seed = sessionSeed,
            totalTrials = SpatialNBackEngine.defaultTotalTrials(nBack),
            mutator = mutator
        )
    }
    val stimOnMs = remember(nBack) { SpatialNBackEngine.stimulusOnMsForLevel(nBack) }
    val isiMs = remember(nBack) { SpatialNBackEngine.isiMsForLevel(nBack) }
    val totalWindowMs = stimOnMs + isiMs

    var currentIndex by remember(sequence) { mutableIntStateOf(0) }
    var activeCell by remember(sequence) { mutableIntStateOf(-1) }
    var tappedThisTrial by remember(sequence) { mutableStateOf(false) }
    var trialStartNs by remember(sequence) { mutableLongStateOf(System.nanoTime()) }
    var lastOutcome by remember(sequence) { mutableStateOf<SpatialTrialOutcome?>(null) }

    var hits by remember(sequence) { mutableIntStateOf(0) }
    var misses by remember(sequence) { mutableIntStateOf(0) }
    var falseAlarms by remember(sequence) { mutableIntStateOf(0) }
    var correctRejections by remember(sequence) { mutableIntStateOf(0) }
    val hitRts = remember(sequence) { mutableStateListOf<Int>() }
    var finished by remember(sequence) { mutableStateOf(false) }

    val pulseAlpha = remember { Animatable(0f) }

    // Main zero-audio visual trial loop
    LaunchedEffect(sequence) {
        val total = sequence.trials.size
        for (i in 0 until total) {
            if (finished) break
            currentIndex = i
            tappedThisTrial = false
            lastOutcome = null
            trialStartNs = System.nanoTime()

            val remainingTrials = total - i
            val estSecLeft = ((remainingTrials * totalWindowMs) / 1000L).toInt().coerceAtMost(durationSec)
            onRemainingSecChanged(estSecLeft)

            val rawCell = sequence.trials[i].cellIndex
            activeCell = if (mutator.rotate90Deg) {
                SpatialNBackEngine.rotateCell90Clockwise(rawCell)
            } else rawCell
            axonSound?.play(SoundCue.STIMULUS)

            pulseAlpha.snapTo(1f)
            pulseAlpha.animateTo(
                targetValue = 0.0f,
                animationSpec = tween(durationMillis = stimOnMs.toInt())
            )
            activeCell = -1
            delay(isiMs)

            // Score scorable trial when its response window closes
            val trial = sequence.trials[i]
            if (!trial.isWarmup) {
                val outcome = SpatialNBackEngine.evaluateTrial(trial.isTarget, tappedThisTrial)
                lastOutcome = outcome
                when (outcome) {
                    SpatialTrialOutcome.HIT -> hits++
                    SpatialTrialOutcome.MISS -> {
                        misses++
                        axonSound?.play(SoundCue.MISS)
                        semanticHaptics.play(SemanticHapticType.MISS_OR_ERROR)
                        onEdgePulse(EdgePulseKind.ERROR)
                    }
                    SpatialTrialOutcome.FALSE_ALARM -> falseAlarms++
                    SpatialTrialOutcome.CORRECT_REJECTION -> correctRejections++
                }
            }
        }

        if (!finished) {
            finished = true
            onRemainingSecChanged(0)
            val breakdown = SpatialNBackEngine.computeScore(
                scorableTrials = sequence.scorableCount,
                hits = hits,
                misses = misses,
                falseAlarms = falseAlarms,
                correctRejections = correctRejections,
                hitReactionTimesMs = hitRts.toList()
            )
            onSessionFinished(
                SpatialNBackEngine.buildSessionResult(
                    difficulty = difficulty,
                    durationSec = durationSec,
                    breakdown = breakdown
                )
            )
        }
    }

    val currentTrial = sequence.trials.getOrNull(currentIndex)
    val isWarmup = currentTrial?.isWarmup == true
    val scorableDone = hits + misses + falseAlarms + correctRejections
    val liveBreakdown = remember(scorableDone, hits, misses, falseAlarms, correctRejections) {
        if (scorableDone == 0) null else SpatialNBackEngine.computeScore(
            scorableTrials = scorableDone,
            hits = hits,
            misses = misses,
            falseAlarms = falseAlarms,
            correctRejections = correctRejections,
            hitReactionTimesMs = emptyList()
        )
    }

    val emerald = MaterialTheme.colorScheme.secondary
    val coral = MaterialTheme.colorScheme.error
    val amber = MaterialTheme.colorScheme.tertiary
    val slate = MaterialTheme.colorScheme.onSurfaceVariant
    val cellBaseColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
    val cellBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val activeGlowStroke = remember { Stroke(width = 4f) }
    val baseBorderStroke = remember { Stroke(width = 2f) }
    val cornerRadius = remember { CornerRadius(24f, 24f) }

    val feedbackColor = when (lastOutcome) {
        SpatialTrialOutcome.HIT -> emerald
        SpatialTrialOutcome.FALSE_ALARM -> coral
        SpatialTrialOutcome.MISS -> amber
        SpatialTrialOutcome.CORRECT_REJECTION -> LabCyan
        null -> Color.Transparent
    }
    val feedbackLabel = when (lastOutcome) {
        SpatialTrialOutcome.HIT -> if (isSpanish) "ACIERTO" else "HIT"
        SpatialTrialOutcome.FALSE_ALARM -> if (isSpanish) "FALSA ALARMA" else "FALSE ALARM"
        SpatialTrialOutcome.MISS -> if (isSpanish) "OMISIÓN" else "MISS"
        SpatialTrialOutcome.CORRECT_REJECTION -> if (isSpanish) "RECHAZO OK" else "CR OK"
        null -> ""
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top HUD Strip
        Column(
            modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = LabCyan.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, LabCyan.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = if (isWarmup) {
                            if (isSpanish) "N=$nBack · CALENTAMIENTO" else "N=$nBack · WARM-UP"
                        } else {
                            "N=$nBack"
                        },
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = LabCyan,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }

                Text(
                    text = "${currentIndex + 1} / ${sequence.trials.size}",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isSpanish) "Aciertos $hits · FA $falseAlarms · Omis $misses" else "Hits $hits · FA $falseAlarms · Miss $misses",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontFeatureSettings = "tnum"
                    ),
                    color = slate
                )
                Text(
                    text = liveBreakdown?.let { "${it.accuracyPercent.roundToInt()}%" } ?: "—",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = LabCyan
                )
            }

            if (mutator.rotate90Deg || mutator.highLureDensity) {
                Text(
                    text = buildList {
                        if (mutator.rotate90Deg) add(if (isSpanish) "Rotación 90°" else "90° Rotate")
                        if (mutator.highLureDensity) add(if (isSpanish) "Distractores N±1 altos" else "High N±1 lures")
                    }.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = amber
                )
            }
        }

        // Centered 3x3 Visual Canvas Grid (Zero onDraw allocations)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = if (oneHandedMode) 330.dp else 360.dp)
                .padding(top = if (oneHandedMode) 24.dp else 0.dp)
                .aspectRatio(1f),
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("spatial_nback_grid")
            ) {
                val gap = size.width * 0.045f
                val cellW = (size.width - gap * 2f) / 3f
                val cellH = (size.height - gap * 2f) / 3f
                val pulse = pulseAlpha.value

                for (r in 0 until 3) {
                    for (c in 0 until 3) {
                        val idx = r * 3 + c
                        val left = c * (cellW + gap)
                        val top = r * (cellH + gap)
                        val topLeft = Offset(left, top)
                        val cellSize = Size(cellW, cellH)
                        val isLit = idx == activeCell && pulse > 0.01f

                        drawRoundRect(
                            color = cellBaseColor,
                            topLeft = topLeft,
                            size = cellSize,
                            cornerRadius = cornerRadius
                        )
                        if (isLit) {
                            drawRoundRect(
                                color = LabCyan.copy(alpha = 0.25f + 0.68f * pulse),
                                topLeft = topLeft,
                                size = cellSize,
                                cornerRadius = cornerRadius
                            )
                            drawRoundRect(
                                color = LabCyan.copy(alpha = 0.90f * pulse),
                                topLeft = topLeft,
                                size = cellSize,
                                cornerRadius = cornerRadius,
                                style = activeGlowStroke
                            )
                        } else {
                            drawRoundRect(
                                color = cellBorderColor,
                                topLeft = topLeft,
                                size = cellSize,
                                cornerRadius = cornerRadius,
                                style = baseBorderStroke
                            )
                        }
                    }
                }
            }
        }

        // Bottom Feedback + Single Ergonomic Match Button (>= 56dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .padding(bottom = if (oneHandedMode) 26.dp else 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(modifier = Modifier.height(24.dp), contentAlignment = Alignment.Center) {
                if (feedbackLabel.isNotEmpty()) {
                    Text(
                        text = feedbackLabel,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = feedbackColor
                    )
                }
            }

            Button(
                onClick = {
                    val trial = currentTrial ?: return@Button
                    if (tappedThisTrial || finished || trial.isWarmup) return@Button
                    tappedThisTrial = true
                    val rtMs = (((System.nanoTime() - trialStartNs) / 1_000_000L).toInt()).coerceIn(80, 4000)
                    val immediate = SpatialNBackEngine.evaluateTrial(trial.isTarget, true)
                    lastOutcome = immediate
                    if (immediate == SpatialTrialOutcome.HIT) {
                        hitRts.add(rtMs)
                        axonSound?.play(SoundCue.HIT)
                        semanticHaptics.play(SemanticHapticType.HIT)
                        onEdgePulse(EdgePulseKind.HIT)
                    } else {
                        axonSound?.play(SoundCue.MISS)
                        semanticHaptics.play(SemanticHapticType.MISS_OR_ERROR)
                        onEdgePulse(EdgePulseKind.ERROR)
                    }
                },
                enabled = !isWarmup && !tappedThisTrial && !finished,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = if (oneHandedMode) 72.dp else 60.dp)
                    .testTag("spatial_nback_match_button"),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = LabCyan,
                    contentColor = Color(0xFF031018),
                    disabledContainerColor = LabCyan.copy(alpha = 0.22f),
                    disabledContentColor = Color.White.copy(alpha = 0.45f)
                )
            ) {
                Text(
                    text = if (isSpanish) "COINCIDE ($nBack atrás)" else "MATCH ($nBack-Back)",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                )
            }
        }
    }
}

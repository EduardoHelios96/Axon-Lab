package com.example.games.mentalmath

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.audio.ProceduralAudioEngine
import com.example.core.engine.ModuleDifficultyState
import com.example.core.engine.SemanticHapticType
import com.example.core.engine.SessionResult
import com.example.core.ui.EdgePulseKind
import com.example.core.ui.MetricPill
import com.example.core.ui.rememberSemanticHaptics
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay

@Composable
fun QuantPulseGameScreen(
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
    var problem by remember { mutableStateOf(QuantPulseEngine.generateProblem(difficulty.level)) }
    var questionShownNs by remember { mutableLongStateOf(System.nanoTime()) }
    var totalTrials by remember { mutableIntStateOf(0) }
    var correctTrials by remember { mutableIntStateOf(0) }
    var streak by remember { mutableIntStateOf(0) }
    var remainingSec by remember { mutableIntStateOf(durationSec) }
    var activeTip by remember { mutableStateOf<String?>(null) }
    var magnitudeHint by remember { mutableStateOf<MagnitudeHint?>(null) }
    var lastAnswerCorrect by remember { mutableStateOf<Boolean?>(null) }
    var finished by remember { mutableStateOf(false) }
    var advanceCounter by remember { mutableIntStateOf(0) }
    var awaitingNext by remember { mutableStateOf(false) }

    val responseTimes = remember { mutableStateListOf<Int>() }

    val coral = MaterialTheme.colorScheme.error
    val emerald = MaterialTheme.colorScheme.secondary
    val amber = MaterialTheme.colorScheme.tertiary
    val cyan = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)

    // Cosmetic-only streak flow multiplier pulse (never affects scientific % score)
    val flowMultiplier = when {
        streak >= 8 -> 4
        streak >= 5 -> 3
        streak >= 3 -> 2
        else -> 1
    }
    val pulseScale by animateFloatAsState(
        targetValue = if (lastAnswerCorrect == true && flowMultiplier >= 2) 1.08f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 400f),
        label = "flow_pulse"
    )
    val timerSweep by animateFloatAsState(
        targetValue = ((remainingSec.toFloat() / durationSec.coerceAtLeast(1)).coerceIn(0f, 1f)) * 360f,
        animationSpec = spring(),
        label = "quant_timer_arc"
    )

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
                QuantPulseEngine.buildSessionResult(
                    difficulty = difficulty,
                    durationSec = durationSec,
                    totalTrials = totalTrials,
                    correctTrials = correctTrials,
                    responseTimesMs = responseTimes.toList()
                )
            )
        }
    }

    LaunchedEffect(advanceCounter) {
        if (advanceCounter == 0) return@LaunchedEffect
        val waitMs = if (lastAnswerCorrect == false) 2200L else 280L
        delay(waitMs)
        if (!finished) {
            activeTip = null
            magnitudeHint = null
            lastAnswerCorrect = null
            awaitingNext = false
            problem = QuantPulseEngine.generateProblem(difficulty.level)
            questionShownNs = System.nanoTime()
        }
    }

    fun answer(index: Int) {
        if (finished || awaitingNext) return
        val rt = (((System.nanoTime() - questionShownNs) / 1_000_000L).toInt()).coerceIn(150, 15000)
        responseTimes.add(rt)
        totalTrials++
        val isCorrect = index == problem.correctIndex
        awaitingNext = true
        lastAnswerCorrect = isCorrect
        if (isCorrect) {
            correctTrials++
            streak++
            activeTip = null
            magnitudeHint = null
            audioEngine.playHit()
            semanticHaptics.play(SemanticHapticType.HIT)
            onEdgePulse(EdgePulseKind.HIT)
        } else {
            streak = 0
            activeTip = problem.shortcutTip.resolve(isSpanish)
            magnitudeHint = problem.buildMagnitudeHint(index)
            audioEngine.playMiss()
            semanticHaptics.play(SemanticHapticType.MISS_OR_ERROR)
            onEdgePulse(EdgePulseKind.ERROR)
        }
        advanceCounter++
    }

    val acc = if (totalTrials > 0) (correctTrials * 100) / totalTrials else 100

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top Metrics + Circular Soft-Timer Arc + Cosmetic Flow Badge
        Row(
            modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.size(54.dp), contentAlignment = Alignment.Center) {
                val density = androidx.compose.ui.platform.LocalDensity.current
                val strokePx = remember(density) { with(density) { 5.dp.toPx() } }
                val timerStroke = remember(strokePx) { Stroke(width = strokePx, cap = StrokeCap.Round) }
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val inset = strokePx / 2f
                    val arcSize = Size(size.width - strokePx, size.height - strokePx)
                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = timerStroke
                    )
                    drawArc(
                        color = if (remainingSec <= 10) coral else amber,
                        startAngle = -90f,
                        sweepAngle = timerSweep,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = timerStroke
                    )
                }
                Text(
                    text = "${remainingSec}s",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold
                )
            }
            MetricPill(
                label = if (isSpanish) "PRECISIÓN" else "ACCURACY",
                value = "$acc%",
                accent = if (acc >= 80) emerald else coral,
                modifier = Modifier.weight(1f)
            )
            MetricPill(
                label = if (isSpanish) "FLUJO" else "FLOW",
                value = "×$flowMultiplier",
                accent = amber,
                modifier = Modifier.weight(1f).scale(pulseScale)
            )
            MetricPill(
                label = if (isSpanish) "NIVEL" else "LEVEL",
                value = "L${difficulty.level}",
                accent = cyan,
                modifier = Modifier.weight(1f)
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.84f),
                border = BorderStroke(
                    1.5.dp,
                    when (lastAnswerCorrect) {
                        true -> emerald
                        false -> coral
                        null -> MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
                    }
                )
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = problem.tag.resolve(isSpanish),
                        style = MaterialTheme.typography.labelSmall,
                        color = coral
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = problem.prompt.resolve(isSpanish),
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 28.sp
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Error Feedback: Shortcut Tip + Visual Number-Line / Magnitude Bar (ANS grounding)
            Box(modifier = Modifier.height(112.dp), contentAlignment = Alignment.Center) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = activeTip != null,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = amber.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, amber.copy(alpha = 0.55f))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lightbulb,
                                    contentDescription = null,
                                    tint = amber,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = activeTip.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                            val hint = magnitudeHint
                            if (hint != null) {
                                Column {
                                    Canvas(modifier = Modifier.fillMaxWidth().height(16.dp)) {
                                        val midY = size.height / 2f
                                        drawLine(
                                            color = trackColor,
                                            start = Offset(0f, midY),
                                            end = Offset(size.width, midY),
                                            strokeWidth = 4f,
                                            cap = StrokeCap.Round
                                        )
                                        val ux = hint.userRatio * size.width
                                        val cx = hint.correctRatio * size.width
                                        drawLine(
                                            color = amber.copy(alpha = 0.65f),
                                            start = Offset(ux, midY),
                                            end = Offset(cx, midY),
                                            strokeWidth = 4f
                                        )
                                        drawCircle(color = coral, radius = 6.5f, center = Offset(ux, midY))
                                        drawCircle(color = emerald, radius = 6.5f, center = Offset(cx, midY))
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(hint.minLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            text = if (isSpanish) "● Tú   ● Real" else "● You   ● Target",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = emerald
                                        )
                                        Text(hint.maxLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .padding(bottom = if (oneHandedMode) 26.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val rows = problem.options.chunked(2)
            rows.forEachIndexed { rIdx, rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowItems.forEachIndexed { cIdx, text ->
                        val optionIdx = rIdx * 2 + cIdx
                        val highlightCorrect = awaitingNext && optionIdx == problem.correctIndex
                        Button(
                            onClick = { answer(optionIdx) },
                            modifier = Modifier
                                .weight(1f)
                                .height(if (oneHandedMode) 72.dp else 64.dp)
                                .testTag("quant_option_$optionIdx"),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (highlightCorrect) emerald.copy(alpha = 0.28f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                                contentColor = if (highlightCorrect) emerald else MaterialTheme.colorScheme.onBackground
                            ),
                            border = BorderStroke(
                                1.5.dp,
                                if (highlightCorrect) emerald else coral.copy(alpha = 0.45f)
                            )
                        ) {
                            Text(
                                text = text,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

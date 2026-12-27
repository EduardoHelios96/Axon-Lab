package com.example.games.flanker

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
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
import kotlin.math.roundToInt

@Composable
fun FlankerStroopGameScreen(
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
    var mode by remember {
        mutableStateOf(if (difficulty.level >= 3) FlankerMode.MIXED else FlankerMode.FLANKER)
    }
    var trial by remember { mutableStateOf(FlankerStroopEngine.nextTrial(mode, difficulty.level)) }
    var previousWasStroop by remember { mutableStateOf(trial is ConflictTrial.Stroop) }
    var isSwitchTrial by remember { mutableStateOf(false) }

    var stimulusShownNs by remember { mutableLongStateOf(System.nanoTime()) }
    var totalTrials by remember { mutableIntStateOf(0) }
    var correctTrials by remember { mutableIntStateOf(0) }
    var lastRtMs by remember { mutableIntStateOf(0) }
    var flashState by remember { mutableStateOf<Boolean?>(null) }
    var remainingSec by remember { mutableIntStateOf(durationSec) }
    var finished by remember { mutableStateOf(false) }

    val congruentRts = remember { mutableStateListOf<Int>() }
    val incongruentRts = remember { mutableStateListOf<Int>() }

    val emerald = MaterialTheme.colorScheme.secondary
    val cyan = MaterialTheme.colorScheme.primary
    val coral = MaterialTheme.colorScheme.error
    val amber = MaterialTheme.colorScheme.tertiary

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
                FlankerStroopEngine.buildSessionResult(
                    difficulty = difficulty,
                    durationSec = durationSec,
                    totalTrials = totalTrials,
                    correctTrials = correctTrials,
                    congruentRts = congruentRts.toList(),
                    incongruentRts = incongruentRts.toList()
                )
            )
        }
    }

    LaunchedEffect(flashState) {
        if (flashState != null) {
            delay(190L)
            flashState = null
        }
    }

    fun advanceTrial() {
        val next = FlankerStroopEngine.nextTrial(mode, difficulty.level)
        val nextIsStroop = next is ConflictTrial.Stroop
        isSwitchTrial = (mode == FlankerMode.MIXED) && (nextIsStroop != previousWasStroop)
        previousWasStroop = nextIsStroop
        trial = next
        stimulusShownNs = System.nanoTime()
    }

    fun submitAnswer(isCorrect: Boolean) {
        if (finished) return
        val rtMs = (((System.nanoTime() - stimulusShownNs) / 1_000_000L).toInt()).coerceIn(90, 5000)
        lastRtMs = rtMs
        totalTrials++
        if (isCorrect) {
            correctTrials++
            if (trial.isCongruent) congruentRts.add(rtMs) else incongruentRts.add(rtMs)
            audioEngine.playHit()
            semanticHaptics.play(SemanticHapticType.HIT)
            onEdgePulse(EdgePulseKind.HIT)
            flashState = true
        } else {
            audioEngine.playMiss()
            semanticHaptics.play(SemanticHapticType.MISS_OR_ERROR)
            onEdgePulse(EdgePulseKind.ERROR)
            flashState = false
        }
        advanceTrial()
    }

    val acc = if (totalTrials > 0) (correctTrials * 100) / totalTrials else 100
    val meanCong = if (congruentRts.isNotEmpty()) congruentRts.average().roundToInt() else null
    val meanIncong = if (incongruentRts.isNotEmpty()) incongruentRts.average().roundToInt() else null
    val interferenceMs = FlankerStroopEngine.computeInterferenceMs(congruentRts, incongruentRts)

    // Cue border shifts for Switch Trials (cognitive flexibility) and chromatic hit/miss feedback
    val cardBorder by animateColorAsState(
        targetValue = when {
            flashState == true -> emerald
            flashState == false -> coral
            isSwitchTrial -> amber
            trial is ConflictTrial.Stroop -> cyan.copy(alpha = 0.72f)
            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
        },
        animationSpec = tween(130),
        label = "flanker_border"
    )
    val cardTint by animateColorAsState(
        targetValue = when (flashState) {
            true -> emerald.copy(alpha = 0.14f)
            false -> coral.copy(alpha = 0.16f)
            null -> MaterialTheme.colorScheme.surface.copy(alpha = 0.84f)
        },
        animationSpec = tween(130),
        label = "flanker_tint"
    )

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
                FlankerMode.entries.forEach { m ->
                    val label = when (m) {
                        FlankerMode.FLANKER -> "Flanker"
                        FlankerMode.STROOP -> "Stroop"
                        FlankerMode.MIXED -> if (isSpanish) "Mixto" else "Mixed"
                    }
                    FilterChip(
                        selected = mode == m,
                        onClick = {
                            mode = m
                            val next = FlankerStroopEngine.nextTrial(m, difficulty.level)
                            previousWasStroop = next is ConflictTrial.Stroop
                            isSwitchTrial = false
                            trial = next
                            stimulusShownNs = System.nanoTime()
                        },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = emerald.copy(alpha = 0.22f),
                            selectedLabelColor = emerald
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { (remainingSec.toFloat() / durationSec.coerceAtLeast(1)).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(99.dp)),
                color = emerald,
                trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
            )

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricPill(
                    label = if (isSpanish) "PRECISIÓN" else "ACCURACY",
                    value = "$acc%",
                    accent = if (acc >= 80) emerald else coral,
                    modifier = Modifier.weight(1f)
                )
                MetricPill(
                    label = "RT",
                    value = if (lastRtMs > 0) "${lastRtMs}ms" else "—",
                    accent = cyan,
                    modifier = Modifier.weight(1f)
                )
                MetricPill(
                    label = if (isSpanish) "BRECHA Δ" else "GAP Δ",
                    value = if (interferenceMs != null) "${if (interferenceMs >= 0) "+" else ""}${interferenceMs}ms" else "—",
                    accent = amber,
                    modifier = Modifier.weight(1f)
                )
            }

            // Live Congruent vs Incongruent RT comparison bar
            if (meanCong != null || meanIncong != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isSpanish) "Cong: ${meanCong ?: "—"}ms" else "Cong: ${meanCong ?: "—"}ms",
                            style = MaterialTheme.typography.labelSmall,
                            color = emerald
                        )
                        Text(
                            text = if (isSpanish) "Incong: ${meanIncong ?: "—"}ms" else "Incong: ${meanIncong ?: "—"}ms",
                            style = MaterialTheme.typography.labelSmall,
                            color = coral
                        )
                    }
                }
            }
        }

        // Stimulus Stage with Switch Trial Cue & Chromatic Hit/Miss Feedback
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .height(214.dp),
            shape = RoundedCornerShape(24.dp),
            color = cardTint,
            border = BorderStroke(if (isSwitchTrial) 2.5.dp else 2.dp, cardBorder)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(16.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (isSwitchTrial) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = amber.copy(alpha = 0.2f),
                            border = BorderStroke(1.dp, amber.copy(alpha = 0.7f)),
                            modifier = Modifier.padding(bottom = 10.dp)
                        ) {
                            Text(
                                text = if (isSpanish) "CAMBIO DE REGLA" else "RULE SWITCH",
                                style = MaterialTheme.typography.labelSmall,
                                color = amber,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Text(
                        text = when (trial) {
                            is ConflictTrial.Flanker -> if (isSpanish) "DIRECCIÓN CENTRAL" else "CENTER ARROW"
                            is ConflictTrial.Stroop -> if (isSpanish) "COLOR DE LA TINTA" else "INK COLOR"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSwitchTrial) amber else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    when (val current = trial) {
                        is ConflictTrial.Flanker -> {
                            Text(
                                text = current.displayString,
                                style = MaterialTheme.typography.displayLarge.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 44.sp,
                                    letterSpacing = 2.sp
                                ),
                                color = MaterialTheme.colorScheme.onBackground,
                                textAlign = TextAlign.Center
                            )
                        }
                        is ConflictTrial.Stroop -> {
                            Text(
                                text = current.wordColor.label(isSpanish),
                                style = MaterialTheme.typography.displayLarge.copy(
                                    fontSize = 48.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = Color(current.inkColor.colorHex),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }

        // Fast Bottom Response Pad (>= 60dp targets)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .padding(bottom = if (oneHandedMode) 26.dp else 12.dp)
        ) {
            when (val current = trial) {
                is ConflictTrial.Flanker -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = { submitAnswer(current.targetDirection == ArrowDirection.LEFT) },
                            modifier = Modifier
                                .weight(1f)
                                .height(if (oneHandedMode) 76.dp else 72.dp)
                                .testTag("flanker_left_button"),
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                                contentColor = emerald
                            ),
                            border = BorderStroke(1.5.dp, emerald.copy(alpha = 0.6f))
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                            Spacer(modifier = Modifier.padding(4.dp))
                            Text(if (isSpanish) "IZQ" else "LEFT", style = MaterialTheme.typography.titleMedium)
                        }
                        Button(
                            onClick = { submitAnswer(current.targetDirection == ArrowDirection.RIGHT) },
                            modifier = Modifier
                                .weight(1f)
                                .height(if (oneHandedMode) 76.dp else 72.dp)
                                .testTag("flanker_right_button"),
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                                contentColor = emerald
                            ),
                            border = BorderStroke(1.5.dp, emerald.copy(alpha = 0.6f))
                        ) {
                            Text(if (isSpanish) "DER" else "RIGHT", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.padding(4.dp))
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null)
                        }
                    }
                }
                is ConflictTrial.Stroop -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StroopColor.entries.take(2).forEach { colorOption ->
                                val c = Color(colorOption.colorHex)
                                Button(
                                    onClick = { submitAnswer(colorOption == current.inkColor) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(if (oneHandedMode) 68.dp else 60.dp)
                                        .testTag("stroop_${colorOption.name.lowercase()}_button"),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = c.copy(alpha = 0.20f),
                                        contentColor = c
                                    ),
                                    border = BorderStroke(1.5.dp, c.copy(alpha = 0.72f))
                                ) {
                                    Text(
                                        colorOption.label(isSpanish),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StroopColor.entries.drop(2).forEach { colorOption ->
                                val c = Color(colorOption.colorHex)
                                Button(
                                    onClick = { submitAnswer(colorOption == current.inkColor) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(if (oneHandedMode) 68.dp else 60.dp)
                                        .testTag("stroop_${colorOption.name.lowercase()}_button"),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = c.copy(alpha = 0.20f),
                                        contentColor = c
                                    ),
                                    border = BorderStroke(1.5.dp, c.copy(alpha = 0.72f))
                                ) {
                                    Text(
                                        colorOption.label(isSpanish),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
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

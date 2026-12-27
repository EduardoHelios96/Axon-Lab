package com.example.games.taskswitch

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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import com.example.ui.theme.LabAmber
import com.example.ui.theme.LabCoral
import com.example.ui.theme.LabCyan
import com.example.ui.theme.LabEmerald
import com.example.ui.theme.LabViolet
import kotlinx.coroutines.delay

@Composable
fun TaskSwitchGameScreen(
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
    var ruleSet by remember {
        mutableStateOf(if (difficulty.level >= 3) SwitchRuleSet.NUMBER_LETTER else SwitchRuleSet.COLOR_SHAPE)
    }
    var trial by remember { mutableStateOf(TaskSwitchEngine.nextTrial(ruleSet, null, difficulty.level)) }
    var stimulusShownNs by remember { mutableLongStateOf(System.nanoTime()) }
    var totalTrials by remember { mutableIntStateOf(0) }
    var correctTrials by remember { mutableIntStateOf(0) }
    var lastRtMs by remember { mutableIntStateOf(0) }
    var flashState by remember { mutableStateOf<Boolean?>(null) }
    var remainingSec by remember { mutableIntStateOf(durationSec) }
    var finished by remember { mutableStateOf(false) }

    val repeatRts = remember { mutableStateListOf<Int>() }
    val switchRts = remember { mutableStateListOf<Int>() }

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
                TaskSwitchEngine.buildSessionResult(
                    difficulty = difficulty,
                    durationSec = durationSec,
                    totalTrials = totalTrials,
                    correctTrials = correctTrials,
                    repeatRts = repeatRts.toList(),
                    switchRts = switchRts.toList()
                )
            )
        }
    }

    LaunchedEffect(flashState) {
        if (flashState != null) {
            delay(180L)
            flashState = null
        }
    }

    fun submit(choseLeft: Boolean) {
        if (finished) return
        val rt = (((System.nanoTime() - stimulusShownNs) / 1_000_000L).toInt()).coerceIn(90, 6000)
        lastRtMs = rt
        totalTrials++
        val isCorrect = choseLeft == trial.expectedLeft
        if (isCorrect) {
            correctTrials++
            if (trial.isSwitchTrial) switchRts.add(rt) else repeatRts.add(rt)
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
        trial = TaskSwitchEngine.nextTrial(ruleSet, trial.rule, difficulty.level)
        stimulusShownNs = System.nanoTime()
    }

    val acc = if (totalTrials > 0) (correctTrials * 100) / totalTrials else 100
    val switchCostMs = TaskSwitchEngine.computeSwitchCostMs(repeatRts, switchRts)

    val borderColor by animateColorAsState(
        targetValue = when {
            flashState == true -> LabEmerald
            flashState == false -> LabCoral
            trial.isSwitchTrial -> LabAmber
            else -> LabViolet.copy(alpha = 0.72f)
        },
        animationSpec = tween(130),
        label = "switch_border"
    )
    val bgTint by animateColorAsState(
        targetValue = when (flashState) {
            true -> LabEmerald.copy(alpha = 0.14f)
            false -> LabCoral.copy(alpha = 0.16f)
            null -> MaterialTheme.colorScheme.surface.copy(alpha = 0.84f)
        },
        animationSpec = tween(130),
        label = "switch_bg"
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
                FilterChip(
                    selected = ruleSet == SwitchRuleSet.COLOR_SHAPE,
                    onClick = {
                        ruleSet = SwitchRuleSet.COLOR_SHAPE
                        trial = TaskSwitchEngine.nextTrial(ruleSet, null, difficulty.level)
                        stimulusShownNs = System.nanoTime()
                    },
                    label = { Text(if (isSpanish) "Color / Forma" else "Color / Shape") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = LabViolet.copy(alpha = 0.22f),
                        selectedLabelColor = LabViolet
                    )
                )
                FilterChip(
                    selected = ruleSet == SwitchRuleSet.NUMBER_LETTER,
                    onClick = {
                        ruleSet = SwitchRuleSet.NUMBER_LETTER
                        trial = TaskSwitchEngine.nextTrial(ruleSet, null, difficulty.level)
                        stimulusShownNs = System.nanoTime()
                    },
                    label = { Text(if (isSpanish) "Par / Vocal" else "Parity / Vowel") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = LabViolet.copy(alpha = 0.22f),
                        selectedLabelColor = LabViolet
                    )
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { (remainingSec.toFloat() / durationSec.coerceAtLeast(1)).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)),
                color = LabViolet,
                trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
            )

            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricPill(
                    label = if (isSpanish) "PRECISIÓN" else "ACCURACY",
                    value = "$acc%",
                    accent = if (acc >= 80) LabEmerald else LabCoral,
                    modifier = Modifier.weight(1f)
                )
                MetricPill(
                    label = "RT",
                    value = if (lastRtMs > 0) "${lastRtMs}ms" else "—",
                    accent = LabCyan,
                    modifier = Modifier.weight(1f)
                )
                MetricPill(
                    label = "COST Δ",
                    value = if (switchCostMs != null) "${if (switchCostMs >= 0) "+" else ""}${switchCostMs}ms" else "—",
                    accent = LabAmber,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Stimulus Card with sudden Switch border cue
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .height(220.dp),
            shape = RoundedCornerShape(24.dp),
            color = bgTint,
            border = BorderStroke(if (trial.isSwitchTrial) 3.dp else 1.8.dp, borderColor)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(18.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (trial.isSwitchTrial) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = LabAmber.copy(alpha = 0.20f),
                            border = BorderStroke(1.dp, LabAmber.copy(alpha = 0.75f)),
                            modifier = Modifier.padding(bottom = 10.dp)
                        ) {
                            Text(
                                text = if (isSpanish) "CAMBIO DE REGLA" else "RULE SWITCH",
                                style = MaterialTheme.typography.labelSmall,
                                color = LabAmber,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Text(
                        text = trial.rule.label(isSpanish),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (trial.isSwitchTrial) LabAmber else LabViolet,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = trial.displayText,
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = if (ruleSet == SwitchRuleSet.COLOR_SHAPE) 72.sp else 46.sp
                        ),
                        color = when (ruleSet) {
                            SwitchRuleSet.COLOR_SHAPE -> if (trial.isCyanTint) LabCyan else LabCoral
                            SwitchRuleSet.NUMBER_LETTER -> MaterialTheme.colorScheme.onBackground
                        },
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // Bottom Dual Response Pad
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .padding(bottom = if (oneHandedMode) 26.dp else 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = { submit(choseLeft = true) },
                modifier = Modifier
                    .weight(1f)
                    .height(if (oneHandedMode) 78.dp else 70.dp)
                    .testTag("taskswitch_left_button"),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                    contentColor = LabViolet
                ),
                border = BorderStroke(1.5.dp, LabViolet.copy(alpha = 0.65f))
            ) {
                Text(
                    text = trial.rule.leftLabel(isSpanish),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Button(
                onClick = { submit(choseLeft = false) },
                modifier = Modifier
                    .weight(1f)
                    .height(if (oneHandedMode) 78.dp else 70.dp)
                    .testTag("taskswitch_right_button"),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                    contentColor = LabViolet
                ),
                border = BorderStroke(1.5.dp, LabViolet.copy(alpha = 0.65f))
            ) {
                Text(
                    text = trial.rule.rightLabel(isSpanish),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

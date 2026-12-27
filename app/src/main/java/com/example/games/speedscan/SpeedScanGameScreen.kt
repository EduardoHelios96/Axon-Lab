package com.example.games.speedscan

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChangeHistory
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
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
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private enum class ScanPhase { FIXATE, FLASH, MASK, PICK_CENTER, PICK_SECTOR, FEEDBACK }
private const val MASK_GRID = 12

@Composable
fun SpeedScanGameScreen(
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
    var currentExposureMs by remember { mutableIntStateOf(difficulty.exposureMs.coerceIn(65, 700)) }
    var trial by remember { mutableStateOf(SpeedScanEngine.nextTrial(currentExposureMs)) }
    var revealSector by remember { mutableIntStateOf(trial.peripheralSector) }
    var phase by remember { mutableStateOf(ScanPhase.FIXATE) }
    var selectedCenter by remember { mutableStateOf<CenterTarget?>(null) }
    var lastTrialCorrect by remember { mutableStateOf<Boolean?>(null) }
    var totalTrials by remember { mutableIntStateOf(0) }
    var correctTrials by remember { mutableIntStateOf(0) }
    var remainingSec by remember { mutableIntStateOf(durationSec) }
    var trialTrigger by remember { mutableIntStateOf(0) }
    var finished by remember { mutableStateOf(false) }

    val amber = MaterialTheme.colorScheme.tertiary
    val cyan = MaterialTheme.colorScheme.primary
    val emerald = MaterialTheme.colorScheme.secondary
    val coral = MaterialTheme.colorScheme.error
    val outline = MaterialTheme.colorScheme.outline
    val gridColor = remember(outline) { outline.copy(alpha = 0.5f) }
    val ringColorInner = remember(gridColor) { gridColor.copy(alpha = 0.25f) }
    val ringColorMid = remember(gridColor) { gridColor.copy(alpha = 0.40f) }
    val ringColorMain = remember(gridColor) { gridColor.copy(alpha = 0.65f) }
    val spokeColor = remember(gridColor) { gridColor.copy(alpha = 0.34f) }
    val fixateHalo = remember(cyan) { cyan.copy(alpha = 0.14f) }
    val idleHalo = remember(cyan) { cyan.copy(alpha = 0.22f) }
    val targetHalo = remember(amber) { amber.copy(alpha = 0.34f) }
    val emeraldHalo = remember(emerald) { emerald.copy(alpha = 0.32f) }
    val coralHalo = remember(coral) { coral.copy(alpha = 0.32f) }
    val ringStrokeThin = remember { Stroke(width = 1.2f) }
    val ringStrokeMid = remember { Stroke(width = 1.4f) }
    val ringStrokeMain = remember { Stroke(width = 2.0f) }
    val carRingStroke = remember { Stroke(width = 9f) }
    val pulseStroke = remember { Stroke(width = 3.5f) }
    val diamondPath = remember { Path() }

    // Pre-allocated UFOV visual noise mask buffer (prevents retinal afterimage; zero onDraw allocations)
    val maskAlphaGrid = remember { FloatArray(MASK_GRID * MASK_GRID) }
    val maskDarkColor = remember { Color(0xFF1F2B48) }
    val maskLightColor = remember { Color(0xFF64748B) }

    val feedbackPulse by animateFloatAsState(
        targetValue = if (phase == ScanPhase.FEEDBACK) 1f else 0f,
        animationSpec = tween(durationMillis = 280),
        label = "sector_reveal_pulse"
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
                SpeedScanEngine.buildSessionResult(
                    difficulty = difficulty,
                    durationSec = durationSec,
                    totalTrials = totalTrials,
                    correctTrials = correctTrials,
                    endExposureMs = currentExposureMs
                )
            )
        }
    }

    LaunchedEffect(trialTrigger) {
        if (finished) return@LaunchedEffect
        // Populate noise mask deterministically per trial before MASK phase
        for (i in maskAlphaGrid.indices) {
            maskAlphaGrid[i] = Random.nextFloat()
        }
        phase = ScanPhase.FIXATE
        selectedCenter = null
        lastTrialCorrect = null
        delay(450L)
        phase = ScanPhase.FLASH
        audioEngine.playFlash()
        delay(trial.exposureMs.toLong())
        phase = ScanPhase.MASK
        delay(230L)
        phase = ScanPhase.PICK_CENTER
    }

    val sectorAngles = remember {
        DoubleArray(SpeedScanEngine.SECTOR_COUNT) { idx ->
            -PI / 2.0 + idx * (2.0 * PI / SpeedScanEngine.SECTOR_COUNT)
        }
    }

    val acc = if (totalTrials > 0) (correctTrials * 100) / totalTrials else 100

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
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricPill(
                    label = if (isSpanish) "EXPOSICIÓN" else "EXPOSURE",
                    value = "${currentExposureMs}ms",
                    accent = amber,
                    modifier = Modifier.weight(1f)
                )
                MetricPill(
                    label = if (isSpanish) "ENSAYOS" else "TRIALS",
                    value = "$totalTrials",
                    accent = cyan,
                    modifier = Modifier.weight(1f)
                )
                MetricPill(
                    label = if (isSpanish) "PRECISIÓN" else "ACCURACY",
                    value = "$acc%",
                    accent = if (acc >= 80) emerald else coral,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { (remainingSec.toFloat() / durationSec.coerceAtLeast(1)).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(99.dp)),
                color = amber,
                trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = when (phase) {
                    ScanPhase.FIXATE -> if (isSpanish) "Fija la mirada en el centro..." else "Fixate on the center..."
                    ScanPhase.FLASH -> if (isSpanish) "¡Observa!" else "Watch!"
                    ScanPhase.MASK -> "..."
                    ScanPhase.PICK_CENTER -> if (isSpanish) "1) ¿Qué símbolo viste en el centro?" else "1) Which center symbol flashed?"
                    ScanPhase.PICK_SECTOR -> if (isSpanish) "2) Toca el sector periférico" else "2) Tap the peripheral sector"
                    ScanPhase.FEEDBACK -> if (lastTrialCorrect == true) {
                        if (isSpanish) "Correcto — más rápido" else "Correct — speeding up"
                    } else {
                        if (isSpanish) "Reajustando exposición" else "Adjusting exposure"
                    }
                },
                style = MaterialTheme.typography.titleMedium,
                color = when (phase) {
                    ScanPhase.FEEDBACK -> if (lastTrialCorrect == true) emerald else coral
                    ScanPhase.PICK_SECTOR -> amber
                    else -> MaterialTheme.colorScheme.onBackground
                }
            )
        }

        // UFOV Radial Stage with Concentric Reticle & Random Visual Noise Mask
        BoxWithConstraints(
            modifier = Modifier
                .size(300.dp)
                .padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            val stageRadiusPx = constraints.maxWidth / 2f
            val peripheralRadiusPx = stageRadiusPx * 0.72f

            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val ringR = size.minDimension * 0.36f

                // Concentric UFOV reticle rings
                drawCircle(color = ringColorInner, radius = ringR * 0.42f, center = Offset(cx, cy), style = ringStrokeThin)
                drawCircle(color = ringColorMid, radius = ringR * 0.72f, center = Offset(cx, cy), style = ringStrokeMid)
                drawCircle(color = ringColorMain, radius = ringR, center = Offset(cx, cy), style = ringStrokeMain)
                drawCircle(color = ringColorInner, radius = ringR * 1.24f, center = Offset(cx, cy), style = ringStrokeThin)

                // Radial spokes
                for (i in 0 until SpeedScanEngine.SECTOR_COUNT) {
                    val ang = sectorAngles[i]
                    drawLine(
                        color = spokeColor,
                        start = Offset(cx, cy),
                        end = Offset(cx + (cos(ang) * ringR * 1.18f).toFloat(), cy + (sin(ang) * ringR * 1.18f).toFloat()),
                        strokeWidth = 1.2f
                    )
                }

                when (phase) {
                    ScanPhase.FIXATE -> {
                        drawCircle(color = fixateHalo, radius = 26f, center = Offset(cx, cy))
                        drawLine(color = cyan, start = Offset(cx - 14f, cy), end = Offset(cx + 14f, cy), strokeWidth = 3f)
                        drawLine(color = cyan, start = Offset(cx, cy - 14f), end = Offset(cx, cy + 14f), strokeWidth = 3f)
                    }
                    ScanPhase.FLASH -> {
                        if (trial.centerTarget == CenterTarget.CAR) {
                            diamondPath.reset()
                            diamondPath.moveTo(cx, cy - 26f)
                            diamondPath.lineTo(cx + 26f, cy)
                            diamondPath.lineTo(cx, cy + 26f)
                            diamondPath.lineTo(cx - 26f, cy)
                            diamondPath.close()
                            drawPath(diamondPath, color = cyan)
                        } else {
                            drawCircle(color = cyan, radius = 24f, center = Offset(cx, cy), style = carRingStroke)
                        }
                        val ang = sectorAngles[trial.peripheralSector]
                        val px = cx + (cos(ang) * ringR).toFloat()
                        val py = cy + (sin(ang) * ringR).toFloat()
                        drawCircle(color = targetHalo, radius = 34f, center = Offset(px, py))
                        drawCircle(color = amber, radius = 19f, center = Offset(px, py))
                    }
                    ScanPhase.MASK -> {
                        // True random visual noise mask grid to prevent retinal afterimage
                        val cellW = size.width / MASK_GRID
                        val cellH = size.height / MASK_GRID
                        for (r in 0 until MASK_GRID) {
                            for (c in 0 until MASK_GRID) {
                                val v = maskAlphaGrid[r * MASK_GRID + c]
                                val cellColor = if (v > 0.52f) maskLightColor else maskDarkColor
                                drawRect(
                                    color = cellColor.copy(alpha = 0.25f + v * 0.55f),
                                    topLeft = Offset(c * cellW, r * cellH),
                                    size = Size(cellW + 0.5f, cellH + 0.5f)
                                )
                            }
                        }
                    }
                    ScanPhase.FEEDBACK -> {
                        val ang = sectorAngles[revealSector]
                        val px = cx + (cos(ang) * ringR).toFloat()
                        val py = cy + (sin(ang) * ringR).toFloat()
                        val ok = lastTrialCorrect == true
                        val c = if (ok) emerald else coral
                        drawCircle(
                            color = c.copy(alpha = (1f - feedbackPulse * 0.5f) * 0.42f),
                            radius = 22f + feedbackPulse * 28f,
                            center = Offset(px, py),
                            style = pulseStroke
                        )
                        drawCircle(color = if (ok) emeraldHalo else coralHalo, radius = 26f, center = Offset(px, py))
                        drawCircle(color = c, radius = 14f, center = Offset(px, py))
                    }
                    else -> {
                        drawCircle(color = idleHalo, radius = 10f, center = Offset(cx, cy))
                    }
                }
            }

            if (phase == ScanPhase.PICK_SECTOR) {
                for (i in 0 until SpeedScanEngine.SECTOR_COUNT) {
                    val ang = sectorAngles[i]
                    val dx = (cos(ang) * peripheralRadiusPx).roundToInt()
                    val dy = (sin(ang) * peripheralRadiusPx).roundToInt()
                    Surface(
                        modifier = Modifier
                            .offset { IntOffset(dx, dy) }
                            .size(50.dp)
                            .clip(CircleShape)
                            .semantics {
                                contentDescription = if (isSpanish) "Sector ${i + 1}" else "Sector ${i + 1}"
                            }
                            .testTag("speed_sector_$i")
                            .clickable {
                                revealSector = trial.peripheralSector
                                val bothCorrect = (selectedCenter == trial.centerTarget) && (i == trial.peripheralSector)
                                totalTrials++
                                if (bothCorrect) {
                                    correctTrials++
                                    audioEngine.playHit()
                                    semanticHaptics.play(SemanticHapticType.HIT)
                                    onEdgePulse(EdgePulseKind.HIT)
                                    currentExposureMs = (currentExposureMs - 25)
                                        .coerceAtLeast(AdaptiveDifficultyEngine.SPEED_SCAN_MIN_EXPOSURE_MS)
                                } else {
                                    audioEngine.playMiss()
                                    semanticHaptics.play(SemanticHapticType.MISS_OR_ERROR)
                                    onEdgePulse(EdgePulseKind.ERROR)
                                    currentExposureMs = (currentExposureMs + 35)
                                        .coerceAtMost(AdaptiveDifficultyEngine.SPEED_SCAN_MAX_EXPOSURE_MS)
                                }
                                lastTrialCorrect = bothCorrect
                                phase = ScanPhase.FEEDBACK
                                trial = SpeedScanEngine.nextTrial(currentExposureMs)
                                trialTrigger++
                            },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.88f),
                        border = BorderStroke(1.5.dp, amber.copy(alpha = 0.72f))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "${i + 1}",
                                style = MaterialTheme.typography.labelMedium,
                                color = amber,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .padding(bottom = if (oneHandedMode) 26.dp else 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CenterTarget.entries.forEach { target ->
                val isSelected = selectedCenter == target
                Button(
                    onClick = {
                        if (phase == ScanPhase.PICK_CENTER) {
                            selectedCenter = target
                            audioEngine.playTick()
                            semanticHaptics.play(SemanticHapticType.TICK)
                            phase = ScanPhase.PICK_SECTOR
                        }
                    },
                    enabled = phase == ScanPhase.PICK_CENTER || isSelected,
                    modifier = Modifier
                        .weight(1f)
                        .height(if (oneHandedMode) 72.dp else 64.dp)
                        .testTag("speed_center_${target.name.lowercase()}"),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSelected) cyan else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                        contentColor = if (isSelected) MaterialTheme.colorScheme.background else cyan,
                        disabledContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                    ),
                    border = BorderStroke(1.5.dp, cyan.copy(alpha = if (phase == ScanPhase.PICK_CENTER || isSelected) 0.7f else 0.2f))
                ) {
                    Icon(
                        imageVector = if (target == CenterTarget.CAR) Icons.Rounded.ChangeHistory else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = target.label(isSpanish),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

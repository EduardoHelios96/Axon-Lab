package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.core.audio.ProceduralAudioEngine
import com.example.core.engine.AxonRank
import com.example.core.engine.CognitiveGameModule
import com.example.core.engine.DailyWorkoutSummary
import com.example.core.engine.LabRegistry
import com.example.core.engine.ModuleDifficultyState
import com.example.core.engine.SdtBias
import com.example.core.engine.SdtEngine
import com.example.core.engine.SemanticHapticType
import com.example.core.engine.SessionContext
import com.example.core.engine.SessionResult
import com.example.core.ui.ContextStrip
import com.example.core.ui.EdgeFeedbackPulse
import com.example.core.ui.EdgePulseEvent
import com.example.core.ui.EdgePulseKind
import com.example.core.ui.InteractiveTutorialCard
import com.example.core.ui.LabSurfaceCard
import com.example.core.ui.MetricPill
import com.example.core.ui.ProtocolHeaderBar
import com.example.core.ui.RankChip
import com.example.core.ui.ScoreProgressRing
import com.example.core.ui.accentColor
import com.example.core.ui.rememberSemanticHaptics
import com.example.games.corsi.CorsiSpanGameScreen
import com.example.games.flanker.FlankerStroopGameScreen
import com.example.games.mentalmath.QuantPulseGameScreen
import com.example.games.spatialnback.SpatialNBackGameScreen
import com.example.games.speedscan.SpeedScanGameScreen
import com.example.games.taskswitch.TaskSwitchGameScreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.util.Locale
import kotlin.math.roundToInt

private enum class SessionStage { PRE_CHECK, TUTORIAL, RUNNING, SUMMARY }

data class SessionOutcomeUi(
    val result: SessionResult,
    val newDifficulty: ModuleDifficultyState,
    val newGlobalScore: Double,
    val newRank: AxonRank,
    val previousRank: AxonRank,
    val weeklyDeltaPercent: Double,
    val workoutSummary: DailyWorkoutSummary? = null
)

@Composable
fun SessionScreen(
    module: CognitiveGameModule,
    difficulty: ModuleDifficultyState,
    durationSec: Int,
    showTutorialFirst: Boolean,
    soundEnabled: Boolean,
    hapticsEnabled: Boolean = true,
    zeroDistractionEnabled: Boolean = true,
    isSpanish: Boolean,
    audioEngine: ProceduralAudioEngine,
    queueStepIndex: Int?,
    queueTotal: Int?,
    onToggleMute: () -> Unit,
    onCommitResult: (CognitiveGameModule, ModuleDifficultyState, SessionResult) -> SessionOutcomeUi,
    onAdvanceOrClose: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    preSessionCheckEnabled: Boolean = false,
    onSessionContextSelected: (SessionContext?) -> Unit = {},
    visualEdgePulseEnabled: Boolean = true,
    oneHandedModeEnabled: Boolean = false
) {
    BackHandler { onExit() }
    val semanticHaptics = rememberSemanticHaptics(hapticsEnabled)
    var pulseEvent by remember { mutableStateOf<EdgePulseEvent?>(null) }
    var pulseSeq by remember { mutableIntStateOf(0) }
    val fireEdgePulse: (EdgePulseKind) -> Unit = { kind ->
        pulseSeq++
        pulseEvent = EdgePulseEvent(id = pulseSeq.toLong(), kind = kind)
    }

    var stage by remember(module.id, queueStepIndex) {
        mutableStateOf(
            when {
                preSessionCheckEnabled -> SessionStage.PRE_CHECK
                showTutorialFirst -> SessionStage.TUTORIAL
                else -> SessionStage.RUNNING
            }
        )
    }
    var remainingSec by remember(module.id, queueStepIndex) { mutableIntStateOf(durationSec) }
    var outcome by remember(module.id, queueStepIndex) { mutableStateOf<SessionOutcomeUi?>(null) }

    val view = LocalView.current
    DisposableEffect(stage, zeroDistractionEnabled, view) {
        if (stage != SessionStage.RUNNING || !zeroDistractionEnabled) {
            return@DisposableEffect onDispose { }
        }
        val activity = view.context.findActivity()
        val window = activity?.window
        val hadKeepScreenOn = window != null &&
            (window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0
        val previousOrientation = activity?.requestedOrientation
        val insetsController = window?.let { WindowCompat.getInsetsController(it, view) }
        val previousBehavior = insetsController?.systemBarsBehavior

        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        insetsController?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insetsController?.hide(WindowInsetsCompat.Type.statusBars())
        activity?.let { act ->
            runCatching { act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        }

        onDispose {
            if (!hadKeepScreenOn) {
                window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            if (previousBehavior != null) {
                insetsController.systemBarsBehavior = previousBehavior
            }
            insetsController?.show(WindowInsetsCompat.Type.statusBars())
            if (previousOrientation != null) {
                runCatching { activity.requestedOrientation = previousOrientation }
            }
        }
    }

    val accent = module.domain.accentColor()
    val levelBadge = when (module.id) {
        LabRegistry.ID_SPATIAL_N_BACK -> "N=${difficulty.nBack}"
        LabRegistry.ID_SPEED_SCAN -> "${difficulty.exposureMs}ms"
        LabRegistry.ID_CORSI_SPAN -> "S=${difficulty.corsiSpan}"
        else -> "L${difficulty.level}"
    }

    EdgeFeedbackPulse(
        event = pulseEvent,
        enabled = visualEdgePulseEnabled,
        modifier = modifier.fillMaxSize()
    ) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ProtocolHeaderBar(
            title = module.name.resolve(isSpanish),
            badge = if (queueStepIndex != null && queueTotal != null) {
                "${queueStepIndex + 1}/$queueTotal • $levelBadge"
            } else levelBadge,
            remainingSec = remainingSec,
            accentColor = accent,
            soundMuted = !soundEnabled,
            onToggleMute = onToggleMute,
            onExit = onExit,
            muteIcon = Icons.AutoMirrored.Rounded.VolumeOff,
            unmuteIcon = Icons.AutoMirrored.Rounded.VolumeUp,
            isSpanish = isSpanish
        )

        AnimatedContent(
            targetState = stage,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "session_stage",
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) { currentStage ->
            when (currentStage) {
                SessionStage.PRE_CHECK -> {
                    val nextStage = if (showTutorialFirst) SessionStage.TUTORIAL else SessionStage.RUNNING
                    Box(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        ContextStrip(
                            isSpanish = isSpanish,
                            onContinue = { ctx ->
                                audioEngine.playTick()
                                onSessionContextSelected(ctx)
                                stage = nextStage
                            },
                            onSkip = {
                                audioEngine.playTick()
                                onSessionContextSelected(null)
                                stage = nextStage
                            },
                            modifier = Modifier.widthIn(max = 520.dp)
                        )
                    }
                }

                SessionStage.TUTORIAL -> {
                    Box(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier.widthIn(max = 520.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            InteractiveTutorialCard(
                                module = module,
                                levelText = levelBadge,
                                durationSec = durationSec,
                                isSpanish = isSpanish,
                                onStart = {
                                    audioEngine.playTick()
                                    stage = SessionStage.RUNNING
                                }
                            )
                        }
                    }
                }

                SessionStage.RUNNING -> {
                    val onDone: (SessionResult) -> Unit = { res ->
                        val computed = onCommitResult(module, difficulty, res)
                        outcome = computed
                        if (computed.newRank.ordinal > computed.previousRank.ordinal) {
                            audioEngine.playLevelUp()
                            semanticHaptics.play(SemanticHapticType.LEVEL_UP)
                            fireEdgePulse(EdgePulseKind.LEVEL_UP)
                        } else {
                            audioEngine.playHit()
                            semanticHaptics.play(SemanticHapticType.HIT)
                            fireEdgePulse(EdgePulseKind.HIT)
                        }
                        stage = SessionStage.SUMMARY
                    }
                    when (module.id) {
                        LabRegistry.ID_SPATIAL_N_BACK -> SpatialNBackGameScreen(
                            difficulty = difficulty,
                            durationSec = durationSec,
                            isSpanish = isSpanish,
                            onRemainingSecChanged = { remainingSec = it },
                            onSessionFinished = onDone,
                            hapticsEnabled = hapticsEnabled,
                            oneHandedMode = oneHandedModeEnabled,
                            onEdgePulse = fireEdgePulse
                        )
                        LabRegistry.ID_FLANKER_STROOP -> FlankerStroopGameScreen(
                            difficulty = difficulty,
                            durationSec = durationSec,
                            isSpanish = isSpanish,
                            audioEngine = audioEngine,
                            onRemainingSecChanged = { remainingSec = it },
                            onSessionFinished = onDone,
                            hapticsEnabled = hapticsEnabled,
                            oneHandedMode = oneHandedModeEnabled,
                            onEdgePulse = fireEdgePulse
                        )
                        LabRegistry.ID_SPEED_SCAN -> SpeedScanGameScreen(
                            difficulty = difficulty,
                            durationSec = durationSec,
                            isSpanish = isSpanish,
                            audioEngine = audioEngine,
                            onRemainingSecChanged = { remainingSec = it },
                            onSessionFinished = onDone,
                            hapticsEnabled = hapticsEnabled,
                            oneHandedMode = oneHandedModeEnabled,
                            onEdgePulse = fireEdgePulse
                        )
                        LabRegistry.ID_QUANT_PULSE -> QuantPulseGameScreen(
                            difficulty = difficulty,
                            durationSec = durationSec,
                            isSpanish = isSpanish,
                            audioEngine = audioEngine,
                            onRemainingSecChanged = { remainingSec = it },
                            onSessionFinished = onDone,
                            hapticsEnabled = hapticsEnabled,
                            oneHandedMode = oneHandedModeEnabled,
                            onEdgePulse = fireEdgePulse
                        )
                        LabRegistry.ID_TASK_SWITCH -> TaskSwitchGameScreen(
                            difficulty = difficulty,
                            durationSec = durationSec,
                            isSpanish = isSpanish,
                            audioEngine = audioEngine,
                            onRemainingSecChanged = { remainingSec = it },
                            onSessionFinished = onDone,
                            hapticsEnabled = hapticsEnabled,
                            oneHandedMode = oneHandedModeEnabled,
                            onEdgePulse = fireEdgePulse
                        )
                        LabRegistry.ID_CORSI_SPAN -> CorsiSpanGameScreen(
                            difficulty = difficulty,
                            durationSec = durationSec,
                            isSpanish = isSpanish,
                            audioEngine = audioEngine,
                            onRemainingSecChanged = { remainingSec = it },
                            onSessionFinished = onDone,
                            hapticsEnabled = hapticsEnabled,
                            oneHandedMode = oneHandedModeEnabled,
                            onEdgePulse = fireEdgePulse
                        )
                    }
                }

                SessionStage.SUMMARY -> {
                    val data = outcome
                    if (data != null) {
                        val hasNextInQueue = queueStepIndex != null && queueTotal != null && queueStepIndex < queueTotal - 1
                        SessionSummaryContent(
                            module = module,
                            outcome = data,
                            isSpanish = isSpanish,
                            hasNextInQueue = hasNextInQueue,
                            onPrimaryAction = onAdvanceOrClose,
                            onExit = onExit
                        )
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun SessionSummaryContent(
    module: CognitiveGameModule,
    outcome: SessionOutcomeUi,
    isSpanish: Boolean,
    hasNextInQueue: Boolean,
    onPrimaryAction: () -> Unit,
    onExit: () -> Unit
) {
    val accent = module.domain.accentColor()
    val rankedUp = outcome.newRank.ordinal > outcome.previousRank.ordinal
    val res = outcome.result
    val deltaRounded = outcome.weeklyDeltaPercent.roundToInt()
    val levelTransition = when (module.id) {
        LabRegistry.ID_SPATIAL_N_BACK -> "N=${res.startLevel} → N=${outcome.newDifficulty.nBack}"
        LabRegistry.ID_SPEED_SCAN -> "${outcome.newDifficulty.exposureMs}ms"
        LabRegistry.ID_CORSI_SPAN -> "S=${res.startLevel} → S=${outcome.newDifficulty.corsiSpan}"
        else -> "L${res.startLevel} → L${outcome.newDifficulty.level}"
    }

    Box(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (rankedUp) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(outcome.newRank.colorHex).copy(alpha = 0.16f),
                    border = BorderStroke(1.5.dp, Color(outcome.newRank.colorHex).copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.TrendingUp,
                            contentDescription = null,
                            tint = Color(outcome.newRank.colorHex),
                            modifier = Modifier.size(28.dp)
                        )
                        Column {
                            Text(
                                text = if (isSpanish) "¡Nuevo rango alcanzado!" else "New rank unlocked!",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color(outcome.newRank.colorHex),
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isSpanish) {
                                    "${outcome.newRank.title(true)} • ${if (deltaRounded >= 0) "+" else ""}$deltaRounded% vs semana anterior"
                                } else {
                                    "${outcome.newRank.title(false)} • ${if (deltaRounded >= 0) "+" else ""}$deltaRounded% vs last week"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }
            }

            LabSurfaceCard(borderColor = accent.copy(alpha = 0.5f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                            Text(
                                text = if (isSpanish) "Sesión completada" else "Session complete",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        RankChip(rank = outcome.newRank, isSpanish = isSpanish)
                    }
                    ScoreProgressRing(
                        percent = res.rawScorePercent,
                        accentColor = accent,
                        ringSize = 96.dp,
                        strokeWidth = 8.dp,
                        subtitle = if (isSpanish) "SESIÓN" else "SCORE"
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricPill(
                        label = if (isSpanish) "PRECISIÓN" else "ACCURACY",
                        value = "${res.accuracyPercent.roundToInt()}%",
                        accent = accent,
                        modifier = Modifier.weight(1f)
                    )
                    MetricPill(
                        label = if (isSpanish) "ESCALERA" else "STAIRCASE",
                        value = levelTransition,
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    MetricPill(
                        label = when {
                            res.interferenceMs != null -> if (isSpanish) "COSTE" else "COST"
                            res.meanReactionMs != null -> "MS"
                            else -> if (isSpanish) "ENSAYOS" else "TRIALS"
                        },
                        value = when {
                            res.interferenceMs != null -> "${if (res.interferenceMs >= 0) "+" else ""}${res.interferenceMs}ms"
                            res.meanReactionMs != null -> "${res.meanReactionMs}ms"
                            else -> "${res.trialsCompleted}"
                        },
                        accent = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                val sdtResult = remember(res, isSpanish) { SdtEngine.fromSession(res, isSpanish) }
                if (sdtResult != null && sdtResult.isValid) {
                    val biasColor = when (sdtResult.bias) {
                        SdtBias.LIBERAL -> MaterialTheme.colorScheme.error
                        SdtBias.CONSERVATIVE -> MaterialTheme.colorScheme.tertiary
                        SdtBias.NEUTRAL -> MaterialTheme.colorScheme.secondary
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth().testTag("session_sdt_summary_card")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = String.format(Locale.US, "d' = %.2f  ·  c = %+.2f", sdtResult.dPrime, sdtResult.criterion),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = accent,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = biasColor.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, biasColor.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    text = sdtResult.localizedBias(isSpanish),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = biasColor,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isSpanish) "Índice Global AXON (EMA)" else "Global AXON Index (EMA)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${outcome.newGlobalScore.roundToInt()}% (${if (deltaRounded >= 0) "+" else ""}$deltaRounded%)",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }

            // Compact Post-Workout Summary Card (shown after completing the 3-session Daily Protocol)
            val summary = outcome.workoutSummary
            if (summary != null && summary.deltas.isNotEmpty()) {
                val emerald = MaterialTheme.colorScheme.secondary
                val cyan = MaterialTheme.colorScheme.primary
                val coral = MaterialTheme.colorScheme.error
                LabSurfaceCard(
                    modifier = Modifier.fillMaxWidth().testTag("post_workout_summary_card"),
                    borderColor = emerald.copy(alpha = 0.55f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isSpanish) "RESUMEN POST-ENTRENO (5 MIN)" else "POST-WORKOUT SUMMARY (5 MIN)",
                            style = MaterialTheme.typography.labelSmall,
                            color = emerald,
                            fontWeight = FontWeight.Bold
                        )
                        val avgRtDelta = summary.avgDeltaRtMs
                        if (avgRtDelta != null) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = (if (avgRtDelta <= 0) emerald else coral).copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "Δ RT ${if (avgRtDelta > 0) "+" else ""}${avgRtDelta}ms",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (avgRtDelta <= 0) emerald else coral,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        summary.deltas.forEach { d ->
                            val prevPct = d.prevEma.roundToInt()
                            val newPct = d.newEma.roundToInt()
                            val deltaPct = newPct - prevPct
                            val badgeColor = if (deltaPct >= 0) emerald else coral
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = d.domain.code,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = d.domain.accentColor(),
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "$prevPct% → $newPct%",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = badgeColor.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "${if (deltaPct >= 0) "+" else ""}$deltaPct%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = badgeColor,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = cyan.copy(alpha = 0.10f)
                    ) {
                        Text(
                            text = if (isSpanish) summary.tipEs else summary.tipEn,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            Button(
                onClick = onPrimaryAction,
                modifier = Modifier.fillMaxWidth().height(54.dp).testTag("session_continue_button"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = MaterialTheme.colorScheme.background)
            ) {
                Text(
                    text = when {
                        hasNextInQueue && isSpanish -> "Siguiente protocolo"
                        hasNextInQueue -> "Next protocol"
                        isSpanish -> "Volver al panel"
                        else -> "Back to dashboard"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null)
            }

            if (hasNextInQueue) {
                OutlinedButton(
                    onClick = onExit,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(if (isSpanish) "Finalizar rutina" else "End routine")
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

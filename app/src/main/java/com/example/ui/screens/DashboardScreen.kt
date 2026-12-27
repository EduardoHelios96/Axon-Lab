package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.heightIn
import com.example.core.audio.LocalAxonSound
import com.example.core.audio.SoundCue
import com.example.core.data.UserLabState
import com.example.core.engine.BlindSpot
import com.example.core.engine.CalibrationEngine
import com.example.core.engine.ChronotypeAnalyzer
import com.example.core.engine.CognitiveDomain
import com.example.core.engine.CognitiveGameModule
import com.example.core.engine.DailyComposerEngine
import com.example.core.engine.LabRegistry
import com.example.core.engine.MasteryScheduler
import com.example.core.engine.MutatorEngine
import com.example.core.engine.SessionPreset
import com.example.core.engine.StemProgressEngine
import com.example.core.engine.TelemetryEngine
import java.util.Calendar
import com.example.core.ui.BrainEvolutionView
import com.example.core.ui.CalibrationCard
import com.example.core.ui.ChronotypeCard
import com.example.core.ui.CognitiveRadarChart
import com.example.core.ui.DailyStreakPill
import com.example.core.ui.LabMetricsSheet
import com.example.core.ui.LabSurfaceCard
import com.example.core.ui.MutatorBadge
import com.example.core.ui.RankChip
import com.example.core.ui.ScoreProgressRing
import com.example.core.ui.TelemetrySparklineCard
import com.example.core.ui.accentColor
import com.example.core.ui.icon
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.roundToInt

@Composable
fun DashboardScreen(
    state: UserLabState,
    onStartModule: (CognitiveGameModule) -> Unit,
    onStartDailyRoutine: () -> Unit,
    modifier: Modifier = Modifier,
    onStartRoulette: () -> Unit = {},
    onOpenBlindSpot: (BlindSpot?) -> Unit = {},
    onOpenVault: () -> Unit = {},
    selectedPreset: SessionPreset = SessionPreset.DAILY_5M,
    onSelectPreset: (SessionPreset) -> Unit = {},
    onStartPreset: (SessionPreset) -> Unit = {}
) {
    val axonSound = LocalAxonSound.current
    val isSpanish = state.language.isSpanish
    val nowMs = remember(state.sessions.size, state.calibrationRecords.size) { System.currentTimeMillis() }
    val nowHour = remember(state.sessions.size) { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val snapshot = remember(state.sessions) { state.snapshot(nowMs) }
    val telemetry = remember(state.sessions) { TelemetryEngine.buildSevenDaySeries(state.sessions, nowMs) }
    val fatigue = remember(state.sessions) { TelemetryEngine.evaluateFatigue(state.sessions, nowMs) }
    val chronotypeReport = remember(state.sessions) { ChronotypeAnalyzer.analyze(state.sessions) }
    val calibrationSummary = remember(state.calibrationRecords) { CalibrationEngine.summarize(state.calibrationRecords) }
    val retiredCount = remember(state.masteryStates, nowMs) { MasteryScheduler.retiredCount(state.masteryStates, nowMs) }
    val stemProgressSummary = remember(state.stemExamRecords) { StemProgressEngine.summarizeAll(state.stemExamRecords) }
    val composedPlan = remember(selectedPreset, snapshot, stemProgressSummary, state.masteryStates, state.calibrationRecords, chronotypeReport, state.mutatorsEnabled, nowHour) {
        DailyComposerEngine.compose(
            preset = selectedPreset,
            nowHour = nowHour,
            snapshot = snapshot,
            modules = LabRegistry.modules,
            stemProgress = stemProgressSummary,
            masteryStates = state.masteryStates,
            calibrationRecords = state.calibrationRecords,
            chronotypeReport = chronotypeReport,
            mutatorsAutoEnabled = state.mutatorsEnabled,
            nowMs = nowMs,
            seed = nowMs / 60_000L
        )
    }
    var showLabMetricsSheet by remember { mutableStateOf(false) }
    val cyan = MaterialTheme.colorScheme.primary
    val emerald = MaterialTheme.colorScheme.secondary

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 620.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp)
                        ) {
                            Text(
                                text = "AXON-LAB",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isSpanish) "6 protocolos · 15 labs" else "6 protocols · 15 labs",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            modifier = Modifier.wrapContentWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    axonSound?.play(SoundCue.UI_TAP)
                                    onOpenVault()
                                },
                                modifier = Modifier.testTag("dashboard_open_vault_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = if (isSpanish) "Abrir bóveda de historial" else "Open history vault",
                                    tint = cyan
                                )
                            }
                            DailyStreakPill(
                                streakDays = state.streakDays,
                                isSpanish = isSpanish,
                                modifier = Modifier.wrapContentWidth()
                            )
                        }
                    }

                    LabSurfaceCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isSpanish) "MAPA CORTICAL ASOCIADO" else "ASSOCIATED CORTICAL MAP",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            RankChip(rank = snapshot.rank, isSpanish = isSpanish)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        BrainEvolutionView(
                            domainScores = snapshot.domainScores,
                            rank = snapshot.rank,
                            isSpanish = isSpanish
                        )
                    }

                    // Above-the-fold Quick-Launch Strip: primary glowing Ruleta 3m + compact Blind Spot pill
                    val blindCount = calibrationSummary.blindSpots.size
                    val coral = MaterialTheme.colorScheme.error
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = {
                                axonSound?.play(SoundCue.UI_TAP)
                                onStartRoulette()
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = cyan,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("roulette_3min_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Casino,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.background,
                                    modifier = Modifier.size(19.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isSpanish) "Ruleta 3m" else "Roulette 3m",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.background
                                )
                            }
                        }

                        Surface(
                            onClick = {
                                axonSound?.play(SoundCue.UI_TAP)
                                onOpenBlindSpot(calibrationSummary.blindSpots.firstOrNull())
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (blindCount > 0) coral.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                            border = BorderStroke(
                                1.dp,
                                if (blindCount > 0) coral.copy(alpha = 0.55f) else cyan.copy(alpha = 0.20f)
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("blind_spots_chip")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = if (blindCount > 0) coral else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (isSpanish) {
                                        if (blindCount > 0) "Punto ciego · $blindCount" else "Punto ciego"
                                    } else {
                                        if (blindCount > 0) "Blind Spot · $blindCount" else "Blind Spot"
                                    },
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (blindCount > 0) FontWeight.Bold else FontWeight.Medium,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = if (blindCount > 0) coral else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Global Index + 6-Axis Hexagonal Radar
            item {
                LabSurfaceCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = if (isSpanish) "ÍNDICE GLOBAL AXON" else "GLOBAL AXON INDEX",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val playedCount = snapshot.playedDomains.size
                            if (playedCount in 1..5) {
                                Text(
                                    text = if (isSpanish) {
                                        "Normalizado sobre $playedCount/6 dominios activos"
                                    } else {
                                        "Normalized over $playedCount/6 active domains"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cyan
                                )
                            }
                        }
                        val deltaRounded = snapshot.weeklyDeltaPercent.roundToInt()
                        if (state.sessions.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = (if (deltaRounded >= 0) emerald else MaterialTheme.colorScheme.error).copy(alpha = 0.14f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.TrendingUp,
                                        contentDescription = null,
                                        tint = if (deltaRounded >= 0) emerald else MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "${if (deltaRounded >= 0) "+" else ""}$deltaRounded% 7d",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (deltaRounded >= 0) emerald else MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        ScoreProgressRing(
                            percent = snapshot.globalScore,
                            accentColor = Color(snapshot.rank.colorHex),
                            ringSize = 112.dp,
                            strokeWidth = 9.dp,
                            subtitle = "EMA"
                        )
                        Box(
                            modifier = Modifier.size(154.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CognitiveRadarChart(
                                domainScores = snapshot.domainScores,
                                isSpanish = isSpanish,
                                modifier = Modifier.fillMaxSize().padding(12.dp)
                            )
                            Text("WM", style = MaterialTheme.typography.labelSmall, color = CognitiveDomain.WORKING_MEMORY.accentColor(), modifier = Modifier.align(Alignment.TopCenter))
                            Text("INH", style = MaterialTheme.typography.labelSmall, color = CognitiveDomain.INHIBITORY_CONTROL.accentColor(), modifier = Modifier.align(Alignment.TopEnd).padding(top = 26.dp))
                            Text("SPD", style = MaterialTheme.typography.labelSmall, color = CognitiveDomain.PROCESSING_SPEED.accentColor(), modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = 26.dp))
                            Text("QNT", style = MaterialTheme.typography.labelSmall, color = CognitiveDomain.NUMERICAL_AGILITY.accentColor(), modifier = Modifier.align(Alignment.BottomCenter))
                            Text("SWI", style = MaterialTheme.typography.labelSmall, color = CognitiveDomain.COGNITIVE_FLEXIBILITY.accentColor(), modifier = Modifier.align(Alignment.BottomStart).padding(bottom = 26.dp))
                            Text("VIS", style = MaterialTheme.typography.labelSmall, color = CognitiveDomain.VISUOSPATIAL_MEMORY.accentColor(), modifier = Modifier.align(Alignment.TopStart).padding(top = 26.dp))
                        }
                    }
                }
            }

            // 7-day Accuracy vs. RT Telemetry + Fatigue Warning
            item {
                TelemetrySparklineCard(
                    points = telemetry,
                    fatigue = fatigue,
                    isSpanish = isSpanish
                )
            }

            // Chronotype Telemetry + Lab Metric Curves Modal Trigger
            item {
                ChronotypeCard(
                    report = chronotypeReport,
                    isSpanish = isSpanish,
                    onOpenLabMetrics = { showLabMetricsSheet = true }
                )
            }

            // Anti-Plateau Calibration & Reliability Curve Card (kept cleanly outside BrainEvolutionView)
            item {
                CalibrationCard(
                    summary = calibrationSummary,
                    retiredCount = retiredCount,
                    isSpanish = isSpanish,
                    onOpenBlindSpot = { spot -> onOpenBlindSpot(spot) }
                )
            }

            // Adaptive Session Composer Presets + Daily 5-min Routine CTA + Roulette 3 min
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SessionPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = selectedPreset == preset,
                            onClick = {
                                axonSound?.play(SoundCue.UI_TAP)
                                onSelectPreset(preset)
                            },
                            label = {
                                Text(
                                    text = preset.id,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = if (selectedPreset == preset) FontWeight.Bold else FontWeight.Medium
                                    )
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("composer_preset_${preset.id}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = cyan.copy(alpha = 0.22f),
                                selectedLabelColor = cyan
                            )
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, cyan.copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth().testTag("composer_preview_chip")
                ) {
                    Text(
                        text = "${composedPlan.summaryLine(isSpanish)} · ${composedPlan.guidance.label(isSpanish)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        axonSound?.play(SoundCue.UI_TAP)
                        if (selectedPreset == SessionPreset.DAILY_5M) {
                            onStartDailyRoutine()
                        } else {
                            onStartPreset(selectedPreset)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .testTag("daily_training_button"),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = cyan,
                        contentColor = MaterialTheme.colorScheme.background
                    )
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (selectedPreset == SessionPreset.DAILY_5M) {
                            if (isSpanish) "Entrenamiento Diario (5 min)" else "Daily Training (5 min)"
                        } else {
                            if (isSpanish) "Iniciar Sesión (${selectedPreset.label(true)})" else "Start Session (${selectedPreset.label(false)})"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isSpanish) {
                        "3 micro-sesiones: 2 dominios más bajos (prioriza ${snapshot.lowestDomain.title(true)}) + 1 mantenimiento."
                    } else {
                        "3 micro-sessions: 2 lowest EMA domains (led by ${snapshot.lowestDomain.title(false)}) + 1 maintenance."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isSpanish) "6 PROTOCOLOS COGNITIVOS" else "6 COGNITIVE PROTOCOLS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (isSpanish) "${state.sessions.size} sesiones" else "${state.sessions.size} sessions",
                        style = MaterialTheme.typography.labelSmall,
                        color = cyan
                    )
                }
            }

            items(LabRegistry.modules, key = { it.id }, contentType = { "cognitive_module_card" }) { module ->
                val accent = module.domain.accentColor()
                val score = snapshot.domainScores[module.domain] ?: 0.0
                val diff = state.difficultyFor(module.id)
                val best = state.bestScoreFor(module.id)
                val levelBadge = when (module.id) {
                    LabRegistry.ID_SPATIAL_N_BACK -> "N=${diff.nBack}"
                    LabRegistry.ID_SPEED_SCAN -> "${diff.exposureMs}ms"
                    LabRegistry.ID_CORSI_SPAN -> "S=${diff.corsiSpan}"
                    else -> "L${diff.level}"
                }

                LabSurfaceCard(
                    modifier = Modifier.fillMaxWidth().testTag("module_card_${module.id}"),
                    borderColor = accent.copy(alpha = 0.38f),
                    onClick = {
                        axonSound?.play(SoundCue.UI_TAP)
                        onStartModule(module)
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            modifier = Modifier.size(48.dp),
                            shape = RoundedCornerShape(14.dp),
                            color = accent.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = module.domain.icon(),
                                    contentDescription = module.name.resolve(isSpanish),
                                    tint = accent,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = module.name.resolve(isSpanish),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Surface(shape = RoundedCornerShape(6.dp), color = accent.copy(alpha = 0.16f)) {
                                    Text(
                                        text = levelBadge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accent,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                if (state.mutatorsEnabled && score >= MutatorEngine.ACTIVATION_ACCURACY_PERCENT) {
                                    val modMutator = MutatorEngine.selectMutator(score, module.id.hashCode().toLong())
                                    MutatorBadge(mutator = modMutator, isSpanish = isSpanish)
                                }
                            }
                            Text(
                                text = module.subtitle.resolve(isSpanish),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Text(
                            text = "${score.roundToInt()}%",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = accent
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { (score / 100.0).toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(99.dp)),
                        color = accent,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = "${module.domain.title(isSpanish)} • ${(module.domain.weight * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (isSpanish) "Récord ${best.roundToInt()}%" else "Best ${best.roundToInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(8.dp)) }
        }
    }

    if (showLabMetricsSheet) {
        LabMetricsSheet(
            sessions = state.sessions,
            chronotypeReport = chronotypeReport,
            isSpanish = isSpanish,
            onDismiss = { showLabMetricsSheet = false }
        )
    }
}

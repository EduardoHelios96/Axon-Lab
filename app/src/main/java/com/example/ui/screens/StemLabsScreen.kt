package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Architecture
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.Biotech
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.audio.LocalAxonSound
import com.example.core.audio.ProceduralAudioEngine
import com.example.core.audio.SoundCue
import com.example.core.engine.CalibrationRecord
import com.example.core.engine.CapstoneCaseEngine
import com.example.core.engine.CapstoneCaseRecord
import com.example.core.engine.ChaosMutator
import com.example.core.engine.IsomorphismGraph
import com.example.core.engine.LabCategory
import com.example.core.engine.LabSortMode
import com.example.core.engine.LabStatus
import com.example.core.engine.LabsFilterEngine
import com.example.core.engine.MasteryState
import com.example.core.engine.MutatorEngine
import com.example.core.engine.ParadoxRegistry
import com.example.core.engine.SessionContext
import com.example.core.engine.StemExamSessionRecord
import com.example.core.engine.StemLabId
import com.example.core.engine.StemLabRegistry
import com.example.core.engine.StemProgressEngine
import com.example.core.engine.StemReadoutScale
import com.example.core.ui.CapstoneCaseScreen
import com.example.core.ui.ContextStrip
import com.example.core.ui.CrossPrinciplesScreen
import com.example.core.ui.LabSurfaceCard
import com.example.core.ui.MutatorBadge
import com.example.core.ui.ParadoxBadgeChip
import com.example.core.ui.ParadoxModal
import com.example.labs.ach.AchLabScreen
import com.example.labs.bayes.BayesLabScreen
import com.example.labs.boole.BooleLabScreen
import com.example.labs.dialectica.DialecticaLabScreen
import com.example.labs.dynsys.DynSysLabScreen
import com.example.labs.fermi.FermiLabScreen
import com.example.labs.gametheory.GameTheoryLabScreen
import com.example.labs.graph.GraphLabScreen
import com.example.labs.matrix.MatrixLabScreen
import com.example.labs.optik.OptikLabScreen
import com.example.labs.physio.PhysioLabScreen
import com.example.labs.shannon.ShannonLabScreen
import com.example.labs.signals.SignalsLabScreen
import com.example.labs.stoich.StoichLabScreen
import com.example.labs.truss.TrussLabScreen
import com.example.ui.theme.LabBgDeep
import com.example.ui.theme.LabViolet
import com.example.ui.theme.LocalOledMode
import com.example.ui.theme.OledBgPure
import kotlin.math.roundToInt

/**
 * Isolated STEM practice labs hub wired to StemLabRegistry.
 * Strictly excluded from the Global AXON cognitive EMA index.
 */
@Composable
fun StemLabsScreen(
    isSpanish: Boolean,
    audioEngine: ProceduralAudioEngine,
    readoutScale: StemReadoutScale,
    stemExamRecords: List<StemExamSessionRecord>,
    onExamCompleted: (StemExamSessionRecord) -> Unit,
    modifier: Modifier = Modifier,
    mutatorsEnabled: Boolean = true,
    paradoxSandboxUnlocked: Boolean = false,
    masteryStates: Map<String, MasteryState> = emptyMap(),
    calibrationRecords: List<CalibrationRecord> = emptyList(),
    onStartRoulette: () -> Unit = {},
    onCalibrationRecorded: (CalibrationRecord) -> Unit = {},
    forcedLaunch: Pair<StemLabId, ChaosMutator>? = null,
    isRouletteRun: Boolean = false,
    onForcedExit: () -> Unit = {},
    onRouletteExamFinished: () -> Unit = {},
    preSessionCheckEnabled: Boolean = false,
    onSessionContextSelected: (SessionContext?) -> Unit = {},
    activeReplaySeed: Long? = null,
    capstoneRecords: List<CapstoneCaseRecord> = emptyList(),
    onCapstoneCompleted: (CapstoneCaseRecord) -> Unit = {}
) {
    val axonSound = LocalAxonSound.current
    var activeLabId by remember { mutableStateOf<String?>(null) }
    var showCrossGraph by remember { mutableStateOf(false) }
    var showCapstone by remember { mutableStateOf(false) }
    var activeParadoxLab by remember { mutableStateOf<StemLabId?>(null) }
    var selectedCategory by remember { mutableStateOf(LabCategory.ALL) }
    var hideRetired by remember { mutableStateOf(false) }
    var sortMode by remember { mutableStateOf(LabSortMode.PRIORITY) }
    val stemSummary = remember(stemExamRecords) { StemProgressEngine.summarizeAll(stemExamRecords) }
    val nowMs = remember(masteryStates.size, calibrationRecords.size, stemExamRecords.size) {
        System.currentTimeMillis()
    }
    val filterItems = remember(stemSummary, masteryStates, calibrationRecords, nowMs) {
        LabsFilterEngine.buildItems(stemSummary, masteryStates, calibrationRecords, nowMs)
    }
    val visibleItems = remember(filterItems, selectedCategory, hideRetired, sortMode, isSpanish) {
        LabsFilterEngine.filterAndSort(filterItems, selectedCategory, hideRetired, sortMode, isSpanish)
    }
    val labsMetaById = remember { StemLabRegistry.labs.associateBy { it.id } }
    val effectiveLabId = forcedLaunch?.first?.registryId ?: activeLabId
    val forcedMutator = forcedLaunch?.second
    val startExam = forcedLaunch != null
    val hideFormulas = isRouletteRun

    fun handleBack() {
        if (forcedLaunch != null) {
            onForcedExit()
        } else {
            activeLabId = null
        }
    }

    fun handleExamComplete(rec: StemExamSessionRecord) {
        onExamCompleted(rec)
        if (isRouletteRun) onRouletteExamFinished()
    }

    fun labMutatorFor(id: StemLabId): ChaosMutator {
        if (forcedMutator != null) return forcedMutator
        if (!mutatorsEnabled) return ChaosMutator.NONE
        val prog = StemProgressEngine.progressFor(id, stemExamRecords)
        return if (prog.examSessions > 0) {
            MutatorEngine.selectMutator(prog.accuracyPercent, id.ordinal * 97L + prog.examSessions)
        } else {
            ChaosMutator.NONE
        }
    }

    var contextCheckDone by remember(effectiveLabId, forcedLaunch) { mutableStateOf(false) }

    if (effectiveLabId != null && preSessionCheckEnabled && !contextCheckDone) {
        BackHandler { handleBack() }
        Box(
            modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 520.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (activeReplaySeed != null) {
                    Text(
                        text = if (isSpanish) "Semilla activa #$activeReplaySeed" else "Active replay seed #$activeReplaySeed",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                ContextStrip(
                    isSpanish = isSpanish,
                    onContinue = { ctx ->
                        audioEngine.playTick()
                        onSessionContextSelected(ctx)
                        contextCheckDone = true
                    },
                    onSkip = {
                        audioEngine.playTick()
                        onSessionContextSelected(null)
                        contextCheckDone = true
                    }
                )
            }
        }
        return
    }

    when (effectiveLabId) {
        StemLabId.BOOLE.registryId -> {
            BooleLabScreen(
                isSpanish = isSpanish,
                audioEngine = audioEngine,
                readoutScale = readoutScale,
                onExamCompleted = ::handleExamComplete,
                onBack = ::handleBack,
                modifier = modifier,
                onCalibrationRecorded = onCalibrationRecorded,
                activeMutator = labMutatorFor(StemLabId.BOOLE),
                startInExamMode = startExam,
                hideFormulasUntilSubmit = hideFormulas
            )
            return
        }
        StemLabRegistry.ID_OPTIK -> {
            OptikLabScreen(
                isSpanish = isSpanish,
                audioEngine = audioEngine,
                readoutScale = readoutScale,
                onExamCompleted = ::handleExamComplete,
                onBack = ::handleBack,
                modifier = modifier,
                onCalibrationRecorded = onCalibrationRecorded,
                activeMutator = labMutatorFor(StemLabId.OPTIK),
                startInExamMode = startExam,
                hideFormulasUntilSubmit = hideFormulas
            )
            return
        }
        StemLabRegistry.ID_MATRIX -> {
            MatrixLabScreen(
                isSpanish = isSpanish,
                audioEngine = audioEngine,
                readoutScale = readoutScale,
                onExamCompleted = ::handleExamComplete,
                onBack = ::handleBack,
                modifier = modifier,
                onCalibrationRecorded = onCalibrationRecorded,
                activeMutator = labMutatorFor(StemLabId.MATRIX),
                startInExamMode = startExam,
                hideFormulasUntilSubmit = hideFormulas
            )
            return
        }
        StemLabRegistry.ID_STOICH -> {
            StoichLabScreen(
                isSpanish = isSpanish,
                audioEngine = audioEngine,
                readoutScale = readoutScale,
                onExamCompleted = ::handleExamComplete,
                onBack = ::handleBack,
                modifier = modifier,
                onCalibrationRecorded = onCalibrationRecorded,
                activeMutator = labMutatorFor(StemLabId.STOICH),
                startInExamMode = startExam,
                hideFormulasUntilSubmit = hideFormulas
            )
            return
        }
        StemLabRegistry.ID_TRUSS -> {
            TrussLabScreen(
                isSpanish = isSpanish,
                audioEngine = audioEngine,
                readoutScale = readoutScale,
                onExamCompleted = ::handleExamComplete,
                onBack = ::handleBack,
                modifier = modifier,
                onCalibrationRecorded = onCalibrationRecorded,
                activeMutator = labMutatorFor(StemLabId.TRUSS),
                startInExamMode = startExam,
                hideFormulasUntilSubmit = hideFormulas
            )
            return
        }
        StemLabRegistry.ID_BAYES -> {
            BayesLabScreen(
                isSpanish = isSpanish,
                audioEngine = audioEngine,
                readoutScale = readoutScale,
                onExamCompleted = ::handleExamComplete,
                onBack = ::handleBack,
                modifier = modifier,
                onCalibrationRecorded = onCalibrationRecorded,
                activeMutator = labMutatorFor(StemLabId.BAYES),
                startInExamMode = startExam,
                hideFormulasUntilSubmit = hideFormulas
            )
            return
        }
        StemLabRegistry.ID_GAME_THEORY -> {
            GameTheoryLabScreen(
                isSpanish = isSpanish,
                audioEngine = audioEngine,
                readoutScale = readoutScale,
                onExamCompleted = ::handleExamComplete,
                onBack = ::handleBack,
                modifier = modifier,
                onCalibrationRecorded = onCalibrationRecorded,
                activeMutator = labMutatorFor(StemLabId.GAME_THEORY),
                startInExamMode = startExam,
                hideFormulasUntilSubmit = hideFormulas
            )
            return
        }
        StemLabRegistry.ID_PHYSIO -> {
            PhysioLabScreen(
                isSpanish = isSpanish,
                audioEngine = audioEngine,
                readoutScale = readoutScale,
                onExamCompleted = ::handleExamComplete,
                onBack = ::handleBack,
                modifier = modifier,
                onCalibrationRecorded = onCalibrationRecorded,
                activeMutator = labMutatorFor(StemLabId.PHYSIO),
                startInExamMode = startExam,
                hideFormulasUntilSubmit = hideFormulas
            )
            return
        }
        StemLabRegistry.ID_ACH -> {
            AchLabScreen(
                isSpanish = isSpanish,
                audioEngine = audioEngine,
                readoutScale = readoutScale,
                onExamCompleted = ::handleExamComplete,
                onBack = ::handleBack,
                modifier = modifier,
                onCalibrationRecorded = onCalibrationRecorded,
                activeMutator = labMutatorFor(StemLabId.ACH),
                startInExamMode = startExam,
                hideFormulasUntilSubmit = hideFormulas
            )
            return
        }
        StemLabRegistry.ID_DIALECTICA -> {
            DialecticaLabScreen(
                isSpanish = isSpanish,
                audioEngine = audioEngine,
                readoutScale = readoutScale,
                onExamCompleted = ::handleExamComplete,
                onBack = ::handleBack,
                modifier = modifier,
                onCalibrationRecorded = onCalibrationRecorded,
                activeMutator = labMutatorFor(StemLabId.DIALECTICA),
                startInExamMode = startExam,
                hideFormulasUntilSubmit = hideFormulas
            )
            return
        }
        StemLabRegistry.ID_FERMI -> {
            FermiLabScreen(
                isSpanish = isSpanish,
                audioEngine = audioEngine,
                readoutScale = readoutScale,
                onExamCompleted = ::handleExamComplete,
                onBack = ::handleBack,
                modifier = modifier,
                onCalibrationRecorded = onCalibrationRecorded,
                activeMutator = labMutatorFor(StemLabId.FERMI),
                startInExamMode = startExam,
                hideFormulasUntilSubmit = hideFormulas
            )
            return
        }
        StemLabRegistry.ID_SHANNON -> {
            ShannonLabScreen(
                isSpanish = isSpanish,
                audioEngine = audioEngine,
                readoutScale = readoutScale,
                onExamCompleted = ::handleExamComplete,
                onBack = ::handleBack,
                modifier = modifier,
                onCalibrationRecorded = onCalibrationRecorded,
                activeMutator = labMutatorFor(StemLabId.SHANNON),
                startInExamMode = startExam,
                hideFormulasUntilSubmit = hideFormulas,
                replaySeed = activeReplaySeed
            )
            return
        }
        StemLabRegistry.ID_GRAPH -> {
            GraphLabScreen(
                isSpanish = isSpanish,
                audioEngine = audioEngine,
                readoutScale = readoutScale,
                onExamCompleted = ::handleExamComplete,
                onBack = ::handleBack,
                modifier = modifier,
                onCalibrationRecorded = onCalibrationRecorded,
                activeMutator = labMutatorFor(StemLabId.GRAPH),
                startInExamMode = startExam,
                hideFormulasUntilSubmit = hideFormulas,
                replaySeed = activeReplaySeed
            )
            return
        }
        StemLabRegistry.ID_DYN_SYS -> {
            DynSysLabScreen(
                isSpanish = isSpanish,
                audioEngine = audioEngine,
                readoutScale = readoutScale,
                onExamCompleted = ::handleExamComplete,
                onBack = ::handleBack,
                modifier = modifier,
                onCalibrationRecorded = onCalibrationRecorded,
                activeMutator = labMutatorFor(StemLabId.DYN_SYS),
                startInExamMode = startExam,
                hideFormulasUntilSubmit = hideFormulas,
                replaySeed = activeReplaySeed
            )
            return
        }
        StemLabRegistry.ID_SIGNALS -> {
            SignalsLabScreen(
                isSpanish = isSpanish,
                audioEngine = audioEngine,
                readoutScale = readoutScale,
                onExamCompleted = ::handleExamComplete,
                onBack = ::handleBack,
                modifier = modifier,
                onCalibrationRecorded = onCalibrationRecorded,
                activeMutator = labMutatorFor(StemLabId.SIGNALS),
                startInExamMode = startExam,
                hideFormulasUntilSubmit = hideFormulas,
                replaySeed = activeReplaySeed
            )
            return
        }
    }

    if (showCrossGraph) {
        CrossPrinciplesScreen(
            isSpanish = isSpanish,
            stemProgress = stemSummary,
            onBack = { showCrossGraph = false },
            modifier = modifier
        )
        return
    }

    if (showCapstone) {
        CapstoneCaseScreen(
            isSpanish = isSpanish,
            records = capstoneRecords,
            onCaseCompleted = onCapstoneCompleted,
            onBack = { showCapstone = false },
            modifier = modifier
        )
        return
    }

    val interactiveIds = remember {
        setOf(
            StemLabId.BOOLE.registryId,
            StemLabRegistry.ID_OPTIK,
            StemLabRegistry.ID_MATRIX,
            StemLabRegistry.ID_STOICH,
            StemLabRegistry.ID_TRUSS,
            StemLabRegistry.ID_BAYES,
            StemLabRegistry.ID_GAME_THEORY,
            StemLabRegistry.ID_PHYSIO,
            StemLabRegistry.ID_ACH,
            StemLabRegistry.ID_DIALECTICA,
            StemLabRegistry.ID_FERMI,
            StemLabRegistry.ID_SHANNON,
            StemLabRegistry.ID_GRAPH,
            StemLabRegistry.ID_DYN_SYS,
            StemLabRegistry.ID_SIGNALS
        )
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 620.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column {
                    Text(
                        text = if (isSpanish) "Laboratorios STEM" else "STEM Labs",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (isSpanish) {
                            "15 simuladores universitarios offline con modo Examen, fórmulas y maestría aislada."
                        } else {
                            "15 offline university-grade labs with Exam mode, formulas, and isolated mastery."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                LabSurfaceCard(
                    borderColor = LabViolet.copy(alpha = 0.45f),
                    backgroundColor = LabViolet.copy(alpha = 0.10f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.Info, contentDescription = null, tint = LabViolet, modifier = Modifier.size(20.dp))
                        Text(
                            text = if (isSpanish) {
                                "Aislamiento psicométrico: los exámenes STEM NO alteran tu Índice Global AXON (EMA)."
                            } else {
                                "Psychometric isolation: STEM Exam records do NOT affect your Global AXON EMA index."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }

            item {
                val cyan = MaterialTheme.colorScheme.primary
                LabSurfaceCard(
                    borderColor = cyan.copy(alpha = 0.55f),
                    backgroundColor = cyan.copy(alpha = 0.10f),
                    onClick = {
                        axonSound?.play(SoundCue.UI_TAP)
                        showCrossGraph = true
                    },
                    modifier = Modifier.testTag("open_cross_graph_button")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            modifier = Modifier.size(48.dp),
                            shape = RoundedCornerShape(14.dp),
                            color = cyan.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, cyan.copy(alpha = 0.50f))
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Hub, contentDescription = null, tint = cyan)
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isSpanish) "Grafo de Principios Cruzados" else "Cross-Domain Graph",
                                style = MaterialTheme.typography.titleMedium,
                                color = cyan,
                                fontWeight = FontWeight.Bold
                            )
                            val edgeCount = IsomorphismGraph.edges.size
                            Text(
                                text = if (isSpanish) {
                                    "$edgeCount analogías estructurales formales (desbloqueo ≥70%)"
                                } else {
                                    "$edgeCount formal structural analogies (unlocks at ≥70%)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = if (isSpanish) "Abrir grafo" else "Open graph",
                            tint = cyan
                        )
                    }
                }
            }

            item {
                val emerald = MaterialTheme.colorScheme.secondary
                val completedCount = remember(capstoneRecords) {
                    CapstoneCaseEngine.summarizeAll(capstoneRecords).values.count { it.completed }
                }
                val totalDossiers = CapstoneCaseEngine.dossiers.size
                LabSurfaceCard(
                    borderColor = emerald.copy(alpha = 0.50f),
                    backgroundColor = emerald.copy(alpha = 0.08f),
                    onClick = {
                        axonSound?.play(SoundCue.UI_TAP)
                        showCapstone = true
                    },
                    modifier = Modifier.testTag("open_capstone_dossiers_button")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            modifier = Modifier.size(48.dp),
                            shape = RoundedCornerShape(14.dp),
                            color = emerald.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, emerald.copy(alpha = 0.45f))
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.FolderSpecial, contentDescription = null, tint = emerald)
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isSpanish) "Expedientes" else "Dossiers",
                                style = MaterialTheme.typography.titleMedium,
                                color = emerald,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isSpanish) {
                                    "$completedCount/$totalDossiers casos multi-lab (4 pasos · aislado de EMA)"
                                } else {
                                    "$completedCount/$totalDossiers multi-lab cases (4 steps · isolated from EMA)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = if (isSpanish) "Abrir expedientes" else "Open dossiers",
                            tint = emerald
                        )
                    }
                }
            }

            item {
                val cyan = MaterialTheme.colorScheme.primary
                val emerald = MaterialTheme.colorScheme.secondary
                val amber = MaterialTheme.colorScheme.tertiary
                val filterScrollState = rememberScrollState()
                val isOled = LocalOledMode.current
                val fadeBg = if (isOled) OledBgPure else LabBgDeep
                val rightFadeBrush = remember(fadeBg) {
                    Brush.horizontalGradient(colors = listOf(Color.Transparent, fadeBg))
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(filterScrollState)
                                .padding(end = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LabCategory.entries.forEach { cat ->
                                val chipLabel = if (isSpanish && cat == LabCategory.LOGIC_STRATEGY) {
                                    "Lógica/Estr."
                                } else {
                                    cat.label(isSpanish)
                                }
                                FilterChip(
                                    selected = selectedCategory == cat,
                                    onClick = {
                                        axonSound?.play(SoundCue.UI_TAP)
                                        selectedCategory = cat
                                    },
                                    label = { Text(chipLabel, maxLines = 1, softWrap = false) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("labs_filter_${cat.name.lowercase()}"),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = cyan.copy(alpha = 0.22f),
                                        selectedLabelColor = cyan
                                    )
                                )
                            }
                        }
                        if (filterScrollState.canScrollForward) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .width(32.dp)
                                    .height(48.dp)
                                    .background(rightFadeBrush)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = hideRetired,
                            onClick = {
                                val next = !hideRetired
                                axonSound?.play(if (next) SoundCue.TOGGLE_ON else SoundCue.TOGGLE_OFF)
                                hideRetired = next
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (hideRetired) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(if (isSpanish) "Ocultar retirados" else "Hide Retired", maxLines = 1, softWrap = false)
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("labs_toggle_hide_retired"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = emerald.copy(alpha = 0.20f),
                                selectedLabelColor = emerald
                            )
                        )
                        FilterChip(
                            selected = sortMode == LabSortMode.ALPHA,
                            onClick = {
                                axonSound?.play(SoundCue.UI_TAP)
                                sortMode = if (sortMode == LabSortMode.PRIORITY) LabSortMode.ALPHA else LabSortMode.PRIORITY
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (sortMode == LabSortMode.ALPHA) Icons.Rounded.SortByAlpha else Icons.Rounded.SwapVert,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(sortMode.label(isSpanish), maxLines = 1, softWrap = false) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("labs_toggle_sort"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = amber.copy(alpha = 0.22f),
                                selectedLabelColor = amber
                            )
                        )
                    }
                }
            }

            if (visibleItems.isEmpty()) {
                item {
                    val cyan = MaterialTheme.colorScheme.primary
                    LabSurfaceCard(
                        borderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f),
                        modifier = Modifier.testTag("labs_empty_state_card")
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = if (isSpanish) "Sin labs activos en esta vista" else "No active labs in this view",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isSpanish) {
                                    "Todos los laboratorios visibles están retirados o fuera del filtro actual."
                                } else {
                                    "All matching labs are currently retired or filtered out."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = onStartRoulette,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("labs_empty_roulette_button"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Rounded.Casino, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text(if (isSpanish) "Ruleta 3m" else "Roulette 3m")
                                }
                                OutlinedButton(
                                    onClick = {
                                        hideRetired = false
                                        selectedCategory = LabCategory.ALL
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("labs_empty_show_retired_button"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(
                                        text = if (isSpanish) "Mostrar retirados" else "Show Retired",
                                        color = cyan
                                    )
                                }
                            }
                        }
                    }
                }
            }

            items(visibleItems, key = { it.labId.registryId }, contentType = { "stem_lab_card" }) { item ->
                val labEnum = item.labId
                val lab = labsMetaById[labEnum.registryId] ?: return@items
                val accent = Color(lab.accentHex)
                val isInteractive = lab.id in interactiveIds
                val progress = remember(lab.id, stemExamRecords) {
                    StemProgressEngine.progressFor(labEnum, stemExamRecords)
                }
                val statusColor = when (item.status) {
                    LabStatus.BLIND_SPOT -> MaterialTheme.colorScheme.error
                    LabStatus.DUE -> MaterialTheme.colorScheme.tertiary
                    LabStatus.RETIRED -> MaterialTheme.colorScheme.secondary
                    LabStatus.ACTIVE -> accent
                }
                val icon = when (lab.id) {
                    StemLabRegistry.ID_OPTIK -> Icons.Rounded.WbSunny
                    StemLabRegistry.ID_MATRIX -> Icons.Rounded.GridOn
                    StemLabRegistry.ID_STOICH -> Icons.Rounded.Science
                    StemLabRegistry.ID_TRUSS -> Icons.Rounded.Architecture
                    StemLabRegistry.ID_BAYES -> Icons.Rounded.Percent
                    StemLabRegistry.ID_GAME_THEORY -> Icons.Rounded.Balance
                    StemLabRegistry.ID_PHYSIO -> Icons.Rounded.MonitorHeart
                    StemLabRegistry.ID_ACH -> Icons.Rounded.FactCheck
                    StemLabRegistry.ID_DIALECTICA -> Icons.Rounded.Gavel
                    StemLabRegistry.ID_FERMI -> Icons.Rounded.Straighten
                    StemLabRegistry.ID_SHANNON -> Icons.Rounded.GraphicEq
                    StemLabRegistry.ID_GRAPH -> Icons.Rounded.Hub
                    StemLabRegistry.ID_DYN_SYS -> Icons.Rounded.Timeline
                    StemLabRegistry.ID_SIGNALS -> Icons.Rounded.Waves
                    else -> Icons.Rounded.Biotech
                }
                LabSurfaceCard(
                    borderColor = accent.copy(alpha = if (isInteractive) 0.55f else 0.30f),
                    onClick = if (isInteractive) ({
                        axonSound?.play(SoundCue.UI_TAP)
                        activeLabId = lab.id
                    }) else null,
                    modifier = Modifier.testTag("stem_lab_card_${lab.id}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            modifier = Modifier.size(48.dp),
                            shape = RoundedCornerShape(14.dp),
                            color = accent.copy(alpha = 0.15f),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(icon, contentDescription = null, tint = accent)
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = lab.title.resolve(isSpanish),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = lab.description.resolve(isSpanish),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = statusColor.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f))
                                ) {
                                    Text(
                                        text = item.status.label(isSpanish, item.retiredDays),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = statusColor,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                if (progress.examSessions > 0) {
                                    val tierColor = Color(progress.masteryTier.colorHex)
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = tierColor.copy(alpha = 0.16f),
                                        border = BorderStroke(1.dp, tierColor.copy(alpha = 0.45f))
                                    ) {
                                        Text(
                                            text = "${progress.accuracyPercent.roundToInt()}%",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            color = tierColor,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                if (ParadoxRegistry.forLab(labEnum) != null) {
                                    val pUnlocked = ParadoxRegistry.isUnlocked(progress, paradoxSandboxUnlocked)
                                    ParadoxBadgeChip(
                                        unlocked = pUnlocked,
                                        progressPercent = progress.accuracyPercent,
                                        isSpanish = isSpanish,
                                        accent = accent,
                                        onClick = {
                                            axonSound?.play(SoundCue.UI_TAP)
                                            activeParadoxLab = labEnum
                                        },
                                        modifier = Modifier.testTag("paradox_chip_${labEnum.name.lowercase()}")
                                    )
                                }
                            }
                            if (mutatorsEnabled && item.mutatorActive) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f))
                                ) {
                                    Text(
                                        text = if (isSpanish) "Mutador" else "Mutator",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.tertiary,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                        if (isInteractive) {
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = if (isSpanish) "Abrir laboratorio" else "Open lab",
                                tint = accent
                            )
                        }
                    }
                }
            }
        }
    }

    activeParadoxLab?.let { labEnum ->
        val challenge = ParadoxRegistry.forLab(labEnum)
        if (challenge != null) {
            val prog = StemProgressEngine.progressFor(labEnum, stemExamRecords)
            val unlocked = ParadoxRegistry.isUnlocked(prog, paradoxSandboxUnlocked)
            val labMeta = StemLabRegistry.labs.firstOrNull { it.id == labEnum.registryId }
            val accent = labMeta?.let { Color(it.accentHex) } ?: MaterialTheme.colorScheme.primary
            ParadoxModal(
                challenge = challenge,
                unlocked = unlocked,
                progressPercent = prog.accuracyPercent,
                isSpanish = isSpanish,
                accent = accent,
                onCalibrationRecorded = onCalibrationRecorded,
                onDismiss = { activeParadoxLab = null }
            )
        }
    }
}

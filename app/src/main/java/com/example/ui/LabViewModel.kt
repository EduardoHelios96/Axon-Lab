package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.audio.AudioBackend
import com.example.core.audio.AudioDiagnostics
import com.example.core.audio.AxonSoundEngine
import com.example.core.audio.ProceduralAudioEngine
import com.example.core.data.AppLanguage
import com.example.core.data.BackupImportPreview
import com.example.core.data.LabPreferencesRepository
import com.example.core.data.UserLabState
import com.example.core.engine.AnkiTsvExporter
import com.example.core.engine.BlindSpot
import com.example.core.engine.CalibrationEngine
import com.example.core.engine.CalibrationRecord
import com.example.core.engine.CapstoneCaseRecord
import com.example.core.engine.ChaosMutator
import com.example.core.engine.ChronotypeAnalyzer
import com.example.core.engine.CognitiveGameModule
import com.example.core.engine.CognitiveScoringEngine
import com.example.core.engine.ComposedPlan
import com.example.core.engine.ComposerBlock
import com.example.core.engine.DailyComposerEngine
import com.example.core.engine.DailyWorkoutSummary
import com.example.core.engine.InterleavingRouter
import com.example.core.engine.LabRegistry
import com.example.core.engine.MasteryScheduler
import com.example.core.engine.ModuleDifficultyState
import com.example.core.engine.ReportBuilder
import com.example.core.engine.RouletteQueue
import com.example.core.engine.RouletteStep
import com.example.core.engine.SessionContext
import com.example.core.engine.SessionPreset
import com.example.core.engine.SessionResult
import com.example.core.engine.StemExamSessionRecord
import com.example.core.engine.StemLabId
import com.example.core.engine.StemProgressEngine
import com.example.core.engine.StemReadoutScale
import com.example.core.engine.WorkoutDomainDelta
import com.example.core.notify.DailyReminderScheduler
import com.example.core.widget.AxonPulseWidgetProvider
import com.example.core.widget.AxonWidgetUpdater
import com.example.ui.screens.SessionOutcomeUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

enum class AppTab { DASHBOARD, LABS, FAQ, SETTINGS }

data class ActiveSessionUi(
    val module: CognitiveGameModule,
    val queue: List<CognitiveGameModule> = emptyList(),
    val queueIndex: Int? = null,
    val workoutEntries: List<WorkoutDomainDelta> = emptyList()
)

data class RouletteSummaryUi(
    val stepsCompleted: Int,
    val brierBefore: Double?,
    val brierAfter: Double?,
    val retiredCount: Int,
    val blindSpotsCount: Int,
    val presetLabel: String? = null
)

data class RouletteRunUi(
    val queue: RouletteQueue,
    val stepIndex: Int,
    val brierBefore: Double?,
    val composerPreset: SessionPreset? = null
) {
    val currentStep: RouletteStep? get() = queue.steps.getOrNull(stepIndex)
}

class LabViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = LabPreferencesRepository(application.applicationContext)
    val soundEngine = AxonSoundEngine(application.applicationContext)
    val audioEngine = ProceduralAudioEngine()
    val audioDiagnostics: StateFlow<AudioDiagnostics> = soundEngine.diagnostics

    init {
        audioEngine.attachBus(soundEngine)
    }

    val labState: StateFlow<UserLabState> = repository.stateFlow
        .onEach { state ->
            audioEngine.isEnabled = state.soundEnabled
            soundEngine.isEnabled = state.soundEnabled
            soundEngine.backend = state.audioBackend
            soundEngine.masterVolume = state.audioMasterVolume
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = UserLabState()
        )

    private val _selectedTab = MutableStateFlow(AppTab.DASHBOARD)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _selectedPreset = MutableStateFlow(SessionPreset.DAILY_5M)
    val selectedPreset: StateFlow<SessionPreset> = _selectedPreset.asStateFlow()

    private val _activeSession = MutableStateFlow<ActiveSessionUi?>(null)
    val activeSession: StateFlow<ActiveSessionUi?> = _activeSession.asStateFlow()

    private val _activeRoulette = MutableStateFlow<RouletteRunUi?>(null)
    val activeRoulette: StateFlow<RouletteRunUi?> = _activeRoulette.asStateFlow()

    private val _rouletteSummary = MutableStateFlow<RouletteSummaryUi?>(null)
    val rouletteSummary: StateFlow<RouletteSummaryUi?> = _rouletteSummary.asStateFlow()

    private val _forcedStemLab = MutableStateFlow<Pair<StemLabId, ChaosMutator>?>(null)
    val forcedStemLab: StateFlow<Pair<StemLabId, ChaosMutator>?> = _forcedStemLab.asStateFlow()

    private val _backupMessage = MutableStateFlow<String?>(null)
    val backupMessage: StateFlow<String?> = _backupMessage.asStateFlow()

    private val _importPreview = MutableStateFlow<BackupImportPreview?>(null)
    val importPreview: StateFlow<BackupImportPreview?> = _importPreview.asStateFlow()

    private val _showVault = MutableStateFlow(false)
    val showVault: StateFlow<Boolean> = _showVault.asStateFlow()

    private val _pendingContext = MutableStateFlow<SessionContext?>(null)
    private val _activeReplaySeed = MutableStateFlow<Long?>(null)
    val activeReplaySeed: StateFlow<Long?> = _activeReplaySeed.asStateFlow()

    fun selectTab(tab: AppTab) {
        _showVault.value = false
        _selectedTab.value = tab
    }

    fun selectPreset(preset: SessionPreset) {
        _selectedPreset.value = preset
    }

    fun startComposedPreset(preset: SessionPreset) {
        _selectedPreset.value = preset
        when (preset) {
            SessionPreset.QUICK_3M -> startRoulette()
            SessionPreset.DAILY_5M -> startDailyRoutine()
            SessionPreset.DEEP_10M, SessionPreset.POLYMATH_15M -> {
                val state = labState.value
                val nowMs = System.currentTimeMillis()
                val nowHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                val snapshot = state.snapshot(nowMs)
                val stemSummary = StemProgressEngine.summarizeAll(state.stemExamRecords)
                val chrono = ChronotypeAnalyzer.analyze(state.sessions)
                val plan: ComposedPlan = DailyComposerEngine.compose(
                    preset = preset,
                    nowHour = nowHour,
                    snapshot = snapshot,
                    modules = LabRegistry.modules,
                    stemProgress = stemSummary,
                    masteryStates = state.masteryStates,
                    calibrationRecords = state.calibrationRecords,
                    chronotypeReport = chrono,
                    mutatorsAutoEnabled = state.mutatorsEnabled,
                    nowMs = nowMs,
                    seed = nowMs
                )
                val steps = plan.blocks.mapNotNull { block ->
                    when (block) {
                        is ComposerBlock.Cognitive -> RouletteStep.CognitiveStep(
                            moduleId = block.moduleId,
                            domain = block.domain,
                            mutator = block.mutator
                        )
                        is ComposerBlock.Stem -> RouletteStep.StemExamStep(
                            labId = block.labId,
                            conceptTag = null,
                            isBlindSpotReview = false,
                            mutator = block.mutator
                        )
                        is ComposerBlock.BlindSpot -> RouletteStep.StemExamStep(
                            labId = block.labId,
                            conceptTag = block.conceptTag,
                            isBlindSpotReview = true,
                            mutator = ChaosMutator.NONE
                        )
                        is ComposerBlock.FormulaDrill -> RouletteStep.StemExamStep(
                            labId = block.labId,
                            conceptTag = null,
                            isBlindSpotReview = false,
                            mutator = ChaosMutator.NONE
                        )
                        is ComposerBlock.Paradox -> RouletteStep.StemExamStep(
                            labId = block.labId,
                            conceptTag = null,
                            isBlindSpotReview = false,
                            mutator = ChaosMutator.NONE
                        )
                    }
                }
                if (steps.isEmpty()) return
                audioEngine.playTick()
                val brierBefore = CalibrationEngine.brierScore(state.calibrationRecords)
                val run = RouletteRunUi(
                    queue = RouletteQueue(steps = steps, seed = nowMs),
                    stepIndex = 0,
                    brierBefore = brierBefore,
                    composerPreset = preset
                )
                _activeRoulette.value = run
                launchRouletteStep(run)
            }
        }
    }

    fun openVault() {
        _showVault.value = true
    }

    fun closeVault() {
        _showVault.value = false
    }

    fun setPendingContext(ctx: SessionContext?) {
        _pendingContext.value = ctx?.sanitized()
    }

    fun replayStemSeed(labId: StemLabId, seed: Long) {
        _showVault.value = false
        _activeReplaySeed.value = seed
        _forcedStemLab.value = labId to ChaosMutator.NONE
        _selectedTab.value = AppTab.LABS
    }

    fun clearBackupMessage() {
        _backupMessage.value = null
    }

    fun startSingleModule(module: CognitiveGameModule) {
        audioEngine.playTick()
        _activeSession.value = ActiveSessionUi(module = module)
    }

    fun startDailyRoutine() {
        val currentState = labState.value
        val snapshot = currentState.snapshot()
        val queue = CognitiveScoringEngine.recommendDailyQueue(
            domainScores = snapshot.domainScores,
            modules = LabRegistry.modules,
            count = 3,
            sessions = currentState.sessions
        )
        if (queue.isNotEmpty()) {
            audioEngine.playTick()
            _activeSession.value = ActiveSessionUi(
                module = queue.first(),
                queue = queue,
                queueIndex = 0,
                workoutEntries = emptyList()
            )
        }
    }

    fun advanceOrCloseSession() {
        val roulette = _activeRoulette.value
        if (roulette != null && roulette.currentStep is RouletteStep.CognitiveStep) {
            _activeSession.value = null
            advanceRouletteStep(roulette)
            return
        }
        val current = _activeSession.value ?: return
        val idx = current.queueIndex
        if (idx != null && idx < current.queue.lastIndex) {
            val nextIdx = idx + 1
            _activeSession.value = current.copy(
                module = current.queue[nextIdx],
                queueIndex = nextIdx
            )
        } else {
            _activeSession.value = null
        }
    }

    fun exitSession() {
        _activeSession.value = null
        _pendingContext.value = null
        if (_activeRoulette.value != null) {
            _activeRoulette.value = null
            _forcedStemLab.value = null
        }
    }

    fun startRoulette() {
        val state = labState.value
        val nowMs = System.currentTimeMillis()
        val snapshot = state.snapshot(nowMs)
        val stemSummary = StemProgressEngine.summarizeAll(state.stemExamRecords)
        val queue = InterleavingRouter.buildQueue(
            snapshot = snapshot,
            modules = LabRegistry.modules,
            stemProgress = stemSummary,
            masteryStates = state.masteryStates,
            calibrationRecords = state.calibrationRecords,
            mutatorsAutoEnabled = state.mutatorsEnabled,
            nowMs = nowMs,
            seed = nowMs
        )
        if (queue.steps.isEmpty()) return
        audioEngine.playTick()
        val brierBefore = CalibrationEngine.brierScore(state.calibrationRecords)
        val run = RouletteRunUi(queue = queue, stepIndex = 0, brierBefore = brierBefore)
        _activeRoulette.value = run
        launchRouletteStep(run)
    }

    private fun launchRouletteStep(run: RouletteRunUi) {
        when (val step = run.currentStep) {
            is RouletteStep.CognitiveStep -> {
                val mod = LabRegistry.findById(step.moduleId)
                if (mod != null) {
                    _forcedStemLab.value = null
                    _activeSession.value = ActiveSessionUi(module = mod)
                } else {
                    advanceRouletteStep(run)
                }
            }
            is RouletteStep.StemExamStep -> {
                _activeSession.value = null
                _forcedStemLab.value = step.labId to step.mutator
                _selectedTab.value = AppTab.LABS
            }
            null -> finishRoulette(run)
        }
    }

    fun advanceRouletteFromStemExam() {
        val run = _activeRoulette.value ?: return
        advanceRouletteStep(run)
    }

    private fun advanceRouletteStep(run: RouletteRunUi) {
        val nextIdx = run.stepIndex + 1
        if (nextIdx >= run.queue.steps.size) {
            finishRoulette(run)
        } else {
            val nextRun = run.copy(stepIndex = nextIdx)
            _activeRoulette.value = nextRun
            launchRouletteStep(nextRun)
        }
    }

    private fun finishRoulette(run: RouletteRunUi) {
        val state = labState.value
        val nowMs = System.currentTimeMillis()
        _activeRoulette.value = null
        _forcedStemLab.value = null
        _activeSession.value = null
        _selectedTab.value = AppTab.DASHBOARD
        val isSpanish = labState.value.language.isSpanish
        _rouletteSummary.value = RouletteSummaryUi(
            stepsCompleted = run.queue.steps.size,
            brierBefore = run.brierBefore,
            brierAfter = CalibrationEngine.brierScore(state.calibrationRecords),
            retiredCount = MasteryScheduler.retiredCount(state.masteryStates, nowMs),
            blindSpotsCount = CalibrationEngine.extractBlindSpots(state.calibrationRecords).size,
            presetLabel = run.composerPreset?.label(isSpanish)
        )
    }

    fun dismissRouletteSummary() {
        _rouletteSummary.value = null
    }

    fun openBlindSpotTarget(spot: BlindSpot?) {
        val lab = spot?.let { StemLabId.fromRegistryId(it.moduleId) }
            ?: CalibrationEngine.extractBlindSpots(labState.value.calibrationRecords)
                .firstNotNullOfOrNull { StemLabId.fromRegistryId(it.moduleId) }
        if (lab != null) {
            _forcedStemLab.value = lab to ChaosMutator.NONE
            _selectedTab.value = AppTab.LABS
        } else {
            _selectedTab.value = AppTab.LABS
        }
    }

    fun clearForcedStemLab() {
        _forcedStemLab.value = null
        _activeRoulette.value = null
        _activeReplaySeed.value = null
    }

    fun commitSessionResult(
        module: CognitiveGameModule,
        previousDifficulty: ModuleDifficultyState,
        result: SessionResult
    ): SessionOutcomeUi {
        val attachedContext = result.context ?: _pendingContext.value
        val enrichedResult = if (attachedContext != null) result.copy(context = attachedContext) else result
        _pendingContext.value = null

        val currentState = labState.value
        val previousSnapshot = currentState.snapshot(enrichedResult.timestampMs)
        val adaptedDifficulty = module.adaptDifficulty(previousDifficulty, enrichedResult)

        val projectedSessions = currentState.sessions + enrichedResult
        val projectedSnapshot = CognitiveScoringEngine.buildSnapshot(projectedSessions, enrichedResult.timestampMs)

        val prevEma = previousSnapshot.domainScores[module.domain] ?: 0.0
        val newEma = projectedSnapshot.domainScores[module.domain] ?: enrichedResult.rawScorePercent
        val prevRt = currentState.sessions
            .filter { it.domain == module.domain && it.meanReactionMs != null }
            .maxByOrNull { it.timestampMs }
            ?.meanReactionMs

        val active = _activeSession.value
        val isQueueRun = active != null && active.queue.isNotEmpty()
        var workoutSummary: DailyWorkoutSummary? = null
        if (isQueueRun) {
            val delta = WorkoutDomainDelta(
                domain = module.domain,
                moduleNameEs = module.name.es,
                moduleNameEn = module.name.en,
                prevEma = prevEma,
                newEma = newEma,
                rtMs = enrichedResult.meanReactionMs,
                prevRtMs = prevRt
            )
            val updatedEntries = active.workoutEntries + delta
            _activeSession.value = active.copy(workoutEntries = updatedEntries)
            val idx = active.queueIndex
            if (idx != null && idx >= active.queue.lastIndex) {
                workoutSummary = CognitiveScoringEngine.buildWorkoutSummary(updatedEntries)
            }
        }

        viewModelScope.launch {
            repository.recordSession(enrichedResult, adaptedDifficulty)
            refreshWidgetAsync()
        }

        return SessionOutcomeUi(
            result = enrichedResult,
            newDifficulty = adaptedDifficulty,
            newGlobalScore = projectedSnapshot.globalScore,
            newRank = projectedSnapshot.rank,
            previousRank = previousSnapshot.rank,
            weeklyDeltaPercent = projectedSnapshot.weeklyDeltaPercent,
            workoutSummary = workoutSummary
        )
    }

    fun exportBackupToUri(uri: Uri) {
        val isSpanish = labState.value.language.isSpanish
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val json = repository.exportBackupJson()
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Null output stream")
                    true
                }.getOrDefault(false)
            }
            _backupMessage.value = if (ok) {
                if (isSpanish) "Respaldo JSON exportado correctamente." else "JSON backup exported successfully."
            } else {
                if (isSpanish) "Error al exportar el archivo JSON." else "Failed to export JSON backup."
            }
        }
    }

    fun importBackupFromUri(uri: Uri) {
        val isSpanish = labState.value.language.isSpanish
        viewModelScope.launch {
            val preview = withContext(Dispatchers.IO) {
                runCatching {
                    val content = getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                        input.bufferedReader(Charsets.UTF_8).readText()
                    } ?: return@runCatching null
                    repository.previewBackupImport(content)
                }.getOrNull()
            }
            if (preview == null) {
                _backupMessage.value = if (isSpanish) {
                    "Error al leer el archivo de respaldo."
                } else {
                    "Failed to read backup file."
                }
            } else {
                _importPreview.value = preview
            }
        }
    }

    fun dismissImportPreview() {
        _importPreview.value = null
    }

    fun confirmImportBackup(merge: Boolean) {
        val preview = _importPreview.value ?: return
        val isSpanish = labState.value.language.isSpanish
        _importPreview.value = null
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                repository.applyBackupImport(preview, merge = merge)
            }
            if (ok) refreshWidgetAsync()
            _backupMessage.value = if (ok) {
                if (merge) {
                    if (isSpanish) "Respaldo fusionado sin duplicados." else "Backup merged cleanly."
                } else {
                    if (isSpanish) "Respaldo importado y restaurado." else "Backup imported and restored."
                }
            } else {
                if (isSpanish) "Archivo de respaldo inválido o corrupto." else "Invalid or corrupted backup file."
            }
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            repository.setLanguage(language)
            refreshWidgetAsync()
            val s = labState.value
            if (s.dailyReminderEnabled) {
                DailyReminderScheduler.schedule(
                    context = getApplication<Application>().applicationContext,
                    hour = s.dailyReminderHour,
                    minute = s.dailyReminderMinute,
                    isSpanish = language.isSpanish
                )
            }
        }
    }

    fun setSoundEnabled(enabled: Boolean) {
        audioEngine.isEnabled = enabled
        soundEngine.isEnabled = enabled
        viewModelScope.launch { repository.setSoundEnabled(enabled) }
    }

    fun setAudioBackend(backend: AudioBackend) {
        soundEngine.backend = backend
        viewModelScope.launch { repository.setAudioBackend(backend) }
    }

    fun setAudioMasterVolume(volume: Float) {
        val safe = if (volume.isFinite()) volume.coerceIn(0f, 1f) else 0.85f
        soundEngine.masterVolume = safe
        viewModelScope.launch { repository.setAudioMasterVolume(safe) }
    }

    fun testAudioBackend(backend: AudioBackend) {
        soundEngine.testBackend(backend)
    }

    fun refreshAudioDiagnostics() {
        soundEngine.refreshDiagnostics()
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setHapticsEnabled(enabled) }
    }

    fun setZeroDistractionEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setZeroDistractionEnabled(enabled) }
    }

    fun setAmbientParticlesEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setAmbientParticlesEnabled(enabled) }
    }

    fun setOledModeEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setOledModeEnabled(enabled) }
    }

    fun setPrefer120HzEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setPrefer120HzEnabled(enabled) }
    }

    fun setMutatorsEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setMutatorsEnabled(enabled) }
    }

    fun setParadoxSandboxUnlocked(enabled: Boolean) {
        viewModelScope.launch { repository.setParadoxSandboxUnlocked(enabled) }
    }

    fun setPreSessionCheckEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setPreSessionCheckEnabled(enabled) }
    }

    fun setFrameMetricsDebugEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setFrameMetricsDebugEnabled(enabled) }
    }

    fun setVisualEdgePulseEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setVisualEdgePulseEnabled(enabled) }
    }

    fun setOneHandedModeEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setOneHandedModeEnabled(enabled) }
    }

    fun recordCapstoneCase(record: CapstoneCaseRecord) {
        viewModelScope.launch { repository.recordCapstoneCase(record) }
    }

    fun updateSessionPostMortem(moduleId: String, timestampMs: Long, note: String) {
        viewModelScope.launch { repository.updateSessionPostMortem(moduleId, timestampMs, note) }
    }

    fun updateCalibrationPostMortem(recordId: String, note: String) {
        viewModelScope.launch { repository.updateCalibrationPostMortem(recordId, note) }
    }

    fun exportAnkiTsvToUri(uri: Uri) {
        val state = labState.value
        val isSpanish = state.language.isSpanish
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val tsv = AnkiTsvExporter.export(
                        sessions = state.sessions,
                        calibrationRecords = state.calibrationRecords,
                        isSpanish = isSpanish
                    )
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(tsv.toByteArray(Charsets.UTF_8))
                    } ?: error("Null output stream")
                    true
                }.getOrDefault(false)
            }
            _backupMessage.value = if (ok) {
                if (isSpanish) "Mazo Anki (.tsv) exportado correctamente." else "Anki deck (.tsv) exported successfully."
            } else {
                if (isSpanish) "Error al exportar el mazo Anki." else "Failed to export Anki deck."
            }
        }
    }

    fun handleWidgetLaunchAction(action: String) {
        _showVault.value = false
        when (action) {
            AxonPulseWidgetProvider.ACTION_ROULETTE -> startRoulette()
            AxonPulseWidgetProvider.ACTION_BLIND_SPOT -> openBlindSpotTarget(null)
            AxonPulseWidgetProvider.ACTION_DAILY_5M -> startDailyRoutine()
            AxonPulseWidgetProvider.ACTION_DASHBOARD -> selectTab(AppTab.DASHBOARD)
        }
    }

    private suspend fun refreshWidgetAsync() {
        withContext(Dispatchers.IO) {
            AxonWidgetUpdater.updateAll(getApplication<Application>().applicationContext)
        }
    }

    fun setStemReadoutScale(scale: StemReadoutScale) {
        viewModelScope.launch { repository.setStemReadoutScale(scale) }
    }

    fun recordStemExamSession(record: StemExamSessionRecord) {
        viewModelScope.launch {
            repository.recordStemExamSession(record)
            refreshWidgetAsync()
        }
    }

    fun recordCalibration(record: CalibrationRecord) {
        val enriched = record.copy(
            context = record.context ?: _pendingContext.value,
            replaySeed = record.replaySeed ?: _activeReplaySeed.value
        )
        viewModelScope.launch {
            repository.recordCalibrationAndMastery(enriched)
            refreshWidgetAsync()
        }
    }

    fun exportMonthlyReportToUri(uri: Uri) {
        val state = labState.value
        val isSpanish = state.language.isSpanish
        val nowMs = System.currentTimeMillis()
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val snapshot = state.snapshot(nowMs)
                    val chrono = ChronotypeAnalyzer.analyze(state.sessions)
                    val markdown = ReportBuilder.buildMonthlyMarkdownReport(
                        isSpanish = isSpanish,
                        nowMs = nowMs,
                        snapshot = snapshot,
                        sessions = state.sessions,
                        chronotypeReport = chrono,
                        stemRecords = state.stemExamRecords,
                        streakDays = state.streakDays,
                        calibrationRecords = state.calibrationRecords,
                        masteryStates = state.masteryStates
                    )
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(markdown.toByteArray(Charsets.UTF_8))
                    } ?: error("Null output stream")
                    true
                }.getOrDefault(false)
            }
            _backupMessage.value = if (ok) {
                if (isSpanish) "Informe mensual (.md) exportado correctamente." else "Monthly report (.md) exported successfully."
            } else {
                if (isSpanish) "Error al exportar el informe mensual." else "Failed to export monthly report."
            }
        }
    }

    fun setDailyReminder(enabled: Boolean, hour: Int, minute: Int) {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        val appContext = getApplication<Application>().applicationContext
        val isSpanish = labState.value.language.isSpanish
        if (enabled && DailyReminderScheduler.hasNotificationPermission(appContext)) {
            DailyReminderScheduler.schedule(appContext, safeHour, safeMinute, isSpanish)
        } else {
            DailyReminderScheduler.cancel(appContext)
        }
        viewModelScope.launch {
            repository.setDailyReminder(
                enabled = enabled && DailyReminderScheduler.hasNotificationPermission(appContext),
                hour = safeHour,
                minute = safeMinute
            )
        }
    }

    fun toggleSoundQuick() {
        setSoundEnabled(!labState.value.soundEnabled)
    }

    fun testAudio() {
        soundEngine.testBackend(soundEngine.backend)
    }

    fun setSessionDuration(durationSec: Int) {
        viewModelScope.launch { repository.setSessionDuration(durationSec) }
    }

    fun setShowTutorialByDefault(show: Boolean) {
        viewModelScope.launch { repository.setShowTutorialByDefault(show) }
    }

    fun resetProgress() {
        viewModelScope.launch {
            repository.resetProgress()
            refreshWidgetAsync()
        }
    }

    override fun onCleared() {
        super.onCleared()
        audioEngine.release()
        soundEngine.release()
    }
}

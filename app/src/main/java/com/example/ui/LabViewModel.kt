package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.audio.ProceduralAudioEngine
import com.example.core.data.AppLanguage
import com.example.core.data.LabPreferencesRepository
import com.example.core.data.UserLabState
import com.example.core.engine.BlindSpot
import com.example.core.engine.CalibrationEngine
import com.example.core.engine.CalibrationRecord
import com.example.core.engine.ChaosMutator
import com.example.core.engine.ChronotypeAnalyzer
import com.example.core.engine.CognitiveGameModule
import com.example.core.engine.CognitiveScoringEngine
import com.example.core.engine.DailyWorkoutSummary
import com.example.core.engine.InterleavingRouter
import com.example.core.engine.LabRegistry
import com.example.core.engine.MasteryScheduler
import com.example.core.engine.ModuleDifficultyState
import com.example.core.engine.ReportBuilder
import com.example.core.engine.RouletteQueue
import com.example.core.engine.RouletteStep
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
    val blindSpotsCount: Int
)

data class RouletteRunUi(
    val queue: RouletteQueue,
    val stepIndex: Int,
    val brierBefore: Double?
) {
    val currentStep: RouletteStep? get() = queue.steps.getOrNull(stepIndex)
}

class LabViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = LabPreferencesRepository(application.applicationContext)
    val audioEngine = ProceduralAudioEngine()

    val labState: StateFlow<UserLabState> = repository.stateFlow
        .onEach { state -> audioEngine.isEnabled = state.soundEnabled }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = UserLabState()
        )

    private val _selectedTab = MutableStateFlow(AppTab.DASHBOARD)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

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

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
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
        _rouletteSummary.value = RouletteSummaryUi(
            stepsCompleted = run.queue.steps.size,
            brierBefore = run.brierBefore,
            brierAfter = CalibrationEngine.brierScore(state.calibrationRecords),
            retiredCount = MasteryScheduler.retiredCount(state.masteryStates, nowMs),
            blindSpotsCount = CalibrationEngine.extractBlindSpots(state.calibrationRecords).size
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
    }

    fun commitSessionResult(
        module: CognitiveGameModule,
        previousDifficulty: ModuleDifficultyState,
        result: SessionResult
    ): SessionOutcomeUi {
        val currentState = labState.value
        val previousSnapshot = currentState.snapshot(result.timestampMs)
        val adaptedDifficulty = module.adaptDifficulty(previousDifficulty, result)

        val projectedSessions = currentState.sessions + result
        val projectedSnapshot = CognitiveScoringEngine.buildSnapshot(projectedSessions, result.timestampMs)

        val prevEma = previousSnapshot.domainScores[module.domain] ?: 0.0
        val newEma = projectedSnapshot.domainScores[module.domain] ?: result.rawScorePercent
        val prevRt = currentState.sessions
            .filter { it.domain == module.domain && it.meanReactionMs != null }
            .maxByOrNull { it.timestampMs }
            ?.meanReactionMs

        val active = _activeSession.value
        val isQueueRun = active != null && active.queue.isNotEmpty()
        var workoutSummary: DailyWorkoutSummary? = null
        if (isQueueRun && active != null) {
            val delta = WorkoutDomainDelta(
                domain = module.domain,
                moduleNameEs = module.name.es,
                moduleNameEn = module.name.en,
                prevEma = prevEma,
                newEma = newEma,
                rtMs = result.meanReactionMs,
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
            repository.recordSession(result, adaptedDifficulty)
            refreshWidgetAsync()
        }

        return SessionOutcomeUi(
            result = result,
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
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val content = getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                        input.bufferedReader(Charsets.UTF_8).readText()
                    } ?: return@runCatching false
                    repository.importBackupJson(content)
                }.getOrDefault(false)
            }
            if (ok) refreshWidgetAsync()
            _backupMessage.value = if (ok) {
                if (isSpanish) "Respaldo importado y restaurado." else "Backup imported and restored."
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
        viewModelScope.launch { repository.setSoundEnabled(enabled) }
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

    fun setMutatorsEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setMutatorsEnabled(enabled) }
    }

    fun setParadoxSandboxUnlocked(enabled: Boolean) {
        viewModelScope.launch { repository.setParadoxSandboxUnlocked(enabled) }
    }

    fun handleWidgetLaunchAction(action: String) {
        when (action) {
            AxonPulseWidgetProvider.ACTION_ROULETTE -> startRoulette()
            AxonPulseWidgetProvider.ACTION_BLIND_SPOT -> openBlindSpotTarget(null)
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
        viewModelScope.launch {
            repository.recordCalibrationAndMastery(record)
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
        audioEngine.playLevelUp()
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
    }
}

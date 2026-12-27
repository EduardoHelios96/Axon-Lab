package com.example.core.data

import androidx.compose.runtime.Immutable
import com.example.core.audio.AudioBackend
import com.example.core.engine.CalibrationRecord
import com.example.core.engine.CapstoneCaseRecord
import com.example.core.engine.CognitiveDomain
import com.example.core.engine.CognitiveProfileSnapshot
import com.example.core.engine.CognitiveScoringEngine
import com.example.core.engine.LabRegistry
import com.example.core.engine.MasteryState
import com.example.core.engine.ModuleDifficultyState
import com.example.core.engine.SessionResult
import com.example.core.engine.StemExamSessionRecord
import com.example.core.engine.StemReadoutScale

enum class AppLanguage(val code: String) {
    ES("es"),
    EN("en");

    val isSpanish: Boolean get() = this == ES

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: ES
    }
}

@Immutable
data class UserLabState(
    val language: AppLanguage = AppLanguage.ES,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val zeroDistractionEnabled: Boolean = true,
    val ambientParticlesEnabled: Boolean = true,
    val oledModeEnabled: Boolean = false,
    val prefer120HzEnabled: Boolean = true,
    val mutatorsEnabled: Boolean = true,
    val paradoxSandboxUnlocked: Boolean = false,
    val preSessionCheckEnabled: Boolean = false,
    val stemReadoutScale: StemReadoutScale = StemReadoutScale.NORMAL,
    val dailyReminderEnabled: Boolean = false,
    val dailyReminderHour: Int = 20,
    val dailyReminderMinute: Int = 0,
    val sessionDurationSec: Int = 60,
    val sessions: List<SessionResult> = emptyList(),
    val difficulties: Map<String, ModuleDifficultyState> = defaultDifficulties(),
    val streakDays: Int = 0,
    val lastActiveEpochDay: Long? = null,
    val personalBests: Map<String, Double> = emptyMap(),
    val stemExamRecords: List<StemExamSessionRecord> = emptyList(),
    val calibrationRecords: List<CalibrationRecord> = emptyList(),
    val masteryStates: Map<String, MasteryState> = emptyMap(),
    val capstoneRecords: List<CapstoneCaseRecord> = emptyList(),
    val frameMetricsDebugEnabled: Boolean = false,
    val visualEdgePulseEnabled: Boolean = true,
    val oneHandedModeEnabled: Boolean = false,
    val audioBackend: AudioBackend = AudioBackend.SOUND_POOL,
    val audioMasterVolume: Float = 0.85f,
    val showTutorialByDefault: Boolean = true
) {
    fun difficultyFor(moduleId: String): ModuleDifficultyState {
        return difficulties[moduleId]
            ?: LabRegistry.findById(moduleId)?.defaultDifficulty
            ?: ModuleDifficultyState(moduleId = moduleId)
    }

    fun snapshot(nowMs: Long = System.currentTimeMillis()): CognitiveProfileSnapshot {
        return CognitiveScoringEngine.buildSnapshot(sessions, nowMs)
    }

    fun bestScoreFor(moduleId: String): Double = personalBests[moduleId] ?: 0.0

    companion object {
        fun defaultDifficulties(): Map<String, ModuleDifficultyState> =
            LabRegistry.modules.associate { it.id to it.defaultDifficulty }
    }
}

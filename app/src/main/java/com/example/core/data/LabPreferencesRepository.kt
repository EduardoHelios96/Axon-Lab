package com.example.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.audio.AudioBackend
import com.example.core.engine.BackupIntegrityEngine
import com.example.core.engine.BackupStatus
import com.example.core.engine.BackupVerification
import com.example.core.engine.CalibrationEngine
import com.example.core.engine.CalibrationRecord
import com.example.core.engine.CapstoneCaseEngine
import com.example.core.engine.CapstoneCaseRecord
import com.example.core.engine.CognitiveDomain
import com.example.core.engine.LabRegistry
import com.example.core.engine.MasteryScheduler
import com.example.core.engine.MasteryState
import com.example.core.engine.MergeDiff
import com.example.core.engine.ModuleDifficultyState
import com.example.core.engine.SanitizedState
import com.example.core.engine.SessionContext
import com.example.core.engine.SessionResult
import com.example.core.engine.SleepBucket
import com.example.core.engine.StemExamSessionRecord
import com.example.core.engine.StemLabId
import com.example.core.engine.StemMode
import com.example.core.engine.StemProgressEngine
import com.example.core.engine.StemReadoutScale
import com.example.core.engine.StateSchemaMigrator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

@androidx.compose.runtime.Immutable
data class BackupImportPreview(
    val verification: BackupVerification,
    val sanitized: SanitizedState?,
    val diff: MergeDiff
)

private val Context.axonLabDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "axon_lab_prefs"
)

/**
 * Offline-first persistence repository backed by Jetpack DataStore Preferences
 * with safe org.json serialization plus local JSON backup export/import.
 */
class LabPreferencesRepository(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language_code")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val ZERO_DISTRACTION = booleanPreferencesKey("zero_distraction_enabled")
        val AMBIENT_PARTICLES = booleanPreferencesKey("ambient_particles_enabled")
        val OLED_MODE_ENABLED = booleanPreferencesKey("oled_mode_enabled")
        val PREFER_120HZ_ENABLED = booleanPreferencesKey("prefer_120hz_enabled")
        val MUTATORS_ENABLED = booleanPreferencesKey("mutators_auto_enabled")
        val PARADOX_SANDBOX_UNLOCKED = booleanPreferencesKey("paradox_sandbox_unlocked")
        val PRE_SESSION_CHECK_ENABLED = booleanPreferencesKey("pre_session_check_enabled")
        val STEM_READOUT_SCALE = stringPreferencesKey("stem_readout_scale")
        val DAILY_REMINDER_ENABLED = booleanPreferencesKey("daily_reminder_enabled")
        val DAILY_REMINDER_HOUR = intPreferencesKey("daily_reminder_hour")
        val DAILY_REMINDER_MINUTE = intPreferencesKey("daily_reminder_minute")
        val SESSION_DURATION = intPreferencesKey("session_duration_sec")
        val SHOW_TUTORIAL = booleanPreferencesKey("show_tutorial_default")
        val STREAK_DAYS = intPreferencesKey("streak_days")
        val LAST_ACTIVE_DAY = longPreferencesKey("last_active_epoch_day")
        val SESSIONS_JSON = stringPreferencesKey("sessions_json")
        val DIFFICULTIES_JSON = stringPreferencesKey("difficulties_json")
        val PERSONAL_BESTS_JSON = stringPreferencesKey("personal_bests_json")
        val STEM_EXAM_RECORDS_JSON = stringPreferencesKey("stem_exam_records_json")
        val CALIBRATION_RECORDS_JSON = stringPreferencesKey("calibration_records_json")
        val MASTERY_STATES_JSON = stringPreferencesKey("mastery_states_json")
        val CAPSTONE_RECORDS_JSON = stringPreferencesKey("capstone_records_json")
        val FRAME_METRICS_DEBUG_ENABLED = booleanPreferencesKey("frame_metrics_debug_enabled")
        val VISUAL_EDGE_PULSE_ENABLED = booleanPreferencesKey("visual_edge_pulse_enabled")
        val ONE_HANDED_MODE_ENABLED = booleanPreferencesKey("one_handed_mode_enabled")
        val AUDIO_BACKEND = stringPreferencesKey("audio_backend")
        val AUDIO_MASTER_VOLUME = floatPreferencesKey("audio_master_volume")
    }

    private val maxStoredSessions = 360
    private val maxStoredStemExams = 500

    val stateFlow: Flow<UserLabState> = context.axonLabDataStore.data
        .catch { ex ->
            if (ex is IOException) {
                emit(androidx.datastore.preferences.core.emptyPreferences())
            } else {
                throw ex
            }
        }
        .map { prefs ->
            val language = AppLanguage.fromCode(prefs[Keys.LANGUAGE])
            val soundEnabled = prefs[Keys.SOUND_ENABLED] ?: true
            val hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true
            val zeroDistraction = prefs[Keys.ZERO_DISTRACTION] ?: true
            val ambientParticles = prefs[Keys.AMBIENT_PARTICLES] ?: true
            val oledMode = prefs[Keys.OLED_MODE_ENABLED] ?: false
            val prefer120Hz = prefs[Keys.PREFER_120HZ_ENABLED] ?: true
            val mutatorsEnabled = prefs[Keys.MUTATORS_ENABLED] ?: true
            val paradoxSandboxUnlocked = prefs[Keys.PARADOX_SANDBOX_UNLOCKED] ?: false
            val preSessionCheckEnabled = prefs[Keys.PRE_SESSION_CHECK_ENABLED] ?: false
            val readoutScale = StemReadoutScale.fromId(prefs[Keys.STEM_READOUT_SCALE])
            val reminderEnabled = prefs[Keys.DAILY_REMINDER_ENABLED] ?: false
            val reminderHour = (prefs[Keys.DAILY_REMINDER_HOUR] ?: 20).coerceIn(0, 23)
            val reminderMinute = (prefs[Keys.DAILY_REMINDER_MINUTE] ?: 0).coerceIn(0, 59)
            val sessionDuration = (prefs[Keys.SESSION_DURATION] ?: 60).coerceIn(60, 90)
            val showTutorial = prefs[Keys.SHOW_TUTORIAL] ?: true
            val rawStreak = prefs[Keys.STREAK_DAYS] ?: 0
            val lastDay = prefs[Keys.LAST_ACTIVE_DAY]
            val today = currentEpochDay()
            val effectiveStreak = if (lastDay != null && (today - lastDay) > 1L) 0 else rawStreak

            val sessions = decodeSessions(prefs[Keys.SESSIONS_JSON])
            val difficulties = decodeDifficulties(prefs[Keys.DIFFICULTIES_JSON])
            val personalBests = decodeBests(prefs[Keys.PERSONAL_BESTS_JSON])
            val stemExams = decodeStemExams(prefs[Keys.STEM_EXAM_RECORDS_JSON])
            val calibrationRecords = decodeCalibrationRecords(prefs[Keys.CALIBRATION_RECORDS_JSON])
            val masteryStates = decodeMasteryStates(prefs[Keys.MASTERY_STATES_JSON])
            val capstoneRecords = decodeCapstoneRecords(prefs[Keys.CAPSTONE_RECORDS_JSON])
            val frameMetricsDebugEnabled = prefs[Keys.FRAME_METRICS_DEBUG_ENABLED] ?: false
            val visualEdgePulseEnabled = prefs[Keys.VISUAL_EDGE_PULSE_ENABLED] ?: true
            val oneHandedModeEnabled = prefs[Keys.ONE_HANDED_MODE_ENABLED] ?: false
            val audioBackend = AudioBackend.fromId(prefs[Keys.AUDIO_BACKEND])
            val audioMasterVolume = (prefs[Keys.AUDIO_MASTER_VOLUME] ?: 0.85f).let {
                if (it.isFinite()) it.coerceIn(0f, 1f) else 0.85f
            }

            UserLabState(
                language = language,
                soundEnabled = soundEnabled,
                hapticsEnabled = hapticsEnabled,
                zeroDistractionEnabled = zeroDistraction,
                ambientParticlesEnabled = ambientParticles,
                oledModeEnabled = oledMode,
                prefer120HzEnabled = prefer120Hz,
                mutatorsEnabled = mutatorsEnabled,
                paradoxSandboxUnlocked = paradoxSandboxUnlocked,
                preSessionCheckEnabled = preSessionCheckEnabled,
                stemReadoutScale = readoutScale,
                dailyReminderEnabled = reminderEnabled,
                dailyReminderHour = reminderHour,
                dailyReminderMinute = reminderMinute,
                sessionDurationSec = sessionDuration,
                sessions = sessions,
                difficulties = difficulties,
                streakDays = effectiveStreak,
                lastActiveEpochDay = lastDay,
                personalBests = personalBests,
                stemExamRecords = stemExams,
                calibrationRecords = calibrationRecords,
                masteryStates = masteryStates,
                capstoneRecords = capstoneRecords,
                frameMetricsDebugEnabled = frameMetricsDebugEnabled,
                visualEdgePulseEnabled = visualEdgePulseEnabled,
                oneHandedModeEnabled = oneHandedModeEnabled,
                audioBackend = audioBackend,
                audioMasterVolume = audioMasterVolume,
                showTutorialByDefault = showTutorial
            )
        }

    suspend fun setLanguage(language: AppLanguage) {
        context.axonLabDataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        context.axonLabDataStore.edit { it[Keys.SOUND_ENABLED] = enabled }
    }

    suspend fun setAudioBackend(backend: AudioBackend) {
        context.axonLabDataStore.edit { it[Keys.AUDIO_BACKEND] = backend.id }
    }

    suspend fun setAudioMasterVolume(volume: Float) {
        val safe = if (volume.isFinite()) volume.coerceIn(0f, 1f) else 0.85f
        context.axonLabDataStore.edit { it[Keys.AUDIO_MASTER_VOLUME] = safe }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.axonLabDataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun setZeroDistractionEnabled(enabled: Boolean) {
        context.axonLabDataStore.edit { it[Keys.ZERO_DISTRACTION] = enabled }
    }

    suspend fun setAmbientParticlesEnabled(enabled: Boolean) {
        context.axonLabDataStore.edit { it[Keys.AMBIENT_PARTICLES] = enabled }
    }

    suspend fun setOledModeEnabled(enabled: Boolean) {
        context.axonLabDataStore.edit { it[Keys.OLED_MODE_ENABLED] = enabled }
    }

    suspend fun setPrefer120HzEnabled(enabled: Boolean) {
        context.axonLabDataStore.edit { it[Keys.PREFER_120HZ_ENABLED] = enabled }
    }

    suspend fun setMutatorsEnabled(enabled: Boolean) {
        context.axonLabDataStore.edit { it[Keys.MUTATORS_ENABLED] = enabled }
    }

    suspend fun setParadoxSandboxUnlocked(enabled: Boolean) {
        context.axonLabDataStore.edit { it[Keys.PARADOX_SANDBOX_UNLOCKED] = enabled }
    }

    suspend fun setPreSessionCheckEnabled(enabled: Boolean) {
        context.axonLabDataStore.edit { it[Keys.PRE_SESSION_CHECK_ENABLED] = enabled }
    }

    suspend fun setStemReadoutScale(scale: StemReadoutScale) {
        context.axonLabDataStore.edit { it[Keys.STEM_READOUT_SCALE] = scale.id }
    }

    suspend fun recordCalibrationAndMastery(record: CalibrationRecord) {
        context.axonLabDataStore.edit { prefs ->
            val currentCal = decodeCalibrationRecords(prefs[Keys.CALIBRATION_RECORDS_JSON])
            val updatedCal = CalibrationEngine.appendRecord(currentCal, record, CalibrationEngine.MAX_RECORDS)
            prefs[Keys.CALIBRATION_RECORDS_JSON] = encodeCalibrationRecords(updatedCal)

            val currentMastery = decodeMasteryStates(prefs[Keys.MASTERY_STATES_JSON])
            val updatedMastery = MasteryScheduler.applyRecord(currentMastery, record)
            prefs[Keys.MASTERY_STATES_JSON] = encodeMasteryStates(updatedMastery)
        }
    }

    suspend fun setFrameMetricsDebugEnabled(enabled: Boolean) {
        context.axonLabDataStore.edit { it[Keys.FRAME_METRICS_DEBUG_ENABLED] = enabled }
    }

    suspend fun setVisualEdgePulseEnabled(enabled: Boolean) {
        context.axonLabDataStore.edit { it[Keys.VISUAL_EDGE_PULSE_ENABLED] = enabled }
    }

    suspend fun setOneHandedModeEnabled(enabled: Boolean) {
        context.axonLabDataStore.edit { it[Keys.ONE_HANDED_MODE_ENABLED] = enabled }
    }

    suspend fun recordCapstoneCase(record: CapstoneCaseRecord) {
        context.axonLabDataStore.edit { prefs ->
            val current = decodeCapstoneRecords(prefs[Keys.CAPSTONE_RECORDS_JSON])
            val updated = CapstoneCaseEngine.appendRecord(current, record, CapstoneCaseEngine.MAX_RECORDS)
            prefs[Keys.CAPSTONE_RECORDS_JSON] = encodeCapstoneRecords(updated)
        }
    }

    suspend fun updateSessionPostMortem(moduleId: String, timestampMs: Long, note: String) {
        val clean = note.replace('\r', ' ').replace('\n', ' ').replace('\t', ' ').trim().take(240)
        context.axonLabDataStore.edit { prefs ->
            val current = decodeSessions(prefs[Keys.SESSIONS_JSON])
            val updated = current.map { s ->
                if (s.moduleId == moduleId && s.timestampMs == timestampMs) s.copy(postMortem = clean) else s
            }
            prefs[Keys.SESSIONS_JSON] = encodeSessions(updated)
        }
    }

    suspend fun updateCalibrationPostMortem(recordId: String, note: String) {
        val clean = note.replace('\r', ' ').replace('\n', ' ').replace('\t', ' ').trim().take(240)
        context.axonLabDataStore.edit { prefs ->
            val current = decodeCalibrationRecords(prefs[Keys.CALIBRATION_RECORDS_JSON])
            val updated = current.map { c ->
                if (c.id == recordId) c.copy(postMortem = clean) else c
            }
            prefs[Keys.CALIBRATION_RECORDS_JSON] = encodeCalibrationRecords(updated)
        }
    }

    suspend fun recordStemExamSession(record: StemExamSessionRecord) {
        context.axonLabDataStore.edit { prefs ->
            val current = decodeStemExams(prefs[Keys.STEM_EXAM_RECORDS_JSON])
            val updated = StemProgressEngine.recordSession(current, StemMode.EXAM, record)
            val trimmed = if (updated.size > maxStoredStemExams) {
                updated.takeLast(maxStoredStemExams)
            } else {
                updated
            }
            prefs[Keys.STEM_EXAM_RECORDS_JSON] = encodeStemExams(trimmed)
        }
    }

    suspend fun setDailyReminder(enabled: Boolean, hour: Int, minute: Int) {
        context.axonLabDataStore.edit { prefs ->
            prefs[Keys.DAILY_REMINDER_ENABLED] = enabled
            prefs[Keys.DAILY_REMINDER_HOUR] = hour.coerceIn(0, 23)
            prefs[Keys.DAILY_REMINDER_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun setSessionDuration(durationSec: Int) {
        val clamped = when {
            durationSec <= 60 -> 60
            durationSec <= 75 -> 75
            else -> 90
        }
        context.axonLabDataStore.edit { it[Keys.SESSION_DURATION] = clamped }
    }

    suspend fun setShowTutorialByDefault(show: Boolean) {
        context.axonLabDataStore.edit { it[Keys.SHOW_TUTORIAL] = show }
    }

    suspend fun recordSession(
        result: SessionResult,
        nextDifficulty: ModuleDifficultyState
    ) {
        val today = currentEpochDay()
        context.axonLabDataStore.edit { prefs ->
            val currentSessions = decodeSessions(prefs[Keys.SESSIONS_JSON]).toMutableList()
            currentSessions.add(result)
            val trimmed = if (currentSessions.size > maxStoredSessions) {
                currentSessions.takeLast(maxStoredSessions)
            } else currentSessions
            prefs[Keys.SESSIONS_JSON] = encodeSessions(trimmed)

            val diffs = decodeDifficulties(prefs[Keys.DIFFICULTIES_JSON]).toMutableMap()
            diffs[nextDifficulty.moduleId] = nextDifficulty
            prefs[Keys.DIFFICULTIES_JSON] = encodeDifficulties(diffs)

            val bests = decodeBests(prefs[Keys.PERSONAL_BESTS_JSON]).toMutableMap()
            val prevBest = bests[result.moduleId] ?: 0.0
            if (result.rawScorePercent > prevBest) {
                bests[result.moduleId] = result.rawScorePercent
            }
            prefs[Keys.PERSONAL_BESTS_JSON] = encodeBests(bests)

            val lastDay = prefs[Keys.LAST_ACTIVE_DAY]
            val prevStreak = prefs[Keys.STREAK_DAYS] ?: 0
            val newStreak = when {
                lastDay == null -> 1
                today == lastDay -> prevStreak.coerceAtLeast(1)
                today - lastDay == 1L -> prevStreak + 1
                else -> 1
            }
            prefs[Keys.STREAK_DAYS] = newStreak
            prefs[Keys.LAST_ACTIVE_DAY] = today
        }
    }

    suspend fun exportBackupJson(): String {
        val state = stateFlow.first()
        val exportedAtMs = System.currentTimeMillis()
        val root = JSONObject().apply {
            put("schema", "axon_lab_backup_v1")
            put("schemaVersion", StateSchemaMigrator.CURRENT_SCHEMA_VERSION)
            put("exportedAtMs", exportedAtMs)
            put("language", state.language.code)
            put("soundEnabled", state.soundEnabled)
            put("audioBackend", state.audioBackend.id)
            put("audioMasterVolume", state.audioMasterVolume.toDouble())
            put("hapticsEnabled", state.hapticsEnabled)
            put("zeroDistractionEnabled", state.zeroDistractionEnabled)
            put("ambientParticlesEnabled", state.ambientParticlesEnabled)
            put("oledModeEnabled", state.oledModeEnabled)
            put("mutatorsEnabled", state.mutatorsEnabled)
            put("paradoxSandboxUnlocked", state.paradoxSandboxUnlocked)
            put("preSessionCheckEnabled", state.preSessionCheckEnabled)
            put("stemReadoutScale", state.stemReadoutScale.id)
            put("dailyReminderEnabled", state.dailyReminderEnabled)
            put("dailyReminderHour", state.dailyReminderHour)
            put("dailyReminderMinute", state.dailyReminderMinute)
            put("sessionDurationSec", state.sessionDurationSec)
            put("showTutorial", state.showTutorialByDefault)
            put("streakDays", state.streakDays)
            if (state.lastActiveEpochDay != null) put("lastActiveEpochDay", state.lastActiveEpochDay)
            put("sessions", JSONArray(encodeSessions(state.sessions)))
            put("difficulties", JSONObject(encodeDifficulties(state.difficulties)))
            put("personalBests", JSONObject(encodeBests(state.personalBests)))
            put("stemExamRecords", JSONArray(encodeStemExams(state.stemExamRecords)))
            put("calibrationRecords", JSONArray(encodeCalibrationRecords(state.calibrationRecords)))
            put("masteryStates", JSONObject(encodeMasteryStates(state.masteryStates)))
        }
        return BackupIntegrityEngine.wrapEnvelope(
            payloadJson = root.toString(2),
            schemaVersion = StateSchemaMigrator.CURRENT_SCHEMA_VERSION,
            exportedAtMs = exportedAtMs
        )
    }

    suspend fun previewBackupImport(rawJson: String): BackupImportPreview {
        val verification = BackupIntegrityEngine.verifyEnvelope(rawJson)
        val payloadJson = verification.payloadJson
        if (!verification.canImport || payloadJson == null) {
            return BackupImportPreview(
                verification = verification,
                sanitized = null,
                diff = MergeDiff(0, 0, 0, 0)
            )
        }
        return runCatching {
            val trimmed = payloadJson.trim()
            if (!trimmed.startsWith("{")) {
                return@runCatching BackupImportPreview(
                    verification = verification.copy(status = BackupStatus.MALFORMED, payloadJson = null),
                    sanitized = null,
                    diff = MergeDiff(0, 0, 0, 0)
                )
            }
            val root = JSONObject(trimmed)
            val schema = root.optString("schema", "")
            if (schema.isNotEmpty() && schema != "axon_lab_backup_v1") {
                return@runCatching BackupImportPreview(
                    verification = verification.copy(status = BackupStatus.MALFORMED, payloadJson = null),
                    sanitized = null,
                    diff = MergeDiff(0, 0, 0, 0)
                )
            }
            val rawMap = jsonObjectToMap(root)
            val rawVersion = if (root.has("schemaVersion")) root.optInt("schemaVersion", 0) else 0
            val sanitized = StateSchemaMigrator.migrate(rawVersion, rawMap)
            if (sanitized.hadCorruption) {
                return@runCatching BackupImportPreview(
                    verification = verification.copy(status = BackupStatus.MALFORMED, payloadJson = null),
                    sanitized = null,
                    diff = MergeDiff(0, 0, 0, 0)
                )
            }
            val current = stateFlow.first()
            val localIds = buildSet {
                current.sessions.forEach { add("s:${it.moduleId}_${it.timestampMs}") }
                current.stemExamRecords.forEach { add("e:${it.labId.registryId}_${it.timestampMs}") }
                current.calibrationRecords.forEach { add("c:${it.id}") }
            }
            val incomingIds = buildSet {
                sanitized.sessions.forEach { add("s:${it.moduleId}_${it.timestampMs}") }
                sanitized.stemExamRecords.forEach { add("e:${it.labId.registryId}_${it.timestampMs}") }
                sanitized.calibrationRecords.forEach { add("c:${it.id}") }
            }
            BackupImportPreview(
                verification = verification,
                sanitized = sanitized,
                diff = BackupIntegrityEngine.computeMergeDiff(localIds, incomingIds)
            )
        }.getOrElse {
            BackupImportPreview(
                verification = BackupVerification(BackupStatus.MALFORMED, 0, 0L, null),
                sanitized = null,
                diff = MergeDiff(0, 0, 0, 0)
            )
        }
    }

    suspend fun applyBackupImport(preview: BackupImportPreview, merge: Boolean): Boolean {
        val sanitized = preview.sanitized ?: return false
        if (!preview.verification.canImport) return false
        return runCatching {
            context.axonLabDataStore.edit { prefs ->
                if (merge) {
                    val localSessions = decodeSessions(prefs[Keys.SESSIONS_JSON])
                    val localExams = decodeStemExams(prefs[Keys.STEM_EXAM_RECORDS_JSON])
                    val localCal = decodeCalibrationRecords(prefs[Keys.CALIBRATION_RECORDS_JSON])
                    val localMastery = decodeMasteryStates(prefs[Keys.MASTERY_STATES_JSON])
                    val localBests = decodeBests(prefs[Keys.PERSONAL_BESTS_JSON]).toMutableMap()
                    val localDiffs = decodeDifficulties(prefs[Keys.DIFFICULTIES_JSON]).toMutableMap()

                    val mergedSessions = BackupIntegrityEngine.mergeSessions(localSessions, sanitized.sessions, maxStoredSessions)
                    val mergedExams = BackupIntegrityEngine.mergeStemExams(localExams, sanitized.stemExamRecords, maxStoredStemExams)
                    val mergedCal = BackupIntegrityEngine.mergeCalibrationRecords(localCal, sanitized.calibrationRecords, CalibrationEngine.MAX_RECORDS)
                    val mergedMastery = BackupIntegrityEngine.mergeMasteryStates(localMastery, sanitized.masteryStates)
                    sanitized.personalBests.forEach { (k, v) ->
                        localBests[k] = maxOf(localBests[k] ?: 0.0, v)
                    }
                    sanitized.difficulties.forEach { (k, v) ->
                        val prev = localDiffs[k]
                        if (prev == null || v.level > prev.level) localDiffs[k] = v
                    }
                    val bestStreak = maxOf(prefs[Keys.STREAK_DAYS] ?: 0, sanitized.streakDays)
                    val latestDay = listOfNotNull(prefs[Keys.LAST_ACTIVE_DAY], sanitized.lastActiveEpochDay).maxOrNull()

                    prefs[Keys.STREAK_DAYS] = bestStreak
                    if (latestDay != null) prefs[Keys.LAST_ACTIVE_DAY] = latestDay
                    prefs[Keys.SESSIONS_JSON] = encodeSessions(mergedSessions)
                    prefs[Keys.DIFFICULTIES_JSON] = encodeDifficulties(localDiffs)
                    prefs[Keys.PERSONAL_BESTS_JSON] = encodeBests(localBests)
                    prefs[Keys.STEM_EXAM_RECORDS_JSON] = encodeStemExams(mergedExams)
                    prefs[Keys.CALIBRATION_RECORDS_JSON] = encodeCalibrationRecords(mergedCal)
                    prefs[Keys.MASTERY_STATES_JSON] = encodeMasteryStates(mergedMastery)
                } else {
                    prefs[Keys.LANGUAGE] = sanitized.languageCode
                    prefs[Keys.SOUND_ENABLED] = sanitized.soundEnabled
                    prefs[Keys.AUDIO_BACKEND] = sanitized.audioBackendId
                    prefs[Keys.AUDIO_MASTER_VOLUME] = sanitized.audioMasterVolume
                    prefs[Keys.HAPTICS_ENABLED] = sanitized.hapticsEnabled
                    prefs[Keys.ZERO_DISTRACTION] = sanitized.zeroDistractionEnabled
                    prefs[Keys.AMBIENT_PARTICLES] = sanitized.ambientParticlesEnabled
                    prefs[Keys.OLED_MODE_ENABLED] = sanitized.oledModeEnabled
                    prefs[Keys.MUTATORS_ENABLED] = sanitized.mutatorsEnabled
                    prefs[Keys.PARADOX_SANDBOX_UNLOCKED] = sanitized.paradoxSandboxUnlocked
                    prefs[Keys.PRE_SESSION_CHECK_ENABLED] = sanitized.preSessionCheckEnabled
                    prefs[Keys.STEM_READOUT_SCALE] = sanitized.stemReadoutScaleId
                    prefs[Keys.DAILY_REMINDER_ENABLED] = sanitized.dailyReminderEnabled
                    prefs[Keys.DAILY_REMINDER_HOUR] = sanitized.dailyReminderHour
                    prefs[Keys.DAILY_REMINDER_MINUTE] = sanitized.dailyReminderMinute
                    prefs[Keys.SESSION_DURATION] = sanitized.sessionDurationSec
                    prefs[Keys.SHOW_TUTORIAL] = sanitized.showTutorialByDefault
                    prefs[Keys.STREAK_DAYS] = sanitized.streakDays
                    val lastDay = sanitized.lastActiveEpochDay
                    if (lastDay != null) prefs[Keys.LAST_ACTIVE_DAY] = lastDay else prefs.remove(Keys.LAST_ACTIVE_DAY)
                    prefs[Keys.SESSIONS_JSON] = encodeSessions(sanitized.sessions)
                    prefs[Keys.DIFFICULTIES_JSON] = encodeDifficulties(sanitized.difficulties)
                    prefs[Keys.PERSONAL_BESTS_JSON] = encodeBests(sanitized.personalBests)
                    prefs[Keys.STEM_EXAM_RECORDS_JSON] = encodeStemExams(sanitized.stemExamRecords)
                    prefs[Keys.CALIBRATION_RECORDS_JSON] = encodeCalibrationRecords(sanitized.calibrationRecords)
                    prefs[Keys.MASTERY_STATES_JSON] = encodeMasteryStates(sanitized.masteryStates)
                }
            }
            true
        }.getOrDefault(false)
    }

    suspend fun importBackupJson(rawJson: String): Boolean {
        val preview = previewBackupImport(rawJson)
        return applyBackupImport(preview, merge = false)
    }

    private fun jsonObjectToMap(obj: JSONObject): Map<String, Any?> {
        val out = LinkedHashMap<String, Any?>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = obj.opt(key)
            out[key] = when (value) {
                JSONObject.NULL, null -> null
                is JSONObject -> jsonObjectToMap(value)
                is JSONArray -> jsonArrayToList(value)
                else -> value
            }
        }
        return out
    }

    private fun jsonArrayToList(arr: JSONArray): List<Any?> {
        val out = ArrayList<Any?>(arr.length())
        for (i in 0 until arr.length()) {
            val value = arr.opt(i)
            out.add(
                when (value) {
                    JSONObject.NULL, null -> null
                    is JSONObject -> jsonObjectToMap(value)
                    is JSONArray -> jsonArrayToList(value)
                    else -> value
                }
            )
        }
        return out
    }

    suspend fun resetProgress() {
        context.axonLabDataStore.edit { prefs ->
            prefs.remove(Keys.SESSIONS_JSON)
            prefs.remove(Keys.DIFFICULTIES_JSON)
            prefs.remove(Keys.PERSONAL_BESTS_JSON)
            prefs.remove(Keys.STEM_EXAM_RECORDS_JSON)
            prefs.remove(Keys.CALIBRATION_RECORDS_JSON)
            prefs.remove(Keys.MASTERY_STATES_JSON)
            prefs.remove(Keys.CAPSTONE_RECORDS_JSON)
            prefs.remove(Keys.STREAK_DAYS)
            prefs.remove(Keys.LAST_ACTIVE_DAY)
        }
    }

    private fun currentEpochDay(): Long = System.currentTimeMillis() / MILLIS_PER_DAY

    private fun encodeSessions(list: List<SessionResult>): String {
        val arr = JSONArray()
        for (s in list) {
            val obj = JSONObject().apply {
                put("moduleId", s.moduleId)
                put("domain", s.domain.id)
                put("ts", s.timestampMs)
                put("dur", s.durationSec)
                put("raw", s.rawScorePercent)
                put("acc", s.accuracyPercent)
                if (s.meanReactionMs != null) put("rt", s.meanReactionMs)
                if (s.interferenceMs != null) put("intf", s.interferenceMs)
                put("sl", s.startLevel)
                put("el", s.endLevel)
                put("tc", s.trialsCompleted)
                put("ct", s.correctTrials)
                encodeContext(s.context)?.let { put("ctx", it) }
                if (s.correctRtVarSec != null && s.correctRtVarSec.isFinite() && s.correctRtVarSec > 0.0) {
                    put("vrt", s.correctRtVarSec)
                }
                if (s.postMortem.isNotBlank()) put("pm", s.postMortem.trim())
                if (s.hits != null) put("h", s.hits.coerceAtLeast(0))
                if (s.misses != null) put("m", s.misses.coerceAtLeast(0))
                if (s.falseAlarms != null) put("fa", s.falseAlarms.coerceAtLeast(0))
                if (s.correctRejections != null) put("cr", s.correctRejections.coerceAtLeast(0))
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun decodeSessions(json: String?): List<SessionResult> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            val result = ArrayList<SessionResult>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val domainId = obj.optString("domain")
                val domain = CognitiveDomain.entries.firstOrNull { it.id == domainId } ?: continue
                result.add(
                    SessionResult(
                        moduleId = obj.optString("moduleId"),
                        domain = domain,
                        timestampMs = obj.optLong("ts"),
                        durationSec = obj.optInt("dur", 60),
                        rawScorePercent = obj.optDouble("raw", 0.0).coerceIn(0.0, 100.0),
                        accuracyPercent = obj.optDouble("acc", 0.0).coerceIn(0.0, 100.0),
                        meanReactionMs = if (obj.has("rt")) obj.optInt("rt") else null,
                        interferenceMs = if (obj.has("intf")) obj.optInt("intf") else null,
                        startLevel = obj.optInt("sl", 1).coerceAtLeast(1),
                        endLevel = obj.optInt("el", 1).coerceAtLeast(1),
                        trialsCompleted = obj.optInt("tc", 0).coerceAtLeast(0),
                        correctTrials = obj.optInt("ct", 0).coerceAtLeast(0),
                        context = decodeContext(obj.optJSONObject("ctx")),
                        correctRtVarSec = if (obj.has("vrt") && !obj.isNull("vrt")) {
                            obj.optDouble("vrt").takeIf { it.isFinite() && it > 0.0 }
                        } else null,
                        postMortem = obj.optString("pm", "").trim(),
                        hits = if (obj.has("h") && !obj.isNull("h")) obj.optInt("h").coerceAtLeast(0) else null,
                        misses = if (obj.has("m") && !obj.isNull("m")) obj.optInt("m").coerceAtLeast(0) else null,
                        falseAlarms = if (obj.has("fa") && !obj.isNull("fa")) obj.optInt("fa").coerceAtLeast(0) else null,
                        correctRejections = if (obj.has("cr") && !obj.isNull("cr")) obj.optInt("cr").coerceAtLeast(0) else null
                    )
                )
            }
            result
        }.getOrDefault(emptyList())
    }

    private fun encodeDifficulties(map: Map<String, ModuleDifficultyState>): String {
        val obj = JSONObject()
        map.forEach { (id, d) ->
            obj.put(
                id,
                JSONObject().apply {
                    put("level", d.level)
                    put("nBack", d.nBack)
                    put("exposureMs", d.exposureMs)
                    put("stimIntervalMs", d.stimIntervalMs)
                    put("corsiSpan", d.corsiSpan)
                }
            )
        }
        return obj.toString()
    }

    private fun decodeDifficulties(json: String?): Map<String, ModuleDifficultyState> {
        val defaults = UserLabState.defaultDifficulties().toMutableMap()
        if (json.isNullOrBlank()) return defaults
        return runCatching {
            val obj = JSONObject(json)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val item = obj.optJSONObject(id) ?: continue
                val base = LabRegistry.findById(id)?.defaultDifficulty ?: ModuleDifficultyState(id)
                defaults[id] = ModuleDifficultyState(
                    moduleId = id,
                    level = item.optInt("level", base.level).coerceIn(1, 9),
                    nBack = item.optInt("nBack", base.nBack).coerceIn(1, 6),
                    exposureMs = item.optInt("exposureMs", base.exposureMs).coerceIn(65, 700),
                    stimIntervalMs = item.optInt("stimIntervalMs", base.stimIntervalMs).coerceIn(1800, 3000),
                    corsiSpan = item.optInt("corsiSpan", base.corsiSpan).coerceIn(2, 9)
                )
            }
            defaults
        }.getOrDefault(UserLabState.defaultDifficulties())
    }

    private fun encodeBests(map: Map<String, Double>): String {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v.coerceIn(0.0, 100.0)) }
        return obj.toString()
    }

    private fun decodeBests(json: String?): Map<String, Double> {
        if (json.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(json)
            val map = mutableMapOf<String, Double>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = obj.optDouble(k, 0.0).coerceIn(0.0, 100.0)
            }
            map
        }.getOrDefault(emptyMap())
    }

    private fun encodeStemExams(list: List<StemExamSessionRecord>): String {
        val arr = JSONArray()
        for (rec in list) {
            arr.put(
                JSONObject().apply {
                    put("labId", rec.labId.registryId)
                    put("ts", rec.timestampMs)
                    put("tq", rec.totalQuestions)
                    put("ca", rec.correctAnswers)
                    put("bs", rec.bestStreak)
                    put("ms", rec.avgSolveMs)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeStemExams(json: String?): List<StemExamSessionRecord> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            val result = ArrayList<StemExamSessionRecord>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val labId = StemLabId.fromRegistryId(obj.optString("labId")) ?: continue
                val tq = obj.optInt("tq", 0)
                if (tq <= 0) continue
                result.add(
                    StemExamSessionRecord(
                        labId = labId,
                        timestampMs = obj.optLong("ts", 0L),
                        totalQuestions = tq,
                        correctAnswers = obj.optInt("ca", 0).coerceIn(0, tq),
                        bestStreak = obj.optInt("bs", 0).coerceIn(0, tq),
                        avgSolveMs = obj.optLong("ms", 0L).coerceAtLeast(0L)
                    )
                )
            }
            result
        }.getOrDefault(emptyList())
    }

    private fun encodeCalibrationRecords(list: List<CalibrationRecord>): String {
        val arr = JSONArray()
        for (rec in list.takeLast(CalibrationEngine.MAX_RECORDS)) {
            arr.put(
                JSONObject().apply {
                    put("id", rec.id)
                    put("mod", rec.moduleId)
                    put("tag", rec.conceptTag)
                    put("conf", rec.clampedConfidence)
                    put("ok", rec.correct)
                    put("ts", rec.timestampMs)
                    encodeContext(rec.context)?.let { put("ctx", it) }
                    if (rec.replaySeed != null) put("seed", rec.replaySeed)
                    if (rec.postMortem.isNotBlank()) put("pm", rec.postMortem.trim())
                }
            )
        }
        return arr.toString()
    }

    private fun decodeCalibrationRecords(json: String?): List<CalibrationRecord> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            val result = ArrayList<CalibrationRecord>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val mod = obj.optString("mod").trim()
                val tag = obj.optString("tag").trim()
                if (mod.isEmpty() || tag.isEmpty()) continue
                val conf = obj.optDouble("conf", 0.5).let { if (it.isNaN()) 0.5 else it.coerceIn(0.50, 1.00) }
                result.add(
                    CalibrationRecord(
                        id = obj.optString("id", "cal_$i"),
                        moduleId = mod,
                        conceptTag = tag,
                        confidence = conf,
                        correct = obj.optBoolean("ok", false),
                        timestampMs = obj.optLong("ts", 0L),
                        context = decodeContext(obj.optJSONObject("ctx")),
                        replaySeed = if (obj.has("seed") && !obj.isNull("seed")) obj.optLong("seed") else null,
                        postMortem = obj.optString("pm", "").trim()
                    )
                )
            }
            if (result.size > CalibrationEngine.MAX_RECORDS) result.takeLast(CalibrationEngine.MAX_RECORDS) else result
        }.getOrDefault(emptyList())
    }

    private fun encodeContext(ctx: SessionContext?): JSONObject? {
        if (ctx == null || !ctx.hasAny) return null
        val safe = ctx.sanitized()
        return JSONObject().apply {
            safe.sleepBucket?.let { put("sleep", it.code) }
            safe.alertness?.let { put("alert", it) }
            safe.exercisedToday?.let { put("ex", it) }
            safe.caffeineRecent?.let { put("caf", it) }
        }
    }

    private fun decodeContext(obj: JSONObject?): SessionContext? {
        if (obj == null) return null
        val ctx = SessionContext(
            sleepBucket = if (obj.has("sleep") && !obj.isNull("sleep")) SleepBucket.fromCode(obj.optString("sleep")) else null,
            alertness = if (obj.has("alert") && !obj.isNull("alert")) obj.optInt("alert").coerceIn(1, 5) else null,
            exercisedToday = if (obj.has("ex") && !obj.isNull("ex")) obj.optBoolean("ex") else null,
            caffeineRecent = if (obj.has("caf") && !obj.isNull("caf")) obj.optBoolean("caf") else null
        )
        return if (ctx.hasAny) ctx else null
    }

    private fun encodeMasteryStates(map: Map<String, MasteryState>): String {
        val obj = JSONObject()
        map.forEach { (k, ms) ->
            obj.put(
                k,
                JSONObject().apply {
                    put("mod", ms.moduleId)
                    put("tag", ms.conceptTag)
                    put("step", ms.stepIndex)
                    put("days", ms.intervalDays)
                    put("next", ms.nextReviewAtMs)
                    put("upd", ms.lastUpdatedMs)
                    put("bs", ms.hadBlindSpotMiss)
                }
            )
        }
        return obj.toString()
    }

    private fun decodeMasteryStates(json: String?): Map<String, MasteryState> {
        if (json.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(json)
            val result = mutableMapOf<String, MasteryState>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val item = obj.optJSONObject(k) ?: continue
                val mod = item.optString("mod").trim()
                val tag = item.optString("tag").trim()
                if (mod.isEmpty() || tag.isEmpty()) continue
                val state = MasteryState(
                    moduleId = mod,
                    conceptTag = tag,
                    stepIndex = item.optInt("step", 0).coerceIn(0, MasteryScheduler.LADDER_DAYS.lastIndex),
                    intervalDays = item.optInt("days", 0).coerceAtLeast(0),
                    nextReviewAtMs = item.optLong("next", 0L),
                    lastUpdatedMs = item.optLong("upd", 0L),
                    hadBlindSpotMiss = item.optBoolean("bs", false)
                )
                result[state.key] = state
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun encodeCapstoneRecords(list: List<CapstoneCaseRecord>): String {
        val arr = JSONArray()
        for (rec in list.takeLast(CapstoneCaseEngine.MAX_RECORDS)) {
            val flags = JSONArray()
            rec.stepCorrectFlags.forEach { flags.put(it) }
            arr.put(
                JSONObject().apply {
                    put("id", rec.dossierId)
                    put("ts", rec.completedAtMs)
                    put("st", rec.stepsTotal)
                    put("sc", rec.stepsCorrect)
                    put("ms", rec.totalElapsedMs)
                    put("fl", flags)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeCapstoneRecords(json: String?): List<CapstoneCaseRecord> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            val result = ArrayList<CapstoneCaseRecord>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val st = obj.optInt("st", 0)
                if (id.isEmpty() || st <= 0) continue
                val flagsArr = obj.optJSONArray("fl")
                val flags = ArrayList<Boolean>(flagsArr?.length() ?: 0)
                if (flagsArr != null) {
                    for (j in 0 until flagsArr.length()) {
                        flags.add(flagsArr.optBoolean(j, false))
                    }
                }
                result.add(
                    CapstoneCaseRecord(
                        dossierId = id,
                        completedAtMs = obj.optLong("ts", 0L).coerceAtLeast(0L),
                        stepsTotal = st,
                        stepsCorrect = obj.optInt("sc", 0).coerceIn(0, st),
                        totalElapsedMs = obj.optLong("ms", 0L).coerceAtLeast(0L),
                        stepCorrectFlags = flags
                    )
                )
            }
            if (result.size > CapstoneCaseEngine.MAX_RECORDS) result.takeLast(CapstoneCaseEngine.MAX_RECORDS) else result
        }.getOrDefault(emptyList())
    }

    private companion object {
        const val MILLIS_PER_DAY = 86_400_000L
    }
}

package com.example.core.engine

import com.example.core.audio.AudioBackend

/**
 * Pure Kotlin JVM offline state schema migrator (zero android.*, zero org.json.*).
 * Safely migrates legacy v0.1-v0.12 snapshots without losing history or streaks,
 * strictly clamping ranges and capping CalibrationRecord ring buffer at 200.
 */
data class SanitizedState(
    val schemaVersion: Int = StateSchemaMigrator.CURRENT_SCHEMA_VERSION,
    val migratedFromVersion: Int = 0,
    val languageCode: String = "es",
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val zeroDistractionEnabled: Boolean = true,
    val ambientParticlesEnabled: Boolean = true,
    val oledModeEnabled: Boolean = false,
    val mutatorsEnabled: Boolean = true,
    val paradoxSandboxUnlocked: Boolean = false,
    val preSessionCheckEnabled: Boolean = false,
    val stemReadoutScaleId: String = StemReadoutScale.NORMAL.id,
    val dailyReminderEnabled: Boolean = false,
    val dailyReminderHour: Int = 20,
    val dailyReminderMinute: Int = 0,
    val sessionDurationSec: Int = 60,
    val showTutorialByDefault: Boolean = true,
    val streakDays: Int = 0,
    val lastActiveEpochDay: Long? = null,
    val sessions: List<SessionResult> = emptyList(),
    val difficulties: Map<String, ModuleDifficultyState> = emptyMap(),
    val personalBests: Map<String, Double> = emptyMap(),
    val stemExamRecords: List<StemExamSessionRecord> = emptyList(),
    val calibrationRecords: List<CalibrationRecord> = emptyList(),
    val masteryStates: Map<String, MasteryState> = emptyMap(),
    val audioBackendId: String = AudioBackend.SOUND_POOL.id,
    val audioMasterVolume: Float = 0.85f,
    val hadCorruption: Boolean = false
)

object StateSchemaMigrator {

    const val CURRENT_SCHEMA_VERSION: Int = 2
    const val MAX_CALIBRATION_RECORDS: Int = CalibrationEngine.MAX_RECORDS
    const val MAX_SESSIONS: Int = 360
    const val MAX_STEM_EXAMS: Int = 500

    fun clampPercent(value: Any?): Double {
        val raw = toDoubleOrNull(value) ?: return 0.0
        if (!raw.isFinite()) return 0.0
        return raw.coerceIn(0.0, 100.0)
    }

    fun clampConfidence(value: Any?): Double {
        val raw = toDoubleOrNull(value) ?: return CalibrationEngine.MIN_CONFIDENCE
        if (!raw.isFinite()) return CalibrationEngine.MIN_CONFIDENCE
        return raw.coerceIn(CalibrationEngine.MIN_CONFIDENCE, CalibrationEngine.MAX_CONFIDENCE)
    }

    fun clampNBack(value: Any?, fallback: Int = 2): Int =
        (toIntOrNull(value) ?: fallback).coerceIn(1, 6)

    fun clampCorsiSpan(value: Any?, fallback: Int = 4): Int =
        (toIntOrNull(value) ?: fallback).coerceIn(2, 9)

    fun sanitizeLanguageCode(value: Any?): String {
        val code = (value as? String)?.trim()?.lowercase()
        return if (code == "en") "en" else "es"
    }

    fun sanitizeReadoutScaleId(value: Any?): String {
        val id = (value as? String)?.trim()?.lowercase()
        return StemReadoutScale.entries.firstOrNull { it.id == id }?.id ?: StemReadoutScale.NORMAL.id
    }

    fun sanitizeAudioBackendId(value: Any?): String =
        AudioBackend.fromId(value as? String).id

    fun sanitizeAudioVolume(value: Any?): Float {
        val raw = toDoubleOrNull(value) ?: 0.85
        if (!raw.isFinite()) return 0.85f
        return raw.toFloat().coerceIn(0f, 1f)
    }

    fun sanitizeDuration(value: Any?): Int {
        val sec = toIntOrNull(value) ?: 60
        return when {
            sec <= 60 -> 60
            sec <= 75 -> 75
            else -> 90
        }
    }

    fun migrate(rawVersion: Int?, snapshotMap: Map<String, Any?>?): SanitizedState {
        if (snapshotMap == null) {
            return SanitizedState(
                schemaVersion = CURRENT_SCHEMA_VERSION,
                migratedFromVersion = rawVersion ?: 0,
                hadCorruption = true
            )
        }

        val fromVer = (rawVersion ?: toIntOrNull(snapshotMap["schemaVersion"]) ?: 0).coerceAtLeast(0)
        val rawStreak = (toIntOrNull(snapshotMap["streakDays"]) ?: 0).coerceAtLeast(0)
        val lastDay = toLongOrNull(snapshotMap["lastActiveEpochDay"])?.takeIf { it >= 0L }

        val sessions = sanitizeSessions(snapshotMap["sessions"])
        val difficulties = sanitizeDifficulties(snapshotMap["difficulties"])
        val bests = sanitizeBests(snapshotMap["personalBests"])
        val stemExams = sanitizeStemExams(snapshotMap["stemExamRecords"])
        val calibrations = sanitizeCalibrations(snapshotMap["calibrationRecords"])
        val mastery = sanitizeMasteryStates(snapshotMap["masteryStates"])

        return SanitizedState(
            schemaVersion = CURRENT_SCHEMA_VERSION,
            migratedFromVersion = fromVer,
            languageCode = sanitizeLanguageCode(snapshotMap["language"]),
            soundEnabled = toBoolean(snapshotMap["soundEnabled"], true),
            hapticsEnabled = toBoolean(snapshotMap["hapticsEnabled"], true),
            zeroDistractionEnabled = toBoolean(snapshotMap["zeroDistractionEnabled"], true),
            ambientParticlesEnabled = toBoolean(snapshotMap["ambientParticlesEnabled"], true),
            oledModeEnabled = toBoolean(snapshotMap["oledModeEnabled"], false),
            mutatorsEnabled = toBoolean(snapshotMap["mutatorsEnabled"], true),
            paradoxSandboxUnlocked = toBoolean(snapshotMap["paradoxSandboxUnlocked"], false),
            preSessionCheckEnabled = toBoolean(snapshotMap["preSessionCheckEnabled"], false),
            stemReadoutScaleId = sanitizeReadoutScaleId(snapshotMap["stemReadoutScale"]),
            dailyReminderEnabled = toBoolean(snapshotMap["dailyReminderEnabled"], false),
            dailyReminderHour = (toIntOrNull(snapshotMap["dailyReminderHour"]) ?: 20).coerceIn(0, 23),
            dailyReminderMinute = (toIntOrNull(snapshotMap["dailyReminderMinute"]) ?: 0).coerceIn(0, 59),
            sessionDurationSec = sanitizeDuration(snapshotMap["sessionDurationSec"]),
            showTutorialByDefault = toBoolean(snapshotMap["showTutorial"], true),
            streakDays = rawStreak,
            lastActiveEpochDay = lastDay,
            sessions = sessions,
            difficulties = difficulties,
            personalBests = bests,
            stemExamRecords = stemExams,
            calibrationRecords = calibrations,
            masteryStates = mastery,
            audioBackendId = sanitizeAudioBackendId(snapshotMap["audioBackend"]),
            audioMasterVolume = sanitizeAudioVolume(snapshotMap["audioMasterVolume"]),
            hadCorruption = false
        )
    }

    private fun sanitizeSessions(raw: Any?): List<SessionResult> {
        val list = raw as? List<*> ?: return emptyList()
        val result = ArrayList<SessionResult>(list.size.coerceAtMost(MAX_SESSIONS))
        for (entry in list) {
            val m = entry as? Map<*, *> ?: continue
            val moduleId = (m["moduleId"] as? String)?.trim().orEmpty()
            if (moduleId.isEmpty()) continue
            val domainId = (m["domain"] as? String)?.trim().orEmpty()
            val domain = CognitiveDomain.entries.firstOrNull { it.id == domainId } ?: continue
            result.add(
                SessionResult(
                    moduleId = moduleId,
                    domain = domain,
                    timestampMs = (toLongOrNull(m["ts"]) ?: 0L).coerceAtLeast(0L),
                    durationSec = (toIntOrNull(m["dur"]) ?: 60).coerceIn(1, 3600),
                    rawScorePercent = clampPercent(m["raw"]),
                    accuracyPercent = clampPercent(m["acc"]),
                    meanReactionMs = toIntOrNull(m["rt"])?.coerceAtLeast(0),
                    interferenceMs = toIntOrNull(m["intf"]),
                    startLevel = (toIntOrNull(m["sl"]) ?: 1).coerceIn(1, 9),
                    endLevel = (toIntOrNull(m["el"]) ?: 1).coerceIn(1, 9),
                    trialsCompleted = (toIntOrNull(m["tc"]) ?: 0).coerceAtLeast(0),
                    correctTrials = (toIntOrNull(m["ct"]) ?: 0).coerceAtLeast(0),
                    context = sanitizeContext(m["ctx"]),
                    correctRtVarSec = toDoubleOrNull(m["vrt"])?.takeIf { it.isFinite() && it > 0.0 },
                    postMortem = (m["pm"] as? String)?.trim().orEmpty(),
                    hits = toIntOrNull(m["h"])?.coerceAtLeast(0),
                    misses = toIntOrNull(m["m"])?.coerceAtLeast(0),
                    falseAlarms = toIntOrNull(m["fa"])?.coerceAtLeast(0),
                    correctRejections = toIntOrNull(m["cr"])?.coerceAtLeast(0)
                )
            )
        }
        return if (result.size > MAX_SESSIONS) result.takeLast(MAX_SESSIONS) else result
    }

    private fun sanitizeDifficulties(raw: Any?): Map<String, ModuleDifficultyState> {
        val map = raw as? Map<*, *> ?: return emptyMap()
        val out = mutableMapOf<String, ModuleDifficultyState>()
        for ((k, v) in map) {
            val id = (k as? String)?.trim().orEmpty()
            val item = v as? Map<*, *> ?: continue
            if (id.isEmpty()) continue
            val base = LabRegistry.findById(id)?.defaultDifficulty ?: ModuleDifficultyState(id)
            out[id] = ModuleDifficultyState(
                moduleId = id,
                level = (toIntOrNull(item["level"]) ?: base.level).coerceIn(1, 9),
                nBack = clampNBack(item["nBack"], base.nBack),
                exposureMs = (toIntOrNull(item["exposureMs"]) ?: base.exposureMs).coerceIn(65, 700),
                stimIntervalMs = (toIntOrNull(item["stimIntervalMs"]) ?: base.stimIntervalMs).coerceIn(1800, 3000),
                corsiSpan = clampCorsiSpan(item["corsiSpan"], base.corsiSpan)
            )
        }
        return out
    }

    private fun sanitizeBests(raw: Any?): Map<String, Double> {
        val map = raw as? Map<*, *> ?: return emptyMap()
        val out = mutableMapOf<String, Double>()
        for ((k, v) in map) {
            val key = (k as? String)?.trim().orEmpty()
            if (key.isEmpty()) continue
            out[key] = clampPercent(v)
        }
        return out
    }

    private fun sanitizeStemExams(raw: Any?): List<StemExamSessionRecord> {
        val list = raw as? List<*> ?: return emptyList()
        val out = ArrayList<StemExamSessionRecord>(list.size.coerceAtMost(MAX_STEM_EXAMS))
        for (entry in list) {
            val m = entry as? Map<*, *> ?: continue
            val labIdStr = (m["labId"] as? String)?.trim().orEmpty()
            val labId = StemLabId.fromRegistryId(labIdStr) ?: continue
            val tq = toIntOrNull(m["tq"]) ?: 0
            if (tq <= 0) continue
            out.add(
                StemExamSessionRecord(
                    labId = labId,
                    timestampMs = (toLongOrNull(m["ts"]) ?: 0L).coerceAtLeast(0L),
                    totalQuestions = tq,
                    correctAnswers = (toIntOrNull(m["ca"]) ?: 0).coerceIn(0, tq),
                    bestStreak = (toIntOrNull(m["bs"]) ?: 0).coerceIn(0, tq),
                    avgSolveMs = (toLongOrNull(m["ms"]) ?: 0L).coerceAtLeast(0L)
                )
            )
        }
        return if (out.size > MAX_STEM_EXAMS) out.takeLast(MAX_STEM_EXAMS) else out
    }

    private fun sanitizeCalibrations(raw: Any?): List<CalibrationRecord> {
        val list = raw as? List<*> ?: return emptyList()
        val out = ArrayList<CalibrationRecord>(list.size.coerceAtMost(MAX_CALIBRATION_RECORDS))
        list.forEachIndexed { idx, entry ->
            val m = entry as? Map<*, *> ?: return@forEachIndexed
            val mod = (m["mod"] as? String)?.trim().orEmpty()
            val tag = (m["tag"] as? String)?.trim().orEmpty()
            if (mod.isEmpty() || tag.isEmpty()) return@forEachIndexed
            val id = (m["id"] as? String)?.trim()?.ifEmpty { "cal_$idx" } ?: "cal_$idx"
            out.add(
                CalibrationRecord(
                    id = id,
                    moduleId = mod,
                    conceptTag = tag,
                    confidence = clampConfidence(m["conf"]),
                    correct = toBoolean(m["ok"], false),
                    timestampMs = (toLongOrNull(m["ts"]) ?: 0L).coerceAtLeast(0L),
                    context = sanitizeContext(m["ctx"]),
                    replaySeed = toLongOrNull(m["seed"]),
                    postMortem = (m["pm"] as? String)?.trim().orEmpty()
                )
            )
        }
        return if (out.size > MAX_CALIBRATION_RECORDS) out.takeLast(MAX_CALIBRATION_RECORDS) else out
    }

    private fun sanitizeContext(raw: Any?): SessionContext? {
        val m = raw as? Map<*, *> ?: return null
        val sleep = SleepBucket.fromCode(m["sleep"] as? String)
        val alert = toIntOrNull(m["alert"])?.coerceIn(1, 5)
        val exercise = m["ex"]?.let {
            when (it) {
                is Boolean -> it
                is String -> when (it.trim().lowercase()) {
                    "true", "1" -> true
                    "false", "0" -> false
                    else -> null
                }
                else -> null
            }
        }
        val caffeine = m["caf"]?.let {
            when (it) {
                is Boolean -> it
                is String -> when (it.trim().lowercase()) {
                    "true", "1" -> true
                    "false", "0" -> false
                    else -> null
                }
                else -> null
            }
        }
        val ctx = SessionContext(
            sleepBucket = sleep,
            alertness = alert,
            exercisedToday = exercise,
            caffeineRecent = caffeine
        )
        return if (ctx.hasAny) ctx else null
    }

    private fun sanitizeMasteryStates(raw: Any?): Map<String, MasteryState> {
        val map = raw as? Map<*, *> ?: return emptyMap()
        val out = mutableMapOf<String, MasteryState>()
        for ((_, v) in map) {
            val item = v as? Map<*, *> ?: continue
            val mod = (item["mod"] as? String)?.trim().orEmpty()
            val tag = (item["tag"] as? String)?.trim().orEmpty()
            if (mod.isEmpty() || tag.isEmpty()) continue
            val state = MasteryState(
                moduleId = mod,
                conceptTag = tag,
                stepIndex = (toIntOrNull(item["step"]) ?: 0).coerceIn(0, MasteryScheduler.LADDER_DAYS.lastIndex),
                intervalDays = (toIntOrNull(item["days"]) ?: 0).coerceAtLeast(0),
                nextReviewAtMs = (toLongOrNull(item["next"]) ?: 0L).coerceAtLeast(0L),
                lastUpdatedMs = (toLongOrNull(item["upd"]) ?: 0L).coerceAtLeast(0L),
                hadBlindSpotMiss = toBoolean(item["bs"], false)
            )
            out[state.key] = state
        }
        return out
    }

    private fun toDoubleOrNull(v: Any?): Double? = when (v) {
        is Double -> v
        is Float -> v.toDouble()
        is Number -> v.toDouble()
        is String -> v.trim().toDoubleOrNull()
        else -> null
    }

    private fun toIntOrNull(v: Any?): Int? = when (v) {
        is Int -> v
        is Long -> v.toInt()
        is Double -> if (v.isFinite()) v.toInt() else null
        is Float -> if (v.isFinite()) v.toInt() else null
        is Number -> v.toInt()
        is String -> v.trim().toDoubleOrNull()?.takeIf { it.isFinite() }?.toInt()
        else -> null
    }

    private fun toLongOrNull(v: Any?): Long? = when (v) {
        is Long -> v
        is Int -> v.toLong()
        is Double -> if (v.isFinite()) v.toLong() else null
        is Float -> if (v.isFinite()) v.toLong() else null
        is Number -> v.toLong()
        is String -> v.trim().toLongOrNull() ?: v.trim().toDoubleOrNull()?.takeIf { it.isFinite() }?.toLong()
        else -> null
    }

    private fun toBoolean(v: Any?, default: Boolean): Boolean = when (v) {
        is Boolean -> v
        is String -> when (v.trim().lowercase()) {
            "true", "1" -> true
            "false", "0" -> false
            else -> default
        }
        else -> default
    }
}

package com.example.core.engine

/**
 * Pure JVM spaced-retirement scheduler (zero android.* imports).
 * Ladder per (moduleId, conceptTag): 0d -> 7d -> 21d -> 60d.
 * Demotes on blind-spot miss (conf >= 0.80 && !correct) or accuracy < 70%,
 * flooring previously retired tags at 1d so they re-enter active review promptly.
 */
data class MasteryState(
    val moduleId: String,
    val conceptTag: String,
    val stepIndex: Int = 0,
    val intervalDays: Int = 0,
    val nextReviewAtMs: Long = 0L,
    val lastUpdatedMs: Long = 0L,
    val hadBlindSpotMiss: Boolean = false
) {
    val key: String get() = MasteryScheduler.keyFor(moduleId, conceptTag)

    fun isRetired(nowMs: Long): Boolean =
        intervalDays >= MasteryScheduler.RETIRED_MIN_DAYS && nextReviewAtMs > nowMs

    fun isDue(nowMs: Long): Boolean =
        nextReviewAtMs <= nowMs
}

object MasteryScheduler {

    const val MILLIS_PER_DAY: Long = 86_400_000L
    const val RETIRED_MIN_DAYS: Int = 7
    const val PROMOTE_ACCURACY: Double = 0.85
    const val DEMOTE_ACCURACY: Double = 0.70

    val LADDER_DAYS: IntArray = intArrayOf(0, 7, 21, 60)

    fun keyFor(moduleId: String, conceptTag: String): String =
        "${moduleId.trim()}::${conceptTag.trim()}"

    fun update(
        current: MasteryState?,
        moduleId: String,
        conceptTag: String,
        accuracyRatio: Double,
        blindSpotMiss: Boolean,
        nowMs: Long
    ): MasteryState {
        val acc = accuracyRatio.coerceIn(0.0, 1.0)
        val prevStep = (current?.stepIndex ?: 0).coerceIn(0, LADDER_DAYS.lastIndex)
        val wasRetired = (current?.intervalDays ?: 0) >= RETIRED_MIN_DAYS

        val nextStep: Int
        val nextIntervalDays: Int
        val flagBlindSpot: Boolean

        when {
            blindSpotMiss || acc < DEMOTE_ACCURACY -> {
                nextStep = (prevStep - 1).coerceAtLeast(0)
                val baseDays = LADDER_DAYS[nextStep]
                nextIntervalDays = if (wasRetired && baseDays == 0) 1 else baseDays
                flagBlindSpot = blindSpotMiss
            }
            acc >= PROMOTE_ACCURACY -> {
                nextStep = (prevStep + 1).coerceAtMost(LADDER_DAYS.lastIndex)
                nextIntervalDays = LADDER_DAYS[nextStep]
                flagBlindSpot = false
            }
            else -> {
                nextStep = prevStep
                nextIntervalDays = current?.intervalDays ?: LADDER_DAYS[prevStep]
                flagBlindSpot = current?.hadBlindSpotMiss ?: false
            }
        }

        val nextReviewMs = nowMs + nextIntervalDays.toLong() * MILLIS_PER_DAY
        return MasteryState(
            moduleId = moduleId.trim(),
            conceptTag = conceptTag.trim(),
            stepIndex = nextStep,
            intervalDays = nextIntervalDays,
            nextReviewAtMs = nextReviewMs,
            lastUpdatedMs = nowMs,
            hadBlindSpotMiss = flagBlindSpot
        )
    }

    fun applyRecord(
        states: Map<String, MasteryState>,
        record: CalibrationRecord
    ): Map<String, MasteryState> {
        val key = keyFor(record.moduleId, record.conceptTag)
        val isBlindSpot = !record.correct && record.clampedConfidence >= CalibrationEngine.BLIND_SPOT_THRESHOLD
        val updated = update(
            current = states[key],
            moduleId = record.moduleId,
            conceptTag = record.conceptTag,
            accuracyRatio = if (record.correct) 1.0 else 0.0,
            blindSpotMiss = isBlindSpot,
            nowMs = record.timestampMs
        )
        return states + (key to updated)
    }

    fun retiredCount(states: Map<String, MasteryState>, nowMs: Long): Int =
        states.values.count { it.isRetired(nowMs) }

    fun dueQueue(states: Map<String, MasteryState>, nowMs: Long): List<MasteryState> =
        states.values
            .filter { it.isDue(nowMs) || it.hadBlindSpotMiss }
            .sortedWith(
                compareByDescending<MasteryState> { it.hadBlindSpotMiss }
                    .thenBy { it.nextReviewAtMs }
                    .thenBy { it.intervalDays }
            )
}

package com.example.core.engine

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.roundToInt

/**
 * Local time-of-day cognitive buckets.
 * Pure Kotlin JVM — zero android.* dependencies.
 */
enum class TimeBucket(
    val startHour: Int,
    val endHour: Int,
    val labelEs: String,
    val labelEn: String,
    val rangeLabel: String
) {
    MORNING(6, 11, "Mañana", "Morning", "06–12"),
    AFTERNOON(12, 17, "Tarde", "Afternoon", "12–18"),
    EVENING(18, 23, "Noche", "Evening", "18–24"),
    NIGHT(0, 5, "Madrugada", "Night", "00–06");

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn

    companion object {
        fun fromHour(hourOfDay: Int): TimeBucket {
            val h = ((hourOfDay % 24) + 24) % 24
            return when (h) {
                in 6..11 -> MORNING
                in 12..17 -> AFTERNOON
                in 18..23 -> EVENING
                else -> NIGHT
            }
        }
    }
}

data class ChronotypeBucketStats(
    val bucket: TimeBucket,
    val meanAccuracyPercent: Double?,
    val meanReactionMs: Int?,
    val sampleCount: Int
)

sealed interface BestWindowResult {
    data object InsufficientData : BestWindowResult

    data class OptimalWindow(
        val bucket: TimeBucket,
        val stats: ChronotypeBucketStats,
        val runnerUpGapPercent: Double?
    ) : BestWindowResult
}

data class ChronotypeReport(
    val buckets: List<ChronotypeBucketStats>,
    val bestWindow: BestWindowResult,
    val totalSessions: Int
) {
    fun statsFor(bucket: TimeBucket): ChronotypeBucketStats =
        buckets.firstOrNull { it.bucket == bucket }
            ?: ChronotypeBucketStats(bucket, null, null, 0)
}

/**
 * Pure JVM chronotype analyzer bucketing completed sessions by local hour.
 * Reports an optimal window ONLY when at least one bucket has n >= MIN_BUCKET_SAMPLES (3).
 * Never implies causation — strictly descriptive telemetry.
 */
object ChronotypeAnalyzer {

    const val MIN_BUCKET_SAMPLES: Int = 3

    fun localHourOf(
        timestampMs: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Int {
        val cal = Calendar.getInstance(timeZone)
        cal.timeInMillis = timestampMs
        return cal.get(Calendar.HOUR_OF_DAY)
    }

    fun bucketForTimestamp(
        timestampMs: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): TimeBucket = TimeBucket.fromHour(localHourOf(timestampMs, timeZone))

    fun analyze(
        sessions: List<SessionResult>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): ChronotypeReport {
        val grouped = sessions.groupBy { bucketForTimestamp(it.timestampMs, timeZone) }

        val bucketStats = TimeBucket.entries.map { bucket ->
            val items = grouped[bucket].orEmpty()
            if (items.isEmpty()) {
                ChronotypeBucketStats(
                    bucket = bucket,
                    meanAccuracyPercent = null,
                    meanReactionMs = null,
                    sampleCount = 0
                )
            } else {
                val meanAcc = items.map { it.accuracyPercent.coerceIn(0.0, 100.0) }.average()
                val validRts = items.mapNotNull { it.meanReactionMs }
                val meanRt = if (validRts.isNotEmpty()) validRts.average().roundToInt() else null
                ChronotypeBucketStats(
                    bucket = bucket,
                    meanAccuracyPercent = meanAcc,
                    meanReactionMs = meanRt,
                    sampleCount = items.size
                )
            }
        }

        val eligible = bucketStats
            .filter { it.sampleCount >= MIN_BUCKET_SAMPLES && it.meanAccuracyPercent != null }
            .sortedWith(
                compareByDescending<ChronotypeBucketStats> { it.meanAccuracyPercent ?: -1.0 }
                    .thenBy { it.meanReactionMs ?: Int.MAX_VALUE }
                    .thenByDescending { it.sampleCount }
            )

        val bestWindow: BestWindowResult = if (eligible.isEmpty()) {
            BestWindowResult.InsufficientData
        } else {
            val top = eligible.first()
            val gap = if (eligible.size >= 2) {
                (top.meanAccuracyPercent ?: 0.0) - (eligible[1].meanAccuracyPercent ?: 0.0)
            } else {
                null
            }
            BestWindowResult.OptimalWindow(
                bucket = top.bucket,
                stats = top,
                runnerUpGapPercent = gap
            )
        }

        return ChronotypeReport(
            buckets = bucketStats,
            bestWindow = bestWindow,
            totalSessions = sessions.size
        )
    }
}

package com.example.core.engine

import kotlin.math.exp
import kotlin.math.ln

/**
 * Pure JVM metacognitive calibration engine (zero android.* imports).
 * Designed around generic string moduleId/conceptTag keys so current STEM/cognitive
 * modules and future labs (BAYES-LAB, GAME-THEORY) plug in with zero refactor.
 */
data class CalibrationRecord(
    val id: String,
    val moduleId: String,
    val conceptTag: String,
    val confidence: Double,
    val correct: Boolean,
    val timestampMs: Long,
    val context: SessionContext? = null,
    val replaySeed: Long? = null,
    val postMortem: String = ""
) {
    val clampedConfidence: Double get() = confidence.coerceIn(0.50, 1.00)
    val outcome: Double get() = if (correct) 1.0 else 0.0
    val brierPenalty: Double
        get() {
            val d = clampedConfidence - outcome
            return d * d
        }
}

data class ReliabilityBin(
    val binLabel: String,
    val meanConf: Double,
    val accuracy: Double,
    val count: Int,
    val isSparse: Boolean
)

data class BlindSpot(
    val moduleId: String,
    val conceptTag: String,
    val count: Int,
    val maxBrierPenalty: Double,
    val meanConfidence: Double,
    val latestTimestampMs: Long
) {
    val key: String get() = "$moduleId::$conceptTag"
}

data class CalibrationSummary(
    val sampleCount: Int,
    val brierScore: Double?,
    val bias: Double?,
    val bins: List<ReliabilityBin>,
    val blindSpots: List<BlindSpot>,
    val weightedBrierScore: Double? = null
) {
    val hasEnoughSamples: Boolean get() = sampleCount >= 3
}

object CalibrationEngine {

    const val MAX_RECORDS: Int = 200
    const val MIN_CONFIDENCE: Double = 0.50
    const val MAX_CONFIDENCE: Double = 1.00
    const val BLIND_SPOT_THRESHOLD: Double = 0.80
    const val SPARSE_BIN_THRESHOLD: Int = 3
    const val CHANCE_BASELINE_BRIER: Double = 0.25
    const val DEFAULT_HALF_LIFE_DAYS: Double = 30.0
    const val MILLIS_PER_DAY: Double = 86_400_000.0

    val CONFIDENCE_STEPS: List<Double> = listOf(0.50, 0.60, 0.70, 0.80, 0.90, 1.00)

    private val BIN_LABELS: List<String> = listOf(
        "50–59%",
        "60–69%",
        "70–79%",
        "80–89%",
        "90–100%"
    )

    fun appendRecord(
        existing: List<CalibrationRecord>,
        record: CalibrationRecord,
        maxSize: Int = MAX_RECORDS
    ): List<CalibrationRecord> {
        val safe = record.copy(
            moduleId = record.moduleId.trim().ifEmpty { "unknown" },
            conceptTag = record.conceptTag.trim().ifEmpty { "general" },
            confidence = record.confidence.coerceIn(MIN_CONFIDENCE, MAX_CONFIDENCE)
        )
        val updated = existing + safe
        return if (updated.size > maxSize) updated.takeLast(maxSize) else updated
    }

    fun brierScore(records: List<CalibrationRecord>): Double? {
        if (records.isEmpty()) return null
        return records.map { it.brierPenalty }.average()
    }

    /**
     * Exponentially time-decayed Brier score (half-life default 30 days).
     * Weight w_i = exp(-ln(2)/halfLifeDays * deltaDays_i), deltaDays_i >= 0.
     */
    fun weightedBrierScore(
        records: List<CalibrationRecord>,
        nowMs: Long,
        halfLifeDays: Double = DEFAULT_HALF_LIFE_DAYS
    ): Double? {
        if (records.isEmpty()) return null
        if (!halfLifeDays.isFinite() || halfLifeDays <= 0.0) return brierScore(records)
        val lambda = ln(2.0) / halfLifeDays
        var weightedSum = 0.0
        var totalWeight = 0.0
        for (rec in records) {
            val deltaDays = ((nowMs - rec.timestampMs).coerceAtLeast(0L)).toDouble() / MILLIS_PER_DAY
            val weight = exp(-lambda * deltaDays)
            weightedSum += weight * rec.brierPenalty
            totalWeight += weight
        }
        return if (totalWeight > 0.0 && weightedSum.isFinite()) weightedSum / totalWeight else brierScore(records)
    }

    /**
     * Positive bias = overconfident (mean confidence > mean accuracy).
     * Negative bias = underconfident (mean confidence < mean accuracy).
     */
    fun calibrationBias(records: List<CalibrationRecord>): Double? {
        if (records.isEmpty()) return null
        val meanP = records.map { it.clampedConfidence }.average()
        val meanO = records.map { it.outcome }.average()
        return meanP - meanO
    }

    fun binIndexFor(confidence: Double): Int {
        val c = confidence.coerceIn(MIN_CONFIDENCE, MAX_CONFIDENCE)
        return when {
            c < 0.60 -> 0
            c < 0.70 -> 1
            c < 0.80 -> 2
            c < 0.90 -> 3
            else -> 4
        }
    }

    fun buildReliabilityCurve(records: List<CalibrationRecord>): List<ReliabilityBin> {
        val buckets = Array(5) { mutableListOf<CalibrationRecord>() }
        for (rec in records) {
            buckets[binIndexFor(rec.clampedConfidence)].add(rec)
        }
        return BIN_LABELS.mapIndexed { idx, label ->
            val items = buckets[idx]
            if (items.isEmpty()) {
                ReliabilityBin(
                    binLabel = label,
                    meanConf = 0.0,
                    accuracy = 0.0,
                    count = 0,
                    isSparse = true
                )
            } else {
                ReliabilityBin(
                    binLabel = label,
                    meanConf = items.map { it.clampedConfidence }.average(),
                    accuracy = items.map { it.outcome }.average(),
                    count = items.size,
                    isSparse = items.size < SPARSE_BIN_THRESHOLD
                )
            }
        }
    }

    /**
     * Extracts high-confidence errors (confidence >= 0.80 && !correct), grouped by (moduleId, conceptTag)
     * and ranked by highest Brier penalty + recency.
     */
    fun extractBlindSpots(records: List<CalibrationRecord>): List<BlindSpot> {
        val misses = records.filter { !it.correct && it.clampedConfidence >= BLIND_SPOT_THRESHOLD }
        if (misses.isEmpty()) return emptyList()
        return misses
            .groupBy { it.moduleId to it.conceptTag }
            .map { (keyPair, items) ->
                BlindSpot(
                    moduleId = keyPair.first,
                    conceptTag = keyPair.second,
                    count = items.size,
                    maxBrierPenalty = items.maxOf { it.brierPenalty },
                    meanConfidence = items.map { it.clampedConfidence }.average(),
                    latestTimestampMs = items.maxOf { it.timestampMs }
                )
            }
            .sortedWith(
                compareByDescending<BlindSpot> { it.maxBrierPenalty }
                    .thenByDescending { it.latestTimestampMs }
                    .thenByDescending { it.count }
            )
    }

    fun summarize(
        records: List<CalibrationRecord>,
        nowMs: Long? = null,
        halfLifeDays: Double = DEFAULT_HALF_LIFE_DAYS
    ): CalibrationSummary = CalibrationSummary(
        sampleCount = records.size,
        brierScore = brierScore(records),
        bias = calibrationBias(records),
        bins = buildReliabilityCurve(records),
        blindSpots = extractBlindSpots(records),
        weightedBrierScore = if (nowMs != null) weightedBrierScore(records, nowMs, halfLifeDays) else null
    )
}

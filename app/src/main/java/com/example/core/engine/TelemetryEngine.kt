package com.example.core.engine

import kotlin.math.roundToInt

/**
 * 7-day Accuracy vs. RT telemetry and cognitive fatigue detector (pure JVM).
 */
data class DailyTelemetryPoint(
    val epochDay: Long,
    val avgAccuracyPercent: Double,
    val avgReactionMs: Int?,
    val sessionCount: Int
)

enum class FatigueReason { NONE, SESSION_CHAIN, RT_ACC_DROP }

data class FatigueStatus(
    val shouldRest: Boolean,
    val reason: FatigueReason,
    val recentSessionCount: Int,
    val rtSpikePercent: Double,
    val accuracyDropPercent: Double
)

object TelemetryEngine {

    const val RECENT_WINDOW_MS: Long = 30L * 60L * 1000L // 30 minutes
    const val MILLIS_PER_DAY: Long = 86_400_000L

    fun buildSevenDaySeries(
        sessions: List<SessionResult>,
        nowMs: Long
    ): List<DailyTelemetryPoint> {
        val today = nowMs / MILLIS_PER_DAY
        val result = ArrayList<DailyTelemetryPoint>(7)
        for (offset in 6 downTo 0) {
            val day = today - offset
            val daySessions = sessions.filter { (it.timestampMs / MILLIS_PER_DAY) == day }
            val avgAcc = if (daySessions.isNotEmpty()) {
                daySessions.map { it.accuracyPercent }.average()
            } else 0.0
            val rts = daySessions.mapNotNull { it.meanReactionMs }
            val avgRt = if (rts.isNotEmpty()) rts.average().roundToInt() else null
            result.add(
                DailyTelemetryPoint(
                    epochDay = day,
                    avgAccuracyPercent = avgAcc,
                    avgReactionMs = avgRt,
                    sessionCount = daySessions.size
                )
            )
        }
        return result
    }

    /**
     * Triggers a gentle rest recommendation when:
     * - User chained >= 4 sessions within the last 30 minutes, OR
     * - Latest RT spiked > 25% above baseline AND accuracy dropped > 15% vs baseline.
     */
    fun evaluateFatigue(
        sessions: List<SessionResult>,
        nowMs: Long
    ): FatigueStatus {
        val sorted = sessions.sortedBy { it.timestampMs }
        val recentCount = sorted.count { (nowMs - it.timestampMs) in 0..RECENT_WINDOW_MS }
        if (recentCount >= 4) {
            return FatigueStatus(
                shouldRest = true,
                reason = FatigueReason.SESSION_CHAIN,
                recentSessionCount = recentCount,
                rtSpikePercent = 0.0,
                accuracyDropPercent = 0.0
            )
        }

        if (sorted.size >= 3) {
            val latest = sorted.last()
            val baseline = sorted.dropLast(1).takeLast(6)
            val baseAcc = baseline.map { it.accuracyPercent }.average()
            val baseRts = baseline.mapNotNull { it.meanReactionMs }
            val latestRt = latest.meanReactionMs

            val accDrop = baseAcc - latest.accuracyPercent
            val rtSpike = if (latestRt != null && baseRts.isNotEmpty()) {
                val baseRtMean = baseRts.average()
                if (baseRtMean > 0.0) ((latestRt - baseRtMean) / baseRtMean) * 100.0 else 0.0
            } else 0.0

            if (rtSpike > 25.0 && accDrop > 15.0) {
                return FatigueStatus(
                    shouldRest = true,
                    reason = FatigueReason.RT_ACC_DROP,
                    recentSessionCount = recentCount,
                    rtSpikePercent = rtSpike,
                    accuracyDropPercent = accDrop
                )
            }
        }

        return FatigueStatus(
            shouldRest = false,
            reason = FatigueReason.NONE,
            recentSessionCount = recentCount,
            rtSpikePercent = 0.0,
            accuracyDropPercent = 0.0
        )
    }
}

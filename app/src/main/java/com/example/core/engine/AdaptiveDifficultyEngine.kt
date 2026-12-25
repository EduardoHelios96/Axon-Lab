package com.example.core.engine

/**
 * Pure Kotlin JVM adaptive staircase rules for all 6 cognitive protocols.
 */
object AdaptiveDifficultyEngine {

    const val DUAL_NBACK_MIN_N = 1
    const val DUAL_NBACK_MAX_N = 6
    const val SPEED_SCAN_MIN_EXPOSURE_MS = 65
    const val SPEED_SCAN_MAX_EXPOSURE_MS = 700
    const val CORSI_MIN_SPAN = 2
    const val CORSI_MAX_SPAN = 9

    fun adaptDualNBack(
        current: ModuleDifficultyState,
        combinedAccuracyPercent: Double
    ): ModuleDifficultyState {
        val acc = CognitiveScoringEngine.clampScore(combinedAccuracyPercent)
        val newN = when {
            acc >= 80.0 -> (current.nBack + 1).coerceAtMost(DUAL_NBACK_MAX_N)
            acc < 50.0 -> (current.nBack - 1).coerceAtLeast(DUAL_NBACK_MIN_N)
            else -> current.nBack.coerceIn(DUAL_NBACK_MIN_N, DUAL_NBACK_MAX_N)
        }
        val newInterval = when {
            acc >= 85.0 && newN == current.nBack -> (current.stimIntervalMs - 100).coerceAtLeast(1800)
            acc < 45.0 -> (current.stimIntervalMs + 100).coerceAtMost(3000)
            else -> current.stimIntervalMs.coerceIn(1800, 3000)
        }
        return current.copy(
            nBack = newN,
            level = newN,
            stimIntervalMs = newInterval
        )
    }

    fun adaptSpeedScan(
        current: ModuleDifficultyState,
        accuracyPercent: Double
    ): ModuleDifficultyState {
        val acc = CognitiveScoringEngine.clampScore(accuracyPercent)
        val newExposure = when {
            acc >= 80.0 -> (current.exposureMs - 35).coerceAtLeast(SPEED_SCAN_MIN_EXPOSURE_MS)
            acc < 55.0 -> (current.exposureMs + 45).coerceAtMost(SPEED_SCAN_MAX_EXPOSURE_MS)
            else -> current.exposureMs.coerceIn(SPEED_SCAN_MIN_EXPOSURE_MS, SPEED_SCAN_MAX_EXPOSURE_MS)
        }
        val newLevel = (((SPEED_SCAN_MAX_EXPOSURE_MS - newExposure).toDouble() /
            (SPEED_SCAN_MAX_EXPOSURE_MS - SPEED_SCAN_MIN_EXPOSURE_MS)) * 7.0 + 1.0)
            .toInt()
            .coerceIn(1, 8)
        return current.copy(
            exposureMs = newExposure,
            level = newLevel
        )
    }

    /**
     * Corsi-Span 2-up / 2-down adaptive rule:
     * 2 consecutive correct sequences -> span + 1 (max 9)
     * 2 consecutive misses -> span - 1 (min 2)
     */
    fun stepCorsiSpan(
        currentSpan: Int,
        consecutiveHits: Int,
        consecutiveMisses: Int
    ): Triple<Int, Int, Int> {
        val safeSpan = currentSpan.coerceIn(CORSI_MIN_SPAN, CORSI_MAX_SPAN)
        return when {
            consecutiveHits >= 2 -> Triple((safeSpan + 1).coerceAtMost(CORSI_MAX_SPAN), 0, 0)
            consecutiveMisses >= 2 -> Triple((safeSpan - 1).coerceAtLeast(CORSI_MIN_SPAN), 0, 0)
            else -> Triple(safeSpan, consecutiveHits, consecutiveMisses)
        }
    }

    fun adaptStandardLevel(
        current: ModuleDifficultyState,
        accuracyPercent: Double,
        minLevel: Int = 1,
        maxLevel: Int = 8,
        meanReactionMs: Int? = null,
        fastThresholdMs: Int? = null
    ): ModuleDifficultyState {
        val acc = CognitiveScoringEngine.clampScore(accuracyPercent)
        val fastEnough = meanReactionMs == null || fastThresholdMs == null || meanReactionMs <= fastThresholdMs
        val nextLevel = when {
            acc >= 82.0 && fastEnough -> (current.level + 1).coerceAtMost(maxLevel)
            acc < 55.0 -> (current.level - 1).coerceAtLeast(minLevel)
            else -> current.level.coerceIn(minLevel, maxLevel)
        }
        return current.copy(level = nextLevel)
    }
}

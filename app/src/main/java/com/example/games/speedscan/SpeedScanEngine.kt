package com.example.games.speedscan

import com.example.core.engine.AdaptiveDifficultyEngine
import com.example.core.engine.CognitiveDomain
import com.example.core.engine.CognitiveScoringEngine
import com.example.core.engine.LabRegistry
import com.example.core.engine.ModuleDifficultyState
import com.example.core.engine.SessionResult
import kotlin.random.Random

enum class CenterTarget(val labelEs: String, val labelEn: String) {
    CAR("ROMBO", "DIAMOND"),
    TRUCK("ANILLO", "RING");

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
}

object SpeedScanEngine {

    const val SECTOR_COUNT = 8

    data class Trial(
        val centerTarget: CenterTarget,
        val peripheralSector: Int, // 0..7 clockwise from top
        val exposureMs: Int
    )

    fun nextTrial(
        exposureMs: Int,
        random: Random = Random.Default
    ): Trial {
        return Trial(
            centerTarget = if (random.nextBoolean()) CenterTarget.CAR else CenterTarget.TRUCK,
            peripheralSector = random.nextInt(SECTOR_COUNT),
            exposureMs = exposureMs.coerceIn(
                AdaptiveDifficultyEngine.SPEED_SCAN_MIN_EXPOSURE_MS,
                AdaptiveDifficultyEngine.SPEED_SCAN_MAX_EXPOSURE_MS
            )
        )
    }

    fun buildSessionResult(
        difficulty: ModuleDifficultyState,
        durationSec: Int,
        totalTrials: Int,
        correctTrials: Int,
        endExposureMs: Int,
        timestampMs: Long = System.currentTimeMillis()
    ): SessionResult {
        val acc = if (totalTrials <= 0) 0.0 else (correctTrials.toDouble() / totalTrials) * 100.0
        val currentState = difficulty.copy(exposureMs = endExposureMs)
        val adapted = AdaptiveDifficultyEngine.adaptSpeedScan(currentState, acc)
        val speedRatio = ((AdaptiveDifficultyEngine.SPEED_SCAN_MAX_EXPOSURE_MS - endExposureMs).toDouble() /
            (AdaptiveDifficultyEngine.SPEED_SCAN_MAX_EXPOSURE_MS - AdaptiveDifficultyEngine.SPEED_SCAN_MIN_EXPOSURE_MS))
            .coerceIn(0.0, 1.0)
        val rawScore = CognitiveScoringEngine.normalizeSessionScore(
            accuracyPercent = acc,
            level = adapted.level,
            maxLevel = 8,
            speedBonusRatio = speedRatio
        )
        return SessionResult(
            moduleId = LabRegistry.ID_SPEED_SCAN,
            domain = CognitiveDomain.PROCESSING_SPEED,
            timestampMs = timestampMs,
            durationSec = durationSec,
            rawScorePercent = rawScore,
            accuracyPercent = acc,
            meanReactionMs = endExposureMs,
            interferenceMs = null,
            startLevel = difficulty.level,
            endLevel = adapted.level,
            trialsCompleted = totalTrials,
            correctTrials = correctTrials
        )
    }
}

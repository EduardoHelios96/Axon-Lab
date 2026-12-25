package com.example.games.corsi

import com.example.core.engine.AdaptiveDifficultyEngine
import com.example.core.engine.CognitiveDomain
import com.example.core.engine.CognitiveScoringEngine
import com.example.core.engine.LabRegistry
import com.example.core.engine.ModuleDifficultyState
import com.example.core.engine.SessionResult
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Normalized coordinates for 9 spatially scattered Corsi blocks (irregular non-grid layout).
 */
data class CorsiBlockPos(val id: Int, val normX: Float, val normY: Float)

object CorsiSpanEngine {

    val BLOCK_LAYOUT: List<CorsiBlockPos> = listOf(
        CorsiBlockPos(0, 0.17f, 0.16f),
        CorsiBlockPos(1, 0.54f, 0.11f),
        CorsiBlockPos(2, 0.82f, 0.22f),
        CorsiBlockPos(3, 0.27f, 0.41f),
        CorsiBlockPos(4, 0.63f, 0.43f),
        CorsiBlockPos(5, 0.13f, 0.66f),
        CorsiBlockPos(6, 0.47f, 0.68f),
        CorsiBlockPos(7, 0.84f, 0.61f),
        CorsiBlockPos(8, 0.69f, 0.87f)
    )

    fun generateSequence(span: Int, random: Random = Random.Default): List<Int> {
        val length = span.coerceIn(
            AdaptiveDifficultyEngine.CORSI_MIN_SPAN,
            AdaptiveDifficultyEngine.CORSI_MAX_SPAN
        )
        return (0 until BLOCK_LAYOUT.size).shuffled(random).take(length)
    }

    fun expectedOrder(sequence: List<Int>, backward: Boolean): List<Int> =
        if (backward) sequence.reversed() else sequence

    fun buildSessionResult(
        difficulty: ModuleDifficultyState,
        durationSec: Int,
        totalSequences: Int,
        correctSequences: Int,
        endSpan: Int,
        responseTimesMs: List<Int>,
        backward: Boolean,
        timestampMs: Long = System.currentTimeMillis()
    ): SessionResult {
        val acc = if (totalSequences <= 0) 0.0 else (correctSequences.toDouble() / totalSequences) * 100.0
        val meanRt = if (responseTimesMs.isNotEmpty()) responseTimesMs.average().roundToInt() else null
        val spanBonus = ((endSpan - 2).toDouble() / 7.0).coerceIn(0.0, 1.0)
        val rawScore = CognitiveScoringEngine.normalizeSessionScore(
            accuracyPercent = acc,
            level = (endSpan - 1).coerceIn(1, 8),
            maxLevel = 8,
            speedBonusRatio = if (backward) (spanBonus + 0.15).coerceAtMost(1.0) else spanBonus * 0.65
        )
        return SessionResult(
            moduleId = LabRegistry.ID_CORSI_SPAN,
            domain = CognitiveDomain.VISUOSPATIAL_MEMORY,
            timestampMs = timestampMs,
            durationSec = durationSec,
            rawScorePercent = rawScore,
            accuracyPercent = acc,
            meanReactionMs = meanRt,
            interferenceMs = null,
            startLevel = difficulty.corsiSpan.coerceIn(2, 9),
            endLevel = endSpan.coerceIn(2, 9),
            trialsCompleted = totalSequences,
            correctTrials = correctSequences
        )
    }
}

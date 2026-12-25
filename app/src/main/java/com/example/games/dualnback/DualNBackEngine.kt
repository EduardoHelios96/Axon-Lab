package com.example.games.dualnback

import com.example.core.engine.AdaptiveDifficultyEngine
import com.example.core.engine.CognitiveDomain
import com.example.core.engine.CognitiveScoringEngine
import com.example.core.engine.LabRegistry
import com.example.core.engine.ModuleDifficultyState
import com.example.core.engine.SessionResult
import kotlin.random.Random

enum class NBackMode(val labelEs: String, val labelEn: String) {
    SPATIAL("Espacial", "Spatial"),
    AUDIO("Audio", "Audio"),
    DUAL("Dual", "Dual");

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
}

/**
 * Pure Kotlin JVM engine for Dual N-Back.
 */
object DualNBackEngine {

    val LETTERS: List<Char> = listOf('C', 'H', 'K', 'L', 'Q', 'R', 'S', 'T')

    data class Trial(
        val index: Int,
        val positionIndex: Int, // 0..8 on 3x3 grid
        val letterIndex: Int    // 0..7 mapped to LETTERS & audio cues
    ) {
        val letter: Char get() = LETTERS[letterIndex.coerceIn(0, LETTERS.lastIndex)]
    }

    data class Evaluation(
        val posHit: Boolean,
        val posFalseAlarm: Boolean,
        val posMiss: Boolean,
        val audioHit: Boolean,
        val audioFalseAlarm: Boolean,
        val audioMiss: Boolean
    ) {
        val posCorrect: Boolean get() = !posFalseAlarm && !posMiss
        val audioCorrect: Boolean get() = !audioFalseAlarm && !audioMiss
    }

    fun generateSequence(
        totalTrials: Int,
        nBack: Int,
        matchProbability: Double = 0.30,
        random: Random = Random.Default
    ): List<Trial> {
        val n = nBack.coerceIn(
            AdaptiveDifficultyEngine.DUAL_NBACK_MIN_N,
            AdaptiveDifficultyEngine.DUAL_NBACK_MAX_N
        )
        val count = totalTrials.coerceAtLeast(n + 4)
        val list = ArrayList<Trial>(count)
        for (i in 0 until count) {
            val prev = if (i >= n) list[i - n] else null
            val pos = if (prev != null && random.nextDouble() < matchProbability) {
                prev.positionIndex
            } else {
                var candidate = random.nextInt(9)
                if (prev != null && candidate == prev.positionIndex) {
                    candidate = (candidate + random.nextInt(1, 9)) % 9
                }
                candidate
            }

            val letterIdx = if (prev != null && random.nextDouble() < matchProbability) {
                prev.letterIndex
            } else {
                var candidate = random.nextInt(LETTERS.size)
                if (prev != null && candidate == prev.letterIndex) {
                    candidate = (candidate + random.nextInt(1, LETTERS.size)) % LETTERS.size
                }
                candidate
            }

            list.add(Trial(index = i, positionIndex = pos, letterIndex = letterIdx))
        }
        return list
    }

    fun evaluateTrial(
        sequence: List<Trial>,
        trialIndex: Int,
        nBack: Int,
        pressedPosition: Boolean,
        pressedAudio: Boolean
    ): Evaluation? {
        if (trialIndex < nBack || trialIndex !in sequence.indices) return null
        val current = sequence[trialIndex]
        val reference = sequence[trialIndex - nBack]
        val isPosMatch = current.positionIndex == reference.positionIndex
        val isAudioMatch = current.letterIndex == reference.letterIndex

        return Evaluation(
            posHit = isPosMatch && pressedPosition,
            posFalseAlarm = !isPosMatch && pressedPosition,
            posMiss = isPosMatch && !pressedPosition,
            audioHit = isAudioMatch && pressedAudio,
            audioFalseAlarm = !isAudioMatch && pressedAudio,
            audioMiss = isAudioMatch && !pressedAudio
        )
    }

    /**
     * Psychometric accuracy across eligible dual channels (hits + correct rejections penalized for misses & false alarms).
     */
    fun computeCombinedAccuracy(
        posHits: Int,
        posFalseAlarms: Int,
        posMisses: Int,
        audioHits: Int,
        audioFalseAlarms: Int,
        audioMisses: Int,
        mode: NBackMode = NBackMode.DUAL
    ): Double {
        val posOpportunities = (posHits + posMisses + posFalseAlarms).coerceAtLeast(0)
        val audioOpportunities = (audioHits + audioMisses + audioFalseAlarms).coerceAtLeast(0)
        val posAcc = if (posOpportunities == 0) 100.0 else (posHits.toDouble() / posOpportunities) * 100.0
        val audioAcc = if (audioOpportunities == 0) 100.0 else (audioHits.toDouble() / audioOpportunities) * 100.0
        val combined = when (mode) {
            NBackMode.SPATIAL -> posAcc
            NBackMode.AUDIO -> audioAcc
            NBackMode.DUAL -> (posAcc + audioAcc) / 2.0
        }
        return CognitiveScoringEngine.clampScore(combined)
    }

    fun buildSessionResult(
        difficulty: ModuleDifficultyState,
        durationSec: Int,
        posHits: Int,
        posFalseAlarms: Int,
        posMisses: Int,
        audioHits: Int,
        audioFalseAlarms: Int,
        audioMisses: Int,
        eligibleTrials: Int,
        mode: NBackMode = NBackMode.DUAL,
        timestampMs: Long = System.currentTimeMillis()
    ): SessionResult {
        val combinedAcc = computeCombinedAccuracy(
            posHits, posFalseAlarms, posMisses,
            audioHits, audioFalseAlarms, audioMisses,
            mode = mode
        )
        val next = AdaptiveDifficultyEngine.adaptDualNBack(difficulty, combinedAcc)
        val modePenalty = if (mode == NBackMode.DUAL) 0.0 else -0.10
        val rawScore = CognitiveScoringEngine.normalizeSessionScore(
            accuracyPercent = combinedAcc,
            level = difficulty.nBack,
            maxLevel = AdaptiveDifficultyEngine.DUAL_NBACK_MAX_N,
            speedBonusRatio = (((3000 - difficulty.stimIntervalMs).toDouble() / 1200.0) + modePenalty).coerceIn(0.0, 1.0)
        )
        val totalHits = when (mode) {
            NBackMode.SPATIAL -> posHits
            NBackMode.AUDIO -> audioHits
            NBackMode.DUAL -> posHits + audioHits
        }
        return SessionResult(
            moduleId = LabRegistry.ID_DUAL_N_BACK,
            domain = CognitiveDomain.WORKING_MEMORY,
            timestampMs = timestampMs,
            durationSec = durationSec,
            rawScorePercent = rawScore,
            accuracyPercent = combinedAcc,
            meanReactionMs = null,
            interferenceMs = null,
            startLevel = difficulty.nBack,
            endLevel = next.nBack,
            trialsCompleted = eligibleTrials,
            correctTrials = totalHits
        )
    }
}

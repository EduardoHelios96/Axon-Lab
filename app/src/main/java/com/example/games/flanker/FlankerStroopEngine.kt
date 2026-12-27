package com.example.games.flanker

import com.example.core.engine.AdaptiveDifficultyEngine
import com.example.core.engine.CognitiveDomain
import com.example.core.engine.CognitiveScoringEngine
import com.example.core.engine.EzDiffusionEngine
import com.example.core.engine.LabRegistry
import com.example.core.engine.ModuleDifficultyState
import com.example.core.engine.SessionResult
import kotlin.math.roundToInt
import kotlin.random.Random

enum class FlankerMode { FLANKER, STROOP, MIXED }

enum class ArrowDirection { LEFT, RIGHT }

enum class StroopColor(val colorHex: Long, val labelEs: String, val labelEn: String) {
    CYAN(0xFF38BDF8, "AZUL", "BLUE"),
    EMERALD(0xFF34D399, "VERDE", "GREEN"),
    AMBER(0xFFFBBF24, "ÁMBAR", "AMBER"),
    CORAL(0xFFFB7185, "CORAL", "CORAL");

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
}

sealed interface ConflictTrial {
    val isCongruent: Boolean

    data class Flanker(
        val arrows: List<ArrowDirection>, // 5 arrows, center index = 2
        val targetDirection: ArrowDirection,
        override val isCongruent: Boolean
    ) : ConflictTrial {
        val displayString: String
            get() = arrows.joinToString("  ") { if (it == ArrowDirection.LEFT) "←" else "→" }
    }

    data class Stroop(
        val wordColor: StroopColor,
        val inkColor: StroopColor,
        override val isCongruent: Boolean
    ) : ConflictTrial
}

object FlankerStroopEngine {

    fun nextTrial(
        mode: FlankerMode,
        level: Int,
        random: Random = Random.Default
    ): ConflictTrial {
        val incongruentChance = (0.45 + level * 0.05).coerceAtMost(0.75)
        val isIncongruent = random.nextDouble() < incongruentChance
        val useStroop = when (mode) {
            FlankerMode.FLANKER -> false
            FlankerMode.STROOP -> true
            FlankerMode.MIXED -> random.nextBoolean()
        }
        return if (useStroop) {
            val ink = StroopColor.entries[random.nextInt(StroopColor.entries.size)]
            val word = if (isIncongruent) {
                var w = StroopColor.entries[random.nextInt(StroopColor.entries.size)]
                if (w == ink) {
                    w = StroopColor.entries[(ink.ordinal + random.nextInt(1, StroopColor.entries.size)) % StroopColor.entries.size]
                }
                w
            } else {
                ink
            }
            ConflictTrial.Stroop(wordColor = word, inkColor = ink, isCongruent = !isIncongruent)
        } else {
            val target = if (random.nextBoolean()) ArrowDirection.LEFT else ArrowDirection.RIGHT
            val flank = if (isIncongruent) {
                if (target == ArrowDirection.LEFT) ArrowDirection.RIGHT else ArrowDirection.LEFT
            } else {
                target
            }
            ConflictTrial.Flanker(
                arrows = listOf(flank, flank, target, flank, flank),
                targetDirection = target,
                isCongruent = !isIncongruent
            )
        }
    }

    /**
     * Interference effect = Mean RT (incongruent) - Mean RT (congruent).
     * Positive ms indicates typical cognitive conflict slowing.
     */
    fun computeInterferenceMs(congruentRts: List<Int>, incongruentRts: List<Int>): Int? {
        if (congruentRts.isEmpty() || incongruentRts.isEmpty()) return null
        val meanCong = congruentRts.average()
        val meanIncong = incongruentRts.average()
        return (meanIncong - meanCong).roundToInt()
    }

    fun buildSessionResult(
        difficulty: ModuleDifficultyState,
        durationSec: Int,
        totalTrials: Int,
        correctTrials: Int,
        congruentRts: List<Int>,
        incongruentRts: List<Int>,
        timestampMs: Long = System.currentTimeMillis()
    ): SessionResult {
        val acc = if (totalTrials <= 0) 0.0 else (correctTrials.toDouble() / totalTrials) * 100.0
        val allRts = congruentRts + incongruentRts
        val meanRt = if (allRts.isNotEmpty()) allRts.average().roundToInt() else null
        val interference = computeInterferenceMs(congruentRts, incongruentRts)
        val speedRatio = if (meanRt != null) {
            ((1200 - meanRt).toDouble() / 800.0).coerceIn(0.0, 1.0)
        } else 0.0
        val rawScore = CognitiveScoringEngine.normalizeSessionScore(
            accuracyPercent = acc,
            level = difficulty.level,
            maxLevel = 8,
            speedBonusRatio = speedRatio
        )
        val next = AdaptiveDifficultyEngine.adaptStandardLevel(
            current = difficulty,
            accuracyPercent = acc,
            meanReactionMs = meanRt,
            fastThresholdMs = 950
        )
        return SessionResult(
            moduleId = LabRegistry.ID_FLANKER_STROOP,
            domain = CognitiveDomain.INHIBITORY_CONTROL,
            timestampMs = timestampMs,
            durationSec = durationSec,
            rawScorePercent = rawScore,
            accuracyPercent = acc,
            meanReactionMs = meanRt,
            interferenceMs = interference,
            startLevel = difficulty.level,
            endLevel = next.level,
            trialsCompleted = totalTrials,
            correctTrials = correctTrials,
            correctRtVarSec = EzDiffusionEngine.sampleVarianceSec(allRts)
        )
    }
}

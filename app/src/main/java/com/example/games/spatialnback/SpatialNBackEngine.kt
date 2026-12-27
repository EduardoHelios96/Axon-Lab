package com.example.games.spatialnback

import com.example.core.engine.AdaptiveDifficultyEngine
import com.example.core.engine.CognitiveDomain
import com.example.core.engine.CognitiveScoringEngine
import com.example.core.engine.LabRegistry
import com.example.core.engine.ModuleDifficultyState
import com.example.core.engine.SessionResult
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Pure Kotlin JVM engine for N-Back Espacial / Spatial N-Back (0 android.*, 0 org.json.*).
 * 100% visual, zero-audio executive spatial working memory protocol targeting WM (dlPFC).
 */
data class SpatialNBackMutatorConfig(
    val rotate90Deg: Boolean = false,
    val highLureDensity: Boolean = false
)

data class SpatialNBackTrial(
    val index: Int,
    val cellIndex: Int,
    val isWarmup: Boolean,
    val isTarget: Boolean,
    val isLure: Boolean
)

data class SpatialNBackSequence(
    val nBack: Int,
    val seed: Long,
    val trials: List<SpatialNBackTrial>,
    val mutator: SpatialNBackMutatorConfig = SpatialNBackMutatorConfig()
) {
    val scorableCount: Int get() = trials.count { !it.isWarmup }
    val targetCount: Int get() = trials.count { it.isTarget }
    val lureCount: Int get() = trials.count { it.isLure }
}

data class SpatialNBackScoreBreakdown(
    val scorableTrials: Int,
    val hits: Int,
    val misses: Int,
    val falseAlarms: Int,
    val correctRejections: Int,
    val accuracyPercent: Float,
    val meanHitRtMs: Int?
)

enum class SpatialTrialOutcome {
    HIT,
    MISS,
    FALSE_ALARM,
    CORRECT_REJECTION
}

object SpatialNBackEngine {

    const val GRID_SIZE = 3
    const val CELL_COUNT = 9
    const val MIN_N = 1
    const val MAX_N = 6
    const val TARGET_MATCH_RATE = 0.30
    const val BASE_LURE_RATE = 0.18
    const val HIGH_LURE_RATE = 0.28
    const val FALSE_ALARM_PENALTY_WEIGHT = 25f
    const val PASSIVE_ZERO_RESPONSE_PENALTY = 35f

    fun defaultTotalTrials(nBack: Int): Int {
        val n = nBack.coerceIn(MIN_N, MAX_N)
        return 15 + 3 * n
    }

    fun stimulusOnMsForLevel(nBack: Int): Long {
        val n = nBack.coerceIn(MIN_N, MAX_N)
        return (650L - (n - 1) * 20L).coerceAtLeast(520L)
    }

    fun isiMsForLevel(nBack: Int): Long {
        val n = nBack.coerceIn(MIN_N, MAX_N)
        return (1750L - (n - 1) * 60L).coerceAtLeast(1400L)
    }

    fun rotateCell90Clockwise(cellIndex: Int): Int {
        val clamped = cellIndex.coerceIn(0, CELL_COUNT - 1)
        val row = clamped / GRID_SIZE
        val col = clamped % GRID_SIZE
        val newRow = col
        val newCol = (GRID_SIZE - 1) - row
        return newRow * GRID_SIZE + newCol
    }

    /**
     * Generates a deterministic, seedable 3x3 spatial N-back sequence.
     * - First N trials are non-scorable warm-up.
     * - ~30% of scorable trials are exact N-back targets (pos[t] == pos[t - N]).
     * - For N >= 2, injects ~18% (or ~28% with highLureDensity) N±1 executive interference lures.
     */
    fun generateSequence(
        nBack: Int,
        seed: Long,
        totalTrials: Int = defaultTotalTrials(nBack),
        mutator: SpatialNBackMutatorConfig = SpatialNBackMutatorConfig()
    ): SpatialNBackSequence {
        val n = nBack.coerceIn(MIN_N, MAX_N)
        val total = totalTrials.coerceAtLeast(n + 5)
        val scorable = total - n
        val rng = Random(seed)

        val desiredTargets = (scorable * TARGET_MATCH_RATE).roundToInt().coerceIn(1, scorable - 1)
        val desiredLures = if (n >= 2) {
            val rate = if (mutator.highLureDensity) HIGH_LURE_RATE else BASE_LURE_RATE
            (scorable * rate).roundToInt().coerceIn(1, (scorable - desiredTargets).coerceAtLeast(1))
        } else 0

        val scorableIndices = (n until total).toList().shuffled(rng)
        val targetIndices = scorableIndices.take(desiredTargets).toHashSet()
        val lureIndices = if (n >= 2) {
            scorableIndices.drop(desiredTargets).take(desiredLures).toHashSet()
        } else emptySet()

        val positions = IntArray(total)
        val trials = ArrayList<SpatialNBackTrial>(total)

        for (t in 0 until total) {
            if (t < n) {
                val cell = if (t == 0) {
                    rng.nextInt(CELL_COUNT)
                } else {
                    // Slight preference against immediate back-to-back repeats during warm-up.
                    val candidate = rng.nextInt(CELL_COUNT)
                    if (candidate == positions[t - 1]) (candidate + 1 + rng.nextInt(CELL_COUNT - 1)) % CELL_COUNT else candidate
                }
                positions[t] = cell
                trials.add(
                    SpatialNBackTrial(
                        index = t,
                        cellIndex = cell,
                        isWarmup = true,
                        isTarget = false,
                        isLure = false
                    )
                )
            } else if (t in targetIndices) {
                val cell = positions[t - n]
                positions[t] = cell
                trials.add(
                    SpatialNBackTrial(
                        index = t,
                        cellIndex = cell,
                        isWarmup = false,
                        isTarget = true,
                        isLure = false
                    )
                )
            } else if (t in lureIndices) {
                val forbiddenTarget = positions[t - n]
                val lureCandidates = buildList {
                    if (t - n + 1 >= 0 && positions[t - n + 1] != forbiddenTarget) {
                        add(positions[t - n + 1])
                    }
                    if (t - n - 1 >= 0 && positions[t - n - 1] != forbiddenTarget) {
                        add(positions[t - n - 1])
                    }
                }.distinct()

                if (lureCandidates.isNotEmpty()) {
                    val cell = lureCandidates[rng.nextInt(lureCandidates.size)]
                    positions[t] = cell
                    trials.add(
                        SpatialNBackTrial(
                            index = t,
                            cellIndex = cell,
                            isWarmup = false,
                            isTarget = false,
                            isLure = true
                        )
                    )
                } else {
                    val cell = pickNonTargetNonLureCell(positions, t, n, rng)
                    positions[t] = cell
                    trials.add(
                        SpatialNBackTrial(
                            index = t,
                            cellIndex = cell,
                            isWarmup = false,
                            isTarget = false,
                            isLure = false
                        )
                    )
                }
            } else {
                val cell = pickNonTargetNonLureCell(positions, t, n, rng)
                positions[t] = cell
                trials.add(
                    SpatialNBackTrial(
                        index = t,
                        cellIndex = cell,
                        isWarmup = false,
                        isTarget = false,
                        isLure = false
                    )
                )
            }
        }

        return SpatialNBackSequence(
            nBack = n,
            seed = seed,
            trials = trials,
            mutator = mutator
        )
    }

    private fun pickNonTargetNonLureCell(
        positions: IntArray,
        t: Int,
        n: Int,
        rng: Random
    ): Int {
        val targetCell = positions[t - n]
        val forbidden = HashSet<Int>(4)
        forbidden.add(targetCell)
        if (n >= 2) {
            if (t - n + 1 >= 0) forbidden.add(positions[t - n + 1])
            if (t - n - 1 >= 0) forbidden.add(positions[t - n - 1])
        }
        val pool = (0 until CELL_COUNT).filter { it !in forbidden }
        return if (pool.isNotEmpty()) {
            pool[rng.nextInt(pool.size)]
        } else {
            val fallback = (0 until CELL_COUNT).filter { it != targetCell }
            fallback[rng.nextInt(fallback.size)]
        }
    }

    fun evaluateTrial(isTarget: Boolean, playerTappedMatch: Boolean): SpatialTrialOutcome {
        return when {
            isTarget && playerTappedMatch -> SpatialTrialOutcome.HIT
            isTarget && !playerTappedMatch -> SpatialTrialOutcome.MISS
            !isTarget && playerTappedMatch -> SpatialTrialOutcome.FALSE_ALARM
            else -> SpatialTrialOutcome.CORRECT_REJECTION
        }
    }

    /**
     * Signal-detection scoring resistant to match-button spamming and passive zero-tapping.
     */
    fun computeScore(
        scorableTrials: Int,
        hits: Int,
        misses: Int,
        falseAlarms: Int,
        correctRejections: Int,
        hitReactionTimesMs: List<Int>
    ): SpatialNBackScoreBreakdown {
        val safeScorable = scorableTrials.coerceAtLeast(0)
        if (safeScorable == 0) {
            return SpatialNBackScoreBreakdown(
                scorableTrials = 0,
                hits = 0,
                misses = 0,
                falseAlarms = 0,
                correctRejections = 0,
                accuracyPercent = 0f,
                meanHitRtMs = null
            )
        }
        val totalTargets = (hits + misses).coerceAtLeast(0)
        val totalNonTargets = (falseAlarms + correctRejections).coerceAtLeast(0)
        val rawPct = ((hits + correctRejections).toFloat() / safeScorable.toFloat()) * 100f
        val faRate = if (totalNonTargets > 0) falseAlarms.toFloat() / totalNonTargets.toFloat() else 0f
        val passivePenalty = if (totalTargets > 0 && hits == 0 && falseAlarms == 0) PASSIVE_ZERO_RESPONSE_PENALTY else 0f
        val adjusted = (rawPct - (faRate * FALSE_ALARM_PENALTY_WEIGHT) - passivePenalty).coerceIn(0f, 100f)
        val meanRt = if (hitReactionTimesMs.isNotEmpty()) hitReactionTimesMs.average().roundToInt() else null

        return SpatialNBackScoreBreakdown(
            scorableTrials = safeScorable,
            hits = hits,
            misses = misses,
            falseAlarms = falseAlarms,
            correctRejections = correctRejections,
            accuracyPercent = adjusted,
            meanHitRtMs = meanRt
        )
    }

    fun buildSessionResult(
        difficulty: ModuleDifficultyState,
        durationSec: Int,
        breakdown: SpatialNBackScoreBreakdown,
        timestampMs: Long = System.currentTimeMillis()
    ): SessionResult {
        val accDouble = breakdown.accuracyPercent.toDouble()
        val speedRatio = breakdown.meanHitRtMs?.let { rt ->
            ((2000 - rt).toDouble() / 1400.0).coerceIn(0.0, 1.0)
        } ?: 0.0
        val rawScore = CognitiveScoringEngine.normalizeSessionScore(
            accuracyPercent = accDouble,
            level = difficulty.nBack,
            maxLevel = MAX_N,
            speedBonusRatio = speedRatio
        )
        val next = AdaptiveDifficultyEngine.adaptDualNBack(difficulty, accDouble)
        return SessionResult(
            moduleId = LabRegistry.ID_SPATIAL_N_BACK,
            domain = CognitiveDomain.WORKING_MEMORY,
            timestampMs = timestampMs,
            durationSec = durationSec,
            rawScorePercent = rawScore,
            accuracyPercent = accDouble,
            meanReactionMs = breakdown.meanHitRtMs,
            interferenceMs = null,
            startLevel = difficulty.nBack,
            endLevel = next.nBack,
            trialsCompleted = breakdown.scorableTrials,
            correctTrials = breakdown.hits + breakdown.correctRejections,
            hits = breakdown.hits,
            misses = breakdown.misses,
            falseAlarms = breakdown.falseAlarms,
            correctRejections = breakdown.correctRejections
        )
    }
}

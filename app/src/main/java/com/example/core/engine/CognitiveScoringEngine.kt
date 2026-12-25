package com.example.core.engine

import kotlin.math.roundToInt

enum class AxonRank(
    val minPercent: Int,
    val maxPercent: Int,
    val titleEs: String,
    val titleEn: String,
    val colorHex: Long
) {
    NOVICE(0, 19, "Novato", "Novice", 0xFF94A3B8),
    INITIATE(20, 39, "Iniciado", "Initiate", 0xFF60A5FA),
    ANALYST(40, 59, "Analista", "Analyst", 0xFF38BDF8),
    STRATEGIST(60, 79, "Estratega", "Strategist", 0xFF34D399),
    ADVANCED(80, 89, "Avanzado", "Advanced", 0xFFFBBF24),
    ELITE(90, 100, "Élite", "Elite", 0xFFFB7185);

    fun title(isSpanish: Boolean): String = if (isSpanish) titleEs else titleEn
}

data class CognitiveProfileSnapshot(
    val domainScores: Map<CognitiveDomain, Double>,
    val playedDomains: Set<CognitiveDomain>,
    val globalScore: Double,
    val rank: AxonRank,
    val weeklyDeltaPercent: Double,
    val lowestDomain: CognitiveDomain
)

/**
 * Pure Kotlin JVM psychometric scoring engine.
 * Supports partial weight normalization when fewer than all 6 domains have been completed.
 */
object CognitiveScoringEngine {

    const val DEFAULT_EMA_ALPHA: Double = 0.28
    const val WEEK_MS: Long = 7L * 24L * 60L * 60L * 1000L

    fun clampScore(value: Double): Double = value.coerceIn(0.0, 100.0)

    fun totalDomainWeight(): Double = CognitiveDomain.entries.sumOf { it.weight }

    fun updateEma(
        previousScore: Double?,
        newSessionPercent: Double,
        alpha: Double = DEFAULT_EMA_ALPHA
    ): Double {
        val safeNew = clampScore(newSessionPercent)
        val safeAlpha = alpha.coerceIn(0.05, 1.0)
        if (previousScore == null) return safeNew
        val safePrev = clampScore(previousScore)
        return clampScore(safeAlpha * safeNew + (1.0 - safeAlpha) * safePrev)
    }

    fun computeDomainScore(
        sessions: List<SessionResult>,
        domain: CognitiveDomain,
        alpha: Double = DEFAULT_EMA_ALPHA
    ): Double {
        val relevant = sessions
            .filter { it.domain == domain }
            .sortedBy { it.timestampMs }
        if (relevant.isEmpty()) return 0.0
        var ema: Double? = null
        for (session in relevant) {
            ema = updateEma(ema, session.rawScorePercent, alpha)
        }
        return clampScore(ema ?: 0.0)
    }

    /**
     * Computes weighted AXON Global Index (0..100).
     * When [playedDomains] is non-null and strictly smaller than all 6 domains,
     * normalizes across only the played domain weights so unplayed domains do not drag the index down.
     */
    fun computeGlobalIndex(
        domainScores: Map<CognitiveDomain, Double>,
        playedDomains: Set<CognitiveDomain>? = null
    ): Double {
        val targetDomains = if (playedDomains == null) {
            CognitiveDomain.entries
        } else {
            if (playedDomains.isEmpty()) return 0.0
            CognitiveDomain.entries.filter { it in playedDomains }
        }
        val activeWeightSum = targetDomains.sumOf { it.weight }
        if (activeWeightSum <= 0.0) return 0.0
        val weightedSum = targetDomains.sumOf { domain ->
            clampScore(domainScores[domain] ?: 0.0) * domain.weight
        }
        return clampScore(weightedSum / activeWeightSum)
    }

    fun rankForScore(scorePercent: Double): AxonRank {
        val clamped = clampScore(scorePercent).roundToInt()
        return AxonRank.entries.firstOrNull { clamped in it.minPercent..it.maxPercent }
            ?: AxonRank.NOVICE
    }

    fun buildSnapshot(
        allSessions: List<SessionResult>,
        nowMs: Long,
        alpha: Double = DEFAULT_EMA_ALPHA
    ): CognitiveProfileSnapshot {
        val played = allSessions.map { it.domain }.toSet()
        val currentScores = CognitiveDomain.entries.associateWith { domain ->
            computeDomainScore(allSessions, domain, alpha)
        }
        val currentGlobal = computeGlobalIndex(currentScores, playedDomains = played)

        val cutoff = nowMs - WEEK_MS
        val olderSessions = allSessions.filter { it.timestampMs <= cutoff }
        val previousGlobal = if (olderSessions.isNotEmpty()) {
            val prevPlayed = olderSessions.map { it.domain }.toSet()
            val prevScores = CognitiveDomain.entries.associateWith { domain ->
                computeDomainScore(olderSessions, domain, alpha)
            }
            computeGlobalIndex(prevScores, playedDomains = prevPlayed)
        } else if (allSessions.size >= 2) {
            val baseline = allSessions.sortedBy { it.timestampMs }.dropLast(1)
            val prevPlayed = baseline.map { it.domain }.toSet()
            val prevScores = CognitiveDomain.entries.associateWith { domain ->
                computeDomainScore(baseline, domain, alpha)
            }
            computeGlobalIndex(prevScores, playedDomains = prevPlayed)
        } else {
            0.0
        }

        val lowest = currentScores.entries.minByOrNull { it.value }?.key
            ?: CognitiveDomain.WORKING_MEMORY

        return CognitiveProfileSnapshot(
            domainScores = currentScores,
            playedDomains = played,
            globalScore = currentGlobal,
            rank = rankForScore(currentGlobal),
            weeklyDeltaPercent = currentGlobal - previousGlobal,
            lowestDomain = lowest
        )
    }

    fun normalizeSessionScore(
        accuracyPercent: Double,
        level: Int,
        maxLevel: Int = 8,
        speedBonusRatio: Double = 0.0
    ): Double {
        val safeAcc = clampScore(accuracyPercent)
        val levelFactor = ((level - 1).coerceAtLeast(0).toDouble() / (maxLevel - 1).coerceAtLeast(1))
        val levelBoost = levelFactor * 22.0
        val speedBoost = speedBonusRatio.coerceIn(0.0, 1.0) * 8.0
        return clampScore(safeAcc * 0.72 + levelBoost + speedBoost)
    }

    /**
     * Smart 3-module Daily Protocol planner:
     * picks the 2 lowest EMA% domains + 1 maintenance domain (least-recently played among remaining,
     * falling back to highest EMA% when timestamps tie or no history exists).
     */
    fun recommendDailyQueue(
        domainScores: Map<CognitiveDomain, Double>,
        modules: List<CognitiveGameModule>,
        count: Int = 3,
        sessions: List<SessionResult> = emptyList()
    ): List<CognitiveGameModule> {
        if (modules.isEmpty()) return emptyList()
        val targetCount = count.coerceIn(1, modules.size)
        val byLowest = modules.sortedBy { clampScore(domainScores[it.domain] ?: 0.0) }
        if (targetCount <= 2 || modules.size <= 2) {
            return byLowest.take(targetCount)
        }

        val lowestCount = (targetCount - 1).coerceAtLeast(1)
        val selected = byLowest.take(lowestCount).toMutableList()
        val selectedDomains = selected.map { it.domain }.toSet()
        val remaining = modules.filter { it.domain !in selectedDomains }

        if (remaining.isNotEmpty()) {
            val lastPlayedByDomain = sessions
                .groupBy { it.domain }
                .mapValues { (_, list) -> list.maxOf { it.timestampMs } }
            val anyRemainingPlayed = remaining.any { lastPlayedByDomain.containsKey(it.domain) }

            val maintenance = if (anyRemainingPlayed) {
                remaining.minWithOrNull(
                    compareBy<CognitiveGameModule> { lastPlayedByDomain[it.domain] ?: Long.MIN_VALUE }
                        .thenByDescending { clampScore(domainScores[it.domain] ?: 0.0) }
                )
            } else {
                remaining.maxByOrNull { clampScore(domainScores[it.domain] ?: 0.0) }
            }
            if (maintenance != null) selected.add(maintenance)
        }

        return selected.take(targetCount)
    }

    fun buildWorkoutSummary(entries: List<WorkoutDomainDelta>): DailyWorkoutSummary {
        val rtDeltas = entries.mapNotNull { e ->
            if (e.rtMs != null && e.prevRtMs != null) e.rtMs - e.prevRtMs else null
        }
        val avgDeltaRt = if (rtDeltas.isNotEmpty()) rtDeltas.average().roundToInt() else null
        val improved = entries.count { it.newEma >= it.prevEma }
        val tipEs: String
        val tipEn: String
        when {
            avgDeltaRt != null && avgDeltaRt > 120 -> {
                tipEs = "Pausa 10–15 min e hidrátate; tu RT subió, señal de carga cognitiva."
                tipEn = "Rest 10–15 min and hydrate; slower RT signals mild cognitive load."
            }
            improved == entries.size && entries.isNotEmpty() -> {
                tipEs = "Sesión consolidada: descansa 24 h antes de repetir los mismos dominios."
                tipEn = "Solid session: allow ~24 h recovery before repeating these domains."
            }
            else -> {
                tipEs = "Cadencia óptima: sesiones breves diarias superan maratones ocasionales."
                tipEn = "Optimal cadence: brief daily bouts outperform occasional marathons."
            }
        }
        return DailyWorkoutSummary(
            deltas = entries,
            avgDeltaRtMs = avgDeltaRt,
            tipEs = tipEs,
            tipEn = tipEn
        )
    }
}

data class WorkoutDomainDelta(
    val domain: CognitiveDomain,
    val moduleNameEs: String,
    val moduleNameEn: String,
    val prevEma: Double,
    val newEma: Double,
    val rtMs: Int?,
    val prevRtMs: Int?
)

data class DailyWorkoutSummary(
    val deltas: List<WorkoutDomainDelta>,
    val avgDeltaRtMs: Int?,
    val tipEs: String,
    val tipEn: String
)

package com.example

import com.example.core.engine.AxonRank
import com.example.core.engine.CognitiveDomain
import com.example.core.engine.CognitiveScoringEngine
import com.example.core.engine.LabRegistry
import com.example.core.engine.SessionResult
import com.example.core.engine.StemLabRegistry
import com.example.core.engine.TelemetryEngine
import com.example.core.engine.WorkoutDomainDelta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests for CognitiveScoringEngine & TelemetryEngine (no Robolectric).
 */
class CognitiveScoringEngineTest {

    @Test
    fun `all 6 domain weights sum strictly to 1_0`() {
        assertEquals(6, CognitiveDomain.entries.size)
        assertEquals(6, LabRegistry.modules.size)
        assertEquals(1.0, CognitiveScoringEngine.totalDomainWeight(), 1e-9)
    }

    @Test
    fun `partial domain normalization averages only played domains`() {
        val scores = mapOf(
            CognitiveDomain.WORKING_MEMORY to 80.0,     // weight 0.20
            CognitiveDomain.VISUOSPATIAL_MEMORY to 60.0 // weight 0.20
        )
        val played = setOf(CognitiveDomain.WORKING_MEMORY, CognitiveDomain.VISUOSPATIAL_MEMORY)
        // (80 * 0.20 + 60 * 0.20) / (0.20 + 0.20) = 70.0
        assertEquals(70.0, CognitiveScoringEngine.computeGlobalIndex(scores, playedDomains = played), 1e-9)
    }

    @Test
    fun `full 6-domain global index computes exact weighted score`() {
        val scores = mapOf(
            CognitiveDomain.WORKING_MEMORY to 80.0,        // 16.0
            CognitiveDomain.INHIBITORY_CONTROL to 60.0,    // 9.0
            CognitiveDomain.PROCESSING_SPEED to 40.0,      // 6.0
            CognitiveDomain.NUMERICAL_AGILITY to 100.0,    // 15.0
            CognitiveDomain.COGNITIVE_FLEXIBILITY to 60.0, // 9.0
            CognitiveDomain.VISUOSPATIAL_MEMORY to 50.0    // 10.0
        )
        assertEquals(65.0, CognitiveScoringEngine.computeGlobalIndex(scores), 1e-9)
    }

    @Test
    fun `clampScore and rankForScore map boundaries accurately`() {
        assertEquals(0.0, CognitiveScoringEngine.clampScore(-10.0), 1e-9)
        assertEquals(100.0, CognitiveScoringEngine.clampScore(140.0), 1e-9)
        assertEquals(AxonRank.NOVICE, CognitiveScoringEngine.rankForScore(19.0))
        assertEquals(AxonRank.INITIATE, CognitiveScoringEngine.rankForScore(20.0))
        assertEquals(AxonRank.ANALYST, CognitiveScoringEngine.rankForScore(55.0))
        assertEquals(AxonRank.STRATEGIST, CognitiveScoringEngine.rankForScore(72.0))
        assertEquals(AxonRank.ADVANCED, CognitiveScoringEngine.rankForScore(85.0))
        assertEquals(AxonRank.ELITE, CognitiveScoringEngine.rankForScore(95.0))
    }

    @Test
    fun `stem labs stay isolated from LabRegistry cognitive modules`() {
        val cogIds = LabRegistry.modules.map { it.id }.toSet()
        assertTrue(StemLabRegistry.labs.none { it.id in cogIds })
    }

    @Test
    fun `fatigue triggers after 4 chained sessions within 30 minutes`() {
        val now = 1_700_000_000_000L
        val sessions = (0 until 4).map { idx ->
            SessionResult(
                moduleId = LabRegistry.ID_DUAL_N_BACK,
                domain = CognitiveDomain.WORKING_MEMORY,
                timestampMs = now - idx * 60_000L,
                durationSec = 60,
                rawScorePercent = 70.0,
                accuracyPercent = 78.0,
                meanReactionMs = 700,
                interferenceMs = null,
                startLevel = 2,
                endLevel = 2,
                trialsCompleted = 20,
                correctTrials = 15
            )
        }
        val fatigue = TelemetryEngine.evaluateFatigue(sessions, now)
        assertTrue(fatigue.shouldRest)
        assertEquals(4, fatigue.recentSessionCount)

        val fresh = TelemetryEngine.evaluateFatigue(sessions.take(2), now)
        assertFalse(fresh.shouldRest)
    }

    @Test
    fun `fatigue triggers on RT spike over 25 percent paired with accuracy drop over 15 percent`() {
        val now = 1_700_000_000_000L
        val day = 86_400_000L
        val sessions = listOf(
            SessionResult(LabRegistry.ID_TASK_SWITCH, CognitiveDomain.COGNITIVE_FLEXIBILITY, now - 3 * day, 60, 80.0, 90.0, 800, 120, 1, 2, 20, 18),
            SessionResult(LabRegistry.ID_TASK_SWITCH, CognitiveDomain.COGNITIVE_FLEXIBILITY, now - 2 * day, 60, 82.0, 92.0, 820, 110, 2, 2, 20, 18),
            SessionResult(LabRegistry.ID_TASK_SWITCH, CognitiveDomain.COGNITIVE_FLEXIBILITY, now - 10_000L, 60, 50.0, 68.0, 1200, 260, 2, 2, 20, 14)
        )
        val fatigue = TelemetryEngine.evaluateFatigue(sessions, now)
        assertTrue(fatigue.shouldRest)
        assertTrue(fatigue.rtSpikePercent > 25.0)
        assertTrue(fatigue.accuracyDropPercent > 15.0)
    }

    @Test
    fun `smart daily queue selects 2 lowest domains plus 1 least-recently played maintenance domain`() {
        val now = 1_700_000_000_000L
        val day = 86_400_000L
        val scores = mapOf(
            CognitiveDomain.WORKING_MEMORY to 30.0,        // lowest #1
            CognitiveDomain.COGNITIVE_FLEXIBILITY to 35.0, // lowest #2
            CognitiveDomain.INHIBITORY_CONTROL to 70.0,    // played 1d ago
            CognitiveDomain.PROCESSING_SPEED to 75.0,      // played 5d ago -> maintenance
            CognitiveDomain.NUMERICAL_AGILITY to 80.0,     // played 2d ago
            CognitiveDomain.VISUOSPATIAL_MEMORY to 85.0    // played 1d ago
        )
        val sessions = listOf(
            SessionResult(LabRegistry.ID_FLANKER_STROOP, CognitiveDomain.INHIBITORY_CONTROL, now - 1 * day, 60, 70.0, 80.0, 600, null, 2, 2, 20, 16),
            SessionResult(LabRegistry.ID_SPEED_SCAN, CognitiveDomain.PROCESSING_SPEED, now - 5 * day, 60, 75.0, 85.0, 420, null, 2, 2, 20, 17),
            SessionResult(LabRegistry.ID_QUANT_PULSE, CognitiveDomain.NUMERICAL_AGILITY, now - 2 * day, 60, 80.0, 88.0, 900, null, 2, 2, 20, 18),
            SessionResult(LabRegistry.ID_CORSI_SPAN, CognitiveDomain.VISUOSPATIAL_MEMORY, now - 1 * day, 60, 85.0, 90.0, 1200, null, 3, 4, 10, 9)
        )

        val queue = CognitiveScoringEngine.recommendDailyQueue(scores, LabRegistry.modules, count = 3, sessions = sessions)
        assertEquals(3, queue.size)
        assertEquals(3, queue.map { it.domain }.toSet().size)
        assertTrue(CognitiveDomain.WORKING_MEMORY in queue.map { it.domain })
        assertTrue(CognitiveDomain.COGNITIVE_FLEXIBILITY in queue.map { it.domain })
        assertEquals(CognitiveDomain.PROCESSING_SPEED, queue.last().domain)
    }

    @Test
    fun `buildWorkoutSummary computes average delta RT accurately`() {
        val entries = listOf(
            WorkoutDomainDelta(CognitiveDomain.WORKING_MEMORY, "Dual N-Back", "Dual N-Back", 40.0, 48.0, null, null),
            WorkoutDomainDelta(CognitiveDomain.INHIBITORY_CONTROL, "Flanker", "Flanker", 50.0, 56.0, 550, 650),
            WorkoutDomainDelta(CognitiveDomain.PROCESSING_SPEED, "Speed Scan", "Speed Scan", 60.0, 62.0, 480, 500)
        )
        val summary = CognitiveScoringEngine.buildWorkoutSummary(entries)
        assertEquals(-60, summary.avgDeltaRtMs)
        assertTrue(summary.tipEs.isNotBlank() && summary.tipEn.isNotBlank())
    }
}

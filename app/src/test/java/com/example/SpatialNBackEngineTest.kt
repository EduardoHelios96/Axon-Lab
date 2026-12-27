package com.example

import com.example.core.engine.CognitiveDomain
import com.example.core.engine.CognitiveScoringEngine
import com.example.core.engine.LabRegistry
import com.example.core.engine.ModuleDifficultyState
import com.example.games.spatialnback.SpatialNBackEngine
import com.example.games.spatialnback.SpatialNBackMutatorConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpatialNBackEngineTest {

    @Test
    fun exactNBackTargetMatchingAndDeterministicReplay() {
        val seqA = SpatialNBackEngine.generateSequence(nBack = 3, seed = 42L)
        val seqB = SpatialNBackEngine.generateSequence(nBack = 3, seed = 42L)
        assertEquals(seqA.trials, seqB.trials)

        val n = seqA.nBack
        assertEquals(SpatialNBackEngine.defaultTotalTrials(3), seqA.trials.size)
        for (i in 0 until n) {
            assertTrue("First N trials must be warm-up", seqA.trials[i].isWarmup)
        }
        for (t in n until seqA.trials.size) {
            val trial = seqA.trials[t]
            val matchesNBack = seqA.trials[t].cellIndex == seqA.trials[t - n].cellIndex
            assertEquals("Target flag must match pos[t] == pos[t-N] at t=$t", matchesNBack, trial.isTarget)
        }
        assertTrue(seqA.targetCount >= 1)
    }

    @Test
    fun executiveInterferenceLuresGeneratedForNGreaterOrEqualTwo() {
        val seq = SpatialNBackEngine.generateSequence(nBack = 2, seed = 1337L)
        assertTrue("Expected at least one N±1 lure for N=2", seq.lureCount >= 1)
        for (t in 2 until seq.trials.size) {
            val trial = seq.trials[t]
            if (trial.isLure) {
                val isTarget = trial.cellIndex == seq.trials[t - 2].cellIndex
                val matchesPlus1 = trial.cellIndex == seq.trials[t - 1].cellIndex
                val matchesMinus1 = (t - 3 >= 0) && (trial.cellIndex == seq.trials[t - 3].cellIndex)
                assertTrue(!isTarget)
                assertTrue(matchesPlus1 || matchesMinus1)
            }
        }

        val highLure = SpatialNBackEngine.generateSequence(
            nBack = 2,
            seed = 1337L,
            mutator = SpatialNBackMutatorConfig(rotate90Deg = true, highLureDensity = true)
        )
        assertTrue(highLure.lureCount >= seq.lureCount)
    }

    @Test
    fun falseAlarmSpamScoresBelowFiftyPercentAndPerfectScoresOneHundred() {
        val seq = SpatialNBackEngine.generateSequence(nBack = 2, seed = 77L)
        val targets = seq.targetCount
        val nonTargets = seq.scorableCount - targets

        val spam = SpatialNBackEngine.computeScore(
            scorableTrials = seq.scorableCount,
            hits = targets,
            misses = 0,
            falseAlarms = nonTargets,
            correctRejections = 0,
            hitReactionTimesMs = listOf(450, 500)
        )
        assertTrue("Spamming match must score < 50%, got ${spam.accuracyPercent}", spam.accuracyPercent < 50f)

        val passive = SpatialNBackEngine.computeScore(
            scorableTrials = seq.scorableCount,
            hits = 0,
            misses = targets,
            falseAlarms = 0,
            correctRejections = nonTargets,
            hitReactionTimesMs = emptyList()
        )
        assertTrue("Passive zero-tap must score < 50%, got ${passive.accuracyPercent}", passive.accuracyPercent < 50f)

        val perfect = SpatialNBackEngine.computeScore(
            scorableTrials = seq.scorableCount,
            hits = targets,
            misses = 0,
            falseAlarms = 0,
            correctRejections = nonTargets,
            hitReactionTimesMs = listOf(520, 480)
        )
        assertEquals(100f, perfect.accuracyPercent, 1e-4f)
        assertEquals(500, perfect.meanHitRtMs)
    }

    @Test
    fun wmDomainScoreIntegrationPreservesKeyWeightAndAdaptation() {
        val diff = ModuleDifficultyState(moduleId = LabRegistry.ID_SPATIAL_N_BACK, level = 2, nBack = 2)
        val breakdown = SpatialNBackEngine.computeScore(
            scorableTrials = 20,
            hits = 6,
            misses = 0,
            falseAlarms = 1,
            correctRejections = 13,
            hitReactionTimesMs = listOf(600, 550)
        )
        val session = SpatialNBackEngine.buildSessionResult(diff, durationSec = 60, breakdown = breakdown, timestampMs = 10_000L)
        assertEquals(LabRegistry.ID_DUAL_N_BACK, session.moduleId)
        assertEquals(CognitiveDomain.WORKING_MEMORY, session.domain)
        assertEquals(0.20, session.domain.weight, 1e-9)
        assertEquals(3, session.endLevel)

        val snapshot = CognitiveScoringEngine.buildSnapshot(listOf(session), 10_000L)
        assertTrue((snapshot.domainScores[CognitiveDomain.WORKING_MEMORY] ?: 0.0) > 0.0)
        assertEquals("N-Back Espacial", LabRegistry.findById(LabRegistry.ID_SPATIAL_N_BACK)?.name?.es)
        assertEquals("Spatial N-Back", LabRegistry.findById(LabRegistry.ID_SPATIAL_N_BACK)?.name?.en)
    }
}

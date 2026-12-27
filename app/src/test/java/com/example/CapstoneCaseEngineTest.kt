package com.example

import com.example.core.engine.CapstoneCaseEngine
import com.example.core.engine.CapstoneStepOutcome
import com.example.core.engine.CognitiveDomain
import com.example.core.engine.CognitiveScoringEngine
import com.example.core.engine.SessionResult
import com.example.core.engine.StemLabId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CapstoneCaseEngineTest {

    @Test
    fun threeDossiersHaveExactFourLabSequences() {
        val dossiers = CapstoneCaseEngine.dossiers
        assertEquals(3, dossiers.size)
        assertEquals(
            listOf(StemLabId.DIALECTICA, StemLabId.BAYES, StemLabId.ACH, StemLabId.FERMI),
            dossiers[0].labSequence
        )
        assertEquals(
            listOf(StemLabId.TRUSS, StemLabId.STOICH, StemLabId.OPTIK, StemLabId.FERMI),
            dossiers[1].labSequence
        )
        assertEquals(
            listOf(StemLabId.SIGNALS, StemLabId.SHANNON, StemLabId.DYN_SYS, StemLabId.GAME_THEORY),
            dossiers[2].labSequence
        )
    }

    @Test
    fun evaluateRunBoundsAccuracyAndTotalsElapsedTime() {
        val dossier = CapstoneCaseEngine.dossiers.first()
        val outcomes = listOf(
            CapstoneStepOutcome(0, dossier.steps[0].labId, dossier.steps[0].correctOptionIndex, true, 1200L),
            CapstoneStepOutcome(1, dossier.steps[1].labId, 0, false, 1800L),
            CapstoneStepOutcome(2, dossier.steps[2].labId, dossier.steps[2].correctOptionIndex, true, 1500L),
            CapstoneStepOutcome(3, dossier.steps[3].labId, dossier.steps[3].correctOptionIndex, true, 1000L)
        )
        val rec = CapstoneCaseEngine.evaluateRun(dossier, outcomes, completedAtMs = 9999L)
        assertEquals(4, rec.stepsTotal)
        assertEquals(3, rec.stepsCorrect)
        assertEquals(75.0, rec.accuracyPercent, 1e-9)
        assertEquals(5500L, rec.totalElapsedMs)

        val summaries = CapstoneCaseEngine.summarizeAll(listOf(rec))
        assertTrue(summaries[dossier.id]!!.completed)
        assertEquals(1, summaries[dossier.id]!!.attempts)
    }

    @Test
    fun capstoneRecordsDoNotAffectGlobalEma() {
        val sessions = listOf(
            SessionResult(
                moduleId = "dual_n_back",
                domain = CognitiveDomain.WORKING_MEMORY,
                timestampMs = 5_000L,
                durationSec = 75,
                rawScorePercent = 80.0,
                accuracyPercent = 84.0,
                meanReactionMs = null,
                interferenceMs = null,
                startLevel = 2,
                endLevel = 3,
                trialsCompleted = 20,
                correctTrials = 17
            )
        )
        val before = CognitiveScoringEngine.buildSnapshot(sessions, 10_000L).globalScore
        val dossier = CapstoneCaseEngine.dossiers.last()
        val perfetto = dossier.steps.map {
            CapstoneStepOutcome(it.stepIndex, it.labId, it.correctOptionIndex, true, 500L)
        }
        val capRecord = CapstoneCaseEngine.evaluateRun(dossier, perfetto, 10_000L)
        assertEquals(100.0, capRecord.accuracyPercent, 1e-9)
        val after = CognitiveScoringEngine.buildSnapshot(sessions, 10_000L).globalScore
        assertEquals(before, after, 1e-12)
    }
}

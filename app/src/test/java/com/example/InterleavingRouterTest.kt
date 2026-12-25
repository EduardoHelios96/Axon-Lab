package com.example

import com.example.core.engine.CalibrationRecord
import com.example.core.engine.CognitiveScoringEngine
import com.example.core.engine.InterleavingRouter
import com.example.core.engine.LabRegistry
import com.example.core.engine.MasteryState
import com.example.core.engine.RouletteStep
import com.example.core.engine.StemLabId
import com.example.core.engine.StemProgressEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InterleavingRouterTest {

    @Test
    fun emptyHistoryProducesSafeThreeStepQueueWithNoDuplicateDiscipline() {
        val nowMs = 1_700_000_000_000L
        val snapshot = CognitiveScoringEngine.buildSnapshot(emptyList(), nowMs)
        val queue = InterleavingRouter.buildQueue(
            snapshot = snapshot,
            modules = LabRegistry.modules,
            stemProgress = StemProgressEngine.summarizeAll(emptyList()),
            masteryStates = emptyMap(),
            calibrationRecords = emptyList(),
            mutatorsAutoEnabled = true,
            nowMs = nowMs,
            seed = 77L
        )
        assertEquals(3, queue.steps.size)
        assertTrue(queue.hideFormulasBanner)
        assertTrue(queue.steps[0] is RouletteStep.CognitiveStep)
        val step2 = queue.steps[1] as RouletteStep.StemExamStep
        val step3 = queue.steps[2] as RouletteStep.StemExamStep
        assertNotEquals(step2.labId, step3.labId)
        assertTrue(queue.steps.all { it.hideFormulasUntilSubmit })
    }

    @Test
    fun blindSpotLabIsPrioritizedIntoStepThreeWithoutDuplicatingStepTwo() {
        val nowMs = 1_700_000_000_000L
        val snapshot = CognitiveScoringEngine.buildSnapshot(emptyList(), nowMs)
        val cal = listOf(
            CalibrationRecord("c1", StemLabId.TRUSS.registryId, "pratt_M2", 1.0, false, nowMs - 1_000L),
            CalibrationRecord("c2", StemLabId.STOICH.registryId, "combust", 0.90, false, nowMs - 2_000L)
        )
        val mastery = mapOf(
            "${StemLabId.TRUSS.registryId}::pratt_M2" to MasteryState(
                StemLabId.TRUSS.registryId, "pratt_M2", stepIndex = 0, intervalDays = 1, nextReviewAtMs = nowMs - 5_000L, hadBlindSpotMiss = true
            )
        )
        val queue = InterleavingRouter.buildQueue(
            snapshot = snapshot,
            modules = LabRegistry.modules,
            stemProgress = StemProgressEngine.summarizeAll(emptyList()),
            masteryStates = mastery,
            calibrationRecords = cal,
            mutatorsAutoEnabled = true,
            nowMs = nowMs,
            seed = 99L
        )
        assertEquals(3, queue.steps.size)
        val step2 = queue.steps[1] as RouletteStep.StemExamStep
        val step3 = queue.steps[2] as RouletteStep.StemExamStep
        assertNotEquals(step2.labId, step3.labId)
        assertTrue(step3.isBlindSpotReview)
        assertTrue(step3.labId == StemLabId.TRUSS || step3.labId == StemLabId.STOICH)
    }
}

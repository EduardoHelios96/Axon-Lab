package com.example

import com.example.core.engine.EzDiffusionEngine
import com.example.core.engine.EzDiffusionResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EzDiffusionEngineTest {

    @Test
    fun textbookWagenmakersCheck() {
        val result = EzDiffusionEngine.estimate(
            nTrials = 50,
            accuracy = 0.85,
            meanCorrectRtSec = 0.55,
            varCorrectRtSec = 0.04
        )
        assertTrue(result is EzDiffusionResult.Valid)
        val valid = result as EzDiffusionResult.Valid
        assertEquals(0.154, valid.driftRateV, 0.002)
        assertEquals(0.113, valid.boundarySeparationA, 0.002)
        assertEquals(0.293, valid.nonDecisionTimeSec, 0.002)
        assertEquals(293.0, valid.nonDecisionTimeMs, 2.0)
    }

    @Test
    fun edgeCorrectionForZeroAndOneAccuracy() {
        val oneRes = EzDiffusionEngine.estimate(
            nTrials = 20,
            accuracy = 1.0,
            meanCorrectRtSec = 0.65,
            varCorrectRtSec = 0.03
        )
        assertTrue(oneRes is EzDiffusionResult.Valid)
        assertEquals(1.0 - 1.0 / 40.0, (oneRes as EzDiffusionResult.Valid).edgeCorrectedPc, 1e-9)

        val zeroRes = EzDiffusionEngine.estimate(
            nTrials = 20,
            accuracy = 0.0,
            meanCorrectRtSec = 0.65,
            varCorrectRtSec = 0.03
        )
        assertTrue(zeroRes is EzDiffusionResult.Valid)
        val zValid = zeroRes as EzDiffusionResult.Valid
        assertEquals(1.0 / 40.0, zValid.edgeCorrectedPc, 1e-9)
        assertTrue(zValid.driftRateV < 0.0)
    }

    @Test
    fun chanceAccuracyAndSmallSampleReturnInsufficientSignal() {
        val chance = EzDiffusionEngine.estimate(
            nTrials = 30,
            accuracy = 0.5,
            meanCorrectRtSec = 0.55,
            varCorrectRtSec = 0.04
        )
        assertTrue(chance is EzDiffusionResult.InsufficientSignal)

        val small = EzDiffusionEngine.estimate(
            nTrials = 9,
            accuracy = 0.85,
            meanCorrectRtSec = 0.55,
            varCorrectRtSec = 0.04
        )
        assertTrue(small is EzDiffusionResult.InsufficientSignal)
    }

    @Test
    fun negativeNonDecisionTimeOrZeroVarianceReturnsNoisyFit() {
        val noisy = EzDiffusionEngine.estimate(
            nTrials = 40,
            accuracy = 0.85,
            meanCorrectRtSec = 0.15,
            varCorrectRtSec = 0.04
        )
        assertTrue(noisy is EzDiffusionResult.NoisyFit)

        val zeroVar = EzDiffusionEngine.estimate(
            nTrials = 40,
            accuracy = 0.85,
            meanCorrectRtSec = 0.55,
            varCorrectRtSec = 0.0
        )
        assertTrue(zeroVar is EzDiffusionResult.NoisyFit)
    }
}

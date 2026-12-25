package com.example

import com.example.core.engine.ChaosMutator
import com.example.core.engine.MutatorEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MutatorEngineTest {

    @Test
    fun belowThresholdFallsBackToNoneUnlessManualOptIn() {
        assertEquals(ChaosMutator.NONE, MutatorEngine.selectMutator(84.9, seed = 42L, manualOptIn = false))
        val manual = MutatorEngine.selectMutator(60.0, seed = 42L, manualOptIn = true)
        assertTrue(manual.isActive)
    }

    @Test
    fun atOrAbove85PercentActivatesDeterministicallyBySeed() {
        val m1 = MutatorEngine.selectMutator(85.0, seed = 12345L)
        val m2 = MutatorEngine.selectMutator(95.0, seed = 12345L)
        assertTrue(m1.isActive)
        assertEquals(m1, m2)
    }

    @Test
    fun speedPressureCutsSoftTimerBy20Percent() {
        assertEquals(80, MutatorEngine.adjustedTimerSec(100, ChaosMutator.SPEED_PRESSURE))
        assertEquals(100, MutatorEngine.adjustedTimerSec(100, ChaosMutator.NO_HINTS))
        assertEquals(10, MutatorEngine.adjustedTimerSec(10, ChaosMutator.SPEED_PRESSURE))
    }
}

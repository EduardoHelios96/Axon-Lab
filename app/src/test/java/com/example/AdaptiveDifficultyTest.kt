package com.example

import com.example.core.engine.AdaptiveDifficultyEngine
import com.example.core.engine.LabRegistry
import com.example.core.engine.ModuleDifficultyState
import com.example.games.corsi.CorsiSpanEngine
import com.example.games.dualnback.DualNBackEngine
import com.example.games.dualnback.NBackMode
import com.example.games.taskswitch.TaskSwitchEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests for adaptive staircase rules, Task-Switch cost, and Corsi-Span logic.
 */
class AdaptiveDifficultyTest {

    @Test
    fun `dual n-back scales N and evaluates single-channel ramp modes accurately`() {
        val base = ModuleDifficultyState(moduleId = LabRegistry.ID_DUAL_N_BACK, level = 2, nBack = 2)
        assertEquals(3, AdaptiveDifficultyEngine.adaptDualNBack(base, 80.0).nBack)
        assertEquals(1, AdaptiveDifficultyEngine.adaptDualNBack(base, 45.0).nBack)
        assertEquals(2, AdaptiveDifficultyEngine.adaptDualNBack(base, 65.0).nBack)

        val spatialOnlyAcc = DualNBackEngine.computeCombinedAccuracy(
            posHits = 4, posFalseAlarms = 0, posMisses = 0,
            audioHits = 0, audioFalseAlarms = 2, audioMisses = 2,
            mode = NBackMode.SPATIAL
        )
        assertEquals(100.0, spatialOnlyAcc, 1e-9)
    }

    @Test
    fun `speed scan clamps exposure within safe millisecond bounds`() {
        val base = ModuleDifficultyState(moduleId = LabRegistry.ID_SPEED_SCAN, level = 3, exposureMs = 420)
        assertTrue(AdaptiveDifficultyEngine.adaptSpeedScan(base, 85.0).exposureMs < 420)
        assertTrue(AdaptiveDifficultyEngine.adaptSpeedScan(base, 40.0).exposureMs > 420)

        val floor = ModuleDifficultyState(LabRegistry.ID_SPEED_SCAN, level = 8, exposureMs = AdaptiveDifficultyEngine.SPEED_SCAN_MIN_EXPOSURE_MS)
        assertEquals(AdaptiveDifficultyEngine.SPEED_SCAN_MIN_EXPOSURE_MS, AdaptiveDifficultyEngine.adaptSpeedScan(floor, 99.0).exposureMs)
    }

    @Test
    fun `task switch computes switch cost ms accurately`() {
        val repeat = listOf(600, 700, 800) // avg 700ms
        val switch = listOf(900, 1000)     // avg 950ms
        assertEquals(250, TaskSwitchEngine.computeSwitchCostMs(repeat, switch))
        assertNull(TaskSwitchEngine.computeSwitchCostMs(emptyList(), switch))
    }

    @Test
    fun `corsi span applies 2-up 2-down rule clamped between 2 and 9`() {
        val (upSpan, upHits, upMisses) = AdaptiveDifficultyEngine.stepCorsiSpan(3, consecutiveHits = 2, consecutiveMisses = 0)
        assertEquals(4, upSpan)
        assertEquals(0, upHits)
        assertEquals(0, upMisses)

        val (staySpan, stayHits, _) = AdaptiveDifficultyEngine.stepCorsiSpan(4, consecutiveHits = 1, consecutiveMisses = 0)
        assertEquals(4, staySpan)
        assertEquals(1, stayHits)

        val (downSpan, _, downMisses) = AdaptiveDifficultyEngine.stepCorsiSpan(4, consecutiveHits = 0, consecutiveMisses = 2)
        assertEquals(3, downSpan)
        assertEquals(0, downMisses)

        assertEquals(2, AdaptiveDifficultyEngine.stepCorsiSpan(2, 0, 2).first)
        assertEquals(9, AdaptiveDifficultyEngine.stepCorsiSpan(9, 2, 0).first)
    }

    @Test
    fun `corsi backward mode reverses sequence exactly`() {
        val seq = listOf(1, 5, 8, 2)
        assertEquals(listOf(2, 8, 5, 1), CorsiSpanEngine.expectedOrder(seq, backward = true))
        assertEquals(seq, CorsiSpanEngine.expectedOrder(seq, backward = false))
    }
}

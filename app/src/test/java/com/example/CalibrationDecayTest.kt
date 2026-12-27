package com.example

import com.example.core.engine.CalibrationEngine
import com.example.core.engine.CalibrationRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.exp
import kotlin.math.ln

class CalibrationDecayTest {

    private val dayMs = 86_400_000L

    @Test
    fun recentVsSixtyDayOldErrorFollowsExponentialDecay() {
        val nowMs = 100L * dayMs
        val recentCorrect = CalibrationRecord(
            id = "r_new",
            moduleId = "bayes_lab",
            conceptTag = "odds",
            confidence = 1.0,
            correct = true,
            timestampMs = nowMs
        )
        val oldMiss = CalibrationRecord(
            id = "r_old",
            moduleId = "bayes_lab",
            conceptTag = "odds",
            confidence = 1.0,
            correct = false,
            timestampMs = nowMs - (60L * dayMs)
        )
        val records = listOf(recentCorrect, oldMiss)
        val lambda = ln(2.0) / 30.0
        val wNew = 1.0
        val wOld = exp(-lambda * 60.0) // exactly 0.25 at two half-lives
        val expectedWeighted = (wNew * 0.0 + wOld * 1.0) / (wNew + wOld)

        val actualWeighted = CalibrationEngine.weightedBrierScore(records, nowMs = nowMs, halfLifeDays = 30.0)!!
        assertEquals(expectedWeighted, actualWeighted, 1e-9)
        assertEquals(0.2, actualWeighted, 1e-9)
        assertTrue(actualWeighted < CalibrationEngine.brierScore(records)!!)
    }

    @Test
    fun unweightedHelperRemainsBackwardCompatible() {
        val records = listOf(
            CalibrationRecord("a", "boole", "demorgan", 0.9, false, 10L),
            CalibrationRecord("b", "boole", "demorgan", 0.9, true, 20L)
        )
        val summary = CalibrationEngine.summarize(records)
        val expectedRaw = (0.81 + 0.01) / 2.0
        assertEquals(expectedRaw, CalibrationEngine.brierScore(records)!!, 1e-9)
        assertEquals(expectedRaw, summary.brierScore!!, 1e-9)
        assertNull(summary.weightedBrierScore)
        assertEquals(2, summary.sampleCount)
    }

    @Test
    fun emptyRecordsReturnNull() {
        assertNull(CalibrationEngine.weightedBrierScore(emptyList(), nowMs = 1_000L))
    }
}

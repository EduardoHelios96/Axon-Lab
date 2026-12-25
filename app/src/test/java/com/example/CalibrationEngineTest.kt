package com.example

import com.example.core.engine.CalibrationEngine
import com.example.core.engine.CalibrationRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalibrationEngineTest {

    @Test
    fun emptyRecordsReturnNullBrierAndBias() {
        assertNull(CalibrationEngine.brierScore(emptyList()))
        assertNull(CalibrationEngine.calibrationBias(emptyList()))
        assertTrue(CalibrationEngine.extractBlindSpots(emptyList()).isEmpty())
    }

    @Test
    fun brierScorePerfectIsZeroAndChanceBaselineIsQuarter() {
        val perfect = listOf(
            CalibrationRecord("1", "stem_optik_0", "snell", 1.0, true, 100L),
            CalibrationRecord("2", "stem_optik_0", "tir", 1.0, true, 200L)
        )
        assertEquals(0.0, CalibrationEngine.brierScore(perfect) ?: -1.0, 1e-9)

        val baseline = listOf(
            CalibrationRecord("1", "stem_optik_0", "snell", 0.50, true, 100L),
            CalibrationRecord("2", "stem_optik_0", "snell", 0.50, false, 200L)
        )
        assertEquals(0.25, CalibrationEngine.brierScore(baseline) ?: -1.0, 1e-9)
        assertEquals(0.0, CalibrationEngine.calibrationBias(baseline) ?: -1.0, 1e-9)
    }

    @Test
    fun biasSignDistinguishesOverconfidenceFromUnderconfidence() {
        val overconfident = listOf(
            CalibrationRecord("1", "stem_matrix_gen", "det", 0.90, false, 100L),
            CalibrationRecord("2", "stem_matrix_gen", "det", 0.90, false, 200L)
        )
        assertTrue((CalibrationEngine.calibrationBias(overconfident) ?: 0.0) > 0.0)

        val underconfident = listOf(
            CalibrationRecord("1", "stem_matrix_gen", "det", 0.50, true, 100L),
            CalibrationRecord("2", "stem_matrix_gen", "det", 0.60, true, 200L)
        )
        assertTrue((CalibrationEngine.calibrationBias(underconfident) ?: 0.0) < 0.0)
    }

    @Test
    fun blindSpotsFilterHighConfidenceMissesAndRankByPenaltyAndRecency() {
        val records = listOf(
            // Not a blind spot (confidence < 0.80)
            CalibrationRecord("1", "stem_boole", "xor", 0.70, false, 100L),
            // Not a blind spot (correct)
            CalibrationRecord("2", "stem_boole", "and", 1.00, true, 200L),
            // Blind spot with penalty 0.64 (0.8^2)
            CalibrationRecord("3", "stem_optik_0", "tir", 0.80, false, 300L),
            // Higher penalty 1.00 (1.0^2)
            CalibrationRecord("4", "stem_truss_2d", "warren_M1", 1.00, false, 250L),
            // Same max penalty 1.00 but more recent -> ranks #1
            CalibrationRecord("5", "stem_stoich_lab", "combustion", 1.00, false, 500L)
        )
        val spots = CalibrationEngine.extractBlindSpots(records)
        assertEquals(3, spots.size)
        assertEquals("combustion", spots[0].conceptTag)
        assertEquals("warren_M1", spots[1].conceptTag)
        assertEquals("tir", spots[2].conceptTag)
        assertEquals(1.0, spots[0].maxBrierPenalty, 1e-9)
        assertEquals(0.64, spots[2].maxBrierPenalty, 1e-9)
    }

    @Test
    fun reliabilityCurveBucketsIntoFiveBinsWithSparseGuard() {
        val records = listOf(
            CalibrationRecord("1", "m", "a", 0.50, true, 1L),
            CalibrationRecord("2", "m", "a", 0.55, false, 2L),
            CalibrationRecord("3", "m", "a", 0.59, true, 3L), // bin 0 has 3 -> NOT sparse
            CalibrationRecord("4", "m", "a", 0.85, false, 4L) // bin 3 has 1 -> sparse
        )
        val bins = CalibrationEngine.buildReliabilityCurve(records)
        assertEquals(5, bins.size)
        assertEquals("50–59%", bins[0].binLabel)
        assertEquals(3, bins[0].count)
        assertFalse(bins[0].isSparse)
        assertEquals("80–89%", bins[3].binLabel)
        assertEquals(1, bins[3].count)
        assertTrue(bins[3].isSparse)
        assertEquals("90–100%", bins[4].binLabel)
        assertEquals(0, bins[4].count)
        assertTrue(bins[4].isSparse)
    }

    @Test
    fun ringBufferCapsAt200RecordsKeepingMostRecent() {
        var list = emptyList<CalibrationRecord>()
        for (i in 1..210) {
            list = CalibrationEngine.appendRecord(
                list,
                CalibrationRecord("r_$i", "stem_optik_0", "snell", 0.7, true, i.toLong())
            )
        }
        assertEquals(200, list.size)
        assertEquals("r_11", list.first().id)
        assertEquals("r_210", list.last().id)
    }
}

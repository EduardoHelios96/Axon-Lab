package com.example

import com.example.labs.fermi.FermiAccuracyTier
import com.example.labs.fermi.FermiEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FermiEngineTest {

    @Test
    fun logErrorComputesExactMagnitudeAndGuardsNonPositive() {
        assertNull(FermiEngine.logError(0.0, 100.0))
        assertNull(FermiEngine.logError(-5.0, 100.0))
        assertNull(FermiEngine.logError(10.0, 0.0))

        val e = FermiEngine.logError(200.0, 100.0)
        assertNotNull(e)
        assertEquals(0.30103, e!!, 1e-4)
        assertEquals(FermiAccuracyTier.TIGHT, FermiEngine.classifyLogError(0.29))
        assertEquals(FermiAccuracyTier.CLOSE, FermiEngine.classifyLogError(0.5))
        assertEquals(FermiAccuracyTier.WITHIN_OOM, FermiEngine.classifyLogError(0.95))
        assertEquals(FermiAccuracyTier.MISS, FermiEngine.classifyLogError(1.2))
    }

    @Test
    fun winklerScoreInsideAndOutsideBoundsMatchesExactFormula() {
        // Inside [10^2, 10^4] -> x=3 inside [2,4], width = 2.0, penalty = 0
        val inside = FermiEngine.evaluateInterval(100.0, 10_000.0, 1_000.0, confidenceP = 0.80)
        assertTrue(inside.hitInterval)
        assertEquals(0.20, inside.alpha, 1e-9)
        assertEquals(2.0, inside.winklerScoreLog10, 1e-9)

        // Outside high: [10^2, 10^3], ref=10^4 -> width=1.0, alpha=0.20 -> penalty = (2/0.2)*(4-3)=10 -> total=11.0
        val miss80 = FermiEngine.evaluateInterval(100.0, 1_000.0, 10_000.0, confidenceP = 0.80)
        assertFalse(miss80.hitInterval)
        assertEquals(11.0, miss80.winklerScoreLog10, 1e-9)

        // Outside low at p=0.90 (alpha=0.10): [10^3, 10^4], ref=10^2 -> width=1.0, penalty=(2/0.1)*(3-2)=20 -> total=21.0
        val miss90 = FermiEngine.evaluateInterval(1_000.0, 10_000.0, 100.0, confidenceP = 0.90)
        assertFalse(miss90.hitInterval)
        assertEquals(0.10, miss90.alpha, 1e-9)
        assertEquals(21.0, miss90.winklerScoreLog10, 1e-9)
    }

    @Test
    fun siDimensionalCheckerDetectsMatchesAndMismatches() {
        val byId = FermiEngine.DIMENSIONAL_PRESETS.associateBy { it.id }
        assertTrue(byId["ke"]!!.isConsistent)
        assertTrue(byId["power"]!!.isConsistent)
        assertTrue(byId["press"]!!.isConsistent)
        assertTrue(byId["ohm"]!!.isConsistent)
        assertFalse(byId["bad_ke"]!!.isConsistent)
        assertFalse(byId["bad_p"]!!.isConsistent)
        assertTrue(FermiEngine.CASE_BANK.size >= 24)
    }
}

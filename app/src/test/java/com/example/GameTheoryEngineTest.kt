package com.example

import com.example.labs.gametheory.CellCoord
import com.example.labs.gametheory.GameMatrix
import com.example.labs.gametheory.GameTheoryEngine
import com.example.labs.gametheory.IteratedStrategy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameTheoryEngineTest {

    @Test
    fun prisonersDilemmaHasDominantDefectSinglePsneAndNonParetoNe() {
        val sol = GameTheoryEngine.solve(GameTheoryEngine.PRISONERS_DILEMMA)
        assertTrue(sol.dominance.row2DominatesRow1)
        assertTrue(sol.dominance.col2DominatesCol1)
        assertEquals(CellCoord(1, 1), sol.dominance.survivingCell)
        assertEquals(listOf(CellCoord(1, 1)), sol.pureNashEquilibria)
        assertNull(sol.mixedNash)
        assertTrue(CellCoord(0, 0) in sol.paretoOptimalCells)
        assertTrue(CellCoord(1, 1) !in sol.paretoOptimalCells)
    }

    @Test
    fun matchingPenniesHasNoPsneAndExactHalfHalfMsne() {
        val sol = GameTheoryEngine.solve(GameTheoryEngine.MATCHING_PENNIES)
        assertTrue(sol.pureNashEquilibria.isEmpty())
        val msne = sol.mixedNash
        assertNotNull(msne)
        assertEquals(0.5, msne!!.pRow1, 1e-9)
        assertEquals(0.5, msne.qCol1, 1e-9)
        assertEquals(0.0, msne.rowExpectedPayoff, 1e-9)
        assertEquals(0.0, msne.colExpectedPayoff, 1e-9)
    }

    @Test
    fun asymmetricHawkDoveMsneSatisfiesExactIndifferenceEquations() {
        // Asymmetric payoffs so A != B^T; verifies p* uses B and q* uses A!
        val asym = GameMatrix(
            id = "asym_hd",
            nameEs = "HD Asim",
            nameEn = "Asym HD",
            rowLabels = "H" to "D",
            colLabels = "H" to "D",
            a11 = -2.0, a12 = 6.0, a21 = 0.0, a22 = 3.0,
            b11 = -1.0, b12 = 0.0, b21 = 5.0, b22 = 2.0
        )
        val msne = GameTheoryEngine.findMixedNashEquilibrium(asym)
        assertNotNull(msne)
        val p = msne!!.pRow1
        val q = msne.qCol1

        // Row indifferent given q: a11*q + a12*(1-q) == a21*q + a22*(1-q)
        val rowR1 = asym.a11 * q + asym.a12 * (1.0 - q)
        val rowR2 = asym.a21 * q + asym.a22 * (1.0 - q)
        assertEquals(rowR1, rowR2, 1e-9)

        // Col indifferent given p: b11*p + b21*(1-p) == b12*p + b22*(1-p)
        val colC1 = asym.b11 * p + asym.b21 * (1.0 - p)
        val colC2 = asym.b12 * p + asym.b22 * (1.0 - p)
        assertEquals(colC1, colC2, 1e-9)
    }

    @Test
    fun titForTatVsAlwaysDefectComputesExactCumulativePayoffs() {
        // 10 rounds, noise=0: R1=(C,D)->(0,5), R2..R10=(D,D)->(1,1) each
        // Totals: P1 = 0 + 9*1 = 9, P2 = 5 + 9*1 = 14
        val res = GameTheoryEngine.simulateIteratedMatch(
            playerStrategy = IteratedStrategy.TIT_FOR_TAT,
            opponentStrategy = IteratedStrategy.ALWAYS_DEFECT,
            rounds = 10,
            noiseRate = 0.0,
            seed = 7L
        )
        assertEquals(10, res.rounds.size)
        assertEquals(9, res.playerTotal)
        assertEquals(14, res.opponentTotal)
    }
}

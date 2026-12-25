package com.example

import com.example.labs.stoich.StoichEngine
import com.example.labs.stoich.StoichStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StoichEngineTest {

    @Test
    fun `formula parser resolves nested parentheses and polyatomic subscripts`() {
        assertEquals(mapOf("Ca" to 1, "O" to 2, "H" to 2), StoichEngine.parseFormula("Ca(OH)2"))
        assertEquals(mapOf("Al" to 2, "S" to 3, "O" to 12), StoichEngine.parseFormula("Al2(SO4)3"))
        assertEquals(mapOf("Ca" to 3, "P" to 2, "O" to 8), StoichEngine.parseFormula("Ca3(PO4)2"))
        assertEquals(mapOf("C" to 2, "H" to 6, "O" to 1), StoichEngine.parseFormula("C2H5OH"))
        assertEquals(mapOf("Fe" to 1, "N" to 3, "O" to 9), StoichEngine.parseFormula("Fe[NO3]3"))
    }

    @Test
    fun `all 22 curated equations balance exactly with GCD equal to 1`() {
        assertTrue("Expected >= 20 equations", StoichEngine.equations.size >= 20)
        StoichEngine.equations.forEach { eq ->
            val eval = StoichEngine.evaluate(eq, eq.solution)
            assertEquals("Equation ${eq.id} failed exact balance", StoichStatus.BALANCED_EXACT, eval.status)
            assertEquals("Equation ${eq.id} GCD must be 1", 1, eval.gcdOfCoefficients)
            assertTrue("Equation ${eq.id} elements must all balance", eval.elementBalances.all { it.isBalanced })
        }
    }

    @Test
    fun `doubled water synthesis is flagged as valid but not reduced`() {
        val h2o = StoichEngine.equations.first { it.id == "h2_o2" }
        val doubled = StoichEngine.evaluate(h2o, listOf(4, 2, 4))
        assertEquals(StoichStatus.VALID_NOT_REDUCED, doubled.status)
        assertEquals(2, doubled.gcdOfCoefficients)
        assertTrue(doubled.elementBalances.all { it.isBalanced })
        assertTrue(doubled.hintEn.contains("2"))
    }

    @Test
    fun `unbalanced equation reports mismatch element and conservation failure`() {
        val h2o = StoichEngine.equations.first { it.id == "h2_o2" }
        val eval = StoichEngine.evaluate(h2o, listOf(1, 1, 1))
        assertEquals(StoichStatus.UNBALANCED, eval.status)
        assertTrue(eval.elementBalances.any { !it.isBalanced && it.symbol == "O" })
    }
}

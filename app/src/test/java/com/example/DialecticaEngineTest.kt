package com.example

import com.example.labs.dialectica.DialecticaEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DialecticaEngineTest {

    @Test
    fun modusTollensIsValidAcrossAllRows() {
        val mt = DialecticaEngine.FORMAL_PRESETS.first { it.id == "mt" }
        val res = DialecticaEngine.solveValidity(mt)
        assertEquals(4, res.rows.size)
        assertTrue(res.isValid)
        assertNull(res.counterexampleRow)
    }

    @Test
    fun affirmingConsequentAndDenyingAntecedentYieldCounterexample() {
        val ac = DialecticaEngine.FORMAL_PRESETS.first { it.id == "ac" }
        val acRes = DialecticaEngine.solveValidity(ac)
        assertFalse(acRes.isValid)
        assertNotNull(acRes.counterexampleRow)
        assertEquals(false, acRes.counterexampleRow!!.valuation["P"])
        assertEquals(true, acRes.counterexampleRow!!.valuation["Q"])

        val da = DialecticaEngine.FORMAL_PRESETS.first { it.id == "da" }
        val daRes = DialecticaEngine.solveValidity(da)
        assertFalse(daRes.isValid)
        assertNotNull(daRes.counterexampleRow)

        val hs = DialecticaEngine.FORMAL_PRESETS.first { it.id == "hs" }
        val hsRes = DialecticaEngine.solveValidity(hs)
        assertEquals(8, hsRes.rows.size)
        assertTrue(hsRes.isValid)
    }

    @Test
    fun excerptBankHasBilingualParityAndSteelManControls() {
        assertTrue(DialecticaEngine.EXCERPT_BANK.size >= 24)
        val validControls = DialecticaEngine.EXCERPT_BANK.filter { it.isValid }
        assertTrue(validControls.size >= 4)

        DialecticaEngine.EXCERPT_BANK.forEach { ex ->
            assertTrue(ex.textEs.isNotBlank() && ex.textEn.isNotBlank())
            assertTrue(ex.refutationEs.isNotBlank() && ex.refutationEn.isNotBlank())
            assertTrue(ex.domainEs.isNotBlank() && ex.domainEn.isNotBlank())
        }

        val exam = DialecticaEngine.generateExamSet(count = 5, seed = 11L)
        assertTrue(exam.any { it.isCorrectValid })
    }
}

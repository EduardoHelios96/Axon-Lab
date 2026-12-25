package com.example

import com.example.labs.ach.AchDomain
import com.example.labs.ach.AchEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AchEngineTest {

    @Test
    fun falsificationRankingBeatsConfirmationCountAndFlagsBiasGap() {
        val c = AchEngine.generateCase(AchDomain.FORENSIC, seed = 42L)
        val eval = AchEngine.evaluate(c)
        val survivor = eval.rankedHypotheses.first()
        val topConfirmed = eval.rankedHypotheses.first { it.index == eval.topConfirmedHypothesisIndex }

        // Survivor has strictly lower inconsistency score than most-confirmed hypothesis
        assertTrue(eval.confirmationBiasGap)
        assertTrue(survivor.inconsistencyScore < topConfirmed.inconsistencyScore)
        assertTrue(topConfirmed.confirmationCount > survivor.confirmationCount)
    }

    @Test
    fun zeroDiagnosticityRowsAreDetectedAndCaseGenerationIsDeterministic() {
        val c1 = AchEngine.generateCase(AchDomain.FORENSIC, seed = 99L)
        val c2 = AchEngine.generateCase(AchDomain.FORENSIC, seed = 99L)
        assertEquals(c1, c2)

        val eval = AchEngine.evaluate(c1)
        assertTrue(eval.nonDiagnosticIndices.size >= 2)
        eval.nonDiagnosticIndices.forEach { idx ->
            assertEquals(0, eval.evidenceDiagnosticity[idx].spread)
            assertTrue(eval.evidenceDiagnosticity[idx].isNonDiagnostic)
        }
        val mostDiag = eval.evidenceDiagnosticity[eval.mostDiagnosticEvidenceIndex]
        assertEquals(2, mostDiag.spread)
    }

    @Test
    fun examSetCoversBothPromptTypesAndAllDomains() {
        val set = AchEngine.generateExamSet(count = 4, seed = 7L)
        assertEquals(4, set.size)
        assertEquals(4, set.map { it.achCase.domain }.toSet().size)
        assertEquals(2, set.map { it.promptType }.toSet().size)
    }
}

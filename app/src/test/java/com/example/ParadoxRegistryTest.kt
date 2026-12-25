package com.example

import com.example.core.engine.ParadoxRegistry
import com.example.core.engine.StemLabId
import com.example.core.engine.StemLabProgress
import com.example.core.engine.StemMasteryTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.asin
import kotlin.math.sin

class ParadoxRegistryTest {

    @Test
    fun registryContainsExactlyOneParadoxPerLabWithBilingualCopy() {
        assertEquals(StemLabId.entries.size, ParadoxRegistry.challenges.size)
        val seenLabs = mutableSetOf<StemLabId>()

        for (lab in StemLabId.entries) {
            val challenge = ParadoxRegistry.forLab(lab)
            assertNotNull("Missing paradox challenge for $lab", challenge)
            challenge!!
            assertTrue("Duplicate challenge for $lab", seenLabs.add(challenge.labId))
            assertTrue("conceptTag prefix mismatch", challenge.conceptTag.startsWith("paradox_"))
            assertTrue("Blank titleEs for $lab", challenge.titleEs.isNotBlank())
            assertTrue("Blank titleEn for $lab", challenge.titleEn.isNotBlank())
            assertTrue("Blank promptEs for $lab", challenge.promptEs.isNotBlank())
            assertTrue("Blank promptEn for $lab", challenge.promptEn.isNotBlank())
            assertEquals("Option count mismatch ES/EN for $lab", challenge.optionsEs.size, challenge.optionsEn.size)
            assertTrue("At least 2 options required for $lab", challenge.optionsEs.size >= 2)
            assertTrue("Invalid correctOptionIndex for $lab", challenge.correctOptionIndex in challenge.optionsEs.indices)
            assertTrue("Blank proofEs for $lab", challenge.proofEs.isNotBlank())
            assertTrue("Blank proofEn for $lab", challenge.proofEn.isNotBlank())
        }

        val physio = ParadoxRegistry.forLab(StemLabId.PHYSIO)!!
        assertNotNull("PHYSIO paradox must include ES disclaimer", physio.disclaimerEs)
        assertNotNull("PHYSIO paradox must include EN disclaimer", physio.disclaimerEn)
    }

    @Test
    fun simpsonsParadoxReversesInAggregate() {
        val s = ParadoxRegistry.simpsonsExample
        assertTrue(s.aMildRate > s.bMildRate)
        assertTrue(s.aSevereRate > s.bSevereRate)
        assertTrue(s.bAggRate > s.aAggRate)
        assertTrue(s.isReversal)
        assertEquals(29.0 / 110.0, s.aAggRate, 1e-6)
        assertEquals(81.0 / 110.0, s.bAggRate, 1e-6)
    }

    @Test
    fun braessWardropDelayWorsensFrom65To80() {
        val res = ParadoxRegistry.braessWardropDelay(4000.0)
        assertEquals(65.0, res.delayWithoutBridge, 1e-6)
        assertEquals(80.0, res.delayWithBridge, 1e-6)
        assertTrue(res.delayWithBridge > res.delayWithoutBridge)
    }

    @Test
    fun brewsterPlusRefractedEqualsNinetyDegrees() {
        val n1 = 1.0003
        val n2 = 1.52
        val thetaB = ParadoxRegistry.brewsterAngleDeg(n1, n2)
        val thetaT = Math.toDegrees(asin((n1 / n2) * sin(Math.toRadians(thetaB))))
        assertEquals(90.0, thetaB + thetaT, 1e-6)
    }

    @Test
    fun defectiveMatrixNullityIsOne() {
        assertEquals(1, ParadoxRegistry.defectiveMatrixNullity())
    }

    @Test
    fun physioDeltaDeltaRatioMatchesTripleDisorderCase() {
        // Na=140, Cl=92, HCO3=18 -> AG=30, deltaAG=18, deltaHCO3=6 -> ratio=3.0
        val ratio = ParadoxRegistry.deltaDeltaRatio(na = 140.0, cl = 92.0, hco3 = 18.0)
        assertEquals(3.0, ratio, 1e-6)
    }

    @Test
    fun birthdayThresholdAndBenfordLeadingDigitOne() {
        assertTrue("Expected P(22) < 0.5", ParadoxRegistry.birthdayCollisionProb(22) < 0.5)
        assertTrue("Expected P(23) > 0.5", ParadoxRegistry.birthdayCollisionProb(23) > 0.5)
        assertEquals(0.30103, ParadoxRegistry.benfordProb(1), 1e-4)
    }

    @Test
    fun xorViaFourNandsMatchesAllTruthTableRows() {
        val booleans = listOf(false, true)
        for (a in booleans) {
            for (b in booleans) {
                assertEquals("Failed for ($a, $b)", a xor b, ParadoxRegistry.xorViaFourNands(a, b))
            }
        }
    }

    @Test
    fun unlockGateEnforces85PercentMasteryAndDevOverride() {
        val none = StemLabProgress(
            labId = StemLabId.BAYES,
            examSessions = 0,
            totalAttempts = 0,
            totalCorrect = 0,
            bestStreak = 0,
            avgSolveMs = 0L,
            accuracyPercent = 0.0,
            masteryTier = StemMasteryTier.NOVICE
        )
        val below = StemLabProgress(
            labId = StemLabId.BAYES,
            examSessions = 3,
            totalAttempts = 20,
            totalCorrect = 16,
            bestStreak = 5,
            avgSolveMs = 2_000L,
            accuracyPercent = 84.9,
            masteryTier = StemMasteryTier.PROFICIENT
        )
        val exact = StemLabProgress(
            labId = StemLabId.BAYES,
            examSessions = 3,
            totalAttempts = 20,
            totalCorrect = 17,
            bestStreak = 6,
            avgSolveMs = 2_000L,
            accuracyPercent = 85.0,
            masteryTier = StemMasteryTier.EXPERT
        )

        assertFalse(ParadoxRegistry.isUnlocked(null, sandboxDevOverride = false))
        assertFalse(ParadoxRegistry.isUnlocked(none, sandboxDevOverride = false))
        assertFalse(ParadoxRegistry.isUnlocked(below, sandboxDevOverride = false))
        assertTrue(ParadoxRegistry.isUnlocked(exact, sandboxDevOverride = false))
        assertTrue(ParadoxRegistry.isUnlocked(none, sandboxDevOverride = true))
        assertTrue(ParadoxRegistry.isUnlocked(null, sandboxDevOverride = true))
    }
}

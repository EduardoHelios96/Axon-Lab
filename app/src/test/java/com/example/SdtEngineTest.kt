package com.example

import com.example.core.engine.CognitiveDomain
import com.example.core.engine.SdtBias
import com.example.core.engine.SdtEngine
import com.example.core.engine.SessionResult
import com.example.core.engine.StateSchemaMigrator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SdtEngineTest {

    @Test
    fun inverseNormalCdf_matchesStandardNormalAnchors() {
        assertEquals(0.0, SdtEngine.inverseNormalCdf(0.5), 1e-3)
        assertEquals(1.0, SdtEngine.inverseNormalCdf(0.8413447), 1e-3)
        assertEquals(2.0, SdtEngine.inverseNormalCdf(0.9772499), 1e-3)
        assertEquals(-2.0, SdtEngine.inverseNormalCdf(0.0227501), 1e-3)
    }

    @Test
    fun inverseNormalCdf_clampsExtremeInputsAndStaysFinite() {
        assertTrue(SdtEngine.inverseNormalCdf(0.0).isFinite())
        assertTrue(SdtEngine.inverseNormalCdf(1.0).isFinite())
        assertTrue(SdtEngine.inverseNormalCdf(-5.0).isFinite())
        assertTrue(SdtEngine.inverseNormalCdf(9.0).isFinite())
        assertEquals(0.0, SdtEngine.inverseNormalCdf(Double.NaN), 1e-6)
    }

    @Test
    fun compute_symmetricLargeSample_yieldsZeroCriterionAndExpectedDPrime() {
        val res = SdtEngine.compute(
            hits = 800,
            misses = 200,
            falseAlarms = 200,
            correctRejections = 800,
            isSpanish = true
        )
        assertTrue(res.isValid)
        assertEquals(0.0, res.criterion, 0.02)
        assertEquals(1.68, res.dPrime, 0.05)
        assertEquals(SdtBias.NEUTRAL, res.bias)
    }

    @Test
    fun compute_liberalSpamProfile_isFiniteNearZeroDPrimeAndNegativeCriterion() {
        val sym = SdtEngine.compute(
            hits = 10,
            misses = 0,
            falseAlarms = 10,
            correctRejections = 0,
            isSpanish = false
        )
        assertTrue(sym.isValid)
        assertTrue(sym.dPrime.isFinite())
        assertTrue(sym.criterion.isFinite())
        assertEquals(0.0, sym.dPrime, 1e-6)
        assertTrue("Expected liberal criterion < -0.25, got ${sym.criterion}", sym.criterion < -0.25)
        assertEquals(SdtBias.LIBERAL, sym.bias)
        assertEquals("Liberal / Impulsive", sym.biasLabel)

        val asym = SdtEngine.compute(hits = 10, misses = 0, falseAlarms = 20, correctRejections = 0, isSpanish = false)
        assertTrue(asym.dPrime.isFinite())
        assertTrue(asym.criterion < -0.25)
        assertEquals(SdtBias.LIBERAL, asym.bias)
    }

    @Test
    fun compute_conservativeZeroResponseProfile_isFiniteNearZeroDPrimeAndPositiveCriterion() {
        val sym = SdtEngine.compute(
            hits = 0,
            misses = 10,
            falseAlarms = 0,
            correctRejections = 10,
            isSpanish = true
        )
        assertTrue(sym.isValid)
        assertTrue(sym.dPrime.isFinite())
        assertTrue(sym.criterion.isFinite())
        assertEquals(0.0, sym.dPrime, 1e-6)
        assertTrue("Expected conservative criterion > 0.25, got ${sym.criterion}", sym.criterion > 0.25)
        assertEquals(SdtBias.CONSERVATIVE, sym.bias)
        assertEquals("Conservador / Cauto", sym.biasLabel)

        val asym = SdtEngine.compute(hits = 0, misses = 10, falseAlarms = 0, correctRejections = 20, isSpanish = true)
        assertTrue(asym.dPrime.isFinite())
        assertTrue(asym.criterion > 0.25)
        assertEquals(SdtBias.CONSERVATIVE, asym.bias)
    }

    @Test
    fun compute_requiresAtLeastOneTargetAndOneNonTarget() {
        assertFalse(SdtEngine.compute(0, 0, 5, 5).isValid)
        assertFalse(SdtEngine.compute(5, 5, 0, 0).isValid)
    }

    @Test
    fun fromSession_andMigrator_preserveAdditiveSdtCountsBackCompatibly() {
        val legacySession = SessionResult(
            moduleId = "dual_n_back",
            domain = CognitiveDomain.WORKING_MEMORY,
            timestampMs = 1L,
            durationSec = 60,
            rawScorePercent = 70.0,
            accuracyPercent = 70.0,
            meanReactionMs = 520,
            interferenceMs = null,
            startLevel = 2,
            endLevel = 2,
            trialsCompleted = 18,
            correctTrials = 13
        )
        assertNull(SdtEngine.fromSession(legacySession))

        val sdtSession = legacySession.copy(hits = 5, misses = 1, falseAlarms = 2, correctRejections = 10)
        val extracted = SdtEngine.fromSession(sdtSession, isSpanish = false)
        assertNotNull(extracted)
        assertTrue(extracted!!.isValid)

        val migrated = StateSchemaMigrator.migrate(
            rawVersion = 2,
            snapshotMap = mapOf(
                "sessions" to listOf(
                    mapOf(
                        "moduleId" to "dual_n_back",
                        "domain" to CognitiveDomain.WORKING_MEMORY.id,
                        "ts" to 100L,
                        "dur" to 60,
                        "raw" to 78.0,
                        "acc" to 80.0,
                        "sl" to 2,
                        "el" to 3,
                        "tc" to 20,
                        "ct" to 16,
                        "h" to 5,
                        "m" to 1,
                        "fa" to 2,
                        "cr" to 12
                    ),
                    mapOf(
                        "moduleId" to "flanker_stroop",
                        "domain" to CognitiveDomain.INHIBITORY_CONTROL.id,
                        "ts" to 200L,
                        "dur" to 60,
                        "raw" to 85.0,
                        "acc" to 90.0,
                        "sl" to 1,
                        "el" to 2,
                        "tc" to 25,
                        "ct" to 22
                    )
                )
            )
        )
        assertEquals(2, migrated.sessions.size)
        assertEquals(5, migrated.sessions[0].hits)
        assertEquals(1, migrated.sessions[0].misses)
        assertEquals(2, migrated.sessions[0].falseAlarms)
        assertEquals(12, migrated.sessions[0].correctRejections)
        assertNull(migrated.sessions[1].hits)
    }
}

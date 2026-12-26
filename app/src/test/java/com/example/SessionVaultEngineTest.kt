package com.example

import com.example.core.engine.CalibrationRecord
import com.example.core.engine.CognitiveDomain
import com.example.core.engine.SessionResult
import com.example.core.engine.SessionVaultEngine
import com.example.core.engine.VaultEntryKind
import com.example.core.engine.VaultFilter
import com.example.core.engine.VaultSort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionVaultEngineTest {

    private fun sampleData(): Pair<List<SessionResult>, List<CalibrationRecord>> {
        val sessions = listOf(
            SessionResult(
                moduleId = "dualnback",
                domain = CognitiveDomain.WORKING_MEMORY,
                timestampMs = 100L,
                durationSec = 60,
                rawScorePercent = 80.0,
                accuracyPercent = 82.0,
                meanReactionMs = 420,
                interferenceMs = null,
                startLevel = 2,
                endLevel = 2,
                trialsCompleted = 20,
                correctTrials = 16
            ),
            SessionResult(
                moduleId = "flanker",
                domain = CognitiveDomain.INHIBITORY_CONTROL,
                timestampMs = 200L,
                durationSec = 60,
                rawScorePercent = 88.0,
                accuracyPercent = 91.0,
                meanReactionMs = 690,
                interferenceMs = 45,
                startLevel = 2,
                endLevel = 3,
                trialsCompleted = 24,
                correctTrials = 22
            )
        )
        val calibrations = listOf(
            CalibrationRecord(
                id = "cal_1",
                moduleId = "stem_bayes_lab",
                conceptTag = "base_rate",
                confidence = 0.90,
                correct = false, // blind spot! Brier = 0.81
                timestampMs = 300L,
                replaySeed = 999L
            ),
            CalibrationRecord(
                id = "cal_2",
                moduleId = "stem_optik_0",
                conceptTag = "snell_tir",
                confidence = 0.70,
                correct = true, // Brier = 0.09
                timestampMs = 400L,
                replaySeed = null
            ),
            CalibrationRecord(
                id = "cal_3",
                moduleId = "stem_truss_2d",
                conceptTag = "equilibrium",
                confidence = 0.95,
                correct = false, // blind spot! Brier = 0.9025
                timestampMs = 150L,
                replaySeed = 12345L
            )
        )
        return sessions to calibrations
    }

    @Test
    fun filterByKindAndBlindSpot() {
        val (sessions, calibrations) = sampleData()
        val entries = SessionVaultEngine.buildEntries(sessions, calibrations)
        assertEquals(5, entries.size)

        val cog = SessionVaultEngine.filterAndSort(entries, VaultFilter.COGNITIVE, "", VaultSort.NEWEST)
        assertEquals(2, cog.size)
        assertTrue(cog.all { it.kind == VaultEntryKind.COGNITIVE })
        assertNull(cog.first().replaySeed)

        val stem = SessionVaultEngine.filterAndSort(entries, VaultFilter.STEM, "", VaultSort.NEWEST)
        assertEquals(3, stem.size)
        assertTrue(stem.all { it.kind == VaultEntryKind.STEM })

        val blindSpots = SessionVaultEngine.filterAndSort(entries, VaultFilter.BLIND_SPOT, "", VaultSort.WORST_BRIER)
        assertEquals(2, blindSpots.size)
        assertEquals("stem_truss_2d", blindSpots[0].moduleId)
        assertEquals("stem_bayes_lab", blindSpots[1].moduleId)
    }

    @Test
    fun searchCaseInsensitiveOverModuleIdAndConceptTag() {
        val (sessions, calibrations) = sampleData()
        val entries = SessionVaultEngine.buildEntries(sessions, calibrations)

        val byConcept = SessionVaultEngine.filterAndSort(entries, VaultFilter.ALL, "BASE_RATE", VaultSort.NEWEST)
        assertEquals(1, byConcept.size)
        assertEquals("stem_bayes_lab", byConcept[0].moduleId)
        assertEquals(999L, byConcept[0].replaySeed)

        val byModule = SessionVaultEngine.filterAndSort(entries, VaultFilter.ALL, "FlAnKeR", VaultSort.NEWEST)
        assertEquals(1, byModule.size)
        assertEquals("flanker", byModule[0].moduleId)
    }

    @Test
    fun sortOrdersAndNullReplaySeedSafety() {
        val (sessions, calibrations) = sampleData()
        val entries = SessionVaultEngine.buildEntries(sessions, calibrations)

        val newest = SessionVaultEngine.filterAndSort(entries, VaultFilter.ALL, "", VaultSort.NEWEST)
        assertEquals(400L, newest.first().timestampMs)
        assertNull(newest.first().replaySeed)

        val worstBrier = SessionVaultEngine.filterAndSort(entries, VaultFilter.ALL, "", VaultSort.WORST_BRIER)
        assertEquals("stem_truss_2d", worstBrier[0].moduleId)
        assertEquals("stem_bayes_lab", worstBrier[1].moduleId)
        assertEquals("stem_optik_0", worstBrier[2].moduleId)

        val slowestRt = SessionVaultEngine.filterAndSort(entries, VaultFilter.ALL, "", VaultSort.SLOWEST_RT)
        assertEquals("flanker", slowestRt[0].moduleId)
        assertEquals("dualnback", slowestRt[1].moduleId)
    }
}

package com.example

import com.example.core.engine.CalibrationRecord
import com.example.core.engine.LabCategory
import com.example.core.engine.LabSortMode
import com.example.core.engine.LabStatus
import com.example.core.engine.LabsFilterEngine
import com.example.core.engine.MasteryState
import com.example.core.engine.StemLabId
import com.example.core.engine.StemLabProgress
import com.example.core.engine.StemMasteryTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LabsFilterEngineTest {

    private fun progress(labId: StemLabId, sessions: Int, accuracy: Double) = StemLabProgress(
        labId = labId,
        examSessions = sessions,
        totalAttempts = sessions * 5,
        totalCorrect = ((sessions * 5) * accuracy / 100.0).toInt(),
        bestStreak = if (sessions > 0) 3 else 0,
        avgSolveMs = 2_500L,
        accuracyPercent = accuracy,
        masteryTier = StemMasteryTier.PROFICIENT
    )

    @Test
    fun allElevenLabsHaveValidCategoriesAndMultiTagBayesMapping() {
        for (lab in StemLabId.entries) {
            val cats = LabsFilterEngine.categoriesFor(lab)
            assertTrue("Lab $lab must have at least one category", cats.isNotEmpty())
        }

        val bayesCats = LabsFilterEngine.categoriesFor(StemLabId.BAYES)
        assertTrue(LabCategory.BIO_MED in bayesCats)
        assertTrue(LabCategory.LOGIC_STRATEGY in bayesCats)
        assertFalse(LabCategory.SCI_ENG in bayesCats)

        val items = LabsFilterEngine.buildItems(emptyList(), emptyMap(), emptyList(), nowMs = 1_000_000L)
        assertEquals(15, items.size)

        val sciEng = LabsFilterEngine.filterAndSort(items, LabCategory.SCI_ENG, false, LabSortMode.ALPHA)
        assertEquals(
            setOf(
                StemLabId.BOOLE, StemLabId.OPTIK, StemLabId.MATRIX, StemLabId.STOICH,
                StemLabId.TRUSS, StemLabId.FERMI, StemLabId.SHANNON, StemLabId.GRAPH,
                StemLabId.DYN_SYS, StemLabId.SIGNALS
            ),
            sciEng.map { it.labId }.toSet()
        )
        val bioMed = LabsFilterEngine.filterAndSort(items, LabCategory.BIO_MED, false, LabSortMode.ALPHA)
        assertEquals(setOf(StemLabId.PHYSIO, StemLabId.BAYES), bioMed.map { it.labId }.toSet())

        val logicStrat = LabsFilterEngine.filterAndSort(items, LabCategory.LOGIC_STRATEGY, false, LabSortMode.ALPHA)
        assertEquals(
            setOf(
                StemLabId.BOOLE, StemLabId.BAYES, StemLabId.GAME_THEORY, StemLabId.ACH,
                StemLabId.DIALECTICA, StemLabId.FERMI, StemLabId.SHANNON, StemLabId.GRAPH
            ),
            logicStrat.map { it.labId }.toSet()
        )
    }

    @Test
    fun hideRetiredExcludesRetiredLabsAndPreservesOthers() {
        val nowMs = 10_000_000_000L
        val mastery = mapOf(
            "${StemLabId.OPTIK.registryId}::snell" to MasteryState(
                moduleId = StemLabId.OPTIK.registryId,
                conceptTag = "snell",
                stepIndex = 2,
                intervalDays = 21,
                nextReviewAtMs = nowMs + 86_400_000L * 21,
                lastUpdatedMs = nowMs - 10_000L
            )
        )
        val items = LabsFilterEngine.buildItems(emptyList(), mastery, emptyList(), nowMs)
        val optik = items.first { it.labId == StemLabId.OPTIK }
        assertEquals(LabStatus.RETIRED, optik.status)
        assertEquals(21, optik.retiredDays)

        val visible = LabsFilterEngine.filterAndSort(items, LabCategory.ALL, hideRetired = true, sortMode = LabSortMode.PRIORITY)
        assertEquals(14, visible.size)
        assertFalse(visible.any { it.labId == StemLabId.OPTIK })
    }

    @Test
    fun prioritySortingPlacesBlindSpotBeforeDueBeforeActiveBeforeRetired() {
        val nowMs = 10_000_000_000L
        val cal = listOf(
            CalibrationRecord(
                id = "c1",
                moduleId = StemLabId.BAYES.registryId,
                conceptTag = "posterior",
                confidence = 0.90,
                correct = false,
                timestampMs = nowMs - 5_000L
            )
        )
        val mastery = mapOf(
            "${StemLabId.TRUSS.registryId}::joints" to MasteryState(
                moduleId = StemLabId.TRUSS.registryId,
                conceptTag = "joints",
                stepIndex = 1,
                intervalDays = 7,
                nextReviewAtMs = nowMs - 1_000L, // overdue -> DUE
                lastUpdatedMs = nowMs - 900_000L
            ),
            "${StemLabId.BOOLE.registryId}::xor" to MasteryState(
                moduleId = StemLabId.BOOLE.registryId,
                conceptTag = "xor",
                stepIndex = 1,
                intervalDays = 7,
                nextReviewAtMs = nowMs + 86_400_000L * 7, // retired
                lastUpdatedMs = nowMs - 1_000L
            )
        )
        val prog = listOf(
            progress(StemLabId.BOOLE, sessions = 3, accuracy = 92.0),
            progress(StemLabId.OPTIK, sessions = 2, accuracy = 86.0)
        )
        val items = LabsFilterEngine.buildItems(prog, mastery, cal, nowMs)
        val sorted = LabsFilterEngine.filterAndSort(items, LabCategory.ALL, hideRetired = false, sortMode = LabSortMode.PRIORITY)

        assertEquals(StemLabId.BAYES, sorted.first().labId)
        assertEquals(LabStatus.BLIND_SPOT, sorted.first().status)
        assertEquals(StemLabId.TRUSS, sorted[1].labId)
        assertEquals(LabStatus.DUE, sorted[1].status)
        assertEquals(StemLabId.BOOLE, sorted.last().labId)
        assertEquals(LabStatus.RETIRED, sorted.last().status)

        val optikItem = items.first { it.labId == StemLabId.OPTIK }
        assertTrue(optikItem.paradoxReady)
        assertTrue(optikItem.mutatorActive)
    }
}

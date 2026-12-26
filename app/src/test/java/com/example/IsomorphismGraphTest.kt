package com.example

import com.example.core.engine.IsomorphismGraph
import com.example.core.engine.IsomorphismStatus
import com.example.core.engine.StemExamSessionRecord
import com.example.core.engine.StemLabId
import com.example.core.engine.StemProgressEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IsomorphismGraphTest {

    @Test
    fun allEdgesReferenceValidDistinctLabsAndCompleteCopy() {
        val validLabs = StemLabId.entries.toSet()
        assertTrue("Expected at least 12 isomorphism edges", IsomorphismGraph.edges.size >= 12)
        val ids = IsomorphismGraph.edges.map { it.id }.toSet()
        assertTrue("Missing iso_dynsys_matrix", "iso_dynsys_matrix" in ids)
        assertTrue("Missing iso_signals_shannon", "iso_signals_shannon" in ids)
        val seenIds = mutableSetOf<String>()

        for (edge in IsomorphismGraph.edges) {
            assertTrue("Duplicate edge id: ${edge.id}", seenIds.add(edge.id))
            assertTrue("Invalid source: ${edge.source}", edge.source in validLabs)
            assertTrue("Invalid target: ${edge.target}", edge.target in validLabs)
            assertNotEquals("Self-loop on ${edge.id}", edge.source, edge.target)

            assertTrue("Blank titleEs on ${edge.id}", edge.titleEs.isNotBlank())
            assertTrue("Blank titleEn on ${edge.id}", edge.titleEn.isNotBlank())
            assertTrue("Blank formalMappingEs on ${edge.id}", edge.formalMappingEs.isNotBlank())
            assertTrue("Blank formalMappingEn on ${edge.id}", edge.formalMappingEn.isNotBlank())
            assertTrue("Blank breakPointEs on ${edge.id}", edge.breakPointEs.isNotBlank())
            assertTrue("Blank breakPointEn on ${edge.id}", edge.breakPointEn.isNotBlank())
        }
    }

    @Test
    fun evaluateStatusTransitionsAtSeventyPercentThreshold() {
        assertEquals(
            IsomorphismStatus.LOCKED,
            IsomorphismGraph.evaluateStatus(sourceAccuracy = 100.0, sourceSessions = 0, targetAccuracy = 100.0, targetSessions = 0)
        )
        assertEquals(
            IsomorphismStatus.LOCKED,
            IsomorphismGraph.evaluateStatus(sourceAccuracy = 69.9, sourceSessions = 2, targetAccuracy = 65.0, targetSessions = 3)
        )
        assertEquals(
            IsomorphismStatus.PARTIAL,
            IsomorphismGraph.evaluateStatus(sourceAccuracy = 70.0, sourceSessions = 1, targetAccuracy = 69.9, targetSessions = 2)
        )
        assertEquals(
            IsomorphismStatus.PARTIAL,
            IsomorphismGraph.evaluateStatus(sourceAccuracy = 40.0, sourceSessions = 2, targetAccuracy = 85.0, targetSessions = 1)
        )
        assertEquals(
            IsomorphismStatus.UNLOCKED,
            IsomorphismGraph.evaluateStatus(sourceAccuracy = 70.0, sourceSessions = 1, targetAccuracy = 70.0, targetSessions = 1)
        )
        assertEquals(
            IsomorphismStatus.UNLOCKED,
            IsomorphismGraph.evaluateStatus(sourceAccuracy = 92.5, sourceSessions = 4, targetAccuracy = 88.0, targetSessions = 3)
        )
    }

    @Test
    fun evaluateAllIntegratesWithStemProgressEngine() {
        val records = listOf(
            StemExamSessionRecord(StemLabId.STOICH, 1_000L, totalQuestions = 10, correctAnswers = 8, bestStreak = 5, avgSolveMs = 3_000L),
            StemExamSessionRecord(StemLabId.TRUSS, 2_000L, totalQuestions = 10, correctAnswers = 7, bestStreak = 4, avgSolveMs = 3_200L),
            StemExamSessionRecord(StemLabId.MATRIX, 3_000L, totalQuestions = 10, correctAnswers = 9, bestStreak = 6, avgSolveMs = 2_800L)
        )
        val summary = StemProgressEngine.summarizeAll(records)
        val evaluated = IsomorphismGraph.evaluateAll(summary)

        val conservation = evaluated.first { it.edge.id == "iso_conservation" }
        assertEquals(IsomorphismStatus.UNLOCKED, conservation.status)
        assertEquals(80.0, conservation.sourceAccuracy, 1e-6)
        assertEquals(70.0, conservation.targetAccuracy, 1e-6)

        val invariance = evaluated.first { it.edge.id == "iso_invariance" }
        assertEquals(IsomorphismStatus.PARTIAL, invariance.status)

        val baserate = evaluated.first { it.edge.id == "iso_baserate" }
        assertEquals(IsomorphismStatus.LOCKED, baserate.status)
    }
}

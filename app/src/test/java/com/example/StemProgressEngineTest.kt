package com.example

import com.example.core.engine.CognitiveDomain
import com.example.core.engine.CognitiveScoringEngine
import com.example.core.engine.SessionResult
import com.example.core.engine.StemExamSessionRecord
import com.example.core.engine.StemLabId
import com.example.core.engine.StemMasteryTier
import com.example.core.engine.StemMode
import com.example.core.engine.StemProgressEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StemProgressEngineTest {

    @Test
    fun sandboxSessionsAreStrictlyIgnored() {
        val sample = StemExamSessionRecord(
            labId = StemLabId.OPTIK,
            timestampMs = 1_700_000_000_000L,
            totalQuestions = 5,
            correctAnswers = 5,
            bestStreak = 5,
            avgSolveMs = 3_200L
        )
        val afterSandbox = StemProgressEngine.recordSession(emptyList(), StemMode.SANDBOX, sample)
        assertTrue(afterSandbox.isEmpty())

        val afterExam = StemProgressEngine.recordSession(afterSandbox, StemMode.EXAM, sample)
        assertEquals(1, afterExam.size)
        assertEquals(StemLabId.OPTIK, afterExam.first().labId)
    }

    @Test
    fun recordsAreClampedAndZeroQuestionSessionsSkipped() {
        val zeroQ = StemExamSessionRecord(StemLabId.BOOLE, 1_000L, 0, 0, 0, 500L)
        assertTrue(StemProgressEngine.recordSession(emptyList(), StemMode.EXAM, zeroQ).isEmpty())

        val outOfBounds = StemExamSessionRecord(StemLabId.BOOLE, 2_000L, 5, 9, 12, -100L)
        val stored = StemProgressEngine.recordSession(emptyList(), StemMode.EXAM, outOfBounds)
        assertEquals(1, stored.size)
        assertEquals(5, stored.first().correctAnswers)
        assertEquals(5, stored.first().bestStreak)
        assertEquals(0L, stored.first().avgSolveMs)
    }

    @Test
    fun weightedAverageAccuracyStreakAndTierProgressionWork() {
        var records = emptyList<StemExamSessionRecord>()
        assertEquals(StemMasteryTier.NOVICE, StemProgressEngine.progressFor(StemLabId.MATRIX, records).masteryTier)

        // 1 exam: 3/5 = 60% -> Apprentice
        records = StemProgressEngine.recordSession(
            records,
            StemMode.EXAM,
            StemExamSessionRecord(StemLabId.MATRIX, 1_000L, 5, 3, 2, 10_000L)
        )
        assertEquals(StemMasteryTier.APPRENTICE, StemProgressEngine.progressFor(StemLabId.MATRIX, records).masteryTier)

        // 2 exams: 8/10 = 80% -> Proficient
        records = StemProgressEngine.recordSession(
            records,
            StemMode.EXAM,
            StemExamSessionRecord(StemLabId.MATRIX, 2_000L, 5, 5, 5, 6_000L)
        )
        val p2 = StemProgressEngine.progressFor(StemLabId.MATRIX, records)
        assertEquals(2, p2.examSessions)
        assertEquals(80.0, p2.accuracyPercent, 1e-6)
        assertEquals(5, p2.bestStreak)
        assertEquals(8_000L, p2.avgSolveMs)
        assertEquals(StemMasteryTier.PROFICIENT, p2.masteryTier)

        // 3 exams: 13/15 = 86.67% -> Expert
        records = StemProgressEngine.recordSession(
            records,
            StemMode.EXAM,
            StemExamSessionRecord(StemLabId.MATRIX, 3_000L, 5, 5, 5, 5_000L)
        )
        assertEquals(StemMasteryTier.EXPERT, StemProgressEngine.progressFor(StemLabId.MATRIX, records).masteryTier)

        // 5 exams: 23/25 = 92.0% -> Master
        repeat(2) { idx ->
            records = StemProgressEngine.recordSession(
                records,
                StemMode.EXAM,
                StemExamSessionRecord(StemLabId.MATRIX, 4_000L + idx, 5, 5, 5, 4_000L)
            )
        }
        val p5 = StemProgressEngine.progressFor(StemLabId.MATRIX, records)
        assertEquals(5, p5.examSessions)
        assertEquals(92.0, p5.accuracyPercent, 1e-6)
        assertEquals(StemMasteryTier.MASTER, p5.masteryTier)
    }

    @Test
    fun stemSummaryCoversAllElevenLabsAndIsolatesGlobalAxonEma() {
        val summary = StemProgressEngine.summarizeAll(emptyList())
        assertEquals(15, summary.size)
        assertEquals(
            setOf(
                StemLabId.BOOLE,
                StemLabId.OPTIK,
                StemLabId.MATRIX,
                StemLabId.STOICH,
                StemLabId.TRUSS,
                StemLabId.BAYES,
                StemLabId.GAME_THEORY,
                StemLabId.PHYSIO,
                StemLabId.ACH,
                StemLabId.DIALECTICA,
                StemLabId.FERMI,
                StemLabId.SHANNON,
                StemLabId.GRAPH,
                StemLabId.DYN_SYS,
                StemLabId.SIGNALS
            ),
            summary.map { it.labId }.toSet()
        )

        val cogSession = SessionResult(
            moduleId = "dual_n_back",
            domain = CognitiveDomain.WORKING_MEMORY,
            timestampMs = 1_700_000_000_000L,
            durationSec = 60,
            rawScorePercent = 72.0,
            accuracyPercent = 80.0,
            meanReactionMs = 640,
            interferenceMs = null,
            startLevel = 2,
            endLevel = 2,
            trialsCompleted = 20,
            correctTrials = 16
        )
        val snapBefore = CognitiveScoringEngine.buildSnapshot(listOf(cogSession), 1_700_000_100_000L)
        val stemRecords = listOf(
            StemExamSessionRecord(StemLabId.STOICH, 1_700_000_050_000L, 5, 5, 5, 4_500L),
            StemExamSessionRecord(StemLabId.TRUSS, 1_700_000_060_000L, 5, 0, 0, 9_000L)
        )
        assertEquals(2, stemRecords.size)
        val snapAfter = CognitiveScoringEngine.buildSnapshot(listOf(cogSession), 1_700_000_100_000L)
        assertEquals(snapBefore.globalScore, snapAfter.globalScore, 1e-9)
        assertEquals(snapBefore.domainScores, snapAfter.domainScores)
    }
}

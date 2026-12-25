package com.example

import com.example.core.engine.ChronotypeAnalyzer
import com.example.core.engine.CognitiveDomain
import com.example.core.engine.CognitiveScoringEngine
import com.example.core.engine.ReportBuilder
import com.example.core.engine.SessionResult
import com.example.core.engine.StemExamSessionRecord
import com.example.core.engine.StemLabId
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ReportBuilderTest {

    private val utc = TimeZone.getTimeZone("UTC")

    private fun utcTimestamp(year: Int, monthZeroBased: Int, day: Int, hour: Int): Long {
        return Calendar.getInstance(utc).apply {
            clear()
            set(year, monthZeroBased, day, hour, 15, 0)
        }.timeInMillis
    }

    @Test
    fun emptyHistoryGeneratesCleanBilingualReportWithoutCrashing() {
        val nowMs = utcTimestamp(2026, Calendar.NOVEMBER, 15, 10)
        val snap = CognitiveScoringEngine.buildSnapshot(emptyList(), nowMs)
        val chrono = ChronotypeAnalyzer.analyze(emptyList(), utc)

        val es = ReportBuilder.buildMonthlyMarkdownReport(
            isSpanish = true,
            nowMs = nowMs,
            snapshot = snap,
            sessions = emptyList(),
            chronotypeReport = chrono,
            stemRecords = emptyList(),
            streakDays = 0,
            timeZone = utc
        )
        assertTrue(es.contains("# AXON-LAB — Informe Mensual de Progreso"))
        assertTrue(es.contains("Datos insuficientes"))
        assertTrue(es.contains("2026-11-15"))
        assertTrue(es.contains("OPTIK-0"))
        assertTrue(es.contains("BOOLE"))
        assertTrue(es.contains("TRUSS-2D"))

        val en = ReportBuilder.buildMonthlyMarkdownReport(
            isSpanish = false,
            nowMs = nowMs,
            snapshot = snap,
            sessions = emptyList(),
            chronotypeReport = chrono,
            stemRecords = emptyList(),
            streakDays = 1,
            timeZone = utc
        )
        assertTrue(en.contains("# AXON-LAB — Monthly Progress Report"))
        assertTrue(en.contains("Insufficient data"))
        assertTrue(en.contains("1 day"))
        assertFalse(en.contains("1 days"))
    }

    @Test
    fun chronotypeGatingSwitchesFromInsufficientToOptimalWindowAtThreeSessions() {
        val nowMs = utcTimestamp(2026, Calendar.NOVEMBER, 20, 18)
        val twoSessions = listOf(
            SessionResult("dual_n_back", CognitiveDomain.WORKING_MEMORY, utcTimestamp(2026, Calendar.NOVEMBER, 18, 9), 60, 80.0, 88.0, 620, null, 2, 3, 20, 18),
            SessionResult("flanker_stroop", CognitiveDomain.INHIBITORY_CONTROL, utcTimestamp(2026, Calendar.NOVEMBER, 19, 10), 60, 76.0, 84.0, 510, 48, 2, 2, 25, 21)
        )
        val mdTwo = ReportBuilder.buildMonthlyMarkdownReport(
            isSpanish = false,
            nowMs = nowMs,
            snapshot = CognitiveScoringEngine.buildSnapshot(twoSessions, nowMs),
            sessions = twoSessions,
            chronotypeReport = ChronotypeAnalyzer.analyze(twoSessions, utc),
            stemRecords = emptyList(),
            streakDays = 2,
            timeZone = utc
        )
        assertTrue(mdTwo.contains("Insufficient data"))

        val threeSessions = twoSessions + SessionResult(
            "processing_speed", CognitiveDomain.PROCESSING_SPEED, utcTimestamp(2026, Calendar.NOVEMBER, 20, 8), 60, 84.0, 92.0, 390, null, 2, 3, 30, 28
        )
        val stemRecords = listOf(
            StemExamSessionRecord(StemLabId.OPTIK, nowMs, 5, 4, 3, 4_200L),
            StemExamSessionRecord(StemLabId.MATRIX, nowMs, 5, 5, 5, 6_100L)
        )
        val mdThree = ReportBuilder.buildMonthlyMarkdownReport(
            isSpanish = false,
            nowMs = nowMs,
            snapshot = CognitiveScoringEngine.buildSnapshot(threeSessions, nowMs),
            sessions = threeSessions,
            chronotypeReport = ChronotypeAnalyzer.analyze(threeSessions, utc),
            stemRecords = stemRecords,
            streakDays = 3,
            timeZone = utc
        )
        assertFalse(mdThree.contains("Insufficient data"))
        assertTrue(mdThree.contains("Morning"))
        assertTrue(mdThree.contains("n=3"))
        assertTrue(mdThree.contains("STEM Labs Mastery (Isolated from EMA%)"))
        assertTrue(mdThree.contains("80%"))
        assertTrue(mdThree.contains("100%"))
        assertTrue(mdThree.contains("4200ms"))
    }
}

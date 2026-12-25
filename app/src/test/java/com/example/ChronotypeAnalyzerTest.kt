package com.example

import com.example.core.engine.BestWindowResult
import com.example.core.engine.ChronotypeAnalyzer
import com.example.core.engine.CognitiveDomain
import com.example.core.engine.LabRegistry
import com.example.core.engine.SessionResult
import com.example.core.engine.TimeBucket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/**
 * Pure JVM unit tests for ChronotypeAnalyzer (no Robolectric, zero android.* dependencies).
 */
class ChronotypeAnalyzerTest {

    private val utc: TimeZone = TimeZone.getTimeZone("UTC")

    private fun tsUtc(year: Int, monthZeroBased: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance(utc).apply {
            clear()
            set(year, monthZeroBased, day, hour, minute, 0)
        }.timeInMillis
    }

    private fun session(
        timestampMs: Long,
        accuracy: Double,
        reactionMs: Int?,
        moduleId: String = LabRegistry.ID_FLANKER_STROOP,
        domain: CognitiveDomain = CognitiveDomain.INHIBITORY_CONTROL
    ): SessionResult = SessionResult(
        moduleId = moduleId,
        domain = domain,
        timestampMs = timestampMs,
        durationSec = 60,
        rawScorePercent = accuracy,
        accuracyPercent = accuracy,
        meanReactionMs = reactionMs,
        interferenceMs = 80,
        startLevel = 1,
        endLevel = 2,
        trialsCompleted = 20,
        correctTrials = 16
    )

    @Test
    fun `hour bucketing handles midnight and exact window boundaries`() {
        assertEquals(TimeBucket.NIGHT, ChronotypeAnalyzer.bucketForTimestamp(tsUtc(2026, 5, 10, 0, 0), utc))
        assertEquals(TimeBucket.NIGHT, ChronotypeAnalyzer.bucketForTimestamp(tsUtc(2026, 5, 10, 5, 59), utc))
        assertEquals(TimeBucket.MORNING, ChronotypeAnalyzer.bucketForTimestamp(tsUtc(2026, 5, 10, 6, 0), utc))
        assertEquals(TimeBucket.MORNING, ChronotypeAnalyzer.bucketForTimestamp(tsUtc(2026, 5, 10, 11, 59), utc))
        assertEquals(TimeBucket.AFTERNOON, ChronotypeAnalyzer.bucketForTimestamp(tsUtc(2026, 5, 10, 12, 0), utc))
        assertEquals(TimeBucket.AFTERNOON, ChronotypeAnalyzer.bucketForTimestamp(tsUtc(2026, 5, 10, 17, 59), utc))
        assertEquals(TimeBucket.EVENING, ChronotypeAnalyzer.bucketForTimestamp(tsUtc(2026, 5, 10, 18, 0), utc))
        assertEquals(TimeBucket.EVENING, ChronotypeAnalyzer.bucketForTimestamp(tsUtc(2026, 5, 10, 23, 59), utc))

        // Wrap-around guard for raw hours
        assertEquals(TimeBucket.EVENING, TimeBucket.fromHour(-1))
        assertEquals(TimeBucket.NIGHT, TimeBucket.fromHour(24))
    }

    @Test
    fun `local timezone offset shifts midnight boundary correctly`() {
        val gmtMinus5 = TimeZone.getTimeZone("GMT-05:00")
        // 04:30 UTC == 23:30 previous day in GMT-5 -> EVENING
        val ts = tsUtc(2026, 5, 10, 4, 30)
        assertEquals(TimeBucket.NIGHT, ChronotypeAnalyzer.bucketForTimestamp(ts, utc))
        assertEquals(TimeBucket.EVENING, ChronotypeAnalyzer.bucketForTimestamp(ts, gmtMinus5))
    }

    @Test
    fun `best window returns InsufficientData when every bucket has fewer than 3 sessions`() {
        val sessions = listOf(
            session(tsUtc(2026, 5, 10, 7, 15), 95.0, 450),
            session(tsUtc(2026, 5, 10, 8, 30), 92.0, 470),
            session(tsUtc(2026, 5, 10, 14, 0), 88.0, 500),
            session(tsUtc(2026, 5, 10, 16, 45), 86.0, 520),
            session(tsUtc(2026, 5, 10, 23, 55), 80.0, 610),
            session(tsUtc(2026, 5, 11, 0, 5), 82.0, 590)
        )

        val report = ChronotypeAnalyzer.analyze(sessions, utc)
        assertEquals(6, report.totalSessions)
        assertEquals(2, report.statsFor(TimeBucket.MORNING).sampleCount)
        assertEquals(2, report.statsFor(TimeBucket.AFTERNOON).sampleCount)
        assertEquals(1, report.statsFor(TimeBucket.EVENING).sampleCount)
        assertEquals(1, report.statsFor(TimeBucket.NIGHT).sampleCount)
        assertTrue(report.bestWindow is BestWindowResult.InsufficientData)
    }

    @Test
    fun `means compute accurately ignoring null RTs and n at least 3 selects optimal window`() {
        val sessions = listOf(
            // Morning (n=3): acc mean = 90.0, RT mean (excluding null) = (500 + 600) / 2 = 550
            session(tsUtc(2026, 5, 10, 7, 0), 84.0, 500),
            session(tsUtc(2026, 5, 11, 9, 30), 96.0, 600),
            session(tsUtc(2026, 5, 12, 11, 15), 90.0, null, LabRegistry.ID_DUAL_N_BACK, CognitiveDomain.WORKING_MEMORY),
            // Afternoon (n=3): acc mean = 80.0, RT mean = 480
            session(tsUtc(2026, 5, 10, 13, 0), 75.0, 460),
            session(tsUtc(2026, 5, 11, 14, 0), 80.0, 480),
            session(tsUtc(2026, 5, 12, 15, 0), 85.0, 500),
            // Evening (n=1): acc = 99.0 but ineligible because n < 3
            session(tsUtc(2026, 5, 12, 20, 0), 99.0, 400)
        )

        val report = ChronotypeAnalyzer.analyze(sessions, utc)
        val morning = report.statsFor(TimeBucket.MORNING)
        val afternoon = report.statsFor(TimeBucket.AFTERNOON)
        val night = report.statsFor(TimeBucket.NIGHT)

        assertEquals(90.0, morning.meanAccuracyPercent ?: -1.0, 1e-6)
        assertEquals(550, morning.meanReactionMs)
        assertEquals(3, morning.sampleCount)

        assertEquals(80.0, afternoon.meanAccuracyPercent ?: -1.0, 1e-6)
        assertEquals(480, afternoon.meanReactionMs)

        assertNull(night.meanAccuracyPercent)
        assertNull(night.meanReactionMs)
        assertEquals(0, night.sampleCount)

        val best = report.bestWindow as BestWindowResult.OptimalWindow
        assertEquals(TimeBucket.MORNING, best.bucket)
        assertEquals(10.0, best.runnerUpGapPercent ?: -1.0, 1e-6)
    }

    @Test
    fun `equal accuracy tie-breaks by faster mean reaction time`() {
        val sessions = listOf(
            session(tsUtc(2026, 5, 10, 8, 0), 85.0, 620),
            session(tsUtc(2026, 5, 11, 8, 0), 85.0, 600),
            session(tsUtc(2026, 5, 12, 8, 0), 85.0, 580),
            session(tsUtc(2026, 5, 10, 19, 0), 85.0, 500),
            session(tsUtc(2026, 5, 11, 19, 0), 85.0, 520),
            session(tsUtc(2026, 5, 12, 19, 0), 85.0, 510)
        )

        val best = ChronotypeAnalyzer.analyze(sessions, utc).bestWindow as BestWindowResult.OptimalWindow
        assertEquals(TimeBucket.EVENING, best.bucket)
        assertEquals(510, best.stats.meanReactionMs)
    }

    @Test
    fun `empty session list yields zero counts and InsufficientData`() {
        val report = ChronotypeAnalyzer.analyze(emptyList(), utc)
        assertEquals(0, report.totalSessions)
        assertTrue(report.buckets.all { it.sampleCount == 0 && it.meanAccuracyPercent == null && it.meanReactionMs == null })
        assertTrue(report.bestWindow is BestWindowResult.InsufficientData)
    }
}

package com.example

import com.example.core.engine.MasteryScheduler
import com.example.core.engine.MasteryState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MasterySchedulerTest {

    @Test
    fun promotionLadderFollows0To7To21To60DaysAndCaps() {
        val t0 = 1_700_000_000_000L
        val s1 = MasteryScheduler.update(null, "stem_optik_0", "snell", 0.90, false, t0)
        assertEquals(7, s1.intervalDays)
        assertTrue(s1.isRetired(t0 + 1_000L))

        val s2 = MasteryScheduler.update(s1, "stem_optik_0", "snell", 1.0, false, t0 + 7 * MasteryScheduler.MILLIS_PER_DAY)
        assertEquals(21, s2.intervalDays)

        val s3 = MasteryScheduler.update(s2, "stem_optik_0", "snell", 0.85, false, t0 + 28 * MasteryScheduler.MILLIS_PER_DAY)
        assertEquals(60, s3.intervalDays)

        val s4 = MasteryScheduler.update(s3, "stem_optik_0", "snell", 1.0, false, t0 + 88 * MasteryScheduler.MILLIS_PER_DAY)
        assertEquals(60, s4.intervalDays)
    }

    @Test
    fun blindSpotMissDemotesAndFloorsPreviouslyRetiredAtOneDay() {
        val t0 = 1_700_000_000_000L
        val retired7 = MasteryScheduler.update(null, "stem_matrix_gen", "det", 0.95, false, t0)
        assertEquals(7, retired7.intervalDays)

        // Blind-spot miss on step 1 (7d -> step 0, but floored at 1d because it was previously retired)
        val demoted = MasteryScheduler.update(retired7, "stem_matrix_gen", "det", 0.90, true, t0 + 10_000L)
        assertEquals(0, demoted.stepIndex)
        assertEquals(1, demoted.intervalDays)
        assertTrue(demoted.hadBlindSpotMiss)
        assertFalse(demoted.isRetired(t0 + 11_000L))

        // Accuracy < 70% on 21d demotes 1 step to 7d
        val s21 = MasteryState("stem_truss_2d", "m1", stepIndex = 2, intervalDays = 21, nextReviewAtMs = t0 + 100_000L)
        val demoted21 = MasteryScheduler.update(s21, "stem_truss_2d", "m1", 0.60, false, t0)
        assertEquals(1, demoted21.stepIndex)
        assertEquals(7, demoted21.intervalDays)
    }

    @Test
    fun dueQueuePrioritizesBlindSpotsAndOverdueTagsFirst() {
        val now = 1_700_000_000_000L
        val day = MasteryScheduler.MILLIS_PER_DAY
        val states = mapOf(
            "a::future" to MasteryState("a", "future", stepIndex = 2, intervalDays = 21, nextReviewAtMs = now + 10 * day, hadBlindSpotMiss = false),
            "b::overdue_old" to MasteryState("b", "overdue_old", stepIndex = 1, intervalDays = 7, nextReviewAtMs = now - 5 * day, hadBlindSpotMiss = false),
            "c::overdue_new" to MasteryState("c", "overdue_new", stepIndex = 0, intervalDays = 0, nextReviewAtMs = now - 1 * day, hadBlindSpotMiss = false),
            "d::blind_spot" to MasteryState("d", "blind_spot", stepIndex = 0, intervalDays = 1, nextReviewAtMs = now + day, hadBlindSpotMiss = true)
        )
        val queue = MasteryScheduler.dueQueue(states, now)
        assertEquals(3, queue.size)
        assertEquals("blind_spot", queue[0].conceptTag)
        assertEquals("overdue_old", queue[1].conceptTag)
        assertEquals("overdue_new", queue[2].conceptTag)
        assertEquals(1, MasteryScheduler.retiredCount(states, now))
    }
}

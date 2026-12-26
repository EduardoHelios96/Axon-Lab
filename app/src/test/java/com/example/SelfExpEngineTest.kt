package com.example

import com.example.core.engine.CalibrationRecord
import com.example.core.engine.CognitiveDomain
import com.example.core.engine.EffectResult
import com.example.core.engine.SelfExpEngine
import com.example.core.engine.SessionContext
import com.example.core.engine.SessionResult
import com.example.core.engine.SleepBucket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SelfExpEngineTest {

    @Test
    fun pearsonR_exactPositiveNegativeAndGuards() {
        val xs = (1..10).map { it.toDouble() }
        val ysPos = xs.map { 2.0 * it + 5.0 }
        val ysNeg = xs.map { -3.0 * it + 10.0 }

        assertEquals(1.0, SelfExpEngine.pearsonR(xs, ysPos)!!, 1e-12)
        assertEquals(-1.0, SelfExpEngine.pearsonR(xs, ysNeg)!!, 1e-12)

        // Constant array -> variance <= 1e-12 -> null
        val constant = List(10) { 42.0 }
        assertNull(SelfExpEngine.pearsonR(xs, constant))
        assertNull(SelfExpEngine.pearsonR(constant, ysPos))

        // n < 10 -> null
        val xsShort = (1..9).map { it.toDouble() }
        val ysShort = (1..9).map { it.toDouble() }
        assertNull(SelfExpEngine.pearsonR(xsShort, ysShort))

        // Mismatched sizes -> null
        assertNull(SelfExpEngine.pearsonR(xs, ysShort))
    }

    @Test
    fun cohensD_exactPooledAndGuards() {
        // g1 = {10, 12, 14, 16, 18} -> mean=14, s1^2 = 10
        // g0 = {6, 8, 10, 12, 14} -> mean=10, s0^2 = 10
        // sp = sqrt(10), d = 4 / sqrt(10) = 1.2649110640673518
        val g1 = listOf(10.0, 12.0, 14.0, 16.0, 18.0)
        val g0 = listOf(6.0, 8.0, 10.0, 12.0, 14.0)
        val res = SelfExpEngine.cohensD(g1, g0)
        assertTrue(res is EffectResult.Value)
        val value = res as EffectResult.Value
        assertEquals(4.0 / kotlin.math.sqrt(10.0), value.estimate, 1e-12)
        assertEquals(5, value.nGroup1)
        assertEquals(5, value.nGroup0)

        // n < 5 per group -> InsufficientData
        val under = SelfExpEngine.cohensD(listOf(1.0, 2.0, 3.0, 4.0), g0)
        assertTrue(under is EffectResult.InsufficientData)

        // Zero pooled variance -> InsufficientData
        val zeroVar = SelfExpEngine.cohensD(List(5) { 80.0 }, List(5) { 80.0 })
        assertTrue(zeroVar is EffectResult.InsufficientData)
    }

    @Test
    fun bonferroniAlpha_andAnalyzeReport() {
        assertEquals(0.05 / 6.0, SelfExpEngine.bonferroniAlpha(6), 1e-12)
        assertEquals(0.05, SelfExpEngine.bonferroniAlpha(0), 1e-12)

        val sessions = (1..10).map { i ->
            val alert = ((i - 1) % 5) + 1
            val acc = 60.0 + alert * 8.0
            SessionResult(
                moduleId = "dualnback",
                domain = CognitiveDomain.WORKING_MEMORY,
                timestampMs = i.toLong() * 1000L,
                durationSec = 60,
                rawScorePercent = acc,
                accuracyPercent = acc,
                meanReactionMs = 550 - alert * 25,
                interferenceMs = null,
                startLevel = 2,
                endLevel = 2,
                trialsCompleted = 20,
                correctTrials = 16,
                context = SessionContext(
                    sleepBucket = if (i <= 5) SleepBucket.H7_8 else SleepBucket.LT6,
                    alertness = alert,
                    exercisedToday = i <= 5,
                    caffeineRecent = i % 2 == 0
                )
            )
        }
        val calibrations = (1..10).map { i ->
            val alert = ((i - 1) % 5) + 1
            CalibrationRecord(
                id = "c$i",
                moduleId = "stem_bayes_lab",
                conceptTag = "prior",
                confidence = 0.5 + alert * 0.08,
                correct = i % 2 == 0,
                timestampMs = i.toLong() * 1000L,
                context = SessionContext(alertness = alert)
            )
        }

        val report = SelfExpEngine.analyze(sessions, calibrations)
        assertEquals(6, report.covariatesEvaluated)
        assertEquals(0.05 / 6.0, report.bonferroniAlpha, 1e-12)
        assertTrue(report.hasAnyValue)
        assertTrue(report.disclaimerEn.contains("≠"))
        assertTrue(report.disclaimerEs.contains("≠"))
    }
}

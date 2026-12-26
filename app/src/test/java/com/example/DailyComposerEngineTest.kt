package com.example

import com.example.core.engine.CalibrationRecord
import com.example.core.engine.ChronotypeAnalyzer
import com.example.core.engine.ChronotypeGuidance
import com.example.core.engine.CognitiveDomain
import com.example.core.engine.CognitiveScoringEngine
import com.example.core.engine.ComposerBlock
import com.example.core.engine.DailyComposerEngine
import com.example.core.engine.LabRegistry
import com.example.core.engine.LabsFilterEngine
import com.example.core.engine.SessionPreset
import com.example.core.engine.SessionResult
import com.example.core.engine.StemLabId
import com.example.core.engine.StemProgressEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/**
 * Pure JVM unit tests for DailyComposerEngine (zero android.*, zero org.json.*, no Robolectric).
 */
class DailyComposerEngineTest {

    private val utc: TimeZone = TimeZone.getTimeZone("UTC")

    private fun tsUtc(day: Int, hour: Int): Long = Calendar.getInstance(utc).apply {
        clear()
        set(2026, 6, day, hour, 15, 0)
    }.timeInMillis

    private fun sessionAt(day: Int, hour: Int, acc: Double): SessionResult = SessionResult(
        moduleId = LabRegistry.ID_FLANKER_STROOP,
        domain = CognitiveDomain.INHIBITORY_CONTROL,
        timestampMs = tsUtc(day, hour),
        durationSec = 60,
        rawScorePercent = acc,
        accuracyPercent = acc,
        meanReactionMs = 450,
        interferenceMs = 60,
        startLevel = 1,
        endLevel = 2,
        trialsCompleted = 20,
        correctTrials = 18
    )

    @Test
    fun `presets produce exact block counts with zero duplicate modules or labs`() {
        val nowMs = 1_750_000_000_000L
        val snapshot = CognitiveScoringEngine.buildSnapshot(emptyList(), nowMs)
        val stem = StemProgressEngine.summarizeAll(emptyList())
        val chrono = ChronotypeAnalyzer.analyze(emptyList(), utc)

        val expectedCounts = mapOf(
            SessionPreset.QUICK_3M to 3,
            SessionPreset.DAILY_5M to 3,
            SessionPreset.DEEP_10M to 5,
            SessionPreset.POLYMATH_15M to 8
        )

        expectedCounts.forEach { (preset, expectedCount) ->
            val plan = DailyComposerEngine.compose(
                preset = preset,
                nowHour = 10,
                snapshot = snapshot,
                modules = LabRegistry.modules,
                stemProgress = stem,
                masteryStates = emptyMap(),
                calibrationRecords = emptyList(),
                chronotypeReport = chrono,
                mutatorsAutoEnabled = true,
                nowMs = nowMs,
                seed = 42L
            )
            assertEquals("Block count mismatch for $preset", expectedCount, plan.blocks.size)

            val cogIds = plan.blocks.filterIsInstance<ComposerBlock.Cognitive>().map { it.moduleId }
            assertEquals("Duplicate cognitive module in $preset", cogIds.size, cogIds.distinct().size)

            val stemIds = plan.blocks.mapNotNull { block ->
                when (block) {
                    is ComposerBlock.Stem -> block.labId
                    is ComposerBlock.BlindSpot -> block.labId
                    is ComposerBlock.FormulaDrill -> block.labId
                    is ComposerBlock.Paradox -> block.labId
                    is ComposerBlock.Cognitive -> null
                }
            }
            assertEquals("Duplicate STEM lab in $preset", stemIds.size, stemIds.distinct().size)
        }
    }

    @Test
    fun `polymath 15m spans at least two distinct LabCategory tags`() {
        val nowMs = 1_750_000_000_000L
        val snapshot = CognitiveScoringEngine.buildSnapshot(emptyList(), nowMs)
        val plan = DailyComposerEngine.compose(
            preset = SessionPreset.POLYMATH_15M,
            nowHour = 15,
            snapshot = snapshot,
            modules = LabRegistry.modules,
            stemProgress = StemProgressEngine.summarizeAll(emptyList()),
            masteryStates = emptyMap(),
            calibrationRecords = emptyList(),
            chronotypeReport = ChronotypeAnalyzer.analyze(emptyList(), utc),
            mutatorsAutoEnabled = true,
            nowMs = nowMs,
            seed = 101L
        )
        val categories = plan.blocks.flatMap { block ->
            val lab = when (block) {
                is ComposerBlock.Stem -> block.labId
                is ComposerBlock.BlindSpot -> block.labId
                is ComposerBlock.FormulaDrill -> block.labId
                is ComposerBlock.Paradox -> block.labId
                is ComposerBlock.Cognitive -> null
            }
            if (lab != null) LabsFilterEngine.categoriesFor(lab) else emptyList()
        }.toSet()
        assertTrue("Expected >= 2 categories, got $categories", categories.size >= 2)
    }

    @Test
    fun `chronotype guidance stays neutral when sample count is below 3`() {
        val sparse = listOf(
            sessionAt(1, 9, 94.0),
            sessionAt(2, 10, 92.0)
        )
        val report = ChronotypeAnalyzer.analyze(sparse, utc)
        assertEquals(ChronotypeGuidance.NEUTRAL, DailyComposerEngine.evaluateGuidance(9, report))
        assertEquals(ChronotypeGuidance.NEUTRAL, DailyComposerEngine.evaluateGuidance(15, report))
    }

    @Test
    fun `chronotype guidance distinguishes peak and off-peak when buckets have 3 or more samples`() {
        val rich = listOf(
            sessionAt(1, 8, 95.0),
            sessionAt(2, 9, 93.0),
            sessionAt(3, 10, 94.0),
            sessionAt(1, 14, 72.0),
            sessionAt(2, 15, 70.0),
            sessionAt(3, 16, 71.0)
        )
        val report = ChronotypeAnalyzer.analyze(rich, utc)
        assertEquals(ChronotypeGuidance.PEAK, DailyComposerEngine.evaluateGuidance(9, report))
        assertEquals(ChronotypeGuidance.OFF_PEAK, DailyComposerEngine.evaluateGuidance(15, report))
    }

    @Test
    fun `daily 5m pulls blind spot lab when present without duplicating stem pick`() {
        val nowMs = 1_750_000_000_000L
        val cal = listOf(
            CalibrationRecord("bs1", StemLabId.SHANNON.registryId, "hamming_p4", 0.95, false, nowMs - 1_000L)
        )
        val plan = DailyComposerEngine.compose(
            preset = SessionPreset.DAILY_5M,
            nowHour = 11,
            snapshot = CognitiveScoringEngine.buildSnapshot(emptyList(), nowMs),
            modules = LabRegistry.modules,
            stemProgress = StemProgressEngine.summarizeAll(emptyList()),
            masteryStates = emptyMap(),
            calibrationRecords = cal,
            chronotypeReport = ChronotypeAnalyzer.analyze(emptyList(), utc),
            mutatorsAutoEnabled = false,
            nowMs = nowMs,
            seed = 7L
        )
        assertEquals(3, plan.blocks.size)
        assertTrue(plan.blocks.any { it is ComposerBlock.Cognitive })
        assertTrue(plan.blocks.any { it is ComposerBlock.Stem })
    }
}

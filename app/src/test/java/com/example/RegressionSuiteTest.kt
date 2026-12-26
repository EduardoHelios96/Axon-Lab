package com.example

import com.example.core.engine.BackupIntegrityEngine
import com.example.core.engine.BackupStatus
import com.example.core.engine.BestWindowResult
import com.example.core.engine.CalibrationEngine
import com.example.core.engine.CalibrationRecord
import com.example.core.engine.ChronotypeAnalyzer
import com.example.core.engine.CognitiveDomain
import com.example.core.engine.CognitiveScoringEngine
import com.example.core.engine.ComposerBlock
import com.example.core.engine.DailyComposerEngine
import com.example.core.engine.EffectResult
import com.example.core.engine.FormulaDrillEngine
import com.example.core.engine.IsomorphismGraph
import com.example.core.engine.LabRegistry
import com.example.core.engine.LabsFilterEngine
import com.example.core.engine.MasteryScheduler
import com.example.core.engine.ParadoxRegistry
import com.example.core.engine.SelfExpEngine
import com.example.core.engine.SessionContext
import com.example.core.engine.SessionPreset
import com.example.core.engine.SessionResult
import com.example.core.engine.SleepBucket
import com.example.core.engine.StateSchemaMigrator
import com.example.core.engine.StemExamSessionRecord
import com.example.core.engine.StemLabId
import com.example.core.engine.StemLabRegistry
import com.example.core.engine.StemMode
import com.example.core.engine.StemProgressEngine
import com.example.labs.ach.AchDomain
import com.example.labs.ach.AchEngine
import com.example.labs.boole.BooleEngine
import com.example.labs.dynsys.DynSysEngine
import com.example.labs.fermi.FermiEngine
import com.example.labs.graph.GraphEngine
import com.example.labs.shannon.ShannonEngine
import com.example.labs.signals.SignalsEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * Cross-system pure JVM regression suite for AXON-LAB v0.18
 * (zero android.*, zero org.json.*, no Robolectric).
 */
class RegressionSuiteTest {

    private val baseNowMs = 1_766_000_000_000L

    @Test
    fun strictIsolation_allStemLabsDrillsAndParadoxesDoNotAlterCognitiveEma() {
        val cogSessions = listOf(
            SessionResult(
                moduleId = LabRegistry.ID_DUAL_N_BACK,
                domain = CognitiveDomain.WORKING_MEMORY,
                timestampMs = baseNowMs - 86_400_000L,
                durationSec = 60,
                rawScorePercent = 72.5,
                accuracyPercent = 72.5,
                meanReactionMs = 820,
                interferenceMs = null,
                startLevel = 2,
                endLevel = 2,
                trialsCompleted = 20,
                correctTrials = 15
            ),
            SessionResult(
                moduleId = LabRegistry.ID_FLANKER_STROOP,
                domain = CognitiveDomain.INHIBITORY_CONTROL,
                timestampMs = baseNowMs - 3_600_000L,
                durationSec = 60,
                rawScorePercent = 88.0,
                accuracyPercent = 90.0,
                meanReactionMs = 430,
                interferenceMs = 45,
                startLevel = 3,
                endLevel = 4,
                trialsCompleted = 32,
                correctTrials = 29
            )
        )

        val before = CognitiveScoringEngine.buildSnapshot(cogSessions, baseNowMs)

        // Complete all 15 STEM/polymath labs + formula drills + paradoxes
        var stemHistory = emptyList<StemExamSessionRecord>()
        var calHistory = emptyList<CalibrationRecord>()
        var mastery = emptyMap<String, com.example.core.engine.MasteryState>()

        StemLabId.entries.forEachIndexed { idx, lab ->
            stemHistory = StemProgressEngine.recordSession(
                existing = stemHistory,
                mode = StemMode.EXAM,
                record = StemExamSessionRecord(
                    labId = lab,
                    timestampMs = baseNowMs + idx * 10_000L,
                    totalQuestions = 5,
                    correctAnswers = 5,
                    bestStreak = 5,
                    avgSolveMs = 4_200L
                )
            )
            val rec = CalibrationRecord(
                id = "cal_${lab.name}",
                moduleId = lab.registryId,
                conceptTag = "paradox_${lab.name.lowercase()}",
                confidence = 0.95,
                correct = true,
                timestampMs = baseNowMs + idx * 10_000L
            )
            calHistory = CalibrationEngine.appendRecord(calHistory, rec)
            mastery = MasteryScheduler.applyRecord(mastery, rec)
        }
        FormulaDrillEngine.allDrills.forEachIndexed { idx, drill ->
            val rec = CalibrationRecord(
                id = "drill_${drill.id}",
                moduleId = drill.labId.registryId,
                conceptTag = "drill_${drill.id}",
                confidence = 0.85,
                correct = idx % 2 == 0,
                timestampMs = baseNowMs + 500_000L + idx * 1_000L
            )
            calHistory = CalibrationEngine.appendRecord(calHistory, rec)
            mastery = MasteryScheduler.applyRecord(mastery, rec)
        }

        val after = CognitiveScoringEngine.buildSnapshot(cogSessions, baseNowMs)
        assertEquals(before.globalScore, after.globalScore, 1e-12)
        assertEquals(before.domainScores, after.domainScores)
        assertEquals(before.rank, after.rank)
        assertEquals(15, stemHistory.size)
        assertTrue(calHistory.size <= CalibrationEngine.MAX_RECORDS)
        assertTrue(mastery.isNotEmpty())
    }

    @Test
    fun countAndWiringParity_allModulesLabsParadoxesDrillsGraphAndFiltersValid() {
        assertEquals(6, LabRegistry.modules.size)
        assertEquals(6, LabRegistry.modules.map { it.id }.toSet().size)

        assertEquals(15, StemLabId.entries.size)
        assertEquals(15, StemLabRegistry.labs.size)
        assertEquals(
            StemLabId.entries.map { it.registryId }.toSet(),
            StemLabRegistry.labs.map { it.id }.toSet()
        )

        assertEquals(15, ParadoxRegistry.challenges.size)
        StemLabId.entries.forEach { lab ->
            assertNotNull("Missing paradox for $lab", ParadoxRegistry.forLab(lab))
            assertTrue("Empty category mapping for $lab", LabsFilterEngine.categoriesFor(lab).isNotEmpty())
        }

        assertTrue(FormulaDrillEngine.allDrills.size >= 30)
        assertTrue(IsomorphismGraph.edges.size >= 12)
        val validLabs = StemLabId.entries.toSet()
        IsomorphismGraph.edges.forEach { edge ->
            assertTrue("Invalid source ${edge.source}", edge.source in validLabs)
            assertTrue("Invalid target ${edge.target}", edge.target in validLabs)
            assertTrue("Self-loop edge ${edge.id}", edge.source != edge.target)
        }
    }

    @Test
    fun edgeSafety_emptyHistoryMigratorIdempotencyBackupTamperRingBufferComposerAndSeeds() {
        // Empty history safety
        val emptySnapshot = CognitiveScoringEngine.buildSnapshot(emptyList(), baseNowMs)
        assertEquals(0.0, emptySnapshot.globalScore, 1e-12)
        assertEquals(0.0, emptySnapshot.weeklyDeltaPercent, 1e-12)

        // StateSchemaMigrator NaN/Inf clamping + v1 -> v2 idempotency
        val dirtyV1: Map<String, Any?> = mapOf(
            "language" to "en",
            "sessionDurationSec" to 999,
            "dailyReminderHour" to 42,
            "personalBests" to mapOf(
                LabRegistry.ID_DUAL_N_BACK to Double.NaN,
                LabRegistry.ID_FLANKER_STROOP to Double.POSITIVE_INFINITY,
                LabRegistry.ID_CORSI_SPAN to -12.0
            ),
            "sessions" to listOf(
                mapOf<String, Any?>(
                    "moduleId" to LabRegistry.ID_FLANKER_STROOP,
                    "domain" to CognitiveDomain.INHIBITORY_CONTROL.id,
                    "ts" to baseNowMs,
                    "dur" to 60,
                    "raw" to Double.NaN,
                    "acc" to Double.POSITIVE_INFINITY,
                    "sl" to 0,
                    "el" to -2,
                    "tc" to 10,
                    "ct" to 5
                )
            )
        )
        val migratedOnce = StateSchemaMigrator.migrate(1, dirtyV1)
        assertFalse(migratedOnce.hadCorruption)
        assertEquals(StateSchemaMigrator.CURRENT_SCHEMA_VERSION, migratedOnce.schemaVersion)
        assertEquals(90, migratedOnce.sessionDurationSec)
        assertEquals(23, migratedOnce.dailyReminderHour)
        assertEquals(0.0, migratedOnce.personalBests[LabRegistry.ID_DUAL_N_BACK] ?: -1.0, 1e-9)
        assertEquals(0.0, migratedOnce.personalBests[LabRegistry.ID_FLANKER_STROOP] ?: -1.0, 1e-9)
        assertEquals(0.0, migratedOnce.personalBests[LabRegistry.ID_CORSI_SPAN] ?: -1.0, 1e-9)
        assertEquals(0.0, migratedOnce.sessions.first().rawScorePercent, 1e-9)

        val migratedTwice = StateSchemaMigrator.migrate(StateSchemaMigrator.CURRENT_SCHEMA_VERSION, dirtyV1)
        assertEquals(migratedOnce.sessions, migratedTwice.sessions)
        assertEquals(migratedOnce.personalBests, migratedTwice.personalBests)

        // BackupIntegrityEngine SHA-256 verification + tamper rejection
        val payload = "{\"schema\":\"axon_lab_backup_v1\",\"schemaVersion\":2}"
        val wrapped = BackupIntegrityEngine.wrapEnvelope(payload, 2, baseNowMs)
        val verified = BackupIntegrityEngine.verifyEnvelope(wrapped)
        assertEquals(BackupStatus.VALID, verified.status)
        assertTrue(verified.canImport)

        val tampered = wrapped.replace("axon_lab_backup_v1", "axon_lab_backup_XX")
        val tamperedCheck = BackupIntegrityEngine.verifyEnvelope(tampered)
        assertEquals(BackupStatus.CHECKSUM_MISMATCH, tamperedCheck.status)
        assertFalse(tamperedCheck.canImport)

        // 200-record ring-buffer cap
        val localCal = (1..150).map { i ->
            CalibrationRecord("local_$i", StemLabId.BOOLE.registryId, "tag_$i", 0.7, true, baseNowMs + i)
        }
        val incomingCal = (1..120).map { i ->
            CalibrationRecord("in_$i", StemLabRegistry.ID_BAYES, "b_$i", 0.8, false, baseNowMs + 1000L + i)
        }
        val mergedCal = BackupIntegrityEngine.mergeCalibrationRecords(localCal, incomingCal, CalibrationEngine.MAX_RECORDS)
        assertEquals(200, mergedCal.size)

        // DailyComposerEngine zero-duplicate plans across all 4 presets
        val stemProg = StemProgressEngine.summarizeAll(emptyList())
        val chrono = ChronotypeAnalyzer.analyze(emptyList())
        SessionPreset.entries.forEach { preset ->
            val plan = DailyComposerEngine.compose(
                preset = preset,
                nowHour = 10,
                snapshot = emptySnapshot,
                modules = LabRegistry.modules,
                stemProgress = stemProg,
                masteryStates = emptyMap(),
                calibrationRecords = emptyList(),
                chronotypeReport = chrono,
                mutatorsAutoEnabled = true,
                nowMs = baseNowMs,
                seed = 2026_18L
            )
            assertTrue("Empty plan for $preset", plan.blocks.isNotEmpty())
            val cogIds = plan.blocks.filterIsInstance<ComposerBlock.Cognitive>().map { it.moduleId }
            val stemIds = plan.blocks.filterIsInstance<ComposerBlock.Stem>().map { it.labId }
            assertEquals("Duplicate cognitive block in $preset", cogIds.size, cogIds.toSet().size)
            assertEquals("Duplicate STEM block in $preset", stemIds.size, stemIds.toSet().size)
        }

        // replaySeed determinism across stochastic engines
        val seed = 987654L
        assertEquals(
            BooleEngine.generateExamSet(5, Random(seed)),
            BooleEngine.generateExamSet(5, Random(seed))
        )
        assertEquals(
            ShannonEngine.generateExamQuestion(seed).promptEn,
            ShannonEngine.generateExamQuestion(seed).promptEn
        )
        assertEquals(
            GraphEngine.generateExamQuestion(seed).promptEn,
            GraphEngine.generateExamQuestion(seed).promptEn
        )
        assertEquals(
            DynSysEngine.generateExamSet(seed, 5),
            DynSysEngine.generateExamSet(seed, 5)
        )
        assertEquals(
            SignalsEngine.generateExamSet(seed, 5),
            SignalsEngine.generateExamSet(seed, 5)
        )
        assertEquals(
            AchEngine.generateCase(AchDomain.FORENSIC, seed).evidence(false),
            AchEngine.generateCase(AchDomain.FORENSIC, seed).evidence(false)
        )
        assertEquals(
            FermiEngine.generateExamSet(5, seed),
            FermiEngine.generateExamSet(5, seed)
        )
    }

    @Test
    fun statisticalHonesty_sparseAndZeroVarianceGuardsReturnSafeStates() {
        // ChronotypeAnalyzer: n < 3 per bucket -> InsufficientData
        val twoSessions = listOf(
            SessionResult(LabRegistry.ID_FLANKER_STROOP, CognitiveDomain.INHIBITORY_CONTROL, baseNowMs, 60, 80.0, 80.0, 400, 30, 1, 1, 10, 8),
            SessionResult(LabRegistry.ID_FLANKER_STROOP, CognitiveDomain.INHIBITORY_CONTROL, baseNowMs + 60_000L, 60, 85.0, 85.0, 390, 28, 1, 1, 10, 8)
        )
        val chrono = ChronotypeAnalyzer.analyze(twoSessions)
        assertTrue(chrono.bestWindow is BestWindowResult.InsufficientData)

        // CalibrationEngine: empty -> null Brier/bias; n < 3 -> insufficient samples & all bins sparse
        val emptyCalSummary = CalibrationEngine.summarize(emptyList())
        assertFalse(emptyCalSummary.hasEnoughSamples)
        assertNull(emptyCalSummary.brierScore)
        assertNull(emptyCalSummary.bias)

        val twoCal = listOf(
            CalibrationRecord("c1", StemLabRegistry.ID_BAYES, "t1", 0.8, true, baseNowMs),
            CalibrationRecord("c2", StemLabRegistry.ID_BAYES, "t2", 0.6, false, baseNowMs + 1000L)
        )
        val calSummary = CalibrationEngine.summarize(twoCal)
        assertFalse(calSummary.hasEnoughSamples)
        assertTrue(calSummary.bins.all { it.isSparse })

        // SelfExpEngine: n < 10 and zero-variance alertness -> InsufficientData
        val zeroVarSessions = (0 until 12).map { i ->
            SessionResult(
                moduleId = LabRegistry.ID_FLANKER_STROOP,
                domain = CognitiveDomain.INHIBITORY_CONTROL,
                timestampMs = baseNowMs + i * 60_000L,
                durationSec = 60,
                rawScorePercent = 80.0,
                accuracyPercent = 80.0,
                meanReactionMs = 420,
                interferenceMs = 35,
                startLevel = 2,
                endLevel = 2,
                trialsCompleted = 20,
                correctTrials = 16,
                context = SessionContext(
                    alertness = 3, // zero variance!
                    sleepBucket = if (i < 4) SleepBucket.H7_8 else SleepBucket.LT6, // n0=4 < 5
                    exercisedToday = true, // single group only
                    caffeineRecent = false
                )
            )
        }
        val selfReport = SelfExpEngine.analyze(zeroVarSessions, emptyList())
        selfReport.items.forEach { item ->
            assertTrue("Expected InsufficientData for ${item.id}", item.result is EffectResult.InsufficientData)
        }
    }
}

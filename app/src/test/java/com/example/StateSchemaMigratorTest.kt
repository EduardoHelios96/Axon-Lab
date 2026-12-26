package com.example

import com.example.core.engine.SleepBucket
import com.example.core.engine.StateSchemaMigrator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StateSchemaMigratorTest {

    @Test
    fun legacySnapshotWithoutVersionPreservesStreakAndScores() {
        val legacyMap = mapOf<String, Any?>(
            "language" to "en",
            "streakDays" to 14,
            "lastActiveEpochDay" to 20_000L,
            "personalBests" to mapOf("dualnback" to 88.5),
            "sessions" to listOf(
                mapOf(
                    "moduleId" to "dualnback",
                    "domain" to "working_memory",
                    "ts" to 123_456L,
                    "dur" to 75,
                    "raw" to 84.0,
                    "acc" to 90.0,
                    "rt" to 420,
                    "sl" to 2,
                    "el" to 3,
                    "tc" to 20,
                    "ct" to 18
                )
            )
        )

        val migrated = StateSchemaMigrator.migrate(rawVersion = null, snapshotMap = legacyMap)
        assertFalse(migrated.hadCorruption)
        assertEquals(StateSchemaMigrator.CURRENT_SCHEMA_VERSION, migrated.schemaVersion)
        assertEquals("en", migrated.languageCode)
        assertEquals(14, migrated.streakDays)
        assertEquals(20_000L, migrated.lastActiveEpochDay)
        assertEquals(88.5, migrated.personalBests["dualnback"] ?: 0.0, 1e-6)
        assertEquals(1, migrated.sessions.size)
        assertNull(migrated.sessions[0].context)
        assertFalse(migrated.oledModeEnabled)
        assertFalse(migrated.preSessionCheckEnabled)
    }

    @Test
    fun clampsOutOfRangeAndNaNValuesAndFallsBackUnknownEnums() {
        val dirtyMap = mapOf<String, Any?>(
            "language" to "klingon",
            "stemReadoutScale" to "giant",
            "streakDays" to -7,
            "sessionDurationSec" to 999,
            "dailyReminderHour" to 42,
            "dailyReminderMinute" to -5,
            "personalBests" to mapOf("a" to 150.0, "b" to -12.0, "c" to Double.NaN),
            "difficulties" to mapOf(
                "dualnback" to mapOf("level" to 99, "nBack" to 12, "corsiSpan" to 1, "exposureMs" to 5, "stimIntervalMs" to 9999)
            ),
            "calibrationRecords" to listOf(
                mapOf("id" to "c1", "mod" to "stem_bayes_lab", "tag" to "prior", "conf" to 1.8, "ok" to true, "ts" to 10L),
                mapOf("id" to "c2", "mod" to "stem_bayes_lab", "tag" to "prior", "conf" to Double.NaN, "ok" to false, "ts" to 11L),
                mapOf("id" to "c3", "mod" to "stem_bayes_lab", "tag" to "prior", "conf" to 0.1, "ok" to true, "ts" to 12L)
            )
        )

        val migrated = StateSchemaMigrator.migrate(rawVersion = 0, snapshotMap = dirtyMap)
        assertEquals("es", migrated.languageCode)
        assertEquals("normal", migrated.stemReadoutScaleId)
        assertEquals(0, migrated.streakDays)
        assertEquals(90, migrated.sessionDurationSec)
        assertEquals(23, migrated.dailyReminderHour)
        assertEquals(0, migrated.dailyReminderMinute)
        assertEquals(100.0, migrated.personalBests["a"] ?: -1.0, 1e-6)
        assertEquals(0.0, migrated.personalBests["b"] ?: -1.0, 1e-6)
        assertEquals(0.0, migrated.personalBests["c"] ?: -1.0, 1e-6)

        val diff = migrated.difficulties["dualnback"]!!
        assertEquals(9, diff.level)
        assertEquals(6, diff.nBack)
        assertEquals(2, diff.corsiSpan)
        assertEquals(65, diff.exposureMs)
        assertEquals(3000, diff.stimIntervalMs)

        assertEquals(1.0, migrated.calibrationRecords[0].confidence, 1e-6)
        assertEquals(0.5, migrated.calibrationRecords[1].confidence, 1e-6)
        assertEquals(0.5, migrated.calibrationRecords[2].confidence, 1e-6)
    }

    @Test
    fun v1ToV2LosslessMigrationClampsAlertnessAndIsIdempotent() {
        assertEquals(2, StateSchemaMigrator.CURRENT_SCHEMA_VERSION)
        val v1Snapshot = mapOf<String, Any?>(
            "schemaVersion" to 1,
            "language" to "en",
            "streakDays" to 9,
            "sessions" to listOf(
                mapOf(
                    "moduleId" to "dualnback",
                    "domain" to "working_memory",
                    "ts" to 1000L,
                    "dur" to 60,
                    "raw" to 85.0,
                    "acc" to 88.0,
                    "rt" to 410,
                    "sl" to 2,
                    "el" to 3,
                    "tc" to 20,
                    "ct" to 18
                )
            ),
            "calibrationRecords" to listOf(
                mapOf("id" to "legacy_c", "mod" to "stem_optik_0", "tag" to "snell", "conf" to 0.8, "ok" to true, "ts" to 500L)
            )
        )

        val migrated = StateSchemaMigrator.migrate(1, v1Snapshot)
        assertEquals(2, migrated.schemaVersion)
        assertEquals(1, migrated.migratedFromVersion)
        assertEquals(9, migrated.streakDays)
        assertFalse(migrated.preSessionCheckEnabled)
        assertNull(migrated.sessions[0].context)
        assertNull(migrated.calibrationRecords[0].context)
        assertNull(migrated.calibrationRecords[0].replaySeed)

        val v2WithDirtyContext = mapOf<String, Any?>(
            "schemaVersion" to 2,
            "preSessionCheckEnabled" to true,
            "sessions" to listOf(
                mapOf(
                    "moduleId" to "dualnback",
                    "domain" to "working_memory",
                    "ts" to 1000L,
                    "dur" to 60,
                    "raw" to 85.0,
                    "acc" to 88.0,
                    "rt" to 410,
                    "sl" to 2,
                    "el" to 3,
                    "tc" to 20,
                    "ct" to 18,
                    "ctx" to mapOf("sleep" to "H7_8", "alert" to 99, "ex" to true, "caf" to false)
                )
            ),
            "calibrationRecords" to listOf(
                mapOf(
                    "id" to "c_low",
                    "mod" to "stem_bayes_lab",
                    "tag" to "prior",
                    "conf" to 0.9,
                    "ok" to false,
                    "ts" to 600L,
                    "seed" to 4242L,
                    "ctx" to mapOf("sleep" to "LT6", "alert" to -3, "ex" to "false", "caf" to "true")
                )
            )
        )

        val first = StateSchemaMigrator.migrate(2, v2WithDirtyContext)
        assertTrue(first.preSessionCheckEnabled)
        assertEquals(SleepBucket.H7_8, first.sessions[0].context?.sleepBucket)
        assertEquals(5, first.sessions[0].context?.alertness)
        assertEquals(true, first.sessions[0].context?.exercisedToday)
        assertEquals(false, first.sessions[0].context?.caffeineRecent)
        assertEquals(4242L, first.calibrationRecords[0].replaySeed)
        assertEquals(SleepBucket.LT6, first.calibrationRecords[0].context?.sleepBucket)
        assertEquals(1, first.calibrationRecords[0].context?.alertness)
        assertEquals(false, first.calibrationRecords[0].context?.exercisedToday)
        assertEquals(true, first.calibrationRecords[0].context?.caffeineRecent)

        val second = StateSchemaMigrator.migrate(2, v2WithDirtyContext)
        assertEquals(first, second)
    }

    @Test
    fun capsCalibrationRingBufferAt200AndReMigrationIsIdempotent() {
        val hugeList = (0 until 260).map { idx ->
            mapOf(
                "id" to "cal_$idx",
                "mod" to "stem_optik_0",
                "tag" to "snell",
                "conf" to 0.75,
                "ok" to (idx % 2 == 0),
                "ts" to idx.toLong()
            )
        }
        val raw = mapOf<String, Any?>(
            "schemaVersion" to 1,
            "oledModeEnabled" to true,
            "streakDays" to 5,
            "calibrationRecords" to hugeList
        )

        val first = StateSchemaMigrator.migrate(1, raw)
        assertEquals(200, first.calibrationRecords.size)
        assertEquals("cal_60", first.calibrationRecords.first().id)
        assertEquals("cal_259", first.calibrationRecords.last().id)
        assertTrue(first.oledModeEnabled)

        val reEncoded = mapOf<String, Any?>(
            "schemaVersion" to first.schemaVersion,
            "oledModeEnabled" to first.oledModeEnabled,
            "streakDays" to first.streakDays,
            "calibrationRecords" to first.calibrationRecords.map {
                mapOf("id" to it.id, "mod" to it.moduleId, "tag" to it.conceptTag, "conf" to it.confidence, "ok" to it.correct, "ts" to it.timestampMs)
            }
        )
        val second = StateSchemaMigrator.migrate(first.schemaVersion, reEncoded)
        assertEquals(first.calibrationRecords, second.calibrationRecords)
        assertEquals(first.oledModeEnabled, second.oledModeEnabled)
        assertEquals(first.streakDays, second.streakDays)
    }

    @Test
    fun nullSnapshotMapTriggersSafeCorruptionFallback() {
        val fallback = StateSchemaMigrator.migrate(rawVersion = 99, snapshotMap = null)
        assertTrue(fallback.hadCorruption)
        assertEquals(StateSchemaMigrator.CURRENT_SCHEMA_VERSION, fallback.schemaVersion)
        assertTrue(fallback.sessions.isEmpty())
        assertEquals(0, fallback.streakDays)
    }
}

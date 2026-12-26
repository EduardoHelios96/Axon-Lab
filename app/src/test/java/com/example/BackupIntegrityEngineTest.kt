package com.example

import com.example.core.engine.BackupIntegrityEngine
import com.example.core.engine.BackupStatus
import com.example.core.engine.CalibrationEngine
import com.example.core.engine.CalibrationRecord
import com.example.core.engine.CognitiveDomain
import com.example.core.engine.LabRegistry
import com.example.core.engine.SessionResult
import com.example.core.engine.StemExamSessionRecord
import com.example.core.engine.StemLabId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests for BackupIntegrityEngine (zero android.*, zero org.json.*, no Robolectric).
 */
class BackupIntegrityEngineTest {

    @Test
    fun `valid sha256 envelope round-trips cleanly`() {
        val payload = """{"schema":"axon_lab_backup_v1","schemaVersion":2,"sessions":[],"note":"line1\nline2"}"""
        val wrapped = BackupIntegrityEngine.wrapEnvelope(payload, schemaVersion = 2, exportedAtMs = 1_750_000_000_000L)
        val verified = BackupIntegrityEngine.verifyEnvelope(wrapped)

        assertEquals(BackupStatus.VALID, verified.status)
        assertTrue(verified.canImport)
        assertEquals(2, verified.schemaVersion)
        assertEquals(1_750_000_000_000L, verified.exportedAtMs)
        assertEquals(payload, verified.payloadJson)
        assertEquals(verified.expectedSha256, verified.computedSha256)
    }

    @Test
    fun `single character tamper triggers CHECKSUM_MISMATCH`() {
        val payload = """{"schema":"axon_lab_backup_v1","schemaVersion":2,"streakDays":7}"""
        val wrapped = BackupIntegrityEngine.wrapEnvelope(payload, schemaVersion = 2, exportedAtMs = 1_750_000_000_000L)
        val tampered = wrapped.replace("streakDays\\\":7", "streakDays\\\":8")
        val verified = BackupIntegrityEngine.verifyEnvelope(tampered)

        assertEquals(BackupStatus.CHECKSUM_MISMATCH, verified.status)
        assertFalse(verified.canImport)
        assertNull(verified.payloadJson)
    }

    @Test
    fun `legacy raw backup without envelope returns LEGACY_NO_CHECKSUM and malformed returns MALFORMED`() {
        val legacy = """{"schema":"axon_lab_backup_v1","schemaVersion":1,"sessions":[]}"""
        val legacyRes = BackupIntegrityEngine.verifyEnvelope(legacy)
        assertEquals(BackupStatus.LEGACY_NO_CHECKSUM, legacyRes.status)
        assertTrue(legacyRes.canImport)
        assertEquals(legacy, legacyRes.payloadJson)

        val garbage = BackupIntegrityEngine.verifyEnvelope("not json at all")
        assertEquals(BackupStatus.MALFORMED, garbage.status)
        assertFalse(garbage.canImport)
    }

    @Test
    fun `computeMergeDiff counts duplicates and new items accurately`() {
        val diff = BackupIntegrityEngine.computeMergeDiff(
            localIds = setOf("a", "b", "c"),
            incomingIds = setOf("b", "c", "d", "e")
        )
        assertEquals(3, diff.localCount)
        assertEquals(4, diff.incomingCount)
        assertEquals(2, diff.duplicateCount)
        assertEquals(2, diff.newCount)
    }

    @Test
    fun `idempotent merges deduplicate and enforce 200 calibration cap`() {
        val localCal = (1..180).map { i ->
            CalibrationRecord("cal_$i", StemLabId.BOOLE.registryId, "tag_$i", 0.70, true, i * 100L)
        }
        val incomingCal = (171..220).map { i ->
            CalibrationRecord("cal_$i", StemLabId.SHANNON.registryId, "tag_$i", 0.85, i % 2 == 0, i * 100L)
        }
        val mergedCal = BackupIntegrityEngine.mergeCalibrationRecords(localCal, incomingCal)
        assertEquals(CalibrationEngine.MAX_RECORDS, mergedCal.size)
        assertEquals("cal_21", mergedCal.first().id)
        assertEquals("cal_220", mergedCal.last().id)

        // Merging same batch again is 100% idempotent
        val mergedAgain = BackupIntegrityEngine.mergeCalibrationRecords(mergedCal, incomingCal)
        assertEquals(mergedCal, mergedAgain)

        val s1 = SessionResult(LabRegistry.ID_CORSI_SPAN, CognitiveDomain.VISUOSPATIAL_MEMORY, 1000L, 60, 80.0, 80.0, 500, null, 1, 2, 10, 8)
        val mergedSessions = BackupIntegrityEngine.mergeSessions(listOf(s1), listOf(s1))
        assertEquals(1, mergedSessions.size)

        val e1 = StemExamSessionRecord(StemLabId.GRAPH, 2000L, 5, 4, 3, 1200L)
        val mergedExams = BackupIntegrityEngine.mergeStemExams(listOf(e1), listOf(e1))
        assertEquals(1, mergedExams.size)
    }
}

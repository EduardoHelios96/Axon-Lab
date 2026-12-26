package com.example.core.engine

import java.security.MessageDigest

/**
 * Pure Kotlin JVM backup integrity & idempotent merge engine (0 android.*, 0 org.json.*).
 * Uses SHA-256 via java.security.MessageDigest with canonical JSON envelope verification.
 */
enum class BackupStatus(val labelEs: String, val labelEn: String) {
    VALID("SHA-256 válido", "SHA-256 valid"),
    LEGACY_NO_CHECKSUM("Legado sin checksum", "Legacy (no checksum)"),
    CHECKSUM_MISMATCH("Checksum inválido (alterado)", "Checksum mismatch (tampered)"),
    MALFORMED("Formato corrupto", "Malformed file");

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
}

data class BackupEnvelope(
    val schemaVersion: Int,
    val exportedAtMs: Long,
    val sha256: String,
    val payloadJson: String
)

data class BackupVerification(
    val status: BackupStatus,
    val schemaVersion: Int,
    val exportedAtMs: Long,
    val payloadJson: String?,
    val expectedSha256: String? = null,
    val computedSha256: String? = null
) {
    val canImport: Boolean get() = status == BackupStatus.VALID || status == BackupStatus.LEGACY_NO_CHECKSUM
}

data class MergeDiff(
    val localCount: Int,
    val incomingCount: Int,
    val duplicateCount: Int,
    val newCount: Int
)

object BackupIntegrityEngine {

    const val ENVELOPE_SCHEMA: String = "axon_integrity_v1"

    fun sha256Hex(content: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(content.toByteArray(Charsets.UTF_8))
        val chars = CharArray(digest.size * 2)
        val hex = "0123456789abcdef"
        for (i in digest.indices) {
            val v = digest[i].toInt() and 0xFF
            chars[i * 2] = hex[v ushr 4]
            chars[i * 2 + 1] = hex[v and 0x0F]
        }
        return String(chars)
    }

    fun wrapEnvelope(
        payloadJson: String,
        schemaVersion: Int = StateSchemaMigrator.CURRENT_SCHEMA_VERSION,
        exportedAtMs: Long = System.currentTimeMillis()
    ): String {
        val hash = sha256Hex(payloadJson)
        return buildString {
            append("{\n")
            append("  \"envelopeSchema\": \"").append(ENVELOPE_SCHEMA).append("\",\n")
            append("  \"schemaVersion\": ").append(schemaVersion).append(",\n")
            append("  \"exportedAtMs\": ").append(exportedAtMs).append(",\n")
            append("  \"sha256\": \"").append(hash).append("\",\n")
            append("  \"payloadJson\": \"").append(escapeJsonString(payloadJson)).append("\"\n")
            append("}")
        }
    }

    fun verifyEnvelope(rawText: String): BackupVerification {
        val trimmed = rawText.trim()
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) {
            return BackupVerification(BackupStatus.MALFORMED, 0, 0L, null)
        }

        val hasEnvelopeMarker = trimmed.contains("\"envelopeSchema\"") && trimmed.contains("\"$ENVELOPE_SCHEMA\"")
        if (!hasEnvelopeMarker) {
            // Backward-compatible legacy pre-v0.16 raw backup JSON
            val looksLikeLegacy = trimmed.contains("\"sessions\"") ||
                trimmed.contains("\"schemaVersion\"") ||
                trimmed.contains("axon_lab_backup_v1")
            return if (looksLikeLegacy) {
                val legacyVer = extractJsonLong(trimmed, "schemaVersion")?.toInt() ?: 1
                val legacyTs = extractJsonLong(trimmed, "exportedAtMs") ?: 0L
                BackupVerification(BackupStatus.LEGACY_NO_CHECKSUM, legacyVer, legacyTs, trimmed)
            } else {
                BackupVerification(BackupStatus.MALFORMED, 0, 0L, null)
            }
        }

        val schemaVersion = extractJsonLong(trimmed, "schemaVersion")?.toInt() ?: 0
        val exportedAtMs = extractJsonLong(trimmed, "exportedAtMs") ?: 0L
        val expectedHash = extractJsonString(trimmed, "sha256")?.lowercase()
        val payloadJson = extractJsonString(trimmed, "payloadJson")
        if (expectedHash.isNullOrBlank() || payloadJson == null) {
            return BackupVerification(BackupStatus.MALFORMED, schemaVersion, exportedAtMs, null)
        }

        val computed = sha256Hex(payloadJson)
        return if (computed == expectedHash) {
            BackupVerification(
                status = BackupStatus.VALID,
                schemaVersion = schemaVersion,
                exportedAtMs = exportedAtMs,
                payloadJson = payloadJson,
                expectedSha256 = expectedHash,
                computedSha256 = computed
            )
        } else {
            BackupVerification(
                status = BackupStatus.CHECKSUM_MISMATCH,
                schemaVersion = schemaVersion,
                exportedAtMs = exportedAtMs,
                payloadJson = null,
                expectedSha256 = expectedHash,
                computedSha256 = computed
            )
        }
    }

    fun computeMergeDiff(localIds: Set<String>, incomingIds: Set<String>): MergeDiff {
        val duplicates = incomingIds.count { it in localIds }
        return MergeDiff(
            localCount = localIds.size,
            incomingCount = incomingIds.size,
            duplicateCount = duplicates,
            newCount = (incomingIds.size - duplicates).coerceAtLeast(0)
        )
    }

    fun mergeCalibrationRecords(
        local: List<CalibrationRecord>,
        incoming: List<CalibrationRecord>,
        cap: Int = CalibrationEngine.MAX_RECORDS
    ): List<CalibrationRecord> {
        val byId = LinkedHashMap<String, CalibrationRecord>()
        for (r in local) byId[r.id] = r
        for (r in incoming) {
            val prev = byId[r.id]
            if (prev == null || r.timestampMs >= prev.timestampMs) {
                byId[r.id] = r
            }
        }
        val sorted = byId.values.sortedBy { it.timestampMs }
        return if (sorted.size > cap) sorted.takeLast(cap) else sorted
    }

    fun mergeSessions(
        local: List<SessionResult>,
        incoming: List<SessionResult>,
        cap: Int = StateSchemaMigrator.MAX_SESSIONS
    ): List<SessionResult> {
        val byKey = LinkedHashMap<String, SessionResult>()
        for (s in local) byKey["${s.moduleId}_${s.timestampMs}"] = s
        for (s in incoming) {
            val k = "${s.moduleId}_${s.timestampMs}"
            val prev = byKey[k]
            if (prev == null || s.trialsCompleted >= prev.trialsCompleted) {
                byKey[k] = s
            }
        }
        val sorted = byKey.values.sortedBy { it.timestampMs }
        return if (sorted.size > cap) sorted.takeLast(cap) else sorted
    }

    fun mergeStemExams(
        local: List<StemExamSessionRecord>,
        incoming: List<StemExamSessionRecord>,
        cap: Int = StateSchemaMigrator.MAX_STEM_EXAMS
    ): List<StemExamSessionRecord> {
        val byKey = LinkedHashMap<String, StemExamSessionRecord>()
        for (e in local) byKey["${e.labId.registryId}_${e.timestampMs}"] = e
        for (e in incoming) {
            val k = "${e.labId.registryId}_${e.timestampMs}"
            val prev = byKey[k]
            if (prev == null || e.bestStreak >= prev.bestStreak) {
                byKey[k] = e
            }
        }
        val sorted = byKey.values.sortedBy { it.timestampMs }
        return if (sorted.size > cap) sorted.takeLast(cap) else sorted
    }

    fun mergeMasteryStates(
        local: Map<String, MasteryState>,
        incoming: Map<String, MasteryState>
    ): Map<String, MasteryState> {
        val out = LinkedHashMap<String, MasteryState>(local)
        for ((k, inc) in incoming) {
            val prev = out[k]
            if (prev == null ||
                inc.lastUpdatedMs > prev.lastUpdatedMs ||
                (inc.lastUpdatedMs == prev.lastUpdatedMs && inc.intervalDays > prev.intervalDays)
            ) {
                out[k] = inc
            }
        }
        return out
    }

    private fun escapeJsonString(s: String): String = buildString(s.length + 16) {
        for (ch in s) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }

    private fun extractJsonLong(json: String, key: String): Long? {
        val marker = "\"$key\""
        val idx = json.indexOf(marker)
        if (idx < 0) return null
        val colon = json.indexOf(':', idx + marker.length)
        if (colon < 0) return null
        var i = colon + 1
        while (i < json.length && json[i].isWhitespace()) i++
        val start = i
        if (i < json.length && json[i] == '-') i++
        while (i < json.length && json[i].isDigit()) i++
        if (i == start) return null
        return json.substring(start, i).toLongOrNull()
    }

    private fun extractJsonString(json: String, key: String): String? {
        val marker = "\"$key\""
        val idx = json.indexOf(marker)
        if (idx < 0) return null
        val colon = json.indexOf(':', idx + marker.length)
        if (colon < 0) return null
        val openQuote = json.indexOf('"', colon + 1)
        if (openQuote < 0) return null
        val out = StringBuilder()
        var i = openQuote + 1
        while (i < json.length) {
            val ch = json[i]
            if (ch == '\\' && i + 1 < json.length) {
                when (val next = json[i + 1]) {
                    '\\' -> out.append('\\')
                    '"' -> out.append('"')
                    'n' -> out.append('\n')
                    'r' -> out.append('\r')
                    't' -> out.append('\t')
                    else -> out.append(next)
                }
                i += 2
            } else if (ch == '"') {
                return out.toString()
            } else {
                out.append(ch)
                i++
            }
        }
        return null
    }
}

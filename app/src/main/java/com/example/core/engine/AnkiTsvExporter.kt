package com.example.core.engine

import java.util.Locale

/**
 * Pure Kotlin JVM Anki UTF-8 TSV exporter (0 android.*, 0 org.json.*).
 * Exports blind spots, 1-line post-mortem notes, and failed FormulaDrills
 * with strict tab/newline sanitization and Anki import headers.
 */
object AnkiTsvExporter {

    const val HEADER = "#separator:Tab\n#html:false\n"

    fun sanitizeField(raw: String): String {
        return raw
            .replace('\t', ' ')
            .replace('\r', ' ')
            .replace('\n', ' ')
            .replace(Regex(" {2,}"), " ")
            .trim()
    }

    fun export(
        sessions: List<SessionResult>,
        calibrationRecords: List<CalibrationRecord>,
        isSpanish: Boolean
    ): String {
        val sb = StringBuilder(HEADER)
        val emittedKeys = LinkedHashSet<String>()

        // 1. Failed FormulaDrills joined with FormulaDrillEngine prompt + derivation
        val drillsByTag = FormulaDrillEngine.allDrills.associateBy { it.conceptTag }
        for (rec in calibrationRecords.filter { !it.correct }) {
            val drill = drillsByTag[rec.conceptTag] ?: continue
            val dedupKey = "drill::${drill.conceptTag}"
            if (!emittedKeys.add(dedupKey)) continue
            val front = sanitizeField("[${drill.labId.name}] ${drill.prompt(isSpanish)}")
            val noteSuffix = rec.postMortem.trim().takeIf { it.isNotEmpty() }?.let {
                " | Note: ${sanitizeField(it)}"
            }.orEmpty()
            val back = sanitizeField("${drill.correct(isSpanish)} — ${drill.derivation(isSpanish)}$noteSuffix")
            val tags = sanitizeField("axon-lab formula-drill ${drill.labId.name.lowercase(Locale.US)}")
            appendRow(sb, front, back, tags)
        }

        // 2. Active high-confidence Blind Spots (confidence >= 0.80 && !correct)
        val notesBySpot = calibrationRecords
            .filter { !it.correct && it.clampedConfidence >= CalibrationEngine.BLIND_SPOT_THRESHOLD && it.postMortem.isNotBlank() }
            .groupBy { it.moduleId to it.conceptTag }
            .mapValues { (_, list) -> list.maxByOrNull { it.timestampMs }?.postMortem?.trim().orEmpty() }

        for (spot in CalibrationEngine.extractBlindSpots(calibrationRecords)) {
            val dedupKey = "spot::${spot.key}"
            if (!emittedKeys.add(dedupKey)) continue
            val drill = drillsByTag[spot.conceptTag]
            val note = notesBySpot[spot.moduleId to spot.conceptTag].orEmpty()
            val confPct = (spot.meanConfidence * 100.0).toInt()
            val front = sanitizeField(
                if (drill != null) {
                    "[BLIND-SPOT ${spot.moduleId}] ${drill.prompt(isSpanish)}"
                } else {
                    if (isSpanish) {
                        "[PUNTO CIEGO ${spot.moduleId}] Concepto: ${spot.conceptTag} (Conf ${confPct}%)"
                    } else {
                        "[BLIND-SPOT ${spot.moduleId}] Concept: ${spot.conceptTag} (Conf ${confPct}%)"
                    }
                }
            )
            val backBase = if (drill != null) {
                "${drill.correct(isSpanish)} — ${drill.derivation(isSpanish)}"
            } else {
                val brierStr = String.format(Locale.US, "%.2f", spot.maxBrierPenalty)
                if (isSpanish) "Errores: ${spot.count} · Max Brier: $brierStr" else "Misses: ${spot.count} · Max Brier: $brierStr"
            }
            val back = sanitizeField(if (note.isNotEmpty()) "$backBase | Note: $note" else backBase)
            val tags = sanitizeField("axon-lab blind-spot ${spot.moduleId.lowercase(Locale.US)}")
            appendRow(sb, front, back, tags)
        }

        // 3. Calibration post-mortem notes not already emitted above
        for (rec in calibrationRecords) {
            val note = rec.postMortem.trim()
            if (note.isEmpty()) continue
            val dedupKey = "calnote::${rec.id}"
            if (!emittedKeys.add(dedupKey)) continue
            val outcomeLabel = if (rec.correct) (if (isSpanish) "Acierto" else "Hit") else (if (isSpanish) "Fallo" else "Miss")
            val front = sanitizeField("[${rec.moduleId}] ${rec.conceptTag} ($outcomeLabel)")
            val back = sanitizeField(note)
            val tags = sanitizeField("axon-lab post-mortem ${rec.moduleId.lowercase(Locale.US)}")
            appendRow(sb, front, back, tags)
        }

        // 4. Cognitive session post-mortem notes
        for (s in sessions) {
            val note = s.postMortem.trim()
            if (note.isEmpty()) continue
            val dedupKey = "sesnote::${s.moduleId}_${s.timestampMs}"
            if (!emittedKeys.add(dedupKey)) continue
            val accInt = s.accuracyPercent.toInt()
            val front = sanitizeField("[${s.moduleId}] ${s.domain.code} · $accInt%")
            val back = sanitizeField(note)
            val tags = sanitizeField("axon-lab post-mortem cognitive ${s.domain.code.lowercase(Locale.US)}")
            appendRow(sb, front, back, tags)
        }

        return sb.toString()
    }

    private fun appendRow(sb: StringBuilder, front: String, back: String, tags: String) {
        sb.append(front).append('\t').append(back).append('\t').append(tags).append('\n')
    }
}

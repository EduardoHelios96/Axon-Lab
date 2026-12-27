package com.example

import com.example.core.engine.AnkiTsvExporter
import com.example.core.engine.CalibrationRecord
import com.example.core.engine.CognitiveDomain
import com.example.core.engine.FormulaDrillEngine
import com.example.core.engine.SessionResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnkiTsvExporterTest {

    @Test
    fun emptyInputEmitsOnlyAnkiHeader() {
        val tsv = AnkiTsvExporter.export(
            sessions = emptyList(),
            calibrationRecords = emptyList(),
            isSpanish = false
        )
        assertEquals("#separator:Tab\n#html:false\n", tsv)
    }

    @Test
    fun exportsSanitizedBlindSpotNoteAndFailedFormulaDrill() {
        val drill = FormulaDrillEngine.allDrills.first()
        val calRecords = listOf(
            CalibrationRecord(
                id = "c1",
                moduleId = drill.labId.registryId,
                conceptTag = drill.conceptTag,
                confidence = 0.90,
                correct = false,
                timestampMs = 1000L,
                postMortem = "Confused\tAND\nwith\r\nOR"
            )
        )
        val sessions = listOf(
            SessionResult(
                moduleId = "flanker_stroop",
                domain = CognitiveDomain.INHIBITORY_CONTROL,
                timestampMs = 2000L,
                durationSec = 60,
                rawScorePercent = 78.0,
                accuracyPercent = 82.0,
                meanReactionMs = 540,
                interferenceMs = 45,
                startLevel = 1,
                endLevel = 2,
                trialsCompleted = 24,
                correctTrials = 20,
                postMortem = "Rushed\nincongruent\tarrows"
            )
        )

        val tsv = AnkiTsvExporter.export(sessions, calRecords, isSpanish = false)
        assertTrue(tsv.startsWith("#separator:Tab\n#html:false\n"))

        val lines = tsv.trimEnd('\n').split('\n')
        // 2 header lines + drill + blind spot + calnote + sesnote
        assertTrue(lines.size >= 5)
        for (dataLine in lines.drop(2)) {
            val cols = dataLine.split('\t')
            assertEquals("Expected 3 TSV columns per row: $dataLine", 3, cols.size)
            assertTrue("No raw CR allowed", !dataLine.contains('\r'))
        }
        assertTrue(tsv.contains("Confused AND with OR"))
        assertTrue(tsv.contains("Rushed incongruent arrows"))
        assertTrue(tsv.contains(drill.correct(isSpanish = false)))
    }
}

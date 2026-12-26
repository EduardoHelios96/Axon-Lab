package com.example

import com.example.core.engine.FormulaDrillEngine
import com.example.core.engine.StemLabId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests for FormulaDrillEngine (zero android.*, zero org.json.*, no Robolectric).
 */
class FormulaDrillEngineTest {

    @Test
    fun `all 15 stem labs are covered with at least 30 bilingual drills`() {
        assertTrue("Expected >= 30 drills", FormulaDrillEngine.allDrills.size >= 30)
        assertEquals(15, StemLabId.entries.size)
        StemLabId.entries.forEach { labId ->
            val labDrills = FormulaDrillEngine.forLab(labId)
            assertTrue("Expected >= 2 drills for ${labId.code}", labDrills.size >= 2)
        }
        val conceptTags = FormulaDrillEngine.allDrills.map { it.conceptTag }
        assertEquals("Concept tags must be globally unique", conceptTags.size, conceptTags.distinct().size)
    }

    @Test
    fun `every drill has 3 unique non-blank distractors distinct from the exact answer in ES and EN`() {
        FormulaDrillEngine.allDrills.forEach { drill ->
            assertTrue(drill.promptEs.isNotBlank())
            assertTrue(drill.promptEn.isNotBlank())
            assertTrue(drill.derivationEs.isNotBlank())
            assertTrue(drill.derivationEn.isNotBlank())
            assertTrue(drill.conceptTag.startsWith("formula_${drill.labId.name.lowercase()}_"))

            val esOptions = listOf(drill.correctEs) + drill.distractorsEs
            assertEquals("ES must have 4 options for ${drill.id}", 4, esOptions.size)
            assertEquals("ES options must be unique for ${drill.id}", 4, esOptions.distinct().size)
            assertFalse("ES distractors must not match correct answer for ${drill.id}", drill.distractorsEs.contains(drill.correctEs))

            val enOptions = listOf(drill.correctEn) + drill.distractorsEn
            assertEquals("EN must have 4 options for ${drill.id}", 4, enOptions.size)
            assertEquals("EN options must be unique for ${drill.id}", 4, enOptions.distinct().size)
            assertFalse("EN distractors must not match correct answer for ${drill.id}", drill.distractorsEn.contains(drill.correctEn))
        }
    }

    @Test
    fun `shuffledOptions is deterministic per seed and tracks exact correctIndex`() {
        val drill = FormulaDrillEngine.forLab(StemLabId.SHANNON).first()
        val firstRun = FormulaDrillEngine.shuffledOptions(drill, seed = 2026L, isSpanish = true)
        val secondRun = FormulaDrillEngine.shuffledOptions(drill, seed = 2026L, isSpanish = true)
        assertEquals(firstRun, secondRun)
        assertEquals(4, firstRun.options.size)
        assertEquals(drill.correctEs, firstRun.options[firstRun.correctIndex])

        val enRun = FormulaDrillEngine.shuffledOptions(drill, seed = 2026L, isSpanish = false)
        assertEquals(drill.correctEn, enRun.options[enRun.correctIndex])
    }
}

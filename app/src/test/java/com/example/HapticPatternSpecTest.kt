package com.example

import com.example.core.engine.SemanticHapticPatterns
import com.example.core.engine.SemanticHapticType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HapticPatternSpecTest {

    @Test
    fun allSemanticHapticTypes_haveValidPatternSpecs() {
        for (type in SemanticHapticType.entries) {
            val spec = SemanticHapticPatterns.specFor(type)
            assertEquals(type, spec.type)
            assertTrue("timings must not be empty for $type", spec.timingsMs.isNotEmpty())
            assertEquals(
                "timings and amplitudes lengths must match for $type",
                spec.timingsMs.size,
                spec.amplitudes.size
            )
            assertTrue("even-length waveform alignment expected for $type", spec.timingsMs.size % 2 == 0)
            assertTrue("fallbackOneShotMs must be > 0 for $type", spec.fallbackOneShotMs > 0L)
            assertTrue("fallbackAmplitude must be in 1..255 for $type", spec.fallbackAmplitude in 1..255)

            for (i in spec.timingsMs.indices) {
                val t = spec.timingsMs[i]
                val amp = spec.amplitudes[i]
                assertTrue("amplitude out of bounds [0,255] at $type[$i]: $amp", amp in 0..255)
                if (i == 0) {
                    assertTrue("initial delay must be >= 0 at $type[0]", t >= 0L)
                    assertEquals("initial delay amplitude must be 0 at $type[0]", 0, amp)
                } else {
                    assertTrue("duration must be > 0 at $type[$i]: $t", t > 0L)
                }
                if (i % 2 == 1) {
                    assertTrue("active beat amplitude must be > 0 at $type[$i]: $amp", amp > 0)
                } else {
                    assertEquals("pause amplitude must be 0 at $type[$i]", 0, amp)
                }
            }
        }
    }

    @Test
    fun errorAndLevelUpPatterns_matchCanonicalWaveformTimings() {
        assertTrue(SemanticHapticPatterns.MISS_OR_ERROR.isWaveform)
        assertTrue(
            SemanticHapticPatterns.MISS_OR_ERROR.timingsMs.contentEquals(longArrayOf(0L, 18L, 45L, 22L))
        )
        assertTrue(SemanticHapticPatterns.LEVEL_UP.isWaveform)
        assertTrue(
            SemanticHapticPatterns.LEVEL_UP.timingsMs.contentEquals(longArrayOf(0L, 20L, 40L, 24L, 40L, 32L))
        )
    }

    @Test
    fun registryContainsAllEnumEntriesExactlyOnce() {
        assertEquals(SemanticHapticType.entries.size, SemanticHapticPatterns.all.size)
        assertEquals(
            SemanticHapticType.entries.toSet(),
            SemanticHapticPatterns.all.map { it.type }.toSet()
        )
    }
}

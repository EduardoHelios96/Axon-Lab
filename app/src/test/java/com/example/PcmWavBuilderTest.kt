package com.example

import com.example.core.audio.AudioBackend
import com.example.core.audio.PcmWavBuilder
import com.example.core.audio.SoundCue
import com.example.core.engine.StateSchemaMigrator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PcmWavBuilderTest {

    private fun readIntLE(bytes: ByteArray, offset: Int): Int {
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)
    }

    private fun readShortLE(bytes: ByteArray, offset: Int): Int {
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8)
    }

    private fun readAscii(bytes: ByteArray, offset: Int, len: Int): String =
        String(bytes, offset, len, Charsets.US_ASCII)

    @Test
    fun wavHeaderMatchesRiffPcmSpecForEveryCue() {
        for (cue in SoundCue.entries) {
            val samples = PcmWavBuilder.synthesizeCue(cue)
            val wav = PcmWavBuilder.buildWav(cue)
            val expectedDataSize = samples.size * 2

            assertTrue("Cue ${cue.name} must produce samples", samples.isNotEmpty())
            assertEquals("RIFF", readAscii(wav, 0, 4))
            assertEquals(36 + expectedDataSize, readIntLE(wav, 4))
            assertEquals("WAVE", readAscii(wav, 8, 4))
            assertEquals("fmt ", readAscii(wav, 12, 4))
            assertEquals(16, readIntLE(wav, 16))
            assertEquals(1, readShortLE(wav, 20))
            assertEquals(1, readShortLE(wav, 22))
            assertEquals(44100, readIntLE(wav, 24))
            assertEquals(88200, readIntLE(wav, 28))
            assertEquals(2, readShortLE(wav, 32))
            assertEquals(16, readShortLE(wav, 34))
            assertEquals("data", readAscii(wav, 36, 4))
            assertEquals(expectedDataSize, readIntLE(wav, 40))
            assertEquals(44 + expectedDataSize, wav.size)
        }
    }

    @Test
    fun everyCueHasAudiblePeakAndStrictClampBounds() {
        for (cue in SoundCue.entries) {
            val samples = PcmWavBuilder.synthesizeCue(cue)
            var peak = 0
            for (s in samples) {
                val v = s.toInt()
                assertTrue("Sample $v out of [-32767, 32767] for ${cue.name}", v in -32767..32767)
                val a = abs(v)
                if (a > peak) peak = a
            }
            assertTrue("Cue ${cue.name} peak $peak too quiet (expected > 1000)", peak > 1000)
        }
    }

    @Test
    fun audioTestChimeIsLoudAnd600Ms() {
        val samples = PcmWavBuilder.synthesizeCue(SoundCue.TEST_CHIME)
        assertEquals(26460, samples.size)
        val peak = samples.maxOf { abs(it.toInt()) }
        assertTrue("TEST_CHIME peak $peak should be prominent", peak >= 18000)
        assertEquals(0, samples.first().toInt())
        assertEquals(0, samples.last().toInt())
    }

    @Test
    fun audioBackendFromIdFallsBackToSoundPool() {
        assertEquals(AudioBackend.SOUND_POOL, AudioBackend.fromId(null))
        assertEquals(AudioBackend.SOUND_POOL, AudioBackend.fromId("unknown_backend"))
        assertEquals(AudioBackend.SOUND_POOL, AudioBackend.fromId("sound_pool"))
        assertEquals(AudioBackend.TONE_GEN, AudioBackend.fromId("TONE_GEN"))
        assertEquals(AudioBackend.AUDIO_TRACK, AudioBackend.fromId("audio_track"))
    }

    @Test
    fun stateSchemaMigratorHandlesAdditiveAudioPrefsSafely() {
        val legacy = StateSchemaMigrator.migrate(rawVersion = 1, snapshotMap = emptyMap())
        assertEquals(AudioBackend.SOUND_POOL.id, legacy.audioBackendId)
        assertEquals(0.85f, legacy.audioMasterVolume, 0.0001f)

        val clampedHigh = StateSchemaMigrator.migrate(
            rawVersion = 2,
            snapshotMap = mapOf("audioBackend" to "tone_gen", "audioMasterVolume" to 2.75)
        )
        assertEquals(AudioBackend.TONE_GEN.id, clampedHigh.audioBackendId)
        assertEquals(1.0f, clampedHigh.audioMasterVolume, 0.0001f)

        val clampedLow = StateSchemaMigrator.migrate(
            rawVersion = 2,
            snapshotMap = mapOf("audioBackend" to "invalid", "audioMasterVolume" to -0.4)
        )
        assertEquals(AudioBackend.SOUND_POOL.id, clampedLow.audioBackendId)
        assertEquals(0.0f, clampedLow.audioMasterVolume, 0.0001f)

        val nanSafe = StateSchemaMigrator.migrate(
            rawVersion = 2,
            snapshotMap = mapOf("audioMasterVolume" to Double.NaN)
        )
        assertEquals(0.85f, nanSafe.audioMasterVolume, 0.0001f)
    }
}

package com.example.core.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Persisted audio backend selector for AXON-LAB ornamental sound bus.
 * Pure Kotlin JVM — zero Android dependencies.
 */
enum class AudioBackend(val id: String, val label: String) {
    SOUND_POOL("sound_pool", "SoundPool"),
    TONE_GEN("tone_gen", "ToneGen"),
    AUDIO_TRACK("audio_track", "AudioTrack");

    companion object {
        fun fromId(id: String?): AudioBackend =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: SOUND_POOL
    }
}

/**
 * Strictly ornamental sound cues for AXON-LAB UI, cognitive protocols, and STEM labs.
 * Pure Kotlin JVM — zero Android dependencies.
 */
enum class SoundCue(
    val fileName: String,
    val durationMs: Int,
    val peakAmplitude: Double
) {
    UI_TAP("ui_tap.wav", 90, 0.34),
    NAV_TAB("nav_tab.wav", 110, 0.32),
    TOGGLE_ON("toggle_on.wav", 115, 0.36),
    TOGGLE_OFF("toggle_off.wav", 115, 0.32),
    STIMULUS("stimulus.wav", 80, 0.30),
    HIT("hit.wav", 180, 0.56),
    MISS("miss.wav", 220, 0.52),
    SNAP("snap.wav", 100, 0.42),
    LEVEL_UP("level_up.wav", 420, 0.64),
    TEST_CHIME("test_chime.wav", 600, 0.85)
}

/**
 * Pure JVM procedural PCM + 44-byte RIFF/WAVE little-endian encoder.
 * Every cue includes a smooth 5ms cosine fade-in and 15ms cosine fade-out to avoid clicks/pops.
 */
object PcmWavBuilder {

    const val SAMPLE_RATE: Int = 44100
    const val HEADER_SIZE_BYTES: Int = 44
    private const val FADE_IN_MS: Double = 5.0
    private const val FADE_OUT_MS: Double = 15.0
    private const val PCM_SCALE: Double = 32767.0
    private const val PCM_LIMIT: Int = 32767

    fun synthesizeCue(cue: SoundCue, sampleRate: Int = SAMPLE_RATE): ShortArray {
        return when (cue) {
            SoundCue.UI_TAP -> synthesizeNotes(
                notes = doubleArrayOf(980.0),
                durationMs = cue.durationMs,
                peakAmplitude = cue.peakAmplitude,
                decayRate = 9.0,
                harmonic2 = 0.14,
                sampleRate = sampleRate
            )
            SoundCue.NAV_TAB -> synthesizeNotes(
                notes = doubleArrayOf(420.0),
                durationMs = cue.durationMs,
                peakAmplitude = cue.peakAmplitude,
                decayRate = 6.5,
                harmonic2 = 0.22,
                sampleRate = sampleRate
            )
            SoundCue.TOGGLE_ON -> synthesizeGlide(
                startHz = 440.0,
                endHz = 660.0,
                durationMs = cue.durationMs,
                peakAmplitude = cue.peakAmplitude,
                sampleRate = sampleRate
            )
            SoundCue.TOGGLE_OFF -> synthesizeGlide(
                startHz = 600.0,
                endHz = 380.0,
                durationMs = cue.durationMs,
                peakAmplitude = cue.peakAmplitude,
                sampleRate = sampleRate
            )
            SoundCue.STIMULUS -> synthesizeNotes(
                notes = doubleArrayOf(784.0),
                durationMs = cue.durationMs,
                peakAmplitude = cue.peakAmplitude,
                decayRate = 7.5,
                harmonic2 = 0.10,
                sampleRate = sampleRate
            )
            SoundCue.HIT -> synthesizeNotes(
                notes = doubleArrayOf(659.25, 880.00),
                durationMs = cue.durationMs,
                peakAmplitude = cue.peakAmplitude,
                decayRate = 4.2,
                harmonic2 = 0.20,
                sampleRate = sampleRate
            )
            SoundCue.MISS -> synthesizeDoubleThud(
                freqHz = 155.0,
                durationMs = cue.durationMs,
                peakAmplitude = cue.peakAmplitude,
                sampleRate = sampleRate
            )
            SoundCue.SNAP -> synthesizeNotes(
                notes = doubleArrayOf(1174.66),
                durationMs = cue.durationMs,
                peakAmplitude = cue.peakAmplitude,
                decayRate = 8.5,
                harmonic2 = 0.25,
                sampleRate = sampleRate
            )
            SoundCue.LEVEL_UP -> synthesizeNotes(
                notes = doubleArrayOf(523.25, 659.25, 783.99),
                durationMs = cue.durationMs,
                peakAmplitude = cue.peakAmplitude,
                decayRate = 3.0,
                harmonic2 = 0.22,
                sampleRate = sampleRate
            )
            SoundCue.TEST_CHIME -> synthesizeTestChime(
                durationMs = cue.durationMs,
                peakAmplitude = cue.peakAmplitude,
                sampleRate = sampleRate
            )
        }
    }

    fun buildWav(cue: SoundCue, sampleRate: Int = SAMPLE_RATE): ByteArray {
        val pcm = synthesizeCue(cue, sampleRate)
        return encodeWav(pcm, sampleRate)
    }

    /**
     * Encodes 16-bit mono PCM samples into a standard 44-byte RIFF/WAVE little-endian byte array.
     */
    fun encodeWav(samples: ShortArray, sampleRate: Int = SAMPLE_RATE): ByteArray {
        val safeRate = sampleRate.coerceAtLeast(8000)
        val dataSize = samples.size * 2
        val chunkSize = 36 + dataSize
        val byteRate = safeRate * 2
        val out = ByteArray(HEADER_SIZE_BYTES + dataSize)

        // "RIFF"
        out[0] = 'R'.code.toByte()
        out[1] = 'I'.code.toByte()
        out[2] = 'F'.code.toByte()
        out[3] = 'F'.code.toByte()
        writeIntLE(out, 4, chunkSize)

        // "WAVE"
        out[8] = 'W'.code.toByte()
        out[9] = 'A'.code.toByte()
        out[10] = 'V'.code.toByte()
        out[11] = 'E'.code.toByte()

        // "fmt "
        out[12] = 'f'.code.toByte()
        out[13] = 'm'.code.toByte()
        out[14] = 't'.code.toByte()
        out[15] = ' '.code.toByte()
        writeIntLE(out, 16, 16)          // subchunk1Size = 16 (PCM)
        writeShortLE(out, 20, 1)         // audioFormat = 1 (PCM)
        writeShortLE(out, 22, 1)         // numChannels = 1 (mono)
        writeIntLE(out, 24, safeRate)    // sampleRate
        writeIntLE(out, 28, byteRate)    // byteRate = sampleRate * 2
        writeShortLE(out, 32, 2)         // blockAlign = 2
        writeShortLE(out, 34, 16)        // bitsPerSample = 16

        // "data"
        out[36] = 'd'.code.toByte()
        out[37] = 'a'.code.toByte()
        out[38] = 't'.code.toByte()
        out[39] = 'a'.code.toByte()
        writeIntLE(out, 40, dataSize)

        var pos = HEADER_SIZE_BYTES
        for (s in samples) {
            val clamped = s.toInt().coerceIn(-PCM_LIMIT, PCM_LIMIT)
            out[pos] = (clamped and 0xFF).toByte()
            out[pos + 1] = ((clamped ushr 8) and 0xFF).toByte()
            pos += 2
        }
        return out
    }

    private fun synthesizeNotes(
        notes: DoubleArray,
        durationMs: Int,
        peakAmplitude: Double,
        decayRate: Double,
        harmonic2: Double,
        sampleRate: Int
    ): ShortArray {
        val total = ((sampleRate * durationMs) / 1000.0).roundToInt().coerceAtLeast(1)
        val out = ShortArray(total)
        val segCount = notes.size.coerceAtLeast(1)
        val segLen = (total / segCount).coerceAtLeast(1)
        val fadeIn = ((sampleRate * FADE_IN_MS) / 1000.0).roundToInt().coerceAtLeast(1)
        val fadeOut = ((sampleRate * FADE_OUT_MS) / 1000.0).roundToInt().coerceAtLeast(1)
        val w1 = 1.0 - harmonic2

        for (i in 0 until total) {
            val segIdx = (i / segLen).coerceAtMost(segCount - 1)
            val localIdx = i - (segIdx * segLen)
            val segProgress = localIdx.toDouble() / segLen.toDouble()
            val freq = notes[segIdx]
            val t = i.toDouble() / sampleRate.toDouble()
            val raw = sin(2.0 * PI * freq * t) * w1 + sin(4.0 * PI * freq * t) * harmonic2
            val env = exp(-decayRate * segProgress) * edgeFade(i, total, fadeIn, fadeOut)
            out[i] = clampSample(raw * peakAmplitude * env)
        }
        return out
    }

    private fun synthesizeGlide(
        startHz: Double,
        endHz: Double,
        durationMs: Int,
        peakAmplitude: Double,
        sampleRate: Int
    ): ShortArray {
        val total = ((sampleRate * durationMs) / 1000.0).roundToInt().coerceAtLeast(1)
        val out = ShortArray(total)
        val fadeIn = ((sampleRate * FADE_IN_MS) / 1000.0).roundToInt().coerceAtLeast(1)
        val fadeOut = ((sampleRate * FADE_OUT_MS) / 1000.0).roundToInt().coerceAtLeast(1)
        var phase = 0.0

        for (i in 0 until total) {
            val p = i.toDouble() / (total - 1).coerceAtLeast(1).toDouble()
            val freq = startHz + (endHz - startHz) * p
            phase += (2.0 * PI * freq) / sampleRate.toDouble()
            val raw = sin(phase) * 0.85 + sin(phase * 2.0) * 0.15
            val env = (0.45 + 0.55 * (1.0 - p * 0.5)) * edgeFade(i, total, fadeIn, fadeOut)
            out[i] = clampSample(raw * peakAmplitude * env)
        }
        return out
    }

    private fun synthesizeDoubleThud(
        freqHz: Double,
        durationMs: Int,
        peakAmplitude: Double,
        sampleRate: Int
    ): ShortArray {
        val total = ((sampleRate * durationMs) / 1000.0).roundToInt().coerceAtLeast(1)
        val out = ShortArray(total)
        val half = total / 2
        val gapEnd = (half + (sampleRate * 0.025).roundToInt()).coerceAtMost(total)
        val fadeIn = ((sampleRate * FADE_IN_MS) / 1000.0).roundToInt().coerceAtLeast(1)
        val fadeOut = ((sampleRate * FADE_OUT_MS) / 1000.0).roundToInt().coerceAtLeast(1)

        for (i in 0 until total) {
            val localEnv = when {
                i < half -> exp(-5.2 * (i.toDouble() / half.coerceAtLeast(1)))
                i < gapEnd -> 0.0
                else -> {
                    val j = i - gapEnd
                    val len = (total - gapEnd).coerceAtLeast(1)
                    0.82 * exp(-5.0 * (j.toDouble() / len))
                }
            }
            val t = i.toDouble() / sampleRate.toDouble()
            val pitch = if (i < half) freqHz else freqHz * 0.86
            val raw = sin(2.0 * PI * pitch * t) * 0.88 + sin(4.0 * PI * pitch * t) * 0.12
            val env = localEnv * edgeFade(i, total, fadeIn, fadeOut)
            out[i] = clampSample(raw * peakAmplitude * env)
        }
        return out
    }

    private fun synthesizeTestChime(
        durationMs: Int,
        peakAmplitude: Double,
        sampleRate: Int
    ): ShortArray {
        val notes = doubleArrayOf(440.0, 660.0, 880.0)
        val total = ((sampleRate * durationMs) / 1000.0).roundToInt().coerceAtLeast(1)
        val out = ShortArray(total)
        val segLen = (total / notes.size).coerceAtLeast(1)
        val fadeIn = ((sampleRate * FADE_IN_MS) / 1000.0).roundToInt().coerceAtLeast(1)
        val fadeOut = ((sampleRate * FADE_OUT_MS) / 1000.0).roundToInt().coerceAtLeast(1)
        var phase = 0.0

        for (i in 0 until total) {
            val segIdx = (i / segLen).coerceAtMost(notes.size - 1)
            val localIdx = i - (segIdx * segLen)
            val segProgress = localIdx.toDouble() / segLen.toDouble()
            val freq = notes[segIdx]
            phase += (2.0 * PI * freq) / sampleRate.toDouble()
            // Full, rich sustained chime so Bluetooth wake-up / OEM amp fade-in cannot swallow it
            val raw = sin(phase) * 0.78 + sin(phase * 2.0) * 0.22
            val noteEnv = (0.72 + 0.28 * exp(-1.8 * segProgress))
            val env = noteEnv * edgeFade(i, total, fadeIn, fadeOut)
            out[i] = clampSample(raw * peakAmplitude * env)
        }
        return out
    }

    private fun edgeFade(index: Int, total: Int, fadeIn: Int, fadeOut: Int): Double {
        val inGain = if (index < fadeIn) {
            0.5 * (1.0 - cos(PI * index.toDouble() / fadeIn.toDouble()))
        } else 1.0
        val fromEnd = total - 1 - index
        val outGain = if (fromEnd < fadeOut) {
            0.5 * (1.0 - cos(PI * fromEnd.toDouble() / fadeOut.toDouble()))
        } else 1.0
        return inGain * outGain
    }

    private fun clampSample(value: Double): Short {
        val v = (value * PCM_SCALE).roundToInt().coerceIn(-PCM_LIMIT, PCM_LIMIT)
        return v.toShort()
    }

    private fun writeIntLE(dst: ByteArray, offset: Int, value: Int) {
        dst[offset] = (value and 0xFF).toByte()
        dst[offset + 1] = ((value ushr 8) and 0xFF).toByte()
        dst[offset + 2] = ((value ushr 16) and 0xFF).toByte()
        dst[offset + 3] = ((value ushr 24) and 0xFF).toByte()
    }

    private fun writeShortLE(dst: ByteArray, offset: Int, value: Int) {
        dst[offset] = (value and 0xFF).toByte()
        dst[offset + 1] = ((value ushr 8) and 0xFF).toByte()
    }
}

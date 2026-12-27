package com.example.core.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Lightweight, zero-asset procedural PCM audio synthesizer.
 *
 * Uses AudioTrack MODE_STATIC at 44100 Hz, 16-bit mono (CHANNEL_OUT_MONO),
 * AudioAttributes.USAGE_GAME, strictly calls write() BEFORE play(),
 * and uses stop() + reloadStaticData() on replay.
 *
 * All native audio operations are wrapped defensively so the app never crashes
 * on muted, restricted, or headless audio environments.
 */
class ProceduralAudioEngine {

    @Volatile
    var isEnabled: Boolean = true

    @Volatile
    private var bus: AxonSoundEngine? = null

    private val tracks = ConcurrentHashMap<Cue, AudioTrack>()
    private val lock = Any()

    fun attachBus(engine: AxonSoundEngine) {
        bus = engine
    }

    enum class Cue(val frequenciesHz: DoubleArray, val durationMs: Int, val volume: Double) {
        // Distinct musical scale cues mapped 1:1 to Dual N-Back letters (C, H, K, L, Q, R, S, T)
        LETTER_0(doubleArrayOf(261.63), 180, 0.40), // C4
        LETTER_1(doubleArrayOf(293.66), 180, 0.40), // D4
        LETTER_2(doubleArrayOf(329.63), 180, 0.40), // E4
        LETTER_3(doubleArrayOf(349.23), 180, 0.40), // F4
        LETTER_4(doubleArrayOf(392.00), 180, 0.40), // G4
        LETTER_5(doubleArrayOf(440.00), 180, 0.40), // A4
        LETTER_6(doubleArrayOf(493.88), 180, 0.40), // B4
        LETTER_7(doubleArrayOf(523.25), 180, 0.40), // C5

        // Crisp psychomotor feedback tones
        HIT(doubleArrayOf(659.25, 880.00), 110, 0.30),
        MISS(doubleArrayOf(185.00), 160, 0.32),
        TICK(doubleArrayOf(587.33), 45, 0.16),
        FLASH(doubleArrayOf(987.77), 55, 0.18),
        LEVEL_UP(doubleArrayOf(523.25, 659.25, 783.99), 260, 0.34),

        // Subtle distinct STEM Lab cues (harmonic fifth, optical lock ping, low exam pulse)
        STEM_EXACT_MATCH(doubleArrayOf(523.25, 783.99), 220, 0.28),
        OPTIK_LOCK(doubleArrayOf(1174.66), 95, 0.22),
        EXAM_TICK(doubleArrayOf(220.00), 55, 0.12);

        companion object {
            private val letters = arrayOf(
                LETTER_0, LETTER_1, LETTER_2, LETTER_3,
                LETTER_4, LETTER_5, LETTER_6, LETTER_7
            )

            fun forLetterIndex(index: Int): Cue =
                letters[index.coerceIn(0, letters.lastIndex)]
        }
    }

    fun play(cue: Cue) {
        if (!isEnabled) return
        val delegated = bus
        if (delegated != null) {
            delegated.play(mapToSoundCue(cue))
            return
        }
        synchronized(lock) {
            runCatching {
                val track = tracks.getOrPut(cue) { buildStaticTrack(cue) ?: return }
                if (track.state != AudioTrack.STATE_INITIALIZED) return
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.stop()
                }
                track.reloadStaticData()
                track.play()
            }
        }
    }

    private fun mapToSoundCue(cue: Cue): SoundCue = when (cue) {
        Cue.HIT, Cue.STEM_EXACT_MATCH -> SoundCue.HIT
        Cue.MISS -> SoundCue.MISS
        Cue.TICK, Cue.EXAM_TICK -> SoundCue.UI_TAP
        Cue.FLASH -> SoundCue.STIMULUS
        Cue.OPTIK_LOCK -> SoundCue.SNAP
        Cue.LEVEL_UP -> SoundCue.LEVEL_UP
        Cue.LETTER_0, Cue.LETTER_1, Cue.LETTER_2, Cue.LETTER_3,
        Cue.LETTER_4, Cue.LETTER_5, Cue.LETTER_6, Cue.LETTER_7 -> SoundCue.STIMULUS
    }

    fun playLetterIndex(index: Int) {
        play(Cue.forLetterIndex(index))
    }

    fun playHit() = play(Cue.HIT)
    fun playMiss() = play(Cue.MISS)
    fun playTick() = play(Cue.TICK)
    fun playFlash() = play(Cue.FLASH)
    fun playLevelUp() = play(Cue.LEVEL_UP)
    fun playStemExactMatch() = play(Cue.STEM_EXACT_MATCH)
    fun playOptikLock() = play(Cue.OPTIK_LOCK)
    fun playExamTick() = play(Cue.EXAM_TICK)

    fun release() {
        bus = null
        synchronized(lock) {
            tracks.values.forEach { track ->
                runCatching {
                    if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        track.stop()
                    }
                    track.flush()
                    track.release()
                }
            }
            tracks.clear()
        }
    }

    private fun buildStaticTrack(cue: Cue): AudioTrack? {
        val sampleRate = 44100
        val pcm = synthesizePcm(
            sampleRate = sampleRate,
            frequencies = cue.frequenciesHz,
            durationMs = cue.durationMs,
            amplitude = cue.volume
        )
        val bufferSizeBytes = pcm.size * 2
        if (bufferSizeBytes <= 0) return null

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val format = AudioFormat.Builder()
            .setSampleRate(sampleRate)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()

        return runCatching {
            val track = AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(bufferSizeBytes)
                .build()

            if (track.state != AudioTrack.STATE_INITIALIZED) {
                track.release()
                return@runCatching null
            }

            // CRITICAL: write() MUST be called before play() on MODE_STATIC tracks.
            val written = track.write(pcm, 0, pcm.size)
            if (written <= 0) {
                track.release()
                return@runCatching null
            }
            track
        }.getOrNull()
    }

    private fun synthesizePcm(
        sampleRate: Int,
        frequencies: DoubleArray,
        durationMs: Int,
        amplitude: Double
    ): ShortArray {
        val totalSamples = ((sampleRate * durationMs) / 1000.0).toInt().coerceAtLeast(1)
        val output = ShortArray(totalSamples)
        val segmentCount = frequencies.size.coerceAtLeast(1)
        val segLen = (totalSamples / segmentCount).coerceAtLeast(1)
        val attackSamples = (sampleRate * 0.008).toInt().coerceAtLeast(1)

        for (i in 0 until totalSamples) {
            val segIdx = (i / segLen).coerceAtMost(segmentCount - 1)
            val localIdx = i - (segIdx * segLen)
            val freq = frequencies[segIdx]

            val t = i.toDouble() / sampleRate.toDouble()
            // Subtle harmonic richness so tones sound crisp on phone speakers
            val wave = sin(2.0 * PI * freq * t) * 0.80 +
                sin(4.0 * PI * freq * t) * 0.20

            val segProgress = localIdx.toDouble() / segLen.toDouble()
            val attack = if (localIdx < attackSamples) localIdx.toDouble() / attackSamples else 1.0
            val decay = exp(-3.4 * segProgress)
            val envelope = attack * decay

            val sample = (wave * amplitude * envelope * Short.MAX_VALUE)
                .toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            output[i] = sample.toShort()
        }
        return output
    }
}

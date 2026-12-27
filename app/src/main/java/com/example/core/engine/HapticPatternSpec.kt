package com.example.core.engine

/**
 * Pure Kotlin JVM semantic haptic pattern definitions.
 * Zero android.*, zero androidx.*, zero org.json.* dependencies so unit tests run directly on JVM.
 */
enum class SemanticHapticType {
    TICK,
    HIT,
    MISS_OR_ERROR,
    SNAP,
    LEVEL_UP
}

data class HapticPatternSpec(
    val type: SemanticHapticType,
    val timingsMs: LongArray,
    val amplitudes: IntArray,
    val fallbackOneShotMs: Long,
    val fallbackAmplitude: Int,
    val isWaveform: Boolean
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is HapticPatternSpec) return false
        return type == other.type &&
            timingsMs.contentEquals(other.timingsMs) &&
            amplitudes.contentEquals(other.amplitudes) &&
            fallbackOneShotMs == other.fallbackOneShotMs &&
            fallbackAmplitude == other.fallbackAmplitude &&
            isWaveform == other.isWaveform
    }

    override fun hashCode(): Int {
        var result = type.hashCode()
        result = 31 * result + timingsMs.contentHashCode()
        result = 31 * result + amplitudes.contentHashCode()
        result = 31 * result + fallbackOneShotMs.hashCode()
        result = 31 * result + fallbackAmplitude
        result = 31 * result + isWaveform.hashCode()
        return result
    }
}

object SemanticHapticPatterns {

    val TICK: HapticPatternSpec = HapticPatternSpec(
        type = SemanticHapticType.TICK,
        timingsMs = longArrayOf(0L, 12L),
        amplitudes = intArrayOf(0, 72),
        fallbackOneShotMs = 12L,
        fallbackAmplitude = 72,
        isWaveform = false
    )

    val HIT: HapticPatternSpec = HapticPatternSpec(
        type = SemanticHapticType.HIT,
        timingsMs = longArrayOf(0L, 20L),
        amplitudes = intArrayOf(0, 175),
        fallbackOneShotMs = 20L,
        fallbackAmplitude = 175,
        isWaveform = false
    )

    val MISS_OR_ERROR: HapticPatternSpec = HapticPatternSpec(
        type = SemanticHapticType.MISS_OR_ERROR,
        timingsMs = longArrayOf(0L, 18L, 45L, 22L),
        amplitudes = intArrayOf(0, 190, 0, 220),
        fallbackOneShotMs = 22L,
        fallbackAmplitude = 200,
        isWaveform = true
    )

    val SNAP: HapticPatternSpec = HapticPatternSpec(
        type = SemanticHapticType.SNAP,
        timingsMs = longArrayOf(0L, 16L),
        amplitudes = intArrayOf(0, 140),
        fallbackOneShotMs = 16L,
        fallbackAmplitude = 140,
        isWaveform = false
    )

    val LEVEL_UP: HapticPatternSpec = HapticPatternSpec(
        type = SemanticHapticType.LEVEL_UP,
        timingsMs = longArrayOf(0L, 20L, 40L, 24L, 40L, 32L),
        amplitudes = intArrayOf(0, 110, 0, 170, 0, 240),
        fallbackOneShotMs = 32L,
        fallbackAmplitude = 220,
        isWaveform = true
    )

    val all: List<HapticPatternSpec> = listOf(TICK, HIT, MISS_OR_ERROR, SNAP, LEVEL_UP)

    fun specFor(type: SemanticHapticType): HapticPatternSpec = when (type) {
        SemanticHapticType.TICK -> TICK
        SemanticHapticType.HIT -> HIT
        SemanticHapticType.MISS_OR_ERROR -> MISS_OR_ERROR
        SemanticHapticType.SNAP -> SNAP
        SemanticHapticType.LEVEL_UP -> LEVEL_UP
    }
}

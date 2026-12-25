package com.example.core.engine

import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Pure JVM procedural Chaos Mutator engine (zero android.* imports).
 * Activates automatically when recent accuracy >= 85% or when manually opted in.
 */
enum class ChaosMutator(
    val id: String,
    val badgeEs: String,
    val badgeEn: String,
    val ruleEs: String,
    val ruleEn: String
) {
    NONE(
        id = "none",
        badgeEs = "Estándar",
        badgeEn = "Standard",
        ruleEs = "Condiciones estándar sin modificadores.",
        ruleEn = "Standard conditions with no mutators."
    ),
    NO_HINTS(
        id = "no_hints",
        badgeEs = "SIN PISTAS",
        badgeEn = "NO HINTS",
        ruleEs = "Pistas y derivaciones ocultas hasta confirmar respuesta.",
        ruleEn = "Step hints and derivations hidden until after submit."
    ),
    DISTRACTOR_NOISE(
        id = "distractor_noise",
        badgeEs = "RUIDO",
        badgeEn = "NOISE",
        ruleEs = "Incluye distractores plausibles irrelevantes en el enunciado.",
        ruleEn = "Adds plausible irrelevant distractor values to the prompt."
    ),
    REVERSE_CONSTRAINT(
        id = "reverse_constraint",
        badgeEs = "INVERSO",
        badgeEn = "REVERSE",
        ruleEs = "Restricción invertida: razona la causa o entrada objetivo.",
        ruleEn = "Inverted constraint: solve input/cause instead of output."
    ),
    SPEED_PRESSURE(
        id = "speed_pressure",
        badgeEs = "TIEMPO −20%",
        badgeEn = "TIME −20%",
        ruleEs = "Ventana de tiempo reducida un 20% para evitar piloto automático.",
        ruleEn = "Soft timer window cut by 20% to break autopilot."
    );

    val isActive: Boolean get() = this != NONE

    fun badge(isSpanish: Boolean): String = if (isSpanish) badgeEs else badgeEn
    fun rule(isSpanish: Boolean): String = if (isSpanish) ruleEs else ruleEn

    companion object {
        val ACTIVE_POOL: List<ChaosMutator> = listOf(
            NO_HINTS,
            DISTRACTOR_NOISE,
            REVERSE_CONSTRAINT,
            SPEED_PRESSURE
        )
    }
}

object MutatorEngine {

    const val ACTIVATION_ACCURACY_PERCENT: Double = 85.0
    const val SPEED_PRESSURE_FACTOR: Double = 0.80

    fun isEligible(recentAccuracyPercent: Double, manualOptIn: Boolean = false): Boolean =
        manualOptIn || recentAccuracyPercent >= ACTIVATION_ACCURACY_PERCENT

    /**
     * Deterministic seeded selection for reproducible tests and consistent session runs.
     * Falls back safely to [ChaosMutator.NONE] below the 85% threshold unless manualOptIn is true.
     */
    fun selectMutator(
        recentAccuracyPercent: Double,
        seed: Long,
        manualOptIn: Boolean = false
    ): ChaosMutator {
        if (!isEligible(recentAccuracyPercent, manualOptIn)) return ChaosMutator.NONE
        val rng = Random(seed)
        val idx = rng.nextInt(ChaosMutator.ACTIVE_POOL.size)
        return ChaosMutator.ACTIVE_POOL[idx]
    }

    fun adjustedTimerSec(baseDurationSec: Int, mutator: ChaosMutator): Int {
        val safeBase = baseDurationSec.coerceAtLeast(10)
        return if (mutator == ChaosMutator.SPEED_PRESSURE) {
            (safeBase * SPEED_PRESSURE_FACTOR).roundToInt().coerceAtLeast(10)
        } else {
            safeBase
        }
    }

    fun distractorValue(seed: Long, base: Int = 12): Int {
        val rng = Random(seed xor 0x5A3C9E1BL)
        return base + rng.nextInt(3, 19)
    }
}

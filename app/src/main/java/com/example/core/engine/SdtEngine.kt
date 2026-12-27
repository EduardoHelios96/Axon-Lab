package com.example.core.engine

import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Pure Kotlin JVM Signal Detection Theory engine (Green & Swets, 1966; Stanislaw & Todorov, 1999)
 * with Hautus (1995) log-linear edge correction and Acklam (2003) inverse normal CDF approximation.
 * Zero android.*, zero androidx.*, zero org.json.* dependencies.
 */
enum class SdtBias(val labelEs: String, val labelEn: String) {
    LIBERAL("Liberal / Impulsivo", "Liberal / Impulsive"),
    NEUTRAL("Neutral / Equilibrado", "Neutral / Balanced"),
    CONSERVATIVE("Conservador / Cauto", "Conservative / Cautious");

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
}

data class SdtResult(
    val hitRate: Double,
    val falseAlarmRate: Double,
    val dPrime: Double,
    val criterion: Double,
    val biasLabel: String,
    val isValid: Boolean,
    val bias: SdtBias = SdtBias.NEUTRAL
) {
    fun localizedBias(isSpanish: Boolean): String = bias.label(isSpanish)
}

object SdtEngine {

    const val MIN_PROB: Double = 1e-6
    const val MAX_PROB: Double = 1.0 - 1e-6
    const val LIBERAL_THRESHOLD: Double = -0.25
    const val CONSERVATIVE_THRESHOLD: Double = 0.25

    // Acklam (2003) inverse normal CDF rational approximation coefficients
    private const val A1 = -3.969683028665376e+01
    private const val A2 = 2.209460984245205e+02
    private const val A3 = -2.759285104469687e+02
    private const val A4 = 1.383577518672690e+02
    private const val A5 = -3.066479806614716e+01
    private const val A6 = 2.506628277459239e+00

    private const val B1 = -5.447609879822406e+01
    private const val B2 = 1.615858368580409e+02
    private const val B3 = -1.556989798598866e+02
    private const val B4 = 6.680131188771972e+01
    private const val B5 = -1.328068155288572e+01

    private const val C1 = -7.784894002430293e-03
    private const val C2 = -3.223964580411365e-01
    private const val C3 = -2.400758277161838e+00
    private const val C4 = -2.549732539343734e+00
    private const val C5 = 4.374664141464968e+00
    private const val C6 = 2.938163982698783e+00

    private const val D1 = 7.784695709041462e-03
    private const val D2 = 3.224671290700398e-01
    private const val D3 = 2.445134137142996e+00
    private const val D4 = 3.754408661907416e+00

    private const val P_LOW = 0.02425
    private const val P_HIGH = 1.0 - P_LOW

    /**
     * Computes inverse standard normal CDF Φ⁻¹(p) using Acklam (2003), clamped to [1e-6, 1 - 1e-6].
     * Relative accuracy is better than 1e-8 across the valid domain.
     */
    fun inverseNormalCdf(probability: Double): Double {
        val safe = if (probability.isFinite()) probability else 0.5
        val p = safe.coerceIn(MIN_PROB, MAX_PROB)
        return when {
            p < P_LOW -> {
                val q = sqrt(-2.0 * ln(p))
                (((((C1 * q + C2) * q + C3) * q + C4) * q + C5) * q + C6) /
                    ((((D1 * q + D2) * q + D3) * q + D4) * q + 1.0)
            }
            p <= P_HIGH -> {
                val q = p - 0.5
                val r = q * q
                (((((A1 * r + A2) * r + A3) * r + A4) * r + A5) * r + A6) * q /
                    (((((B1 * r + B2) * r + B3) * r + B4) * r + B5) * r + 1.0)
            }
            else -> {
                val q = sqrt(-2.0 * ln(1.0 - p))
                -(((((C1 * q + C2) * q + C3) * q + C4) * q + C5) * q + C6) /
                    ((((D1 * q + D2) * q + D3) * q + D4) * q + 1.0)
            }
        }
    }

    fun classifyBias(criterion: Double): SdtBias = when {
        !criterion.isFinite() -> SdtBias.NEUTRAL
        criterion < LIBERAL_THRESHOLD -> SdtBias.LIBERAL
        criterion > CONSERVATIVE_THRESHOLD -> SdtBias.CONSERVATIVE
        else -> SdtBias.NEUTRAL
    }

    /**
     * Computes Signal Detection Theory metrics with Hautus (1995) log-linear correction:
     * H = (hits + 0.5) / (targets + 1.0)
     * FA = (falseAlarms + 0.5) / (nonTargets + 1.0)
     * d' = Φ⁻¹(H) - Φ⁻¹(FA)
     * c  = -0.5 * (Φ⁻¹(H) + Φ⁻¹(FA))
     */
    fun compute(
        hits: Int,
        misses: Int,
        falseAlarms: Int,
        correctRejections: Int,
        isSpanish: Boolean = true
    ): SdtResult {
        val safeHits = hits.coerceAtLeast(0)
        val safeMisses = misses.coerceAtLeast(0)
        val safeFalseAlarms = falseAlarms.coerceAtLeast(0)
        val safeCorrectRejections = correctRejections.coerceAtLeast(0)

        val targets = safeHits + safeMisses
        val nonTargets = safeFalseAlarms + safeCorrectRejections

        if (targets < 1 || nonTargets < 1) {
            return SdtResult(
                hitRate = 0.0,
                falseAlarmRate = 0.0,
                dPrime = 0.0,
                criterion = 0.0,
                biasLabel = SdtBias.NEUTRAL.label(isSpanish),
                isValid = false,
                bias = SdtBias.NEUTRAL
            )
        }

        val hitRate = (safeHits + 0.5) / (targets + 1.0)
        val faRate = (safeFalseAlarms + 0.5) / (nonTargets + 1.0)

        val zH = inverseNormalCdf(hitRate)
        val zFA = inverseNormalCdf(faRate)

        val dPrime = (zH - zFA).let { if (it.isFinite()) it else 0.0 }
        val criterion = (-0.5 * (zH + zFA)).let { if (it.isFinite()) it else 0.0 }
        val bias = classifyBias(criterion)

        return SdtResult(
            hitRate = hitRate,
            falseAlarmRate = faRate,
            dPrime = dPrime,
            criterion = criterion,
            biasLabel = bias.label(isSpanish),
            isValid = true,
            bias = bias
        )
    }

    /**
     * Convenience extractor for any persisted SessionResult carrying SDT trial counts.
     */
    fun fromSession(session: SessionResult, isSpanish: Boolean = true): SdtResult? {
        val h = session.hits ?: return null
        val m = session.misses ?: return null
        val fa = session.falseAlarms ?: return null
        val cr = session.correctRejections ?: return null
        val res = compute(h, m, fa, cr, isSpanish)
        return if (res.isValid) res else null
    }
}

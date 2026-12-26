package com.example.labs.dynsys

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure Kotlin JVM Dynamical Systems, ODE & Chaos Engine (0 android.*, 0 org.json.*).
 * Strictly isolated from Global AXON cognitive EMA%.
 */
enum class LinearStabilityClass(
    val labelEs: String,
    val labelEn: String,
    val isStable: Boolean
) {
    SADDLE("Punto silla (inestable)", "Saddle (unstable)", false),
    DEGENERATE_LINE("Línea degenerada (Δ=0)", "Degenerate line (Δ=0)", false),
    CENTER("Centro (estabilidad neutra)", "Center (neutrally stable)", true),
    STABLE_NODE("Nodo estable", "Stable node", true),
    STABLE_IMPROPER_NODE("Nodo impropio estable", "Stable improper node", true),
    STABLE_SPIRAL("Espiral estable (foco)", "Stable spiral (focus)", true),
    UNSTABLE_NODE("Nodo inestable", "Unstable node", false),
    UNSTABLE_IMPROPER_NODE("Nodo impropio inestable", "Unstable improper node", false),
    UNSTABLE_SPIRAL("Espiral inestable (foco)", "Unstable spiral (focus)", false);

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
}

data class LinearClassification(
    val trace: Double,
    val determinant: Double,
    val discriminant: Double,
    val stabilityClass: LinearStabilityClass
)

enum class DynSysPreset(val labelEs: String, val labelEn: String) {
    HARMONIC_CENTER("Centro armónico", "Harmonic center"),
    DAMPED_PENDULUM("Péndulo amortiguado", "Damped pendulum"),
    VAN_DER_POL("Van der Pol", "Van der Pol"),
    LINEAR_2X2("Lineal 2×2", "Linear 2×2");

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
}

data class DynSysParams(
    val preset: DynSysPreset = DynSysPreset.HARMONIC_CENTER,
    val a: Double = 0.0,
    val b: Double = 1.0,
    val c: Double = -1.0,
    val d: Double = 0.0,
    val damping: Double = 0.25,
    val gOverL: Double = 1.0,
    val mu: Double = 1.2
)

data class TrajectoryBuffer(
    val xs: FloatArray,
    val ys: FloatArray,
    val count: Int,
    val diverged: Boolean,
    val initialEnergy: Double,
    val finalEnergy: Double
)

data class FixedPointInfo(
    val xStar: Double,
    val derivative: Double,
    val stable: Boolean
)

data class LyapunovEstimate(
    val r: Double,
    val exponent: Double,
    val isSuperstable: Boolean,
    val isChaotic: Boolean
)

data class BifurcationBuffers(
    val rPoints: FloatArray,
    val xPoints: FloatArray,
    val count: Int
)

enum class DynSysQuestionKind {
    LINEAR_CLASS,
    LOGISTIC_FIXED_POINT,
    LOGISTIC_CHAOS
}

data class DynSysExamQuestion(
    val id: String,
    val conceptTag: String,
    val kind: DynSysQuestionKind,
    val replaySeed: Long,
    val promptEs: String,
    val promptEn: String,
    val optionsEs: List<String>,
    val optionsEn: List<String>,
    val correctOptionIndex: Int,
    val derivationEs: String,
    val derivationEn: String
) {
    fun prompt(isSpanish: Boolean): String = if (isSpanish) promptEs else promptEn
    fun options(isSpanish: Boolean): List<String> = if (isSpanish) optionsEs else optionsEn
    fun derivation(isSpanish: Boolean): String = if (isSpanish) derivationEs else derivationEn
}

object DynSysEngine {

    const val EPSILON: Double = 1e-9
    const val DIVERGENCE_LIMIT: Double = 1e6
    const val DERIV_GUARD: Double = 1e-12

    fun classifyLinear(a: Double, b: Double, c: Double, d: Double): LinearClassification {
        val tau = a + d
        val det = a * d - b * c
        val disc = tau * tau - 4.0 * det
        val cls = when {
            abs(det) <= EPSILON -> LinearStabilityClass.DEGENERATE_LINE
            det < 0.0 -> LinearStabilityClass.SADDLE
            abs(tau) <= EPSILON -> LinearStabilityClass.CENTER
            tau < 0.0 -> when {
                disc > EPSILON -> LinearStabilityClass.STABLE_NODE
                abs(disc) <= EPSILON -> LinearStabilityClass.STABLE_IMPROPER_NODE
                else -> LinearStabilityClass.STABLE_SPIRAL
            }
            else -> when {
                disc > EPSILON -> LinearStabilityClass.UNSTABLE_NODE
                abs(disc) <= EPSILON -> LinearStabilityClass.UNSTABLE_IMPROPER_NODE
                else -> LinearStabilityClass.UNSTABLE_SPIRAL
            }
        }
        return LinearClassification(tau, det, disc, cls)
    }

    fun harmonicEnergy(x: Double, y: Double): Double = 0.5 * (x * x + y * y)

    /** Exact analytical energy multiplier for Forward Euler on harmonic center: H_n = (1 + h^2)^n * H_0. */
    fun eulerHarmonicEnergyFactor(h: Double, steps: Int): Double = (1.0 + h * h).pow(steps.coerceAtLeast(0))

    fun derivativeX(x: Double, y: Double, p: DynSysParams): Double = when (p.preset) {
        DynSysPreset.HARMONIC_CENTER -> y
        DynSysPreset.DAMPED_PENDULUM -> y
        DynSysPreset.VAN_DER_POL -> y
        DynSysPreset.LINEAR_2X2 -> p.a * x + p.b * y
    }

    fun derivativeY(x: Double, y: Double, p: DynSysParams): Double = when (p.preset) {
        DynSysPreset.HARMONIC_CENTER -> -x
        DynSysPreset.DAMPED_PENDULUM -> -p.gOverL * sin(x) - p.damping * y
        DynSysPreset.VAN_DER_POL -> p.mu * (1.0 - x * x) * y - x
        DynSysPreset.LINEAR_2X2 -> p.c * x + p.d * y
    }

    fun integrateEuler(
        x0: Double,
        y0: Double,
        h: Double,
        steps: Int,
        params: DynSysParams
    ): TrajectoryBuffer {
        val safeSteps = steps.coerceIn(1, 4000)
        val xs = FloatArray(safeSteps + 1)
        val ys = FloatArray(safeSteps + 1)
        var x = x0
        var y = y0
        val e0 = harmonicEnergy(x0, y0)
        var diverged = !x.isFinite() || !y.isFinite() || abs(x) > DIVERGENCE_LIMIT || abs(y) > DIVERGENCE_LIMIT
        xs[0] = x.toFloat()
        ys[0] = y.toFloat()
        var written = 1
        for (i in 1..safeSteps) {
            if (diverged) break
            val dx = derivativeX(x, y, params)
            val dy = derivativeY(x, y, params)
            x += h * dx
            y += h * dy
            if (!x.isFinite() || !y.isFinite() || abs(x) > DIVERGENCE_LIMIT || abs(y) > DIVERGENCE_LIMIT) {
                diverged = true
                break
            }
            xs[i] = x.toFloat()
            ys[i] = y.toFloat()
            written++
        }
        return TrajectoryBuffer(xs, ys, written, diverged, e0, if (diverged) Double.POSITIVE_INFINITY else harmonicEnergy(x, y))
    }

    fun integrateRk4(
        x0: Double,
        y0: Double,
        h: Double,
        steps: Int,
        params: DynSysParams
    ): TrajectoryBuffer {
        val safeSteps = steps.coerceIn(1, 4000)
        val xs = FloatArray(safeSteps + 1)
        val ys = FloatArray(safeSteps + 1)
        var x = x0
        var y = y0
        val e0 = harmonicEnergy(x0, y0)
        var diverged = !x.isFinite() || !y.isFinite() || abs(x) > DIVERGENCE_LIMIT || abs(y) > DIVERGENCE_LIMIT
        xs[0] = x.toFloat()
        ys[0] = y.toFloat()
        var written = 1
        val halfH = 0.5 * h
        for (i in 1..safeSteps) {
            if (diverged) break
            val k1x = derivativeX(x, y, params)
            val k1y = derivativeY(x, y, params)

            val x2 = x + halfH * k1x
            val y2 = y + halfH * k1y
            val k2x = derivativeX(x2, y2, params)
            val k2y = derivativeY(x2, y2, params)

            val x3 = x + halfH * k2x
            val y3 = y + halfH * k2y
            val k3x = derivativeX(x3, y3, params)
            val k3y = derivativeY(x3, y3, params)

            val x4 = x + h * k3x
            val y4 = y + h * k3y
            val k4x = derivativeX(x4, y4, params)
            val k4y = derivativeY(x4, y4, params)

            x += (h / 6.0) * (k1x + 2.0 * k2x + 2.0 * k3x + k4x)
            y += (h / 6.0) * (k1y + 2.0 * k2y + 2.0 * k3y + k4y)

            if (!x.isFinite() || !y.isFinite() || abs(x) > DIVERGENCE_LIMIT || abs(y) > DIVERGENCE_LIMIT) {
                diverged = true
                break
            }
            xs[i] = x.toFloat()
            ys[i] = y.toFloat()
            written++
        }
        return TrajectoryBuffer(xs, ys, written, diverged, e0, if (diverged) Double.POSITIVE_INFINITY else harmonicEnergy(x, y))
    }

    fun logisticStep(r: Double, x: Double): Double = (r * x * (1.0 - x)).coerceIn(0.0, 1.0)

    fun logisticFixedPoints(rRaw: Double): List<FixedPointInfo> {
        val r = rRaw.coerceIn(0.0, 4.0)
        val out = mutableListOf<FixedPointInfo>()
        // x0* = 0, f'(0) = r
        out.add(FixedPointInfo(xStar = 0.0, derivative = r, stable = abs(r) < 1.0))
        // x1* = 1 - 1/r for r > 0, f'(x1*) = 2 - r
        if (r > 1.0) {
            val d1 = 2.0 - r
            out.add(FixedPointInfo(xStar = 1.0 - 1.0 / r, derivative = d1, stable = abs(d1) < 1.0))
        }
        return out
    }

    fun logisticLyapunov(
        rRaw: Double,
        x0Raw: Double = 0.27,
        burnIn: Int = 200,
        samples: Int = 400
    ): LyapunovEstimate {
        val r = rRaw.coerceIn(0.0, 4.0)
        if (r <= EPSILON) {
            return LyapunovEstimate(r, Double.NEGATIVE_INFINITY, isSuperstable = true, isChaotic = false)
        }
        var x = x0Raw.coerceIn(1e-6, 1.0 - 1e-6)
        repeat(burnIn.coerceAtLeast(0)) {
            x = logisticStep(r, x)
        }
        var sum = 0.0
        var count = 0
        var superstable = false
        val n = samples.coerceAtLeast(1)
        repeat(n) {
            val factor = abs(1.0 - 2.0 * x)
            if (factor < DERIV_GUARD) {
                superstable = true
            } else {
                val deriv = abs(r * (1.0 - 2.0 * x))
                if (deriv > DERIV_GUARD && deriv.isFinite()) {
                    sum += ln(deriv)
                    count++
                } else {
                    superstable = true
                }
            }
            x = logisticStep(r, x)
        }
        val lambda = when {
            count == 0 -> Double.NEGATIVE_INFINITY
            else -> sum / count.toDouble()
        }
        val safeLambda = if (lambda.isNaN()) Double.NEGATIVE_INFINITY else lambda
        return LyapunovEstimate(
            r = r,
            exponent = safeLambda,
            isSuperstable = superstable,
            isChaotic = !superstable && safeLambda > 0.0
        )
    }

    fun buildBifurcationBuffers(
        rMin: Double = 2.5,
        rMax: Double = 4.0,
        rSteps: Int = 140,
        burnIn: Int = 120,
        keepPerR: Int = 12,
        seed: Long = 17L
    ): BifurcationBuffers {
        val total = rSteps.coerceAtLeast(2) * keepPerR.coerceAtLeast(1)
        val rBuf = FloatArray(total)
        val xBuf = FloatArray(total)
        val rng = Random(seed)
        var idx = 0
        val lo = rMin.coerceIn(0.0, 3.99)
        val hi = rMax.coerceIn(lo + 0.01, 4.0)
        for (i in 0 until rSteps) {
            val r = lo + (hi - lo) * i.toDouble() / (rSteps - 1).coerceAtLeast(1)
            var x = 0.1 + 0.8 * rng.nextDouble()
            repeat(burnIn) { x = logisticStep(r, x) }
            repeat(keepPerR) {
                x = logisticStep(r, x)
                rBuf[idx] = r.toFloat()
                xBuf[idx] = x.toFloat()
                idx++
            }
        }
        return BifurcationBuffers(rBuf, xBuf, idx)
    }

    fun generateExamQuestion(seed: Long, index: Int): DynSysExamQuestion {
        val rng = Random(seed + index * 97L)
        return when (index % 3) {
            0 -> {
                val cases = listOf(
                    intArrayOf(1, 0, 0, -2),   // SADDLE
                    intArrayOf(-1, 2, -2, -1), // STABLE_SPIRAL
                    intArrayOf(0, 1, -1, 0),   // CENTER
                    intArrayOf(-3, 0, 0, -1),  // STABLE_NODE
                    intArrayOf(2, 0, 0, 1),    // UNSTABLE_NODE
                    intArrayOf(1, 2, -2, 1)    // UNSTABLE_SPIRAL
                )
                val m = cases[rng.nextInt(cases.size)]
                val cls = classifyLinear(m[0].toDouble(), m[1].toDouble(), m[2].toDouble(), m[3].toDouble())
                val distractors = LinearStabilityClass.entries
                    .filter { it != cls.stabilityClass }
                    .shuffled(rng)
                    .take(3)
                val allOpts = (listOf(cls.stabilityClass) + distractors).shuffled(rng)
                DynSysExamQuestion(
                    id = "dyn_lin_${seed}_$index",
                    conceptTag = "dynsys_${cls.stabilityClass.name.lowercase()}",
                    kind = DynSysQuestionKind.LINEAR_CLASS,
                    replaySeed = seed,
                    promptEs = "Clasifica el equilibrio (0,0) para A = [${m[0]} ${m[1]} ; ${m[2]} ${m[3]}]:",
                    promptEn = "Classify equilibrium (0,0) for A = [${m[0]} ${m[1]} ; ${m[2]} ${m[3]}]:",
                    optionsEs = allOpts.map { it.labelEs },
                    optionsEn = allOpts.map { it.labelEn },
                    correctOptionIndex = allOpts.indexOf(cls.stabilityClass),
                    derivationEs = "τ=${format2(cls.trace)}, Δ=${format2(cls.determinant)}, D=τ²−4Δ=${format2(cls.discriminant)} ⇒ ${cls.stabilityClass.labelEs}.",
                    derivationEn = "τ=${format2(cls.trace)}, Δ=${format2(cls.determinant)}, D=τ²−4Δ=${format2(cls.discriminant)} ⇒ ${cls.stabilityClass.labelEn}."
                )
            }
            1 -> {
                val rChoices = listOf(0.6, 1.8, 2.5, 3.3)
                val r = rChoices[rng.nextInt(rChoices.size)]
                val fps = logisticFixedPoints(r)
                val nonZero = fps.getOrNull(1)
                val answerEs: String
                val answerEn: String
                val optsEs: List<String>
                val optsEn: List<String>
                if (r < 1.0) {
                    answerEs = "x*=0 estable"
                    answerEn = "x*=0 stable"
                    optsEs = listOf("x*=0 estable", "x*=0.60 estable", "Órbita caótica", "x*=0.40 estable")
                    optsEn = listOf("x*=0 stable", "x*=0.60 stable", "Chaotic orbit", "x*=0.40 stable")
                } else if (r < 3.0 && nonZero != null) {
                    val v = format2(nonZero.xStar)
                    answerEs = "x*=$v estable"
                    answerEn = "x*=$v stable"
                    optsEs = listOf("x*=$v estable", "x*=0 estable", "x*=$v inestable", "Caos (λ>0)")
                    optsEn = listOf("x*=$v stable", "x*=0 stable", "x*=$v unstable", "Chaos (λ>0)")
                } else {
                    val v = format2(1.0 - 1.0 / r)
                    answerEs = "x*=$v inestable (doble período)"
                    answerEn = "x*=$v unstable (period doubling)"
                    optsEs = listOf("x*=$v inestable (doble período)", "x*=0 estable", "x*=$v estable", "Centro neutro")
                    optsEn = listOf("x*=$v unstable (period doubling)", "x*=0 stable", "x*=$v stable", "Neutral center")
                }
                val perm = optsEs.indices.shuffled(rng)
                DynSysExamQuestion(
                    id = "dyn_fp_${seed}_$index",
                    conceptTag = "dynsys_logistic_fp",
                    kind = DynSysQuestionKind.LOGISTIC_FIXED_POINT,
                    replaySeed = seed,
                    promptEs = "Mapa logístico xₙ₊₁ = r·xₙ(1−xₙ) con r = ${format2(r)}. ¿Qué punto fijo domina?",
                    promptEn = "Logistic map xₙ₊₁ = r·xₙ(1−xₙ) at r = ${format2(r)}. Which fixed point dominates?",
                    optionsEs = perm.map { optsEs[it] },
                    optionsEn = perm.map { optsEn[it] },
                    correctOptionIndex = perm.indexOf(0),
                    derivationEs = "x₀*=0 es estable para 0≤r<1; x₁*=1−1/r es estable para 1<r<3 (|2−r|<1). Resultado: $answerEs.",
                    derivationEn = "x₀*=0 is stable for 0≤r<1; x₁*=1−1/r is stable for 1<r<3 (|2−r|<1). Result: $answerEn."
                )
            }
            else -> {
                val rChoices = listOf(2.4, 3.2, 3.85, 3.95)
                val r = rChoices[rng.nextInt(rChoices.size)]
                val lyap = logisticLyapunov(r, x0Raw = 0.23, burnIn = 200, samples = 350)
                val optsEs = listOf("Caótico (λ > 0)", "Periódico / Estable (λ ≤ 0)")
                val optsEn = listOf("Chaotic (λ > 0)", "Periodic / Stable (λ ≤ 0)")
                DynSysExamQuestion(
                    id = "dyn_lyap_${seed}_$index",
                    conceptTag = "dynsys_lyapunov_chaos",
                    kind = DynSysQuestionKind.LOGISTIC_CHAOS,
                    replaySeed = seed,
                    promptEs = "Para el mapa logístico en r = ${format2(r)}, ¿el régimen es caótico (λ>0) o periódico/estable?",
                    promptEn = "For the logistic map at r = ${format2(r)}, is the regime chaotic (λ>0) or periodic/stable?",
                    optionsEs = optsEs,
                    optionsEn = optsEn,
                    correctOptionIndex = if (lyap.isChaotic) 0 else 1,
                    derivationEs = "Exponente de Lyapunov estimado λ = ${if (lyap.exponent.isFinite()) format2(lyap.exponent) else "−∞"} (${if (lyap.isChaotic) "divergencia exponencial" else "estabilidad/ciclo"}).",
                    derivationEn = "Estimated Lyapunov exponent λ = ${if (lyap.exponent.isFinite()) format2(lyap.exponent) else "−∞"} (${if (lyap.isChaotic) "exponential divergence" else "stable/periodic"})."
                )
            }
        }
    }

    fun generateExamSet(seed: Long, count: Int = 5): List<DynSysExamQuestion> =
        List(count.coerceAtLeast(1)) { idx -> generateExamQuestion(seed, idx) }

    private fun format2(v: Double): String =
        if (!v.isFinite()) "∞" else String.format(java.util.Locale.US, "%.2f", v)
}

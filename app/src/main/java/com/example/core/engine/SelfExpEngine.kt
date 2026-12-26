package com.example.core.engine

import kotlin.math.sqrt

/**
 * Pure Kotlin JVM N=1 observational self-experimentation engine (0 android.*, 0 org.json.*).
 * Computes Pearson r and pooled Cohen's d with strict sample-size, variance, and Bonferroni guards.
 * Strictly exploratory and non-causal — never makes medical or diagnostic claims.
 */
enum class SleepBucket(
    val code: String,
    val labelEs: String,
    val labelEn: String,
    val isAtLeast7h: Boolean
) {
    LT6("LT6", "<6h", "<6h", false),
    H6_7("H6_7", "6–7h", "6–7h", false),
    H7_8("H7_8", "7–8h", "7–8h", true),
    GT8("GT8", ">8h", ">8h", true);

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn

    companion object {
        fun fromCode(code: String?): SleepBucket? {
            if (code.isNullOrBlank()) return null
            val norm = code.trim().uppercase()
            return entries.firstOrNull { it.code == norm }
        }
    }
}

data class SessionContext(
    val sleepBucket: SleepBucket? = null,
    val alertness: Int? = null,
    val exercisedToday: Boolean? = null,
    val caffeineRecent: Boolean? = null
) {
    val hasAny: Boolean
        get() = sleepBucket != null || alertness != null || exercisedToday != null || caffeineRecent != null

    fun sanitized(): SessionContext = copy(
        alertness = alertness?.coerceIn(1, 5)
    )
}

enum class EffectKind {
    COHEN_D,
    PEARSON_R
}

sealed class EffectResult {
    data class InsufficientData(val nTotal: Int, val reason: String) : EffectResult()
    data class Value(val estimate: Double, val nGroup1: Int, val nGroup0: Int) : EffectResult()
}

data class SelfExpEffectItem(
    val id: String,
    val labelEs: String,
    val labelEn: String,
    val metricEs: String,
    val metricEn: String,
    val kind: EffectKind,
    val result: EffectResult
) {
    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
    fun metric(isSpanish: Boolean): String = if (isSpanish) metricEs else metricEn
}

data class SelfExpReport(
    val items: List<SelfExpEffectItem>,
    val covariatesEvaluated: Int,
    val bonferroniAlpha: Double,
    val disclaimerEs: String,
    val disclaimerEn: String
) {
    fun disclaimer(isSpanish: Boolean): String = if (isSpanish) disclaimerEs else disclaimerEn
    val hasAnyValue: Boolean get() = items.any { it.result is EffectResult.Value }
}

object SelfExpEngine {

    const val MIN_PEARSON_N: Int = 10
    const val MIN_GROUP_N: Int = 5
    const val EPSILON: Double = 1e-12
    const val BASE_ALPHA: Double = 0.05

    const val DISCLAIMER_ES: String =
        "Exploratorio • Correlación ≠ Causalidad. Solo auto-observación local, sin uso médico ni diagnóstico."
    const val DISCLAIMER_EN: String =
        "Exploratory • Correlation ≠ Causation. Local self-observation only; not medical or diagnostic advice."

    fun bonferroniAlpha(k: Int, baseAlpha: Double = BASE_ALPHA): Double =
        if (k <= 0) baseAlpha else baseAlpha / k.toDouble()

    /**
     * Exact Pearson correlation r with finite, sample-size (n >= 10), and variance (> 1e-12) guards.
     */
    fun pearsonR(xs: List<Double>, ys: List<Double>): Double? {
        if (xs.size != ys.size) return null
        val px = ArrayList<Double>(xs.size)
        val py = ArrayList<Double>(ys.size)
        for (i in xs.indices) {
            val x = xs[i]
            val y = ys[i]
            if (x.isFinite() && y.isFinite()) {
                px.add(x)
                py.add(y)
            }
        }
        val n = px.size
        if (n < MIN_PEARSON_N) return null

        val meanX = px.average()
        val meanY = py.average()
        var sxx = 0.0
        var syy = 0.0
        var sxy = 0.0
        for (i in 0 until n) {
            val dx = px[i] - meanX
            val dy = py[i] - meanY
            sxx += dx * dx
            syy += dy * dy
            sxy += dx * dy
        }
        if (sxx <= EPSILON || syy <= EPSILON) return null
        val r = sxy / sqrt(sxx * syy)
        return if (r.isFinite()) r.coerceIn(-1.0, 1.0) else null
    }

    /**
     * Exact pooled Cohen's d = (x̄₁ - x̄₀) / s_p with n₁ >= 5, n₀ >= 5, and s_p > 1e-12 guards.
     */
    fun cohensD(groupOn: List<Double>, groupOff: List<Double>): EffectResult {
        val g1 = groupOn.filter { it.isFinite() }
        val g0 = groupOff.filter { it.isFinite() }
        val n1 = g1.size
        val n0 = g0.size
        if (n1 < MIN_GROUP_N || n0 < MIN_GROUP_N) {
            return EffectResult.InsufficientData(nTotal = n1 + n0, reason = "min_5_per_group")
        }

        val m1 = g1.average()
        val m0 = g0.average()
        var ss1 = 0.0
        for (x in g1) {
            val d = x - m1
            ss1 += d * d
        }
        var ss0 = 0.0
        for (x in g0) {
            val d = x - m0
            ss0 += d * d
        }
        val s1Sq = ss1 / (n1 - 1)
        val s0Sq = ss0 / (n0 - 1)
        val df = n1 + n0 - 2
        val pooledVar = ((n1 - 1) * s1Sq + (n0 - 1) * s0Sq) / df
        val sp = sqrt(pooledVar)
        if (!sp.isFinite() || sp <= EPSILON) {
            return EffectResult.InsufficientData(nTotal = n1 + n0, reason = "zero_pooled_variance")
        }
        val dVal = (m1 - m0) / sp
        return if (dVal.isFinite()) {
            EffectResult.Value(estimate = dVal, nGroup1 = n1, nGroup0 = n0)
        } else {
            EffectResult.InsufficientData(nTotal = n1 + n0, reason = "non_finite")
        }
    }

    private fun pearsonItem(
        id: String,
        labelEs: String,
        labelEn: String,
        metricEs: String,
        metricEn: String,
        xs: List<Double>,
        ys: List<Double>
    ): SelfExpEffectItem {
        val r = pearsonR(xs, ys)
        val res = if (r != null) {
            EffectResult.Value(estimate = r, nGroup1 = xs.size, nGroup0 = 0)
        } else {
            EffectResult.InsufficientData(nTotal = minOf(xs.size, ys.size), reason = "min_10_or_variance")
        }
        return SelfExpEffectItem(id, labelEs, labelEn, metricEs, metricEn, EffectKind.PEARSON_R, res)
    }

    fun analyze(
        sessions: List<SessionResult>,
        calibrationRecords: List<CalibrationRecord>
    ): SelfExpReport {
        val alertAccX = ArrayList<Double>()
        val alertAccY = ArrayList<Double>()
        val alertRtX = ArrayList<Double>()
        val alertRtY = ArrayList<Double>()
        val sleepOn = ArrayList<Double>()
        val sleepOff = ArrayList<Double>()
        val exOn = ArrayList<Double>()
        val exOff = ArrayList<Double>()
        val cafOn = ArrayList<Double>()
        val cafOff = ArrayList<Double>()

        for (s in sessions) {
            val ctx = s.context?.sanitized() ?: continue
            val acc = s.accuracyPercent
            ctx.alertness?.let { a ->
                alertAccX.add(a.toDouble())
                alertAccY.add(acc)
                s.meanReactionMs?.let { rt ->
                    alertRtX.add(a.toDouble())
                    alertRtY.add(rt.toDouble())
                }
            }
            ctx.sleepBucket?.let { sb ->
                if (sb.isAtLeast7h) sleepOn.add(acc) else sleepOff.add(acc)
            }
            ctx.exercisedToday?.let { ex ->
                if (ex) exOn.add(acc) else exOff.add(acc)
            }
            ctx.caffeineRecent?.let { caf ->
                if (caf) cafOn.add(acc) else cafOff.add(acc)
            }
        }

        val alertBrierX = ArrayList<Double>()
        val alertBrierY = ArrayList<Double>()
        for (c in calibrationRecords) {
            val a = c.context?.sanitized()?.alertness ?: continue
            alertBrierX.add(a.toDouble())
            alertBrierY.add(c.brierPenalty)
        }

        val items = listOf(
            pearsonItem(
                "r_alert_acc", "Alerta vs. Precisión", "Alertness vs. Accuracy",
                "r (n≥10)", "r (n≥10)", alertAccX, alertAccY
            ),
            pearsonItem(
                "r_alert_rt", "Alerta vs. RT (ms)", "Alertness vs. RT (ms)",
                "r (n≥10)", "r (n≥10)", alertRtX, alertRtY
            ),
            pearsonItem(
                "r_alert_brier", "Alerta vs. Brier", "Alertness vs. Brier",
                "r (n≥10)", "r (n≥10)", alertBrierX, alertBrierY
            ),
            SelfExpEffectItem(
                "d_sleep_acc", "Sueño ≥7h vs. <7h", "Sleep ≥7h vs. <7h",
                "d (Precisión)", "d (Accuracy)", EffectKind.COHEN_D, cohensD(sleepOn, sleepOff)
            ),
            SelfExpEffectItem(
                "d_exercise_acc", "Ejercicio Sí vs. No", "Exercise Yes vs. No",
                "d (Precisión)", "d (Accuracy)", EffectKind.COHEN_D, cohensD(exOn, exOff)
            ),
            SelfExpEffectItem(
                "d_caffeine_acc", "Cafeína Sí vs. No", "Caffeine Yes vs. No",
                "d (Precisión)", "d (Accuracy)", EffectKind.COHEN_D, cohensD(cafOn, cafOff)
            )
        )

        return SelfExpReport(
            items = items,
            covariatesEvaluated = items.size,
            bonferroniAlpha = bonferroniAlpha(items.size),
            disclaimerEs = DISCLAIMER_ES,
            disclaimerEn = DISCLAIMER_EN
        )
    }
}

package com.example.games.mentalmath

import com.example.core.engine.AdaptiveDifficultyEngine
import com.example.core.engine.BilingualText
import com.example.core.engine.CognitiveDomain
import com.example.core.engine.CognitiveScoringEngine
import com.example.core.engine.LabRegistry
import com.example.core.engine.ModuleDifficultyState
import com.example.core.engine.SessionResult
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Grounds Approximate Number System (ANS) error feedback on a normalized [0..1] number line.
 */
data class MagnitudeHint(
    val minLabel: String,
    val maxLabel: String,
    val userRatio: Float,
    val correctRatio: Float
)

data class QuantProblem(
    val prompt: BilingualText,
    val tag: BilingualText,
    val options: List<String>,
    val correctIndex: Int,
    val shortcutTip: BilingualText,
    val numericValues: List<Double>
) {
    fun buildMagnitudeHint(selectedIndex: Int): MagnitudeHint? {
        if (numericValues.size != options.size || selectedIndex !in numericValues.indices) return null
        val minV = numericValues.minOrNull() ?: return null
        val maxV = numericValues.maxOrNull() ?: return null
        val span = maxV - minV
        if (span <= 0.0) return null
        val userR = ((numericValues[selectedIndex] - minV) / span).toFloat().coerceIn(0f, 1f)
        val corrR = ((numericValues[correctIndex] - minV) / span).toFloat().coerceIn(0f, 1f)
        return MagnitudeHint(
            minLabel = options[numericValues.indexOf(minV)],
            maxLabel = options[numericValues.indexOf(maxV)],
            userRatio = userR,
            correctRatio = corrR
        )
    }
}

object QuantPulseEngine {

    fun generateProblem(level: Int, random: Random = Random.Default): QuantProblem {
        val maxKind = if (level <= 2) 3 else 4
        return when (random.nextInt(maxKind)) {
            0 -> generatePercentageProblem(level, random)
            1 -> generateDiscountProblem(level, random)
            2 -> generateFractionCompareProblem(level, random)
            else -> generateQuickEstimateProblem(level, random)
        }
    }

    private fun generatePercentageProblem(level: Int, random: Random): QuantProblem {
        val percents = if (level <= 2) listOf(10, 20, 25, 50) else listOf(15, 25, 30, 35, 40, 75)
        val pct = percents[random.nextInt(percents.size)]
        val base = random.nextInt(2, 12 + level) * 20
        val answer = (base * pct) / 100
        val distractors = buildNumericDistractors(answer, step = maxOf(5, base / 20), random = random)
        val pairs = (distractors.map { it.toString() to it.toDouble() } + (answer.toString() to answer.toDouble()))
            .shuffled(random)
        val options = pairs.map { it.first }
        val values = pairs.map { it.second }
        val correctIdx = values.indexOf(answer.toDouble())

        val tip = when (pct) {
            10 -> BilingualText("10% = divide entre 10 ($base ÷ 10 = $answer).", "10% = divide by 10 ($base ÷ 10 = $answer).")
            15 -> BilingualText("15% = 10% (${base / 10}) + mitad de 10% (${base / 20}) = $answer.", "15% = 10% (${base / 10}) + half of 10% (${base / 20}) = $answer.")
            20 -> BilingualText("20% = 10% × 2 (${base / 10} × 2 = $answer).", "20% = 10% × 2 (${base / 10} × 2 = $answer).")
            25 -> BilingualText("25% = dividir entre 4 ($base ÷ 4 = $answer).", "25% = divide by 4 ($base ÷ 4 = $answer).")
            50 -> BilingualText("50% = la mitad exacta ($base ÷ 2 = $answer).", "50% = exact half ($base ÷ 2 = $answer).")
            75 -> BilingualText("75% = resta 25% (${base / 4}) a $base.", "75% = subtract 25% (${base / 4}) from $base.")
            else -> BilingualText("Calcula 10% (${base / 10}) y multiplica por ${pct / 10.0}.", "Find 10% (${base / 10}) and scale by ${pct / 10.0}.")
        }
        return QuantProblem(
            prompt = BilingualText("¿Cuánto es $pct% de $base?", "What is $pct% of $base?"),
            tag = BilingualText("PORCENTAJE", "PERCENTAGE"),
            options = options,
            correctIndex = correctIdx,
            shortcutTip = tip,
            numericValues = values
        )
    }

    private fun generateDiscountProblem(level: Int, random: Random): QuantProblem {
        val discounts = if (level <= 2) listOf(10, 20, 25) else listOf(15, 20, 30, 40)
        val disc = discounts[random.nextInt(discounts.size)]
        val price = random.nextInt(3, 10 + level) * 20
        val saved = (price * disc) / 100
        val finalPrice = price - saved
        val distractors = buildNumericDistractors(finalPrice, step = maxOf(5, price / 20), random = random)
        val pairs = (distractors.map { "\$$it" to it.toDouble() } + ("\$$finalPrice" to finalPrice.toDouble()))
            .shuffled(random)
        val options = pairs.map { it.first }
        val values = pairs.map { it.second }
        val correctIdx = values.indexOf(finalPrice.toDouble())
        return QuantProblem(
            prompt = BilingualText("\$$price con $disc% descuento =", "\$$price with $disc% off ="),
            tag = BilingualText("DESCUENTO", "DISCOUNT"),
            options = options,
            correctIndex = correctIdx,
            shortcutTip = BilingualText(
                "Paga ${100 - disc}%: resta $disc% (\$$saved) a \$$price → \$$finalPrice.",
                "Pay ${100 - disc}%: subtract $disc% (\$$saved) from \$$price → \$$finalPrice."
            ),
            numericValues = values
        )
    }

    private fun generateFractionCompareProblem(level: Int, random: Random): QuantProblem {
        val denA = random.nextInt(3, 9 + level.coerceAtMost(4))
        val numA = random.nextInt(1, denA)
        var denB = random.nextInt(3, 9 + level.coerceAtMost(4))
        var numB = random.nextInt(1, denB)
        while (numA * denB == numB * denA) {
            denB = random.nextInt(3, 10 + level.coerceAtMost(4))
            numB = random.nextInt(1, denB)
        }
        val valA = numA.toDouble() / denA.toDouble()
        val valB = numB.toDouble() / denB.toDouble()
        val aGreater = numA * denB > numB * denA
        return QuantProblem(
            prompt = BilingualText("¿Qué fracción es mayor?", "Which fraction is larger?"),
            tag = BilingualText("FRACCIONES", "FRACTIONS"),
            options = listOf("$numA/$denA", "$numB/$denB"),
            correctIndex = if (aGreater) 0 else 1,
            shortcutTip = BilingualText(
                "Producto cruzado: $numA×$denB = ${numA * denB} vs. $numB×$denA = ${numB * denA}.",
                "Cross-multiply: $numA×$denB = ${numA * denB} vs. $numB×$denA = ${numB * denA}."
            ),
            numericValues = listOf(valA, valB)
        )
    }

    private fun generateQuickEstimateProblem(level: Int, random: Random): QuantProblem {
        val a = random.nextInt(18, 48 + level * 6)
        val b = random.nextInt(11, 29 + level * 4)
        val exact = a * b
        val roundedA = ((a + 5) / 10) * 10
        val roundedB = ((b + 5) / 10) * 10
        val distractors = listOf(
            exact + maxOf(40, (exact * 0.25).roundToInt()),
            (exact - maxOf(40, (exact * 0.25).roundToInt())).coerceAtLeast(10),
            exact + maxOf(90, (exact * 0.45).roundToInt())
        ).distinct().filter { abs(it - exact) > 15 }.take(3)

        val pairs = (distractors.map { "≈ $it" to it.toDouble() } + ("≈ $exact" to exact.toDouble()))
            .shuffled(random)
        val options = pairs.map { it.first }
        val values = pairs.map { it.second }
        val correctIdx = values.indexOf(exact.toDouble())
        return QuantProblem(
            prompt = BilingualText("Estima: $a × $b", "Estimate: $a × $b"),
            tag = BilingualText("ESTIMACIÓN", "ESTIMATION"),
            options = options,
            correctIndex = correctIdx,
            shortcutTip = BilingualText(
                "Redondea a decenas: $roundedA × $roundedB = ${roundedA * roundedB} (exacto $exact).",
                "Round to tens: $roundedA × $roundedB = ${roundedA * roundedB} (exact $exact)."
            ),
            numericValues = values
        )
    }

    private fun buildNumericDistractors(answer: Int, step: Int, random: Random): List<Int> {
        val candidates = mutableSetOf<Int>()
        val safeStep = step.coerceAtLeast(2)
        val offsets = listOf(-2 * safeStep, -safeStep, safeStep, 2 * safeStep, safeStep + 5, -safeStep - 5)
            .shuffled(random)
        for (off in offsets) {
            val v = answer + off
            if (v > 0 && v != answer) candidates.add(v)
            if (candidates.size == 3) break
        }
        var extra = 1
        while (candidates.size < 3) {
            candidates.add(answer + extra * safeStep)
            extra++
        }
        return candidates.take(3)
    }

    fun buildSessionResult(
        difficulty: ModuleDifficultyState,
        durationSec: Int,
        totalTrials: Int,
        correctTrials: Int,
        responseTimesMs: List<Int>,
        timestampMs: Long = System.currentTimeMillis()
    ): SessionResult {
        val acc = if (totalTrials <= 0) 0.0 else (correctTrials.toDouble() / totalTrials) * 100.0
        val meanRt = if (responseTimesMs.isNotEmpty()) responseTimesMs.average().roundToInt() else null
        val speedRatio = if (meanRt != null) {
            ((6500 - meanRt).toDouble() / 4500.0).coerceIn(0.0, 1.0)
        } else 0.0
        val rawScore = CognitiveScoringEngine.normalizeSessionScore(
            accuracyPercent = acc,
            level = difficulty.level,
            maxLevel = 8,
            speedBonusRatio = speedRatio
        )
        val next = AdaptiveDifficultyEngine.adaptStandardLevel(
            current = difficulty,
            accuracyPercent = acc,
            meanReactionMs = meanRt,
            fastThresholdMs = 4500
        )
        return SessionResult(
            moduleId = LabRegistry.ID_QUANT_PULSE,
            domain = CognitiveDomain.NUMERICAL_AGILITY,
            timestampMs = timestampMs,
            durationSec = durationSec,
            rawScorePercent = rawScore,
            accuracyPercent = acc,
            meanReactionMs = meanRt,
            interferenceMs = null,
            startLevel = difficulty.level,
            endLevel = next.level,
            trialsCompleted = totalTrials,
            correctTrials = correctTrials
        )
    }
}

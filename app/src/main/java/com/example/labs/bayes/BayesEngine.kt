package com.example.labs.bayes

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Pure JVM Bayesian inference engine (zero android.* imports).
 * Covers single-stage & 2-stage sequential Bayes' Theorem, exact odds form,
 * likelihood ratios (LR+/LR-), natural frequency 10x10 grid allocation,
 * and procedural seeded exam items across 4 domains.
 */
enum class BayesDomain(
    val id: String,
    val labelEs: String,
    val labelEn: String
) {
    MEDICAL_SCREENING("medical_screening", "Tamizaje Clínico", "Medical Screening"),
    FORENSIC_FALLACY("forensic_fallacy", "Falacia Forense", "Forensic Fallacy"),
    INDUSTRIAL_DEFECT("industrial_defect", "Control Industrial", "Industrial Defect"),
    SEQUENTIAL_TWO_TEST("sequential_two_test", "Actualización 2 Etapas", "2-Stage Sequential");

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
}

data class NaturalFrequencyGrid(
    val tp: Int,
    val fp: Int,
    val fn: Int,
    val tn: Int
) {
    val total: Int get() = tp + fp + fn + tn
}

data class BayesResult(
    val prior: Double,
    val sensitivity: Double,
    val specificity: Double,
    val tpProb: Double,
    val fpProb: Double,
    val fnProb: Double,
    val tnProb: Double,
    val evidencePositiveProb: Double,
    val evidenceNegativeProb: Double,
    val posteriorGivenPositive: Double,
    val posteriorGivenNegative: Double,
    val priorOdds: Double,
    val posteriorOdds: Double,
    val lrPositive: Double,
    val lrNegative: Double,
    val grid100: NaturalFrequencyGrid,
    val isDegenerate: Boolean
)

data class SequentialBayesResult(
    val prior: Double,
    val test1Positive: Boolean,
    val test2Positive: Boolean,
    val stage1: BayesResult,
    val stage2: BayesResult,
    val stage1Posterior: Double,
    val finalPosterior: Double,
    val combinedLikelihoodRatio: Double
)

data class BayesProblem(
    val id: String,
    val domain: BayesDomain,
    val conceptTag: String,
    val prior: Double,
    val sensitivity: Double,
    val specificity: Double,
    val test2Sensitivity: Double? = null,
    val test2Specificity: Double? = null,
    val test1Positive: Boolean = true,
    val test2Positive: Boolean = true,
    val targetPosterior: Double,
    val lrPositive: Double,
    val promptEs: String,
    val promptEn: String,
    val derivationEs: String,
    val derivationEn: String
) {
    val isSequential: Boolean get() = domain == BayesDomain.SEQUENTIAL_TWO_TEST
    val isOver50Percent: Boolean get() = targetPosterior >= 0.50

    fun prompt(isSpanish: Boolean): String = if (isSpanish) promptEs else promptEn
    fun derivation(isSpanish: Boolean): String = if (isSpanish) derivationEs else derivationEn
}

data class BayesEvaluation(
    val posteriorErrorAbs: Double,
    val posteriorWithinTolerance: Boolean,
    val binaryCallCorrect: Boolean,
    val fullPass: Boolean
)

object BayesEngine {

    const val POSTERIOR_TOLERANCE: Double = 0.02
    private const val EPS: Double = 1e-12

    fun compute(
        prior: Double,
        sensitivity: Double,
        specificity: Double
    ): BayesResult {
        val p = prior.coerceIn(0.0, 1.0)
        val sens = sensitivity.coerceIn(0.0, 1.0)
        val spec = specificity.coerceIn(0.0, 1.0)
        val fpr = 1.0 - spec
        val fnr = 1.0 - sens

        val tp = p * sens
        val fp = (1.0 - p) * fpr
        val fn = p * fnr
        val tn = (1.0 - p) * spec

        val pPos = tp + fp
        val pNeg = fn + tn
        val degenerate = pPos <= EPS

        val postPos = if (degenerate) 0.0 else (tp / pPos).coerceIn(0.0, 1.0)
        val postNeg = if (pNeg <= EPS) 0.0 else (fn / pNeg).coerceIn(0.0, 1.0)

        val priorOdds = when {
            p <= EPS -> 0.0
            p >= 1.0 - EPS -> Double.POSITIVE_INFINITY
            else -> p / (1.0 - p)
        }
        val lrPos = if (fpr <= EPS) Double.POSITIVE_INFINITY else sens / fpr
        val lrNeg = if (spec <= EPS) Double.POSITIVE_INFINITY else fnr / spec
        val postOdds = when {
            priorOdds == 0.0 || lrPos == 0.0 -> 0.0
            priorOdds.isInfinite() || lrPos.isInfinite() -> Double.POSITIVE_INFINITY
            else -> priorOdds * lrPos
        }

        val grid = allocateGrid100(tp, fp, fn, tn)

        return BayesResult(
            prior = p,
            sensitivity = sens,
            specificity = spec,
            tpProb = tp,
            fpProb = fp,
            fnProb = fn,
            tnProb = tn,
            evidencePositiveProb = pPos,
            evidenceNegativeProb = pNeg,
            posteriorGivenPositive = postPos,
            posteriorGivenNegative = postNeg,
            priorOdds = priorOdds,
            posteriorOdds = postOdds,
            lrPositive = lrPos,
            lrNegative = lrNeg,
            grid100 = grid,
            isDegenerate = degenerate
        )
    }

    /**
     * Two-stage conditionally independent sequential Bayes updating.
     * Stage 1 posterior becomes Stage 2 prior.
     */
    fun computeSequential(
        prior: Double,
        sens1: Double,
        spec1: Double,
        test1Positive: Boolean,
        sens2: Double,
        spec2: Double,
        test2Positive: Boolean
    ): SequentialBayesResult {
        val stage1 = compute(prior, sens1, spec1)
        val stage1Post = if (test1Positive) stage1.posteriorGivenPositive else stage1.posteriorGivenNegative
        val stage2 = compute(stage1Post, sens2, spec2)
        val finalPost = if (test2Positive) stage2.posteriorGivenPositive else stage2.posteriorGivenNegative
        val lr1 = if (test1Positive) stage1.lrPositive else stage1.lrNegative
        val lr2 = if (test2Positive) stage2.lrPositive else stage2.lrNegative
        val combinedLr = if (lr1.isInfinite() || lr2.isInfinite()) {
            if (lr1 == 0.0 || lr2 == 0.0) 0.0 else Double.POSITIVE_INFINITY
        } else {
            lr1 * lr2
        }
        return SequentialBayesResult(
            prior = prior.coerceIn(0.0, 1.0),
            test1Positive = test1Positive,
            test2Positive = test2Positive,
            stage1 = stage1,
            stage2 = stage2,
            stage1Posterior = stage1Post,
            finalPosterior = finalPost,
            combinedLikelihoodRatio = combinedLr
        )
    }

    /**
     * Exact largest-remainder allocation to 100 cells for the 10x10 natural frequency grid.
     */
    fun allocateGrid100(tp: Double, fp: Double, fn: Double, tn: Double): NaturalFrequencyGrid {
        val raw = doubleArrayOf(
            (tp.coerceAtLeast(0.0)) * 100.0,
            (fp.coerceAtLeast(0.0)) * 100.0,
            (fn.coerceAtLeast(0.0)) * 100.0,
            (tn.coerceAtLeast(0.0)) * 100.0
        )
        val sum = raw.sum()
        if (sum <= EPS) {
            return NaturalFrequencyGrid(0, 0, 0, 100)
        }
        val normalized = DoubleArray(4) { raw[it] * 100.0 / sum }
        val floors = IntArray(4) { normalized[it].toInt() }
        var remainder = 100 - floors.sum()
        val order = (0..3).sortedByDescending { normalized[it] - floors[it] }
        var i = 0
        while (remainder > 0) {
            floors[order[i % 4]] += 1
            remainder -= 1
            i += 1
        }
        return NaturalFrequencyGrid(
            tp = floors[0],
            fp = floors[1],
            fn = floors[2],
            tn = floors[3]
        )
    }

    /**
     * Evaluates an Exam submission: posterior within ±2% abs error + binary >=50% call.
     */
    fun evaluate(
        problem: BayesProblem,
        estimatedPosterior: Double,
        predictedOver50: Boolean
    ): BayesEvaluation {
        val est = estimatedPosterior.coerceIn(0.0, 1.0)
        val err = abs(est - problem.targetPosterior)
        val withinTol = err <= POSTERIOR_TOLERANCE + 1e-9
        val binaryOk = predictedOver50 == problem.isOver50Percent
        return BayesEvaluation(
            posteriorErrorAbs = err,
            posteriorWithinTolerance = withinTol,
            binaryCallCorrect = binaryOk,
            fullPass = withinTol && binaryOk
        )
    }

    fun formatPercent(value: Double, decimals: Int = 1): String {
        val pct = (value.coerceIn(0.0, 1.0) * 100.0)
        return if (decimals <= 0) {
            "${pct.roundToInt()}%"
        } else {
            val scale = pow10(decimals)
            val rounded = (pct * scale).roundToInt() / scale
            "${rounded}%"
        }
    }

    fun formatRatio(value: Double): String = when {
        value.isInfinite() -> "∞"
        value.isNaN() -> "—"
        value >= 100.0 -> value.roundToInt().toString()
        else -> {
            val rounded = (value * 100.0).roundToInt() / 100.0
            rounded.toString()
        }
    }

    fun generateExamSet(
        count: Int = 5,
        seed: Long = System.currentTimeMillis()
    ): List<BayesProblem> {
        val rng = Random(seed)
        val domains = BayesDomain.entries
        return List(count.coerceAtLeast(1)) { idx ->
            val domain = domains[idx % domains.size]
            generateProblem(domain, rng, idx)
        }
    }

    private fun generateProblem(domain: BayesDomain, rng: Random, index: Int): BayesProblem {
        return when (domain) {
            BayesDomain.MEDICAL_SCREENING -> {
                val priors = doubleArrayOf(0.01, 0.02, 0.05, 0.10, 0.20, 0.35)
                val sensList = doubleArrayOf(0.85, 0.90, 0.95, 0.98)
                val specList = doubleArrayOf(0.80, 0.88, 0.90, 0.95, 0.96)
                val prior = priors[rng.nextInt(priors.size)]
                val sens = sensList[rng.nextInt(sensList.size)]
                val spec = specList[rng.nextInt(specList.size)]
                val res = compute(prior, sens, spec)
                val postPct = formatPercent(res.posteriorGivenPositive, 1)
                val pPct = formatPercent(prior, 0)
                val sPct = formatPercent(sens, 0)
                val spPct = formatPercent(spec, 0)
                val fprPct = formatPercent(1.0 - spec, 0)
                BayesProblem(
                    id = "bayes_med_${index}_${rng.nextInt(999)}",
                    domain = domain,
                    conceptTag = "base_rate_medical",
                    prior = prior,
                    sensitivity = sens,
                    specificity = spec,
                    targetPosterior = res.posteriorGivenPositive,
                    lrPositive = res.lrPositive,
                    promptEs = "Tamizaje (solo educativo): prevalencia $pPct, sensibilidad $sPct, especificidad $spPct. Si el test da +, ¿cuál es P(H|+)?" ,
                    promptEn = "Screening (educational only): prevalence $pPct, sensitivity $sPct, specificity $spPct. Given a + result, what is P(H|+)?",
                    derivationEs = "TP = ${formatPercent(res.tpProb, 2)}, FP = ${formatPercent(res.fpProb, 2)} (FPR $fprPct).\nP(H|+) = TP/(TP+FP) = $postPct · LR+ = ${formatRatio(res.lrPositive)}.",
                    derivationEn = "TP = ${formatPercent(res.tpProb, 2)}, FP = ${formatPercent(res.fpProb, 2)} (FPR $fprPct).\nP(H|+) = TP/(TP+FP) = $postPct · LR+ = ${formatRatio(res.lrPositive)}."
                )
            }
            BayesDomain.FORENSIC_FALLACY -> {
                val priors = doubleArrayOf(0.005, 0.01, 0.02, 0.04, 0.15)
                val sensList = doubleArrayOf(0.96, 0.99, 0.95)
                val specList = doubleArrayOf(0.95, 0.97, 0.98, 0.99)
                val prior = priors[rng.nextInt(priors.size)]
                val sens = sensList[rng.nextInt(sensList.size)]
                val spec = specList[rng.nextInt(specList.size)]
                val res = compute(prior, sens, spec)
                val postPct = formatPercent(res.posteriorGivenPositive, 1)
                BayesProblem(
                    id = "bayes_for_${index}_${rng.nextInt(999)}",
                    domain = domain,
                    conceptTag = "prosecutors_fallacy",
                    prior = prior,
                    sensitivity = sens,
                    specificity = spec,
                    targetPosterior = res.posteriorGivenPositive,
                    lrPositive = res.lrPositive,
                    promptEs = "Caso forense: probabilidad previa ${formatPercent(prior, 1)}. Coincidencia con sensibilidad ${formatPercent(sens, 0)} y especificidad ${formatPercent(spec, 0)}. Estima P(culpable|match).",
                    promptEn = "Forensic match: prior odds base ${formatPercent(prior, 1)}. Marker sensitivity ${formatPercent(sens, 0)}, specificity ${formatPercent(spec, 0)}. Estimate P(guilt|match).",
                    derivationEs = "Evita la falacia del fiscal: P(match|inocente)=${formatPercent(1.0 - spec, 1)}.\nOdds post = ${formatRatio(res.priorOdds)} × ${formatRatio(res.lrPositive)} = ${formatRatio(res.posteriorOdds)} ⇒ $postPct.",
                    derivationEn = "Avoid prosecutor's fallacy: P(match|innocent)=${formatPercent(1.0 - spec, 1)}.\nPost odds = ${formatRatio(res.priorOdds)} × ${formatRatio(res.lrPositive)} = ${formatRatio(res.posteriorOdds)} ⇒ $postPct."
                )
            }
            BayesDomain.INDUSTRIAL_DEFECT -> {
                val priors = doubleArrayOf(0.03, 0.08, 0.12, 0.25, 0.40)
                val sensList = doubleArrayOf(0.88, 0.92, 0.96)
                val specList = doubleArrayOf(0.85, 0.90, 0.94, 0.96)
                val prior = priors[rng.nextInt(priors.size)]
                val sens = sensList[rng.nextInt(sensList.size)]
                val spec = specList[rng.nextInt(specList.size)]
                val res = compute(prior, sens, spec)
                val postPct = formatPercent(res.posteriorGivenPositive, 1)
                BayesProblem(
                    id = "bayes_ind_${index}_${rng.nextInt(999)}",
                    domain = domain,
                    conceptTag = "industrial_defect",
                    prior = prior,
                    sensitivity = sens,
                    specificity = spec,
                    targetPosterior = res.posteriorGivenPositive,
                    lrPositive = res.lrPositive,
                    promptEs = "Planta industrial: tasa de defecto ${formatPercent(prior, 0)}. Sensor detecta ${formatPercent(sens, 0)} de fallas con ${formatPercent(spec, 0)} de especificidad. Si alarma activa, ¿P(defecto|+)?",
                    promptEn = "Industrial QA: defect rate ${formatPercent(prior, 0)}. Sensor catches ${formatPercent(sens, 0)} of defects with ${formatPercent(spec, 0)} specificity. Given alarm +, find P(defect|+).",
                    derivationEs = "P(+) = ${formatPercent(res.evidencePositiveProb, 2)}.\nP(defecto|+) = ${formatPercent(res.tpProb, 2)} / ${formatPercent(res.evidencePositiveProb, 2)} = $postPct.",
                    derivationEn = "P(+) = ${formatPercent(res.evidencePositiveProb, 2)}.\nP(defect|+) = ${formatPercent(res.tpProb, 2)} / ${formatPercent(res.evidencePositiveProb, 2)} = $postPct."
                )
            }
            BayesDomain.SEQUENTIAL_TWO_TEST -> {
                val priors = doubleArrayOf(0.02, 0.05, 0.10, 0.15)
                val sens1 = doubleArrayOf(0.90, 0.92, 0.95)[rng.nextInt(3)]
                val spec1 = doubleArrayOf(0.85, 0.90, 0.92)[rng.nextInt(3)]
                val sens2 = doubleArrayOf(0.85, 0.90, 0.94)[rng.nextInt(3)]
                val spec2 = doubleArrayOf(0.88, 0.92, 0.95)[rng.nextInt(3)]
                val prior = priors[rng.nextInt(priors.size)]
                val seq = computeSequential(prior, sens1, spec1, true, sens2, spec2, true)
                BayesProblem(
                    id = "bayes_seq_${index}_${rng.nextInt(999)}",
                    domain = domain,
                    conceptTag = "sequential_updating",
                    prior = prior,
                    sensitivity = sens1,
                    specificity = spec1,
                    test2Sensitivity = sens2,
                    test2Specificity = spec2,
                    test1Positive = true,
                    test2Positive = true,
                    targetPosterior = seq.finalPosterior,
                    lrPositive = seq.combinedLikelihoodRatio,
                    promptEs = "2 pruebas indep. (+,+): base ${formatPercent(prior, 0)}. Test 1: S=${formatPercent(sens1, 0)}, E=${formatPercent(spec1, 0)}. Test 2: S=${formatPercent(sens2, 0)}, E=${formatPercent(spec2, 0)}. ¿P(H|+,+)?",
                    promptEn = "2 indep. tests (+,+): prior ${formatPercent(prior, 0)}. Test 1: S=${formatPercent(sens1, 0)}, Sp=${formatPercent(spec1, 0)}. Test 2: S=${formatPercent(sens2, 0)}, Sp=${formatPercent(spec2, 0)}. Find P(H|+,+).",
                    derivationEs = "Etapa 1: P(H|+) = ${formatPercent(seq.stage1Posterior, 1)}.\nEtapa 2 (LR+ comb=${formatRatio(seq.combinedLikelihoodRatio)}): P(H|+,+) = ${formatPercent(seq.finalPosterior, 1)}.",
                    derivationEn = "Stage 1: P(H|+) = ${formatPercent(seq.stage1Posterior, 1)}.\nStage 2 (combined LR+=${formatRatio(seq.combinedLikelihoodRatio)}): P(H|+,+) = ${formatPercent(seq.finalPosterior, 1)}."
                )
            }
        }
    }

    private fun pow10(n: Int): Double {
        var acc = 1.0
        repeat(n) { acc *= 10.0 }
        return acc
    }
}

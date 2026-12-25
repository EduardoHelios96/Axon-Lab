package com.example

import com.example.labs.bayes.BayesEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BayesEngineTest {

    @Test
    fun baseRateParadoxAndLikelihoodRatiosMatchExactMath() {
        // Classic paradox: 1% prev, 95% sens, 90% spec -> P(H|+) = 0.0095 / 0.1085 ≈ 8.7558%
        val res = BayesEngine.compute(prior = 0.01, sensitivity = 0.95, specificity = 0.90)
        assertFalse(res.isDegenerate)
        assertEquals(0.0875576, res.posteriorGivenPositive, 1e-5)
        assertEquals(9.5, res.lrPositive, 1e-6)
        assertEquals(0.05 / 0.90, res.lrNegative, 1e-6)
        assertEquals(100, res.grid100.total)

        // Odds form consistency: O_post = O_prior * LR+
        val postFromOdds = res.posteriorOdds / (1.0 + res.posteriorOdds)
        assertEquals(res.posteriorGivenPositive, postFromOdds, 1e-9)
    }

    @Test
    fun twoStageSequentialUpdatingAppliesCombinedLikelihoodRatio() {
        val seq = BayesEngine.computeSequential(
            prior = 0.01,
            sens1 = 0.95,
            spec1 = 0.90,
            test1Positive = true,
            sens2 = 0.90,
            spec2 = 0.95,
            test2Positive = true
        )
        // Stage 1: ~8.7558%, LR1 = 9.5, LR2 = 0.90/0.05 = 18.0 -> combined LR = 171.0
        assertEquals(0.0875576, seq.stage1Posterior, 1e-5)
        assertEquals(171.0, seq.combinedLikelihoodRatio, 1e-6)
        val expectedOdds = (0.01 / 0.99) * 171.0
        val expectedFinal = expectedOdds / (1.0 + expectedOdds)
        assertEquals(expectedFinal, seq.finalPosterior, 1e-6)
        assertTrue(seq.finalPosterior > 0.60)
    }

    @Test
    fun zeroDenominatorIsGuardedCleanly() {
        // Prior 0% and Specificity 100% -> P(+) = 0
        val res = BayesEngine.compute(prior = 0.0, sensitivity = 0.95, specificity = 1.0)
        assertTrue(res.isDegenerate)
        assertEquals(0.0, res.posteriorGivenPositive, 1e-9)
        assertEquals(100, res.grid100.total)
    }

    @Test
    fun examEvaluationChecksTwoPercentToleranceAndBinaryCall() {
        val set = BayesEngine.generateExamSet(count = 4, seed = 123L)
        val p = set.first()
        val pass = BayesEngine.evaluate(p, p.targetPosterior + 0.015, p.isOver50Percent)
        assertTrue(pass.posteriorWithinTolerance)
        assertTrue(pass.binaryCallCorrect)
        assertTrue(pass.fullPass)

        val failTol = BayesEngine.evaluate(p, p.targetPosterior + 0.05, p.isOver50Percent)
        assertFalse(failTol.posteriorWithinTolerance)
        assertTrue(failTol.binaryCallCorrect)
        assertFalse(failTol.fullPass)

        val failCall = BayesEngine.evaluate(p, p.targetPosterior, !p.isOver50Percent)
        assertFalse(failCall.binaryCallCorrect)
        assertFalse(failCall.fullPass)
    }
}

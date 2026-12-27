package com.example.core.engine

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow

/**
 * Pure Kotlin JVM EZ-Diffusion 2AFC psychometric engine (Wagenmakers, van der Maas & Grasman, 2007).
 * Zero android.*, zero org.json.*, zero androidx.* imports.
 * Decomposes binary accuracy and correct-trial RT moments into drift rate (v),
 * boundary separation (a), and non-decision time (T_er).
 */
sealed class EzDiffusionResult {
    data class Valid(
        val driftRateV: Double,
        val boundarySeparationA: Double,
        val nonDecisionTimeSec: Double,
        val meanDecisionTimeSec: Double,
        val edgeCorrectedPc: Double,
        val nTrials: Int
    ) : EzDiffusionResult() {
        val nonDecisionTimeMs: Double get() = nonDecisionTimeSec * 1000.0
    }

    data class InsufficientSignal(
        val reason: String,
        val nTrials: Int
    ) : EzDiffusionResult()

    data class NoisyFit(
        val reason: String,
        val nTrials: Int
    ) : EzDiffusionResult()
}

data class EzDiffusionSessionSummary(
    val moduleId: String,
    val labelEs: String,
    val labelEn: String,
    val totalTrials: Int,
    val result: EzDiffusionResult
)

object EzDiffusionEngine {

    const val SCALING_S: Double = 0.1
    const val SCALING_S2: Double = 0.01
    const val MIN_TRIALS: Int = 10

    val ELIGIBLE_MODULE_IDS: Set<String> = setOf(
        LabRegistry.ID_FLANKER_STROOP,
        LabRegistry.ID_SPEED_SCAN,
        LabRegistry.ID_TASK_SWITCH
    )

    /**
     * Exact Wagenmakers et al. (2007) EZ-Diffusion equations with scaling s = 0.1 (s^2 = 0.01).
     */
    fun estimate(
        nTrials: Int,
        accuracy: Double,
        meanCorrectRtSec: Double,
        varCorrectRtSec: Double
    ): EzDiffusionResult {
        if (nTrials < MIN_TRIALS) {
            return EzDiffusionResult.InsufficientSignal(reason = "sample_too_small", nTrials = nTrials)
        }
        if (!accuracy.isFinite() || !meanCorrectRtSec.isFinite() || !varCorrectRtSec.isFinite()) {
            return EzDiffusionResult.NoisyFit(reason = "non_finite_input", nTrials = nTrials)
        }
        if (varCorrectRtSec <= 0.0 || meanCorrectRtSec <= 0.0) {
            return EzDiffusionResult.NoisyFit(reason = "invalid_rt_moments", nTrials = nTrials)
        }

        val clamped = accuracy.coerceIn(0.0, 1.0)
        val pc = when {
            clamped == 0.0 -> 1.0 / (2.0 * nTrials.toDouble())
            clamped == 1.0 -> 1.0 - (1.0 / (2.0 * nTrials.toDouble()))
            else -> clamped
        }

        if (abs(pc - 0.5) < 1e-12) {
            return EzDiffusionResult.InsufficientSignal(reason = "chance_accuracy", nTrials = nTrials)
        }

        val logit = ln(pc / (1.0 - pc))
        val inner = logit * (pc * pc * logit - pc * logit + pc - 0.5) / varCorrectRtSec
        if (!inner.isFinite() || inner <= 0.0) {
            return EzDiffusionResult.NoisyFit(reason = "non_positive_radicand", nTrials = nTrials)
        }

        val sign = if (pc > 0.5) 1.0 else -1.0
        val v = sign * SCALING_S * inner.pow(0.25)
        if (!v.isFinite() || abs(v) < 1e-12) {
            return EzDiffusionResult.NoisyFit(reason = "degenerate_drift", nTrials = nTrials)
        }

        val a = (SCALING_S2 * logit) / v
        val expNegL = exp(-logit)
        val denom = 1.0 + expNegL
        if (!a.isFinite() || !expNegL.isFinite() || abs(denom) < 1e-12) {
            return EzDiffusionResult.NoisyFit(reason = "unstable_boundary", nTrials = nTrials)
        }

        val mdt = (a / (2.0 * v)) * ((1.0 - expNegL) / denom)
        val tEr = meanCorrectRtSec - mdt

        if (!mdt.isFinite() || !tEr.isFinite() || a <= 0.0 || tEr < 0.0) {
            return EzDiffusionResult.NoisyFit(reason = "negative_ter", nTrials = nTrials)
        }

        return EzDiffusionResult.Valid(
            driftRateV = v,
            boundarySeparationA = a,
            nonDecisionTimeSec = tEr,
            meanDecisionTimeSec = mdt,
            edgeCorrectedPc = pc,
            nTrials = nTrials
        )
    }

    /**
     * Unbiased sample variance (n - 1) of correct-trial RTs expressed in seconds^2.
     */
    fun sampleVarianceSec(correctRtsMs: List<Int>): Double? {
        if (correctRtsMs.size < 2) return null
        val secs = correctRtsMs.map { it / 1000.0 }
        val mean = secs.average()
        var sumSq = 0.0
        for (x in secs) {
            val d = x - mean
            sumSq += d * d
        }
        val variance = sumSq / (secs.size - 1).toDouble()
        return if (variance.isFinite() && variance > 0.0) variance else null
    }

    /**
     * Summarizes latest eligible 2AFC session for each binary RT module.
     */
    fun summarizeLatestSessions(sessions: List<SessionResult>): List<EzDiffusionSessionSummary> {
        return ELIGIBLE_MODULE_IDS.mapNotNull { modId ->
            val latest = sessions
                .filter { it.moduleId == modId }
                .maxByOrNull { it.timestampMs }
                ?: return@mapNotNull null

            val spec = LabRegistry.findById(modId)
            val labelEs = spec?.name?.es ?: modId
            val labelEn = spec?.name?.en ?: modId

            val res = when {
                latest.trialsCompleted < MIN_TRIALS ->
                    EzDiffusionResult.InsufficientSignal("sample_too_small", latest.trialsCompleted)
                latest.meanReactionMs == null || latest.correctRtVarSec == null ->
                    EzDiffusionResult.InsufficientSignal("missing_rt_variance", latest.trialsCompleted)
                else -> estimate(
                    nTrials = latest.trialsCompleted,
                    accuracy = (latest.accuracyPercent / 100.0).coerceIn(0.0, 1.0),
                    meanCorrectRtSec = latest.meanReactionMs / 1000.0,
                    varCorrectRtSec = latest.correctRtVarSec
                )
            }
            EzDiffusionSessionSummary(
                moduleId = modId,
                labelEs = labelEs,
                labelEn = labelEn,
                totalTrials = latest.trialsCompleted,
                result = res
            )
        }
    }
}

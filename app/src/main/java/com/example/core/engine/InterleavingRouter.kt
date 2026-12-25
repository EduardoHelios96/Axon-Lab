package com.example.core.engine

import kotlin.random.Random

/**
 * Pure JVM 3-step Anti-Autopilot Roulette router (zero android.* imports).
 * Guarantees zero duplicate cognitive module or STEM discipline across the 3-step queue:
 *   1. Cognitive micro-session (prioritizing due/low-EMA or mutator-active).
 *   2. STEM Exam challenge (random discipline, confidence-gated, formulas hidden).
 *   3. Overdue / blind-spot review (or distinct unused STEM lab if none exist).
 */
sealed interface RouletteStep {
    val mutator: ChaosMutator
    val hideFormulasUntilSubmit: Boolean

    data class CognitiveStep(
        val moduleId: String,
        val domain: CognitiveDomain,
        override val mutator: ChaosMutator,
        override val hideFormulasUntilSubmit: Boolean = true
    ) : RouletteStep

    data class StemExamStep(
        val labId: StemLabId,
        val conceptTag: String?,
        val isBlindSpotReview: Boolean,
        override val mutator: ChaosMutator,
        override val hideFormulasUntilSubmit: Boolean = true
    ) : RouletteStep
}

data class RouletteQueue(
    val steps: List<RouletteStep>,
    val seed: Long,
    val hideFormulasBanner: Boolean = true
)

object InterleavingRouter {

    fun buildQueue(
        snapshot: CognitiveProfileSnapshot,
        modules: List<CognitiveGameModule>,
        stemProgress: List<StemLabProgress>,
        masteryStates: Map<String, MasteryState>,
        calibrationRecords: List<CalibrationRecord>,
        mutatorsAutoEnabled: Boolean,
        nowMs: Long,
        seed: Long
    ): RouletteQueue {
        val rng = Random(seed)
        val usedStemLabs = mutableSetOf<StemLabId>()
        val usedDomains = mutableSetOf<CognitiveDomain>()
        val steps = mutableListOf<RouletteStep>()

        // 1. Cognitive micro-session: prioritize lowest-EMA domain, or mutator-eligible if tied.
        val chosenModule = modules
            .sortedWith(
                compareBy<CognitiveGameModule> { snapshot.domainScores[it.domain] ?: 0.0 }
                    .thenBy { rng.nextInt(100) }
            )
            .firstOrNull()

        if (chosenModule != null) {
            usedDomains.add(chosenModule.domain)
            val domainAcc = snapshot.domainScores[chosenModule.domain] ?: 0.0
            val modMutator = if (mutatorsAutoEnabled) {
                MutatorEngine.selectMutator(domainAcc, seed + 11L, manualOptIn = false)
            } else {
                ChaosMutator.NONE
            }
            steps.add(
                RouletteStep.CognitiveStep(
                    moduleId = chosenModule.id,
                    domain = chosenModule.domain,
                    mutator = modMutator,
                    hideFormulasUntilSubmit = true
                )
            )
        }

        // 2. Random STEM Exam challenge (confidence-gated).
        val allStemIds = StemLabId.entries.toList()
        val step2Lab = allStemIds[rng.nextInt(allStemIds.size)]
        usedStemLabs.add(step2Lab)
        val step2Acc = stemProgress.firstOrNull { it.labId == step2Lab }?.accuracyPercent ?: 0.0
        val step2Mutator = if (mutatorsAutoEnabled) {
            MutatorEngine.selectMutator(step2Acc, seed + 23L, manualOptIn = false)
        } else {
            ChaosMutator.NONE
        }
        steps.add(
            RouletteStep.StemExamStep(
                labId = step2Lab,
                conceptTag = null,
                isBlindSpotReview = false,
                mutator = step2Mutator,
                hideFormulasUntilSubmit = true
            )
        )

        // 3. Overdue / blind-spot review, preferring a distinct STEM lab not used in step 2.
        val dueList = MasteryScheduler.dueQueue(masteryStates, nowMs)
        val blindSpots = CalibrationEngine.extractBlindSpots(calibrationRecords)

        val blindSpotLabCandidate = blindSpots.firstNotNullOfOrNull { bs ->
            val lab = StemLabId.fromRegistryId(bs.moduleId)
            if (lab != null && lab !in usedStemLabs) lab to bs.conceptTag else null
        }
        val dueLabCandidate = dueList.firstNotNullOfOrNull { ms ->
            val lab = StemLabId.fromRegistryId(ms.moduleId)
            if (lab != null && lab !in usedStemLabs) lab to ms.conceptTag else null
        }

        val step3: RouletteStep = when {
            blindSpotLabCandidate != null -> {
                val (lab, tag) = blindSpotLabCandidate
                usedStemLabs.add(lab)
                val acc = stemProgress.firstOrNull { it.labId == lab }?.accuracyPercent ?: 0.0
                val mut = if (mutatorsAutoEnabled) MutatorEngine.selectMutator(acc, seed + 37L) else ChaosMutator.NONE
                RouletteStep.StemExamStep(lab, tag, isBlindSpotReview = true, mutator = mut, hideFormulasUntilSubmit = true)
            }
            dueLabCandidate != null -> {
                val (lab, tag) = dueLabCandidate
                usedStemLabs.add(lab)
                val acc = stemProgress.firstOrNull { it.labId == lab }?.accuracyPercent ?: 0.0
                val mut = if (mutatorsAutoEnabled) MutatorEngine.selectMutator(acc, seed + 37L) else ChaosMutator.NONE
                RouletteStep.StemExamStep(lab, tag, isBlindSpotReview = true, mutator = mut, hideFormulasUntilSubmit = true)
            }
            else -> {
                val remaining = allStemIds.filter { it !in usedStemLabs }
                val pick = remaining[rng.nextInt(remaining.size)]
                usedStemLabs.add(pick)
                val acc = stemProgress.firstOrNull { it.labId == pick }?.accuracyPercent ?: 0.0
                val mut = if (mutatorsAutoEnabled) MutatorEngine.selectMutator(acc, seed + 37L) else ChaosMutator.NONE
                RouletteStep.StemExamStep(pick, conceptTag = null, isBlindSpotReview = false, mutator = mut, hideFormulasUntilSubmit = true)
            }
        }
        steps.add(step3)

        return RouletteQueue(steps = steps, seed = seed, hideFormulasBanner = true)
    }
}

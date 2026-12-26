package com.example.core.engine

import kotlin.random.Random

/**
 * Pure Kotlin JVM Adaptive Session Composer (0 android.*, 0 org.json.*).
 * Time-boxed presets: 3m (3 blocks), 5m (3 blocks), 10m (5 blocks), 15m (8 blocks).
 * Applies chronotype peak/off-peak guidance ONLY when bucket n >= ChronotypeAnalyzer.MIN_BUCKET_SAMPLES (3).
 * Keeps Global AXON cognitive EMA% and STEM mastery strictly isolated.
 */
enum class SessionPreset(
    val id: String,
    val minutes: Int,
    val labelEs: String,
    val labelEn: String
) {
    QUICK_3M("3m", 3, "3 min", "3 min"),
    DAILY_5M("5m", 5, "5 min", "5 min"),
    DEEP_10M("10m", 10, "10 min", "10 min"),
    POLYMATH_15M("15m", 15, "15 min", "15 min");

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
}

enum class ChronotypeGuidance(val labelEs: String, val labelEn: String) {
    PEAK("Pico: mayor reto", "Peak: high challenge"),
    OFF_PEAK("Valle: repaso espaciado", "Off-peak: spaced recall"),
    NEUTRAL("Sin sesgo horario (n<3)", "Neutral timing (n<3)");

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
}

sealed class ComposerBlock {
    data class Cognitive(
        val moduleId: String,
        val domain: CognitiveDomain,
        val mutator: ChaosMutator = ChaosMutator.NONE
    ) : ComposerBlock()

    data class Stem(
        val labId: StemLabId,
        val mutator: ChaosMutator = ChaosMutator.NONE,
        val isDueReview: Boolean = false
    ) : ComposerBlock()

    data class BlindSpot(
        val labId: StemLabId,
        val conceptTag: String?
    ) : ComposerBlock()

    data class FormulaDrill(
        val labId: StemLabId,
        val drillId: String
    ) : ComposerBlock()

    data class Paradox(
        val labId: StemLabId
    ) : ComposerBlock()
}

data class ComposedPlan(
    val preset: SessionPreset,
    val blocks: List<ComposerBlock>,
    val guidance: ChronotypeGuidance,
    val seed: Long
) {
    fun summaryLine(isSpanish: Boolean): String {
        val cog = blocks.count { it is ComposerBlock.Cognitive }
        val stem = blocks.count { it is ComposerBlock.Stem || it is ComposerBlock.BlindSpot }
        val drill = blocks.count { it is ComposerBlock.FormulaDrill }
        val pdx = blocks.count { it is ComposerBlock.Paradox }
        return if (isSpanish) {
            buildList {
                if (cog > 0) add("$cog Cog")
                if (stem > 0) add("$stem STEM")
                if (drill > 0) add("$drill Fórmula")
                if (pdx > 0) add("$pdx Paradoja")
            }.joinToString(" · ")
        } else {
            buildList {
                if (cog > 0) add("$cog Cog")
                if (stem > 0) add("$stem STEM")
                if (drill > 0) add("$drill Drill")
                if (pdx > 0) add("$pdx Paradox")
            }.joinToString(" · ")
        }
    }
}

object DailyComposerEngine {

    fun evaluateGuidance(
        nowHour: Int,
        chronotypeReport: ChronotypeReport
    ): ChronotypeGuidance {
        val best = chronotypeReport.bestWindow
        if (best !is BestWindowResult.OptimalWindow) return ChronotypeGuidance.NEUTRAL
        if (best.stats.sampleCount < ChronotypeAnalyzer.MIN_BUCKET_SAMPLES) return ChronotypeGuidance.NEUTRAL
        val currentBucket = TimeBucket.fromHour(nowHour)
        val currentStats = chronotypeReport.statsFor(currentBucket)
        return when {
            currentBucket == best.bucket -> ChronotypeGuidance.PEAK
            currentStats.sampleCount >= ChronotypeAnalyzer.MIN_BUCKET_SAMPLES -> ChronotypeGuidance.OFF_PEAK
            else -> ChronotypeGuidance.NEUTRAL
        }
    }

    fun compose(
        preset: SessionPreset,
        nowHour: Int,
        snapshot: CognitiveProfileSnapshot,
        modules: List<CognitiveGameModule>,
        stemProgress: List<StemLabProgress>,
        masteryStates: Map<String, MasteryState>,
        calibrationRecords: List<CalibrationRecord>,
        chronotypeReport: ChronotypeReport,
        mutatorsAutoEnabled: Boolean,
        nowMs: Long,
        seed: Long
    ): ComposedPlan {
        val rng = Random(seed)
        val guidance = evaluateGuidance(nowHour, chronotypeReport)
        val blocks = mutableListOf<ComposerBlock>()
        val usedCogIds = mutableSetOf<String>()
        val usedStemLabs = mutableSetOf<StemLabId>()
        val usedCategories = mutableSetOf<LabCategory>()

        val progByLab = stemProgress.associateBy { it.labId }
        val dueLabs = MasteryScheduler.dueQueue(masteryStates, nowMs)
            .mapNotNull { StemLabId.fromRegistryId(it.moduleId) }
            .distinct()
        val blindSpots = CalibrationEngine.extractBlindSpots(calibrationRecords)
            .mapNotNull { bs -> StemLabId.fromRegistryId(bs.moduleId)?.let { it to bs.conceptTag } }

        fun mutatorFor(acc: Double, salt: Long): ChaosMutator =
            if (mutatorsAutoEnabled && guidance != ChronotypeGuidance.OFF_PEAK) {
                MutatorEngine.selectMutator(acc, seed + salt)
            } else {
                ChaosMutator.NONE
            }

        fun pickCognitive(): ComposerBlock.Cognitive? {
            val avail = modules.filter { it.id !in usedCogIds }
            if (avail.isEmpty()) return null
            val chosen = when (guidance) {
                ChronotypeGuidance.PEAK -> avail.sortedWith(
                    compareByDescending<CognitiveGameModule> { snapshot.domainScores[it.domain] ?: 0.0 }
                        .thenBy { rng.nextInt(100) }
                ).first()
                ChronotypeGuidance.OFF_PEAK -> avail.sortedWith(
                    compareBy<CognitiveGameModule> { snapshot.domainScores[it.domain] ?: 0.0 }
                        .thenBy { rng.nextInt(100) }
                ).first()
                ChronotypeGuidance.NEUTRAL -> avail.sortedWith(
                    compareBy<CognitiveGameModule> { snapshot.domainScores[it.domain] ?: 0.0 }
                        .thenBy { rng.nextInt(100) }
                ).first()
            }
            usedCogIds.add(chosen.id)
            val acc = snapshot.domainScores[chosen.domain] ?: 0.0
            return ComposerBlock.Cognitive(chosen.id, chosen.domain, mutatorFor(acc, usedCogIds.size * 17L))
        }

        fun pickStem(preferNewCategory: Boolean = false, preferDue: Boolean = true): ComposerBlock.Stem? {
            val allAvail = StemLabId.entries.filter { it !in usedStemLabs }
            if (allAvail.isEmpty()) return null

            val categoryCandidates = if (preferNewCategory && usedCategories.isNotEmpty()) {
                allAvail.filter { lab -> LabsFilterEngine.categoriesFor(lab).any { it !in usedCategories } }
                    .ifEmpty { allAvail }
            } else {
                allAvail
            }

            val duePick = if (preferDue) categoryCandidates.firstOrNull { it in dueLabs } else null
            val chosen = duePick ?: when (guidance) {
                ChronotypeGuidance.PEAK -> categoryCandidates.sortedWith(
                    compareByDescending<StemLabId> { progByLab[it]?.accuracyPercent ?: 0.0 }
                        .thenBy { rng.nextInt(100) }
                ).first()
                else -> categoryCandidates.sortedWith(
                    compareBy<StemLabId> { progByLab[it]?.accuracyPercent ?: 0.0 }
                        .thenBy { rng.nextInt(100) }
                ).first()
            }
            usedStemLabs.add(chosen)
            usedCategories.addAll(LabsFilterEngine.categoriesFor(chosen))
            val acc = progByLab[chosen]?.accuracyPercent ?: 0.0
            return ComposerBlock.Stem(chosen, mutatorFor(acc, usedStemLabs.size * 29L), isDueReview = chosen in dueLabs)
        }

        fun pickBlindSpot(): ComposerBlock.BlindSpot? {
            val spot = blindSpots.firstOrNull { (lab, _) -> lab !in usedStemLabs } ?: return null
            usedStemLabs.add(spot.first)
            usedCategories.addAll(LabsFilterEngine.categoriesFor(spot.first))
            return ComposerBlock.BlindSpot(spot.first, spot.second)
        }

        fun pickFormulaDrill(): ComposerBlock.FormulaDrill {
            val avail = StemLabId.entries.filter { it !in usedStemLabs }.ifEmpty { StemLabId.entries }
            val chosen = avail[rng.nextInt(avail.size)]
            usedStemLabs.add(chosen)
            usedCategories.addAll(LabsFilterEngine.categoriesFor(chosen))
            val drill = FormulaDrillEngine.forLab(chosen).firstOrNull() ?: FormulaDrillEngine.allDrills.first()
            return ComposerBlock.FormulaDrill(drill.labId, drill.id)
        }

        fun pickParadox(): ComposerBlock.Paradox {
            val avail = StemLabId.entries.filter { it !in usedStemLabs && ParadoxRegistry.forLab(it) != null }
                .ifEmpty { StemLabId.entries.filter { ParadoxRegistry.forLab(it) != null } }
            val chosen = avail[rng.nextInt(avail.size)]
            usedStemLabs.add(chosen)
            usedCategories.addAll(LabsFilterEngine.categoriesFor(chosen))
            return ComposerBlock.Paradox(chosen)
        }

        when (preset) {
            SessionPreset.QUICK_3M -> {
                val queue = InterleavingRouter.buildQueue(
                    snapshot = snapshot,
                    modules = modules,
                    stemProgress = stemProgress,
                    masteryStates = masteryStates,
                    calibrationRecords = calibrationRecords,
                    mutatorsAutoEnabled = mutatorsAutoEnabled && guidance != ChronotypeGuidance.OFF_PEAK,
                    nowMs = nowMs,
                    seed = seed
                )
                for (step in queue.steps) {
                    when (step) {
                        is RouletteStep.CognitiveStep -> blocks.add(ComposerBlock.Cognitive(step.moduleId, step.domain, step.mutator))
                        is RouletteStep.StemExamStep -> if (step.isBlindSpotReview) {
                            blocks.add(ComposerBlock.BlindSpot(step.labId, step.conceptTag))
                        } else {
                            blocks.add(ComposerBlock.Stem(step.labId, step.mutator))
                        }
                    }
                }
            }

            SessionPreset.DAILY_5M -> {
                pickCognitive()?.let { blocks.add(it) }
                pickStem(preferDue = true)?.let { blocks.add(it) }
                blocks.add(pickBlindSpot() ?: pickFormulaDrill())
            }

            SessionPreset.DEEP_10M -> {
                repeat(2) { pickCognitive()?.let { blocks.add(it) } }
                repeat(2) { pickStem(preferNewCategory = it > 0, preferDue = true)?.let { b -> blocks.add(b) } }
                blocks.add(if (guidance == ChronotypeGuidance.PEAK) pickParadox() else (pickBlindSpot() ?: pickParadox()))
            }

            SessionPreset.POLYMATH_15M -> {
                repeat(3) { pickCognitive()?.let { blocks.add(it) } }
                repeat(3) { pickStem(preferNewCategory = it > 0, preferDue = true)?.let { b -> blocks.add(b) } }
                blocks.add(pickFormulaDrill())
                blocks.add(pickParadox())
            }
        }

        return ComposedPlan(
            preset = preset,
            blocks = blocks,
            guidance = guidance,
            seed = seed
        )
    }
}

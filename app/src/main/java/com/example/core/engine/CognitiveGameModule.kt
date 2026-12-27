package com.example.core.engine

/**
 * Cognitive domains modeled by AXON-LAB v0.3.
 * Pure Kotlin JVM — zero Android dependencies.
 * Weights sum strictly to 1.0 (100%):
 * WM 20% + INH 15% + SPD 15% + QNT 15% + SWI 15% + VIS 20% = 100%.
 */
enum class CognitiveDomain(
    val id: String,
    val weight: Double,
    val accentHex: Long,
    val titleEs: String,
    val titleEn: String,
    val shortTitleEs: String,
    val shortTitleEn: String,
    val code: String
) {
    WORKING_MEMORY(
        id = "working_memory",
        weight = 0.20,
        accentHex = 0xFF38BDF8,
        titleEs = "Memoria de Trabajo",
        titleEn = "Working Memory",
        shortTitleEs = "Memoria",
        shortTitleEn = "Memory",
        code = "WM"
    ),
    INHIBITORY_CONTROL(
        id = "inhibitory_control",
        weight = 0.15,
        accentHex = 0xFF34D399,
        titleEs = "Control Inhibitorio",
        titleEn = "Inhibitory Control",
        shortTitleEs = "Inhibición",
        shortTitleEn = "Inhibition",
        code = "INH"
    ),
    PROCESSING_SPEED(
        id = "processing_speed",
        weight = 0.15,
        accentHex = 0xFFFBBF24,
        titleEs = "Velocidad de Procesamiento",
        titleEn = "Processing Speed",
        shortTitleEs = "Velocidad",
        shortTitleEn = "Speed",
        code = "SPD"
    ),
    NUMERICAL_AGILITY(
        id = "numerical_agility",
        weight = 0.15,
        accentHex = 0xFFFB7185,
        titleEs = "Agilidad Numérica",
        titleEn = "Numerical Agility",
        shortTitleEs = "Cálculo",
        shortTitleEn = "Quant",
        code = "QNT"
    ),
    COGNITIVE_FLEXIBILITY(
        id = "cognitive_flexibility",
        weight = 0.15,
        accentHex = 0xFFA78BFA,
        titleEs = "Flexibilidad Cognitiva",
        titleEn = "Cognitive Flexibility",
        shortTitleEs = "Cambio",
        shortTitleEn = "Switch",
        code = "SWI"
    ),
    VISUOSPATIAL_MEMORY(
        id = "visuospatial_memory",
        weight = 0.20,
        accentHex = 0xFF60A5FA,
        titleEs = "Memoria Visoespacial",
        titleEn = "Visuospatial Memory",
        shortTitleEs = "Espacial",
        shortTitleEn = "Spatial",
        code = "VIS"
    );

    fun title(isSpanish: Boolean): String = if (isSpanish) titleEs else titleEn
    fun shortTitle(isSpanish: Boolean): String = if (isSpanish) shortTitleEs else shortTitleEn
}

data class BilingualText(
    val es: String,
    val en: String
) {
    fun resolve(isSpanish: Boolean): String = if (isSpanish) es else en
}

data class SessionResult(
    val moduleId: String,
    val domain: CognitiveDomain,
    val timestampMs: Long,
    val durationSec: Int,
    val rawScorePercent: Double,
    val accuracyPercent: Double,
    val meanReactionMs: Int?,
    val interferenceMs: Int?,
    val startLevel: Int,
    val endLevel: Int,
    val trialsCompleted: Int,
    val correctTrials: Int,
    val context: SessionContext? = null,
    val correctRtVarSec: Double? = null,
    val postMortem: String = "",
    val hits: Int? = null,
    val misses: Int? = null,
    val falseAlarms: Int? = null,
    val correctRejections: Int? = null
)

/**
 * Difficulty state persisted per module so adaptation carries across days.
 */
data class ModuleDifficultyState(
    val moduleId: String,
    val level: Int = 1,
    val nBack: Int = 2,
    val exposureMs: Int = 420,
    val stimIntervalMs: Int = 2500,
    val corsiSpan: Int = 3
)

interface CognitiveGameModule {
    val id: String
    val domain: CognitiveDomain
    val name: BilingualText
    val subtitle: BilingualText
    val protocolTag: String
    val cognitiveFunction: BilingualText
    val neuralSubstrate: BilingualText
    val evidenceLevel: BilingualText
    val recommendedDurationSec: Int
    val defaultDifficulty: ModuleDifficultyState
    val tutorialSteps: List<BilingualText>

    fun adaptDifficulty(current: ModuleDifficultyState, result: SessionResult): ModuleDifficultyState
}

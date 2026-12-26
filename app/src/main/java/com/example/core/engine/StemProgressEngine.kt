package com.example.core.engine

import kotlin.math.roundToInt

/**
 * Pure JVM STEM mastery and progress engine (zero android.* imports).
 * Tracks Exam-mode sessions across the 11 STEM labs strictly isolated from Global AXON EMA%.
 */
enum class StemLabId(
    val registryId: String,
    val code: String,
    val titleEs: String,
    val titleEn: String
) {
    BOOLE("stem_logic_gates", "BOOLE", "Lógica Booleana", "Boolean Logic"),
    OPTIK("stem_optik_0", "OPTIK-0", "Óptica Geométrica", "Geometric Optics"),
    MATRIX("stem_matrix_gen", "MATRIX-GEN", "Álgebra Lineal 2D", "2D Linear Algebra"),
    STOICH("stem_stoich_lab", "STOICH-LAB", "Estequiometría Exacta", "Exact Stoichiometry"),
    TRUSS("stem_truss_2d", "TRUSS-2D", "Estática y Cerchas", "Statics & Trusses"),
    BAYES("stem_bayes_lab", "BAYES-LAB", "Inferencia Bayesiana", "Bayesian Inference"),
    GAME_THEORY("stem_game_theory", "GAME-THEORY", "Teoría de Juegos", "Game Theory"),
    PHYSIO("stem_physio_lab", "PHYSIO-LAB", "Fisiología Cuantitativa", "Quantitative Physiology"),
    ACH("stem_ach_deduce", "ACH-DEDUCE", "Hipótesis (Heuer ACH)", "Competing Hypotheses"),
    DIALECTICA("stem_dialectica", "DIALECTICA", "Lógica y Falacias", "Logic & Fallacies"),
    FERMI("stem_fermi_bench", "FERMI-BENCH", "Estimación Fermi", "Fermi Estimation"),
    SHANNON("stem_shannon_lab", "SHANNON-LAB", "Teoría de Información", "Information Theory"),
    GRAPH("stem_graph_lab", "GRAPH-LAB", "Grafos y Flujo", "Graphs & Network Flow"),
    DYN_SYS("stem_dyn_sys", "DYN-SYS", "Sistemas Dinámicos", "Dynamical Systems"),
    SIGNALS("stem_signals_lab", "SIGNALS-LAB", "Señales y Fourier DFT", "Signals & Fourier DFT");

    fun title(isSpanish: Boolean): String = if (isSpanish) titleEs else titleEn

    companion object {
        fun fromRegistryId(id: String): StemLabId? =
            entries.firstOrNull { it.registryId == id || it.code.equals(id, ignoreCase = true) }
    }
}

enum class StemMode {
    SANDBOX,
    EXAM
}

enum class StemReadoutScale(
    val id: String,
    val multiplier: Float,
    val labelEs: String,
    val labelEn: String
) {
    COMPACT("compact", 0.90f, "Compacto", "Compact"),
    NORMAL("normal", 1.00f, "Normal", "Normal"),
    LARGE("large", 1.20f, "Grande", "Large");

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn

    companion object {
        fun fromId(id: String?): StemReadoutScale =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: NORMAL
    }
}

enum class StemMasteryTier(
    val labelEs: String,
    val labelEn: String,
    val colorHex: Long
) {
    NOVICE("Novato", "Novice", 0xFF94A3B8),
    APPRENTICE("Aprendiz", "Apprentice", 0xFF60A5FA),
    PROFICIENT("Competente", "Proficient", 0xFF38BDF8),
    EXPERT("Experto", "Expert", 0xFF34D399),
    MASTER("Maestro", "Master", 0xFFFBBF24);

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
}

data class StemExamSessionRecord(
    val labId: StemLabId,
    val timestampMs: Long,
    val totalQuestions: Int,
    val correctAnswers: Int,
    val bestStreak: Int,
    val avgSolveMs: Long
) {
    val accuracyPercent: Double
        get() = if (totalQuestions <= 0) 0.0 else (correctAnswers.toDouble() / totalQuestions * 100.0).coerceIn(0.0, 100.0)
}

data class StemLabProgress(
    val labId: StemLabId,
    val examSessions: Int,
    val totalAttempts: Int,
    val totalCorrect: Int,
    val bestStreak: Int,
    val avgSolveMs: Long,
    val accuracyPercent: Double,
    val masteryTier: StemMasteryTier
)

object StemProgressEngine {

    const val EXAM_QUESTION_COUNT: Int = 5

    /**
     * Records a session ONLY in EXAM mode. SANDBOX sessions are strictly ignored.
     */
    fun recordSession(
        existing: List<StemExamSessionRecord>,
        mode: StemMode,
        record: StemExamSessionRecord
    ): List<StemExamSessionRecord> {
        if (mode != StemMode.EXAM) return existing
        if (record.totalQuestions <= 0) return existing
        val safeRecord = record.copy(
            correctAnswers = record.correctAnswers.coerceIn(0, record.totalQuestions),
            bestStreak = record.bestStreak.coerceIn(0, record.totalQuestions),
            avgSolveMs = record.avgSolveMs.coerceAtLeast(0L)
        )
        return existing + safeRecord
    }

    fun computeTier(accuracyPercent: Double, examSessions: Int): StemMasteryTier {
        if (examSessions <= 0) return StemMasteryTier.NOVICE
        val acc = accuracyPercent.coerceIn(0.0, 100.0)
        return when {
            examSessions >= 5 && acc >= 92.0 -> StemMasteryTier.MASTER
            examSessions >= 3 && acc >= 82.0 -> StemMasteryTier.EXPERT
            examSessions >= 2 && acc >= 70.0 -> StemMasteryTier.PROFICIENT
            acc >= 50.0 -> StemMasteryTier.APPRENTICE
            else -> StemMasteryTier.NOVICE
        }
    }

    fun progressFor(
        labId: StemLabId,
        allRecords: List<StemExamSessionRecord>
    ): StemLabProgress {
        val items = allRecords.filter { it.labId == labId }
        if (items.isEmpty()) {
            return StemLabProgress(
                labId = labId,
                examSessions = 0,
                totalAttempts = 0,
                totalCorrect = 0,
                bestStreak = 0,
                avgSolveMs = 0L,
                accuracyPercent = 0.0,
                masteryTier = StemMasteryTier.NOVICE
            )
        }
        val totalAttempts = items.sumOf { it.totalQuestions }
        val totalCorrect = items.sumOf { it.correctAnswers }
        val acc = if (totalAttempts > 0) (totalCorrect.toDouble() / totalAttempts * 100.0).coerceIn(0.0, 100.0) else 0.0
        val bestStreak = items.maxOf { it.bestStreak }
        val weightedMs = items.sumOf { it.avgSolveMs * it.totalQuestions.coerceAtLeast(1) }
        val avgMs = if (totalAttempts > 0) (weightedMs.toDouble() / totalAttempts).roundToInt().toLong() else 0L
        return StemLabProgress(
            labId = labId,
            examSessions = items.size,
            totalAttempts = totalAttempts,
            totalCorrect = totalCorrect,
            bestStreak = bestStreak,
            avgSolveMs = avgMs,
            accuracyPercent = acc,
            masteryTier = computeTier(acc, items.size)
        )
    }

    fun summarizeAll(allRecords: List<StemExamSessionRecord>): List<StemLabProgress> =
        StemLabId.entries.map { progressFor(it, allRecords) }
}

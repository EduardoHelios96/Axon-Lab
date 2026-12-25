package com.example.labs.ach

import kotlin.math.abs
import kotlin.random.Random

/**
 * Pure JVM Analysis of Competing Hypotheses (Heuer ACH) engine (zero android.* imports).
 * Emphasizes falsification: ranks hypotheses by LOWEST total inconsistency penalty,
 * never highest confirmation count. Computes confirmation-bias gap & row diagnosticity.
 */
enum class AchRating(
    val symbol: String,
    val penalty: Int,
    val isSupport: Boolean,
    val labelEs: String,
    val labelEn: String
) {
    STRONGLY_CONSISTENT("++", 0, true, "Muy consistente", "Strongly consistent"),
    CONSISTENT("+", 0, true, "Consistente", "Consistent"),
    NEUTRAL("0", 0, false, "Neutral / N/A", "Neutral / N/A"),
    INCONSISTENT("-", 1, false, "Inconsistente", "Inconsistent"),
    STRONGLY_INCONSISTENT("--", 2, false, "Muy inconsistente", "Strongly inconsistent");

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn

    fun next(): AchRating {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

enum class AchDomain(val id: String, val labelEs: String, val labelEn: String) {
    FORENSIC("forensic", "Forense", "Forensic"),
    SCIENTIFIC_REPLICATION("sci_rep", "Replicación Científica", "Scientific Replication"),
    HISTORICAL_ATTRIBUTION("history", "Atribución Histórica", "Historical Attribution"),
    ENGINEERING_ROOT_CAUSE("eng_rca", "Causa Raíz Ing.", "Engineering Root Cause");

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
}

data class AchCase(
    val id: String,
    val domain: AchDomain,
    val titleEs: String,
    val titleEn: String,
    val hypothesesEs: List<String>,
    val hypothesesEn: List<String>,
    val evidenceEs: List<String>,
    val evidenceEn: List<String>,
    /** Matrix dimensions: evidence.size rows x hypotheses.size columns. */
    val matrix: List<List<AchRating>>
) {
    fun title(isSpanish: Boolean): String = if (isSpanish) titleEs else titleEn
    fun hypotheses(isSpanish: Boolean): List<String> = if (isSpanish) hypothesesEs else hypothesesEn
    fun evidence(isSpanish: Boolean): List<String> = if (isSpanish) evidenceEs else evidenceEn

    fun withRating(evidenceIdx: Int, hypothesisIdx: Int, rating: AchRating): AchCase {
        if (evidenceIdx !in matrix.indices) return this
        if (hypothesisIdx !in matrix[evidenceIdx].indices) return this
        val updated = matrix.mapIndexed { r, row ->
            if (r != evidenceIdx) row else row.mapIndexed { c, cell ->
                if (c == hypothesisIdx) rating else cell
            }
        }
        return copy(matrix = updated)
    }
}

data class HypothesisScore(
    val index: Int,
    val labelEs: String,
    val labelEn: String,
    val inconsistencyScore: Int,
    val strongInconsistentCount: Int,
    val inconsistentCount: Int,
    val confirmationCount: Int,
    val strongConfirmationCount: Int
)

data class EvidenceDiagnosticity(
    val index: Int,
    val labelEs: String,
    val labelEn: String,
    val spread: Int,
    val variance: Double,
    val isNonDiagnostic: Boolean
)

data class AchEvaluation(
    val rankedHypotheses: List<HypothesisScore>,
    val survivingHypothesisIndex: Int,
    val topConfirmedHypothesisIndex: Int,
    val confirmationBiasGap: Boolean,
    val evidenceDiagnosticity: List<EvidenceDiagnosticity>,
    val mostDiagnosticEvidenceIndex: Int,
    val nonDiagnosticIndices: List<Int>
)

enum class AchExamPromptType {
    MOST_DIAGNOSTIC_CLUE,
    SURVIVING_HYPOTHESIS
}

data class AchExamProblem(
    val id: String,
    val achCase: AchCase,
    val evaluation: AchEvaluation,
    val promptType: AchExamPromptType,
    val conceptTag: String,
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

object AchEngine {

    fun evaluate(case: AchCase): AchEvaluation {
        val hCount = case.hypothesesEs.size
        val hScores = (0 until hCount).map { hIdx ->
            var penalty = 0
            var strongInc = 0
            var inc = 0
            var confirms = 0
            var strongConfirms = 0
            for (row in case.matrix) {
                val r = row.getOrElse(hIdx) { AchRating.NEUTRAL }
                penalty += r.penalty
                if (r == AchRating.STRONGLY_INCONSISTENT) strongInc += 1
                if (r == AchRating.INCONSISTENT) inc += 1
                if (r.isSupport) confirms += 1
                if (r == AchRating.STRONGLY_CONSISTENT) strongConfirms += 1
            }
            HypothesisScore(
                index = hIdx,
                labelEs = case.hypothesesEs[hIdx],
                labelEn = case.hypothesesEn[hIdx],
                inconsistencyScore = penalty,
                strongInconsistentCount = strongInc,
                inconsistentCount = inc,
                confirmationCount = confirms,
                strongConfirmationCount = strongConfirms
            )
        }

        // Heuer rule: rank strictly by LOWEST total inconsistency score first.
        val ranked = hScores.sortedWith(
            compareBy<HypothesisScore> { it.inconsistencyScore }
                .thenBy { it.strongInconsistentCount }
                .thenBy { it.inconsistentCount }
                .thenBy { it.index }
        )

        val topConfirmed = hScores.maxWithOrNull(
            compareBy<HypothesisScore> { it.confirmationCount }
                .thenBy { it.strongConfirmationCount }
                .thenByDescending { it.inconsistencyScore }
        ) ?: hScores.first()

        val survivor = ranked.first()
        val biasGap = topConfirmed.index != survivor.index

        val eDiag = case.evidenceEs.indices.map { eIdx ->
            val row = case.matrix.getOrElse(eIdx) { emptyList() }
            val penalties = row.map { it.penalty }
            val minP = penalties.minOrNull() ?: 0
            val maxP = penalties.maxOrNull() ?: 0
            val spread = maxP - minP
            val mean = if (penalties.isEmpty()) 0.0 else penalties.average()
            val variance = if (penalties.isEmpty()) 0.0 else penalties.map { (it - mean) * (it - mean) }.average()
            EvidenceDiagnosticity(
                index = eIdx,
                labelEs = case.evidenceEs[eIdx],
                labelEn = case.evidenceEn[eIdx],
                spread = spread,
                variance = variance,
                isNonDiagnostic = spread == 0
            )
        }

        val mostDiag = eDiag.maxWithOrNull(
            compareBy<EvidenceDiagnosticity> { it.spread }
                .thenBy { it.variance }
        )?.index ?: 0

        val nonDiag = eDiag.filter { it.isNonDiagnostic }.map { it.index }

        return AchEvaluation(
            rankedHypotheses = ranked,
            survivingHypothesisIndex = survivor.index,
            topConfirmedHypothesisIndex = topConfirmed.index,
            confirmationBiasGap = biasGap,
            evidenceDiagnosticity = eDiag,
            mostDiagnosticEvidenceIndex = mostDiag,
            nonDiagnosticIndices = nonDiag
        )
    }

    fun generateCase(domain: AchDomain, seed: Long): AchCase {
        val rng = Random(seed)
        val pp = AchRating.STRONGLY_CONSISTENT
        val p = AchRating.CONSISTENT
        val n = AchRating.NEUTRAL
        val m = AchRating.INCONSISTENT
        val mm = AchRating.STRONGLY_INCONSISTENT

        val template = when (domain) {
            AchDomain.FORENSIC -> AchCase(
                id = "ach_for_$seed",
                domain = domain,
                titleEs = "Fuga de Datos Interna",
                titleEn = "Internal Data Exfiltration",
                hypothesesEs = listOf("H1: Cuenta admin comprometida", "H2: Exfiltración por empleado", "H3: Error de backup cloud"),
                hypothesesEn = listOf("H1: Compromised admin key", "H2: Insider exfiltration", "H3: Cloud backup misconfig"),
                evidenceEs = listOf(
                    "E1: Acceso VPN ocurrió en horario laboral",
                    "E2: IP coincide con país del empleado",
                    "E3: Sin token MFA de hardware usado",
                    "E4: Archivo exportado cifrado manualmente",
                    "E5: Uso de Wi-Fi público en cafetería"
                ),
                evidenceEn = listOf(
                    "E1: VPN login occurred during work hours",
                    "E2: IP matches employee's home region",
                    "E3: Hardware MFA token was bypassed",
                    "E4: Exported archive was manually encrypted",
                    "E5: Employee connected to public Wi-Fi"
                ),
                // H2 has 4 confirms (+/++) AND 1 strong contradiction (--) = penalty 2.
                // H1 has 1 confirm, 0 contradictions = penalty 0 (survivor!).
                // E1 and E5 are uniform zero-diagnosticity red herrings (D == 0).
                matrix = listOf(
                    listOf(p, p, p),    // E1: D=0
                    listOf(n, pp, m),   // E2: D=1
                    listOf(p, mm, m),   // E3: D=2 (most diagnostic!)
                    listOf(n, pp, mm),  // E4: D=2
                    listOf(n, n, n)     // E5: D=0
                )
            )
            AchDomain.SCIENTIFIC_REPLICATION -> AchCase(
                id = "ach_sci_$seed",
                domain = domain,
                titleEs = "Falla de Replicación Experimental",
                titleEn = "Failed Lab Replication",
                hypothesesEs = listOf("H1: Deriva térmica del sensor", "H2: Efecto real ausente", "H3: Contaminación de reactivo"),
                hypothesesEn = listOf("H1: Sensor thermal drift", "H2: Null true effect", "H3: Reagent contamination"),
                evidenceEs = listOf(
                    "E1: Laboratorio siguió protocolo PDF",
                    "E2: Calibración en frío recuperó curva",
                    "E3: Lote fresco mostró el mismo fallo",
                    "E4: Muestra ciega tuvo ruido idéntico",
                    "E5: Equipo de turno era experimentado"
                ),
                evidenceEn = listOf(
                    "E1: Lab followed written protocol",
                    "E2: Cold recalibration restored curve",
                    "E3: Fresh reagent lot showed same drop",
                    "E4: Blind control showed matching drift",
                    "E5: Senior technician ran the assay"
                ),
                matrix = listOf(
                    listOf(p, p, p),    // E1: D=0
                    listOf(pp, mm, mm), // E2: D=2
                    listOf(p, p, mm),   // E3: D=2
                    listOf(pp, m, n),   // E4: D=1
                    listOf(n, n, n)     // E5: D=0
                )
            )
            AchDomain.HISTORICAL_ATTRIBUTION -> AchCase(
                id = "ach_his_$seed",
                domain = domain,
                titleEs = "Atribución de Manuscrito",
                titleEn = "Manuscript Attribution",
                hypothesesEs = listOf("H1: Escriba A (Siglo XVI)", "H2: Copia taller posterior", "H3: Falsificación moderna"),
                hypothesesEn = listOf("H1: Scribe A (16th c.)", "H2: Later workshop copy", "H3: Modern forgery"),
                evidenceEs = listOf(
                    "E1: Papel en formato cuarto estándar",
                    "E2: Pigmento contiene titanio moderno",
                    "E3: Tinta ferrogálica oxidada natural",
                    "E4: Modismos regionales del siglo XVII",
                    "E5: Sello de biblioteca presente"
                ),
                evidenceEn = listOf(
                    "E1: Standard quarto sheet dimensions",
                    "E2: Pigment shows trace synthetic binder",
                    "E3: Iron-gall ink natural aging halo",
                    "E4: 17th-century regional orthography",
                    "E5: Catalog archive stamp present"
                ),
                matrix = listOf(
                    listOf(p, p, p),    // E1: D=0
                    listOf(mm, m, pp),  // E2: D=2
                    listOf(pp, p, mm),  // E3: D=2
                    listOf(mm, pp, n),  // E4: D=2
                    listOf(n, n, n)     // E5: D=0
                )
            )
            AchDomain.ENGINEERING_ROOT_CAUSE -> AchCase(
                id = "ach_eng_$seed",
                domain = domain,
                titleEs = "Caída de Latencia en Nodo",
                titleEn = "Node Latency Spike",
                hypothesesEs = listOf("H1: Saturación de CPU", "H2: Fuga de memoria heap", "H3: Pérdida de paquetes DNS"),
                hypothesesEn = listOf("H1: CPU saturation", "H2: Heap memory leak", "H3: DNS packet loss"),
                evidenceEs = listOf(
                    "E1: Alerta saltó en hora pico",
                    "E2: Uso de RAM creció linealmente",
                    "E3: Reintentos DNS estables en 0.1%",
                    "E4: Pausas GC > 800 ms antes del pico",
                    "E5: Deploy previo hace 4 días"
                ),
                evidenceEn = listOf(
                    "E1: Alert fired during peak traffic",
                    "E2: RAM slope rose monotonically",
                    "E3: DNS retry rate stayed at 0.1%",
                    "E4: GC pauses > 800 ms preceded spike",
                    "E5: Last deploy was 4 days earlier"
                ),
                matrix = listOf(
                    listOf(p, p, p),    // E1: D=0
                    listOf(m, pp, mm),  // E2: D=2
                    listOf(p, p, mm),   // E3: D=2
                    listOf(m, pp, m),   // E4: D=1
                    listOf(n, n, n)     // E5: D=0
                )
            )
        }

        // Permute hypotheses deterministically so the survivor isn't stuck in column 0.
        val hOrder = template.hypothesesEs.indices.toMutableList().also { it.shuffle(rng) }
        val newMatrix = template.matrix.map { row -> hOrder.map { row[it] } }
        return template.copy(
            hypothesesEs = hOrder.map { template.hypothesesEs[it] },
            hypothesesEn = hOrder.map { template.hypothesesEn[it] },
            matrix = newMatrix
        )
    }

    fun generateExamSet(
        count: Int = 5,
        seed: Long = System.currentTimeMillis()
    ): List<AchExamProblem> {
        val domains = AchDomain.entries
        val promptTypes = AchExamPromptType.entries
        return List(count.coerceAtLeast(1)) { idx ->
            val domain = domains[idx % domains.size]
            val achCase = generateCase(domain, seed + idx * 41L)
            val eval = evaluate(achCase)
            val pType = promptTypes[idx % promptTypes.size]
            when (pType) {
                AchExamPromptType.SURVIVING_HYPOTHESIS -> {
                    val surv = eval.survivingHypothesisIndex
                    val survScore = eval.rankedHypotheses.first().inconsistencyScore
                    val biasNoteEs = if (eval.confirmationBiasGap) {
                        " Trampa de confirmación: H más apoyada tiene mayor penalización."
                    } else ""
                    val biasNoteEn = if (eval.confirmationBiasGap) {
                        " Confirmation trap: most-supported H carries higher penalty."
                    } else ""
                    AchExamProblem(
                        id = "ach_ex_${idx}_$seed",
                        achCase = achCase,
                        evaluation = eval,
                        promptType = pType,
                        conceptTag = "ach_falsification_ranking",
                        promptEs = "Aplica Heuer ACH: ¿qué hipótesis SOBREVIVE con MENOR puntaje de inconsistencia?",
                        promptEn = "Apply Heuer ACH: which hypothesis SURVIVES with the LOWEST inconsistency penalty?",
                        optionsEs = achCase.hypothesesEs,
                        optionsEn = achCase.hypothesesEn,
                        correctOptionIndex = surv,
                        derivationEs = "Superviviente: ${achCase.hypothesesEs[surv]} (penalización=$survScore).$biasNoteEs",
                        derivationEn = "Survivor: ${achCase.hypothesesEn[surv]} (penalty=$survScore).$biasNoteEn"
                    )
                }
                AchExamPromptType.MOST_DIAGNOSTIC_CLUE -> {
                    val diagIdx = eval.mostDiagnosticEvidenceIndex
                    val dVal = eval.evidenceDiagnosticity[diagIdx].spread
                    AchExamProblem(
                        id = "ach_dx_${idx}_$seed",
                        achCase = achCase,
                        evaluation = eval,
                        promptType = pType,
                        conceptTag = "ach_diagnosticity",
                        promptEs = "¿Cuál evidencia es MÁS diagnóstica (mayor dispersión de penalización D = max−min)?",
                        promptEn = "Which evidence item is MOST diagnostic (largest penalty spread D = max−min)?",
                        optionsEs = achCase.evidenceEs,
                        optionsEn = achCase.evidenceEn,
                        correctOptionIndex = diagIdx,
                        derivationEs = "E${diagIdx + 1} tiene D=$dVal. Pistas uniformes (D=0): ${eval.nonDiagnosticIndices.map { "E${it + 1}" }.ifEmpty { listOf("ninguna") }}.",
                        derivationEn = "E${diagIdx + 1} has D=$dVal. Zero-diagnosticity noise (D=0): ${eval.nonDiagnosticIndices.map { "E${it + 1}" }.ifEmpty { listOf("none") }}."
                    )
                }
            }
        }
    }

    fun formatVariance(v: Double): String {
        val rounded = kotlin.math.round(v * 100.0) / 100.0
        return if (abs(rounded) < 1e-9) "0.0" else rounded.toString()
    }
}

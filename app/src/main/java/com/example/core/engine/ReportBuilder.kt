package com.example.core.engine

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

/**
 * Pure JVM bilingual (ES/EN) Monthly Progress Markdown Report builder (zero android.* imports).
 * Safely handles empty history and strictly respects Chronotype n >= 3 gating.
 * STEM Exam stats are reported in a dedicated isolated section, never mixed into Global AXON EMA%.
 */
object ReportBuilder {

    fun buildMonthlyMarkdownReport(
        isSpanish: Boolean,
        nowMs: Long,
        snapshot: CognitiveProfileSnapshot,
        sessions: List<SessionResult>,
        chronotypeReport: ChronotypeReport,
        stemRecords: List<StemExamSessionRecord>,
        streakDays: Int,
        timeZone: TimeZone = TimeZone.getDefault(),
        calibrationRecords: List<CalibrationRecord> = emptyList(),
        masteryStates: Map<String, MasteryState> = emptyMap()
    ): String {
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { this.timeZone = timeZone }
        val dateStr = dateFmt.format(Date(nowMs))
        val deltaRounded = snapshot.weeklyDeltaPercent.roundToInt()
        val deltaSign = if (deltaRounded >= 0) "+" else ""
        val globalRounded = snapshot.globalScore.roundToInt()

        val sb = StringBuilder()
        if (isSpanish) {
            sb.appendLine("# AXON-LAB — Informe Mensual de Progreso")
            sb.appendLine()
            sb.appendLine("- **Fecha:** $dateStr")
            sb.appendLine("- **Índice Global AXON (EMA):** $globalRounded% ($deltaSign$deltaRounded% vs semana anterior)")
            sb.appendLine("- **Rango:** ${snapshot.rank.title(true)}")
            sb.appendLine("- **Racha activa:** ${if (streakDays == 1) "1 día" else "$streakDays días"}")
            sb.appendLine("- **Sesiones cognitivas registradas:** ${sessions.size}")
            sb.appendLine()
            sb.appendLine("## Rendimiento Cognitivo por Dominio")
            sb.appendLine()
            sb.appendLine("| Dominio | EMA (%) | Métrica clave | Sesiones |")
            sb.appendLine("| :--- | ---: | :--- | ---: |")
        } else {
            sb.appendLine("# AXON-LAB — Monthly Progress Report")
            sb.appendLine()
            sb.appendLine("- **Date:** $dateStr")
            sb.appendLine("- **Global AXON Index (EMA):** $globalRounded% ($deltaSign$deltaRounded% vs prior week)")
            sb.appendLine("- **Rank:** ${snapshot.rank.title(false)}")
            sb.appendLine("- **Active streak:** ${if (streakDays == 1) "1 day" else "$streakDays days"}")
            sb.appendLine("- **Recorded cognitive sessions:** ${sessions.size}")
            sb.appendLine()
            sb.appendLine("## Cognitive Domain Breakdown")
            sb.appendLine()
            sb.appendLine("| Domain | EMA (%) | Key Metric | Sessions |")
            sb.appendLine("| :--- | ---: | :--- | ---: |")
        }

        CognitiveDomain.entries.forEach { domain ->
            val domainSessions = sessions.filter { it.domain == domain }
            val ema = (snapshot.domainScores[domain] ?: 0.0).roundToInt()
            val keyMetric = formatDomainMetric(domain, domainSessions, isSpanish)
            sb.appendLine("| ${domain.title(isSpanish)} (${domain.code}) | $ema% | $keyMetric | ${domainSessions.size} |")
        }

        sb.appendLine()
        if (isSpanish) {
            sb.appendLine("## Cronotipo y Ventana Óptima")
            sb.appendLine()
        } else {
            sb.appendLine("## Chronotype & Optimal Window")
            sb.appendLine()
        }

        when (val best = chronotypeReport.bestWindow) {
            is BestWindowResult.InsufficientData -> {
                if (isSpanish) {
                    sb.appendLine("> Datos insuficientes: se requieren al menos `n >= 3` sesiones en una franja horaria para estimar tu ventana óptima.")
                } else {
                    sb.appendLine("> Insufficient data: at least `n >= 3` sessions in one time window are required before reporting an optimal window.")
                }
            }
            is BestWindowResult.OptimalWindow -> {
                val acc = (best.stats.meanAccuracyPercent ?: 0.0).roundToInt()
                val rt = best.stats.meanReactionMs?.let { "${it}ms" } ?: "—"
                if (isSpanish) {
                    sb.appendLine("- **Mejor franja (descriptivo):** ${best.bucket.label(true)} (${best.bucket.rangeLabel}h) — precisión media **$acc%**, RT medio **$rt** (`n=${best.stats.sampleCount}`).")
                } else {
                    sb.appendLine("- **Top window (descriptive):** ${best.bucket.label(false)} (${best.bucket.rangeLabel}h) — mean accuracy **$acc%**, mean RT **$rt** (`n=${best.stats.sampleCount}`).")
                }
            }
        }

        sb.appendLine()
        if (isSpanish) {
            sb.appendLine("## Laboratorios STEM (Aislado del EMA%)")
            sb.appendLine()
            sb.appendLine("_Solo sesiones en modo Examen. Estas métricas NO alteran el Índice Global AXON._")
            sb.appendLine()
            sb.appendLine("| Laboratorio | Exámenes | Precisión | Racha | Tiempo medio | Nivel |")
            sb.appendLine("| :--- | ---: | ---: | ---: | ---: | :--- |")
        } else {
            sb.appendLine("## STEM Labs Mastery (Isolated from EMA%)")
            sb.appendLine()
            sb.appendLine("_Exam-mode sessions only. These metrics do NOT alter your Global AXON Index._")
            sb.appendLine()
            sb.appendLine("| Lab | Exams | Accuracy | Best Streak | Avg Solve | Tier |")
            sb.appendLine("| :--- | ---: | ---: | ---: | ---: | :--- |")
        }

        StemProgressEngine.summarizeAll(stemRecords).forEach { p ->
            val accText = if (p.examSessions > 0) "${p.accuracyPercent.roundToInt()}%" else "—"
            val timeText = if (p.examSessions > 0) "${p.avgSolveMs}ms" else "—"
            sb.appendLine("| ${p.labId.code} | ${p.examSessions} | $accText | ${p.bestStreak} | $timeText | ${p.masteryTier.label(isSpanish)} |")
        }

        val cal = CalibrationEngine.summarize(calibrationRecords)
        val retiredCount = MasteryScheduler.retiredCount(masteryStates, nowMs)
        sb.appendLine()
        if (isSpanish) {
            sb.appendLine("## Calibración Metacognitiva (Anti-Plateau)")
            sb.appendLine()
            if (cal.brierScore == null || cal.bias == null) {
                sb.appendLine("> Sin registros de confianza todavía. Completa exámenes STEM para medir tu Brier Score.")
            } else {
                val biasSign = if (cal.bias >= 0.0) "+" else ""
                val biasLabel = when {
                    cal.bias > 0.05 -> "sobreconfianza"
                    cal.bias < -0.05 -> "subconfianza"
                    else -> "calibrado"
                }
                sb.appendLine("- **Brier Score:** `${"%.3f".format(Locale.US, cal.brierScore)}` (`0.000` perfecto · `0.250` azar)")
                sb.appendLine("- **Sesgo (Bias):** `$biasSign${"%.3f".format(Locale.US, cal.bias)}` ($biasLabel)")
                sb.appendLine("- **Muestras de confianza:** `${cal.sampleCount}` · **Conceptos retirados (7/21/60d):** `$retiredCount`")
                val top3 = cal.blindSpots.take(3)
                if (top3.isEmpty()) {
                    sb.appendLine("- **Puntos ciegos (≥80% y fallo):** ninguno registrado.")
                } else {
                    sb.appendLine("- **Top 3 puntos ciegos:**")
                    top3.forEach { bs ->
                        sb.appendLine("  - `${bs.moduleId}` · `${bs.conceptTag}` (${bs.count}×, penalización `${"%.2f".format(Locale.US, bs.maxBrierPenalty)}`)")
                    }
                }
            }
        } else {
            sb.appendLine("## Metacognitive Calibration (Anti-Plateau)")
            sb.appendLine()
            if (cal.brierScore == null || cal.bias == null) {
                sb.appendLine("> No confidence samples yet. Complete STEM Exams to track your Brier Score.")
            } else {
                val biasSign = if (cal.bias >= 0.0) "+" else ""
                val biasLabel = when {
                    cal.bias > 0.05 -> "overconfident"
                    cal.bias < -0.05 -> "underconfident"
                    else -> "well-calibrated"
                }
                sb.appendLine("- **Brier Score:** `${"%.3f".format(Locale.US, cal.brierScore)}` (`0.000` perfect · `0.250` chance)")
                sb.appendLine("- **Calibration Bias:** `$biasSign${"%.3f".format(Locale.US, cal.bias)}` ($biasLabel)")
                sb.appendLine("- **Confidence samples:** `${cal.sampleCount}` · **Retired concepts (7/21/60d):** `$retiredCount`")
                val top3 = cal.blindSpots.take(3)
                if (top3.isEmpty()) {
                    sb.appendLine("- **Blind spots (≥80% & miss):** none recorded.")
                } else {
                    sb.appendLine("- **Top 3 blind spots:**")
                    top3.forEach { bs ->
                        sb.appendLine("  - `${bs.moduleId}` · `${bs.conceptTag}` (${bs.count}×, penalty `${"%.2f".format(Locale.US, bs.maxBrierPenalty)}`)")
                    }
                }
            }
        }

        val selfExp = SelfExpEngine.analyze(sessions, calibrationRecords)
        sb.appendLine()
        if (isSpanish) {
            sb.appendLine("## Auto-Laboratorio N=1 (Observacional)")
            sb.appendLine()
            sb.appendLine("_${selfExp.disclaimerEs} Umbral Bonferroni: α_adj = `${"%.4f".format(Locale.US, selfExp.bonferroniAlpha)}` (k=${selfExp.covariatesEvaluated})._")
            sb.appendLine()
        } else {
            sb.appendLine("## N=1 Self-Lab (Observational)")
            sb.appendLine()
            sb.appendLine("_${selfExp.disclaimerEn} Bonferroni threshold: α_adj = `${"%.4f".format(Locale.US, selfExp.bonferroniAlpha)}` (k=${selfExp.covariatesEvaluated})._")
            sb.appendLine()
        }
        if (!selfExp.hasAnyValue) {
            sb.appendLine(
                if (isSpanish) {
                    "> Muestras de contexto pendientes: registra check-ins pre-sesión (`n≥10` para Pearson r, `n≥5` por grupo para Cohen's d)."
                } else {
                    "> Not enough context samples yet: log pre-session check-ins (`n≥10` for Pearson r, `n≥5` per group for Cohen's d)."
                }
            )
        } else {
            selfExp.items.forEach { item ->
                when (val res = item.result) {
                    is EffectResult.Value -> {
                        val symbol = if (item.kind == EffectKind.PEARSON_R) "r" else "d"
                        val sign = if (res.estimate >= 0.0) "+" else ""
                        val nText = if (item.kind == EffectKind.PEARSON_R) "n=${res.nGroup1}" else "n₁=${res.nGroup1}, n₀=${res.nGroup0}"
                        sb.appendLine("- **${item.label(isSpanish)}:** `$symbol = $sign${"%.2f".format(Locale.US, res.estimate)}` ($nText)")
                    }
                    is EffectResult.InsufficientData -> Unit
                }
            }
        }

        sb.appendLine()
        if (isSpanish) {
            sb.appendLine("_Nota científica: transferencia cercana demostrada; transferencia lejana no garantizada. Generado 100% offline._")
        } else {
            sb.appendLine("_Scientific note: near transfer supported; far transfer is not guaranteed. Generated 100% offline._")
        }
        return sb.toString()
    }

    private fun formatDomainMetric(
        domain: CognitiveDomain,
        domainSessions: List<SessionResult>,
        isSpanish: Boolean
    ): String {
        if (domainSessions.isEmpty()) return "—"
        return when (domain) {
            CognitiveDomain.WORKING_MEMORY -> {
                val maxN = domainSessions.maxOf { maxOf(it.startLevel, it.endLevel) }
                "N=$maxN"
            }
            CognitiveDomain.INHIBITORY_CONTROL -> {
                val intf = domainSessions.mapNotNull { it.interferenceMs }
                if (intf.isNotEmpty()) {
                    "Δ ${intf.average().roundToInt()}ms"
                } else {
                    domainSessions.mapNotNull { it.meanReactionMs }.takeIf { it.isNotEmpty() }
                        ?.let { "${it.average().roundToInt()}ms" } ?: "—"
                }
            }
            CognitiveDomain.PROCESSING_SPEED -> {
                val minRt = domainSessions.mapNotNull { it.meanReactionMs }.minOrNull()
                if (minRt != null) "${minRt}ms" else "L${domainSessions.maxOf { it.endLevel }}"
            }
            CognitiveDomain.NUMERICAL_AGILITY -> {
                val avgRt = domainSessions.mapNotNull { it.meanReactionMs }.takeIf { it.isNotEmpty() }
                    ?.average()?.roundToInt()
                if (avgRt != null) "L${domainSessions.maxOf { it.endLevel }} · ${avgRt}ms" else "L${domainSessions.maxOf { it.endLevel }}"
            }
            CognitiveDomain.COGNITIVE_FLEXIBILITY -> {
                val intf = domainSessions.mapNotNull { it.interferenceMs }
                if (intf.isNotEmpty()) {
                    val label = if (isSpanish) "coste" else "cost"
                    "$label ${intf.average().roundToInt()}ms"
                } else {
                    "L${domainSessions.maxOf { it.endLevel }}"
                }
            }
            CognitiveDomain.VISUOSPATIAL_MEMORY -> {
                val maxSpan = domainSessions.maxOf { maxOf(it.startLevel, it.endLevel) }
                "span=$maxSpan"
            }
        }
    }
}

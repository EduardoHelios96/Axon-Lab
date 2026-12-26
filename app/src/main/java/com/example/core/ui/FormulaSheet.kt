package com.example.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.engine.CalibrationRecord
import com.example.core.engine.FormulaDrillEngine
import com.example.core.engine.StemLabId
import com.example.core.engine.StemMode
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.util.Locale
import kotlin.math.roundToInt

val LocalFormulaDrillRecorder = staticCompositionLocalOf<((CalibrationRecord) -> Unit)?> { null }

/**
 * Reusable top bar for all 5 STEM labs: Sandbox / Exam toggle, optional timer badge,
 * and compact >=48dp Formula Notebook button.
 */
@Composable
fun StemLabModeBar(
    labId: StemLabId,
    mode: StemMode,
    accent: Color,
    isSpanish: Boolean,
    examRemainingSec: Int?,
    examProgressText: String?,
    onModeChange: (StemMode) -> Unit,
    onOpenFormulaSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(
                selected = mode == StemMode.SANDBOX,
                onClick = { onModeChange(StemMode.SANDBOX) },
                label = { Text(if (isSpanish) "Práctica" else "Sandbox") },
                modifier = Modifier.heightIn(min = 48.dp).testTag("${labId.code.lowercase()}_mode_sandbox"),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = accent.copy(alpha = 0.22f),
                    selectedLabelColor = accent
                )
            )
            FilterChip(
                selected = mode == StemMode.EXAM,
                onClick = { onModeChange(StemMode.EXAM) },
                label = { Text(if (isSpanish) "Examen (5)" else "Exam (5)") },
                modifier = Modifier.heightIn(min = 48.dp).testTag("${labId.code.lowercase()}_mode_exam"),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.24f),
                    selectedLabelColor = MaterialTheme.colorScheme.tertiary
                )
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (mode == StemMode.EXAM && examRemainingSec != null) {
                val warn = examRemainingSec <= 10
                val tint = if (warn) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = tint.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, tint.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Timer,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = buildString {
                                if (!examProgressText.isNullOrBlank()) {
                                    append(examProgressText)
                                    append(" · ")
                                }
                                append("${examRemainingSec}s")
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = tint,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            IconButton(
                onClick = onOpenFormulaSheet,
                modifier = Modifier.testTag("${labId.code.lowercase()}_formula_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Functions,
                    contentDescription = if (isSpanish) "Fórmulas" else "Formulas",
                    tint = accent
                )
            }
        }
    }
}

/**
 * Compact end-of-exam summary card showing score %, average solve time, and missed derivation hints.
 */
@Composable
fun StemExamSummaryCard(
    labCode: String,
    correctCount: Int,
    totalCount: Int,
    avgSolveMs: Long,
    missedHints: List<String>,
    accent: Color,
    isSpanish: Boolean,
    onRetryExam: () -> Unit,
    onBackToSandbox: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pct = if (totalCount > 0) (correctCount.toDouble() / totalCount * 100.0).roundToInt() else 0
    val scoreColor = when {
        pct >= 80 -> MaterialTheme.colorScheme.secondary
        pct >= 60 -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.error
    }

    LabSurfaceCard(
        modifier = modifier.fillMaxWidth().testTag("stem_exam_summary_card"),
        borderColor = scoreColor.copy(alpha = 0.55f)
    ) {
        Text(
            text = if (isSpanish) "RESUMEN DE EXAMEN · $labCode" else "EXAM SUMMARY · $labCode",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
            color = scoreColor,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricPill(
                label = if (isSpanish) "PUNTAJE" else "SCORE",
                value = "$pct% ($correctCount/$totalCount)",
                accent = scoreColor,
                modifier = Modifier.weight(1f)
            )
            MetricPill(
                label = if (isSpanish) "TIEMPO MEDIO" else "AVG SOLVE",
                value = "${avgSolveMs}ms",
                accent = accent,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = if (isSpanish) {
                "Registrado en maestría STEM (100% aislado del Índice Global AXON EMA%)."
            } else {
                "Recorded to isolated STEM mastery (excluded from Global AXON EMA%)."
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (missedHints.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = if (isSpanish) "Derivaciones a repasar:" else "Derivations to review:",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error
            )
            Spacer(modifier = Modifier.height(4.dp))
            missedHints.forEach { hint ->
                Text(
                    text = "• $hint",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(vertical = 2.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = onBackToSandbox,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) {
                Text(if (isSpanish) "Práctica" else "Sandbox")
            }
            Button(
                onClick = onRetryExam,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) {
                Text(if (isSpanish) "Reintentar" else "Retry Exam")
            }
        }
    }
}

/**
 * Dark Neuro-Lab ModalBottomSheet holding exact university-grade formulas & laws per STEM lab.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StemFormulaSheet(
    labId: StemLabId,
    isSpanish: Boolean,
    onDismiss: () -> Unit,
    onCalibrationRecorded: ((CalibrationRecord) -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val localRecorder = LocalFormulaDrillRecorder.current
    val recorder = onCalibrationRecorded ?: localRecorder
    val cyan = MaterialTheme.colorScheme.primary
    val emerald = MaterialTheme.colorScheme.secondary
    val amber = MaterialTheme.colorScheme.tertiary
    val drills = remember(labId) { FormulaDrillEngine.forLab(labId) }
    var showDrillMode by remember(labId) { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "${labId.code} · ${if (isSpanish) "Cuaderno de Fórmulas" else "Formula Notebook"}",
                style = MaterialTheme.typography.titleLarge,
                color = cyan,
                fontWeight = FontWeight.Bold
            )

            if (drills.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !showDrillMode,
                        onClick = { showDrillMode = false },
                        label = { Text(if (isSpanish) "Referencia" else "Reference") },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("formula_tab_reference"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = cyan.copy(alpha = 0.22f),
                            selectedLabelColor = cyan
                        )
                    )
                    FilterChip(
                        selected = showDrillMode,
                        onClick = { showDrillMode = true },
                        label = { Text(if (isSpanish) "Drill (${drills.size})" else "Drill (${drills.size})") },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("formula_tab_drill"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = amber.copy(alpha = 0.22f),
                            selectedLabelColor = amber
                        )
                    )
                }
            }

            if (showDrillMode && drills.isNotEmpty()) {
                FormulaDrillPanel(
                    labId = labId,
                    drills = drills,
                    isSpanish = isSpanish,
                    accent = cyan,
                    onRecord = { recorder?.invoke(it) }
                )
                Spacer(modifier = Modifier.height(16.dp))
                return@Column
            }

            when (labId) {
                StemLabId.BOOLE -> {
                    FormulaBlock(
                        title = if (isSpanish) "Tablas de Verdad (A, B)" else "Truth Tables (A, B)",
                        body = """
                            A B | AND  OR  XOR  NAND NOR
                            0 0 |  0   0    0    1    1
                            0 1 |  0   1    1    1    0
                            1 0 |  0   1    1    1    0
                            1 1 |  1   1    0    0    0
                            NOT(A): 0 → 1,  1 → 0
                        """.trimIndent(),
                        accent = emerald
                    )
                    FormulaBlock(
                        title = if (isSpanish) "Leyes de De Morgan" else "De Morgan's Laws",
                        body = "¬(A · B) = ¬A + ¬B\n¬(A + B) = ¬A · ¬B",
                        accent = amber
                    )
                }
                StemLabId.OPTIK -> {
                    FormulaBlock(
                        title = if (isSpanish) "Ley de Reflexión" else "Law of Reflection",
                        body = "θᵢ = θᵣ   (respecto a la normal n̂)",
                        accent = amber
                    )
                    FormulaBlock(
                        title = if (isSpanish) "Ley de Snell" else "Snell's Law",
                        body = "n₁ · sin(θ₁) = n₂ · sin(θ₂)\nAir 1.0003 | Water 1.333 | Glass 1.52 | Diamond 2.417",
                        accent = cyan
                    )
                    FormulaBlock(
                        title = if (isSpanish) "Ángulo Crítico (TIR)" else "Critical Angle (TIR)",
                        body = "θc = arcsin(n₂ / n₁),  válido solo si n₁ > n₂\nsin(θₜ) > 1 ⇒ Reflexión Total Interna",
                        accent = emerald
                    )
                }
                StemLabId.MATRIX -> {
                    FormulaBlock(
                        title = if (isSpanish) "Determinante y Traza" else "Determinant & Trace",
                        body = "A = [ a  b ; c  d ]\ndet(A) = ad − bc   (área = |det(A)|)\ntr(A)  = a + d",
                        accent = cyan
                    )
                    FormulaBlock(
                        title = if (isSpanish) "Matriz Inversa (det ≠ 0)" else "Inverse Matrix (det ≠ 0)",
                        body = "A⁻¹ = (1 / det(A)) · [ d  −b ; −c  a ]\nSi |det(A)| ≤ 1e-6 ⇒ singular (no invertible)",
                        accent = emerald
                    )
                    FormulaBlock(
                        title = if (isSpanish) "Ecuación Característica" else "Characteristic Polynomial",
                        body = "λ² − tr(A)·λ + det(A) = 0\nΔ = tr(A)² − 4·det(A) ≥ 0 ⇒ λ₁, λ₂ ∈ ℝ",
                        accent = amber
                    )
                }
                StemLabId.STOICH -> {
                    FormulaBlock(
                        title = if (isSpanish) "Conservación Atómica" else "Atom Conservation",
                        body = if (isSpanish) {
                            "Para cada elemento E:\nΣ(reactivos: cᵢ · nᵢ,E) = Σ(productos: cⱼ · nⱼ,E)"
                        } else {
                            "For every element E:\nΣ(reactants: cᵢ · nᵢ,E) = Σ(products: cⱼ · nⱼ,E)"
                        },
                        accent = emerald
                    )
                    FormulaBlock(
                        title = if (isSpanish) "Minimalidad por MCD" else "GCD Minimality",
                        body = if (isSpanish) {
                            "gcd(c₁, c₂, …, cₖ) = 1\nRechaza múltiplos escalados como 4, 2, 4 para agua."
                        } else {
                            "gcd(c₁, c₂, …, cₖ) = 1\nRejects scaled multiples such as 4, 2, 4 for water."
                        },
                        accent = amber
                    )
                }
                StemLabId.TRUSS -> {
                    FormulaBlock(
                        title = if (isSpanish) "Determinación Estática" else "Static Determinacy",
                        body = "m + r = 2j\nm: barras,  r: reacciones,  j: nodos",
                        accent = cyan
                    )
                    FormulaBlock(
                        title = if (isSpanish) "Equilibrio Global" else "Global Equilibrium",
                        body = "ΣFₓ = 0,   ΣFᵧ = 0,   ΣM = 0\nResiduo objetivo ≤ 1e-4 kN",
                        accent = emerald
                    )
                    FormulaBlock(
                        title = if (isSpanish) "Método de Nodos (Signos)" else "Method of Joints (Sign)",
                        body = if (isSpanish) {
                            "(+) Tracción (T) — tira del nodo\n(−) Compresión (C) — empuja el nodo\n(0) Fuerza Cero si |F| ≤ 1e-5 kN"
                        } else {
                            "(+) Tension (T) — pulls away from joint\n(−) Compression (C) — pushes into joint\n(0) Zero-Force if |F| ≤ 1e-5 kN"
                        },
                        accent = amber
                    )
                }
                StemLabId.BAYES -> {
                    FormulaBlock(
                        title = if (isSpanish) "Teorema de Bayes" else "Bayes' Theorem",
                        body = "P(H|E) = P(E|H)·P(H) / [P(E|H)·P(H) + P(E|¬H)·P(¬H)]\nTP / (TP + FP)",
                        accent = cyan
                    )
                    FormulaBlock(
                        title = if (isSpanish) "Odds y Razones de Verosimilitud" else "Odds Form & Likelihood Ratios",
                        body = "O_post = O_prior · LR\nLR+ = Sens / (1 − Spec)\nLR− = (1 − Sens) / Spec",
                        accent = emerald
                    )
                    FormulaBlock(
                        title = if (isSpanish) "Aviso Educativo" else "Educational Disclaimer",
                        body = if (isSpanish) {
                            "Solo modelado probabilístico. NO apto para diagnóstico ni consejo médico."
                        } else {
                            "Probabilistic modeling only. NOT for diagnosis or clinical advice."
                        },
                        accent = amber
                    )
                }
                StemLabId.GAME_THEORY -> {
                    FormulaBlock(
                        title = if (isSpanish) "Equilibrio de Nash Mixto (2×2)" else "Mixed Strategy NE (2×2)",
                        body = "p* = (b₂₂ − b₂₁) / [(b₁₁ − b₁₂) − (b₂₁ − b₂₂)]  (usa B)\nq* = (a₂₂ − a₁₂) / [(a₁₁ − a₂₁) − (a₁₂ − a₂₂)]  (usa A)\nVálido solo si denom ≠ 0 y (p*,q*) ∈ (0,1)",
                        accent = cyan
                    )
                    FormulaBlock(
                        title = if (isSpanish) "Dominancia Estricta e IESDS" else "Strict Dominance & IESDS",
                        body = if (isSpanish) {
                            "R1 domina R2 ⇔ a₁₁>a₂₁ y a₁₂>a₂₂\nPSNE: mejor respuesta mutua\nPareto: ninguna celda mejora a ambos sin empeorar a uno"
                        } else {
                            "R1 dominates R2 ⇔ a₁₁>a₂₁ & a₁₂>a₂₂\nPSNE: mutual best response\nPareto: no cell improves one without hurting the other"
                        },
                        accent = emerald
                    )
                }
                StemLabId.PHYSIO -> {
                    FormulaBlock(
                        title = if (isSpanish) "Ácido-Base (Henderson-Hasselbalch & Winter)" else "Acid-Base (Henderson-Hasselbalch & Winter)",
                        body = "pH = 6.1 + log₁₀([HCO₃⁻] / (0.03·PaCO₂))\nAG = [Na⁺] − ([Cl⁻] + [HCO₃⁻])\nWinter: PaCO₂ = 1.5[HCO₃⁻] + 8 ± 2 mmHg",
                        accent = emerald
                    )
                    FormulaBlock(
                        title = if (isSpanish) "Nernst (37°C) & Hemodinámica" else "Nernst (37°C) & Hemodynamics",
                        body = "E_ion = (61.5 / z)·log₁₀([out] / [in]) mV\nMAP = DBP + ⅓(SBP − DBP)\nCO = HR·SV,   TPR = (MAP − CVP) / CO",
                        accent = cyan
                    )
                    FormulaBlock(
                        title = if (isSpanish) "Renal, Osmolaridad y PK" else "Renal, Osmolarity & PK",
                        body = "Osm = 2[Na⁺] + Glu/18 + BUN/2.8\nCₓ = (Uₓ · V) / Pₓ\nt½ = 0.693·Vd / CL,   C(t) = C₀·e^(−kt)",
                        accent = amber
                    )
                    FormulaBlock(
                        title = if (isSpanish) "Aviso No Diagnóstico" else "Non-Diagnostic Disclaimer",
                        body = if (isSpanish) {
                            "Simulador biofísico educativo. NO realiza diagnóstico, prescripción ni consejo clínico."
                        } else {
                            "Educational biophysics simulator only. NO diagnosis, prescribing, or clinical advice."
                        },
                        accent = emerald
                    )
                }
                StemLabId.ACH -> {
                    FormulaBlock(
                        title = if (isSpanish) "Regla de Falsación (Heuer ACH)" else "Falsification Rule (Heuer ACH)",
                        body = "++ = 0  |  + = 0  |  0 = 0  |  − = 1 pt  |  −− = 2 pts\n" +
                            if (isSpanish) "Gana la hipótesis con MENOR penalización total." else "Survivor = hypothesis with LOWEST total penalty.",
                        accent = cyan
                    )
                    FormulaBlock(
                        title = if (isSpanish) "Diagnosticidad por Evidencia" else "Evidence Diagnosticity",
                        body = "D(Eᵢ) = maxⱼ sᵢⱼ − minⱼ sᵢⱼ\n" +
                            if (isSpanish) "Si D = 0 ⇒ ruido no diagnóstico (eliminar)." else "If D = 0 ⇒ non-diagnostic noise (discard).",
                        accent = amber
                    )
                }
                StemLabId.DIALECTICA -> {
                    FormulaBlock(
                        title = if (isSpanish) "Reglas Proposicionales Clave" else "Core Propositional Rules",
                        body = "MP: P→Q, P ⊢ Q   (Válido)\nMT: P→Q, ¬Q ⊢ ¬P (Válido)\nAC: P→Q, Q ⊬ P   (Contraej. P=F, Q=T)\nDA: P→Q, ¬P ⊬ ¬Q (Contraej. P=F, Q=T)",
                        accent = emerald
                    )
                    FormulaBlock(
                        title = if (isSpanish) "Firmas de Falacias Estructurales" else "Structural Fallacy Signatures",
                        body = "Motte-and-Bailey · Goodhart's Law · Reverse Causation\nSurvivorship Bias · Base-Rate Neglect · Simpson's Error\nFalse Dilemma · Equivocation · Post Hoc · Petitio Principii",
                        accent = amber
                    )
                }
                StemLabId.FERMI -> {
                    FormulaBlock(
                        title = if (isSpanish) "Error Logarítmico" else "Logarithmic Error",
                        body = "e_log = |log₁₀(x̂ / x_ref)|\n≤0.3 (~2×)  |  ≤0.7 (~5×)  |  ≤1.0 (1 OOM)",
                        accent = cyan
                    )
                    FormulaBlock(
                        title = if (isSpanish) "Winkler Interval Score (log₁₀)" else "Winkler Interval Score (log₁₀)",
                        body = "α = 1 − p   (CI 80% → α=0.2, CI 90% → α=0.1)\nS_α = (u−l) + (2/α)(l−x)·1_{x<l} + (2/α)(x−u)·1_{x>u}\nBrier hit: o = 1_{x_ref ∈ [low, high]}",
                        accent = amber
                    )
                    FormulaBlock(
                        title = if (isSpanish) "Vectores SI Base" else "SI Base Vectors",
                        body = "[M, L, T, I, Θ]\nF = M·L·T⁻²  |  E = M·L²·T⁻²  |  P = M·L²·T⁻³",
                        accent = emerald
                    )
                }
                StemLabId.SHANNON -> {
                    FormulaBlock(
                        title = if (isSpanish) "Entropía, KL y BSC" else "Entropy, KL & BSC",
                        body = "H(X) = −Σ pᵢ·log₂(pᵢ)   (0·log₂0 = 0)\nH(P,Q) = −Σ pᵢ·log₂(qᵢ)  |  D_KL(P‖Q) = Σ pᵢ·log₂(pᵢ/qᵢ)\nC_BSC = 1 − H_b(p)   |   Kraft: Σ 2⁻ˡᵢ ≤ 1",
                        accent = cyan
                    )
                    FormulaBlock(
                        title = if (isSpanish) "Máscaras de Paridad Hamming (7,4)" else "Hamming (7,4) Parity Masks",
                        body = "Layout [p1, p2, d1, p4, d2, d3, d4]\np1: {1,3,5,7}  |  p2: {2,3,6,7}  |  p4: {4,5,6,7}\npos = s1 + 2·s2 + 4·s4   (0 = limpia / clean)",
                        accent = amber
                    )
                }
                StemLabId.GRAPH -> {
                    FormulaBlock(
                        title = if (isSpanish) "Dijkstra y Orden Topológico (Kahn)" else "Dijkstra & Topological Sort (Kahn)",
                        body = "Dijkstra: requiere pesos w(u,v) ≥ 0 (si w<0 usar Bellman-Ford).\nKahn DAG: cola de in-degree = 0; ciclo si |orden| < |V|.",
                        accent = cyan
                    )
                    FormulaBlock(
                        title = if (isSpanish) "Teorema Flujo Máx = Corte Mín" else "Max-Flow Min-Cut Theorem",
                        body = "Edmonds-Karp (BFS residual c_f = c − f > 0)\nS = nodos alcanzables desde s en grafo residual final.\nflow_max = Σ_{u∈S, v∈T} c(u,v)",
                        accent = emerald
                    )
                }
                StemLabId.DYN_SYS -> {
                    FormulaBlock(
                        title = if (isSpanish) "Clasificación Lineal 2D (τ, Δ, D)" else "2D Linear Classification (τ, Δ, D)",
                        body = "τ = a + d,  Δ = ad − bc,  D = τ² − 4Δ\nΔ < 0 ⇒ SADDLE  |  Δ > 0, τ = 0 ⇒ CENTER\nΔ > 0, τ < 0: D>0 Node, D=0 Improper, D<0 Spiral",
                        accent = cyan
                    )
                    FormulaBlock(
                        title = if (isSpanish) "RK4 vs. Euler & Mapa Logístico" else "RK4 vs. Euler & Logistic Map",
                        body = "Harmonic Euler: Hₙ = (1 + h²)ⁿ · H₀\nLogistic: xₙ₊₁ = r·xₙ(1−xₙ),  x₁* = 1 − 1/r (1<r<3)\nLyapunov: λ = (1/N) Σ ln|r(1−2xₙ)|  (>0 caos)",
                        accent = amber
                    )
                }
                StemLabId.SIGNALS -> {
                    FormulaBlock(
                        title = if (isSpanish) "Nyquist-Shannon y Aliasing Exacto" else "Nyquist-Shannon & Exact Aliasing",
                        body = "Condición estricta: fₛ > 2·f_max (fₛ=2f anula sin)\nf_alias = |f − fₛ·round(f / fₛ)| ∈ [0, fₛ/2]",
                        accent = amber
                    )
                    FormulaBlock(
                        title = if (isSpanish) "DFT, Parseval y Ventana Hann" else "DFT, Parseval & Hann Window",
                        body = "Δf = fₛ / N  |  X[k] = Σ x[n]·e^(−i2πkn/N)\nParseval: Σ|x[n]|² = (1/N)·Σ|X[k]|²\nHann: w[n] = 0.5·(1 − cos(2πn/(N−1)))",
                        accent = cyan
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun FormulaBlock(
    title: String,
    body: String,
    accent: Color
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = accent,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.onBackground
            )
        }
    }
}

@Composable
private fun FormulaDrillPanel(
    labId: StemLabId,
    drills: List<com.example.core.engine.FormulaDrill>,
    isSpanish: Boolean,
    accent: Color,
    onRecord: (CalibrationRecord) -> Unit
) {
    val emerald = MaterialTheme.colorScheme.secondary
    val amber = MaterialTheme.colorScheme.tertiary
    val coral = MaterialTheme.colorScheme.error

    var drillIndex by remember(labId) { mutableIntStateOf(0) }
    var seed by remember(labId) { mutableLongStateOf(System.currentTimeMillis()) }
    var selectedOptionIndex by remember(labId, drillIndex, seed) { mutableStateOf<Int?>(null) }
    var committedConfidence by remember(labId, drillIndex, seed) { mutableStateOf<Double?>(null) }

    val drill = drills[drillIndex.coerceIn(0, drills.lastIndex)]
    val shuffled = remember(drill.id, seed, isSpanish) {
        FormulaDrillEngine.shuffledOptions(drill, seed, isSpanish)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = amber.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, amber.copy(alpha = 0.45f))
            ) {
                Text(
                    text = drill.kind.label(isSpanish),
                    style = MaterialTheme.typography.labelSmall,
                    color = amber,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            Text(
                text = "${drillIndex + 1} / ${drills.size}",
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = drill.prompt(isSpanish),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(14.dp)
            )
        }

        val locked = committedConfidence != null
        shuffled.options.forEachIndexed { idx, optionText ->
            val isSelected = selectedOptionIndex == idx
            val isCorrect = idx == shuffled.correctIndex
            val borderColor = when {
                locked && isCorrect -> emerald
                locked && isSelected && !isCorrect -> coral
                isSelected -> accent
                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
            }
            val bgColor = when {
                locked && isCorrect -> emerald.copy(alpha = 0.16f)
                locked && isSelected && !isCorrect -> coral.copy(alpha = 0.16f)
                isSelected -> accent.copy(alpha = 0.16f)
                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
            }
            Surface(
                onClick = {
                    if (!locked) selectedOptionIndex = idx
                },
                enabled = !locked,
                shape = RoundedCornerShape(12.dp),
                color = bgColor,
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("formula_drill_option_$idx")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = ('A' + idx).toString(),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = borderColor
                    )
                    Text(
                        text = optionText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
        }

        if (selectedOptionIndex != null && !locked) {
            ConfidenceSlider(
                accent = accent,
                isSpanish = isSpanish,
                promptLabel = if (isSpanish) "Confianza antes de revelar:" else "Confidence before reveal:",
                onConfirm = { confidence ->
                    committedConfidence = confidence
                    val ok = selectedOptionIndex == shuffled.correctIndex
                    val nowMs = System.currentTimeMillis()
                    onRecord(
                        CalibrationRecord(
                            id = "fdrill_${labId.name.lowercase()}_${drill.id}_$nowMs",
                            moduleId = labId.registryId,
                            conceptTag = drill.conceptTag,
                            confidence = confidence,
                            correct = ok,
                            timestampMs = nowMs
                        )
                    )
                },
                onCancel = { selectedOptionIndex = null },
                tagPrefix = "formula_drill_conf"
            )
        }

        val conf = committedConfidence
        if (conf != null && selectedOptionIndex != null) {
            val ok = selectedOptionIndex == shuffled.correctIndex
            val outcomeVal = if (ok) 1.0 else 0.0
            val brierPenalty = (conf - outcomeVal) * (conf - outcomeVal)
            val tint = if (ok) emerald else coral

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = tint.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth().testTag("formula_drill_feedback")
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = buildString {
                            append(if (ok) {
                                if (isSpanish) "Correcto" else "Correct"
                            } else {
                                if (isSpanish) "Incorrecto" else "Missed"
                            })
                            append(" · Brier ${String.format(Locale.US, "%.2f", brierPenalty)}")
                        },
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = tint,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = drill.derivation(isSpanish),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = if (isSpanish) {
                            "Registrado en calibración (${drill.conceptTag}). 100% aislado del EMA%."
                        } else {
                            "Logged to calibration (${drill.conceptTag}). 100% isolated from EMA%."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        seed = System.currentTimeMillis()
                        selectedOptionIndex = null
                        committedConfidence = null
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Text(if (isSpanish) "Reintentar" else "Retry")
                }
                Button(
                    onClick = {
                        drillIndex = (drillIndex + 1) % drills.size
                        seed = System.currentTimeMillis() + drillIndex * 31L
                        selectedOptionIndex = null
                        committedConfidence = null
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("formula_drill_next_button")
                ) {
                    Text(if (isSpanish) "Siguiente" else "Next")
                }
            }
        }
    }
}


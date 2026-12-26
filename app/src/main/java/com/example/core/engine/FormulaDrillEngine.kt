package com.example.core.engine

import kotlin.random.Random

/**
 * Pure Kotlin JVM Active-Recall Formula Drill bank (0 android.*, 0 org.json.*).
 * 26 exact bilingual (ES/EN) retrieval drills across all 13 isolated STEM labs:
 * 1 Cloze-term drill + 1 Boundary/Failure-condition drill per lab.
 * Strictly isolated from Global AXON cognitive EMA%.
 */
enum class FormulaDrillKind(val labelEs: String, val labelEn: String) {
    CLOZE("Completar término", "Cloze term"),
    BOUNDARY("Condición límite", "Boundary condition");

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
}

data class FormulaDrill(
    val id: String,
    val labId: StemLabId,
    val kind: FormulaDrillKind,
    val promptEs: String,
    val promptEn: String,
    val correctEs: String,
    val correctEn: String,
    val distractorsEs: List<String>,
    val distractorsEn: List<String>,
    val derivationEs: String,
    val derivationEn: String
) {
    val conceptTag: String get() = "formula_${labId.name.lowercase()}_$id"
    fun prompt(isSpanish: Boolean): String = if (isSpanish) promptEs else promptEn
    fun correct(isSpanish: Boolean): String = if (isSpanish) correctEs else correctEn
    fun distractors(isSpanish: Boolean): List<String> = if (isSpanish) distractorsEs else distractorsEn
    fun derivation(isSpanish: Boolean): String = if (isSpanish) derivationEs else derivationEn
}

data class ShuffledDrillOptions(
    val options: List<String>,
    val correctIndex: Int
)

object FormulaDrillEngine {

    val allDrills: List<FormulaDrill> = listOf(
        // 1. BOOLE
        FormulaDrill(
            "demorgan", StemLabId.BOOLE, FormulaDrillKind.CLOZE,
            "Ley de De Morgan: ¬(A · B) = ?", "De Morgan's Law: ¬(A · B) = ?",
            "¬A + ¬B", "¬A + ¬B",
            listOf("¬A · ¬B", "A + ¬B", "¬(A + B)"),
            listOf("¬A · ¬B", "A + ¬B", "¬(A + B)"),
            "La negación de una conjunción es la disyunción de las negaciones.",
            "Negating a conjunction flips AND to OR across negated operands."
        ),
        FormulaDrill(
            "nand_xor", StemLabId.BOOLE, FormulaDrillKind.BOUNDARY,
            "¿Cuál es el mínimo de compuertas NAND de 2 entradas para construir XOR(A,B)?",
            "Minimum 2-input NAND gates needed to synthesize XOR(A,B)?",
            "4 compuertas NAND", "4 NAND gates",
            listOf("3 compuertas NAND", "5 compuertas NAND", "2 compuertas NAND"),
            listOf("3 NAND gates", "5 NAND gates", "2 NAND gates"),
            "t=NAND(A,B), x=NAND(A,t), y=NAND(B,t), XOR=NAND(x,y).",
            "t=NAND(A,B), x=NAND(A,t), y=NAND(B,t), XOR=NAND(x,y)."
        ),
        // 2. OPTIK
        FormulaDrill(
            "snell", StemLabId.OPTIK, FormulaDrillKind.CLOZE,
            "Ley de Snell: n₁ · sin(θ₁) = ?", "Snell's Law: n₁ · sin(θ₁) = ?",
            "n₂ · sin(θ₂)", "n₂ · sin(θ₂)",
            listOf("n₂ · cos(θ₂)", "n₁ · sin(θ₂)", "sin(θ₂) / n₂"),
            listOf("n₂ · cos(θ₂)", "n₁ · sin(θ₂)", "sin(θ₂) / n₂"),
            "Conserva la componente tangencial del vector de onda en la interfaz.",
            "Preserves the tangential wavevector component across the interface."
        ),
        FormulaDrill(
            "tir_cond", StemLabId.OPTIK, FormulaDrillKind.BOUNDARY,
            "¿Cuándo existe ángulo crítico θc para Reflexión Total Interna (TIR)?",
            "When does a critical angle θc exist for Total Internal Reflection (TIR)?",
            "n₁ > n₂ y sin(θc) = n₂/n₁", "n₁ > n₂ with sin(θc) = n₂/n₁",
            listOf("n₁ < n₂ y sin(θc) = n₁/n₂", "n₁ = n₂ siempre", "θ₁ + θ₂ = 90°"),
            listOf("n₁ < n₂ with sin(θc) = n₁/n₂", "n₁ = n₂ always", "θ₁ + θ₂ = 90°"),
            "Solo al pasar de medio más denso (n₁) a menos denso (n₂) puede superarse sin(θ₂)=1.",
            "Only moving from higher n₁ to lower n₂ can push sin(θ₂) beyond 1."
        ),
        // 3. MATRIX
        FormulaDrill(
            "det2x2", StemLabId.MATRIX, FormulaDrillKind.CLOZE,
            "Determinante de A = [[a, b], [c, d]]: det(A) = ?",
            "Determinant of A = [[a, b], [c, d]]: det(A) = ?",
            "ad − bc", "ad − bc",
            listOf("ad + bc", "ac − bd", "bc − ad"),
            listOf("ad + bc", "ac − bd", "bc − ad"),
            "Mide el factor de escala orientado del área bajo A.",
            "Measures the signed area scaling factor of the 2×2 transform."
        ),
        FormulaDrill(
            "singular", StemLabId.MATRIX, FormulaDrillKind.BOUNDARY,
            "¿Cuándo NO existe la matriz inversa A⁻¹?",
            "When does the inverse matrix A⁻¹ fail to exist?",
            "Cuando det(A) = 0", "When det(A) = 0",
            listOf("Cuando tr(A) = 0", "Cuando det(A) < 0", "Cuando a = d"),
            listOf("When tr(A) = 0", "When det(A) < 0", "When a = d"),
            "Si det(A)=0 el espacio colapsa de dimensión y el núcleo no es trivial.",
            "Zero determinant collapses area and yields a non-trivial nullspace."
        ),
        // 4. STOICH
        FormulaDrill(
            "gcd_norm", StemLabId.STOICH, FormulaDrillKind.CLOZE,
            "Estequiometría canónica: tras balancear átomos, los coeficientes deben satisfacer MCD = ?",
            "Canonical stoichiometry: after balancing atoms, coefficients must satisfy GCD = ?",
            "1 (mínimos enteros)", "1 (minimal integers)",
            listOf("0 (homogéneo)", "2 (pares)", "Igual al número de reactivos"),
            listOf("0 (homogeneous)", "2 (even)", "Equal to reactant count"),
            "Dividir por el MCD garantiza la forma reducida única.",
            "Dividing by the GCD yields the unique minimal integer tuple."
        ),
        FormulaDrill(
            "mass_cons", StemLabId.STOICH, FormulaDrillKind.BOUNDARY,
            "Una ecuación química está mal balanceada si falla:",
            "A chemical equation violates conservation whenever:",
            "Σ átomos(reactivos) ≠ Σ átomos(productos) por elemento",
            "Σ atoms(reactants) ≠ Σ atoms(products) for any element",
            listOf("Σ moles totales cambia", "Existen paréntesis anidados", "Un coeficiente vale 1"),
            listOf("Total mole count changes", "Nested parentheses appear", "A coefficient equals 1"),
            "Los moles pueden cambiar; el conteo por elemento debe conservarse.",
            "Total moles may shift, but each element count is strictly invariant."
        ),
        // 5. TRUSS
        FormulaDrill(
            "joint_eq", StemLabId.TRUSS, FormulaDrillKind.CLOZE,
            "Método de Nodos en 2D: equilibrio estático exige ΣFₓ = 0 y ?",
            "2D Method of Joints: static equilibrium requires ΣFₓ = 0 and ?",
            "ΣFᵧ = 0", "ΣFᵧ = 0",
            listOf("ΣFᵧ = F_max", "ΣM ≠ 0", "ΣFₓ + ΣFᵧ = 1"),
            listOf("ΣFᵧ = F_max", "ΣM ≠ 0", "ΣFₓ + ΣFᵧ = 1"),
            "En cada nodo articulado sin momento externo las fuerzas se anulan en x e y.",
            "Each pin joint balances both orthogonal force projections to zero."
        ),
        FormulaDrill(
            "zero_force", StemLabId.TRUSS, FormulaDrillKind.BOUNDARY,
            "En un nodo T descargado con 2 barras colineales y 1 perpendicular, la fuerza axial perpendicular es:",
            "At an unloaded T-joint with 2 collinear bars and 1 orthogonal bar, orthogonal axial force is:",
            "0.00 kN siempre", "0.00 kN always",
            listOf("La mitad de la barra colineal", "Indeterminada", "Igual al peso propio"),
            listOf("Half the collinear bar", "Indeterminate", "Equal to dead load"),
            "Al proyectar perpendicularmente a las colineales, solo queda F⊥ = 0.",
            "Projecting orthogonal to collinear bars isolates F⊥ = 0."
        ),
        // 6. BAYES
        FormulaDrill(
            "bayes_odds", StemLabId.BAYES, FormulaDrillKind.CLOZE,
            "Forma de cuotas (odds) de Bayes: Odds(H|E) = Odds(H) × ?",
            "Odds form of Bayes' rule: Odds(H|E) = Odds(H) × ?",
            "LR = P(E|H) / P(E|¬H)", "LR = P(E|H) / P(E|¬H)",
            listOf("P(E|¬H) / P(E|H)", "P(H) · P(E)", "P(E|H) − P(E|¬H)"),
            listOf("P(E|¬H) / P(E|H)", "P(H) · P(E)", "P(E|H) − P(E|¬H)"),
            "La razón de verosimilitud (LR) multiplica las cuotas previas.",
            "The likelihood ratio scales prior odds directly to posterior odds."
        ),
        FormulaDrill(
            "brier_blind", StemLabId.BAYES, FormulaDrillKind.BOUNDARY,
            "¿Qué penalización Brier (p−o)² ocurre al fallar (o=0) con confianza 90%?",
            "What Brier penalty (p−o)² results from missing (o=0) at 90% confidence?",
            "0.81", "0.81",
            listOf("0.09", "0.90", "0.18"),
            listOf("0.09", "0.90", "0.18"),
            "(0.90 − 0)² = 0.81; la sobreconfianza se castiga cuadráticamente.",
            "(0.90 − 0)² = 0.81; overconfident misses incur quadratic penalty."
        ),
        // 7. GAME_THEORY
        FormulaDrill(
            "msne_eq", StemLabId.GAME_THEORY, FormulaDrillKind.CLOZE,
            "En equilibrio mixto (MSNE) 2×2, un jugador elige p para hacer al rival:",
            "In a 2×2 mixed Nash equilibrium (MSNE), player 1 picks p to make player 2:",
            "Indiferente entre sus acciones", "Indifferent between pure actions",
            listOf("Maximizar su peor caso", "Cooperar siempre", "Perder con probabilidad 1"),
            listOf("Maximize worst-case loss", "Always cooperate", "Lose with probability 1"),
            "La indiferencia impide desviaciones rentables hacia una acción pura.",
            "Indifference removes any profitable unilateral shift to pure strategies."
        ),
        FormulaDrill(
            "iesds_fail", StemLabId.GAME_THEORY, FormulaDrillKind.BOUNDARY,
            "Una estrategia estrictamente dominada en un juego finito puede:",
            "A strictly dominated strategy in a finite game can:",
            "Eliminarse sin perder ningún equilibrio de Nash",
            "Be eliminated without losing any Nash equilibrium",
            listOf("Ser mejor respuesta con azar", "Crear un óptimo de Pareto oculto", "Superar al máximo global"),
            listOf("Become a best response under mixing", "Hide a Pareto optimum", "Beat the global max"),
            "Por definición nunca es mejor respuesta frente a ninguna mezcla rival.",
            "By definition it is strictly worse against every rival strategy mixture."
        ),
        // 8. PHYSIO
        FormulaDrill(
            "hh_denom", StemLabId.PHYSIO, FormulaDrillKind.CLOZE,
            "Henderson-Hasselbalch (educativo): pH = 6.1 + log₁₀(HCO₃⁻ / (0.03 · ?))",
            "Henderson-Hasselbalch (educational): pH = 6.1 + log₁₀(HCO₃⁻ / (0.03 · ?))",
            "PaCO₂ (mmHg)", "PaCO₂ (mmHg)",
            listOf("SaO₂ (%)", "Na⁺ (mEq/L)", "K⁺ (mEq/L)"),
            listOf("SaO₂ (%)", "Na⁺ (mEq/L)", "K⁺ (mEq/L)"),
            "0.03·PaCO₂ convierte la presión parcial en concentración disuelta (mmol/L).",
            "0.03·PaCO₂ converts partial pressure into dissolved CO₂ (mmol/L)."
        ),
        FormulaDrill(
            "nernst_z", StemLabId.PHYSIO, FormulaDrillKind.CLOZE,
            "Ecuación de Nernst a 37 °C (mV): E = (61.5 / ?) · log₁₀([out] / [in])",
            "Nernst equation at 37 °C (mV): E = (61.5 / ?) · log₁₀([out] / [in])",
            "z (valencia iónica)", "z (ionic valence)",
            listOf("R (constante gas)", "T (kelvin)", "log₂(e)"),
            listOf("R (gas constant)", "T (kelvin)", "log₂(e)"),
            "Para K⁺/Na⁺ z=+1; para Ca²⁺ z=+2; para Cl⁻ z=−1.",
            "For K⁺/Na⁺ z=+1; for Ca²⁺ z=+2; for Cl⁻ z=−1."
        ),
        // 9. ACH
        FormulaDrill(
            "ach_diag", StemLabId.ACH, FormulaDrillKind.CLOZE,
            "Diagnosticidad de evidencia en Heuer ACH: D(Eᵢ) = ?",
            "Evidence diagnosticity in Heuer ACH: D(Eᵢ) = ?",
            "maxⱼ sᵢⱼ − minⱼ sᵢⱼ", "maxⱼ sᵢⱼ − minⱼ sᵢⱼ",
            listOf("Σⱼ sᵢⱼ", "maxⱼ sᵢⱼ + minⱼ sᵢⱼ", "meanⱼ sᵢⱼ"),
            listOf("Σⱼ sᵢⱼ", "maxⱼ sᵢⱼ + minⱼ sᵢⱼ", "meanⱼ sᵢⱼ"),
            "Mide cuánto discrimina una pista entre hipótesis competidoras.",
            "Captures how sharply an evidence row separates competing hypotheses."
        ),
        FormulaDrill(
            "ach_zero_d", StemLabId.ACH, FormulaDrillKind.BOUNDARY,
            "En ACH, si D(Eᵢ) = 0 para una fila de evidencia, ¿qué significa?",
            "In ACH, what does D(Eᵢ) = 0 mean for an evidence row?",
            "No discrimina entre hipótesis (ruido)", "Zero discrimination across hypotheses (noise)",
            listOf("Prueba la hipótesis H1", "Invalida toda la matriz", "Duplica la penalización"),
            listOf("Proves hypothesis H1", "Invalidates the matrix", "Doubles all penalties"),
            "Si todas las hipótesis reciben igual puntuación, la pista no aporta información.",
            "Identical scores across all hypotheses add zero diagnostic separation."
        ),
        // 10. DIALECTICA
        FormulaDrill(
            "modus_tollens", StemLabId.DIALECTICA, FormulaDrillKind.CLOZE,
            "Modus Tollens válido: de (P → Q) y ¬Q se deduce:",
            "Valid Modus Tollens: from (P → Q) and ¬Q, deduce:",
            "¬P", "¬P",
            listOf("P", "Q", "¬Q → P"),
            listOf("P", "Q", "¬Q → P"),
            "Es la forma lógica de la refutación por contraejemplo.",
            "Formal backbone of falsification via counterexample."
        ),
        FormulaDrill(
            "affirm_cons", StemLabId.DIALECTICA, FormulaDrillKind.BOUNDARY,
            "¿Qué asignación refuta la falacia de afirmar el consecuente (P→Q, Q ⊢ P)?",
            "Which truth assignment refutes Affirming the Consequent (P→Q, Q ⊢ P)?",
            "P = F, Q = T", "P = F, Q = T",
            listOf("P = T, Q = T", "P = T, Q = F", "P = F, Q = F"),
            listOf("P = T, Q = T", "P = T, Q = F", "P = F, Q = F"),
            "Con P=F, Q=T ambas premisas son verdaderas pero la conclusión P es falsa.",
            "With P=F, Q=T both premises hold true while conclusion P fails."
        ),
        // 11. FERMI
        FormulaDrill(
            "winkler_factor", StemLabId.FERMI, FormulaDrillKind.CLOZE,
            "Puntuación de Winkler (log₁₀): S_α = (u − l) + (2 / ?) · distancia fuera del intervalo",
            "Winkler score (log₁₀): S_α = (u − l) + (2 / ?) · overshoot distance",
            "α (= 1 − confianza)", "α (= 1 − confidence)",
            listOf("1 − α", "log₁₀(u − l)", "n (muestras)"),
            listOf("1 − α", "log₁₀(u − l)", "n (samples)"),
            "Para IC 90% (α=0.10), fallar el intervalo multiplica el error por 20.",
            "At 90% CI (α=0.10), misses incur a 2/0.10 = 20× overshoot penalty."
        ),
        FormulaDrill(
            "log_oom", StemLabId.FERMI, FormulaDrillKind.BOUNDARY,
            "Un error logarítmico e_log = |log₁₀(x̂/x_ref)| = 1.0 equivale a errar por:",
            "A log error e_log = |log₁₀(x̂/x_ref)| = 1.0 corresponds to being off by:",
            "1 orden de magnitud (10×)", "1 order of magnitude (10×)",
            listOf("Factor 2×", "Factor e (2.72×)", "Exactamente 100×"),
            listOf("Factor 2×", "Factor e (2.72×)", "Exactly 100×"),
            "10¹ = 10; 10⁰·³ ≈ 2×; 10² = 100×.",
            "10¹ = 10×; 10⁰·³ ≈ 2×; 10² = 100×."
        ),
        // 12. SHANNON
        FormulaDrill(
            "hamming_p4", StemLabId.SHANNON, FormulaDrillKind.CLOZE,
            "Hamming (7,4) 1-indexado: el bit de paridad p4 cubre las posiciones:",
            "1-indexed Hamming (7,4): parity bit p4 checks bit positions:",
            "{4, 5, 6, 7}", "{4, 5, 6, 7}",
            listOf("{1, 3, 5, 7}", "{2, 3, 6, 7}", "{1, 2, 4, 7}"),
            listOf("{1, 3, 5, 7}", "{2, 3, 6, 7}", "{1, 2, 4, 7}"),
            "p4 verifica todos los índices con bit 2² = 4 activo en binario.",
            "p4 covers all indices whose binary form has the 4-bit set."
        ),
        FormulaDrill(
            "kl_inf", StemLabId.SHANNON, FormulaDrillKind.BOUNDARY,
            "¿Cuándo vale D_KL(P ‖ Q) = +∞?",
            "When does D_KL(P ‖ Q) diverge to +∞?",
            "Existe i con pᵢ > 0 y qᵢ = 0", "There exists i with pᵢ > 0 and qᵢ = 0",
            listOf("Existe i con pᵢ = 0 y qᵢ > 0", "Cuando P = Q", "Cuando H(P) = 0"),
            listOf("There exists i with pᵢ = 0 and qᵢ > 0", "When P = Q", "When H(P) = 0"),
            "Un evento posible bajo P con probabilidad cero en Q produce sorpresa infinita.",
            "Positive mass under P assigned zero support in Q yields infinite surprise."
        ),
        // 13. GRAPH
        FormulaDrill(
            "mincut_bound", StemLabId.GRAPH, FormulaDrillKind.CLOZE,
            "Teorema Flujo Máx = Corte Mín: capacidad de corte = Σ c(u,v) para u∈S y ?",
            "Max-Flow Min-Cut Theorem: cut capacity = Σ c(u,v) for u∈S and ?",
            "v ∈ T (no alcanzable desde s)", "v ∈ T (not reachable from s)",
            listOf("v ∈ S", "v = s", "f(u,v) = 0"),
            listOf("v ∈ S", "v = s", "f(u,v) = 0"),
            "Solo se suman las aristas dirigidas que cruzan de S hacia T en el corte residual.",
            "Only directed edges crossing from residual-reachable S into T are summed."
        ),
        FormulaDrill(
            "dijkstra_fail", StemLabId.GRAPH, FormulaDrillKind.BOUNDARY,
            "¿Cuándo falla la garantía de optimalidad de Dijkstra?",
            "When does Dijkstra's shortest-path optimality guarantee fail?",
            "Cuando existe alguna arista con peso negativo (w < 0)",
            "Whenever any edge carries a negative weight (w < 0)",
            listOf("Cuando el grafo es dirigido", "Cuando hay ciclos positivos", "Cuando |V| > 6"),
            listOf("When the graph is directed", "When positive cycles exist", "When |V| > 6"),
            "Un peso negativo posterior puede mejorar un nodo ya cerrado; usar Bellman-Ford.",
            "Later negative edges can shorten already-settled nodes; use Bellman-Ford."
        ),
        // 14. DYN-SYS
        FormulaDrill(
            "trace_det_class", StemLabId.DYN_SYS, FormulaDrillKind.CLOZE,
            "Sistema lineal 2D: si Δ = ad − bc > 0, τ = a + d < 0 y D = τ² − 4Δ < 0, el equilibrio es:",
            "2D linear system: if Δ = ad − bc > 0, τ = a + d < 0, and D = τ² − 4Δ < 0, equilibrium is:",
            "Espiral estable (foco)", "Stable spiral (focus)",
            listOf("Punto silla", "Nodo inestable", "Centro neutro"),
            listOf("Saddle point", "Unstable node", "Neutral center"),
            "D<0 produce autovalores complejos conjugados con parte real τ/2 < 0.",
            "D<0 yields complex conjugate eigenvalues with negative real part τ/2 < 0."
        ),
        FormulaDrill(
            "logistic_fp_stab", StemLabId.DYN_SYS, FormulaDrillKind.BOUNDARY,
            "En el mapa logístico xₙ₊₁ = r·xₙ(1−xₙ), ¿en qué rango es estable el punto fijo no nulo x₁* = 1 − 1/r?",
            "In the logistic map xₙ₊₁ = r·xₙ(1−xₙ), over what range is the nonzero fixed point x₁* = 1 − 1/r stable?",
            "1 < r < 3", "1 < r < 3",
            listOf("0 ≤ r < 1", "3 < r < 4", "Solo en r = 4"),
            listOf("0 ≤ r < 1", "3 < r < 4", "Only at r = 4"),
            "f'(x₁*) = 2 − r; la estabilidad |2 − r| < 1 se cumple exactamente para 1 < r < 3.",
            "f'(x₁*) = 2 − r; stability |2 − r| < 1 holds strictly for 1 < r < 3."
        ),
        // 15. SIGNALS
        FormulaDrill(
            "alias_fold_formula", StemLabId.SIGNALS, FormulaDrillKind.CLOZE,
            "Frecuencia aparente plegada por aliasing (f_alias ∈ [0, fₛ/2]): f_alias = ?",
            "Exact folded alias frequency (f_alias ∈ [0, fₛ/2]): f_alias = ?",
            "|f − fₛ · round(f / fₛ)|", "|f − fₛ · round(f / fₛ)|",
            listOf("f mod (fₛ / 2)", "fₛ − 2·f", "f / (2·fₛ)"),
            listOf("f mod (fₛ / 2)", "fₛ − 2·f", "f / (2·fₛ)"),
            "Restar el múltiplo entero más cercano de fₛ pliega cualquier f al rango Nyquist [0, fₛ/2].",
            "Subtracting the nearest integer multiple of fₛ folds any frequency into [0, fₛ/2]."
        ),
        FormulaDrill(
            "parseval_factor", StemLabId.SIGNALS, FormulaDrillKind.BOUNDARY,
            "Teorema de Parseval para la DFT sin normalizar de longitud N: Σ|x[n]|² = ?",
            "Parseval's Theorem for unnormalized N-point DFT: Σ|x[n]|² = ?",
            "(1 / N) · Σ|X[k]|²", "(1 / N) · Σ|X[k]|²",
            listOf("N · Σ|X[k]|²", "Σ|X[k]|²", "(1 / N²) · Σ|X[k]|²"),
            listOf("N · Σ|X[k]|²", "Σ|X[k]|²", "(1 / N²) · Σ|X[k]|²"),
            "Al no dividir por √N en la DFT directa, la conservación de energía exige el factor 1/N.",
            "Because the forward DFT is unnormalized, energy conservation requires factor 1/N."
        )
    )

    fun forLab(labId: StemLabId): List<FormulaDrill> =
        allDrills.filter { it.labId == labId }

    fun shuffledOptions(
        drill: FormulaDrill,
        seed: Long,
        isSpanish: Boolean
    ): ShuffledDrillOptions {
        val correct = drill.correct(isSpanish)
        val raw = listOf(correct) + drill.distractors(isSpanish).distinct().filter { it != correct }.take(3)
        val rng = Random(seed)
        val shuffled = raw.shuffled(rng)
        return ShuffledDrillOptions(
            options = shuffled,
            correctIndex = shuffled.indexOf(correct)
        )
    }
}

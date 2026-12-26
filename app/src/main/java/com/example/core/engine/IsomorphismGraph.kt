package com.example.core.engine

/**
 * Pure JVM Cross-Domain Structural Isomorphism Graph (zero android.* imports).
 * Explicitly tagged as formal mathematical/structural analogies — zero mysticism.
 * Unlock thresholds depend solely on isolated StemProgressEngine mastery (>=70%).
 */
enum class IsomorphismStatus(val labelEs: String, val labelEn: String) {
    LOCKED("Bloqueado", "Locked"),
    PARTIAL("Parcial", "Partial"),
    UNLOCKED("Desbloqueado", "Unlocked");

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
}

data class IsomorphismEdge(
    val id: String,
    val source: StemLabId,
    val target: StemLabId,
    val titleEs: String,
    val titleEn: String,
    val formalMappingEs: String,
    val formalMappingEn: String,
    val breakPointEs: String,
    val breakPointEn: String
) {
    fun title(isSpanish: Boolean): String = if (isSpanish) titleEs else titleEn
    fun formalMapping(isSpanish: Boolean): String = if (isSpanish) formalMappingEs else formalMappingEn
    fun breakPoint(isSpanish: Boolean): String = if (isSpanish) breakPointEs else breakPointEn
}

data class EvaluatedIsomorphism(
    val edge: IsomorphismEdge,
    val sourceAccuracy: Double,
    val targetAccuracy: Double,
    val status: IsomorphismStatus
)

object IsomorphismGraph {

    const val UNLOCK_THRESHOLD_PERCENT: Double = 70.0

    val edges: List<IsomorphismEdge> = listOf(
        IsomorphismEdge(
            id = "iso_conservation",
            source = StemLabId.STOICH,
            target = StemLabId.TRUSS,
            titleEs = "Conservación y Equilibrio",
            titleEn = "Conservation & Balance",
            formalMappingEs = "Analogía estructural: conteo atómico balanceado (Σ reactivos = Σ productos) ↔ equilibrio estático (ΣF = 0, ΣM = 0).",
            formalMappingEn = "Structural analogy: conserved atom counts (Σ reactants = Σ products) ↔ static equilibrium (ΣF = 0, ΣM = 0).",
            breakPointEs = "Límite: los coeficientes estequiométricos son enteros positivos mínimos (MCD=1); las fuerzas admiten signo y reales continuos.",
            breakPointEn = "Limit: stoichiometry enforces minimal positive integers (GCD=1), whereas forces are signed continuous reals."
        ),
        IsomorphismEdge(
            id = "iso_invariance",
            source = StemLabId.MATRIX,
            target = StemLabId.BOOLE,
            titleEs = "Invarianza y Dualidad",
            titleEn = "Invariance & Constraint",
            formalMappingEs = "Analogía formal: inversión y núcleo en álgebra lineal (det/kernel) ↔ dualidad de De Morgan e involución (¬¬A = A).",
            formalMappingEn = "Formal analogy: invertible maps and nullspace (det/kernel) ↔ De Morgan duality and involution (¬¬A = A).",
            breakPointEs = "Límite: el álgebra booleana no es un campo con inversos aditivos ni escalamiento de área continuo.",
            breakPointEn = "Limit: Boolean algebra lacks additive inverses and continuous area scaling."
        ),
        IsomorphismEdge(
            id = "iso_baserate",
            source = StemLabId.BAYES,
            target = StemLabId.DIALECTICA,
            titleEs = "Tasa Base y Selección",
            titleEn = "Base-Rate & Selection",
            formalMappingEs = "Analogía formal: ponderar previos P(H) y verosimilitud ↔ detectar sesgo de supervivencia y colisionador en argumentos.",
            formalMappingEn = "Formal analogy: conditioning on priors P(H) and likelihood ↔ spotting survivorship and collider biases in prose.",
            breakPointEs = "Límite: Bayes exige probabilidades cuantitativas explícitas; la retórica suele omitir denominadores numéricos.",
            breakPointEn = "Limit: Bayes requires explicit quantitative priors; prose arguments often omit numeric denominators."
        ),
        IsomorphismEdge(
            id = "iso_falsification",
            source = StemLabId.ACH,
            target = StemLabId.DIALECTICA,
            titleEs = "Falsación sobre Confirmación",
            titleEn = "Falsification Over Confirmation",
            formalMappingEs = "Analogía formal: penalizar inconsistencias en Heuer ACH ↔ refutar un argumento con un único contraejemplo / Modus Tollens.",
            formalMappingEn = "Formal analogy: ranking lowest inconsistency in Heuer ACH ↔ refuting validity via a single counterexample / Modus Tollens.",
            breakPointEs = "Límite: la lógica formal es binaria (válido/inválido); la evidencia empírica ACH es graduada y falible.",
            breakPointEn = "Limit: deductive validity is binary; empirical ACH ratings carry noise and graded weights."
        ),
        IsomorphismEdge(
            id = "iso_incentives",
            source = StemLabId.GAME_THEORY,
            target = StemLabId.FERMI,
            titleEs = "Equilibrio bajo Incentivos",
            titleEn = "Equilibrium Under Incentives",
            formalMappingEs = "Analogía formal: brecha Nash vs. Pareto en juegos ↔ brecha métrica-proxy vs. valor real (Ley de Goodhart / trade-offs).",
            formalMappingEn = "Formal analogy: Nash vs. Pareto efficiency gap ↔ proxy-target divergence and systemic Fermi trade-offs.",
            breakPointEs = "Límite: el equilibrio de Nash supone conocimiento común de pagos; los sistemas reales presentan incertidumbre de orden de magnitud.",
            breakPointEn = "Limit: Nash assumes common knowledge of payoffs; real systems carry order-of-magnitude uncertainty."
        ),
        IsomorphismEdge(
            id = "iso_logscale",
            source = StemLabId.PHYSIO,
            target = StemLabId.FERMI,
            titleEs = "Escalamiento Logarítmico",
            titleEn = "Logarithmic & Exponential Scaling",
            formalMappingEs = "Analogía formal: pH (Henderson-Hasselbalch), Nernst y decaimiento t½ ↔ error log₁₀ y puntuación de intervalo Winkler.",
            formalMappingEn = "Formal analogy: pH (Henderson-Hasselbalch), Nernst & 1st-order t½ ↔ log₁₀ error and Winkler interval scoring.",
            breakPointEs = "Límite: en fisiología las constantes físicas (61.5 mV, pKa 6.1) fijan escala absoluta; en Fermi solo importa el rango relativo.",
            breakPointEn = "Limit: physiology fixes absolute constants (61.5 mV, pKa 6.1); Fermi evaluates relative order-of-magnitude error."
        ),
        IsomorphismEdge(
            id = "iso_thresholds",
            source = StemLabId.OPTIK,
            target = StemLabId.BAYES,
            titleEs = "Umbrales Críticos de Transición",
            titleEn = "Boundary & Critical Thresholds",
            formalMappingEs = "Analogía formal: ángulo crítico θc en reflexión total interna (Snell) ↔ umbral LR necesario para cruzar P(H|E) ≥ 50%.",
            formalMappingEn = "Formal analogy: critical TIR angle θc (Snell) ↔ likelihood-ratio tipping point crossing P(H|E) ≥ 50%.",
            breakPointEs = "Límite: θc genera un cambio físico de fase (refracción→reflexión); P=0.50 es una frontera de decisión convencional.",
            breakPointEn = "Limit: θc induces a physical regime switch (refraction→reflection); P=0.50 is a decision-rule boundary."
        ),
        IsomorphismEdge(
            id = "iso_bottleneck",
            source = StemLabId.GAME_THEORY,
            target = StemLabId.TRUSS,
            titleEs = "Rutas de Carga y Cuellos",
            titleEn = "Constrained Allocation & Bottlenecks",
            formalMappingEs = "Analogía formal: redistribución de flujo egoísta (Paradoja de Braess) ↔ redistribución axial en cerchas hiperestáticas.",
            formalMappingEn = "Formal analogy: selfish traffic flow redistribution (Braess) ↔ internal axial load-path redistribution in trusses.",
            breakPointEs = "Límite: las cerchas minimizan energía elástica potencial sin intención estratégica; los conductores optimizan tiempo propio.",
            breakPointEn = "Limit: trusses minimize passive strain energy without agency; drivers optimize individual latency."
        ),
        IsomorphismEdge(
            id = "iso_shannon_bayes",
            source = StemLabId.SHANNON,
            target = StemLabId.BAYES,
            titleEs = "Sorpresa y Actualización KL",
            titleEn = "Surprise & KL Updating",
            formalMappingEs = "Analogía formal: divergencia KL D_KL(P‖Q) y entropía esperada ↔ razón de log-verosimilitud (log-odds) en inferencia bayesiana.",
            formalMappingEn = "Formal analogy: KL divergence D_KL(P‖Q) and expected surprise ↔ log-likelihood ratio updates in Bayesian inference.",
            breakPointEs = "Límite: KL es asimétrica y no métrica; el cociente de odds bayesiano asume un modelo generativo bien especificado.",
            breakPointEn = "Limit: KL is asymmetric (not a metric); Bayes odds updates assume a well-specified likelihood model."
        ),
        IsomorphismEdge(
            id = "iso_graph_truss",
            source = StemLabId.GRAPH,
            target = StemLabId.TRUSS,
            titleEs = "Conservación Nodal y Flujo",
            titleEn = "Nodal Conservation & Flow",
            formalMappingEs = "Analogía formal: conservación de flujo en grafos (Σ f_in = Σ f_out) ↔ equilibrio nodal de fuerzas (ΣF = 0) en cerchas.",
            formalMappingEn = "Formal analogy: network flow conservation (Σ f_in = Σ f_out) ↔ static nodal force equilibrium (ΣF = 0) in trusses.",
            breakPointEs = "Límite: el flujo de redes respeta cotas de capacidad dirigidas (0 ≤ f ≤ c); las barras transmiten tracción/compresión bidireccional.",
            breakPointEn = "Limit: network flow obeys directed capacity bounds (0 ≤ f ≤ c); truss members carry signed tension or compression."
        ),
        IsomorphismEdge(
            id = "iso_dynsys_matrix",
            source = StemLabId.DYN_SYS,
            target = StemLabId.MATRIX,
            titleEs = "Jacobiano y Estabilidad Local",
            titleEn = "Jacobian & Local Stability",
            formalMappingEs = "Analogía formal: traza, determinante y autovalores del Jacobiano clasifican equilibrios locales 2D (nodo, espiral, silla, centro).",
            formalMappingEn = "Formal analogy: Jacobian trace, determinant, and eigenvalues classify local 2D equilibria (node, spiral, saddle, center).",
            breakPointEs = "Límite: la linealización falla en ciclos límite no lineales, bifurcaciones y caos global (λ > 0).",
            breakPointEn = "Limit: linearization breaks on nonlinear limit cycles, bifurcations, and global chaos (λ > 0)."
        ),
        IsomorphismEdge(
            id = "iso_signals_shannon",
            source = StemLabId.SIGNALS,
            target = StemLabId.SHANNON,
            titleEs = "Bases Ortogonales y Límite de Canal",
            titleEn = "Orthogonal Basis & Channel Limit",
            formalMappingEs = "Analogía formal: base de Fourier y energía de Parseval (1/N) ↔ codificación eficiente y entropía/capacidad en bits.",
            formalMappingEn = "Formal analogy: Fourier orthogonal basis and Parseval energy (1/N) ↔ entropy coding and channel capacity in bits.",
            breakPointEs = "Límite: Nyquist acota el muestreo sin ruido (fₛ > 2f_max); Shannon acota la tasa confiable bajo ruido estocástico.",
            breakPointEn = "Limit: Nyquist bounds noiseless sampling (fₛ > 2f_max); Shannon bounds reliable bitrate over noisy channels."
        )
    )

    fun evaluateStatus(
        sourceAccuracy: Double,
        sourceSessions: Int,
        targetAccuracy: Double,
        targetSessions: Int,
        threshold: Double = UNLOCK_THRESHOLD_PERCENT
    ): IsomorphismStatus {
        val srcOk = sourceSessions > 0 && sourceAccuracy >= threshold
        val dstOk = targetSessions > 0 && targetAccuracy >= threshold
        return when {
            srcOk && dstOk -> IsomorphismStatus.UNLOCKED
            srcOk || dstOk -> IsomorphismStatus.PARTIAL
            else -> IsomorphismStatus.LOCKED
        }
    }

    fun evaluateAll(progressList: List<StemLabProgress>): List<EvaluatedIsomorphism> {
        val map = progressList.associateBy { it.labId }
        return edges.map { edge ->
            val src = map[edge.source]
            val dst = map[edge.target]
            val srcAcc = src?.accuracyPercent ?: 0.0
            val dstAcc = dst?.accuracyPercent ?: 0.0
            EvaluatedIsomorphism(
                edge = edge,
                sourceAccuracy = srcAcc,
                targetAccuracy = dstAcc,
                status = evaluateStatus(
                    sourceAccuracy = srcAcc,
                    sourceSessions = src?.examSessions ?: 0,
                    targetAccuracy = dstAcc,
                    targetSessions = dst?.examSessions ?: 0
                )
            )
        }
    }
}

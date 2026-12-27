package com.example.core.engine

/**
 * Pure Kotlin JVM Multi-Lab Capstone Case orchestrator (0 android.*, 0 org.json.*).
 * Chains 4 existing STEM labs sequentially into continuous bilingual (ES/EN) case dossiers
 * using read-only prompts anchored to each lab's exact mathematical model.
 * Strictly isolated from Global AXON cognitive EMA% and CognitiveScoringEngine.
 */
data class CapstoneStep(
    val stepIndex: Int,
    val labId: StemLabId,
    val titleEs: String,
    val titleEn: String,
    val formulaAnchor: String,
    val briefEs: String,
    val briefEn: String,
    val questionEs: String,
    val questionEn: String,
    val optionsEs: List<String>,
    val optionsEn: List<String>,
    val correctOptionIndex: Int,
    val explanationEs: String,
    val explanationEn: String
) {
    fun title(isSpanish: Boolean): String = if (isSpanish) titleEs else titleEn
    fun brief(isSpanish: Boolean): String = if (isSpanish) briefEs else briefEn
    fun question(isSpanish: Boolean): String = if (isSpanish) questionEs else questionEn
    fun options(isSpanish: Boolean): List<String> = if (isSpanish) optionsEs else optionsEn
    fun explanation(isSpanish: Boolean): String = if (isSpanish) explanationEs else explanationEn
}

data class CapstoneDossier(
    val id: String,
    val code: String,
    val titleEs: String,
    val titleEn: String,
    val subtitleEs: String,
    val subtitleEn: String,
    val scenarioEs: String,
    val scenarioEn: String,
    val steps: List<CapstoneStep>
) {
    val labSequence: List<StemLabId> get() = steps.map { it.labId }
    fun title(isSpanish: Boolean): String = if (isSpanish) titleEs else titleEn
    fun subtitle(isSpanish: Boolean): String = if (isSpanish) subtitleEs else subtitleEn
    fun scenario(isSpanish: Boolean): String = if (isSpanish) scenarioEs else scenarioEn
}

data class CapstoneStepOutcome(
    val stepIndex: Int,
    val labId: StemLabId,
    val selectedOptionIndex: Int,
    val correct: Boolean,
    val elapsedMs: Long
)

data class CapstoneCaseRecord(
    val dossierId: String,
    val completedAtMs: Long,
    val stepsTotal: Int,
    val stepsCorrect: Int,
    val totalElapsedMs: Long,
    val stepCorrectFlags: List<Boolean> = emptyList()
) {
    val accuracyPercent: Double
        get() = if (stepsTotal <= 0) 0.0 else (stepsCorrect.toDouble() / stepsTotal.toDouble() * 100.0).coerceIn(0.0, 100.0)
}

data class CapstoneProgressSummary(
    val dossierId: String,
    val attempts: Int,
    val bestAccuracyPercent: Double,
    val bestElapsedMs: Long?,
    val completed: Boolean
)

object CapstoneCaseEngine {

    const val MAX_RECORDS = 120

    val dossiers: List<CapstoneDossier> = listOf(
        CapstoneDossier(
            id = "intel_biased_report",
            code = "EXP-01",
            titleEs = "Inteligencia / Informe Sesgado",
            titleEn = "Intelligence / Biased Report",
            subtitleEs = "DIALECTICA → BAYES → ACH → FERMI",
            subtitleEn = "DIALECTICA → BAYES → ACH → FERMI",
            scenarioEs = "Una memo ejecutiva afirma que el 90% de los retrasos de red provienen de ataques externos usando una sola alarma heurística. Audita la cadena inferencial paso a paso.",
            scenarioEn = "An executive memo blames 90% of network outages on external attacks based on one heuristic alert. Audit the full inferential chain step by step.",
            steps = listOf(
                CapstoneStep(
                    stepIndex = 0,
                    labId = StemLabId.DIALECTICA,
                    titleEs = "1. Auditoría de argumento",
                    titleEn = "1. Argument audit",
                    formulaAnchor = "P(A|B) ≠ P(B|A)",
                    briefEs = "La memo sostiene: «Los ataques siempre disparan la alarma; la alarma sonó; por tanto, es un ataque».",
                    briefEn = "The memo claims: 'Attacks always trigger the alert; the alert fired; therefore, it is an attack.'",
                    questionEs = "¿Qué defecto lógico invalida la conclusión?",
                    questionEn = "Which logical flaw invalidates the conclusion?",
                    optionsEs = listOf(
                        "Afirmación del consecuente (ignora falsos positivos)",
                        "Falso dilema entre dos causas mutuamente excluyentes",
                        "Falacia del costo hundido",
                        "Circularidad semántica pura"
                    ),
                    optionsEn = listOf(
                        "Affirming the consequent (ignores false positives)",
                        "False dilemma between mutually exclusive causes",
                        "Sunk cost fallacy",
                        "Pure semantic circularity"
                    ),
                    correctOptionIndex = 0,
                    explanationEs = "De A→B y B no se deduce A: fallos internos también pueden disparar la alarma B.",
                    explanationEn = "From A→B and B, A does not follow: internal faults can also fire alert B."
                ),
                CapstoneStep(
                    stepIndex = 1,
                    labId = StemLabId.BAYES,
                    titleEs = "2. Actualización Bayesiana",
                    titleEn = "2. Bayesian update",
                    formulaAnchor = "P(H|E) = P(E|H)P(H) / P(E)",
                    briefEs = "Tasa base de ataque P(H) = 0.05. Sensibilidad P(E|H) = 0.90. Falsa alarma P(E|¬H) = 0.10.",
                    briefEn = "Attack base rate P(H) = 0.05. Sensitivity P(E|H) = 0.90. False alarm P(E|¬H) = 0.10.",
                    questionEs = "¿Cuál es la probabilidad posterior real P(H|E) tras sonar la alarma?",
                    questionEn = "What is the true posterior probability P(H|E) given the alert?",
                    optionsEs = listOf(
                        "90.0%",
                        "32.1%",
                        "50.0%",
                        "5.0%"
                    ),
                    optionsEn = listOf(
                        "90.0%",
                        "32.1%",
                        "50.0%",
                        "5.0%"
                    ),
                    correctOptionIndex = 1,
                    explanationEs = "P(H|E) = (0.90·0.05) / (0.90·0.05 + 0.10·0.95) = 0.045 / 0.140 ≈ 0.3214 (32.1%).",
                    explanationEn = "P(H|E) = (0.90·0.05) / (0.90·0.05 + 0.10·0.95) = 0.045 / 0.140 ≈ 0.3214 (32.1%)."
                ),
                CapstoneStep(
                    stepIndex = 2,
                    labId = StemLabId.ACH,
                    titleEs = "3. Matriz ACH (desconfirmación)",
                    titleEn = "3. ACH matrix (disconfirmation)",
                    formulaAnchor = "Score(Hᵢ) = −Σ wⱼ · I(Eⱼ, Hᵢ)",
                    briefEs = "H₁ (ataque externo) tiene 2 inconsistencias fuertes con logs de borde; H₂ (error interno de config) tiene 0 inconsistencias; H₃ (saturación) tiene 1.",
                    briefEn = "H₁ (external attack) has 2 strong inconsistencies with edge logs; H₂ (internal config fault) has 0 inconsistencies; H₃ (congestion) has 1.",
                    questionEs = "¿Qué hipótesis sobrevive según el principio ACH?",
                    questionEn = "Which hypothesis survives under the ACH principle?",
                    optionsEs = listOf(
                        "H₁ (más evidencia confirmatoria superficial)",
                        "H₂ (menor suma ponderada de inconsistencias)",
                        "H₃ (promedio intermedio de riesgo)",
                        "Empate técnico hasta obtener 100% certeza"
                    ),
                    optionsEn = listOf(
                        "H₁ (most superficial confirming hits)",
                        "H₂ (lowest weighted inconsistency score)",
                        "H₃ (median risk average)",
                        "Tie until 100% certainty is reached"
                    ),
                    correctOptionIndex = 1,
                    explanationEs = "ACH prioriza eliminar hipótesis por evidencia incompatible: H₂ queda menos refutada.",
                    explanationEn = "ACH ranks hypotheses by fewest weighted inconsistencies: H₂ is least refuted."
                ),
                CapstoneStep(
                    stepIndex = 3,
                    labId = StemLabId.FERMI,
                    titleEs = "4. Magnitud del impacto (Fermi)",
                    titleEn = "4. Impact magnitude (Fermi)",
                    formulaAnchor = "Cost ≈ nodes × downtime_h × req/h × value/req",
                    briefEs = "40 nodos afectados durante 0.5 h; 1 000 req/h por nodo; pérdida esperada de $0.05 por req fallida.",
                    briefEn = "40 nodes impacted for 0.5 h; 1,000 req/h per node; expected loss $0.05 per failed request.",
                    questionEs = "¿Cuál es el orden de magnitud del impacto total?",
                    questionEn = "What is the order-of-magnitude total impact?",
                    optionsEs = listOf(
                        "~$100 (10² USD)",
                        "~$1 000 (10³ USD)",
                        "~$10 000 (10⁴ USD)",
                        "~$100 000 (10⁵ USD)"
                    ),
                    optionsEn = listOf(
                        "~$100 (10² USD)",
                        "~$1,000 (10³ USD)",
                        "~$10,000 (10⁴ USD)",
                        "~$100,000 (10⁵ USD)"
                    ),
                    correctOptionIndex = 1,
                    explanationEs = "40 × 0.5 × 1 000 × 0.05 = 20 000 × 0.05 = $1 000 (10³ USD).",
                    explanationEn = "40 × 0.5 × 1,000 × 0.05 = 20,000 × 0.05 = $1,000 (10³ USD)."
                )
            )
        ),
        CapstoneDossier(
            id = "plant_structural_failure",
            code = "EXP-02",
            titleEs = "Falla Estructural / Planta",
            titleEn = "Structural Failure / Plant",
            subtitleEs = "TRUSS → STOICH → OPTIK → FERMI",
            subtitleEn = "TRUSS → STOICH → OPTIK → FERMI",
            scenarioEs = "Una pasarela sobre reactores de combustión presenta deflexión inesperada y lecturas anómalas de inspección láser. Diagnostica carga, reacción, óptica y energía.",
            scenarioEn = "A catwalk above combustion reactors shows unexpected deflection and anomalous laser inspection readings. Diagnose load, reaction, optics, and energy.",
            steps = listOf(
                CapstoneStep(
                    stepIndex = 0,
                    labId = StemLabId.TRUSS,
                    titleEs = "1. Equilibrio nodal 2D",
                    titleEn = "1. 2D nodal equilibrium",
                    formulaAnchor = "ΣFₓ = 0, ΣFᵧ = 0",
                    briefEs = "Un nodo T descargado tiene 2 barras horizontales colineales y 1 barra vertical perpendicular bajo sospecha de pandeo.",
                    briefEn = "An unloaded T-joint has 2 collinear horizontal bars and 1 orthogonal vertical bar suspected of buckling.",
                    questionEs = "¿Cuál es la fuerza axial teórica en la barra vertical antes de carga externa?",
                    questionEn = "What is the theoretical axial force in the vertical bar before external load?",
                    optionsEs = listOf(
                        "0.00 kN (miembro de fuerza cero)",
                        "Igual a la compresión de las barras horizontales",
                        "50% de la reacción del apoyo",
                        "Indeterminada estáticamente"
                    ),
                    optionsEn = listOf(
                        "0.00 kN (zero-force member)",
                        "Equal to the horizontal bar compression",
                        "50% of the support reaction",
                        "Statically indeterminate"
                    ),
                    correctOptionIndex = 0,
                    explanationEs = "Al proyectar ΣFᵧ = 0 perpendicularmente a las dos barras colineales, F⊥ = 0 kN.",
                    explanationEn = "Projecting ΣFᵧ = 0 perpendicular to the collinear bars yields F⊥ = 0 kN."
                ),
                CapstoneStep(
                    stepIndex = 1,
                    labId = StemLabId.STOICH,
                    titleEs = "2. Balance estequiométrico",
                    titleEn = "2. Stoichiometric balance",
                    formulaAnchor = "a·CH₄ + b·O₂ → c·CO₂ + d·H₂O",
                    briefEs = "Se quema metano (CH₄) en exceso de oxígeno para estimar calor y gas residual bajo la pasarela.",
                    briefEn = "Methane (CH₄) burns in oxygen to estimate heat and exhaust gas beneath the catwalk.",
                    questionEs = "¿Qué tupla mínima entera (a, b, c, d) conserva todos los átomos?",
                    questionEn = "Which minimal integer tuple (a, b, c, d) conserves every atom?",
                    optionsEs = listOf(
                        "(1, 1, 1, 2)",
                        "(1, 2, 1, 2)",
                        "(2, 3, 2, 4)",
                        "(1, 3, 1, 2)"
                    ),
                    optionsEn = listOf(
                        "(1, 1, 1, 2)",
                        "(1, 2, 1, 2)",
                        "(2, 3, 2, 4)",
                        "(1, 3, 1, 2)"
                    ),
                    correctOptionIndex = 1,
                    explanationEs = "C: 1=1, H: 4=2·2, O: 2·2=2+2=4, con MCD(1,2,1,2)=1.",
                    explanationEn = "C: 1=1, H: 4=2·2, O: 2·2=2+2=4, with GCD(1,2,1,2)=1."
                ),
                CapstoneStep(
                    stepIndex = 2,
                    labId = StemLabId.OPTIK,
                    titleEs = "3. Láser de inspección (Snell/TIR)",
                    titleEn = "3. Inspection laser (Snell/TIR)",
                    formulaAnchor = "sin(θc) = n₂ / n₁  (n₁ > n₂)",
                    briefEs = "Un haz láser viaja dentro de una mirilla de vidrio (n₁ = 1.50) hacia aire (n₂ = 1.00).",
                    briefEn = "A laser travels inside a glass sight-window (n₁ = 1.50) toward air (n₂ = 1.00).",
                    questionEs = "¿Desde qué ángulo crítico θc ocurre Reflexión Total Interna (TIR)?",
                    questionEn = "Above what critical angle θc does Total Internal Reflection (TIR) occur?",
                    optionsEs = listOf(
                        "~30.0°",
                        "~41.8°",
                        "~48.6°",
                        "~60.0°"
                    ),
                    optionsEn = listOf(
                        "~30.0°",
                        "~41.8°",
                        "~48.6°",
                        "~60.0°"
                    ),
                    correctOptionIndex = 1,
                    explanationEs = "arcsin(1.00 / 1.50) = arcsin(0.6667) ≈ 41.81°.",
                    explanationEn = "arcsin(1.00 / 1.50) = arcsin(0.6667) ≈ 41.81°."
                ),
                CapstoneStep(
                    stepIndex = 3,
                    labId = StemLabId.FERMI,
                    titleEs = "4. Potencia térmica liberada",
                    titleEn = "4. Thermal power estimate",
                    formulaAnchor = "P = ṁ · ΔH",
                    briefEs = "Flujo de 0.02 kg/s de gas con poder calorífico aproximado de 50 MJ/kg.",
                    briefEn = "Flow rate of 0.02 kg/s of gas with heating value ~50 MJ/kg.",
                    questionEs = "¿Cuál es la potencia térmica estimada P?",
                    questionEn = "What is the estimated thermal power P?",
                    optionsEs = listOf(
                        "~10 kW",
                        "~100 kW",
                        "~1 MW",
                        "~10 MW"
                    ),
                    optionsEn = listOf(
                        "~10 kW",
                        "~100 kW",
                        "~1 MW",
                        "~10 MW"
                    ),
                    correctOptionIndex = 2,
                    explanationEs = "0.02 kg/s × 50 MJ/kg = 1.0 MJ/s = 1 MW.",
                    explanationEn = "0.02 kg/s × 50 MJ/kg = 1.0 MJ/s = 1 MW."
                )
            )
        ),
        CapstoneDossier(
            id = "signals_stability",
            code = "EXP-03",
            titleEs = "Señales y Estabilidad",
            titleEn = "Signals & Stability",
            subtitleEs = "SIGNALS → SHANNON → DYN-SYS → GAME-THEORY",
            subtitleEn = "SIGNALS → SHANNON → DYN-SYS → GAME-THEORY",
            scenarioEs = "Un lazo de control digital muestrea un tono de vibración, lo comprime en un canal ruidoso, ajusta ganancia dinámica y coordina dos controladores en competencia.",
            scenarioEn = "A digital control loop samples a vibration tone, compresses it over a noisy link, tunes loop dynamics, and coordinates two competing controllers.",
            steps = listOf(
                CapstoneStep(
                    stepIndex = 0,
                    labId = StemLabId.SIGNALS,
                    titleEs = "1. Plegamiento por aliasing",
                    titleEn = "1. Alias folding frequency",
                    formulaAnchor = "f_alias = |f − fₛ · round(f / fₛ)|",
                    briefEs = "Una vibración de f = 70 Hz se muestrea a fₛ = 100 Hz (Nyquist = 50 Hz).",
                    briefEn = "A f = 70 Hz vibration is sampled at fₛ = 100 Hz (Nyquist = 50 Hz).",
                    questionEs = "¿A qué frecuencia aparente se pliega la señal?",
                    questionEn = "To which apparent frequency does the signal fold?",
                    optionsEs = listOf(
                        "20 Hz",
                        "30 Hz",
                        "50 Hz",
                        "70 Hz"
                    ),
                    optionsEn = listOf(
                        "20 Hz",
                        "30 Hz",
                        "50 Hz",
                        "70 Hz"
                    ),
                    correctOptionIndex = 1,
                    explanationEs = "round(70/100)=1 → |70 − 100·1| = 30 Hz dentro de [0, 50] Hz.",
                    explanationEn = "round(70/100)=1 → |70 − 100·1| = 30 Hz inside [0, 50] Hz."
                ),
                CapstoneStep(
                    stepIndex = 1,
                    labId = StemLabId.SHANNON,
                    titleEs = "2. Capacidad Shannon-Hartley",
                    titleEn = "2. Shannon-Hartley capacity",
                    formulaAnchor = "C = B · log₂(1 + SNR)",
                    briefEs = "El enlace tiene ancho de banda B = 10 kHz y relación señal/ruido lineal SNR = 3.",
                    briefEn = "The link has bandwidth B = 10 kHz and linear signal-to-noise ratio SNR = 3.",
                    questionEs = "¿Cuál es el límite teórico de capacidad C sin errores?",
                    questionEn = "What is the theoretical error-free capacity C?",
                    optionsEs = listOf(
                        "10 kbps",
                        "20 kbps",
                        "30 kbps",
                        "40 kbps"
                    ),
                    optionsEn = listOf(
                        "10 kbps",
                        "20 kbps",
                        "30 kbps",
                        "40 kbps"
                    ),
                    correctOptionIndex = 1,
                    explanationEs = "C = 10 · log₂(1 + 3) = 10 · log₂(4) = 20 kbps.",
                    explanationEn = "C = 10 · log₂(1 + 3) = 10 · log₂(4) = 20 kbps."
                ),
                CapstoneStep(
                    stepIndex = 2,
                    labId = StemLabId.DYN_SYS,
                    titleEs = "3. Clasificación del equilibrio",
                    titleEn = "3. Equilibrium classification",
                    formulaAnchor = "τ = a + d, Δ = ad − bc, D = τ² − 4Δ",
                    briefEs = "El jacobiano linealizado da traza τ = −2, determinante Δ = 5 y discriminante D = −16.",
                    briefEn = "The linearized Jacobian yields trace τ = −2, determinant Δ = 5, and discriminant D = −16.",
                    questionEs = "¿Qué retrato de fase describe el equilibrio?",
                    questionEn = "Which phase portrait describes the equilibrium?",
                    optionsEs = listOf(
                        "Punto silla inestable",
                        "Espiral estable (foco atractor)",
                        "Centro neutro puramente periódico",
                        "Nodo inestable"
                    ),
                    optionsEn = listOf(
                        "Unstable saddle point",
                        "Stable spiral (attracting focus)",
                        "Neutrally periodic center",
                        "Unstable node"
                    ),
                    correctOptionIndex = 1,
                    explanationEs = "Δ > 0, τ < 0 y D < 0 implican autovalores complejos conjugados con Re(λ) = −1 < 0.",
                    explanationEn = "Δ > 0, τ < 0, and D < 0 yield complex conjugate eigenvalues with Re(λ) = −1 < 0."
                ),
                CapstoneStep(
                    stepIndex = 3,
                    labId = StemLabId.GAME_THEORY,
                    titleEs = "4. Coordinación de controladores",
                    titleEn = "4. Controller coordination",
                    formulaAnchor = "MSNE: p* iguala pagos esperados del rival",
                    briefEs = "Dos nodos eligen entre Transmitir (T) o Esperar (E). En un juego simétrico de contención 2×2, si ambos transmiten pierden −1; si uno transmite y otro espera ganan (3, 0); ambos esperan (0, 0).",
                    briefEn = "Two nodes choose Transmit (T) or Wait (E). In a symmetric contention game, (T,T) = (−1,−1), (T,E) = (3,0), (E,T) = (0,3), (E,E) = (0,0).",
                    questionEs = "¿Qué probabilidad mixta p* de Transmitir sostiene el equilibrio simétrico?",
                    questionEn = "Which mixed probability p* of Transmit sustains the symmetric equilibrium?",
                    optionsEs = listOf(
                        "p* = 0.25",
                        "p* = 0.50",
                        "p* = 0.75",
                        "p* = 1.00"
                    ),
                    optionsEn = listOf(
                        "p* = 0.25",
                        "p* = 0.50",
                        "p* = 0.75",
                        "p* = 1.00"
                    ),
                    correctOptionIndex = 2,
                    explanationEs = "Indiferencia rival: E[T] = −1·p + 3·(1−p) = 3 − 4p = E[E] = 0 ⇒ p* = 3/4 = 0.75.",
                    explanationEn = "Rival indifference: E[T] = −1·p + 3·(1−p) = 3 − 4p = E[E] = 0 ⇒ p* = 3/4 = 0.75."
                )
            )
        )
    )

    fun findById(id: String): CapstoneDossier? = dossiers.firstOrNull { it.id == id }

    fun evaluateRun(
        dossier: CapstoneDossier,
        outcomes: List<CapstoneStepOutcome>,
        completedAtMs: Long
    ): CapstoneCaseRecord {
        val byIndex = outcomes.associateBy { it.stepIndex }
        val flags = dossier.steps.map { step -> byIndex[step.stepIndex]?.correct == true }
        val correctCount = flags.count { it }
        val totalElapsed = outcomes.sumOf { it.elapsedMs.coerceAtLeast(0L) }
        return CapstoneCaseRecord(
            dossierId = dossier.id,
            completedAtMs = completedAtMs,
            stepsTotal = dossier.steps.size,
            stepsCorrect = correctCount,
            totalElapsedMs = totalElapsed,
            stepCorrectFlags = flags
        )
    }

    fun appendRecord(
        existing: List<CapstoneCaseRecord>,
        record: CapstoneCaseRecord,
        maxSize: Int = MAX_RECORDS
    ): List<CapstoneCaseRecord> {
        val safe = record.copy(
            stepsTotal = record.stepsTotal.coerceAtLeast(0),
            stepsCorrect = record.stepsCorrect.coerceIn(0, record.stepsTotal.coerceAtLeast(0)),
            totalElapsedMs = record.totalElapsedMs.coerceAtLeast(0L)
        )
        val updated = existing + safe
        return if (updated.size > maxSize) updated.takeLast(maxSize) else updated
    }

    fun summarizeAll(records: List<CapstoneCaseRecord>): Map<String, CapstoneProgressSummary> {
        val grouped = records.groupBy { it.dossierId }
        return dossiers.associate { dossier ->
            val runs = grouped[dossier.id].orEmpty()
            val bestAcc = runs.maxOfOrNull { it.accuracyPercent } ?: 0.0
            val bestTime = runs.minOfOrNull { it.totalElapsedMs }
            dossier.id to CapstoneProgressSummary(
                dossierId = dossier.id,
                attempts = runs.size,
                bestAccuracyPercent = bestAcc,
                bestElapsedMs = bestTime,
                completed = runs.isNotEmpty()
            )
        }
    }
}

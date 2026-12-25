package com.example.labs.dialectica

import kotlin.random.Random

/**
 * Pure JVM Formal Logic & Structural Fallacy Dissector engine (zero android.* imports).
 * Layer A: Exact 2^k propositional truth-table validity & counterexample solver.
 * Layer B: Curated bilingual (ES/EN) structural defect bank (28 excerpts, zero fabricated citations).
 */
sealed interface PropExpr {
    data class Var(val name: String) : PropExpr
    data class Not(val inner: PropExpr) : PropExpr
    data class And(val left: PropExpr, val right: PropExpr) : PropExpr
    data class Or(val left: PropExpr, val right: PropExpr) : PropExpr
    data class Implies(val left: PropExpr, val right: PropExpr) : PropExpr
    data class Iff(val left: PropExpr, val right: PropExpr) : PropExpr

    fun eval(env: Map<String, Boolean>): Boolean = when (this) {
        is Var -> env[name] ?: false
        is Not -> !inner.eval(env)
        is And -> left.eval(env) && right.eval(env)
        is Or -> left.eval(env) || right.eval(env)
        is Implies -> !left.eval(env) || right.eval(env)
        is Iff -> left.eval(env) == right.eval(env)
    }

    fun format(): String = when (this) {
        is Var -> name
        is Not -> "¬${wrapIfCompound(inner)}"
        is And -> "(${left.format()} ∧ ${right.format()})"
        is Or -> "(${left.format()} ∨ ${right.format()})"
        is Implies -> "(${left.format()} → ${right.format()})"
        is Iff -> "(${left.format()} ↔ ${right.format()})"
    }

    private fun wrapIfCompound(e: PropExpr): String =
        if (e is Var || e is Not) e.format() else "(${e.format()})"
}

data class FormalArgument(
    val id: String,
    val nameEs: String,
    val nameEn: String,
    val vars: List<String>,
    val premises: List<PropExpr>,
    val conclusion: PropExpr,
    val tag: DefectTag
) {
    fun name(isSpanish: Boolean): String = if (isSpanish) nameEs else nameEn
}

data class TruthRow(
    val valuation: Map<String, Boolean>,
    val premiseValues: List<Boolean>,
    val conclusionValue: Boolean,
    val isCounterexample: Boolean
)

data class ValidityResult(
    val rows: List<TruthRow>,
    val isValid: Boolean,
    val counterexampleRow: TruthRow?
)

enum class DefectTag(val labelEs: String, val labelEn: String, val isValidControl: Boolean = false) {
    VALID_ARGUMENT("Argumento Válido", "Valid Argument", isValidControl = true),
    AFFIRMING_CONSEQUENT("Afirmación del Consecuente", "Affirming the Consequent"),
    DENYING_ANTECEDENT("Negación del Antecedente", "Denying the Antecedent"),
    UNDISTRIBUTED_MIDDLE("Término Medio No Distribuido", "Undistributed Middle"),
    MOTTE_AND_BAILEY("Motte-and-Bailey", "Motte-and-Bailey"),
    GOODHARTS_LAW("Ley de Goodhart", "Goodhart's Law"),
    REVERSE_CAUSATION("Causalidad Inversa", "Reverse Causation"),
    SURVIVORSHIP_BIAS("Sesgo de Supervivencia", "Survivorship Bias"),
    BASE_RATE_NEGLECT("Negligencia de Tasa Base", "Base-Rate Neglect"),
    SIMPSONS_ERROR("Paradoja de Simpson", "Simpson's Error"),
    FALSE_DILEMMA("Falso Dilema", "False Dilemma"),
    EQUIVOCATION("Equivocación", "Equivocation"),
    POST_HOC("Post Hoc", "Post Hoc"),
    PETITIO_PRINCIPII("Petición de Principio", "Petitio Principii");

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
}

data class DialecticaExcerpt(
    val id: String,
    val domainEs: String,
    val domainEn: String,
    val textEs: String,
    val textEn: String,
    val defectTag: DefectTag,
    val refutationEs: String,
    val refutationEn: String
) {
    val isValid: Boolean get() = defectTag.isValidControl
    fun text(isSpanish: Boolean): String = if (isSpanish) textEs else textEn
    fun domain(isSpanish: Boolean): String = if (isSpanish) domainEs else domainEn
    fun refutation(isSpanish: Boolean): String = if (isSpanish) refutationEs else refutationEn
}

data class DialecticaExamProblem(
    val id: String,
    val excerpt: DialecticaExcerpt,
    val formalArgument: FormalArgument?,
    val conceptTag: String,
    val distractorTags: List<DefectTag>
) {
    val isCorrectValid: Boolean get() = excerpt.isValid
}

object DialecticaEngine {

    private val P = PropExpr.Var("P")
    private val Q = PropExpr.Var("Q")
    private val R = PropExpr.Var("R")

    val FORMAL_PRESETS: List<FormalArgument> = listOf(
        FormalArgument(
            "mp", "Modus Ponens", "Modus Ponens",
            listOf("P", "Q"),
            listOf(PropExpr.Implies(P, Q), P),
            Q,
            DefectTag.VALID_ARGUMENT
        ),
        FormalArgument(
            "mt", "Modus Tollens", "Modus Tollens",
            listOf("P", "Q"),
            listOf(PropExpr.Implies(P, Q), PropExpr.Not(Q)),
            PropExpr.Not(P),
            DefectTag.VALID_ARGUMENT
        ),
        FormalArgument(
            "ds", "Silogismo Disyuntivo", "Disjunctive Syllogism",
            listOf("P", "Q"),
            listOf(PropExpr.Or(P, Q), PropExpr.Not(P)),
            Q,
            DefectTag.VALID_ARGUMENT
        ),
        FormalArgument(
            "hs", "Silogismo Hipotético", "Hypothetical Syllogism",
            listOf("P", "Q", "R"),
            listOf(PropExpr.Implies(P, Q), PropExpr.Implies(Q, R)),
            PropExpr.Implies(P, R),
            DefectTag.VALID_ARGUMENT
        ),
        FormalArgument(
            "ac", "Afirmación del Consecuente", "Affirming the Consequent",
            listOf("P", "Q"),
            listOf(PropExpr.Implies(P, Q), Q),
            P,
            DefectTag.AFFIRMING_CONSEQUENT
        ),
        FormalArgument(
            "da", "Negación del Antecedente", "Denying the Antecedent",
            listOf("P", "Q"),
            listOf(PropExpr.Implies(P, Q), PropExpr.Not(P)),
            PropExpr.Not(Q),
            DefectTag.DENYING_ANTECEDENT
        ),
        FormalArgument(
            "um", "Medio No Distribuido", "Undistributed Middle",
            listOf("P", "Q", "R"),
            listOf(PropExpr.Implies(P, R), PropExpr.Implies(Q, R)),
            PropExpr.Implies(P, Q),
            DefectTag.UNDISTRIBUTED_MIDDLE
        )
    )

    fun solveValidity(arg: FormalArgument): ValidityResult {
        val k = arg.vars.size.coerceIn(1, 4)
        val totalRows = 1 shl k
        val rows = ArrayList<TruthRow>(totalRows)
        var counterexample: TruthRow? = null

        for (mask in 0 until totalRows) {
            val env = LinkedHashMap<String, Boolean>(k)
            for (bit in 0 until k) {
                env[arg.vars[bit]] = ((mask shr (k - 1 - bit)) and 1) == 1
            }
            val premVals = arg.premises.map { it.eval(env) }
            val concVal = arg.conclusion.eval(env)
            val isCe = premVals.all { it } && !concVal
            val row = TruthRow(env, premVals, concVal, isCe)
            rows.add(row)
            if (isCe && counterexample == null) counterexample = row
        }
        return ValidityResult(rows = rows, isValid = counterexample == null, counterexampleRow = counterexample)
    }

    /** Curated bilingual bank: 28 crisp excerpts across 13 tags (zero fabricated citations). */
    val EXCERPT_BANK: List<DialecticaExcerpt> = listOf(
        DialecticaExcerpt(
            "ex_01", "Legal", "Legal",
            "Si el acusado estuvo en la ciudad, las cámaras del peaje registran su placa. Las cámaras registran su placa; por tanto, estuvo en la ciudad esa noche.",
            "If the defendant drove into town, toll cameras log the plate. Toll cameras logged the plate; therefore the defendant personally drove into town.",
            DefectTag.AFFIRMING_CONSEQUENT,
            "P→Q y Q no implica P: otra persona pudo usar el vehículo.",
            "P→Q and Q do not entail P: another driver could use the car."
        ),
        DialecticaExcerpt(
            "ex_02", "Empírico", "Empirical",
            "Si un modelo memoriza el set de prueba, logra 99% de exactitud. Este modelo alcanzó 99% de exactitud; por tanto, memorizó el set de prueba.",
            "If a model memorizes the test set, it hits 99% accuracy. This model hit 99% accuracy; hence it memorized the test set.",
            DefectTag.AFFIRMING_CONSEQUENT,
            "Alta exactitud puede provenir de buena generalización, no solo de fuga.",
            "High accuracy can arise from genuine generalization, not solely leakage."
        ),
        DialecticaExcerpt(
            "ex_03", "Política", "Policy",
            "Si aprobamos el subsidio, el empleo local sube. No aprobamos el subsidio; por consiguiente, el empleo local no subirá.",
            "If we pass the subsidy, local employment rises. We did not pass the subsidy; therefore local employment will not rise.",
            DefectTag.DENYING_ANTECEDENT,
            "P→Q y ¬P no implica ¬Q: otros factores pueden elevar el empleo.",
            "P→Q and ¬P do not entail ¬Q: other drivers may still raise employment."
        ),
        DialecticaExcerpt(
            "ex_04", "Estrategia", "Strategy",
            "Si lanzamos la función en marzo, crecemos 20%. Retrasamos el lanzamiento a abril; así que no creceremos 20%.",
            "If we ship in March, revenue grows 20%. We delayed to April; therefore revenue will not grow 20%.",
            DefectTag.DENYING_ANTECEDENT,
            "La condición es suficiente, no necesaria para crecer 20%.",
            "Shipping in March was framed as sufficient, not necessary, for growth."
        ),
        DialecticaExcerpt(
            "ex_05", "Política", "Policy",
            "Al defender la propuesta afirman que 'solo piden transparencia mínima'; en el decreto exigen aprobar previamente todo gasto sin límite de plazo.",
            "Under criticism they claim they 'merely seek basic transparency'; in practice the draft grants indefinite veto power over every budget line.",
            DefectTag.MOTTE_AND_BAILEY,
            "Alterna entre una postura fuerte indefendible (bailey) y una trivial (motte).",
            "Retreats from a sweeping claim (bailey) to a trivially defensible one (motte)."
        ),
        DialecticaExcerpt(
            "ex_06", "Estrategia", "Strategy",
            "Proponen 'rediseñar toda la cultura de incentivos', pero al cuestionarlos responden que solo piden 'que la gente sea amable en reuniones'.",
            "The memo demands 'replacing market pricing with pure altruism,' yet defends it by saying 'we only want teams to be polite in meetings.'",
            DefectTag.MOTTE_AND_BAILEY,
            "Reemplaza la tesis controvertida por un truismo incontestable.",
            "Substitutes an uncontroversial truism to shield a sweeping claim."
        ),
        DialecticaExcerpt(
            "ex_07", "Gestión", "Management",
            "Al premiar solo el número de tickets cerrados, el equipo dividió cada incidente en cinco tickets diminutos y la resolución real empeoró.",
            "Once bonuses tied strictly to closed ticket count, engineers split single bugs into five micro-tickets and real outage duration worsened.",
            DefectTag.GOODHARTS_LAW,
            "Cuando una métrica se vuelve objetivo, deja de medir el fenómeno real.",
            "When a measure becomes a target, it ceases to be a reliable measure."
        ),
        DialecticaExcerpt(
            "ex_08", "Educación", "Education",
            "Las escuelas optimizaron el puntaje del examen estandarizado memorizando plantillas y perdieron comprensión lectora transferible.",
            "Districts drilled exclusively for standardized test phrasing, raising scores while reducing transferable reading comprehension.",
            DefectTag.GOODHARTS_LAW,
            "Optimizar el proxy rompe su correlación con la competencia real.",
            "Gaming the proxy breaks its link to the underlying competence."
        ),
        DialecticaExcerpt(
            "ex_09", "Empírico", "Empirical",
            "Las ciudades con más oficiales de policía reportan más delitos registrados; concluyen que contratar policía provoca delincuencia.",
            "Cities with more police officers report higher crime counts; the brief concludes that hiring police causes crime.",
            DefectTag.REVERSE_CAUSATION,
            "El crimen elevado impulsa el despliegue policial (dirección opuesta).",
            "Higher crime triggers more police deployment rather than vice versa."
        ),
        DialecticaExcerpt(
            "ex_10", "Salud Pública", "Public Health",
            "Quienes toman analgésicos con frecuencia reportan más dolor de cabeza; el texto concluye que los analgésicos causan el dolor inicial.",
            "People taking pain relievers daily report more headaches; the article concludes the pills caused the initial pain.",
            DefectTag.REVERSE_CAUSATION,
            "La causalidad corre al revés: el dolor motiva el uso del fármaco.",
            "Causality runs from the symptom to medication intake (confounding by indication)."
        ),
        DialecticaExcerpt(
            "ex_11", "Estrategia", "Strategy",
            "Entrevistamos a diez fundadores exitosos y todos abandonaron la universidad; por ende, abandonar la universidad maximiza el éxito.",
            "We surveyed ten billion-dollar founders and most dropped out; thus dropping out raises startup success odds.",
            DefectTag.SURVIVORSHIP_BIAS,
            "Ignora a la enorme cohorte que abandonó y fracasó (denominador invisible).",
            "Omits the far larger cohort who dropped out and failed."
        ),
        DialecticaExcerpt(
            "ex_12", "Ingeniería", "Engineering",
            "Reforzaremos el blindaje solo en las zonas con más impactos de bala en los aviones que regresaron intactos a la base.",
            "Reinforce armor only where returning aircraft show the densest bullet holes, ignoring missing aircraft.",
            DefectTag.SURVIVORSHIP_BIAS,
            "Las zonas sin impactos en sobrevivientes son las que derribaron a los perdidos.",
            "Undamaged areas on survivors correspond to fatal hits on lost aircraft."
        ),
        DialecticaExcerpt(
            "ex_13", "Empírico", "Empirical",
            "Una prueba falla solo 2% en casos sanos, pero la condición ocurre en 0.5% de la población. Si da positivo, dicen que la probabilidad real es 98%.",
            "A test has 2% false positives for a condition with 0.5% prevalence. A positive alert is declared '98% certain.'",
            DefectTag.BASE_RATE_NEGLECT,
            "Ignora la prevalencia baja: la mayoría de positivos serán falsos positivos.",
            "Ignores low prior prevalence: false positives outnumber true positives."
        ),
        DialecticaExcerpt(
            "ex_14", "Legal", "Legal",
            "El perfil genético coincide en 1 de cada 1000 personas; como es raro, concluyen que la probabilidad de inocencia es solo 0.1%.",
            "A partial marker matches 1 in 1,000 people; without checking suspect pool size, the brief claims guilt probability is 99.9%.",
            DefectTag.BASE_RATE_NEGLECT,
            "Confunde P(match|inocente) con P(inocente|match) ignorando la tasa base.",
            "Conflates P(match|innocent) with P(innocent|match), ignoring pool prior."
        ),
        DialecticaExcerpt(
            "ex_15", "Empírico", "Empirical",
            "El tratamiento A supera a B en casos leves y en casos graves por separado, pero en el agregado B parece mejor porque trató casi solo casos leves.",
            "Treatment A outperforms B within mild cases and within severe cases separately, yet B wins overall because B mostly got mild cases.",
            DefectTag.SIMPSONS_ERROR,
            "La tendencia se invierte al agregar sin controlar la variable de severidad.",
            "Confounded pooling reverses subgroup ordering (Simpson's Paradox)."
        ),
        DialecticaExcerpt(
            "ex_16", "Política", "Policy",
            "La tasa global de admisión favorece al grupo X, aunque en cada facultad individual el grupo Y tiene igual o mayor tasa de aceptación.",
            "Aggregate admission rates appear lower for Group Y, even though every individual department admits Group Y at equal or higher rates.",
            DefectTag.SIMPSONS_ERROR,
            "La mezcla de solicitudes por dificultad de facultad genera la inversión agregada.",
            "Application distribution across selective departments reverses aggregate rates."
        ),
        DialecticaExcerpt(
            "ex_17", "Política", "Policy",
            "O recortamos hoy toda inversión en infraestructura o caeremos en bancarrota total mañana. No hay otra opción posible.",
            "Either we halt all infrastructure spending today or the city collapses into insolvency tomorrow. No middle path exists.",
            DefectTag.FALSE_DILEMMA,
            "Excluye artificialmente recortes graduales, deuda escalonada o eficiencia.",
            "Excludes feasible intermediate budgets, staging, or revenue adjustments."
        ),
        DialecticaExcerpt(
            "ex_18", "Estrategia", "Strategy",
            "Si no duplicas la jornada laboral de inmediato, demuestras que no quieres competir por el liderazgo del sector.",
            "Either you double weekly working hours immediately, or you accept total irrelevance in the market.",
            DefectTag.FALSE_DILEMMA,
            "Presenta dos extremos falsos omitiendo automatización o foco estratégico.",
            "Presents two extremes while omitting focus, leverage, or automation."
        ),
        DialecticaExcerpt(
            "ex_19", "Legal", "Legal",
            "La norma exige un trato justo; la justicia equivale a resultados idénticos; por tanto, cualquier diferencia de resultados prueba discriminación ilegal.",
            "The law requires fair treatment; fairness means equal outcomes; therefore any outcome difference proves unlawful bias.",
            DefectTag.EQUIVOCATION,
            "Cambia silenciosamente el significado de 'justo' entre premisas.",
            "Shifts the key term's definition midway through the syllogism."
        ),
        DialecticaExcerpt(
            "ex_20", "Empírico", "Empirical",
            "La teoría afirma que 'la ley' gobierna los cuerpos; pero como toda ley requiere un legislador, el universo necesita un congreso.",
            "Physics speaks of 'laws' of motion; every law requires a courtroom enforcer; hence physics requires a judiciary.",
            DefectTag.EQUIVOCATION,
            "Desliza 'ley' desde regularidad descriptiva hacia norma jurídica.",
            "Equivocates between descriptive regularity and statutory decree."
        ),
        DialecticaExcerpt(
            "ex_21", "Estrategia", "Strategy",
            "Cambiamos el color del botón a azul y el martes las ventas subieron 15%; sin duda el tono azul provocó el salto.",
            "We renamed the newsletter on Monday and renewals rose 12% on Tuesday; obviously the new title drove every renewal.",
            DefectTag.POST_HOC,
            "Secuencia temporal por sí sola no prueba causalidad ni descarta estacionalidad.",
            "Temporal precedence alone ignores confounding events and base trends."
        ),
        DialecticaExcerpt(
            "ex_22", "Empírico", "Empirical",
            "Tras instalar paneles decorativos en la fachada, el consumo eléctrico bajó en otoño; luego la pintura ahorra energía.",
            "After painting the office lobby green, heating bills fell in May; therefore green paint lowers thermal loss.",
            DefectTag.POST_HOC,
            "Ignora la variación climática estacional ocurrida al mismo tiempo.",
            "Attributes seasonal temperature shift solely to an antecedent event."
        ),
        DialecticaExcerpt(
            "ex_23", "Política", "Policy",
            "El nuevo reglamento es justo porque garantiza justicia absoluta, y sabemos que garantiza justicia porque es un reglamento justo.",
            "This archive is completely reliable because it never contains errors, which we know since every reliable archive is error-free.",
            DefectTag.PETITIO_PRINCIPII,
            "La conclusión repite la premisa en forma circular sin evidencia externa.",
            "Assumes the disputed conclusion directly inside the supporting premise."
        ),
        DialecticaExcerpt(
            "ex_24", "Legal", "Legal",
            "El testigo siempre dice la verdad porque su testimonio es verdadero, lo cual se prueba porque él nunca miente.",
            "The appraisal is unbiased because the appraiser is impartial, and we know he is impartial because his appraisals show no bias.",
            DefectTag.PETITIO_PRINCIPII,
            "Razonamiento circular: no aporta base independiente para la fiabilidad.",
            "Circular premise-conclusion loop lacking independent justification."
        ),
        // 4 Steel-man VALID controls
        DialecticaExcerpt(
            "ex_25", "Ingeniería", "Engineering",
            "Si el bus CAN supera 80% de carga, se disparan alertas de timeout. No se disparó ninguna alerta de timeout; por lo tanto, el bus no superó 80% de carga.",
            "If the CAN bus exceeds 80% load, timeout alerts fire. No timeout alerts fired; therefore the bus did not exceed 80% load.",
            DefectTag.VALID_ARGUMENT,
            "Modus Tollens válido: (P→Q, ¬Q ⊢ ¬P) no admite contraejemplo.",
            "Valid Modus Tollens: (P→Q, ¬Q ⊢ ¬P) has zero counterexample rows."
        ),
        DialecticaExcerpt(
            "ex_26", "Legal", "Legal",
            "El contrato exige firma digital o entrega notarial. Se acreditó que no hubo entrega notarial; por lo tanto, se requiere firma digital válida.",
            "The statute requires either digital filing or notarized delivery. No notarized delivery occurred; hence valid digital filing is required.",
            DefectTag.VALID_ARGUMENT,
            "Silogismo disyuntivo válido: (P∨Q, ¬P ⊢ Q).",
            "Valid Disjunctive Syllogism: (P∨Q, ¬P ⊢ Q)."
        ),
        DialecticaExcerpt(
            "ex_27", "Empírico", "Empirical",
            "Si el reactivo se oxida, la absorbancia cae. Si la absorbancia cae, la curva se desplaza a la izquierda. Luego, si se oxida, la curva se desplaza.",
            "If the reagent oxidizes, absorbance drops. If absorbance drops, the peak shifts left. Therefore if it oxidizes, the peak shifts left.",
            DefectTag.VALID_ARGUMENT,
            "Silogismo hipotético válido: (P→Q, Q→R ⊢ P→R).",
            "Valid Hypothetical Syllogism: (P→Q, Q→R ⊢ P→R)."
        ),
        DialecticaExcerpt(
            "ex_28", "Estrategia", "Strategy",
            "Si la latencia p99 supera 200 ms, activamos failover automático. La latencia p99 alcanzó 260 ms; por consiguiente, activamos failover automático.",
            "If p99 latency exceeds 200 ms, automatic failover triggers. Measured p99 hit 260 ms; therefore automatic failover triggers.",
            DefectTag.VALID_ARGUMENT,
            "Modus Ponens válido: (P→Q, P ⊢ Q).",
            "Valid Modus Ponens: (P→Q, P ⊢ Q)."
        )
    )

    fun generateExamSet(
        count: Int = 5,
        seed: Long = System.currentTimeMillis()
    ): List<DialecticaExamProblem> {
        val rng = Random(seed)
        val pool = EXCERPT_BANK.shuffled(rng)
        // Ensure at least one valid control excerpt appears in every exam set.
        val picked = pool.take(count).toMutableList()
        if (picked.none { it.isValid }) {
            val ctrl = EXCERPT_BANK.filter { it.isValid }[rng.nextInt(4)]
            if (picked.isNotEmpty()) picked[picked.lastIndex] = ctrl
        }
        picked.shuffle(rng)

        return picked.mapIndexed { idx, ex ->
            val formal = when (ex.defectTag) {
                DefectTag.AFFIRMING_CONSEQUENT -> FORMAL_PRESETS.first { it.id == "ac" }
                DefectTag.DENYING_ANTECEDENT -> FORMAL_PRESETS.first { it.id == "da" }
                DefectTag.VALID_ARGUMENT -> FORMAL_PRESETS.firstOrNull { ex.refutationEn.contains(it.nameEn) }
                else -> null
            }
            val distractors = DefectTag.entries
                .filter { it != ex.defectTag }
                .shuffled(rng)
                .take(2)
            DialecticaExamProblem(
                id = "dial_ex_${idx}_$seed",
                excerpt = ex,
                formalArgument = formal,
                conceptTag = ex.defectTag.name.lowercase(),
                distractorTags = distractors
            )
        }
    }
}

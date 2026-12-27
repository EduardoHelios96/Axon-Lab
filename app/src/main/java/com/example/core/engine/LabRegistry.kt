package com.example.core.engine

/**
 * Single registration file for all 6 AXON-LAB cognitive modules.
 * Adding a new module requires implementing CognitiveGameModule and adding 1 line below.
 */
object LabRegistry {

    const val ID_DUAL_N_BACK = "dual_n_back"
    const val ID_SPATIAL_N_BACK = ID_DUAL_N_BACK
    const val ID_FLANKER_STROOP = "flanker_stroop"
    const val ID_SPEED_SCAN = "speed_scan"
    const val ID_QUANT_PULSE = "quant_pulse"
    const val ID_TASK_SWITCH = "task_switch"
    const val ID_CORSI_SPAN = "corsi_span"

    val modules: List<CognitiveGameModule> = listOf(
        SpatialNBackModuleSpec,
        FlankerStroopModuleSpec,
        SpeedScanModuleSpec,
        QuantPulseModuleSpec,
        TaskSwitchModuleSpec,
        CorsiSpanModuleSpec
    )

    fun findById(id: String): CognitiveGameModule? = modules.firstOrNull { it.id == id }
}

private object SpatialNBackModuleSpec : CognitiveGameModule {
    override val id = LabRegistry.ID_SPATIAL_N_BACK
    override val domain = CognitiveDomain.WORKING_MEMORY
    override val name = BilingualText("N-Back Espacial", "Spatial N-Back")
    override val subtitle = BilingualText(
        "Matriz 3×3 con actualización ejecutiva continua (N atrás)",
        "3×3 matrix continuous executive updating (N-back)"
    )
    override val protocolTag = "WM-SNBACK"
    override val cognitiveFunction = BilingualText(
        "Actualización ejecutiva continua de posiciones en memoria de trabajo, mantenimiento activo y resolución de interferencia (distractores N±1), distinta del almacenamiento serial pasivo (Corsi-Span).",
        "Continuous executive updating of spatial locations in working memory, active maintenance, and interference resolution (N±1 lures), distinct from passive serial storage (Corsi-Span)."
    )
    override val neuralSubstrate = BilingualText(
        "Corteza prefrontal dorsolateral bilateral (dlPFC, BA 9/46) y red frontoparietal de control ejecutivo (Owen et al., 2005; Wager & Smith, 2003).",
        "Bilateral dorsolateral prefrontal cortex (dlPFC, BA 9/46) and frontoparietal executive control network (Owen et al., 2005; Wager & Smith, 2003)."
    )
    override val evidenceLevel = BilingualText(
        "Sólida en mejora de actualización ejecutiva visoespacial y control de interferencia (transferencia cercana). La transferencia lejana a inteligencia fluida general (Jaeggi et al., 2008) sigue en debate empírico.",
        "Strong for near transfer in visuospatial executive updating and interference control. Far transfer to general fluid intelligence (Jaeggi et al., 2008) remains under empirical debate."
    )
    override val recommendedDurationSec = 60
    override val defaultDifficulty = ModuleDifficultyState(
        moduleId = id,
        level = 2,
        nBack = 2,
        stimIntervalMs = 2400
    )
    override val tutorialSteps = listOf(
        BilingualText(
            "Observa la celda iluminada en la matriz 3×3 (100% visual, sin audio).",
            "Watch the illuminated cell on the 3×3 matrix (100% visual, zero audio)."
        ),
        BilingualText(
            "Pulsa COINCIDE solo si coincide exactamente con la posición de hace N pasos.",
            "Tap MATCH only if it matches the exact cell from N steps back."
        ),
        BilingualText(
            "Ignora distractores N±1 y falsas alarmas: ≥80% sube N; <50% baja N.",
            "Resist N±1 lures and false alarms: ≥80% raises N; <50% lowers N."
        )
    )

    override fun adaptDifficulty(current: ModuleDifficultyState, result: SessionResult): ModuleDifficultyState {
        return AdaptiveDifficultyEngine.adaptDualNBack(current, result.accuracyPercent)
    }
}

private object FlankerStroopModuleSpec : CognitiveGameModule {
    override val id = LabRegistry.ID_FLANKER_STROOP
    override val domain = CognitiveDomain.INHIBITORY_CONTROL
    override val name = BilingualText("Flanker / Stroop", "Flanker / Stroop")
    override val subtitle = BilingualText(
        "Flechas en conflicto y palabra-color",
        "Conflicting arrows and color-word interference"
    )
    override val protocolTag = "INH-EF/ST"
    override val cognitiveFunction = BilingualText(
        "Control inhibitorio, supresión de distractores y resolución de conflicto.",
        "Inhibitory control, distractor suppression, and conflict resolution."
    )
    override val neuralSubstrate = BilingualText(
        "Corteza cingulada anterior dorsal (dACC) y corteza prefrontal dorsolateral.",
        "Dorsal anterior cingulate cortex (dACC) and dorsolateral prefrontal cortex."
    )
    override val evidenceLevel = BilingualText(
        "Paradigmas clásicos ampliamente replicados en psicometría experimental para medir efecto interferencia (ms).",
        "Classic paradigms widely replicated in experimental psychology for measuring interference cost (ms)."
    )
    override val recommendedDurationSec = 60
    override val defaultDifficulty = ModuleDifficultyState(moduleId = id, level = 1)
    override val tutorialSteps = listOf(
        BilingualText(
            "En Flanker: responde solo a la dirección de la flecha CENTRAL.",
            "In Flanker: respond only to the direction of the CENTER arrow."
        ),
        BilingualText(
            "En Stroop: pulsa el COLOR de la tinta, ignorando el texto escrito.",
            "In Stroop: tap the INK color, ignoring the written word."
        ),
        BilingualText(
            "Compara tu tiempo congruente vs. incongruente (brecha Δ ms).",
            "Track congruent vs. incongruent reaction time (Δ ms gap)."
        )
    )

    override fun adaptDifficulty(current: ModuleDifficultyState, result: SessionResult): ModuleDifficultyState {
        return AdaptiveDifficultyEngine.adaptStandardLevel(
            current = current,
            accuracyPercent = result.accuracyPercent,
            meanReactionMs = result.meanReactionMs,
            fastThresholdMs = 950
        )
    }
}

private object SpeedScanModuleSpec : CognitiveGameModule {
    override val id = LabRegistry.ID_SPEED_SCAN
    override val domain = CognitiveDomain.PROCESSING_SPEED
    override val name = BilingualText("Speed Scan", "Speed Scan")
    override val subtitle = BilingualText(
        "Atención dividida central + periferia (UFOV)",
        "Central + peripheral divided attention (UFOV)"
    )
    override val protocolTag = "SPD-UFOV"
    override val cognitiveFunction = BilingualText(
        "Velocidad de procesamiento visual y amplitud del campo de visión útil.",
        "Visual processing speed and useful field of view breadth."
    )
    override val neuralSubstrate = BilingualText(
        "Red dorsal parieto-occipital, colículo superior y corteza visual extraestriada.",
        "Dorsal parieto-occipital network, superior colliculus, and extrastriate visual cortex."
    )
    override val evidenceLevel = BilingualText(
        "Respaldado por literatura del paradigma UFOV / estudio ACTIVE para rapidez visual y atención dividida.",
        "Supported by UFOV / ACTIVE study literature for visual speed and divided attention."
    )
    override val recommendedDurationSec = 60
    override val defaultDifficulty = ModuleDifficultyState(
        moduleId = id,
        level = 3,
        exposureMs = 420
    )
    override val tutorialSteps = listOf(
        BilingualText(
            "Fija la mirada en el centro antes de cada destello breve.",
            "Keep your gaze centered before each brief flash."
        ),
        BilingualText(
            "Paso 1: elige qué símbolo apareció en el centro.",
            "Step 1: select which symbol appeared in the center."
        ),
        BilingualText(
            "Paso 2: indica el sector periférico donde apareció el pulso.",
            "Step 2: tap the peripheral sector where the pulse flashed."
        )
    )

    override fun adaptDifficulty(current: ModuleDifficultyState, result: SessionResult): ModuleDifficultyState {
        return AdaptiveDifficultyEngine.adaptSpeedScan(current, result.accuracyPercent)
    }
}

private object QuantPulseModuleSpec : CognitiveGameModule {
    override val id = LabRegistry.ID_QUANT_PULSE
    override val domain = CognitiveDomain.NUMERICAL_AGILITY
    override val name = BilingualText("Quant-Pulse", "Quant-Pulse")
    override val subtitle = BilingualText(
        "Porcentajes, descuentos y estimación ágil",
        "Percentages, discounts, and rapid estimation"
    )
    override val protocolTag = "QNT-EST"
    override val cognitiveFunction = BilingualText(
        "Sentido numérico aproximado, aritmética mental y toma de decisiones rápida.",
        "Approximate number sense, mental arithmetic, and rapid quantitative judgment."
    )
    override val neuralSubstrate = BilingualText(
        "Surco intraparietal bilateral (IPS) y giro angular en interacción prefrontal.",
        "Bilateral intraparietal sulcus (IPS) and angular gyrus with prefrontal control."
    )
    override val evidenceLevel = BilingualText(
        "Alta transferencia práctica cotidiana en estimación y cálculo funcional; no incrementa CI general por sí solo.",
        "Strong practical everyday transfer for estimation and functional math; does not raise general IQ alone."
    )
    override val recommendedDurationSec = 75
    override val defaultDifficulty = ModuleDifficultyState(moduleId = id, level = 1)
    override val tutorialSteps = listOf(
        BilingualText(
            "Resuelve porcentajes, fracciones, descuentos y estimaciones ágiles.",
            "Solve percentages, fractions, discounts, and rapid estimates."
        ),
        BilingualText(
            "Usa atajos mentales (10%, 5%, mitades) para ganar velocidad.",
            "Use mental shortcuts (10%, 5%, halves) for rapid responses."
        ),
        BilingualText(
            "Cada error muestra una pista y recta numérica de magnitud.",
            "Every miss shows a shortcut tip and visual magnitude line."
        )
    )

    override fun adaptDifficulty(current: ModuleDifficultyState, result: SessionResult): ModuleDifficultyState {
        return AdaptiveDifficultyEngine.adaptStandardLevel(
            current = current,
            accuracyPercent = result.accuracyPercent,
            meanReactionMs = result.meanReactionMs,
            fastThresholdMs = 4500
        )
    }
}

private object TaskSwitchModuleSpec : CognitiveGameModule {
    override val id = LabRegistry.ID_TASK_SWITCH
    override val domain = CognitiveDomain.COGNITIVE_FLEXIBILITY
    override val name = BilingualText("Task-Switch", "Task-Switch")
    override val subtitle = BilingualText(
        "Cambio de reglas y coste cognitivo (ms)",
        "Rule set-shifting and switch cost (ms)"
    )
    override val protocolTag = "SWI-SHIFT"
    override val cognitiveFunction = BilingualText(
        "Flexibilidad cognitiva, cambio de tarea (set-shifting) y reconfiguración de reglas.",
        "Cognitive flexibility, task switching (set-shifting), and rule reconfiguration."
    )
    override val neuralSubstrate = BilingualText(
        "Corteza prefrontal ventrolateral (vlPFC / IFJ) y área motora suplementaria.",
        "Ventrolateral prefrontal cortex (vlPFC / IFJ) and supplementary motor area."
    )
    override val evidenceLevel = BilingualText(
        "Paradigma clásico de Rogers & Monsell para cuantificar el coste de cambio (Switch Cost ms) con alta fiabilidad.",
        "Classic Rogers & Monsell paradigm reliably quantifying task switch cost (ms) in experimental research."
    )
    override val recommendedDurationSec = 60
    override val defaultDifficulty = ModuleDifficultyState(moduleId = id, level = 1)
    override val tutorialSteps = listOf(
        BilingualText(
            "Observa la etiqueta superior: cambia entre COLOR/FORMA o PAR/VOCAL.",
            "Watch the top cue: switches between COLOR/SHAPE or PARITY/VOWEL."
        ),
        BilingualText(
            "Cuando el borde se ilumina en violeta/ámbar, la regla acaba de cambiar.",
            "When the border flashes amber/violet, the active rule just switched."
        ),
        BilingualText(
            "Medimos precisión y Switch Cost = RT(cambio) − RT(repetición).",
            "We measure accuracy and Switch Cost = RT(switch) − RT(repeat)."
        )
    )

    override fun adaptDifficulty(current: ModuleDifficultyState, result: SessionResult): ModuleDifficultyState {
        return AdaptiveDifficultyEngine.adaptStandardLevel(
            current = current,
            accuracyPercent = result.accuracyPercent,
            meanReactionMs = result.meanReactionMs,
            fastThresholdMs = 1100
        )
    }
}

private object CorsiSpanModuleSpec : CognitiveGameModule {
    override val id = LabRegistry.ID_CORSI_SPAN
    override val domain = CognitiveDomain.VISUOSPATIAL_MEMORY
    override val name = BilingualText("Corsi-Span", "Corsi-Span")
    override val subtitle = BilingualText(
        "Secuencia de 9 bloques espaciales (directo/inverso)",
        "9-block spatial sequence (forward/backward)"
    )
    override val protocolTag = "VIS-CORSI"
    override val cognitiveFunction = BilingualText(
        "Memoria de trabajo visoespacial, codificación secuencial y mapa espacial.",
        "Visuospatial working memory, sequential encoding, and spatial sketching."
    )
    override val neuralSubstrate = BilingualText(
        "Corteza parietal posterior derecha, surco intraparietal y corteza premotora.",
        "Right posterior parietal cortex, intraparietal sulcus, and premotor cortex."
    )
    override val evidenceLevel = BilingualText(
        "Tarea neuropsicológica estándar (Corsi, 1972) con sólida evidencia para transferencia cercana en memoria espacial.",
        "Standard neuropsychological task (Corsi, 1972) with strong evidence for near transfer in spatial span."
    )
    override val recommendedDurationSec = 75
    override val defaultDifficulty = ModuleDifficultyState(
        moduleId = id,
        level = 3,
        corsiSpan = 3
    )
    override val tutorialSteps = listOf(
        BilingualText(
            "Memoriza el orden en que se iluminan los bloques en el espacio.",
            "Memorize the order in which the scattered blocks light up."
        ),
        BilingualText(
            "Reproduce la secuencia (o en orden inverso en niveles altos).",
            "Tap the sequence back (or in reverse order at higher levels)."
        ),
        BilingualText(
            "2 aciertos seguidos suben el span (+1); 2 fallos lo reducen (−1).",
            "2 consecutive hits raise span (+1); 2 misses lower span (−1)."
        )
    )

    override fun adaptDifficulty(current: ModuleDifficultyState, result: SessionResult): ModuleDifficultyState {
        val nextSpan = result.endLevel.coerceIn(
            AdaptiveDifficultyEngine.CORSI_MIN_SPAN,
            AdaptiveDifficultyEngine.CORSI_MAX_SPAN
        )
        return current.copy(corsiSpan = nextSpan, level = nextSpan)
    }
}

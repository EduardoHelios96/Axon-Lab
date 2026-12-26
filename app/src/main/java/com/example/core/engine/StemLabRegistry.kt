package com.example.core.engine

/**
 * Isolated registry for future STEM practice labs (Physics, Logic, Chemistry).
 * Strictly excluded from the Global AXON cognitive EMA index.
 */
data class StemLabSpec(
    val id: String,
    val code: String,
    val title: BilingualText,
    val description: BilingualText,
    val accentHex: Long,
    val statusLabel: BilingualText
)

object StemLabRegistry {
    const val ID_OPTIK = "stem_optik_0"
    const val ID_MATRIX = "stem_matrix_gen"
    const val ID_STOICH = "stem_stoich_lab"
    const val ID_TRUSS = "stem_truss_2d"
    const val ID_BAYES = "stem_bayes_lab"
    const val ID_GAME_THEORY = "stem_game_theory"
    const val ID_PHYSIO = "stem_physio_lab"
    const val ID_ACH = "stem_ach_deduce"
    const val ID_DIALECTICA = "stem_dialectica"
    const val ID_FERMI = "stem_fermi_bench"
    const val ID_SHANNON = "stem_shannon_lab"
    const val ID_GRAPH = "stem_graph_lab"
    const val ID_DYN_SYS = "stem_dyn_sys"
    const val ID_SIGNALS = "stem_signals_lab"

    val labs: List<StemLabSpec> = listOf(
        StemLabSpec(ID_OPTIK, "OPTIK-0", BilingualText("Óptica Geométrica", "Geometric Optics"), BilingualText("Reflexión, Ley de Snell y Reflexión Total Interna (TIR).", "Reflection, Snell's Law, and Total Internal Reflection (TIR)."), 0xFFFBBF24, BilingualText("Activo · v0.7", "Live · v0.7")),
        StemLabSpec(ID_MATRIX, "MATRIX-GEN", BilingualText("Álgebra Lineal 2D", "2D Linear Algebra"), BilingualText("Transformaciones 2×2, det(A), inversa y autovalores reales.", "2×2 transforms, det(A), inverse, and real eigenvalues."), 0xFF38BDF8, BilingualText("Activo · v0.7", "Live · v0.7")),
        StemLabSpec(ID_STOICH, "STOICH-LAB", BilingualText("Estequiometría Exacta", "Exact Stoichiometry"), BilingualText("22 reacciones, paréntesis anidados, conservación y MCD.", "22 reactions, nested groups, conservation, and GCD check."), 0xFF34D399, BilingualText("Activo · v0.7", "Live · v0.7")),
        StemLabSpec(ID_TRUSS, "TRUSS-2D", BilingualText("Estática y Cerchas", "Statics & Trusses"), BilingualText("Método de Nodos en kN, equilibrio ΣF=ΣM=0 y quiz T/C/0.", "Method of Joints in kN, ΣF=ΣM=0 check, and T/C/0 quiz."), 0xFFFB7185, BilingualText("Activo · v0.7", "Live · v0.7")),
        StemLabSpec(ID_BAYES, "BAYES-LAB", BilingualText("Inferencia Bayesiana", "Bayesian Inference"), BilingualText("Matriz 10×10, odds/LR, 2 etapas y llamada binaria Brier.", "10×10 grid, odds/LR, 2-stage update, and Brier binary call."), 0xFF22D3EE, BilingualText("Activo · v0.10", "Live · v0.10")),
        StemLabSpec(ID_GAME_THEORY, "GAME-THEORY", BilingualText("Teoría de Juegos", "Game Theory"), BilingualText("Solver 2×2, IESDS, PSNE/MSNE, Pareto y dilema iterado.", "2×2 solver, IESDS, PSNE/MSNE, Pareto, and iterated arena."), 0xFFA78BFA, BilingualText("Activo · v0.10", "Live · v0.10")),
        StemLabSpec(ID_PHYSIO, "PHYSIO-LAB", BilingualText("Fisiología Cuantitativa", "Quantitative Physiology"), BilingualText("ABG/Winter, Nernst, hemodinámica, osmolaridad y PK (educativo).", "ABG/Winter, Nernst, hemodynamics, osmolarity & PK (edu only)."), 0xFF2DD4BF, BilingualText("Activo · v0.10", "Live · v0.10")),
        StemLabSpec(ID_ACH, "ACH-DEDUCE", BilingualText("Hipótesis (Heuer ACH)", "Competing Hypotheses"), BilingualText("Falsación, sesgo de confirmación y diagnosticidad D.", "Falsification ranking, bias-gap alert & diagnosticity D."), 0xFFFB7185, BilingualText("Activo · v0.11", "Live · v0.11")),
        StemLabSpec(ID_DIALECTICA, "DIALECTICA", BilingualText("Lógica y Falacias", "Logic & Fallacies"), BilingualText("Validez 2^k, contraejemplos y 28 extractos estructurales.", "2^k validity, counterexamples & 28 defect excerpts."), 0xFFA78BFA, BilingualText("Activo · v0.11", "Live · v0.11")),
        StemLabSpec(ID_FERMI, "FERMI-BENCH", BilingualText("Estimación Fermi", "Fermi Estimation"), BilingualText("Intervalos log10 Winkler (CI 80/90%) y análisis SI.", "Log10 Winkler intervals (80/90% CI) & SI checker."), 0xFFFBBF24, BilingualText("Activo · v0.11", "Live · v0.11")),
        StemLabSpec(ID_SHANNON, "SHANNON-LAB", BilingualText("Teoría de Información", "Information Theory"), BilingualText("Entropía, KL, Huffman (Kraft) y Hamming (7,4).", "Entropy, KL divergence, Huffman (Kraft) & Hamming (7,4)."), 0xFF38BDF8, BilingualText("Activo · v0.15", "Live · v0.15")),
        StemLabSpec(ID_GRAPH, "GRAPH-LAB", BilingualText("Grafos y Flujo", "Graphs & Network Flow"), BilingualText("Dijkstra, Kahn DAG y Edmonds-Karp Máx-Flujo/Corte-Mín.", "Dijkstra, Kahn DAG & Edmonds-Karp Max-Flow/Min-Cut."), 0xFF34D399, BilingualText("Activo · v0.15", "Live · v0.15")),
        StemLabSpec(ID_DYN_SYS, "DYN-SYS", BilingualText("Sistemas Dinámicos", "Dynamical Systems"), BilingualText("ODEs RK4 vs. Euler, retratos de fase, Lyapunov y bifurcación.", "RK4 vs. Euler ODEs, phase portraits, Lyapunov & bifurcation."), 0xFF22D3EE, BilingualText("Activo · v0.17", "Live · v0.17")),
        StemLabSpec(ID_SIGNALS, "SIGNALS-LAB", BilingualText("Señales y Fourier DFT", "Signals & Fourier DFT"), BilingualText("DFT/IDFT, Nyquist-Shannon, aliasing, Parseval y Hann.", "DFT/IDFT, Nyquist-Shannon, aliasing, Parseval & Hann."), 0xFFFBBF24, BilingualText("Activo · v0.17", "Live · v0.17")),
        StemLabSpec(
            id = "stem_logic_gates",
            code = "LOG-01",
            title = BilingualText("Lógica Proposicional", "Propositional Logic"),
            description = BilingualText(
                "Tablas de verdad, silogismos y equivalencias booleanas rápidas.",
                "Truth tables, syllogisms, and rapid Boolean equivalences."
            ),
            accentHex = 0xFFA78BFA,
            statusLabel = BilingualText("Próximamente", "Coming soon")
        )
    )
}

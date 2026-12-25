package com.example.labs.gametheory

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Pure JVM 2x2 Normal-Form Game Theory & Iterated Dilemma engine (zero android.* imports).
 * Exact payoff matrix indexing:
 *   Row (P1) payoff matrix A: [a11 a12 ; a21 a22]
 *   Col (P2) payoff matrix B: [b11 b12 ; b21 b22]
 *   MSNE indifference equations:
 *     p* = (b22 - b21) / ((b11 - b12) - (b21 - b22))  (uses B)
 *     q* = (a22 - a12) / ((a11 - a21) - (a12 - a22))  (uses A)
 */
data class GameMatrix(
    val id: String,
    val nameEs: String,
    val nameEn: String,
    val rowLabels: Pair<String, String>,
    val colLabels: Pair<String, String>,
    val a11: Double, val a12: Double,
    val a21: Double, val a22: Double,
    val b11: Double, val b12: Double,
    val b21: Double, val b22: Double
) {
    fun name(isSpanish: Boolean): String = if (isSpanish) nameEs else nameEn

    fun rowPayoff(r: Int, c: Int): Double = when (r to c) {
        0 to 0 -> a11
        0 to 1 -> a12
        1 to 0 -> a21
        else -> a22
    }

    fun colPayoff(r: Int, c: Int): Double = when (r to c) {
        0 to 0 -> b11
        0 to 1 -> b12
        1 to 0 -> b21
        else -> b22
    }
}

data class CellCoord(val row: Int, val col: Int)

data class DominanceAnalysis(
    val row1DominatesRow2: Boolean,
    val row2DominatesRow1: Boolean,
    val col1DominatesCol2: Boolean,
    val col2DominatesCol1: Boolean,
    val eliminatedRows: Set<Int>,
    val eliminatedCols: Set<Int>,
    val survivingCell: CellCoord?
) {
    val hasStrictDominance: Boolean
        get() = row1DominatesRow2 || row2DominatesRow1 || col1DominatesCol2 || col2DominatesCol1
}

data class MixedStrategyNE(
    val pRow1: Double,
    val qCol1: Double,
    val rowExpectedPayoff: Double,
    val colExpectedPayoff: Double
)

data class GameSolution(
    val dominance: DominanceAnalysis,
    val pureNashEquilibria: List<CellCoord>,
    val mixedNash: MixedStrategyNE?,
    val paretoOptimalCells: List<CellCoord>
)

enum class DilemmaAction {
    COOPERATE,
    DEFECT
}

enum class IteratedStrategy(
    val id: String,
    val labelEs: String,
    val labelEn: String
) {
    ALWAYS_COOPERATE("allc", "Siempre Cooperar", "Always Cooperate"),
    ALWAYS_DEFECT("alld", "Siempre Traicionar", "Always Defect"),
    TIT_FOR_TAT("tft", "Ojo por Ojo (TfT)", "Tit-for-Tat"),
    GRIM_TRIGGER("grim", "Gatillo Implacable", "Grim Trigger"),
    PAVLOV_WSLS("pavlov", "Pavlov (WSLS)", "Pavlov (WSLS)");

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
}

data class DilemmaRound(
    val round: Int,
    val playerIntended: DilemmaAction,
    val playerActual: DilemmaAction,
    val opponentIntended: DilemmaAction,
    val opponentActual: DilemmaAction,
    val playerPayoff: Int,
    val opponentPayoff: Int,
    val playerCumulative: Int,
    val opponentCumulative: Int,
    val noiseFlippedPlayer: Boolean,
    val noiseFlippedOpponent: Boolean
)

data class IteratedMatchResult(
    val rounds: List<DilemmaRound>,
    val playerTotal: Int,
    val opponentTotal: Int
)

enum class GameExamQuestionType {
    HAS_DOMINANT_STRATEGY,
    PURE_NE_COUNT,
    HAS_MIXED_NE
}

data class GameExamProblem(
    val id: String,
    val matrix: GameMatrix,
    val type: GameExamQuestionType,
    val conceptTag: String,
    val solution: GameSolution,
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

object GameTheoryEngine {

    private const val EPS = 1e-9

    val PRISONERS_DILEMMA = GameMatrix(
        id = "pd",
        nameEs = "Dilema del Prisionero",
        nameEn = "Prisoner's Dilemma",
        rowLabels = "C" to "D",
        colLabels = "C" to "D",
        a11 = 3.0, a12 = 0.0, a21 = 5.0, a22 = 1.0,
        b11 = 3.0, b12 = 5.0, b21 = 0.0, b22 = 1.0
    )

    val STAG_HUNT = GameMatrix(
        id = "stag",
        nameEs = "Caza del Ciervo",
        nameEn = "Stag Hunt",
        rowLabels = "Stag" to "Hare",
        colLabels = "Stag" to "Hare",
        a11 = 4.0, a12 = 0.0, a21 = 3.0, a22 = 2.0,
        b11 = 4.0, b12 = 3.0, b21 = 0.0, b22 = 2.0
    )

    val HAWK_DOVE = GameMatrix(
        id = "hawk_dove",
        nameEs = "Halcón–Paloma",
        nameEn = "Hawk–Dove",
        rowLabels = "H" to "D",
        colLabels = "H" to "D",
        a11 = -1.0, a12 = 4.0, a21 = 0.0, a22 = 2.0,
        b11 = -1.0, b12 = 0.0, b21 = 4.0, b22 = 2.0
    )

    val MATCHING_PENNIES = GameMatrix(
        id = "pennies",
        nameEs = "Cara o Cruz (Suma Cero)",
        nameEn = "Matching Pennies",
        rowLabels = "H" to "T",
        colLabels = "H" to "T",
        a11 = 1.0, a12 = -1.0, a21 = -1.0, a22 = 1.0,
        b11 = -1.0, b12 = 1.0, b21 = 1.0, b22 = -1.0
    )

    val BATTLE_OF_SEXES = GameMatrix(
        id = "bos",
        nameEs = "Coordinación Asimétrica",
        nameEn = "Battle of the Sexes",
        rowLabels = "O" to "F",
        colLabels = "O" to "F",
        a11 = 3.0, a12 = 0.0, a21 = 0.0, a22 = 2.0,
        b11 = 2.0, b12 = 0.0, b21 = 0.0, b22 = 3.0
    )

    val PRESETS: List<GameMatrix> = listOf(
        PRISONERS_DILEMMA,
        HAWK_DOVE,
        STAG_HUNT,
        MATCHING_PENNIES,
        BATTLE_OF_SEXES
    )

    fun solve(m: GameMatrix): GameSolution {
        val dominance = analyzeDominanceAndIesds(m)
        val pureNe = findPureNashEquilibria(m)
        val mixedNe = findMixedNashEquilibrium(m)
        val pareto = findParetoOptimalCells(m)
        return GameSolution(
            dominance = dominance,
            pureNashEquilibria = pureNe,
            mixedNash = mixedNe,
            paretoOptimalCells = pareto
        )
    }

    fun analyzeDominanceAndIesds(m: GameMatrix): DominanceAnalysis {
        val r1Dom = m.a11 > m.a21 + EPS && m.a12 > m.a22 + EPS
        val r2Dom = m.a21 > m.a11 + EPS && m.a22 > m.a12 + EPS
        val c1Dom = m.b11 > m.b12 + EPS && m.b21 > m.b22 + EPS
        val c2Dom = m.b12 > m.b11 + EPS && m.b22 > m.b21 + EPS

        val activeRows = mutableSetOf(0, 1)
        val activeCols = mutableSetOf(0, 1)

        var changed = true
        while (changed && (activeRows.size > 1 || activeCols.size > 1)) {
            changed = false
            if (activeRows.size == 2) {
                val r0BeatsR1 = activeCols.all { c -> m.rowPayoff(0, c) > m.rowPayoff(1, c) + EPS }
                val r1BeatsR0 = activeCols.all { c -> m.rowPayoff(1, c) > m.rowPayoff(0, c) + EPS }
                if (r0BeatsR1) {
                    activeRows.remove(1)
                    changed = true
                } else if (r1BeatsR0) {
                    activeRows.remove(0)
                    changed = true
                }
            }
            if (activeCols.size == 2) {
                val c0BeatsC1 = activeRows.all { r -> m.colPayoff(r, 0) > m.colPayoff(r, 1) + EPS }
                val c1BeatsC0 = activeRows.all { r -> m.colPayoff(r, 1) > m.colPayoff(r, 0) + EPS }
                if (c0BeatsC1) {
                    activeCols.remove(1)
                    changed = true
                } else if (c1BeatsC0) {
                    activeCols.remove(0)
                    changed = true
                }
            }
        }

        val eliminatedRows = setOf(0, 1) - activeRows
        val eliminatedCols = setOf(0, 1) - activeCols
        val surviving = if (activeRows.size == 1 && activeCols.size == 1) {
            CellCoord(activeRows.first(), activeCols.first())
        } else {
            null
        }

        return DominanceAnalysis(
            row1DominatesRow2 = r1Dom,
            row2DominatesRow1 = r2Dom,
            col1DominatesCol2 = c1Dom,
            col2DominatesCol1 = c2Dom,
            eliminatedRows = eliminatedRows,
            eliminatedCols = eliminatedCols,
            survivingCell = surviving
        )
    }

    fun findPureNashEquilibria(m: GameMatrix): List<CellCoord> {
        val list = mutableListOf<CellCoord>()
        for (r in 0..1) {
            for (c in 0..1) {
                val rowBest = m.rowPayoff(r, c) >= m.rowPayoff(1 - r, c) - EPS
                val colBest = m.colPayoff(r, c) >= m.colPayoff(r, 1 - c) - EPS
                if (rowBest && colBest) {
                    list.add(CellCoord(r, c))
                }
            }
        }
        return list
    }

    /**
     * Exact strictly interior MSNE solver:
     *   p* = (b22 - b21) / ((b11 - b12) - (b21 - b22))  (indifference for Col, uses B)
     *   q* = (a22 - a12) / ((a11 - a21) - (a12 - a22))  (indifference for Row, uses A)
     */
    fun findMixedNashEquilibrium(m: GameMatrix): MixedStrategyNE? {
        val denomP = (m.b11 - m.b12) - (m.b21 - m.b22)
        val denomQ = (m.a11 - m.a21) - (m.a12 - m.a22)
        if (abs(denomP) <= EPS || abs(denomQ) <= EPS) return null

        val p = (m.b22 - m.b21) / denomP
        val q = (m.a22 - m.a12) / denomQ

        if (p <= EPS || p >= 1.0 - EPS || q <= EPS || q >= 1.0 - EPS) return null

        val rowEv = p * (q * m.a11 + (1.0 - q) * m.a12) +
            (1.0 - p) * (q * m.a21 + (1.0 - q) * m.a22)
        val colEv = q * (p * m.b11 + (1.0 - p) * m.b21) +
            (1.0 - q) * (p * m.b12 + (1.0 - p) * m.b22)

        return MixedStrategyNE(
            pRow1 = p,
            qCol1 = q,
            rowExpectedPayoff = rowEv,
            colExpectedPayoff = colEv
        )
    }

    fun findParetoOptimalCells(m: GameMatrix): List<CellCoord> {
        val all = listOf(CellCoord(0, 0), CellCoord(0, 1), CellCoord(1, 0), CellCoord(1, 1))
        return all.filter { target ->
            val ta = m.rowPayoff(target.row, target.col)
            val tb = m.colPayoff(target.row, target.col)
            all.none { other ->
                if (other == target) {
                    false
                } else {
                    val oa = m.rowPayoff(other.row, other.col)
                    val ob = m.colPayoff(other.row, other.col)
                    oa >= ta - EPS && ob >= tb - EPS && (oa > ta + EPS || ob > tb + EPS)
                }
            }
        }
    }

    fun nextAction(
        strategy: IteratedStrategy,
        lastSelfAction: DilemmaAction?,
        lastOpponentAction: DilemmaAction?,
        opponentEverDefected: Boolean,
        lastSelfPayoff: Int?
    ): DilemmaAction = when (strategy) {
        IteratedStrategy.ALWAYS_COOPERATE -> DilemmaAction.COOPERATE
        IteratedStrategy.ALWAYS_DEFECT -> DilemmaAction.DEFECT
        IteratedStrategy.TIT_FOR_TAT -> lastOpponentAction ?: DilemmaAction.COOPERATE
        IteratedStrategy.GRIM_TRIGGER -> if (opponentEverDefected) DilemmaAction.DEFECT else DilemmaAction.COOPERATE
        IteratedStrategy.PAVLOV_WSLS -> {
            if (lastSelfAction == null || lastSelfPayoff == null) {
                DilemmaAction.COOPERATE
            } else if (lastSelfPayoff >= 3) {
                lastSelfAction
            } else {
                if (lastSelfAction == DilemmaAction.COOPERATE) DilemmaAction.DEFECT else DilemmaAction.COOPERATE
            }
        }
    }

    fun dilemmaPayoffs(p: DilemmaAction, o: DilemmaAction): Pair<Int, Int> = when (p to o) {
        DilemmaAction.COOPERATE to DilemmaAction.COOPERATE -> 3 to 3
        DilemmaAction.COOPERATE to DilemmaAction.DEFECT -> 0 to 5
        DilemmaAction.DEFECT to DilemmaAction.COOPERATE -> 5 to 0
        else -> 1 to 1
    }

    fun simulateIteratedMatch(
        playerStrategy: IteratedStrategy,
        opponentStrategy: IteratedStrategy,
        rounds: Int = 12,
        noiseRate: Double = 0.0,
        seed: Long = 42L
    ): IteratedMatchResult {
        val safeRounds = rounds.coerceIn(10, 20)
        val safeNoise = noiseRate.coerceIn(0.0, 0.25)
        val rng = Random(seed)
        val history = mutableListOf<DilemmaRound>()

        var lastP: DilemmaAction? = null
        var lastO: DilemmaAction? = null
        var lastPPay: Int? = null
        var lastOPay: Int? = null
        var oppEverDefected = false
        var playerEverDefected = false
        var pTotal = 0
        var oTotal = 0

        for (r in 1..safeRounds) {
            val pInt = nextAction(playerStrategy, lastP, lastO, oppEverDefected, lastPPay)
            val oInt = nextAction(opponentStrategy, lastO, lastP, playerEverDefected, lastOPay)

            val pFlip = safeNoise > 0.0 && rng.nextDouble() < safeNoise
            val oFlip = safeNoise > 0.0 && rng.nextDouble() < safeNoise
            val pAct = if (pFlip) flip(pInt) else pInt
            val oAct = if (oFlip) flip(oInt) else oInt

            val (pPay, oPay) = dilemmaPayoffs(pAct, oAct)
            pTotal += pPay
            oTotal += oPay

            if (oAct == DilemmaAction.DEFECT) oppEverDefected = true
            if (pAct == DilemmaAction.DEFECT) playerEverDefected = true

            lastP = pAct
            lastO = oAct
            lastPPay = pPay
            lastOPay = oPay

            history.add(
                DilemmaRound(
                    round = r,
                    playerIntended = pInt,
                    playerActual = pAct,
                    opponentIntended = oInt,
                    opponentActual = oAct,
                    playerPayoff = pPay,
                    opponentPayoff = oPay,
                    playerCumulative = pTotal,
                    opponentCumulative = oTotal,
                    noiseFlippedPlayer = pFlip,
                    noiseFlippedOpponent = oFlip
                )
            )
        }

        return IteratedMatchResult(
            rounds = history,
            playerTotal = pTotal,
            opponentTotal = oTotal
        )
    }

    private fun flip(action: DilemmaAction): DilemmaAction =
        if (action == DilemmaAction.COOPERATE) DilemmaAction.DEFECT else DilemmaAction.COOPERATE

    fun generateAsymmetricMatrix(seed: Long): GameMatrix {
        val rng = Random(seed)
        fun v() = rng.nextInt(-2, 7).toDouble()
        return GameMatrix(
            id = "asym_$seed",
            nameEs = "Matriz Asimétrica",
            nameEn = "Asymmetric Game",
            rowLabels = "R1" to "R2",
            colLabels = "C1" to "C2",
            a11 = v(), a12 = v(), a21 = v(), a22 = v(),
            b11 = v(), b12 = v(), b21 = v(), b22 = v()
        )
    }

    fun generateExamSet(
        count: Int = 5,
        seed: Long = System.currentTimeMillis()
    ): List<GameExamProblem> {
        val rng = Random(seed)
        val types = GameExamQuestionType.entries
        return List(count.coerceAtLeast(1)) { idx ->
            val matrix = if (idx < PRESETS.size && rng.nextBoolean()) {
                PRESETS[(idx + rng.nextInt(PRESETS.size)) % PRESETS.size]
            } else {
                generateAsymmetricMatrix(seed + idx * 31L)
            }
            val sol = solve(matrix)
            val qType = types[idx % types.size]
            when (qType) {
                GameExamQuestionType.HAS_DOMINANT_STRATEGY -> {
                    val hasDom = sol.dominance.hasStrictDominance
                    GameExamProblem(
                        id = "gt_dom_${idx}_$seed",
                        matrix = matrix,
                        type = qType,
                        conceptTag = "strict_dominance",
                        solution = sol,
                        promptEs = "¿Existe al menos una estrategia estrictamente dominante para Fila o Columna?",
                        promptEn = "Does at least one strictly dominant strategy exist for Row or Column?",
                        optionsEs = listOf("Sí, existe dominancia", "No existe dominancia"),
                        optionsEn = listOf("Yes, dominance exists", "No dominance exists"),
                        correctOptionIndex = if (hasDom) 0 else 1,
                        derivationEs = if (hasDom) {
                            "IESDS elimina filas=${sol.dominance.eliminatedRows}, cols=${sol.dominance.eliminatedCols}."
                        } else {
                            "Ninguna estrategia supera estrictamente a su alternativa en ambos estados."
                        },
                        derivationEn = if (hasDom) {
                            "IESDS eliminates rows=${sol.dominance.eliminatedRows}, cols=${sol.dominance.eliminatedCols}."
                        } else {
                            "Neither player has a strategy strictly beating the alternative across both opponent choices."
                        }
                    )
                }
                GameExamQuestionType.PURE_NE_COUNT -> {
                    val neCount = sol.pureNashEquilibria.size.coerceIn(0, 2)
                    GameExamProblem(
                        id = "gt_ne_${idx}_$seed",
                        matrix = matrix,
                        type = qType,
                        conceptTag = "pure_nash_equilibria",
                        solution = sol,
                        promptEs = "¿Cuántos Equilibrios de Nash en estrategias puras (PSNE) tiene esta matriz?",
                        promptEn = "How many Pure Strategy Nash Equilibria (PSNE) exist in this matrix?",
                        optionsEs = listOf("0 PSNE", "1 PSNE", "2 PSNE"),
                        optionsEn = listOf("0 PSNE", "1 PSNE", "2 PSNE"),
                        correctOptionIndex = neCount,
                        derivationEs = "Celdas NE puras: ${sol.pureNashEquilibria.joinToString { "(${it.row + 1},${it.col + 1})" }.ifEmpty { "ninguna" }}.",
                        derivationEn = "Pure NE cells: ${sol.pureNashEquilibria.joinToString { "(${it.row + 1},${it.col + 1})" }.ifEmpty { "none" }}."
                    )
                }
                GameExamQuestionType.HAS_MIXED_NE -> {
                    val hasMixed = sol.mixedNash != null
                    val msneDesc = sol.mixedNash?.let {
                        "p*=${fmt(it.pRow1)}, q*=${fmt(it.qCol1)}"
                    } ?: "—"
                    GameExamProblem(
                        id = "gt_msne_${idx}_$seed",
                        matrix = matrix,
                        type = qType,
                        conceptTag = "mixed_nash_equilibrium",
                        solution = sol,
                        promptEs = "¿Tiene esta matriz un Equilibrio de Nash mixto estrictamente interior (p*,q* ∈ (0,1))?",
                        promptEn = "Does this matrix admit a strictly interior Mixed Strategy NE (p*,q* ∈ (0,1))?",
                        optionsEs = listOf("Sí, MSNE interior", "No hay MSNE interior"),
                        optionsEn = listOf("Yes, interior MSNE", "No interior MSNE"),
                        correctOptionIndex = if (hasMixed) 0 else 1,
                        derivationEs = if (hasMixed) {
                            "p* usa matriz B, q* usa matriz A ⇒ $msneDesc."
                        } else {
                            "Denominador cero o solución fuera del intervalo abierto (0,1)."
                        },
                        derivationEn = if (hasMixed) {
                            "p* uses B payoffs, q* uses A payoffs ⇒ $msneDesc."
                        } else {
                            "Zero denominator or solution lies outside the open interval (0,1)."
                        }
                    )
                }
            }
        }
    }

    fun fmt(v: Double): String {
        val rounded = (v * 100.0).roundToInt() / 100.0
        return if (rounded % 1.0 == 0.0) rounded.roundToInt().toString() else rounded.toString()
    }
}

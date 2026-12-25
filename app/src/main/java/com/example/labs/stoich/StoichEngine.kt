package com.example.labs.stoich

import kotlin.math.abs

/**
 * Pure JVM stoichiometry engine (zero android.* imports).
 * Features a stack-based nested parentheses chemical formula parser,
 * 22 real balanced equations (easy -> hard), conservation check, and GCD minimality check.
 */
enum class StoichDifficulty(val labelEn: String, val labelEs: String) {
    EASY("Easy", "Fácil"),
    MEDIUM("Medium", "Media"),
    HARD("Hard", "Difícil");

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
}

enum class StoichStatus {
    BALANCED_EXACT,
    VALID_NOT_REDUCED,
    UNBALANCED
}

data class StoichEquation(
    val id: String,
    val difficulty: StoichDifficulty,
    val categoryEn: String,
    val categoryEs: String,
    val reactants: List<String>,
    val products: List<String>,
    val solution: List<Int>
) {
    val totalTerms: Int get() = reactants.size + products.size
}

data class ElementBalance(
    val symbol: String,
    val leftCount: Int,
    val rightCount: Int
) {
    val isBalanced: Boolean get() = leftCount == rightCount
}

data class StoichEvaluation(
    val status: StoichStatus,
    val elementBalances: List<ElementBalance>,
    val gcdOfCoefficients: Int,
    val hintEn: String,
    val hintEs: String
)

object StoichEngine {

    /** Curated bank of 22 real chemical reactions spanning combustion, acid-base, precipitation, and redox. */
    val equations: List<StoichEquation> = listOf(
        // EASY (1..7)
        StoichEquation("h2_o2", StoichDifficulty.EASY, "Synthesis", "Síntesis",
            listOf("H2", "O2"), listOf("H2O"), listOf(2, 1, 2)),
        StoichEquation("ch4_comb", StoichDifficulty.EASY, "Combustion", "Combustión",
            listOf("CH4", "O2"), listOf("CO2", "H2O"), listOf(1, 2, 1, 2)),
        StoichEquation("n2_h2", StoichDifficulty.EASY, "Synthesis", "Síntesis",
            listOf("N2", "H2"), listOf("NH3"), listOf(1, 3, 2)),
        StoichEquation("hcl_naoh", StoichDifficulty.EASY, "Acid-Base", "Ácido-Base",
            listOf("HCl", "NaOH"), listOf("NaCl", "H2O"), listOf(1, 1, 1, 1)),
        StoichEquation("h2o2_decomp", StoichDifficulty.EASY, "Decomposition", "Descomposición",
            listOf("H2O2"), listOf("H2O", "O2"), listOf(2, 2, 1)),
        StoichEquation("na_cl2", StoichDifficulty.EASY, "Synthesis", "Síntesis",
            listOf("Na", "Cl2"), listOf("NaCl"), listOf(2, 1, 2)),
        StoichEquation("mg_o2", StoichDifficulty.EASY, "Combustion", "Combustión",
            listOf("Mg", "O2"), listOf("MgO"), listOf(2, 1, 2)),

        // MEDIUM (8..15)
        StoichEquation("fe_o2", StoichDifficulty.MEDIUM, "Redox", "Redox",
            listOf("Fe", "O2"), listOf("Fe2O3"), listOf(4, 3, 2)),
        StoichEquation("kclo3_decomp", StoichDifficulty.MEDIUM, "Decomposition", "Descomposición",
            listOf("KClO3"), listOf("KCl", "O2"), listOf(2, 2, 3)),
        StoichEquation("c3h8_comb", StoichDifficulty.MEDIUM, "Combustion", "Combustión",
            listOf("C3H8", "O2"), listOf("CO2", "H2O"), listOf(1, 5, 3, 4)),
        StoichEquation("h2so4_naoh", StoichDifficulty.MEDIUM, "Acid-Base", "Ácido-Base",
            listOf("H2SO4", "NaOH"), listOf("Na2SO4", "H2O"), listOf(1, 2, 1, 2)),
        StoichEquation("c2h6_comb", StoichDifficulty.MEDIUM, "Combustion", "Combustión",
            listOf("C2H6", "O2"), listOf("CO2", "H2O"), listOf(2, 7, 4, 6)),
        StoichEquation("fe2o3_co", StoichDifficulty.MEDIUM, "Redox", "Redox",
            listOf("Fe2O3", "CO"), listOf("Fe", "CO2"), listOf(1, 3, 2, 3)),
        StoichEquation("c2h5oh_comb", StoichDifficulty.MEDIUM, "Combustion", "Combustión",
            listOf("C2H5OH", "O2"), listOf("CO2", "H2O"), listOf(1, 3, 2, 3)),
        StoichEquation("hno3_caoh2", StoichDifficulty.MEDIUM, "Acid-Base", "Ácido-Base",
            listOf("HNO3", "Ca(OH)2"), listOf("Ca(NO3)2", "H2O"), listOf(2, 1, 1, 2)),

        // HARD (16..22) — polyatomic ions, nested groups, non-trivial ratios
        StoichEquation("agno3_cacl2", StoichDifficulty.HARD, "Precipitation", "Precipitación",
            listOf("AgNO3", "CaCl2"), listOf("AgCl", "Ca(NO3)2"), listOf(2, 1, 2, 1)),
        StoichEquation("c4h10_comb", StoichDifficulty.HARD, "Combustion", "Combustión",
            listOf("C4H10", "O2"), listOf("CO2", "H2O"), listOf(2, 13, 8, 10)),
        StoichEquation("h2so4_aloh3", StoichDifficulty.HARD, "Acid-Base", "Ácido-Base",
            listOf("H2SO4", "Al(OH)3"), listOf("Al2(SO4)3", "H2O"), listOf(3, 2, 1, 6)),
        StoichEquation("h3po4_caoh2", StoichDifficulty.HARD, "Acid-Base", "Ácido-Base",
            listOf("H3PO4", "Ca(OH)2"), listOf("Ca3(PO4)2", "H2O"), listOf(2, 3, 1, 6)),
        StoichEquation("bacl2_al2so43", StoichDifficulty.HARD, "Precipitation", "Precipitación",
            listOf("BaCl2", "Al2(SO4)3"), listOf("BaSO4", "AlCl3"), listOf(3, 1, 3, 2)),
        StoichEquation("nh3_o2", StoichDifficulty.HARD, "Redox", "Redox",
            listOf("NH3", "O2"), listOf("NO", "H2O"), listOf(4, 5, 4, 6)),
        StoichEquation("cu_hno3", StoichDifficulty.HARD, "Redox", "Redox",
            listOf("Cu", "HNO3"), listOf("Cu(NO3)2", "NO", "H2O"), listOf(3, 8, 3, 2, 4))
    )

    /**
     * Stack-based parser accurately resolving nested parentheses/brackets and integer subscripts.
     * Example: "Al2(SO4)3" -> {Al=2, S=3, O=12}, "Ca(OH)2" -> {Ca=1, O=2, H=2}.
     */
    fun parseFormula(formula: String): Map<String, Int> {
        val clean = formula.trim()
        require(clean.isNotEmpty()) { "Formula cannot be empty" }

        val stack = ArrayDeque<MutableMap<String, Int>>()
        stack.addLast(mutableMapOf())

        var i = 0
        while (i < clean.length) {
            val ch = clean[i]
            when {
                ch == '(' || ch == '[' -> {
                    stack.addLast(mutableMapOf())
                    i++
                }
                ch == ')' || ch == ']' -> {
                    require(stack.size > 1) { "Unmatched closing bracket in '$formula'" }
                    i++
                    val (mult, nextIdx) = readNumber(clean, i)
                    i = nextIdx
                    val group = stack.removeLast()
                    val parent = stack.last()
                    group.forEach { (el, cnt) ->
                        parent[el] = (parent[el] ?: 0) + cnt * mult
                    }
                }
                ch.isUpperCase() -> {
                    val start = i
                    i++
                    while (i < clean.length && clean[i].isLowerCase()) {
                        i++
                    }
                    val element = clean.substring(start, i)
                    val (count, nextIdx) = readNumber(clean, i)
                    i = nextIdx
                    val top = stack.last()
                    top[element] = (top[element] ?: 0) + count
                }
                ch.isWhitespace() -> i++
                else -> throw IllegalArgumentException("Unexpected character '$ch' in formula '$formula'")
            }
        }
        require(stack.size == 1) { "Unclosed bracket in '$formula'" }
        return stack.removeLast()
    }

    private fun readNumber(s: String, startIndex: Int): Pair<Int, Int> {
        var idx = startIndex
        while (idx < s.length && s[idx].isDigit()) {
            idx++
        }
        if (idx == startIndex) return 1 to idx
        val value = s.substring(startIndex, idx).toInt()
        require(value >= 1) { "Subscript must be positive in '$s'" }
        return value to idx
    }

    fun gcd(a: Int, b: Int): Int {
        var x = abs(a)
        var y = abs(b)
        while (y != 0) {
            val t = x % y
            x = y
            y = t
        }
        return if (x == 0) 1 else x
    }

    fun gcdAll(values: List<Int>): Int {
        if (values.isEmpty()) return 1
        var acc = abs(values.first())
        for (i in 1 until values.size) {
            acc = gcd(acc, values[i])
        }
        return acc.coerceAtLeast(1)
    }

    fun evaluate(equation: StoichEquation, coefficients: List<Int>): StoichEvaluation {
        require(coefficients.size == equation.totalTerms) {
            "Expected ${equation.totalTerms} coefficients, got ${coefficients.size}"
        }
        val safeCoeffs = coefficients.map { it.coerceAtLeast(1) }

        val leftTotals = linkedMapOf<String, Int>()
        val rightTotals = linkedMapOf<String, Int>()
        val orderedElements = linkedSetOf<String>()

        equation.reactants.forEachIndexed { idx, formula ->
            val coeff = safeCoeffs[idx]
            parseFormula(formula).forEach { (el, cnt) ->
                orderedElements.add(el)
                leftTotals[el] = (leftTotals[el] ?: 0) + cnt * coeff
            }
        }
        val offset = equation.reactants.size
        equation.products.forEachIndexed { idx, formula ->
            val coeff = safeCoeffs[offset + idx]
            parseFormula(formula).forEach { (el, cnt) ->
                orderedElements.add(el)
                rightTotals[el] = (rightTotals[el] ?: 0) + cnt * coeff
            }
        }

        val balances = orderedElements.map { el ->
            ElementBalance(
                symbol = el,
                leftCount = leftTotals[el] ?: 0,
                rightCount = rightTotals[el] ?: 0
            )
        }

        val conserved = balances.all { it.isBalanced }
        val coeffGcd = gcdAll(safeCoeffs)

        val status = when {
            conserved && coeffGcd == 1 -> StoichStatus.BALANCED_EXACT
            conserved && coeffGcd > 1 -> StoichStatus.VALID_NOT_REDUCED
            else -> StoichStatus.UNBALANCED
        }

        val (hintEn, hintEs) = when (status) {
            StoichStatus.BALANCED_EXACT ->
                "Exact conservation and lowest integer ratio (GCD = 1)." to
                    "Conservación exacta y proporción entera mínima (MCD = 1)."
            StoichStatus.VALID_NOT_REDUCED ->
                "Atoms balance, but divide all coefficients by $coeffGcd for lowest ratio." to
                    "Los átomos cuadran, pero divide todos los coeficientes por $coeffGcd."
            StoichStatus.UNBALANCED -> {
                val firstMismatch = balances.first { !it.isBalanced }
                val sideEn = if (firstMismatch.leftCount < firstMismatch.rightCount) "left" else "right"
                val sideEs = if (firstMismatch.leftCount < firstMismatch.rightCount) "izquierdo" else "derecho"
                "Check ${firstMismatch.symbol}: LHS=${firstMismatch.leftCount} vs RHS=${firstMismatch.rightCount}. Increase the $sideEn side." to
                    "Revisa ${firstMismatch.symbol}: IZQ=${firstMismatch.leftCount} vs DER=${firstMismatch.rightCount}. Sube el lado $sideEs."
            }
        }

        return StoichEvaluation(
            status = status,
            elementBalances = balances,
            gcdOfCoefficients = coeffGcd,
            hintEn = hintEn,
            hintEs = hintEs
        )
    }

    /** Formats chemical formula with Unicode subscripts for crisp lab display. */
    fun formatSubscripts(formula: String): String = buildString(formula.length) {
        for (ch in formula) {
            append(
                when (ch) {
                    '0' -> '₀'
                    '1' -> '₁'
                    '2' -> '₂'
                    '3' -> '₃'
                    '4' -> '₄'
                    '5' -> '₅'
                    '6' -> '₆'
                    '7' -> '₇'
                    '8' -> '₈'
                    '9' -> '₉'
                    else -> ch
                }
            )
        }
    }
}

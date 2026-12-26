package com.example.core.engine

import kotlin.math.atan
import kotlin.math.log10

/**
 * Pure JVM Paradox & Edge-Case Challenge Registry (zero android.* imports).
 * All 11 mathematically exact counterintuitive challenges unlock at lab mastery >= 85%
 * (or previewable via Settings dev toggle without modifying mastery stats).
 */
data class ParadoxChallenge(
    val labId: StemLabId,
    val titleEs: String,
    val titleEn: String,
    val promptEs: String,
    val promptEn: String,
    val optionsEs: List<String>,
    val optionsEn: List<String>,
    val correctOptionIndex: Int,
    val proofEs: String,
    val proofEn: String,
    val disclaimerEs: String? = null,
    val disclaimerEn: String? = null
) {
    val conceptTag: String get() = "paradox_${labId.name.lowercase()}"
    fun title(isSpanish: Boolean): String = if (isSpanish) titleEs else titleEn
    fun prompt(isSpanish: Boolean): String = if (isSpanish) promptEs else promptEn
    fun options(isSpanish: Boolean): List<String> = if (isSpanish) optionsEs else optionsEn
    fun proof(isSpanish: Boolean): String = if (isSpanish) proofEs else proofEn
    fun disclaimer(isSpanish: Boolean): String? = if (isSpanish) disclaimerEs else disclaimerEn
}

data class BraessResult(
    val delayWithoutBridge: Double,
    val delayWithBridge: Double
)

data class SimpsonsTable(
    val aMildOk: Int, val aMildTotal: Int,
    val bMildOk: Int, val bMildTotal: Int,
    val aSevereOk: Int, val aSevereTotal: Int,
    val bSevereOk: Int, val bSevereTotal: Int
) {
    val aMildRate: Double get() = aMildOk.toDouble() / aMildTotal
    val bMildRate: Double get() = bMildOk.toDouble() / bMildTotal
    val aSevereRate: Double get() = aSevereOk.toDouble() / aSevereTotal
    val bSevereRate: Double get() = bSevereOk.toDouble() / bSevereTotal
    val aAggRate: Double get() = (aMildOk + aSevereOk).toDouble() / (aMildTotal + aSevereTotal)
    val bAggRate: Double get() = (bMildOk + bSevereOk).toDouble() / (bMildTotal + bSevereTotal)
    val isReversal: Boolean get() = (aMildRate > bMildRate) && (aSevereRate > bSevereRate) && (bAggRate > aAggRate)
}

object ParadoxRegistry {

    const val UNLOCK_MASTERY_PERCENT: Double = 85.0

    fun isUnlocked(
        progress: StemLabProgress?,
        sandboxDevOverride: Boolean = false
    ): Boolean = sandboxDevOverride || (progress != null && progress.examSessions > 0 && progress.accuracyPercent >= UNLOCK_MASTERY_PERCENT)

    // --- Exact Math Helpers (directly tested in ParadoxRegistryTest) ---

    val simpsonsExample = SimpsonsTable(
        aMildOk = 9, aMildTotal = 10,
        bMildOk = 80, bMildTotal = 100,
        aSevereOk = 20, aSevereTotal = 100,
        bSevereOk = 1, bSevereTotal = 10
    )

    fun braessWardropDelay(drivers: Double = 4000.0): BraessResult {
        val half = drivers / 2.0
        val withoutBridge = (half / 100.0) + 45.0
        val withBridge = (drivers / 100.0) + 0.0 + (drivers / 100.0)
        return BraessResult(withoutBridge, withBridge)
    }

    fun brewsterAngleDeg(n1: Double = 1.0003, n2: Double = 1.52): Double =
        Math.toDegrees(atan(n2 / n1))

    fun defectiveMatrixNullity(): Int {
        // A = [[lambda, k], [0, lambda]], k != 0 -> A - lambda*I = [[0, k], [0, 0]] has rank 1 -> nullity = 2 - 1 = 1
        return 1
    }

    fun deltaDeltaRatio(na: Double, cl: Double, hco3: Double): Double {
        val ag = na - (cl + hco3)
        val deltaAg = ag - 12.0
        val deltaHco3 = 24.0 - hco3
        return if (kotlin.math.abs(deltaHco3) <= 1e-9) 0.0 else deltaAg / deltaHco3
    }

    fun birthdayCollisionProb(n: Int): Double {
        if (n <= 1) return 0.0
        var pNoMatch = 1.0
        for (k in 0 until n) {
            pNoMatch *= (365.0 - k) / 365.0
        }
        return (1.0 - pNoMatch).coerceIn(0.0, 1.0)
    }

    fun benfordProb(digit: Int): Double {
        val d = digit.coerceIn(1, 9)
        return log10(1.0 + 1.0 / d)
    }

    private fun nand(a: Boolean, b: Boolean): Boolean = !(a && b)

    fun xorViaFourNands(a: Boolean, b: Boolean): Boolean {
        val t = nand(a, b)
        val x = nand(a, t)
        val y = nand(b, t)
        return nand(x, y)
    }

    val challenges: List<ParadoxChallenge> = listOf(
        ParadoxChallenge(
            StemLabId.BAYES,
            "Paradoja de Simpson",
            "Simpson's Paradox",
            "En leves A gana 9/10 (90%) vs B 80/100 (80%). En graves A gana 20/100 (20%) vs B 1/10 (10%). ¿Qué pasa al agregar?",
            "In mild cases A wins 9/10 (90%) vs B 80/100 (80%). In severe cases A wins 20/100 (20%) vs B 1/10 (10%). What happens in aggregate?",
            listOf("B supera a A en el agregado (73.6% vs 26.4%)", "A mantiene la ventaja agregada"),
            listOf("B beats A overall (73.6% vs 26.4%)", "A stays ahead in aggregate"),
            0,
            "Agregado: A = 29/110 = 26.36%, B = 81/110 = 73.64%. La desproporción de casos leves/graves invierte la tendencia.",
            "Aggregate: A = 29/110 = 26.36%, B = 81/110 = 73.64%. Unequal case-severity mix reverses the ordering."
        ),
        ParadoxChallenge(
            StemLabId.GAME_THEORY,
            "Paradoja de Braess",
            "Braess's Paradox",
            "4000 conductores con dos rutas (x/100 + 45 min). Si añadimos un puente de costo 0 entre nodos intermedios, ¿qué ocurre con el tiempo de equilibrio?",
            "4,000 drivers split on two routes (x/100 + 45 min). Adding a 0-cost bridge between mid-nodes does what to Wardrop equilibrium delay?",
            listOf("Empeora de 65 min a 80 min", "Mejora de 65 min a 45 min"),
            listOf("Worsens from 65 min to 80 min", "Improves from 65 min to 45 min"),
            0,
            "Sin puente: 2000/100 + 45 = 65 min. Con puente 0: estrategia dominante cruza todo → 4000/100 + 4000/100 = 80 min.",
            "Without bridge: 2000/100 + 45 = 65 min. With 0-cost bridge: dominant route uses both bottlenecks → 4000/100 + 4000/100 = 80 min."
        ),
        ParadoxChallenge(
            StemLabId.OPTIK,
            "Ángulo de Brewster",
            "Brewster's Angle",
            "En aire→vidrio (n₁=1.0003, n₂=1.52) al ángulo de Brewster θB = arctan(n₂/n₁) ≈ 56.65°, ¿cuál es θB + θt?",
            "At air→glass (n₁=1.0003, n₂=1.52) Brewster's angle θB = arctan(n₂/n₁) ≈ 56.65°, what is θB + θt?",
            listOf("Exactamente 90° (polarización lineal)", "Exactamente 180° (TIR)"),
            listOf("Exactly 90° (reflected ray polarized)", "Exactly 180° (TIR)"),
            0,
            "Snell: n₁·sin(θB) = n₂·sin(θt). Como tan(θB)=n₂/n₁, sin(θt)=cos(θB) ⇒ θB + θt = 90°.",
            "Snell: n₁·sin(θB) = n₂·sin(θt). Since tan(θB)=n₂/n₁, sin(θt)=cos(θB) ⇒ θB + θt = 90°."
        ),
        ParadoxChallenge(
            StemLabId.MATRIX,
            "Matriz Defectiva",
            "Defective Matrix",
            "Para A = [3 1 ; 0 3], tr=6, det=9, autovalor doble λ=3. ¿Cuál es la multiplicidad geométrica (dimensión del kernel de A−3I)?",
            "For A = [3 1 ; 0 3], tr=6, det=9, repeated λ=3. What is the geometric multiplicity (nullity of A−3I)?",
            listOf("1 (no diagonalizable)", "2 (diagonalizable)"),
            listOf("1 (non-diagonalizable)", "2 (diagonalizable)"),
            0,
            "A − 3I = [0 1 ; 0 0] tiene rango 1 ⇒ nulidad = 2 − 1 = 1 < 2. Faltan autovectores linealmente independientes.",
            "A − 3I = [0 1 ; 0 0] has rank 1 ⇒ nullity = 2 − 1 = 1 < 2. Only one independent eigenvector exists."
        ),
        ParadoxChallenge(
            StemLabId.PHYSIO,
            "Trastorno Triple Ácido-Base",
            "Triple Acid-Base Disorder",
            "Modelado ABG: Na⁺=140, Cl⁻=92, HCO₃⁻=18 mEq/L, PaCO₂=46 mmHg. Calcula ΔAG/ΔHCO₃⁻ y Winter.",
            "ABG model: Na⁺=140, Cl⁻=92, HCO₃⁻=18 mEq/L, PaCO₂=46 mmHg. Evaluate ΔAG/ΔHCO₃⁻ and Winter's rule.",
            listOf("Triple (AG alto + alcalosis met. + acidosis resp.)", "Solo acidosis metabólica simple"),
            listOf("Triple (high-AG + met. alk. + resp. acidosis)", "Simple metabolic acidosis only"),
            0,
            "AG=30 (ΔAG=18), ΔHCO₃⁻=6 ⇒ Δ/Δ=3.0 (>2: alcalosis met. concomitante). Winter: 1.5(18)+8=35±2 < 46 ⇒ acidosis resp. agregada.",
            "AG=30 (ΔAG=18), ΔHCO₃⁻=6 ⇒ Δ/Δ=3.0 (>2: concomitant met. alk.). Winter: 1.5(18)+8=35±2 < 46 ⇒ added resp. acidosis.",
            disclaimerEs = "Solo ejercicio biofísico educativo — sin diagnóstico ni consejo clínico.",
            disclaimerEn = "Educational biophysics model only — NOT diagnosis or clinical advice."
        ),
        ParadoxChallenge(
            StemLabId.STOICH,
            "Desproporción Redox",
            "Disproportionation Redox",
            "En la reacción Cl₂ + NaOH → NaCl + NaClO + H₂O, ¿qué conjunto de coeficientes es exacto y mínimo (MCD=1)?",
            "For Cl₂ + NaOH → NaCl + NaClO + H₂O, which coefficient tuple is conserved and GCD-minimal?",
            listOf("1, 2, 1, 1, 1", "2, 4, 2, 2, 2"),
            listOf("1, 2, 1, 1, 1", "2, 4, 2, 2, 2"),
            0,
            "Cl: 2=1+1; Na: 2=1+1; O: 2=1+1; H: 2=2. El MCD es 1 (Cl se oxida de 0 a +1 y se reduce de 0 a −1).",
            "Cl: 2=1+1; Na: 2=1+1; O: 2=1+1; H: 2=2. GCD=1 (Cl simultaneously oxidizes 0→+1 and reduces 0→−1)."
        ),
        ParadoxChallenge(
            StemLabId.TRUSS,
            "Barras de Fuerza Cero Ocultas",
            "Hidden Zero-Force Members",
            "En un nodo T descargado donde dos barras son colineales y una tercera llega perpendicular, ¿cuál es la fuerza axial en la tercera barra?",
            "At an unloaded T-joint where two members are collinear and a third meets orthogonally, what is the third member's axial force?",
            listOf("0.00 kN (equilibrio perpendicular)", "Igual a la mitad de la barra colineal"),
            listOf("0.00 kN (orthogonal equilibrium)", "Half the collinear member force"),
            0,
            "Al proyectar ΣF⊥ = 0 en el eje de la barra transversal, las colineales aportan 0 ⇒ F⊥ = 0.00 kN.",
            "Projecting ΣF⊥ = 0 along the orthogonal member gives zero contribution from collinear bars ⇒ F⊥ = 0.00 kN."
        ),
        ParadoxChallenge(
            StemLabId.FERMI,
            "Umbral de Cumpleaños y Benford",
            "Birthday Threshold & Benford",
            "¿A partir de cuántas personas P(al menos una coincidencia de cumpleaños) supera el 50%? (Ignorando años bisiestos)",
            "At what group size does P(at least one shared birthday) first exceed 50%? (Ignoring leap days)",
            listOf("n = 23 personas (P ≈ 50.7%)", "n = 183 personas"),
            listOf("n = 23 people (P ≈ 50.7%)", "n = 183 people"),
            0,
            "Existen 23×22/2 = 253 pares. 1 − ∏(365−k)/365 = 0.5073 (>0.5). Además, Benford asigna P(d=1)=log₁₀(2)≈30.1%.",
            "There are 23×22/2 = 253 pairs. 1 − ∏(365−k)/365 = 0.5073 (>0.5). Meanwhile Benford gives P(d=1)=log₁₀(2)≈30.1%."
        ),
        ParadoxChallenge(
            StemLabId.ACH,
            "Caso de Engaño Espejado",
            "Mirrored Deception Case",
            "H1 tiene 4 apoyos (++) y 1 pista diagnóstica (--). H2 tiene 1 apoyo (+) y 0 contradicciones. Según Heuer ACH, ¿cuál sobrevive?",
            "H1 holds 4 supports (++) and 1 diagnostic contradiction (--). H2 holds 1 support (+) and 0 contradictions. Which survives ACH?",
            listOf("H2 (menor penalización = 0)", "H1 (más apoyos = 4)"),
            listOf("H2 (lowest penalty = 0)", "H1 (most confirmations = 4)"),
            0,
            "Un solo (--) aporta penalización 2. En ACH la evidencia refutadora pesa más que acumular confirmaciones compatibles.",
            "A single (--) adds penalty 2. ACH ranks strictly by lowest inconsistency, resisting confirmation-bias traps."
        ),
        ParadoxChallenge(
            StemLabId.DIALECTICA,
            "Sesgo de Colisionador (Berkson)",
            "Berkson's Collider Bias",
            "Dos causas independientes (talento y suerte) llevan a ser admitido. Al observar SOLO a los admitidos, ¿qué correlación aparece entre ambas?",
            "Two independent causes (skill and luck) lead to admission. Conditioning ONLY on admitted candidates creates what correlation?",
            listOf("Correlación negativa espuria", "Correlación positiva exacta"),
            listOf("Spurious negative correlation", "Exact positive correlation"),
            0,
            "Condicionar en un efecto común (colisionador A→C←B): si sabes que A fue bajo y C ocurrió, B debió ser alto.",
            "Conditioning on a common effect (collider A→C←B): knowing C occurred and A is low implies B must be high."
        ),
        ParadoxChallenge(
            StemLabId.BOOLE,
            "Síntesis XOR solo con NAND",
            "NAND-Only XOR Synthesis",
            "¿Cuántas compuertas NAND de 2 entradas bastan como mínimo para sintetizar XOR(A, B)?",
            "What is the minimum number of 2-input NAND gates required to build XOR(A, B)?",
            listOf("4 compuertas NAND exactas", "6 compuertas NAND exactas"),
            listOf("Exactly 4 NAND gates", "Exactly 6 NAND gates"),
            0,
            "t = NAND(A,B), x = NAND(A,t), y = NAND(B,t), XOR = NAND(x,y). Exacto en las 4 filas de verdad.",
            "t = NAND(A,B), x = NAND(A,t), y = NAND(B,t), XOR = NAND(x,y). Verified over all 4 truth-table rows."
        ),
        ParadoxChallenge(
            StemLabId.SHANNON,
            "Hamming Extendido (8,4) SECDED",
            "Extended Hamming (8,4) SECDED",
            "Hamming (7,4) corrige 1 bit, pero si ocurren 2 errores de bit, ¿qué logra añadir un 8.º bit de paridad global?",
            "Hamming (7,4) corrects 1 bit, but when 2 bits flip, what does adding an 8th overall parity bit achieve?",
            listOf("Detecta el doble error sin miscorregir", "Corrige ambos errores automáticamente"),
            listOf("Detects double error without miscorrecting", "Automatically corrects both bit flips"),
            0,
            "Con 2 errores el síndrome (s4,s2,s1) ≠ 0 pero la paridad global de 8 bits queda en 0 (par). SECDED marca doble error en lugar de invertir un 3.er bit.",
            "With 2 flips, syndrome (s4,s2,s1) ≠ 0 while 8-bit overall parity stays 0 (even). SECDED flags a double error instead of corrupting a 3rd bit."
        ),
        ParadoxChallenge(
            StemLabId.GRAPH,
            "Trampa de Arista Negativa (Dijkstra)",
            "Negative-Edge Dijkstra Trap",
            "Grafo S→A (3), S→B (5), B→A (−4), A→T (1). ¿Qué costo reporta Dijkstra greedy vs. el camino real (Bellman-Ford)?",
            "Graph S→A (3), S→B (5), B→A (−4), A→T (1). What cost does greedy Dijkstra lock vs. true shortest path (Bellman-Ford)?",
            listOf("Dijkstra: 4 vs. Bellman-Ford: 2", "Ambos reportan 4"),
            listOf("Dijkstra: 4 vs. Bellman-Ford: 2", "Both report 4"),
            0,
            "Dijkstra cierra A con dist=3 y obtiene S→A→T = 4. Bellman-Ford relaja B→A (−4) y halla S→B→A→T = 5−4+1 = 2.",
            "Greedy Dijkstra locks A at dist=3 giving S→A→T = 4. Bellman-Ford relaxes B→A (−4) yielding S→B→A→T = 5−4+1 = 2."
        ),
        ParadoxChallenge(
            StemLabId.DYN_SYS,
            "Explosión de Energía de Euler",
            "Euler Center Energy Blow-Up",
            "Para el oscilador armónico conservativo (ẋ=y, ẏ=−x), ¿qué ocurre con la energía Hₙ tras n pasos de Euler explícito con paso h?",
            "For the conservative harmonic center (ẋ=y, ẏ=−x), what happens to energy Hₙ after n Forward Euler steps of size h?",
            listOf("Crece exactamente como (1 + h²)ⁿ · H₀", "Se conserva exactamente igual a H₀"),
            listOf("Grows exactly as (1 + h²)ⁿ · H₀", "Conserves H₀ identically"),
            0,
            "Euler actualiza xₙ₊₁=xₙ+h·yₙ, yₙ₊₁=yₙ−h·xₙ ⇒ xₙ₊₁²+yₙ₊₁²=(1+h²)(xₙ²+yₙ²). Mientras RK4 preserva H, Euler inyecta energía espuria.",
            "Euler updates xₙ₊₁=xₙ+h·yₙ, yₙ₊₁=yₙ−h·xₙ ⇒ xₙ₊₁²+yₙ₊₁²=(1+h²)(xₙ²+yₙ²). While RK4 preserves H, Euler injects spurious energy."
        ),
        ParadoxChallenge(
            StemLabId.SIGNALS,
            "Punto Ciego de Nyquist Exacto",
            "Exact-Nyquist Blind Spot",
            "Una onda sin(2πft) muestreada en el límite exacto fₛ = 2f lee [0, 0, 0, ...], y f = 0.8fₛ parece idéntica a qué frecuencia?",
            "A wave sin(2πft) sampled at exact fₛ = 2f reads [0, 0, 0, ...], and f = 0.8fₛ aliases identically to which frequency?",
            listOf("0.2 fₛ (exige fₛ > 2f_max estricto)", "0.8 fₛ (basta fₛ ≥ 2f_max)"),
            listOf("0.2 fₛ (requires strict fₛ > 2f_max)", "0.8 fₛ (fₛ ≥ 2f_max suffices)"),
            0,
            "En tₖ=k/(2f), sin(πk)=0 siempre. Además, f_alias=|0.8fₛ−fₛ·round(0.8)|=0.2fₛ (efecto rueda de carreta).",
            "At tₖ=k/(2f), sin(πk)=0 identically. Meanwhile f_alias=|0.8fₛ−fₛ·round(0.8)|=0.2fₛ (wagon-wheel effect)."
        )
    )

    fun forLab(labId: StemLabId): ParadoxChallenge? =
        challenges.firstOrNull { it.labId == labId }
}

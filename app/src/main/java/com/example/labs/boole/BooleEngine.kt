package com.example.labs.boole

import kotlin.random.Random

/**
 * Pure JVM Boolean logic engine (zero android.* imports).
 * Covers AND, OR, XOR, NAND, NOR, NOT truth tables and De Morgan's Laws.
 */
enum class LogicGate(val symbol: String) {
    AND("AND"),
    OR("OR"),
    XOR("XOR"),
    NAND("NAND"),
    NOR("NOR"),
    NOT("NOT");

    fun evaluate(a: Boolean, b: Boolean): Boolean = when (this) {
        AND -> a && b
        OR -> a || b
        XOR -> a xor b
        NAND -> !(a && b)
        NOR -> !(a || b)
        NOT -> !a
    }
}

data class BooleChallenge(
    val expression: String,
    val expectedOutput: Boolean,
    val hintEn: String,
    val hintEs: String
)

object BooleEngine {

    fun truthTable(gate: LogicGate): List<Triple<Boolean, Boolean, Boolean>> {
        if (gate == LogicGate.NOT) {
            return listOf(
                Triple(false, false, gate.evaluate(false, false)),
                Triple(true, false, gate.evaluate(true, false))
            )
        }
        val bits = listOf(false, true)
        return bits.flatMap { a ->
            bits.map { b -> Triple(a, b, gate.evaluate(a, b)) }
        }
    }

    fun generateExamSet(count: Int = 5, random: Random = Random.Default): List<BooleChallenge> {
        val pool = mutableListOf(
            BooleChallenge("1 AND 0", false, "AND requires both inputs = 1.", "AND requiere ambas entradas = 1."),
            BooleChallenge("1 XOR 1", false, "XOR outputs 1 only when inputs differ.", "XOR da 1 solo si las entradas difieren."),
            BooleChallenge("0 XOR 1", true, "XOR outputs 1 when inputs differ.", "XOR da 1 cuando las entradas difieren."),
            BooleChallenge("1 NAND 1", false, "NAND = ¬(A·B) = ¬1 = 0.", "NAND = ¬(A·B) = ¬1 = 0."),
            BooleChallenge("0 NAND 1", true, "NAND = ¬(0·1) = ¬0 = 1.", "NAND = ¬(0·1) = ¬0 = 1."),
            BooleChallenge("0 NOR 0", true, "NOR = ¬(0+0) = ¬0 = 1.", "NOR = ¬(0+0) = ¬0 = 1."),
            BooleChallenge("1 NOR 0", false, "NOR = ¬(1+0) = ¬1 = 0.", "NOR = ¬(1+0) = ¬1 = 0."),
            BooleChallenge("¬(1 · 0) ≡ ¬1 + ¬0", true, "De Morgan: ¬(A·B) = ¬A + ¬B → 1.", "De Morgan: ¬(A·B) = ¬A + ¬B → 1."),
            BooleChallenge("¬(1 + 1) ≡ ¬1 · ¬1", false, "De Morgan: ¬(1+1) = 0 · 0 = 0.", "De Morgan: ¬(1+1) = 0 · 0 = 0."),
            BooleChallenge("¬(0 + 0) ≡ ¬0 · ¬0", true, "De Morgan: ¬(0+0) = 1 · 1 = 1.", "De Morgan: ¬(0+0) = 1 · 1 = 1.")
        )
        pool.shuffle(random)
        return pool.take(count.coerceIn(1, pool.size))
    }
}

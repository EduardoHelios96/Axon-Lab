package com.example.labs.shannon

import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.pow
import kotlin.random.Random

/**
 * Pure Kotlin JVM Information Theory & Error-Correction engine (0 android.*, 0 org.json.*).
 * Covers Shannon entropy, efficiency, cross-entropy, KL divergence, BSC capacity,
 * deterministic Huffman coding (Kraft-McMillan & Source Coding Theorem),
 * Hamming (7,4) syndrome codec, and Extended Hamming (8,4) SECDED.
 */
data class EntropyResult(
    val entropyBits: Double,
    val normalizedEfficiency: Double,
    val maxEntropyBits: Double
)

data class HuffmanNode(
    val id: Int,
    val symbol: String?,
    val prob: Double,
    val left: HuffmanNode? = null,
    val right: HuffmanNode? = null
) {
    val isLeaf: Boolean get() = left == null && right == null
}

data class HuffmanCodeItem(
    val symbol: String,
    val prob: Double,
    val bits: String
)

data class HuffmanResult(
    val root: HuffmanNode?,
    val codes: List<HuffmanCodeItem>,
    val expectedLengthBits: Double,
    val entropyBits: Double,
    val kraftSum: Double,
    val satisfiesKraft: Boolean,
    val satisfiesSourceBound: Boolean
)

data class HammingDecodeResult(
    val received: IntArray,
    val corrected: IntArray,
    val s1: Int,
    val s2: Int,
    val s4: Int,
    val syndromePos1Based: Int,
    val dataBits: IntArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is HammingDecodeResult) return false
        return received.contentEquals(other.received) &&
            corrected.contentEquals(other.corrected) &&
            s1 == other.s1 && s2 == other.s2 && s4 == other.s4 &&
            syndromePos1Based == other.syndromePos1Based &&
            dataBits.contentEquals(other.dataBits)
    }

    override fun hashCode(): Int {
        var r = received.contentHashCode()
        r = 31 * r + corrected.contentHashCode()
        r = 31 * r + syndromePos1Based
        return r
    }
}

enum class SecdedStatus {
    CLEAN,
    SINGLE_CORRECTED,
    DOUBLE_ERROR_DETECTED,
    OVERALL_PARITY_ERROR
}

data class SecdedDecodeResult(
    val status: SecdedStatus,
    val syndromePos1Based: Int,
    val overallParityXor: Int
)

enum class ShannonChallengeKind {
    KL_ASYMMETRY,
    HAMMING_SYNDROME,
    BSC_CAPACITY,
    HUFFMAN_OPTIMALITY
}

data class ShannonExamQuestion(
    val seed: Long,
    val kind: ShannonChallengeKind,
    val conceptTag: String,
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

object ShannonEngine {

    const val PROB_TOL: Double = 1e-6
    const val BOUND_EPS: Double = 1e-9

    fun isValidDistribution(probs: DoubleArray, tol: Double = PROB_TOL): Boolean {
        if (probs.isEmpty()) return false
        var sum = 0.0
        for (p in probs) {
            if (!p.isFinite() || p < -tol) return false
            sum += p
        }
        return abs(sum - 1.0) <= tol
    }

    fun normalize(rawWeights: DoubleArray): DoubleArray {
        val safe = rawWeights.map { if (it.isFinite() && it > 0.0) it else 0.0 }.toDoubleArray()
        val sum = safe.sum()
        if (sum <= 0.0) {
            val u = 1.0 / safe.size.coerceAtLeast(1)
            return DoubleArray(safe.size) { u }
        }
        return DoubleArray(safe.size) { safe[it] / sum }
    }

    fun entropy(probs: DoubleArray): EntropyResult {
        require(isValidDistribution(probs)) { "Distribution must be non-negative and sum to 1 ± 1e-6" }
        var h = 0.0
        for (raw in probs) {
            val p = if (raw < 0.0) 0.0 else raw
            if (p > 0.0) {
                h -= p * log2(p)
            }
        }
        val cleanH = if (h < 0.0 && h > -1e-12) 0.0 else h
        val maxH = if (probs.size <= 1) 0.0 else log2(probs.size.toDouble())
        val eff = if (maxH <= 0.0) 0.0 else (cleanH / maxH).coerceIn(0.0, 1.0)
        return EntropyResult(
            entropyBits = cleanH,
            normalizedEfficiency = eff,
            maxEntropyBits = maxH
        )
    }

    fun binaryEntropy(p: Double): Double {
        val cp = p.coerceIn(0.0, 1.0)
        if (cp <= 0.0 || cp >= 1.0) return 0.0
        return -(cp * log2(cp) + (1.0 - cp) * log2(1.0 - cp))
    }

    fun bscCapacity(crossoverProb: Double): Double =
        (1.0 - binaryEntropy(crossoverProb)).coerceIn(0.0, 1.0)

    fun crossEntropy(p: DoubleArray, q: DoubleArray): Double {
        require(p.size == q.size) { "Distributions must have identical support size" }
        require(isValidDistribution(p) && isValidDistribution(q)) { "Invalid probability distribution" }
        var h = 0.0
        for (i in p.indices) {
            val pi = if (p[i] < 0.0) 0.0 else p[i]
            val qi = if (q[i] < 0.0) 0.0 else q[i]
            if (pi > 0.0) {
                if (qi <= 0.0) return Double.POSITIVE_INFINITY
                h -= pi * log2(qi)
            }
        }
        return h
    }

    fun klDivergence(p: DoubleArray, q: DoubleArray): Double {
        require(p.size == q.size) { "Distributions must have identical support size" }
        require(isValidDistribution(p) && isValidDistribution(q)) { "Invalid probability distribution" }
        var kl = 0.0
        for (i in p.indices) {
            val pi = if (p[i] < 0.0) 0.0 else p[i]
            val qi = if (q[i] < 0.0) 0.0 else q[i]
            if (pi > 0.0) {
                if (qi <= 0.0) return Double.POSITIVE_INFINITY
                kl += pi * log2(pi / qi)
            }
        }
        return if (kl < 0.0 && kl > -1e-12) 0.0 else kl
    }

    /**
     * Deterministic Huffman code builder with tie-breaking by symbol ID.
     */
    fun buildHuffman(symbols: List<String>, probs: DoubleArray): HuffmanResult {
        require(symbols.size == probs.size && symbols.isNotEmpty()) { "Symbols and probs must match and be non-empty" }
        require(isValidDistribution(probs)) { "Invalid probability distribution" }

        val ent = entropy(probs).entropyBits
        data class QueueEntry(val node: HuffmanNode, val tieId: Int, val order: Int)

        val pq = PriorityQueue<QueueEntry>(
            compareBy<QueueEntry> { it.node.prob }
                .thenBy { it.tieId }
                .thenBy { it.order }
        )

        var nextId = 0
        for (i in symbols.indices) {
            val node = HuffmanNode(id = nextId++, symbol = symbols[i], prob = probs[i].coerceAtLeast(0.0))
            pq.add(QueueEntry(node, tieId = i, order = node.id))
        }

        if (pq.size == 1) {
            val only = pq.poll()!!
            val item = HuffmanCodeItem(only.node.symbol ?: "S0", only.node.prob, "0")
            val expectedL = item.prob * 1.0
            val kraft = 0.5
            return HuffmanResult(
                root = only.node,
                codes = listOf(item),
                expectedLengthBits = expectedL,
                entropyBits = ent,
                kraftSum = kraft,
                satisfiesKraft = kraft <= 1.0 + BOUND_EPS,
                satisfiesSourceBound = expectedL >= ent - BOUND_EPS && expectedL < ent + 1.0 + BOUND_EPS
            )
        }

        while (pq.size > 1) {
            val left = pq.poll()!!
            val right = pq.poll()!!
            val parent = HuffmanNode(
                id = nextId++,
                symbol = null,
                prob = left.node.prob + right.node.prob,
                left = left.node,
                right = right.node
            )
            pq.add(QueueEntry(parent, tieId = minOf(left.tieId, right.tieId), order = parent.id))
        }

        val root = pq.poll()!!.node
        val codeMap = mutableMapOf<String, String>()
        fun traverse(node: HuffmanNode, prefix: String) {
            if (node.isLeaf) {
                codeMap[node.symbol ?: ""] = prefix.ifEmpty { "0" }
                return
            }
            node.left?.let { traverse(it, prefix + "0") }
            node.right?.let { traverse(it, prefix + "1") }
        }
        traverse(root, "")

        val items = symbols.indices.map { i ->
            HuffmanCodeItem(
                symbol = symbols[i],
                prob = probs[i].coerceAtLeast(0.0),
                bits = codeMap[symbols[i]].orEmpty()
            )
        }

        var expectedL = 0.0
        var kraft = 0.0
        for (item in items) {
            val len = item.bits.length
            expectedL += item.prob * len
            kraft += 2.0.pow(-len.toDouble())
        }

        return HuffmanResult(
            root = root,
            codes = items,
            expectedLengthBits = expectedL,
            entropyBits = ent,
            kraftSum = kraft,
            satisfiesKraft = kraft <= 1.0 + BOUND_EPS,
            satisfiesSourceBound = expectedL >= ent - BOUND_EPS && expectedL < ent + 1.0 + BOUND_EPS
        )
    }

    /**
     * Hamming (7,4) even-parity encoder.
     * 1-indexed layout: [p1, p2, d1, p4, d2, d3, d4]
     */
    fun encodeHamming74(data4: IntArray): IntArray {
        require(data4.size == 4) { "Hamming (7,4) requires exactly 4 data bits" }
        val d1 = data4[0] and 1
        val d2 = data4[1] and 1
        val d3 = data4[2] and 1
        val d4 = data4[3] and 1
        val p1 = d1 xor d2 xor d4
        val p2 = d1 xor d3 xor d4
        val p4 = d2 xor d3 xor d4
        return intArrayOf(p1, p2, d1, p4, d2, d3, d4)
    }

    fun decodeHamming74(received7: IntArray): HammingDecodeResult {
        require(received7.size == 7) { "Hamming (7,4) codeword must have 7 bits" }
        val r = IntArray(7) { received7[it] and 1 }
        // Parity masks: p1:{1,3,5,7}, p2:{2,3,6,7}, p4:{4,5,6,7}
        val s1 = r[0] xor r[2] xor r[4] xor r[6]
        val s2 = r[1] xor r[2] xor r[5] xor r[6]
        val s4 = r[3] xor r[4] xor r[5] xor r[6]
        val pos = s1 + 2 * s2 + 4 * s4
        val corrected = r.copyOf()
        if (pos in 1..7) {
            corrected[pos - 1] = corrected[pos - 1] xor 1
        }
        val data = intArrayOf(corrected[2], corrected[4], corrected[5], corrected[6])
        return HammingDecodeResult(
            received = r,
            corrected = corrected,
            s1 = s1,
            s2 = s2,
            s4 = s4,
            syndromePos1Based = pos,
            dataBits = data
        )
    }

    /**
     * Extended Hamming (8,4) SECDED encoder: appends overall even parity bit p0 at index 7.
     */
    fun encodeHamming84Secded(data4: IntArray): IntArray {
        val h7 = encodeHamming74(data4)
        var p0 = 0
        for (b in h7) p0 = p0 xor b
        return intArrayOf(h7[0], h7[1], h7[2], h7[3], h7[4], h7[5], h7[6], p0)
    }

    fun decodeHamming84Secded(received8: IntArray): SecdedDecodeResult {
        require(received8.size == 8) { "Extended Hamming (8,4) codeword must have 8 bits" }
        val dec7 = decodeHamming74(received8.copyOfRange(0, 7))
        var overall = 0
        for (b in received8) overall = overall xor (b and 1)
        val status = when {
            dec7.syndromePos1Based == 0 && overall == 0 -> SecdedStatus.CLEAN
            dec7.syndromePos1Based == 0 && overall == 1 -> SecdedStatus.OVERALL_PARITY_ERROR
            dec7.syndromePos1Based != 0 && overall == 1 -> SecdedStatus.SINGLE_CORRECTED
            else -> SecdedStatus.DOUBLE_ERROR_DETECTED
        }
        return SecdedDecodeResult(status, dec7.syndromePos1Based, overall)
    }

    fun generateExamQuestion(seed: Long, reverseConstraint: Boolean = false): ShannonExamQuestion {
        val rng = Random(seed)
        val kind = ShannonChallengeKind.entries[rng.nextInt(ShannonChallengeKind.entries.size)]
        return when (kind) {
            ShannonChallengeKind.KL_ASYMMETRY -> {
                val p = doubleArrayOf(0.5, 0.5)
                val qChoices = listOf(0.25, 0.2, 0.1)
                val q0 = qChoices[rng.nextInt(qChoices.size)]
                val q = doubleArrayOf(q0, 1.0 - q0)
                val klPQ = klDivergence(p, q)
                val klQP = klDivergence(q, p)
                val pqGreater = klPQ > klQP
                val askSmaller = reverseConstraint
                val choosePQ = if (askSmaller) !pqGreater else pqGreater
                ShannonExamQuestion(
                    seed = seed,
                    kind = kind,
                    conceptTag = "kl_divergence",
                    promptEs = if (askSmaller) {
                        "Con P=[0.50, 0.50] y Q=[${"%.2f".format(q0)}, ${"%.2f".format(1 - q0)}], ¿cuál divergencia KL es MENOR?"
                    } else {
                        "Con P=[0.50, 0.50] y Q=[${"%.2f".format(q0)}, ${"%.2f".format(1 - q0)}], ¿cuál divergencia KL es MAYOR?"
                    },
                    promptEn = if (askSmaller) {
                        "Given P=[0.50, 0.50] and Q=[${"%.2f".format(q0)}, ${"%.2f".format(1 - q0)}], which KL divergence is SMALLER?"
                    } else {
                        "Given P=[0.50, 0.50] and Q=[${"%.2f".format(q0)}, ${"%.2f".format(1 - q0)}], which KL divergence is LARGER?"
                    },
                    optionsEs = listOf("D_KL(P ‖ Q)", "D_KL(Q ‖ P)"),
                    optionsEn = listOf("D_KL(P ‖ Q)", "D_KL(Q ‖ P)"),
                    correctOptionIndex = if (choosePQ) 0 else 1,
                    derivationEs = "D_KL(P‖Q) = ${"%.3f".format(klPQ)} bits vs. D_KL(Q‖P) = ${"%.3f".format(klQP)} bits. La divergencia KL es asimétrica.",
                    derivationEn = "D_KL(P‖Q) = ${"%.3f".format(klPQ)} bits vs. D_KL(Q‖P) = ${"%.3f".format(klQP)} bits. KL divergence is asymmetric."
                )
            }

            ShannonChallengeKind.HAMMING_SYNDROME -> {
                val data = IntArray(4) { rng.nextInt(2) }
                val encoded = encodeHamming74(data)
                val flipPos1 = 1 + rng.nextInt(7)
                val noisy = encoded.copyOf()
                noisy[flipPos1 - 1] = noisy[flipPos1 - 1] xor 1
                val dec = decodeHamming74(noisy)
                val distractor = ((flipPos1) % 7) + 1
                val opts = listOf(flipPos1, distractor).sorted()
                val correctIdx = opts.indexOf(flipPos1)
                val wordStr = noisy.joinToString("")
                ShannonExamQuestion(
                    seed = seed,
                    kind = kind,
                    conceptTag = "hamming_syndrome",
                    promptEs = "Trama Hamming (7,4) recibida: [$wordStr]. Síndrome (s4,s2,s1)=(${dec.s4},${dec.s2},${dec.s1}). ¿Qué bit (1–7) tiene error?",
                    promptEn = "Received Hamming (7,4) word: [$wordStr]. Syndrome (s4,s2,s1)=(${dec.s4},${dec.s2},${dec.s1}). Which bit (1–7) flipped?",
                    optionsEs = opts.map { "Posición $it" },
                    optionsEn = opts.map { "Bit position $it" },
                    correctOptionIndex = correctIdx,
                    derivationEs = "pos = s1 + 2·s2 + 4·s4 = ${dec.s1} + ${2 * dec.s2} + ${4 * dec.s4} = ${dec.syndromePos1Based}.",
                    derivationEn = "pos = s1 + 2·s2 + 4·s4 = ${dec.s1} + ${2 * dec.s2} + ${4 * dec.s4} = ${dec.syndromePos1Based}."
                )
            }

            ShannonChallengeKind.BSC_CAPACITY -> {
                val pChoices = listOf(0.0, 0.11, 0.5)
                val p = pChoices[rng.nextInt(pChoices.size)]
                val cap = bscCapacity(p)
                val isHigh = cap >= 0.5
                ShannonExamQuestion(
                    seed = seed,
                    kind = kind,
                    conceptTag = "bsc_capacity",
                    promptEs = "Canal Binario Simétrico con p = ${"%.2f".format(p)}. ¿La capacidad C = 1 − H_b(p) es ≥ 0.50 bits/uso?",
                    promptEn = "Binary Symmetric Channel with p = ${"%.2f".format(p)}. Is capacity C = 1 − H_b(p) ≥ 0.50 bits/use?",
                    optionsEs = listOf("Sí (C ≥ 0.50 bits)", "No (C < 0.50 bits)"),
                    optionsEn = listOf("Yes (C ≥ 0.50 bits)", "No (C < 0.50 bits)"),
                    correctOptionIndex = if (isHigh) 0 else 1,
                    derivationEs = "H_b(${"%.2f".format(p)}) = ${"%.3f".format(binaryEntropy(p))} ⇒ C = 1 − H_b = ${"%.3f".format(cap)} bits/uso.",
                    derivationEn = "H_b(${"%.2f".format(p)}) = ${"%.3f".format(binaryEntropy(p))} ⇒ C = 1 − H_b = ${"%.3f".format(cap)} bits/use."
                )
            }

            ShannonChallengeKind.HUFFMAN_OPTIMALITY -> {
                val probs = normalize(doubleArrayOf(1.0 + rng.nextInt(4), 1.0 + rng.nextInt(3), 1.0, 1.0))
                val huff = buildHuffman(listOf("A", "B", "C", "D"), probs)
                val isTight = abs(huff.expectedLengthBits - huff.entropyBits) < 0.15
                ShannonExamQuestion(
                    seed = seed,
                    kind = kind,
                    conceptTag = "huffman_source_bound",
                    promptEs = "Código Huffman con H(X)=${"%.2f".format(huff.entropyBits)} bits y L=${"%.2f".format(huff.expectedLengthBits)} bits. ¿La redundancia L−H es < 0.15 bits?",
                    promptEn = "Huffman code with H(X)=${"%.2f".format(huff.entropyBits)} bits and L=${"%.2f".format(huff.expectedLengthBits)} bits. Is redundancy L−H < 0.15 bits?",
                    optionsEs = listOf("Sí (L − H < 0.15)", "No (L − H ≥ 0.15)"),
                    optionsEn = listOf("Yes (L − H < 0.15)", "No (L − H ≥ 0.15)"),
                    correctOptionIndex = if (isTight) 0 else 1,
                    derivationEs = "Redundancia L − H = ${"%.3f".format(huff.expectedLengthBits - huff.entropyBits)} bits. Kraft Σ2⁻ˡ = ${"%.2f".format(huff.kraftSum)} ≤ 1.",
                    derivationEn = "Redundancy L − H = ${"%.3f".format(huff.expectedLengthBits - huff.entropyBits)} bits. Kraft Σ2⁻ˡ = ${"%.2f".format(huff.kraftSum)} ≤ 1."
                )
            }
        }
    }
}

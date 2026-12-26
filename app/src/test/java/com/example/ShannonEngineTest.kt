package com.example

import com.example.labs.shannon.SecdedStatus
import com.example.labs.shannon.ShannonEngine
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShannonEngineTest {

    @Test
    fun entropy_uniformDeterministicAndNormalizedEfficiency() {
        val uniform4 = ShannonEngine.entropy(doubleArrayOf(0.25, 0.25, 0.25, 0.25))
        assertEquals(2.0, uniform4.entropyBits, 1e-12)
        assertEquals(1.0, uniform4.normalizedEfficiency, 1e-12)

        val det = ShannonEngine.entropy(doubleArrayOf(1.0, 0.0, 0.0, 0.0))
        assertEquals(0.0, det.entropyBits, 1e-12)
        assertEquals(0.0, det.normalizedEfficiency, 1e-12)

        assertEquals(1.0, ShannonEngine.bscCapacity(0.0), 1e-12)
        assertEquals(0.0, ShannonEngine.bscCapacity(0.5), 1e-12)
        assertEquals(1.0, ShannonEngine.bscCapacity(1.0), 1e-12)
    }

    @Test
    fun klDivergence_asymmetryAndZeroSupportInfinity() {
        val p = doubleArrayOf(0.5, 0.5)
        val q = doubleArrayOf(0.25, 0.75)
        val klPQ = ShannonEngine.klDivergence(p, q)
        val klQP = ShannonEngine.klDivergence(q, p)
        assertTrue(klPQ > 0.0)
        assertTrue(klQP > 0.0)
        assertNotEquals(klPQ, klQP, 1e-6)

        // Zero support in Q where P > 0 -> +Infinity
        val qZero = doubleArrayOf(1.0, 0.0)
        assertEquals(Double.POSITIVE_INFINITY, ShannonEngine.klDivergence(p, qZero), 0.0)
        assertEquals(Double.POSITIVE_INFINITY, ShannonEngine.crossEntropy(p, qZero), 0.0)
    }

    @Test
    fun huffman_kraftSumAndSourceCodingBound() {
        val uniform = ShannonEngine.buildHuffman(listOf("A", "B", "C", "D"), doubleArrayOf(0.25, 0.25, 0.25, 0.25))
        assertEquals(1.0, uniform.kraftSum, 1e-12)
        assertEquals(2.0, uniform.expectedLengthBits, 1e-12)
        assertTrue(uniform.satisfiesKraft)
        assertTrue(uniform.satisfiesSourceBound)

        val skewed = ShannonEngine.buildHuffman(listOf("A", "B", "C", "D"), doubleArrayOf(0.5, 0.25, 0.125, 0.125))
        assertEquals(1.0, skewed.kraftSum, 1e-12)
        assertEquals(skewed.entropyBits, skewed.expectedLengthBits, 1e-12)
        assertTrue(skewed.satisfiesSourceBound)

        val nonDyadic = ShannonEngine.buildHuffman(listOf("A", "B", "C", "D"), doubleArrayOf(0.45, 0.25, 0.20, 0.10))
        assertTrue(nonDyadic.kraftSum <= 1.0 + 1e-9)
        assertTrue(nonDyadic.expectedLengthBits >= nonDyadic.entropyBits - 1e-9)
        assertTrue(nonDyadic.expectedLengthBits < nonDyadic.entropyBits + 1.0 + 1e-9)
        // Prefix-free check
        val codes = nonDyadic.codes.map { it.bits }
        for (i in codes.indices) {
            for (j in codes.indices) {
                if (i != j) assertTrue(!codes[i].startsWith(codes[j]))
            }
        }
    }

    @Test
    fun hamming74_recoversAllSevenSingleBitFlipsAndSecdedDetectsDoubleFlip() {
        val data = intArrayOf(1, 0, 1, 1)
        val encoded7 = ShannonEngine.encodeHamming74(data)
        val clean = ShannonEngine.decodeHamming74(encoded7)
        assertEquals(0, clean.syndromePos1Based)
        assertArrayEquals(data, clean.dataBits)

        for (flipPos0 in 0 until 7) {
            val noisy = encoded7.copyOf()
            noisy[flipPos0] = noisy[flipPos0] xor 1
            val dec = ShannonEngine.decodeHamming74(noisy)
            assertEquals("Expected syndrome ${flipPos0 + 1}", flipPos0 + 1, dec.syndromePos1Based)
            assertArrayEquals(encoded7, dec.corrected)
            assertArrayEquals(data, dec.dataBits)
        }

        // Extended Hamming (8,4) SECDED
        val enc8 = ShannonEngine.encodeHamming84Secded(data)
        assertEquals(SecdedStatus.CLEAN, ShannonEngine.decodeHamming84Secded(enc8).status)

        val single = enc8.copyOf().also { it[2] = it[2] xor 1 }
        val singleRes = ShannonEngine.decodeHamming84Secded(single)
        assertEquals(SecdedStatus.SINGLE_CORRECTED, singleRes.status)
        assertEquals(3, singleRes.syndromePos1Based)

        val dbl = enc8.copyOf().also {
            it[2] = it[2] xor 1
            it[5] = it[5] xor 1
        }
        assertEquals(SecdedStatus.DOUBLE_ERROR_DETECTED, ShannonEngine.decodeHamming84Secded(dbl).status)
    }

    @Test
    fun seededExamQuestionIsDeterministic() {
        val q1 = ShannonEngine.generateExamQuestion(777L)
        val q2 = ShannonEngine.generateExamQuestion(777L)
        assertEquals(q1, q2)
    }
}

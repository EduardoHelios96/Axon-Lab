package com.example

import com.example.labs.signals.SignalsEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Pure JVM unit tests for SignalsEngine (no Robolectric, zero android.*, zero org.json).
 */
class SignalsEngineTest {

    @Test
    fun `exact alias folding matches expected frequencies and guards non-positive fs`() {
        assertEquals(30.0, SignalsEngine.aliasFrequency(70.0, 100.0), 1e-9)
        assertEquals(30.0, SignalsEngine.aliasFrequency(130.0, 100.0), 1e-9)
        assertEquals(20.0, SignalsEngine.aliasFrequency(180.0, 100.0), 1e-9)
        assertEquals(0.0, SignalsEngine.aliasFrequency(70.0, 0.0), 1e-9)
        assertEquals(0.0, SignalsEngine.aliasFrequency(70.0, -50.0), 1e-9)

        assertTrue(SignalsEngine.isAliasing(50.0, 100.0)) // strict fs > 2f
        assertFalse(SignalsEngine.isAliasing(40.0, 100.0))
        assertTrue(SignalsEngine.isAliasing(20.0, 0.0))
    }

    @Test
    fun `non-power-of-two dft and idft round-trip and parseval identity hold within 1e-6`() {
        val n = 37
        val fs = 100.0
        val signal = SignalsEngine.sampleDualTone(f1Hz = 11.0, a1 = 1.2, f2Hz = 27.0, a2 = 0.7, sampleRateHz = fs, n = n)
        val spectrum = SignalsEngine.computeDft(signal, fs)
        assertEquals(fs / n, spectrum.binResolutionHz, 1e-9)
        assertTrue("Parseval error too high: ${spectrum.parsevalError}", spectrum.parsevalError < 1e-6)

        val reconstructed = SignalsEngine.idftReal(spectrum.real, spectrum.imag)
        val maxErr = SignalsEngine.maxReconstructionError(signal, reconstructed)
        assertTrue("IDFT reconstruction error too high: $maxErr", maxErr < 1e-6)
    }

    @Test
    fun `hann window endpoints are exactly zero and peak is centered`() {
        val win = SignalsEngine.hannWindow(33)
        assertEquals(0.0, win.first(), 1e-12)
        assertEquals(0.0, win.last(), 1e-12)
        assertEquals(1.0, win[16], 1e-12)
    }

    @Test
    fun `exact nyquist sampling zeros out pure sine wave proving strict inequality`() {
        val f = 25.0
        val fs = 50.0 // exact 2*f
        for (k in 0 until 20) {
            val t = k / fs
            val sample = sin(2.0 * PI * f * t)
            assertTrue("Expected zero at exact Nyquist sample $k, got $sample", abs(sample) < 1e-12)
        }
        assertTrue(SignalsEngine.isAliasing(f, fs))
    }
}

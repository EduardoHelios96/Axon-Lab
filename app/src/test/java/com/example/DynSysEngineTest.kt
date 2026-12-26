package com.example

import com.example.labs.dynsys.DynSysEngine
import com.example.labs.dynsys.DynSysParams
import com.example.labs.dynsys.DynSysPreset
import com.example.labs.dynsys.LinearStabilityClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Pure JVM unit tests for DynSysEngine (no Robolectric, zero android.*, zero org.json).
 */
class DynSysEngineTest {

    @Test
    fun `linear classifier handles all equilibrium classes accurately`() {
        assertEquals(LinearStabilityClass.SADDLE, DynSysEngine.classifyLinear(1.0, 0.0, 0.0, -2.0).stabilityClass)
        assertEquals(LinearStabilityClass.DEGENERATE_LINE, DynSysEngine.classifyLinear(2.0, 4.0, 1.0, 2.0).stabilityClass)
        assertEquals(LinearStabilityClass.CENTER, DynSysEngine.classifyLinear(0.0, 1.0, -1.0, 0.0).stabilityClass)
        assertEquals(LinearStabilityClass.STABLE_NODE, DynSysEngine.classifyLinear(-3.0, 0.0, 0.0, -1.0).stabilityClass)
        assertEquals(LinearStabilityClass.STABLE_IMPROPER_NODE, DynSysEngine.classifyLinear(-2.0, 1.0, 0.0, -2.0).stabilityClass)
        assertEquals(LinearStabilityClass.STABLE_SPIRAL, DynSysEngine.classifyLinear(-1.0, 2.0, -2.0, -1.0).stabilityClass)
        assertEquals(LinearStabilityClass.UNSTABLE_NODE, DynSysEngine.classifyLinear(3.0, 0.0, 0.0, 1.0).stabilityClass)
        assertEquals(LinearStabilityClass.UNSTABLE_IMPROPER_NODE, DynSysEngine.classifyLinear(2.0, 1.0, 0.0, 2.0).stabilityClass)
        assertEquals(LinearStabilityClass.UNSTABLE_SPIRAL, DynSysEngine.classifyLinear(1.0, 2.0, -2.0, 1.0).stabilityClass)
    }

    @Test
    fun `forward euler matches exact energy growth factor while rk4 preserves harmonic center energy`() {
        val h = 0.2
        val steps = 50
        val params = DynSysParams(preset = DynSysPreset.HARMONIC_CENTER)
        val e0 = DynSysEngine.harmonicEnergy(1.0, 0.0)

        val euler = DynSysEngine.integrateEuler(1.0, 0.0, h, steps, params)
        assertFalse(euler.diverged)
        val expectedEulerEnergy = e0 * DynSysEngine.eulerHarmonicEnergyFactor(h, steps)
        assertEquals(expectedEulerEnergy, euler.finalEnergy, 1e-4)

        val rk4 = DynSysEngine.integrateRk4(1.0, 0.0, h, steps, params)
        assertFalse(rk4.diverged)
        assertTrue("RK4 energy drift must stay tiny, got ${abs(rk4.finalEnergy - e0)}", abs(rk4.finalEnergy - e0) < 1e-3)
    }

    @Test
    fun `logistic fixed points and lyapunov exponent behave accurately with guards`() {
        val fp05 = DynSysEngine.logisticFixedPoints(0.5)
        assertEquals(1, fp05.size)
        assertEquals(0.0, fp05[0].xStar, 1e-9)
        assertTrue(fp05[0].stable)

        val fp25 = DynSysEngine.logisticFixedPoints(2.5)
        assertEquals(2, fp25.size)
        assertFalse(fp25[0].stable)
        assertEquals(0.6, fp25[1].xStar, 1e-9)
        assertTrue(fp25[1].stable)

        val chaos = DynSysEngine.logisticLyapunov(3.9, x0Raw = 0.27, burnIn = 300, samples = 600)
        assertTrue("Expected positive Lyapunov at r=3.9, got ${chaos.exponent}", chaos.exponent > 0.0)
        assertTrue(chaos.isChaotic)

        val periodic = DynSysEngine.logisticLyapunov(2.5, x0Raw = 0.27, burnIn = 200, samples = 300)
        assertFalse(periodic.isChaotic)
        assertTrue(periodic.exponent < 0.0)

        // Superstable guard at x0 = 0.5, r = 2.0 (f'(0.5) = 0 -> never NaN)
        val superstable = DynSysEngine.logisticLyapunov(2.0, x0Raw = 0.5, burnIn = 10, samples = 50)
        assertTrue(superstable.isSuperstable)
        assertFalse(superstable.exponent.isNaN())
    }

    @Test
    fun `integrator divergence guard triggers cleanly on explosive linear system`() {
        val explosive = DynSysParams(preset = DynSysPreset.LINEAR_2X2, a = 10.0, b = 0.0, c = 0.0, d = 10.0)
        val traj = DynSysEngine.integrateEuler(100.0, 100.0, h = 0.5, steps = 50, params = explosive)
        assertTrue(traj.diverged)

        val bif = DynSysEngine.buildBifurcationBuffers(2.5, 4.0, rSteps = 20, burnIn = 30, keepPerR = 4, seed = 7L)
        assertEquals(80, bif.count)
    }
}

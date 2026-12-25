package com.example

import com.example.labs.physio.AbgDisorder
import com.example.labs.physio.InhibitorType
import com.example.labs.physio.IonSpecies
import com.example.labs.physio.PhysioEngine
import com.example.labs.physio.TrendVector
import com.example.labs.physio.WintersStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhysioEngineTest {

    @Test
    fun hendersonHasselbalchAndAnionGapMatchStandardValues() {
        val abg = PhysioEngine.computeAbg(hco3 = 24.0, paCo2 = 40.0, na = 140.0, cl = 104.0)
        // 6.1 + log10(24 / 1.2) = 7.40103
        assertEquals(7.401, abg.pH, 0.002)
        assertEquals(12.0, abg.anionGap, 1e-6)
        assertFalse(abg.isHighAnionGap)
        assertEquals(AbgDisorder.NORMAL, abg.primaryDisorder)
    }

    @Test
    fun wintersFormulaDetectsCompensatedAndMixedDisorders() {
        // HCO3 = 12 -> expected PaCO2 = 1.5*12 + 8 = 26 ± 2 mmHg
        val comp = PhysioEngine.computeAbg(hco3 = 12.0, paCo2 = 26.0, na = 140.0, cl = 104.0)
        assertEquals(AbgDisorder.METABOLIC_ACIDOSIS, comp.primaryDisorder)
        assertEquals(26.0, comp.wintersExpectedPaCo2!!, 1e-6)
        assertEquals(WintersStatus.COMPENSATED, comp.wintersStatus)
        assertTrue(comp.isHighAnionGap) // 140 - 116 = 24

        val mixedAcid = PhysioEngine.computeAbg(hco3 = 12.0, paCo2 = 34.0)
        assertEquals(WintersStatus.CONCOMITANT_RESP_ACIDOSIS, mixedAcid.wintersStatus)

        val mixedAlk = PhysioEngine.computeAbg(hco3 = 12.0, paCo2 = 20.0)
        assertEquals(WintersStatus.CONCOMITANT_RESP_ALKALOSIS, mixedAlk.wintersStatus)
    }

    @Test
    fun nernstPotassiumAndSodiumMatchBiophysicsAt37C() {
        val k = PhysioEngine.computeNernst(IonSpecies.K, outMm = 4.0, inMm = 140.0)
        // 61.5 * log10(4/140) ≈ -94.96 mV
        assertEquals(-94.96, k.equilibriumMv, 0.2)

        val na = PhysioEngine.computeNernst(IonSpecies.NA, outMm = 145.0, inMm = 15.0)
        // 61.5 * log10(145/15) ≈ +60.6 mV
        assertEquals(60.6, na.equilibriumMv, 0.2)
    }

    @Test
    fun osmolarityClearancePkAndInhibitionAreExact() {
        // 2*140 + 90/18 + 14/2.8 = 280 + 5 + 5 = 290 mOsm/kg
        assertEquals(290.0, PhysioEngine.computeOsmolarity(140.0, 90.0, 14.0), 1e-6)
        assertEquals(120.0, PhysioEngine.computeClearance(urineConc = 120.0, urineFlowMlMin = 1.5, plasmaConc = 1.5), 1e-6)

        // t½ = 0.693 * 40 / 5 = 5.544 h
        val pk = PhysioEngine.computePk(c0 = 100.0, vdL = 40.0, clLph = 5.0)
        assertEquals(5.544, pk.halfLifeHours, 1e-3)
        assertEquals(50.0, pk.concentrationAt(pk.halfLifeHours), 0.15)

        assertEquals(TrendVector.UP, InhibitorType.COMPETITIVE.kmEffect)
        assertEquals(TrendVector.STABLE, InhibitorType.COMPETITIVE.vmaxEffect)
        assertEquals(TrendVector.STABLE, InhibitorType.NON_COMPETITIVE.kmEffect)
        assertEquals(TrendVector.DOWN, InhibitorType.NON_COMPETITIVE.vmaxEffect)
        assertEquals(TrendVector.DOWN, InhibitorType.UNCOMPETITIVE.kmEffect)
        assertEquals(TrendVector.DOWN, InhibitorType.UNCOMPETITIVE.vmaxEffect)
    }
}

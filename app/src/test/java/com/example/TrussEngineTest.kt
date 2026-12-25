package com.example

import com.example.labs.truss.ForceKind
import com.example.labs.truss.PointLoad
import com.example.labs.truss.TrussEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class TrussEngineTest {

    @Test
    fun `all built-in truss geometries are determinate and satisfy global equilibrium`() {
        TrussEngine.geometries.forEach { model ->
            assertTrue("${model.id} must satisfy m+r=2j", model.isStaticallyDeterminate)
            val sol = TrussEngine.solve(
                model,
                listOf(PointLoad(model.defaultLoadJointId, model.defaultLoadKn, -90.0))
            )
            assertTrue("${model.id} must satisfy equilibrium", sol.isEquilibriumSatisfied)
            assertTrue(abs(sol.residualFxKn) <= TrussEngine.RESIDUAL_TOL)
            assertTrue(abs(sol.residualFyKn) <= TrussEngine.RESIDUAL_TOL)
            assertTrue(abs(sol.residualMomentKnM) <= TrussEngine.RESIDUAL_TOL)
            assertTrue(sol.maxJointResidualKn <= TrussEngine.RESIDUAL_TOL)
        }
    }

    @Test
    fun `triangular frame matches exact analytical tension and compression forces`() {
        // A(0,0) pin, B(4,0) roller, C(2,2.5), P=10 kN down at C
        // Reactions: Ry_A = Ry_B = 5 kN, Rx_A = 0
        // tan(theta) = 2.5 / 2.0 = 1.25 -> F_AB = +5 / 1.25 = +4.0 kN (Tension)
        // F_AC = F_BC = -sqrt(5^2 + 4^2) = -sqrt(41) ≈ -6.40312 kN (Compression)
        val model = TrussEngine.geometries.first { it.id == "triangular" }
        val sol = TrussEngine.solve(model, listOf(PointLoad("C", 10.0, -90.0)))
        val byId = sol.memberForces.associateBy { it.memberId }

        assertEquals(4.0, byId["AB"]!!.forceKn, 1e-4)
        assertEquals(ForceKind.TENSION, byId["AB"]!!.kind)
        assertEquals(-kotlin.math.sqrt(41.0), byId["AC"]!!.forceKn, 1e-4)
        assertEquals(ForceKind.COMPRESSION, byId["AC"]!!.kind)
        assertEquals(-kotlin.math.sqrt(41.0), byId["BC"]!!.forceKn, 1e-4)
        assertEquals(ForceKind.COMPRESSION, byId["BC"]!!.kind)
    }

    @Test
    fun `pratt 2-bay truss identifies zero-force tension and compression members`() {
        val pratt = TrussEngine.geometries.first { it.id == "pratt" }
        val sol = TrussEngine.solve(pratt, listOf(PointLoad("B", 10.0, -90.0)))
        val byId = sol.memberForces.associateBy { it.memberId }

        assertEquals(ForceKind.ZERO_FORCE, byId["AD"]!!.kind)
        assertEquals(ForceKind.ZERO_FORCE, byId["DE"]!!.kind)
        assertEquals(ForceKind.ZERO_FORCE, byId["CF"]!!.kind)
        assertEquals(ForceKind.ZERO_FORCE, byId["EF"]!!.kind)
        assertEquals(10.0, byId["BE"]!!.forceKn, 1e-4)
        assertEquals(ForceKind.TENSION, byId["BE"]!!.kind)
        assertEquals(ForceKind.COMPRESSION, byId["AE"]!!.kind)
        assertEquals(ForceKind.COMPRESSION, byId["EC"]!!.kind)
    }

    @Test
    fun `indeterminate truss fails determinacy check before solving`() {
        val tri = TrussEngine.geometries.first { it.id == "triangular" }
        val extra = tri.copy(members = tri.members + tri.members.first().copy(id = "DUP"))
        assertFalse(extra.isStaticallyDeterminate)
        val sol = TrussEngine.solve(extra, listOf(PointLoad("C", 10.0, -90.0)))
        assertFalse(sol.isDeterminate)
    }
}

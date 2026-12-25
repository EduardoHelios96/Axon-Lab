package com.example

import com.example.labs.optik.OpticalMedium
import com.example.labs.optik.OpticalSurface
import com.example.labs.optik.OptikEngine
import com.example.labs.optik.SurfaceKind
import com.example.labs.optik.Vec2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.asin
import kotlin.math.sin

class OptikEngineTest {

    @Test
    fun `plane mirror reflection satisfies theta_i equals theta_r`() {
        val mirror = OpticalSurface("m", Vec2(0.0, 5.0), Vec2(10.0, 5.0), SurfaceKind.MIRROR)
        val origin = Vec2(1.0, 1.0)
        val dir = OptikEngine.directionFromAngleDeg(45.0) // hits (5, 5) at 45 deg incidence

        val trace = OptikEngine.trace(origin, dir, listOf(mirror), maxBounces = 8)
        val bounce = trace.primaryBounce
        assertNotNull(bounce)
        assertEquals(45.0, bounce!!.thetaIDeg, 1e-4)
        assertEquals(bounce.thetaIDeg, bounce.thetaRDeg, 1e-6)
        assertFalse(bounce.isTir)
    }

    @Test
    fun `snell refraction matches analytical air to crown glass angle`() {
        val boundary = OpticalSurface(
            id = "b",
            a = Vec2(0.0, 5.0),
            b = Vec2(10.0, 5.0),
            kind = SurfaceKind.BOUNDARY,
            nPos = OpticalMedium.CROWN_GLASS.refractiveIndex,
            nNeg = OpticalMedium.AIR.refractiveIndex
        )
        val dir = OptikEngine.directionFromAngleDeg(45.0) // θi = 45°
        val trace = OptikEngine.trace(
            origin = Vec2(1.0, 1.0),
            initialDir = dir,
            surfaces = listOf(boundary),
            initialRefractiveIndex = OpticalMedium.AIR.refractiveIndex
        )
        val bounce = trace.primaryBounce!!
        val expectedSinT = (OpticalMedium.AIR.refractiveIndex / OpticalMedium.CROWN_GLASS.refractiveIndex) * sin(Math.toRadians(45.0))
        val expectedThetaTDeg = Math.toDegrees(asin(expectedSinT))

        assertFalse(bounce.isTir)
        assertEquals(45.0, bounce.thetaIDeg, 1e-4)
        assertEquals(expectedThetaTDeg, bounce.thetaTDeg!!, 1e-4)
    }

    @Test
    fun `diamond to air computes exact critical angle and triggers TIR strictly above theta_c`() {
        val n1 = OpticalMedium.DIAMOND.refractiveIndex
        val n2 = OpticalMedium.AIR.refractiveIndex
        val expectedCrit = Math.toDegrees(asin(n2 / n1))
        val crit = OptikEngine.criticalAngleDeg(n1, n2)!!
        assertEquals(expectedCrit, crit, 1e-6)
        assertNull(OptikEngine.criticalAngleDeg(n2, n1))

        val boundary = OpticalSurface(
            id = "diamond_air",
            a = Vec2(0.0, 5.0),
            b = Vec2(10.0, 5.0),
            kind = SurfaceKind.BOUNDARY,
            nPos = n2,
            nNeg = n1
        )
        // Below critical angle: beam launch 72° -> θi = 18° < 24.4° -> transmits
        val subCritTrace = OptikEngine.trace(Vec2(1.4, 2.4), OptikEngine.directionFromAngleDeg(72.0), listOf(boundary), n1)
        assertFalse(subCritTrace.primaryBounce!!.isTir)
        assertNotNull(subCritTrace.primaryBounce!!.thetaTDeg)

        // Above critical angle: beam launch 45° -> θi = 45° > 24.4° -> TIR
        val tirTrace = OptikEngine.trace(Vec2(1.4, 2.4), OptikEngine.directionFromAngleDeg(45.0), listOf(boundary), n1)
        assertTrue(tirTrace.primaryBounce!!.isTir)
        assertNull(tirTrace.primaryBounce!!.thetaTDeg)
        assertEquals(45.0, tirTrace.primaryBounce!!.thetaRDeg, 1e-4)
    }

    @Test
    fun `challenge target hit works on diamond TIR receiver`() {
        val challenge = OptikEngine.challenges.first { it.id == "diamond_tir" }
        val surfaces = OptikEngine.buildSceneSurfaces(
            challenge = challenge,
            medium1 = OpticalMedium.DIAMOND,
            medium2 = OpticalMedium.AIR,
            surfaceAngleDeg = 0.0
        )
        val trace = OptikEngine.trace(
            origin = OptikEngine.SOURCE_ORIGIN,
            initialDir = OptikEngine.directionFromAngleDeg(45.0),
            surfaces = surfaces,
            initialRefractiveIndex = OpticalMedium.DIAMOND.refractiveIndex,
            targetCenter = challenge.targetCenter,
            targetRadius = challenge.targetRadius
        )
        assertTrue(trace.hitTarget)
        assertTrue(trace.primaryBounce!!.isTir)
    }
}

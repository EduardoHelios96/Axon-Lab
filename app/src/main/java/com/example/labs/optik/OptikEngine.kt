package com.example.labs.optik

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure JVM geometric optics engine (zero android.* imports).
 * Implements exact 2D ray-segment intersection, Law of Reflection,
 * Snell's Law refraction, and Total Internal Reflection (TIR).
 */
enum class OpticalMedium(
    val id: String,
    val labelEn: String,
    val labelEs: String,
    val refractiveIndex: Double
) {
    AIR("air", "Air", "Aire", 1.0003),
    WATER("water", "Water", "Agua", 1.333),
    CROWN_GLASS("glass", "Crown Glass", "Vidrio Crown", 1.52),
    DIAMOND("diamond", "Diamond", "Diamante", 2.417);

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
}

data class Vec2(val x: Double, val y: Double) {
    operator fun plus(o: Vec2): Vec2 = Vec2(x + o.x, y + o.y)
    operator fun minus(o: Vec2): Vec2 = Vec2(x - o.x, y - o.y)
    operator fun times(s: Double): Vec2 = Vec2(x * s, y * s)
    operator fun unaryMinus(): Vec2 = Vec2(-x, -y)

    fun dot(o: Vec2): Double = x * o.x + y * o.y
    fun cross(o: Vec2): Double = x * o.y - y * o.x
    fun length(): Double = sqrt(x * x + y * y)
    fun distanceTo(o: Vec2): Double = (this - o).length()

    fun normalized(): Vec2 {
        val len = length()
        return if (len > 1e-12) Vec2(x / len, y / len) else Vec2(1.0, 0.0)
    }

    /** Left-hand unit perpendicular vector (-y, x). */
    fun perp(): Vec2 = Vec2(-y, x).normalized()
}

enum class SurfaceKind { MIRROR, BOUNDARY, ABSORBER }

data class OpticalSurface(
    val id: String,
    val a: Vec2,
    val b: Vec2,
    val kind: SurfaceKind,
    /** Refractive index on the +normal side (left of a->b). */
    val nPos: Double = OpticalMedium.AIR.refractiveIndex,
    /** Refractive index on the -normal side (right of a->b). */
    val nNeg: Double = OpticalMedium.CROWN_GLASS.refractiveIndex
) {
    val baseNormal: Vec2 = (b - a).perp()
}

data class RaySegment(
    val start: Vec2,
    val end: Vec2,
    val bounceIndex: Int,
    val refractiveIndex: Double,
    val isTirAfter: Boolean = false
)

data class BounceEvent(
    val surfaceId: String,
    val kind: SurfaceKind,
    val point: Vec2,
    val normal: Vec2,
    val thetaIDeg: Double,
    val thetaRDeg: Double,
    val thetaTDeg: Double?,
    val criticalAngleDeg: Double?,
    val n1: Double,
    val n2: Double,
    val isTir: Boolean
)

data class TraceResult(
    val segments: List<RaySegment>,
    val bounces: List<BounceEvent>,
    val hitTarget: Boolean,
    val targetCenter: Vec2?,
    val targetRadius: Double
) {
    val primaryBounce: BounceEvent? get() = bounces.firstOrNull()
}

data class OptikChallenge(
    val id: String,
    val titleEn: String,
    val titleEs: String,
    val promptEn: String,
    val promptEs: String,
    val isBoundaryMode: Boolean,
    val defaultMedium1: OpticalMedium,
    val defaultMedium2: OpticalMedium,
    val defaultSourceAngleDeg: Double,
    val defaultSurfaceAngleDeg: Double,
    val targetCenter: Vec2,
    val targetRadius: Double
)

object OptikEngine {

    const val EPS: Double = 1e-6
    const val DEFAULT_MAX_BOUNCES: Int = 8
    const val WORLD_WIDTH: Double = 10.0
    const val WORLD_HEIGHT: Double = 10.0

    val SOURCE_ORIGIN: Vec2 = Vec2(1.4, 2.4)

    val challenges: List<OptikChallenge> = listOf(
        OptikChallenge(
            id = "mirror_hit",
            titleEn = "1. Reflection",
            titleEs = "1. Reflexión",
            promptEn = "Adjust the mirror angle so θi = θr hits the receiver.",
            promptEs = "Ajusta el espejo para que θi = θr alcance el receptor.",
            isBoundaryMode = false,
            defaultMedium1 = OpticalMedium.AIR,
            defaultMedium2 = OpticalMedium.AIR,
            defaultSourceAngleDeg = 35.8,
            defaultSurfaceAngleDeg = 14.0,
            targetCenter = Vec2(8.6, 2.4),
            targetRadius = 0.55
        ),
        OptikChallenge(
            id = "snell_glass",
            titleEn = "2. Snell Refraction",
            titleEs = "2. Refracción Snell",
            promptEn = "Steer the refracted ray into the receiver (Air → Glass).",
            promptEs = "Dirige el rayo refractado al receptor (Aire → Vidrio).",
            isBoundaryMode = true,
            defaultMedium1 = OpticalMedium.AIR,
            defaultMedium2 = OpticalMedium.CROWN_GLASS,
            defaultSourceAngleDeg = 60.0,
            defaultSurfaceAngleDeg = 0.0,
            targetCenter = Vec2(5.68, 8.2),
            targetRadius = 0.55
        ),
        OptikChallenge(
            id = "diamond_tir",
            titleEn = "3. Diamond TIR",
            titleEs = "3. Reflexión Total",
            promptEn = "Exceed θc ≈ 24.4° (Diamond → Air) to bounce into the target.",
            promptEs = "Supera θc ≈ 24.4° (Diamante → Aire) para alcanzar el blanco.",
            isBoundaryMode = true,
            defaultMedium1 = OpticalMedium.DIAMOND,
            defaultMedium2 = OpticalMedium.AIR,
            defaultSourceAngleDeg = 72.0,
            defaultSurfaceAngleDeg = 0.0,
            targetCenter = Vec2(6.6, 2.4),
            targetRadius = 0.55
        )
    )

    fun directionFromAngleDeg(angleDeg: Double): Vec2 {
        val rad = Math.toRadians(angleDeg)
        return Vec2(cos(rad), sin(rad)).normalized()
    }

    /**
     * Exact critical angle θc = arcsin(n2 / n1) in degrees, or null when n1 <= n2.
     */
    fun criticalAngleDeg(n1: Double, n2: Double): Double? {
        if (n1 <= n2 || n1 <= EPS || n2 <= 0.0) return null
        val ratio = (n2 / n1).coerceIn(0.0, 1.0)
        return Math.toDegrees(asin(ratio))
    }

    /**
     * Exact ray-segment intersection solving o + t*d = a + u*(b-a).
     * Returns hit distance t (> EPS) and point, or null if no intersection.
     */
    fun intersectRaySegment(origin: Vec2, dir: Vec2, surface: OpticalSurface): Pair<Double, Vec2>? {
        val s = surface.b - surface.a
        val denom = dir.cross(s)
        if (abs(denom) < 1e-12) return null

        val ao = surface.a - origin
        val t = ao.cross(s) / denom
        val u = ao.cross(dir) / denom

        if (t > EPS && u >= -1e-9 && u <= 1.0 + 1e-9) {
            return t to (origin + dir * t)
        }
        return null
    }

    /** Computes normalized reflection vector r = d - 2(d·n)n. */
    fun reflect(dir: Vec2, normal: Vec2): Vec2 {
        val dot = dir.dot(normal)
        return (dir - normal * (2.0 * dot)).normalized()
    }

    /**
     * Applies Snell's law: n1 * sin(θ1) = n2 * sin(θ2).
     * Returns transmitted unit direction, or null strictly on Total Internal Reflection (sinθt > 1).
     */
    fun refract(dir: Vec2, normal: Vec2, n1: Double, n2: Double): Pair<Vec2?, Double> {
        val cosI = (-dir.dot(normal)).coerceIn(0.0, 1.0)
        val sinI = sqrt(max(0.0, 1.0 - cosI * cosI))
        val ratio = n1 / n2
        val sinT = ratio * sinI
        if (sinT > 1.0) {
            return null to sinT
        }
        val cosT = sqrt(max(0.0, 1.0 - sinT * sinT))
        val transmitted = (dir * ratio + normal * (ratio * cosI - cosT)).normalized()
        return transmitted to sinT
    }

    fun segmentHitsCircle(start: Vec2, end: Vec2, center: Vec2, radius: Double): Boolean {
        val ab = end - start
        val lenSq = ab.dot(ab)
        if (lenSq < 1e-12) return start.distanceTo(center) <= radius
        val t = ((center - start).dot(ab) / lenSq).coerceIn(0.0, 1.0)
        val closest = start + ab * t
        return closest.distanceTo(center) <= radius
    }

    /**
     * Builds the default interactive lab surface list (10x10 world space, y pointing downward).
     */
    fun buildSceneSurfaces(
        challenge: OptikChallenge,
        medium1: OpticalMedium,
        medium2: OpticalMedium,
        surfaceAngleDeg: Double
    ): List<OpticalSurface> {
        val pivot = Vec2(5.0, 5.0)
        val rad = Math.toRadians(surfaceAngleDeg)
        val halfLen = 4.2
        val p1 = Vec2(pivot.x - cos(rad) * halfLen, pivot.y - sin(rad) * halfLen)
        val p2 = Vec2(pivot.x + cos(rad) * halfLen, pivot.y + sin(rad) * halfLen)
        // With y-down, (p2 - p1) = (+, 0), perp() = (0, +1) (points downward into medium2).
        // So +normal side is medium2 (nPos), -normal side (upper region) is medium1 (nNeg).
        val primary = if (challenge.isBoundaryMode) {
            OpticalSurface(
                id = "interface",
                a = p1,
                b = p2,
                kind = SurfaceKind.BOUNDARY,
                nPos = medium2.refractiveIndex,
                nNeg = medium1.refractiveIndex
            )
        } else {
            OpticalSurface(
                id = "mirror",
                a = p1,
                b = p2,
                kind = SurfaceKind.MIRROR,
                nPos = medium1.refractiveIndex,
                nNeg = medium1.refractiveIndex
            )
        }
        val walls = listOf(
            OpticalSurface("wall_top", Vec2(0.0, 0.0), Vec2(WORLD_WIDTH, 0.0), SurfaceKind.ABSORBER),
            OpticalSurface("wall_bottom", Vec2(WORLD_WIDTH, WORLD_HEIGHT), Vec2(0.0, WORLD_HEIGHT), SurfaceKind.ABSORBER),
            OpticalSurface("wall_left", Vec2(0.0, WORLD_HEIGHT), Vec2(0.0, 0.0), SurfaceKind.ABSORBER),
            OpticalSurface("wall_right", Vec2(WORLD_WIDTH, 0.0), Vec2(WORLD_WIDTH, WORLD_HEIGHT), SurfaceKind.ABSORBER)
        )
        return listOf(primary) + walls
    }

    /**
     * Multi-bounce ray tracer capped at maxBounces (default 8) with EPS self-intersection guard.
     */
    fun trace(
        origin: Vec2,
        initialDir: Vec2,
        surfaces: List<OpticalSurface>,
        initialRefractiveIndex: Double = OpticalMedium.AIR.refractiveIndex,
        maxBounces: Int = DEFAULT_MAX_BOUNCES,
        targetCenter: Vec2? = null,
        targetRadius: Double = 0.55
    ): TraceResult {
        val segments = mutableListOf<RaySegment>()
        val bounces = mutableListOf<BounceEvent>()
        var curOrigin = origin
        var curDir = initialDir.normalized()
        var curN = initialRefractiveIndex
        var hitTarget = false
        val safeMaxBounces = maxBounces.coerceIn(1, DEFAULT_MAX_BOUNCES)

        for (bounceIdx in 0 until safeMaxBounces) {
            var bestT = Double.MAX_VALUE
            var bestPoint: Vec2? = null
            var bestSurface: OpticalSurface? = null

            for (surface in surfaces) {
                val hit = intersectRaySegment(curOrigin, curDir, surface) ?: continue
                if (hit.first < bestT) {
                    bestT = hit.first
                    bestPoint = hit.second
                    bestSurface = surface
                }
            }

            if (bestSurface == null || bestPoint == null) {
                val endPt = curOrigin + curDir * 14.0
                if (targetCenter != null && segmentHitsCircle(curOrigin, endPt, targetCenter, targetRadius)) {
                    hitTarget = true
                }
                segments.add(RaySegment(curOrigin, endPt, bounceIdx, curN))
                break
            }

            if (targetCenter != null && segmentHitsCircle(curOrigin, bestPoint, targetCenter, targetRadius)) {
                hitTarget = true
            }

            if (bestSurface.kind == SurfaceKind.ABSORBER) {
                segments.add(RaySegment(curOrigin, bestPoint, bounceIdx, curN))
                break
            }

            val fromPosSide = curDir.dot(bestSurface.baseNormal) < 0.0
            val facingNormal = if (fromPosSide) bestSurface.baseNormal else -bestSurface.baseNormal
            val cosI = (-curDir.dot(facingNormal)).coerceIn(0.0, 1.0)
            val thetaIDeg = Math.toDegrees(acos(cosI))

            if (bestSurface.kind == SurfaceKind.MIRROR) {
                val reflDir = reflect(curDir, facingNormal)
                segments.add(RaySegment(curOrigin, bestPoint, bounceIdx, curN))
                bounces.add(
                    BounceEvent(
                        surfaceId = bestSurface.id,
                        kind = SurfaceKind.MIRROR,
                        point = bestPoint,
                        normal = facingNormal,
                        thetaIDeg = thetaIDeg,
                        thetaRDeg = thetaIDeg,
                        thetaTDeg = null,
                        criticalAngleDeg = null,
                        n1 = curN,
                        n2 = curN,
                        isTir = false
                    )
                )
                curOrigin = bestPoint + reflDir * (EPS * 4.0)
                curDir = reflDir
            } else {
                val n1 = if (fromPosSide) bestSurface.nPos else bestSurface.nNeg
                val n2 = if (fromPosSide) bestSurface.nNeg else bestSurface.nPos
                val critDeg = criticalAngleDeg(n1, n2)
                val (transmitted, sinT) = refract(curDir, facingNormal, n1, n2)
                val isTir = transmitted == null

                segments.add(RaySegment(curOrigin, bestPoint, bounceIdx, n1, isTirAfter = isTir))
                if (isTir) {
                    val reflDir = reflect(curDir, facingNormal)
                    bounces.add(
                        BounceEvent(
                            surfaceId = bestSurface.id,
                            kind = SurfaceKind.BOUNDARY,
                            point = bestPoint,
                            normal = facingNormal,
                            thetaIDeg = thetaIDeg,
                            thetaRDeg = thetaIDeg,
                            thetaTDeg = null,
                            criticalAngleDeg = critDeg,
                            n1 = n1,
                            n2 = n2,
                            isTir = true
                        )
                    )
                    curOrigin = bestPoint + reflDir * (EPS * 4.0)
                    curDir = reflDir
                    curN = n1
                } else {
                    val thetaTDeg = Math.toDegrees(asin(sinT.coerceIn(0.0, 1.0)))
                    bounces.add(
                        BounceEvent(
                            surfaceId = bestSurface.id,
                            kind = SurfaceKind.BOUNDARY,
                            point = bestPoint,
                            normal = facingNormal,
                            thetaIDeg = thetaIDeg,
                            thetaRDeg = thetaIDeg,
                            thetaTDeg = thetaTDeg,
                            criticalAngleDeg = critDeg,
                            n1 = n1,
                            n2 = n2,
                            isTir = false
                        )
                    )
                    curOrigin = bestPoint + transmitted * (EPS * 4.0)
                    curDir = transmitted
                    curN = n2
                }
            }
        }

        return TraceResult(
            segments = segments,
            bounces = bounces,
            hitTarget = hitTarget,
            targetCenter = targetCenter,
            targetRadius = targetRadius
        )
    }

    fun snellDerivation(event: BounceEvent?, isSpanish: Boolean): String {
        if (event == null) {
            return if (isSpanish) {
                "El rayo no interceptó la superficie. Ajusta el ángulo de incidencia."
            } else {
                "Ray missed the optical surface. Adjust the incidence angle."
            }
        }
        val ti = "%.1f°".format(event.thetaIDeg)
        if (event.kind == SurfaceKind.MIRROR) {
            val tr = "%.1f°".format(event.thetaRDeg)
            return if (isSpanish) {
                "Ley de Reflexión: θi = θr → $ti = $tr."
            } else {
                "Law of Reflection: θi = θr → $ti = $tr."
            }
        }
        val n1 = "%.3f".format(event.n1)
        val n2 = "%.3f".format(event.n2)
        return if (event.isTir) {
            val tc = event.criticalAngleDeg?.let { "%.1f°".format(it) } ?: "—"
            if (isSpanish) {
                "TIR: sin(θt) = ($n1/$n2)·sin($ti) > 1. θi ($ti) > θc ($tc) → Reflexión total."
            } else {
                "TIR: sin(θt) = ($n1/$n2)·sin($ti) > 1. θi ($ti) > θc ($tc) → Total reflection."
            }
        } else {
            val tt = event.thetaTDeg?.let { "%.1f°".format(it) } ?: "—"
            val critNote = event.criticalAngleDeg?.let { " (θc=${"%.1f°".format(it)})" } ?: ""
            if (isSpanish) {
                "Snell: $n1·sin($ti) = $n2·sin(θt) → θt = $tt$critNote."
            } else {
                "Snell: $n1·sin($ti) = $n2·sin(θt) → θt = $tt$critNote."
            }
        }
    }
}

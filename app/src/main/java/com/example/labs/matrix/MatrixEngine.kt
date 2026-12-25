package com.example.labs.matrix

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Pure JVM 2x2 Linear Algebra engine (zero android.* imports).
 * Models [ a b ; c d ], basis vectors i-hat = (a, c), j-hat = (b, d),
 * determinant, trace, inverse (singular-guarded), real eigenvalues & eigenvectors.
 */
data class Vec2D(val x: Double, val y: Double) {
    fun distanceTo(other: Vec2D): Double = hypot(x - other.x, y - other.y)
}

data class EigenResult(
    val hasRealEigenvalues: Boolean,
    val discriminant: Double,
    val lambda1: Double?,
    val lambda2: Double?,
    val eigenvector1: Vec2D?,
    val eigenvector2: Vec2D?
)

data class Mat2(
    val a: Double,
    val b: Double,
    val c: Double,
    val d: Double
) {
    val determinant: Double get() = a * d - b * c
    val trace: Double get() = a + d
    val areaScale: Double get() = abs(determinant)
    val isSingular: Boolean get() = abs(determinant) <= SINGULAR_EPS

    val iHat: Vec2D get() = Vec2D(a, c)
    val jHat: Vec2D get() = Vec2D(b, d)

    fun transform(x: Double, y: Double): Vec2D = Vec2D(a * x + b * y, c * x + d * y)

    fun transform(p: Vec2D): Vec2D = transform(p.x, p.y)

    fun multiply(other: Mat2): Mat2 = Mat2(
        a = a * other.a + b * other.c,
        b = a * other.b + b * other.d,
        c = c * other.a + d * other.c,
        d = c * other.b + d * other.d
    )

    /** Returns A^-1 or null when |det(A)| <= SINGULAR_EPS. */
    fun inverse(): Mat2? {
        val det = determinant
        if (abs(det) <= SINGULAR_EPS) return null
        val invDet = 1.0 / det
        return Mat2(
            a = d * invDet,
            b = -b * invDet,
            c = -c * invDet,
            d = a * invDet
        )
    }

    /** Computes real eigenvalues and unit eigenvectors when discriminant >= 0. */
    fun eigenvalues(): EigenResult {
        val tr = trace
        val det = determinant
        val disc = tr * tr - 4.0 * det
        if (disc < -1e-9) {
            return EigenResult(
                hasRealEigenvalues = false,
                discriminant = disc,
                lambda1 = null,
                lambda2 = null,
                eigenvector1 = null,
                eigenvector2 = null
            )
        }
        val safeSqrt = sqrt(max(0.0, disc))
        val l1 = 0.5 * (tr + safeSqrt)
        val l2 = 0.5 * (tr - safeSqrt)
        val isScalar = abs(b) < 1e-9 && abs(c) < 1e-9 && abs(a - d) < 1e-9
        val v1 = if (isScalar) Vec2D(1.0, 0.0) else eigenvectorFor(l1)
        val v2 = if (isScalar) Vec2D(0.0, 1.0) else eigenvectorFor(l2)
        return EigenResult(
            hasRealEigenvalues = true,
            discriminant = disc,
            lambda1 = l1,
            lambda2 = l2,
            eigenvector1 = v1,
            eigenvector2 = v2
        )
    }

    private fun eigenvectorFor(lambda: Double): Vec2D {
        val r1x = a - lambda
        val r1y = b
        val r2x = c
        val r2y = d - lambda
        val n1 = hypot(r1x, r1y)
        val n2 = hypot(r2x, r2y)
        return when {
            n1 >= n2 && n1 > 1e-9 -> {
                val len = hypot(-r1y, r1x)
                Vec2D(-r1y / len, r1x / len)
            }
            n2 > 1e-9 -> {
                val len = hypot(-r2y, r2x)
                Vec2D(-r2y / len, r2x / len)
            }
            else -> Vec2D(1.0, 0.0)
        }
    }

    companion object {
        const val SINGULAR_EPS: Double = 1e-6
        const val MATCH_TOLERANCE: Double = 0.05
        val IDENTITY = Mat2(1.0, 0.0, 0.0, 1.0)
    }
}

data class MatrixChallenge(
    val id: String,
    val titleEn: String,
    val titleEs: String,
    val hintEn: String,
    val hintEs: String,
    val target: Mat2,
    val start: Mat2 = Mat2.IDENTITY
)

object MatrixEngine {

    val unitSquare: List<Vec2D> = listOf(
        Vec2D(0.0, 0.0),
        Vec2D(1.0, 0.0),
        Vec2D(1.0, 1.0),
        Vec2D(0.0, 1.0)
    )

    val challenges: List<MatrixChallenge> = listOf(
        MatrixChallenge(
            id = "rotation_90",
            titleEn = "Rotation 90°",
            titleEs = "Rotación 90°",
            hintEn = "Rotate î to (0, 1) and ĵ to (−1, 0).",
            hintEs = "Rota î a (0, 1) y ĵ a (−1, 0).",
            target = Mat2(0.0, -1.0, 1.0, 0.0)
        ),
        MatrixChallenge(
            id = "non_uniform_scale",
            titleEn = "Scale (2×, 0.5×)",
            titleEs = "Escala (2×, 0.5×)",
            hintEn = "Stretch X by 2 and halve Y; det(A) stays 1.",
            hintEs = "Estira X por 2 y reduce Y a 0.5; det(A) = 1.",
            target = Mat2(2.0, 0.0, 0.0, 0.5)
        ),
        MatrixChallenge(
            id = "shear_x",
            titleEn = "Horizontal Shear",
            titleEs = "Cizalla Horizontal",
            hintEn = "Keep î fixed and slide ĵ right by +1.",
            hintEs = "Mantén î fijo y desliza ĵ a la derecha +1.",
            target = Mat2(1.0, 1.0, 0.0, 1.0)
        ),
        MatrixChallenge(
            id = "reflection_y",
            titleEn = "Reflection (Y-axis)",
            titleEs = "Reflexión (Eje Y)",
            hintEn = "Flip orientation: det(A) = −1.",
            hintEs = "Invierte la orientación: det(A) = −1.",
            target = Mat2(-1.0, 0.0, 0.0, 1.0)
        ),
        MatrixChallenge(
            id = "singular_collapse",
            titleEn = "Singular Collapse",
            titleEs = "Colapso Singular",
            hintEn = "Make columns dependent so det(A) = 0.",
            hintEs = "Haz columnas dependientes: det(A) = 0.",
            target = Mat2(1.0, 1.0, 0.5, 0.5)
        )
    )

    fun transformUnitSquare(matrix: Mat2): List<Vec2D> = unitSquare.map { matrix.transform(it) }

    /**
     * Maximum Euclidean deviation between transformed unit square corners.
     */
    fun maxPolygonError(current: Mat2, target: Mat2): Double {
        return unitSquare.maxOf { p ->
            current.transform(p).distanceTo(target.transform(p))
        }
    }

    fun isChallengeSolved(
        current: Mat2,
        target: Mat2,
        tolerance: Double = Mat2.MATCH_TOLERANCE
    ): Boolean = maxPolygonError(current, target) <= tolerance
}

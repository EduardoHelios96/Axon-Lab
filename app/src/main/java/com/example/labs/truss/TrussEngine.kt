package com.example.labs.truss

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Pure JVM statically determinate 2D truss solver (zero android.* imports).
 * Verifies determinacy (m + r = 2j), computes global equilibrium reactions,
 * and solves exact axial forces in kN via Method of Joints with Gaussian elimination.
 * Sign convention: positive (+) = Tension, negative (-) = Compression, |F| <= 1e-5 = Zero-Force.
 */
enum class SupportType(val reactionCount: Int) {
    NONE(0),
    PIN(2),
    ROLLER_Y(1),
    ROLLER_X(1)
}

enum class ForceKind(val code: String, val labelEn: String, val labelEs: String) {
    TENSION("T", "Tension (+)", "Tracción (+)"),
    COMPRESSION("C", "Compression (−)", "Compresión (−)"),
    ZERO_FORCE("0", "Zero-Force (0)", "Fuerza Cero (0)");

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
}

data class TrussJoint(
    val id: String,
    val x: Double,
    val y: Double,
    val support: SupportType = SupportType.NONE
)

data class TrussMember(
    val id: String,
    val from: String,
    val to: String
)

data class PointLoad(
    val jointId: String,
    val magnitudeKn: Double,
    /** Angle in degrees counter-clockwise from +X (-90° = straight downward). */
    val angleDeg: Double
) {
    val fx: Double get() = magnitudeKn * cos(Math.toRadians(angleDeg))
    val fy: Double get() = magnitudeKn * sin(Math.toRadians(angleDeg))
}

data class TrussModel(
    val id: String,
    val nameEn: String,
    val nameEs: String,
    val joints: List<TrussJoint>,
    val members: List<TrussMember>,
    val defaultLoadJointId: String,
    val defaultLoadKn: Double = 10.0,
    val defaultLoadAngleDeg: Double = -90.0
) {
    val reactionCount: Int get() = joints.sumOf { it.support.reactionCount }
    val isStaticallyDeterminate: Boolean get() = members.size + reactionCount == 2 * joints.size
}

data class MemberForce(
    val memberId: String,
    val from: String,
    val to: String,
    val forceKn: Double,
    val kind: ForceKind
)

data class SupportReaction(
    val jointId: String,
    val rxKn: Double,
    val ryKn: Double
)

data class TrussSolution(
    val isDeterminate: Boolean,
    val isStable: Boolean,
    val memberForces: List<MemberForce>,
    val reactions: List<SupportReaction>,
    val residualFxKn: Double,
    val residualFyKn: Double,
    val residualMomentKnM: Double,
    val maxJointResidualKn: Double
) {
    val isEquilibriumSatisfied: Boolean
        get() = isDeterminate && isStable &&
            abs(residualFxKn) <= TrussEngine.RESIDUAL_TOL &&
            abs(residualFyKn) <= TrussEngine.RESIDUAL_TOL &&
            abs(residualMomentKnM) <= TrussEngine.RESIDUAL_TOL &&
            maxJointResidualKn <= TrussEngine.RESIDUAL_TOL
}

object TrussEngine {

    const val ZERO_FORCE_TOL: Double = 1e-5
    const val RESIDUAL_TOL: Double = 1e-4

    val geometries: List<TrussModel> = listOf(
        // 1. Simple Triangular Frame: 3 joints, 3 members, 3 reactions (3+3 = 2*3)
        TrussModel(
            id = "triangular",
            nameEn = "Triangular Frame",
            nameEs = "Marco Triangular",
            joints = listOf(
                TrussJoint("A", 0.0, 0.0, SupportType.PIN),
                TrussJoint("B", 4.0, 0.0, SupportType.ROLLER_Y),
                TrussJoint("C", 2.0, 2.5, SupportType.NONE)
            ),
            members = listOf(
                TrussMember("AB", "A", "B"),
                TrussMember("AC", "A", "C"),
                TrussMember("BC", "B", "C")
            ),
            defaultLoadJointId = "C",
            defaultLoadKn = 10.0,
            defaultLoadAngleDeg = -90.0
        ),
        // 2. Classic 2-Bay Warren Truss: 5 joints, 7 members, 3 reactions (7+3 = 2*5)
        TrussModel(
            id = "warren",
            nameEn = "Warren Truss",
            nameEs = "Cercha Warren",
            joints = listOf(
                TrussJoint("A", 0.0, 0.0, SupportType.PIN),
                TrussJoint("B", 3.0, 0.0, SupportType.NONE),
                TrussJoint("C", 6.0, 0.0, SupportType.ROLLER_Y),
                TrussJoint("D", 1.5, 2.5, SupportType.NONE),
                TrussJoint("E", 4.5, 2.5, SupportType.NONE)
            ),
            members = listOf(
                TrussMember("AB", "A", "B"),
                TrussMember("BC", "B", "C"),
                TrussMember("AD", "A", "D"),
                TrussMember("DB", "D", "B"),
                TrussMember("BE", "B", "E"),
                TrussMember("EC", "E", "C"),
                TrussMember("DE", "D", "E")
            ),
            defaultLoadJointId = "B",
            defaultLoadKn = 12.0,
            defaultLoadAngleDeg = -90.0
        ),
        // 3. Classic 2-Bay Pratt Frame: 6 joints, 9 members, 3 reactions (9+3 = 2*6)
        // With vertical load at B, AD/DE/CF/EF cleanly illustrate Zero-Force (0) members.
        TrussModel(
            id = "pratt",
            nameEn = "Pratt 2-Bay",
            nameEs = "Pratt 2 Vanos",
            joints = listOf(
                TrussJoint("A", 0.0, 0.0, SupportType.PIN),
                TrussJoint("B", 3.0, 0.0, SupportType.NONE),
                TrussJoint("C", 6.0, 0.0, SupportType.ROLLER_Y),
                TrussJoint("D", 0.0, 2.5, SupportType.NONE),
                TrussJoint("E", 3.0, 2.5, SupportType.NONE),
                TrussJoint("F", 6.0, 2.5, SupportType.NONE)
            ),
            members = listOf(
                TrussMember("AB", "A", "B"),
                TrussMember("BC", "B", "C"),
                TrussMember("DE", "D", "E"),
                TrussMember("EF", "E", "F"),
                TrussMember("AD", "A", "D"),
                TrussMember("BE", "B", "E"),
                TrussMember("CF", "C", "F"),
                TrussMember("AE", "A", "E"),
                TrussMember("EC", "E", "C")
            ),
            defaultLoadJointId = "B",
            defaultLoadKn = 10.0,
            defaultLoadAngleDeg = -90.0
        )
    )

    fun classifyForce(forceKn: Double): ForceKind = when {
        abs(forceKn) <= ZERO_FORCE_TOL -> ForceKind.ZERO_FORCE
        forceKn > 0.0 -> ForceKind.TENSION
        else -> ForceKind.COMPRESSION
    }

    /**
     * Solves statically determinate 2D truss via Method of Joints.
     * Equation system per joint j: Σ(u_ij * F_m) + R_j = -P_j
     */
    fun solve(model: TrussModel, loads: List<PointLoad>): TrussSolution {
        val jCount = model.joints.size
        val mCount = model.members.size
        val rCount = model.reactionCount
        if (mCount + rCount != 2 * jCount) {
            return TrussSolution(
                isDeterminate = false,
                isStable = false,
                memberForces = emptyList(),
                reactions = emptyList(),
                residualFxKn = Double.NaN,
                residualFyKn = Double.NaN,
                residualMomentKnM = Double.NaN,
                maxJointResidualKn = Double.NaN
            )
        }

        val jointIndex = model.joints.withIndex().associate { (i, j) -> j.id to i }
        val n = 2 * jCount
        val matrix = Array(n) { DoubleArray(n) }
        val rhs = DoubleArray(n)

        // Assemble member direction cosines (+1 = tension pulling away from joint)
        model.members.forEachIndexed { col, m ->
            val iIdx = jointIndex[m.from] ?: return unstableSolution()
            val jIdx = jointIndex[m.to] ?: return unstableSolution()
            val ji = model.joints[iIdx]
            val jj = model.joints[jIdx]
            val dx = jj.x - ji.x
            val dy = jj.y - ji.y
            val len = hypot(dx, dy)
            if (len < 1e-9) return unstableSolution()
            val cx = dx / len
            val cy = dy / len

            matrix[2 * iIdx][col] += cx
            matrix[2 * iIdx + 1][col] += cy
            matrix[2 * jIdx][col] -= cx
            matrix[2 * jIdx + 1][col] -= cy
        }

        // Assemble support reaction columns
        data class ReactionSlot(val jointId: String, val isX: Boolean, val col: Int)
        val reactionSlots = mutableListOf<ReactionSlot>()
        var rCol = mCount
        model.joints.forEachIndexed { idx, joint ->
            when (joint.support) {
                SupportType.NONE -> Unit
                SupportType.PIN -> {
                    matrix[2 * idx][rCol] = 1.0
                    reactionSlots.add(ReactionSlot(joint.id, isX = true, col = rCol++))
                    matrix[2 * idx + 1][rCol] = 1.0
                    reactionSlots.add(ReactionSlot(joint.id, isX = false, col = rCol++))
                }
                SupportType.ROLLER_Y -> {
                    matrix[2 * idx + 1][rCol] = 1.0
                    reactionSlots.add(ReactionSlot(joint.id, isX = false, col = rCol++))
                }
                SupportType.ROLLER_X -> {
                    matrix[2 * idx][rCol] = 1.0
                    reactionSlots.add(ReactionSlot(joint.id, isX = true, col = rCol++))
                }
            }
        }

        // External loads move to RHS as -P
        val extFx = DoubleArray(jCount)
        val extFy = DoubleArray(jCount)
        for (load in loads) {
            val idx = jointIndex[load.jointId] ?: continue
            extFx[idx] += load.fx
            extFy[idx] += load.fy
            rhs[2 * idx] -= load.fx
            rhs[2 * idx + 1] -= load.fy
        }

        val x = solveLinearSystem(matrix, rhs) ?: return unstableSolution()

        val forces = model.members.mapIndexed { col, m ->
            val raw = x[col]
            val cleaned = if (abs(raw) <= 1e-12) 0.0 else raw
            MemberForce(
                memberId = m.id,
                from = m.from,
                to = m.to,
                forceKn = cleaned,
                kind = classifyForce(cleaned)
            )
        }

        val rxMap = mutableMapOf<String, Double>()
        val ryMap = mutableMapOf<String, Double>()
        for (slot in reactionSlots) {
            val v = if (abs(x[slot.col]) <= 1e-12) 0.0 else x[slot.col]
            if (slot.isX) rxMap[slot.jointId] = v else ryMap[slot.jointId] = v
        }
        val reactions = model.joints
            .filter { it.support != SupportType.NONE }
            .map { j ->
                SupportReaction(
                    jointId = j.id,
                    rxKn = rxMap[j.id] ?: 0.0,
                    ryKn = ryMap[j.id] ?: 0.0
                )
            }

        // Global equilibrium residuals: ΣFx, ΣFy, ΣM about first joint (origin reference)
        val ref = model.joints.first()
        var sumFx = 0.0
        var sumFy = 0.0
        var sumM = 0.0
        model.joints.forEachIndexed { idx, j ->
            val fx = extFx[idx] + (rxMap[j.id] ?: 0.0)
            val fy = extFy[idx] + (ryMap[j.id] ?: 0.0)
            sumFx += fx
            sumFy += fy
            sumM += (j.x - ref.x) * fy - (j.y - ref.y) * fx
        }

        // Max per-joint equation residual
        var maxJointRes = 0.0
        for (row in 0 until n) {
            var lhs = 0.0
            for (col in 0 until n) {
                lhs += matrix[row][col] * x[col]
            }
            val err = abs(lhs - rhs[row])
            if (err > maxJointRes) maxJointRes = err
        }

        return TrussSolution(
            isDeterminate = true,
            isStable = true,
            memberForces = forces,
            reactions = reactions,
            residualFxKn = sumFx,
            residualFyKn = sumFy,
            residualMomentKnM = sumM,
            maxJointResidualKn = maxJointRes
        )
    }

    /** Gaussian elimination with partial pivoting; returns null if singular/unstable. */
    private fun solveLinearSystem(aIn: Array<DoubleArray>, bIn: DoubleArray): DoubleArray? {
        val n = bIn.size
        val a = Array(n) { i -> aIn[i].copyOf() }
        val b = bIn.copyOf()

        for (col in 0 until n) {
            var pivotRow = col
            var maxVal = abs(a[col][col])
            for (row in col + 1 until n) {
                val candidate = abs(a[row][col])
                if (candidate > maxVal) {
                    maxVal = candidate
                    pivotRow = row
                }
            }
            if (maxVal < 1e-10) return null
            if (pivotRow != col) {
                val tmpRow = a[col]; a[col] = a[pivotRow]; a[pivotRow] = tmpRow
                val tmpB = b[col]; b[col] = b[pivotRow]; b[pivotRow] = tmpB
            }
            val pivot = a[col][col]
            for (row in col + 1 until n) {
                val factor = a[row][col] / pivot
                if (factor == 0.0) continue
                a[row][col] = 0.0
                for (k in col + 1 until n) {
                    a[row][k] -= factor * a[col][k]
                }
                b[row] -= factor * b[col]
            }
        }

        val x = DoubleArray(n)
        for (i in n - 1 downTo 0) {
            var sum = b[i]
            for (k in i + 1 until n) {
                sum -= a[i][k] * x[k]
            }
            x[i] = sum / a[i][i]
        }
        return x
    }

    private fun unstableSolution(): TrussSolution = TrussSolution(
        isDeterminate = true,
        isStable = false,
        memberForces = emptyList(),
        reactions = emptyList(),
        residualFxKn = Double.NaN,
        residualFyKn = Double.NaN,
        residualMomentKnM = Double.NaN,
        maxJointResidualKn = Double.NaN
    )
}

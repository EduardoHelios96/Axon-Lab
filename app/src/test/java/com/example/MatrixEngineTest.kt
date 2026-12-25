package com.example

import com.example.labs.matrix.Mat2
import com.example.labs.matrix.MatrixEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MatrixEngineTest {

    @Test
    fun `determinant trace and inverse satisfy A times A_inv equals I`() {
        val m = Mat2(3.0, 2.0, 1.0, 4.0)
        assertEquals(10.0, m.determinant, 1e-9)
        assertEquals(7.0, m.trace, 1e-9)
        assertFalse(m.isSingular)

        val inv = m.inverse()
        assertNotNull(inv)
        val prod = m.multiply(inv!!)
        assertEquals(1.0, prod.a, 1e-9)
        assertEquals(0.0, prod.b, 1e-9)
        assertEquals(0.0, prod.c, 1e-9)
        assertEquals(1.0, prod.d, 1e-9)
    }

    @Test
    fun `singular matrix returns null inverse and zero area scale`() {
        val singular = Mat2(2.0, 4.0, 1.0, 2.0)
        assertTrue(singular.isSingular)
        assertEquals(0.0, singular.determinant, 1e-9)
        assertEquals(0.0, singular.areaScale, 1e-9)
        assertNull(singular.inverse())
    }

    @Test
    fun `eigenvalues and eigenvectors match analytical symmetric matrix and flag complex rotations`() {
        // Symmetric [2, 1; 1, 2] -> eigenvalues 3 and 1
        val sym = Mat2(2.0, 1.0, 1.0, 2.0)
        val eig = sym.eigenvalues()
        assertTrue(eig.hasRealEigenvalues)
        assertEquals(3.0, eig.lambda1!!, 1e-9)
        assertEquals(1.0, eig.lambda2!!, 1e-9)

        // Verify A*v1 = λ1*v1
        val v1 = eig.eigenvector1!!
        val av1 = sym.transform(v1)
        assertEquals(eig.lambda1!! * v1.x, av1.x, 1e-9)
        assertEquals(eig.lambda1!! * v1.y, av1.y, 1e-9)

        // Pure 90° rotation [0, -1; 1, 0] -> complex eigenvalues (disc = -4 < 0)
        val rot90 = Mat2(0.0, -1.0, 1.0, 0.0)
        val rotEig = rot90.eigenvalues()
        assertFalse(rotEig.hasRealEigenvalues)
        assertNull(rotEig.lambda1)
        assertNull(rotEig.lambda2)
    }

    @Test
    fun `challenge tolerance verifies exact match and rejects large deviation`() {
        val target = MatrixEngine.challenges.first { it.id == "shear_x" }.target
        assertTrue(MatrixEngine.isChallengeSolved(Mat2(1.02, 0.99, 0.0, 1.01), target))
        assertFalse(MatrixEngine.isChallengeSolved(Mat2.IDENTITY, target))
    }
}

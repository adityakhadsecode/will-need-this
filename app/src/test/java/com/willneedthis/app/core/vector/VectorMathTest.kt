package com.willneedthis.app.core.vector

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class VectorMathTest {

    @Test
    fun `normalize produces unit length vector and handles zero vector safely`() {
        val unit = VectorMath.normalize(floatArrayOf(3f, 4f))
        assertEquals(0.6f, unit[0], 1e-5f)
        assertEquals(0.8f, unit[1], 1e-5f)
        assertEquals(1.0f, VectorMath.dot(unit, unit), 1e-5f)

        val zeros = VectorMath.normalize(floatArrayOf(0f, 0f, 0f))
        assertArrayEquals(floatArrayOf(0f, 0f, 0f), zeros, 1e-6f)
    }

    @Test
    fun `cosine scores identical, orthogonal, opposite, and zero vectors`() {
        assertEquals(1f, VectorMath.cosine(floatArrayOf(2f, 5f), floatArrayOf(4f, 10f)), 1e-5f)
        assertEquals(0f, VectorMath.cosine(floatArrayOf(1f, 0f), floatArrayOf(0f, 1f)), 1e-5f)
        assertEquals(-1f, VectorMath.cosine(floatArrayOf(1f, -2f), floatArrayOf(-1f, 2f)), 1e-5f)
        assertEquals(0f, VectorMath.cosine(floatArrayOf(0f, 0f), floatArrayOf(1f, 2f)), 1e-5f)
    }

    @Test
    fun `toBytes and fromBytes round-trip float arrays`() {
        val original = floatArrayOf(-1.25f, 0f, 0.42f, 3.14159f)
        val roundTripped = VectorMath.fromBytes(VectorMath.toBytes(original))
        assertArrayEquals(original, roundTripped, 1e-6f)
    }
}

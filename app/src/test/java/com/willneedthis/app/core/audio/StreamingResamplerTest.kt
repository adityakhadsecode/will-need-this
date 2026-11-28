package com.willneedthis.app.core.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class StreamingResamplerTest {

    private fun resample(from: Int, to: Int, input: List<Float>): List<Float> {
        val out = mutableListOf<Float>()
        val resampler = StreamingResampler(from, to) { out += it }
        input.forEach(resampler::push)
        return out
    }

    @Test
    fun `same rate passes samples through`() {
        assertEquals(listOf(0.1f, -0.2f, 0.3f), resample(16_000, 16_000, listOf(0.1f, -0.2f, 0.3f)))
    }

    @Test
    fun `48 kHz keeps every third sample`() {
        assertEquals(listOf(0f, 3f, 6f), resample(48_000, 16_000, (0..8).map { it.toFloat() }))
    }

    @Test
    fun `8 kHz is interpolated between neighbouring samples`() {
        assertEquals(listOf(0f, 0.5f, 1f, 1.5f), resample(8_000, 16_000, listOf(0f, 1f, 2f)))
    }

    @Test
    fun `one second at 44_1 kHz becomes one second at 16 kHz`() {
        var count = 0
        val resampler = StreamingResampler(44_100, 16_000) { count++ }
        repeat(44_100) { resampler.push(0f) }
        assertEquals(16_000, count)
    }
}

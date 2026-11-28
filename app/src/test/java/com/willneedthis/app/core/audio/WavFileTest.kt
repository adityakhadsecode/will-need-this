package com.willneedthis.app.core.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

class WavFileTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `writeHeader, patchSizes, readMono16k, and durationMs round-trip 16kHz mono PCM`() {
        val file = temp.newFile("mono16k.wav")
        val sampleCount = 16_000 // 1 second
        val pcmBytes = ByteBuffer.allocate(sampleCount * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until sampleCount) {
            pcmBytes.putShort(if (i % 2 == 0) 16384 else -16384)
        }
        RandomAccessFile(file, "rw").use { raf ->
            WavFile.writeHeader(raf, sampleRate = 16_000, channels = 1, bitsPerSample = 16, dataBytes = 0L)
            raf.write(pcmBytes.array())
            WavFile.patchSizes(raf, pcmBytes.capacity().toLong())
        }

        assertEquals(1000L, WavFile.durationMs(file))
        val samples = WavFile.readMono16k(file)
        assertEquals(sampleCount, samples.size)
        assertTrue(abs(samples[0] - 0.5f) < 0.001f)
        assertTrue(abs(samples[1] + 0.5f) < 0.001f)
    }

    @Test
    fun `readMono16k downmixes stereo and resamples 8kHz to 16kHz`() {
        val file = temp.newFile("stereo8k.wav")
        val frames = 8_000 // 1 second at 8 kHz
        val pcmBytes = ByteBuffer.allocate(frames * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            pcmBytes.putShort(16384) // left ~0.5
            pcmBytes.putShort(0)     // right 0.0 -> mono average ~0.25
        }
        RandomAccessFile(file, "rw").use { raf ->
            WavFile.writeHeader(raf, sampleRate = 8_000, channels = 2, bitsPerSample = 16, dataBytes = pcmBytes.capacity().toLong())
            raf.write(pcmBytes.array())
        }

        val samples16k = WavFile.readMono16k(file)
        assertEquals(16_000, samples16k.size)
        assertTrue(abs(samples16k[100] - 0.25f) < 0.01f)
    }

    @Test
    fun `compactLevels pools arbitrary amplitude histories into bounded bars`() {
        assertEquals(emptyList<Int>(), WavFile.compactLevels(emptyList()))
        assertEquals(listOf(0, 50, 100), WavFile.compactLevels(listOf(-0.2f, 0.5f, 1.5f), bars = 48))

        val longHistory = List(100) { idx -> if (idx == 99) 0.9f else 0.1f }
        val compacted = WavFile.compactLevels(longHistory, bars = 10)
        assertEquals(10, compacted.size)
        assertEquals(10, compacted[0])
        assertEquals(90, compacted[9])
    }
}

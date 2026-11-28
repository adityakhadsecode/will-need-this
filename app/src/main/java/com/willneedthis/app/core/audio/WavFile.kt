package com.willneedthis.app.core.audio

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Minimal PCM WAV reading/writing. whisper.cpp wants 16 kHz mono float samples. */
object WavFile {
    const val WHISPER_SAMPLE_RATE = 16_000
    private const val HEADER_BYTES = 44

    fun writeHeader(raf: RandomAccessFile, sampleRate: Int, channels: Int, bitsPerSample: Int, dataBytes: Long) {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val header = ByteBuffer.allocate(HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt((36 + dataBytes).toInt())
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1) // PCM
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort((channels * bitsPerSample / 8).toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataBytes.toInt())
        }
        raf.seek(0)
        raf.write(header.array())
    }

    /** Rewrites the size fields once recording has finished. */
    fun patchSizes(raf: RandomAccessFile, dataBytes: Long) {
        val buf = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
        raf.seek(4)
        raf.write(buf.putInt(0, (36 + dataBytes).toInt()).array())
        raf.seek(40)
        raf.write(buf.putInt(0, dataBytes.toInt()).array())
    }

    data class Pcm(val samples: FloatArray, val sampleRate: Int)

    /** Reads 16-bit PCM WAV, down-mixed to mono and resampled to 16 kHz. */
    fun readMono16k(file: File): FloatArray {
        val pcm = readMono(file)
        return if (pcm.sampleRate == WHISPER_SAMPLE_RATE) pcm.samples else resample(pcm.samples, pcm.sampleRate, WHISPER_SAMPLE_RATE)
    }

    fun readMono(file: File): Pcm {
        val bytes = file.readBytes()
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        require(bytes.size >= 12 && String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF") { "Not a WAV file" }
        var channels = 1
        var sampleRate = WHISPER_SAMPLE_RATE
        var bits = 16
        var offset = 12
        while (offset + 8 <= bytes.size) {
            val id = String(bytes, offset, 4, Charsets.US_ASCII)
            val size = buf.getInt(offset + 4)
            val body = offset + 8
            when (id) {
                "fmt " -> {
                    channels = buf.getShort(body + 2).toInt()
                    sampleRate = buf.getInt(body + 4)
                    bits = buf.getShort(body + 14).toInt()
                }
                "data" -> {
                    require(bits == 16) { "Only 16-bit PCM is supported" }
                    val available = minOf(size.toLong().coerceAtLeast(0), (bytes.size - body).toLong()).toInt()
                    val frames = available / (2 * channels)
                    val out = FloatArray(frames)
                    for (frame in 0 until frames) {
                        var sum = 0f
                        for (ch in 0 until channels) {
                            sum += buf.getShort(body + (frame * channels + ch) * 2) / 32768f
                        }
                        out[frame] = sum / channels
                    }
                    return Pcm(out, sampleRate)
                }
            }
            offset = body + size + (size and 1)
        }
        error("WAV file has no data chunk")
    }

    fun durationMs(file: File): Long {
        val pcm = readMono(file)
        return pcm.samples.size * 1000L / pcm.sampleRate
    }

    /** Linear-interpolation resampler; plenty for speech going into whisper. */
    fun resample(input: FloatArray, fromRate: Int, toRate: Int): FloatArray {
        if (fromRate == toRate || input.isEmpty()) return input
        val outLength = (input.size.toLong() * toRate / fromRate).toInt()
        val ratio = fromRate.toDouble() / toRate
        return FloatArray(outLength) { i ->
            val pos = i * ratio
            val idx = pos.toInt()
            val frac = (pos - idx).toFloat()
            val a = input[idx.coerceAtMost(input.lastIndex)]
            val b = input[(idx + 1).coerceAtMost(input.lastIndex)]
            a + (b - a) * frac
        }
    }

    /** Max-pools a level history into [bars] buckets of 0..100 for storage. */
    fun compactLevels(levels: List<Float>, bars: Int = 48): List<Int> {
        if (levels.isEmpty()) return emptyList()
        if (levels.size <= bars) return levels.map { (it * 100).toInt().coerceIn(0, 100) }
        return List(bars) { bar ->
            val start = bar * levels.size / bars
            val end = ((bar + 1) * levels.size / bars).coerceAtLeast(start + 1)
            val peak = levels.subList(start, end.coerceAtMost(levels.size)).maxOrNull() ?: 0f
            (peak * 100).toInt().coerceIn(0, 100)
        }
    }
}

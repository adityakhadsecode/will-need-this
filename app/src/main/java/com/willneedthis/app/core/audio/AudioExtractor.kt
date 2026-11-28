package com.willneedthis.app.core.audio

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** The video decoded fine but has no sound to transcribe. */
class NoAudioTrackException : IOException("This video has no audio track")

/**
 * Pulls the sound out of a video or audio file (MP4/AAC from Instagram, anything the
 * phone's decoders handle) and writes the 16 kHz mono 16-bit WAV whisper.cpp expects.
 * Decoding streams through a resampler, so memory stays flat however long the clip is.
 */
object AudioExtractor {

    /** Returns the duration written, in milliseconds. Throws [IOException] when the file can't be decoded. */
    fun toWhisperWav(source: File, dest: File, maxDurationMs: Long): Long {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            try {
                extractor.setDataSource(source.absolutePath)
            } catch (e: Exception) {
                throw IOException("That file isn't a video or audio file this phone can read", e)
            }
            val track = (0 until extractor.trackCount).firstOrNull { index ->
                extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: throw NoAudioTrackException()
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: throw NoAudioTrackException()

            val decoder = try {
                MediaCodec.createDecoderByType(mime).also { it.configure(format, null, null, 0) }
            } catch (e: Exception) {
                throw IOException("This phone can't decode the video's audio ($mime)", e)
            }
            codec = decoder
            decoder.start()

            dest.parentFile?.mkdirs()
            return PcmWavWriter(dest).use { writer ->
                decode(extractor, decoder, format, writer, maxDurationMs * 1_000)
                writer.finish()
            }
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun decode(
        extractor: MediaExtractor,
        codec: MediaCodec,
        inputFormat: MediaFormat,
        writer: PcmWavWriter,
        maxDurationUs: Long,
    ) {
        var sampleRate = inputFormat.integer(MediaFormat.KEY_SAMPLE_RATE, 44_100)
        var channels = inputFormat.integer(MediaFormat.KEY_CHANNEL_COUNT, 1)
        var encoding = AudioFormat.ENCODING_PCM_16BIT
        var resampler: StreamingResampler? = null

        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var idleSpins = 0
        while (true) {
            if (!inputDone) {
                val inIndex = codec.dequeueInputBuffer(TIMEOUT_US)
                if (inIndex >= 0) {
                    val buffer = codec.getInputBuffer(inIndex) ?: throw IOException("Decoder input unavailable")
                    val size = extractor.readSampleData(buffer, 0)
                    val time = extractor.sampleTime
                    if (size < 0 || (maxDurationUs > 0 && time > maxDurationUs)) {
                        codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(inIndex, 0, size, time.coerceAtLeast(0), 0)
                        extractor.advance()
                    }
                }
            }

            val outIndex = codec.dequeueOutputBuffer(info, TIMEOUT_US)
            when {
                outIndex >= 0 -> {
                    idleSpins = 0
                    if (info.size > 0) {
                        val out = codec.getOutputBuffer(outIndex) ?: throw IOException("Decoder output unavailable")
                        out.position(info.offset)
                        out.limit(info.offset + info.size)
                        val sink = resampler ?: StreamingResampler(sampleRate, WavFile.WHISPER_SAMPLE_RATE, writer::write)
                            .also { resampler = it }
                        pushMono(out.order(ByteOrder.nativeOrder()), channels, encoding, sink)
                    }
                    codec.releaseOutputBuffer(outIndex, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                }
                outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val output = codec.outputFormat
                    sampleRate = output.integer(MediaFormat.KEY_SAMPLE_RATE, sampleRate)
                    channels = output.integer(MediaFormat.KEY_CHANNEL_COUNT, channels)
                    encoding = output.integer(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                    // Normally arrives before any audio; if not, keep going at the new rate.
                    if (resampler?.fromRate != sampleRate) resampler = null
                }
                else -> if (inputDone && ++idleSpins > MAX_IDLE_SPINS) return // decoder stalled after end of input
            }
        }
    }

    /** Down-mixes one decoded buffer to mono floats. */
    private fun pushMono(buffer: ByteBuffer, channels: Int, encoding: Int, sink: StreamingResampler) {
        val ch = channels.coerceAtLeast(1)
        when (encoding) {
            AudioFormat.ENCODING_PCM_FLOAT -> {
                val floats = buffer.asFloatBuffer()
                while (floats.remaining() >= ch) {
                    var sum = 0f
                    repeat(ch) { sum += floats.get() }
                    sink.push(sum / ch)
                }
            }
            AudioFormat.ENCODING_PCM_8BIT -> {
                while (buffer.remaining() >= ch) {
                    var sum = 0f
                    repeat(ch) { sum += ((buffer.get().toInt() and 0xFF) - 128) / 128f }
                    sink.push(sum / ch)
                }
            }
            else -> {
                val shorts = buffer.asShortBuffer()
                while (shorts.remaining() >= ch) {
                    var sum = 0f
                    repeat(ch) { sum += shorts.get() / 32768f }
                    sink.push(sum / ch)
                }
            }
        }
    }

    private fun MediaFormat.integer(key: String, fallback: Int): Int =
        if (containsKey(key)) runCatching { getInteger(key) }.getOrDefault(fallback) else fallback

    private const val TIMEOUT_US = 10_000L
    /** ~3 s of empty polls after the last input before giving up on a stuck decoder. */
    private const val MAX_IDLE_SPINS = 300
}

/**
 * Linear-interpolation resampler fed one sample at a time. Output sample k sits at input
 * position k * fromRate / toRate and is interpolated between its two neighbours.
 */
internal class StreamingResampler(
    val fromRate: Int,
    private val toRate: Int,
    private val emit: (Float) -> Unit,
) {
    private val step = fromRate.toDouble() / toRate
    private var index = 0L
    private var nextOut = 0.0
    private var previous = 0f

    fun push(sample: Float) {
        if (fromRate == toRate) {
            emit(sample)
            return
        }
        if (index > 0) {
            val base = (index - 1).toDouble()
            while (nextOut < index) {
                val frac = (nextOut - base).toFloat()
                emit(previous + (sample - previous) * frac)
                nextOut += step
            }
        }
        previous = sample
        index++
    }
}

/** Streams 16-bit mono PCM to a WAV file and fixes up the header sizes at the end. */
private class PcmWavWriter(private val file: File) : AutoCloseable {
    private val out = BufferedOutputStream(FileOutputStream(file), 1 shl 16)
    private var samples = 0L
    private var finished = false

    init {
        out.write(ByteArray(HEADER_BYTES))
    }

    fun write(sample: Float) {
        val value = (sample.coerceIn(-1f, 1f) * 32767f).toInt()
        out.write(value and 0xFF)
        out.write((value shr 8) and 0xFF)
        samples++
    }

    /** Closes the stream, writes the header and returns the duration in ms. */
    fun finish(): Long {
        out.flush()
        out.close()
        finished = true
        RandomAccessFile(file, "rw").use { raf ->
            WavFile.writeHeader(raf, WavFile.WHISPER_SAMPLE_RATE, 1, 16, samples * 2)
        }
        return samples * 1_000 / WavFile.WHISPER_SAMPLE_RATE
    }

    override fun close() {
        if (!finished) runCatching { out.close() }
    }

    private companion object {
        const val HEADER_BYTES = 44
    }
}

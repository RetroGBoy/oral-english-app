package com.oralenglish.app.data

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Reads the bundled demo clips: RIFF/WAVE, PCM16, mono. Pure Kotlin so it can be unit-tested on
 * the JVM; returns null (never throws) for anything that is not exactly that format.
 */
internal object WavPcm16 {

    /** Header layout constants (byte offsets inside the `fmt ` chunk). */
    const val FMT_AUDIO_FORMAT = 0
    const val FMT_CHANNELS = 2
    const val FMT_SAMPLE_RATE = 4
    const val FMT_BITS_PER_SAMPLE = 14
    const val PCM = 1

    data class Clip(val sampleRate: Int, val samples: ShortArray)

    fun parse(bytes: ByteArray): Clip? {
        if (bytes.size < 12) return null
        if (ascii(bytes, 0, 4) != "RIFF" || ascii(bytes, 8, 4) != "WAVE") return null
        var offset = 12
        var format = -1
        var channels = -1
        var sampleRate = -1
        var bits = -1
        while (offset + 8 <= bytes.size) {
            val chunkId = ascii(bytes, offset, 4)
            val size = leInt(bytes, offset + 4)
            val body = offset + 8
            if (size < 0 || body + size > bytes.size) return null
            when (chunkId) {
                "fmt " -> {
                    if (size < 16) return null
                    format = leShort(bytes, body + FMT_AUDIO_FORMAT)
                    channels = leShort(bytes, body + FMT_CHANNELS)
                    sampleRate = leInt(bytes, body + FMT_SAMPLE_RATE)
                    bits = leShort(bytes, body + FMT_BITS_PER_SAMPLE)
                }
                "data" -> {
                    if (format != PCM || channels != 1 || bits != 16 || sampleRate <= 0) return null
                    val count = size / 2
                    if (count == 0) return null
                    val out = ShortArray(count)
                    for (i in 0 until count) {
                        val p = body + i * 2
                        out[i] = ((bytes[p].toInt() and 0xFF) or ((bytes[p + 1].toInt() and 0xFF) shl 8)).toShort()
                    }
                    return Clip(sampleRate, out)
                }
            }
            offset = body + size + (size and 1)
        }
        return null
    }

    private fun ascii(b: ByteArray, o: Int, n: Int): String = String(b, o, n, Charsets.US_ASCII)

    private fun leInt(b: ByteArray, o: Int): Int =
        (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8) or
            ((b[o + 2].toInt() and 0xFF) shl 16) or ((b[o + 3].toInt() and 0xFF) shl 24)

    private fun leShort(b: ByteArray, o: Int): Int =
        (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8)

    /** Builds a minimal clip; used by tests and by the on-device audio self-check. */
    fun encode(sampleRate: Int, samples: ShortArray, extraChunks: List<Pair<String, ByteArray>> = emptyList()): ByteArray {
        val chunks = ArrayList<Pair<String, ByteArray>>()
        chunks.add("fmt " to ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
            .putShort(PCM.toShort()).putShort(1).putInt(sampleRate)
            .putInt(sampleRate * 2).putShort(2).putShort(16).array())
        chunks.addAll(extraChunks)
        val data = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (s in samples) data.putShort(s)
        chunks.add("data" to data.array())
        var bodySize = 4
        chunks.forEach { (c, d) -> bodySize += 8 + d.size + (d.size and 1) }
        val out = ByteBuffer.allocate(8 + bodySize).order(ByteOrder.LITTLE_ENDIAN)
        out.put("RIFF".toByteArray(Charsets.US_ASCII)).putInt(bodySize)
        out.put("WAVE".toByteArray(Charsets.US_ASCII))
        for ((id, d) in chunks) {
            out.put(id.toByteArray(Charsets.US_ASCII)).putInt(d.size).put(d)
            if (d.size and 1 == 1) out.put(0)
        }
        return out.array()
    }
}

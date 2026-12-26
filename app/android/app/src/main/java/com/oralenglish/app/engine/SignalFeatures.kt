package com.oralenglish.app.engine

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Lightweight on-device acoustic descriptors for W2 intelligibility comparison.
 * No ASR, no transcript, no voiceprint, no serialization, no upload.
 * W3 replaces this comparator with sherpa-onnx while keeping the same EvalResult contract.
 */
data class SignalFeatures(
    val durationSec: Double,
    val voicedRatio: Double,
    val rmsEnvelope: FloatArray,
    val zcrMean: Double,
    val zcrVariance: Double,
    val spectralCentroid: Double
) {
    fun distanceTo(ref: SignalFeatures): Double {
        val envDist = envelopeDistance(rmsEnvelope, ref.rmsEnvelope)
        val durDist = min(1.0, abs(durationSec - ref.durationSec) / max(0.5, ref.durationSec))
        val zcrDist = min(1.0, abs(zcrMean - ref.zcrMean))
        val cenDist = min(1.0, abs(spectralCentroid - ref.spectralCentroid))
        return 0.50 * envDist + 0.20 * durDist + 0.15 * zcrDist + 0.15 * cenDist
    }

    companion object {
        private const val FRAME_MS = 20

        fun envelopeDistance(a: FloatArray, b: FloatArray): Double {
            if (a.isEmpty() || b.isEmpty()) return 1.0
            val n = max(a.size, b.size)
            var sum = 0.0
            for (i in 0 until n) {
                val x = a.getOrNull((i * a.size) / n) ?: 0f
                val y = b.getOrNull((i * b.size) / n) ?: 0f
                sum += abs(x - y).toDouble()
            }
            return min(1.0, sum / n * 2.5)
        }

        fun extract(samples: ShortArray, sampleRate: Int = 16000): SignalFeatures {
            require(sampleRate > 0)
            if (samples.isEmpty()) {
                return SignalFeatures(0.0, 0.0, FloatArray(0), 0.0, 0.0, 0.0)
            }
            val frameSize = max(64, (sampleRate * FRAME_MS) / 1000)
            val frameCount = max(1, samples.size / frameSize)
            val env = FloatArray(frameCount)
            var peak = 1.0
            for (f in 0 until frameCount) {
                val start = f * frameSize
                val end = min(samples.size, start + frameSize)
                var sq = 0.0
                for (i in start until end) {
                    val v = samples[i].toDouble() / 32768.0
                    sq += v * v
                }
                env[f] = sqrt(sq / max(1, end - start)).toFloat()
                if (env[f] > peak) peak = env[f].toDouble()
            }
            for (f in env.indices) env[f] = (env[f] / peak).toFloat()
            val threshold = 0.06
            val voiced = env.count { it >= threshold }
            val voicedRatio = voiced.toDouble() / frameCount

            var zcrSum = 0.0
            var zcrSq = 0.0
            var zcrFrames = 0
            for (f in 0 until frameCount) {
                val start = f * frameSize
                val end = min(samples.size, start + frameSize)
                var crossings = 0
                for (i in start + 1 until end) {
                    if ((samples[i - 1] >= 0) != (samples[i] >= 0)) crossings++
                }
                if (end - start > 1) {
                    val rate = crossings.toDouble() / (end - start)
                    zcrSum += rate
                    zcrSq += rate * rate
                    zcrFrames++
                }
            }
            val zcrMean = if (zcrFrames > 0) zcrSum / zcrFrames else 0.0
            val zcrVariance = if (zcrFrames > 0) max(0.0, zcrSq / zcrFrames - zcrMean * zcrMean) else 0.0

            // Spectral centroid on up to 8 evenly spaced 256-point Hann-windowed frames.
            val nfft = 256
            val sampleFrames = min(8, frameCount)
            var centroidSum = 0.0
            for (s in 0 until sampleFrames) {
                val frameStart = (s * frameCount) / sampleFrames
                val offset = frameStart * frameSize
                val buf = DoubleArray(nfft)
                for (k in 0 until nfft) {
                    val idx = offset + k
                    val sample = if (idx < samples.size) samples[idx].toDouble() / 32768.0 else 0.0
                    val window = 0.5 - 0.5 * cos(2.0 * Math.PI * k / (nfft - 1))
                    buf[k] = sample * window
                }
                var weighted = 0.0
                var magnitude = 0.0
                for (k in 1 until nfft / 2) {
                    var re = 0.0
                    var im = 0.0
                    val w = 2.0 * Math.PI * k / nfft
                    for (t in 0 until nfft) {
                        re += buf[t] * cos(w * t)
                        im -= buf[t] * kotlin.math.sin(w * t)
                    }
                    val mag = sqrt(re * re + im * im)
                    weighted += k * mag
                    magnitude += mag
                }
                centroidSum += if (magnitude > 1e-9) weighted / magnitude / (nfft / 2.0) else 0.0
            }
            val centroid = if (sampleFrames > 0) centroidSum / sampleFrames else 0.0
            return SignalFeatures(
                durationSec = samples.size.toDouble() / sampleRate,
                voicedRatio = voicedRatio,
                rmsEnvelope = env,
                zcrMean = zcrMean,
                zcrVariance = zcrVariance,
                spectralCentroid = centroid
            )
        }
    }
}

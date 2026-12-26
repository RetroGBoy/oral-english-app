package com.oralenglish.app.engine

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * W3 on-device acoustic & prosodic descriptors (no ASR, no transcript, no voiceprint).
 * All computation runs in memory over ShortArray; nothing is serialized or persisted.
 * The first six constructor parameters remain W2-compatible for contract tests.
 */
data class SignalFeatures(
    val durationSec: Double,
    val voicedRatio: Double,
    val rmsEnvelope: FloatArray,
    val zcrMean: Double,
    val zcrVariance: Double,
    val spectralCentroid: Double,
    val mfcc: FloatArray = FloatArray(0),
    val speechRate: Double = 0.0,
    val pauseRatio: Double = 0.0,
    val rhythmVariance: Double = 0.0
) {
    data class Breakdown(
        val envelope: Double, val duration: Double, val timbre: Double,
        val energy: Double, val rhythm: Double, val overall: Double
    ) {
        fun primaryGap(): String = when (maxOf(envelope, duration, timbre, energy, rhythm)) {
            envelope -> "envelope"
            duration -> "duration"
            timbre -> "timbre"
            energy -> "energy"
            else -> "rhythm"
        }
    }

    fun breakdownTo(ref: SignalFeatures): Breakdown {
        val env = envelopeDistance(rmsEnvelope, ref.rmsEnvelope)
        val dur = min(1.0, abs(durationSec - ref.durationSec) / max(0.5, ref.durationSec))
        val cen = min(1.0, abs(spectralCentroid - ref.spectralCentroid))
        val mfccDist = if (mfcc.isNotEmpty() && ref.mfcc.isNotEmpty() && mfcc.size == ref.mfcc.size) {
            var s = 0.0
            for (i in mfcc.indices) s += abs(mfcc[i] - ref.mfcc[i])
            min(1.0, s / mfcc.size * 0.45)
        } else cen
        val timbre = 0.55 * mfccDist + 0.45 * cen
        val energy = 0.5 * min(1.0, abs(voicedRatio - ref.voicedRatio)) +
            0.5 * min(1.0, abs(pauseRatio - ref.pauseRatio))
        val rate = if (ref.speechRate > 0.0) {
            min(1.0, abs(speechRate - ref.speechRate) / max(1.0, ref.speechRate))
        } else 0.0
        val rhythm = 0.5 * rate + 0.5 * min(1.0, abs(rhythmVariance - ref.rhythmVariance) * 2.0)
        val overall = 0.34 * env + 0.16 * dur + 0.20 * timbre + 0.15 * energy + 0.15 * rhythm
        return Breakdown(env, dur, timbre, energy, rhythm, min(1.0, overall))
    }

    fun distanceTo(ref: SignalFeatures): Double = breakdownTo(ref).overall

    companion object {
        private const val FRAME_MS = 20
        private const val MFCC_COUNT = 8
        private const val MEL_BANDS = 16
        private const val NFFT = 256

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
            val pauseRatio = env.count { it < threshold }.toDouble() / frameCount

            // Prosody: syllable-like energy peaks per second, and frame-to-frame energy variation.
            var peaks = 0
            for (f in 1 until frameCount - 1) {
                if (env[f] > 0.18f && env[f] >= env[f - 1] && env[f] > env[f + 1]) peaks++
            }
            val durationSec = samples.size.toDouble() / sampleRate
            val speechRate = peaks / max(0.1, durationSec)
            var diffSq = 0.0
            for (f in 1 until frameCount) {
                val d = env[f] - env[f - 1]
                diffSq += d.toDouble() * d
            }
            val rhythmVariance = sqrt(diffSq / max(1, frameCount - 1))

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

            // Spectrum on up to 24 evenly spaced Hann-windowed frames -> centroid + 8 MFCC-like cepstral coefficients.
            val sampleFrames = min(24, frameCount)
            val spectrumHz = sampleRate / 2.0
            val melBands = DoubleArray(MEL_BANDS)
            var centroidSum = 0.0
            var validFrames = 0
            for (s in 0 until sampleFrames) {
                val frameStart = (s * frameCount) / sampleFrames
                val offset = frameStart * frameSize
                val buf = DoubleArray(NFFT)
                for (k in 0 until NFFT) {
                    val idx = offset + k
                    val sample = if (idx < samples.size) samples[idx].toDouble() / 32768.0 else 0.0
                    val window = 0.5 - 0.5 * cos(2.0 * Math.PI * k / (NFFT - 1))
                    buf[k] = sample * window
                }
                val mag = DoubleArray(NFFT / 2)
                var weighted = 0.0
                var magnitude = 0.0
                for (k in 1 until NFFT / 2) {
                    var re = 0.0
                    var im = 0.0
                    val w = 2.0 * Math.PI * k / NFFT
                    for (t in 0 until NFFT) {
                        re += buf[t] * cos(w * t)
                        im -= buf[t] * sin(w * t)
                    }
                    val m = sqrt(re * re + im * im)
                    mag[k] = m
                    weighted += k * m
                    magnitude += m
                }
                if (magnitude <= 1e-9) continue
                centroidSum += weighted / magnitude / (NFFT / 2.0)
                validFrames++

                // Triangular mel-spaced filterbank (300Hz..7000Hz) + DCT-II.
                val loHz = 300.0
                val hiHz = min(7000.0, spectrumHz)
                fun hzToMel(hz: Double) = 2595.0 * kotlin.math.log10(1.0 + hz / 700.0)
                fun melToHz(m: Double) = 700.0 * (Math.pow(10.0, m / 2595.0) - 1.0)
                val melLo = hzToMel(loHz)
                val melHi = hzToMel(hiHz)
                val centers = DoubleArray(MEL_BANDS + 2) { i ->
                    melToHz(melLo + (melHi - melLo) * i / (MEL_BANDS + 1))
                }
                for (b in 0 until MEL_BANDS) {
                    var acc = 0.0
                    val left = centers[b]
                    val mid = centers[b + 1]
                    val right = centers[b + 2]
                    for (k in 1 until NFFT / 2) {
                        val hz = k * spectrumHz / NFFT
                        val w = when {
                            hz <= left || hz >= right -> 0.0
                            hz < mid -> (hz - left) / max(1e-6, mid - left)
                            else -> (right - hz) / max(1e-6, right - mid)
                        }
                        acc += mag[k] * w
                    }
                    melBands[b] += Math.log(1.0 + acc / 10.0)
                }
            }
            val centroid = if (validFrames > 0) centroidSum / validFrames else 0.0
            val mfcc = FloatArray(MFCC_COUNT)
            if (validFrames > 0) {
                for (b in 0 until MEL_BANDS) melBands[b] /= validFrames
                for (c in 0 until MFCC_COUNT) {
                    var acc = 0.0
                    for (b in 0 until MEL_BANDS) {
                        acc += melBands[b] * cos(Math.PI * c * (b + 0.5) / MEL_BANDS)
                    }
                    mfcc[c] = (round(acc * 100.0) / 100.0).toFloat()
                }
            }
            return SignalFeatures(
                durationSec, voicedRatio, env, zcrMean, zcrVariance, centroid,
                mfcc, round(speechRate * 100.0) / 100.0, round(pauseRatio * 100.0) / 100.0,
                round(rhythmVariance * 1000.0) / 1000.0
            )
        }
    }
}

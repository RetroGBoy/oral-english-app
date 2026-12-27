package com.oralenglish.app.asr

import android.content.res.AssetManager
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineMoonshineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig

/**
 * On-device speech recognizer (sherpa-onnx + Moonshine tiny, int8). Everything runs on the CPU of
 * the phone; no network client is involved.
 *
 * Privacy contract: the recognized text is returned to the caller for an immediate word-level
 * comparison with the target phrase and is then dropped. It is never logged, shown, persisted or
 * uploaded, and this class keeps no reference to it.
 */
class AsrEngine(private val assets: AssetManager) : com.oralenglish.app.engine.WordListener {

    enum class Status { UNTRIED, READY, UNAVAILABLE }

    var status: Status = Status.UNTRIED
        private set

    /** Short machine-readable reason when the recognizer cannot be used (no audio content). */
    var unavailableReason: String? = null
        private set

    private var recognizer: OfflineRecognizer? = null
    private val lock = Any()

    /** Loads the model on first use. Blocking; call from a background thread. */
    override fun ensureLoaded(): Boolean {
        synchronized(lock) {
            if (recognizer != null) return true
            if (status == Status.UNAVAILABLE) return false
            return try {
                val dir = "asr/$MODEL_DIR"
                val config = OfflineRecognizerConfig(
                    featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 64),
                    modelConfig = OfflineModelConfig(
                        moonshine = OfflineMoonshineModelConfig(
                            encoder = "$dir/encoder_model.ort",
                            mergedDecoder = "$dir/decoder_model_merged.ort"
                        ),
                        tokens = "$dir/tokens.txt",
                        numThreads = NUM_THREADS,
                        debug = false,
                        provider = "cpu"
                    )
                )
                recognizer = OfflineRecognizer(assetManager = assets, config = config)
                status = Status.READY
                true
            } catch (e: Throwable) {
                // UnsatisfiedLinkError and native aborts surface here on unsupported devices.
                recognizer = null
                unavailableReason = e.javaClass.simpleName
                status = Status.UNAVAILABLE
                false
            }
        }
    }

    /**
     * Transcribes 16 kHz mono PCM16 samples. Blocking; call from a background thread.
     * Returns null when the engine is unavailable; an empty string when nothing was recognized.
     */
    override fun transcribe(samples: ShortArray): String? {
        synchronized(lock) {
            val rec = recognizer ?: return null
            val floats = FloatArray(samples.size) { samples[it] / 32768.0f }
            val stream = rec.createStream()
            return try {
                stream.acceptWaveform(floats, SAMPLE_RATE)
                rec.decode(stream)
                rec.getResult(stream).text.trim()
            } finally {
                floats.fill(0.0f)
                stream.release()
            }
        }
    }

    fun release() {
        synchronized(lock) {
            recognizer?.release()
            recognizer = null
            if (status == Status.READY) status = Status.UNTRIED
        }
    }

    companion object {
        const val MODEL_DIR = "moonshine-tiny-en"
        const val SAMPLE_RATE = 16000
        const val NUM_THREADS = 2
    }
}

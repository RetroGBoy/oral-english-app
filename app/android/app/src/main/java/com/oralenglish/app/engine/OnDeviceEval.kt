package com.oralenglish.app.engine

/**
 * Audio exists only as an in-memory handle between AudioCapture and OnDeviceEval.
 * It is deliberately non-serializable: no Parcelable, no JSON, no file dump, no network client.
 */
class AudioHandle internal constructor(
    private var samples: ShortArray?
) {
    fun release() { samples = null }
    internal fun readSamples(): ShortArray? = samples
    fun isReleased(): Boolean = samples == null
}

enum class EvalOutcome { EVAL_OK, DEGRADED_SELF_COMPARE }

data class EvalResult(
    val outcome: EvalOutcome,
    val intelligibility: Int?,
    val hintLevel: Int,
    val repaired: Boolean,
    val evidenceId: String,
    val distance: Double? = null
)

interface OnDeviceEval {
    suspend fun evaluate(taskId: String, handle: AudioHandle): EvalResult
}

/**
 * W2 on-device comparator: compares signal descriptors against the bundled reference audio.
 * Output is an intelligibility band + hint level + evidence id, never an ASR裸分 or percentage.
 * W3 upgrades this implementation to sherpa-onnx behind the same interface.
 */
class SignalCompareEval(
    private val referenceProvider: (String) -> ShortArray?
) : OnDeviceEval {
    override suspend fun evaluate(taskId: String, handle: AudioHandle): EvalResult {
        val samples = handle.readSamples()
        return try {
            if (samples == null || samples.size < 1600) {
                EvalResult(EvalOutcome.DEGRADED_SELF_COMPARE, null, 0, false, degradedEvidence(taskId))
            } else {
                val features = SignalFeatures.extract(samples)
                if (features.voicedRatio < 0.12) {
                    EvalResult(EvalOutcome.DEGRADED_SELF_COMPARE, null, 0, false, degradedEvidence(taskId))
                } else {
                    val ref = referenceProvider(taskId)
                    val distance = if (ref != null && ref.size >= 1600) {
                        features.distanceTo(SignalFeatures.extract(ref))
                    } else 0.45
                    val band = (4 - (distance * 4.5).toInt()).coerceIn(0, 4)
                    val hint = (5 - band).coerceIn(0, 5)
                    EvalResult(
                        outcome = EvalOutcome.EVAL_OK,
                        intelligibility = band,
                        hintLevel = hint,
                        repaired = false,
                        evidenceId = "ev_${taskId}_${System.currentTimeMillis()}",
                        distance = distance
                    )
                }
            }
        } finally {
            handle.release()
        }
    }

    private fun degradedEvidence(taskId: String): String =
        "ev_${taskId}_degraded_${System.currentTimeMillis()}"
}

/** Deterministic local baseline retained as an explicit fallback for JVM-level contract checks. */
class LocalBaselineEval : OnDeviceEval {
    override suspend fun evaluate(taskId: String, handle: AudioHandle): EvalResult {
        val len = handle.readSamples()?.size ?: 0
        val result = EvalResult(
            outcome = if (len > 0) EvalOutcome.EVAL_OK else EvalOutcome.DEGRADED_SELF_COMPARE,
            intelligibility = if (len > 0) 2 else null,
            hintLevel = 0,
            repaired = false,
            evidenceId = "ev_${taskId}_w1"
        )
        handle.release()
        return result
    }
}

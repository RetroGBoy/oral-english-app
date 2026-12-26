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
}

enum class EvalOutcome { EVAL_OK, DEGRADED_SELF_COMPARE }

data class EvalResult(
    val outcome: EvalOutcome,
    val intelligibility: Int?,
    val hintLevel: Int,
    val repaired: Boolean,
    val evidenceId: String
)

interface OnDeviceEval {
    suspend fun evaluate(taskId: String, handle: AudioHandle): EvalResult
}

/** W1 placeholder: deterministic local baseline; native sherpa-onnx integration follows in W3. */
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

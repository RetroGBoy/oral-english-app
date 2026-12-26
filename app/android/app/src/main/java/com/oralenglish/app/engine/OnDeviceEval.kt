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
    val distance: Double? = null,
    val diagnosis: String = "",
    val hintText: String = ""
)

interface OnDeviceEval {
    suspend fun evaluate(taskId: String, handle: AudioHandle): EvalResult
}

/**
 * W3 on-device acoustic/prosodic comparator.
 * Multiple descriptors (envelope, duration, timbre/MFCC, voiced energy, rhythm/pace) are combined
 * into an intelligibility band (0-4) and a stepped hint (0-5). It never emits an ASR裸分
 * or percentage, never produces a transcript, and never calls a network client.
 * sherpa-onnx ASR can be plugged in behind OnDeviceEval without changing the UI or DB-L contract.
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
                if (features.voicedRatio < 0.10 || features.durationSec < 0.25) {
                    EvalResult(EvalOutcome.DEGRADED_SELF_COMPARE, null, 0, false, degradedEvidence(taskId))
                } else {
                    val refBytes = referenceProvider(taskId)
                    val refFeatures = if (refBytes != null && refBytes.size >= 1600) {
                        SignalFeatures.extract(refBytes)
                    } else null
                    val breakdown = refFeatures?.let { features.breakdownTo(it) }
                    val distance = breakdown?.overall ?: 0.45
                    val band = (4 - (distance * 4.6).toInt()).coerceIn(0, 4)
                    val hint = (5 - band).coerceIn(0, 5)
                    val diagnosis = breakdown?.primaryGap() ?: "no_reference"
                    val hintText = steppedHint(hint, diagnosis, features, refFeatures)
                    EvalResult(
                        outcome = EvalOutcome.EVAL_OK,
                        intelligibility = band,
                        hintLevel = hint,
                        repaired = false,
                        evidenceId = "ev_${taskId}_${System.currentTimeMillis()}",
                        distance = distance,
                        diagnosis = diagnosis,
                        hintText = hintText
                    )
                }
            }
        } finally {
            handle.release()
        }
    }

    /** Laddered hints: intelligibility -> pace/stress -> chunking -> listen back. */
    private fun steppedHint(
        hint: Int, diagnosis: String, f: SignalFeatures, ref: SignalFeatures?
    ): String = when {
        hint <= 1 -> "关键内容已经在，先听一遍示范音，把句尾说完整"
        hint == 2 && (diagnosis == "rhythm" || (ref != null && f.speechRate > ref.speechRate * 1.35)) ->
            "语速稍快，把核心词块放慢半拍，词之间留一点停顿"
        hint == 2 -> "把关键词说得更稳一些，避免吞掉词尾"
        hint == 3 && diagnosis == "timbre" -> "听一听示范音里元音的长短，再跟一遍"
        hint == 3 -> "把句子拆成两个词块，每块之间停一下"
        else -> "先听示范音，再影子跟读一遍，然后放慢重录"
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

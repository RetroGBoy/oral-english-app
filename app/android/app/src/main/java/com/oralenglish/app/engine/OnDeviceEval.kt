package com.oralenglish.app.engine

import com.oralenglish.app.asr.AsrEngine
import kotlinx.coroutines.withTimeoutOrNull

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
    val hintText: String = "",
    /** Target words the recognizer could not match. Never contains the recognized sentence. */
    val missingWords: List<String> = emptyList(),
    /** Target word paired with the single word heard in its place, when one can be identified. */
    val heardInstead: String? = null,
    /** "asr+acoustic", "asr" or "acoustic": tells the learner which on-device method produced the band. */
    val engine: String = "acoustic",
    /** Open-ended tasks only: how many words the word listener could make out, never which words. */
    val heardWordCount: Int? = null,
    /** Open-ended tasks only: descriptive speaking rate in words per minute. */
    val wordsPerMinute: Int? = null,
    val pauseRatio: Double? = null,
    /** 0-100 pronunciation accuracy; null for free-speaking or degraded rounds. */
    val accuracy: Int? = null,
    val completeness: Int? = null,
    val fluency: Int? = null,
    /** 0-100 acoustic similarity to the demo; null when no demo audio exists. */
    val similarity: Int? = null,
    /** "accurate" / "almost" / "needs_practice" / "start_with_listening". */
    val verdict: String = "",
    val verdictTitle: String = "",
    /** One status per target word; empty when the word listener was unavailable. */
    val wordVerdicts: List<PronunciationScorer.WordVerdict> = emptyList(),
    val targetWords: List<String> = emptyList(),
    /** At most three concrete, word-specific fixes. */
    val corrections: List<String> = emptyList(),
    val asrAvailable: Boolean = false
)

/** Minimal word-listener contract so the full scoring pipeline is testable without native ASR. */
interface WordListener {
    fun ensureLoaded(): Boolean
    fun transcribe(samples: ShortArray): String?
}

interface OnDeviceEval {
    suspend fun evaluate(
        taskId: String,
        /** The sentence to repeat, or null for an open-ended task with no fixed answer. */
        targetText: String?,
        referenceAssetId: String?,
        handle: AudioHandle
    ): EvalResult
}

/**
 * On-device scoring that combines two independent listeners, neither of which leaves the phone:
 *
 *  1. A word listener (offline recognizer): did the target words come out? A missing word is
 *     matched with the word heard in its place, which for minimal pairs is the useful feedback.
 *  2. A sound listener (acoustic comparison against the demo audio): duration, rhythm, timbre.
 *
 * The recognized sentence exists only inside [evaluate] and is dropped before the result is built.
 * The result carries only the comparison outcome (missing target words, at most one stand-in word).
 * If the recognizer is unavailable or too slow, scoring falls back to the sound listener alone.
 */
class HybridEval(
    private val referenceProvider: (String) -> ShortArray?,
    private val asr: WordListener?,
    private val asrTimeoutMs: Long = 20_000L,
    /** True for the group that receives every hint at once instead of one step at a time (AB-04). */
    private val fullHints: () -> Boolean = { false },
    /** Open-licensed phoneme guidance keyed by reference audio id and target word. */
    private val wordCuesProvider: (String) -> Map<String, String> = { emptyMap() }
) : OnDeviceEval {

    override suspend fun evaluate(
        taskId: String,
        targetText: String?,
        referenceAssetId: String?,
        handle: AudioHandle
    ): EvalResult {
        val samples = handle.readSamples()
        try {
            if (samples == null || samples.size < MIN_SAMPLES) {
                return degraded(taskId)
            }
            val features = SignalFeatures.extract(samples)
            if (features.voicedRatio < MIN_VOICED_RATIO || features.durationSec < MIN_DURATION_SEC) {
                return degraded(taskId)
            }
            val refSamples = referenceAssetId?.let(referenceProvider)?.takeIf { it.size >= MIN_SAMPLES }
            val refFeatures = refSamples?.let { SignalFeatures.extract(it) }
            val breakdown = refFeatures?.let { features.breakdownTo(it) }
            val distance = breakdown?.overall ?: 0.45
            val acousticBand = if (breakdown != null) bandFromDistance(distance) else null

            var recognized: String? = null
            if (asr != null && asr.ensureLoaded()) {
                recognized = withTimeoutOrNull(asrTimeoutMs) { asr.transcribe(samples) }
            }
            if (targetText.isNullOrBlank()) {
                // Open-ended task: there is no "correct sentence", so only count the words the
                // listener could make out and describe pace and pausing. No words are reported.
                val heard = recognized?.let { PronunciationScorer.words(it).size }
                recognized = null
                if (heard == null) {
                    // Without the word listener an open answer cannot be judged; self-compare takes over.
                    return EvalResult(
                        EvalOutcome.DEGRADED_SELF_COMPARE, null, 0, false,
                        "ev_${taskId}_degraded_${System.currentTimeMillis()}", engine = "none"
                    )
                }
                val wpm = (heard / features.durationSec * 60.0).toInt()
                val band = openBand(heard, features.pauseRatio)
                val hint = (5 - band).coerceIn(0, 5)
                return EvalResult(
                    outcome = EvalOutcome.EVAL_OK,
                    intelligibility = band,
                    hintLevel = hint,
                    repaired = false,
                    evidenceId = "ev_${taskId}_${System.currentTimeMillis()}",
                    diagnosis = "open_task",
                    hintText = openHint(heard, wpm, features.pauseRatio),
                    engine = "asr",
                    heardWordCount = heard,
                    wordsPerMinute = wpm,
                    pauseRatio = features.pauseRatio
                )
            }

            val report = recognized?.let { PronunciationScorer.align(targetText, it) }
            // The recognized sentence is not referenced from here on.
            recognized = null
            val asrScored = report != null && report.targetWords.isNotEmpty()
            val assessment = PronunciationAssessment.assess(
                report, features, breakdown, refFeatures?.pauseRatio
            )
            val band = PronunciationAssessment.accuracyToBand(assessment.accuracy)
            val hint = (5 - band).coerceIn(0, 5)
            val diagnosis = diagnose(asrScored, report, breakdown)
            val corrections = refineCorrections(
                assessment.corrections, report, referenceAssetId
            )
            val hintText = when {
                !asrScored -> "这次先听一遍示范音，再分小段跟着说"
                fullHints() -> corrections.joinToString("；").ifBlank { fullHint(diagnosis) } +
                    "；${assessment.nextStep}"
                else -> corrections.firstOrNull() ?: assessment.nextStep
            }
            return EvalResult(
                outcome = EvalOutcome.EVAL_OK,
                intelligibility = band,
                hintLevel = hint,
                repaired = false,
                evidenceId = "ev_${taskId}_${System.currentTimeMillis()}",
                distance = distance,
                diagnosis = diagnosis.first,
                hintText = hintText,
                missingWords = if (asrScored) report!!.missingWords else emptyList(),
                heardInstead = if (asrScored) report!!.confusions.firstOrNull()?.heard else null,
                engine = when {
                    asrScored && breakdown != null -> "asr+acoustic"
                    asrScored -> "asr"
                    else -> "acoustic"
                },
                pauseRatio = features.pauseRatio,
                accuracy = assessment.accuracy,
                completeness = assessment.completeness,
                fluency = assessment.fluency,
                similarity = assessment.similarity,
                verdict = assessment.verdict.name.lowercase(),
                verdictTitle = assessment.title,
                wordVerdicts = if (asrScored) report!!.verdicts else emptyList(),
                targetWords = if (asrScored) report!!.targetWords else emptyList(),
                corrections = corrections,
                asrAvailable = asrScored
            )
        } finally {
            handle.release()
        }
    }

    /**
     * Replaces a generic "listen again" line with a phoneme-level cue for the exact word that was
     * mispronounced, when open-licensed pronunciation data covers it. Never exceeds three lines.
     */
    private fun refineCorrections(
        base: List<String>, report: PronunciationScorer.Report?, referenceAssetId: String?
    ): List<String> {
        if (report == null || referenceAssetId == null) return base
        val cues = wordCuesProvider(referenceAssetId)
        if (cues.isEmpty()) return base
        val flawed = report.verdicts.filter { it.status != PronunciationScorer.WordStatus.OK }
        val specific = flawed.mapNotNull { v ->
            cues[v.word.lowercase()]?.let { "「${v.word}」$it" }
        }.distinct().take(3)
        if (specific.isEmpty()) return base
        return (specific + base.filter { !it.contains("没听清") && !it.contains("跟着示范音把重音") })
            .distinct().take(3)
    }

    private fun diagnose(
        asrScored: Boolean, report: PronunciationScorer.Report?, breakdown: SignalFeatures.Breakdown?
    ): Pair<String, String> = when {
        asrScored && report!!.confusions.isNotEmpty() ->
            "confusion" to "听起来像「${report.confusions[0].heard}」，目标是「${report.confusions[0].target}」"
        asrScored && report!!.missingWords.isNotEmpty() ->
            "missing_words" to "把「${report.missingWords.take(3).joinToString("、")}」说完整"
        asrScored && report!!.extraCount > 0 ->
            "extra_words" to "目标内容都说到了，去掉多余的字会更利落"
        asrScored -> "content_ok" to (breakdown?.primaryGap()?.let { gapLabel(it) } ?: "内容与节奏都在")
        else -> "no_asr" to (breakdown?.primaryGap()?.let { gapLabel(it) } ?: "no_reference")
    }

    private fun gapLabel(gap: String): String = when (gap) {
        "rhythm" -> "节奏"; "timbre" -> "元音"; "duration" -> "时长"
        "envelope" -> "重音"; "energy" -> "音量"; else -> gap
    }

    /** Laddered hints: words first, then the sound dimension that is furthest from the demo. */
    /** Every step of the ladder in one message, with the specific finding first. */
    private fun fullHint(diagnosis: Pair<String, String>): String {
        val specific = if (diagnosis.first in setOf("confusion", "missing_words", "extra_words")) diagnosis.second + "；" else ""
        return specific + "先听一遍示范音 → 找出没说清的词 → 放慢半拍，一个词一个词地跟读 → " +
            "把句子拆成两个词块，每块之间停一下 → 对照示范音的节奏完整地说一遍"
    }

    private fun steppedHint(
        hint: Int, diagnosis: Pair<String, String>, f: SignalFeatures
    ): String = when {
        diagnosis.first == "confusion" ->
            "${diagnosis.second}。听一遍示范音里这个音的长短，再放慢说一遍"
        diagnosis.first == "missing_words" ->
            "${diagnosis.second}，词尾不要吞掉；先听示范音，再一个词一个词地跟读"
        diagnosis.first == "extra_words" ->
            "${diagnosis.second}；对照示范音的节奏再说一次"
        diagnosis.first == "no_asr" ->
            if (hint <= 2) "内容和节奏都在，再挑战一个更长的句子"
            else "先听示范音，再影子跟读一遍，然后放慢重录"
        hint <= 1 -> "关键内容已经在，先听一遍示范音，把句尾说完整"
        hint == 2 && diagnosis.second == "节奏" -> "语速稍快，把核心词块放慢半拍，词之间留一点停顿"
        hint == 2 -> "把关键词说得更稳一些，避免吞掉词尾"
        hint == 3 && diagnosis.second == "元音" -> "听一听示范音里元音的长短，再跟一遍"
        hint == 3 -> "把句子拆成两个词块，每块之间停一下"
        else -> "先听示范音，再影子跟读一遍，然后放慢重录"
    }

    private fun degraded(taskId: String): EvalResult = EvalResult(
        EvalOutcome.DEGRADED_SELF_COMPARE, null, 0, false,
        "ev_${taskId}_degraded_${System.currentTimeMillis()}"
    )

    companion object {
    /** Open answers are graded on how much of them could be made out and how evenly they flowed. */
    fun openBand(heardWords: Int, pauseRatio: Double): Int {
        var band = when {
            heardWords == 0 -> 0
            heardWords <= 3 -> 1
            heardWords <= 8 -> 2
            else -> 3
        }
        if (heardWords >= 4 && pauseRatio > 0.55) band = maxOf(1, band - 1)
        if (heardWords >= 15 && pauseRatio <= 0.35) band = 4
        return band
    }

    private fun openHint(heard: Int, wpm: Int, pauseRatio: Double): String = when {
        heard == 0 -> "这次几乎没录到能辨认的英语，靠近一点麦克风、说响一些再试一次"
        pauseRatio > 0.55 -> "这一轮能听出 $heard 个词，停顿偏多；先在心里分成两句，再说一遍"
        wpm in 40..130 -> "这一轮能听出 $heard 个词，语速约 $wpm 词/分钟，节奏自然；试着多用一个刚学的词块"
        else -> "这一轮能听出 $heard 个词，语速约 $wpm 词/分钟；放慢半拍，把每句说完整"
    }

        const val MIN_SAMPLES = 1600
        const val MIN_VOICED_RATIO = 0.10
        const val MIN_DURATION_SEC = 0.25

        fun bandFromDistance(distance: Double): Int = (4 - (distance * 4.6).toInt()).coerceIn(0, 4)

        fun coverageBand(coverage: Double): Int = when {
            coverage >= 0.90 -> 4
            coverage >= 0.70 -> 3
            coverage >= 0.45 -> 2
            coverage >= 0.20 -> 1
            else -> 0
        }

        /**
         * The word listener decides; the sound listener can move the band by one step when the two
         * disagree strongly, so a correct sentence delivered very unevenly is not rated top marks
         * and an unclear word list with a close sound match is not rated zero.
         */
        fun combine(contentBand: Int?, acousticBand: Int?): Int {
            if (contentBand == null) return acousticBand ?: 2
            if (acousticBand == null) return contentBand
            return when {
                acousticBand >= contentBand + 2 -> minOf(4, contentBand + 1)
                acousticBand <= contentBand - 2 -> maxOf(0, contentBand - 1)
                else -> contentBand
            }
        }
    }
}

/** Deterministic local baseline retained as an explicit fallback for JVM-level contract checks. */
class LocalBaselineEval : OnDeviceEval {
    override suspend fun evaluate(
        taskId: String, targetText: String?, referenceAssetId: String?, handle: AudioHandle
    ): EvalResult {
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

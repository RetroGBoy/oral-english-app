package com.oralenglish.app.engine

/**
 * Pure-Kotlin, on-device check of a learner's word-bank dictation answer.
 * Reuses the same word alignment as pronunciation scoring so a spelling slip and a dropped
 * word get distinct, actionable verdicts. Never sends the answer off the phone.
 */
object DictationEvaluator {
    data class Result(
        val accuracy: Int,
        val okCount: Int,
        val needsWorkCount: Int,
        val missedCount: Int,
        val extraCount: Int,
        val verdicts: List<PronunciationScorer.WordVerdict>,
        val wrongWords: List<String>,
        val passed: Boolean,
        val hint: String
    ) {
        /** Maps the 0..100 score onto the same 0..4 DSR quality band used by speaking rounds. */
        val quality: Int get() = when {
            accuracy >= 95 -> 4
            accuracy >= 80 -> 3
            accuracy >= 60 -> 2
            accuracy >= 40 -> 1
            else -> 0
        }
    }

    fun evaluate(target: String, answer: String): Result {
        val report = PronunciationScorer.align(target, answer)
        val n = report.targetWords.size
        if (n == 0) {
            return Result(0, 0, 0, 0, report.extraCount, emptyList(), emptyList(), false, "先听一遍示范音")
        }
        val earned = report.okCount + 0.5 * report.needsWorkCount
        val extraPenalty = minOf(0.15, report.extraCount * 0.05) * n
        val accuracy = (100.0 * (earned - extraPenalty) / n).coerceIn(0.0, 100.0).toInt()
        val wrong = report.verdicts.filter { it.status != PronunciationScorer.WordStatus.OK }.map { it.word }
        val hint = when {
            accuracy >= 95 -> "全部拼对，接着把这句读出来"
            wrong.size <= 2 && wrong.isNotEmpty() -> "再点一下：${wrong.joinToString("、")}"
            report.missedCount >= n / 2 -> "先听整句，再按词块顺序慢慢拼"
            else -> "对照逐词结果，改好标出的词再拼一次"
        }
        return Result(
            accuracy = accuracy,
            okCount = report.okCount,
            needsWorkCount = report.needsWorkCount,
            missedCount = report.missedCount,
            extraCount = report.extraCount,
            verdicts = report.verdicts,
            wrongWords = wrong,
            passed = accuracy >= 80,
            hint = hint
        )
    }
}

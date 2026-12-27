package com.oralenglish.app.engine

import kotlin.math.roundToInt

/**
 * Learner-facing pronunciation assessment.
 *
 * Turns word-level alignment plus in-memory acoustic descriptors into a 0-100 accuracy score,
 * an unambiguous verdict, per-word corrections and a single concrete next step. The recognized
 * sentence never enters this class; only target words and at most one stand-in word per position.
 */
object PronunciationAssessment {

    enum class Verdict { ACCURATE, ALMOST, NEEDS_PRACTICE, START_WITH_LISTENING }

    data class Breakdown(
        val accuracy: Int,
        val completeness: Int,
        val fluency: Int,
        /** Similarity to the reference voice; null when no reference audio exists. */
        val similarity: Int?,
        val verdict: Verdict,
        val title: String,
        val corrections: List<String>,
        val nextStep: String
    )

    private val FUNCTION_WORDS = setOf(
        "a", "an", "the", "to", "of", "in", "on", "at", "for", "with", "by", "from",
        "is", "am", "are", "was", "were", "be", "been", "do", "does", "did",
        "i", "you", "he", "she", "it", "we", "they", "me", "him", "her", "us", "them",
        "my", "your", "his", "its", "our", "their", "and", "or", "but", "if", "that"
    )

    private fun weight(word: String): Double = if (word in FUNCTION_WORDS) 0.5 else 1.0

    fun assess(
        report: PronunciationScorer.Report?,
        features: SignalFeatures,
        acoustic: SignalFeatures.Breakdown?,
        /** Pause ratio of the reference demo, so a naturally paced demo is not penalised. */
        referencePauseRatio: Double? = null
    ): Breakdown {
        val similarity = acoustic?.let { ((1.0 - it.overall) * 100.0).roundToInt().coerceIn(0, 100) }
        val baselinePause = referencePauseRatio ?: 0.28
        val fluency = ((100.0 - (
            ((features.pauseRatio - baselinePause).coerceAtLeast(0.0) * 1.3 +
                (acoustic?.rhythm ?: 0.0) * 0.45 +
                (acoustic?.duration ?: 0.0) * 0.25) * 100.0
        )).roundToInt()).coerceIn(0, 100)

        if (report == null || report.targetWords.isEmpty()) {
            val acousticScore = similarity ?: fluency
            return Breakdown(
                accuracy = acousticScore,
                completeness = 0,
                fluency = fluency,
                similarity = similarity,
                verdict = Verdict.START_WITH_LISTENING,
                title = "这次先听一遍，再跟着说",
                corrections = emptyList(),
                nextStep = "听示范音，把句子分成两小段，先读准关键词再连起来"
            )
        }

        var earned = 0.0
        var total = 0.0
        var missedWeight = 0.0
        var polishWeight = 0.0
        for (v in report.verdicts) {
            val w = weight(v.word)
            total += w
            when (v.status) {
                PronunciationScorer.WordStatus.OK -> earned += w
                PronunciationScorer.WordStatus.NEEDS_WORK -> { earned += w * 0.55; polishWeight += w * 0.35 }
                PronunciationScorer.WordStatus.MISSED -> missedWeight += w
            }
        }
        if (total <= 0.0) total = 1.0
        val wordScore = (earned / total * 100.0).roundToInt().coerceIn(0, 100)
        val extraPenalty = report.extraCount * 0.12 / report.targetWords.size.coerceAtLeast(1)
        val completeness = ((1.0 - (missedWeight + polishWeight) / total - extraPenalty)
            .coerceIn(0.0, 1.0) * 100.0).roundToInt()
        val accuracy = if (similarity != null) {
            (wordScore * 0.72 + similarity * 0.16 + fluency * 0.12).roundToInt().coerceIn(0, 100)
        } else {
            (wordScore * 0.85 + fluency * 0.15).roundToInt().coerceIn(0, 100)
        }

        val verdict = verdictOf(accuracy)
        val corrections = mutableListOf<String>()
        for (v in report.verdicts) {
            if (corrections.size >= 3) break
            val hint = when {
                v.status == PronunciationScorer.WordStatus.NEEDS_WORK && v.heard != null ->
                    "「${v.word}」听起来像「${v.heard}」，放慢把这个音发到位"
                v.status == PronunciationScorer.WordStatus.MISSED && v.heard != null ->
                    "「${v.word}」读成了「${v.heard}」，点这个词听一遍再跟"
                v.status == PronunciationScorer.WordStatus.MISSED ->
                    "「${v.word}」没听清，把词尾说完整"
                else -> null
            }
            if (hint != null) corrections.add(hint)
        }
        if (fluency < 68 && corrections.size < 3) {
            corrections.add("停顿偏多，词之间留半拍，整句再顺一遍")
        }
        if (corrections.isEmpty() && accuracy < 90) {
            corrections.add("词都读到了，跟着示范音把重音和节奏再稳一点")
        }
        val title = titleOf(verdict, corrections.size)
        val nextStep = corrections.firstOrNull()
            ?: "跟着示范音再说一遍，保持这个节奏"
        return Breakdown(accuracy, completeness, fluency, similarity, verdict, title, corrections, nextStep)
    }

    fun verdictOf(accuracy: Int): Verdict = when {
        accuracy >= 90 -> Verdict.ACCURATE
        accuracy >= 75 -> Verdict.ALMOST
        accuracy >= 60 -> Verdict.NEEDS_PRACTICE
        else -> Verdict.START_WITH_LISTENING
    }

    fun titleOf(verdict: Verdict, issueCount: Int): String = when (verdict) {
        Verdict.ACCURATE -> "读准了"
        Verdict.ALMOST -> "基本准确，再打磨 $issueCount 处"
        Verdict.NEEDS_PRACTICE -> "还有 $issueCount 处要再练"
        Verdict.START_WITH_LISTENING -> "先听一遍示范音，再分小段跟读"
    }

    /** Maps the 0-100 accuracy onto the legacy 0-4 band kept in session_result for scheduling. */
    fun accuracyToBand(accuracy: Int): Int = when {
        accuracy >= 90 -> 4
        accuracy >= 75 -> 3
        accuracy >= 60 -> 2
        accuracy >= 40 -> 1
        else -> 0
    }
}

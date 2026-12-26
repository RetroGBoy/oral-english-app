package com.oralenglish.app.engine

import com.oralenglish.app.data.PairItem
import kotlin.random.Random

data class PairQuestion(
    val pair: PairItem,
    val expectedSide: String,
    val word: String,
    val evidenceId: String
)

data class PairAnswer(
    val correct: Boolean,
    val expectedSide: String,
    val chosenSide: String,
    val focus: String,
    val nextStep: String,
    val evidenceId: String
)

/**
 * W3 minimal-pair listening drill: plays one side of a pair and asks for 2-choice identification.
 * Scoring and audio playback are strictly on-device; no audio or choice trace leaves the phone.
 */
class MinimalPairEvaluator(private val random: Random = Random.Default) {
    fun nextQuestion(pair: PairItem): PairQuestion {
        val side = if (random.nextBoolean()) "a" else "b"
        return PairQuestion(
            pair = pair,
            expectedSide = side,
            word = if (side == "a") pair.a else pair.b,
            evidenceId = "ev_pair_${pair.id}_${System.currentTimeMillis()}"
        )
    }

    fun judge(question: PairQuestion, chosenSide: String): PairAnswer = PairAnswer(
        correct = chosenSide == question.expectedSide,
        expectedSide = question.expectedSide,
        chosenSide = chosenSide,
        focus = question.pair.focus,
        nextStep = if (chosenSide == question.expectedSide) {
            "跟读一次 ${question.word}，感受 ${question.pair.focus} 的口型"
        } else {
            "先对比听 ${question.pair.a} 与 ${question.pair.b}，再放慢跟读 ${question.word}"
        },
        evidenceId = question.evidenceId
    )
}

package com.oralenglish.app.engine

import com.oralenglish.app.data.LocalDb

data class FeedbackMessage(
    val ruleId: String,
    val text: String,
    val dimension: String,
    val toneTier: String,
    val intensity: String,
    val nextStep: String,
    val evidenceId: String
)

/**
 * Evidence-bound positive feedback supporting learning engagement (energy/interest/persistence/safety).
 * Praise, celebration and sharing are by-product layers and can be disabled without affecting training.
 * Copy ledger: docs/18_USER_ONBOARDING_COPY.md. Accuracy and word-level corrections come from
 * EvalResult; this composer only adds the motivational line and caps praise. Never emits
 * personality praise or social comparison.
 */
class FeedbackComposer(private val db: LocalDb) {
    companion object {
        const val T3_WEEKLY_MAX = 2
    }

    fun compose(
        result: EvalResult,
        taskId: String,
        sessionId: String,
        minorMode: Boolean,
        effectLayerEnabled: Boolean,
        now: Long = System.currentTimeMillis(),
        maxToneTier: String = "T3",
        /** Highest praise intensity this learner may receive ("E2" for the restrained group of AB-05). */
        maxIntensity: String = "E4"
    ): FeedbackMessage {
        val band = result.intelligibility
        val history = db.bandHistory(taskId, 5)
        val previousBest = history.drop(1).maxOrNull() ?: 0

        var ruleId: String
        var text: String
        var dimension = "energy"
        var tone = "T1"
        var intensity = "E0"
        var nextStep: String

        val accuracy = result.accuracy
        when {
            result.outcome == EvalOutcome.DEGRADED_SELF_COMPARE -> {
                ruleId = "FB-DEGRADED"
                text = "这次没能听清，先听一遍示范音，再用 1–5 分记下感受"
                nextStep = "靠近一点麦克风，放慢再说一遍"
                dimension = "safety"
            }
            accuracy == null && band == null -> {
                ruleId = "FB-DEGRADED"
                text = "这次没太听清，换个安静一点的地方再试一次就好"
                nextStep = "先听示范音，再放慢重录"
                dimension = "safety"
            }
            (accuracy ?: 0) >= 90 && !minorMode && effectLayerEnabled &&
                previousBest > 0 && band != null && band - previousBest >= 1 &&
                db.weeklyT3Count(now) < T3_WEEKLY_MAX -> {
                ruleId = "FB-04"
                text = "这次读得又准又稳，比第一次利落多了"
                tone = "T3"
                intensity = "E3"
                dimension = "interest"
                nextStep = "用这个词块造一个自己的句子"
            }
            (accuracy ?: 0) >= 90 -> {
                ruleId = "FB-01"
                text = "这句读准了，每个词都送到了"
                tone = "T1"
                intensity = "E1"
                nextStep = "再挑战一个更长的情境句"
            }
            (accuracy ?: 0) >= 75 -> {
                ruleId = "FB-02"
                text = "基本准确，把标出来的几处再打磨一下就到位了"
                tone = "T1"
                intensity = "E1"
                dimension = "persistence"
                nextStep = "点开标出的词听一遍，再跟读一次"
            }
            result.repaired && (accuracy ?: 0) >= 60 -> {
                ruleId = "FB-06"
                text = "刚才那次调整起作用了，比上一遍更清楚"
                tone = "T2"
                intensity = "E2"
                dimension = "persistence"
                nextStep = "记下这次的节奏，明天复用"
            }
            else -> {
                ruleId = "FB-05"
                text = "方向对了，先听示范音，对着标出的词再跟一遍就好"
                tone = "T1"
                intensity = "E0"
                dimension = "safety"
                nextStep = "先听示范音，再放慢重录"
            }
        }

        if (result.hintText.isNotBlank()) nextStep = result.hintText
        if (minorMode) { tone = "T1"; intensity = "E0" }
        if (!effectLayerEnabled) { tone = "T1"; intensity = "E0" }
        if (maxToneTier == "T2" && tone == "T3") { tone = "T2"; intensity = "E2" }
        // The praise layer is capped, never raised: the next step stays the same either way.
        if (intensity.removePrefix("E").toIntOrNull() ?: 0 > maxIntensity.removePrefix("E").toIntOrNull() ?: 4) {
            intensity = maxIntensity
        }

        db.insertFeedbackEvidence(
            evidenceId = result.evidenceId,
            sessionId = sessionId,
            dimension = dimension,
            toneTier = tone,
            intensity = intensity,
            ruleId = ruleId,
            createdAt = now
        )
        db.insertEngagement("active_review", now, result.evidenceId)
        return FeedbackMessage(ruleId, text, dimension, tone, intensity, nextStep, result.evidenceId)
    }
}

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
 * Copy ledger: docs/18_USER_ONBOARDING_COPY.md. Never emits ASR裸分, personality praise or social comparison.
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

        when {
            result.outcome == EvalOutcome.DEGRADED_SELF_COMPARE -> {
                ruleId = "FB-DEGRADED"
                text = "本机分析暂时受限，改用自评与原音对比继续"
                nextStep = "听一遍示范音，再用 1–5 分自评记录感受"
                dimension = "safety"
            }
            band == null -> {
                ruleId = "FB-DEGRADED"
                text = "这次没太听清，换个安静一点的地方再试一次就好"
                nextStep = "先听示范音，再放慢重录"
                dimension = "safety"
            }
            band >= 3 && !minorMode && effectLayerEnabled &&
                previousBest > 0 && band - previousBest >= 2 && db.weeklyT3Count(now) < T3_WEEKLY_MAX -> {
                ruleId = "FB-04"
                text = "这一句简直像把路线图直接说给大家听了！"
                tone = "T3"
                intensity = "E3"
                dimension = "interest"
                nextStep = "用这个词块造一个自己的句子"
            }
            band >= 3 -> {
                if (previousBest in 1..2 && band - previousBest >= 1) {
                    ruleId = "FB-02"
                    text = "这个词块这次说得清楚多了，比起第一次更连贯"
                    tone = "T2"
                    intensity = "E2"
                    dimension = "persistence"
                    nextStep = "把它放进明天的复习队列"
                } else {
                    ruleId = "FB-01"
                    text = "这句的节奏很稳，关键短语也送到了"
                    tone = "T1"
                    intensity = "E1"
                    nextStep = "再挑战一个更长的情境句"
                }
            }
            result.repaired -> {
                ruleId = "FB-06"
                text = "刚才那次调整起作用了，连读比上一遍顺"
                tone = "T2"
                intensity = "E2"
                dimension = "persistence"
                nextStep = "记下这次的节奏，明天复用"
            }
            else -> {
                ruleId = "FB-05"
                text = "意思大致能跟上，把关键词块放慢半拍会更清楚"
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

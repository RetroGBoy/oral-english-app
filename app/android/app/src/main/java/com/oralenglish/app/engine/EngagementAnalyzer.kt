package com.oralenglish.app.engine

import com.oralenglish.app.data.LocalDb

data class EngagementDimensions(
    val energy: Double,
    val interest: Double,
    val persistence: Double,
    val emotionalSafety: Double,
    val lowAchievementHighAnxiety: Boolean,
    val maxToneTier: String,
    val recentEvidence: List<String>
)

/**
 * W6 engagement-primary engine: four dimensions derived only from on-device engagement signals.
 * low_achievement_high_anxiety caps tone at T2 (data_contract + feedback_rules).
 * Praise, celebration and sharing remain by-product layers.
 */
class EngagementAnalyzer(private val db: LocalDb) {
    companion object {
        const val LOW_BAND_THRESHOLD = 1.5
        const val HIGH_FRUSTRATION_THRESHOLD = 2
    }

    fun evaluate(now: Long = System.currentTimeMillis()): EngagementDimensions {
        val counts = db.engagementCounts()
        val active = (counts["active_review"] ?: 0) + (counts["self_open"] ?: 0)
        val extra = counts["voluntary_extra"] ?: 0
        val returned = counts["return_after_frustration"] ?: 0
        val focus = counts["pair_drill"] ?: 0
        val total = maxOf(1, active + extra + returned + focus).toDouble()

        val energy = minOf(1.0, (active + focus) / total)
        val interest = minOf(1.0, (extra + focus * 0.5 + db.feedbackEvidenceCount()) / total)
        val persistence = minOf(1.0, active / maxOf(1.0, db.sessionCount().toDouble()) / 2.0)
        val emotionalSafety = 1.0 - minOf(1.0, returned / total)

        val bands = db.allBands()
        val lowAchievement = db.sessionCount() >= 5 &&
            bands.isNotEmpty() && bands.average() <= LOW_BAND_THRESHOLD
        val highAnxiety = returned >= HIGH_FRUSTRATION_THRESHOLD
        val fragile = lowAchievement && highAnxiety
        return EngagementDimensions(
            energy = round2(energy),
            interest = round2(interest),
            persistence = round2(persistence),
            emotionalSafety = round2(emotionalSafety),
            lowAchievementHighAnxiety = fragile,
            maxToneTier = if (fragile) "T2" else "T3",
            recentEvidence = db.recentFeedbackEvidence(6)
        )
    }

    private fun round2(v: Double): Double = kotlin.math.round(v * 100.0) / 100.0
}

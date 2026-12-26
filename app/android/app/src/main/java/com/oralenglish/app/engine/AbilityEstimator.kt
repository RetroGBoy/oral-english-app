package com.oralenglish.app.engine

import kotlin.math.exp

data class AbilitySnapshot(
    val theta: Double,
    val levelBand: String,
    val levelUncertainty: Double,
    val dimensionVector: Map<String, Double>,
    val minSessions: Int = 10
)

/** On-device ability estimation; respects min_sample_rules from data_contract.json. */
object AbilityEstimator {
    private const val MIN_SESSIONS = 10

    /** Positive gradient: higher observed quality increases theta (regression test locked). */
    fun updateTheta(theta: Double, itemDifficulty: Double, quality01: Double, learningRate: Double = 0.25): Double {
        val expected = 1.0 / (1.0 + exp(-(theta - itemDifficulty)))
        return theta + learningRate * (quality01 - expected)
    }

    fun estimate(
        sessionCount: Int,
        bands: List<Int>,
        engagementCounts: Map<String, Int>,
        feedbackEvidenceCount: Int
    ): AbilitySnapshot {
        val active = (engagementCounts["active_review"] ?: 0).toDouble()
        val extra = (engagementCounts["voluntary_extra"] ?: 0).toDouble()
        val returnAfter = (engagementCounts["return_after_frustration"] ?: 0).toDouble()
        val totalEvent = maxOf(1.0, active + extra + returnAfter)
        val dimensionVector = mapOf(
            "energy" to round2((active + extra) / totalEvent),
            "interest" to round2(minOf(1.0, feedbackEvidenceCount / maxOf(1.0, active) / 3.0)),
            "persistence" to round2(minOf(1.0, active / maxOf(1.0, sessionCount.toDouble()) / 3.0)),
            "emotional_safety" to round2(1.0 - minOf(1.0, returnAfter / totalEvent))
        )
        if (sessionCount < MIN_SESSIONS || bands.isEmpty()) {
            return AbilitySnapshot(
                theta = 0.0,
                levelBand = "data_accumulating",
                levelUncertainty = 1.0,
                dimensionVector = dimensionVector
            )
        }
        val mean = bands.average()
        val theta = (mean - 2.0) / 2.0
        val band = when {
            mean >= 3.5 -> "B1–B2"
            mean >= 3.0 -> "A2–B1"
            mean >= 2.0 -> "A2"
            else -> "A1"
        }
        val uncertainty = round2(maxOf(0.12, 0.9 - sessionCount * 0.035))
        return AbilitySnapshot(theta, band, uncertainty, dimensionVector)
    }

    private fun round2(v: Double): Double = kotlin.math.round(v * 100.0) / 100.0
}

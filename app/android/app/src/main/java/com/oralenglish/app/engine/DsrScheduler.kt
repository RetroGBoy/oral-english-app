package com.oralenglish.app.engine

import com.oralenglish.app.data.DsrRow
import kotlin.math.max
import kotlin.math.min

/** On-device equivalent of app/core/engine/dsr.py: bounded difficulty/stability/retrievability update. */
object DsrScheduler {
    private const val DAY_MS = 24L * 60 * 60 * 1000

    fun update(
        previous: DsrRow?,
        quality: Int, // 0..4 intelligibility band; -1 for degraded self-rating mapped externally
        now: Long = System.currentTimeMillis(),
        /** Multiplies the scheduled interval; below 1.0 schedules reviews sooner (AB-07 group B). */
        intervalScale: Double = 1.0
    ): DsrRow {
        val q = quality.coerceIn(0, 4)
        val difficulty = if (previous == null) {
            0.5 + (2 - q) * 0.08
        } else {
            min(1.0, max(0.1, previous.difficulty + (2 - q) * 0.06))
        }
        val stability = if (previous == null) {
            when (q) { 4 -> 4.0; 3 -> 2.0; 2 -> 1.0; 1 -> 0.5; else -> 0.25 }
        } else if (q <= 1) {
            0.4
        } else {
            val growth = 1.0 + (q - 1) * (0.55 - 0.25 * difficulty)
            min(120.0, max(0.4, previous.stability * growth))
        }
        val retrievability = min(1.0, 0.75 + q * 0.06)
        val dueAt = now + (stability * intervalScale.coerceIn(0.25, 2.0) * DAY_MS).toLong()
        return DsrRow(
            itemId = previous?.itemId ?: "unknown",
            difficulty = difficulty,
            stability = stability,
            retrievability = retrievability,
            dueAt = dueAt,
            reps = (previous?.reps ?: 0) + 1,
            lapses = (previous?.lapses ?: 0) + if (q <= 1) 1 else 0
        )
    }
}

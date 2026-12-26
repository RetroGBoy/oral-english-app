package com.oralenglish.app.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Builds a DB-U snapshot strictly conforming to app/core/schema/db_u_sync.json. */
object SyncSnapshotBuilder {
    fun hourBucket(now: Long = System.currentTimeMillis()): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:00:00'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date(now))
    }

    fun allowedBand(raw: String?): String? = when (raw) {
        "A1", "A2", "B1", "B2", "C1", "data_accumulating", null -> raw
        else -> {
            val core = raw?.take(2)
            when (core) {
                "A1", "A2", "B1", "B2", "C1" -> core
                else -> null
            }
        }
    }

    fun build(
        whitelist: SyncWhitelist,
        snapshotSeq: Int,
        accountIdHash: String,
        levelBand: String?,
        levelUncertainty: Double,
        dimensionVector: List<Double>,
        reviewedCount: Int,
        stableCount: Int,
        activeSessionsBucket: Int,
        voluntaryExtraBucket: Int,
        returnAfterFrustration: Int,
        now: Long = System.currentTimeMillis()
    ): Map<String, Any?> {
        require(snapshotSeq >= 1)
        require(accountIdHash.matches(Regex("[a-f0-9]{64}"))) { "account_id_hash must be SHA-256 hex" }
        require(dimensionVector.size == 5)
        return whitelist.validate(
            mapOf<String, Any?>(
                "snapshot_seq" to snapshotSeq,
                "account_id_hash" to accountIdHash,
                "level_band" to allowedBand(levelBand),
                "level_uncertainty" to levelUncertainty.coerceIn(0.0, 1.0),
                "dimension_vector" to dimensionVector,
                "mastery_progress" to mapOf(
                    "reviewed_count" to reviewedCount,
                    "stable_count" to stableCount
                ),
                "engagement_summary" to mapOf(
                    "active_sessions_bucket" to activeSessionsBucket,
                    "voluntary_extra_bucket" to voluntaryExtraBucket,
                    "return_after_frustration" to returnAfterFrustration
                ),
                "created_at_bucket" to hourBucket(now)
            )
        )
    }
}

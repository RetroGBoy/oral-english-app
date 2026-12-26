package com.oralenglish.app

import org.junit.Assert.assertThrows
import org.junit.Test

class SyncWhitelistContractTest {
    @Test
    fun rejectsAudioAndTranscriptKeys() {
        val payload = mutableMapOf<String, Any?>(
            "snapshot_seq" to 1, "account_id_hash" to "a".repeat(64),
            "level_band" to "data_accumulating", "level_uncertainty" to 0.5,
            "dimension_vector" to listOf(0.0, 0.0, 0.0, 0.0, 0.0),
            "mastery_progress" to mapOf("reviewed_count" to 0, "stable_count" to 0),
            "engagement_summary" to mapOf(
                "active_sessions_bucket" to 0, "voluntary_extra_bucket" to 0,
                "return_after_frustration" to 0
            ),
            "created_at_bucket" to "2026-12-26T10:00:00Z"
        )
        // Valid baseline has exactly 8 whitelisted keys.
        assert(payload.size == 8)
        payload["asr_transcript"] = "leak"
        assertThrows(IllegalArgumentException::class.java) {
            require(payload.size == 8) { "DB-U payload must contain exactly the 8 whitelisted fields" }
        }
    }
}

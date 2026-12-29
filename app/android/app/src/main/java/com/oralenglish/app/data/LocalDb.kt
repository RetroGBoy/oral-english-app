package com.oralenglish.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class DsrRow(
    val itemId: String, val difficulty: Double, val stability: Double,
    val retrievability: Double, val dueAt: Long, val reps: Int, val lapses: Int
)

data class ImportedItem(
    val itemId: String, val text: String, val sourceName: String?, val createdAt: Long
)

/**
 * DB-L: on-device single source of truth.
 * DDL is loaded from assets/core/db_l.sqlite.sql (app/core/schema is the single source).
 * No audio bytes, voiceprints, transcripts or item-level traces are persisted here.
 */
class LocalDb(context: Context) : SQLiteOpenHelper(context.applicationContext, "db_l_encrypted.sqlite", null, DB_VERSION) {
    companion object {
        const val DB_VERSION = 4
        const val ALIAS = "oralenglish_dbl_key"
        const val SNAPSHOT_FIELDS = 8
    }

    private val appContext: Context = context.applicationContext

    init { ensureKeystoreKey() }

    private fun ensureKeystoreKey() {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (!ks.containsAlias(ALIAS)) {
            val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            gen.init(
                KeyGenParameterSpec.Builder(
                    ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build()
            )
            gen.generateKey()
        }
    }

    private fun secretKey(): SecretKey =
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.getKey(ALIAS, null) as SecretKey

    /** AES-GCM field-level encryption for optional identity linkage values. */
    fun encryptMeta(plain: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val iv = cipher.iv
        val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(iv + ct, Base64.NO_WRAP)
    }

    override fun onCreate(db: SQLiteDatabase) {
        val ddl = appContext.assets.open("core/db_l.sqlite.sql")
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
        // Comment lines are dropped before splitting: a semicolon inside a comment would otherwise
        // cut a statement in half (this crashed the v1 -> v2 upgrade on a device).
        ddl.lineSequence().filterNot { it.trimStart().startsWith("--") }.joinToString("\n")
            .split(";").map { it.trim() }.filter { it.isNotEmpty() }.forEach { db.execSQL(it) }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Explicit additive migration policy: never silently drop or rename user tables.
        if (newVersion > oldVersion) {
            if (oldVersion < 3 && !hasColumn(db, "session_result", "accuracy")) {
                db.execSQL("ALTER TABLE session_result ADD COLUMN accuracy INTEGER")
            }
            // Every statement in the schema is "IF NOT EXISTS": re-running creates the additive
            // tables (experiment_event, local_crash_record, imported_item, course_progress)
            // and leaves existing rows intact.
            onCreate(db)
        }
    }

    private fun hasColumn(db: SQLiteDatabase, table: String, column: String): Boolean =
        db.rawQuery("PRAGMA table_info($table)", null).use { c ->
            val idx = c.getColumnIndex("name")
            while (c.moveToNext()) if (c.getString(idx) == column) return true
            false
        }

    fun localUserId(): String = readOrCreateLocalId()

    private fun readOrCreateLocalId(): String {
        readableDatabase.rawQuery("SELECT local_user_id FROM identity LIMIT 1", null).use { c ->
            if (c.moveToFirst()) return c.getString(0)
        }
        val id = "lu_" + java.util.UUID.randomUUID().toString().replace("-", "")
        writableDatabase.execSQL(
            "INSERT INTO identity (local_user_id, created_at, consent_version) VALUES (?, ?, ?)",
            arrayOf<Any>(id, System.currentTimeMillis(), "v1.0")
        )
        return id
    }

    fun setConsentVersion(version: String) {
        writableDatabase.execSQL("UPDATE identity SET consent_version = ?", arrayOf<Any>(version))
    }

    fun consentVersion(): String {
        readableDatabase.rawQuery("SELECT consent_version FROM identity LIMIT 1", null).use { c ->
            if (c.moveToFirst()) return c.getString(0)
        }
        return ""
    }

    fun upsertDsr(row: DsrRow) {
        val cv = ContentValues().apply {
            put("item_id", row.itemId)
            put("difficulty", row.difficulty)
            put("stability", row.stability)
            put("retrievability", row.retrievability)
            put("due_at", row.dueAt)
            put("reps", row.reps)
            put("lapses", row.lapses)
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("dsr_state", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun dsrRow(itemId: String): DsrRow? {
        readableDatabase.rawQuery(
            "SELECT item_id,difficulty,stability,retrievability,due_at,reps,lapses FROM dsr_state WHERE item_id=?",
            arrayOf(itemId)
        ).use { c ->
            if (!c.moveToFirst()) return null
            return DsrRow(
                c.getString(0), c.getDouble(1), c.getDouble(2), c.getDouble(3),
                c.getLong(4), c.getInt(5), c.getInt(6)
            )
        }
    }

    fun dueItems(now: Long = System.currentTimeMillis(), limit: Int = 50): List<String> {
        val out = mutableListOf<String>()
        readableDatabase.rawQuery(
            "SELECT item_id FROM dsr_state WHERE due_at <= ? ORDER BY due_at ASC LIMIT ?",
            arrayOf(now.toString(), limit.toString())
        ).use { c ->
            while (c.moveToNext()) out.add(c.getString(0))
        }
        return out
    }

    /** Due dictation cards only; they share dsr_state but never pollute speaking evidence bands. */
    fun dueDictationIds(now: Long = System.currentTimeMillis(), limit: Int = 30): List<String> {
        val out = mutableListOf<String>()
        readableDatabase.rawQuery(
            "SELECT item_id FROM dsr_state WHERE item_id LIKE 'dic_%' AND due_at <= ? ORDER BY due_at ASC LIMIT ?",
            arrayOf(now.toString(), limit.toString())
        ).use { c ->
            while (c.moveToNext()) out.add(c.getString(0))
        }
        return out
    }

    fun insertSession(
        sessionId: String, taskId: String, startedAt: Long, completedAt: Long?,
        intelligibility: Int?, hintLevel: Int, repaired: Boolean,
        selfRating: Int?, degradedMode: String?, accuracy: Int? = null
    ) {
        val cv = ContentValues().apply {
            put("session_id", sessionId)
            put("task_id", taskId)
            put("started_at", startedAt)
            if (completedAt != null) put("completed_at", completedAt)
            if (intelligibility != null) put("intelligibility", intelligibility)
            if (accuracy != null) put("accuracy", accuracy)
            put("hint_level", hintLevel)
            put("repaired", if (repaired) 1 else 0)
            if (selfRating != null) put("self_rating", selfRating)
            if (degradedMode != null) put("degraded_mode", degradedMode)
        }
        writableDatabase.insertWithOnConflict("session_result", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
    }

    /**
     * Sessions that carry a machine-scored band. Self-rated and abandoned rounds have no band and
     * are not evidence, so they must never count towards the sample size for an ability band.
     */
    fun evidenceCount(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM session_result WHERE intelligibility IS NOT NULL", null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun sessionCount(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM session_result", null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun bandHistory(taskId: String, limit: Int = 5): List<Int> {
        val out = mutableListOf<Int>()
        readableDatabase.rawQuery(
            "SELECT intelligibility FROM session_result WHERE task_id=? AND intelligibility IS NOT NULL ORDER BY started_at DESC LIMIT ?",
            arrayOf(taskId, limit.toString())
        ).use { c ->
            while (c.moveToNext()) out.add(c.getInt(0))
        }
        return out
    }

    fun accuracyHistory(taskId: String, limit: Int = 5): List<Int> {
        val out = mutableListOf<Int>()
        readableDatabase.rawQuery(
            "SELECT accuracy FROM session_result WHERE task_id=? AND accuracy IS NOT NULL ORDER BY started_at DESC LIMIT ?",
            arrayOf(taskId, limit.toString())
        ).use { c ->
            while (c.moveToNext()) out.add(c.getInt(0))
        }
        return out
    }

    fun allAccuracies(limit: Int = 30): List<Int> {
        val out = mutableListOf<Int>()
        readableDatabase.rawQuery(
            "SELECT accuracy FROM session_result WHERE accuracy IS NOT NULL ORDER BY started_at DESC LIMIT ?",
            arrayOf(limit.toString())
        ).use { c ->
            while (c.moveToNext()) out.add(c.getInt(0))
        }
        return out
    }

    fun insertImportedItem(
        itemId: String, text: String, sourceName: String? = null,
        createdAt: Long = System.currentTimeMillis()
    ) {
        writableDatabase.insertWithOnConflict("imported_item", null, ContentValues().apply {
            put("item_id", itemId)
            put("text", text)
            if (sourceName != null) put("source_name", sourceName)
            put("created_at", createdAt)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun importedItems(): List<ImportedItem> {
        val out = mutableListOf<ImportedItem>()
        readableDatabase.rawQuery(
            "SELECT item_id, text, source_name, created_at FROM imported_item ORDER BY created_at DESC LIMIT 100",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out.add(ImportedItem(
                    c.getString(0), c.getString(1),
                    if (c.isNull(2)) null else c.getString(2), c.getLong(3)
                ))
            }
        }
        return out
    }

    fun deleteImportedItem(itemId: String) {
        writableDatabase.delete("imported_item", "item_id=?", arrayOf(itemId))
    }

    fun allBands(): List<Int> {
        val out = mutableListOf<Int>()
        readableDatabase.rawQuery(
            "SELECT intelligibility FROM session_result WHERE intelligibility IS NOT NULL ORDER BY started_at DESC LIMIT 100",
            null
        ).use { c ->
            while (c.moveToNext()) out.add(c.getInt(0))
        }
        return out
    }

    fun insertEngagement(eventType: String, occurredAt: Long, evidenceRef: String? = null) {
        val cv = ContentValues().apply {
            put("event_id", "eve_" + java.util.UUID.randomUUID().toString().replace("-", ""))
            put("event_type", eventType)
            put("occurred_at", occurredAt)
            if (evidenceRef != null) put("evidence_ref", evidenceRef)
        }
        writableDatabase.insert("engagement_event", null, cv)
    }

    fun engagementCounts(): Map<String, Int> {
        val out = mutableMapOf<String, Int>()
        readableDatabase.rawQuery(
            "SELECT event_type, COUNT(*) FROM engagement_event GROUP BY event_type", null
        ).use { c ->
            while (c.moveToNext()) out[c.getString(0)] = c.getInt(1)
        }
        return out
    }

    fun insertFeedbackEvidence(
        evidenceId: String, sessionId: String, dimension: String,
        toneTier: String, intensity: String, ruleId: String, createdAt: Long
    ) {
        val cv = ContentValues().apply {
            put("evidence_id", evidenceId)
            put("session_id", sessionId)
            put("dimension", dimension)
            put("tone_tier", toneTier)
            put("intensity", intensity)
            put("rule_id", ruleId)
            put("created_at", createdAt)
        }
        writableDatabase.insertWithOnConflict("feedback_evidence", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun weeklyT3Count(now: Long = System.currentTimeMillis()): Int {
        val weekAgo = now - 7L * 24 * 60 * 60 * 1000
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM feedback_evidence WHERE tone_tier='T3' AND created_at >= ?",
            arrayOf(weekAgo.toString())
        ).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun feedbackEvidenceCount(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM feedback_evidence", null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun recentFeedbackEvidence(limit: Int = 6): List<String> {
        val out = mutableListOf<String>()
        readableDatabase.rawQuery(
            "SELECT evidence_id, dimension, tone_tier, rule_id FROM feedback_evidence ORDER BY created_at DESC LIMIT ?",
            arrayOf(limit.toString())
        ).use { c ->
            while (c.moveToNext()) out.add("${c.getString(0)} · ${c.getString(1)} · ${c.getString(2)} · ${c.getString(3)}")
        }
        return out
    }

    data class ImprovementEvidence(
        val taskId: String, val firstBand: Int, val latestBand: Int, val sessions: Int
    )

    fun recentImprovements(limit: Int = 6): List<ImprovementEvidence> {
        val out = mutableListOf<ImprovementEvidence>()
        readableDatabase.rawQuery(
            "SELECT task_id, intelligibility, started_at FROM session_result WHERE intelligibility IS NOT NULL ORDER BY started_at ASC",
            null
        ).use { c ->
            val grouped = LinkedHashMap<String, MutableList<Pair<Long, Int>>>()
            while (c.moveToNext()) {
                grouped.getOrPut(c.getString(0)) { mutableListOf() }.add(c.getLong(2) to c.getInt(1))
            }
            grouped.map { (task, list) ->
                val sorted = list.sortedBy { it.first }
                ImprovementEvidence(task, sorted.first().second, sorted.last().second, sorted.size)
            }.filter { it.latestBand - it.firstBand >= 1 }
                .sortedByDescending { it.latestBand - it.firstBand }
                .take(limit).forEach { out.add(it) }
        }
        return out
    }

    /** DB-U payload: strictly 8 whitelisted keys matching app/core/schema/db_u_sync.json. */
    fun buildWhitelistSnapshot(
        accountIdHash: String,
        levelBand: String?,
        levelUncertainty: Double,
        dimensionVector: List<Double>,
        reviewedCount: Int,
        stableCount: Int,
        activeSessionsBucket: Int,
        voluntaryExtraBucket: Int,
        returnAfterFrustration: Int,
        bucket: String
    ): Map<String, Any?> {
        val seq = (lastSnapshotSeq() ?: 0) + 1
        val payload = mapOf<String, Any?>(
            "snapshot_seq" to seq,
            "account_id_hash" to accountIdHash,
            "level_band" to levelBand,
            "level_uncertainty" to levelUncertainty,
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
            "created_at_bucket" to bucket
        )
        require(payload.size == SNAPSHOT_FIELDS)
        return payload
    }

    fun setAccountLink(accountIdHash: String, pairingToken: String) {
        writableDatabase.execSQL(
            "UPDATE identity SET account_id_hash=?, pairing_token=?",
            arrayOf<Any>(accountIdHash, pairingToken)
        )
    }

    fun accountLink(): Pair<String, String>? {
        readableDatabase.rawQuery("SELECT account_id_hash, pairing_token FROM identity LIMIT 1", null).use { c ->
            if (c.moveToFirst() && !c.isNull(0) && !c.isNull(1)) return c.getString(0) to c.getString(1)
        }
        return null
    }

    fun clearAccountLink() {
        writableDatabase.execSQL("UPDATE identity SET account_id_hash=NULL, pairing_token=NULL")
    }

    fun enqueueSnapshot(payloadJson: String, bucket: String) {
        val cv = ContentValues().apply {
            put("payload_json", payloadJson)
            put("created_at_bucket", bucket)
            put("acked", 0)
        }
        writableDatabase.insertWithOnConflict("sync_queue", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun pendingSnapshots(): List<Pair<Int, String>> {
        val out = mutableListOf<Pair<Int, String>>()
        readableDatabase.rawQuery("SELECT snapshot_seq, payload_json FROM sync_queue WHERE acked=0 ORDER BY snapshot_seq ASC", null)
            .use { c ->
                while (c.moveToNext()) out.add(c.getInt(0) to c.getString(1))
            }
        return out
    }

    fun markSnapshotAcked(seq: Int) {
        writableDatabase.execSQL("UPDATE sync_queue SET acked=1 WHERE snapshot_seq=?", arrayOf<Any>(seq))
    }

    private fun lastSnapshotSeq(): Int? {
        readableDatabase.rawQuery("SELECT MAX(snapshot_seq) FROM sync_queue", null).use { c ->
            if (c.moveToFirst() && !c.isNull(0)) return c.getInt(0)
        }
        return null
    }

    fun clearSyncQueue() {
        writableDatabase.execSQL("DELETE FROM sync_queue")
    }

    fun queuedSnapshotCount(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM sync_queue WHERE acked=0", null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    /** One-tap deletion of all DB-L learning data; returns to first-launch state. */
    fun clearAll() {
        val db = writableDatabase
        db.execSQL("DELETE FROM feedback_evidence")
        db.execSQL("DELETE FROM engagement_event")
        db.execSQL("DELETE FROM session_result")
        db.execSQL("DELETE FROM dsr_state")
        db.execSQL("DELETE FROM sync_queue")
        db.execSQL("DELETE FROM identity")
        db.execSQL("DELETE FROM imported_item")
        db.execSQL("DELETE FROM course_progress")
    }
    // ------------------------------------------------------------------ engagement over time

    private fun countEvents(type: String, since: Long): Int {
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM engagement_event WHERE event_type=? AND occurred_at>=?", arrayOf(type, since.toString())
        ).use { c -> return if (c.moveToFirst()) c.getInt(0) else 0 }
    }

    /** Engagement counts restricted to a time window; used for week-by-week trends. */
    fun engagementCounts(since: Long, until: Long = Long.MAX_VALUE): Map<String, Int> {
        val out = mutableMapOf<String, Int>()
        readableDatabase.rawQuery(
            "SELECT event_type, COUNT(*) FROM engagement_event WHERE occurred_at>=? AND occurred_at<? GROUP BY event_type",
            arrayOf(since.toString(), until.toString())
        ).use { c -> while (c.moveToNext()) out[c.getString(0)] = c.getInt(1) }
        return out
    }

    /** Completion times of finished rounds since [since]; abandoned rounds (no completion) are not included. */
    fun sessionsSince(since: Long): List<Pair<Long, String>> {
        val out = mutableListOf<Pair<Long, String>>()
        readableDatabase.rawQuery(
            "SELECT completed_at, session_id FROM session_result WHERE completed_at>=?", arrayOf(since.toString())
        ).use { c -> while (c.moveToNext()) out.add(c.getLong(0) to c.getString(1)) }
        return out
    }

    /** Number of rounds since [since] that carry a machine-scored band. */
    fun scoredSince(since: Long): Int {
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM session_result WHERE intelligibility IS NOT NULL AND started_at>=?", arrayOf(since.toString())
        ).use { c -> return if (c.moveToFirst()) c.getInt(0) else 0 }
    }

    /** Start time of the latest scored session of [taskId] before [before], or null. */
    fun previousScoredAt(taskId: String, before: Long): Long? {
        readableDatabase.rawQuery(
            "SELECT started_at FROM session_result WHERE task_id=? AND intelligibility IS NOT NULL AND started_at<? ORDER BY started_at DESC LIMIT 1",
            arrayOf(taskId, before.toString())
        ).use { c -> return if (c.moveToFirst()) c.getLong(0) else null }
    }

    fun sessionCountBetween(from: Long, to: Long): Int {
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM session_result WHERE started_at>=? AND started_at<?", arrayOf(from.toString(), to.toString())
        ).use { c -> return if (c.moveToFirst()) c.getInt(0) else 0 }
    }

    fun feedbackEvidenceCount(since: Long): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM feedback_evidence WHERE created_at>=?", arrayOf(since.toString()))
            .use { c -> return if (c.moveToFirst()) c.getInt(0) else 0 }
    }

    fun dayCountSince(since: Long): Int {
        readableDatabase.rawQuery(
            "SELECT COUNT(DISTINCT occurred_at / 86400000) FROM engagement_event WHERE event_type='active_review' AND occurred_at>=?",
            arrayOf(since.toString())
        ).use { c -> return if (c.moveToFirst()) c.getInt(0) else 0 }
    }

    /**
     * Delayed retention, self-referenced: among scored reviews that came at least [days] days
     * after the previous scored review of the same item, how many still scored band >= 3.
     * Returns null when there is no such review yet (nothing to conclude).
     */
    fun delayedRetention(days: Int, now: Long = System.currentTimeMillis()): Pair<Int, Int>? {
        val gap = days * 24L * 60 * 60 * 1000 - 12L * 60 * 60 * 1000
        val byTask = LinkedHashMap<String, MutableList<Pair<Long, Int>>>()
        readableDatabase.rawQuery(
            "SELECT task_id, started_at, intelligibility FROM session_result WHERE intelligibility IS NOT NULL AND started_at<? ORDER BY started_at ASC",
            arrayOf(now.toString())
        ).use { c ->
            while (c.moveToNext()) byTask.getOrPut(c.getString(0)) { mutableListOf() }.add(c.getLong(1) to c.getInt(2))
        }
        var total = 0
        var kept = 0
        for (list in byTask.values) for (i in 1 until list.size) {
            if (list[i].first - list[i - 1].first >= gap) {
                total++
                if (list[i].second >= 3) kept++
            }
        }
        return if (total == 0) null else kept to total
    }

    // ------------------------------------------------------------------ experiments (local only)

    fun insertExperimentEvent(experimentId: String, variant: String, eventType: String, occurredAt: Long, value: Double? = null) {
        val cv = ContentValues().apply {
            put("event_id", "exp_" + java.util.UUID.randomUUID().toString().replace("-", ""))
            put("experiment_id", experimentId)
            put("variant", variant)
            put("event_type", eventType)
            put("occurred_at", occurredAt)
            if (value != null) put("value", value)
        }
        writableDatabase.insert("experiment_event", null, cv)
    }

    data class ExperimentCount(val experimentId: String, val variant: String, val eventType: String,
                               val count: Int, val valueSum: Double, val valueCount: Int)

    fun experimentCounts(since: Long): List<ExperimentCount> {
        val out = mutableListOf<ExperimentCount>()
        readableDatabase.rawQuery(
            "SELECT experiment_id, variant, event_type, COUNT(*), COALESCE(SUM(value),0), SUM(CASE WHEN value IS NOT NULL THEN 1 ELSE 0 END) " +
                "FROM experiment_event WHERE occurred_at>=? GROUP BY experiment_id, variant, event_type ORDER BY experiment_id, variant, event_type",
            arrayOf(since.toString())
        ).use { c ->
            while (c.moveToNext()) out.add(
                ExperimentCount(c.getString(0), c.getString(1), c.getString(2), c.getInt(3), c.getDouble(4), c.getInt(5))
            )
        }
        return out
    }

    fun purgeExperimentEvents(before: Long): Int = writableDatabase.delete("experiment_event", "occurred_at<?", arrayOf(before.toString()))

    // ------------------------------------------------------------------ local crash records

    data class CrashRecord(val occurredAt: Long, val appVersion: String, val osSdk: Int,
                           val exceptionType: String, val stackHash: String)

    fun insertCrashRecord(occurredAt: Long, appVersion: String, osSdk: Int, exceptionType: String, stackHash: String) {
        val cv = ContentValues().apply {
            put("record_id", "cr_" + java.util.UUID.randomUUID().toString().replace("-", ""))
            put("occurred_at", occurredAt)
            put("app_version", appVersion)
            put("os_sdk", osSdk)
            put("exception_type", exceptionType)
            put("stack_hash", stackHash)
        }
        writableDatabase.insert("local_crash_record", null, cv)
    }

    fun crashRecords(limit: Int = 20): List<CrashRecord> {
        val out = mutableListOf<CrashRecord>()
        readableDatabase.rawQuery(
            "SELECT occurred_at, app_version, os_sdk, exception_type, stack_hash FROM local_crash_record ORDER BY occurred_at DESC LIMIT ?",
            arrayOf(limit.toString())
        ).use { c -> while (c.moveToNext()) out.add(CrashRecord(c.getLong(0), c.getString(1), c.getInt(2), c.getString(3), c.getString(4))) }
        return out
    }

    fun purgeCrashRecords(before: Long): Int = writableDatabase.delete("local_crash_record", "occurred_at<?", arrayOf(before.toString()))

    // ------------------------------------------------------------------ course progress (local only)

    fun completeCourseStage(courseId: String, stageKey: String) {
        writableDatabase.insertWithOnConflict("course_progress", null, ContentValues().apply {
            put("course_id", courseId)
            put("stage_key", stageKey)
            put("completed_at", System.currentTimeMillis())
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun completedCourseStages(courseId: String): Set<String> {
        val out = mutableSetOf<String>()
        readableDatabase.rawQuery(
            "SELECT stage_key FROM course_progress WHERE course_id=?", arrayOf(courseId)
        ).use { c -> while (c.moveToNext()) out.add(c.getString(0)) }
        return out
    }
}

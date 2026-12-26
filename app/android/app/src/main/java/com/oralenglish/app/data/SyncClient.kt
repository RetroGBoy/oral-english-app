package com.oralenglish.app.data

import org.json.JSONObject
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

/**
 * W5 minimal sync client. Transport is completely inactive unless the user explicitly
 * enables sync, pairs an account hash and configures a self-hosted endpoint.
 * Only the 8 whitelisted DB-U fields can ever be serialized into a request body.
 * HTTP 409 CONFLICT never overwrites DB-L and is surfaced to the user.
 */
class SyncClient(private val whitelist: SyncWhitelist) {
    enum class FlushStatus { DISABLED, NO_LINK, ACKED, CONFLICT, NETWORK_ERROR, REJECTED }

    data class FlushResult(val status: FlushStatus, val synced: Int = 0, val detail: String = "")

    fun pair(baseUrl: String, accountIdHash: String): Pair<String, String> {
        require(accountIdHash.matches(Regex("[a-f0-9]{64}")))
        val resp = request("POST", baseUrl.trimEnd('/') + "/v1/pair",
            JSONObject().put("account_id_hash", accountIdHash).toString(), null)
        require(resp.first in 200..299) { "pairing failed: ${resp.first}" }
        val token = JSONObject(resp.second).getString("pairing_token")
        return accountIdHash to token
    }

    fun flush(baseUrl: String, db: LocalDb, token: String): FlushResult {
        val pending = db.pendingSnapshots()
        if (pending.isEmpty()) return FlushResult(FlushStatus.ACKED, 0)
        var synced = 0
        for ((seq, json) in pending) {
            val payload = JSONObject(json)
            val map = (0 until payload.length()).mapNotNull { payload.keys().next() }.associateWith { key -> payload.get(key) }
            whitelist.validate(map) // fail closed: never send non-whitelisted keys
            val resp = try {
                request("POST", baseUrl.trimEnd('/') + "/v1/snapshot", json, token)
            } catch (e: Exception) {
                return FlushResult(FlushStatus.NETWORK_ERROR, synced, e.message ?: "network")
            }
            when (resp.first) {
                200 -> { db.markSnapshotAcked(seq); synced++ }
                409 -> return FlushResult(FlushStatus.CONFLICT, synced, "快照序号冲突，未覆盖本机数据")
                401, 403, 422 -> return FlushResult(FlushStatus.REJECTED, synced, "服务端拒绝：${resp.first}")
                else -> return FlushResult(FlushStatus.NETWORK_ERROR, synced, "HTTP ${resp.first}")
            }
        }
        return FlushResult(FlushStatus.ACKED, synced)
    }

    fun revoke(baseUrl: String, db: LocalDb, token: String): Boolean {
        return try {
            val resp = request("POST", baseUrl.trimEnd('/') + "/v1/revoke", "{}", token)
            db.clearSyncQueue()
            db.clearAccountLink()
            resp.first in 200..299
        } catch (_: Exception) {
            // Local deletion must still succeed even if the server is unreachable.
            db.clearSyncQueue()
            db.clearAccountLink()
            false
        }
    }

    private fun request(method: String, url: String, body: String, token: String?): Pair<Int, String> {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.connectTimeout = 4000
        conn.readTimeout = 6000
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        if (token != null) conn.setRequestProperty("Authorization", "Bearer $token")
        conn.doOutput = true
        conn.outputStream.use { out: OutputStream ->
            out.write(body.toByteArray(StandardCharsets.UTF_8))
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() } ?: ""
        conn.disconnect()
        return code to text
    }
}

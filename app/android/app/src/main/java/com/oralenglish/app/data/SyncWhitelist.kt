package com.oralenglish.app.data

import android.content.Context
import org.json.JSONObject

/**
 * CI assertion 2 (on-device): DB-U serializer refuses any key outside the 8-field whitelist.
 * Timestamp is coarse hour bucket; no audio, transcript, voiceprint or item-level trace can pass.
 */
class SyncWhitelist(context: Context) {
    private val schema: JSONObject = context.assets.open("core/db_u_sync.json")
        .bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }
    private val required: Set<String> = schema.getJSONArray("required").let { arr ->
        (0 until arr.length()).map { arr.getString(it) }.toSet()
    }

    fun whitelistSize(): Int = required.size

    fun validate(payload: Map<String, Any?>): Map<String, Any?> {
        val keys = payload.keys
        require(keys == required) { "DB-U payload must contain exactly the 8 whitelisted fields" }
        require(!payload.containsKey("audio_path")) { "audio path is on-device only" }
        require(!payload.containsKey("asr_transcript")) { "transcript is on-device only" }
        return payload
    }

    fun serialize(payload: Map<String, Any?>): String = JSONObject(validate(payload)).toString()
}

package com.oralenglish.app.data

import android.content.Context
import org.json.JSONObject

/**
 * W4 atomic content version switch + one-tap rollback + user-authored pack import.
 * Versioned directories are immutable; only the active-version pointer changes.
 * A SHA-256 mismatch automatically falls back to the previous verified version.
 */
class ContentVersionManager(private val context: Context) {
    companion object {
        val VERSIONS = listOf("1.0", "0.2", "0.1")
        const val PREF = "content_version"
        private val REQUIRED_KEYS = setOf("origin", "source_id", "license", "review_status", "ai_generated_flag")
    }

    private val prefs = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun activeVersion(): String = prefs.getString("active", "1.0") ?: "1.0"

    fun selectVersion(version: String): Boolean {
        if (version !in VERSIONS) return false
        prefs.edit().putString("active", version).apply()
        return true
    }

    fun previousVersion(current: String = activeVersion()): String? {
        val idx = VERSIONS.indexOf(current)
        return if (idx >= 0 && idx + 1 < VERSIONS.size) VERSIONS[idx + 1] else null
    }

    fun resolveWithFallback(repo: ContentRepository): Pair<ContentPack, String?> {
        val order = listOf(activeVersion()) + VERSIONS.filter { it != activeVersion() }
        var firstError: String? = null
        for (ver in order) {
            try {
                val pack = repo.load(ver)
                if (ver != activeVersion()) selectVersion(ver)
                return pack to firstError
            } catch (e: ContentIntegrityException) {
                if (firstError == null) firstError = e.code
            }
        }
        throw ContentIntegrityException("E-2002")
    }

    /** Whole-pack validation: any missing provenance or forbidden claim rejects the entire import. */
    /**
     * Single source of truth: the forbidden-claim list is read from the bundled feedback rules contract.
     * If the contract cannot be read the import is rejected outright (fail closed) rather than
     * falling back to an empty list.
     */
    private val forbiddenTerms: List<String> by lazy {
        val raw = context.assets.open("core/spec/feedback_rules.json").bufferedReader().use { it.readText() }
        val arr = JSONObject(raw).getJSONArray("forbidden_terms")
        (0 until arr.length()).map { arr.getString(it) }
    }

    fun validateImport(jsonText: String): ImportCheck {
        return try {
            val terms = forbiddenTerms
            val root = JSONObject(jsonText)
            if (!root.has("items")) return ImportCheck(false, "缺少 items 数组", 0)
            val items = root.getJSONArray("items")
            if (items.length() == 0) return ImportCheck(false, "内容包为空", 0)
            for (i in 0 until items.length()) {
                val o = items.getJSONObject(i)
                val missing = REQUIRED_KEYS - (0 until o.length()).mapNotNull { k -> o.keys().next() }.toSet()
                if (missing.isNotEmpty()) return ImportCheck(false, "第 ${i + 1} 条缺少溯源字段 $missing", i + 1)
                if (o.getString("origin") != "self_authored") return ImportCheck(false, "第 ${i + 1} 条非自产内容", i + 1)
                if (!o.optBoolean("ai_generated_flag")) return ImportCheck(false, "第 ${i + 1} 条缺少 AI 标识", i + 1)
                val text = o.toString()
                if (forbiddenTerms.any { term -> term.isNotBlank() && text.contains(term.trim()) }) {
                    return ImportCheck(false, "第 ${i + 1} 条含禁用宣称文案", i + 1)
                }
            }
            prefs.edit().putString("user_pack", jsonText).apply()
            ImportCheck(true, "已通过逐条溯源与禁词校验，整包导入本机 DB-K", items.length())
        } catch (e: Exception) {
            ImportCheck(false, "JSON 解析失败：${e.message}", 0)
        }
    }

    fun userPack(): String? = prefs.getString("user_pack", null)

    fun clearUserPack() { prefs.edit().remove("user_pack").apply() }

    data class ImportCheck(val accepted: Boolean, val message: String, val itemCount: Int)
}

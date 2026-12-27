package com.oralenglish.app.data

import org.json.JSONObject
import java.net.URI

/**
 * OTA update descriptor published as a small static JSON file.
 *
 * The version identity follows the build's date-fused format "<base>-yyyyMMdd.<seq>", so both
 * the human-readable name and the numeric code encode the release date and same-day iteration.
 */
data class UpdateManifest(
    val versionName: String,
    val versionCode: Long,
    val releaseDate: String,
    val apkUrl: String,
    val sha256: String,
    val sizeBytes: Long,
    val notes: String = "",
    val minVersionCode: Long = 0
) {
    companion object {
        val VERSION_NAME_RE = Regex("^\\d+\\.\\d+\\.\\d+-\\d{8}\\.\\d{1,2}$")
        val DATE_RE = Regex("^\\d{4}-\\d{2}-\\d{2}$")
        val SHA256_RE = Regex("^[a-fA-F0-9]{64}$")
        const val MAX_MANIFEST_BYTES = 64 * 1024
        const val MAX_APK_BYTES = 500L * 1024 * 1024

        fun parse(json: String): UpdateManifest {
            require(json.length <= MAX_MANIFEST_BYTES) { "manifest too large" }
            val obj = JSONObject(json)
            val name = obj.optString("version_name", "").trim()
            val code = obj.optLong("version_code", -1L)
            val date = obj.optString("release_date", "").trim()
            val apkUrl = obj.optString("apk_url", "").trim()
            val sha = obj.optString("sha256", "").trim().lowercase()
            val size = obj.optLong("size_bytes", -1L)
            val notes = obj.optString("notes", "").trim().take(400)
            val minCode = obj.optLong("min_version_code", 0L)

            require(VERSION_NAME_RE.matches(name)) { "invalid version_name" }
            val embeddedDate = versionDate(name)
            require(embeddedDate != null && DATE_RE.matches(date) && date == embeddedDate) {
                "release_date must match version_name date"
            }
            require(code > 0 && code == date.replace("-", "").toLong() * 100 + name.substringAfterLast('.').toLong()) {
                "version_code must fuse release date and iteration"
            }
            require(isAllowedUrl(apkUrl)) { "apk_url must be https (or local loopback)" }
            require(SHA256_RE.matches(sha)) { "invalid sha256" }
            require(size > 0 && size <= MAX_APK_BYTES) { "invalid size_bytes" }
            require(minCode >= 0) { "invalid min_version_code" }
            return UpdateManifest(name, code, date, apkUrl, sha, size, notes, minCode)
        }

        /** Converts "1.0.0-20261227.1" to "2026-12-27"; null when the name is not date-fused. */
        fun versionDate(versionName: String): String? {
            val compact = versionName.substringAfter('-', "").substringBefore('.')
            if (compact.length != 8 || !compact.all { it.isDigit() }) return null
            return "${compact.substring(0, 4)}-${compact.substring(4, 6)}-${compact.substring(6, 8)}"
        }

        /**
         * Accepts HTTPS everywhere and plain HTTP only for loopback hosts used in local release
         * verification. A self-hosted production update feed must be HTTPS.
         */
        fun isAllowedUrl(raw: String): Boolean {
            val uri = runCatching { URI(raw.trim()) }.getOrNull() ?: return false
            val scheme = uri.scheme?.lowercase() ?: return false
            val host = uri.host ?: return false
            return scheme == "https" || (scheme == "http" && isLoopback(host))
        }

        fun resolveFeedUrl(source: String): String {
            val trimmed = source.trim()
            require(trimmed.isNotEmpty()) { "empty update url" }
            val uri = runCatching { URI(trimmed) }.getOrNull()
            require(uri != null && isAllowedUrl(trimmed)) { "update url must be https (or local loopback)" }
            if (uri.path.endsWith(".json", ignoreCase = true)) return trimmed
            val base = trimmed.trimEnd('/')
            val query = uri.query?.let { "?$it" }.orEmpty()
            return "$base/update.json$query"
        }

        private fun isLoopback(host: String): Boolean =
            host.equals("localhost", true) || host == "127.0.0.1" || host == "::1" || host == "[::1]"

        /** Strict upgrade check; prevents downgrades and replay of older release manifests. */
        fun isUpgrade(candidate: UpdateManifest, currentCode: Long, currentMinSupportedCode: Long = 0): Boolean =
            candidate.versionCode > currentCode && candidate.minVersionCode <= currentCode &&
                currentMinSupportedCode <= candidate.versionCode
    }
}

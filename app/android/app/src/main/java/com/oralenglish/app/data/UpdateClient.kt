package com.oralenglish.app.data

import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/** Fetches the static update manifest and streams the matching APK with integrity checks. */
class UpdateClient {
    fun fetchManifest(feedUrl: String): UpdateManifest {
        val url = UpdateManifest.resolveFeedUrl(feedUrl)
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 8_000
        conn.readTimeout = 10_000
        conn.instanceFollowRedirects = true
        try {
            check(conn.responseCode == 200) { "HTTP ${conn.responseCode}" }
            check(UpdateManifest.isAllowedUrl(conn.url.toString())) { "redirect to disallowed scheme" }
            val bytes = conn.inputStream.use { readAtMost(it, UpdateManifest.MAX_MANIFEST_BYTES + 1) }
            return UpdateManifest.parse(bytes.toString(Charsets.UTF_8))
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Downloads to a part file, validates length and SHA-256, then atomically renames to [target].
     * A failed or cancelled download leaves no half-written APK behind.
     */
    fun downloadApk(
        manifest: UpdateManifest,
        target: File,
        canceled: AtomicBoolean,
        onProgress: (Int) -> Unit = {}
    ): File {
        require(UpdateManifest.isAllowedUrl(manifest.apkUrl)) { "apk_url must be https (or local loopback)" }
        val part = File(target.parentFile, target.name + ".part")
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        var lastPercent = -1
        try {
            val conn = URL(manifest.apkUrl).openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 10_000
            conn.readTimeout = 30_000
            conn.instanceFollowRedirects = true
            try {
                check(conn.responseCode == 200) { "HTTP ${conn.responseCode}" }
                check(UpdateManifest.isAllowedUrl(conn.url.toString())) { "redirect to disallowed scheme" }
                val declared = conn.contentLengthLong
                if (declared > 0) check(declared <= UpdateManifest.MAX_APK_BYTES) { "apk too large" }
                part.outputStream().use { out ->
                    conn.inputStream.use { input ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            if (canceled.get()) throw InterruptedException("download cancelled")
                            val read = input.read(buffer)
                            if (read < 0) break
                            total += read
                            check(total <= UpdateManifest.MAX_APK_BYTES) { "apk too large" }
                            digest.update(buffer, 0, read)
                            out.write(buffer, 0, read)
                            if (declared > 0) {
                                val percent = (total * 100 / declared).toInt().coerceIn(0, 100)
                                if (percent != lastPercent) { lastPercent = percent; onProgress(percent) }
                            }
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }
            if (canceled.get()) throw InterruptedException("download cancelled")
            val hex = digest.digest().joinToString("") { "%02x".format(it) }
            check(total == manifest.sizeBytes) { "size mismatch" }
            check(hex.equals(manifest.sha256, ignoreCase = true)) { "checksum mismatch" }
            if (target.isFile) check(target.delete()) { "cannot replace pending apk" }
            check(part.renameTo(target)) { "cannot finalize pending apk" }
            onProgress(100)
            return target
        } catch (e: Throwable) {
            part.delete()
            throw e
        }
    }

    private fun readAtMost(input: InputStream, limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var read: Int
        while (input.read(buffer).also { read = it } >= 0) {
            out.write(buffer, 0, read)
            check(out.size() <= limit) { "manifest too large" }
        }
        return out.toByteArray()
    }
}

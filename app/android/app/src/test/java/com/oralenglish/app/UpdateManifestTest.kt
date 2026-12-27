package com.oralenglish.app

import com.oralenglish.app.data.UpdateClient
import com.oralenglish.app.data.UpdateManifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

class UpdateManifestTest {
    private val sha = sha256("release-apk-bytes".toByteArray())
    private val json = """
        {
          "version_name": "1.0.0-20261227.1",
          "version_code": 2026122701,
          "release_date": "2026-12-27",
          "apk_url": "https://updates.example.com/OralEnglish_1.0.0-20261227.1.apk",
          "sha256": "$sha",
          "size_bytes": 17,
          "notes": "体验优化",
          "min_version_code": 2026122601
        }
    """.trimIndent()

    @Test
    fun parsesDateFusedManifest() {
        val m = UpdateManifest.parse(json)
        assertEquals("1.0.0-20261227.1", m.versionName)
        assertEquals(2026122701L, m.versionCode)
        assertEquals("2026-12-27", m.releaseDate)
        assertEquals(17L, m.sizeBytes)
        assertEquals("体验优化", m.notes)
        assertEquals("2026-12-27", UpdateManifest.versionDate(m.versionName))
    }

    @Test
    fun rejectsInconsistentVersionIdentity() {
        assertParseFails(json.replace("\"release_date\": \"2026-12-27\"", "\"release_date\": \"2026-12-26\""))
        assertParseFails(json.replace("2026122701", "2026122702"))
        assertParseFails(json.replace(sha, "z".repeat(64)))
        assertParseFails(json.replace("https://", "http://updates.example.com/"))
        assertParseFails(json.replace("\"size_bytes\": 17", "\"size_bytes\": 0"))
    }

    @Test
    fun resolvesFeedUrlAndUpgradeRules() {
        assertEquals(
            "https://updates.example.com/v1/update.json",
            UpdateManifest.resolveFeedUrl("https://updates.example.com/v1")
        )
        assertEquals(
            "https://updates.example.com/update.json",
            UpdateManifest.resolveFeedUrl("https://updates.example.com/update.json")
        )
        assertFalse(runCatching { UpdateManifest.resolveFeedUrl("http://updates.example.com") }.isSuccess)
        assertTrue(runCatching { UpdateManifest.resolveFeedUrl("http://127.0.0.1:8765") }.isSuccess)

        val m = UpdateManifest.parse(json)
        assertTrue(UpdateManifest.isUpgrade(m, 2026122601L))
        assertFalse(UpdateManifest.isUpgrade(m, 2026122701L)) // equal, no downgrade/replay
        assertFalse(UpdateManifest.isUpgrade(m, 2026122801L)) // older manifest
        assertFalse(UpdateManifest.isUpgrade(m, 2026010101L)) // client below min_version_code
    }

    @Test
    fun downloadsAndVerifiesOverRealHttpLoopback() {
        val apk = "release-apk-bytes".toByteArray()
        val feed = json.replace("https://updates.example.com/OralEnglish_1.0.0-20261227.1.apk", "APK_URL")
        val server = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
        val base = "http://127.0.0.1:${server.localPort}"
        val thread = Thread {
            repeat(4) {
                val socket = server.accept().use { s ->
                    val reader = s.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                    val requestLine = reader.readLine() ?: return@use
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    val body = if (requestLine.contains("update.json")) feed.replace("APK_URL", "$base/app.apk").toByteArray()
                    else apk
                    val head = "HTTP/1.1 200 OK\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n"
                        .toByteArray(Charsets.ISO_8859_1)
                    s.getOutputStream().use { out -> out.write(head); out.write(body); out.flush() }
                }
            }
        }
        thread.isDaemon = true
        thread.start()

        val client = UpdateClient()
        val manifest = client.fetchManifest("$base/v1")
        assertEquals("$base/app.apk", manifest.apkUrl)
        val dir = createTempDir("ota-test")
        val target = File(dir.path + "/pending.apk")
        val progress = mutableListOf<Int>()
        val result = client.downloadApk(manifest, target, AtomicBoolean(false)) { progress.add(it) }
        assertEquals(apk.toList(), result.readBytes().toList())
        assertEquals(100, progress.lastOrNull())

        val bad = manifest.copy(sha256 = "f".repeat(64))
        try {
            client.downloadApk(bad, target, AtomicBoolean(false))
            fail("checksum mismatch must be rejected")
        } catch (_: IllegalStateException) {
            assertFalse("part file must be removed", File(dir.path + "/pending.apk.part").exists())
        }
        server.close()
    }

    private fun assertParseFails(raw: String) {
        val result = runCatching { UpdateManifest.parse(raw) }
        assertTrue("expected parse failure but got ${result.getOrNull()}", result.isFailure)
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}

package com.oralenglish.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile

/**
 * Mirrors ContentRepository.load("2.0") against the packaged APK bytes so a broken hash,
 * an out-of-whitelist license, or a missing human recording cannot reach users.
 */
class ContentV2ApkContractTest {

    private fun apk(): File? = listOf(
        File("build/outputs/apk/debug/app-debug.apk"),
        File("app/build/outputs/apk/debug/app-debug.apk")
    ).firstOrNull { it.isFile }

    private fun sha(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun ZipFile.json(path: String): JSONObject =
        JSONObject(getInputStream(getEntry(path)).readBytes().toString(Charsets.UTF_8))

    @Test
    fun v2OpenCorpusPassesRepositoryProvenanceAndAudioHashes() {
        val file = apk()
        assumeTrue("APK not built yet; run assembleDebug first", file != null)
        ZipFile(file!!).use { zip ->
            val manifest = zip.json("assets/content/manifest/asset_manifest.v2.0.json")
            val origins = setOf("self_authored", "open_corpus", "public_domain")
            val licenses = setOf("MIT", "Apache-2.0", "BSD-3-Clause", "CC0-1.0", "CC-BY-2.0-FR", "CC-BY-4.0")
            val sources = manifest.getJSONArray("sources")
            var chunks = 0
            var withCues = 0
            for (i in 0 until sources.length()) {
                val s = sources.getJSONObject(i)
                val bytes = zip.getInputStream(zip.getEntry("assets/" + s.getString("path"))).readBytes()
                assertEquals("source hash ${s.getString("path")}", s.getString("sha256"), sha(bytes))
                val items = JSONObject(bytes.toString(Charsets.UTF_8)).getJSONArray("items")
                for (j in 0 until items.length()) {
                    val o = items.getJSONObject(j)
                    assertTrue("origin ${o.optString("origin")}", o.getString("origin") in origins)
                    assertTrue("license ${o.optString("license")}", o.getString("license") in licenses)
                    assertTrue(o.has("source_id") && o.has("attribution") && o.has("review_status"))
                    assertTrue(o.has("ai_generated_flag"))
                    if (s.getString("path").contains("/lexicon/")) {
                        chunks++
                        if (o.optJSONObject("word_cues") != null) withCues++
                    }
                }
            }
            assertTrue("chunks $chunks", chunks >= 1000)
            assertTrue("phonetic cues $withCues", withCues >= 500)

            val audioManifest = zip.json("assets/content/audio/2.0/audio_manifest.json")
            val assets = audioManifest.getJSONArray("assets")
            var human = 0
            val attributions = mutableListOf<Pair<String, String>>()
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                val wav = "assets/content/audio/2.0/" + a.getString("asset_id").removePrefix("aud_") + ".wav"
                val entry = zip.getEntry(wav)
                assertTrue("missing $wav", entry != null)
                assertEquals("wav hash $wav", a.getString("sha256"),
                    sha(zip.getInputStream(entry).readBytes()))
                assertTrue("audio license ${a.getString("license_id")}",
                    a.getString("license_id") in licenses)
                if (!a.getBoolean("ai_generated_flag")) {
                    human++
                    val attribution = a.getString("attribution")
                    assertTrue("human audio attribution ${a.getString("asset_id")}", attribution.isNotBlank())
                    attributions += a.getString("asset_id") to attribution
                }
            }
            assertTrue("human recordings $human", human >= 300)
            val noticeEntry = zip.getEntry("assets/content/NOTICE.txt")
            assertTrue("bundled NOTICE.txt missing", noticeEntry != null)
            val notice = zip.getInputStream(noticeEntry).readBytes().toString(Charsets.UTF_8)
            for ((assetId, attribution) in attributions) {
                assertTrue("NOTICE.txt missing attribution for $assetId",
                    notice.contains(assetId) && notice.contains(attribution))
            }
        }
    }
}

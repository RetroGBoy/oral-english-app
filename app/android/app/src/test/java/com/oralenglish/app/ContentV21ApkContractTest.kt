package com.oralenglish.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile

/** Mirrors ContentRepository.load("2.1") against the packaged APK bytes. */
class ContentV21ApkContractTest {

    private fun apk(): File? = listOf(
        File("build/outputs/apk/debug/app-debug.apk"),
        File("app/build/outputs/apk/debug/app-debug.apk")
    ).firstOrNull { it.isFile }

    private fun sha(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun ZipFile.json(path: String): JSONObject =
        JSONObject(getInputStream(getEntry(path)).readBytes().toString(Charsets.UTF_8))

    @Test
    fun v21PackAndFourStageLinksSurvivePackaging() {
        val file = apk()
        assumeTrue("APK not built yet; run assembleDebug first", file != null)
        ZipFile(file!!).use { zip ->
            val manifest = zip.json("assets/content/manifest/asset_manifest.v2.1.json")
            assertEquals("2.1.0", manifest.getString("version"))
            val origins = setOf("self_authored", "open_corpus", "public_domain")
            val licenses = setOf("MIT", "Apache-2.0", "BSD-3-Clause", "CC0-1.0", "CC-BY-2.0-FR", "CC-BY-4.0")
            val sources = manifest.getJSONArray("sources")
            assertEquals(7, sources.length())
            val chunks = mutableSetOf<String>()
            val dictations = mutableSetOf<String>()
            val stories = mutableSetOf<String>()
            for (i in 0 until sources.length()) {
                val s = sources.getJSONObject(i)
                val path = s.getString("path")
                val bytes = zip.getInputStream(zip.getEntry("assets/$path")).readBytes()
                assertEquals("hash $path", s.getString("sha256"), sha(bytes))
                val items = JSONObject(bytes.toString(Charsets.UTF_8)).getJSONArray("items")
                for (j in 0 until items.length()) {
                    val o = items.getJSONObject(j)
                    assertTrue("origin ${o.optString("origin")}", o.getString("origin") in origins)
                    assertTrue("license ${o.optString("license")}", o.getString("license") in licenses)
                    assertTrue(o.has("source_id") && o.has("attribution") && o.has("review_status"))
                    assertTrue(o.has("ai_generated_flag"))
                    when {
                        path.contains("/lexicon/") -> chunks.add(o.getString("id"))
                        path.contains("/dictation/") -> {
                            dictations.add(o.getString("id"))
                            val target = Regex("[A-Za-z']+").findAll(o.getString("en")).map { it.value.lowercase() }.toList()
                            val bank = o.getJSONArray("word_bank")
                            val bankSet = (0 until bank.length()).map { bank.getString(it).lowercase() }.toSet()
                            assertTrue("word bank missing target word in ${o.getString("id")}", target.all { it in bankSet })
                        }
                        path.contains("/stories/") -> {
                            stories.add(o.getString("id"))
                            val lines = o.getJSONArray("sentences")
                            assertTrue("story too short ${o.getString("id")}", lines.length() >= 3)
                            for (k in 0 until lines.length()) {
                                assertTrue("story line missing chunk ref", chunks.contains(lines.getJSONObject(k).getString("chunk_ref")))
                            }
                        }
                    }
                }
            }
            assertTrue("chunks ${chunks.size}", chunks.size >= 1000)
            assertTrue("dictations ${dictations.size}", dictations.size >= 60)
            assertTrue("stories ${stories.size}", stories.size >= 10)

            val coursesPath = "assets/content/courses/course_seed_v2.1.json"
            val courses = zip.json(coursesPath).getJSONArray("items")
            assertTrue("courses ${courses.length()}", courses.length() >= 10)
            for (i in 0 until courses.length()) {
                val c = courses.getJSONObject(i)
                assertTrue("story ref ${c.getString("id")}", stories.contains(c.getString("story_id")))
                val stages = c.getJSONArray("stages")
                assertEquals(4, stages.length())
                assertEquals("lead_in", stages.getJSONObject(0).getString("key"))
                assertEquals("model", stages.getJSONObject(1).getString("key"))
                assertEquals("practice", stages.getJSONObject(2).getString("key"))
                assertEquals("check", stages.getJSONObject(3).getString("key"))
                for (k in 0 until stages.length()) {
                    val st = stages.getJSONObject(k)
                    val cids = st.optJSONArray("chunk_ids")
                    if (cids != null) for (m in 0 until cids.length()) {
                        assertTrue("missing chunk ${cids.getString(m)}", chunks.contains(cids.getString(m)))
                    }
                    val dids = st.optJSONArray("dictation_ids")
                    if (dids != null) for (m in 0 until dids.length()) {
                        assertTrue("missing dictation ${dids.getString(m)}", dictations.contains(dids.getString(m)))
                    }
                }
            }

            val audioManifest = zip.json("assets/content/audio/2.1/audio_manifest.json")
            val assets = audioManifest.getJSONArray("assets")
            assertEquals(348, assets.length())
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                val wav = "assets/content/audio/2.1/" + a.getString("asset_id").removePrefix("aud_") + ".wav"
                val entry = zip.getEntry(wav)
                assertTrue("missing $wav", entry != null)
                assertEquals("wav hash $wav", a.getString("sha256"), sha(zip.getInputStream(entry).readBytes()))
            }
            assertTrue("bundled NOTICE.txt missing", zip.getEntry("assets/content/NOTICE.txt") != null)
        }
    }
}

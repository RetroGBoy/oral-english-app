package com.oralenglish.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

/**
 * Guards the class of defect that compiles and passes unit tests but breaks at runtime:
 * the content loader resolves audio as `content/audio/<version>/<asset>.wav`, so every audio
 * manifest shipped in the APK must have its files at exactly that location.
 */
class ApkAudioPathContractTest {

    private fun apk(): File? {
        val candidates = listOf(
            File("build/outputs/apk/debug/app-debug.apk"),
            File("app/build/outputs/apk/debug/app-debug.apk")
        )
        return candidates.firstOrNull { it.isFile }
    }

    @Test
    fun everyBundledAudioManifestResolvesInsideTheApk() {
        val apk = apk()
        assumeTrue("APK not built yet; run assembleDebug first", apk != null)
        ZipFile(apk!!).use { zip ->
            val names = zip.entries().asSequence().map { it.name }.toSet()
            val versions = names.filter { it.matches(Regex("assets/content/audio/[0-9.]+/audio_manifest\\.json")) }
                .map { it.removePrefix("assets/content/audio/").substringBefore("/") }.sorted()
            assertEquals(listOf("0.1", "0.2", "1.0", "2.0", "2.1"), versions)

            var checked = 0
            for (ver in versions) {
                val dir = "assets/content/audio/$ver"
                // org.json is an unimplemented stub in Android JVM unit tests, so read asset ids textually.
                val manifest = zip.getInputStream(zip.getEntry("$dir/audio_manifest.json")).readBytes().toString(Charsets.UTF_8)
                val assetIds = Regex("\"asset_id\"\\s*:\\s*\"([^\"]+)\"").findAll(manifest).map { it.groupValues[1] }.toList()
                assertTrue("audio manifest $ver is empty", assetIds.isNotEmpty())
                for (assetId in assetIds) {
                    val path = "$dir/${assetId.removePrefix("aud_")}.wav"
                    assertTrue("missing $path", path in names)
                    // Legacy synthetic packs carry a per-clip sidecar; v2.0 records per-clip
                    // provenance and attribution directly in audio_manifest.json.
                    if (ver !in setOf("2.0", "2.1")) {
                        assertTrue("missing dual-label sidecar for $assetId",
                            "$dir/${assetId.removePrefix("aud_")}.json" in names)
                    }
                    checked++
                }
            }
            assertTrue("expected 8 + 24 + 168 + 348 + 348 bundled audio files, got $checked", checked >= 896)
        }
    }

    @Test
    fun contentVersionsAreNotNestedInsideEachOther() {
        val apk = apk()
        assumeTrue("APK not built yet; run assembleDebug first", apk != null)
        ZipFile(apk!!).use { zip ->
            val names = zip.entries().asSequence().map { it.name }.toList()
            val audio = names.filter { it.startsWith("assets/content/audio/") }
            assertTrue("no audio bundled", audio.isNotEmpty())
            assertTrue(
                "version folders must not contain other version folders",
                audio.none { Regex("/audio/[0-9.]+/v[0-9.]+/").containsMatchIn(it) }
            )
            assertTrue(
                "contracts must live under assets/core, never under content",
                names.none { it.startsWith("assets/content/core/") || it.startsWith("assets/core/core/") }
            )
        }
    }
}

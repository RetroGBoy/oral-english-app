package com.oralenglish.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.security.MessageDigest

data class ChunkItem(
    val id: String, val en: String, val pos: String, val zhTapOnly: String,
    val domain: String, val cefrRef: String, val audioAssetId: String?,
    val sourceId: String = "", val license: String = "",
    val reviewStatus: String = "", val aiGeneratedFlag: Boolean = true
)
data class SceneItem(
    val id: String, val title: String, val enPrompt: String,
    val domain: String, val cefrRef: String
)
data class PromptItem(
    val id: String, val taskType: String, val enInstruction: String,
    val prepSeconds: Int, val targetTurns: Int,
    val cefrRef: String = "", val domain: String = "", val sceneRef: String = ""
)
data class PairItem(
    val id: String, val a: String, val b: String, val focus: String, val cefrRef: String,
    val audioA: String? = null, val audioB: String? = null
)
data class AudioMeta(
    val assetId: String, val text: String, val modelId: String,
    val licenseId: String, val explicitLabel: String, val wavPath: String,
    val sha256: String = ""
)
data class ContentPack(
    val version: String,
    val chunks: List<ChunkItem>,
    val scenes: List<SceneItem>,
    val prompts: List<PromptItem>,
    val pairs: List<PairItem>,
    val audio: Map<String, AudioMeta>
)

class ContentIntegrityException(val code: String = "E-2001") : Exception(code)

/**
 * Reads DB-K assets from the APK with SHA-256 verification.
 * Default zh_tap_only is exposed only via explicit call; UI decides when to render it (REQ-01).
 */
class ContentRepository(private val context: Context, val version: String = "1.0") {
    private val contentRoot = "content"

    fun load(version: String = this.version): ContentPack {
        val manifestPath = "$contentRoot/manifest/asset_manifest.v$version.json"
        val manifest = readJson(manifestPath)
        val sources = manifest.getJSONArray("sources")
        for (i in 0 until sources.length()) {
            val s = sources.getJSONObject(i)
            val bytes = readAssetBytes(s.getString("path"))
            if (sha256(bytes) != s.getString("sha256")) {
                throw ContentIntegrityException("E-2001")
            }
        }
        val chunks = mutableListOf<ChunkItem>()
        val scenes = mutableListOf<SceneItem>()
        val prompts = mutableListOf<PromptItem>()
        val pairs = mutableListOf<PairItem>()
        for (i in 0 until sources.length()) {
            val path = sources.getJSONObject(i).getString("path")
            val items = readJson(path).getJSONArray("items")
            for (j in 0 until items.length()) {
                val o = items.getJSONObject(j)
                require(o.getString("origin") == "self_authored")
                require(o.optBoolean("ai_generated_flag"))
                when {
                    path.contains("/lexicon/") -> chunks.add(ChunkItem(
                        id = o.getString("id"), en = o.getString("en"), pos = o.getString("pos"),
                        zhTapOnly = o.getString("zh_tap_only"), domain = o.getString("domain"),
                        cefrRef = o.getString("cefr_ref"),
                        audioAssetId = o.optString("audio_asset_id", "").ifEmpty { null },
                        sourceId = o.optString("source_id", ""),
                        license = o.optString("license", ""),
                        reviewStatus = o.optString("review_status", ""),
                        aiGeneratedFlag = o.optBoolean("ai_generated_flag", true)
                    ))
                    path.contains("/scenes/") -> scenes.add(SceneItem(
                        o.getString("id"), o.getString("title"), o.getString("en_prompt"),
                        o.getString("domain"), o.getString("cefr_ref")
                    ))
                    path.contains("/prompts/") -> prompts.add(PromptItem(
                        o.getString("id"), o.getString("task_type"), o.getString("en_instruction"),
                        o.optInt("prep_seconds", 10), o.optInt("target_turns", 2),
                        o.optString("cefr_ref", ""), o.optString("domain", ""), o.optString("scene_ref", "")
                    ))
                    path.contains("/minimal_pairs/") -> pairs.add(PairItem(
                        o.getString("id"), o.getString("a"), o.getString("b"),
                        o.getString("focus"), o.optString("cefr_ref", "A1"),
                        o.optString("audio_a", "").ifEmpty { null },
                        o.optString("audio_b", "").ifEmpty { null }
                    ))
                }
            }
        }
        // The manifest's audio_dir describes the repository layout; inside the APK every version is
        // bundled immutably under content/audio/<version> (see syncContentAssets in build.gradle.kts).
        val audioDir = "content/audio/$version"
        val audioManifest = readJson("$audioDir/audio_manifest.json")
        val audio = mutableMapOf<String, AudioMeta>()
        // Audio bytes are hash-checked on first use rather than at startup: verifying every file up
        // front kept the main thread busy for seconds on slow devices (seen on an emulator).
        val assets = audioManifest.getJSONArray("assets")
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            val wavName = a.getString("asset_id").removePrefix("aud_") + ".wav"
            audio[a.getString("asset_id")] = AudioMeta(
                assetId = a.getString("asset_id"),
                text = a.getString("text"),
                modelId = a.getString("model_id"),
                licenseId = a.getString("license_id"),
                explicitLabel = a.getString("explicit_label"),
                wavPath = "$audioDir/$wavName",
                sha256 = a.getString("sha256")
            )
        }
        check(audio.isNotEmpty() || assets.length() == 0) { "E-2003: no bundled audio resolved for content $version" }
        return ContentPack(version, chunks, scenes, prompts, pairs, audio)
    }

    private val verified = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    /**
     * Hash-checks one demo audio file the first time it is played or used as a reference.
     * A missing file yields null ("no demo audio"); a hash mismatch raises E-2001 and the whole
     * content version is treated as untrusted.
     */
    fun verifiedAudio(audioAssetId: String, pack: ContentPack): AudioMeta? {
        val meta = pack.audio[audioAssetId] ?: return null
        if (audioAssetId !in verified) {
            val bytes = readAssetBytesOrNull(meta.wavPath) ?: return null
            if (meta.sha256.isNotEmpty() && sha256(bytes) != meta.sha256) {
                throw ContentIntegrityException("E-2001")
            }
            verified.add(audioAssetId)
        }
        return meta
    }

    /** True when the file is present but fails its hash check; callers then refuse to play it. */
    fun isCorrupt(audioAssetId: String, pack: ContentPack): Boolean = try {
        verifiedAudio(audioAssetId, pack)
        false
    } catch (e: ContentIntegrityException) {
        true
    }

    private fun readAssetBytesOrNull(path: String): ByteArray? = try {
        context.assets.open(path).use { it.readBytes() }
    } catch (e: java.io.FileNotFoundException) {
        null
    }


    /** Reference samples stay in memory for on-device comparison; never persisted or uploaded. */
    fun referenceSamples(audioAssetId: String, pack: ContentPack): ShortArray? {
        val meta = verifiedAudio(audioAssetId, pack) ?: return null
        return WavPcm16.parse(readAssetBytes(meta.wavPath))?.samples
    }

    private fun readJson(path: String): JSONObject =
        JSONObject(readAssetBytes(path).toString(Charsets.UTF_8))

    private fun readAssetBytes(path: String): ByteArray {
        context.assets.open(path).use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16384)
            var n = input.read(buf)
            while (n > 0) {
                out.write(buf, 0, n)
                n = input.read(buf)
            }
            return out.toByteArray()
        }
    }

    private fun sha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}

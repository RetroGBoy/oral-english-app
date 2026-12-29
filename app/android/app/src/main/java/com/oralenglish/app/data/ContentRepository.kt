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
    val reviewStatus: String = "", val aiGeneratedFlag: Boolean = true,
    val origin: String = "self_authored", val attribution: String = "",
    val ipa: String = "", val wordCues: Map<String, String> = emptyMap(),
    val corpus: String = ""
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
data class DictationItem(
    val id: String, val chunkRef: String, val en: String, val zhTapOnly: String,
    val cefrRef: String, val domain: String, val audioAssetId: String?,
    val ipa: String = "", val wordCues: Map<String, String> = emptyMap(),
    val wordBank: List<String> = emptyList(), val focusWords: List<String> = emptyList(),
    val sourceId: String = "", val license: String = "", val attribution: String = ""
)
data class StoryLine(
    val chunkRef: String, val en: String, val zhTapOnly: String,
    val audioAssetId: String?, val ipa: String = "", val cefrRef: String = "",
    val sourceId: String = ""
)
data class StoryItem(
    val id: String, val title: String, val ageBand: String, val cefrRef: String,
    val domain: String, val sentences: List<StoryLine>,
    val sourceId: String = "", val license: String = "", val attribution: String = ""
)
data class CourseStageData(
    val key: String, val title: String, val words: List<String>,
    val chunkIds: List<String>, val dictationIds: List<String>, val instruction: String
)
data class CourseItem(
    val id: String, val title: String, val ageBand: String, val cefrRef: String,
    val domain: String, val storyId: String, val stages: List<CourseStageData>,
    val sourceId: String = "", val license: String = "", val attribution: String = ""
)
data class AudioMeta(
    val assetId: String, val text: String, val modelId: String,
    val licenseId: String, val explicitLabel: String, val wavPath: String,
    val sha256: String = "", val attribution: String = ""
)
data class ContentPack(
    val version: String,
    val chunks: List<ChunkItem>,
    val scenes: List<SceneItem>,
    val prompts: List<PromptItem>,
    val pairs: List<PairItem>,
    val audio: Map<String, AudioMeta>,
    val dictations: List<DictationItem> = emptyList(),
    val stories: List<StoryItem> = emptyList(),
    val courses: List<CourseItem> = emptyList()
)

class ContentIntegrityException(val code: String = "E-2001") : Exception(code)

/**
 * Provenance gate for bundled and imported content: only explicitly redistributable origins and
 * permissive licenses are accepted. NC / ND / SA and unlicensed material are rejected outright.
 */
internal object ContentProvenance {
    val ORIGINS = setOf("self_authored", "open_corpus", "public_domain")
    val LICENSES = setOf(
        "MIT", "Apache-2.0", "BSD-3-Clause", "CC0-1.0", "CC-BY-2.0-FR", "CC-BY-4.0"
    )

    fun validate(o: JSONObject): Boolean {
        val origin = o.optString("origin")
        val license = o.optString("license")
        return origin in ORIGINS && license in LICENSES &&
            o.has("source_id") && o.has("review_status") && o.has("ai_generated_flag")
    }
}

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
        val dictations = mutableListOf<DictationItem>()
        val stories = mutableListOf<StoryItem>()
        val courses = mutableListOf<CourseItem>()
        for (i in 0 until sources.length()) {
            val path = sources.getJSONObject(i).getString("path")
            val items = readJson(path).getJSONArray("items")
            for (j in 0 until items.length()) {
                val o = items.getJSONObject(j)
                require(ContentProvenance.validate(o)) {
                    "E-2004: unacceptable provenance at $path[$j]"
                }
                when {
                    path.contains("/lexicon/") -> {
                        val rawCues = o.optJSONObject("word_cues")
                        val cues = if (rawCues == null) emptyMap() else
                            rawCues.keys().asSequence().associate { k -> k to rawCues.getString(k) }
                        chunks.add(ChunkItem(
                            id = o.getString("id"), en = o.getString("en"), pos = o.getString("pos"),
                            zhTapOnly = o.optString("zh_tap_only", ""), domain = o.getString("domain"),
                            cefrRef = o.getString("cefr_ref"),
                            audioAssetId = o.optString("audio_asset_id", "").ifEmpty { null },
                            sourceId = o.optString("source_id", ""),
                            license = o.optString("license", ""),
                            reviewStatus = o.optString("review_status", ""),
                            aiGeneratedFlag = o.optBoolean("ai_generated_flag", true),
                            origin = o.optString("origin", "self_authored"),
                            attribution = o.optString("attribution", ""),
                            ipa = o.optString("ipa", ""),
                            wordCues = cues,
                            corpus = o.optString("corpus", "")
                        ))
                    }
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
                    path.contains("/dictation/") -> {
                        val rawCues = o.optJSONObject("word_cues")
                        val cues = if (rawCues == null) emptyMap() else
                            rawCues.keys().asSequence().associate { k -> k to rawCues.getString(k) }
                        val bank = o.optJSONArray("word_bank")
                        val focus = o.optJSONArray("focus_words")
                        dictations.add(DictationItem(
                            id = o.getString("id"),
                            chunkRef = o.optString("chunk_ref", ""),
                            en = o.getString("en"),
                            zhTapOnly = o.optString("zh_tap_only", ""),
                            cefrRef = o.optString("cefr_ref", "A1"),
                            domain = o.optString("domain", ""),
                            audioAssetId = o.optString("audio_asset_id", "").ifEmpty { null },
                            ipa = o.optString("ipa", ""),
                            wordCues = cues,
                            wordBank = if (bank == null) emptyList() else
                                (0 until bank.length()).map { bank.getString(it) },
                            focusWords = if (focus == null) emptyList() else
                                (0 until focus.length()).map { focus.getString(it) },
                            sourceId = o.optString("source_id", ""),
                            license = o.optString("license", ""),
                            attribution = o.optString("attribution", "")
                        ))
                    }
                    path.contains("/stories/") -> {
                        val lines = o.optJSONArray("sentences")
                        val parsed = mutableListOf<StoryLine>()
                        if (lines != null) for (k in 0 until lines.length()) {
                            val ln = lines.getJSONObject(k)
                            parsed.add(StoryLine(
                                chunkRef = ln.optString("chunk_ref", ""),
                                en = ln.getString("en"),
                                zhTapOnly = ln.optString("zh_tap_only", ""),
                                audioAssetId = ln.optString("audio_asset_id", "").ifEmpty { null },
                                ipa = ln.optString("ipa", ""),
                                cefrRef = ln.optString("cefr_ref", ""),
                                sourceId = ln.optString("source_id", "")
                            ))
                        }
                        stories.add(StoryItem(
                            id = o.getString("id"),
                            title = o.getString("title"),
                            ageBand = o.optString("age_band", ""),
                            cefrRef = o.optString("cefr_ref", "A1"),
                            domain = o.optString("domain", ""),
                            sentences = parsed,
                            sourceId = o.optString("source_id", ""),
                            license = o.optString("license", ""),
                            attribution = o.optString("attribution", "")
                        ))
                    }
                    path.contains("/courses/") -> {
                        val rawStages = o.optJSONArray("stages")
                        val stages = mutableListOf<CourseStageData>()
                        if (rawStages != null) for (k in 0 until rawStages.length()) {
                            val st = rawStages.getJSONObject(k)
                            fun arr(key: String): List<String> {
                                val a = st.optJSONArray(key) ?: return emptyList()
                                return (0 until a.length()).map { a.getString(it) }
                            }
                            stages.add(CourseStageData(
                                key = st.getString("key"),
                                title = st.optString("title", ""),
                                words = arr("words"),
                                chunkIds = arr("chunk_ids"),
                                dictationIds = arr("dictation_ids"),
                                instruction = st.optString("instruction", "")
                            ))
                        }
                        courses.add(CourseItem(
                            id = o.getString("id"),
                            title = o.getString("title"),
                            ageBand = o.optString("age_band", ""),
                            cefrRef = o.optString("cefr_ref", "A1"),
                            domain = o.optString("domain", ""),
                            storyId = o.optString("story_id", ""),
                            stages = stages,
                            sourceId = o.optString("source_id", ""),
                            license = o.optString("license", ""),
                            attribution = o.optString("attribution", "")
                        ))
                    }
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
                explicitLabel = a.optString("explicit_label", ""),
                wavPath = "$audioDir/$wavName",
                sha256 = a.getString("sha256"),
                attribution = a.optString("attribution", "")
            )
        }
        check(audio.isNotEmpty() || assets.length() == 0) { "E-2003: no bundled audio resolved for content $version" }
        return ContentPack(version, chunks, scenes, prompts, pairs, audio, dictations, stories, courses)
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

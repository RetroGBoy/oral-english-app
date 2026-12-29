package com.oralenglish.app

import android.app.Application
import android.content.Context
import com.oralenglish.app.audio.AudioCapture
import com.oralenglish.app.audio.AudioPlayer
import com.oralenglish.app.data.ContentIntegrityException
import com.oralenglish.app.data.ContentPack
import com.oralenglish.app.data.ContentRepository
import com.oralenglish.app.data.ContentVersionManager
import com.oralenglish.app.data.ImportedContentStore
import com.oralenglish.app.data.ImportedVoiceSynthesizer
import com.oralenglish.app.data.LocalDb
import com.oralenglish.app.data.SyncClient
import com.oralenglish.app.data.SyncWhitelist
import com.oralenglish.app.engine.HybridEval
import com.oralenglish.app.engine.OnDeviceEval
import com.oralenglish.app.engine.AudioHandle
import com.oralenglish.app.engine.PronunciationScorer
import com.oralenglish.app.engine.ExperimentAssigner
import com.oralenglish.app.engine.SessionController
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class OralEnglishApp : Application() {
    lateinit var localDb: LocalDb
        private set
    lateinit var syncWhitelist: SyncWhitelist
        private set
    lateinit var syncClient: SyncClient
        private set
    lateinit var contentRepository: ContentRepository
        private set
    lateinit var contentVersions: ContentVersionManager
        private set
    lateinit var importedContent: ImportedContentStore
        private set
    lateinit var wordSpeaker: ImportedVoiceSynthesizer
        private set
    /** The active content pack; an empty pack until [contentReady] turns true. */
    var contentPack: ContentPack = EMPTY_PACK
        private set
    var contentErrorCode: String? = null
        private set
    lateinit var asrEngine: com.oralenglish.app.asr.AsrEngine
        private set
    private var evaluator: OnDeviceEval? = null
    /** Longest time the word listener may take before scoring continues with the sound listener alone. */
    var asrTimeoutMs: Long = if (BuildConfig.DEBUG) 60_000L else 20_000L
    private val _contentReady = kotlinx.coroutines.flow.MutableStateFlow(false)
    val contentReady: kotlinx.coroutines.flow.StateFlow<Boolean> = _contentReady
    private val appScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.Dispatchers.Default + kotlinx.coroutines.Job()
    )
    lateinit var audioCapture: AudioCapture
        private set
    lateinit var audioPlayer: AudioPlayer
        private set
    lateinit var sessionController: SessionController
        private set
    lateinit var updateManager: UpdateManager
        private set

    private val prefs by lazy { getSharedPreferences("settings", Context.MODE_PRIVATE) }

    /**
     * Persisted settings are plain SharedPreferences accessors. Compose only redraws when a state
     * object it has read changes, so every setter below bumps this counter and the UI root reads it.
     * Without it the age gate could never be dismissed (found by running on an emulator).
     */
    var settingsRevision: Int
        get() = settingsRevisionState.intValue
        private set(value) { settingsRevisionState.intValue = value }
    private val settingsRevisionState by lazy { androidx.compose.runtime.mutableIntStateOf(0) }

    private fun touch() { settingsRevisionState.intValue++ }

    var ageGateDone: Boolean
        get() = prefs.getBoolean("age_gate_done", false)
        set(value) { prefs.edit().putBoolean("age_gate_done", value).apply(); touch() }

    var minorMode: Boolean
        get() = prefs.getBoolean("minor_mode", false)
        set(value) { prefs.edit().putBoolean("minor_mode", value).apply(); touch() }

    var childSensitive: Boolean
        get() = prefs.getBoolean("child_sensitive", false)
        set(value) {
            prefs.edit().putBoolean("child_sensitive", value).apply(); touch()
            touch()
            if (value) {
                minorMode = true
                effectLayerEnabled = false
                syncEnabled = false
                dbxEnabled = false
            }
        }

    var readOnlyMode: Boolean
        get() = prefs.getBoolean("read_only", false)
        set(value) { prefs.edit().putBoolean("read_only", value).apply(); touch() }

    var consentVersion: String
        get() = prefs.getString("consent_version", "") ?: ""
        set(value) {
            prefs.edit().putString("consent_version", value).apply(); touch()
            touch()
            if (value.isNotEmpty()) localDb.setConsentVersion(value)
        }

    var effectLayerEnabled: Boolean
        get() = prefs.getBoolean("effect_layer", true)
        set(value) { prefs.edit().putBoolean("effect_layer", value).apply(); touch() }

    var dbxEnabled: Boolean
        get() = prefs.getBoolean("dbx_enabled", false)
        set(value) { prefs.edit().putBoolean("dbx_enabled", value).apply(); touch() }

    var syncEnabled: Boolean
        get() = prefs.getBoolean("sync_enabled", false)
        set(value) { prefs.edit().putBoolean("sync_enabled", value).apply(); touch() }

    var syncEndpoint: String
        get() = prefs.getString("sync_endpoint", "") ?: ""
        set(value) { prefs.edit().putString("sync_endpoint", value).apply(); touch() }

    // ------------------------------------------------------------------ diagnostics (local only)

    /** `elapsedRealtime()` at process start of this instance; the first frame reports the distance. */
    var coldStartMs: Long = -1
        private set
    private var coldStartAt = 0L

    /** Called once by the first drawn frame. */
    fun markFirstFrame() {
        if (coldStartMs < 0 && coldStartAt > 0) coldStartMs = android.os.SystemClock.elapsedRealtime() - coldStartAt
    }

    /** Approximate memory now in use by the app process, in MB. */
    fun memoryMb(): Int {
        val mi = android.os.Debug.MemoryInfo()
        android.os.Debug.getMemoryInfo(mi)
        return mi.totalPss / 1024
    }

    /**
     * Keeps a minimal local record of a fatal error and then hands over to the system handler so
     * the phone still shows its usual "app stopped" dialog. The record holds the exception type
     * name and a hash of the stack only (docs/20): no message text, no paths, no identifiers.
     */
    private fun installCrashRecorder() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val frame = throwable.stackTrace.firstOrNull()
                val frameKey = frame?.let { "${it.className}.${it.methodName}:${it.fileName}" } ?: "no_frame"
                val hash = java.security.MessageDigest.getInstance("SHA-256")
                    .digest((throwable.javaClass.name + "|" + frameKey).toByteArray(Charsets.UTF_8))
                localDb.insertCrashRecord(
                    occurredAt = System.currentTimeMillis(),
                    appVersion = BuildConfig.VERSION_NAME,
                    osSdk = android.os.Build.VERSION.SDK_INT,
                    exceptionType = throwable.javaClass.simpleName.take(64),
                    stackHash = hash.joinToString("") { "%02x".format(it) }
                )
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    /** "self_open": the first time on a day the learner opens the app (one row per day). */
    private fun noteDailyOpen() {
        val day = System.currentTimeMillis() / 86_400_000L
        if (prefs.getLong("open_day_bucket", -1) != day) {
            prefs.edit().putLong("open_day_bucket", day).apply()
            appScope.launch { localDb.insertEngagement("self_open", System.currentTimeMillis()) }
        }
    }

    // ------------------------------------------------------------------ experiments (local only)

    /** Opting out puts every experiment back to A, which is the shipped default experience. */
    var experimentOptOut: Boolean
        get() = prefs.getBoolean("experiment_opt_out", false)
        set(value) { prefs.edit().putBoolean("experiment_opt_out", value).apply(); touch() }

    private var experimentKey = ""
    private var experimentMap: Map<String, String> = emptyMap()

    /** Current variant per experiment; recomputed only when an input to the assignment changed. */
    val experiments: Map<String, String>
        get() {
            val key = "$experimentOptOut|$minorMode"
            if (key != experimentKey) {
                experimentKey = key
                experimentMap = ExperimentAssigner.assignAll(localDb.localUserId(), experimentOptOut, minorMode)
            }
            return experimentMap
        }

    fun variant(experimentId: String): String = experiments[experimentId] ?: "A"

    /**
     * The praise/celebration layer is active only when the learner switched it on, is not in a
     * minor mode, and is not in the all-off group of AB-06. Core training never depends on it.
     */
    val effectLayerActive: Boolean
        get() = effectLayerEnabled && !minorMode && !childSensitive && variant("AB-06") == "A"

    /** Records one coarse event for the given experiments. Never carries words or item traces. */
    fun logExperiment(type: String, value: Double? = null, vararg experimentIds: String) {
        val at = System.currentTimeMillis()
        val ids = if (experimentIds.isEmpty()) ExperimentAssigner.EXPERIMENTS else experimentIds.toList()
        for (id in ids) localDb.insertExperimentEvent(id, variant(id), type, at, value)
    }

    /** Logs an event once per local day; used for the "sessions per active day" figure. */
    private fun noteActiveDay() {
        val day = System.currentTimeMillis() / 86_400_000L
        if (prefs.getLong("active_day_bucket", -1) != day) {
            prefs.edit().putLong("active_day_bucket", day).apply()
            logExperiment("active_day", experimentIds = arrayOf("AB-07"))
        }
    }

    /** Called after a scored round was written, with the round's place in the learner's history. */
    fun onRoundScored(taskId: String, band: Int, at: Long, firstAttempt: Boolean, durationSec: Int) {
        if (firstAttempt) logExperiment("first_attempt", band.toDouble())
        logExperiment("session_complete", durationSec.toDouble())
        noteActiveDay()
        val previous = localDb.previousScoredAt(taskId, at)
        if (previous != null && at - previous >= 13L * 24 * 60 * 60 * 1000) {
            // This round is a delayed review: it either kept the item (band >= 3) or lost it.
            logExperiment("retention14_total", 0.0, "AB-07")
            if (band >= 3) logExperiment("retention14_kept", 0.0, "AB-07")
        }
    }

    var syncStatus: String
        get() = prefs.getString("sync_status", "未配对 · 默认关闭") ?: "未配对 · 默认关闭"
        set(value) { prefs.edit().putString("sync_status", value).apply(); touch() }

    var updateUrl: String
        get() = prefs.getString("update_url", BuildConfig.UPDATE_MANIFEST_URL) ?: BuildConfig.UPDATE_MANIFEST_URL
        set(value) { prefs.edit().putString("update_url", value.trim()).apply(); touch() }

    var autoUpdateCheck: Boolean
        get() = prefs.getBoolean("auto_update_check", true)
        set(value) { prefs.edit().putBoolean("auto_update_check", value).apply(); touch() }

    override fun onCreate() {
        super.onCreate()
        coldStartAt = android.os.SystemClock.elapsedRealtime()
        localDb = LocalDb(this)
        installCrashRecorder()
        noteDailyOpen()
        // Local records roll off on their own: errors after 7 days, experiment events after 180.
        appScope.launch {
            val now = System.currentTimeMillis()
            localDb.purgeCrashRecords(now - 7L * 24 * 60 * 60 * 1000)
            localDb.purgeExperimentEvents(now - 180L * 24 * 60 * 60 * 1000)
        }
        syncWhitelist = SyncWhitelist(this)
        syncClient = SyncClient(syncWhitelist)
        updateManager = UpdateManager(this)
        contentRepository = ContentRepository(this)
        contentVersions = ContentVersionManager(this)
        audioCapture = AudioCapture(this)
        audioPlayer = AudioPlayer()
        wordSpeaker = ImportedVoiceSynthesizer(this)
        importedContent = ImportedContentStore(localDb, wordSpeaker)
        asrEngine = com.oralenglish.app.asr.AsrEngine(assets)
        evaluator = HybridEval(
            referenceProvider = { assetId ->
                if (assetId.startsWith("imp_")) importedContent.referenceSamples(assetId)
                else contentRepository.referenceSamples(assetId, contentPack)
            },
            asr = asrEngine,
            asrTimeoutMs = asrTimeoutMs,
            fullHints = { variant("AB-04") == "B" },
            wordCuesProvider = { assetId ->
                contentPack.chunks.firstOrNull { it.audioAssetId == assetId }?.wordCues ?: emptyMap()
            }
        )
        sessionController = SessionController(
            db = localDb,
            capture = audioCapture,
            eval = evaluator!!,
            minorMode = { minorMode },
            effectLayerEnabled = { effectLayerActive },
            logEvent = { type, value ->
                logExperiment(type, value)
                if (type == "session_complete") noteActiveDay()
            },
            logScoped = { ids: List<String>, type: String -> ids.forEach { logExperiment(type, null, it) } },
            onScored = ::onRoundScored,
            deferredFeedback = { variant("AB-03") == "B" },
            intervalScale = { if (variant("AB-07") == "B") 0.6 else 1.0 },
            voluntaryExtra = {
                val dayStart = System.currentTimeMillis() / 86_400_000L * 86_400_000L
                localDb.sessionCountBetween(dayStart, System.currentTimeMillis()) >= TODAY_PLAN_SIZE
            }
        )
        // Content verification (JSON hashes for every source) runs off the main thread so the first
        // frame is never blocked; audio files are hash-checked individually on first use.
        appScope.launch {
            val resolved = runCatching {
                val (pack, fallbackError) = contentVersions.resolveWithFallback(contentRepository)
                pack to fallbackError
            }.getOrElse { e ->
                val code = (e as? ContentIntegrityException)?.code ?: "E-2002"
                EMPTY_PACK to code
            }
            contentPack = resolved.first
            contentErrorCode = resolved.second
            _contentReady.value = true
            // Warm up the on-device recognizer once so the first recording is not delayed by it.
            runCatching { asrEngine.ensureLoaded() }
        }
        updateManager.checkIfDue()
    }

    /**
     * Plays a bundled demo clip after verifying it. Corrupt content is refused (never silently
     * replaced); a missing clip simply reports "no demo audio" to the caller.
     */
    /**
     * Plays a bundled demo clip after verifying it. Corrupt or missing content is refused (never
     * silently replaced); the caller is told through [onUnavailable] and the reason goes to the log.
     * The log carries the asset id and a reason code only, never any user audio.
     */
    fun playDemo(audioAssetId: String?, onUnavailable: () -> Unit = {}) {
        if (audioAssetId?.startsWith("imp_") == true) {
            val clip = importedContent.referenceSamples(audioAssetId)
            if (clip == null) onUnavailable()
            else audioPlayer.playPcm(clip, 16000, tag = audioAssetId, onError = { onUnavailable() })
            return
        }
        val meta = audioAssetId?.let { id ->
            runCatching { contentRepository.verifiedAudio(id, contentPack) }
                .onFailure { android.util.Log.w(TAG, "demo clip rejected id=$id reason=${it.message}") }
                .getOrNull()
        }
        if (meta == null) {
            android.util.Log.w(TAG, "demo clip unavailable id=$audioAssetId reason=missing_or_corrupt")
            onUnavailable()
            return
        }
        val clip = runCatching { contentRepository.referenceSamples(audioAssetId, contentPack) }.getOrNull()
        if (clip == null) {
            android.util.Log.w(TAG, "demo clip unreadable id=$audioAssetId reason=not_mono_pcm16")
            onUnavailable()
            return
        }
        if (!audioPlayer.playPcm(clip, SAMPLE_RATE, tag = audioAssetId, onError = { onUnavailable() })) {
            android.util.Log.w(TAG, "demo clip not played id=$audioAssetId reason=audio_output_refused")
            onUnavailable()
        }
    }

    /**
     * Resolves a usable reference for any corpus sentence: the bundled human recording when
     * present, otherwise an in-memory on-device English voice clip. Returns the asset id used
     * by both playback and the scoring pipeline, so text-only corpus items still get acoustic
     * comparison. No audio is persisted or uploaded.
     */
    fun corpusReference(audioAssetId: String?, text: String): String? {
        if (audioAssetId != null && contentPack.audio.containsKey(audioAssetId)) return audioAssetId
        return importedContent.syntheticReference(text)
    }

    fun playCorpusDemo(audioAssetId: String?, text: String, onUnavailable: () -> Unit = {}) {
        if (audioAssetId != null) {
            playDemo(audioAssetId, onUnavailable = {
                appScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                    val fallback = corpusReference(null, text)
                    withContext(kotlinx.coroutines.Dispatchers.Main) {
                        if (fallback == null) onUnavailable()
                        else playDemo(fallback, onUnavailable)
                    }
                }
            })
            return
        }
        appScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val fallback = corpusReference(null, text)
            withContext(kotlinx.coroutines.Dispatchers.Main) {
                if (fallback == null) onUnavailable()
                else playDemo(fallback, onUnavailable)
            }
        }
    }

    /** Speaks one target word so the learner can compare a specific sound. */
    fun speakWord(word: String, onUnavailable: () -> Unit = {}) {
        appScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val pcm = wordSpeaker.synthesize(word)
            withContext(kotlinx.coroutines.Dispatchers.Main) {
                if (pcm == null) onUnavailable()
                else audioPlayer.playPcm(pcm, 16000, tag = "word", onError = { onUnavailable() })
            }
        }
    }

    data class AsrSelfCheck(
        val engineReady: Boolean, val reason: String?, val total: Int,
        val exact: Int, val averageMs: Long, val perItem: List<Pair<String, Boolean>>,
        /** Result of pushing a demo clip through the full scoring path as if it were a recording. */
        val scoreBand: Int? = null, val scoreEngine: String? = null, val scorePassed: Boolean = false,
        /** Slowest recognitions: 95% of clips finished within this many milliseconds. */
        val p95Ms: Long = 0, val peakMemoryMb: Int = 0
    )

    /**
     * Verifies the on-device word listener on this phone without any user audio: the bundled demo
     * clips (synthetic, so a working engine hears them word for word) are played to the recognizer.
     * It then runs one clip through the complete scoring path, once against its own sentence
     * (must score high) and once against a different sentence (must not score high), which checks
     * that the scorer distinguishes a correct repeat from a wrong one.
     */
    suspend fun runAsrSelfCheck(limit: Int = 8): AsrSelfCheck = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        val started = System.currentTimeMillis()
        val ready = asrEngine.ensureLoaded()
        if (!ready) return@withContext AsrSelfCheck(false, asrEngine.unavailableReason, 0, 0, 0, emptyList())
        val items = contentPack.chunks.filter { it.audioAssetId != null }.take(limit)
        val results = mutableListOf<Pair<String, Boolean>>()
        val latencies = mutableListOf<Long>()
        var totalMs = 0L
        for (chunk in items) {
            val samples = runCatching { contentRepository.referenceSamples(chunk.audioAssetId!!, contentPack) }.getOrNull()
            if (samples == null) { results.add(chunk.id to false); continue }
            val t0 = System.currentTimeMillis()
            val heard = asrEngine.transcribe(samples)
            val took = System.currentTimeMillis() - t0
            totalMs += took
            latencies.add(took)
            results.add(chunk.id to (heard != null && PronunciationScorer.align(chunk.en, heard).fullyMatched))
        }
        val sorted = latencies.sorted()
        val p95 = if (sorted.isEmpty()) 0L else sorted[((sorted.size - 1) * 0.95).toInt()]
        val base = AsrSelfCheck(true, null, results.size, results.count { it.second },
            if (results.isEmpty()) 0 else totalMs / results.size, results, p95Ms = p95,
            peakMemoryMb = memoryMb())

        val eval = evaluator ?: return@withContext base
        val first = items.firstOrNull() ?: return@withContext base
        val other = items.firstOrNull { it.en != first.en && it.audioAssetId != null } ?: return@withContext base
        val clip = runCatching { contentRepository.referenceSamples(first.audioAssetId!!, contentPack) }.getOrNull()
            ?: return@withContext base
        fun handle() = AudioHandle(clip.copyOf())
        suspend fun score(target: String, reference: String?): com.oralenglish.app.engine.EvalResult? =
            kotlinx.coroutines.withTimeoutOrNull(asrTimeoutMs) {
                eval.evaluate("selfcheck", target, reference, handle())
            }
        val own = score(first.en, first.audioAssetId)
        val wrong = score(other.en, first.audioAssetId)
        val passed = own != null && own.outcome == com.oralenglish.app.engine.EvalOutcome.EVAL_OK &&
            (own.intelligibility ?: 0) >= 3 && own.engine.startsWith("asr") &&
            wrong != null && (wrong.intelligibility ?: 4) < (own.intelligibility ?: 0)
        base.copy(scoreBand = own?.intelligibility, scoreEngine = own?.engine, scorePassed = passed)
    }

    private companion object {
        const val TAG = "OralEnglish/Audio"
        const val TODAY_PLAN_SIZE = 4
        const val SAMPLE_RATE = 16000
        val EMPTY_PACK = ContentPack("0.0.0", emptyList(), emptyList(), emptyList(), emptyList(), emptyMap())
    }
}

package com.oralenglish.app

import android.app.Application
import android.content.Context
import com.oralenglish.app.audio.AudioCapture
import com.oralenglish.app.audio.AudioPlayer
import com.oralenglish.app.data.ContentIntegrityException
import com.oralenglish.app.data.ContentPack
import com.oralenglish.app.data.ContentRepository
import com.oralenglish.app.data.ContentVersionManager
import com.oralenglish.app.data.LocalDb
import com.oralenglish.app.data.SyncClient
import com.oralenglish.app.data.SyncWhitelist
import com.oralenglish.app.engine.OnDeviceEval
import com.oralenglish.app.engine.SessionController
import com.oralenglish.app.engine.SignalCompareEval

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
    lateinit var contentPack: ContentPack
        private set
    var contentErrorCode: String? = null
        private set
    lateinit var audioCapture: AudioCapture
        private set
    lateinit var audioPlayer: AudioPlayer
        private set
    lateinit var sessionController: SessionController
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

    var syncStatus: String
        get() = prefs.getString("sync_status", "未配对 · 默认关闭") ?: "未配对 · 默认关闭"
        set(value) { prefs.edit().putString("sync_status", value).apply(); touch() }

    override fun onCreate() {
        super.onCreate()
        localDb = LocalDb(this)
        syncWhitelist = SyncWhitelist(this)
        syncClient = SyncClient(syncWhitelist)
        contentRepository = ContentRepository(this)
        contentVersions = ContentVersionManager(this)
        try {
            val (pack, fallbackError) = contentVersions.resolveWithFallback(contentRepository)
            contentPack = pack
            contentErrorCode = fallbackError
        } catch (e: ContentIntegrityException) {
            contentErrorCode = e.code
            contentPack = ContentPack("0.0.0", emptyList(), emptyList(), emptyList(), emptyList(), emptyMap())
        }
        audioCapture = AudioCapture(this)
        audioPlayer = AudioPlayer(this)
        val evaluator: OnDeviceEval = SignalCompareEval { id ->
            contentRepository.referenceSamples("aud_$id", contentPack)
        }
        sessionController = SessionController(
            db = localDb,
            capture = audioCapture,
            eval = evaluator,
            minorMode = { minorMode },
            effectLayerEnabled = { effectLayerEnabled }
        )
    }
}

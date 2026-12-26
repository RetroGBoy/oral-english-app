package com.oralenglish.app

import android.app.Application
import android.content.Context
import com.oralenglish.app.audio.AudioCapture
import com.oralenglish.app.audio.AudioPlayer
import com.oralenglish.app.data.ContentIntegrityException
import com.oralenglish.app.data.ContentPack
import com.oralenglish.app.data.ContentRepository
import com.oralenglish.app.data.LocalDb
import com.oralenglish.app.data.SyncWhitelist
import com.oralenglish.app.engine.OnDeviceEval
import com.oralenglish.app.engine.SessionController
import com.oralenglish.app.engine.SignalCompareEval

class OralEnglishApp : Application() {
    lateinit var localDb: LocalDb
        private set
    lateinit var syncWhitelist: SyncWhitelist
        private set
    lateinit var contentRepository: ContentRepository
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

    var ageGateDone: Boolean
        get() = prefs.getBoolean("age_gate_done", false)
        set(value) { prefs.edit().putBoolean("age_gate_done", value).apply() }

    var minorMode: Boolean
        get() = prefs.getBoolean("minor_mode", false)
        set(value) { prefs.edit().putBoolean("minor_mode", value).apply() }

    var childSensitive: Boolean
        get() = prefs.getBoolean("child_sensitive", false)
        set(value) {
            prefs.edit().putBoolean("child_sensitive", value).apply()
            if (value) {
                minorMode = true
                effectLayerEnabled = false
                syncEnabled = false
                dbxEnabled = false
            }
        }

    var readOnlyMode: Boolean
        get() = prefs.getBoolean("read_only", false)
        set(value) { prefs.edit().putBoolean("read_only", value).apply() }

    var consentVersion: String
        get() = prefs.getString("consent_version", "") ?: ""
        set(value) {
            prefs.edit().putString("consent_version", value).apply()
            if (value.isNotEmpty()) localDb.setConsentVersion(value)
        }

    var effectLayerEnabled: Boolean
        get() = prefs.getBoolean("effect_layer", true)
        set(value) { prefs.edit().putBoolean("effect_layer", value).apply() }

    var dbxEnabled: Boolean
        get() = prefs.getBoolean("dbx_enabled", false)
        set(value) { prefs.edit().putBoolean("dbx_enabled", value).apply() }

    var syncEnabled: Boolean
        get() = prefs.getBoolean("sync_enabled", false)
        set(value) { prefs.edit().putBoolean("sync_enabled", value).apply() }

    override fun onCreate() {
        super.onCreate()
        localDb = LocalDb(this)
        syncWhitelist = SyncWhitelist(this)
        contentRepository = ContentRepository(this)
        try {
            contentPack = contentRepository.load()
        } catch (e: ContentIntegrityException) {
            contentErrorCode = e.code
            contentPack = ContentPack("0.0.0", emptyList(), emptyList(), emptyList(), emptyList(), emptyMap())
        }
        audioCapture = AudioCapture(this)
        audioPlayer = AudioPlayer(this)
        val evaluator: OnDeviceEval = SignalCompareEval { id ->
            val audioId = "aud_" + id
            contentRepository.referenceSamples(audioId, contentPack)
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

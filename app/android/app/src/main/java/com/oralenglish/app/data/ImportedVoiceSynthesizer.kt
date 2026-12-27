package com.oralenglish.app.data

import android.content.Context
import android.media.AudioManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Builds a 16 kHz mono PCM16 demo clip for a user-imported sentence using the device's own
 * English voice. The temporary WAV produced by the system is read into memory and deleted
 * immediately; nothing is persisted or uploaded. Returns null when no English voice exists,
 * so the caller can still run word-level scoring without a demo clip.
 */
class ImportedVoiceSynthesizer(private val context: Context) {

    @Volatile private var tts: TextToSpeech? = null
    @Volatile private var ready = false
    private val initLatch = CountDownLatch(1)

    /** Blocking; call from Dispatchers.IO, never from the main thread. */
    fun ensureReady(): Boolean {
        if (ready) return true
        synchronized(this) {
            if (tts != null) {
                initLatch.await(5, TimeUnit.SECONDS)
                return ready
            }
            var engine: TextToSpeech? = null
            engine = TextToSpeech(context.applicationContext) { status ->
                val created = engine
                if (status == TextToSpeech.SUCCESS && created != null) {
                    val available = created.setLanguage(Locale.US)
                    ready = available >= TextToSpeech.LANG_AVAILABLE
                    if (ready) created.setSpeechRate(0.92f)
                }
                initLatch.countDown()
            }
            tts = engine
            initLatch.await(5, TimeUnit.SECONDS)
            return ready
        }
    }

    val isAvailable: Boolean get() = ready || tts != null

    /** Blocking synthesis; returns in-memory PCM16 samples at 16 kHz or null. */
    fun synthesize(text: String): ShortArray? {
        if (!ensureReady()) return null
        val engine = tts ?: return null
        val file = File(context.filesDir, "voice_${UUID.randomUUID()}.wav")
        val done = CountDownLatch(1)
        val ok = AtomicBoolean(false)
        val utteranceId = "utt_${UUID.randomUUID().toString().replace("-", "")}"
        try {
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(id: String?) { if (id == utteranceId) { ok.set(true); done.countDown() } }
                override fun onError(id: String?) { if (id == utteranceId) done.countDown() }
            })
            val params = Bundle().apply {
                putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
            }
            if (engine.synthesizeToFile(text, params, file, utteranceId) != TextToSpeech.SUCCESS) return null
            if (!done.await(8, TimeUnit.SECONDS) || !ok.get()) return null
            val clip = WavPcm16.parse(file.readBytes()) ?: return null
            return resampleTo16k(clip.samples, clip.sampleRate)
        } finally {
            runCatching { file.delete() }
        }
    }

    fun release() {
        synchronized(this) {
            tts?.shutdown()
            tts = null
            ready = false
        }
    }

    companion object {
        const val TARGET_RATE = 16000

        /** Linear interpolation to 16 kHz so playback and acoustic comparison share one format. */
        fun resampleTo16k(samples: ShortArray, sourceRate: Int): ShortArray {
            if (sourceRate == TARGET_RATE || samples.isEmpty()) return samples
            val outSize = (samples.size.toDouble() * TARGET_RATE / sourceRate).toInt()
            if (outSize <= 0) return ShortArray(0)
            return ShortArray(outSize) { i ->
                val pos = i.toDouble() * sourceRate / TARGET_RATE
                val a = pos.toInt().coerceIn(0, samples.lastIndex)
                val b = (a + 1).coerceIn(0, samples.lastIndex)
                val frac = (pos - a).toFloat()
                (samples[a] * (1f - frac) + samples[b] * frac).toInt().toShort()
            }
        }
    }
}

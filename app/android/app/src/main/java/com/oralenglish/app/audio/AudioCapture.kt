package com.oralenglish.app.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.oralenglish.app.engine.AudioHandle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * On-device audio capture. Samples stay exclusively in memory inside AudioHandle.
 * No file writes, no cache, no database persistence, no network client.
 */
class AudioCapture(private val context: Context) {
    companion object {
        const val SAMPLE_RATE = 16000
        const val MAX_DURATION_SEC = 10
        const val E_PERMISSION_DENIED = "E-1001"
        const val E_CAPTURE_FAILED = "E-1002"
        /** A recording shorter than this cannot be scored and counts as "nothing was heard". */
        const val MIN_USABLE_SAMPLES = SAMPLE_RATE / 4
    }

    var requestPermission: (() -> Unit)? = null
    /** Normalized 0..1 RMS level for the on-device waveform indicator; never persisted. */
    var levelListener: ((Float) -> Unit)? = null

    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val lock = Any()
    private var record: AudioRecord? = null
    private var samples: ShortArray? = null
    private var captureJob: Job? = null
    private var errorHandler: ((String) -> Unit)? = null
    private var finishedHandler: (() -> Unit)? = null
    /** Distinguishes one capture from the next so a late callback from an old one is ignored. */
    private var generation = 0

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * Starts recording.
     *
     * [onError] is called with E-1001 (no permission) or E-1002 (microphone unusable).
     * [onFinished] is called exactly once per successful start when the capture has ended, whether
     * because the maximum duration was reached or because the watchdog ran out. It is always called,
     * even when the microphone delivers no data at all, so the caller can never be left waiting.
     */
    fun start(onError: (String) -> Unit, onFinished: () -> Unit = {}) {
        if (!hasPermission()) {
            requestPermission?.invoke()
            onError(E_PERMISSION_DENIED)
            return
        }
        val gen: Int
        val rec: AudioRecord
        synchronized(lock) {
            cancelLocked()
            gen = ++generation
            errorHandler = onError
            finishedHandler = onFinished
            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
            )
            val bufSize = maxOf(minBuf, SAMPLE_RATE * 2)
            rec = try {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC, SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufSize
                )
            } catch (_: Exception) {
                errorHandler = null
                onError(E_CAPTURE_FAILED)
                return
            }
            if (rec.state != AudioRecord.STATE_INITIALIZED) {
                rec.release()
                errorHandler = null
                onError(E_CAPTURE_FAILED)
                return
            }
            record = rec
            samples = null
        }
        try {
            rec.startRecording()
        } catch (_: Exception) {
            fail(gen, E_CAPTURE_FAILED)
            return
        }
        val collected = ArrayList<Short>(SAMPLE_RATE * MAX_DURATION_SEC)
        val chunk = ShortArray(maxOf(320, SAMPLE_RATE / 10))
        captureJob = scope.launch {
            val maxSamples = SAMPLE_RATE * MAX_DURATION_SEC
            try {
                while (isActive && collected.size < maxSamples) {
                    val read = rec.read(chunk, 0, chunk.size)
                    if (read <= 0) break
                    var sq = 0.0
                    for (i in 0 until read) {
                        val v = chunk[i].toDouble() / 32768.0
                        sq += v * v
                        synchronized(lock) { if (gen == generation) collected.add(chunk[i]) }
                    }
                    val rms = kotlin.math.sqrt(sq / read)
                    levelListener?.invoke((rms * 6.0).coerceIn(0.0, 1.0).toFloat())
                }
            } catch (_: Exception) {
                // The record was released underneath us (stop, abort or watchdog): nothing to add.
            }
            complete(gen, collected)
        }
        // Watchdog: ends the capture after the maximum duration even if the microphone never
        // delivers data. Without it a silent microphone leaves the caller in "recording" forever.
        scope.launch {
            delay((MAX_DURATION_SEC + 1) * 1000L)
            complete(gen, collected)
        }
    }

    /**
     * Ends capture [gen] if it is still the active one. Too little audio (a microphone that stayed
     * silent) is reported as E-1002; otherwise the caller is told the recording is ready.
     */
    private fun complete(gen: Int, collected: ArrayList<Short>) {
        var finished: (() -> Unit)? = null
        var failed: ((String) -> Unit)? = null
        synchronized(lock) {
            if (gen != generation) return
            generation++
            captureJob?.cancel()
            captureJob = null
            val arr = collected.toShortArray()
            finished = finishedHandler
            failed = errorHandler
            finishedHandler = null
            errorHandler = null
            samples = if (arr.size >= MIN_USABLE_SAMPLES) arr else null
            releaseRecordLocked()
        }
        if (samples == null) failed?.invoke(E_CAPTURE_FAILED) else finished?.invoke()
    }

    private fun fail(gen: Int, code: String) {
        var handler: ((String) -> Unit)? = null
        synchronized(lock) {
            if (gen != generation) return
            generation++
            captureJob?.cancel()
            captureJob = null
            samples = null
            handler = errorHandler
            errorHandler = null
            finishedHandler = null
            releaseRecordLocked()
        }
        handler?.invoke(code)
    }

    /**
     * Returns an in-memory handle, or null when the capture produced no usable audio
     * (which the caller treats as E-1002). Safe to call at any time.
     */
    fun stop(): AudioHandle? {
        var arr: ShortArray? = null
        synchronized(lock) {
            arr = samples
            cancelLocked()
        }
        val kept = arr ?: return null
        return if (kept.isNotEmpty()) AudioHandle(kept) else null
    }

    /** Abort path (incoming call / consent revoked): discard buffer immediately. */
    fun abort() {
        synchronized(lock) { cancelLocked() }
    }

    private fun cancelLocked() {
        generation++
        captureJob?.cancel()
        captureJob = null
        samples = null
        errorHandler = null
        finishedHandler = null
        releaseRecordLocked()
    }

    private fun releaseRecordLocked() {
        val rec = record ?: return
        record = null
        try {
            if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) rec.stop()
        } catch (_: Exception) { /* E-1002 only, no audio data */ }
        try { rec.release() } catch (_: Exception) { /* no-op */ }
    }
}

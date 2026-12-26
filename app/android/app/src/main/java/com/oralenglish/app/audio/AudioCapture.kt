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
    }

    var requestPermission: (() -> Unit)? = null
    /** Normalized 0..1 RMS level for the on-device waveform indicator; never persisted. */
    var levelListener: ((Float) -> Unit)? = null

    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private var record: AudioRecord? = null
    private var samples: ShortArray? = null
    private var captureJob: Job? = null
    private var errorHandler: ((String) -> Unit)? = null

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun start(onError: (String) -> Unit) {
        if (!hasPermission()) {
            requestPermission?.invoke()
            onError(E_PERMISSION_DENIED)
            return
        }
        errorHandler = onError
        releaseRecord()
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val bufSize = maxOf(minBuf, SAMPLE_RATE * 2)
        val rec = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufSize
            )
        } catch (_: Exception) {
            onError(E_CAPTURE_FAILED)
            return
        }
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            onError(E_CAPTURE_FAILED)
            return
        }
        record = rec
        val collected = ArrayList<Short>(SAMPLE_RATE * MAX_DURATION_SEC)
        samples = null
        val chunk = ShortArray(bufSize / 2)
        try {
            rec.startRecording()
        } catch (_: Exception) {
            rec.release()
            record = null
            onError(E_CAPTURE_FAILED)
            return
        }
        captureJob = scope.launch {
            val maxSamples = SAMPLE_RATE * MAX_DURATION_SEC
            while (isActive && collected.size < maxSamples) {
                val read = rec.read(chunk, 0, chunk.size)
                if (read <= 0) {
                    if (read < 0) errorHandler?.invoke(E_CAPTURE_FAILED)
                    break
                }
                var sq = 0.0
                for (i in 0 until read) {
                    val v = chunk[i].toDouble() / 32768.0
                    sq += v * v
                    collected.add(chunk[i])
                }
                val rms = kotlin.math.sqrt(sq / read)
                levelListener?.invoke((rms * 6.0).coerceIn(0.0, 1.0).toFloat())
            }
            samples = collected.toShortArray()
            releaseRecord()
        }
    }

    /** Returns an in-memory handle or null if capture never produced samples. */
    fun stop(): AudioHandle? {
        captureJob?.cancel()
        captureJob = null
        releaseRecord()
        val arr = samples
        samples = null
        return if (arr == null || arr.isEmpty()) null else AudioHandle(arr)
    }

    /** Abort path (incoming call / consent revoked): discard buffer immediately. */
    fun abort() {
        captureJob?.cancel()
        captureJob = null
        samples = null
        errorHandler = null
        releaseRecord()
    }

    private fun releaseRecord() {
        try {
            if (record?.recordingState == AudioRecord.RECORDSTATE_RECORDING) record?.stop()
        } catch (_: Exception) { /* SafeLog: E-1002 only, no audio data */ }
        try { record?.release() } catch (_: Exception) { /* no-op */ }
        record = null
    }
}

package com.oralenglish.app.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log

/**
 * Plays the bundled AI-synthesized demo clips as raw PCM through AudioTrack.
 *
 * The clips are 16 kHz mono PCM16 WAV files, so no decoder is involved: playback does not depend
 * on the device media codec service (absent on some emulators) and nothing is written to disk.
 */
class AudioPlayer {
    private var track: AudioTrack? = null
    private var thread: Thread? = null
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    /**
     * Starts playback of PCM16 mono samples. Returns false when the device refused the stream.
     *
     * Whole-clip (static) playback is tried first because it starts with the least delay. Devices
     * that refuse a static track of this size get a streamed playback instead, so one unsupported
     * mode on a phone never silences the demo audio. The log states the mode, the outcome and the
     * platform's own reason; it never contains audio.
     */
    fun playPcm(
        samples: ShortArray,
        sampleRate: Int,
        tag: String,
        onComplete: () -> Unit = {},
        onError: (String) -> Unit = {}
    ): Boolean {
        stop()
        if (samples.isEmpty()) {
            Log.w(TAG, "refused id=$tag reason=empty_clip")
            onError("E-2001")
            return false
        }
        val outcome = runCatching { startStatic(samples, sampleRate, tag, onComplete) }
            .recoverCatching { e -> startStreamed(samples, sampleRate, tag, onComplete, e) }
        return outcome.fold(
            onSuccess = { true },
            onFailure = { e ->
                Log.w(TAG, "refused id=$tag reason=${e.javaClass.simpleName}:${e.message}")
                onError("E-2001")
                false
            }
        )
    }

    private fun attributes() = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private fun format(sampleRate: Int) = AudioFormat.Builder()
        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
        .setSampleRate(sampleRate)
        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
        .build()

    private fun startStatic(
        samples: ShortArray, sampleRate: Int, tag: String, onComplete: () -> Unit
    ) {
        val t = AudioTrack.Builder()
            .setAudioAttributes(attributes())
            .setAudioFormat(format(sampleRate))
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(samples.size * 2)
            .build()
        try {
            check(t.state == AudioTrack.STATE_INITIALIZED) { "static track not initialised (state ${t.state})" }
            val written = t.write(samples, 0, samples.size)
            check(written == samples.size) { "static write short: $written of ${samples.size}" }
            t.setNotificationMarkerPosition(samples.size)
            t.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
                override fun onMarkerReached(tt: AudioTrack) {
                    stop()
                    onComplete()
                }
                override fun onPeriodicNotification(tt: AudioTrack) = Unit
            })
            track = t
            t.play()
            Log.i(TAG, "playing id=$tag mode=static samples=${samples.size} rate=$sampleRate")
        } catch (e: Exception) {
            runCatching { t.release() }
            throw e
        }
    }

    /** Fallback: pushes the clip to the speaker in small blocks from a background thread. */
    private fun startStreamed(
        samples: ShortArray, sampleRate: Int, tag: String, onComplete: () -> Unit, cause: Throwable
    ) {
        val minBytes = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        check(minBytes > 0) { "no output route (min buffer $minBytes)" }
        val t = AudioTrack.Builder()
            .setAudioAttributes(attributes())
            .setAudioFormat(format(sampleRate))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(maxOf(minBytes * 4, 4096))
            .build()
        try {
            check(t.state == AudioTrack.STATE_INITIALIZED) { "stream track not initialised (state ${t.state})" }
            track = t
            t.play()
            Log.i(TAG, "playing id=$tag mode=stream samples=${samples.size} rate=$sampleRate fallback_from=${cause.message}")
            thread = Thread {
                try {
                    var offset = 0
                    while (offset < samples.size && track === t) {
                        val n = t.write(samples, offset, samples.size - offset, AudioTrack.WRITE_BLOCKING)
                        if (n <= 0) break
                        offset += n
                    }
                    // Wait for the last block to leave the speaker buffer before reporting the end.
                    var waited = 0
                    while (track === t && t.playbackHeadPosition < samples.size && waited < 10_000) {
                        Thread.sleep(40); waited += 40
                    }
                    if (track === t) {
                        mainHandler.post { if (track === t) { stop(); onComplete() } }
                    }
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                } catch (e: Exception) {
                    Log.w(TAG, "stream stopped id=$tag reason=${e.javaClass.simpleName}")
                }
            }.apply { name = "demo-audio"; start() }
        } catch (e: Exception) {
            runCatching { t.release() }
            throw e
        }
    }

    fun stop() {
        val th = thread
        thread = null
        th?.interrupt()
        val t = track ?: return
        track = null
        try {
            t.pause()
            t.flush()
        } catch (_: Exception) { /* not started yet */ }
        try {
            t.release()
        } catch (_: Exception) { /* no-op */ }
    }

    fun release() = stop()

    private companion object {
        const val TAG = "OralEnglish/Audio"
    }
}

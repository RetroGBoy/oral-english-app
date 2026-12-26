package com.oralenglish.app.audio

import android.content.Context
import android.media.MediaPlayer

/**
 * Plays bundled AI-synthesized demo audio directly from the APK AssetFileDescriptor.
 * No temporary file extraction, no cache write, no network stream.
 */
class AudioPlayer(private val context: Context) {
    private var player: MediaPlayer? = null

    fun playAsset(
        assetPath: String,
        onComplete: () -> Unit = {},
        onError: (String) -> Unit = {}
    ): Boolean {
        stop()
        return try {
            val afd = context.assets.openFd(assetPath)
            val mp = MediaPlayer()
            mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            afd.close()
            mp.setOnCompletionListener { onComplete() }
            mp.setOnErrorListener { _, _, _ ->
                onError("E-2001")
                true
            }
            mp.prepare()
            mp.start()
            player = mp
            true
        } catch (_: Exception) {
            onError("E-2001")
            false
        }
    }

    fun stop() {
        try {
            player?.stop()
        } catch (_: Exception) { /* no-op */ }
        try {
            player?.release()
        } catch (_: Exception) { /* no-op */ }
        player = null
    }

    fun release() = stop()
}

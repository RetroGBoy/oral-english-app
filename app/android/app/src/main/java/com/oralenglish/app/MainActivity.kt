package com.oralenglish.app

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.oralenglish.app.ui.AppShell

class MainActivity : ComponentActivity() {
    private val requestMic = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Permission result is re-checked by AudioCapture on next capture attempt. */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as OralEnglishApp
        app.audioCapture.requestPermission = { requestMic.launch(Manifest.permission.RECORD_AUDIO) }
        setContent {
            MaterialTheme {
                Surface { AppShell(app) }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        (application as OralEnglishApp).audioPlayer.release()
    }
}

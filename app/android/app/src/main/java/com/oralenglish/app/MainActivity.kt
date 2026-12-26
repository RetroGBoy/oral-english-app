package com.oralenglish.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.oralenglish.app.ui.SessionScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as OralEnglishApp
        setContent {
            MaterialTheme {
                Column(Modifier.padding(20.dp)) {
                    Text("OralEnglish · W1 Android", style = MaterialTheme.typography.headlineSmall)
                    SessionScreen(
                        localDb = app.localDb,
                        syncWhitelist = app.syncWhitelist
                    )
                }
            }
        }
    }
}

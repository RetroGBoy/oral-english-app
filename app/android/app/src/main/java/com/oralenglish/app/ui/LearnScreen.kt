package com.oralenglish.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.oralenglish.app.OralEnglishApp
import com.oralenglish.app.data.ChunkItem

/**
 * REQ-01: English refers directly to the scene; Chinese gloss appears only after tap.
 * REQ-03: Demo audio carries explicit AI synthetic dual-label.
 */
@Composable
fun LearnScreen(
    app: OralEnglishApp,
    onStartTask: (taskId: String, prompt: String) -> Unit
) {
    var domain by remember { mutableStateOf("all") }
    var cefr by remember { mutableStateOf("all") }
    val domains = listOf("all") + app.contentPack.chunks.map { it.domain }.distinct().sorted()
    val cefrs = listOf("all", "A1", "A2", "B1", "B2")
    val items = app.contentPack.chunks.filter {
        (domain == "all" || it.domain == domain) && (cefr == "all" || it.cefrRef == cefr)
    }

    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Text("内容与示范音", style = MaterialTheme.typography.headlineSmall)
        Text("先看英文与情境，想确认意思时再点开释义",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            domains.take(5).forEach { d ->
                FilterChip(selected = domain == d, onClick = { domain = d }, label = { Text(d) })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            cefrs.forEach { c ->
                FilterChip(selected = cefr == c, onClick = { cefr = c }, label = { Text(c) })
            }
        }
        Spacer(Modifier.height(10.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(items, key = { it.id }) { chunk ->
                ChunkCard(app = app, chunk = chunk, onStartTask = onStartTask)
            }
        }
    }
}

@Composable
private fun ChunkCard(
    app: OralEnglishApp,
    chunk: ChunkItem,
    onStartTask: (taskId: String, prompt: String) -> Unit
) {
    var showGloss by remember { mutableStateOf(false) }
    var showOrigin by remember { mutableStateOf(false) }
    val audioId = "aud_" + chunk.id
    val audioMeta = app.contentPack.audio[audioId]

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(chunk.en, style = MaterialTheme.typography.titleMedium)
            Text("${chunk.domain} · ${chunk.cefrRef} · ${chunk.pos}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { showGloss = !showGloss }) {
                    Text(if (showGloss) "收起中文释义" else "点选查看中文释义")
                }
                if (audioMeta != null) {
                    TextButton(onClick = {
                        app.audioPlayer.playAsset(audioMeta.wavPath, onError = { /* E-2001 shown by shell */ })
                    }) { Text("▶ 播放示范音") }
                }
            }
            // REQ-01: zh_tap_only is rendered ONLY when showGloss is true.
            if (showGloss) {
                Text("点选释义：${chunk.zhTapOnly}", style = MaterialTheme.typography.bodyMedium)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onStartTask(chunk.id, chunk.en) }) { Text("开始说") }
                OutlinedButton(onClick = { showOrigin = !showOrigin }) { Text("溯源") }
            }
            if (showOrigin) {
                Text(
                    "origin=self_authored · source_id=${chunk.sourceId} · license=${chunk.license} · " +
                        "review_status=${chunk.reviewStatus} · ai_generated_flag=${chunk.aiGeneratedFlag}",
                    style = MaterialTheme.typography.bodySmall
                )
                audioMeta?.let {
                    Text(
                        "${it.explicitLabel} · model_id=${it.modelId} · license_id=${it.licenseId}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

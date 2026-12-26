package com.oralenglish.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.oralenglish.app.OralEnglishApp
import com.oralenglish.app.engine.SessionState

/**
 * REQ-04: real on-device listen -> speak -> local compare -> evidence-bound feedback loop.
 * REQ-05: intelligibility band and hint level only; never displays ASR裸分 or percentages.
 */
@Composable
fun SessionScreen(
    app: OralEnglishApp,
    taskId: String,
    prompt: String,
    onClose: () -> Unit
) {
    val controller = app.sessionController
    val uiState by controller.ui.collectAsState()
    val audioMeta = app.contentPack.audio["aud_$taskId"]

    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("口语练习", style = MaterialTheme.typography.headlineSmall)
        Text(prompt, style = MaterialTheme.typography.titleMedium)
        Text("状态：${uiState.state} · ${uiState.statusMessage}", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)

        if (audioMeta != null) {
            TextButton(onClick = {
                app.audioPlayer.playAsset(audioMeta.wavPath)
            }) { Text("▶ 听示范音（${audioMeta.explicitLabel}）") }
        }

        when (uiState.state) {
            SessionState.IDLE -> {
                Button(onClick = { controller.startTask(taskId, prompt) }, Modifier.fillMaxWidth()) {
                    Text("开始练习")
                }
            }
            SessionState.PREPARE -> {
                Text("准备倒计时：${uiState.prepSecondsLeft} 秒", style = MaterialTheme.typography.titleMedium)
                Button(onClick = { controller.enterCapture() }, Modifier.fillMaxWidth()) { Text("直接开始说") }
                OutlinedButton(onClick = { controller.abort(); onClose() }, Modifier.fillMaxWidth()) { Text("取消") }
            }
            SessionState.CAPTURE -> {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text("● 录音中 · 最多 10 秒")
                        Text("音频仅驻留内存，不保存文件、不上传",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Button(onClick = { controller.finishCapture() }, Modifier.fillMaxWidth()) { Text("结束并本机分析") }
                OutlinedButton(onClick = { controller.abort(); onClose() }, Modifier.fillMaxWidth()) { Text("安全取消") }
            }
            SessionState.ON_DEVICE_EVAL -> {
                Text("正在本机比对节奏与能量特征…", style = MaterialTheme.typography.bodyLarge)
            }
            SessionState.FEEDBACK -> {
                val result = uiState.evalResult
                val feedback = uiState.feedback
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("可理解度分档：${result?.intelligibility ?: "-"} / 4",
                            style = MaterialTheme.typography.titleMedium)
                        Text("提示层级：${result?.hintLevel ?: "-"} / 5（可理解度分档与提示，非识别百分比得分）",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (feedback != null) {
                            Spacer(Modifier.height(4.dp))
                            Text(feedback.text, style = MaterialTheme.typography.bodyLarge)
                            Text("下一步：${feedback.nextStep}", style = MaterialTheme.typography.bodyMedium)
                            Text("证据 ${feedback.evidenceId} · ${feedback.ruleId} · ${feedback.toneTier}/${feedback.intensity}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { controller.retryRepair() }, Modifier.weight(1f)) { Text("再试一次") }
                    Button(onClick = { controller.complete() }, Modifier.weight(1f)) { Text("完成") }
                }
            }
            SessionState.DEGRADED -> {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("本机识别受限：仅自评与原音对比，不会转云端", style = MaterialTheme.typography.bodyLarge)
                        Text("自评 1–5：${uiState.selfRating}", style = MaterialTheme.typography.bodyMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            (1..5).forEach { r ->
                                TextButton(onClick = { controller.setSelfRating(r) }) { Text("$r") }
                            }
                        }
                    }
                }
                Button(onClick = { controller.complete() }, Modifier.fillMaxWidth()) { Text("完成并记录自评") }
            }
            SessionState.REPAIR_RETRY -> {
                Text("修复重试：用刚才的提示再录一次", style = MaterialTheme.typography.bodyLarge)
            }
            SessionState.SUMMARY, SessionState.ABORTED -> {
                Text(uiState.statusMessage, style = MaterialTheme.typography.bodyLarge)
                Button(onClick = onClose, Modifier.fillMaxWidth()) { Text("返回") }
            }
        }
    }
}

package com.oralenglish.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oralenglish.app.OralEnglishApp
import com.oralenglish.app.engine.SessionState

@Composable
fun SessionScreen(
    app: OralEnglishApp,
    taskId: String,
    prompt: String,
    onClose: () -> Unit
) {
    val ui by app.sessionController.ui.collectAsStateWithLifecycle()
    val levels = remember { mutableStateListOf<Float>() }
    var prepared by remember { mutableStateOf(false) }
    val refAudio = app.contentPack.audio["aud_$taskId"]

    DisposableEffect(Unit) {
        app.audioCapture.levelListener = { lv -> levels.add(lv); if (levels.size > 80) levels.removeAt(0) }
        onDispose {
            app.audioCapture.levelListener = null
            app.audioPlayer.stop()
            if (ui.state == SessionState.CAPTURE || ui.state == SessionState.ON_DEVICE_EVAL) {
                app.sessionController.abort()
            }
        }
    }
    LaunchedEffect(Unit) {
        if (!prepared) {
            prepared = true
            app.sessionController.startTask(taskId, prompt, prepSeconds = 5)
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.IconButton(onClick = {
                app.sessionController.abort()
                onClose()
            }) { Icon(Icons.Filled.ArrowBack, contentDescription = "退出本次练习") }
            Text("口语练习", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            EvidencePill("本机处理", EvidenceTone.SAFE)
        }

        SoftCard(tonal = true) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                EvidencePill("可理解度优先", EvidenceTone.ACCENT)
                if (refAudio != null) EvidencePill("AI 合成示范音")
            }
            Text(prompt, style = MaterialTheme.typography.titleMedium)
            if (refAudio != null) {
                SecondaryAction("听一遍示范音", onClick = { app.audioPlayer.playAsset(refAudio.wavPath) })
            }
        }

        when (ui.state) {
            SessionState.PREPARE -> {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    CircleProgress(ui.prepSecondsLeft, 5, "准备开口")
                    Text(ui.statusMessage, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                SecondaryAction("跳过准备，立即开始", onClick = { app.sessionController.enterCapture() })
            }
            SessionState.CAPTURE -> {
                WaveformBars(levels.toList(), active = true)
                Text("录音中 · 最长 10 秒 · 电平提示：${((levels.lastOrNull() ?: 0f) * 100).toInt()} / 100",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                PrimaryAction("结束录音", onClick = { app.sessionController.finishCapture() }, icon = Icons.Filled.Check)
                SecondaryAction("安全取消（不保存录音）", onClick = {
                    app.sessionController.abort()
                    onClose()
                })
            }
            SessionState.ON_DEVICE_EVAL -> {
                WaveformBars(levels.toList(), active = false)
                Text("本机分析中…", style = MaterialTheme.typography.titleSmall)
                Text("只比对时长、节奏与频谱特征，不生成转写，不联网", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SessionState.FEEDBACK -> {
                val result = ui.evalResult
                val feedback = ui.feedback
                SoftCard {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        EvidencePill("可理解度分档 ${result?.intelligibility ?: "-"} / 4", EvidenceTone.ACCENT)
                        EvidencePill("提示层级 ${result?.hintLevel ?: "-"} / 5")
                        if (feedback != null) EvidencePill("${feedback.toneTier} · ${feedback.intensity}", EvidenceTone.WARM)
                    }
                    if (feedback != null) {
                        Text(feedback.text, style = MaterialTheme.typography.titleSmall)
                        Text("下一步：${feedback.nextStep}", style = MaterialTheme.typography.bodyMedium)
                        Text("证据：${feedback.evidenceId} · ${result?.diagnosis ?: ""}",
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                PrimaryAction("再试一次", onClick = { app.sessionController.retryRepair() }, icon = Icons.Filled.Refresh)
                SecondaryAction("完成并记入本机进度", onClick = { app.sessionController.complete() })
            }
            SessionState.REPAIR_RETRY -> {
                Text("再试一次：把刚才的提示用上", style = MaterialTheme.typography.titleSmall)
            }
            SessionState.DEGRADED -> {
                SoftCard {
                    Text("本机识别受限：仅提供自评与原音对比，不会转云端", style = MaterialTheme.typography.titleSmall)
                    Text("错误码：${ui.errorCode ?: "E-1003"}", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (refAudio != null) {
                        SecondaryAction("回放原音", onClick = { app.audioPlayer.playAsset(refAudio.wavPath) })
                    }
                    Text("自评感受（1–5）", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (1..5).forEach { n ->
                            FilterChip(selected = ui.selfRating == n, onClick = { app.sessionController.setSelfRating(n) },
                                label = { Text("$n") })
                        }
                    }
                }
                PrimaryAction("按自评完成", onClick = { app.sessionController.complete() }, icon = Icons.Filled.Check)
            }
            SessionState.SUMMARY -> {
                // Every attempt ends with evidence-bound closure before the learner leaves the screen.
                val result = ui.evalResult
                SoftCard(tonal = true) {
                    Text("本次练习已记入本机进度", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (result != null) "可理解度分档 ${result.intelligibility} / 4 · 提示层级 ${result.hintLevel} / 5"
                        else "本次按你的自评 ${ui.selfRating} / 5 记录，示范音仍可回放对比",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text("录音已从内存释放：未保存、未上传。",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("下一步：${ui.feedback?.nextStep ?: "听一遍示范音，对照它的节奏再复述一次。"}",
                        style = MaterialTheme.typography.bodyMedium)
                }
                PrimaryAction("完成并返回", onClick = onClose, icon = Icons.Filled.Check)
            }
            SessionState.ABORTED, SessionState.IDLE -> {
                Text(ui.statusMessage, style = MaterialTheme.typography.bodyMedium)
                PrimaryAction("返回", onClick = onClose, icon = Icons.Filled.PlayArrow)
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

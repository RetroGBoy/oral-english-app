package com.oralenglish.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oralenglish.app.OralEnglishApp
import com.oralenglish.app.engine.SessionState

@Composable
fun SessionScreen(
    app: OralEnglishApp,
    taskId: String,
    /** Sentence to repeat, or null when the learner speaks freely. */
    targetText: String?,
    instruction: String,
    referenceAssetId: String?,
    onClose: () -> Unit
) {
    val ui by app.sessionController.ui.collectAsStateWithLifecycle()
    val levels = remember { mutableStateListOf<Float>() }
    var prepared by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    val hasDemo = referenceAssetId != null &&
        !runCatching { app.contentRepository.isCorrupt(referenceAssetId, app.contentPack) }.getOrDefault(true) &&
        app.contentPack.audio.containsKey(referenceAssetId)

    fun playDemo() {
        app.sessionController.noteHelp()
        app.playDemo(referenceAssetId, onUnavailable = { notice = "这条内容没有可用的示范音" })
    }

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
            app.sessionController.startTask(taskId, targetText, referenceAssetId)
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = DesignTokens.Space4, vertical = DesignTokens.Space4),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Space3)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.IconButton(onClick = {
                app.sessionController.abort()
                onClose()
            }) { Icon(Icons.Filled.ArrowBack, contentDescription = "退出本次练习") }
            VisualHammer(MaterialTheme.colorScheme.primary, DesignTokens.Space4)
            Spacer(Modifier.width(DesignTokens.Space2))
            Text("口语练习", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        }

        if (ui.isRepeat) {
            HeroCard {
                Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space1)) {
                    EvidencePill("跟读这句", EvidenceTone.ACCENT)
                }
                Text(targetText.orEmpty(), style = MaterialTheme.typography.headlineSmall)
                if (hasDemo) {
                    SecondaryAction("听一遍示范音", onClick = { playDemo() })
                }
            }
        } else {
            HeroCard {
                EvidencePill("自由表达", EvidenceTone.ACCENT)
                Text("按下面的要求，用自己的话说 10 秒以内", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(instruction, style = MaterialTheme.typography.headlineSmall)
            }
        }
        if (notice.isNotBlank()) {
            Text(notice, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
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
                Text("录音中 · 最长 10 秒",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                PrimaryAction("结束录音", onClick = { app.sessionController.finishCapture() }, icon = Icons.Filled.Check)
                SecondaryAction("取消", onClick = {
                    app.sessionController.abort()
                    onClose()
                })
            }
            SessionState.ON_DEVICE_EVAL -> {
                WaveformBars(levels.toList(), active = false)
                Text("正在听你的声音…", style = MaterialTheme.typography.titleSmall)
                Text("稍等一下，马上给你反馈",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SessionState.FEEDBACK -> {
                val result = ui.evalResult
                val feedback = ui.feedback
                SoftCard(accent = true) {
                    Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space1)) {
                        if (result?.intelligibility != null) {
                            EvidencePill("分档 ${result.intelligibility} / 4", EvidenceTone.ACCENT)
                        }
                    }
                    if (feedback != null) {
                        Text(feedback.text, style = MaterialTheme.typography.titleMedium)
                        Text("下一步：${feedback.nextStep}", style = MaterialTheme.typography.bodyMedium)
                    }
                    // What is shown are target words only; the recognized sentence is never displayed.
                    if (!ui.isRepeat && result?.heardWordCount != null) {
                        Text(
                            "这一轮能听出 ${result.heardWordCount} 个词 · 约 ${result.wordsPerMinute} 词/分钟",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (result != null && result.missingWords.isNotEmpty()) {
                        val confused = result.heardInstead?.let { "，听起来像「$it」" } ?: ""
                        Text("没说清的词：${result.missingWords.joinToString("、")}$confused",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                PrimaryAction("再试一次", onClick = { app.sessionController.retryRepair() }, icon = Icons.Filled.Refresh)
                SecondaryAction("完成本次练习", onClick = { app.sessionController.complete() })
            }
            SessionState.REPAIR_RETRY -> {
                Text("再试一次：把刚才的提示用上", style = MaterialTheme.typography.titleSmall)
            }
            SessionState.DEGRADED -> {
                SoftCard(accent = true) {
                    Text("这次没能听清，先自己评一下，再对照示范音练一遍", style = MaterialTheme.typography.titleSmall)
                    if (hasDemo) {
                        SecondaryAction("回放示范音", onClick = { playDemo() })
                    }
                    Text("自评感受（1–5）", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space2)) {
                        (1..5).forEach { n ->
                            FilterChip(selected = ui.selfRating == n, onClick = { app.sessionController.setSelfRating(n) },
                                label = { Text("$n") })
                        }
                    }
                }
                PrimaryAction("按自评完成", onClick = { app.sessionController.complete() }, icon = Icons.Filled.Check)
            }
            SessionState.SUMMARY -> {
                val result = ui.evalResult
                HeroCard {
                    Text("本次练习已完成", style = MaterialTheme.typography.titleLarge)
                    ui.feedback?.let { fb ->
                        Text(fb.text, style = MaterialTheme.typography.titleSmall)
                    }
                    Text(
                        if (result != null && ui.isRepeat) "分档 ${result.intelligibility} / 4"
                        else if (result != null) "这一轮听出 ${result.heardWordCount ?: 0} 个词"
                        else "本次按你的自评 ${ui.selfRating} / 5 记录" + if (hasDemo) "，示范音仍可回放对比" else "",
                        style = MaterialTheme.typography.bodyMedium
                    )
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
        Spacer(Modifier.height(DesignTokens.Space4))
    }
}

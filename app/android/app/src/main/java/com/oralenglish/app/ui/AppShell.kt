package com.oralenglish.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.oralenglish.app.OralEnglishApp

private val TABS = listOf("今日", "内容", "测评", "成果", "设置")

@Composable
fun AppShell(app: OralEnglishApp) {
    var tab by remember { mutableStateOf(0) }
    var showSession by remember { mutableStateOf(false) }
    var activeTaskId by remember { mutableStateOf("ck_001") }
    var activePrompt by remember { mutableStateOf("Ask for directions") }

    if (!app.ageGateDone) {
        AgeGateScreen(onSelect = { tier ->
            app.minorMode = tier != "ADULT"
            app.childSensitive = tier == "CHILD_SENSITIVE"
            app.ageGateDone = true
        })
        return
    }
    if (app.consentVersion.isEmpty() && !app.readOnlyMode) {
        ConsentScreen(
            onAccept = {
                app.consentVersion = "v1.0"
                app.readOnlyMode = false
                app.localDb.localUserId()
            },
            onReadOnly = {
                app.readOnlyMode = true
                tab = 1
            }
        )
        return
    }
    if (app.readOnlyMode) {
        Column(Modifier.fillMaxSize()) {
            androidx.compose.foundation.layout.Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                Text("仅浏览内容模式 · 未创建本机身份记录", modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = {
                    app.consentVersion = "v1.0"
                    app.readOnlyMode = false
                    app.localDb.localUserId()
                }) { Text("同意并开启训练") }
            }
            LearnScreen(app = app, onStartTask = { _, _ -> /* read-only: no training */ })
        }
        return
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                TABS.forEachIndexed { index, label ->
                    NavigationBarItem(
                        selected = tab == index,
                        onClick = { tab = index },
                        label = { Text(label) },
                        icon = { Text(if (tab == index) "●" else "○") }
                    )
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            app.contentErrorCode?.let { code ->
                Box(
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer)
                        .padding(12.dp)
                ) {
                    Text("$code：内容包校验未通过，已回退到上一可用版本", color = MaterialTheme.colorScheme.onErrorContainer)
                }
            }
            when (tab) {
                0 -> TodayScreen(
                    app = app,
                    onStartTask = { id, prompt ->
                        activeTaskId = id
                        activePrompt = prompt
                        showSession = true
                    },
                    onOpenContent = { tab = 1 }
                )
                1 -> LearnScreen(
                    app = app,
                    onStartTask = { id, prompt ->
                        activeTaskId = id
                        activePrompt = prompt
                        showSession = true
                    }
                )
                2 -> AssessmentScreen(app = app, onStartTask = { id, prompt ->
                    activeTaskId = id
                    activePrompt = prompt
                    showSession = true
                })
                3 -> ProgressScreen(app = app)
                4 -> SettingsScreen(app = app)
            }
        }
    }

    if (showSession) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
            SessionScreen(
                app = app,
                taskId = activeTaskId,
                prompt = activePrompt,
                onClose = { showSession = false }
            )
        }
    }
}

@Composable
private fun ConsentScreen(onAccept: () -> Unit, onReadOnly: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("我们如何在本机保护您的声音", style = MaterialTheme.typography.headlineSmall)
        Text(
            "录音、声纹、转写与逐题明细只在手机本机处理，不上传。本机加密保存进度；" +
                "若您主动开启账号同步，仅上传 8 项成绩/进度快照。",
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            "本机字段：随机 local_user_id、复习状态、可理解度分档、投入度事件与反馈证据。" +
                "您可在设置页导出或一键删除全部本机数据。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(onClick = onAccept, Modifier.fillMaxWidth()) { Text("同意并继续") }
        TextButton(onClick = onReadOnly, Modifier.fillMaxWidth()) { Text("仅浏览内容") }
    }
}

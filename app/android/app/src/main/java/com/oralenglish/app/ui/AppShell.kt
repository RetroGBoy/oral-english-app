package com.oralenglish.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.unit.dp
import com.oralenglish.app.OralEnglishApp
import com.oralenglish.app.engine.SessionState

private val TABS = listOf("今日", "内容", "测评", "成果", "设置")

@Composable
fun AppShell(app: OralEnglishApp) {
    // Subscribe to persisted-setting changes so gate/consent/toggle edits redraw the UI.
    @Suppress("UNUSED_VARIABLE") val settingsRevision = app.settingsRevision
    var tab by remember { mutableStateOf(0) }
    var showSession by remember { mutableStateOf(false) }
    var showPairs by remember { mutableStateOf(false) }
    var pairInitialId by remember { mutableStateOf<String?>(null) }
    var activeTaskId by remember { mutableStateOf("ck1_001") }
    var activePrompt by remember { mutableStateOf("Excuse me, where is the nearest station?") }

    fun openTask(id: String, prompt: String) {
        activeTaskId = id
        activePrompt = prompt
        showSession = true
    }
    fun openPairs(pairId: String? = null) {
        pairInitialId = pairId
        showPairs = true
    }

    BackHandler(enabled = showSession || showPairs) {
        if (showSession && (app.sessionController.ui.value.state == SessionState.CAPTURE ||
                    app.sessionController.ui.value.state == SessionState.ON_DEVICE_EVAL)) {
            app.sessionController.abort()
        }
        showSession = false
        showPairs = false
    }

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
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("仅浏览内容模式 · 未创建本机身份记录", modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = {
                    app.consentVersion = "v1.0"
                    app.readOnlyMode = false
                    app.localDb.localUserId()
                }) { Text("同意并开启训练") }
            }
            LearnScreen(app = app, onStartTask = { _, _ -> /* read-only browsing only */ })
        }
        return
    }

    Scaffold(
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                TABS.forEachIndexed { index, label ->
                    NavigationBarItem(
                        selected = tab == index,
                        onClick = { tab = index },
                        label = { Text(label) },
                        icon = TabGlyph(index, tab == index)
                    )
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(padding)) {
            app.contentErrorCode?.let { code ->
                Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer).padding(12.dp)) {
                    Text("$code：内容包校验未通过，已自动回退到上一可用版本",
                        color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodySmall)
                }
            }
            when (tab) {
                0 -> TodayScreen(app = app, onStartTask = ::openTask,
                    onOpenContent = { tab = 1 }, onOpenMinimalPairs = { openPairs() })
                1 -> LearnScreen(app = app, onStartTask = ::openTask, onOpenMinimalPairs = { openPairs(it) })
                2 -> AssessmentScreen(app = app, onStartTask = ::openTask, onOpenMinimalPairs = { openPairs() })
                3 -> ProgressScreen(app = app)
                4 -> SettingsScreen(app = app)
            }
        }
    }

    if (showSession) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            SessionScreen(app = app, taskId = activeTaskId, prompt = activePrompt,
                onClose = { showSession = false })
        }
    }
    if (showPairs) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            MinimalPairScreen(app = app, initialPairId = pairInitialId, onClose = { showPairs = false })
        }
    }
}

@Composable
private fun ConsentScreen(onAccept: () -> Unit, onReadOnly: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 40.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        GlyphIcon(Glyph.SHIELD, MaterialTheme.colorScheme.primary, 56.dp, contentDescription = "隐私承诺")
        Text("我们如何在本机保护您的声音", style = MaterialTheme.typography.titleLarge)
        SoftCard(tonal = true) {
            Text("录音、声纹、转写与逐题明细只在手机本机处理，不上传。本机加密保存进度；若您主动开启账号同步，仅上传 8 项成绩/进度快照。",
                style = MaterialTheme.typography.bodyMedium)
        }
        SoftCard {
            CheckRow("随机 local_user_id，不读取设备标识符", true)
            CheckRow("音频句柄仅在内存，录音不落盘", true)
            CheckRow("可随时导出或一键删除全部本机数据", true)
        }
        Text("本机字段：随机 local_user_id、复习状态、可理解度分档、投入度事件与反馈证据。",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        PrimaryAction("同意并继续", onClick = onAccept)
        SecondaryAction("仅浏览内容", onClick = onReadOnly)
    }
}

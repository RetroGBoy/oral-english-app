package com.oralenglish.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.oralenglish.app.OralEnglishApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.security.MessageDigest

@Composable
fun SettingsScreen(app: OralEnglishApp) {
    val context = LocalContext.current
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var syncUrl by remember { mutableStateOf(app.syncEndpoint) }
    var syncStatus by remember { mutableStateOf(app.syncStatus) }
    var importMessage by remember { mutableStateOf("") }
    var rollbackMessage by remember { mutableStateOf("") }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) runCatching {
            val payload = JSONObject().apply {
                put("local_user_id", app.localDb.localUserId())
                put("consent_version", app.consentVersion)
                put("session_count", app.localDb.sessionCount())
                put("engagement_event_counts", JSONObject(app.localDb.engagementCounts()))
            }
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(payload.toString(2).toByteArray(Charsets.UTF_8))
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) runCatching {
            val text = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            if (text != null) {
                val check = app.contentVersions.validateImport(text)
                importMessage = if (check.accepted) "已导入" else "无法导入：${check.message}"
            }
        }.onFailure { importMessage = "无法读取文件" }
    }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = DesignTokens.Space4, vertical = DesignTokens.Space2),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Space3)
    ) {
        BrandHeader("设置", "偏好、同步与数据管理")

        SectionTitle("偏好")
        SoftCard {
            SettingToggle(
                "练习鼓励与分享",
                app.effectLayerActive,
                !app.childSensitive && !app.minorMode && app.variant("AB-06") == "A"
            ) { app.effectLayerEnabled = it }
            SettingToggle("匿名体验统计", app.dbxEnabled, !app.childSensitive) { app.dbxEnabled = it }
        }

        SectionTitle("进度同步")
        SoftCard {
            OutlinedTextField(
                value = syncUrl, onValueChange = { syncUrl = it },
                label = { Text("同步服务地址（可选）") }, singleLine = true,
                modifier = Modifier.fillMaxWidth(), shape = androidx.compose.foundation.shape.RoundedCornerShape(DesignTokens.RadiusMd)
            )
            SettingToggle("开启进度同步", app.syncEnabled && !app.childSensitive, !app.childSensitive) { enabled ->
                app.syncEnabled = enabled
                app.syncEndpoint = syncUrl.trim()
                if (enabled && syncUrl.isNotBlank()) {
                    CoroutineScope(Dispatchers.IO).launch {
                        runCatching {
                            val hash = sha256Hex(app.localDb.localUserId() + ":pairing_salt")
                            val link = app.syncClient.pair(syncUrl.trim(), hash)
                            app.localDb.setAccountLink(link.first, link.second)
                            app.syncStatus = "已连接"
                        }.onFailure { app.syncStatus = "连接失败：${it.message}" }
                    }
                } else if (!enabled) {
                    app.syncStatus = "已关闭"
                }
                syncStatus = app.syncStatus
            }
            if (app.localDb.accountLink() != null) {
                Text(syncStatus, style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer)
                Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space2)) {
                    SecondaryAction("立即同步", onClick = {
                        CoroutineScope(Dispatchers.IO).launch {
                            syncStatus = runCatching {
                                enqueueWhitelistedSnapshot(app)
                                val res = app.syncClient.flush(app.syncEndpoint, app.localDb, app.localDb.accountLink()!!.second)
                                if (res.synced > 0) "已同步" else "暂无待同步内容"
                            }.getOrElse { "同步失败：${it.message}" }
                            app.syncStatus = syncStatus
                        }
                    }, fillWidth = false, modifier = Modifier.weight(1f))
                    SecondaryAction("撤回同步", onClick = {
                        CoroutineScope(Dispatchers.IO).launch {
                            syncStatus = runCatching {
                                val token = app.localDb.accountLink()?.second.orEmpty()
                                val ok = app.syncClient.revoke(app.syncEndpoint, app.localDb, token)
                                if (ok) "已撤回" else "已在本机撤回"
                            }.getOrElse { "撤回失败：${it.message}" }
                            app.syncStatus = syncStatus
                        }
                    }, fillWidth = false, modifier = Modifier.weight(1f))
                }
            }
        }

        UpdateSection(app)

        SectionTitle("内容版本")
        SoftCard {
            Text("当前版本 v${app.contentPack.version}", style = MaterialTheme.typography.bodySmall)
            Text(rollbackMessage, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer)
            Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space2)) {
                SecondaryAction("切换上一版本", onClick = {
                    val prev = app.contentVersions.previousVersion()
                    if (prev == null) rollbackMessage = "已是较早版本"
                    else {
                        app.contentVersions.selectVersion(prev)
                        rollbackMessage = "已切换到 v$prev，重启后生效"
                    }
                }, fillWidth = false, modifier = Modifier.weight(1f))
                SecondaryAction("导入内容包", onClick = { importLauncher.launch("application/json") },
                    fillWidth = false, modifier = Modifier.weight(1f))
            }
            if (importMessage.isNotBlank()) Text(importMessage, style = MaterialTheme.typography.labelSmall)
        }

        SectionTitle("数据管理")
        SoftCard {
            SecondaryAction("导出练习数据", onClick = { exportLauncher.launch("oralenglish_export.json") })
            PrimaryAction("删除全部练习数据", onClick = { showDeleteConfirm = true }, icon = Icons.Filled.Delete)
        }
        Spacer(Modifier.height(DesignTokens.Space5))
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("删除全部练习数据？") },
            text = { Text("将清除本机保存的练习记录与进度，并重新开始。此操作不可撤销。") },
            confirmButton = {
                TextButton(onClick = {
                    app.localDb.clearSyncQueue()
                    app.localDb.clearAll()
                    app.ageGateDone = false
                    app.consentVersion = ""
                    app.readOnlyMode = false
                    app.childSensitive = false
                    app.minorMode = false
                    app.syncEnabled = false
                    app.syncEndpoint = ""
                    showDeleteConfirm = false
                }) { Text("确认删除") }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("取消") } }
        )
    }
}

private fun sha256Hex(input: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}

private fun enqueueWhitelistedSnapshot(app: OralEnglishApp) {
    val db = app.localDb
    val link = db.accountLink() ?: return
    val ability = com.oralenglish.app.engine.AbilityEstimator.estimate(
        db.sessionCount(), db.allBands(), db.engagementCounts(), db.feedbackEvidenceCount()
    )
    val engagement = com.oralenglish.app.engine.EngagementAnalyzer(db).evaluate()
    val counts = db.engagementCounts()
    val payload = db.buildWhitelistSnapshot(
        accountIdHash = link.first,
        levelBand = com.oralenglish.app.data.SyncSnapshotBuilder.allowedBand(ability.levelBand),
        levelUncertainty = ability.levelUncertainty,
        dimensionVector = listOf(
            engagement.energy, engagement.interest, engagement.persistence, engagement.emotionalSafety,
            minOf(1.0, db.sessionCount() / 20.0)
        ),
        reviewedCount = db.sessionCount(),
        stableCount = db.dueItems().size,
        activeSessionsBucket = counts["active_review"] ?: 0,
        voluntaryExtraBucket = counts["voluntary_extra"] ?: 0,
        returnAfterFrustration = counts["return_after_frustration"] ?: 0,
        bucket = com.oralenglish.app.data.SyncSnapshotBuilder.hourBucket()
    )
    val validated = app.syncWhitelist.validate(payload)
    db.enqueueSnapshot(JSONObject(validated).toString(), validated["created_at_bucket"] as String)
}

@Composable
internal fun SettingToggle(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(55.dp).padding(vertical = DesignTokens.Space1),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        androidx.compose.material3.Switch(checked = checked, enabled = enabled, onCheckedChange = onChange)
    }
}

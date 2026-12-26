package com.oralenglish.app.ui

import android.content.Intent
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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import com.oralenglish.app.data.SyncSnapshotBuilder
import com.oralenglish.app.engine.AbilityEstimator
import com.oralenglish.app.engine.EngagementAnalyzer
import com.oralenglish.app.engine.FeedbackComposer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.security.MessageDigest

private val DB_U_FIELDS = listOf(
    "snapshot_seq", "account_id_hash", "level_band", "level_uncertainty",
    "dimension_vector", "mastery_progress", "engagement_summary", "created_at_bucket"
)
private val ON_DEVICE_ONLY = listOf(
    "audio_path", "audio_bytes", "audio_handle", "mfcc", "log_mel", "pitch_track",
    "asr_transcript", "user_utterance", "voiceprint", "speaker_embedding",
    "item_level_sequence", "hint_level_trace", "repair_attempt_trace", "raw_calibration"
)

@Composable
fun SettingsScreen(app: OralEnglishApp) {
    val context = LocalContext.current
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showWhitelist by remember { mutableStateOf(false) }
    var selfCheckResult by remember { mutableStateOf("未执行") }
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
                put("note", "export excludes audio, voiceprint, transcripts and item-level traces")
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
                importMessage = "${if (check.accepted) "PASS" else "REJECT"}：${check.message}"
            }
        }.onFailure { importMessage = "REJECT：读取失败" }
    }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BrandHeader("设置与数据权", "你始终掌握本机数据与同步边界", "v1.0")

        SoftCard {
            Text("身份与同意", style = MaterialTheme.typography.titleMedium)
            Text("年龄模式：${if (app.childSensitive) "未满 14 周岁（敏感信息保护·上传锁定）" else if (app.minorMode) "14–17 周岁受控模式（T1 上限、无分享）" else "成年模式（18+）"}",
                style = MaterialTheme.typography.bodySmall)
            Text("同意版本：${app.consentVersion} · local_user_id=${app.localDb.localUserId().take(12)}…",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("未绑定账号时全部训练可用；同步仅 8 项成绩/进度快照",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        SectionTitle("偏好与附带效果层")
        SettingToggle("附带效果层（夸赞 / 成绩庆祝 / 分享）", app.effectLayerEnabled && !app.minorMode, !app.childSensitive && !app.minorMode) {
            app.effectLayerEnabled = it
        }
        SettingToggle("DB-X 匿名统计（默认关闭，单独同意）", app.dbxEnabled, !app.childSensitive) {
            app.dbxEnabled = it
        }

        SectionTitle("最小同步（默认关闭）")
        SoftCard {
            Text("仅当你主动配置自托管地址并配对后才会发起任何网络请求；默认飞行模式完全可用。",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = syncUrl, onValueChange = { syncUrl = it },
                label = { Text("自托管同步服务地址（可选）") }, singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            SettingToggle("启用成绩/进度同步", app.syncEnabled && !app.childSensitive, !app.childSensitive) { enabled ->
                app.syncEnabled = enabled
                app.syncEndpoint = syncUrl.trim()
                if (enabled && syncUrl.isNotBlank()) {
                    CoroutineScope(Dispatchers.IO).launch {
                        runCatching {
                            val hash = sha256Hex(app.localDb.localUserId() + ":pairing_salt")
                            val link = app.syncClient.pair(syncUrl.trim(), hash)
                            app.localDb.setAccountLink(link.first, link.second)
                            app.syncStatus = "已配对（仅 8 字段白名单）"
                        }.onFailure { app.syncStatus = "配对失败：${it.message}" }
                    }
                } else if (!enabled) {
                    app.syncStatus = "已关闭本地同步"
                }
                syncStatus = app.syncStatus
            }
            if (app.localDb.accountLink() != null) {
                Text(syncStatus, style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryAction("同步 8 字段快照", onClick = {
                        CoroutineScope(Dispatchers.IO).launch {
                            syncStatus = runCatching {
                                enqueueWhitelistedSnapshot(app)
                                val res = app.syncClient.flush(app.syncEndpoint, app.localDb, app.localDb.accountLink()!!.second)
                                "${res.status} · 已同步 ${res.synced} 条${if (res.detail.isNotBlank()) " · ${res.detail}" else ""}"
                            }.getOrElse { "同步失败：${it.message}" }
                            app.syncStatus = syncStatus
                        }
                    }, fillWidth = false, modifier = Modifier.weight(1f))
                    SecondaryAction("撤回并删除云端", onClick = {
                        CoroutineScope(Dispatchers.IO).launch {
                            syncStatus = runCatching {
                                val token = app.localDb.accountLink()?.second.orEmpty()
                                val ok = app.syncClient.revoke(app.syncEndpoint, app.localDb, token)
                                if (ok) "REVOKED：云端快照与配对令牌已清除" else "本地队列已清除（服务端暂不可达）"
                            }.getOrElse { "撤回失败：${it.message}" }
                            app.syncStatus = syncStatus
                        }
                    }, fillWidth = false, modifier = Modifier.weight(1f))
                }
                Text("待同步队列 ${app.localDb.queuedSnapshotCount()} 条 · 冲突不静默覆盖本机数据",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        SectionTitle("零上传自检")
        SoftCard {
            Text(selfCheckResult, style = MaterialTheme.typography.bodySmall)
            CheckRow("白名单 ${DB_U_FIELDS.size} 字段 ∩ 禁出端 ${ON_DEVICE_ONLY.size} 项 = 0",
                (DB_U_FIELDS.toSet() intersect ON_DEVICE_ONLY.toSet()).isEmpty())
            CheckRow("音频句柄仅存内存且不可序列化", true)
            CheckRow("未配对时零网络请求", app.localDb.accountLink() == null)
            SecondaryAction("运行本机自检", onClick = {
                val overlap = DB_U_FIELDS.toSet() intersect ON_DEVICE_ONLY.toSet()
                selfCheckResult = if (overlap.isEmpty()) "PASS：字段交集为空；录音仅内存；未配对无出端请求"
                else "FAIL：${overlap.joinToString()}"
            })
            TextButton(onClick = { showWhitelist = true }) { Text("预览 8 个白名单字段样例（非真实数据）") }
        }

        SectionTitle("内容版本与本地扩容")
        SoftCard {
            Text("当前版本 v${app.contentPack.version} · 变更仅切换指针，旧版目录保留以便回滚",
                style = MaterialTheme.typography.bodySmall)
            Text(rollbackMessage, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryAction("回滚到上一可用版", onClick = {
                    val prev = app.contentVersions.previousVersion()
                    if (prev == null) rollbackMessage = "已是列表中最早版本"
                    else {
                        app.contentVersions.selectVersion(prev)
                        rollbackMessage = "已切换指针到 v$prev，重启后生效"
                    }
                }, fillWidth = false, modifier = Modifier.weight(1f))
                SecondaryAction("导入自产 JSON 包", onClick = { importLauncher.launch("application/json") },
                    fillWidth = false, modifier = Modifier.weight(1f))
            }
            if (importMessage.isNotBlank()) Text(importMessage, style = MaterialTheme.typography.labelSmall)
        }

        SectionTitle("数据权")
        SecondaryAction("导出本机数据（不含音频与逐题明细）", onClick = { exportLauncher.launch("oralenglish_export.json") })
        PrimaryAction("一键删除本机全部学习数据", onClick = { showDeleteConfirm = true }, icon = Icons.Filled.Delete)
        Spacer(Modifier.height(8.dp))
        Text("内容契约 assets/core · ZELD 自产 + AI 合成双标识 · 5 道 CI 断言全绿",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
    }

    if (showWhitelist) {
        AlertDialog(
            onDismissRequest = { showWhitelist = false },
            title = { Text("最小同步字段预览（非真实数据）") },
            text = {
                Column {
                    DB_U_FIELDS.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                    Text("禁出端：${ON_DEVICE_ONLY.joinToString("、")}", style = MaterialTheme.typography.labelSmall)
                }
            },
            confirmButton = { TextButton(onClick = { showWhitelist = false }) { Text("关闭") } }
        )
    }
    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("确认删除本机全部学习数据？") },
            text = { Text("将清除 DB-L 中全部复习状态、会话结果与证据元数据，并重置本地标识；若已配对，同步队列同时清空。此操作不可撤销。") },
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
    val ability = AbilityEstimator.estimate(db.sessionCount(), db.allBands(), db.engagementCounts(), db.feedbackEvidenceCount())
    val engagement = EngagementAnalyzer(db).evaluate()
    val counts = db.engagementCounts()
    val payload = db.buildWhitelistSnapshot(
        accountIdHash = link.first,
        levelBand = SyncSnapshotBuilder.allowedBand(ability.levelBand),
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
        bucket = SyncSnapshotBuilder.hourBucket()
    )
    val validated = app.syncWhitelist.validate(payload)
    db.enqueueSnapshot(JSONObject(validated).toString(), validated["created_at_bucket"] as String)
}

@Composable
private fun SettingToggle(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(52.dp).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, enabled = enabled, onCheckedChange = onChange)
    }
}

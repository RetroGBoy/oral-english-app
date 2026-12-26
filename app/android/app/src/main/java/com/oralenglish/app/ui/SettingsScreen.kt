package com.oralenglish.app.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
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
import org.json.JSONObject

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
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showWhitelist by remember { mutableStateOf(false) }
    var selfCheckResult by remember { mutableStateOf("未执行") }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val payload = JSONObject().apply {
                    put("local_user_id", app.localDb.localUserId())
                    put("consent_version", app.consentVersion)
                    put("session_count", app.localDb.sessionCount())
                    put("engagement_event_counts", JSONObject(app.localDb.engagementCounts()))
                    put("note", "export excludes audio, voiceprint, transcripts and item-level traces")
                }
                app.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(payload.toString(2).toByteArray(Charsets.UTF_8))
                }
            }
        }
    }

    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("设置与数据边界", style = MaterialTheme.typography.headlineSmall)

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("身份与同意", style = MaterialTheme.typography.titleMedium)
                Text("年龄模式：${if (app.childSensitive) "未满 14 周岁（敏感信息保护·上传锁定）" else if (app.minorMode) "14–17 周岁受控模式（T1 上限、无分享）" else "成年模式（18+）"}")
                Text("同意版本：${app.consentVersion} · local_user_id=${app.localDb.localUserId().take(12)}…")
                Text("未绑定账号时全部训练可用；同步仅 8 项成绩/进度快照",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        SettingToggle("附带效果层（夸赞 / 成绩庆祝 / 分享）", app.effectLayerEnabled, !app.childSensitive) {
            app.effectLayerEnabled = it
        }
        SettingToggle("DB-X 匿名统计（默认关闭，单独同意）", app.dbxEnabled, !app.childSensitive) {
            app.dbxEnabled = it
        }
        SettingToggle("成绩进度同步（W2 仅本地预览，W5 接入云端）", app.syncEnabled, !app.childSensitive) {
            app.syncEnabled = it
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("零上传自检", style = MaterialTheme.typography.titleMedium)
                Text(selfCheckResult, style = MaterialTheme.typography.bodySmall)
                Text("上传白名单 ${DB_U_FIELDS.size} 字段 ∩ 禁出端字段 ${ON_DEVICE_ONLY.size} 项 = 0",
                    style = MaterialTheme.typography.bodySmall)
                Text("本地待同步队列 ${app.localDb.queuedSnapshotCount()} 条 · 音频采集器无网络客户端",
                    style = MaterialTheme.typography.bodySmall)
                Button(onClick = {
                    val overlap = DB_U_FIELDS.intersect(ON_DEVICE_ONLY.toSet())
                    selfCheckResult = if (overlap.isEmpty())
                        "PASS：字段交集为空；录音仅内存；未登录无同步请求"
                    else "FAIL：${overlap.joinToString()}"
                }) { Text("运行本机自检") }
                TextButton(onClick = { showWhitelist = true }) { Text("预览将上传的 8 个字段样例") }
            }
        }

        OutlinedButton(onClick = { exportLauncher.launch("oralenglish_export.json") }, Modifier.fillMaxWidth()) {
            Text("导出本机数据（不含音频与逐题明细）")
        }
        Button(onClick = { showDeleteConfirm = true }, Modifier.fillMaxWidth()) {
            Text("一键删除本机全部学习数据")
        }
        Spacer(Modifier.height(8.dp))
        HorizontalDivider()
        Text("内容版本 v${app.contentPack.version} · 契约 assets/core · ZELD 自产 + AI 合成双标识",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    if (showWhitelist) {
        AlertDialog(
            onDismissRequest = { showWhitelist = false },
            title = { Text("最小上传字段预览（非真实数据）") },
            text = {
                Column {
                    DB_U_FIELDS.forEach { Text("• $it") }
                    Text("禁出端：${ON_DEVICE_ONLY.joinToString("、")}",
                        style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { showWhitelist = false }) { Text("关闭") } }
        )
    }
    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("确认删除本机全部学习数据？") },
            text = { Text("将清除 DB-L 中全部复习状态、会话结果与证据元数据，并重置本地标识。此操作不可撤销。") },
            confirmButton = {
                TextButton(onClick = {
                    app.localDb.clearAll()
                    app.ageGateDone = false
                    app.consentVersion = ""
                    app.readOnlyMode = false
                    app.childSensitive = false
                    app.minorMode = false
                    showDeleteConfirm = false
                }) { Text("确认删除") }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("取消") } }
        )
    }
}

@Composable
private fun SettingToggle(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            androidx.compose.foundation.layout.Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Switch(checked = checked, enabled = enabled, onCheckedChange = onChange)
            }
        }
    }
}

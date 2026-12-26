package com.oralenglish.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.oralenglish.app.OralEnglishApp

@Composable
fun TodayScreen(
    app: OralEnglishApp,
    onStartTask: (taskId: String, prompt: String) -> Unit,
    onOpenContent: () -> Unit
) {
    val due = app.localDb.dueItems()
    val pack = app.contentPack
    val recommended = pack.chunks.take(3)

    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("今日训练", style = MaterialTheme.typography.headlineSmall)
        Text(
            "录音只在手机里比对，不上传音频、声纹或转写",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("到期复习：${due.size} 项", style = MaterialTheme.typography.titleMedium)
                Text("DSR 间隔复习队列 · 本机加密保存", style = MaterialTheme.typography.bodySmall)
                if (due.isNotEmpty()) {
                    val first = pack.chunks.firstOrNull { it.id == due.first() }
                    Button(
                        onClick = {
                            val id = due.first()
                            onStartTask(id, first?.en ?: "Say the target phrase clearly")
                        },
                        Modifier.fillMaxWidth()
                    ) { Text("开始第一项到期复习") }
                }
            }
        }

        if (recommended.isNotEmpty()) {
            Text("今日推荐表达", style = MaterialTheme.typography.titleMedium)
            recommended.forEach { chunk ->
                Card(Modifier.fillMaxWidth().clickable {
                    onStartTask(chunk.id, chunk.en)
                }) {
                    Row(Modifier.fillMaxWidth().padding(16.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(chunk.en, style = MaterialTheme.typography.bodyLarge)
                            Text("${chunk.domain} · ${chunk.cefrRef}", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("开始说 →", style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        HorizontalDivider()
        Text("内容版本 v${pack.version} · 自产表达 ${pack.chunks.size} 条 · 合成音频 ${pack.audio.size} 条",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("本机会话 ${app.localDb.sessionCount()} 次 · local_user_id=${app.localDb.localUserId().take(10)}…",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(onClick = onOpenContent, Modifier.fillMaxWidth()) { Text("浏览全部内容") }
    }
}

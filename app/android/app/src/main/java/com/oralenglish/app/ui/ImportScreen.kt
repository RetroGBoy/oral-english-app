package com.oralenglish.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.LaunchedEffect
import com.oralenglish.app.OralEnglishApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ImportScreen(
    app: OralEnglishApp,
    onStartTask: (taskId: String, targetText: String, referenceAssetId: String) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }
    var items by remember { mutableStateOf(app.importedContent.items()) }

    fun refresh() { items = app.importedContent.items() }

    fun submit(raw: String, source: String?) {
        val created = app.importedContent.import(raw, source)
        refresh()
        if (created.isEmpty()) {
            notice = "没有找到可练习的英文句子，请至少写两个词"
        } else {
            draft = ""
            notice = "已整理出 ${created.size} 句，点「开始跟读」就能对照示范音练"
            val first = created.first().itemId
            scope.launch(Dispatchers.IO) { app.importedContent.referenceSamples(first) }
        }
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } }
                    .getOrNull()
            }
            if (text.isNullOrBlank()) notice = "这个文件读不出文字，换一个 .txt 试试"
            else submit(text, runCatching { uri.lastPathSegment }.getOrNull())
        }
    }

    LaunchedEffect(Unit) { refresh() }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = DesignTokens.Space4, vertical = DesignTokens.Space4),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Space3)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
            VisualHammer(MaterialTheme.colorScheme.primary, DesignTokens.Space4)
            Spacer(Modifier.width(DesignTokens.Space2))
            Text("导入练习", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        }

        HeroCard {
            Text("把想练的英文放进来", style = MaterialTheme.typography.titleLarge)
            Text("粘贴一段英文或选择 .txt，会自动拆成一句一句，并配上示范音陪你跟读、逐词纠正。",
                style = MaterialTheme.typography.bodyMedium)
        }

        SoftCard {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                label = { Text("英文内容") },
                placeholder = { Text("例如：Could you say that a little slower, please?") },
                minLines = 4,
                maxLines = 8,
                modifier = Modifier.fillMaxWidth()
            )
            if (notice.isNotBlank()) {
                Text(notice, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space2)) {
                SecondaryAction("选择 .txt", onClick = { filePicker.launch("text/plain") },
                    fillWidth = false, modifier = Modifier.weight(1f))
                PrimaryAction("生成练习", onClick = { submit(draft, null) },
                    enabled = draft.isNotBlank(), fillWidth = false, modifier = Modifier.weight(1f))
            }
        }

        SectionTitle("我的导入内容") {
            EvidencePill("${items.size} 句")
        }
        if (items.isEmpty()) {
            EmptyState("还没有导入的句子", "把课文、台词或工作句型放进来，就能一句一句跟读纠音")
        } else {
            items.forEach { item ->
                val last = app.localDb.accuracyHistory(item.itemId, 1).firstOrNull()
                SoftCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        EvidencePill(if (last != null) "上次 ${last} 分" else "尚未练习",
                            if (last != null && last >= 90) EvidenceTone.SAFE else EvidenceTone.ACCENT)
                        IconButton(onClick = { app.importedContent.delete(item.itemId); refresh() }) {
                            Icon(Icons.Filled.Delete, contentDescription = "删除这句",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Text(item.text, style = MaterialTheme.typography.titleMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space2)) {
                        PrimaryAction("开始跟读",
                            onClick = { onStartTask(item.itemId, item.text, item.itemId) },
                            icon = Icons.Filled.PlayArrow, fillWidth = false,
                            modifier = Modifier.weight(DesignTokens.MAJOR))
                        SecondaryAction("听示范音",
                            onClick = {
                                app.playDemo(item.itemId, onUnavailable = {
                                    notice = "当前设备暂不能生成示范音，可以直接跟读，仍会逐词核对"
                                })
                            }, fillWidth = false, modifier = Modifier.weight(DesignTokens.MINOR))
                    }
                }
            }
        }
        Spacer(Modifier.height(DesignTokens.Space5))
    }
}

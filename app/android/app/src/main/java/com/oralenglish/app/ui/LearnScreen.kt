package com.oralenglish.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import com.oralenglish.app.OralEnglishApp
import com.oralenglish.app.data.ChunkItem

private val KINDS = listOf("词块", "情境", "题卡", "最小对立")
private val DOMAINS = listOf("全部", "travel", "daily", "work", "study", "social", "health")
private val CEFR = listOf("全部", "A1", "A2", "B1", "B2")

@Composable
fun LearnScreen(
    app: OralEnglishApp,
    onStartTask: (taskId: String, prompt: String) -> Unit,
    onOpenMinimalPairs: (String?) -> Unit = {}
) {
    var kind by remember { mutableStateOf(0) }
    var domain by remember { mutableStateOf("全部") }
    var cefr by remember { mutableStateOf("全部") }
    var query by remember { mutableStateOf("") }
    val visibleGloss = remember { mutableStateOf(setOf<String>()) }
    val provenance = remember { mutableStateOf(setOf<String>()) }
    val pack = app.contentPack

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BrandHeader("内容", "英文优先 · 中文释义点选才出现", "v${pack.version}")
        InfoLine("全部为自产语料 + Kokoro 合成示范音，逐条可查溯源与 AI 标识")

        // Filter rows scroll horizontally: chips keep their natural width and never wrap mid-word.
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KINDS.forEachIndexed { i, label ->
                FilterChip(
                    selected = kind == i,
                    onClick = { kind = i },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false) }
                )
            }
        }

        if (kind == 0) {
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                label = { Text("搜索英文表达") }, singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DOMAINS.forEach { d ->
                    FilterChip(selected = domain == d, onClick = { domain = d },
                        label = { Text(d, style = MaterialTheme.typography.labelSmall) })
                }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CEFR.forEach { c ->
                    FilterChip(selected = cefr == c, onClick = { cefr = c },
                        label = { Text(c, style = MaterialTheme.typography.labelSmall) })
                }
            }
        }

        when (kind) {
            0 -> {
                val filtered = pack.chunks.filter { c ->
                    (domain == "全部" || c.domain == domain) &&
                        (cefr == "全部" || c.cefrRef == cefr) &&
                        (query.isBlank() || c.en.contains(query.trim(), ignoreCase = true))
                }
                SectionTitle("词块 · ${filtered.size} 条")
                if (filtered.isEmpty()) EmptyState("没有匹配的内容", "换个领域或等级试试")
                filtered.forEach { item -> ChunkCard(
                    item = item,
                    audio = pack.audio[item.audioAssetId],
                    showGloss = visibleGloss.value.contains(item.id),
                    showProvenance = provenance.value.contains(item.id),
                    onToggleGloss = {
                        visibleGloss.value = visibleGloss.value.toMutableSet().also { s ->
                            if (!s.add(item.id)) s.remove(item.id)
                        }
                    },
                    onToggleProvenance = {
                        provenance.value = provenance.value.toMutableSet().also { s ->
                            if (!s.add(item.id)) s.remove(item.id)
                        }
                    },
                    onPlay = { meta -> app.audioPlayer.playAsset(meta.wavPath) },
                    onStart = { onStartTask(item.id, item.en) }
                ) }
            }
            1 -> {
                SectionTitle("情境 · ${pack.scenes.size} 个")
                pack.scenes.forEach { s ->
                    val linkedPrompt = pack.prompts.firstOrNull { it.sceneRef == s.id }
                    SoftCard {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            EvidencePill(s.cefrRef, EvidenceTone.ACCENT)
                            EvidencePill(s.domain)
                        }
                        Text(s.title, style = MaterialTheme.typography.titleSmall)
                        Text(s.enPrompt, style = MaterialTheme.typography.bodyMedium)
                        SecondaryAction("按此情境开口", onClick = {
                            onStartTask(linkedPrompt?.id ?: s.id, s.enPrompt)
                        })
                    }
                }
            }
            2 -> {
                SectionTitle("题卡 · ${pack.prompts.size} 张")
                pack.prompts.forEach { p ->
                    SoftCard {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            EvidencePill(p.taskType, EvidenceTone.WARM)
                            if (p.cefrRef.isNotBlank()) EvidencePill(p.cefrRef, EvidenceTone.ACCENT)
                            if (p.domain.isNotBlank()) EvidencePill(p.domain)
                        }
                        Text(p.enInstruction, style = MaterialTheme.typography.bodyMedium)
                        Text("准备 ${p.prepSeconds} 秒 · 目标 ${p.targetTurns} 轮", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        SecondaryAction("开始本题卡", onClick = { onStartTask(p.id, p.enInstruction) })
                    }
                }
            }
            else -> {
                SectionTitle("最小对立对 · ${pack.pairs.size} 组")
                pack.pairs.forEach { pair ->
                    SoftCard {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            EvidencePill(pair.focus, EvidenceTone.ACCENT)
                            EvidencePill("听辨 + 跟读")
                        }
                        Text("${pair.a}  /  ${pair.b}", style = MaterialTheme.typography.titleMedium)
                        SecondaryAction("开始听辨", onClick = { onOpenMinimalPairs(pair.id) })
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun ChunkCard(
    item: ChunkItem,
    audio: com.oralenglish.app.data.AudioMeta?,
    showGloss: Boolean,
    showProvenance: Boolean,
    onToggleGloss: () -> Unit,
    onToggleProvenance: () -> Unit,
    onPlay: (com.oralenglish.app.data.AudioMeta) -> Unit,
    onStart: () -> Unit
) {
    SoftCard {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            EvidencePill(item.cefrRef, EvidenceTone.ACCENT)
            EvidencePill(item.domain)
            EvidencePill(item.pos)
        }
        Text(item.en, style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryAction("查看中文释义", onClick = onToggleGloss, fillWidth = false, modifier = Modifier.weight(1f))
            if (audio != null) PrimaryAction(
                "听示范音", onClick = { onPlay(audio) },
                icon = Icons.Filled.PlayArrow, fillWidth = false, modifier = Modifier.weight(1f)
            )
        }
        // REQ-01: Chinese gloss is NOT in the Compose tree unless explicitly tapped.
        if (showGloss) {
            Text(item.zhTapOnly, style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButtonSmall("溯源与 AI 标识", onClick = onToggleProvenance)
            TextButtonSmall("开始跟读", onClick = onStart)
        }
        if (showProvenance) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("source_id: ${item.sourceId}", style = MaterialTheme.typography.labelSmall)
                Text("license: ${item.license} · review: ${item.reviewStatus} · AI 生成: ${if (item.aiGeneratedFlag) "是" else "否"}",
                    style = MaterialTheme.typography.labelSmall)
                if (audio != null) {
                    Text("AI 合成示范音 · ${audio.modelId} · ${audio.licenseId}",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
        }
    }
}

@Composable
private fun TextButtonSmall(text: String, onClick: () -> Unit) {
    androidx.compose.material3.TextButton(onClick = onClick, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 4.dp)) {
        Text(text, style = MaterialTheme.typography.labelSmall)
    }
}

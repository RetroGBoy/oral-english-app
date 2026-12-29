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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.oralenglish.app.OralEnglishApp
import com.oralenglish.app.data.StoryLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Age-graded bilingual reading unit. Every sentence and gloss comes from real open-corpus pairs;
 * the Chinese line stays out of the composition tree until the learner taps it.
 */
@Composable
fun StoryScreen(
    app: OralEnglishApp,
    initialId: String? = null,
    onStartTask: (taskId: String, targetText: String?, referenceAssetId: String?, instruction: String) -> Unit,
    onClose: () -> Unit
) {
    val stories = app.contentPack.stories
    var index by remember { mutableIntStateOf(
        stories.indexOfFirst { it.id == initialId }.let { if (it >= 0) it else 0 }
    ) }
    val story = stories.getOrNull(index)
    val glossVisible = remember { mutableStateOf(setOf<Int>()) }
    var ipaVisible by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    var finished by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    DisposableEffect(Unit) { onDispose { app.audioPlayer.stop() } }
    fun select(next: Int) {
        if (next !in stories.indices) return
        app.audioPlayer.stop()
        index = next
        glossVisible.value = emptySet()
        ipaVisible = false
        finished = false
        notice = ""
    }
    fun playLine(line: StoryLine) {
        notice = ""
        app.playCorpusDemo(line.audioAssetId, line.en, onUnavailable = { notice = "这条内容没有可用的示范音" })
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = DesignTokens.Space4, vertical = DesignTokens.Space4),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Space3)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
            VisualHammer(MaterialTheme.colorScheme.primary, DesignTokens.Space4)
            Spacer(Modifier.width(DesignTokens.Space2))
            Text("双语小故事", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (stories.isNotEmpty()) EvidencePill("${index + 1} / ${stories.size}", EvidenceTone.NEUTRAL)
        }

        if (story == null) {
            EmptyState("还没有故事单元", "换一个内容版本试试")
            SecondaryAction("返回", onClick = onClose)
            return@Column
        }

        HeroCard {
            EvidencePill(story.ageBand, EvidenceTone.ACCENT)
            EvidencePill(story.cefrRef)
            Text(story.title, style = MaterialTheme.typography.headlineSmall)
            Text("${story.sentences.size} 句真实语料 · 点开逐句听与跟读",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (notice.isNotBlank()) {
            Text(notice, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
        }

        story.sentences.forEachIndexed { pos, line ->
            SoftCard(accent = glossVisible.value.contains(pos)) {
                Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space1)) {
                    EvidencePill("第 ${pos + 1} 句", EvidenceTone.NEUTRAL)
                    if (line.cefrRef.isNotBlank()) EvidencePill(line.cefrRef, EvidenceTone.ACCENT)
                }
                Text(line.en, style = MaterialTheme.typography.titleMedium)
                if (glossVisible.value.contains(pos)) {
                    Text(line.zhTapOnly, style = MaterialTheme.typography.bodyMedium)
                }
                if (ipaVisible && line.ipa.isNotBlank()) {
                    Text(line.ipa, style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space2)) {
                    SecondaryAction("听这句", onClick = { playLine(line) },
                        fillWidth = false, modifier = Modifier.weight(1f))
                    SecondaryAction("跟读这句", onClick = {
                        scope.launch(Dispatchers.IO) {
                            val ref = app.corpusReference(line.audioAssetId, line.en)
                            withContext(Dispatchers.Main) {
                                onStartTask(line.chunkRef.ifBlank { "${story.id}_$pos" }, line.en, ref, "")
                            }
                        }
                    }, fillWidth = false, modifier = Modifier.weight(1f))
                }
                TextButtonSmall("看中文", onClick = {
                    glossVisible.value = glossVisible.value.toMutableSet().also { st ->
                        if (!st.add(pos)) st.remove(pos)
                    }
                })
            }
        }
        TextButtonSmall("显示全部音标", onClick = { ipaVisible = !ipaVisible })
        Text("来源：${story.attribution} · ${story.license}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)

        if (finished) {
            SoftCard(accent = true) {
                Text("这一篇读完了", style = MaterialTheme.typography.titleMedium)
                Text("点错的词可以再跟读一次，明天会按复习安排回来",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space2)) {
            SecondaryAction("上一篇", onClick = { select(index - 1) },
                enabled = index > 0, fillWidth = false, modifier = Modifier.weight(1f))
            PrimaryAction(if (index + 1 < stories.size) "下一篇" else "读完这篇",
                onClick = {
                    if (!finished) {
                        finished = true
                        app.localDb.insertEngagement("active_review", System.currentTimeMillis(), story.id)
                    }
                    if (index + 1 < stories.size) select(index + 1) else onClose()
                },
                icon = if (index + 1 < stories.size) Icons.Filled.PlayArrow else Icons.Filled.Check,
                fillWidth = false, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(DesignTokens.Space4))
    }
}

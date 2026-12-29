package com.oralenglish.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.oralenglish.app.OralEnglishApp
import com.oralenglish.app.engine.InterleavingScheduler

@Composable
fun TodayScreen(
    app: OralEnglishApp,
    onStartTask: (taskId: String, targetText: String?, referenceAssetId: String?, instruction: String) -> Unit,
    onOpenContent: () -> Unit,
    onOpenMinimalPairs: () -> Unit = {},
    onOpenImport: () -> Unit = {},
    onOpenDictation: (String?, Boolean) -> Unit = { _, _ -> },
    onOpenCourse: (String?) -> Unit = {}
) {
    // Refresh due reviews and course progress when returning from a practice round.
    var revision by remember { mutableIntStateOf(0) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { revision++ }
    @Suppress("UNUSED_VARIABLE") val resumeRevision = revision
    val due = app.localDb.dueItems().also { resumeRevision }
    val pack = app.contentPack
    val domainOf = { id: String ->
        pack.chunks.firstOrNull { it.id == id }?.domain
            ?: pack.dictations.firstOrNull { it.id == id }?.domain ?: ""
    }
    val cefrOf = { id: String ->
        pack.chunks.firstOrNull { it.id == id }?.cefrRef
            ?: pack.dictations.firstOrNull { it.id == id }?.cefrRef ?: ""
    }
    val recommended = InterleavingScheduler.schedule(
        dueIds = due,
        candidateIds = pack.chunks.map { it.id },
        domainOf = domainOf,
        cefrOf = cefrOf,
        targetCount = 4,
        interleave = app.variant("AB-02") == "B"
    )
    val firstId = recommended.firstOrNull { id -> pack.chunks.any { c -> c.id == id } } ?: "ck1_001"
    val firstChunk = pack.chunks.firstOrNull { it.id == firstId } ?: pack.chunks.firstOrNull()
    val firstPrompt = firstChunk?.en
    val firstAudio = firstChunk?.audioAssetId

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = DesignTokens.Space4, vertical = DesignTokens.Space2),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Space3)
    ) {
        Column(Modifier.fillMaxWidth()) {
            BrandHeader("今日", "把已学词汇，慢慢说成自己的话")
            Spacer(Modifier.height(DesignTokens.Space3))
            HeroCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(DesignTokens.MAJOR)) {
                        Text("到期复习 · ${due.size} 项", style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(DesignTokens.Space1))
                        Text("按你的复习安排，慢慢说给自己听", style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.width(DesignTokens.Space2))
                    VisualHammer(MaterialTheme.colorScheme.primary, DesignTokens.Space5 + DesignTokens.Space2)
                }
                PrimaryAction("开始今日练习",
                    onClick = { onStartTask(firstId, firstPrompt, firstAudio, "") },
                    icon = Icons.Filled.PlayArrow)
                SecondaryAction("导入自己的句子", onClick = onOpenImport)
            }
        }

        SectionTitle("为你安排的 4 个表达") {
            EvidencePill("${pack.chunks.size} 条词块", EvidenceTone.NEUTRAL)
        }
        recommended.forEach { id ->
            val dictation = pack.dictations.firstOrNull { it.id == id }
            if (dictation != null) {
                SoftCard(accent = due.contains(id)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(
                            Modifier.weight(DesignTokens.MAJOR),
                            verticalArrangement = Arrangement.spacedBy(DesignTokens.Space2)
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space1)) {
                                EvidencePill(dictation.cefrRef, EvidenceTone.ACCENT)
                                EvidencePill("听写复习", EvidenceTone.WARM)
                            }
                            Text("听音排词：${dictation.wordBank.size} 个词块", style = MaterialTheme.typography.titleMedium)
                            Text("排好后逐词核对，错词会自动再安排复习", style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.width(DesignTokens.Space3))
                        PrimaryAction("去听写",
                            onClick = { onOpenDictation(dictation.id, false) },
                            fillWidth = false, modifier = Modifier.weight(DesignTokens.MINOR))
                    }
                }
                return@forEach
            }
            val chunk = pack.chunks.firstOrNull { it.id == id } ?: return@forEach
            val lastScore = app.localDb.accuracyHistory(chunk.id, 1).firstOrNull()
            SoftCard(accent = due.contains(id)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(
                        Modifier.weight(DesignTokens.MAJOR),
                        verticalArrangement = Arrangement.spacedBy(DesignTokens.Space2)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space1)) {
                            EvidencePill(chunk.cefrRef, EvidenceTone.ACCENT)
                            EvidencePill(chunk.domain, EvidenceTone.NEUTRAL)
                            if (due.contains(id)) EvidencePill("到期复习", EvidenceTone.WARM)
                            if (lastScore != null) EvidencePill("上次 $lastScore 分", EvidenceTone.SAFE)
                        }
                        Text(chunk.en, style = MaterialTheme.typography.titleMedium)
                        Text("听一遍示范音，再逐词核对", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.width(DesignTokens.Space3))
                    PrimaryAction("练这句",
                        onClick = { onStartTask(chunk.id, chunk.en, chunk.audioAssetId, "") },
                        fillWidth = false, modifier = Modifier.weight(DesignTokens.MINOR))
                }
            }
        }

        SectionTitle("四步课程")
        SoftCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(DesignTokens.MAJOR)) {
                    Text("按年龄分级的 ${pack.courses.size} 门课", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(DesignTokens.Space1))
                    Text("导入词 → 听示范 → 听写练习 → 跟读小测", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(DesignTokens.Space3))
                SecondaryAction("去上课", onClick = { onOpenCourse(null) },
                    fillWidth = false, modifier = Modifier.weight(DesignTokens.MINOR))
            }
        }

        SectionTitle("专项训练")
        SoftCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(DesignTokens.MAJOR)) {
                    Text("最小对立听辨", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(DesignTokens.Space1))
                    Text("听一对近音词，2 选 1 辨听，再跟读一遍", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(DesignTokens.Space3))
                SecondaryAction("开始听辨", onClick = onOpenMinimalPairs,
                    fillWidth = false, modifier = Modifier.weight(DesignTokens.MINOR))
            }
        }
        SoftCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(DesignTokens.MAJOR)) {
                    Text("听写卡片 · ${pack.dictations.size} 张", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(DesignTokens.Space1))
                    Text("听示范音、按顺序排词块，逐词核对并复听错词", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(DesignTokens.Space3))
                SecondaryAction("开始听写", onClick = { onOpenDictation(null, false) },
                    fillWidth = false, modifier = Modifier.weight(DesignTokens.MINOR))
            }
        }

        SectionTitle("内容库")
        SoftCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(DesignTokens.MAJOR)) {
                    Text("浏览 ${pack.chunks.size} 条词块 · ${pack.scenes.size} 个情境",
                        style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(DesignTokens.Space1))
                    Text("英文表达与情境例句", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                VisualHammer(MaterialTheme.colorScheme.primary, DesignTokens.Space5)
            }
            SecondaryAction("去内容页", onClick = onOpenContent)
        }
        Spacer(Modifier.height(DesignTokens.Space5))
    }
}

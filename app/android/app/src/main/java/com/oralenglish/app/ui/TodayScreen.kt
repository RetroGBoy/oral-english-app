package com.oralenglish.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.oralenglish.app.OralEnglishApp
import com.oralenglish.app.engine.InterleavingScheduler

@Composable
fun TodayScreen(
    app: OralEnglishApp,
    onStartTask: (taskId: String, prompt: String) -> Unit,
    onOpenContent: () -> Unit,
    onOpenMinimalPairs: () -> Unit = {}
) {
    val due = app.localDb.dueItems()
    val pack = app.contentPack
    val domainOf = { id: String -> pack.chunks.firstOrNull { it.id == id }?.domain ?: "" }
    val cefrOf = { id: String -> pack.chunks.firstOrNull { it.id == id }?.cefrRef ?: "" }
    val recommended = InterleavingScheduler.schedule(
        dueIds = due,
        candidateIds = pack.chunks.map { it.id },
        domainOf = domainOf,
        cefrOf = cefrOf,
        targetCount = 4
    )
    val firstId = recommended.firstOrNull() ?: "ck1_001"
    val firstPrompt = pack.chunks.firstOrNull { it.id == firstId }?.en ?: "Excuse me, where is the nearest station?"

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BrandHeader("今日", "把已学词汇，慢慢说成自己的话", "离线可用")
        InfoLine("录音、声纹与逐题明细只在手机本机处理，不上传")

        SoftCard(tonal = true) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("到期复习 · ${due.size} 项", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(4.dp))
                    Text("间隔调度按记忆稳定性安排，交错不同场景，不催进度", style = MaterialTheme.typography.bodySmall)
                }
                GlyphIcon(Glyph.WAVE, MaterialTheme.colorScheme.primary, 36.dp, contentDescription = "复习队列")
            }
            Spacer(Modifier.height(4.dp))
            PrimaryAction("开始今日练习", onClick = { onStartTask(firstId, firstPrompt) }, icon = Icons.Filled.PlayArrow)
        }

        SectionTitle("为你交错安排的 4 个表达") {
            EvidencePill("${pack.chunks.size} 条词块", EvidenceTone.NEUTRAL)
        }
        recommended.forEachIndexed { idx, id ->
            val chunk = pack.chunks.firstOrNull { it.id == id } ?: return@forEachIndexed
            SoftCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            EvidencePill(chunk.cefrRef, EvidenceTone.ACCENT)
                            EvidencePill(chunk.domain, EvidenceTone.NEUTRAL)
                            if (due.contains(id)) EvidencePill("到期复习", EvidenceTone.WARM)
                        }
                        Text(chunk.en, style = MaterialTheme.typography.titleSmall)
                        Text("点击后准备 5 秒，再说给自己听", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.width(10.dp))
                    PrimaryAction("练这句", onClick = { onStartTask(chunk.id, chunk.en) }, fillWidth = false, modifier = Modifier.width(116.dp))
                }
            }
            if (idx < recommended.size - 1) Spacer(Modifier.height(2.dp))
        }

        SectionTitle("专项训练")
        SoftCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("最小对立听辨", style = MaterialTheme.typography.titleSmall)
                    Text("听一对近音词，2 选 1 辨听，再跟读一次", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                SecondaryAction("开始听辨", onClick = onOpenMinimalPairs, fillWidth = false, modifier = Modifier.width(128.dp))
            }
        }

        SectionTitle("内容库")
        SoftCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("浏览 ${pack.chunks.size} 条自产词块 · ${pack.scenes.size} 个情境", style = MaterialTheme.typography.titleSmall)
                    Text("英文优先，中文释义需点选才出现", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                GlyphIcon(Glyph.BOOK, MaterialTheme.colorScheme.primary, 28.dp, contentDescription = null)
            }
            SecondaryAction("去内容页", onClick = onOpenContent)
        }
        Spacer(Modifier.height(16.dp))
    }
}

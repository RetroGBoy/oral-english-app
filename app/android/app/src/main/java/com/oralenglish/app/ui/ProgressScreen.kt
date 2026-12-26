package com.oralenglish.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.oralenglish.app.OralEnglishApp
import com.oralenglish.app.engine.EngagementAnalyzer
import com.oralenglish.app.engine.FeedbackComposer

@Composable
fun ProgressScreen(app: OralEnglishApp) {
    val db = app.localDb
    val dims = EngagementAnalyzer(db).evaluate()
    val improvements = db.recentImprovements(6)

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BrandHeader("成长与投入", "精力 / 兴趣 / 坚持 / 情绪安全", "仅自我参照")

        SoftCard(tonal = true) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("学习投入度四维", style = MaterialTheme.typography.titleLarge)
                    Text("只用本机行为与证据聚合，无好友排名、无断签惩罚", style = MaterialTheme.typography.bodySmall)
                }
                GlyphIcon(Glyph.CHART, MaterialTheme.colorScheme.primary, 36.dp, contentDescription = null)
            }
            Spacer(Modifier.height(4.dp))
            DimensionBar("精力", dims.energy, "主动完成练习")
            DimensionBar("兴趣", dims.interest, "自主追加与探索")
            DimensionBar("坚持", dims.persistence, "稳定回归")
            DimensionBar("情绪安全", dims.emotionalSafety, "受挫后愿意继续")
            if (dims.lowAchievementHighAnxiety) {
                Text("已启用温和语气上限 T2，优先降低压力、给出可操作的小步骤",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }

        SectionTitle("本周具体进步证据") {
            EvidencePill("${improvements.size} 条")
        }
        if (improvements.isEmpty()) {
            EmptyState("证据还在积累", "同一词块练习两次以上，这里会显示可理解度分档的变化", Glyph.WAVE)
        } else {
            improvements.forEach { ev ->
                SoftCard {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        EvidencePill(ev.taskId, EvidenceTone.ACCENT)
                        EvidencePill("${ev.firstBand} → ${ev.latestBand}", EvidenceTone.SAFE)
                    }
                    Text("这条表达从分档 ${ev.firstBand} 提升到 ${ev.latestBand}，共练习 ${ev.sessions} 次",
                        style = MaterialTheme.typography.bodyMedium)
                    Text("证据可回溯至本机 session_result，不含音频与转写",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        SectionTitle("反馈证据回溯")
        if (dims.recentEvidence.isEmpty()) {
            EmptyState("暂无反馈记录", "完成一次练习后，每条积极反馈都会绑定可核验的本机证据")
        } else {
            dims.recentEvidence.forEach { line ->
                SoftCard {
                    Text(line, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        SectionTitle("附带效果层（可独立关闭）")
        SoftCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("夸赞、成绩庆祝与分享", style = MaterialTheme.typography.titleSmall)
                    Text("关闭后核心训练完全不受影响 · T3 本周 ${db.weeklyT3Count()}/${FeedbackComposer.T3_WEEKLY_MAX} 次",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = app.effectLayerEnabled && !app.childSensitive && !app.minorMode,
                    enabled = !app.childSensitive && !app.minorMode,
                    onCheckedChange = { app.effectLayerEnabled = it }
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

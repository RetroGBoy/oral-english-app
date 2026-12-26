package com.oralenglish.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.oralenglish.app.OralEnglishApp
import com.oralenglish.app.engine.AbilityEstimator

@Composable
fun ProgressScreen(app: OralEnglishApp) {
    val db = app.localDb
    val snapshot = AbilityEstimator.estimate(
        sessionCount = db.sessionCount(),
        bands = db.allBands(),
        engagementCounts = db.engagementCounts(),
        feedbackEvidenceCount = db.feedbackEvidenceCount()
    )
    val dims = snapshot.dimensionVector

    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("学习投入度与成果", style = MaterialTheme.typography.headlineSmall)
        Text("精力 / 兴趣 / 坚持 / 情绪安全 · 仅本机证据，无他人排名",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("投入度四维（本机聚合）", style = MaterialTheme.typography.titleMedium)
                Text("精力：${dims["energy"]}")
                Text("兴趣：${dims["interest"]}")
                Text("坚持：${dims["persistence"]}")
                Text("情绪安全：${dims["emotional_safety"]}")
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("本周具体进步证据", style = MaterialTheme.typography.titleMedium)
                Text("已记录会话 ${db.sessionCount()} 次 · 证据绑定反馈 ${db.feedbackEvidenceCount()} 条")
                Text("到期复习 ${db.dueItems().size} 项 · 等级带 ${snapshot.levelBand}")
            }
        }
        Spacer(Modifier.height(4.dp))
        TextButton(onClick = { app.effectLayerEnabled = !app.effectLayerEnabled }) {
            Text(if (app.effectLayerEnabled) "关闭夸赞与展示层（核心训练不受影响）" else "已关闭夸赞与展示层 · 点此恢复")
        }
        Text("附带效果层：${if (app.effectLayerEnabled) "开启" else "关闭"} · T3 本周已用 ${db.weeklyT3Count()} / 2 次",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

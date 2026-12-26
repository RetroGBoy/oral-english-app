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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.oralenglish.app.OralEnglishApp
import com.oralenglish.app.engine.AbilityEstimator

@Composable
fun AssessmentScreen(
    app: OralEnglishApp,
    onStartTask: (taskId: String, prompt: String) -> Unit
) {
    val db = app.localDb
    val snapshot = AbilityEstimator.estimate(
        sessionCount = db.sessionCount(),
        bands = db.allBands(),
        engagementCounts = db.engagementCounts(),
        feedbackEvidenceCount = db.feedbackEvidenceCount()
    )
    val pack = app.contentPack

    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("口语等级模拟", style = MaterialTheme.typography.headlineSmall)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (snapshot.levelBand == "data_accumulating") {
                    Text("数据还在积累", style = MaterialTheme.typography.titleMedium)
                    Text("练满 ${snapshot.minSessions} 次会话后给出等级带；当前不显示确定性等级。",
                        style = MaterialTheme.typography.bodyMedium)
                } else {
                    Text("当前等级带：${snapshot.levelBand}", style = MaterialTheme.typography.titleMedium)
                    Text("不确定度 ±${snapshot.levelUncertainty} · 仅自我参照，不对应标准化考试分数",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("已记录会话：${db.sessionCount()} 次", style = MaterialTheme.typography.bodySmall)
            }
        }

        Text("情境与题型题库（${pack.scenes.size} 情境 / ${pack.prompts.size} 题卡 / ${pack.pairs.size} 最小对立）",
            style = MaterialTheme.typography.titleMedium)
        pack.scenes.take(6).forEach { scene ->
            Card(Modifier.fillMaxWidth().clickable {
                onStartTask(scene.id, scene.enPrompt)
            }) {
                Column(Modifier.padding(14.dp)) {
                    Text(scene.title, style = MaterialTheme.typography.titleMedium)
                    Text(scene.enPrompt, style = MaterialTheme.typography.bodyMedium)
                    Text("${scene.domain} · ${scene.cefrRef}", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        pack.prompts.take(3).forEach { prompt ->
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(14.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(prompt.taskType, style = MaterialTheme.typography.labelLarge)
                        Text(prompt.enInstruction, style = MaterialTheme.typography.bodyMedium)
                        Text("准备 ${prompt.prepSeconds}s · ${prompt.targetTurns} 轮",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Button(onClick = { onStartTask(prompt.id, prompt.enInstruction) }) { Text("作答") }
                }
            }
        }
        if (pack.pairs.isNotEmpty()) {
            Text("最小对立听辨（示例）", style = MaterialTheme.typography.titleMedium)
            pack.pairs.take(3).forEach { p ->
                Text("${p.a} / ${p.b} · ${p.focus}", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

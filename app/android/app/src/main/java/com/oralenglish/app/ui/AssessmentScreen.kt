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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.oralenglish.app.OralEnglishApp
import com.oralenglish.app.engine.AbilityEstimator

@Composable
fun AssessmentScreen(
    app: OralEnglishApp,
    onStartTask: (taskId: String, prompt: String) -> Unit,
    onOpenMinimalPairs: () -> Unit = {}
) {
    val db = app.localDb
    val snapshot = AbilityEstimator.estimate(
        sessionCount = db.sessionCount(),
        bands = db.allBands(),
        engagementCounts = db.engagementCounts(),
        feedbackEvidenceCount = db.feedbackEvidenceCount()
    )
    val pack = app.contentPack
    val types = listOf("monologue", "followup", "picture_prompt", "minimal_pair")
    val typeLabels = mapOf(
        "monologue" to "情境独白", "followup" to "问答追问",
        "picture_prompt" to "看图即兴", "minimal_pair" to "最小对立听辨"
    )

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BrandHeader("等级模拟", "仅用于自我参照，不代表任何考试成绩", "样本 ≥10")
        SoftCard(tonal = true) {
            if (snapshot.levelBand == "data_accumulating") {
                Text("数据还在积累", style = MaterialTheme.typography.titleLarge)
                Text("再完成 ${10 - db.sessionCount().coerceAtMost(10)} 次练习后显示等级带（已完成 ${db.sessionCount().coerceAtMost(10)} / 10）；当前不给出确定性等级。",
                    style = MaterialTheme.typography.bodySmall)
                LinearProgressIndicator(
                    progress = { (db.sessionCount().coerceAtMost(10) / 10f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp)
                )
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("当前能力带 · ${snapshot.levelBand}", style = MaterialTheme.typography.titleLarge)
                        Text("不确定度 ±${snapshot.levelUncertainty} · 仅用于自我参照，不代表考试成绩",
                            style = MaterialTheme.typography.bodySmall)
                    }
                    EvidencePill("${db.sessionCount()} 次会话", EvidenceTone.ACCENT)
                }
            }
            Text("估计参数 θ = ${String.format("%.2f", snapshot.theta)} · 随每次本机评测自适应更新",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        SectionTitle("四类题型")
        types.forEach { t ->
            val prompt = pack.prompts.firstOrNull { it.taskType == t }
            SoftCard {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EvidencePill(typeLabels[t] ?: t, EvidenceTone.ACCENT)
                    if (prompt != null) EvidencePill(prompt.cefrRef)
                }
                Text(prompt?.enInstruction ?: "按题型完成一次本机练习",
                    style = MaterialTheme.typography.bodyMedium)
                if (t == "minimal_pair") {
                    SecondaryAction("进入听辨", onClick = onOpenMinimalPairs)
                } else if (prompt != null) {
                    SecondaryAction("开始本题型", onClick = { onStartTask(prompt.id, prompt.enInstruction) })
                }
            }
        }

        SectionTitle("能力雷达维度（自我参照）") {
            EvidencePill("${pack.prompts.size} 张题卡")
        }
        SoftCard {
            DimensionBar("精力", (snapshot.dimensionVector["energy"] ?: 0.0), "主动投入")
            DimensionBar("兴趣", (snapshot.dimensionVector["interest"] ?: 0.0), "自发探索")
            DimensionBar("坚持", (snapshot.dimensionVector["persistence"] ?: 0.0), "稳定回归")
            DimensionBar("情绪安全", (snapshot.dimensionVector["emotional_safety"] ?: 0.0), "受挫后愿意继续")
        }
        Spacer(Modifier.height(16.dp))
    }
}

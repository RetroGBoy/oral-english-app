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
import com.oralenglish.app.OralEnglishApp
import com.oralenglish.app.engine.AbilityEstimator

@Composable
fun AssessmentScreen(
    app: OralEnglishApp,
    onStartTask: (taskId: String, targetText: String?, referenceAssetId: String?, instruction: String) -> Unit,
    onOpenMinimalPairs: () -> Unit = {}
) {
    val db = app.localDb
    val scored = db.evidenceCount()
    val snapshot = AbilityEstimator.estimate(
        sessionCount = scored,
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
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = DesignTokens.Space4, vertical = DesignTokens.Space2),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Space3)
    ) {
        Column(Modifier.fillMaxWidth()) {
            BrandHeader("等级模拟", "了解自己现在的口语水平")
            Spacer(Modifier.height(DesignTokens.Space3))
            HeroCard {
                if (snapshot.levelBand == "data_accumulating") {
                    Text("数据还在积累", style = MaterialTheme.typography.headlineSmall)
                    Text("再完成 ${10 - scored.coerceAtMost(10)} 次练习，就能看到你的等级带。",
                        style = MaterialTheme.typography.bodySmall)
                    LinearProgressIndicator(
                        progress = { (scored.coerceAtMost(10) / 10f) },
                        modifier = Modifier.fillMaxWidth().height(DesignTokens.Space2)
                    )
                } else {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(DesignTokens.MAJOR)) {
                            Text("当前能力带 · ${snapshot.levelBand}",
                                style = MaterialTheme.typography.headlineSmall)
                            Spacer(Modifier.height(DesignTokens.Space1))
                            Text("继续练习，等级会随表现慢慢更新",
                                style = MaterialTheme.typography.bodySmall)
                        }
                        VisualHammer(MaterialTheme.colorScheme.primary, DesignTokens.Space5)
                    }
                }
            }
        }

        SectionTitle("四类题型")
        types.forEach { t ->
            val prompt = pack.prompts.firstOrNull { it.taskType == t }
            SoftCard {
                Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space1)) {
                    EvidencePill(typeLabels[t] ?: t, EvidenceTone.ACCENT)
                    if (prompt != null) EvidencePill(prompt.cefrRef)
                }
                Text(prompt?.enInstruction ?: "按题型完成一次练习",
                    style = MaterialTheme.typography.bodyLarge)
                if (t == "minimal_pair") {
                    SecondaryAction("进入听辨", onClick = onOpenMinimalPairs)
                } else if (prompt != null) {
                    SecondaryAction("开始本题型",
                        onClick = { onStartTask(prompt.id, null, null, prompt.enInstruction) })
                }
            }
        }

        SectionTitle("能力维度") {
            EvidencePill("${pack.prompts.size} 张题卡")
        }
        SoftCard {
            DimensionBar("精力", (snapshot.dimensionVector["energy"] ?: 0.0), "主动投入")
            DimensionBar("兴趣", (snapshot.dimensionVector["interest"] ?: 0.0), "自发探索")
            DimensionBar("坚持", (snapshot.dimensionVector["persistence"] ?: 0.0), "稳定回归")
            if (db.engagementCounts()["return_after_frustration"] ?: 0 > 0) {
                DimensionBar("情绪安全", (snapshot.dimensionVector["emotional_safety"] ?: 0.0), "受挫后愿意继续")
            } else {
                Text("情绪安全：数据还少，暂不显示", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(DesignTokens.Space5))
    }
}

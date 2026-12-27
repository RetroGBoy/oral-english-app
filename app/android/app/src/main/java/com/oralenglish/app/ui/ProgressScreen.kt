package com.oralenglish.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.oralenglish.app.OralEnglishApp
import com.oralenglish.app.engine.EngagementAnalyzer
import com.oralenglish.app.engine.PronunciationAssessment

@Composable
fun ProgressScreen(app: OralEnglishApp) {
    val db = app.localDb
    val dims = EngagementAnalyzer(db).evaluate()
    val improvements = db.recentImprovements(6)

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = DesignTokens.Space4, vertical = DesignTokens.Space2),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Space3)
    ) {
        Column(Modifier.fillMaxWidth()) {
            BrandHeader("成长与投入", "精力 / 兴趣 / 坚持 / 情绪安全")
            Spacer(Modifier.height(DesignTokens.Space3))
            HeroCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(DesignTokens.MAJOR)) {
                        Text("学习投入度四维", style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(DesignTokens.Space1))
                        Text("看看自己的练习节奏", style = MaterialTheme.typography.bodySmall)
                    }
                    VisualHammer(MaterialTheme.colorScheme.primary, DesignTokens.Space5 + DesignTokens.Space2)
                }
                // With no practice yet there is nothing to show; an empty bar must not read as a full score.
                val hasData = db.sessionCount() > 0 || db.engagementCounts().values.sum() > 0
                if (!hasData) {
                    Text("完成第一次练习后，这里就会显示你的变化",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    DimensionBar("精力", dims.energy, "主动完成练习")
                    DimensionBar("兴趣", dims.interest, "自主追加与探索")
                    DimensionBar("坚持", dims.persistence, "稳定回归")
                    // "No frustration returns" is the normal state, not evidence of a perfect score.
                    if (db.engagementCounts()["return_after_frustration"] ?: 0 > 0) {
                        DimensionBar("情绪安全", dims.emotionalSafety, "受挫后愿意继续")
                    } else {
                        Text("情绪安全：数据还少，暂不显示", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        AccuracyProgressCard(app)
        WeeklyTrendCard(app)

        SectionTitle("本周的进步") {
            EvidencePill("${improvements.size} 条")
        }
        if (improvements.isEmpty()) {
            EmptyState("慢慢来", "同一句练习两次以上，这里会显示准确度与熟练度的变化")
        } else {
            improvements.forEach { ev ->
                SoftCard(accent = true) {
                    Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space1)) {
                        EvidencePill("${ev.firstBand} → ${ev.latestBand}", EvidenceTone.SAFE)
                    }
                    Text("这句越练越稳了，共练习 ${ev.sessions} 次",
                        style = MaterialTheme.typography.bodyLarge)
                }
            }
        }

        WeekCardSection(app)
        Spacer(Modifier.height(DesignTokens.Space5))
    }
}

@Composable
private fun AccuracyProgressCard(app: OralEnglishApp) {
    val history = app.localDb.allAccuracies(12)
    SoftCard(accent = true) {
        Text("发音准确度", style = MaterialTheme.typography.titleMedium)
        if (history.isEmpty()) {
            Text("完成第一次跟读后，这里会显示准确度的变化",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            val latest = history.first()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(DesignTokens.MAJOR)) {
                    Text("$latest 分", style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.primary)
                    Text(PronunciationAssessment.titleOf(PronunciationAssessment.verdictOf(latest), 0),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (history.size > 1) {
                    val delta = latest - history.last()
                    EvidencePill("近 ${history.size} 次 ${if (delta >= 0) "+" else ""}$delta 分",
                        if (delta >= 0) EvidenceTone.SAFE else EvidenceTone.WARM)
                }
            }
            Row(
                Modifier.fillMaxWidth().height(55.dp),
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space1),
                verticalAlignment = Alignment.Bottom
            ) {
                history.take(8).reversed().forEach { score ->
                    Box(
                        Modifier.weight(1f)
                            .height((score * 0.5).dp.coerceAtLeast(4.dp))
                            .background(
                                if (score >= 90) MaterialTheme.colorScheme.tertiary
                                else MaterialTheme.colorScheme.primary,
                                RoundedCornerShape(3.dp)
                            )
                    )
                }
            }
        }
    }
}

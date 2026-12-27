package com.oralenglish.app.ui

import android.content.ClipData
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.oralenglish.app.OralEnglishApp
import com.oralenglish.app.engine.EngagementAnalyzer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val DAY = 24L * 60 * 60 * 1000

/** Start (local midnight) of the day that contains [at], stepped back by [weeksBack] whole weeks. */
private fun weekStart(at: Long, weeksBack: Int = 0): Long {
    val zone = java.util.TimeZone.getDefault().getOffset(at)
    return (at + zone) / DAY * DAY - zone - weeksBack * 7 * DAY
}

/** Four engagement dimensions over the last six weeks, drawn on a golden-ratio baseline grid. */
@Composable
fun WeeklyTrendCard(app: OralEnglishApp) {
    val analyzer = remember { EngagementAnalyzer(app.localDb) }
    val now = System.currentTimeMillis()
    val weeks = (5 downTo 0).map { back ->
        val start = weekStart(now, back)
        Triple(start, analyzer.evaluateBetween(start, start + 7 * DAY), back == 0)
    }
    val labelled = weeks.map { (start, _, thisWeek) ->
        if (thisWeek) "本周" else SimpleDateFormat("M/d", Locale.CHINA).format(Date(start))
    }
    val series = listOf(
        "精力" to weeks.map { it.second?.energy },
        "兴趣" to weeks.map { it.second?.interest },
        "坚持" to weeks.map { it.second?.persistence },
        "情绪安全" to weeks.map { it.second?.emotionalSafety }
    )
    val colors = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.tertiary,
        MaterialTheme.colorScheme.secondary,
        MaterialTheme.colorScheme.outline
    )
    val hasAny = weeks.any { it.second != null }

    SectionTitle("近 6 周投入度趋势")
    SoftCard {
        Text("没有练习的周留空，不按 0 计算。",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!hasAny) {
            Text("完成练习后，这里会出现按周的变化", style = MaterialTheme.typography.bodyMedium)
            return@SoftCard
        }
        val lineColor = MaterialTheme.colorScheme.outlineVariant
        val onSurface = MaterialTheme.colorScheme.onSurface
        Canvas(
            Modifier.fillMaxWidth().height(144.dp).semantics {
                contentDescription = series.joinToString("; ") { (name, values) ->
                    "$name：" + values.map { v -> if (v == null) "无数据" else "%.2f".format(v) }.joinToString("、")
                }
            }
        ) {
            val left = 8f
            val right = size.width - 8f
            val top = 10f
            val bottom = size.height - 6f
            fun x(i: Int) = left + (right - left) * i / (weeks.size - 1)
            fun y(v: Double) = bottom - (v.toFloat() * (bottom - top))
            // Baseline and a quiet golden-section reference line.
            drawLine(lineColor, Offset(left, bottom), Offset(right, bottom), 1f)
            val goldenY = bottom - DesignTokens.MINOR * (bottom - top)
            drawLine(lineColor, Offset(left, goldenY), Offset(right, goldenY), 1f)
            series.forEachIndexed { s, (_, values) ->
                val color = colors[s]
                val path = Path()
                var started = false
                values.forEachIndexed { i, v ->
                    if (v != null) {
                        val px = x(i) + s * 3f - 4f
                        val py = y(v) + s * 3f - 4f
                        if (!started) { path.moveTo(px, py); started = true } else path.lineTo(px, py)
                        drawCircle(color, 4f, Offset(px, py))
                    } else {
                        started = false
                    }
                }
                drawPath(path, color, style = Stroke(width = 3f, cap = StrokeCap.Round))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            labelled.forEach { label ->
                Text(label, modifier = Modifier.weight(1f), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall, color = onSurface)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space3)) {
            series.forEachIndexed { s, (name, _) ->
                Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space1)) {
                    Canvas(Modifier.height(10.dp).padding(top = 5.dp)) { drawCircle(colors[s], 4f) }
                    Text(name, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

/** One line of the week card, so the numbers can be reused for the shared text. */
data class WeekFigures(val completed: Int, val scored: Int, val activeDays: Int, val improvements: Int)

@Composable
private fun weekFigures(app: OralEnglishApp): WeekFigures {
    val start = weekStart(System.currentTimeMillis())
    val sessions = app.localDb.sessionsSince(start)
    val scored = app.localDb.scoredSince(start)
    return WeekFigures(
        completed = sessions.count { it.second != null },
        scored = scored,
        activeDays = sessions.filter { it.second != null }.map { it.first / DAY }.distinct().size,
        improvements = app.localDb.recentImprovements(20).size
    )
}

/** Short factual summary the learner may share as text, when the optional layer is active. */
@Composable
fun WeekCardSection(app: OralEnglishApp) {
    if (!app.effectLayerActive) return
    val context = LocalContext.current
    var show by remember { mutableStateOf(false) }
    val figures = weekFigures(app)
    SectionTitle("本周成绩卡")
    SoftCard(accent = true) {
        Text("把这一周自己做到的事整理成一句话。",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        PrimaryAction("查看本周成绩卡", icon = Icons.Filled.Share, onClick = { show = true })
    }
    if (show) {
        val text = "这一周我完成了 ${figures.completed} 次口语练习，坚持了 ${figures.activeDays} 天。"
        AlertDialog(
            onDismissRequest = { show = false },
            title = { Text("本周成绩卡", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Space3)) {
                    Text("完成练习 ${figures.completed} 次 · 出分 ${figures.scored} 次 · 坚持 ${figures.activeDays} 天",
                        style = MaterialTheme.typography.bodyMedium)
                    Text("可分享的文字：", style = MaterialTheme.typography.labelSmall)
                    Text(text, style = MaterialTheme.typography.bodySmall)
                    Text("分享前可以先修改；分享后内容由你使用的应用处理。",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                        clipData = ClipData.newPlainText("week card", text)
                    }
                    runCatching { context.startActivity(Intent.createChooser(send, "分享本周成绩卡")) }
                    show = false
                }) { Text("分享") }
            },
            dismissButton = { TextButton(onClick = { show = false }) { Text("关闭") } }
        )
    }
}

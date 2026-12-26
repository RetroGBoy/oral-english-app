package com.oralenglish.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.oralenglish.app.OralEnglishApp
import com.oralenglish.app.data.PairItem
import com.oralenglish.app.engine.MinimalPairEvaluator

@Composable
fun MinimalPairScreen(
    app: OralEnglishApp,
    initialPairId: String? = null,
    onClose: () -> Unit
) {
    val evaluator = remember { MinimalPairEvaluator() }
    val pairs = app.contentPack.pairs
    var pair by remember {
        mutableStateOf(pairs.firstOrNull { it.id == initialPairId } ?: pairs.firstOrNull()
            ?: PairItem("none", "ship", "sheep", "/ɪ/ vs /iː/", "A1"))
    }
    var question by remember { mutableStateOf(evaluator.nextQuestion(pair)) }
    var chosen by remember { mutableStateOf<String?>(null) }
    var streak by remember { mutableStateOf(0) }

    DisposableEffect(Unit) { onDispose { app.audioPlayer.stop() } }

    fun playSide(side: String, p: PairItem = pair) {
        val assetId = if (side == "a") p.audioA else p.audioB
        val path = assetId?.let { app.contentPack.audio[it]?.wavPath }
        if (path != null) app.audioPlayer.playAsset(path)
    }
    LaunchedEffect(question.evidenceId) { playSide(question.expectedSide) }

    fun nextPair() {
        val idx = pairs.indexOfFirst { it.id == pair.id }
        pair = if (pairs.isEmpty()) pair else pairs[(idx + 1) % pairs.size]
        question = evaluator.nextQuestion(pair)
        chosen = null
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Filled.ArrowBack, contentDescription = "返回") }
            Text("最小对立听辨", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            EvidencePill("本机判定", EvidenceTone.SAFE)
        }
        InfoLine("听一个词，选出你听到的那个；音频不上传、不保存录音")

        SoftCard(tonal = true) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                EvidencePill(pair.focus, EvidenceTone.ACCENT)
                EvidencePill("连续辨对 $streak", EvidenceTone.NEUTRAL)
            }
            Text("点击播放，听清这一个词", style = MaterialTheme.typography.titleMedium)
            PrimaryAction("播放题目音频", onClick = { playSide(question.expectedSide) })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryAction("对比听 A: ${pair.a}", onClick = { playSide("a") },
                    fillWidth = false, modifier = Modifier.weight(1f))
                SecondaryAction("对比听 B: ${pair.b}", onClick = { playSide("b") },
                    fillWidth = false, modifier = Modifier.weight(1f))
            }
        }

        SectionTitle("你听到的是？")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilterChip(
                selected = chosen == "a",
                onClick = {
                    chosen = "a"
                    val answer = evaluator.judge(question, "a")
                    streak = if (answer.correct) streak + 1 else 0
                    app.localDb.insertEngagement("pair_drill", System.currentTimeMillis(), answer.evidenceId)
                },
                label = { Text(pair.a, style = MaterialTheme.typography.titleMedium) },
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = chosen == "b",
                onClick = {
                    chosen = "b"
                    val answer = evaluator.judge(question, "b")
                    streak = if (answer.correct) streak + 1 else 0
                    app.localDb.insertEngagement("pair_drill", System.currentTimeMillis(), answer.evidenceId)
                },
                label = { Text(pair.b, style = MaterialTheme.typography.titleMedium) },
                modifier = Modifier.weight(1f)
            )
        }

        if (chosen != null) {
            val answer = evaluator.judge(question, chosen!!)
            SoftCard {
                EvidencePill(if (answer.correct) "辨听准确" else "再对比听一次",
                    if (answer.correct) EvidenceTone.SAFE else EvidenceTone.WARM)
                Text("正确词：${if (answer.expectedSide == "a") pair.a else pair.b} · 考点 ${answer.focus}",
                    style = MaterialTheme.typography.titleSmall)
                Text("下一步：${answer.nextStep}", style = MaterialTheme.typography.bodyMedium)
                Text("证据：${answer.evidenceId}", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                SecondaryAction("跟读正确词并进入下一组", onClick = { nextPair() })
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

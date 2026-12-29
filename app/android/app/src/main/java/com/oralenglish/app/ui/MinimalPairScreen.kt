package com.oralenglish.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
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
import com.oralenglish.app.OralEnglishApp
import com.oralenglish.app.data.PairItem
import com.oralenglish.app.engine.MinimalPairEvaluator

@Composable
fun MinimalPairScreen(
    app: OralEnglishApp,
    initialPairId: String? = null,
    /** Opens a repeat round for one word of a pair, with that word's demo clip as reference. */
    onShadow: (word: String, audioAssetId: String?) -> Unit = { _, _ -> },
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
    var notice by remember { mutableStateOf("") }
    val answered = chosen != null
    // Judge once per answer instead of on every recomposition.
    val answer = remember(question.evidenceId, chosen) { chosen?.let { evaluator.judge(question, it) } }

    DisposableEffect(Unit) {
        onDispose { app.audioPlayer.stop() }
    }

    fun playSide(side: String, p: PairItem = pair) {
        val word = if (side == "a") p.a else p.b
        val assetId = if (side == "a") p.audioA else p.audioB
        if (assetId != null) {
            app.playDemo(assetId, onUnavailable = { notice = "这一组暂无音频，可对照音标跟读" })
        } else {
            app.speakWord(word, onUnavailable = { notice = "这一组暂无音频，可对照音标跟读" })
        }
    }
    LaunchedEffect(question.evidenceId) { playSide(question.expectedSide) }

    fun choose(side: String) {
        if (answered) return
        chosen = side
        val a = evaluator.judge(question, side)
        streak = if (a.correct) streak + 1 else 0
        app.localDb.insertEngagement(if (a.correct) "pair_correct" else "pair_wrong", System.currentTimeMillis(), a.evidenceId)
        app.localDb.insertEngagement("pair_drill", System.currentTimeMillis(), a.evidenceId)
    }

    fun nextPair() {
        val idx = pairs.indexOfFirst { it.id == pair.id }
        pair = if (pairs.isEmpty()) pair else pairs[(idx + 1) % pairs.size]
        question = evaluator.nextQuestion(pair)
        chosen = null
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = DesignTokens.Space4, vertical = DesignTokens.Space4),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Space3)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Filled.ArrowBack, contentDescription = "返回") }
            VisualHammer(MaterialTheme.colorScheme.primary, DesignTokens.Space4)
            Spacer(Modifier.width(DesignTokens.Space2))
            Text("最小对立听辨", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        }
        InfoLine("听一个词，选出你听到的那个，再跟读一遍")
        if (notice.isNotBlank()) Text(notice, style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.error)

        HeroCard {
            Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space1)) {
                EvidencePill(pair.focus, EvidenceTone.ACCENT)
                EvidencePill("连续辨对 $streak", EvidenceTone.NEUTRAL)
            }
            Text("点击播放，听清这一个词", style = MaterialTheme.typography.titleMedium)
            PrimaryAction("播放题目音频", onClick = { playSide(question.expectedSide) })
            Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space2)) {
                SecondaryAction("对比听 A: ${pair.a}", onClick = { playSide("a") },
                    fillWidth = false, modifier = Modifier.weight(1f))
                SecondaryAction("对比听 B: ${pair.b}", onClick = { playSide("b") },
                    fillWidth = false, modifier = Modifier.weight(1f))
            }
        }

        SectionTitle("你听到的是？")
        Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space3)) {
            FilterChip(
                selected = chosen == "a",
                onClick = { choose("a") },
                enabled = !answered,
                label = { Text(pair.a, style = MaterialTheme.typography.titleMedium) },
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = chosen == "b",
                onClick = { choose("b") },
                enabled = !answered,
                label = { Text(pair.b, style = MaterialTheme.typography.titleMedium) },
                modifier = Modifier.weight(1f)
            )
        }

        answer?.let { a ->
            SoftCard(accent = true) {
                EvidencePill(if (a.correct) "辨听准确" else "再对比听一次",
                    if (a.correct) EvidenceTone.SAFE else EvidenceTone.WARM)
                Text("正确词：${if (a.expectedSide == "a") pair.a else pair.b} · ${a.focus}",
                    style = MaterialTheme.typography.titleSmall)
                Text("下一步：${a.nextStep}", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space2)) {
                    val word = if (a.expectedSide == "a") pair.a else pair.b
                    val asset = if (a.expectedSide == "a") pair.audioA else pair.audioB
                    PrimaryAction(
                        "跟读 $word", onClick = {
                            app.audioPlayer.stop()
                            onShadow(word, asset)
                        }, icon = Icons.Filled.PlayArrow,
                        fillWidth = false, modifier = Modifier.weight(1f)
                    )
                    SecondaryAction("下一组", onClick = { nextPair() }, fillWidth = false, modifier = Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(DesignTokens.Space4))
    }
}

package com.oralenglish.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import com.oralenglish.app.OralEnglishApp
import com.oralenglish.app.data.DictationItem
import com.oralenglish.app.engine.DictationEvaluator
import com.oralenglish.app.engine.DsrScheduler
import com.oralenglish.app.engine.PronunciationScorer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Offline word-bank dictation: listen, arrange the words, check every word, replay the ones missed.
 * The outcome feeds the existing DSR queue so difficult cards come back on schedule.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DictationScreen(
    app: OralEnglishApp,
    initialId: String? = null,
    reviewOnly: Boolean = false,
    onStartTask: (taskId: String, targetText: String?, referenceAssetId: String?, instruction: String) -> Unit,
    onClose: () -> Unit
) {
    val all = app.contentPack.dictations
    val due = if (reviewOnly) {
        val dueSet = app.localDb.dueDictationIds().toSet()
        all.filter { it.id in dueSet }
    } else all
    val cards = if (due.isNotEmpty()) due else all
    val startIndex = cards.indexOfFirst { it.id == initialId }.let { if (it >= 0) it else 0 }
    var index by remember { mutableIntStateOf(startIndex) }
    val picked = remember { mutableStateListOf<Int>() }
    var result by remember { mutableStateOf<DictationEvaluator.Result?>(null) }
    var showGloss by remember { mutableStateOf(false) }
    var showPhonetics by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    DisposableEffect(Unit) {
        onDispose { app.audioPlayer.stop() }
    }

    val card: DictationItem? = cards.getOrNull(index)
    fun goTo(next: Int) {
        if (next !in cards.indices) return
        app.audioPlayer.stop()
        index = next
        picked.clear()
        result = null
        showGloss = false
        showPhonetics = false
        notice = ""
    }
    fun playDemo() {
        if (card == null) return
        notice = ""
        app.sessionController.noteHelp()
        app.playCorpusDemo(card.audioAssetId, card.en, onUnavailable = { notice = "这条内容没有可用的示范音" })
    }
    fun check() {
        if (card == null || result != null) return
        val answer = picked.joinToString(" ") { card.wordBank[it] }
        val graded = DictationEvaluator.evaluate(card.en, answer)
        val at = System.currentTimeMillis()
        val updated = DsrScheduler.update(app.localDb.dsrRow(card.id), graded.quality, at)
        app.localDb.upsertDsr(updated.copy(itemId = card.id))
        app.localDb.insertEngagement("active_review", at, card.id)
        result = graded
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = DesignTokens.Space4, vertical = DesignTokens.Space4),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Space3)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
            VisualHammer(MaterialTheme.colorScheme.primary, DesignTokens.Space4)
            Spacer(Modifier.width(DesignTokens.Space2))
            Text(if (reviewOnly) "听写复习" else "听写卡片", style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f))
            if (cards.isNotEmpty()) EvidencePill("${index + 1} / ${cards.size}", EvidenceTone.NEUTRAL)
        }

        if (card == null) {
            EmptyState("暂时没有听写卡片", "先完成几轮跟读，或在内容页练习句子")
            SecondaryAction("返回", onClick = onClose)
            return@Column
        }

        HeroCard {
            EvidencePill(card.cefrRef, EvidenceTone.ACCENT)
            EvidencePill(card.domain)
            Text("听一句，把词块按顺序排好", style = MaterialTheme.typography.titleMedium)
            SecondaryAction("听示范音", onClick = { playDemo() })
            if (showGloss) {
                Text(card.zhTapOnly, style = MaterialTheme.typography.bodyMedium)
            }
            if (showPhonetics) {
                if (card.ipa.isNotBlank()) Text(card.ipa, style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (card.wordCues.isNotEmpty()) {
                    Text("发音要点：${card.wordCues.values.first()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space2)) {
                TextButtonSmall("看中文", onClick = { showGloss = !showGloss })
                if (card.ipa.isNotBlank()) TextButtonSmall("音标与要点", onClick = { showPhonetics = !showPhonetics })
            }
        }
        if (notice.isNotBlank()) {
            Text(notice, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
        }

        SoftCard {
            Text("你排的句子", style = MaterialTheme.typography.titleSmall)
            if (picked.isEmpty()) {
                Text("点下面的词块开始排列", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space2),
                    verticalArrangement = Arrangement.spacedBy(DesignTokens.Space2)
                ) {
                    picked.forEachIndexed { pos, wordIdx ->
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(DesignTokens.RadiusMd),
                            modifier = Modifier.clickable { picked.removeAt(pos); result = null }
                        ) {
                            Text(card.wordBank[wordIdx], style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = DesignTokens.Space3, vertical = DesignTokens.Space2))
                        }
                    }
                }
            }
            if (picked.isNotEmpty() && result == null) {
                TextButtonSmall("清空重排", onClick = { picked.clear() })
            }
        }

        SoftCard(tonal = true) {
            Text("词块", style = MaterialTheme.typography.titleSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space2),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Space2)
            ) {
                card.wordBank.forEachIndexed { idx, word ->
                    val used = picked.contains(idx)
                    Surface(
                        color = if (used) MaterialTheme.colorScheme.surfaceVariant
                        else MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(DesignTokens.RadiusMd),
                        modifier = Modifier.clickable(enabled = !used && result == null) {
                            picked.add(idx)
                            result = null
                        }
                    ) {
                        Text(word, style = MaterialTheme.typography.labelLarge,
                            color = if (used) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = DesignTokens.Space3, vertical = DesignTokens.Space2))
                    }
                }
            }
        }

        if (result == null) {
            PrimaryAction("核对答案", onClick = { check() }, enabled = picked.isNotEmpty(),
                icon = Icons.Filled.Check)
        } else {
            val r = result!!
            SoftCard(accent = true) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(DesignTokens.MAJOR)) {
                        Text("${r.accuracy} 分", style = MaterialTheme.typography.displayMedium,
                            color = MaterialTheme.colorScheme.primary)
                        Text(if (r.passed) "拼对了，接着把这句说出来" else "还差一点，点错词听一听",
                            style = MaterialTheme.typography.titleSmall)
                    }
                    EvidencePill(if (r.passed) "已掌握" else "加入复习",
                        if (r.passed) EvidenceTone.SAFE else EvidenceTone.WARM)
                }
                Text(r.hint, style = MaterialTheme.typography.bodyMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space2),
                    verticalArrangement = Arrangement.spacedBy(DesignTokens.Space2)
                ) {
                    r.verdicts.forEach { v ->
                        val (container, onContainer, mark) = when (v.status) {
                            PronunciationScorer.WordStatus.OK -> Triple(
                                MaterialTheme.colorScheme.tertiaryContainer,
                                MaterialTheme.colorScheme.onTertiaryContainer, "✓")
                            PronunciationScorer.WordStatus.NEEDS_WORK -> Triple(
                                MaterialTheme.colorScheme.secondaryContainer,
                                MaterialTheme.colorScheme.onSecondaryContainer, "≈")
                            PronunciationScorer.WordStatus.MISSED -> Triple(
                                MaterialTheme.colorScheme.errorContainer,
                                MaterialTheme.colorScheme.onErrorContainer, "×")
                        }
                        Surface(color = container, shape = RoundedCornerShape(50),
                            modifier = Modifier.clickable {
                                app.speakWord(v.word) { notice = "当前设备暂时不能朗读单词" }
                            }) {
                            Text("$mark ${v.word}", style = MaterialTheme.typography.labelLarge,
                                color = onContainer,
                                modifier = Modifier.padding(horizontal = DesignTokens.Space3,
                                    vertical = DesignTokens.Space2))
                        }
                    }
                }
                Text("点一个词，单独听它的读法", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space2)) {
                SecondaryAction("重排一次", onClick = { picked.clear(); result = null },
                    fillWidth = false, modifier = Modifier.weight(1f))
                SecondaryAction("跟读这句", onClick = {
                    scope.launch(Dispatchers.IO) {
                        val ref = app.corpusReference(card.audioAssetId, card.en)
                        withContext(Dispatchers.Main) {
                            onStartTask(card.id, card.en, ref, "")
                        }
                    }
                }, fillWidth = false, modifier = Modifier.weight(1f))
            }
            PrimaryAction(
                if (index + 1 < cards.size) "下一张听写卡" else "完成听写",
                onClick = { if (index + 1 < cards.size) goTo(index + 1) else onClose() }
            )
        }
        Text("词块来自真实开放语料 · 作答只留在本机", style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(DesignTokens.Space4))
    }
}

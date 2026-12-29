package com.oralenglish.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import com.oralenglish.app.OralEnglishApp
import com.oralenglish.app.data.ChunkItem
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val KINDS = listOf("跟读句库", "情境", "题卡", "最小对立", "听写卡片", "双语故事", "课程")
private val DOMAINS = listOf("全部", "travel", "daily", "work", "study", "social",
    "health", "food", "shopping", "weather", "tech", "general")
private val CEFR = listOf("全部", "A1", "A2", "B1", "B2")

@Composable
fun LearnScreen(
    app: OralEnglishApp,
    onStartTask: (taskId: String, targetText: String?, referenceAssetId: String?, instruction: String) -> Unit,
    onOpenMinimalPairs: (String?) -> Unit = {},
    onOpenImport: () -> Unit = {},
    onOpenDictation: (String?) -> Unit = {},
    onOpenStory: (String?) -> Unit = {},
    onOpenCourse: (String?) -> Unit = {}
) {
    var kind by remember { mutableStateOf(0) }
    var domain by remember { mutableStateOf("全部") }
    var cefr by remember { mutableStateOf("全部") }
    var query by remember { mutableStateOf("") }
    // Group B of AB-01 opens with the Chinese gloss shown; group A keeps it behind a tap.
    val defaultGloss = if (app.variant("AB-01") == "B") app.contentPack.chunks.map { it.id }.toSet() else emptySet<String>()
    val visibleGloss = remember(app.contentPack.version, defaultGloss.isEmpty()) { mutableStateOf(defaultGloss) }
    val provenance = remember { mutableStateOf(setOf<String>()) }
    val phonetics = remember { mutableStateOf(setOf<String>()) }
    val pack = app.contentPack
    var revision by remember { mutableIntStateOf(0) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { revision++ }
    @Suppress("UNUSED_VARIABLE") val resumeRevision = revision

    val filtered = pack.chunks.filter { c ->
        (domain == "全部" || c.domain == domain) &&
            (cefr == "全部" || c.cefrRef == cefr) &&
            (query.isBlank() || c.en.contains(query.trim(), ignoreCase = true))
    }

    // Lazy list keeps composition near the viewport so a large content pack does not stall the frame.
    var notice by remember { mutableStateOf("") }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(notice) {
        if (notice.isNotBlank()) {
            kotlinx.coroutines.delay(5000)
            notice = ""
        }
    }
    Box(Modifier.fillMaxSize()) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth()
            .padding(horizontal = DesignTokens.Space4, vertical = DesignTokens.Space2),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Space3)
    ) {
        item(key = "header") {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DesignTokens.Space3)) {
                BrandHeader("内容", "词块、情境与题卡")
                SoftCard(tonal = true) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(DesignTokens.MAJOR)) {
                            Text("练自己的句子", style = MaterialTheme.typography.titleMedium)
                            Text("粘贴英文或导入文件，自动生成示范音并逐词纠正",
                                style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(Modifier.width(DesignTokens.Space2))
                        SecondaryAction("去导入", onClick = onOpenImport,
                            fillWidth = false, modifier = Modifier.weight(DesignTokens.MINOR))
                    }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space2)) {
                    KINDS.forEachIndexed { i, label ->
                        FilterChip(
                            selected = kind == i,
                            onClick = { kind = i },
                            label = { Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false) }
                        )
                    }
                }
            }
        }
        if (kind == 0) {
            item(key = "filters") {
                Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Space2)) {
                    OutlinedTextField(
                        value = query, onValueChange = { query = it },
                        label = { Text("搜索英文表达") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(DesignTokens.RadiusMd)
                    )
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space2)) {
                        DOMAINS.forEach { d ->
                            FilterChip(selected = domain == d, onClick = { domain = d },
                                label = { Text(d, style = MaterialTheme.typography.labelLarge) })
                        }
                    }
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space2)) {
                        CEFR.forEach { c ->
                            FilterChip(selected = cefr == c, onClick = { cefr = c },
                                label = { Text(c, style = MaterialTheme.typography.labelLarge) })
                        }
                    }
                }
            }
        }
        when (kind) {
            0 -> {
                item(key = "title") { SectionTitle("跟读句库 · ${filtered.size} 条") }
                if (filtered.isEmpty()) {
                    item(key = "empty") { EmptyState("没有匹配的内容", "换个领域或等级试试") }
                }
                items(filtered, key = { it.id }) { item ->
                    ChunkCard(
                        item = item,
                        audio = pack.audio[item.audioAssetId],
                        showGloss = visibleGloss.value.contains(item.id),
                        showProvenance = provenance.value.contains(item.id),
                        showPhonetics = phonetics.value.contains(item.id),
                        onToggleGloss = {
                            visibleGloss.value = visibleGloss.value.toMutableSet().also { st ->
                                if (!st.add(item.id)) st.remove(item.id)
                            }
                            app.logExperiment("card_view", experimentIds = arrayOf("AB-01"))
                            if (item.id in visibleGloss.value) app.logExperiment("gloss_click", experimentIds = arrayOf("AB-01"))
                        },
                        onToggleProvenance = {
                            provenance.value = provenance.value.toMutableSet().also { st ->
                                if (!st.add(item.id)) st.remove(item.id)
                            }
                        },
                        onTogglePhonetics = {
                            phonetics.value = phonetics.value.toMutableSet().also { st ->
                                if (!st.add(item.id)) st.remove(item.id)
                            }
                        },
                        onPlay = {
                            notice = ""
                            app.logExperiment("card_view", experimentIds = arrayOf("AB-01"))
                            app.playCorpusDemo(item.audioAssetId, item.en,
                                onUnavailable = { notice = "这条示范音暂时不可用" })
                        },
                        onStart = {
                            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                val ref = app.corpusReference(item.audioAssetId, item.en)
                                withContext(kotlinx.coroutines.Dispatchers.Main) {
                                    onStartTask(item.id, item.en, ref, "")
                                }
                            }
                        }
                    )
                }
            }
            1 -> {
                item(key = "title") { SectionTitle("情境 · ${pack.scenes.size} 个") }
                items(pack.scenes, key = { it.id }) { s ->
                    val linkedPrompt = pack.prompts.firstOrNull { it.sceneRef == s.id }
                    SoftCard {
                        Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space1)) {
                            EvidencePill(s.cefrRef, EvidenceTone.ACCENT)
                            EvidencePill(s.domain)
                        }
                        Text(s.title, style = MaterialTheme.typography.titleMedium)
                        Text(s.enPrompt, style = MaterialTheme.typography.bodyLarge)
                        SecondaryAction("按此情境开口", onClick = {
                            onStartTask(linkedPrompt?.id ?: s.id, null, null, s.enPrompt)
                        })
                    }
                }
            }
            2 -> {
                item(key = "title") { SectionTitle("题卡 · ${pack.prompts.size} 张") }
                items(pack.prompts, key = { it.id }) { p ->
                    SoftCard {
                        Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space1)) {
                            EvidencePill(p.taskType, EvidenceTone.WARM)
                            if (p.cefrRef.isNotBlank()) EvidencePill(p.cefrRef, EvidenceTone.ACCENT)
                            if (p.domain.isNotBlank()) EvidencePill(p.domain)
                        }
                        Text(p.enInstruction, style = MaterialTheme.typography.bodyLarge)
                        Text("准备 ${p.prepSeconds} 秒 · 自由表达，没有标准答案", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        SecondaryAction("开始本题卡", onClick = { onStartTask(p.id, null, null, p.enInstruction) })
                    }
                }
            }
            3 -> {
                item(key = "title") { SectionTitle("最小对立对 · ${pack.pairs.size} 组") }
                items(pack.pairs, key = { it.id }) { pair ->
                    SoftCard {
                        Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space1)) {
                            EvidencePill(pair.focus, EvidenceTone.ACCENT)
                            EvidencePill("听辨 + 跟读")
                        }
                        Text("${pair.a}  /  ${pair.b}", style = MaterialTheme.typography.titleLarge)
                        SecondaryAction("开始听辨", onClick = { onOpenMinimalPairs(pair.id) })
                    }
                }
            }
            4 -> {
                item(key = "title") { SectionTitle("听写卡片 · ${pack.dictations.size} 张") }
                items(pack.dictations, key = { it.id }) { card ->
                    SoftCard {
                        Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space1)) {
                            EvidencePill(card.cefrRef, EvidenceTone.ACCENT)
                            EvidencePill(card.domain)
                            if (card.audioAssetId != null) EvidencePill("真人示范音", EvidenceTone.SAFE)
                        }
                        Text("听音排词 · ${card.wordBank.size} 个词块", style = MaterialTheme.typography.titleMedium)
                        SecondaryAction("开始听写", onClick = { onOpenDictation(card.id) })
                    }
                }
            }
            5 -> {
                item(key = "title") { SectionTitle("双语小故事 · ${pack.stories.size} 篇") }
                items(pack.stories, key = { it.id }) { s ->
                    SoftCard {
                        Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space1)) {
                            EvidencePill(s.ageBand, EvidenceTone.ACCENT)
                            EvidencePill(s.cefrRef)
                            EvidencePill("${s.sentences.size} 句", EvidenceTone.NEUTRAL)
                        }
                        Text(s.title, style = MaterialTheme.typography.titleMedium)
                        Text(s.sentences.firstOrNull()?.en.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium)
                        SecondaryAction("打开阅读", onClick = { onOpenStory(s.id) })
                    }
                }
            }
            else -> {
                item(key = "title") { SectionTitle("课程路径 · ${pack.courses.size} 门") }
                items(pack.courses, key = { it.id }) { c ->
                    val done = app.localDb.completedCourseStages(c.id).size.also { resumeRevision }
                    SoftCard(accent = done == 4) {
                        Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space1)) {
                            EvidencePill(c.ageBand, EvidenceTone.ACCENT)
                            EvidencePill(c.cefrRef)
                            EvidencePill("$done / 4", if (done == 4) EvidenceTone.SAFE else EvidenceTone.NEUTRAL)
                        }
                        Text(c.title, style = MaterialTheme.typography.titleMedium)
                        Text("导入 → 示范 → 练习 → 小测", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        SecondaryAction(if (done == 0) "开始这一课" else "继续这一课",
                            onClick = { onOpenCourse(c.id) })
                    }
                }
            }
        }
        item(key = "footer") { Spacer(Modifier.height(DesignTokens.Space5)) }
    }
    if (notice.isNotBlank()) {
        Surface(
            modifier = Modifier.align(Alignment.BottomCenter).padding(DesignTokens.Space3),
            shape = RoundedCornerShape(DesignTokens.RadiusMd),
            color = MaterialTheme.colorScheme.errorContainer,
            tonalElevation = 0.dp
        ) {
            Text(notice, modifier = Modifier.padding(horizontal = DesignTokens.Space4, vertical = DesignTokens.Space3),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
        }
    }
    }
}

@Composable
private fun ChunkCard(
    item: ChunkItem,
    audio: com.oralenglish.app.data.AudioMeta?,
    showGloss: Boolean,
    showProvenance: Boolean,
    showPhonetics: Boolean,
    onToggleGloss: () -> Unit,
    onToggleProvenance: () -> Unit,
    onTogglePhonetics: () -> Unit,
    onPlay: () -> Unit,
    onStart: () -> Unit
) {
    SoftCard {
        Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space1)) {
            EvidencePill(item.cefrRef, EvidenceTone.ACCENT)
            EvidencePill(item.domain)
            if (audio != null) EvidencePill("真人示范音", EvidenceTone.SAFE)
        }
        Text(item.en, style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space2)) {
            if (item.zhTapOnly.isNotBlank()) {
                SecondaryAction("中文释义", onClick = onToggleGloss, fillWidth = false, modifier = Modifier.weight(1f))
            }
            PrimaryAction(
                if (audio != null) "听示范音" else "听本机示范音", onClick = onPlay,
                icon = Icons.Filled.PlayArrow, fillWidth = false, modifier = Modifier.weight(1f)
            )
        }
        // Chinese gloss is NOT in the Compose tree unless explicitly tapped.
        if (showGloss && item.zhTapOnly.isNotBlank()) {
            Box(
                Modifier.fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(DesignTokens.RadiusMd))
                    .padding(horizontal = DesignTokens.Space3, vertical = DesignTokens.Space3)
            ) {
                Text(item.zhTapOnly, style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic)
            }
        }
        if (showPhonetics && item.ipa.isNotBlank()) {
            Box(
                Modifier.fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(DesignTokens.RadiusMd))
                    .padding(horizontal = DesignTokens.Space3, vertical = DesignTokens.Space3)
            ) {
                Text(item.ipa, style = MaterialTheme.typography.bodyMedium)
                if (item.wordCues.isNotEmpty()) {
                    Text("发音要点：${item.wordCues.values.first()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space2)) {
            if (item.ipa.isNotBlank()) TextButtonSmall("音标与要点", onClick = onTogglePhonetics)
            TextButtonSmall("内容来源", onClick = onToggleProvenance)
            TextButtonSmall("开始跟读", onClick = onStart)
        }
        if (showProvenance) {
            Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Space1)) {
                Text("来源：${item.sourceId}", style = MaterialTheme.typography.labelSmall)
                if (item.attribution.isNotBlank()) {
                    Text("署名：${item.attribution}", style = MaterialTheme.typography.labelSmall)
                }
                if (audio != null && audio.attribution.isNotBlank() && audio.attribution != item.attribution) {
                    Text("录音署名：${audio.attribution}", style = MaterialTheme.typography.labelSmall)
                }
                Text("许可：${item.license} · 审核：${item.reviewStatus}",
                    style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
fun TextButtonSmall(text: String, onClick: () -> Unit) {
    androidx.compose.material3.TextButton(
        onClick = onClick,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = DesignTokens.Space1, vertical = DesignTokens.Space1)
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall)
    }
}

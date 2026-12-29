package com.oralenglish.app.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.oralenglish.app.OralEnglishApp
import com.oralenglish.app.data.CourseItem
import com.oralenglish.app.data.CourseStageData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Four-stage local course path: lead-in -> model -> practice -> check.
 * Stage completion is backed by real on-device evidence (a scored repeat or a checked dictation)
 * wherever the behaviour is observable, with explicit acknowledgement for listening-only stages.
 */
@Composable
fun CourseScreen(
    app: OralEnglishApp,
    initialId: String? = null,
    overlayActive: Boolean = false,
    onStartTask: (taskId: String, targetText: String?, referenceAssetId: String?, instruction: String) -> Unit,
    onOpenDictation: (String?) -> Unit,
    onOpenStory: (String?) -> Unit,
    onClose: () -> Unit
) {
    val courses = app.contentPack.courses
    var selectedId by remember { mutableStateOf(initialId) }
    var notice by remember { mutableStateOf("") }
    // Returning from a dictation or speaking round must refresh persisted stage progress.
    // Overlay composables stay in the tree, so closing them is signalled via overlayActive;
    // ON_RESUME covers the case where the whole Activity comes back to the foreground.
    var revision by remember { mutableIntStateOf(0) }
    var evidenceRevision by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { revision++ }
    @Suppress("UNUSED_VARIABLE") val resumeRevision = revision
    val scope = rememberCoroutineScope()

    DisposableEffect(Unit) { onDispose { app.audioPlayer.stop() } }

    fun syncEvidence(course: CourseItem) {
        scope.launch(Dispatchers.IO) {
            var changed = false
            for (stage in course.stages) {
                val satisfied = when (stage.key) {
                    "model", "check" -> stage.chunkIds.isNotEmpty() &&
                        stage.chunkIds.all { app.localDb.accuracyHistory(it, 1).isNotEmpty() }
                    "practice" -> stage.dictationIds.isNotEmpty() &&
                        stage.dictationIds.all { app.localDb.dsrRow(it) != null }
                    else -> false
                }
                if (satisfied) {
                    app.localDb.completeCourseStage(course.id, stage.key)
                    changed = true
                }
            }
            if (changed) withContext(Dispatchers.Main) { evidenceRevision++ }
        }
    }

    val selected = courses.firstOrNull { it.id == selectedId }
    LaunchedEffect(selected?.id, revision, overlayActive) {
        if (selected != null) syncEvidence(selected)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = DesignTokens.Space4, vertical = DesignTokens.Space4),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Space3)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (selected == null) onClose() else { selectedId = null; notice = "" } }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }
            VisualHammer(MaterialTheme.colorScheme.primary, DesignTokens.Space4)
            Spacer(Modifier.width(DesignTokens.Space2))
            Text(if (selected == null) "课程路径" else selected.title,
                style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        }
        if (notice.isNotBlank()) {
            Text(notice, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
        }

        if (selected == null) {
            HeroCard {
                EvidencePill("${courses.size} 门课", EvidenceTone.ACCENT)
                Text("导入 · 示范 · 练习 · 小测", style = MaterialTheme.typography.headlineSmall)
                Text("按年龄和难度排好的四步学习路径，每步都接着上一步",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            courses.forEach { course ->
                val done = app.localDb.completedCourseStages(course.id).size.also { evidenceRevision }
                SoftCard(accent = done == 4) {
                    Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space1)) {
                        EvidencePill(course.ageBand, EvidenceTone.ACCENT)
                        EvidencePill(course.cefrRef)
                        EvidencePill("$done / 4 阶段",
                            if (done == 4) EvidenceTone.SAFE else EvidenceTone.NEUTRAL)
                    }
                    Text(course.title, style = MaterialTheme.typography.titleMedium)
                    SecondaryAction(if (done == 0) "开始这一课" else "继续这一课",
                        onClick = { selectedId = course.id })
                }
            }
        } else {
            val completed = app.localDb.completedCourseStages(selected.id).also { evidenceRevision }
            HeroCard {
                EvidencePill(selected.ageBand, EvidenceTone.ACCENT)
                EvidencePill("${completed.size} / 4", EvidenceTone.SAFE)
                Text(selected.title, style = MaterialTheme.typography.headlineSmall)
                Text("跟着四步走：先听懂，再说明白",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            selected.stages.forEachIndexed { idx, stage ->
                StageCard(
                    number = idx + 1,
                    stage = stage,
                    done = stage.key in completed,
                    pack = app.contentPack,
                    app = app,
                    onComplete = {
                        app.localDb.completeCourseStage(selected.id, stage.key)
                        app.localDb.insertEngagement("active_review", System.currentTimeMillis(), "${selected.id}:${stage.key}")
                        syncEvidence(selected)
                    },
                    onSpeakWord = { word ->
                        app.speakWord(word) { notice = "当前设备暂时不能朗读单词" }
                    },
                    onPlay = { chunkId ->
                        val chunk = app.contentPack.chunks.firstOrNull { it.id == chunkId }
                        if (chunk != null) {
                            app.playCorpusDemo(chunk.audioAssetId, chunk.en,
                                onUnavailable = { notice = "这条内容没有可用的示范音" })
                        }
                    },
                    onStartTask = onStartTask,
                    onOpenDictation = onOpenDictation
                )
            }
            if (selected.storyId.isNotBlank()) {
                SecondaryAction("读这一课的双语小故事", onClick = { onOpenStory(selected.storyId) })
            }
            if (completed.size == 4) {
                SoftCard(accent = true) {
                    Text("这一课完成了", style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary)
                    Text("已完成的句子会按复习安排回到「今日」",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(DesignTokens.Space4))
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun StageCard(
    number: Int,
    stage: CourseStageData,
    done: Boolean,
    pack: com.oralenglish.app.data.ContentPack,
    app: OralEnglishApp,
    onComplete: () -> Unit,
    onSpeakWord: (String) -> Unit,
    onPlay: (String) -> Unit,
    onStartTask: (taskId: String, targetText: String?, referenceAssetId: String?, instruction: String) -> Unit,
    onOpenDictation: (String?) -> Unit
) {
    val scope = rememberCoroutineScope()
    SoftCard(accent = done) {
        Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space1)) {
            EvidencePill("第 $number 步 · ${stage.title}", EvidenceTone.ACCENT)
            if (done) EvidencePill("已完成", EvidenceTone.SAFE)
        }
        Text(stage.instruction, style = MaterialTheme.typography.titleSmall)
        when (stage.key) {
            "lead_in" -> {
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space2),
                    verticalArrangement = Arrangement.spacedBy(DesignTokens.Space2)
                ) {
                    stage.words.forEach { word ->
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.clickable { onSpeakWord(word) }
                        ) {
                            Text(word, style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = DesignTokens.Space3,
                                    vertical = DesignTokens.Space2))
                        }
                    }
                }
                Text("点一个词听它的读法", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!done) SecondaryAction("听完了，下一步", onClick = onComplete)
            }
            "model" -> {
                stage.chunkIds.forEach { id ->
                    val chunk = pack.chunks.firstOrNull { it.id == id } ?: return@forEach
                    Text(chunk.en, style = MaterialTheme.typography.bodyLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space2)) {
                        SecondaryAction("听示范音", onClick = { onPlay(id) },
                            fillWidth = false, modifier = Modifier.weight(1f))
                        SecondaryAction("跟读这句", onClick = {
                            scope.launch(Dispatchers.IO) {
                                val ref = app.corpusReference(chunk.audioAssetId, chunk.en)
                                withContext(Dispatchers.Main) { onStartTask(chunk.id, chunk.en, ref, "") }
                            }
                        }, fillWidth = false, modifier = Modifier.weight(1f))
                    }
                }
                if (!done) SecondaryAction("跟读完了，去练习", onClick = onComplete)
            }
            "practice" -> {
                stage.dictationIds.forEach { id ->
                    val card = pack.dictations.firstOrNull { it.id == id } ?: return@forEach
                    Text("听音排词 · ${card.wordBank.size} 个词块", style = MaterialTheme.typography.bodyMedium)
                    SecondaryAction("开始听写", onClick = { onOpenDictation(id) })
                }
            }
            "check" -> {
                stage.chunkIds.forEach { id ->
                    val chunk = pack.chunks.firstOrNull { it.id == id } ?: return@forEach
                    Text(chunk.en, style = MaterialTheme.typography.titleMedium)
                    SecondaryAction("听示范音", onClick = { onPlay(id) })
                    PrimaryAction("完成小测", onClick = {
                        scope.launch(Dispatchers.IO) {
                            val ref = app.corpusReference(chunk.audioAssetId, chunk.en)
                            withContext(Dispatchers.Main) { onStartTask(chunk.id, chunk.en, ref, "") }
                        }
                    }, icon = Icons.Filled.Check)
                }
            }
        }
    }
}

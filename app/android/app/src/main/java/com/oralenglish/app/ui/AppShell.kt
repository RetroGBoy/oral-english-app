package com.oralenglish.app.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.oralenglish.app.OralEnglishApp
import com.oralenglish.app.engine.SessionState
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private val TABS = listOf("今日", "内容", "测评", "成果", "设置")

@Composable
fun AppShell(app: OralEnglishApp) {
    // Subscribe to persisted-setting changes so gate/consent/toggle edits redraw the UI.
    @Suppress("UNUSED_VARIABLE") val settingsRevision = app.settingsRevision
    var tab by remember { mutableStateOf(0) }
    var showSession by remember { mutableStateOf(false) }
    var showPairs by remember { mutableStateOf(false) }
    var showImport by remember { mutableStateOf(false) }
    var showDictation by remember { mutableStateOf(false) }
    var dictationInitialId by remember { mutableStateOf<String?>(null) }
    var dictationReviewOnly by remember { mutableStateOf(false) }
    var showStory by remember { mutableStateOf(false) }
    var storyInitialId by remember { mutableStateOf<String?>(null) }
    var showCourse by remember { mutableStateOf(false) }
    var courseInitialId by remember { mutableStateOf<String?>(null) }
    var pairInitialId by remember { mutableStateOf<String?>(null) }
    var activeTaskId by remember { mutableStateOf("ck1_001") }
    var activePrompt by remember { mutableStateOf<String?>(null) }
    var activeReference by remember { mutableStateOf<String?>(null) }
    var activeInstruction by remember { mutableStateOf("") }
    val contentReady by app.contentReady.collectAsStateWithLifecycle()

    /** [targetText] null means a free-speaking task; [instruction] is what the learner is asked to do. */
    fun openTask(id: String, targetText: String?, referenceAssetId: String? = null, instruction: String = "") {
        activeTaskId = id
        activePrompt = targetText
        activeReference = referenceAssetId ?: targetText?.let { "aud_$id" }
        activeInstruction = instruction
        showSession = true
        app.audioPlayer.stop()
    }
    fun openPairs(pairId: String? = null) {
        pairInitialId = pairId
        showPairs = true
    }

    BackHandler(enabled = showSession || showImport || showPairs || showDictation || showStory || showCourse) {
        if (showSession && (app.sessionController.ui.value.state == SessionState.CAPTURE ||
                    app.sessionController.ui.value.state == SessionState.ON_DEVICE_EVAL)) {
            app.sessionController.abort()
        }
        // System back closes one layer at a time, like the on-screen buttons do.
        when {
            showSession -> { app.sessionController.noteClosed(); showSession = false }
            showCourse -> showCourse = false
            showStory -> showStory = false
            showDictation -> showDictation = false
            showImport -> showImport = false
            else -> showPairs = false
        }
    }

    if (!app.ageGateDone) {
        AgeGateScreen(onSelect = { tier ->
            app.minorMode = tier != "ADULT"
            app.childSensitive = tier == "CHILD_SENSITIVE"
            app.ageGateDone = true
        })
        return
    }
    if (app.consentVersion.isEmpty() && !app.readOnlyMode) {
        ConsentScreen(
            onAccept = {
                app.consentVersion = "v1.0"
                app.readOnlyMode = false
                app.localDb.localUserId()
            },
            onReadOnly = {
                app.readOnlyMode = true
                tab = 1
            }
        )
        return
    }
    if (app.readOnlyMode) {
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = DesignTokens.Space4, vertical = DesignTokens.Space3),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VisualHammer(MaterialTheme.colorScheme.primary, DesignTokens.Space4)
                Spacer(Modifier.width(DesignTokens.Space2))
                Text("仅浏览模式", modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = {
                    app.consentVersion = "v1.0"
                    app.readOnlyMode = false
                    app.localDb.localUserId()
                }) { Text("开始练习") }
            }
            LearnScreen(app = app, onStartTask = { _, _, _, _ -> /* read-only browsing only */ })
        }
        return
    }

    // Content is verified on a background thread; show a plain loading state until it is ready.
    if (!contentReady) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(DesignTokens.Space3)) {
                VisualHammer(MaterialTheme.colorScheme.primary, DesignTokens.Space6)
                Text("加载中…", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            }
        }
        return
    }

    LaunchedEffect(Unit) { app.markFirstFrame() }

    Scaffold(
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                TABS.forEachIndexed { index, label ->
                    NavigationBarItem(
                        selected = tab == index,
                        onClick = { tab = index },
                        label = { Text(label) },
                        icon = TabGlyph(index, tab == index)
                    )
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(padding)) {
            if (app.contentErrorCode != null) {
                Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = DesignTokens.Space4, vertical = DesignTokens.Space3)) {
                    Text("内容加载遇到问题，已切换到可用版本",
                        color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodySmall)
                }
            }
            when (tab) {
                0 -> TodayScreen(app = app, onStartTask = ::openTask,
                    onOpenContent = { tab = 1 }, onOpenMinimalPairs = { openPairs() },
                    onOpenImport = { showImport = true },
                    onOpenDictation = { id, review -> dictationInitialId = id; dictationReviewOnly = review; showDictation = true },
                    onOpenCourse = { id -> courseInitialId = id; showCourse = true })
                1 -> LearnScreen(app = app, onStartTask = ::openTask,
                    onOpenMinimalPairs = { openPairs(it) }, onOpenImport = { showImport = true },
                    onOpenDictation = { id -> dictationInitialId = id; dictationReviewOnly = false; showDictation = true },
                    onOpenStory = { id -> storyInitialId = id; showStory = true },
                    onOpenCourse = { id -> courseInitialId = id; showCourse = true })
                2 -> AssessmentScreen(app = app, onStartTask = ::openTask, onOpenMinimalPairs = { openPairs() })
                3 -> ProgressScreen(app = app)
                4 -> SettingsScreen(app = app)
            }
        }
    }

    val shadowScope = rememberCoroutineScope()
    // A practice round opened from the listening page is drawn above it; closing the round
    // (button or system back) returns the learner to the pair they were on.
    if (showPairs) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            MinimalPairScreen(app = app, initialPairId = pairInitialId,
                onShadow = { word, assetId ->
                    shadowScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                        val ref = assetId ?: app.importedContent.syntheticReference(word)
                        withContext(kotlinx.coroutines.Dispatchers.Main) {
                            val key = ref?.removePrefix("aud_") ?: word.hashCode().toString()
                            openTask("pair_$key", word, ref)
                        }
                    }
                },
                onClose = { showPairs = false })
        }
    }
    if (showCourse) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            CourseScreen(app = app, initialId = courseInitialId,
                overlayActive = showSession || showDictation || showStory,
                onStartTask = { id, text, ref, instruction -> openTask(id, text, ref, instruction) },
                onOpenDictation = { id -> dictationInitialId = id; dictationReviewOnly = false; showDictation = true },
                onOpenStory = { id -> storyInitialId = id; showStory = true },
                onClose = { showCourse = false })
        }
    }
    if (showImport) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            ImportScreen(
                app = app,
                onStartTask = { id, text, ref -> openTask(id, text, ref) },
                onClose = { showImport = false }
            )
        }
    }
    if (showDictation) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            DictationScreen(app = app, initialId = dictationInitialId, reviewOnly = dictationReviewOnly,
                onStartTask = { id, text, ref, instruction -> openTask(id, text, ref, instruction) },
                onClose = { showDictation = false })
        }
    }
    if (showStory) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            StoryScreen(app = app, initialId = storyInitialId,
                onStartTask = { id, text, ref, instruction -> openTask(id, text, ref, instruction) },
                onClose = { showStory = false })
        }
    }
    if (showSession) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            SessionScreen(app = app, taskId = activeTaskId, targetText = activePrompt,
                instruction = activeInstruction, referenceAssetId = activeReference,
                onClose = { app.sessionController.noteClosed(); showSession = false })
        }
    }
}

@Composable
private fun ConsentScreen(onAccept: () -> Unit, onReadOnly: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = DesignTokens.Space5, vertical = DesignTokens.Space6),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Space4)
    ) {
        VisualHammer(MaterialTheme.colorScheme.primary, 88.dp)
        Text("把学过的词，真正说出来", style = MaterialTheme.typography.displayLarge)
        Text("每天几分钟，跟着示范音练一句，慢慢说成自己的话。",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(DesignTokens.Space3))
        PrimaryAction("开始使用", onClick = onAccept)
        SecondaryAction("先随便看看", onClick = onReadOnly)
    }
}

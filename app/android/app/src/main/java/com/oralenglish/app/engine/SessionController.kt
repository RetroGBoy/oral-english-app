package com.oralenglish.app.engine

import com.oralenglish.app.audio.AudioCapture
import com.oralenglish.app.data.LocalDb
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class SessionState {
    IDLE, PREPARE, CAPTURE, ON_DEVICE_EVAL, FEEDBACK, REPAIR_RETRY, SUMMARY, DEGRADED, ABORTED
}

data class SessionUiState(
    val state: SessionState = SessionState.IDLE,
    val taskId: String = "",
    val taskPrompt: String = "",
    val prepSecondsLeft: Int = 0,
    val statusMessage: String = "",
    val evalResult: EvalResult? = null,
    val feedback: FeedbackMessage? = null,
    val selfRating: Int = 3,
    val errorCode: String? = null,
    val repaired: Boolean = false,
    /** True while the on-device word listener is still running, so the UI can say so. */
    val analyzing: Boolean = false,
    /** True when the task is "repeat this sentence"; false for a free-speaking task. */
    val isRepeat: Boolean = true,
    /** Accuracy of the previous attempt on this same sentence, for retry comparison. */
    val previousAccuracy: Int? = null
)

/**
 * Drives app/core/spec/state_machine.json "session" on-device.
 * AudioHandle is created in memory, consumed by OnDeviceEval and released on every terminal path.
 */
class SessionController(
    private val db: LocalDb,
    private val capture: AudioCapture,
    private val eval: OnDeviceEval,
    private val minorMode: () -> Boolean,
    private val effectLayerEnabled: () -> Boolean,
    private val engagement: EngagementAnalyzer = EngagementAnalyzer(db),
    /** Records a coarse event for every experiment; never words or item traces. */
    private val logEvent: (type: String, value: Double?) -> Unit = { _, _ -> },
    /** Records a coarse event for some experiments only. */
    private val logScoped: (ids: List<String>, type: String) -> Unit = { _, _ -> },
    /** Called after a scored round is stored. */
    private val onScored: (taskId: String, band: Int, at: Long, firstAttempt: Boolean, durationSec: Int) -> Unit =
        { _, _, _, _, _ -> },
    /** AB-03 group B: the round's feedback is shown once at the end instead of straight after speaking. */
    private val deferredFeedback: () -> Boolean = { false },
    /** AB-07 group B: reviews come back sooner. */
    private val intervalScale: () -> Double = { 1.0 },
    /** True when today's plan is already complete, so this round is an extra the learner chose. */
    private val voluntaryExtra: () -> Boolean = { false }
) {
    private val scope = CoroutineScope(Dispatchers.Main + Job())
    private val composer = FeedbackComposer(db)
    private val _ui = MutableStateFlow(SessionUiState())
    val ui: StateFlow<SessionUiState> = _ui.asStateFlow()

    private var startedAt = 0L
    private var currentSessionId = ""
    private var timerJob: Job? = null
    private var referenceAssetId: String? = null
    private var targetText: String? = null

    /**
     * [targetText] is the sentence to repeat. Pass null for an open-ended task such as a role-play,
     * where there is no correct answer and the learner speaks freely.
     */
    fun startTask(
        taskId: String, targetText: String?,
        referenceAssetId: String? = targetText?.let { "aud_$taskId" }, prepSeconds: Int = 5
    ) {
        this.referenceAssetId = referenceAssetId
        this.targetText = targetText
        timerJob?.cancel()
        capture.abort()
        currentSessionId = "ses_" + java.util.UUID.randomUUID().toString().replace("-", "")
        startedAt = System.currentTimeMillis()
        logEvent("session_start", null)
        if (voluntaryExtra()) {
            logScoped(listOf("AB-05", "AB-06"), "voluntary_extra")
            db.insertEngagement("voluntary_extra", System.currentTimeMillis())
        }
        _ui.value = SessionUiState(
            state = SessionState.PREPARE,
            taskId = taskId,
            taskPrompt = targetText ?: "",
            isRepeat = targetText != null,
            prepSecondsLeft = prepSeconds,
            statusMessage = if (targetText == null) "准备开口：按自己的节奏说"
                else "先听一遍示范音，再按自己的节奏跟读"
        )
        timerJob = scope.launch {
            for (s in prepSeconds downTo 1) {
                delay(1000)
                if (_ui.value.state != SessionState.PREPARE) return@launch
                _ui.value = _ui.value.copy(prepSecondsLeft = s - 1)
            }
            if (_ui.value.state == SessionState.PREPARE) enterCapture()
        }
    }

    fun enterCapture() {
        timerJob?.cancel()
        _ui.value = _ui.value.copy(
            state = SessionState.CAPTURE,
            statusMessage = "正在录音（最多 10 秒）"
        )
        // Whatever ends the recording (maximum length reached, silent microphone, watchdog), the
        // round moves on by itself; the learner never has to press anything to leave "recording".
        capture.start(
            onError = { code ->
                scope.launch {
                    val degraded = code == AudioCapture.E_CAPTURE_FAILED
                    _ui.value = _ui.value.copy(
                        state = if (degraded) SessionState.DEGRADED else _ui.value.state,
                        errorCode = code,
                        statusMessage = if (degraded) "麦克风没有录到声音，改用自评与示范音对比继续"
                            else "请授予麦克风权限，或改用自评"
                    )
                }
            },
            onFinished = { scope.launch { finishCapture() } }
        )
    }

    fun finishCapture() {
        if (_ui.value.state != SessionState.CAPTURE) return
        val handle = capture.stop()
        if (handle == null) {
            enterDegraded("E-1002")
            return
        }
        _ui.value = _ui.value.copy(
            state = SessionState.ON_DEVICE_EVAL, analyzing = true,
            statusMessage = "正在听你的声音…"
        )
        scope.launch {
            val result = withContext(Dispatchers.Default) {
                eval.evaluate(_ui.value.taskId, targetText, referenceAssetId, handle)
            }
            if (result.outcome == EvalOutcome.DEGRADED_SELF_COMPARE) {
                enterDegraded("E-1003")
                return@launch
            }
            val feedback = composer.compose(
                result = result,
                taskId = _ui.value.taskId,
                sessionId = currentSessionId,
                minorMode = minorMode(),
                effectLayerEnabled = effectLayerEnabled(),
                maxToneTier = engagement.evaluate().maxToneTier
            )
            db.insertSession(
                sessionId = currentSessionId,
                taskId = _ui.value.taskId,
                startedAt = startedAt,
                completedAt = System.currentTimeMillis(),
                intelligibility = result.intelligibility,
                hintLevel = result.hintLevel,
                repaired = _ui.value.repaired,
                selfRating = null,
                degradedMode = null,
                accuracy = result.accuracy
            )
            val quality = result.intelligibility ?: 2
            val at = System.currentTimeMillis()
            onScored(
                _ui.value.taskId, quality, at, db.bandHistory(_ui.value.taskId, 50).size <= 1,
                ((at - startedAt) / 1000L).toInt()
            )
            if (db.weeklyT3Count(at) > FeedbackComposer.T3_WEEKLY_MAX) {
                logScoped(listOf("AB-05"), "t3_overflow")
            }
            val updated = DsrScheduler.update(db.dsrRow(_ui.value.taskId), quality, at, intervalScale())
            db.upsertDsr(updated.copy(itemId = _ui.value.taskId))
            _ui.value = _ui.value.copy(
                // Pronunciation corrections are core training now: every round shows accuracy and
                // per-word feedback immediately (2.0 product decision supersedes delayed AB-03).
                state = SessionState.FEEDBACK,
                analyzing = false,
                evalResult = result,
                feedback = feedback,
                statusMessage = result.verdictTitle.ifBlank { "准确度 ${result.accuracy ?: quality * 25} 分" }
            )
        }
    }

    fun retryRepair() {
        if (_ui.value.state != SessionState.FEEDBACK) return
        _ui.value = _ui.value.copy(
            state = SessionState.REPAIR_RETRY,
            repaired = true,
            previousAccuracy = _ui.value.evalResult?.accuracy,
            statusMessage = "再试一次：把刚才标出的词读准"
        )
        db.insertEngagement("return_after_frustration", System.currentTimeMillis(), _ui.value.evalResult?.evidenceId)
        logScoped(listOf("AB-03", "AB-04"), "repair_retry")
        scope.launch {
            delay(300)
            enterCapture()
        }
    }

    fun complete() {
        if (_ui.value.state != SessionState.FEEDBACK && _ui.value.state != SessionState.DEGRADED) return
        if (_ui.value.state == SessionState.DEGRADED) commitDegraded()
        timerJob?.cancel()
        _ui.value = _ui.value.copy(state = SessionState.SUMMARY, statusMessage = "本次练习已完成")
    }

    fun setSelfRating(rating: Int) {
        _ui.value = _ui.value.copy(selfRating = rating.coerceIn(1, 5))
    }

    /** Leaving while still recording or analysing counts as giving up on the round. */
    fun abort() {
        if (_ui.value.state == SessionState.CAPTURE || _ui.value.state == SessionState.ON_DEVICE_EVAL) {
            logEvent("frustration_exit", null)
        }
        timerJob?.cancel()
        capture.abort()
        _ui.value = SessionUiState(
            state = SessionState.ABORTED,
            statusMessage = "已取消本次练习"
        )
    }

    private fun enterDegraded(code: String) {
        timerJob?.cancel()
        capture.abort()
        _ui.value = _ui.value.copy(
            state = SessionState.DEGRADED,
            analyzing = false,
            errorCode = code,
            statusMessage = "这次没能听清，先自己评一下，再对照示范音练一遍"
        )
    }

    private fun commitDegraded() {
        db.insertSession(
            sessionId = currentSessionId,
            taskId = _ui.value.taskId,
            startedAt = startedAt,
            completedAt = System.currentTimeMillis(),
            intelligibility = null,
            hintLevel = 0,
            repaired = false,
            selfRating = _ui.value.selfRating,
            degradedMode = _ui.value.errorCode ?: "E-1003"
        )
        db.insertEngagement("active_review", System.currentTimeMillis(), "degraded")
        logEvent("session_complete", ((System.currentTimeMillis() - startedAt) / 1000L).toDouble())
    }

    /** Call when the learner replays the demo during a round: one "help" for AB-04. */
    fun noteHelp() {
        logScoped(listOf("AB-04"), "help")
    }

    /**
     * Call when the round screen is closed. Leaving right after a very low band, without trying
     * again, is the self-referenced sign of frustration used by AB-02.
     */
    fun noteClosed() {
        val st = _ui.value.state
        val band = _ui.value.evalResult?.intelligibility
        if (st in setOf(SessionState.FEEDBACK, SessionState.SUMMARY) && band != null && band <= 1 && !_ui.value.repaired) {
            logEvent("frustration_exit", null)
        }
    }
}

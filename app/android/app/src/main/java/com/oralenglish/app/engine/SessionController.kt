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
    val repaired: Boolean = false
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
    private val engagement: EngagementAnalyzer = EngagementAnalyzer(db)
) {
    private val scope = CoroutineScope(Dispatchers.Main + Job())
    private val composer = FeedbackComposer(db)
    private val _ui = MutableStateFlow(SessionUiState())
    val ui: StateFlow<SessionUiState> = _ui.asStateFlow()

    private var startedAt = 0L
    private var currentSessionId = ""
    private var timerJob: Job? = null

    fun startTask(taskId: String, prompt: String, prepSeconds: Int = 5) {
        timerJob?.cancel()
        capture.abort()
        currentSessionId = "ses_" + java.util.UUID.randomUUID().toString().replace("-", "")
        startedAt = System.currentTimeMillis()
        _ui.value = SessionUiState(
            state = SessionState.PREPARE,
            taskId = taskId,
            taskPrompt = prompt,
            prepSecondsLeft = prepSeconds,
            statusMessage = "准备开口：按自己的节奏说，录音只在手机里比对"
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
            statusMessage = "正在录音（最多 10 秒）· 不会上传"
        )
        capture.start { code ->
            scope.launch {
                val degraded = code == AudioCapture.E_CAPTURE_FAILED
                _ui.value = _ui.value.copy(
                    state = if (degraded) SessionState.DEGRADED else _ui.value.state,
                    errorCode = code,
                    statusMessage = if (degraded) "E-1002：改用自评与原音对比继续" else "E-1001：请授予麦克风权限，或改用自评"
                )
            }
        }
    }

    fun finishCapture() {
        if (_ui.value.state != SessionState.CAPTURE) return
        val handle = capture.stop()
        if (handle == null) {
            enterDegraded("E-1002")
            return
        }
        _ui.value = _ui.value.copy(state = SessionState.ON_DEVICE_EVAL, statusMessage = "本机分析中…")
        scope.launch {
            val result = withContext(Dispatchers.Default) { eval.evaluate(_ui.value.taskId, handle) }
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
                degradedMode = null
            )
            val quality = result.intelligibility ?: 2
            val updated = DsrScheduler.update(db.dsrRow(_ui.value.taskId), quality)
            db.upsertDsr(updated.copy(itemId = _ui.value.taskId))
            _ui.value = _ui.value.copy(
                state = SessionState.FEEDBACK,
                evalResult = result,
                feedback = feedback,
                statusMessage = "可理解度分档 ${quality} / 4 · 提示层级 ${result.hintLevel}"
            )
        }
    }

    fun retryRepair() {
        if (_ui.value.state != SessionState.FEEDBACK) return
        _ui.value = _ui.value.copy(
            state = SessionState.REPAIR_RETRY,
            repaired = true,
            statusMessage = "再试一次：把刚才的提示用上"
        )
        db.insertEngagement("return_after_frustration", System.currentTimeMillis(), _ui.value.evalResult?.evidenceId)
        scope.launch {
            delay(300)
            enterCapture()
        }
    }

    fun complete() {
        if (_ui.value.state != SessionState.FEEDBACK && _ui.value.state != SessionState.DEGRADED) return
        if (_ui.value.state == SessionState.DEGRADED) commitDegraded()
        timerJob?.cancel()
        _ui.value = _ui.value.copy(state = SessionState.SUMMARY, statusMessage = "本次练习已记入本机进度")
    }

    fun setSelfRating(rating: Int) {
        _ui.value = _ui.value.copy(selfRating = rating.coerceIn(1, 5))
    }

    fun abort() {
        timerJob?.cancel()
        capture.abort()
        _ui.value = SessionUiState(
            state = SessionState.ABORTED,
            statusMessage = "已安全取消，未保存录音"
        )
    }

    private fun enterDegraded(code: String) {
        timerJob?.cancel()
        capture.abort()
        _ui.value = _ui.value.copy(
            state = SessionState.DEGRADED,
            errorCode = code,
            statusMessage = "本机识别受限：仅提供自评与原音对比，不会转云端"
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
        db.insertEngagement("self_open", System.currentTimeMillis(), "degraded")
    }
}

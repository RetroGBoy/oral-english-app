package com.oralenglish.app

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import com.oralenglish.app.data.UpdateClient
import com.oralenglish.app.data.UpdateManifest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/** Coordinates checking, verified downloading and installing an OTA update. */
class UpdateManager(
    private val app: OralEnglishApp,
    private val client: UpdateClient = UpdateClient()
) {
    sealed interface State {
        data object Idle : State
        data object Checking : State
        data object UpToDate : State
        data class Available(val manifest: UpdateManifest) : State
        data class Downloading(val manifest: UpdateManifest, val percent: Int) : State
        data class Ready(val manifest: UpdateManifest, val file: File) : State
        data class Failed(val message: String) : State
    }

    enum class InstallOutcome { LAUNCHED, NEED_PERMISSION, NOT_READY }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val canceled = AtomicBoolean(false)
    private var job: Job? = null

    private fun pendingFile() = File(app.cacheDir, "update/pending.apk")

    /** Throttled launch check; never touches the network without a configured update address. */
    fun checkIfDue() {
        if (!app.autoUpdateCheck || app.updateUrl.isBlank()) return
        val last = prefs.getLong("update_last_check", 0L)
        if (System.currentTimeMillis() - last < 24L * 60 * 60 * 1000) return
        check()
    }

    fun check() {
        val source = app.updateUrl.trim()
        if (source.isEmpty()) {
            _state.value = State.Failed("请先填写更新地址")
            return
        }
        if (_state.value is State.Downloading) return
        job?.cancel()
        job = scope.launch {
            _state.value = State.Checking
            runCatching { client.fetchManifest(source) }
                .onSuccess { manifest ->
                    prefs.edit().putLong("update_last_check", System.currentTimeMillis()).apply()
                    _state.value = when {
                        !UpdateManifest.isUpgrade(manifest, BuildConfig.VERSION_CODE.toLong()) -> State.UpToDate
                        isReusable(manifest) -> State.Ready(manifest, pendingFile())
                        else -> State.Available(manifest)
                    }
                }
                .onFailure { _state.value = State.Failed(describe(it)) }
        }
    }

    fun downloadAndInstall() {
        val manifest = (_state.value as? State.Available)?.manifest ?: return
        val target = pendingFile().apply { parentFile?.mkdirs() }
        canceled.set(false)
        job?.cancel()
        job = scope.launch {
            _state.value = State.Downloading(manifest, 0)
            runCatching {
                client.downloadApk(manifest, target, canceled) { percent ->
                    _state.value = State.Downloading(manifest, percent)
                }
                check(verifyApkSignature(app, target)) { "SIGNATURE_MISMATCH" }
                target
            }.onSuccess { file ->
                _state.value = State.Ready(manifest, file)
            }.onFailure { error ->
                if (error is InterruptedException) {
                    target.delete()
                    _state.value = State.Available(manifest)
                } else {
                    target.delete()
                    _state.value = State.Failed(describe(error))
                }
            }
        }
    }

    fun cancelDownload() {
        canceled.set(true)
    }

    fun dismiss() {
        if (_state.value is State.Downloading) cancelDownload()
        _state.value = State.Idle
    }

    fun clearPending() {
        pendingFile().delete()
        _state.value = State.Idle
    }

    fun install(context: Context): InstallOutcome {
        val state = _state.value as? State.Ready ?: return InstallOutcome.NOT_READY
        if (!state.file.isFile) {
            _state.value = State.Idle
            return InstallOutcome.NOT_READY
        }
        if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
            return InstallOutcome.NEED_PERMISSION
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", state.file)
        val intent = Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return InstallOutcome.LAUNCHED
    }

    private fun isReusable(manifest: UpdateManifest): Boolean {
        val file = pendingFile()
        if (!file.isFile || file.length() != manifest.sizeBytes) return false
        val digest = runCatching {
            MessageDigest.getInstance("SHA-256").digest(file.readBytes())
                .joinToString("") { "%02x".format(it) }
        }.getOrNull() ?: return false
        return digest.equals(manifest.sha256, ignoreCase = true) && verifyApkSignature(app, file)
    }

    companion object {
        /** The downloaded APK must carry this app's package name and a trusted signing certificate. */
        fun verifyApkSignature(context: Context, apk: File): Boolean {
            val pm = context.packageManager
            val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
            else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES
            val candidate = pm.getPackageArchiveInfo(apk.absolutePath, flags) ?: return false
            if (candidate.packageName != context.packageName) return false
            val installed = pm.getPackageInfo(context.packageName, flags)
            val candidateCerts = candidateSignatures(candidate, flags)
            val installedCerts = candidateSignatures(installed, flags)
            return candidateCerts.isNotEmpty() && candidateCerts.any { it in installedCerts }
        }

        private fun candidateSignatures(info: android.content.pm.PackageInfo, flags: Int): List<String> {
            val certs = if (Build.VERSION.SDK_INT >= 28 && (flags and PackageManager.GET_SIGNING_CERTIFICATES) != 0) {
                info.signingInfo?.let { si ->
                    (si.signingCertificateHistory ?: si.apkContentsSigners).toList()
                } ?: emptyList()
            } else {
                @Suppress("DEPRECATION")
                info.signatures?.toList() ?: emptyList()
            }
            return certs.map { cert ->
                MessageDigest.getInstance("SHA-256").digest(cert.toByteArray())
                    .joinToString("") { "%02x".format(it) }
            }
        }

        private fun describe(error: Throwable): String = when {
            error.message == "SIGNATURE_MISMATCH" -> "更新包签名与当前应用不一致，已放弃安装"
            error.message?.contains("checksum", true) == true ||
                error.message?.contains("size mismatch", true) == true -> "更新包校验未通过，已放弃安装"
            error.message?.contains("too large", true) == true -> "更新包过大，已放弃安装"
            error.message?.contains("disallowed", true) == true -> "更新地址不受支持"
            error.message?.contains("HTTP", true) == true -> "暂时无法获取更新，请稍后再试"
            else -> "连接失败，请检查网络后重试"
        }
    }
}

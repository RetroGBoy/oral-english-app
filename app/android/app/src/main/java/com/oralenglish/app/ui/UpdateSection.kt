package com.oralenglish.app.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oralenglish.app.BuildConfig
import com.oralenglish.app.OralEnglishApp
import com.oralenglish.app.UpdateManager

@Composable
fun UpdateSection(app: OralEnglishApp) {
    val context = LocalContext.current
    val state by app.updateManager.state.collectAsStateWithLifecycle()
    var feedUrl by remember { mutableStateOf(app.updateUrl) }
    var notice by remember { mutableStateOf("") }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { notice = "已返回，可继续安装更新" }

    SectionTitle("软件更新")
    SoftCard(tonal = true) {
        Text("当前版本 ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleSmall)
        Text("发布于 ${BuildConfig.VERSION_DATE}", style = MaterialTheme.typography.labelSmall)
    }
    SoftCard {
        OutlinedTextField(
            value = feedUrl,
            onValueChange = { value ->
                feedUrl = value
                app.updateUrl = value
                app.updateManager.dismiss()
                notice = ""
            },
            label = { Text("更新地址（可选）") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(DesignTokens.RadiusMd)
        )
        SettingToggle("自动检查更新", app.autoUpdateCheck, true) { enabled ->
            app.autoUpdateCheck = enabled
            if (enabled) app.updateManager.checkIfDue()
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space2)
        ) {
            SecondaryAction("检查更新", onClick = {
                notice = ""
                app.updateUrl = feedUrl
                app.updateManager.check()
            }, fillWidth = false, modifier = Modifier.weight(1f))
            if (state is UpdateManager.State.Available) {
                SecondaryAction("稍后再说", onClick = { app.updateManager.dismiss() },
                    fillWidth = false, modifier = Modifier.weight(1f))
            }
        }
        if (notice.isNotBlank()) {
            Text(notice, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        when (val s = state) {
            UpdateManager.State.Idle -> Unit
            UpdateManager.State.Checking -> Text("正在检查更新…", style = MaterialTheme.typography.bodySmall)
            UpdateManager.State.UpToDate -> Text("已是最新版本", style = MaterialTheme.typography.bodySmall)
            is UpdateManager.State.Available -> {
                Spacer(Modifier.height(DesignTokens.Space1))
                Text("发现新版本 ${s.manifest.versionName} · ${s.manifest.releaseDate}",
                    style = MaterialTheme.typography.titleSmall)
                if (s.manifest.notes.isNotBlank()) {
                    Text(s.manifest.notes, style = MaterialTheme.typography.bodySmall)
                }
                PrimaryAction("下载并安装", onClick = { app.updateManager.downloadAndInstall() },
                    icon = Icons.Filled.Refresh)
            }
            is UpdateManager.State.Downloading -> {
                Spacer(Modifier.height(DesignTokens.Space1))
                Text("下载中 ${s.percent}%", style = MaterialTheme.typography.bodySmall)
                LinearProgressIndicator(
                    progress = { s.percent / 100f },
                    modifier = Modifier.fillMaxWidth().height(DesignTokens.Space1)
                )
                SecondaryAction("取消下载", onClick = { app.updateManager.dismiss() })
            }
            is UpdateManager.State.Ready -> {
                Spacer(Modifier.height(DesignTokens.Space1))
                Text("新版本 ${s.manifest.versionName} 已准备就绪",
                    style = MaterialTheme.typography.titleSmall)
                PrimaryAction("安装更新", onClick = {
                    when (app.updateManager.install(context)) {
                        UpdateManager.InstallOutcome.NEED_PERMISSION -> {
                            notice = "请允许安装应用，然后再次点击安装更新"
                            permissionLauncher.launch(Intent(
                                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:${context.packageName}")
                            ))
                        }
                        UpdateManager.InstallOutcome.LAUNCHED -> notice = "正在打开安装界面"
                        UpdateManager.InstallOutcome.NOT_READY -> app.updateManager.dismiss()
                    }
                }, icon = Icons.Filled.Check)
                SecondaryAction("放弃本次下载", onClick = { app.updateManager.clearPending() })
            }
            is UpdateManager.State.Failed -> {
                Text(s.message, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

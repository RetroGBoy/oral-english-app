package com.oralenglish.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** age_gate state machine: UNKNOWN -> ADULT / MINOR / CHILD_SENSITIVE. */
@Composable
fun AgeGateScreen(onSelect: (tier: String) -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            "请选择您的年龄范围",
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "本应用首发面向 18 周岁及以上学习者。未满 18 周岁进入受控模式，永久关闭原声分享与陌生人社交，反馈语气上限为 T1；" +
                "未满 14 周岁按敏感个人信息规则处理并需监护人同意。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = { onSelect("ADULT") }, Modifier.fillMaxWidth()) { Text("已满 18 周岁") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = { onSelect("MINOR") }, Modifier.fillMaxWidth()) { Text("14–17 周岁") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = { onSelect("CHILD_SENSITIVE") }, Modifier.fillMaxWidth()) { Text("未满 14 周岁") }
    }
}

package com.oralenglish.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** age_gate state machine: UNKNOWN -> ADULT / MINOR / CHILD_SENSITIVE. */
@Composable
fun AgeGateScreen(onSelect: (tier: String) -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 40.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            GlyphIcon(Glyph.WAVE, MaterialTheme.colorScheme.primary, 64.dp, contentDescription = "应用标识")
            Spacer(Modifier.height(12.dp))
            Text("把学过的词，真正说出来", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text("先确认年龄范围，再开始本机口语练习", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(10.dp))
        SoftCard(tonal = true) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EvidencePill("录音不出端", EvidenceTone.SAFE)
                EvidencePill("离线可用", EvidenceTone.NEUTRAL)
            }
            Text("本应用首发面向 18 周岁及以上学习者。未满 18 周岁进入受控模式，永久关闭原声分享与陌生人社交，反馈语气上限为 T1；未满 14 周岁按敏感个人信息规则处理并需监护人同意。",
                style = MaterialTheme.typography.bodySmall)
        }
        PrimaryAction("已满 18 周岁", onClick = { onSelect("ADULT") })
        SecondaryAction("14–17 周岁（受控模式）", onClick = { onSelect("MINOR") })
        SecondaryAction("未满 14 周岁（监护人同意流程）", onClick = { onSelect("CHILD_SENSITIVE") })
    }
}

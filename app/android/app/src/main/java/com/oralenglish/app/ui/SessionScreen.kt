package com.oralenglish.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.oralenglish.app.data.LocalDb
import com.oralenglish.app.data.SyncWhitelist

/**
 * REQ-01: English refers directly to the scene; Chinese gloss appears only after tap.
 * REQ-06: feedback is evidence-bound; T3 budget enforced by app/core/spec/feedback_rules.json.
 */
@Composable
fun SessionScreen(localDb: LocalDb, syncWhitelist: SyncWhitelist) {
    var showGloss by remember { mutableStateOf(false) }
    Column(Modifier.padding(top = 24.dp)) {
        Text("Ask for directions at the station", style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
        Text(
            text = if (showGloss) "点选释义：在车站问路" else "点选查看中文释义",
            modifier = Modifier.clickable { showGloss = !showGloss }.padding(vertical = 12.dp)
        )
        Text("本地唯一事实源 · local_user_id=${localDb.localUserId().take(10)}…")
        Text("上传白名单字段数=${syncWhitelist.whitelistSize()}")
        Text("投入度四维：精力 / 兴趣 / 坚持 / 情绪安全")
    }
}

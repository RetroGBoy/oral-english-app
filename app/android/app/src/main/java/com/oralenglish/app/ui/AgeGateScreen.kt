package com.oralenglish.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** First impression of the visual hammer: one sound-wave mark, one calm headline, three choices. */
@Composable
fun AgeGateScreen(onSelect: (tier: String) -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = DesignTokens.Space5, vertical = DesignTokens.Space6),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Space4)
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            VisualHammer(MaterialTheme.colorScheme.primary, 96.dp)
            Spacer(Modifier.height(DesignTokens.Space4))
            Text("把学过的词，真正说出来", style = MaterialTheme.typography.displayLarge,
                textAlign = TextAlign.Center)
            Spacer(Modifier.height(DesignTokens.Space3))
            Text("先选一个年龄范围，我们为你安排合适的练习",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(DesignTokens.Space4))
        PrimaryAction("已满 18 周岁", onClick = { onSelect("ADULT") })
        SecondaryAction("14–17 周岁", onClick = { onSelect("MINOR") })
        SecondaryAction("未满 14 周岁", onClick = { onSelect("CHILD_SENSITIVE") })
    }
}

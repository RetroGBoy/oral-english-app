package com.oralenglish.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class Glyph { MIC, STOP, WAVE, BOOK, CHART, SHIELD, VOLUME, LIST }

/** Self-drawn vector icons: zero external icon packs, consistent stroke geometry. */
@Composable
fun GlyphIcon(glyph: Glyph, tint: Color, size: Dp = 24.dp, contentDescription: String? = null) {
    Box(Modifier.size(size).semantics { if (contentDescription != null) this.contentDescription = contentDescription }) {
        Canvas(Modifier.size(size)) {
            val unit = this.size.width / 24f
            val stroke = 2f * unit
            when (glyph) {
                Glyph.MIC -> {
                    drawRoundRect(
                        tint,
                        topLeft = Offset(8 * unit, 2 * unit),
                        size = Size(8 * unit, 12 * unit),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(4 * unit),
                        style = Stroke(stroke)
                    )
                    drawArc(
                        tint, 0f, 180f, false,
                        topLeft = Offset(5 * unit, 9 * unit),
                        size = Size(14 * unit, 10 * unit),
                        style = Stroke(stroke)
                    )
                    drawLine(tint, Offset(12 * unit, 19 * unit), Offset(12 * unit, 22 * unit), stroke, StrokeCap.Round)
                    drawLine(tint, Offset(8 * unit, 22 * unit), Offset(16 * unit, 22 * unit), stroke, StrokeCap.Round)
                }
                Glyph.STOP -> {
                    drawRoundRect(
                        tint,
                        topLeft = Offset(5 * unit, 5 * unit),
                        size = Size(14 * unit, 14 * unit),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius((2.5f * unit))
                    )
                }
                Glyph.WAVE -> {
                    val heights = listOf(5f, 11f, 16f, 9f, 14f, 6f)
                    heights.forEachIndexed { i, h ->
                        val x = (3.5f + i * 3.4f) * unit
                        drawLine(
                            tint, Offset(x, (12 - h / 2) * unit), Offset(x, (12 + h / 2) * unit),
                            2.2f * unit, StrokeCap.Round
                        )
                    }
                }
                Glyph.BOOK -> {
                    drawRoundRect(
                        tint, Offset(4 * unit, 3 * unit), Size(16 * unit, 18 * unit),
                        androidx.compose.ui.geometry.CornerRadius(2 * unit), style = Stroke(stroke)
                    )
                    drawLine(tint, Offset(9 * unit, 3 * unit), Offset(9 * unit, 21 * unit), stroke)
                }
                Glyph.CHART -> {
                    drawLine(tint, Offset(4 * unit, 20 * unit), Offset(20 * unit, 20 * unit), stroke, StrokeCap.Round)
                    listOf(6f to 13f, 11f to 8f, 16f to 5f).forEach { (x, top) ->
                        drawLine(tint, Offset(x * unit, 18 * unit), Offset(x * unit, top * unit), 3f * unit, StrokeCap.Round)
                    }
                }
                Glyph.SHIELD -> {
                    drawLine(tint, Offset(12 * unit, 2 * unit), Offset(20 * unit, 5 * unit), stroke, StrokeCap.Round)
                    drawLine(tint, Offset(20 * unit, 5 * unit), Offset(19 * unit, 13 * unit), stroke, StrokeCap.Round)
                    drawLine(tint, Offset(19 * unit, 13 * unit), Offset(12 * unit, 22 * unit), stroke, StrokeCap.Round)
                    drawLine(tint, Offset(12 * unit, 22 * unit), Offset(5 * unit, 13 * unit), stroke, StrokeCap.Round)
                    drawLine(tint, Offset(5 * unit, 13 * unit), Offset(4 * unit, 5 * unit), stroke, StrokeCap.Round)
                    drawLine(tint, Offset(4 * unit, 5 * unit), Offset(12 * unit, 2 * unit), stroke, StrokeCap.Round)
                    drawLine(tint, Offset(9 * unit, 12 * unit), Offset(11.5f * unit, 14.5f * unit), stroke, StrokeCap.Round)
                    drawLine(tint, Offset(11.5f * unit, 14.5f * unit), Offset(16 * unit, 9 * unit), stroke, StrokeCap.Round)
                }
                Glyph.VOLUME -> {
                    drawLine(tint, Offset(3 * unit, 10 * unit), Offset(7 * unit, 10 * unit), 2.5f * unit)
                    drawLine(tint, Offset(7 * unit, 10 * unit), Offset(11 * unit, 6 * unit), 2.5f * unit)
                    drawLine(tint, Offset(11 * unit, 6 * unit), Offset(11 * unit, 18 * unit), 2.5f * unit)
                    drawLine(tint, Offset(11 * unit, 18 * unit), Offset(7 * unit, 14 * unit), 2.5f * unit)
                    drawLine(tint, Offset(7 * unit, 14 * unit), Offset(3 * unit, 14 * unit), 2.5f * unit)
                    drawArc(tint, -50f, 100f, false, Offset(12 * unit, 7 * unit), Size(8 * unit, 10 * unit), style = Stroke(stroke))
                }
                Glyph.LIST -> {
                    for (y in listOf(6f, 12f, 18f)) {
                        drawCircle(tint, 1.3f * unit, Offset(4 * unit, y * unit))
                        drawLine(tint, Offset(8 * unit, y * unit), Offset(20 * unit, y * unit), stroke, StrokeCap.Round)
                    }
                }
            }
        }
    }
}

@Composable
fun TabGlyph(index: Int, selected: Boolean): @Composable () -> Unit {
    val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    return {
        when (index) {
            0 -> Icon(Icons.Filled.Home, contentDescription = null, tint = tint)
            1 -> GlyphIcon(Glyph.BOOK, tint, contentDescription = null)
            2 -> GlyphIcon(Glyph.LIST, tint, contentDescription = null)
            3 -> GlyphIcon(Glyph.CHART, tint, contentDescription = null)
            else -> Icon(Icons.Filled.Settings, contentDescription = null, tint = tint)
        }
    }
}

@Composable
fun BrandHeader(title: String, subtitle: String, badge: String? = null) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (badge != null) EvidencePill(badge)
    }
}

@Composable
fun SectionTitle(text: String, trailing: @Composable (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

@Composable
fun SoftCard(
    modifier: Modifier = Modifier,
    tonal: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (tonal) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (tonal) 0.dp else 1.dp)
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
fun EvidencePill(text: String, tone: EvidenceTone = EvidenceTone.NEUTRAL) {
    val bg = when (tone) {
        EvidenceTone.NEUTRAL -> MaterialTheme.colorScheme.surfaceVariant
        EvidenceTone.ACCENT -> MaterialTheme.colorScheme.primaryContainer
        EvidenceTone.WARM -> MaterialTheme.colorScheme.secondaryContainer
        EvidenceTone.SAFE -> MaterialTheme.colorScheme.tertiaryContainer
    }
    val fg = when (tone) {
        EvidenceTone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
        EvidenceTone.ACCENT -> MaterialTheme.colorScheme.onPrimaryContainer
        EvidenceTone.WARM -> MaterialTheme.colorScheme.onSecondaryContainer
        EvidenceTone.SAFE -> MaterialTheme.colorScheme.onTertiaryContainer
    }
    Surface(color = bg, shape = RoundedCornerShape(50), tonalElevation = 0.dp) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = fg,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
    }
}

enum class EvidenceTone { NEUTRAL, ACCENT, WARM, SAFE }

@Composable
fun PrimaryAction(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    fillWidth: Boolean = true,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 52.dp).then(if (fillWidth) Modifier.fillMaxWidth() else Modifier),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
    ) {
        if (icon != null) { Icon(icon, contentDescription = null); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun SecondaryAction(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    fillWidth: Boolean = true,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp).then(if (fillWidth) Modifier.fillMaxWidth() else Modifier),
        shape = RoundedCornerShape(14.dp)
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

@Composable
fun WaveformBars(levels: List<Float>, active: Boolean, modifier: Modifier = Modifier) {
    val color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    Row(
        modifier = modifier.fillMaxWidth().height(56.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        val bars = if (levels.isEmpty()) List(24) { 0.12f } else levels.takeLast(24)
        bars.forEach { level ->
            val h = (12 + (level.coerceIn(0f, 1f)) * 30).dp
            Box(
                Modifier.width(4.dp).height(h).background(color, RoundedCornerShape(2.dp))
            )
        }
    }
}

@Composable
fun DimensionBar(label: String, value: Double, caption: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(caption, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LinearProgressIndicator(
            progress = { value.coerceIn(0.0, 1.0).toFloat() },
            modifier = Modifier.fillMaxWidth().height(8.dp),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
    }
}

@Composable
fun EmptyState(title: String, body: String, icon: Glyph = Glyph.SHIELD) {
    SoftCard {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
            GlyphIcon(icon, MaterialTheme.colorScheme.primary, 40.dp, contentDescription = null)
            Spacer(Modifier.height(10.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text(body, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun InfoLine(text: String, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
    }
}

@Composable
fun CircleProgress(secondsLeft: Int, totalSeconds: Int, label: String) {
    val progress = if (totalSeconds <= 0) 0f else secondsLeft.toFloat() / totalSeconds
    val track = MaterialTheme.colorScheme.surfaceVariant
    val indicator = MaterialTheme.colorScheme.primary
    Box(Modifier.size(160.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(160.dp)) {
            val stroke = 10.dp.toPx()
            drawArc(track, 0f, 360f, false, style = Stroke(stroke))
            drawArc(indicator, -90f, 360f * progress, false, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$secondsLeft", style = MaterialTheme.typography.headlineSmall)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun CheckRow(text: String, checked: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(if (checked) Icons.Filled.CheckCircle else Icons.Filled.Lock,
            contentDescription = null,
            tint = if (checked) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp))
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}

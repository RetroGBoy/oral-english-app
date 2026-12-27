package com.oralenglish.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class Glyph { MIC, STOP, WAVE, BOOK, CHART, SHIELD, VOLUME, LIST }

/**
 * The visual hammer: five Fibonacci-height sound bars with three outward-propagating arcs.
 * Repeated at every entry point, section header, waveform and hero watermark so the whole app
 * reads as one identity and the eye follows the same left-to-right sound wave.
 */
@Composable
fun VisualHammer(
    tint: Color,
    size: Dp = 34.dp,
    alpha: Float = 1f,
    contentDescription: String? = null
) {
    Box(Modifier.size(size).semantics {
        if (contentDescription != null) this.contentDescription = contentDescription
    }) {
        Canvas(Modifier.size(size)) {
            val u = this.size.width / 48f
            val stroke = 2.6f * u
            val cx = 18f * u
            val cy = 24f * u
            // Outward sound ripples, alpha stepping down by ~0.618 each ring.
            listOf(14f to 0.55f, 22f to 0.34f, 30f to 0.21f).forEach { (r, a) ->
                drawArc(
                    color = tint.copy(alpha = alpha * a),
                    startAngle = -55f, sweepAngle = 110f, useCenter = false,
                    topLeft = Offset(cx - r * u, cy - r * u),
                    size = Size(2 * r * u, 2 * r * u),
                    style = Stroke(stroke * 0.78f, cap = StrokeCap.Round)
                )
            }
            val heights = listOf(5f, 8f, 13f, 8f, 5f)
            heights.forEachIndexed { i, h ->
                val x = (8f + i * 5f) * u
                drawLine(
                    tint.copy(alpha = alpha),
                    Offset(x, (cy - h / 2) * u), Offset(x, (cy + h / 2) * u),
                    stroke, StrokeCap.Round
                )
            }
        }
    }
}

/** Self-drawn vector icons for navigation; consistent stroke geometry. */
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
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.5f * unit)
                    )
                }
                Glyph.WAVE -> {
                    val heights = listOf(5f, 8f, 13f, 8f, 5f)
                    heights.forEachIndexed { i, h ->
                        val x = (2f + i * 5f) * unit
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
                    for (y in listOf(6f, 10f, 14f, 18f)) {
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

/**
 * Page header on the golden grid: hammer + title occupy 0.618, optional trailing slot 0.382.
 * A hairline baseline closes the header and anchors the reading flow downward.
 */
@Composable
fun BrandHeader(title: String, subtitle: String, trailing: @Composable (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(
                top = DesignTokens.Space4, bottom = DesignTokens.Space3,
                start = DesignTokens.Space4, end = DesignTokens.Space4
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            VisualHammer(MaterialTheme.colorScheme.primary, 34.dp)
            Spacer(Modifier.width(DesignTokens.Space3))
            Column(Modifier.weight(DesignTokens.MAJOR)) {
                Text(title, style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground)
                if (subtitle.isNotBlank()) {
                    Spacer(Modifier.height(DesignTokens.Space1))
                    Text(subtitle, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (trailing != null) {
                Spacer(Modifier.width(DesignTokens.Space2))
                Box(Modifier.weight(DesignTokens.MINOR), contentAlignment = Alignment.CenterEnd) {
                    trailing()
                }
            }
        }
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = DesignTokens.Space4),
            thickness = DesignTokens.CardBorder,
            color = MaterialTheme.colorScheme.outlineVariant
        )
    }
}

/** Section heading: 21dp above, 8dp below — the Fibonacci rhythm between content blocks. */
@Composable
fun SectionTitle(text: String, trailing: @Composable (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(
            top = DesignTokens.Space4, bottom = DesignTokens.Space2,
            start = DesignTokens.Space1, end = DesignTokens.Space1
        ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

/** Primary surface card. One border weight, one corner radius, one inner rhythm across the app. */
@Composable
fun SoftCard(
    modifier: Modifier = Modifier,
    tonal: Boolean = false,
    accent: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(DesignTokens.RadiusLg),
        colors = CardDefaults.cardColors(
            containerColor = if (tonal) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = if (tonal) null else BorderStroke(
            DesignTokens.CardBorder, MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Box {
            Column(
                Modifier.padding(
                    start = if (accent) DesignTokens.Space4 + DesignTokens.AccentRail else DesignTokens.Space4,
                    end = DesignTokens.Space4,
                    top = DesignTokens.Space4,
                    bottom = DesignTokens.Space4
                ),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Space3),
                content = content
            )
            if (accent) {
                Box(
                    Modifier.fillMaxHeight().width(DesignTokens.AccentRail)
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
        }
    }
}

/** Hero surface for the primary action of a screen, with the hammer as a quiet watermark. */
@Composable
fun HeroCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(DesignTokens.RadiusXl),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Box {
            Column(
                Modifier.padding(DesignTokens.Space4),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Space3),
                content = content
            )
            VisualHammer(MaterialTheme.colorScheme.primary, 104.dp, alpha = 0.13f)
        }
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
            modifier = Modifier.padding(horizontal = DesignTokens.Space3, vertical = DesignTokens.Space1))
    }
}

enum class EvidenceTone { NEUTRAL, ACCENT, WARM, SAFE }

/** One-line label that shrinks its font to fit the space it is given (never below 10 sp). */
@Composable
internal fun RowScope.FittingLabel(text: String, style: TextStyle, color: Color) {
    BoxWithConstraints(Modifier.weight(1f, fill = false), contentAlignment = Alignment.Center) {
        val measurer = rememberTextMeasurer()
        val base = style.fontSize
        val available = if (maxWidth != Dp.Infinity) {
            with(LocalDensity.current) { maxWidth.toPx() }.toInt()
        } else -1
        val fitted = if (base.isSp && available > 0) {
            val width = measurer.measure(AnnotatedString(text), style, maxLines = 1, softWrap = false).size.width
            if (width > available) style.copy(fontSize = (base.value * available / width).coerceAtLeast(10f).sp) else style
        } else style
        Text(text, style = fitted, color = color, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
    }
}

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
        modifier = modifier.heightIn(min = 55.dp).then(if (fillWidth) Modifier.fillMaxWidth() else Modifier),
        shape = RoundedCornerShape(DesignTokens.RadiusMd),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 2.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
    ) {
        if (icon != null) { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(DesignTokens.Space2)) }
        FittingLabel(text, MaterialTheme.typography.labelLarge, MaterialTheme.colorScheme.onPrimary)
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
        shape = RoundedCornerShape(DesignTokens.RadiusMd)
    ) { FittingLabel(text, MaterialTheme.typography.labelLarge, MaterialTheme.colorScheme.primary) }
}

/** Waveform uses the same Fibonacci bar geometry as the visual hammer. */
@Composable
fun WaveformBars(levels: List<Float>, active: Boolean, modifier: Modifier = Modifier) {
    val color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    Row(
        modifier = modifier.fillMaxWidth().height(55.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(DesignTokens.RadiusMd))
            .padding(horizontal = DesignTokens.Space4),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space1)
    ) {
        val bars = if (levels.isEmpty()) List(24) { 0.08f } else levels.takeLast(24)
        bars.forEach { level ->
            val h = (8 + (level.coerceIn(0f, 1f)) * 34).dp
            Box(Modifier.width(4.dp).height(h).background(color, RoundedCornerShape(2.dp)))
        }
    }
}

@Composable
fun DimensionBar(label: String, value: Double, caption: String) {
    Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Space1)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(DesignTokens.MAJOR))
            Text(caption, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(DesignTokens.MINOR),
                textAlign = TextAlign.End)
        }
        LinearProgressIndicator(
            progress = { value.coerceIn(0.0, 1.0).toFloat() },
            modifier = Modifier.fillMaxWidth().height(DesignTokens.Space2),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
    }
}

@Composable
fun EmptyState(title: String, body: String, icon: Glyph = Glyph.WAVE) {
    SoftCard {
        Column(horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth().padding(vertical = DesignTokens.Space4)) {
            VisualHammer(MaterialTheme.colorScheme.primary, 55.dp, alpha = 0.8f)
            Spacer(Modifier.height(DesignTokens.Space2))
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
            .padding(vertical = DesignTokens.Space1),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(DesignTokens.Space2))
        Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
    }
}

@Composable
fun CircleProgress(secondsLeft: Int, totalSeconds: Int, label: String) {
    val progress = if (totalSeconds <= 0) 0f else secondsLeft.toFloat() / totalSeconds
    val track = MaterialTheme.colorScheme.surfaceVariant
    val indicator = MaterialTheme.colorScheme.primary
    Box(Modifier.size(144.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(144.dp)) {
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
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space2)) {
        Icon(if (checked) Icons.Filled.CheckCircle else Icons.Filled.Lock,
            contentDescription = null,
            tint = if (checked) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp))
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}

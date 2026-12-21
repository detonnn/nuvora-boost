package com.nuvora.boost.core.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvora.boost.core.ui.icons.NuvoraIcons
import com.nuvora.boost.core.ui.theme.NuvoraTheme
import com.nuvora.boost.domain.model.Recommendation
import com.nuvora.boost.domain.model.RecommendationSeverity

@Composable
fun NuvoraCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    highlighted: Boolean = false,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = NuvoraTheme.colors
    val shape = RoundedCornerShape(20.dp)
    val cardModifier = if (onClick != null) {
        modifier.clip(shape).clickable(onClick = onClick)
    } else {
        modifier
    }

    val border = if (highlighted) {
        BorderStroke(1.5.dp, colors.primaryAccent.copy(alpha = if (colors.isDark) 0.55f else 0.65f))
    } else if (colors.isDark) {
        BorderStroke(1.dp, colors.divider.copy(alpha = 0.55f))
    } else {
        null
    }

    Surface(
        modifier = cardModifier.fillMaxWidth(),
        shape = shape,
        color = if (highlighted && colors.isDark) colors.elevatedSurface else colors.surface,
        border = border,
        tonalElevation = 0.dp,
        shadowElevation = if (!colors.isDark && !highlighted) 0.5.dp else 0.dp
    ) {
        Column(
            modifier = Modifier.padding(padding),
            content = content
        )
    }
}

@Composable
fun NuvoraTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val colors = NuvoraTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            Surface(
                shape = CircleShape,
                color = colors.surface,
                border = if (colors.isDark) BorderStroke(1.dp, colors.divider) else null,
                modifier = Modifier.size(40.dp)
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = NuvoraIcons.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.primaryText,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = colors.primaryText
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.secondaryText
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
fun HealthScoreGauge(
    score: Int,
    label: String,
    size: Dp = 122.dp
) {
    val colors = NuvoraTheme.colors
    val clamped = score.coerceIn(0, 100)
    val gaugeColor = scoreColor(clamped)

    Box(
        modifier = Modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val strokeWidth = 11.dp.toPx()
            val inset = strokeWidth / 2f
            val arcSize = Size(this.size.width - strokeWidth, this.size.height - strokeWidth)
            drawArc(
                color = colors.trackBackground,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            if (clamped > 0) {
                drawArc(
                    color = gaugeColor,
                    startAngle = 135f,
                    sweepAngle = 270f * (clamped / 100f),
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$clamped",
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                color = colors.primaryText
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = gaugeColor,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun MetricProgressBar(
    progressPercent: Float,
    color: Color = NuvoraTheme.colors.primaryAccent,
    modifier: Modifier = Modifier,
    height: Dp = 8.dp
) {
    val colors = NuvoraTheme.colors
    val fraction = (progressPercent / 100f).coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(999.dp))
            .background(colors.trackBackground)
    ) {
        if (fraction > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(height)
                    .clip(RoundedCornerShape(999.dp))
                    .background(color)
            )
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    color: Color
) {
    val colors = NuvoraTheme.colors
    val bgAlpha = if (colors.isDark) 0.18f else 0.13f
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(color.copy(alpha = bgAlpha))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (!colors.isDark && color == colors.primaryAccent) colors.primaryText else color,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun SparklineChart(
    points: List<Float>,
    modifier: Modifier = Modifier
        .fillMaxWidth()
        .height(96.dp),
    minY: Float = 0f,
    maxY: Float = 100f,
    lineColor: Color = NuvoraTheme.colors.primaryAccent
) {
    val colors = NuvoraTheme.colors
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(colors.trackBackground)
            .padding(10.dp)
    ) {
        if (points.isEmpty()) return@Canvas
        val range = (maxY - minY).coerceAtLeast(1f)
        val w = size.width
        val h = size.height

        listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
            val y = h * frac
            drawLine(
                color = colors.divider.copy(alpha = 0.7f),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1f
            )
        }

        if (points.size == 1) {
            val norm = ((points.first() - minY) / range).coerceIn(0f, 1f)
            val y = h - (norm * h)
            drawCircle(color = lineColor, radius = 4.dp.toPx(), center = Offset(w / 2f, y))
            return@Canvas
        }

        val stepX = w / (points.size - 1).toFloat()
        val strokePath = Path()
        val fillPath = Path()

        points.forEachIndexed { idx, value ->
            val x = idx * stepX
            val norm = ((value - minY) / range).coerceIn(0f, 1f)
            val y = h - (norm * h)
            if (idx == 0) {
                strokePath.moveTo(x, y)
                fillPath.moveTo(x, h)
                fillPath.lineTo(x, y)
            } else {
                strokePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(w, h)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = if (colors.isDark) 0.22f else 0.18f), Color.Transparent)
            )
        )
        drawPath(
            path = strokePath,
            color = lineColor,
            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val colors = NuvoraTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.primaryText
        )
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (colors.isDark) colors.primaryAccent else colors.success,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
fun RecommendationCard(
    recommendation: Recommendation,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    val colors = NuvoraTheme.colors
    val accent = when (recommendation.severity) {
        RecommendationSeverity.CRITICAL -> colors.danger
        RecommendationSeverity.IMPORTANT -> colors.warning
        RecommendationSeverity.ADVISORY -> colors.secondaryAccent
        RecommendationSeverity.INFO -> colors.primaryAccent
    }
    val actionColor = if (colors.isDark) colors.primaryAccent else colors.success

    NuvoraCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusPill(text = recommendation.category.label, color = accent)
            Text(
                text = recommendation.severity.name.lowercase().replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.labelSmall,
                color = if (!colors.isDark && accent == colors.primaryAccent) colors.secondaryText else accent,
                fontWeight = FontWeight.Medium
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = recommendation.title,
            style = MaterialTheme.typography.titleSmall,
            color = colors.primaryText
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = recommendation.explanation,
            style = MaterialTheme.typography.bodySmall,
            color = colors.secondaryText
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Impact: ${recommendation.expectedImpact}",
            style = MaterialTheme.typography.labelSmall,
            color = actionColor
        )
        if (actionLabel != null && onActionClick != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onActionClick) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = actionColor,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = NuvoraIcons.ChevronRight,
                        contentDescription = null,
                        tint = actionColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun scoreColor(score: Int): Color {
    val colors = NuvoraTheme.colors
    return when {
        score >= 80 -> colors.success
        score >= 55 -> colors.primaryAccent
        score >= 40 -> colors.warning
        else -> colors.danger
    }
}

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
import com.nuvora.boost.core.ui.theme.NuvoraColors
import com.nuvora.boost.domain.model.Recommendation
import com.nuvora.boost.domain.model.RecommendationSeverity

@Composable
fun NuvoraCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    highlighted: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val borderColor = if (highlighted) NuvoraColors.CyanAccent.copy(alpha = 0.50f) else NuvoraColors.CardBorder
    val shape = RoundedCornerShape(16.dp)
    val cardModifier = if (onClick != null) {
        modifier.clip(shape).clickable(onClick = onClick)
    } else {
        modifier
    }

    Surface(
        modifier = cardModifier.fillMaxWidth(),
        shape = shape,
        color = NuvoraColors.SurfaceNavy,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        colors = if (highlighted) {
                            listOf(
                                NuvoraColors.SurfaceElevated.copy(alpha = 0.90f),
                                NuvoraColors.SurfaceNavy
                            )
                        } else {
                            listOf(
                                NuvoraColors.SurfaceElevated.copy(alpha = 0.30f),
                                NuvoraColors.SurfaceNavy
                            )
                        }
                    )
                )
                .padding(14.dp),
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = NuvoraIcons.ArrowBack,
                    contentDescription = "Back",
                    tint = NuvoraColors.TextPrimary
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = NuvoraColors.TextPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = NuvoraColors.TextSecondary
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
    size: Dp = 116.dp
) {
    val clamped = score.coerceIn(0, 100)
    val gaugeColor = scoreColor(clamped)

    Box(
        modifier = Modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val strokeWidth = 10.dp.toPx()
            val inset = strokeWidth / 2f
            val arcSize = Size(this.size.width - strokeWidth, this.size.height - strokeWidth)
            drawArc(
                color = NuvoraColors.CardBorder,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            drawArc(
                brush = Brush.sweepGradient(
                    listOf(NuvoraColors.BlueAccent, gaugeColor, NuvoraColors.CyanAccent)
                ),
                startAngle = 135f,
                sweepAngle = 270f * (clamped / 100f),
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$clamped",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = NuvoraColors.TextPrimary
            )
            Text(
                text = "/ 100",
                style = MaterialTheme.typography.labelSmall,
                color = NuvoraColors.TextMuted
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
    color: Color = NuvoraColors.CyanAccent,
    modifier: Modifier = Modifier
) {
    val fraction = (progressPercent / 100f).coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(7.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(NuvoraColors.DeepNavyBg)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .height(7.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(NuvoraColors.BlueAccent, color)
                    )
                )
        )
    }
}

@Composable
fun StatusPill(
    text: String,
    color: Color
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun SparklineChart(
    points: List<Float>,
    modifier: Modifier = Modifier
        .fillMaxWidth()
        .height(92.dp),
    minY: Float = 0f,
    maxY: Float = 100f,
    lineColor: Color = NuvoraColors.CyanAccent
) {
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(NuvoraColors.DeepNavyBg)
            .padding(8.dp)
    ) {
        if (points.isEmpty()) return@Canvas
        val range = (maxY - minY).coerceAtLeast(1f)
        val w = size.width
        val h = size.height

        // Subtle horizontal guide lines (25%, 50%, 75%)
        listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
            val y = h * frac
            drawLine(
                color = NuvoraColors.CardBorder.copy(alpha = 0.45f),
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
                colors = listOf(lineColor.copy(alpha = 0.24f), Color.Transparent)
            )
        )
        drawPath(
            path = strokePath,
            color = lineColor,
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = NuvoraColors.TextPrimary
        )
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = NuvoraColors.CyanAccent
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
    val accent = when (recommendation.severity) {
        RecommendationSeverity.CRITICAL -> NuvoraColors.CriticalCoral
        RecommendationSeverity.IMPORTANT -> NuvoraColors.CautionAmber
        RecommendationSeverity.ADVISORY -> NuvoraColors.BlueAccent
        RecommendationSeverity.INFO -> NuvoraColors.CyanAccent
    }

    NuvoraCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusPill(text = recommendation.category.label, color = accent)
            Text(
                text = recommendation.severity.name,
                style = MaterialTheme.typography.labelSmall,
                color = accent
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = recommendation.title,
            style = MaterialTheme.typography.titleSmall,
            color = NuvoraColors.TextPrimary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = recommendation.explanation,
            style = MaterialTheme.typography.bodySmall,
            color = NuvoraColors.TextSecondary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Expected impact: ${recommendation.expectedImpact}",
            style = MaterialTheme.typography.labelSmall,
            color = NuvoraColors.CyanAccent.copy(alpha = 0.9f)
        )
        if (actionLabel != null && onActionClick != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onActionClick) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = NuvoraColors.CyanAccent
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = NuvoraIcons.ChevronRight,
                        contentDescription = null,
                        tint = NuvoraColors.CyanAccent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

fun scoreColor(score: Int): Color = when {
    score >= 80 -> NuvoraColors.HealthyGreen
    score >= 55 -> NuvoraColors.CyanAccent
    score >= 40 -> NuvoraColors.CautionAmber
    else -> NuvoraColors.CriticalCoral
}

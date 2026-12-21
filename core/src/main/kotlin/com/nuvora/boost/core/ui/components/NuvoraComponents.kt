package com.nuvora.boost.core.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvora.boost.core.ui.icons.NuvoraIcons
import com.nuvora.boost.core.ui.theme.NuvoraMotion
import com.nuvora.boost.core.ui.theme.NuvoraShapes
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
    val reduceMotion = NuvoraTheme.reduceMotion
    val shape = RoundedCornerShape(NuvoraShapes.CardCorner)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (onClick != null && isPressed && !reduceMotion) NuvoraMotion.PRESS_SCALE else 1f,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 120, easing = NuvoraMotion.EasingCurve),
        label = "card_press_scale"
    )

    val cardModifier = if (onClick != null) {
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    } else {
        modifier
    }

    val border = if (highlighted) {
        BorderStroke(1.5.dp, if (colors.isDark) colors.primaryAccent.copy(alpha = 0.55f) else colors.primaryAccent.copy(alpha = 0.28f))
    } else {
        BorderStroke(1.dp, colors.divider.copy(alpha = if (colors.isDark) 0.55f else 0.7f))
    }

    val surfaceColor = when {
        highlighted && colors.isDark -> colors.elevatedSurface
        highlighted && !colors.isDark -> colors.primaryContainer.copy(alpha = 0.55f)
        else -> colors.surface
    }

    Surface(
        modifier = cardModifier.fillMaxWidth(),
        shape = shape,
        color = surfaceColor,
        border = border,
        tonalElevation = 0.dp,
        shadowElevation = if (!colors.isDark && !highlighted) 1.dp else 0.dp
    ) {
        Column(
            modifier = Modifier.padding(padding),
            content = content
        )
    }
}

@Composable
fun NuvoraAnimatedSection(
    visible: Boolean = true,
    delayMillis: Int = 0,
    content: @Composable () -> Unit
) {
    val reduceMotion = NuvoraTheme.reduceMotion
    if (reduceMotion) {
        if (visible) content()
        return
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(
            animationSpec = tween(NuvoraMotion.STANDARD_MS, delayMillis = delayMillis, easing = NuvoraMotion.EasingCurve)
        ) + slideInVertically(
            initialOffsetY = { it / 12 },
            animationSpec = tween(NuvoraMotion.STANDARD_MS, delayMillis = delayMillis, easing = NuvoraMotion.EasingCurve)
        )
    ) {
        content()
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
                border = BorderStroke(1.dp, colors.divider),
                modifier = Modifier.size(42.dp)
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
    size: Dp = 124.dp
) {
    val colors = NuvoraTheme.colors
    val reduceMotion = NuvoraTheme.reduceMotion
    val clamped = score.coerceIn(0, 100)
    val gaugeColor = scoreColor(clamped)

    val animatedFraction by animateFloatAsState(
        targetValue = clamped / 100f,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else NuvoraMotion.GAUGE_MS, easing = NuvoraMotion.EasingCurve),
        label = "gauge_arc_sweep"
    )
    val animatedNumber by animateIntAsState(
        targetValue = clamped,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else NuvoraMotion.GAUGE_MS, easing = NuvoraMotion.EasingCurve),
        label = "gauge_number_countup"
    )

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
            if (animatedFraction > 0f) {
                drawArc(
                    color = gaugeColor,
                    startAngle = 135f,
                    sweepAngle = 270f * animatedFraction,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$animatedNumber",
                fontSize = 31.sp,
                fontWeight = FontWeight.Bold,
                color = colors.primaryText
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (!colors.isDark && gaugeColor == colors.limeAccent) colors.primaryText else gaugeColor,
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
    height: Dp = 9.dp
) {
    val colors = NuvoraTheme.colors
    val reduceMotion = NuvoraTheme.reduceMotion
    val targetFraction = (progressPercent / 100f).coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else NuvoraMotion.BAR_MS, easing = NuvoraMotion.EasingCurve),
        label = "metric_bar_fill"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(NuvoraShapes.PillCorner))
            .background(colors.trackBackground)
    ) {
        if (animatedFraction > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedFraction)
                    .height(height)
                    .clip(RoundedCornerShape(NuvoraShapes.PillCorner))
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
    val bgAlpha = if (colors.isDark) 0.18f else 0.14f
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(NuvoraShapes.PillCorner))
            .background(color.copy(alpha = bgAlpha))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (!colors.isDark && (color == colors.primaryAccent || color == colors.limeAccent)) colors.primaryText else color,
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
    lineColor: Color = NuvoraTheme.colors.limeAccent
) {
    val colors = NuvoraTheme.colors
    val reduceMotion = NuvoraTheme.reduceMotion
    val reveal = remember(points.size) { Animatable(if (reduceMotion) 1f else 0f) }

    LaunchedEffect(points.size, reduceMotion) {
        if (reduceMotion) {
            reveal.snapTo(1f)
        } else {
            reveal.snapTo(0f)
            reveal.animateTo(1f, tween(NuvoraMotion.GAUGE_MS, easing = NuvoraMotion.EasingCurve))
        }
    }

    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(colors.trackBackground)
            .padding(10.dp)
    ) {
        if (points.isEmpty()) return@Canvas
        val range = (maxY - minY).coerceAtLeast(1f)
        val w = size.width
        val h = size.height
        val clipW = w * reveal.value.coerceIn(0f, 1f)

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
            val x = (idx * stepX).coerceAtMost(clipW.coerceAtLeast(1f))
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
        fillPath.lineTo(clipW.coerceAtLeast(1f), h)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = if (colors.isDark) 0.24f else 0.20f), Color.Transparent)
            )
        )
        drawPath(
            path = strokePath,
            color = lineColor,
            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

@Composable
fun NuvoraSkeletonCard(
    modifier: Modifier = Modifier,
    height: Dp = 88.dp
) {
    val colors = NuvoraTheme.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(NuvoraShapes.CardCorner))
            .background(colors.trackBackground.copy(alpha = 0.75f))
    )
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
    val actionColor = if (colors.isDark) colors.primaryAccent else colors.primaryText

    NuvoraCard(onClick = onActionClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusPill(text = recommendation.category.label, color = accent)
            Text(
                text = recommendation.severity.name.lowercase().replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.labelSmall,
                color = if (!colors.isDark && (accent == colors.primaryAccent || accent == colors.secondaryAccent)) colors.secondaryText else accent,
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
        score >= 80 -> if (colors.isDark) colors.limeAccent else colors.success
        score >= 55 -> colors.secondaryAccent
        score >= 40 -> colors.warning
        else -> colors.danger
    }
}

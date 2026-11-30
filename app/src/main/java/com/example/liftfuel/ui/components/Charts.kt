package com.example.liftfuel.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.liftfuel.ui.theme.Amber
import com.example.liftfuel.ui.theme.Danger
import com.example.liftfuel.ui.theme.SurfaceHigh
import com.example.liftfuel.ui.theme.TextPrimary
import com.example.liftfuel.ui.theme.TextSecondary
import com.example.liftfuel.ui.theme.TextTertiary

/** Ring that fills up as calories are eaten; turns red past the target. Content goes in the middle. */
@Composable
fun CalorieRing(
    eatenKcal: Double,
    targetKcal: Int?,
    modifier: Modifier = Modifier,
    diameter: Dp = 168.dp,
    content: @Composable () -> Unit,
) {
    val fraction = if (targetKcal == null || targetKcal <= 0) 0f else (eatenKcal / targetKcal).toFloat()
    val progressColor = if (fraction > 1.05f) Danger else Amber
    Box(modifier = modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 14.dp.toPx()
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val topLeft = Offset(stroke / 2, stroke / 2)
            drawArc(
                color = SurfaceHigh,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke),
            )
            if (fraction > 0f) {
                drawArc(
                    color = progressColor,
                    startAngle = -90f,
                    sweepAngle = 360f * fraction.coerceAtMost(1f),
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
        }
        content()
    }
}

/** "Білки   54/135г" with a coloured progress bar underneath. */
@Composable
fun MacroBar(
    label: String,
    current: Double,
    target: Int?,
    color: Color,
    unit: String,
    modifier: Modifier = Modifier,
) {
    val fraction = if (target == null || target <= 0) 0f else (current / target).toFloat().coerceIn(0f, 1f)
    Column(modifier = modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, modifier = Modifier.weight(1f))
            Text(
                text = if (target != null) "${current.toInt()}/$target$unit" else "${current.toInt()}$unit",
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
            )
        }
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(color.copy(alpha = 0.22f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(color),
            )
        }
    }
}

/** Day labels under a chart; long periods only label every few days. */
@Composable
fun ChartLabels(labels: List<String>, modifier: Modifier = Modifier) {
    val step = when {
        labels.size <= 7 -> 1
        labels.size <= 14 -> 2
        else -> 5
    }
    Row(modifier = modifier.fillMaxWidth()) {
        labels.forEachIndexed { index, label ->
            val show = index % step == 0 || index == labels.lastIndex
            Text(
                text = if (show) label else "",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
        }
    }
}

/** One bar per day, with an optional dashed target line. */
@Composable
fun BarChart(
    values: List<Double>,
    color: Color,
    modifier: Modifier = Modifier,
    target: Double? = null,
    height: Dp = 150.dp,
) {
    Canvas(modifier = modifier.fillMaxWidth().height(height)) {
        if (values.isEmpty()) return@Canvas
        val maxValue = maxOf(values.maxOrNull() ?: 0.0, (target ?: 0.0) * 1.15, 1.0)
        val slot = size.width / values.size
        val barWidth = (slot * 0.55f).coerceAtMost(28.dp.toPx())
        values.forEachIndexed { index, value ->
            if (value <= 0.0) return@forEachIndexed
            val barHeight = (value / maxValue * size.height).toFloat()
            drawRoundRect(
                color = color,
                topLeft = Offset(index * slot + (slot - barWidth) / 2, size.height - barHeight),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
            )
        }
        if (target != null && target > 0) {
            val y = (size.height - target / maxValue * size.height).toFloat()
            drawLine(
                color = TextTertiary,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f),
            )
        }
    }
}

/** Stacked bars (e.g. protein + fat + carbs in grams), one stack per day. */
@Composable
fun StackedBarChart(
    series: List<List<Double>>,
    colors: List<Color>,
    modifier: Modifier = Modifier,
    height: Dp = 150.dp,
) {
    Canvas(modifier = modifier.fillMaxWidth().height(height)) {
        val days = series.firstOrNull()?.size ?: 0
        if (days == 0) return@Canvas
        val totals = (0 until days).map { day -> series.sumOf { it[day] } }
        val maxValue = maxOf(totals.maxOrNull() ?: 0.0, 1.0)
        val slot = size.width / days
        val barWidth = (slot * 0.55f).coerceAtMost(28.dp.toPx())
        for (day in 0 until days) {
            var top = size.height
            series.forEachIndexed { index, values ->
                val segment = (values[day] / maxValue * size.height).toFloat()
                if (segment > 0f) {
                    top -= segment
                    drawRect(
                        color = colors[index],
                        topLeft = Offset(day * slot + (slot - barWidth) / 2, top),
                        size = Size(barWidth, segment),
                    )
                }
            }
        }
    }
}

/** Weight chart: grey dots for weigh-ins, amber line for the 7-day average. */
@Composable
fun WeightChart(
    weights: List<Double?>,
    trend: List<Double?>,
    modifier: Modifier = Modifier,
    height: Dp = 150.dp,
) {
    Canvas(modifier = modifier.fillMaxWidth().height(height)) {
        val all = (weights + trend).filterNotNull()
        val count = maxOf(weights.size, trend.size)
        if (all.isEmpty() || count == 0) return@Canvas
        val minValue = all.minOrNull()!! - 0.5
        val maxValue = all.maxOrNull()!! + 0.5
        val slot = size.width / count

        fun x(index: Int) = index * slot + slot / 2
        fun y(value: Double) = ((maxValue - value) / (maxValue - minValue) * size.height).toFloat()

        weights.forEachIndexed { index, value ->
            if (value != null) drawCircle(TextTertiary, radius = 3.5.dp.toPx(), center = Offset(x(index), y(value)))
        }
        val path = Path()
        var started = false
        trend.forEachIndexed { index, value ->
            if (value == null) return@forEachIndexed
            if (!started) {
                path.moveTo(x(index), y(value))
                started = true
            } else {
                path.lineTo(x(index), y(value))
            }
        }
        if (started) {
            drawPath(path, color = Amber, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** Legend dot + label. */
@Composable
fun LegendDot(color: Color, label: String, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
    }
}

@Composable
fun ChartCard(
    title: String,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    LfCard(modifier = modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary, modifier = Modifier.weight(1f))
            trailing?.invoke()
        }
        Spacer(Modifier.height(16.dp))
        content()
    }
}

@Composable
fun ChartHint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
        modifier = Modifier.padding(vertical = 24.dp).fillMaxWidth(),
        textAlign = TextAlign.Center,
    )
}

/** Rounded progress-free pill used on stats ("85% В НОРМІ"). */
@Composable
fun BadgePill(text: String, textColor: Color, containerColor: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(containerColor)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(text.uppercase(), style = MaterialTheme.typography.labelLarge, color = textColor)
    }
}


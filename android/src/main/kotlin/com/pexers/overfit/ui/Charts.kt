package com.pexers.overfit.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pexers.overfit.core.ExercisePoint
import com.pexers.overfit.core.PeriodCount
import com.pexers.overfit.core.formatWeightNumber
import com.pexers.overfit.core.fromKg
import kotlin.math.max
import kotlin.math.min

enum class ChartMetric(val label: String) {
    MAX_WEIGHT("Max Weight"),
    EST_1RM("Est. 1RM"),
    VOLUME("Volume"),
}

@Composable
fun ExerciseProgressChart(
    points: List<ExercisePoint>,
    unit: String,
    metric: ChartMetric,
    weightless: Boolean = false,
    modifier: Modifier = Modifier,
) {
    if (points.isEmpty()) {
        Text(
            text = "Log workouts with this exercise to chart progress and PRs.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.padding(vertical = 24.dp),
        )
        return
    }

    val accent = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surfaceContainer
    val ink = MaterialTheme.colorScheme.onSurface
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val gold = if (isSystemInDarkTheme()) OverfitGoldDark else OverfitGoldLight

    val isRepsMode = remember(weightless, points) { weightless || points.all { it.maxWeightKg <= 0.0 } }
    val values = remember(points, unit, metric, isRepsMode) {
        points.map { p ->
            if (isRepsMode) {
                (if (metric == ChartMetric.VOLUME) p.totalReps.coerceAtLeast(p.bestRepsAtMax) else p.bestRepsAtMax).toDouble()
            } else {
                val kg = when (metric) {
                    ChartMetric.MAX_WEIGHT -> p.maxWeightKg
                    ChartMetric.EST_1RM -> p.est1RmKg
                    ChartMetric.VOLUME -> p.volumeKg
                }
                fromKg(kg, unit)
            }
        }
    }
    val rawMin = values.minOrNull() ?: 0.0
    val rawMax = values.maxOrNull() ?: 1.0
    val span = (rawMax - rawMin).takeIf { it > 0.001 } ?: max(rawMax * 0.2, 10.0)
    val minV = max(0.0, rawMin - span * 0.15)
    val maxV = rawMax + span * 0.15

    val latest = points.last()
    val latestKg = when (metric) {
        ChartMetric.MAX_WEIGHT -> latest.maxWeightKg
        ChartMetric.EST_1RM -> latest.est1RmKg
        ChartMetric.VOLUME -> latest.volumeKg
    }
    val peakText = if (isRepsMode) {
        "${(values.maxOrNull() ?: 0.0).toInt()} reps"
    } else {
        "${formatWeightNumber(maxKgValue(points, metric), unit)} $unit"
    }
    val latestText = if (isRepsMode) {
        "${values.last().toInt()} reps"
    } else {
        "${formatWeightNumber(latestKg, unit)} $unit"
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = "Peak: $peakText",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "Latest (${latest.date}): $latestText",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp),
        ) {
            val padX = 12.dp.toPx()
            val padY = 12.dp.toPx()
            val plotW = (size.width - padX * 2).coerceAtLeast(1f)
            val plotH = (size.height - padY * 2).coerceAtLeast(1f)

            val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
            for (i in 0..3) {
                val y = padY + plotH * (i / 3f)
                drawLine(gridColor, Offset(padX, y), Offset(padX + plotW, y), strokeWidth = 1.dp.toPx(), pathEffect = dash)
            }

            fun xAt(i: Int): Float =
                if (points.size == 1) padX + plotW / 2f else padX + (i.toFloat() / (points.size - 1)) * plotW

            fun yAt(v: Double): Float =
                padY + plotH - (((v - minV) / (maxV - minV).coerceAtLeast(0.001)).toFloat() * plotH)

            if (points.size > 1) {
                val line = Path()
                val area = Path()
                points.indices.forEach { i ->
                    val x = xAt(i)
                    val y = yAt(values[i])
                    if (i == 0) {
                        line.moveTo(x, y)
                        area.moveTo(x, padY + plotH)
                        area.lineTo(x, y)
                    } else {
                        line.lineTo(x, y)
                        area.lineTo(x, y)
                    }
                }
                area.lineTo(xAt(points.lastIndex), padY + plotH)
                area.close()
                drawPath(area, color = accent.copy(alpha = 0.12f))
                drawPath(
                    line,
                    color = accent,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }

            points.forEachIndexed { i, p ->
                val center = Offset(xAt(i), yAt(values[i]))
                val isPr = if (isRepsMode) {
                    metric != ChartMetric.VOLUME && p.isRepsPr
                } else {
                    when (metric) {
                        ChartMetric.MAX_WEIGHT -> p.isWeightPr
                        ChartMetric.EST_1RM -> p.is1RmPr
                        ChartMetric.VOLUME -> false
                    }
                }
                val radius = if (isPr) 5.5.dp.toPx() else 4.dp.toPx()
                drawCircle(color = if (isPr) gold else surface, radius = radius, center = center)
                drawCircle(
                    color = if (isPr) ink else accent,
                    radius = radius,
                    center = center,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(points.first().date, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (points.size > 1) {
                Text(points.last().date, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun maxKgValue(points: List<ExercisePoint>, metric: ChartMetric): Double =
    points.maxOfOrNull {
        when (metric) {
            ChartMetric.MAX_WEIGHT -> it.maxWeightKg
            ChartMetric.EST_1RM -> it.est1RmKg
            ChartMetric.VOLUME -> it.volumeKg
        }
    } ?: 0.0

@Composable
fun FrequencyBarChart(
    periods: List<PeriodCount>,
    modifier: Modifier = Modifier,
) {
    if (periods.isEmpty()) {
        Text(
            text = "No workouts recorded in this time range.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.padding(vertical = 16.dp),
        )
        return
    }
    val accent = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val maxCount = remember(periods) { max(1, periods.maxOf { it.count }) }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp),
        ) {
            val padY = 8.dp.toPx()
            val plotH = (size.height - padY * 2).coerceAtLeast(1f)
            drawLine(gridColor, Offset(0f, padY + plotH), Offset(size.width, padY + plotH), strokeWidth = 1.dp.toPx())
            val slotW = size.width / periods.size
            val barW = min(28.dp.toPx(), (slotW * 0.58f).coerceAtLeast(6.dp.toPx()))
            periods.forEachIndexed { i, p ->
                val h = (p.count.toFloat() / maxCount.toFloat()) * plotH
                val left = i * slotW + (slotW - barW) / 2f
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(left, padY + plotH - h),
                    size = Size(barW, h.coerceAtLeast(3.dp.toPx())),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(periods.first().label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Peak: $maxCount", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (periods.size > 1) {
                Text(periods.last().label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.BarPoint
import com.example.domain.ChartSlice
import com.example.domain.DateTimeUtils
import com.example.domain.HeatmapCell
import com.example.domain.LinePoint
import com.example.ui.theme.My2027Theme
import java.util.Locale

@Composable
fun CircularProgressRing(
    percentage: Float,
    centerLabel: String,
    centerSublabel: String,
    ringSize: Dp = 148.dp,
    strokeWidth: Dp = 14.dp,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    modifier: Modifier = Modifier
) {
    val clamped = percentage.coerceIn(0f, 100f)
    val animatedPct by animateFloatAsState(
        targetValue = clamped,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "ring_progress"
    )
    Box(
        modifier = modifier.size(ringSize),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(ringSize)) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            if (animatedPct > 0f) {
                drawArc(
                    color = activeColor,
                    startAngle = -90f,
                    sweepAngle = (animatedPct / 100f) * 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerLabel,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = centerSublabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun DonutDistributionChart(
    title: String,
    slices: List<ChartSlice>,
    formatValue: (Long) -> String,
    modifier: Modifier = Modifier
) {
    val palette = My2027Theme.colors.chartPalette
    val total = slices.sumOf { it.valueSeconds.coerceAtLeast(0L) }
    var selectedIdx by remember { mutableStateOf<Int?>(null) }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(14.dp))
            if (total <= 0L || slices.isEmpty()) {
                Text(
                    text = "No recorded data for this period yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 18.dp)
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier.size(118.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        Canvas(modifier = Modifier.size(118.dp)) {
                            val strokePx = 18.dp.toPx()
                            val inset = strokePx / 2f
                            val arcSize = Size(size.width - strokePx, size.height - strokePx)
                            drawArc(
                                color = trackColor,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(strokePx)
                            )
                            var start = -90f
                            slices.forEachIndexed { idx, slice ->
                                val sweep = (slice.valueSeconds.toFloat() / total.toFloat()) * 360f
                                if (sweep > 0.5f) {
                                    val isSel = selectedIdx == idx
                                    drawArc(
                                        color = palette[idx % palette.size],
                                        startAngle = start,
                                        sweepAngle = (sweep - 2f).coerceAtLeast(1f),
                                        useCenter = false,
                                        topLeft = Offset(inset, inset),
                                        size = arcSize,
                                        style = Stroke(if (isSel) strokePx + 5.dp.toPx() else strokePx)
                                    )
                                }
                                start += sweep
                            }
                        }
                        val active = selectedIdx?.let { slices.getOrNull(it) }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = formatValue(active?.valueSeconds ?: total),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = active?.label ?: "Total",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        slices.take(6).forEachIndexed { idx, slice ->
                            val pct = (slice.valueSeconds.toFloat() / total.toFloat()) * 100f
                            val isSelected = selectedIdx == idx
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.surfaceContainer
                                        else Color.Transparent
                                    )
                                    .clickable {
                                        selectedIdx = if (isSelected) null else idx
                                    }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .background(palette[idx % palette.size], CircleShape)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = slice.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = String.format(Locale.getDefault(), "%.0f%%", pct),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PlannedVsActualBarChart(
    title: String,
    points: List<BarPoint>,
    modifier: Modifier = Modifier
) {
    val plannedColor = My2027Theme.colors.upcoming.copy(alpha = 0.55f)
    val actualColor = MaterialTheme.colorScheme.primary
    val maxVal = (points.maxOfOrNull { maxOf(it.plannedMinutes, it.actualMinutes) } ?: 0L).coerceAtLeast(1L)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LegendDot(plannedColor, "Planned")
                    LegendDot(actualColor, "Actual")
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            if (points.all { it.plannedMinutes == 0L && it.actualMinutes == 0L }) {
                Text(
                    text = "No scheduled or tracked minutes yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 18.dp)
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    points.forEach { pt ->
                        val pFrac = pt.plannedMinutes.toFloat() / maxVal.toFloat()
                        val aFrac = pt.actualMinutes.toFloat() / maxVal.toFloat()
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.width(if (points.size <= 7) 38.dp else 32.dp)
                        ) {
                            Canvas(
                                modifier = Modifier
                                    .width(26.dp)
                                    .height(120.dp)
                            ) {
                                val barW = (size.width - 4.dp.toPx()) / 2f
                                val pH = (pFrac * size.height).coerceAtLeast(if (pt.plannedMinutes > 0) 4.dp.toPx() else 0f)
                                val aH = (aFrac * size.height).coerceAtLeast(if (pt.actualMinutes > 0) 4.dp.toPx() else 0f)
                                if (pH > 0f) {
                                    drawRoundRect(
                                        color = plannedColor,
                                        topLeft = Offset(0f, size.height - pH),
                                        size = Size(barW, pH),
                                        cornerRadius = CornerRadius(4.dp.toPx())
                                    )
                                }
                                if (aH > 0f) {
                                    drawRoundRect(
                                        color = actualColor,
                                        topLeft = Offset(barW + 4.dp.toPx(), size.height - aH),
                                        size = Size(barW, aH),
                                        cornerRadius = CornerRadius(4.dp.toPx())
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = pt.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TrendLineChart(
    title: String,
    points: List<LinePoint>,
    lineColor: Color = MaterialTheme.colorScheme.primary,
    subtitle: String? = null,
    modifier: Modifier = Modifier
) {
    val maxVal = (points.maxOfOrNull { it.valueMinutes } ?: 0L).coerceAtLeast(1L)
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            if (points.isEmpty() || points.all { it.valueMinutes == 0L }) {
                Text(
                    text = "Track timer sessions to see your productivity trend.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 18.dp)
                )
            } else {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                ) {
                    val h = size.height - 16.dp.toPx()
                    val w = size.width
                    // Subtle gridlines
                    for (i in 0..2) {
                        val y = h * (i / 2f) + 8.dp.toPx()
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                    if (points.size == 1) {
                        val y = h * (1f - points[0].valueMinutes.toFloat() / maxVal) + 8.dp.toPx()
                        drawCircle(lineColor, radius = 5.dp.toPx(), center = Offset(w / 2f, y))
                        return@Canvas
                    }
                    val stepX = w / (points.size - 1).toFloat()
                    val path = Path()
                    points.forEachIndexed { idx, pt ->
                        val x = idx * stepX
                        val y = h * (1f - pt.valueMinutes.toFloat() / maxVal) + 8.dp.toPx()
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        color = lineColor,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )
                    if (points.size <= 14) {
                        points.forEachIndexed { idx, pt ->
                            val x = idx * stepX
                            val y = h * (1f - pt.valueMinutes.toFloat() / maxVal) + 8.dp.toPx()
                            drawCircle(
                                color = lineColor,
                                radius = 3.5.dp.toPx(),
                                center = Offset(x, y)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val labelsToShow = if (points.size <= 12) points else listOf(
                        points.first(),
                        points[points.size / 2],
                        points.last()
                    )
                    labelsToShow.forEach {
                        Text(
                            text = it.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HourlyProductivityChart(
    hourlySeconds: List<Pair<Int, Long>>,
    modifier: Modifier = Modifier
) {
    val maxSec = (hourlySeconds.maxOfOrNull { it.second } ?: 0L).coerceAtLeast(1L)
    val barColor = My2027Theme.colors.completed

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Hourly Productivity",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(12.dp))
            if (hourlySeconds.all { it.second == 0L }) {
                Text(
                    text = "No focus sessions recorded for this day yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    hourlySeconds.forEach { (hour, sec) ->
                        val frac = sec.toFloat() / maxSec.toFloat()
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.width(18.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(12.dp)
                                    .height(78.dp),
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                if (sec > 0L) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height((frac * 78f).coerceAtLeast(4f).dp)
                                            .background(barColor, RoundedCornerShape(4.dp))
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(3.dp)
                                            .background(
                                                MaterialTheme.colorScheme.surfaceContainerHigh,
                                                RoundedCornerShape(2.dp)
                                            )
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (hour % 3 == 0) "${hour}h" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ActivityHeatmapCard(
    title: String,
    cells: List<HeatmapCell>,
    compactYearMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val baseColor = MaterialTheme.colorScheme.primary
    val emptyColor = MaterialTheme.colorScheme.surfaceContainerHigh
    var selected by remember { mutableStateOf<HeatmapCell?>(null) }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (selected != null) {
                    Text(
                        text = "${selected!!.dateKey}: ${DateTimeUtils.formatDurationSeconds(selected!!.actualSeconds, false)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            if (compactYearMode) {
                val columns = cells.chunked(7)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    columns.forEach { col ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            col.forEach { cell ->
                                Box(
                                    modifier = Modifier
                                        .size(11.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(heatColor(cell.level, emptyColor, baseColor))
                                        .clickable { selected = cell }
                                )
                            }
                        }
                    }
                }
            } else {
                val rows = cells.chunked(7)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    rows.forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            row.forEach { cell ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(30.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(heatColor(cell.level, emptyColor, baseColor))
                                        .clickable { selected = cell },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = DateTimeUtils.dayNumber(cell.dateKey).toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (cell.level >= 3) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            repeat(7 - row.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Less", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                for (lvl in 0..4) {
                    Box(
                        modifier = Modifier
                            .size(11.dp)
                            .background(heatColor(lvl, emptyColor, baseColor), RoundedCornerShape(3.dp))
                    )
                }
                Text("More", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun heatColor(level: Int, empty: Color, base: Color): Color = when (level) {
    0 -> empty
    1 -> base.copy(alpha = 0.25f)
    2 -> base.copy(alpha = 0.48f)
    3 -> base.copy(alpha = 0.72f)
    else -> base
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(8.dp).background(color, CircleShape))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

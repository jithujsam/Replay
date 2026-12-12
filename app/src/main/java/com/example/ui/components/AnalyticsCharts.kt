package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.analytics.DailyActivityPoint
import com.example.analytics.HourlyPoint
import com.example.analytics.WeekdayWeekendSplit
import com.example.analytics.WeeklyTrendPoint
import com.example.ui.theme.CobaltPulse
import com.example.ui.theme.ElectricMint
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.SolarTangerine
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val chartDateFmt = DateTimeFormatter.ofPattern("MMM d")

@Composable
fun ChartContainerCard(
    title: String,
    subtitle: String,
    accent: Color,
    trailingBadge: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!trailingBadge.isNullOrBlank()) {
                    Spacer(Modifier.width(8.dp))
                    ConfidencePill(text = trailingBadge, color = accent)
                }
            }
            Spacer(Modifier.height(14.dp))
            content()
        }
    }
}

@Composable
fun DailyMinutesBarChart(
    daily: List<DailyActivityPoint>,
    modifier: Modifier = Modifier
) {
    var selectedIdx by remember(daily) {
        mutableIntStateOf(daily.indices.maxByOrNull { daily[it].totalMs } ?: -1)
    }
    val selected = daily.getOrNull(selectedIdx)
    val maxMinutes = (daily.maxOfOrNull { it.totalMinutes } ?: 1.0).coerceAtLeast(1.0)
    val gridColor = MaterialTheme.colorScheme.outline

    ChartContainerCard(
        title = "Daily Listening Minutes",
        subtitle = selected?.let {
            "${it.date.format(chartDateFmt)} • ${it.totalMinutes.roundToInt()} min (${it.playCount} plays)"
        } ?: "Tap any bar to inspect daily duration",
        accent = ElectricMint,
        trailingBadge = "MINUTES",
        modifier = modifier
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .pointerInput(daily) {
                    detectTapGestures { tapOffset ->
                        if (daily.isNotEmpty() && size.width > 0) {
                            val idx = ((tapOffset.x / size.width) * daily.size).toInt()
                                .coerceIn(0, daily.lastIndex)
                            selectedIdx = idx
                        }
                    }
                }
        ) {
            val count = daily.size.coerceAtLeast(1)
            val slotW = size.width / count
            val barW = (slotW * 0.68f).coerceAtLeast(3f)

            // Horizontal reference lines
            for (step in 1..3) {
                val y = size.height * (step / 4f)
                drawLine(gridColor.copy(alpha = 0.5f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
            }

            daily.forEachIndexed { idx, point ->
                val ratio = (point.totalMinutes / maxMinutes).toFloat().coerceIn(0f, 1f)
                val barH = (size.height * 0.92f * ratio).coerceAtLeast(if (point.playCount > 0) 4f else 0f)
                val left = idx * slotW + (slotW - barW) / 2f
                val top = size.height - barH
                val isSelected = idx == selectedIdx
                val hasEstimateOnly = point.exactMs == 0L && point.estimatedMs > 0L
                val color = when {
                    isSelected -> ElectricMint
                    hasEstimateOnly -> SolarTangerine.copy(alpha = 0.78f)
                    else -> ElectricMint.copy(alpha = 0.55f)
                }
                if (barH > 0f) {
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(left, top),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Day 1", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Mid-month", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Day ${daily.size}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun DailyPlaysBarChart(
    daily: List<DailyActivityPoint>,
    modifier: Modifier = Modifier
) {
    var selectedIdx by remember(daily) {
        mutableIntStateOf(daily.indices.maxByOrNull { daily[it].playCount } ?: -1)
    }
    val selected = daily.getOrNull(selectedIdx)
    val maxPlays = (daily.maxOfOrNull { it.playCount } ?: 1).coerceAtLeast(1)
    val gridColor = MaterialTheme.colorScheme.outline

    ChartContainerCard(
        title = "Daily Play Counts",
        subtitle = selected?.let {
            "${it.date.format(chartDateFmt)} • ${it.playCount} play events"
        } ?: "Tap a day to inspect plays",
        accent = ElectricViolet,
        trailingBadge = "PLAYS",
        modifier = modifier
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
                .pointerInput(daily) {
                    detectTapGestures { tap ->
                        if (daily.isNotEmpty() && size.width > 0) {
                            selectedIdx = ((tap.x / size.width) * daily.size).toInt().coerceIn(0, daily.lastIndex)
                        }
                    }
                }
        ) {
            val count = daily.size.coerceAtLeast(1)
            val slotW = size.width / count
            val barW = (slotW * 0.66f).coerceAtLeast(3f)

            drawLine(gridColor.copy(alpha = 0.5f), Offset(0f, size.height * 0.5f), Offset(size.width, size.height * 0.5f), 1f)

            daily.forEachIndexed { idx, point ->
                val ratio = point.playCount.toFloat() / maxPlays.toFloat()
                val barH = (size.height * 0.92f * ratio).coerceAtLeast(if (point.playCount > 0) 4f else 0f)
                val left = idx * slotW + (slotW - barW) / 2f
                val top = size.height - barH
                val color = if (idx == selectedIdx) ElectricViolet else ElectricViolet.copy(alpha = 0.5f)
                if (barH > 0f) {
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(left, top),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                    )
                }
            }
        }
    }
}

@Composable
fun WeeklyTrendsLineChart(
    weeks: List<WeeklyTrendPoint>,
    modifier: Modifier = Modifier
) {
    val maxMin = (weeks.maxOfOrNull { it.totalMinutes } ?: 1.0).coerceAtLeast(1.0)
    val gridColor = MaterialTheme.colorScheme.outline

    ChartContainerCard(
        title = "Weekly Listening Trends",
        subtitle = "Total listening minutes grouped across weeks of the month",
        accent = CobaltPulse,
        trailingBadge = "TREND",
        modifier = modifier
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(136.dp)
        ) {
            if (weeks.isEmpty()) return@Canvas
            val padX = 18f
            val usableW = (size.width - padX * 2).coerceAtLeast(1f)
            val usableH = size.height * 0.85f

            drawLine(gridColor.copy(alpha = 0.45f), Offset(0f, size.height * 0.5f), Offset(size.width, size.height * 0.5f), 1f)

            val points = weeks.mapIndexed { idx, w ->
                val x = if (weeks.size == 1) size.width / 2f else padX + (idx.toFloat() / (weeks.size - 1)) * usableW
                val y = size.height - (w.totalMinutes.toFloat() / maxMin.toFloat()) * usableH - 8f
                Offset(x, y)
            }

            if (points.size >= 2) {
                val fillPath = Path().apply {
                    moveTo(points.first().x, size.height)
                    points.forEach { lineTo(it.x, it.y) }
                    lineTo(points.last().x, size.height)
                    close()
                }
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        listOf(CobaltPulse.copy(alpha = 0.34f), Color.Transparent)
                    )
                )

                val linePath = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    for (i in 1 until points.size) lineTo(points[i].x, points[i].y)
                }
                drawPath(
                    path = linePath,
                    color = CobaltPulse,
                    style = Stroke(width = 5f, cap = StrokeCap.Round)
                )
            }

            points.forEach { p ->
                drawCircle(color = CobaltPulse, radius = 8f, center = p)
                drawCircle(color = Color(0xFF0B0C0E), radius = 3.5f, center = p)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            weeks.forEach { w ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = w.weekLabel.substringBefore(" "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${w.totalMinutes.roundToInt()}m",
                        style = MaterialTheme.typography.labelSmall,
                        color = CobaltPulse
                    )
                }
            }
        }
    }
}

@Composable
fun HourlyDistributionChart(
    hourly: List<HourlyPoint>,
    modifier: Modifier = Modifier
) {
    val peak = hourly.maxByOrNull { it.playCount }
    val maxPlays = (peak?.playCount ?: 1).coerceAtLeast(1)

    ChartContainerCard(
        title = "Hourly Listening Distribution",
        subtitle = peak?.takeIf { it.playCount > 0 }?.let {
            "Peak listening hour: ${formatHourShort(it.hour)} (${it.playCount} plays)"
        } ?: "24-hour local timezone rhythm",
        accent = SolarTangerine,
        trailingBadge = "24H",
        modifier = modifier
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(126.dp)
        ) {
            val slotW = size.width / 24f
            val barW = (slotW * 0.66f).coerceAtLeast(3f)
            hourly.forEachIndexed { hour, pt ->
                val ratio = pt.playCount.toFloat() / maxPlays.toFloat()
                val h = (size.height * 0.9f * ratio).coerceAtLeast(if (pt.playCount > 0) 4f else 0f)
                val x = hour * slotW + (slotW - barW) / 2f
                val color = when {
                    hour == peak?.hour && pt.playCount > 0 -> SolarTangerine
                    hour >= 22 || hour < 5 -> ElectricViolet.copy(alpha = 0.72f)
                    else -> SolarTangerine.copy(alpha = 0.55f)
                }
                if (h > 0f) {
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(x, size.height - h),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("12a", "6a", "12p", "6p", "11p").forEach { label ->
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun WeekdayWeekendChart(
    split: WeekdayWeekendSplit,
    modifier: Modifier = Modifier
) {
    val wdFraction = (split.weekdaySharePercent / 100.0).toFloat().coerceIn(0f, 1f)
    val weFraction = (split.weekendSharePercent / 100.0).toFloat().coerceIn(0f, 1f)

    ChartContainerCard(
        title = "Weekday vs. Weekend",
        subtitle = "Share of total listening duration (Mon–Fri vs. Sat–Sun)",
        accent = ElectricMint,
        trailingBadge = "CADENCE",
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                if (wdFraction > 0.01f) {
                    Box(
                        modifier = Modifier
                            .weight(wdFraction.coerceAtLeast(0.02f))
                            .height(22.dp)
                            .background(ElectricMint)
                    )
                }
                if (weFraction > 0.01f) {
                    Box(
                        modifier = Modifier
                            .weight(weFraction.coerceAtLeast(0.02f))
                            .height(22.dp)
                            .background(ElectricViolet)
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(ElectricMint))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Weekdays • ${split.weekdaySharePercent.roundToInt()}%",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${split.weekdayMinutes.roundToInt()} min (${split.weekdayPlays} plays)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(ElectricViolet))
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Weekend • ${split.weekendSharePercent.roundToInt()}%",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${split.weekendMinutes.roundToInt()} min (${split.weekendPlays} plays)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun MonthlyActivityHeatmap(
    daily: List<DailyActivityPoint>,
    modifier: Modifier = Modifier
) {
    if (daily.isEmpty()) return
    var selectedDay by remember(daily) {
        mutableIntStateOf(daily.indices.maxByOrNull { daily[it].playCount } ?: 0)
    }
    val maxPlays = (daily.maxOfOrNull { it.playCount } ?: 1).coerceAtLeast(1)
    val firstDayOffset = (daily.first().date.dayOfWeek.value - 1).coerceIn(0, 6) // Mon=0..Sun=6
    val cells: List<DailyActivityPoint?> = List(firstDayOffset) { null } + daily
    val rows = cells.chunked(7)
    val chosen = daily.getOrNull(selectedDay)

    ChartContainerCard(
        title = "Listening Activity Heatmap",
        subtitle = chosen?.let {
            "${it.date.format(chartDateFmt)} • ${it.playCount} plays • ${it.totalMinutes.roundToInt()} min"
        } ?: "Tap a day tile to inspect",
        accent = ElectricMint,
        trailingBadge = "HEATMAP",
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach { d ->
                Text(
                    text = d,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            rows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (col in 0 until 7) {
                        val pt = row.getOrNull(col)
                        if (pt == null) {
                            Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                        } else {
                            val intensity = pt.playCount.toFloat() / maxPlays.toFloat()
                            val tileColor = when {
                                pt.playCount == 0 -> MaterialTheme.colorScheme.surfaceVariant
                                intensity < 0.25f -> ElectricMint.copy(alpha = 0.24f)
                                intensity < 0.55f -> ElectricMint.copy(alpha = 0.50f)
                                intensity < 0.80f -> ElectricMint.copy(alpha = 0.78f)
                                else -> ElectricMint
                            }
                            val dayIdx = pt.date.dayOfMonth - 1
                            val isSelected = dayIdx == selectedDay
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(tileColor)
                                    .clickable { selectedDay = dayIdx },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${pt.date.dayOfMonth}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (intensity >= 0.65f) {
                                        MaterialTheme.colorScheme.background
                                    } else if (isSelected) {
                                        ElectricMint
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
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
fun MiniBarTrendChart(
    values: List<Pair<String, Double>>,
    accent: Color,
    modifier: Modifier = Modifier
) {
    if (values.isEmpty()) return
    val maxVal = (values.maxOfOrNull { it.second } ?: 1.0).coerceAtLeast(1.0)
    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(104.dp)
        ) {
            val slotW = size.width / values.size.coerceAtLeast(1)
            val barW = (slotW * 0.58f).coerceAtLeast(6f)
            values.forEachIndexed { idx, (_, value) ->
                val ratio = (value / maxVal).toFloat().coerceIn(0f, 1f)
                val h = (size.height * 0.9f * ratio).coerceAtLeast(if (value > 0) 4f else 0f)
                val x = idx * slotW + (slotW - barW) / 2f
                drawRoundRect(
                    color = accent.copy(alpha = 0.35f + 0.65f * ratio),
                    topLeft = Offset(x, size.height - h),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val step = (values.size / 4).coerceAtLeast(1)
            values.forEachIndexed { idx, (label, _) ->
                if (idx == 0 || idx == values.lastIndex || idx % step == 0) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun formatHourShort(hour: Int): String = when {
    hour == 0 -> "12 AM"
    hour < 12 -> "$hour AM"
    hour == 12 -> "12 PM"
    else -> "${hour - 12} PM"
}

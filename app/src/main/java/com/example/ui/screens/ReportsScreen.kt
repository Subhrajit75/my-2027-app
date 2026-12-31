package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.BarPoint
import com.example.domain.ChartSlice
import com.example.domain.DateTimeUtils
import com.example.domain.ReportsCalculator
import com.example.ui.components.ActivityHeatmapCard
import com.example.ui.components.CircularProgressRing
import com.example.ui.components.DonutDistributionChart
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.HourlyProductivityChart
import com.example.ui.components.PlannedVsActualBarChart
import com.example.ui.components.TrendLineChart
import com.example.ui.theme.My2027Theme
import com.example.viewmodel.ProductivityViewModel
import java.util.Calendar
import java.util.Locale

private enum class ReportTab(val label: String) {
    TODAY("Today"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    YEARLY("Yearly")
}

@Composable
fun ReportsScreen(
    viewModel: ProductivityViewModel,
    modifier: Modifier = Modifier
) {
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val prefs by viewModel.preferencesState.collectAsStateWithLifecycle()

    val todayKey = remember(prefs.timezoneId) { DateTimeUtils.todayKey(prefs.timezoneId) }
    val todayCal = remember(todayKey) { DateTimeUtils.parseDateKeyToCalendar(todayKey, prefs.timezoneId) }

    var activeTab by remember { mutableStateOf(ReportTab.TODAY) }
    var weekAnchorDate by remember { mutableStateOf(todayKey) }
    var reportMonthYear by remember { mutableIntStateOf(todayCal.get(Calendar.YEAR)) }
    var reportMonthZero by remember { mutableIntStateOf(todayCal.get(Calendar.MONTH)) }
    var reportYear by remember { mutableIntStateOf(todayCal.get(Calendar.YEAR)) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item(key = "reports_header") {
            Column(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
            ) {
                Text(
                    text = "Reports",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Calculated strictly from your saved tasks and timer sessions",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ReportTab.entries.forEachIndexed { idx, tab ->
                        SegmentedButton(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            shape = SegmentedButtonDefaults.itemShape(idx, ReportTab.entries.size),
                            modifier = Modifier.testTag("report_tab_${tab.name.lowercase()}")
                        ) {
                            Text(tab.label, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        when (activeTab) {
            ReportTab.TODAY -> {
                val r = ReportsCalculator.computeToday(todayKey, tasks, sessions, prefs.timezoneId)
                item(key = "today_hero") {
                    HeroProgressCard(
                        title = DateTimeUtils.formatPrettyDateHeader(todayKey, prefs.timezoneId),
                        completionPct = r.completionRate,
                        kpiLeft = "${r.completedTasks}/${r.totalTasks}" to "Completed",
                        kpiMid = DateTimeUtils.formatDurationMinutes(r.plannedMinutes) to "Planned",
                        kpiRight = DateTimeUtils.formatDurationSeconds(r.actualSeconds, false) to "Actual"
                    )
                }
                item(key = "today_kpis") {
                    Row(
                        modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MiniStatTile("Pending", r.pendingTasks.toString(), My2027Theme.colors.pending, Modifier.weight(1f))
                        MiniStatTile("In Prog.", r.inProgressTasks.toString(), My2027Theme.colors.inProgress, Modifier.weight(1f))
                        MiniStatTile("Upcoming", r.upcomingTasks.toString(), My2027Theme.colors.upcoming, Modifier.weight(1f))
                        MiniStatTile("Overdue", r.overdueTasks.toString(), My2027Theme.colors.overdue, Modifier.weight(1f))
                    }
                }
                if (r.totalTasks == 0 && r.actualSeconds == 0L) {
                    item(key = "today_empty") {
                        EmptyStateCard(
                            drawableRes = R.drawable.img_empty_reports,
                            title = "No activity for today yet",
                            subtitle = "Add tasks and track focus sessions to unlock today's productivity charts.",
                            modifier = Modifier.widthIn(max = 760.dp)
                        )
                    }
                } else {
                    item(key = "today_status_donut") {
                        DonutDistributionChart(
                            title = "Completed vs Pending",
                            slices = listOf(
                                ChartSlice("Completed", r.completedTasks.toLong()),
                                ChartSlice("Pending", (r.totalTasks - r.completedTasks).coerceAtLeast(0).toLong())
                            ).filter { it.valueSeconds > 0L },
                            formatValue = { "$it" },
                            modifier = Modifier.widthIn(max = 760.dp)
                        )
                    }
                    item(key = "today_subject_donut") {
                        DonutDistributionChart(
                            title = "Subject Time Distribution",
                            slices = r.subjectDistribution,
                            formatValue = { DateTimeUtils.formatDurationSeconds(it, false) },
                            modifier = Modifier.widthIn(max = 760.dp)
                        )
                    }
                    item(key = "today_pva") {
                        PlannedVsActualBarChart(
                            title = "Planned vs Actual Time",
                            points = listOf(BarPoint("Today", r.plannedMinutes, r.actualSeconds / 60L)),
                            modifier = Modifier.widthIn(max = 760.dp)
                        )
                    }
                    item(key = "today_hourly") {
                        HourlyProductivityChart(
                            hourlySeconds = r.hourlySeconds,
                            modifier = Modifier.widthIn(max = 760.dp)
                        )
                    }
                }
            }

            ReportTab.WEEKLY -> {
                val r = ReportsCalculator.computeWeekly(
                    weekAnchorDate, prefs.weekStartEnum, tasks, sessions, prefs.timezoneId
                )
                item(key = "week_nav") {
                    PeriodNavBar(
                        label = "${r.weekDates.first().substring(5)} to ${r.weekDates.last().substring(5)}",
                        onPrev = { weekAnchorDate = DateTimeUtils.addDays(weekAnchorDate, -7, prefs.timezoneId) },
                        onNext = { weekAnchorDate = DateTimeUtils.addDays(weekAnchorDate, 7, prefs.timezoneId) }
                    )
                }
                item(key = "week_hero") {
                    HeroProgressCard(
                        title = "Weekly Progress",
                        completionPct = r.completionRate,
                        kpiLeft = "${r.completedTasks}/${r.totalTasks}" to "Tasks",
                        kpiMid = DateTimeUtils.formatDurationMinutes(r.plannedMinutes) to "Planned",
                        kpiRight = DateTimeUtils.formatHoursDecimal(r.actualSeconds) to "Actual"
                    )
                }
                item(key = "week_bars") {
                    PlannedVsActualBarChart(
                        title = "Daily Planned vs Actual (min)",
                        points = r.dailyBars,
                        modifier = Modifier.widthIn(max = 760.dp)
                    )
                }
                item(key = "week_trend") {
                    TrendLineChart(
                        title = "Daily Productivity Trend",
                        subtitle = "Recorded focus minutes per day",
                        points = r.dailyTrend,
                        modifier = Modifier.widthIn(max = 760.dp)
                    )
                }
                item(key = "week_subjects") {
                    DonutDistributionChart(
                        title = "Subject-Wise Distribution",
                        slices = r.subjectDistribution,
                        formatValue = { DateTimeUtils.formatHoursDecimal(it) },
                        modifier = Modifier.widthIn(max = 760.dp)
                    )
                }
            }

            ReportTab.MONTHLY -> {
                val r = ReportsCalculator.computeMonthly(
                    reportMonthYear, reportMonthZero, tasks, sessions, prefs.timezoneId
                )
                item(key = "month_nav") {
                    PeriodNavBar(
                        label = DateTimeUtils.monthLabel(reportMonthYear, reportMonthZero),
                        onPrev = {
                            val (ny, nm) = DateTimeUtils.addMonths(reportMonthYear, reportMonthZero, -1)
                            reportMonthYear = ny; reportMonthZero = nm
                        },
                        onNext = {
                            val (ny, nm) = DateTimeUtils.addMonths(reportMonthYear, reportMonthZero, 1)
                            reportMonthYear = ny; reportMonthZero = nm
                        }
                    )
                }
                item(key = "month_hero") {
                    HeroProgressCard(
                        title = "Monthly Summary",
                        completionPct = r.completionRate,
                        kpiLeft = "${r.completedTasks}/${r.totalTasks}" to "Tasks",
                        kpiMid = DateTimeUtils.formatHoursDecimal(r.actualSeconds) to "Total Hours",
                        kpiRight = DateTimeUtils.formatDurationSeconds(r.dailyAverageSeconds, false) to "Daily Avg"
                    )
                }
                item(key = "month_insights") {
                    Row(
                        modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MiniStatTile("Best Day", r.mostProductiveDay, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                        MiniStatTile("Top Subject", r.mostActiveSubject, My2027Theme.colors.upcoming, Modifier.weight(1f))
                        MiniStatTile(
                            "Consistency",
                            String.format(Locale.getDefault(), "%.0f%%", r.consistencyPct),
                            My2027Theme.colors.completed,
                            Modifier.weight(1f)
                        )
                    }
                }
                item(key = "month_line") {
                    TrendLineChart(
                        title = "Monthly Productivity Trend",
                        subtitle = "Recorded focus minutes per day",
                        points = r.trendPoints,
                        modifier = Modifier.widthIn(max = 760.dp)
                    )
                }
                item(key = "month_heatmap") {
                    ActivityHeatmapCard(
                        title = "Monthly Activity Heatmap",
                        cells = r.heatmap,
                        compactYearMode = false,
                        modifier = Modifier.widthIn(max = 760.dp)
                    )
                }
                item(key = "month_subjects") {
                    DonutDistributionChart(
                        title = "Subject-Wise Distribution",
                        slices = r.subjectDistribution,
                        formatValue = { DateTimeUtils.formatHoursDecimal(it) },
                        modifier = Modifier.widthIn(max = 760.dp)
                    )
                }
                item(key = "month_status") {
                    DonutDistributionChart(
                        title = "Completed vs Pending",
                        slices = listOf(
                            ChartSlice("Completed", r.completedTasks.toLong()),
                            ChartSlice("Pending", r.pendingTasks.coerceAtLeast(0).toLong())
                        ).filter { it.valueSeconds > 0L },
                        formatValue = { "$it" },
                        modifier = Modifier.widthIn(max = 760.dp)
                    )
                }
            }

            ReportTab.YEARLY -> {
                val r = ReportsCalculator.computeYearly(reportYear, tasks, sessions, prefs.timezoneId)
                item(key = "year_nav") {
                    PeriodNavBar(
                        label = "$reportYear",
                        onPrev = { reportYear -= 1 },
                        onNext = { reportYear += 1 }
                    )
                }
                item(key = "year_hero") {
                    HeroProgressCard(
                        title = "$reportYear Overview",
                        completionPct = r.completionRate,
                        kpiLeft = "${r.completedTasks}/${r.totalTasks}" to "Tasks",
                        kpiMid = DateTimeUtils.formatHoursDecimal(r.actualSeconds) to "Total Hours",
                        kpiRight = DateTimeUtils.formatDurationSeconds(r.dailyAverageSeconds, false) to "Daily Avg"
                    )
                }
                item(key = "year_insights") {
                    Row(
                        modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MiniStatTile("Best Month", r.mostProductiveMonth, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                        MiniStatTile("Top Subject", r.mostActiveSubject, My2027Theme.colors.completed, Modifier.weight(1f))
                    }
                }
                item(key = "year_bars") {
                    PlannedVsActualBarChart(
                        title = "Monthly Planned vs Actual (min)",
                        points = r.monthlyBars,
                        modifier = Modifier.widthIn(max = 760.dp)
                    )
                }
                item(key = "year_line") {
                    TrendLineChart(
                        title = "Monthly Hours Trend",
                        subtitle = "Focus minutes logged each month",
                        points = r.monthlyHoursTrend,
                        lineColor = My2027Theme.colors.completed,
                        modifier = Modifier.widthIn(max = 760.dp)
                    )
                }
                item(key = "year_subjects") {
                    DonutDistributionChart(
                        title = "Subject-Wise Distribution",
                        slices = r.subjectDistribution,
                        formatValue = { DateTimeUtils.formatHoursDecimal(it) },
                        modifier = Modifier.widthIn(max = 760.dp)
                    )
                }
                item(key = "year_heatmap") {
                    ActivityHeatmapCard(
                        title = "Yearly Activity Heatmap",
                        cells = r.heatmap,
                        compactYearMode = true,
                        modifier = Modifier.widthIn(max = 760.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroProgressCard(
    title: String,
    completionPct: Float,
    kpiLeft: Pair<String, String>,
    kpiMid: Pair<String, String>,
    kpiRight: Pair<String, String>
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
        modifier = Modifier
            .widthIn(max = 760.dp)
            .fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            CircularProgressRing(
                percentage = completionPct,
                centerLabel = String.format(Locale.getDefault(), "%.0f%%", completionPct),
                centerSublabel = "Completion"
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                HeroKpi(kpiLeft.first, kpiLeft.second, Modifier.weight(1f))
                HeroKpi(kpiMid.first, kpiMid.second, Modifier.weight(1f))
                HeroKpi(kpiRight.first, kpiRight.second, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun HeroKpi(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MiniStatTile(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 2
            )
        }
    }
}

@Composable
private fun PeriodNavBar(
    label: String,
    onPrev: () -> Unit,
    onNext: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 0.5.dp,
        modifier = Modifier
            .widthIn(max = 760.dp)
            .fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onPrev) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous period")
            }
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
            )
            IconButton(onClick = onNext) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next period")
            }
        }
    }
}

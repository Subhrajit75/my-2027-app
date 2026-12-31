package com.example.domain

import com.example.data.model.TaskItem
import com.example.data.model.TaskStatus
import com.example.data.model.TimerSession
import com.example.data.model.WeekStartDay
import java.util.Calendar
import java.util.Locale

data class ChartSlice(val label: String, val valueSeconds: Long)
data class BarPoint(val label: String, val plannedMinutes: Long, val actualMinutes: Long)
data class LinePoint(val label: String, val valueMinutes: Long, val completionPct: Float = 0f)
data class HeatmapCell(val dateKey: String, val actualSeconds: Long, val level: Int)

data class TodayReport(
    val dateKey: String,
    val totalTasks: Int,
    val completedTasks: Int,
    val pendingTasks: Int,
    val inProgressTasks: Int,
    val upcomingTasks: Int,
    val overdueTasks: Int,
    val plannedMinutes: Long,
    val actualSeconds: Long,
    val completionRate: Float,
    val subjectDistribution: List<ChartSlice>,
    val hourlySeconds: List<Pair<Int, Long>>
)

data class WeeklyReport(
    val weekDates: List<String>,
    val totalTasks: Int,
    val completedTasks: Int,
    val pendingTasks: Int,
    val completionRate: Float,
    val plannedMinutes: Long,
    val actualSeconds: Long,
    val dailyBars: List<BarPoint>,
    val dailyTrend: List<LinePoint>,
    val subjectDistribution: List<ChartSlice>
)

data class MonthlyReport(
    val year: Int,
    val monthZeroBased: Int,
    val totalTasks: Int,
    val completedTasks: Int,
    val pendingTasks: Int,
    val completionRate: Float,
    val plannedMinutes: Long,
    val actualSeconds: Long,
    val dailyAverageSeconds: Long,
    val mostProductiveDay: String,
    val mostActiveSubject: String,
    val consistencyPct: Float,
    val trendPoints: List<LinePoint>,
    val heatmap: List<HeatmapCell>,
    val subjectDistribution: List<ChartSlice>
)

data class YearlyReport(
    val year: Int,
    val totalTasks: Int,
    val completedTasks: Int,
    val pendingTasks: Int,
    val completionRate: Float,
    val plannedMinutes: Long,
    val actualSeconds: Long,
    val dailyAverageSeconds: Long,
    val mostProductiveMonth: String,
    val mostActiveSubject: String,
    val monthlyBars: List<BarPoint>,
    val monthlyHoursTrend: List<LinePoint>,
    val monthlyCompletionRates: List<Pair<String, Float>>,
    val subjectDistribution: List<ChartSlice>,
    val heatmap: List<HeatmapCell>
)

/**
 * Strictly accurate report calculator:
 * - Completion Rate = Completed Tasks / Total Tasks * 100
 * - Actual Time = Sum of recorded TimerSession slices (never planned duration!)
 * - Respects midnight crossings and user timezone
 */
object ReportsCalculator {

    private fun completionRateOf(completed: Int, total: Int): Float =
        if (total <= 0) 0f else (completed.toFloat() / total.toFloat()) * 100f

    private fun sessionSlicesForRange(
        sessions: List<TimerSession>,
        allowedDates: Set<String>,
        timezoneId: String
    ): Map<String, Long> {
        val byDate = mutableMapOf<String, Long>()
        sessions.forEach { s ->
            val slices = if (s.startedAtMillis > 0L && s.endedAtMillis > s.startedAtMillis) {
                DateTimeUtils.splitSessionByDayAndHour(s.startedAtMillis, s.endedAtMillis, timezoneId)
            } else {
                listOf(Triple(s.dateKey, 0, s.durationSeconds.coerceAtLeast(0L)))
            }
            // Scale proportionally if paused time existed within [startedAt, endedAt]
            val rawSpan = slices.sumOf { it.third }
            val actualTotal = s.durationSeconds.coerceAtLeast(0L)
            slices.forEach { (dKey, _, rawSec) ->
                if (dKey in allowedDates) {
                    val weighted = if (rawSpan > 0L && actualTotal < rawSpan) {
                        ((rawSec.toDouble() / rawSpan.toDouble()) * actualTotal.toDouble()).toLong()
                    } else {
                        minOf(rawSec, actualTotal)
                    }
                    byDate[dKey] = (byDate[dKey] ?: 0L) + weighted
                }
            }
        }
        return byDate
    }

    private fun subjectSlicesForRange(
        sessions: List<TimerSession>,
        allowedDates: Set<String>,
        timezoneId: String
    ): List<ChartSlice> {
        val bySubject = mutableMapOf<String, Long>()
        sessions.forEach { s ->
            val slices = if (s.startedAtMillis > 0L && s.endedAtMillis > s.startedAtMillis) {
                DateTimeUtils.splitSessionByDayAndHour(s.startedAtMillis, s.endedAtMillis, timezoneId)
            } else {
                listOf(Triple(s.dateKey, 0, s.durationSeconds.coerceAtLeast(0L)))
            }
            val rawSpan = slices.sumOf { it.third }
            val actualTotal = s.durationSeconds.coerceAtLeast(0L)
            val matchedRaw = slices.filter { it.first in allowedDates }.sumOf { it.third }
            if (matchedRaw > 0L) {
                val weighted = if (rawSpan > 0L && actualTotal < rawSpan) {
                    ((matchedRaw.toDouble() / rawSpan.toDouble()) * actualTotal.toDouble()).toLong()
                } else {
                    minOf(matchedRaw, actualTotal)
                }
                if (weighted > 0L) {
                    val key = s.subject.trim().ifBlank { "Uncategorized" }
                    bySubject[key] = (bySubject[key] ?: 0L) + weighted
                }
            }
        }
        return bySubject.entries
            .sortedByDescending { it.value }
            .map { ChartSlice(it.key, it.value) }
    }

    private fun intensityLevel(seconds: Long): Int = when {
        seconds <= 0L -> 0
        seconds < 1800L -> 1      // < 30 min
        seconds < 3600L -> 2      // 30-60 min
        seconds < 7200L -> 3      // 1-2 hours
        else -> 4                 // 2+ hours
    }

    fun computeToday(
        dateKey: String,
        tasks: List<TaskItem>,
        sessions: List<TimerSession>,
        timezoneId: String
    ): TodayReport {
        val dayTasks = tasks.filter { it.scheduledDate == dateKey }
        val completed = dayTasks.count { it.statusEnum == TaskStatus.COMPLETED }
        val pending = dayTasks.count { it.statusEnum == TaskStatus.PENDING }
        val inProgress = dayTasks.count { it.statusEnum == TaskStatus.IN_PROGRESS }
        val upcoming = dayTasks.count { it.statusEnum == TaskStatus.UPCOMING }
        val overdue = dayTasks.count { it.statusEnum == TaskStatus.OVERDUE }
        val plannedMin = dayTasks.sumOf { it.plannedDurationMinutes.coerceAtLeast(0L) }

        val dateSet = setOf(dateKey)
        val byDate = sessionSlicesForRange(sessions, dateSet, timezoneId)
        val actualSec = byDate[dateKey] ?: 0L

        val hourly = LongArray(24)
        sessions.forEach { s ->
            val slices = if (s.startedAtMillis > 0L && s.endedAtMillis > s.startedAtMillis) {
                DateTimeUtils.splitSessionByDayAndHour(s.startedAtMillis, s.endedAtMillis, timezoneId)
            } else {
                listOf(Triple(s.dateKey, 9, s.durationSeconds.coerceAtLeast(0L)))
            }
            val rawSpan = slices.sumOf { it.third }
            val actualTotal = s.durationSeconds.coerceAtLeast(0L)
            slices.forEach { (dKey, hour, rawSec) ->
                if (dKey == dateKey && hour in 0..23) {
                    val weighted = if (rawSpan > 0L && actualTotal < rawSpan) {
                        ((rawSec.toDouble() / rawSpan.toDouble()) * actualTotal.toDouble()).toLong()
                    } else {
                        minOf(rawSec, actualTotal)
                    }
                    hourly[hour] += weighted
                }
            }
        }

        return TodayReport(
            dateKey = dateKey,
            totalTasks = dayTasks.size,
            completedTasks = completed,
            pendingTasks = pending,
            inProgressTasks = inProgress,
            upcomingTasks = upcoming,
            overdueTasks = overdue,
            plannedMinutes = plannedMin,
            actualSeconds = actualSec,
            completionRate = completionRateOf(completed, dayTasks.size),
            subjectDistribution = subjectSlicesForRange(sessions, dateSet, timezoneId),
            hourlySeconds = hourly.indices.map { it to hourly[it] }
        )
    }

    fun computeWeekly(
        referenceDateKey: String,
        weekStartDay: WeekStartDay,
        tasks: List<TaskItem>,
        sessions: List<TimerSession>,
        timezoneId: String
    ): WeeklyReport {
        val dates = DateTimeUtils.weekDateKeys(referenceDateKey, weekStartDay, timezoneId)
        val dateSet = dates.toSet()
        val weekTasks = tasks.filter { it.scheduledDate in dateSet }
        val completed = weekTasks.count { it.statusEnum == TaskStatus.COMPLETED }
        val pending = weekTasks.size - completed
        val plannedMin = weekTasks.sumOf { it.plannedDurationMinutes.coerceAtLeast(0L) }
        val actualByDate = sessionSlicesForRange(sessions, dateSet, timezoneId)
        val totalActualSec = actualByDate.values.sum()

        val bars = dates.map { dKey ->
            val dTasks = weekTasks.filter { it.scheduledDate == dKey }
            BarPoint(
                label = DateTimeUtils.dayOfWeekShort(dKey, timezoneId).take(3),
                plannedMinutes = dTasks.sumOf { it.plannedDurationMinutes.coerceAtLeast(0L) },
                actualMinutes = (actualByDate[dKey] ?: 0L) / 60L
            )
        }

        val trend = dates.map { dKey ->
            val dTasks = weekTasks.filter { it.scheduledDate == dKey }
            val dDone = dTasks.count { it.statusEnum == TaskStatus.COMPLETED }
            LinePoint(
                label = DateTimeUtils.dayOfWeekShort(dKey, timezoneId).take(3),
                valueMinutes = (actualByDate[dKey] ?: 0L) / 60L,
                completionPct = completionRateOf(dDone, dTasks.size)
            )
        }

        return WeeklyReport(
            weekDates = dates,
            totalTasks = weekTasks.size,
            completedTasks = completed,
            pendingTasks = pending,
            completionRate = completionRateOf(completed, weekTasks.size),
            plannedMinutes = plannedMin,
            actualSeconds = totalActualSec,
            dailyBars = bars,
            dailyTrend = trend,
            subjectDistribution = subjectSlicesForRange(sessions, dateSet, timezoneId)
        )
    }

    fun computeMonthly(
        year: Int,
        monthZeroBased: Int,
        tasks: List<TaskItem>,
        sessions: List<TimerSession>,
        timezoneId: String
    ): MonthlyReport {
        val dates = DateTimeUtils.monthDateKeys(year, monthZeroBased)
        val dateSet = dates.toSet()
        val monthTasks = tasks.filter { it.scheduledDate in dateSet }
        val completed = monthTasks.count { it.statusEnum == TaskStatus.COMPLETED }
        val pending = monthTasks.size - completed
        val plannedMin = monthTasks.sumOf { it.plannedDurationMinutes.coerceAtLeast(0L) }
        val actualByDate = sessionSlicesForRange(sessions, dateSet, timezoneId)
        val totalActualSec = actualByDate.values.sum()
        val subjects = subjectSlicesForRange(sessions, dateSet, timezoneId)

        val activeDays = dates.count { (actualByDate[it] ?: 0L) > 0L }
        val bestDayEntry = actualByDate.maxByOrNull { it.value }
        val bestDay = if (bestDayEntry != null && bestDayEntry.value > 0L) {
            "Day ${DateTimeUtils.dayNumber(bestDayEntry.key)} (${DateTimeUtils.formatDurationSeconds(bestDayEntry.value, includeSeconds = false)})"
        } else "—"

        val trend = dates.map { dKey ->
            val dTasks = monthTasks.filter { it.scheduledDate == dKey }
            val dDone = dTasks.count { it.statusEnum == TaskStatus.COMPLETED }
            LinePoint(
                label = DateTimeUtils.dayNumber(dKey).toString(),
                valueMinutes = (actualByDate[dKey] ?: 0L) / 60L,
                completionPct = completionRateOf(dDone, dTasks.size)
            )
        }

        val heatmap = dates.map { dKey ->
            val sec = actualByDate[dKey] ?: 0L
            HeatmapCell(dateKey = dKey, actualSeconds = sec, level = intensityLevel(sec))
        }

        return MonthlyReport(
            year = year,
            monthZeroBased = monthZeroBased,
            totalTasks = monthTasks.size,
            completedTasks = completed,
            pendingTasks = pending,
            completionRate = completionRateOf(completed, monthTasks.size),
            plannedMinutes = plannedMin,
            actualSeconds = totalActualSec,
            dailyAverageSeconds = if (dates.isNotEmpty()) totalActualSec / dates.size else 0L,
            mostProductiveDay = bestDay,
            mostActiveSubject = subjects.firstOrNull()?.label ?: "—",
            consistencyPct = if (dates.isNotEmpty()) (activeDays.toFloat() / dates.size.toFloat()) * 100f else 0f,
            trendPoints = trend,
            heatmap = heatmap,
            subjectDistribution = subjects
        )
    }

    fun computeYearly(
        year: Int,
        tasks: List<TaskItem>,
        sessions: List<TimerSession>,
        timezoneId: String
    ): YearlyReport {
        val prefix = String.format(Locale.US, "%04d-", year)
        val allYearDates = mutableListOf<String>()
        for (m in 0..11) {
            allYearDates.addAll(DateTimeUtils.monthDateKeys(year, m))
        }
        val dateSet = allYearDates.toSet()
        val yearTasks = tasks.filter { it.scheduledDate.startsWith(prefix) }
        val completed = yearTasks.count { it.statusEnum == TaskStatus.COMPLETED }
        val pending = yearTasks.size - completed
        val plannedMin = yearTasks.sumOf { it.plannedDurationMinutes.coerceAtLeast(0L) }
        val actualByDate = sessionSlicesForRange(sessions, dateSet, timezoneId)
        val totalActualSec = actualByDate.values.sum()
        val subjects = subjectSlicesForRange(sessions, dateSet, timezoneId)

        val monthlyBars = mutableListOf<BarPoint>()
        val monthlyHoursTrend = mutableListOf<LinePoint>()
        val monthlyCompletionRates = mutableListOf<Pair<String, Float>>()
        var bestMonthLabel = "—"
        var bestMonthSeconds = 0L

        for (m in 0..11) {
            val mKey = DateTimeUtils.yearMonthKey(year, m)
            val mShort = DateTimeUtils.monthLabel(year, m, short = true)
            val mTasks = yearTasks.filter { it.scheduledDate.startsWith(mKey) }
            val mDone = mTasks.count { it.statusEnum == TaskStatus.COMPLETED }
            val mPlannedMin = mTasks.sumOf { it.plannedDurationMinutes.coerceAtLeast(0L) }
            val mActualSec = actualByDate.entries
                .filter { it.key.startsWith(mKey) }
                .sumOf { it.value }
            if (mActualSec > bestMonthSeconds) {
                bestMonthSeconds = mActualSec
                bestMonthLabel = "$mShort (${DateTimeUtils.formatHoursDecimal(mActualSec)})"
            }
            val pct = completionRateOf(mDone, mTasks.size)
            monthlyBars.add(BarPoint(mShort, mPlannedMin, mActualSec / 60L))
            monthlyHoursTrend.add(LinePoint(mShort, mActualSec / 60L, pct))
            monthlyCompletionRates.add(mShort to pct)
        }

        val heatmap = allYearDates.map { dKey ->
            val sec = actualByDate[dKey] ?: 0L
            HeatmapCell(dateKey = dKey, actualSeconds = sec, level = intensityLevel(sec))
        }

        val cal = Calendar.getInstance().apply { set(year, 0, 1) }
        val daysInYear = cal.getActualMaximum(Calendar.DAY_OF_YEAR).coerceAtLeast(365)

        return YearlyReport(
            year = year,
            totalTasks = yearTasks.size,
            completedTasks = completed,
            pendingTasks = pending,
            completionRate = completionRateOf(completed, yearTasks.size),
            plannedMinutes = plannedMin,
            actualSeconds = totalActualSec,
            dailyAverageSeconds = totalActualSec / daysInYear,
            mostProductiveMonth = bestMonthLabel,
            mostActiveSubject = subjects.firstOrNull()?.label ?: "—",
            monthlyBars = monthlyBars,
            monthlyHoursTrend = monthlyHoursTrend,
            monthlyCompletionRates = monthlyCompletionRates,
            subjectDistribution = subjects,
            heatmap = heatmap
        )
    }
}

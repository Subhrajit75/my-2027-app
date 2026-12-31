package com.example.domain

import com.example.data.model.DateFormatStyle
import com.example.data.model.WeekStartDay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

/**
 * Pure java.util.Calendar / SimpleDateFormat date utilities compatible down to API 24
 * without requiring core library desugaring.
 */
object DateTimeUtils {

    private fun resolveTimeZone(timezoneId: String?): TimeZone {
        if (timezoneId.isNullOrBlank()) return TimeZone.getDefault()
        return TimeZone.getTimeZone(timezoneId)
    }

    fun calendarFor(timezoneId: String? = null, epochMillis: Long = System.currentTimeMillis()): Calendar {
        return Calendar.getInstance(resolveTimeZone(timezoneId)).apply {
            timeInMillis = epochMillis
        }
    }

    fun todayKey(timezoneId: String? = null): String = dateKeyFromMillis(System.currentTimeMillis(), timezoneId)

    fun dateKeyFromMillis(epochMillis: Long, timezoneId: String? = null): String {
        val cal = calendarFor(timezoneId, epochMillis)
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun parseDateKeyToCalendar(dateKey: String, timezoneId: String? = null): Calendar {
        val cal = calendarFor(timezoneId)
        val parts = dateKey.split("-")
        if (parts.size == 3) {
            val year = parts[0].toIntOrNull() ?: cal.get(Calendar.YEAR)
            val month = (parts[1].toIntOrNull() ?: 1) - 1
            val day = parts[2].toIntOrNull() ?: 1
            cal.set(year, month, day, 0, 0, 0)
            cal.set(Calendar.MILLISECOND, 0)
        }
        return cal
    }

    fun dateKeyToStartMillis(dateKey: String, timezoneId: String? = null): Long =
        parseDateKeyToCalendar(dateKey, timezoneId).timeInMillis

    fun dateKeyAndMinutesToMillis(
        dateKey: String,
        minutesSinceMidnight: Int,
        timezoneId: String? = null
    ): Long {
        val cal = parseDateKeyToCalendar(dateKey, timezoneId)
        cal.add(Calendar.MINUTE, minutesSinceMidnight)
        return cal.timeInMillis
    }

    fun addDays(dateKey: String, days: Int, timezoneId: String? = null): String {
        val cal = parseDateKeyToCalendar(dateKey, timezoneId)
        cal.add(Calendar.DAY_OF_YEAR, days)
        return dateKeyFromMillis(cal.timeInMillis, timezoneId)
    }

    fun addMonths(year: Int, monthZeroBased: Int, delta: Int): Pair<Int, Int> {
        val cal = Calendar.getInstance().apply {
            set(year, monthZeroBased, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.MONTH, delta)
        }
        return cal.get(Calendar.YEAR) to cal.get(Calendar.MONTH)
    }

    fun weekStartKey(
        referenceDateKey: String,
        weekStartDay: WeekStartDay,
        timezoneId: String? = null
    ): String {
        val cal = parseDateKeyToCalendar(referenceDateKey, timezoneId)
        val targetDow = if (weekStartDay == WeekStartDay.MONDAY) Calendar.MONDAY else Calendar.SUNDAY
        val currentDow = cal.get(Calendar.DAY_OF_WEEK)
        val diff = (currentDow - targetDow + 7) % 7
        cal.add(Calendar.DAY_OF_YEAR, -diff)
        return dateKeyFromMillis(cal.timeInMillis, timezoneId)
    }

    fun weekDateKeys(
        referenceDateKey: String,
        weekStartDay: WeekStartDay,
        timezoneId: String? = null
    ): List<String> {
        val start = weekStartKey(referenceDateKey, weekStartDay, timezoneId)
        return (0..6).map { addDays(start, it, timezoneId) }
    }

    fun monthDateKeys(year: Int, monthZeroBased: Int): List<String> {
        val cal = Calendar.getInstance().apply {
            set(year, monthZeroBased, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        return (1..maxDay).map { day ->
            String.format(Locale.US, "%04d-%02d-%02d", year, monthZeroBased + 1, day)
        }
    }

    fun yearMonthKey(year: Int, monthZeroBased: Int): String =
        String.format(Locale.US, "%04d-%02d", year, monthZeroBased + 1)

    fun dayOfWeekShort(dateKey: String, timezoneId: String? = null): String {
        val cal = parseDateKeyToCalendar(dateKey, timezoneId)
        val sdf = SimpleDateFormat("EEE", Locale.getDefault()).apply {
            timeZone = resolveTimeZone(timezoneId)
        }
        return sdf.format(cal.time)
    }

    fun dayNumber(dateKey: String): Int =
        dateKey.split("-").getOrNull(2)?.toIntOrNull() ?: 1

    fun monthLabel(year: Int, monthZeroBased: Int, short: Boolean = false): String {
        val cal = Calendar.getInstance().apply {
            set(year, monthZeroBased, 1)
        }
        val pattern = if (short) "MMM" else "MMMM yyyy"
        return SimpleDateFormat(pattern, Locale.getDefault()).format(cal.time)
    }

    fun formatDisplayDate(
        dateKey: String,
        style: DateFormatStyle,
        timezoneId: String? = null
    ): String {
        val cal = parseDateKeyToCalendar(dateKey, timezoneId)
        val sdf = SimpleDateFormat(style.pattern, Locale.getDefault()).apply {
            timeZone = resolveTimeZone(timezoneId)
        }
        return sdf.format(cal.time)
    }

    fun formatPrettyDateHeader(dateKey: String, timezoneId: String? = null): String {
        val cal = parseDateKeyToCalendar(dateKey, timezoneId)
        val sdf = SimpleDateFormat("EEEE, MMM d", Locale.getDefault()).apply {
            timeZone = resolveTimeZone(timezoneId)
        }
        return sdf.format(cal.time)
    }

    fun formatTimeOfDay(minutesSinceMidnight: Int, use24Hour: Boolean): String {
        val safe = ((minutesSinceMidnight % 1440) + 1440) % 1440
        val hour = safe / 60
        val minute = safe % 60
        return if (use24Hour) {
            String.format(Locale.getDefault(), "%02d:%02d", hour, minute)
        } else {
            val suffix = if (hour < 12) "AM" else "PM"
            val h12 = when {
                hour == 0 -> 12
                hour > 12 -> hour - 12
                else -> hour
            }
            String.format(Locale.getDefault(), "%d:%02d %s", h12, minute, suffix)
        }
    }

    fun formatDurationSeconds(seconds: Long, includeSeconds: Boolean = true): String {
        val total = abs(seconds)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return when {
            includeSeconds && h > 0 -> String.format(Locale.getDefault(), "%d:%02d:%02d", h, m, s)
            includeSeconds -> String.format(Locale.getDefault(), "%02d:%02d", m, s)
            h > 0 && m > 0 -> "${h}h ${m}m"
            h > 0 -> "${h}h"
            else -> "${m}m"
        }
    }

    fun formatDurationMinutes(minutes: Long): String {
        val total = abs(minutes)
        val h = total / 60
        val m = total % 60
        return when {
            h > 0 && m > 0 -> "${h}h ${m}m"
            h > 0 -> "${h}h"
            else -> "${m}m"
        }
    }

    fun formatHoursDecimal(seconds: Long): String {
        val hours = seconds.toDouble() / 3600.0
        return String.format(Locale.getDefault(), "%.1fh", hours)
    }

    fun formatTimestamp(millis: Long, use24Hour: Boolean, timezoneId: String? = null): String {
        val pattern = if (use24Hour) "MMM d, HH:mm" else "MMM d, h:mm a"
        val sdf = SimpleDateFormat(pattern, Locale.getDefault()).apply {
            timeZone = resolveTimeZone(timezoneId)
        }
        return sdf.format(Date(millis))
    }

    fun computePlannedMinutes(startMinutes: Int, endMinutes: Int): Int {
        val diff = endMinutes - startMinutes
        return when {
            diff > 0 -> diff
            diff < 0 -> diff + 1440 // crosses midnight cleanly!
            else -> 60
        }.coerceIn(1, 1440)
    }

    fun reminderLabel(minutesBefore: Long): String = when (minutesBefore) {
        -1L -> "Off"
        0L -> "At start"
        60L -> "1 hour before"
        else -> "$minutesBefore min before"
    }

    /**
     * Splits a timer session across midnight boundaries in the user's local timezone
     * so hourly and daily analytics are strictly accurate.
     */
    fun splitSessionByDayAndHour(
        startedAtMillis: Long,
        endedAtMillis: Long,
        timezoneId: String?
    ): List<Triple<String, Int, Long>> {
        if (endedAtMillis <= startedAtMillis) return emptyList()
        val results = mutableListOf<Triple<String, Int, Long>>()
        val tz = resolveTimeZone(timezoneId)
        var cursor = startedAtMillis
        while (cursor < endedAtMillis) {
            val cal = Calendar.getInstance(tz).apply { timeInMillis = cursor }
            val dateKey = dateKeyFromMillis(cursor, timezoneId)
            val hour = cal.get(Calendar.HOUR_OF_DAY)
            val nextHourCal = Calendar.getInstance(tz).apply {
                timeInMillis = cursor
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                add(Calendar.HOUR_OF_DAY, 1)
            }
            val sliceEnd = minOf(endedAtMillis, nextHourCal.timeInMillis)
            val sliceSeconds = (sliceEnd - cursor) / 1000L
            if (sliceSeconds > 0L) {
                results.add(Triple(dateKey, hour, sliceSeconds))
            }
            cursor = if (sliceEnd <= cursor) endedAtMillis else sliceEnd
        }
        return results
    }

    fun firstDayOffsetInMonth(
        year: Int,
        monthZeroBased: Int,
        weekStartDay: WeekStartDay
    ): Int {
        val cal = Calendar.getInstance().apply { set(year, monthZeroBased, 1) }
        val firstDow = cal.get(Calendar.DAY_OF_WEEK)
        val startDow = if (weekStartDay == WeekStartDay.MONDAY) Calendar.MONDAY else Calendar.SUNDAY
        return (firstDow - startDow + 7) % 7
    }
}

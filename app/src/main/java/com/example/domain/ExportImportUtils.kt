package com.example.domain

import com.example.data.model.AccentColor
import com.example.data.model.DateFormatStyle
import com.example.data.model.TaskItem
import com.example.data.model.TaskPriority
import com.example.data.model.TaskStatus
import com.example.data.model.ThemeMode
import com.example.data.model.TimerSession
import com.example.data.model.UserPreferences
import com.example.data.model.WeekStartDay
import org.json.JSONArray
import org.json.JSONObject

data class BackupBundle(
    val tasks: List<TaskItem>,
    val sessions: List<TimerSession>,
    val preferences: UserPreferences?
)

object ExportImportUtils {

    fun buildJsonBackup(
        tasks: List<TaskItem>,
        sessions: List<TimerSession>,
        preferences: UserPreferences
    ): String {
        val root = JSONObject().apply {
            put("app", "MY 2027")
            put("schemaVersion", 1)
            put("exportedAtMillis", System.currentTimeMillis())
            put("preferences", JSONObject().apply {
                put("themeMode", preferences.themeMode)
                put("accentColor", preferences.accentColor)
                put("notificationsEnabled", preferences.notificationsEnabled)
                put("defaultReminderMinutes", preferences.defaultReminderMinutes)
                put("soundEnabled", preferences.soundEnabled)
                put("dailyReminderEnabled", preferences.dailyReminderEnabled)
                put("dailyReminderHour", preferences.dailyReminderHour)
                put("dailyReminderMinute", preferences.dailyReminderMinute)
                put("overdueRemindersEnabled", preferences.overdueRemindersEnabled)
                put("completionNotificationsEnabled", preferences.completionNotificationsEnabled)
                put("use24HourFormat", preferences.use24HourFormat)
                put("dateFormat", preferences.dateFormat)
                put("weekStartDay", preferences.weekStartDay)
                put("timezoneId", preferences.timezoneId)
            })
            put("tasks", JSONArray().apply {
                tasks.forEach { t ->
                    put(JSONObject().apply {
                        put("id", t.id)
                        put("title", t.title)
                        put("subject", t.subject)
                        put("topic", t.topic)
                        put("notes", t.notes)
                        put("scheduledDate", t.scheduledDate)
                        put("startTimeMinutes", t.startTimeMinutes)
                        put("endTimeMinutes", t.endTimeMinutes)
                        put("plannedDurationMinutes", t.plannedDurationMinutes)
                        put("actualSeconds", t.actualSeconds)
                        put("priority", t.priority)
                        put("status", t.status)
                        put("reminderMinutesBefore", t.reminderMinutesBefore)
                        put("completedAtMillis", t.completedAtMillis)
                        put("createdAtMillis", t.createdAtMillis)
                    })
                }
            })
            put("timerSessions", JSONArray().apply {
                sessions.forEach { s ->
                    put(JSONObject().apply {
                        put("id", s.id)
                        put("taskId", s.taskId)
                        put("taskTitle", s.taskTitle)
                        put("subject", s.subject)
                        put("dateKey", s.dateKey)
                        put("startedAtMillis", s.startedAtMillis)
                        put("endedAtMillis", s.endedAtMillis)
                        put("durationSeconds", s.durationSeconds)
                        put("pauseSegmentsCount", s.pauseSegmentsCount)
                    })
                }
            })
        }
        return root.toString(2)
    }

    fun parseJsonBackup(jsonText: String): Result<BackupBundle> = runCatching {
        val root = JSONObject(jsonText)
        val tasksJson = root.optJSONArray("tasks") ?: JSONArray()
        val tasks = mutableListOf<TaskItem>()
        for (i in 0 until tasksJson.length()) {
            val o = tasksJson.getJSONObject(i)
            val title = o.optString("title").trim()
            val date = o.optString("scheduledDate").trim()
            if (title.isBlank() || date.length != 10) continue
            tasks.add(
                TaskItem(
                    id = o.optString("id").takeIf { it.matches(Regex("^[a-zA-Z0-9_\\-]{1,128}$")) } ?: "",
                    title = title.take(160),
                    subject = o.optString("subject").take(80),
                    topic = o.optString("topic").take(120),
                    notes = o.optString("notes").take(2000),
                    scheduledDate = date,
                    startTimeMinutes = o.optLong("startTimeMinutes", 540L).coerceIn(0L, 1439L),
                    endTimeMinutes = o.optLong("endTimeMinutes", 600L).coerceIn(0L, 1439L),
                    plannedDurationMinutes = o.optLong("plannedDurationMinutes", 60L).coerceIn(1L, 1440L),
                    actualSeconds = o.optLong("actualSeconds", 0L).coerceIn(0L, 8640000L),
                    priority = TaskPriority.fromRaw(o.optString("priority")).name,
                    status = TaskStatus.fromRaw(o.optString("status")).name,
                    reminderMinutesBefore = o.optLong("reminderMinutesBefore", 15L).coerceIn(-1L, 1440L),
                    completedAtMillis = o.optLong("completedAtMillis", 0L).coerceAtLeast(0L),
                    createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()).coerceAtLeast(0L)
                )
            )
        }

        val sessionsJson = root.optJSONArray("timerSessions") ?: JSONArray()
        val sessions = mutableListOf<TimerSession>()
        for (i in 0 until sessionsJson.length()) {
            val o = sessionsJson.getJSONObject(i)
            val taskId = o.optString("taskId").trim()
            val taskTitle = o.optString("taskTitle").trim()
            val dateKey = o.optString("dateKey").trim()
            val start = o.optLong("startedAtMillis", 0L)
            val end = o.optLong("endedAtMillis", start)
            if (taskId.isBlank() || taskTitle.isBlank() || dateKey.length != 10 || start <= 0L) continue
            sessions.add(
                TimerSession(
                    id = o.optString("id").takeIf { it.matches(Regex("^[a-zA-Z0-9_\\-]{1,128}$")) } ?: "",
                    taskId = taskId.take(128),
                    taskTitle = taskTitle.take(160),
                    subject = o.optString("subject").take(80),
                    dateKey = dateKey,
                    startedAtMillis = start,
                    endedAtMillis = maxOf(start, end),
                    durationSeconds = o.optLong("durationSeconds", 0L).coerceIn(0L, 86400L),
                    pauseSegmentsCount = o.optLong("pauseSegmentsCount", 0L).coerceIn(0L, 500L)
                )
            )
        }

        val prefsObj = root.optJSONObject("preferences")
        val prefs = prefsObj?.let { p ->
            UserPreferences(
                themeMode = ThemeMode.fromRaw(p.optString("themeMode")).name,
                accentColor = AccentColor.fromRaw(p.optString("accentColor")).name,
                notificationsEnabled = p.optBoolean("notificationsEnabled", true),
                defaultReminderMinutes = p.optLong("defaultReminderMinutes", 15L).coerceIn(-1L, 1440L),
                soundEnabled = p.optBoolean("soundEnabled", true),
                dailyReminderEnabled = p.optBoolean("dailyReminderEnabled", false),
                dailyReminderHour = p.optLong("dailyReminderHour", 8L).coerceIn(0L, 23L),
                dailyReminderMinute = p.optLong("dailyReminderMinute", 0L).coerceIn(0L, 59L),
                overdueRemindersEnabled = p.optBoolean("overdueRemindersEnabled", true),
                completionNotificationsEnabled = p.optBoolean("completionNotificationsEnabled", true),
                use24HourFormat = p.optBoolean("use24HourFormat", false),
                dateFormat = DateFormatStyle.fromRaw(p.optString("dateFormat")).name,
                weekStartDay = WeekStartDay.fromRaw(p.optString("weekStartDay")).name,
                timezoneId = p.optString("timezoneId").ifBlank { java.util.TimeZone.getDefault().id }.take(80)
            )
        }
        BackupBundle(tasks = tasks, sessions = sessions, preferences = prefs)
    }

    private fun csvEscape(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    fun buildCsvReport(
        tasks: List<TaskItem>,
        sessions: List<TimerSession>,
        use24Hour: Boolean
    ): String {
        val sb = StringBuilder()
        sb.appendLine("Task ID,Title,Subject,Topic,Date,Start Time,End Time,Planned Minutes,Actual Seconds,Actual Formatted,Priority,Status,Reminder Minutes,Notes")
        tasks.sortedWith(compareBy({ it.scheduledDate }, { it.startTimeMinutes })).forEach { t ->
            val recordedSec = sessions.filter { it.taskId == t.id }.sumOf { it.durationSeconds }
            sb.append(csvEscape(t.id)).append(',')
                .append(csvEscape(t.title)).append(',')
                .append(csvEscape(t.subject)).append(',')
                .append(csvEscape(t.topic)).append(',')
                .append(csvEscape(t.scheduledDate)).append(',')
                .append(csvEscape(DateTimeUtils.formatTimeOfDay(t.startTimeMinutes.toInt(), use24Hour))).append(',')
                .append(csvEscape(DateTimeUtils.formatTimeOfDay(t.endTimeMinutes.toInt(), use24Hour))).append(',')
                .append(t.plannedDurationMinutes).append(',')
                .append(recordedSec).append(',')
                .append(csvEscape(DateTimeUtils.formatDurationSeconds(recordedSec))).append(',')
                .append(csvEscape(t.priorityEnum.label)).append(',')
                .append(csvEscape(t.statusEnum.label)).append(',')
                .append(t.reminderMinutesBefore).append(',')
                .append(csvEscape(t.notes))
                .appendLine()
        }
        return sb.toString()
    }
}

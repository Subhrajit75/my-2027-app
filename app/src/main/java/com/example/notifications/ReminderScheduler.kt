package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.data.model.NotificationType
import com.example.data.model.TaskItem
import com.example.data.model.TaskStatus
import com.example.data.model.UserPreferences
import com.example.domain.DateTimeUtils
import java.util.Calendar
import kotlin.math.abs

object ReminderScheduler {

    private const val DAILY_REQUEST_CODE = 990001

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return am.canScheduleExactAlarms()
    }

    private fun requestCodeFor(taskId: String, suffix: String): Int =
        abs("$taskId::$suffix".hashCode() % 800000) + 100

    fun scheduleTaskReminders(
        context: Context,
        task: TaskItem,
        prefs: UserPreferences
    ) {
        cancelTaskReminders(context, task.id)
        if (!prefs.notificationsEnabled || task.statusEnum == TaskStatus.COMPLETED) return

        val tz = prefs.timezoneId
        val startMillis = DateTimeUtils.dateKeyAndMinutesToMillis(
            task.scheduledDate,
            task.startTimeMinutes.toInt(),
            tz
        )
        val endMillis = startMillis + task.plannedDurationMinutes * 60_000L
        val now = System.currentTimeMillis()
        val startTimeText = DateTimeUtils.formatTimeOfDay(
            task.startTimeMinutes.toInt(),
            prefs.use24HourFormat
        )

        val reminderMinutes = if (task.reminderMinutesBefore >= 0L) {
            task.reminderMinutesBefore
        } else {
            return
        }
        val triggerMillis = startMillis - reminderMinutes * 60_000L
        if (triggerMillis > now + 5_000L) {
            scheduleExactOrFallback(
                context = context,
                requestCode = requestCodeFor(task.id, "REMINDER"),
                triggerAtMillis = triggerMillis,
                taskId = task.id,
                taskTitle = task.title,
                startTimeText = startTimeText,
                type = NotificationType.REMINDER
            )
        }

        if (prefs.overdueRemindersEnabled && endMillis > now + 10_000L) {
            scheduleExactOrFallback(
                context = context,
                requestCode = requestCodeFor(task.id, "OVERDUE"),
                triggerAtMillis = endMillis + 60_000L,
                taskId = task.id,
                taskTitle = task.title,
                startTimeText = startTimeText,
                type = NotificationType.OVERDUE
            )
        }
    }

    fun scheduleSnooze(
        context: Context,
        taskId: String,
        taskTitle: String,
        startTimeText: String,
        snoozeMinutes: Int
    ) {
        val trigger = System.currentTimeMillis() + snoozeMinutes * 60_000L
        scheduleExactOrFallback(
            context = context,
            requestCode = requestCodeFor(taskId, "SNOOZED"),
            triggerAtMillis = trigger,
            taskId = taskId,
            taskTitle = taskTitle,
            startTimeText = startTimeText,
            type = NotificationType.SNOOZED
        )
    }

    fun cancelTaskReminders(context: Context, taskId: String) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        listOf("REMINDER", "OVERDUE", "SNOOZED").forEach { suffix ->
            val rc = requestCodeFor(taskId, suffix)
            val intent = Intent(context, ReminderReceiver::class.java)
            val pi = PendingIntent.getBroadcast(
                context,
                rc,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                am.cancel(pi)
                pi.cancel()
            }
        }
    }

    fun syncDailyReminder(context: Context, prefs: UserPreferences) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val cancelIntent = Intent(context, ReminderReceiver::class.java)
        val existing = PendingIntent.getBroadcast(
            context,
            DAILY_REQUEST_CODE,
            cancelIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (!prefs.notificationsEnabled || !prefs.dailyReminderEnabled) {
            if (existing != null) {
                am.cancel(existing)
                existing.cancel()
            }
            return
        }

        val cal = DateTimeUtils.calendarFor(prefs.timezoneId).apply {
            set(Calendar.HOUR_OF_DAY, prefs.dailyReminderHour.toInt().coerceIn(0, 23))
            set(Calendar.MINUTE, prefs.dailyReminderMinute.toInt().coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis() + 5_000L) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        scheduleExactOrFallback(
            context = context,
            requestCode = DAILY_REQUEST_CODE,
            triggerAtMillis = cal.timeInMillis,
            taskId = "",
            taskTitle = "Daily Planning Reminder",
            startTimeText = "",
            type = NotificationType.DAILY
        )
    }

    private fun scheduleExactOrFallback(
        context: Context,
        requestCode: Int,
        triggerAtMillis: Long,
        taskId: String,
        taskTitle: String,
        startTimeText: String,
        type: NotificationType
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(NotificationHelper.EXTRA_TASK_ID, taskId)
            putExtra(NotificationHelper.EXTRA_TASK_TITLE, taskTitle)
            putExtra(NotificationHelper.EXTRA_START_TIME_TEXT, startTimeText)
            putExtra(NotificationHelper.EXTRA_NOTIFICATION_ID, requestCode)
            putExtra(NotificationHelper.EXTRA_TYPE, type.name)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            if (canScheduleExactAlarms(context)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }
        }
    }
}

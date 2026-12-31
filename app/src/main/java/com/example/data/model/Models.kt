package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.TimeZone

enum class TaskPriority(val label: String, val rank: Int) {
    URGENT("Urgent", 4),
    HIGH("High", 3),
    MEDIUM("Medium", 2),
    LOW("Low", 1);

    companion object {
        fun fromRaw(raw: String?): TaskPriority =
            entries.firstOrNull { it.name == raw } ?: MEDIUM
    }
}

enum class TaskStatus(val label: String) {
    UPCOMING("Upcoming"),
    IN_PROGRESS("In Progress"),
    COMPLETED("Completed"),
    PENDING("Pending"),
    OVERDUE("Overdue");

    companion object {
        fun fromRaw(raw: String?): TaskStatus =
            entries.firstOrNull { it.name == raw } ?: UPCOMING
    }
}

enum class ThemeMode(val label: String) {
    LIGHT("Light"),
    DARK("Dark"),
    SYSTEM("System");

    companion object {
        fun fromRaw(raw: String?): ThemeMode =
            entries.firstOrNull { it.name == raw } ?: SYSTEM
    }
}

enum class AccentColor(val label: String) {
    LAVENDER("Lavender"),
    PASTEL_BLUE("Pastel Blue"),
    SAGE_GREEN("Sage Green"),
    MUTED_PEACH("Muted Peach");

    companion object {
        fun fromRaw(raw: String?): AccentColor =
            entries.firstOrNull { it.name == raw } ?: LAVENDER
    }
}

enum class DateFormatStyle(val label: String, val pattern: String) {
    YYYY_MM_DD("YYYY-MM-DD", "yyyy-MM-dd"),
    DD_MM_YYYY("DD/MM/YYYY", "dd/MM/yyyy"),
    MM_DD_YYYY("MM/DD/YYYY", "MM/dd/yyyy");

    companion object {
        fun fromRaw(raw: String?): DateFormatStyle =
            entries.firstOrNull { it.name == raw } ?: DD_MM_YYYY
    }
}

enum class WeekStartDay(val label: String) {
    MONDAY("Monday"),
    SUNDAY("Sunday");

    companion object {
        fun fromRaw(raw: String?): WeekStartDay =
            entries.firstOrNull { it.name == raw } ?: MONDAY
    }
}

enum class NotificationType(val label: String) {
    REMINDER("Reminder"),
    OVERDUE("Overdue"),
    DAILY("Daily"),
    COMPLETION("Completed"),
    TEST("Test"),
    SNOOZED("Snoozed");

    companion object {
        fun fromRaw(raw: String?): NotificationType =
            entries.firstOrNull { it.name == raw } ?: REMINDER
    }
}

enum class SortOption(val label: String) {
    SCHEDULED_TIME("Scheduled time"),
    CREATED_DATE("Creation date"),
    PRIORITY("Priority"),
    TITLE("Title")
}

@Keep
@IgnoreExtraProperties
data class TaskItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val subject: String = "",
    val topic: String = "",
    val notes: String = "",
    val scheduledDate: String = "",
    val startTimeMinutes: Long = 540L,
    val endTimeMinutes: Long = 600L,
    val plannedDurationMinutes: Long = 60L,
    val actualSeconds: Long = 0L,
    val priority: String = TaskPriority.MEDIUM.name,
    val status: String = TaskStatus.UPCOMING.name,
    val reminderMinutesBefore: Long = 15L,
    val completedAtMillis: Long = 0L,
    val createdAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val priorityEnum: TaskPriority get() = TaskPriority.fromRaw(priority)
    val statusEnum: TaskStatus get() = TaskStatus.fromRaw(status)
    val crossesMidnight: Boolean get() = endTimeMinutes < startTimeMinutes
}

@Keep
@IgnoreExtraProperties
data class TimerSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val taskId: String = "",
    val taskTitle: String = "",
    val subject: String = "",
    val dateKey: String = "",
    val startedAtMillis: Long = 0L,
    val endedAtMillis: Long = 0L,
    val durationSeconds: Long = 0L,
    val pauseSegmentsCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ActiveTimerState(
    @DocumentId val id: String = "",
    val userId: String = "",
    val taskId: String = "",
    val taskTitle: String = "",
    val running: Boolean = false,
    val paused: Boolean = false,
    val sessionStartMillis: Long = 0L,
    val segmentStartMillis: Long = 0L,
    val accumulatedSeconds: Long = 0L,
    val pauseCount: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun elapsedSecondsAt(nowMillis: Long): Long {
        if (taskId.isBlank()) return 0L
        return if (running && !paused && segmentStartMillis > 0L) {
            accumulatedSeconds + ((nowMillis - segmentStartMillis).coerceAtLeast(0L) / 1000L)
        } else {
            accumulatedSeconds
        }
    }
}

@Keep
@IgnoreExtraProperties
data class NotificationHistoryEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val taskId: String = "",
    val title: String = "",
    val body: String = "",
    val type: String = NotificationType.REMINDER.name,
    val sentAtMillis: Long = 0L,
    val actionTaken: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val typeEnum: NotificationType get() = NotificationType.fromRaw(type)
}

@Keep
@IgnoreExtraProperties
data class UserPreferences(
    @DocumentId val id: String = "",
    val userId: String = "",
    val themeMode: String = ThemeMode.SYSTEM.name,
    val accentColor: String = AccentColor.LAVENDER.name,
    val notificationsEnabled: Boolean = true,
    val defaultReminderMinutes: Long = 15L,
    val soundEnabled: Boolean = true,
    val dailyReminderEnabled: Boolean = false,
    val dailyReminderHour: Long = 8L,
    val dailyReminderMinute: Long = 0L,
    val overdueRemindersEnabled: Boolean = true,
    val completionNotificationsEnabled: Boolean = true,
    val use24HourFormat: Boolean = false,
    val dateFormat: String = DateFormatStyle.DD_MM_YYYY.name,
    val weekStartDay: String = WeekStartDay.MONDAY.name,
    val timezoneId: String = TimeZone.getDefault().id,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val themeModeEnum: ThemeMode get() = ThemeMode.fromRaw(themeMode)
    val accentColorEnum: AccentColor get() = AccentColor.fromRaw(accentColor)
    val dateFormatEnum: DateFormatStyle get() = DateFormatStyle.fromRaw(dateFormat)
    val weekStartEnum: WeekStartDay get() = WeekStartDay.fromRaw(weekStartDay)
}

data class TaskFilterState(
    val query: String = "",
    val dateKey: String? = null,
    val subject: String? = null,
    val priority: TaskPriority? = null,
    val status: TaskStatus? = null,
    val sortOption: SortOption = SortOption.SCHEDULED_TIME
) {
    val hasActiveFilters: Boolean
        get() = dateKey != null || subject != null || priority != null || status != null ||
            sortOption != SortOption.SCHEDULED_TIME
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

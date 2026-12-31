package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.example.R
import com.example.data.LocalTimerCache
import com.example.data.ProductivityRepository
import com.example.data.model.NotificationType
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val taskId = intent.getStringExtra(NotificationHelper.EXTRA_TASK_ID).orEmpty()
        val taskTitle = intent.getStringExtra(NotificationHelper.EXTRA_TASK_TITLE).orEmpty()
        val startTimeText = intent.getStringExtra(NotificationHelper.EXTRA_START_TIME_TEXT).orEmpty()
        val notifId = intent.getIntExtra(NotificationHelper.EXTRA_NOTIFICATION_ID, 1001)
        val type = NotificationType.fromRaw(intent.getStringExtra(NotificationHelper.EXTRA_TYPE))

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                val cache = LocalTimerCache(context.applicationContext)
                if (!cache.areNotificationsEnabled()) return@launch
                val dedupeKey = "${taskId}_${type.name}"
                if (cache.wasRecentlySent(dedupeKey, windowMillis = 90_000L)) return@launch

                val soundEnabled = cache.isSoundEnabled()
                val (title, body) = when (type) {
                    NotificationType.REMINDER -> {
                        "Your upcoming task is about to start!" to
                            "$taskTitle — Scheduled at $startTimeText."
                    }
                    NotificationType.SNOOZED -> {
                        "Snoozed Reminder" to
                            "$taskTitle — Ready to resume? Scheduled at $startTimeText."
                    }
                    NotificationType.OVERDUE -> {
                        "Task Overdue" to
                            "$taskTitle has passed its planned end time. Mark complete or reschedule."
                    }
                    NotificationType.DAILY -> {
                        "Plan Your Day · MY 2027" to
                            "Review today's tasks and set your focus timers."
                    }
                    NotificationType.COMPLETION -> {
                        "Task Completed" to "$taskTitle is done!"
                    }
                    NotificationType.TEST -> {
                        "MY 2027 Test Reminder" to
                            "Notifications are working smoothly on this device."
                    }
                }

                val shown = NotificationHelper.showTaskNotification(
                    context = context.applicationContext,
                    notificationId = notifId,
                    taskId = taskId,
                    title = title,
                    body = body,
                    startTimeText = startTimeText,
                    soundEnabled = soundEnabled,
                    isDaily = type == NotificationType.DAILY
                )
                if (shown) {
                    cache.markNotificationSent(dedupeKey, System.currentTimeMillis())
                    val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
                    if (!uid.isNullOrBlank()) {
                        val db = FirebaseFirestore.getInstance(
                            context.applicationContext.getString(R.string.firestore_database_id)
                        )
                        ProductivityRepository(db).logNotificationHistory(
                            userId = uid,
                            taskId = taskId,
                            title = title,
                            body = body,
                            type = type,
                            actionTaken = "Delivered"
                        )
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val taskId = intent.getStringExtra(NotificationHelper.EXTRA_TASK_ID).orEmpty()
        val taskTitle = intent.getStringExtra(NotificationHelper.EXTRA_TASK_TITLE).orEmpty()
        val startTimeText = intent.getStringExtra(NotificationHelper.EXTRA_START_TIME_TEXT).orEmpty()
        val notifId = intent.getIntExtra(NotificationHelper.EXTRA_NOTIFICATION_ID, 0)

        val snoozeMinutes = when (intent.action) {
            NotificationHelper.ACTION_SNOOZE_5 -> 5
            NotificationHelper.ACTION_SNOOZE_10 -> 10
            NotificationHelper.ACTION_SNOOZE_15 -> 15
            else -> 0
        }

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                if (notifId != 0) {
                    NotificationManagerCompat.from(context).cancel(notifId)
                }
                if (snoozeMinutes > 0 && taskId.isNotBlank()) {
                    ReminderScheduler.scheduleSnooze(
                        context = context.applicationContext,
                        taskId = taskId,
                        taskTitle = taskTitle,
                        startTimeText = startTimeText,
                        snoozeMinutes = snoozeMinutes
                    )
                    val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
                    if (!uid.isNullOrBlank()) {
                        val db = FirebaseFirestore.getInstance(
                            context.applicationContext.getString(R.string.firestore_database_id)
                        )
                        ProductivityRepository(db).logNotificationHistory(
                            userId = uid,
                            taskId = taskId,
                            title = taskTitle,
                            body = "Snoozed for $snoozeMinutes minutes",
                            type = NotificationType.SNOOZED,
                            actionTaken = "Snoozed ${snoozeMinutes}m"
                        )
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED
        ) {
            // Active task alarms are automatically re-synced once the app/user session initializes.
            NotificationHelper.ensureChannels(context.applicationContext)
        }
    }
}

package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object NotificationHelper {
    const val CHANNEL_REMINDERS = "my2027_reminders"
    const val CHANNEL_REMINDERS_SILENT = "my2027_reminders_silent"
    const val CHANNEL_DAILY = "my2027_daily"

    const val ACTION_START_TASK = "com.example.action.START_TASK"
    const val ACTION_SNOOZE_5 = "com.example.action.SNOOZE_5"
    const val ACTION_SNOOZE_10 = "com.example.action.SNOOZE_10"
    const val ACTION_SNOOZE_15 = "com.example.action.SNOOZE_15"

    const val EXTRA_TASK_ID = "extra_task_id"
    const val EXTRA_TASK_TITLE = "extra_task_title"
    const val EXTRA_START_TIME_TEXT = "extra_start_time_text"
    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    const val EXTRA_TYPE = "extra_type"
    const val EXTRA_START_TASK_DEEP_LINK = "extra_start_task_deep_link"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val remindersChannel = NotificationChannel(
            CHANNEL_REMINDERS,
            "Task Reminders",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts before your scheduled tasks start."
            enableVibration(true)
        }

        val silentChannel = NotificationChannel(
            CHANNEL_REMINDERS_SILENT,
            "Silent Task Reminders",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Quiet alerts without sound."
            setSound(null, null)
            enableVibration(false)
        }

        val dailyChannel = NotificationChannel(
            CHANNEL_DAILY,
            "Daily Digest",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Optional daily planning reminders."
        }

        manager.createNotificationChannels(listOf(remindersChannel, silentChannel, dailyChannel))
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun showTaskNotification(
        context: Context,
        notificationId: Int,
        taskId: String,
        title: String,
        body: String,
        startTimeText: String,
        soundEnabled: Boolean,
        isDaily: Boolean = false
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannels(context)

        val channelId = when {
            isDaily -> CHANNEL_DAILY
            soundEnabled -> CHANNEL_REMINDERS
            else -> CHANNEL_REMINDERS_SILENT
        }

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            context,
            notificationId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(if (isDaily) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openPending)

        if (taskId.isNotBlank()) {
            val startIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_START_TASK_DEEP_LINK, taskId)
            }
            val startPending = PendingIntent.getActivity(
                context,
                notificationId + 10000,
                startIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Start Task", startPending)

            val snooze5 = buildSnoozeIntent(context, ACTION_SNOOZE_5, notificationId, taskId, title, startTimeText, 20000)
            val snooze10 = buildSnoozeIntent(context, ACTION_SNOOZE_10, notificationId, taskId, title, startTimeText, 30000)
            val snooze15 = buildSnoozeIntent(context, ACTION_SNOOZE_15, notificationId, taskId, title, startTimeText, 40000)
            builder.addAction(0, "Snooze 5m", snooze5)
            builder.addAction(0, "Snooze 15m", snooze15)
            // Keep 10m action accessible via broadcast receiver helper
            snooze10
        } else {
            builder.addAction(0, "Open App", openPending)
        }

        return runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
            true
        }.getOrDefault(false)
    }

    private fun buildSnoozeIntent(
        context: Context,
        action: String,
        notificationId: Int,
        taskId: String,
        taskTitle: String,
        startTimeText: String,
        offset: Int
    ): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_TASK_ID, taskId)
            putExtra(EXTRA_TASK_TITLE, taskTitle)
            putExtra(EXTRA_START_TIME_TEXT, startTimeText)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
        return PendingIntent.getBroadcast(
            context,
            notificationId + offset,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

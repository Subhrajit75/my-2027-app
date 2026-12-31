package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ActiveTimerState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.my2027DataStore by preferencesDataStore(name = "my2027_local_cache")

class LocalTimerCache(private val context: Context) {

    private object Keys {
        val TIMER_TASK_ID = stringPreferencesKey("timer_task_id")
        val TIMER_TASK_TITLE = stringPreferencesKey("timer_task_title")
        val TIMER_RUNNING = booleanPreferencesKey("timer_running")
        val TIMER_PAUSED = booleanPreferencesKey("timer_paused")
        val TIMER_SESSION_START = longPreferencesKey("timer_session_start")
        val TIMER_SEGMENT_START = longPreferencesKey("timer_segment_start")
        val TIMER_ACCUMULATED = longPreferencesKey("timer_accumulated")
        val TIMER_PAUSE_COUNT = longPreferencesKey("timer_pause_count")

        val NOTIF_SOUND_ENABLED = booleanPreferencesKey("notif_sound_enabled")
        val NOTIF_ENABLED = booleanPreferencesKey("notif_enabled")
        val DAILY_REMINDER_ENABLED = booleanPreferencesKey("daily_reminder_enabled")
        val DAILY_REMINDER_HOUR = intPreferencesKey("daily_reminder_hour")
        val DAILY_REMINDER_MINUTE = intPreferencesKey("daily_reminder_minute")
        val LAST_NOTIFICATION_SENT_PREFIX = "last_notif_"
        val PENDING_START_TASK_ID = stringPreferencesKey("pending_start_task_id")
    }

    val activeTimerFlow: Flow<ActiveTimerState> = context.my2027DataStore.data.map { prefs ->
        ActiveTimerState(
            taskId = prefs[Keys.TIMER_TASK_ID] ?: "",
            taskTitle = prefs[Keys.TIMER_TASK_TITLE] ?: "",
            running = prefs[Keys.TIMER_RUNNING] ?: false,
            paused = prefs[Keys.TIMER_PAUSED] ?: false,
            sessionStartMillis = prefs[Keys.TIMER_SESSION_START] ?: 0L,
            segmentStartMillis = prefs[Keys.TIMER_SEGMENT_START] ?: 0L,
            accumulatedSeconds = prefs[Keys.TIMER_ACCUMULATED] ?: 0L,
            pauseCount = prefs[Keys.TIMER_PAUSE_COUNT] ?: 0L
        )
    }

    suspend fun saveActiveTimer(state: ActiveTimerState) {
        context.my2027DataStore.edit { prefs ->
            prefs[Keys.TIMER_TASK_ID] = state.taskId
            prefs[Keys.TIMER_TASK_TITLE] = state.taskTitle
            prefs[Keys.TIMER_RUNNING] = state.running
            prefs[Keys.TIMER_PAUSED] = state.paused
            prefs[Keys.TIMER_SESSION_START] = state.sessionStartMillis
            prefs[Keys.TIMER_SEGMENT_START] = state.segmentStartMillis
            prefs[Keys.TIMER_ACCUMULATED] = state.accumulatedSeconds
            prefs[Keys.TIMER_PAUSE_COUNT] = state.pauseCount
        }
    }

    suspend fun clearActiveTimer() {
        saveActiveTimer(ActiveTimerState())
    }

    suspend fun saveNotificationPrefs(
        enabled: Boolean,
        soundEnabled: Boolean,
        dailyEnabled: Boolean,
        dailyHour: Int,
        dailyMinute: Int
    ) {
        context.my2027DataStore.edit { prefs ->
            prefs[Keys.NOTIF_ENABLED] = enabled
            prefs[Keys.NOTIF_SOUND_ENABLED] = soundEnabled
            prefs[Keys.DAILY_REMINDER_ENABLED] = dailyEnabled
            prefs[Keys.DAILY_REMINDER_HOUR] = dailyHour
            prefs[Keys.DAILY_REMINDER_MINUTE] = dailyMinute
        }
    }

    suspend fun isSoundEnabled(): Boolean =
        context.my2027DataStore.data.map { it[Keys.NOTIF_SOUND_ENABLED] ?: true }.first()

    suspend fun areNotificationsEnabled(): Boolean =
        context.my2027DataStore.data.map { it[Keys.NOTIF_ENABLED] ?: true }.first()

    suspend fun markNotificationSent(key: String, timestampMillis: Long) {
        context.my2027DataStore.edit { prefs ->
            prefs[longPreferencesKey(Keys.LAST_NOTIFICATION_SENT_PREFIX + key)] = timestampMillis
        }
    }

    suspend fun wasRecentlySent(key: String, windowMillis: Long = 120_000L): Boolean {
        val last = context.my2027DataStore.data
            .map { it[longPreferencesKey(Keys.LAST_NOTIFICATION_SENT_PREFIX + key)] ?: 0L }
            .first()
        return last > 0L && (System.currentTimeMillis() - last) < windowMillis
    }

    suspend fun setPendingStartTaskId(taskId: String) {
        context.my2027DataStore.edit { prefs ->
            prefs[Keys.PENDING_START_TASK_ID] = taskId
        }
    }

    suspend fun consumePendingStartTaskId(): String {
        val current = context.my2027DataStore.data.map { it[Keys.PENDING_START_TASK_ID] ?: "" }.first()
        if (current.isNotBlank()) {
            context.my2027DataStore.edit { it[Keys.PENDING_START_TASK_ID] = "" }
        }
        return current
    }
}

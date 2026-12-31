package com.example.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.LocalTimerCache
import com.example.data.ProductivityRepository
import com.example.data.model.ActiveTimerState
import com.example.data.model.NotificationHistoryEntry
import com.example.data.model.NotificationType
import com.example.data.model.SortOption
import com.example.data.model.TaskFilterState
import com.example.data.model.TaskItem
import com.example.data.model.TaskPriority
import com.example.data.model.TaskStatus
import com.example.data.model.TimerSession
import com.example.data.model.UiState
import com.example.data.model.UserPreferences
import com.example.domain.DateTimeUtils
import com.example.domain.ExportImportUtils
import com.example.notifications.NotificationHelper
import com.example.notifications.ReminderScheduler
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ProductivityViewModel(
    private val repository: ProductivityRepository,
    private val localCache: LocalTimerCache,
    private val appContext: Context,
    val currentUserId: String
) : ViewModel() {

    private val _messageFlow = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messageFlow.asSharedFlow()

    private val _filterState = MutableStateFlow(TaskFilterState())
    val filterState: StateFlow<TaskFilterState> = _filterState.asStateFlow()

    private val _nowMillis = MutableStateFlow(System.currentTimeMillis())
    val nowMillis: StateFlow<Long> = _nowMillis.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    val tasksState: StateFlow<UiState<List<TaskItem>>> = repository.observeTasks(currentUserId)
        .map<List<TaskItem>, UiState<List<TaskItem>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = unwrapFirestoreErrorOrThrowCancellation(error)
            Log.w(TAG, "Error observing tasks", fsError)
            emit(UiState.Error(fsError.message ?: "Failed to load tasks."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val sessionsState: StateFlow<UiState<List<TimerSession>>> = repository.observeTimerSessions(currentUserId)
        .map<List<TimerSession>, UiState<List<TimerSession>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = unwrapFirestoreErrorOrThrowCancellation(error)
            Log.w(TAG, "Error observing sessions", fsError)
            emit(UiState.Error(fsError.message ?: "Failed to load timer sessions."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val notificationHistoryState: StateFlow<UiState<List<NotificationHistoryEntry>>> =
        repository.observeNotificationHistory(currentUserId)
            .map<List<NotificationHistoryEntry>, UiState<List<NotificationHistoryEntry>>> { UiState.Success(it) }
            .catch { error ->
                val fsError = unwrapFirestoreErrorOrThrowCancellation(error)
                Log.w(TAG, "Error observing notification history", fsError)
                emit(UiState.Error(fsError.message ?: "Failed to load notification history."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val preferencesState: StateFlow<UserPreferences> = repository.observePreferences(currentUserId)
        .catch { error ->
            val fsError = unwrapFirestoreErrorOrThrowCancellation(error)
            Log.w(TAG, "Error observing preferences", fsError)
            emit(UserPreferences(userId = currentUserId))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UserPreferences(userId = currentUserId)
        )

    private val _activeTimer = MutableStateFlow(ActiveTimerState())
    val activeTimer: StateFlow<ActiveTimerState> = _activeTimer.asStateFlow()

    val tasks: StateFlow<List<TaskItem>> = tasksState
        .map { if (it is UiState.Success) it.data else emptyList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val sessions: StateFlow<List<TimerSession>> = sessionsState
        .map { if (it is UiState.Success) it.data else emptyList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val userSubjects: StateFlow<List<String>> = tasks
        .map { list ->
            list.map { it.subject.trim() }
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase() }
                .sorted()
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    init {
        // Hydrate active timer immediately from local DataStore cache for zero-latency restart survival
        viewModelScope.launch {
            localCache.activeTimerFlow.collect { cached ->
                if (_activeTimer.value.taskId.isBlank() && cached.taskId.isNotBlank()) {
                    _activeTimer.value = cached
                }
            }
        }
        // Sync remote active timer document from Firestore
        viewModelScope.launch {
            repository.observeActiveTimer(currentUserId)
                .catch { error ->
                    val fsError = unwrapFirestoreErrorOrThrowCancellation(error)
                    Log.w(TAG, "Error observing active timer", fsError)
                }
                .collect { remote ->
                    _activeTimer.value = remote
                    localCache.saveActiveTimer(remote)
                }
        }
        // Keep notification alarms synchronized with tasks & preferences
        viewModelScope.launch {
            combine(tasks, preferencesState) { taskList, prefs -> taskList to prefs }
                .collect { (taskList, prefs) ->
                    localCache.saveNotificationPrefs(
                        enabled = prefs.notificationsEnabled,
                        soundEnabled = prefs.soundEnabled,
                        dailyEnabled = prefs.dailyReminderEnabled,
                        dailyHour = prefs.dailyReminderHour.toInt(),
                        dailyMinute = prefs.dailyReminderMinute.toInt()
                    )
                    ReminderScheduler.syncDailyReminder(appContext, prefs)
                    taskList.forEach { task ->
                        ReminderScheduler.scheduleTaskReminders(appContext, task, prefs)
                    }
                }
        }
        // True wall-clock ticker while a timer is actively running
        viewModelScope.launch {
            while (true) {
                val t = _activeTimer.value
                if (t.running && !t.paused) {
                    _nowMillis.value = System.currentTimeMillis()
                    delay(500L)
                } else {
                    delay(1000L)
                }
            }
        }
    }

    private fun unwrapFirestoreErrorOrThrowCancellation(error: Throwable): Throwable {
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsError == null && error is CancellationException) throw error
        return fsError ?: error
    }

    // --- Search & Filter ---
    fun updateSearchQuery(query: String) {
        _filterState.value = _filterState.value.copy(query = query)
    }

    fun updateFilter(transform: (TaskFilterState) -> TaskFilterState) {
        _filterState.value = transform(_filterState.value)
    }

    fun clearFilters() {
        _filterState.value = TaskFilterState(query = _filterState.value.query)
    }

    fun effectiveStatus(task: TaskItem, nowMillis: Long = System.currentTimeMillis()): TaskStatus {
        val base = task.statusEnum
        if (base == TaskStatus.COMPLETED) return TaskStatus.COMPLETED
        if (_activeTimer.value.taskId == task.id && _activeTimer.value.running) {
            return TaskStatus.IN_PROGRESS
        }
        val tz = preferencesState.value.timezoneId
        val startMs = DateTimeUtils.dateKeyAndMinutesToMillis(
            task.scheduledDate,
            task.startTimeMinutes.toInt(),
            tz
        )
        val endMs = startMs + task.plannedDurationMinutes * 60_000L
        return if (base != TaskStatus.IN_PROGRESS && nowMillis > endMs && task.scheduledDate <= DateTimeUtils.todayKey(tz)) {
            TaskStatus.OVERDUE
        } else {
            base
        }
    }

    fun filterAndSort(source: List<TaskItem>, filter: TaskFilterState): List<TaskItem> {
        val q = filter.query.trim().lowercase()
        val filtered = source.filter { task ->
            val matchesQuery = q.isEmpty() ||
                task.title.lowercase().contains(q) ||
                task.subject.lowercase().contains(q) ||
                task.topic.lowercase().contains(q) ||
                task.notes.lowercase().contains(q)
            val matchesDate = filter.dateKey == null || task.scheduledDate == filter.dateKey
            val matchesSubject = filter.subject == null || task.subject.equals(filter.subject, ignoreCase = true)
            val matchesPriority = filter.priority == null || task.priorityEnum == filter.priority
            val matchesStatus = filter.status == null || effectiveStatus(task) == filter.status
            matchesQuery && matchesDate && matchesSubject && matchesPriority && matchesStatus
        }
        return when (filter.sortOption) {
            SortOption.SCHEDULED_TIME -> filtered.sortedWith(
                compareBy({ it.scheduledDate }, { it.startTimeMinutes }, { -it.priorityEnum.rank })
            )
            SortOption.CREATED_DATE -> filtered.sortedByDescending { it.createdAtMillis }
            SortOption.PRIORITY -> filtered.sortedWith(
                compareByDescending<TaskItem> { it.priorityEnum.rank }.thenBy { it.startTimeMinutes }
            )
            SortOption.TITLE -> filtered.sortedBy { it.title.lowercase() }
        }
    }

    // --- Task CRUD ---
    fun saveTask(task: TaskItem, isNew: Boolean) {
        viewModelScope.launch {
            _isSyncing.value = true
            val result = if (isNew) {
                repository.createTask(currentUserId, task).map { newId ->
                    ReminderScheduler.scheduleTaskReminders(
                        appContext,
                        task.copy(id = newId),
                        preferencesState.value
                    )
                }
            } else {
                repository.updateTask(currentUserId, task).onSuccess {
                    ReminderScheduler.scheduleTaskReminders(appContext, task, preferencesState.value)
                }
            }
            _isSyncing.value = false
            result.onSuccess {
                _messageFlow.tryEmit(if (isNew) "Task added" else "Task updated")
            }.onFailure { err ->
                _messageFlow.tryEmit(err.localizedMessage ?: "Could not save task")
            }
        }
    }

    fun duplicateTask(task: TaskItem) {
        val copy = task.copy(
            id = "",
            title = "${task.title} (Copy)".take(160),
            actualSeconds = 0L,
            status = TaskStatus.UPCOMING.name,
            completedAtMillis = 0L,
            createdAtMillis = System.currentTimeMillis()
        )
        saveTask(copy, isNew = true)
    }

    fun rescheduleTask(task: TaskItem, newDateKey: String, newStartMinutes: Int? = null) {
        val start = (newStartMinutes ?: task.startTimeMinutes.toInt()).coerceIn(0, 1439)
        val end = (start + task.plannedDurationMinutes.toInt()) % 1440
        val updated = task.copy(
            scheduledDate = newDateKey,
            startTimeMinutes = start.toLong(),
            endTimeMinutes = end.toLong(),
            status = if (task.statusEnum == TaskStatus.OVERDUE) TaskStatus.UPCOMING.name else task.status
        )
        saveTask(updated, isNew = false)
    }

    fun toggleCompleteTask(task: TaskItem) {
        viewModelScope.launch {
            val currentlyCompleted = task.statusEnum == TaskStatus.COMPLETED
            if (!currentlyCompleted && _activeTimer.value.taskId == task.id) {
                stopActiveTimer(markCompleted = true)
                return@launch
            }
            val nextStatus = if (currentlyCompleted) TaskStatus.UPCOMING else TaskStatus.COMPLETED
            repository.patchTaskStatus(currentUserId, task.id, nextStatus)
                .onSuccess {
                    if (nextStatus == TaskStatus.COMPLETED) {
                        ReminderScheduler.cancelTaskReminders(appContext, task.id)
                        val prefs = preferencesState.value
                        if (prefs.notificationsEnabled && prefs.completionNotificationsEnabled) {
                            NotificationHelper.showTaskNotification(
                                context = appContext,
                                notificationId = task.id.hashCode(),
                                taskId = task.id,
                                title = "Task Completed",
                                body = "${task.title} marked complete.",
                                startTimeText = "",
                                soundEnabled = prefs.soundEnabled
                            )
                            repository.logNotificationHistory(
                                userId = currentUserId,
                                taskId = task.id,
                                title = "Task Completed",
                                body = "${task.title} marked complete.",
                                type = NotificationType.COMPLETION,
                                actionTaken = "Completed"
                            )
                        }
                        _messageFlow.tryEmit("Completed \"${task.title}\"")
                    } else {
                        ReminderScheduler.scheduleTaskReminders(
                            appContext,
                            task.copy(status = TaskStatus.UPCOMING.name),
                            preferencesState.value
                        )
                        _messageFlow.tryEmit("Reopened \"${task.title}\"")
                    }
                }
                .onFailure { _messageFlow.tryEmit("Failed to update status") }
        }
    }

    fun deleteTask(task: TaskItem) {
        viewModelScope.launch {
            if (_activeTimer.value.taskId == task.id) {
                resetActiveTimer()
            }
            ReminderScheduler.cancelTaskReminders(appContext, task.id)
            repository.deleteTask(currentUserId, task.id)
                .onSuccess { _messageFlow.tryEmit("Task deleted") }
                .onFailure { err -> _messageFlow.tryEmit(err.localizedMessage ?: "Delete failed") }
        }
    }

    // --- Smart Timestamp-Based Timer Engine ---
    fun startTimerForTask(taskId: String) {
        val target = tasks.value.firstOrNull { it.id == taskId } ?: return
        startTimerForTask(target)
    }

    fun startTimerForTask(task: TaskItem) {
        viewModelScope.launch {
            val current = _activeTimer.value
            val now = System.currentTimeMillis()
            // Enforce single active timer: cleanly stop & commit previous timer first
            if (current.taskId.isNotBlank() && current.taskId != task.id) {
                commitStopTimer(current, now, markCompleted = false)
            }
            if (current.taskId == task.id && current.running && !current.paused) {
                return@launch
            }
            val next = if (current.taskId == task.id && current.paused) {
                current.copy(
                    running = true,
                    paused = false,
                    segmentStartMillis = now
                )
            } else {
                ActiveTimerState(
                    userId = currentUserId,
                    taskId = task.id,
                    taskTitle = task.title,
                    running = true,
                    paused = false,
                    sessionStartMillis = now,
                    segmentStartMillis = now,
                    accumulatedSeconds = 0L,
                    pauseCount = 0L
                )
            }
            _activeTimer.value = next
            _nowMillis.value = now
            localCache.saveActiveTimer(next)
            repository.saveActiveTimer(currentUserId, next)
            repository.patchTaskStatus(currentUserId, task.id, TaskStatus.IN_PROGRESS, completedAtMillis = 0L)
        }
    }

    fun pauseActiveTimer() {
        val current = _activeTimer.value
        if (current.taskId.isBlank() || !current.running || current.paused) return
        val now = System.currentTimeMillis()
        val segmentSec = if (current.segmentStartMillis > 0L) {
            (now - current.segmentStartMillis).coerceAtLeast(0L) / 1000L
        } else 0L
        val next = current.copy(
            running = true,
            paused = true,
            segmentStartMillis = 0L,
            accumulatedSeconds = current.accumulatedSeconds + segmentSec,
            pauseCount = current.pauseCount + 1L
        )
        _activeTimer.value = next
        _nowMillis.value = now
        viewModelScope.launch {
            localCache.saveActiveTimer(next)
            repository.saveActiveTimer(currentUserId, next)
        }
    }

    fun resumeActiveTimer() {
        val current = _activeTimer.value
        if (current.taskId.isBlank() || !current.paused) return
        val now = System.currentTimeMillis()
        val next = current.copy(
            running = true,
            paused = false,
            segmentStartMillis = now
        )
        _activeTimer.value = next
        _nowMillis.value = now
        viewModelScope.launch {
            localCache.saveActiveTimer(next)
            repository.saveActiveTimer(currentUserId, next)
        }
    }

    fun stopActiveTimer(markCompleted: Boolean = false) {
        val current = _activeTimer.value
        if (current.taskId.isBlank()) return
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            commitStopTimer(current, now, markCompleted)
        }
    }

    private suspend fun commitStopTimer(
        current: ActiveTimerState,
        nowMillis: Long,
        markCompleted: Boolean
    ) {
        val totalSec = current.elapsedSecondsAt(nowMillis).coerceIn(0L, 86400L)
        val task = tasks.value.firstOrNull { it.id == current.taskId }
        val tz = preferencesState.value.timezoneId
        val cleared = ActiveTimerState(userId = currentUserId)
        _activeTimer.value = cleared
        localCache.clearActiveTimer()
        repository.saveActiveTimer(currentUserId, cleared)

        if (totalSec > 0L) {
            val session = TimerSession(
                userId = currentUserId,
                taskId = current.taskId,
                taskTitle = task?.title ?: current.taskTitle.ifBlank { "Task" },
                subject = task?.subject.orEmpty(),
                dateKey = DateTimeUtils.dateKeyFromMillis(
                    if (current.sessionStartMillis > 0L) current.sessionStartMillis else nowMillis,
                    tz
                ),
                startedAtMillis = if (current.sessionStartMillis > 0L) current.sessionStartMillis else nowMillis - totalSec * 1000L,
                endedAtMillis = nowMillis,
                durationSeconds = totalSec,
                pauseSegmentsCount = current.pauseCount
            )
            repository.recordTimerSession(currentUserId, session)
            val newStatus = if (markCompleted) TaskStatus.COMPLETED else TaskStatus.PENDING
            repository.incrementTaskActualSeconds(
                userId = currentUserId,
                taskId = current.taskId,
                deltaSeconds = totalSec,
                newStatus = newStatus
            )
            if (markCompleted) {
                repository.patchTaskStatus(currentUserId, current.taskId, TaskStatus.COMPLETED)
                ReminderScheduler.cancelTaskReminders(appContext, current.taskId)
            }
            _messageFlow.tryEmit("Saved ${DateTimeUtils.formatDurationSeconds(totalSec)} session")
        } else if (markCompleted) {
            repository.patchTaskStatus(currentUserId, current.taskId, TaskStatus.COMPLETED)
            ReminderScheduler.cancelTaskReminders(appContext, current.taskId)
        }
    }

    fun resetActiveTimer() {
        val current = _activeTimer.value
        if (current.taskId.isBlank()) return
        val cleared = ActiveTimerState(userId = currentUserId)
        _activeTimer.value = cleared
        viewModelScope.launch {
            localCache.clearActiveTimer()
            repository.saveActiveTimer(currentUserId, cleared)
            repository.patchTaskStatus(currentUserId, current.taskId, TaskStatus.UPCOMING, completedAtMillis = 0L)
            _messageFlow.tryEmit("Timer reset")
        }
    }

    // --- Preferences & Notifications ---
    fun updatePreferences(transform: (UserPreferences) -> UserPreferences) {
        val next = transform(preferencesState.value).copy(userId = currentUserId)
        viewModelScope.launch {
            repository.savePreferences(currentUserId, next)
                .onFailure { _messageFlow.tryEmit("Could not save preference") }
        }
    }

    fun sendTestNotification() {
        val prefs = preferencesState.value
        val title = "MY 2027 Test Reminder"
        val body = "Your upcoming task reminder preview is working on this device."
        val sent = NotificationHelper.showTaskNotification(
            context = appContext,
            notificationId = 99999,
            taskId = tasks.value.firstOrNull()?.id.orEmpty(),
            title = title,
            body = body,
            startTimeText = DateTimeUtils.formatTimeOfDay(600, prefs.use24HourFormat),
            soundEnabled = prefs.soundEnabled
        )
        viewModelScope.launch {
            repository.logNotificationHistory(
                userId = currentUserId,
                taskId = "",
                title = title,
                body = if (sent) body else "Permission denied or blocked by OS.",
                type = NotificationType.TEST,
                actionTaken = if (sent) "Delivered" else "Blocked"
            )
        }
        _messageFlow.tryEmit(
            if (sent) "Test notification sent"
            else "Enable notification permission in Android settings"
        )
    }

    fun clearNotificationHistory() {
        viewModelScope.launch {
            repository.clearNotificationHistory(currentUserId)
                .onSuccess { _messageFlow.tryEmit("Notification history cleared") }
        }
    }

    // --- Backup & Data Management ---
    fun exportJsonBackup(): String =
        ExportImportUtils.buildJsonBackup(tasks.value, sessions.value, preferencesState.value)

    fun exportCsvReport(): String =
        ExportImportUtils.buildCsvReport(tasks.value, sessions.value, preferencesState.value.use24HourFormat)

    fun importJsonBackup(jsonText: String) {
        viewModelScope.launch {
            _isSyncing.value = true
            ExportImportUtils.parseJsonBackup(jsonText)
                .onSuccess { bundle ->
                    repository.importBackup(currentUserId, bundle)
                        .onSuccess { count ->
                            _messageFlow.tryEmit("Imported $count tasks")
                        }
                        .onFailure { err ->
                            _messageFlow.tryEmit(err.localizedMessage ?: "Import failed")
                        }
                }
                .onFailure {
                    _messageFlow.tryEmit("Invalid backup JSON file")
                }
            _isSyncing.value = false
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            _isSyncing.value = true
            tasks.value.forEach { ReminderScheduler.cancelTaskReminders(appContext, it.id) }
            localCache.clearActiveTimer()
            _activeTimer.value = ActiveTimerState()
            repository.clearAllUserData(currentUserId)
                .onSuccess { _messageFlow.tryEmit("All data cleared") }
                .onFailure { err -> _messageFlow.tryEmit(err.localizedMessage ?: "Clear failed") }
            _isSyncing.value = false
        }
    }

    private companion object {
        const val TAG = "ProductivityVM"
        const val STOP_TIMEOUT_MS = 5000L
    }
}

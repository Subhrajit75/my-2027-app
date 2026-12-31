package com.example.data

import com.example.data.model.ActiveTimerState
import com.example.data.model.NotificationHistoryEntry
import com.example.data.model.NotificationType
import com.example.data.model.TaskItem
import com.example.data.model.TaskPriority
import com.example.data.model.TaskStatus
import com.example.data.model.TimerSession
import com.example.data.model.UserPreferences
import com.example.domain.BackupBundle
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.TimeZone

class ProductivityRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(expectedUserId: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing cloud data.")
        if (expectedUserId != null && uid != expectedUserId) {
            throw IllegalStateException("Signed-in account changed; refusing cross-user operation.")
        }
        return uid
    }

    private fun userRoot(uid: String) = db.collection("users").document(uid)

    // --- Real-time Observers ---
    fun observeTasks(userId: String): Flow<List<TaskItem>> = flow {
        val path = "users/$userId/tasks"
        emitAll(
            userRoot(userId).collection("tasks")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        TaskItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(userId, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeTimerSessions(userId: String): Flow<List<TimerSession>> = flow {
        val path = "users/$userId/timerSessions"
        emitAll(
            userRoot(userId).collection("timerSessions")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        TimerSession::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.startedAtMillis }
                }
                .catch { error ->
                    logStreamErrorIfActive(userId, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeActiveTimer(userId: String): Flow<ActiveTimerState> = flow {
        val path = "users/$userId/activeTimer/current"
        emitAll(
            userRoot(userId).collection("activeTimer").document("current")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            ActiveTimerState::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: ActiveTimerState()
                    } else {
                        ActiveTimerState()
                    }
                }
                .catch { error ->
                    logStreamErrorIfActive(userId, error, OperationType.GET, path)
                    throw error
                }
        )
    }

    fun observeNotificationHistory(userId: String): Flow<List<NotificationHistoryEntry>> = flow {
        val path = "users/$userId/notificationHistory"
        emitAll(
            userRoot(userId).collection("notificationHistory")
                .orderBy("sentAtMillis", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        NotificationHistoryEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(userId, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observePreferences(userId: String): Flow<UserPreferences> = flow {
        val path = "users/$userId/profile/prefs"
        emitAll(
            userRoot(userId).collection("profile").document("prefs")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserPreferences::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: UserPreferences(userId = userId)
                    } else {
                        UserPreferences(userId = userId)
                    }
                }
                .catch { error ->
                    logStreamErrorIfActive(userId, error, OperationType.GET, path)
                    throw error
                }
        )
    }

    private fun logStreamErrorIfActive(
        uid: String,
        error: Throwable,
        operationType: OperationType,
        path: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val ex = firestoreError ?: (error as? Exception)
        if (ex != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(ex, operationType, path)
        }
    }

    // --- Task CRUD ---
    suspend fun createTask(userId: String, task: TaskItem): Result<String> {
        var path = "users/$userId/tasks"
        return try {
            val uid = requireUserId(userId)
            val title = task.title.trim()
            require(title.isNotEmpty() && title.length <= 160) { "Title must be between 1 and 160 characters." }
            require(task.scheduledDate.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) { "Date must be YYYY-MM-DD." }

            val colRef = userRoot(uid).collection("tasks")
            val docRef = if (task.id.matches(Regex("^[a-zA-Z0-9_\\-]{1,128}$"))) {
                colRef.document(task.id)
            } else {
                colRef.document()
            }
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to title,
                "subject" to task.subject.trim().take(80),
                "topic" to task.topic.trim().take(120),
                "notes" to task.notes.trim().take(2000),
                "scheduledDate" to task.scheduledDate,
                "startTimeMinutes" to task.startTimeMinutes.coerceIn(0L, 1439L),
                "endTimeMinutes" to task.endTimeMinutes.coerceIn(0L, 1439L),
                "plannedDurationMinutes" to task.plannedDurationMinutes.coerceIn(1L, 1440L),
                "actualSeconds" to task.actualSeconds.coerceIn(0L, 8640000L),
                "priority" to TaskPriority.fromRaw(task.priority).name,
                "status" to TaskStatus.fromRaw(task.status).name,
                "reminderMinutesBefore" to task.reminderMinutesBefore.coerceIn(-1L, 1440L),
                "completedAtMillis" to task.completedAtMillis.coerceAtLeast(0L),
                "createdAtMillis" to (if (task.createdAtMillis > 0L) task.createdAtMillis else System.currentTimeMillis()),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTask(userId: String, task: TaskItem): Result<Unit> {
        var path = "users/$userId/tasks/${task.id}"
        return try {
            val uid = requireUserId(userId)
            require(task.id.isNotBlank()) { "Task ID is required." }
            val title = task.title.trim()
            require(title.isNotEmpty() && title.length <= 160) { "Title must be between 1 and 160 characters." }

            val docRef = userRoot(uid).collection("tasks").document(task.id)
            path = docRef.path
            val updates = mapOf(
                "title" to title,
                "subject" to task.subject.trim().take(80),
                "topic" to task.topic.trim().take(120),
                "notes" to task.notes.trim().take(2000),
                "scheduledDate" to task.scheduledDate,
                "startTimeMinutes" to task.startTimeMinutes.coerceIn(0L, 1439L),
                "endTimeMinutes" to task.endTimeMinutes.coerceIn(0L, 1439L),
                "plannedDurationMinutes" to task.plannedDurationMinutes.coerceIn(1L, 1440L),
                "actualSeconds" to task.actualSeconds.coerceIn(0L, 8640000L),
                "priority" to TaskPriority.fromRaw(task.priority).name,
                "status" to TaskStatus.fromRaw(task.status).name,
                "reminderMinutesBefore" to task.reminderMinutesBefore.coerceIn(-1L, 1440L),
                "completedAtMillis" to task.completedAtMillis.coerceAtLeast(0L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun patchTaskStatus(
        userId: String,
        taskId: String,
        status: TaskStatus,
        completedAtMillis: Long = if (status == TaskStatus.COMPLETED) System.currentTimeMillis() else 0L
    ): Result<Unit> {
        val path = "users/$userId/tasks/$taskId"
        return try {
            val uid = requireUserId(userId)
            userRoot(uid).collection("tasks").document(taskId).update(
                mapOf(
                    "status" to status.name,
                    "completedAtMillis" to completedAtMillis.coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun incrementTaskActualSeconds(
        userId: String,
        taskId: String,
        deltaSeconds: Long,
        newStatus: TaskStatus? = null
    ): Result<Unit> {
        val path = "users/$userId/tasks/$taskId"
        return try {
            val uid = requireUserId(userId)
            val updates = mutableMapOf<String, Any>(
                "actualSeconds" to FieldValue.increment(deltaSeconds.coerceAtLeast(0L)),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (newStatus != null) {
                updates["status"] = newStatus.name
            }
            userRoot(uid).collection("tasks").document(taskId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTask(userId: String, taskId: String): Result<Unit> {
        val path = "users/$userId/tasks/$taskId"
        return try {
            val uid = requireUserId(userId)
            userRoot(uid).collection("tasks").document(taskId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Timer Sessions & Active Timer ---
    suspend fun recordTimerSession(userId: String, session: TimerSession): Result<Unit> {
        var path = "users/$userId/timerSessions"
        return try {
            val uid = requireUserId(userId)
            val colRef = userRoot(uid).collection("timerSessions")
            val docRef = if (session.id.matches(Regex("^[a-zA-Z0-9_\\-]{1,128}$"))) {
                colRef.document(session.id)
            } else {
                colRef.document()
            }
            path = docRef.path
            val start = session.startedAtMillis.coerceAtLeast(1L)
            val end = maxOf(start, session.endedAtMillis)
            val payload = mapOf(
                "userId" to uid,
                "taskId" to session.taskId.take(128),
                "taskTitle" to session.taskTitle.trim().ifBlank { "Task" }.take(160),
                "subject" to session.subject.trim().take(80),
                "dateKey" to session.dateKey,
                "startedAtMillis" to start,
                "endedAtMillis" to end,
                "durationSeconds" to session.durationSeconds.coerceIn(0L, 86400L),
                "pauseSegmentsCount" to session.pauseSegmentsCount.coerceIn(0L, 500L),
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveActiveTimer(userId: String, state: ActiveTimerState): Result<Unit> {
        val path = "users/$userId/activeTimer/current"
        return try {
            val uid = requireUserId(userId)
            val docRef = userRoot(uid).collection("activeTimer").document("current")
            val payload = mapOf(
                "userId" to uid,
                "taskId" to state.taskId.take(128),
                "taskTitle" to state.taskTitle.take(160),
                "running" to state.running,
                "paused" to state.paused,
                "sessionStartMillis" to state.sessionStartMillis.coerceAtLeast(0L),
                "segmentStartMillis" to state.segmentStartMillis.coerceAtLeast(0L),
                "accumulatedSeconds" to state.accumulatedSeconds.coerceIn(0L, 864000L),
                "pauseCount" to state.pauseCount.coerceIn(0L, 500L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- Notification History ---
    suspend fun logNotificationHistory(
        userId: String,
        taskId: String,
        title: String,
        body: String,
        type: NotificationType,
        actionTaken: String = ""
    ): Result<Unit> {
        var path = "users/$userId/notificationHistory"
        return try {
            val uid = requireUserId(userId)
            val docRef = userRoot(uid).collection("notificationHistory").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "taskId" to taskId.take(128),
                    "title" to title.trim().ifBlank { "Notification" }.take(160),
                    "body" to body.trim().ifBlank { "Reminder sent" }.take(500),
                    "type" to type.name,
                    "sentAtMillis" to System.currentTimeMillis(),
                    "actionTaken" to actionTaken.take(60),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun clearNotificationHistory(userId: String): Result<Unit> {
        val path = "users/$userId/notificationHistory"
        return try {
            val uid = requireUserId(userId)
            val snap = userRoot(uid).collection("notificationHistory").get().await()
            val batch = db.batch()
            snap.documents.forEach { batch.delete(it.reference) }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Preferences ---
    suspend fun savePreferences(userId: String, prefs: UserPreferences): Result<Unit> {
        val path = "users/$userId/profile/prefs"
        return try {
            val uid = requireUserId(userId)
            val docRef = userRoot(uid).collection("profile").document("prefs")
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "themeMode" to prefs.themeMode,
                        "accentColor" to prefs.accentColor,
                        "notificationsEnabled" to prefs.notificationsEnabled,
                        "defaultReminderMinutes" to prefs.defaultReminderMinutes.coerceIn(-1L, 1440L),
                        "soundEnabled" to prefs.soundEnabled,
                        "dailyReminderEnabled" to prefs.dailyReminderEnabled,
                        "dailyReminderHour" to prefs.dailyReminderHour.coerceIn(0L, 23L),
                        "dailyReminderMinute" to prefs.dailyReminderMinute.coerceIn(0L, 59L),
                        "overdueRemindersEnabled" to prefs.overdueRemindersEnabled,
                        "completionNotificationsEnabled" to prefs.completionNotificationsEnabled,
                        "use24HourFormat" to prefs.use24HourFormat,
                        "dateFormat" to prefs.dateFormat,
                        "weekStartDay" to prefs.weekStartDay,
                        "timezoneId" to prefs.timezoneId.ifBlank { TimeZone.getDefault().id }.take(80),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "themeMode" to prefs.themeMode,
                        "accentColor" to prefs.accentColor,
                        "notificationsEnabled" to prefs.notificationsEnabled,
                        "defaultReminderMinutes" to prefs.defaultReminderMinutes.coerceIn(-1L, 1440L),
                        "soundEnabled" to prefs.soundEnabled,
                        "dailyReminderEnabled" to prefs.dailyReminderEnabled,
                        "dailyReminderHour" to prefs.dailyReminderHour.coerceIn(0L, 23L),
                        "dailyReminderMinute" to prefs.dailyReminderMinute.coerceIn(0L, 59L),
                        "overdueRemindersEnabled" to prefs.overdueRemindersEnabled,
                        "completionNotificationsEnabled" to prefs.completionNotificationsEnabled,
                        "use24HourFormat" to prefs.use24HourFormat,
                        "dateFormat" to prefs.dateFormat,
                        "weekStartDay" to prefs.weekStartDay,
                        "timezoneId" to prefs.timezoneId.ifBlank { TimeZone.getDefault().id }.take(80),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun importBackup(userId: String, bundle: BackupBundle): Result<Int> {
        return try {
            val uid = requireUserId(userId)
            var count = 0
            bundle.tasks.forEach { task ->
                createTask(uid, task).getOrThrow()
                count++
            }
            bundle.sessions.forEach { session ->
                recordTimerSession(uid, session).getOrThrow()
            }
            bundle.preferences?.let { prefs ->
                savePreferences(uid, prefs.copy(userId = uid))
            }
            Result.success(count)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$userId/import")
            Result.failure(e)
        }
    }

    suspend fun clearAllUserData(userId: String): Result<Unit> {
        val collections = listOf("tasks", "timerSessions", "notificationHistory", "activeTimer")
        return try {
            val uid = requireUserId(userId)
            collections.forEach { colName ->
                val snap = userRoot(uid).collection(colName).get().await()
                snap.documents.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$userId")
            Result.failure(e)
        }
    }
}

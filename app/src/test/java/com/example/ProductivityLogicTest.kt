package com.example

import com.example.data.model.TaskItem
import com.example.data.model.TaskPriority
import com.example.data.model.TaskStatus
import com.example.data.model.TimerSession
import com.example.data.model.UserPreferences
import com.example.domain.DateTimeUtils
import com.example.domain.ExportImportUtils
import com.example.domain.ReportsCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ProductivityLogicTest {

    @Test
    fun computePlannedMinutes_handlesMidnightCrossing() {
        assertEquals(90, DateTimeUtils.computePlannedMinutes(600, 690))
        assertEquals(120, DateTimeUtils.computePlannedMinutes(23 * 60, 1 * 60))
    }

    @Test
    fun reportsCalculator_usesRealSessionsAndAccurateCompletionRate() {
        val tasks = listOf(
            TaskItem(
                id = "t1",
                title = "Math",
                subject = "Mathematics",
                scheduledDate = "2026-12-31",
                plannedDurationMinutes = 60L,
                status = TaskStatus.COMPLETED.name,
                priority = TaskPriority.HIGH.name
            ),
            TaskItem(
                id = "t2",
                title = "Physics",
                subject = "Physics",
                scheduledDate = "2026-12-31",
                plannedDurationMinutes = 90L,
                status = TaskStatus.UPCOMING.name,
                priority = TaskPriority.MEDIUM.name
            )
        )
        val dayStart = DateTimeUtils.dateKeyToStartMillis("2026-12-31", "UTC")
        val sessions = listOf(
            TimerSession(
                id = "s1",
                taskId = "t1",
                taskTitle = "Math",
                subject = "Mathematics",
                dateKey = "2026-12-31",
                startedAtMillis = dayStart + 9 * 3600_000L,
                endedAtMillis = dayStart + 10 * 3600_000L,
                durationSeconds = 1800L // 30m actual (e.g. 30m paused)
            )
        )

        val today = ReportsCalculator.computeToday("2026-12-31", tasks, sessions, "UTC")
        assertEquals(2, today.totalTasks)
        assertEquals(1, today.completedTasks)
        assertEquals(50f, today.completionRate, 0.01f)
        assertEquals(150L, today.plannedMinutes)
        assertEquals(1800L, today.actualSeconds) // Never counts planned duration as actual!
        assertEquals("Mathematics", today.subjectDistribution.first().label)
    }

    @Test
    fun backupRoundTrip_preservesTasksAndSessions() {
        val tasks = listOf(
            TaskItem(
                id = "task_1",
                title = "GATE Mathematics",
                subject = "Mathematics",
                topic = "Linear Algebra",
                scheduledDate = "2026-12-31",
                startTimeMinutes = 600L,
                endTimeMinutes = 690L,
                plannedDurationMinutes = 90L,
                actualSeconds = 1200L,
                priority = TaskPriority.HIGH.name,
                status = TaskStatus.PENDING.name
            )
        )
        val sessions = listOf(
            TimerSession(
                id = "sess_1",
                taskId = "task_1",
                taskTitle = "GATE Mathematics",
                subject = "Mathematics",
                dateKey = "2026-12-31",
                startedAtMillis = 1767171600000L,
                endedAtMillis = 1767172800000L,
                durationSeconds = 1200L
            )
        )
        val json = ExportImportUtils.buildJsonBackup(tasks, sessions, UserPreferences(userId = "u1"))
        val parsed = ExportImportUtils.parseJsonBackup(json).getOrThrow()
        assertEquals(1, parsed.tasks.size)
        assertEquals("GATE Mathematics", parsed.tasks.first().title)
        assertEquals(1, parsed.sessions.size)
        assertEquals(1200L, parsed.sessions.first().durationSeconds)

        val csv = ExportImportUtils.buildCsvReport(tasks, sessions, use24Hour = false)
        assertTrue(csv.contains("GATE Mathematics"))
        assertTrue(csv.contains("10:00 AM"))
    }
}

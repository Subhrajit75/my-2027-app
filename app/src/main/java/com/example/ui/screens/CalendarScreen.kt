package com.example.ui.screens

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.TaskItem
import com.example.data.model.WeekStartDay
import com.example.domain.DateTimeUtils
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.TaskCard
import com.example.ui.components.statusColors
import com.example.viewmodel.ProductivityViewModel
import java.util.Calendar
import java.util.Locale

private enum class CalendarMode(val label: String) {
    MONTHLY("Month"),
    WEEKLY("Week"),
    DAILY("Day")
}

@Composable
fun CalendarScreen(
    viewModel: ProductivityViewModel,
    onAddTask: (String) -> Unit,
    onEditTask: (TaskItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val prefs by viewModel.preferencesState.collectAsStateWithLifecycle()
    val activeTimer by viewModel.activeTimer.collectAsStateWithLifecycle()
    val nowMillis by viewModel.nowMillis.collectAsStateWithLifecycle()

    val todayKey = remember(prefs.timezoneId) { DateTimeUtils.todayKey(prefs.timezoneId) }
    val initCal = remember(todayKey) { DateTimeUtils.parseDateKeyToCalendar(todayKey, prefs.timezoneId) }

    var mode by remember { mutableStateOf(CalendarMode.MONTHLY) }
    var selectedDateKey by remember { mutableStateOf(todayKey) }
    var viewYear by remember { mutableIntStateOf(initCal.get(Calendar.YEAR)) }
    var viewMonth by remember { mutableIntStateOf(initCal.get(Calendar.MONTH)) }
    var pendingDelete by remember { mutableStateOf<TaskItem?>(null) }

    val tasksByDate = remember(tasks) { tasks.groupBy { it.scheduledDate } }
    val selectedDayTasks = remember(tasksByDate, selectedDateKey) {
        (tasksByDate[selectedDateKey] ?: emptyList()).sortedBy { it.startTimeMinutes }
    }

    val weekdayHeaders = remember(prefs.weekStartEnum) {
        if (prefs.weekStartEnum == WeekStartDay.MONDAY) {
            listOf("M", "T", "W", "T", "F", "S", "S")
        } else {
            listOf("S", "M", "T", "W", "T", "F", "S")
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item(key = "cal_header") {
            Column(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
            ) {
                Text(
                    text = "Calendar",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(10.dp))

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    CalendarMode.entries.forEachIndexed { idx, entry ->
                        SegmentedButton(
                            selected = mode == entry,
                            onClick = { mode = entry },
                            shape = SegmentedButtonDefaults.itemShape(idx, CalendarMode.entries.size),
                            modifier = Modifier.testTag("calendar_mode_${entry.name.lowercase()}")
                        ) {
                            Text(entry.label)
                        }
                    }
                }
            }
        }

        item(key = "cal_body") {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                tonalElevation = 1.dp,
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    // Navigation bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = {
                                when (mode) {
                                    CalendarMode.MONTHLY -> {
                                        val (ny, nm) = DateTimeUtils.addMonths(viewYear, viewMonth, -1)
                                        viewYear = ny; viewMonth = nm
                                    }
                                    CalendarMode.WEEKLY -> {
                                        selectedDateKey = DateTimeUtils.addDays(selectedDateKey, -7, prefs.timezoneId)
                                    }
                                    CalendarMode.DAILY -> {
                                        selectedDateKey = DateTimeUtils.addDays(selectedDateKey, -1, prefs.timezoneId)
                                    }
                                }
                            },
                            modifier = Modifier.testTag("calendar_prev_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous")
                        }

                        TextButton(
                            onClick = {
                                selectedDateKey = todayKey
                                val c = DateTimeUtils.parseDateKeyToCalendar(todayKey, prefs.timezoneId)
                                viewYear = c.get(Calendar.YEAR)
                                viewMonth = c.get(Calendar.MONTH)
                            }
                        ) {
                            val title = when (mode) {
                                CalendarMode.MONTHLY -> DateTimeUtils.monthLabel(viewYear, viewMonth)
                                CalendarMode.WEEKLY -> {
                                    val week = DateTimeUtils.weekDateKeys(selectedDateKey, prefs.weekStartEnum, prefs.timezoneId)
                                    "${DateTimeUtils.formatPrettyDateHeader(week.first(), prefs.timezoneId).substringAfter(", ")} – " +
                                        DateTimeUtils.formatPrettyDateHeader(week.last(), prefs.timezoneId).substringAfter(", ")
                                }
                                CalendarMode.DAILY -> DateTimeUtils.formatPrettyDateHeader(selectedDateKey, prefs.timezoneId)
                            }
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        IconButton(
                            onClick = {
                                when (mode) {
                                    CalendarMode.MONTHLY -> {
                                        val (ny, nm) = DateTimeUtils.addMonths(viewYear, viewMonth, 1)
                                        viewYear = ny; viewMonth = nm
                                    }
                                    CalendarMode.WEEKLY -> {
                                        selectedDateKey = DateTimeUtils.addDays(selectedDateKey, 7, prefs.timezoneId)
                                    }
                                    CalendarMode.DAILY -> {
                                        selectedDateKey = DateTimeUtils.addDays(selectedDateKey, 1, prefs.timezoneId)
                                    }
                                }
                            },
                            modifier = Modifier.testTag("calendar_next_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next")
                        }
                    }

                    if (mode == CalendarMode.MONTHLY) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth()) {
                            weekdayHeaders.forEach { h ->
                                Text(
                                    text = h,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))

                        val offset = DateTimeUtils.firstDayOffsetInMonth(viewYear, viewMonth, prefs.weekStartEnum)
                        val monthDates = DateTimeUtils.monthDateKeys(viewYear, viewMonth)
                        val cells: List<String?> = List(offset) { null } + monthDates
                        cells.chunked(7).forEach { weekRow ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp)
                            ) {
                                weekRow.forEach { dKey ->
                                    if (dKey == null) {
                                        Spacer(modifier = Modifier.weight(1f).height(48.dp))
                                    } else {
                                        val isSelected = dKey == selectedDateKey
                                        val isToday = dKey == todayKey
                                        val dayTasks = tasksByDate[dKey].orEmpty()
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                    when {
                                                        isSelected -> MaterialTheme.colorScheme.primary
                                                        isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                                        else -> Color.Transparent
                                                    }
                                                )
                                                .clickable { selectedDateKey = dKey },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text(
                                                    text = DateTimeUtils.dayNumber(dKey).toString(),
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal
                                                    ),
                                                    color = when {
                                                        isSelected -> MaterialTheme.colorScheme.onPrimary
                                                        else -> MaterialTheme.colorScheme.onSurface
                                                    }
                                                )
                                                if (dayTasks.isNotEmpty()) {
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                        dayTasks.take(3).forEach { t ->
                                                            val (fg, _) = statusColors(viewModel.effectiveStatus(t, nowMillis))
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(5.dp)
                                                                    .background(
                                                                        if (isSelected) Color.White else fg,
                                                                        CircleShape
                                                                    )
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                repeat(7 - weekRow.size) {
                                    Spacer(modifier = Modifier.weight(1f).height(48.dp))
                                }
                            }
                        }
                    } else if (mode == CalendarMode.WEEKLY) {
                        Spacer(modifier = Modifier.height(8.dp))
                        val weekDates = DateTimeUtils.weekDateKeys(selectedDateKey, prefs.weekStartEnum, prefs.timezoneId)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            weekDates.forEach { dKey ->
                                val isSelected = dKey == selectedDateKey
                                val count = tasksByDate[dKey]?.size ?: 0
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.surfaceContainer
                                        )
                                        .clickable { selectedDateKey = dKey }
                                        .padding(vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = DateTimeUtils.dayOfWeekShort(dKey, prefs.timezoneId).take(2),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = DateTimeUtils.dayNumber(dKey).toString(),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = if (count > 0) "$count" else "·",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "cal_day_header") {
            Row(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = DateTimeUtils.formatPrettyDateHeader(selectedDateKey, prefs.timezoneId),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
                Button(
                    onClick = { onAddTask(selectedDateKey) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("calendar_add_task_button")
                ) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add")
                }
            }
        }

        if (selectedDayTasks.isEmpty()) {
            item(key = "cal_empty") {
                EmptyStateCard(
                    drawableRes = R.drawable.img_empty_tasks,
                    title = "No tasks scheduled",
                    subtitle = "Tap Add to schedule a task or study block for this date.",
                    modifier = Modifier.widthIn(max = 760.dp)
                )
            }
        } else {
            items(selectedDayTasks, key = { it.id }) { task ->
                TaskCard(
                    task = task,
                    effectiveStatus = viewModel.effectiveStatus(task, nowMillis),
                    activeTimer = activeTimer,
                    nowMillis = nowMillis,
                    use24HourFormat = prefs.use24HourFormat,
                    onToggleComplete = { viewModel.toggleCompleteTask(task) },
                    onStartTimer = { viewModel.startTimerForTask(task) },
                    onPauseTimer = viewModel::pauseActiveTimer,
                    onResumeTimer = viewModel::resumeActiveTimer,
                    onStopTimer = { viewModel.stopActiveTimer(false) },
                    onResetTimer = viewModel::resetActiveTimer,
                    onEdit = { onEditTask(task) },
                    onDuplicate = { viewModel.duplicateTask(task) },
                    onReschedule = {
                        val cal = DateTimeUtils.parseDateKeyToCalendar(task.scheduledDate, prefs.timezoneId)
                        DatePickerDialog(
                            context,
                            { _, y, m, d ->
                                val newKey = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)
                                viewModel.rescheduleTask(task, newKey)
                            },
                            cal.get(Calendar.YEAR),
                            cal.get(Calendar.MONTH),
                            cal.get(Calendar.DAY_OF_MONTH)
                        ).show()
                    },
                    onDeleteRequest = { pendingDelete = task },
                    modifier = Modifier.widthIn(max = 760.dp)
                )
            }
        }
    }

    pendingDelete?.let { t ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete task permanently?") },
            text = { Text("\"${t.title}\" will be removed.") },
            confirmButton = {
                TextButton(onClick = { viewModel.deleteTask(t); pendingDelete = null }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } }
        )
    }
}

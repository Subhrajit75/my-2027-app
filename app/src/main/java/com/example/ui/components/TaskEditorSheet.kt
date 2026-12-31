package com.example.ui.components

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.DateFormatStyle
import com.example.data.model.TaskItem
import com.example.data.model.TaskPriority
import com.example.data.model.TaskStatus
import com.example.domain.DateTimeUtils
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskEditorSheet(
    existingTask: TaskItem?,
    defaultDateKey: String,
    defaultReminderMinutes: Long,
    userSubjects: List<String>,
    use24HourFormat: Boolean,
    dateFormatStyle: DateFormatStyle,
    timezoneId: String,
    onDismiss: () -> Unit,
    onSave: (TaskItem, Boolean) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isNew = existingTask == null || existingTask.id.isBlank()

    var title by remember { mutableStateOf(existingTask?.title.orEmpty()) }
    var subject by remember { mutableStateOf(existingTask?.subject.orEmpty()) }
    var topic by remember { mutableStateOf(existingTask?.topic.orEmpty()) }
    var notes by remember { mutableStateOf(existingTask?.notes.orEmpty()) }
    var dateKey by remember { mutableStateOf(existingTask?.scheduledDate?.ifBlank { defaultDateKey } ?: defaultDateKey) }
    var startMinutes by remember { mutableIntStateOf((existingTask?.startTimeMinutes ?: 540L).toInt()) }
    var endMinutes by remember { mutableIntStateOf((existingTask?.endTimeMinutes ?: 600L).toInt()) }
    var plannedMinutes by remember {
        mutableIntStateOf((existingTask?.plannedDurationMinutes ?: DateTimeUtils.computePlannedMinutes(540, 600).toLong()).toInt())
    }
    var priority by remember { mutableStateOf(existingTask?.priorityEnum ?: TaskPriority.MEDIUM) }
    var reminderMinutes by remember {
        mutableLongStateOf(existingTask?.reminderMinutesBefore ?: defaultReminderMinutes)
    }
    var showCustomReminder by remember {
        mutableStateOf(
            reminderMinutes !in listOf(-1L, 0L, 5L, 10L, 15L, 30L, 60L)
        )
    }
    var customReminderText by remember {
        mutableStateOf(if (showCustomReminder && reminderMinutes > 0L) reminderMinutes.toString() else "20")
    }
    var titleError by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isNew) "New Task" else "Edit Task",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close editor")
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it.take(160)
                    titleError = false
                },
                label = { Text("Title *") },
                placeholder = { Text("e.g., Linear Algebra practice") },
                isError = titleError,
                supportingText = if (titleError) {
                    { Text("Please enter a task title.") }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("task_title_input")
            )

            OutlinedTextField(
                value = subject,
                onValueChange = { subject = it.take(80) },
                label = { Text("Subject / Category (free text)") },
                placeholder = { Text("Type any subject or category") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("task_subject_input")
            )

            if (userSubjects.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    userSubjects.take(10).forEach { s ->
                        SuggestionChip(
                            onClick = { subject = s },
                            label = { Text(s, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = topic,
                onValueChange = { topic = it.take(120) },
                label = { Text("Topic (optional)") },
                placeholder = { Text("e.g., Chapter 4 or sub-topic") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("task_topic_input")
            )

            // Date & Time row
            OutlinedButton(
                onClick = {
                    val cal = DateTimeUtils.parseDateKeyToCalendar(dateKey, timezoneId)
                    DatePickerDialog(
                        context,
                        { _, y, m, d ->
                            dateKey = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)
                        },
                        cal.get(Calendar.YEAR),
                        cal.get(Calendar.MONTH),
                        cal.get(Calendar.DAY_OF_MONTH)
                    ).show()
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("task_date_picker_button")
            ) {
                Icon(Icons.Outlined.CalendarToday, null, Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(DateTimeUtils.formatDisplayDate(dateKey, dateFormatStyle, timezoneId))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        TimePickerDialog(
                            context,
                            { _, h, min ->
                                startMinutes = h * 60 + min
                                plannedMinutes = DateTimeUtils.computePlannedMinutes(startMinutes, endMinutes)
                            },
                            startMinutes / 60,
                            startMinutes % 60,
                            use24HourFormat
                        ).show()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("task_start_time_button")
                ) {
                    Icon(Icons.Outlined.AccessTime, null, Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Start ${DateTimeUtils.formatTimeOfDay(startMinutes, use24HourFormat)}")
                }

                OutlinedButton(
                    onClick = {
                        TimePickerDialog(
                            context,
                            { _, h, min ->
                                endMinutes = h * 60 + min
                                plannedMinutes = DateTimeUtils.computePlannedMinutes(startMinutes, endMinutes)
                            },
                            endMinutes / 60,
                            endMinutes % 60,
                            use24HourFormat
                        ).show()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("task_end_time_button")
                ) {
                    Icon(Icons.Outlined.AccessTime, null, Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("End ${DateTimeUtils.formatTimeOfDay(endMinutes, use24HourFormat)}")
                }
            }

            Text(
                text = "Planned duration: ${DateTimeUtils.formatDurationMinutes(plannedMinutes.toLong())}" +
                    if (endMinutes < startMinutes) " (crosses midnight)" else "",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Priority selector
            Text(
                text = "Priority",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TaskPriority.entries.forEach { p ->
                    FilterChip(
                        selected = priority == p,
                        onClick = { priority = p },
                        label = { Text(p.label) }
                    )
                }
            }

            // Reminder selector
            Text(
                text = "Reminder",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val options = listOf(-1L to "Off", 5L to "5m", 10L to "10m", 15L to "15m", 30L to "30m", 60L to "1h")
                options.forEach { (mins, lbl) ->
                    FilterChip(
                        selected = !showCustomReminder && reminderMinutes == mins,
                        onClick = {
                            showCustomReminder = false
                            reminderMinutes = mins
                        },
                        label = { Text(lbl) }
                    )
                }
                FilterChip(
                    selected = showCustomReminder,
                    onClick = {
                        showCustomReminder = true
                        reminderMinutes = customReminderText.toLongOrNull()?.coerceIn(0L, 1440L) ?: 20L
                    },
                    label = { Text("Custom") }
                )
            }

            if (showCustomReminder) {
                OutlinedTextField(
                    value = customReminderText,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }.take(4)
                        customReminderText = digits
                        reminderMinutes = (digits.toLongOrNull() ?: 0L).coerceIn(0L, 1440L)
                    },
                    label = { Text("Minutes before start") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it.take(2000) },
                label = { Text("Notes (optional)") },
                placeholder = { Text("Add links, goals, or study references") },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("task_notes_input")
            )

            Spacer(modifier = Modifier.height(6.dp))

            Button(
                onClick = {
                    if (title.trim().isEmpty()) {
                        titleError = true
                        return@Button
                    }
                    val model = (existingTask ?: TaskItem()).copy(
                        id = if (isNew) "" else existingTask!!.id,
                        title = title.trim(),
                        subject = subject.trim(),
                        topic = topic.trim(),
                        notes = notes.trim(),
                        scheduledDate = dateKey,
                        startTimeMinutes = startMinutes.toLong(),
                        endTimeMinutes = endMinutes.toLong(),
                        plannedDurationMinutes = plannedMinutes.coerceIn(1, 1440).toLong(),
                        priority = priority.name,
                        status = if (isNew) TaskStatus.UPCOMING.name else existingTask!!.status,
                        reminderMinutesBefore = reminderMinutes.coerceIn(-1L, 1440L),
                        createdAtMillis = existingTask?.createdAtMillis?.takeIf { it > 0L }
                            ?: System.currentTimeMillis()
                    )
                    onSave(model, isNew)
                    onDismiss()
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_task_button")
            ) {
                Text(
                    text = if (isNew) "Add Task" else "Save Changes",
                    style = MaterialTheme.typography.titleSmall
                )
            }
        }
    }
}

package com.example.ui.screens

import android.app.DatePickerDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.TaskItem
import com.example.data.model.UiState
import com.example.domain.DateTimeUtils
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FilterSheet
import com.example.ui.components.SearchInputField
import com.example.ui.components.TaskCard
import com.example.viewmodel.ProductivityViewModel
import java.util.Calendar
import java.util.Locale

@Composable
fun HomeScreen(
    viewModel: ProductivityViewModel,
    onAddTask: (String) -> Unit,
    onEditTask: (TaskItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val tasksUiState by viewModel.tasksState.collectAsStateWithLifecycle()
    val prefs by viewModel.preferencesState.collectAsStateWithLifecycle()
    val activeTimer by viewModel.activeTimer.collectAsStateWithLifecycle()
    val nowMillis by viewModel.nowMillis.collectAsStateWithLifecycle()
    val filter by viewModel.filterState.collectAsStateWithLifecycle()
    val userSubjects by viewModel.userSubjects.collectAsStateWithLifecycle()

    val todayKey = remember(prefs.timezoneId) { DateTimeUtils.todayKey(prefs.timezoneId) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var pendingDeleteTask by remember { mutableStateOf<TaskItem?>(null) }

    val isSearchingGlobally = filter.query.isNotBlank() || filter.hasActiveFilters

    val allTasks = (tasksUiState as? UiState.Success)?.data ?: emptyList()
    val visibleTasks = remember(allTasks, filter, todayKey, activeTimer.taskId, activeTimer.running) {
        if (isSearchingGlobally) {
            viewModel.filterAndSort(allTasks, filter)
        } else {
            viewModel.filterAndSort(
                allTasks.filter { it.scheduledDate == todayKey },
                filter
            )
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item(key = "home_header") {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isSearchingGlobally) "Search & Filter" else "Today",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = DateTimeUtils.formatPrettyDateHeader(todayKey, prefs.timezoneId),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        IconButton(
                            onClick = { showFilterSheet = true },
                            modifier = Modifier.testTag("home_filter_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (filter.hasActiveFilters) {
                                        Badge(containerColor = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FilterList,
                                    contentDescription = "Filter and sort tasks",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                SearchInputField(
                    query = filter.query,
                    onQueryChange = viewModel::updateSearchQuery,
                    placeholder = "Search title, subject, topic, or notes..."
                )

                AnimatedVisibility(visible = filter.hasActiveFilters) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${visibleTasks.size} matching task${if (visibleTasks.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        TextButton(onClick = viewModel::clearFilters) {
                            Icon(Icons.Rounded.Close, null, Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Clear filters")
                        }
                    }
                }
            }
        }

        when (val state = tasksUiState) {
            is UiState.Loading -> {
                item(key = "home_loading") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(strokeWidth = 3.dp)
                    }
                }
            }
            is UiState.Error -> {
                item(key = "home_error") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()
                    ) {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }
            is UiState.Success -> {
                if (visibleTasks.isEmpty()) {
                    item(key = "home_empty") {
                        EmptyStateCard(
                            drawableRes = R.drawable.img_empty_tasks,
                            title = if (isSearchingGlobally) "No matching tasks" else "A calm slate for today",
                            subtitle = if (isSearchingGlobally) {
                                "Try clearing filters or searching a different keyword."
                            } else {
                                "Add your first task below and start focusing with a timestamp-accurate timer."
                            },
                            modifier = Modifier.widthIn(max = 720.dp)
                        )
                    }
                } else {
                    items(
                        items = visibleTasks,
                        key = { it.id.ifBlank { it.hashCode().toString() } }
                    ) { task ->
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
                            onStopTimer = { viewModel.stopActiveTimer(markCompleted = false) },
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
                            onDeleteRequest = { pendingDeleteTask = task },
                            modifier = Modifier.widthIn(max = 720.dp)
                        )
                    }
                }
            }
        }

        // Prominent Add Task button directly below the task list
        item(key = "home_add_task_button") {
            Button(
                onClick = { onAddTask(todayKey) },
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 20.dp)
                    .height(54.dp)
                    .testTag("home_add_task_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Add Task",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        }
    }

    if (showFilterSheet) {
        FilterSheet(
            filter = filter,
            userSubjects = userSubjects,
            onUpdate = viewModel::updateFilter,
            onClear = viewModel::clearFilters,
            onDismiss = { showFilterSheet = false }
        )
    }

    pendingDeleteTask?.let { taskToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteTask = null },
            title = { Text("Delete task permanently?") },
            text = { Text("\"${taskToDelete.title}\" and its scheduled reminders will be permanently removed.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteTask(taskToDelete)
                        pendingDeleteTask = null
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTask = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

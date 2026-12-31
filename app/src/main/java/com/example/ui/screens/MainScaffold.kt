package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.TaskItem
import com.example.domain.DateTimeUtils
import com.example.ui.components.TaskEditorSheet
import com.example.viewmodel.ProductivityViewModel

enum class AppTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("Home", Icons.Filled.Home, Icons.Outlined.Home),
    CALENDAR("Calendar", Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth),
    REPORTS("Reports", Icons.Filled.BarChart, Icons.Outlined.BarChart),
    SETTINGS("Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
}

@Composable
fun MainScaffold(
    viewModel: ProductivityViewModel,
    deepLinkTaskId: String?,
    onDeepLinkConsumed: () -> Unit
) {
    var activeTab by remember { mutableStateOf(AppTab.HOME) }
    var editorDateKey by remember { mutableStateOf<String?>(null) }
    var editingTask by remember { mutableStateOf<TaskItem?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    val activeTimer by viewModel.activeTimer.collectAsStateWithLifecycle()
    val nowMillis by viewModel.nowMillis.collectAsStateWithLifecycle()
    val prefs by viewModel.preferencesState.collectAsStateWithLifecycle()
    val userSubjects by viewModel.userSubjects.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(deepLinkTaskId) {
        if (!deepLinkTaskId.isNullOrBlank()) {
            viewModel.startTimerForTask(deepLinkTaskId)
            activeTab = AppTab.HOME
            onDeepLinkConsumed()
        }
    }

    // Back gesture from secondary tabs returns to Home cleanly
    if (activeTab != AppTab.HOME) {
        BackHandler { activeTab = AppTab.HOME }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        AnimatedVisibility(visible = activeTimer.taskId.isNotBlank()) {
                            ActiveTimerBanner(
                                taskTitle = activeTimer.taskTitle,
                                elapsedSeconds = activeTimer.elapsedSecondsAt(nowMillis),
                                isPaused = activeTimer.paused,
                                onTogglePause = {
                                    if (activeTimer.paused) viewModel.resumeActiveTimer()
                                    else viewModel.pauseActiveTimer()
                                },
                                onStop = { viewModel.stopActiveTimer(false) },
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                            tonalElevation = 1.dp,
                            windowInsets = WindowInsets(0, 0, 0, 0)
                        ) {
                            AppTab.entries.forEach { tab ->
                                val selected = activeTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { activeTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }
        ) { padding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.padding(top = 12.dp))
                        AppTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("rail_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    if (useRail && activeTimer.taskId.isNotBlank()) {
                        ActiveTimerBanner(
                            taskTitle = activeTimer.taskTitle,
                            elapsedSeconds = activeTimer.elapsedSecondsAt(nowMillis),
                            isPaused = activeTimer.paused,
                            onTogglePause = {
                                if (activeTimer.paused) viewModel.resumeActiveTimer()
                                else viewModel.pauseActiveTimer()
                            },
                            onStop = { viewModel.stopActiveTimer(false) },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        when (activeTab) {
                            AppTab.HOME -> HomeScreen(
                                viewModel = viewModel,
                                onAddTask = { dKey ->
                                    editingTask = null
                                    editorDateKey = dKey
                                },
                                onEditTask = { task ->
                                    editingTask = task
                                    editorDateKey = task.scheduledDate
                                }
                            )
                            AppTab.CALENDAR -> CalendarScreen(
                                viewModel = viewModel,
                                onAddTask = { dKey ->
                                    editingTask = null
                                    editorDateKey = dKey
                                },
                                onEditTask = { task ->
                                    editingTask = task
                                    editorDateKey = task.scheduledDate
                                }
                            )
                            AppTab.REPORTS -> ReportsScreen(viewModel = viewModel)
                            AppTab.SETTINGS -> SettingsScreen(viewModel = viewModel)
                        }
                    }
                }
            }
        }
    }

    if (editorDateKey != null) {
        TaskEditorSheet(
            existingTask = editingTask,
            defaultDateKey = editorDateKey!!,
            defaultReminderMinutes = prefs.defaultReminderMinutes,
            userSubjects = userSubjects,
            use24HourFormat = prefs.use24HourFormat,
            dateFormatStyle = prefs.dateFormatEnum,
            timezoneId = prefs.timezoneId,
            onDismiss = {
                editorDateKey = null
                editingTask = null
            },
            onSave = { model, isNew ->
                viewModel.saveTask(model, isNew)
            }
        )
    }
}

@Composable
private fun ActiveTimerBanner(
    taskTitle: String,
    elapsedSeconds: Long,
    isPaused: Boolean,
    onTogglePause: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        tonalElevation = 3.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Timer,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = taskTitle,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = DateTimeUtils.formatDurationSeconds(elapsedSeconds) +
                            if (isPaused) " · Paused" else " · Running",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Row {
                IconButton(onClick = onTogglePause) {
                    Icon(
                        imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = if (isPaused) "Resume timer" else "Pause timer",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onStop) {
                    Icon(
                        imageVector = Icons.Rounded.Stop,
                        contentDescription = "Stop timer",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

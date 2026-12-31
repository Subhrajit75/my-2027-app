package com.example.ui.screens

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AccentColor
import com.example.data.model.DateFormatStyle
import com.example.data.model.ThemeMode
import com.example.data.model.UiState
import com.example.data.model.WeekStartDay
import com.example.domain.DateTimeUtils
import com.example.notifications.NotificationHelper
import com.example.notifications.ReminderScheduler
import com.example.ui.auth.signOutFromApp
import com.example.ui.theme.LavenderPrimary
import com.example.ui.theme.MutedPeachPrimary
import com.example.ui.theme.My2027Theme
import com.example.ui.theme.PastelBluePrimary
import com.example.ui.theme.SageGreenPrimary
import com.example.viewmodel.ProductivityViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: ProductivityViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by viewModel.preferencesState.collectAsStateWithLifecycle()
    val historyState by viewModel.notificationHistoryState.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val userEmail = remember { Firebase.auth.currentUser?.email ?: "Signed in" }

    var hasNotifPerm by remember { mutableStateOf(NotificationHelper.hasNotificationPermission(context)) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showHistoryDialog by remember { mutableStateOf(false) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPerm = granted
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(viewModel.exportJsonBackup().toByteArray(Charsets.UTF_8))
                }
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(viewModel.exportCsvReport().toByteArray(Charsets.UTF_8))
                }
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                if (!text.isNullOrBlank()) {
                    viewModel.importJsonBackup(text)
                }
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item(key = "settings_header") {
            Column(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = userEmail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 1. Appearance
        item(key = "settings_appearance") {
            SettingsCard(
                icon = Icons.Outlined.Palette,
                title = "Appearance"
            ) {
                Text("Theme", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = prefs.themeModeEnum == mode,
                            onClick = { viewModel.updatePreferences { it.copy(themeMode = mode.name) } },
                            label = { Text(mode.label) },
                            modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}")
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text("Accent color", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val palette = listOf(
                        AccentColor.LAVENDER to LavenderPrimary,
                        AccentColor.PASTEL_BLUE to PastelBluePrimary,
                        AccentColor.SAGE_GREEN to SageGreenPrimary,
                        AccentColor.MUTED_PEACH to MutedPeachPrimary
                    )
                    palette.forEach { (accent, color) ->
                        val selected = prefs.accentColorEnum == accent
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable { viewModel.updatePreferences { it.copy(accentColor = accent.name) } },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .background(color, CircleShape)
                                    .then(
                                        if (selected) Modifier.border(
                                            3.dp,
                                            MaterialTheme.colorScheme.onSurface,
                                            CircleShape
                                        ) else Modifier
                                    )
                            )
                        }
                    }
                }
            }
        }

        // 2. Notifications
        item(key = "settings_notifications") {
            val exactOk = ReminderScheduler.canScheduleExactAlarms(context)
            SettingsCard(
                icon = Icons.Outlined.NotificationsActive,
                title = "Notifications & Reminders"
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (hasNotifPerm) My2027Theme.colors.completedBg
                    else My2027Theme.colors.overdueBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (hasNotifPerm) "Permission Granted" else "Permission Needed",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = if (hasNotifPerm) My2027Theme.colors.completed else My2027Theme.colors.overdue
                            )
                            Text(
                                text = if (exactOk) "Exact alarms active" else "Standard Doze-safe alarms active",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            TextButton(
                                onClick = { notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                            ) {
                                Text("Allow")
                            }
                        } else if (!exactOk && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            TextButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
                                    }
                                }
                            ) {
                                Text("Exact")
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                ToggleRow(
                    title = "Enable reminders",
                    checked = prefs.notificationsEnabled,
                    onCheckedChange = { c -> viewModel.updatePreferences { it.copy(notificationsEnabled = c) } }
                )
                ToggleRow(
                    title = "Reminder sound",
                    checked = prefs.soundEnabled,
                    onCheckedChange = { c -> viewModel.updatePreferences { it.copy(soundEnabled = c) } }
                )
                ToggleRow(
                    title = "Overdue reminders",
                    checked = prefs.overdueRemindersEnabled,
                    onCheckedChange = { c -> viewModel.updatePreferences { it.copy(overdueRemindersEnabled = c) } }
                )
                ToggleRow(
                    title = "Completion alerts",
                    checked = prefs.completionNotificationsEnabled,
                    onCheckedChange = { c -> viewModel.updatePreferences { it.copy(completionNotificationsEnabled = c) } }
                )
                ToggleRow(
                    title = "Daily planning reminder",
                    subtitle = String.format("%02d:%02d", prefs.dailyReminderHour, prefs.dailyReminderMinute),
                    checked = prefs.dailyReminderEnabled,
                    onCheckedChange = { c -> viewModel.updatePreferences { it.copy(dailyReminderEnabled = c) } }
                )
                if (prefs.dailyReminderEnabled) {
                    TextButton(
                        onClick = {
                            TimePickerDialog(
                                context,
                                { _, h, min ->
                                    viewModel.updatePreferences {
                                        it.copy(dailyReminderHour = h.toLong(), dailyReminderMinute = min.toLong())
                                    }
                                },
                                prefs.dailyReminderHour.toInt(),
                                prefs.dailyReminderMinute.toInt(),
                                prefs.use24HourFormat
                            ).show()
                        }
                    ) {
                        Text("Change daily reminder time")
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text("Default reminder", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(-1L to "Off", 5L to "5m", 10L to "10m", 15L to "15m", 30L to "30m", 60L to "1h").forEach { (m, l) ->
                        FilterChip(
                            selected = prefs.defaultReminderMinutes == m,
                            onClick = { viewModel.updatePreferences { it.copy(defaultReminderMinutes = m) } },
                            label = { Text(l) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { viewModel.sendTestNotification() },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).testTag("test_notification_button")
                    ) {
                        Text("Test Notification")
                    }
                    OutlinedButton(
                        onClick = { showHistoryDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).testTag("notification_history_button")
                    ) {
                        Text("History")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Delivery note: Android battery optimization, Do Not Disturb, or disabled exact-alarm permission can delay background reminders.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 3. Time & Date
        item(key = "settings_time") {
            SettingsCard(
                icon = Icons.Outlined.Schedule,
                title = "Time & Date"
            ) {
                ToggleRow(
                    title = "24-hour clock format",
                    checked = prefs.use24HourFormat,
                    onCheckedChange = { c -> viewModel.updatePreferences { it.copy(use24HourFormat = c) } }
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text("Date format", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DateFormatStyle.entries.forEach { style ->
                        FilterChip(
                            selected = prefs.dateFormatEnum == style,
                            onClick = { viewModel.updatePreferences { it.copy(dateFormat = style.name) } },
                            label = { Text(style.label) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text("Week starts on", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WeekStartDay.entries.forEach { d ->
                        FilterChip(
                            selected = prefs.weekStartEnum == d,
                            onClick = { viewModel.updatePreferences { it.copy(weekStartDay = d.name) } },
                            label = { Text(d.label) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Timezone: ${prefs.timezoneId}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 4. Data Management
        item(key = "settings_data") {
            SettingsCard(
                icon = Icons.Outlined.CloudDone,
                title = "Data & Cloud Sync"
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isSyncing) Icons.Outlined.Sync else Icons.Outlined.CloudDone,
                        contentDescription = null,
                        tint = My2027Theme.colors.completed,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (isSyncing) "Syncing changes..." else "Cloud sync active with offline cache",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { exportJsonLauncher.launch("my2027_backup.json") },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).testTag("export_json_button")
                    ) {
                        Icon(Icons.Outlined.FileDownload, null, Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("JSON")
                    }
                    OutlinedButton(
                        onClick = { exportCsvLauncher.launch("my2027_report.csv") },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).testTag("export_csv_button")
                    ) {
                        Icon(Icons.Outlined.FileDownload, null, Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("CSV")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { importJsonLauncher.launch(arrayOf("application/json", "text/plain")) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("import_json_button")
                ) {
                    Icon(Icons.Outlined.FileUpload, null, Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import JSON Backup")
                }
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(
                    onClick = { showClearConfirm = true },
                    modifier = Modifier.testTag("clear_all_data_button")
                ) {
                    Icon(Icons.Outlined.DeleteOutline, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Clear all data", color = MaterialTheme.colorScheme.error)
                }
            }
        }

        // 5. General & Account
        item(key = "settings_general") {
            SettingsCard(
                icon = Icons.Outlined.Info,
                title = "General"
            ) {
                Text("MY 2027 · Version 1.0.0", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Privacy: All tasks, timer sessions, notification logs, and preferences are strictly isolated to your authenticated Google account.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { signOutFromApp(context, scope) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Logout, null, Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Sign Out")
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear all MY 2027 data?") },
            text = { Text("This permanently deletes all tasks, timer sessions, and notification history from your cloud account.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearAllData()
                        showClearConfirm = false
                    }
                ) {
                    Text("Clear Everything", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showHistoryDialog) {
        val entries = (historyState as? UiState.Success)?.data ?: emptyList()
        AlertDialog(
            onDismissRequest = { showHistoryDialog = false },
            title = { Text("Notification History") },
            text = {
                if (entries.isEmpty()) {
                    Text("No notifications recorded yet.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        entries.take(15).forEach { entry ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                                    Text(
                                        text = "${entry.title} · ${entry.typeEnum.label}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                    Text(entry.body, style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        text = DateTimeUtils.formatTimestamp(entry.sentAtMillis, prefs.use24HourFormat, prefs.timezoneId) +
                                            if (entry.actionTaken.isNotBlank()) " · ${entry.actionTaken}" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHistoryDialog = false }) { Text("Close") }
            },
            dismissButton = {
                if (entries.isNotEmpty()) {
                    TextButton(onClick = { viewModel.clearNotificationHistory() }) {
                        Text("Clear", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        )
    }
}

@Composable
private fun SettingsCard(
    icon: ImageVector,
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
        modifier = Modifier
            .widthIn(max = 720.dp)
            .fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

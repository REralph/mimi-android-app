package com.example.a2.ui.settings

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.a2.ui.theme.DevId
import com.example.a2.ui.theme.refId
import com.example.a2.ui.voice.AskMimiButton
import com.example.a2.ui.theme.GlassCard
import com.example.a2.ui.theme.GlassPageHeader
import com.example.a2.ui.theme.GlassSurface

/** The app's general Settings page: Developer Mode (small numbered reference labels throughout the
 * UI, e.g. "0.4 — LOG HABIT" — see DevId), and Notifications: a switch for each kind the app sends
 * (event reminders, task reminders, gym rest timer, the daily habit notification — a silent 06:00
 * reminder with one-tap emoji buttons, see DailyHabitNotifier — and how loud the Desktop link
 * notification is). Also
 * directly accessible from both the Calendar and Gym ☰ menus. */
@Composable
fun SettingsScreen(viewModel: SettingsViewModel = viewModel(), onBack: () -> Unit, onOpenAskMimi: () -> Unit = {}) {
    val developerMode by viewModel.developerModeEnabled.collectAsState()
    val dailyHabitNotification by viewModel.dailyHabitNotification.collectAsState()
    val notifications by viewModel.notificationSettings.collectAsState()
    val desktopLinkInBackground by viewModel.desktopLinkInBackground.collectAsState()
    var showTimePicker by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { GlassPageHeader(title = "Settings", onBack = onBack) },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DevId("0.13", "Settings")
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Reference mode", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Shows a reference number on every page, section and button, so you can point at one by its number (like 0.28). Switches itself off after 2 hours.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Switch(checked = developerMode, onCheckedChange = viewModel::setDeveloperMode)
                    }
                }
            }

            // The microphone moved here from the Calendar's top row (the jelly phone took its place): it opens Ask Mimi, where you can talk to Mimi or type to it.
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Ask Mimi", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Talk to Mimi or type to it: skin care, vitamins, what's left today, your shifts. Also opens from the Ask Mimi icon.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    AskMimiButton(onClick = onOpenAskMimi, modifier = Modifier.refId("0.13.1"))
                }
            }

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column {
                        Text("Notifications", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Switch off the ones you don't need.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    NotificationSwitchRow(
                        title = "Event reminders",
                        detail = "Alerts before calendar events that have a reminder set",
                        checked = notifications.eventReminders,
                        onCheckedChange = viewModel::setEventReminders,
                    )
                    NotificationSwitchRow(
                        title = "Task reminders",
                        detail = "Alerts for tasks that have a reminder set",
                        checked = notifications.taskReminders,
                        onCheckedChange = viewModel::setTaskReminders,
                    )
                    NotificationSwitchRow(
                        title = "Gym rest timer",
                        detail = "An alert when the rest between sets is over",
                        checked = notifications.restTimer,
                        onCheckedChange = viewModel::setRestTimerAlerts,
                    )
                    Column {
                        NotificationSwitchRow(
                            title = "Daily habit notification",
                            detail = "A silent reminder with one-tap buttons to log today's habits",
                            checked = dailyHabitNotification.enabled,
                            onCheckedChange = viewModel::setDailyHabitNotificationEnabled,
                        )
                        if (dailyHabitNotification.enabled) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showTimePicker = true }
                                    .padding(top = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Time", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "%02d:%02d".format(dailyHabitNotification.hour, dailyHabitNotification.minute),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Text(
                                "Sound: Off — always silent",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                    Column {
                        NotificationSwitchRow(
                            title = "Desktop link in the background",
                            detail = "Shows \"Desktop link is on\" while it runs, so your PC can sync any time. Off: no notification, but your PC can only sync while the Desktop link page is open.",
                            checked = desktopLinkInBackground,
                            onCheckedChange = viewModel::setDesktopLinkInBackground,
                        )
                        if (desktopLinkInBackground) {
                            TextButton(onClick = viewModel::openDesktopLinkNotificationSettings) {
                                Text("Keep it on but hide the notification…", style = MaterialTheme.typography.bodySmall)
                            }
                            Text(
                                "Opens Android's own switch for it; the link keeps working with the notification hidden.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    val context = LocalContext.current
                    TextButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }
                        },
                    ) { Text("All of this app's notifications in Android settings…", style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
    }

    if (showTimePicker) {
        DailyNotificationTimePickerDialog(
            initialHour = dailyHabitNotification.hour,
            initialMinute = dailyHabitNotification.minute,
            onConfirm = { hour, minute ->
                viewModel.setDailyHabitNotificationTime(hour, minute)
                showTimePicker = false
            },
            onDismiss = { showTimePicker = false },
        )
    }
}

/** One notification type: its name and a line of detail on the left, its switch on the right. */
@Composable
private fun NotificationSwitchRow(title: String, detail: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DailyNotificationTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onConfirm: (hour: Int, minute: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberTimePickerState(initialHour = initialHour, initialMinute = initialMinute, is24Hour = true)
    Dialog(onDismissRequest = onDismiss) {
        GlassSurface(shape = RoundedCornerShape(20.dp), alpha = 0.92f) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Notification Time", style = MaterialTheme.typography.titleMedium)
                TimePicker(state = state, modifier = Modifier.padding(top = 12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    TextButton(onClick = { onConfirm(state.hour, state.minute) }) { Text("Save") }
                }
            }
        }
    }
}

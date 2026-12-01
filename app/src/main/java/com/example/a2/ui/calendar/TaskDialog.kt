package com.example.a2.ui.calendar

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.a2.data.CalendarExtrasRepository
import com.example.a2.data.DayPick
import com.example.a2.data.NO_TIME_MINUTE
import com.example.a2.data.RecurringTask
import com.example.a2.data.RepeatUnit
import com.example.a2.data.smartRepeatOf
import com.example.a2.ui.theme.DevId
import com.example.a2.ui.theme.GlassSurface
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val REPEAT_UNIT_LABELS = listOf(
    RepeatUnit.NONE to "One-time",
    RepeatUnit.DAYS to "Days",
    RepeatUnit.WEEKS to "Weeks",
    RepeatUnit.MONTHS to "Months",
    RepeatUnit.YEARS to "Years",
)

/** Presets for "Show in Tasks X days before due" — every task has one (unconfigured ones get
 * [DEFAULT_TASK_SHOW_DAYS_BEFORE]); there's deliberately no "always show", since a recurring task
 * that's due in 40 days shouldn't be sitting in Upcoming. "Custom" isn't in this list for the same
 * reason as [REMINDER_PRESETS]. */
private val SHOW_BEFORE_PRESETS = listOf(
    "1 day" to 1,
    "2 days" to 2,
    "3 days" to 3,
    "1 week" to 7,
    "2 weeks" to 14,
)
private val SHOW_BEFORE_PRESET_VALUES = SHOW_BEFORE_PRESETS.map { it.second }.toSet()

/** [Pair.second] null means "no reminder"; "Custom" isn't in this list since it doesn't map to a
 * single fixed value — see [TaskDialog]'s isCustomReminder state. */
private val REMINDER_PRESETS = listOf(
    "None" to null,
    "On due date" to 0,
    "1 day before" to 1,
    "2 days before" to 2,
    "1 week before" to 7,
    "2 weeks before" to 14,
)
private val REMINDER_PRESET_VALUES = REMINDER_PRESETS.map { it.second }.toSet()

/**
 * Add/edit form for recurring Tasks (opened from the Tasks section's ＋, or by tapping an
 * existing task row) — entirely independent from Events and the habit system, so nothing created
 * here ever shows up as a Calendar habit dot or an event. Unlike [EventDialog]'s fixed repeat
 * presets, Repeat here is free-form (any interval × Days/Weeks/Months/Years) per the spec: a fixed
 * preset list can't express "every 3 days" or "every 2 weeks", both worked examples this needs to
 * support directly.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskDialog(
    initialTask: RecurringTask?,
    onDismiss: () -> Unit,
    onSave: (RecurringTask) -> Unit,
    onDelete: (() -> Unit)?,
    /** Says the task being edited was done on a day (today or earlier): shown only when editing and given. */
    onMarkDone: ((LocalDate) -> Unit)? = null,
) {
    var name by remember { mutableStateOf(initialTask?.name ?: "") }
    var startDate by remember { mutableStateOf(initialTask?.let { LocalDate.ofEpochDay(it.startDateEpochDay) } ?: LocalDate.now()) }
    var dueDate by remember { mutableStateOf(initialTask?.let { LocalDate.ofEpochDay(it.nextDueDateEpochDay) } ?: LocalDate.now()) }
    var showStartDatePicker by remember { mutableStateOf(false) }
    var showDueDatePicker by remember { mutableStateOf(false) }

    var repeatIntervalText by remember { mutableStateOf((initialTask?.repeatInterval ?: 1).coerceAtLeast(1).toString()) }
    var repeatUnit by remember { mutableStateOf(initialTask?.repeatUnit ?: RepeatUnit.WEEKS) }
    // Only meaningful for a WEEKS schedule — picking a weekday snaps the due date forward to the
    // next occurrence of it, so "every Monday" doesn't need the user to hunt for a Monday in the
    // date picker themselves. Cleared if the schedule switches away from WEEKS, so a stale weekday
    // from an earlier choice is never silently saved against a daily/monthly/yearly schedule.
    var preferredWeekday by remember { mutableStateOf(initialTask?.preferredWeekday) }

    var isActive by remember { mutableStateOf(initialTask?.isActive ?: true) }

    val initialShowBefore = initialTask?.showDaysBefore ?: DEFAULT_TASK_SHOW_DAYS_BEFORE
    var showDaysBefore by remember { mutableStateOf(initialShowBefore) }
    var isCustomShowBefore by remember { mutableStateOf(initialShowBefore !in SHOW_BEFORE_PRESET_VALUES) }
    var customShowBeforeText by remember { mutableStateOf(if (isCustomShowBefore) initialShowBefore.toString() else "") }

    val initialReminder = initialTask?.reminderDaysBefore
    var reminderDaysBefore by remember { mutableStateOf(initialReminder) }
    var isCustomReminder by remember { mutableStateOf(initialReminder != null && initialReminder !in REMINDER_PRESET_VALUES) }
    var customReminderText by remember { mutableStateOf(if (isCustomReminder) initialReminder.toString() else "") }

    val initialReminderMinute = initialTask?.reminderTimeMinuteOfDay ?: NO_TIME_MINUTE
    var hasReminderTime by remember { mutableStateOf(initialReminderMinute != NO_TIME_MINUTE) }
    val reminderTimePickerState = rememberTimePickerState(
        initialHour = if (initialReminderMinute != NO_TIME_MINUTE) initialReminderMinute / 60 else 9,
        initialMinute = if (initialReminderMinute != NO_TIME_MINUTE) initialReminderMinute % 60 else 0,
        is24Hour = true,
    )

    var notes by remember { mutableStateOf(initialTask?.notes ?: "") }

    // The emoji and the smart day are kept per title (CalendarExtras), not in the task row, so they follow the title round again.
    val context = LocalContext.current
    val extrasRepository = remember { CalendarExtrasRepository.getInstance(context) }
    val savedExtras by extrasRepository.extras.collectAsState()
    val schedule by rememberWorkSchedule()
    var emoji by remember { mutableStateOf(initialTask?.let { savedExtras.emojiFor(it.name) }) }
    var dayPick by remember { mutableStateOf(initialTask?.let { savedExtras.dayPickFor(it.name) } ?: DayPick.ANY) }
    // Only something repeating at least weekly can move to a day of its period; a task pinned to a weekday keeps that weekday.
    val smartRepeat = smartRepeatOf(
        RecurringTask(
            name = name, startDateEpochDay = 0, nextDueDateEpochDay = 0,
            repeatInterval = repeatIntervalText.toIntOrNull()?.coerceAtLeast(1) ?: 1, repeatUnit = repeatUnit, preferredWeekday = preferredWeekday,
        ),
    )

    val dateFmt = remember { DateTimeFormatter.ofPattern("d MMMM yyyy") }

    Dialog(onDismissRequest = onDismiss) {
        GlassSurface(shape = RoundedCornerShape(20.dp), alpha = 0.92f) {
            Column(modifier = Modifier.padding(20.dp).fillMaxWidth()) {
            Text(
                if (initialTask == null) "New task" else "Edit task",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(top = 8.dp)) {
                DevId("0.15", "Add Task")
                TextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Task name") },
                    modifier = Modifier.fillMaxWidth(),
                )

                Text("Start date", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 12.dp))
                TextButton(onClick = { showStartDatePicker = true }, modifier = Modifier.padding(0.dp)) {
                    Text(startDate.format(dateFmt))
                }

                Text(
                    if (initialTask == null) "First due date" else "Next due date",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )
                TextButton(onClick = { showDueDatePicker = true }, modifier = Modifier.padding(0.dp)) {
                    Text(dueDate.format(dateFmt))
                }

                Text("Repeat", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 12.dp))
                if (repeatUnit != RepeatUnit.NONE) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                        Text("Every", modifier = Modifier.padding(end = 8.dp))
                        TextField(
                            value = repeatIntervalText,
                            onValueChange = { new -> repeatIntervalText = new.filter { it.isDigit() }.take(3) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.width(72.dp),
                        )
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    REPEAT_UNIT_LABELS.forEach { (unit, label) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            FilterChip(
                                selected = repeatUnit == unit,
                                onClick = {
                                    repeatUnit = unit
                                    if (unit != RepeatUnit.WEEKS) preferredWeekday = null
                                },
                                label = { Text(label) },
                            )
                        }
                    }
                }

                if (repeatUnit == RepeatUnit.WEEKS) {
                    Text(
                        "On",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        DayOfWeek.entries.forEach { day ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                FilterChip(
                                    selected = preferredWeekday == day.value,
                                    onClick = {
                                        preferredWeekday = day.value
                                        dueDate = nextOrSameWeekday(dueDate, day)
                                    },
                                    label = { Text(day.getDisplayName(TextStyle.SHORT, Locale.getDefault())) },
                                )
                            }
                        }
                    }
                }

                EmojiField(title = name, emoji = emoji, onEmoji = { emoji = it }, extras = savedExtras)
                DayPickField(pick = dayPick, onPick = { dayPick = it }, repeat = smartRepeat, nominal = dueDate, today = LocalDate.now(), schedule = schedule)

                Text(
                    "Show in Tasks X days before due",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(top = 12.dp),
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SHOW_BEFORE_PRESETS.forEach { (label, value) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            FilterChip(
                                selected = !isCustomShowBefore && showDaysBefore == value,
                                onClick = { isCustomShowBefore = false; showDaysBefore = value },
                                label = { Text(label) },
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        FilterChip(
                            selected = isCustomShowBefore,
                            onClick = { isCustomShowBefore = true },
                            label = { Text("Custom") },
                        )
                    }
                }
                if (isCustomShowBefore) {
                    TextField(
                        value = customShowBeforeText,
                        onValueChange = { new -> customShowBeforeText = new.filter { it.isDigit() }.take(3) },
                        label = { Text("Days before") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.padding(top = 6.dp).width(140.dp),
                    )
                }

                Text("Reminder", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 12.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    REMINDER_PRESETS.forEach { (label, value) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            FilterChip(
                                selected = !isCustomReminder && reminderDaysBefore == value,
                                onClick = { isCustomReminder = false; reminderDaysBefore = value },
                                label = { Text(label) },
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        FilterChip(
                            selected = isCustomReminder,
                            onClick = { isCustomReminder = true },
                            label = { Text("Custom") },
                        )
                    }
                }
                if (isCustomReminder) {
                    TextField(
                        value = customReminderText,
                        onValueChange = { new -> customReminderText = new.filter { it.isDigit() }.take(3) },
                        label = { Text("Days before") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.padding(top = 6.dp).width(140.dp),
                    )
                }

                val reminderActive = if (isCustomReminder) customReminderText.isNotBlank() else reminderDaysBefore != null
                if (reminderActive) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    ) {
                        Text("Set a reminder time")
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Switch(checked = hasReminderTime, onCheckedChange = { hasReminderTime = it })
                        }
                    }
                    if (hasReminderTime) {
                        TimePicker(state = reminderTimePickerState, modifier = Modifier.padding(top = 4.dp))
                    }
                }

                TextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes") },
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                ) {
                    Text("Active")
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Switch(checked = isActive, onCheckedChange = { isActive = it })
                    }
                }

                if (initialTask != null && onMarkDone != null) MarkDoneField(today = LocalDate.now(), onMarkDone = onMarkDone)
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (onDelete != null) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        TextButton(onClick = onDelete) { Text("Delete") }
                    }
                } else {
                    Column {}
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        TextButton(onClick = onDismiss) { Text("Cancel") }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Button(
                            onClick = {
                                if (name.isNotBlank()) {
                                    val interval = repeatIntervalText.toIntOrNull()?.coerceAtLeast(1) ?: 1
                                    val finalReminderDaysBefore = if (isCustomReminder) {
                                        customReminderText.toIntOrNull()?.coerceAtLeast(0)
                                    } else {
                                        reminderDaysBefore
                                    }
                                    val finalShowDaysBefore = if (isCustomShowBefore) {
                                        customShowBeforeText.toIntOrNull()?.coerceAtLeast(0) ?: DEFAULT_TASK_SHOW_DAYS_BEFORE
                                    } else {
                                        showDaysBefore
                                    }
                                    // The emoji and smart day go with the title (a rename carries the old ones across first); a repeat
                                    // too short, or a weekday-pinned one, can't take a smart day, so none is kept for it.
                                    val savedName = name.trim()
                                    extrasRepository.update { current ->
                                        current
                                            .let { if (initialTask != null) it.renamed(initialTask.name, savedName) else it }
                                            .withEmoji(savedName, emoji)
                                            .withDayPick(savedName, if (smartRepeat != null) dayPick else DayPick.ANY)
                                    }
                                    onSave(
                                        RecurringTask(
                                            id = initialTask?.id ?: 0,
                                            name = savedName,
                                            startDateEpochDay = startDate.toEpochDay(),
                                            nextDueDateEpochDay = dueDate.toEpochDay(),
                                            repeatInterval = interval,
                                            repeatUnit = repeatUnit,
                                            reminderDaysBefore = finalReminderDaysBefore,
                                            reminderTimeMinuteOfDay = if (hasReminderTime && finalReminderDaysBefore != null) {
                                                reminderTimePickerState.hour * 60 + reminderTimePickerState.minute
                                            } else {
                                                NO_TIME_MINUTE
                                            },
                                            notes = notes.trim(),
                                            lastCompletedDateEpochDay = initialTask?.lastCompletedDateEpochDay,
                                            isActive = isActive,
                                            preferredWeekday = preferredWeekday,
                                            showDaysBefore = finalShowDaysBefore,
                                        ),
                                    )
                                }
                            },
                        ) { Text("Save") }
                    }
                }
            }
            }
        }
    }

    if (showStartDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = startDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showStartDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            startDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        showStartDatePicker = false
                    },
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showStartDatePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showDueDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = dueDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDueDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            dueDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        showDueDatePicker = false
                    },
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDueDatePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

/** [from] if it's already the target weekday, otherwise the next date after it that is — so
 * picking "Monday" snaps the due date forward to the nearest Monday instead of requiring the user
 * to hunt for one in the date picker themselves. */
private fun nextOrSameWeekday(from: LocalDate, target: DayOfWeek): LocalDate {
    var date = from
    while (date.dayOfWeek != target) date = date.plusDays(1)
    return date
}

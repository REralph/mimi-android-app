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
import com.example.a2.data.CalendarEvent
import com.example.a2.data.CalendarExtrasRepository
import com.example.a2.data.DayPick
import com.example.a2.data.NO_TIME_MINUTE
import com.example.a2.data.Repeat
import com.example.a2.data.smartRepeat
import com.example.a2.ui.theme.DevId
import com.example.a2.ui.theme.GlassSurface
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** Presets covering the two worked examples in the spec (every 2 weeks, weekly) plus the
 * obvious neighbours — see EventDialog's doc comment for why there's no free-form custom value. */
private val REPEAT_PRESETS = listOf(
    "None" to null,
    "Weekly" to 7,
    "Every 2 weeks" to 14,
    "Every 4 weeks" to 28,
)

private val REMINDER_PRESETS = listOf(
    "None" to null,
    "Same day" to 0,
    "1 day" to 1,
    "2 days" to 2,
    "3 days" to 3,
    "4 days" to 4,
    "1 week" to 7,
)

/** Presets for "how far ahead should I see this event in Upcoming?" — null is the default
 * ([DEFAULT_EVENT_SHOW_DAYS_BEFORE], 30 days), deliberately a separate setting from a recurring
 * Task's own "show X days before due". */
private val SHOW_BEFORE_PRESETS = listOf(
    "Default (30 days)" to null,
    "1 week" to 7,
    "2 weeks" to 14,
    "2 months" to 60,
    "3 months" to 90,
)
private val SHOW_BEFORE_PRESET_VALUES = SHOW_BEFORE_PRESETS.map { it.second }.toSet()

/**
 * Add/edit form for events and recurring reminders (opened from the ＋ next to the Information
 * section's Today header, or by tapping an existing event in Today/Upcoming Events) — entirely
 * independent from the habit system, so nothing created here ever shows up as a Calendar habit
 * dot. Repeat and Reminder are fixed presets rather than free-form numeric input, since the two
 * worked examples (every 2 weeks / 4 days before, every 1 week / 3 days before) are both covered
 * by common choices and a preset list keeps this compact form quick to fill in.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventDialog(
    initialEvent: CalendarEvent?,
    defaultDate: LocalDate,
    onDismiss: () -> Unit,
    onSave: (CalendarEvent) -> Unit,
    onDelete: (() -> Unit)?,
    /** Says the event being edited was done on a day (today or earlier): shown only when editing and given. */
    onMarkDone: ((LocalDate) -> Unit)? = null,
) {
    var title by remember { mutableStateOf(initialEvent?.title ?: "") }
    var description by remember { mutableStateOf(initialEvent?.description ?: "") }
    var date by remember { mutableStateOf(initialEvent?.let { LocalDate.ofEpochDay(it.dateEpochDay) } ?: defaultDate) }
    var showDatePicker by remember { mutableStateOf(false) }

    val initialMinute = initialEvent?.startMinuteOfDay ?: NO_TIME_MINUTE
    var hasTime by remember { mutableStateOf(initialMinute != NO_TIME_MINUTE) }
    val timePickerState = rememberTimePickerState(
        initialHour = if (initialMinute != NO_TIME_MINUTE) initialMinute / 60 else 9,
        initialMinute = if (initialMinute != NO_TIME_MINUTE) initialMinute % 60 else 0,
        is24Hour = true,
    )

    val initialEndMinute = initialEvent?.endMinuteOfDay ?: NO_TIME_MINUTE
    var hasEndTime by remember { mutableStateOf(initialEndMinute != NO_TIME_MINUTE) }
    val endTimePickerState = rememberTimePickerState(
        initialHour = if (initialEndMinute != NO_TIME_MINUTE) initialEndMinute / 60 else 10,
        initialMinute = if (initialEndMinute != NO_TIME_MINUTE) initialEndMinute % 60 else 0,
        is24Hour = true,
    )

    var repeatIntervalDays by remember { mutableStateOf(initialEvent?.repeatIntervalDays) }
    var reminderDaysBefore by remember { mutableStateOf(initialEvent?.reminderDaysBefore) }
    var isPaused by remember { mutableStateOf(initialEvent?.isRecurringPaused ?: false) }

    val initialShowBefore = initialEvent?.showDaysBefore
    var showDaysBefore by remember { mutableStateOf(initialShowBefore) }
    var isCustomShowBefore by remember { mutableStateOf(initialShowBefore != null && initialShowBefore !in SHOW_BEFORE_PRESET_VALUES) }
    var customShowBeforeText by remember { mutableStateOf(if (isCustomShowBefore) initialShowBefore.toString() else "") }

    // The emoji and the smart day are kept per title (CalendarExtras), not in the event row, so they follow the title round again.
    val context = LocalContext.current
    val extrasRepository = remember { CalendarExtrasRepository.getInstance(context) }
    val savedExtras by extrasRepository.extras.collectAsState()
    val schedule by rememberWorkSchedule()
    var emoji by remember { mutableStateOf(initialEvent?.let { savedExtras.emojiFor(it.title) }) }
    var dayPick by remember { mutableStateOf(initialEvent?.let { savedExtras.dayPickFor(it.title) } ?: DayPick.ANY) }
    // Only something repeating at least weekly can move to a day of its period (every 7, 14 or 28 days here).
    val smartDayRepeat = smartRepeat(repeatIntervalDays?.takeIf { it > 0 }?.let { Repeat(it, ChronoUnit.DAYS) })

    val dateFmt = remember { DateTimeFormatter.ofPattern("d MMMM yyyy") }

    Dialog(onDismissRequest = onDismiss) {
        GlassSurface(shape = RoundedCornerShape(20.dp), alpha = 0.92f) {
            Column(modifier = Modifier.padding(20.dp).fillMaxWidth()) {
            Text(
                if (initialEvent == null) "New event / reminder" else "Edit event / reminder",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(top = 8.dp)) {
                DevId("0.5", "Add Event")
                TextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Event name") },
                    modifier = Modifier.fillMaxWidth(),
                )
                TextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Notes") },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )

                Text("Date", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 12.dp))
                TextButton(onClick = { showDatePicker = true }, modifier = Modifier.padding(0.dp)) {
                    Text(date.format(dateFmt))
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                ) {
                    Text("Set a start time")
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Switch(checked = hasTime, onCheckedChange = { hasTime = it; if (!it) hasEndTime = false })
                    }
                }
                if (hasTime) {
                    TimePicker(state = timePickerState, modifier = Modifier.padding(top = 4.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    ) {
                        Text("Set an end time")
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Switch(checked = hasEndTime, onCheckedChange = { hasEndTime = it })
                        }
                    }
                    if (hasEndTime) {
                        TimePicker(state = endTimePickerState, modifier = Modifier.padding(top = 4.dp))
                    }
                }

                Text("Repeat", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 12.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    REPEAT_PRESETS.forEach { (label, value) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            FilterChip(
                                selected = repeatIntervalDays == value,
                                onClick = { repeatIntervalDays = value },
                                label = { Text(label) },
                            )
                        }
                    }
                }

                EmojiField(title = title, emoji = emoji, onEmoji = { emoji = it }, extras = savedExtras)
                DayPickField(pick = dayPick, onPick = { dayPick = it }, repeat = smartDayRepeat, nominal = date, today = LocalDate.now(), schedule = schedule)

                Text("Show in Tasks — how far ahead", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 12.dp))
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

                Text("Reminder before event", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 12.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    REMINDER_PRESETS.forEach { (label, value) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            FilterChip(
                                selected = reminderDaysBefore == value,
                                onClick = { reminderDaysBefore = value },
                                label = { Text(label) },
                            )
                        }
                    }
                }

                if (initialEvent != null && repeatIntervalDays != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    ) {
                        Text("Pause recurring reminders")
                        Switch(checked = isPaused, onCheckedChange = { isPaused = it })
                    }
                }

                if (initialEvent != null && onMarkDone != null) MarkDoneField(today = LocalDate.now(), onMarkDone = onMarkDone)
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
                                if (title.isNotBlank()) {
                                    val finalShowDaysBefore = if (isCustomShowBefore) {
                                        customShowBeforeText.toIntOrNull()?.coerceAtLeast(0)
                                    } else {
                                        showDaysBefore
                                    }
                                    // The emoji and smart day go with the title (a rename carries the old ones across first); a repeat
                                    // too short can't take a smart day, so none is kept for it.
                                    val savedTitle = title.trim()
                                    extrasRepository.update { current ->
                                        current
                                            .let { if (initialEvent != null) it.renamed(initialEvent.title, savedTitle) else it }
                                            .withEmoji(savedTitle, emoji)
                                            .withDayPick(savedTitle, if (smartDayRepeat != null) dayPick else DayPick.ANY)
                                    }
                                    onSave(
                                        CalendarEvent(
                                            id = initialEvent?.id ?: 0,
                                            title = savedTitle,
                                            description = description.trim(),
                                            dateEpochDay = date.toEpochDay(),
                                            startMinuteOfDay = if (hasTime) timePickerState.hour * 60 + timePickerState.minute else NO_TIME_MINUTE,
                                            endMinuteOfDay = if (hasTime && hasEndTime) {
                                                endTimePickerState.hour * 60 + endTimePickerState.minute
                                            } else {
                                                NO_TIME_MINUTE
                                            },
                                            reminderEnabled = reminderDaysBefore != null,
                                            repeatIntervalDays = repeatIntervalDays,
                                            reminderDaysBefore = reminderDaysBefore,
                                            isRecurringPaused = isPaused,
                                            completed = initialEvent?.completed ?: false,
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

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        showDatePicker = false
                    },
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

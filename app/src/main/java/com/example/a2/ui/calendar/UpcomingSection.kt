package com.example.a2.ui.calendar

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.a2.data.CalendarExtras
import com.example.a2.data.NO_TIME_MINUTE
import com.example.a2.data.RecurringTask
import com.example.a2.data.RepeatUnit
import com.example.a2.ui.theme.DevId
import com.example.a2.ui.theme.GlassSurface
import com.example.a2.ui.theme.refId
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val historyDateFmt = DateTimeFormatter.ofPattern("d MMM yyyy")

/**
 * The To do box (page 0.3, DevId 0.14; it was called "Upcoming", then "Tasks"; since 2026-12-01 it is the whole width of the page, the Skin care box under it) — Tasks and Events merged into one chronological "what do I need to do or what's coming up" list (see
 * [UpcomingItem]/[visibleUpcomingItems]) that reads as a compact list: the emoji, the title with how far off it is under it, and a tick (see [TasksHalf]). The "+" beside the title opens a small Event/Task choice
 * (reusing the existing creation dialogs — nothing new is created here). Since 2026-11-27 it has no History drop-down, no "Manage Tasks" button and no Calendar History button: a task or event is changed by pressing
 * its row, and what has been done is on the Vitality card.
 */
@Composable
internal fun UpcomingSection(
    items: List<UpcomingItem>,
    today: LocalDate,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onAddEvent: () -> Unit,
    onAddTask: () -> Unit,
    onItemClick: (UpcomingItem) -> Unit,
    onComplete: (UpcomingItem) -> Unit,
    extras: CalendarExtras = CalendarExtras(),
    doneDay: LocalDate = today,
    modifier: Modifier = Modifier,
    // The pencil at the right of the heading (which things keep reminding and from how many days), and the bottom row: the repeating things as emoji to press, and a + for an event.
    onEditReminders: (() -> Unit)? = null,
    chores: List<JournalChoreView> = emptyList(),
    onChore: (String) -> Unit = {},
    onAddEventBottom: (() -> Unit)? = null,
) {
    var showAddChooser by remember { mutableStateOf(false) }
    val rows = items.map { item ->
        // No date: how far off it is, in words, and — for something that repeats — dim until its day is near (see UpcomingLook.kt). Judged by the day it is SHOWN on.
        val look = upcomingLook(item, today)
        val time = (item as? UpcomingItem.EventItem)?.let { timeRangeLabelFor(it.event.startMinuteOfDay, it.event.endMinuteOfDay) }
        TaskRowView(item.id, rowEmoji(item.title, extras), item.title, time, look.label, look.overdue, look.strength)
    }
    Column(modifier = modifier) {
        DevId("0.14", "Tasks")
        TasksHalf(
            rows = rows,
            // A tick records the day selected on the Calendar (see completionDay): say so when that isn't today, so it is never a surprise.
            doneNote = if (doneDay != today && items.isNotEmpty()) "Ticking marks it done on ${doneDay.format(historyDateFmt)}." else null,
            expanded = expanded,
            onToggleExpanded = onToggleExpanded,
            onAdd = { showAddChooser = true },
            onRowClick = { key -> items.firstOrNull { it.id == key }?.let(onItemClick) },
            onTick = { key -> items.firstOrNull { it.id == key }?.let(onComplete) },
            onEdit = onEditReminders,
            chores = chores,
            onChore = onChore,
            onAddEvent = onAddEventBottom,
        )
    }

    if (showAddChooser) {
        AddChooserDialog(
            onDismiss = { showAddChooser = false },
            onEvent = { showAddChooser = false; onAddEvent() },
            onTask = { showAddChooser = false; onAddTask() },
        )
    }
}

/** The small "Add → Event / Task" choice behind the header's "+" — it only routes to the existing
 * Event/Task creation dialogs (EventDialog/TaskDialog), it isn't a creation flow of its own. */
@Composable
private fun AddChooserDialog(onDismiss: () -> Unit, onEvent: () -> Unit, onTask: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        GlassSurface(shape = RoundedCornerShape(20.dp), alpha = 0.92f) {
            Column(modifier = Modifier.padding(16.dp).fillMaxWidth()) {
                DevId("0.20", "Add Item")
                Text("Add", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                TextButton(onClick = onEvent, modifier = Modifier.fillMaxWidth().padding(top = 4.dp).refId("0.20.1")) { Text("Event") }
                TextButton(onClick = onTask, modifier = Modifier.fillMaxWidth().refId("0.20.2")) { Text("Task") }
            }
        }
    }
}

private fun timeRangeLabelFor(startMinuteOfDay: Int, endMinuteOfDay: Int): String? {
    if (startMinuteOfDay == NO_TIME_MINUTE) return null
    fun fmt(m: Int) = "%02d:%02d".format(m / 60, m % 60)
    return if (endMinuteOfDay == NO_TIME_MINUTE) fmt(startMinuteOfDay) else "${fmt(startMinuteOfDay)}–${fmt(endMinuteOfDay)}"
}

/** The weekday name for a weekly task with an explicit anchor (see
 * [RecurringTask.preferredWeekday]) — otherwise the generic "Every N days/weeks/months/years", or
 * "One-time" for a [RepeatUnit.NONE] task. */
internal fun scheduleLabel(task: RecurringTask): String {
    val weekday = task.preferredWeekday
    return if (task.repeatUnit == RepeatUnit.WEEKS && weekday != null) {
        DayOfWeek.of(weekday).getDisplayName(TextStyle.FULL, Locale.getDefault())
    } else {
        repeatLabel(task.repeatInterval, task.repeatUnit)
    }
}

internal fun repeatLabel(interval: Int, unit: RepeatUnit): String {
    val unitLabel = when (unit) {
        RepeatUnit.NONE -> return "One-time"
        RepeatUnit.DAYS -> "day"
        RepeatUnit.WEEKS -> "week"
        RepeatUnit.MONTHS -> "month"
        RepeatUnit.YEARS -> "year"
    }
    return if (interval == 1) "Every $unitLabel" else "Every $interval ${unitLabel}s"
}

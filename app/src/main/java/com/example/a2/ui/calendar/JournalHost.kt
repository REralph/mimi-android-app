package com.example.a2.ui.calendar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.example.a2.data.CalendarExtras
import com.example.a2.data.CustomHabit
import com.example.a2.ui.theme.DevId
import com.example.a2.vitality.ChoreDone
import com.example.a2.vitality.ScoredHabit
import com.example.a2.vitality.VitalityRepository
import com.example.a2.vitality.chorePointsNow
import com.example.a2.vitality.facts
import com.example.a2.vitality.habitPoints
import com.example.a2.vitality.habitPointsOn
import com.example.a2.vitality.isRecurring
import com.example.a2.vitality.titleKeyOf
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val journalDayFmt = DateTimeFormatter.ofPattern("EEE d MMM")

/** What the Journal calls the day it is for: "TODAY", else "Sat 28 Nov". */
internal fun journalDayLabel(selected: LocalDate, today: LocalDate): String = if (selected == today) "TODAY" else selected.format(journalDayFmt)

/**
 * The Journal drop-down (DevId 0.35, 2026-11-27) — what the little "Log Habit / Add Event" pop-up that opened when a date was pressed has become, done the way the desktop's Journal card is: under "Journal" the
 * habits (press one to log it on the day picked on the month, again to take that back — the figure under it is what it is worth THAT day, bigger the more often it was done in the week before, a minus for a bad one) and
 * the repeating things (press one to say it is done on that day, today when the day is still to come). [recurring] is every repeating task and event (each title once, the soonest due first), [history] what has been ticked off.
 * An event is added from the "+" of the Tasks.
 */
@Composable
fun JournalDropdown(
    today: LocalDate,
    selected: LocalDate,
    open: Boolean,
    onToggle: () -> Unit,
    habits: List<CustomHabit>,
    loggedOnSelected: Set<Long>,
    recordedDates: Map<Long, List<LocalDate>>,
    onHabit: (CustomHabit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val settings by remember { VitalityRepository.getInstance(context) }.state.collectAsState()
    val facts = remember(habits) { habits.facts() }

    val habitViews = habits.map { habit ->
        val points = if (habit.isStreakHabit) null else {
            val usual = settings.habitPoints(facts.first { it.id == habit.id }, facts)
            habitPointsOn(ScoredHabit(habit.id, "${habit.emoji} ${habit.name}", usual), selected, recordedDates[habit.id].orEmpty())
        }
        JournalHabitView(habit.id, habit.emoji, Color(habit.colorArgb), habit.id in loggedOnSelected, points)
    }

    DevId("0.35", "Journal")
    JournalSection(
        open = open,
        onToggle = onToggle,
        dayLabel = journalDayLabel(selected, today),
        isToday = selected == today,
        habits = habitViews,
        onHabit = { id -> habits.firstOrNull { it.id == id }?.let(onHabit) },
        modifier = modifier,
    )
}

/**
 * The repeating things as buttons for the To do box's bottom row (2026-12-01; they were in the Journal, where they were a copy of what the To do list already has): each one's emoji, whether it was done on the day the
 * tick goes to ([selected], today when that is still to come), what doing it is worth and how far off it is. [recurring] is every repeating task and event (each title once, the soonest due first), [history] what has been ticked off.
 */
internal fun choreViewsFor(today: LocalDate, selected: LocalDate, recurring: List<UpcomingItem>, history: List<UpcomingHistoryEntry>, extras: CalendarExtras): List<JournalChoreView> {
    val doneDay = completionDay(selected, today)
    val choreHistory = history.filter { it.isRecurring() }.groupBy { titleKeyOf(it.title) }.mapValues { (_, entries) -> entries.map { ChoreDone(it.title, it.dueDate, it.completedDate) } }
    return recurring.map { item ->
        val key = titleKeyOf(item.title)
        val done = history.any { it.completedDate == doneDay && titleKeyOf(it.title) == key }
        JournalChoreView(
            key = item.id,
            emoji = rowEmoji(item.title, extras) ?: "🔁",
            title = item.title,
            done = done,
            points = if (done) null else chorePointsNow(choreHistory[key].orEmpty(), doneDay, item.date),
            label = dueLabel(item.shownDate, today),
        )
    }
}

package com.example.a2.ui.calendar

import com.example.a2.data.CalendarEvent
import com.example.a2.data.CalendarExtras
import com.example.a2.data.DayPick
import com.example.a2.data.RecurringTask
import com.example.a2.data.Repeat
import com.example.a2.data.WorkSchedule
import com.example.a2.data.isProjectedOccurrence
import com.example.a2.data.isSmartProjected
import com.example.a2.data.repeatOf
import com.example.a2.data.shownDate
import com.example.a2.data.smartRepeatOf
import java.time.LocalDate
import java.time.YearMonth

// The emoji on the Calendar's days: one for each task or event that falls on the day — shaded while it is still to do, in full colour on
// the day it was done. Worked out from the phone's own tasks, events and completion history (never stored), the way the desktop app draws
// the same days. Plain functions of plain values, unit-tested.

// (DayEmoji, SHADED_EMOJI_ALPHA, MAX_CELL_EMOJI and cellEmojiLine — what a cell draws — are in DayCellBody.kt, which has no Android classes.)

/**
 * The emoji on [date]:
 *  - an event or task that falls on it — on its date, or, for a repeating one with a smart day, the day of that kind in its period — or a
 *    later occurrence of a repeating one (stepped from the date it is due; once something is completed its due date moves on to a
 *    step after the day it was done, so the shadows follow it), shown only for days after [today];
 *  - something completed that day ([completions] are the phone's own history), in full colour.
 * A title with no emoji (chosen, or typed into it) adds none. Events first, then tasks, then what was done.
 */
fun emojisOnDay(
    date: LocalDate,
    today: LocalDate,
    tasks: List<RecurringTask>,
    events: List<CalendarEvent>,
    completions: List<UpcomingHistoryEntry>,
    extras: CalendarExtras,
    schedule: WorkSchedule,
): List<DayEmoji> {
    val out = ArrayList<DayEmoji>()
    fun add(title: String, done: Boolean) = extras.displayFor(title).forEach { out += DayEmoji(it, done) }

    fun falls(title: String, due: LocalDate, repeat: Repeat?, smart: Repeat?): Boolean {
        val pick = extras.dayPickFor(title)
        if (shownDate(pick, due, smart, today, schedule).date == date) return true
        if (repeat == null) return false
        return if (pick != DayPick.ANY && smart != null) isSmartProjected(pick, due, smart, today, date, schedule)
        else isProjectedOccurrence(due, repeat, today, date)
    }

    events.forEach { e -> if (falls(e.title, LocalDate.ofEpochDay(e.dateEpochDay), repeatOf(e), smartRepeatOf(e))) add(e.title, false) }
    tasks.forEach { t -> if (falls(t.name, LocalDate.ofEpochDay(t.nextDueDateEpochDay), repeatOf(t), smartRepeatOf(t))) add(t.name, false) }
    completions.filter { it.completedDate == date }.forEach { add(it.title, true) }
    return out
}

/** [emojisOnDay] for every day from [first] to [last] (both included) that has any — the weeks on show on the scrolling grid reach across several months. */
fun emojisInRange(
    first: LocalDate,
    last: LocalDate,
    today: LocalDate,
    tasks: List<RecurringTask>,
    events: List<CalendarEvent>,
    completions: List<UpcomingHistoryEntry>,
    extras: CalendarExtras,
    schedule: WorkSchedule,
): Map<LocalDate, List<DayEmoji>> {
    val out = LinkedHashMap<LocalDate, List<DayEmoji>>()
    var date = first
    while (!date.isAfter(last)) {
        emojisOnDay(date, today, tasks, events, completions, extras, schedule).takeIf { it.isNotEmpty() }?.let { out[date] = it }
        date = date.plusDays(1)
    }
    return out
}

/** [emojisOnDay] for every day of [month] that has any. */
fun emojisInMonth(
    month: YearMonth,
    today: LocalDate,
    tasks: List<RecurringTask>,
    events: List<CalendarEvent>,
    completions: List<UpcomingHistoryEntry>,
    extras: CalendarExtras,
    schedule: WorkSchedule,
): Map<LocalDate, List<DayEmoji>> = emojisInRange(month.atDay(1), month.atEndOfMonth(), today, tasks, events, completions, extras, schedule)

/** The emoji to show before a task or event's title in a list: the chosen/typed ones, joined, or null if it has none. */
fun rowEmoji(title: String, extras: CalendarExtras): String? = extras.displayFor(title).takeIf { it.isNotEmpty() }?.take(2)?.joinToString("")

/**
 * The day a tick in the Tasks list records: the day selected on the Calendar, or today when that day is still to come — so ticking
 * while an earlier day is selected says it was done on THAT day (the desktop app's rule), and a repeat is counted from it.
 */
fun completionDay(selected: LocalDate, today: LocalDate): LocalDate = if (selected.isAfter(today)) today else selected

/**
 * Why [date] can't be the day something was done, or null if it can: a day that hasn't come yet hasn't had anything done on it.
 * (Any earlier day can — the day it was really done, when it was forgotten.)
 */
fun completionDayProblem(date: LocalDate, today: LocalDate): String? =
    if (date.isAfter(today)) "That day hasn't come yet." else null

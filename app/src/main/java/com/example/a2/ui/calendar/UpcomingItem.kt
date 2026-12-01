package com.example.a2.ui.calendar

import com.example.a2.data.CalendarEvent
import com.example.a2.data.CalendarEventCompletionWithEvent
import com.example.a2.data.CalendarExtras
import com.example.a2.data.RecurringTask
import com.example.a2.data.RepeatUnit
import com.example.a2.data.RecurringTaskCompletionWithTask
import com.example.a2.data.WorkSchedule
import com.example.a2.data.shownDate
import com.example.a2.data.smartRepeatOf
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * One row in the combined Upcoming section (page 0.3) — a presentation-layer union of a
 * [RecurringTask] occurrence and a [CalendarEvent] occurrence, never a new stored entity: Tasks and
 * Events keep their own separate tables/completion history exactly as before (see
 * [visibleUpcomingItems]/[upcomingHistory]), this is purely "the same combined list and interaction
 * layer" the redesign spec asks for. [id] is a stable, type-prefixed key for LazyColumn/Compose
 * `key = ` stability across recompositions (task and event primary keys aren't unique from each
 * other, so a bare `Long` id would collide between the two).
 */
sealed class UpcomingItem {
    abstract val id: String

    /** The real date it is due: what the database and the desktop link hold. Never moved by a smart day. */
    abstract val date: LocalDate
    abstract val title: String

    /**
     * The day this phone SHOWS it on — [date], or, for a repeating one with a smart day (a day off, the day before work…), the day of
     * that kind in its period (see [shownDate]). The list is ordered, windowed and dated by this. The due date and the reminder stay on [date].
     */
    abstract val shownDate: LocalDate

    /** Whether it comes round again (a repeating task, an event that repeats and isn't paused): such a thing is listed only near its date, a one-off is always listed. */
    abstract val recurring: Boolean

    data class TaskItem(val task: RecurringTask, val shown: LocalDate? = null) : UpcomingItem() {
        override val recurring get() = task.repeatUnit != RepeatUnit.NONE
        override val id get() = "task-${task.id}"
        override val date: LocalDate get() = LocalDate.ofEpochDay(task.nextDueDateEpochDay)
        override val shownDate: LocalDate get() = shown ?: date
        override val title get() = task.name
    }

    data class EventItem(val event: CalendarEvent, val shown: LocalDate? = null) : UpcomingItem() {
        override val recurring get() = event.repeatIntervalDays != null && !event.isRecurringPaused
        override val id get() = "event-${event.id}"
        override val date: LocalDate get() = LocalDate.ofEpochDay(event.dateEpochDay)
        override val shownDate: LocalDate get() = shown ?: date
        override val title get() = event.title
    }
}

/** What places repeating things on smart days: the day chosen per title and when the user works. */
class SmartDayContext(val extras: CalendarExtras, val schedule: WorkSchedule)

/** How far ahead an Event shows up in Upcoming when it has no window of its own — "how far ahead
 * should I see this event?" (page 0.14). Deliberately far larger than [DEFAULT_TASK_SHOW_DAYS_BEFORE]:
 * an appointment/service you want an early heads-up about is a different thing from a repeating
 * chore, which should only surface close to when it's actually due. */
const val DEFAULT_EVENT_SHOW_DAYS_BEFORE = 30

/** How many days before its due date a Task shows up in Upcoming when it hasn't been given a window
 * of its own — every task can override this individually ("Show on Upcoming X days before due"),
 * this is only what an unconfigured one falls back to. Never the Event window: a recurring task
 * must not appear a month ahead. */
const val DEFAULT_TASK_SHOW_DAYS_BEFORE = 3

/**
 * The active Upcoming list: every enabled task and every not-yet-completed event, merged into one
 * chronological stream (page 0.3's "do not separate Tasks from Events" rule), each filtered by its
 * own visibility window — a Task's [RecurringTask.showDaysBefore] (falling back to
 * [DEFAULT_TASK_SHOW_DAYS_BEFORE]) or an Event's [CalendarEvent.showDaysBefore] (falling back to
 * [DEFAULT_EVENT_SHOW_DAYS_BEFORE]). Two separate concepts, deliberately never shared. An item
 * that's already due today or overdue always shows regardless of its window; the window only ever
 * hides something that's still genuinely in the future.
 *
 * [completedTodayKeys] (see [UpcomingHistoryEntry.itemKey]) are items completed today: completing
 * an occurrence must make it vanish immediately, and its just-computed *next* occurrence must not
 * pop straight back in — even when that next occurrence already falls inside its window (e.g. a
 * 14-day window on a 7-day task) — so those wait until tomorrow at the earliest. Sorted by
 * [UpcomingItem.date] (ties broken by title so the order is stable rather than query-dependent).
 */
fun visibleUpcomingItems(
    tasks: List<RecurringTask>,
    events: List<CalendarEvent>,
    today: LocalDate,
    completedTodayKeys: Set<String> = emptySet(),
    smart: SmartDayContext? = null,
    leadStyle: Boolean = false,
): List<UpcomingItem> {
    fun isVisible(date: LocalDate, windowDays: Int): Boolean {
        val daysUntil = ChronoUnit.DAYS.between(today, date)
        return daysUntil <= 0 || daysUntil <= windowDays
    }

    // With [leadStyle] (the phone's own Tasks list, since 2026-11-26, as on the desktop) something that doesn't repeat is always listed, and something that repeats is listed from its own lead — the window
    // it was given, else the default for its title (the haircut 4 days, the water change 3, the bed sheets 2, anything else 3). Without it (the desktop link) the windows are the old ones.
    fun isListed(item: UpcomingItem, ownWindow: Int?, oldDefault: Int): Boolean = when {
        !leadStyle -> isVisible(item.shownDate, ownWindow ?: oldDefault)
        // An event that doesn't repeat shows from about two and a half weeks ahead (its own window when it was given one), dim at first and full from a week before (2026-12-01).
        !item.recurring -> item !is UpcomingItem.EventItem || isVisible(item.shownDate, ownWindow ?: EVENT_SHOW_DAYS)
        else -> isVisible(item.shownDate, ownWindow ?: defaultLeadDays(item.title))
    }

    // With [smart] (the phone's own screens) a repeating one is shown on its smart day; without it (the desktop link) every date is plain.
    fun taskItem(task: RecurringTask): UpcomingItem.TaskItem {
        val due = LocalDate.ofEpochDay(task.nextDueDateEpochDay)
        val shown = smart?.let { shownDate(it.extras.dayPickFor(task.name), due, smartRepeatOf(task), today, it.schedule).date }
        return UpcomingItem.TaskItem(task, shown?.takeIf { it != due })
    }

    fun eventItem(event: CalendarEvent): UpcomingItem.EventItem {
        val due = LocalDate.ofEpochDay(event.dateEpochDay)
        val shown = smart?.let { shownDate(it.extras.dayPickFor(event.title), due, smartRepeatOf(event), today, it.schedule).date }
        return UpcomingItem.EventItem(event, shown?.takeIf { it != due })
    }

    val taskItems = tasks
        .filter { "task-${it.id}" !in completedTodayKeys }
        .map { taskItem(it) }
        .filter { isListed(it, it.task.showDaysBefore, DEFAULT_TASK_SHOW_DAYS_BEFORE) }
    val eventItems = events
        .filter { "event-${it.id}" !in completedTodayKeys }
        .map { eventItem(it) }
        .filter { isListed(it, it.event.showDaysBefore, DEFAULT_EVENT_SHOW_DAYS_BEFORE) }

    return (taskItems + eventItems).sortedWith(compareBy({ it.shownDate }, { it.title }))
}

/**
 * Every thing that comes round again — each repeating task and each repeating event that isn't paused — one for each title, the soonest (by the day it is shown on) first: what the Journal's "Repeating" row lists,
 * so one can be ticked off at any time, not only when its lead has brought it into the Tasks list.
 */
fun recurringThings(
    tasks: List<RecurringTask>,
    events: List<CalendarEvent>,
    today: LocalDate,
    smart: SmartDayContext? = null,
): List<UpcomingItem> {
    val taskItems = tasks.map { task ->
        val due = LocalDate.ofEpochDay(task.nextDueDateEpochDay)
        val shown = smart?.let { shownDate(it.extras.dayPickFor(task.name), due, smartRepeatOf(task), today, it.schedule).date }
        UpcomingItem.TaskItem(task, shown?.takeIf { it != due })
    }
    val eventItems = events.map { event ->
        val due = LocalDate.ofEpochDay(event.dateEpochDay)
        val shown = smart?.let { shownDate(it.extras.dayPickFor(event.title), due, smartRepeatOf(event), today, it.schedule).date }
        UpcomingItem.EventItem(event, shown?.takeIf { it != due })
    }
    return (taskItems + eventItems)
        .filter { it.recurring }
        .sortedWith(compareBy({ it.shownDate }, { it.title }))
        .distinctBy { it.title.trim().lowercase() }
}

/** One row in the combined History list (page 0.3's collapsed "History ▾") — a task completion and
 * an event completion normalised to the same shape so they can be merged and sorted together,
 * newest first. [recurrenceLabel] is null for a one-time item. */
data class UpcomingHistoryEntry(
    val id: String,
    /** The [UpcomingItem.id] of the task/event this completion belongs to ("task-5"/"event-7") —
     * how [visibleUpcomingItems] knows what was completed today. */
    val itemKey: String,
    val title: String,
    val completedDate: LocalDate,
    val completedTimeMinuteOfDay: Int,
    val dueDate: LocalDate,
    val recurrenceLabel: String?,
)

/** Merges Task and Event completion history into one newest-first stream for the combined
 * History list — see [UpcomingHistoryEntry]. */
fun upcomingHistory(
    taskCompletions: List<RecurringTaskCompletionWithTask>,
    eventCompletions: List<CalendarEventCompletionWithEvent>,
): List<UpcomingHistoryEntry> {
    val fromTasks = taskCompletions.map { entry ->
        UpcomingHistoryEntry(
            id = "task-completion-${entry.completion.id}",
            itemKey = "task-${entry.task.id}",
            title = entry.task.name,
            completedDate = LocalDate.ofEpochDay(entry.completion.completedDateEpochDay),
            completedTimeMinuteOfDay = entry.completion.completedTimeMinuteOfDay,
            dueDate = LocalDate.ofEpochDay(entry.completion.dueDateEpochDay),
            recurrenceLabel = scheduleLabel(entry.task),
        )
    }
    val fromEvents = eventCompletions.map { entry ->
        UpcomingHistoryEntry(
            id = "event-completion-${entry.completion.id}",
            itemKey = "event-${entry.event.id}",
            title = entry.event.title,
            completedDate = LocalDate.ofEpochDay(entry.completion.completedDateEpochDay),
            completedTimeMinuteOfDay = entry.completion.completedTimeMinuteOfDay,
            dueDate = LocalDate.ofEpochDay(entry.completion.dueDateEpochDay),
            recurrenceLabel = entry.event.repeatIntervalDays?.let { "Every $it days" },
        )
    }
    return (fromTasks + fromEvents).sortedWith(compareByDescending<UpcomingHistoryEntry> { it.completedDate }.thenByDescending { it.id })
}

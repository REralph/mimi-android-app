package com.example.a2.link

import com.example.a2.data.CalendarEvent
import com.example.a2.data.CustomHabit
import com.example.a2.data.NO_TIME_MINUTE
import com.example.a2.data.RecurringTask
import com.example.a2.data.RepeatUnit
import java.time.LocalDate

// What the phone does with a habit, event or task the desktop asks for. The phone is the source of
// truth, so it — not the desktop — decides; these are plain functions of plain data (no database) so
// they are unit-tested on the development machine. Anything accepted is then written by the same
// repositories the phone's own screens use.

private val EARLIEST_DAY: Long = LocalDate.of(2000, 1, 1).toEpochDay()
private val LATEST_DAY: Long = LocalDate.of(2100, 12, 31).toEpochDay()
private const val MAX_TITLE = 200

private fun saneDay(epochDay: Long) = epochDay in EARLIEST_DAY..LATEST_DAY

sealed interface HabitEditDecision {
    /** Record or clear [habit] on the requested day. */
    data class Apply(val habit: CustomHabit, val logged: Boolean) : HabitEditDecision
    data class Refuse(val message: String) : HabitEditDecision
}

/**
 * [habits] must carry the phone's effective Streak designation (CustomHabitRepository applies it).
 * Streak is never recorded by hand — it is worked out from everything else — so it is refused here
 * exactly as the Log Habit panel never offers it.
 */
fun decideHabitEdit(habits: List<CustomHabit>, edit: LinkHabitEdit): HabitEditDecision {
    val habit = habits.firstOrNull { it.id == edit.habitId }
        ?: return HabitEditDecision.Refuse("That habit is no longer on the phone. Sync, then try again.")
    if (habit.isStreakHabit) {
        return HabitEditDecision.Refuse("${habit.name} is worked out automatically from your other habits, so it can't be recorded by hand.")
    }
    if (!saneDay(edit.dateEpochDay)) return HabitEditDecision.Refuse("That date is out of range.")
    return HabitEditDecision.Apply(habit, edit.logged)
}

sealed interface NewEventDecision {
    data class Accept(val event: CalendarEvent) : NewEventDecision
    data class Refuse(val message: String) : NewEventDecision
}

fun decideNewEvent(request: LinkEventCreate): NewEventDecision {
    val title = request.title.trim()
    if (title.isEmpty()) return NewEventDecision.Refuse("An event needs a title.")
    if (title.length > MAX_TITLE) return NewEventDecision.Refuse("That title is too long.")
    if (!saneDay(request.dateEpochDay)) return NewEventDecision.Refuse("That date is out of range.")
    if (request.startMinuteOfDay !in -1..1439) return NewEventDecision.Refuse("That time isn't valid.")
    val repeat = request.repeatIntervalDays
    if (repeat != null && repeat !in 1..3650) return NewEventDecision.Refuse("The repeat must be between 1 and 3650 days.")
    return NewEventDecision.Accept(
        CalendarEvent(
            title = title,
            dateEpochDay = request.dateEpochDay,
            startMinuteOfDay = request.startMinuteOfDay,
            repeatIntervalDays = repeat,
        ),
    )
}

sealed interface NewTaskDecision {
    data class Accept(val task: RecurringTask) : NewTaskDecision
    data class Refuse(val message: String) : NewTaskDecision
}

fun decideNewTask(request: LinkTaskCreate): NewTaskDecision {
    val name = request.name.trim()
    if (name.isEmpty()) return NewTaskDecision.Refuse("A task needs a name.")
    if (name.length > MAX_TITLE) return NewTaskDecision.Refuse("That name is too long.")
    if (!saneDay(request.dueEpochDay)) return NewTaskDecision.Refuse("That date is out of range.")
    val unit = RepeatUnit.entries.firstOrNull { it.name == request.repeatUnit }
        ?: return NewTaskDecision.Refuse("That repeat isn't valid.")
    val interval = if (unit == RepeatUnit.NONE) 1 else request.repeatInterval
    if (interval !in 1..999) return NewTaskDecision.Refuse("The repeat must be between 1 and 999.")
    return NewTaskDecision.Accept(
        RecurringTask(
            name = name,
            startDateEpochDay = request.dueEpochDay,
            nextDueDateEpochDay = request.dueEpochDay,
            repeatInterval = interval,
            repeatUnit = unit,
        ),
    )
}

// ---- changing or deleting an event or task the phone already holds ----

private const val GONE = "That %s is no longer on the phone. Sync, then try again."

/** What the phone says when the desktop's change is older than a change made on the phone itself. */
const val CHANGED_ON_PHONE_LATER = "The %s was changed on the phone after that change was made, so the phone's version was kept."

/**
 * Whether the phone's own copy was changed *after* the desktop made its change (so the later change, the phone's, wins). A desktop that
 * doesn't say when it made the change ([madeAtMillis] 0) is treated as making it now: it wins.
 */
fun phoneChangedLater(phoneStampMillis: Long, madeAtMillis: Long): Boolean = madeAtMillis > 0 && phoneStampMillis > madeAtMillis

sealed interface EventUpdateDecision {
    /** Replace the stored event with [event] (the same row, same id). */
    data class Accept(val event: CalendarEvent) : EventUpdateDecision
    data class Refuse(val message: String) : EventUpdateDecision
}

/**
 * [current] is the event stored under the request's id (null if there isn't one any more). The new title, date, time and repeat must
 * pass the same checks as a new event; everything else about the stored event — its reminder, show-ahead window, paused and
 * completed flags — is kept as it is, and a time that is cleared also clears its end time, as the phone's own event window does.
 */
fun decideEventUpdate(current: CalendarEvent?, request: LinkEventUpdate): EventUpdateDecision {
    if (current == null) return EventUpdateDecision.Refuse(GONE.format("event"))
    val checked = decideNewEvent(
        LinkEventCreate(request.title, request.dateEpochDay, request.startMinuteOfDay, if (request.keepRepeat) null else request.repeatIntervalDays),
    )
    val fresh = (checked as? NewEventDecision.Accept)?.event ?: return EventUpdateDecision.Refuse((checked as NewEventDecision.Refuse).message)
    return EventUpdateDecision.Accept(
        current.copy(
            title = fresh.title,
            dateEpochDay = fresh.dateEpochDay,
            startMinuteOfDay = fresh.startMinuteOfDay,
            endMinuteOfDay = if (fresh.startMinuteOfDay == NO_TIME_MINUTE) NO_TIME_MINUTE else current.endMinuteOfDay,
            repeatIntervalDays = if (request.keepRepeat) current.repeatIntervalDays else fresh.repeatIntervalDays,
        ),
    )
}

sealed interface EventDeleteDecision {
    data class Accept(val event: CalendarEvent) : EventDeleteDecision
    data class Refuse(val message: String) : EventDeleteDecision
}

fun decideEventDelete(current: CalendarEvent?): EventDeleteDecision =
    if (current == null) EventDeleteDecision.Refuse(GONE.format("event")) else EventDeleteDecision.Accept(current)

sealed interface TaskUpdateDecision {
    data class Accept(val task: RecurringTask) : TaskUpdateDecision
    data class Refuse(val message: String) : TaskUpdateDecision
}

/**
 * Same idea for a task: the new name, due date and repeat must pass the checks of a new task; its start date, reminder, notes,
 * history and show-ahead window are kept. A weekday the task is pinned to is kept only while it is still weekly and the new due
 * date falls on that weekday (otherwise the weekday would say something the dates don't).
 */
fun decideTaskUpdate(current: RecurringTask?, request: LinkTaskUpdate): TaskUpdateDecision {
    if (current == null) return TaskUpdateDecision.Refuse(GONE.format("task"))
    val checked = decideNewTask(
        if (request.keepRepeat) LinkTaskCreate(request.name, request.dueEpochDay, current.repeatInterval, current.repeatUnit.name)
        else LinkTaskCreate(request.name, request.dueEpochDay, request.repeatInterval, request.repeatUnit),
    )
    val fresh = (checked as? NewTaskDecision.Accept)?.task ?: return TaskUpdateDecision.Refuse((checked as NewTaskDecision.Refuse).message)
    val weekday = current.preferredWeekday?.takeIf {
        fresh.repeatUnit == RepeatUnit.WEEKS && LocalDate.ofEpochDay(fresh.nextDueDateEpochDay).dayOfWeek.value == it
    }
    return TaskUpdateDecision.Accept(
        current.copy(
            name = fresh.name,
            nextDueDateEpochDay = fresh.nextDueDateEpochDay,
            repeatInterval = fresh.repeatInterval,
            repeatUnit = fresh.repeatUnit,
            preferredWeekday = weekday,
        ),
    )
}

sealed interface TaskDeleteDecision {
    data class Accept(val task: RecurringTask) : TaskDeleteDecision
    data class Refuse(val message: String) : TaskDeleteDecision
}

fun decideTaskDelete(current: RecurringTask?): TaskDeleteDecision =
    if (current == null) TaskDeleteDecision.Refuse(GONE.format("task")) else TaskDeleteDecision.Accept(current)

package com.example.a2.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** [NONE] is a one-time task/event — no recurrence at all. Completing one (see
 * [RecurringTaskRepository.complete]) deactivates it instead of computing a next occurrence, since
 * there is none; the row (and its single completion) stays in the database exactly like a
 * deactivated recurring task, never deleted. */
enum class RepeatUnit { NONE, DAYS, WEEKS, MONTHS, YEARS }

/**
 * A recurring to-do (haircut, changing the fish tank water, ...) — entirely separate from
 * [CalendarEvent] and the custom-habit system (see CustomHabit.kt): completing one never writes a
 * Calendar habit dot or an event, and nothing here is read by the habit/event queries. Unlike a
 * recurring [CalendarEvent], [nextDueDateEpochDay] is never silently advanced by the passage of
 * time (contrast EventRepository.rollForwardRecurringEvents) — it only moves forward when the
 * user explicitly completes the current occurrence (see RecurringTaskRepository.complete), so an
 * overdue task stays visible and marked overdue instead of quietly disappearing into the future.
 */
@Entity(tableName = "recurring_tasks")
data class RecurringTask(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** The recurrence's anchor date (e.g. "the Monday this started on") — kept even though it
     * never changes after creation, purely as a record of when the task began. */
    val startDateEpochDay: Long,
    /** The occurrence currently outstanding. Editable directly (for manual rescheduling) and
     * advanced by [RecurringTaskRepository.complete] — see nextDueAfterCompletion() for how a new value is
     * calculated: counted from the day it was done, except a task pinned to a weekday, which keeps
     * stepping from its due date so it stays on that weekday. */
    val nextDueDateEpochDay: Long,
    val repeatInterval: Int,
    val repeatUnit: RepeatUnit,
    /** Days before [nextDueDateEpochDay] to fire the reminder notification; null means no
     * reminder — never enabled automatically, only when the user picks one in Add/Edit Task. */
    val reminderDaysBefore: Int? = null,
    /** Optional specific time of day for the reminder; [NO_TIME_MINUTE] means a default morning
     * time, mirroring [CalendarEvent.startMinuteOfDay]. */
    val reminderTimeMinuteOfDay: Int = NO_TIME_MINUTE,
    val notes: String = "",
    val lastCompletedDateEpochDay: Long? = null,
    /** False once the task is disabled (see RecurringTaskRepository.setActive) — a soft delete so
     * [RecurringTaskCompletion] history for this task is never orphaned. Inactive tasks are
     * excluded from RecurringTaskDao.activeTasks (so they stop appearing in the Tasks card) but
     * still show in Manage Tasks, with everything intact, ready to re-enable at any time. */
    val isActive: Boolean = true,
    /** ISO day-of-week (1=Monday..7=Sunday), set only for a [RepeatUnit.WEEKS] schedule that's
     * meant to land on a specific weekday every time (e.g. "every Monday"). Purely a display/
     * input-convenience anchor — [nextOccurrence] already keeps a weekly schedule's weekday fixed
     * on its own (advancing a date by whole weeks always lands on the same weekday, so completing
     * a bit early or late never drifts it), this field just makes that intent explicit rather than
     * implicit in whatever date the task happened to start on. Null for non-weekly schedules. */
    val preferredWeekday: Int? = null,
    /** "Show on Upcoming X days before due" — how many days before [nextDueDateEpochDay] this task
     * starts appearing in the combined Upcoming section. Configured per task; null (a task that
     * was never given one) falls back to DEFAULT_TASK_SHOW_DAYS_BEFORE, never to "always show" and
     * never to the much larger Event window. Purely a visibility window: it never changes the due
     * date itself, and an already-overdue task always shows regardless of this setting — see
     * [visibleUpcomingItems] in UpcomingItem.kt. */
    val showDaysBefore: Int? = null,
)

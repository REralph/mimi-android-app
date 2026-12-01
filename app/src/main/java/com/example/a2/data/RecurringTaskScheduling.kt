package com.example.a2.data

import java.time.LocalDate

/**
 * Steps [currentDue] forward by [interval] [unit]s, repeating (rather than a single step) until
 * the result lands strictly after [after] — so completing a task that's been overdue for several
 * cycles doesn't leave it immediately overdue again. Stepping from the existing due date each time
 * (not from [after]) keeps the recurrence anchored to its original pattern — e.g. always the 1st
 * of the month, or always a Monday for a 7-day-multiple interval — regardless of exactly when it's
 * completed.
 */
fun nextOccurrence(currentDue: LocalDate, after: LocalDate, interval: Int, unit: RepeatUnit): LocalDate {
    var next = currentDue
    do {
        next = next.plusInterval(interval, unit)
    } while (!next.isAfter(after))
    return next
}

/**
 * When a repeating task is next due once its current occurrence has been completed on [completionDate]: [RecurringTask.repeatInterval]
 * [RecurringTask.repeatUnit]s after the day it was DONE — early, late or on time — so a bed cover changed on the 8th and repeating every 6
 * days is next due on the 14th, whatever date it had been due. (The desktop app counts its repeats the same way once something is ticked
 * off there.) The exception is a task pinned to a weekday ([RecurringTask.preferredWeekday], "every Monday"): it has to keep landing on
 * that weekday, so it still steps from its due date ([nextOccurrence]).
 */
fun nextDueAfterCompletion(task: RecurringTask, completionDate: LocalDate): LocalDate =
    if (task.preferredWeekday != null) {
        nextOccurrence(LocalDate.ofEpochDay(task.nextDueDateEpochDay), completionDate, task.repeatInterval, task.repeatUnit)
    } else {
        completionDate.plusInterval(task.repeatInterval, task.repeatUnit)
    }

/**
 * The day a repeating event (one that repeats every [intervalDays] days) is next on once its current occurrence has been completed on
 * [completionDay] (an epoch day): [intervalDays] after the day it was done, not stepped on from the date it had — a haircut every 14 days
 * had on the 4th is next on the 18th. The passage of time alone still moves an event that was never completed on by its own steps
 * (see EventRepository.rollForwardRecurringEvents).
 */
fun nextEventDayAfterCompletion(completionDay: Long, intervalDays: Int): Long = completionDay + intervalDays

private fun LocalDate.plusInterval(interval: Int, unit: RepeatUnit): LocalDate = when (unit) {
    RepeatUnit.NONE -> this // never actually reached — a one-time task is deactivated on completion instead, see RecurringTaskRepository.complete
    RepeatUnit.DAYS -> plusDays(interval.toLong())
    RepeatUnit.WEEKS -> plusWeeks(interval.toLong())
    RepeatUnit.MONTHS -> plusMonths(interval.toLong())
    RepeatUnit.YEARS -> plusYears(interval.toLong())
}

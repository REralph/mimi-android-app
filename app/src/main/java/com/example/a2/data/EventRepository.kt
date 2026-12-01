package com.example.a2.data

import android.content.Context
import com.example.a2.link.LinkChangeLog
import com.example.a2.reminder.ReminderScheduler
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import kotlinx.coroutines.flow.Flow

class EventRepository(private val context: Context, private val dao: EventDao) {

    fun eventDatesInMonth(firstDay: LocalDate, lastDay: LocalDate): Flow<List<Long>> =
        dao.eventDatesInRange(firstDay.toEpochDay(), lastDay.toEpochDay())

    fun activeEvents(): Flow<List<CalendarEvent>> = dao.activeEvents()

    fun completionHistory(): Flow<List<CalendarEventCompletionWithEvent>> = dao.allCompletionsWithEvent()

    fun eventsInMonth(month: YearMonth): Flow<List<CalendarEvent>> =
        dao.eventsInRange(month.atDay(1).toEpochDay(), month.atEndOfMonth().toEpochDay())

    fun eventsInRange(start: LocalDate, end: LocalDate): Flow<List<CalendarEvent>> =
        dao.eventsInRange(start.toEpochDay(), end.toEpochDay())

    fun eventsInYear(year: Int): Flow<List<CalendarEvent>> =
        dao.eventsInRange(LocalDate.of(year, 1, 1).toEpochDay(), LocalDate.of(year, 12, 31).toEpochDay())

    suspend fun save(event: CalendarEvent): Long {
        val id = if (event.id == 0L) dao.insert(event) else {
            dao.update(event)
            event.id
        }
        val saved = event.copy(id = id)
        ReminderScheduler.schedule(context, saved)
        changed(id)
        return id
    }

    suspend fun delete(event: CalendarEvent) {
        dao.delete(event)
        ReminderScheduler.cancel(context, event.id)
        changed(event.id)
    }

    /** Remembers when the phone last changed this event, so a change the desktop made earlier (while it couldn't reach the phone)
     * doesn't overwrite it — see [LinkChangeLog]. */
    private fun changed(id: Long) = LinkChangeLog.getInstance(context).touch(LinkChangeLog.eventKey(id))

    /** Completes [event]'s current occurrence, mirroring [RecurringTaskRepository.complete]: logs
     * the completion (due date captured before anything changes, plus the actual wall-clock time)
     * to History, then either advances a recurring event to its next occurrence (its interval after
     * the day it was DONE — see [nextEventDayAfterCompletion]; the passage of time alone still uses
     * [rollForwardRecurringEvents]'s own steps) and resets it to incomplete, or — for a one-time event — simply marks it completed
     * forever. Never deletes the event either way. */
    suspend fun complete(event: CalendarEvent, completionDate: LocalDate) {
        changed(event.id)
        val now = LocalTime.now()
        dao.insertCompletion(
            CalendarEventCompletion(
                eventId = event.id,
                completedDateEpochDay = completionDate.toEpochDay(),
                dueDateEpochDay = event.dateEpochDay,
                completedTimeMinuteOfDay = now.hour * 60 + now.minute,
            ),
        )
        val interval = event.repeatIntervalDays?.takeIf { it > 0 }
        if (interval == null) {
            dao.update(event.copy(completed = true))
            ReminderScheduler.cancel(context, event.id)
            return
        }
        val next = nextEventDayAfterCompletion(completionDate.toEpochDay(), interval)
        val updated = event.copy(dateEpochDay = next, completed = false)
        dao.update(updated)
        ReminderScheduler.schedule(context, updated)
    }

    /** Advances every non-paused recurring event whose date has already passed to its next
     * occurrence on/after [today] — e.g. a haircut reminder recorded for 9 Aug repeating every 14
     * days becomes 23 Aug once 9 Aug has gone by, and keeps doing so indefinitely until the event
     * is edited, paused or deleted. Reschedules that event's reminder for the new date. */
    suspend fun rollForwardRecurringEvents(today: LocalDate) {
        val todayEpoch = today.toEpochDay()
        dao.overdueRecurringEvents(todayEpoch).forEach { event ->
            val interval = event.repeatIntervalDays?.takeIf { it > 0 } ?: return@forEach
            var next = event.dateEpochDay
            while (next < todayEpoch) next += interval
            val updated = event.copy(dateEpochDay = next)
            dao.update(updated)
            ReminderScheduler.schedule(context, updated)
        }
    }

    suspend fun seedIfEmpty() {
        if (dao.count() > 0) return
        val seed: List<SeedCalendarEvent> = context.loadSeedAsset("seed_calendar.json")
        val events = seed.mapNotNull { s ->
            runCatching {
                CalendarEvent(
                    title = s.title,
                    dateEpochDay = LocalDate.parse(s.date).toEpochDay(),
                    startMinuteOfDay = 9 * 60,
                )
            }.getOrNull()
        }
        dao.insertAll(events)
    }
}

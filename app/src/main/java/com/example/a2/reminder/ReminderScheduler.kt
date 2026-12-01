package com.example.a2.reminder

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.a2.data.CalendarEvent
import com.example.a2.data.NO_TIME_MINUTE
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/** Used for a reminder's trigger time when the event itself has no specific time set. */
private const val DEFAULT_REMINDER_MINUTE = 9 * 60

object ReminderScheduler {

    private fun workName(eventId: Long) = "reminder_$eventId"

    /** Fires [event.reminderDaysBefore] days before its date (0 = same day), at the event's own
     * time if one was set, otherwise a default morning time — not necessarily on the event's own
     * date, unlike the old same-day-only behaviour. No reminder is scheduled when
     * [CalendarEvent.reminderDaysBefore] is null, the event is paused, or that moment has
     * already passed. */
    fun schedule(context: Context, event: CalendarEvent) {
        val workManager = WorkManager.getInstance(context)
        val daysBefore = event.reminderDaysBefore
        if (daysBefore == null || event.isRecurringPaused) {
            cancel(context, event.id)
            return
        }

        val reminderDate = LocalDate.ofEpochDay(event.dateEpochDay).minusDays(daysBefore.toLong())
        val minuteOfDay = if (event.startMinuteOfDay != NO_TIME_MINUTE) event.startMinuteOfDay else DEFAULT_REMINDER_MINUTE
        val triggerAt = LocalDateTime.of(reminderDate, LocalTime.MIDNIGHT)
            .plusMinutes(minuteOfDay.toLong())
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

        val delay = triggerAt - System.currentTimeMillis()
        if (delay <= 0) {
            cancel(context, event.id)
            return
        }

        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(
                workDataOf(
                    ReminderWorker.KEY_EVENT_ID to event.id,
                    ReminderWorker.KEY_EVENT_TITLE to event.title,
                ),
            )
            .build()

        workManager.enqueueUniqueWork(workName(event.id), ExistingWorkPolicy.REPLACE, request)
    }

    fun cancel(context: Context, eventId: Long) {
        WorkManager.getInstance(context).cancelUniqueWork(workName(eventId))
    }
}

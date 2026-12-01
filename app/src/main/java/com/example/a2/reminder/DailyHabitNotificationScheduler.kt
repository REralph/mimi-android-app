package com.example.a2.reminder

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Schedules the daily habit-logging notification for the next occurrence of [hour]:[minute] —
 * today if that time hasn't passed yet, otherwise tomorrow. There's no periodic WorkRequest here:
 * like every other scheduled job in this app (see ReminderScheduler/RestTimerScheduler), this is a
 * single [OneTimeWorkRequestBuilder] with a computed delay, and [DailyHabitNotificationWorker]
 * re-calls [scheduleNext] itself at the end of a successful run to keep the daily chain going —
 * WorkManager persists its queue across reboots on its own, so no boot receiver is needed.
 */
object DailyHabitNotificationScheduler {
    private const val WORK_NAME = "daily_habit_notification"

    fun scheduleNext(context: Context, hour: Int, minute: Int) {
        val now = LocalDateTime.now()
        var trigger = LocalDate.now().atTime(LocalTime.of(hour, minute))
        if (!trigger.isAfter(now)) trigger = trigger.plusDays(1)

        val delay = trigger.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() - System.currentTimeMillis()
        val request = OneTimeWorkRequestBuilder<DailyHabitNotificationWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }
}

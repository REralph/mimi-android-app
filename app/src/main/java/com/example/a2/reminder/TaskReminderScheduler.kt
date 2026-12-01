package com.example.a2.reminder

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.a2.data.NO_TIME_MINUTE
import com.example.a2.data.RecurringTask
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/** Used for a reminder's trigger time when the task itself has no specific reminder time set. */
private const val DEFAULT_REMINDER_MINUTE = 9 * 60

/** Notification/work ids for task reminders are offset well clear of [ReminderScheduler]'s event
 * ids so the two systems — both backed by WorkManager, both starting their own row ids at 1 —
 * never collide on the same notification or unique work name. */
private const val TASK_NOTIFICATION_ID_OFFSET = 1_000_000

object TaskReminderScheduler {

    private fun workName(taskId: Long) = "task_reminder_$taskId"

    fun notificationId(taskId: Long): Int = (TASK_NOTIFICATION_ID_OFFSET + taskId).toInt()

    /** Fires [task.reminderDaysBefore] days before [RecurringTask.nextDueDateEpochDay] (0 = the
     * due date itself), at the task's own reminder time if one was set, otherwise a default
     * morning time. No reminder is scheduled when [RecurringTask.reminderDaysBefore] is null or
     * that moment has already passed — this only ever schedules the *current* occurrence's
     * reminder; it is rescheduled from scratch by RecurringTaskRepository whenever the due date
     * changes (edit or completion), never advanced on its own the way events silently roll
     * forward. */
    fun schedule(context: Context, task: RecurringTask) {
        val workManager = WorkManager.getInstance(context)
        val daysBefore = task.reminderDaysBefore
        if (daysBefore == null) {
            cancel(context, task.id)
            return
        }

        val reminderDate = LocalDate.ofEpochDay(task.nextDueDateEpochDay).minusDays(daysBefore.toLong())
        val minuteOfDay = if (task.reminderTimeMinuteOfDay != NO_TIME_MINUTE) task.reminderTimeMinuteOfDay else DEFAULT_REMINDER_MINUTE
        val triggerAt = LocalDateTime.of(reminderDate, LocalTime.MIDNIGHT)
            .plusMinutes(minuteOfDay.toLong())
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

        val delay = triggerAt - System.currentTimeMillis()
        if (delay <= 0) {
            cancel(context, task.id)
            return
        }

        val request = OneTimeWorkRequestBuilder<TaskReminderWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(
                workDataOf(
                    TaskReminderWorker.KEY_TASK_ID to task.id,
                    TaskReminderWorker.KEY_TASK_NAME to task.name,
                ),
            )
            .build()

        workManager.enqueueUniqueWork(workName(task.id), ExistingWorkPolicy.REPLACE, request)
    }

    fun cancel(context: Context, taskId: Long) {
        WorkManager.getInstance(context).cancelUniqueWork(workName(taskId))
    }
}

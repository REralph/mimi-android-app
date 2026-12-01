package com.example.a2.data

import android.content.Context
import com.example.a2.link.LinkChangeLog
import com.example.a2.reminder.TaskReminderScheduler
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.Flow

private const val ONE_TIME_FIXES_PREFS = "one_time_data_fixes"
private const val KEY_BED_SHEETS_REMOVED = "bed_sheets_task_removed"

class RecurringTaskRepository(private val context: Context, private val dao: RecurringTaskDao) {

    fun activeTasks(): Flow<List<RecurringTask>> = dao.activeTasks()

    fun allTasks(): Flow<List<RecurringTask>> = dao.allTasks()

    fun completionHistory(): Flow<List<RecurringTaskCompletionWithTask>> = dao.allCompletionsWithTask()

    suspend fun save(task: RecurringTask): Long {
        val id = if (task.id == 0L) dao.insert(task) else {
            dao.update(task)
            task.id
        }
        val saved = task.copy(id = id)
        if (saved.isActive) TaskReminderScheduler.schedule(context, saved) else TaskReminderScheduler.cancel(context, id)
        changed(id)
        return id
    }

    /** Remembers when the phone last changed this task, so a change the desktop made earlier (while it couldn't reach the phone)
     * doesn't overwrite it — see [LinkChangeLog]. */
    private fun changed(id: Long) = LinkChangeLog.getInstance(context).touch(LinkChangeLog.taskKey(id))

    /** Enable/disable — the row (and its completion history) always stays in the database either
     * way; disabling just stops it appearing in [activeTasks] (see [RecurringTask.isActive]).
     * Re-enabling picks up exactly where it left off, schedule and history untouched. */
    suspend fun setActive(task: RecurringTask, active: Boolean) {
        dao.update(task.copy(isActive = active))
        changed(task.id)
        if (active) TaskReminderScheduler.schedule(context, task.copy(isActive = true)) else TaskReminderScheduler.cancel(context, task.id)
    }

    /** One-shot data fix (requested 2026-09-26): permanently removes the existing "Bed Sheets" test
     * task — it was displaying a large "N days remaining" after completion — together with its
     * completion history and any scheduled reminder, rather than trying to preserve the broken
     * entry. Guarded by a SharedPreferences flag so it runs exactly once and never touches a
     * "Bed Sheets" task the user creates afterwards. */
    suspend fun removeBrokenBedSheetsTaskOnce() {
        val prefs = context.getSharedPreferences(ONE_TIME_FIXES_PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_BED_SHEETS_REMOVED, false)) return
        dao.allTasksOnce()
            .filter { it.name.contains("bed sheet", ignoreCase = true) }
            .forEach { task ->
                dao.deleteCompletionsFor(task.id)
                dao.deleteById(task.id)
                TaskReminderScheduler.cancel(context, task.id)
            }
        prefs.edit().putBoolean(KEY_BED_SHEETS_REMOVED, true).apply()
    }

    /** Completes the current occurrence: logs [completionDate] (plus the actual wall-clock time,
     * and the due date this occurrence was for — see [RecurringTaskCompletion]) to the task's
     * completion history. For a recurring task this advances nextDueDate past it (see
     * [nextDueAfterCompletion]: counted from the day it was done) and reschedules the reminder for the new date — the task is never deleted
     * or deactivated (see [RecurringTask]'s doc comment). A one-time task ([RepeatUnit.NONE]) has
     * no next occurrence to advance to, so it's deactivated instead — the same safe, reversible
     * mechanism Manage Tasks already uses, which is exactly what keeps a completed one-time task
     * out of the active Upcoming list without ever deleting its single completion record. */
    suspend fun complete(task: RecurringTask, completionDate: LocalDate) {
        changed(task.id)
        val now = LocalTime.now()
        dao.insertCompletion(
            RecurringTaskCompletion(
                taskId = task.id,
                completedDateEpochDay = completionDate.toEpochDay(),
                dueDateEpochDay = task.nextDueDateEpochDay,
                completedTimeMinuteOfDay = now.hour * 60 + now.minute,
            ),
        )
        if (task.repeatUnit == RepeatUnit.NONE) {
            val updated = task.copy(lastCompletedDateEpochDay = completionDate.toEpochDay(), isActive = false)
            dao.update(updated)
            TaskReminderScheduler.cancel(context, task.id)
            return
        }
        val nextDue = nextDueAfterCompletion(task, completionDate)
        val updated = task.copy(
            nextDueDateEpochDay = nextDue.toEpochDay(),
            lastCompletedDateEpochDay = completionDate.toEpochDay(),
        )
        dao.update(updated)
        TaskReminderScheduler.schedule(context, updated)
    }
}

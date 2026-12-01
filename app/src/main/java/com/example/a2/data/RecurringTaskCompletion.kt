package com.example.a2.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/** One logged completion of a [RecurringTask] occurrence — the task's persistent completion
 * history, read back by the Tasks section's "Completed ▾" history (see TasksSection.kt). Kept as
 * its own table per-row, one row per occurrence, so completing a recurring task never overwrites
 * or drops an earlier completion — see [RecurringTaskRepository.complete]. [dueDateEpochDay] is
 * what the task's [RecurringTask.nextDueDateEpochDay] was *at the moment this occurrence was
 * completed* (captured before it advances to the next one) — the fixed historical record of what
 * this specific completion was for, letting the history show whether it landed early, on time or
 * late without that judgement silently changing later as the task keeps recurring.
 * [completedTimeMinuteOfDay] is [NO_TIME_MINUTE] for completions logged before this field existed;
 * every completion through [RecurringTaskRepository.complete] captures the real time going
 * forward. */
@Entity(
    tableName = "recurring_task_completions",
    foreignKeys = [
        ForeignKey(
            entity = RecurringTask::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("taskId")],
)
data class RecurringTaskCompletion(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long,
    val completedDateEpochDay: Long,
    val dueDateEpochDay: Long,
    val completedTimeMinuteOfDay: Int = NO_TIME_MINUTE,
)

/** A completion joined with its (possibly since-deactivated — see [RecurringTask.isActive]) parent
 * task, purely for display: the history should keep showing a deleted task's past completions
 * rather than losing their name. */
data class RecurringTaskCompletionWithTask(
    @Embedded val completion: RecurringTaskCompletion,
    @Relation(parentColumn = "taskId", entityColumn = "id")
    val task: RecurringTask,
)

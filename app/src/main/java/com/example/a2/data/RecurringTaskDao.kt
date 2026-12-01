package com.example.a2.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RecurringTaskDao {
    @Query("SELECT * FROM recurring_tasks WHERE isActive = 1 ORDER BY nextDueDateEpochDay, id")
    fun activeTasks(): Flow<List<RecurringTask>>

    /** Every task regardless of [RecurringTask.isActive] — Manage Tasks, so a disabled task can
     * still be found and re-enabled (or edited/deleted) rather than becoming unreachable. */
    @Query("SELECT * FROM recurring_tasks ORDER BY name")
    fun allTasks(): Flow<List<RecurringTask>>

    @Query("SELECT * FROM recurring_tasks")
    suspend fun allTasksOnce(): List<RecurringTask>

    @Insert
    suspend fun insert(task: RecurringTask): Long

    @Update
    suspend fun update(task: RecurringTask)

    /** Permanent removal — used only by [RecurringTaskRepository.removeBrokenBedSheetsTaskOnce];
     * everything else in the app deactivates instead (see [RecurringTask.isActive]). */
    @Query("DELETE FROM recurring_tasks WHERE id = :taskId")
    suspend fun deleteById(taskId: Long)

    @Query("DELETE FROM recurring_task_completions WHERE taskId = :taskId")
    suspend fun deleteCompletionsFor(taskId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCompletion(completion: RecurringTaskCompletion)

    /** Every logged completion across every task (including deactivated ones — see
     * [RecurringTaskCompletionWithTask]), newest first — the Tasks section's "Completed ▾"
     * history. */
    @Transaction
    @Query("SELECT * FROM recurring_task_completions ORDER BY completedDateEpochDay DESC, id DESC")
    fun allCompletionsWithTask(): Flow<List<RecurringTaskCompletionWithTask>>
}

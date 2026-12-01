package com.example.a2.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface EventDao {
    @Query("SELECT DISTINCT dateEpochDay FROM events WHERE dateEpochDay BETWEEN :startEpochDay AND :endEpochDay")
    fun eventDatesInRange(startEpochDay: Long, endEpochDay: Long): Flow<List<Long>>

    @Query("SELECT * FROM events WHERE dateEpochDay BETWEEN :startEpochDay AND :endEpochDay ORDER BY dateEpochDay, startMinuteOfDay")
    fun eventsInRange(startEpochDay: Long, endEpochDay: Long): Flow<List<CalendarEvent>>

    /** Every not-yet-completed event regardless of date — including a past, incomplete one-time
     * event, which must keep showing as overdue in the combined Upcoming section rather than
     * quietly disappearing (mirrors [RecurringTaskDao.activeTasks]'s "fetch everything active,
     * compute overdue/due-soon/visibility in Kotlin" approach). */
    @Query("SELECT * FROM events WHERE completed = 0 ORDER BY dateEpochDay, startMinuteOfDay")
    fun activeEvents(): Flow<List<CalendarEvent>>

    @Query("SELECT COUNT(*) FROM events")
    suspend fun count(): Int

    /** The event with [id], or null if there isn't one (the desktop asks to change or delete events by id). */
    @Query("SELECT * FROM events WHERE id = :id")
    suspend fun byId(id: Long): CalendarEvent?

    /** Recurring events (repeatIntervalDays set, not paused) whose date has already passed —
     * used to auto-advance them to their next occurrence. */
    @Query(
        "SELECT * FROM events WHERE repeatIntervalDays IS NOT NULL " +
            "AND isRecurringPaused = 0 AND dateEpochDay < :epochDay",
    )
    suspend fun overdueRecurringEvents(epochDay: Long): List<CalendarEvent>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: CalendarEvent): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(events: List<CalendarEvent>)

    @Update
    suspend fun update(event: CalendarEvent)

    @Delete
    suspend fun delete(event: CalendarEvent)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCompletion(completion: CalendarEventCompletion)

    /** Every logged event completion (including for since-completed one-time events), newest
     * first — the combined Upcoming section's History (see [CalendarEventCompletionWithEvent]). */
    @Transaction
    @Query("SELECT * FROM event_completions ORDER BY completedDateEpochDay DESC, id DESC")
    fun allCompletionsWithEvent(): Flow<List<CalendarEventCompletionWithEvent>>
}

package com.example.a2.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomHabitDao {
    @Query("SELECT * FROM custom_habits ORDER BY sortOrder, id")
    fun allHabits(): Flow<List<CustomHabit>>

    @Query("SELECT * FROM custom_habits ORDER BY sortOrder, id")
    suspend fun allHabitsOnce(): List<CustomHabit>

    @Insert
    suspend fun insertHabit(habit: CustomHabit): Long

    @Update
    suspend fun updateHabit(habit: CustomHabit)

    @Delete
    suspend fun deleteHabit(habit: CustomHabit)

    @Query("SELECT * FROM custom_habit_logs WHERE dateEpochDay BETWEEN :startEpochDay AND :endEpochDay")
    fun logsInRange(startEpochDay: Long, endEpochDay: Long): Flow<List<CustomHabitLog>>

    @Query("SELECT * FROM custom_habit_logs WHERE dateEpochDay = :epochDay")
    fun logsForDateFlow(epochDay: Long): Flow<List<CustomHabitLog>>

    @Query("DELETE FROM custom_habit_logs WHERE dateEpochDay = :epochDay AND habitId = :habitId")
    suspend fun deleteLog(epochDay: Long, habitId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: CustomHabitLog)

    @Query("SELECT habitId, MAX(dateEpochDay) AS lastDate FROM custom_habit_logs GROUP BY habitId")
    fun lastLoggedPerHabit(): Flow<List<CustomHabitLastLogged>>

    @Query("SELECT habitId, COUNT(*) AS total FROM custom_habit_logs GROUP BY habitId")
    fun totalCountPerHabit(): Flow<List<CustomHabitTotalCount>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun markCheckedIn(checkIn: CustomHabitCheckIn)

    @Query("SELECT COUNT(*) FROM custom_habit_checkins WHERE dateEpochDay = :epochDay")
    fun checkedInCountFlow(epochDay: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM custom_habit_checkins WHERE dateEpochDay = :epochDay")
    suspend fun checkedInCount(epochDay: Long): Int

    /** Earliest date anything was ever tracked — a habit log or a bare "None" check-in — used as
     * the start of the Streak-backfill window so dates before tracking began stay uncoloured. */
    @Query(
        "SELECT MIN(epochDay) FROM (" +
            "SELECT dateEpochDay AS epochDay FROM custom_habit_logs " +
            "UNION SELECT dateEpochDay AS epochDay FROM custom_habit_checkins" +
            ")",
    )
    fun earliestTrackedDateFlow(): Flow<Long?>
}

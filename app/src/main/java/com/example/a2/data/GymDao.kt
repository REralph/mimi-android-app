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
interface GymDao {
    @Transaction
    @Query("SELECT * FROM workout_sessions ORDER BY dateEpochDay DESC")
    fun sessionsWithEntries(): Flow<List<WorkoutSessionWithEntries>>

    /** Same session set as [sessionsWithEntries] but joined with an optional [RunSession] too —
     * what the Gym timeline needs to render either shape of card. */
    @Transaction
    @Query("SELECT * FROM workout_sessions ORDER BY dateEpochDay DESC")
    fun sessionsFull(): Flow<List<WorkoutSessionFull>>

    @Query("SELECT COUNT(*) FROM workout_sessions")
    suspend fun sessionCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: WorkoutSession): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntries(entries: List<WorkoutEntry>)

    @Update
    suspend fun updateSession(session: WorkoutSession)

    @Update
    suspend fun updateEntry(entry: WorkoutEntry)

    @Delete
    suspend fun deleteSession(session: WorkoutSession)

    @Query("DELETE FROM workout_entries WHERE sessionId = :sessionId")
    suspend fun deleteEntriesForSession(sessionId: Long)

    @Query("DELETE FROM workout_sessions WHERE dateEpochDay BETWEEN :startEpochDay AND :endEpochDay")
    suspend fun deleteSessionsInRange(startEpochDay: Long, endEpochDay: Long)

    @Query("SELECT * FROM workout_sessions WHERE id = :id LIMIT 1")
    suspend fun sessionById(id: Long): WorkoutSession?

    @Query("SELECT * FROM workout_entries WHERE sessionId = :sessionId")
    suspend fun entriesForSessionOnce(sessionId: Long): List<WorkoutEntry>

    /** Every exercise name ever logged, for the "+ Add Exercise" search picker — most recently
     * used first so common exercises surface before one-offs. */
    @Query("SELECT name FROM workout_entries WHERE name != '' GROUP BY name ORDER BY MAX(id) DESC")
    suspend fun distinctExerciseNames(): List<String>

    /** Most recent recorded performance for an exercise by name, on or before [onOrBeforeEpochDay]
     * and not from [excludeSessionId] — the "Previous session" lookup for the workout detail
     * table. Bounded by date (rather than simply "most recent ever") and self-excluding so viewing
     * an existing session's own entry doesn't show itself as its own "previous" value. */
    @Query(
        "SELECT we.* FROM workout_entries we JOIN workout_sessions ws ON we.sessionId = ws.id " +
            "WHERE we.name = :exerciseName AND ws.id != :excludeSessionId AND ws.dateEpochDay <= :onOrBeforeEpochDay " +
            "ORDER BY ws.dateEpochDay DESC, we.id DESC LIMIT 1",
    )
    suspend fun previousEntryForExercise(exerciseName: String, onOrBeforeEpochDay: Long, excludeSessionId: Long): WorkoutEntry?

    /** Whether a given scheduled day has already been completed today — drives the Home screen's
     * "Start Today's Workout" vs "already done" state. */
    @Query("SELECT COUNT(*) FROM workout_sessions WHERE dateEpochDay = :epochDay AND programmeDayId = :programmeDayId")
    suspend fun completedCount(epochDay: Long, programmeDayId: Long): Int

    // ---- Run sessions ----

    @Insert
    suspend fun insertRunSession(run: RunSession): Long

    @Update
    suspend fun updateRunSession(run: RunSession)

    @Query("SELECT * FROM run_sessions WHERE sessionId = :sessionId LIMIT 1")
    suspend fun runSessionForSession(sessionId: Long): RunSession?

    @Query("DELETE FROM run_sessions WHERE sessionId = :sessionId")
    suspend fun deleteRunSessionForSession(sessionId: Long)

    // ---- Scheduled workouts (materialised future slots for the active programme's cycle) ----

    @Insert
    suspend fun insertScheduledWorkouts(rows: List<ScheduledWorkout>)

    @Query("SELECT * FROM scheduled_workouts WHERE programmeId = :programmeId ORDER BY dateEpochDay DESC LIMIT 1")
    suspend fun latestScheduledWorkout(programmeId: Long): ScheduledWorkout?

    @Transaction
    @Query("SELECT * FROM scheduled_workouts WHERE programmeId = :programmeId ORDER BY dateEpochDay")
    fun scheduledForProgramme(programmeId: Long): Flow<List<ScheduledWorkoutWithDay>>

    @Query("SELECT * FROM scheduled_workouts WHERE programmeId = :programmeId AND dateEpochDay = :date LIMIT 1")
    suspend fun scheduledForDate(programmeId: Long, date: Long): ScheduledWorkout?

    @Query("UPDATE scheduled_workouts SET sessionId = :sessionId WHERE programmeDayId = :programmeDayId AND dateEpochDay = :date")
    suspend fun markScheduledFulfilled(programmeDayId: Long, date: Long, sessionId: Long)

    // ---- Daily routines (e.g. "Daily Morning Mobility") ----

    @Insert
    suspend fun insertRoutine(routine: DailyRoutine): Long

    @Insert
    suspend fun insertRoutineExercises(exercises: List<DailyRoutineExercise>)

    @Query("SELECT COUNT(*) FROM daily_routines")
    suspend fun routineCount(): Int

    @Transaction
    @Query("SELECT * FROM daily_routines")
    fun allRoutinesWithExercises(): Flow<List<DailyRoutineWithExercises>>

    @Query("SELECT COUNT(*) FROM daily_routine_logs WHERE dateEpochDay = :date AND routineId = :routineId")
    fun routineLoggedCountFlow(date: Long, routineId: Long): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRoutineLog(log: DailyRoutineLog)

    @Query("DELETE FROM daily_routine_logs WHERE dateEpochDay = :date AND routineId = :routineId")
    suspend fun deleteRoutineLog(date: Long, routineId: Long)

    /** Every logged date for every routine, for the Copy Prompt/Copy Data Mobility section — the
     * per-date/per-routine flow above is for the Home screen's single today-check, not a history
     * dump. */
    @Query("SELECT * FROM daily_routine_logs ORDER BY dateEpochDay")
    fun allRoutineLogs(): Flow<List<DailyRoutineLog>>

    // ---- Programmes ----

    @Query("SELECT * FROM programmes WHERE id = :id")
    suspend fun programmeById(id: Long): WorkoutProgramme?

    @Insert
    suspend fun insertProgramme(programme: WorkoutProgramme): Long

    @Update
    suspend fun updateProgramme(programme: WorkoutProgramme)

    @Delete
    suspend fun deleteProgramme(programme: WorkoutProgramme)

    @Query("UPDATE programmes SET isActive = 0")
    suspend fun deactivateAllProgrammes()

    @Query("UPDATE programmes SET isActive = 1, currentDayIndex = 0 WHERE id = :programmeId")
    suspend fun activateProgrammeById(programmeId: Long)

    @Transaction
    suspend fun setActiveProgramme(programmeId: Long) {
        deactivateAllProgrammes()
        activateProgrammeById(programmeId)
    }

    @Query("UPDATE programmes SET currentDayIndex = :index WHERE id = :programmeId")
    suspend fun setCurrentDayIndex(programmeId: Long, index: Int)

    @Transaction
    @Query("SELECT * FROM programmes ORDER BY id")
    fun allProgrammesWithDays(): Flow<List<ProgrammeWithDays>>

    @Transaction
    @Query("SELECT * FROM programmes WHERE isActive = 1 LIMIT 1")
    fun activeProgrammeWithDays(): Flow<ProgrammeWithDays?>

    // ---- Programme days & exercises ----

    @Insert
    suspend fun insertDays(days: List<ProgrammeDay>): List<Long>

    @Query("DELETE FROM programme_days WHERE programmeId = :programmeId")
    suspend fun deleteDaysForProgramme(programmeId: Long)

    @Query("SELECT * FROM programme_days WHERE programmeId = :programmeId ORDER BY orderIndex")
    suspend fun daysForProgrammeOnce(programmeId: Long): List<ProgrammeDay>

    @Insert
    suspend fun insertExercises(exercises: List<ProgrammeExercise>)

    @Query("SELECT * FROM programme_exercises WHERE programmeDayId = :dayId ORDER BY orderIndex")
    fun exercisesForDay(dayId: Long): Flow<List<ProgrammeExercise>>

    @Query("SELECT * FROM programme_exercises WHERE programmeDayId = :dayId ORDER BY orderIndex")
    suspend fun exercisesForDayOnce(dayId: Long): List<ProgrammeExercise>

    @Query("SELECT * FROM programme_days WHERE id = :dayId LIMIT 1")
    suspend fun programmeDayById(dayId: Long): ProgrammeDay?

    /** Wholesale replace of a programme's day/exercise structure — mirrors how workout sessions
     * already replace their whole entry list on save (see GymRepository.saveSession); simpler and
     * safer than diffing individual day/exercise edits. [exercisesByDay] must be the same size and
     * order as [days]; each day's exercises are inserted against the freshly-generated day id. */
    @Transaction
    suspend fun replaceProgrammeDays(programmeId: Long, days: List<ProgrammeDay>, exercisesByDay: List<List<ProgrammeExercise>>) {
        deleteDaysForProgramme(programmeId)
        if (days.isEmpty()) return
        val dayIds = insertDays(days)
        dayIds.forEachIndexed { index, dayId ->
            val exercises = exercisesByDay.getOrNull(index)?.map { it.copy(id = 0, programmeDayId = dayId) }
            if (!exercises.isNullOrEmpty()) insertExercises(exercises)
        }
    }
}

package com.example.a2.data

import android.content.Context
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class GymRepository(private val context: Context, private val dao: GymDao) {

    fun sessions(): Flow<List<WorkoutSessionWithEntries>> = dao.sessionsWithEntries()

    fun sessionsFull(): Flow<List<WorkoutSessionFull>> = dao.sessionsFull()

    suspend fun saveSession(session: WorkoutSession, entries: List<WorkoutEntry>): Long {
        val id = dao.insertSession(session)
        dao.deleteEntriesForSession(id)
        dao.insertEntries(entries.map { it.copy(sessionId = id) })
        return id
    }

    /** Mirrors [saveSession]'s delete-then-reinsert pattern rather than updating the existing
     * RunSession row by id: [insertSession] uses REPLACE, and since run_sessions cascades on
     * delete, REPLACE-ing an existing session row can cascade away its old RunSession child before
     * this function even runs — trying to preserve/update that row's old id would then silently
     * no-op. Always writing a fresh row after the parent is settled sidesteps that entirely. */
    suspend fun saveRunSession(session: WorkoutSession, run: RunSession): Long {
        val id = dao.insertSession(session)
        dao.deleteRunSessionForSession(id)
        dao.insertRunSession(run.copy(id = 0, sessionId = id))
        return id
    }

    suspend fun runSessionForSession(sessionId: Long): RunSession? = dao.runSessionForSession(sessionId)

    suspend fun deleteSession(session: WorkoutSession) {
        dao.deleteSession(session)
    }

    suspend fun deleteSessionsInRange(start: LocalDate, end: LocalDate) =
        dao.deleteSessionsInRange(start.toEpochDay(), end.toEpochDay())

    suspend fun updateNewWeight(entry: WorkoutEntry, newWeight: String) {
        dao.updateEntry(entry.copy(newWeight = newWeight))
    }

    suspend fun updateNextWeight(entry: WorkoutEntry, nextWeight: String) {
        dao.updateEntry(entry.copy(nextWeight = nextWeight))
    }

    suspend fun previousEntryForExercise(name: String, onOrBefore: LocalDate, excludeSessionId: Long): WorkoutEntry? =
        dao.previousEntryForExercise(name, onOrBefore.toEpochDay(), excludeSessionId)

    suspend fun sessionById(id: Long): WorkoutSession? = dao.sessionById(id)

    suspend fun entriesForSessionOnce(id: Long): List<WorkoutEntry> = dao.entriesForSessionOnce(id)

    suspend fun distinctExerciseNames(): List<String> = dao.distinctExerciseNames()

    suspend fun hasCompletedToday(programmeDayId: Long, date: LocalDate): Boolean =
        dao.completedCount(date.toEpochDay(), programmeDayId) > 0

    fun loadOldGymReference(): List<SeedOldGymRow> =
        context.loadSeedAsset("seed_old_gym.json")

    suspend fun seedIfEmpty() {
        if (dao.sessionCount() > 0) return
        val seed: List<SeedGymSession> = context.loadSeedAsset("seed_gym.json")
        for (s in seed) {
            val epochDay = runCatching { LocalDate.parse(s.date).toEpochDay() }.getOrNull() ?: continue
            val sessionId = dao.insertSession(WorkoutSession(dateEpochDay = epochDay, label = s.label))
            if (s.entries.isNotEmpty()) {
                dao.insertEntries(
                    s.entries.map {
                        WorkoutEntry(
                            sessionId = sessionId,
                            name = it.name,
                            weight = it.weight,
                            sets = it.sets,
                            rest = it.rest,
                            newWeight = it.newWeight,
                            notes = it.notes,
                        )
                    },
                )
            }
        }
    }

    // ---- Programmes ----

    fun allProgrammesWithDays(): Flow<List<ProgrammeWithDays>> = dao.allProgrammesWithDays()

    fun activeProgrammeWithDays(): Flow<ProgrammeWithDays?> = dao.activeProgrammeWithDays()

    suspend fun programmeById(id: Long): WorkoutProgramme? = dao.programmeById(id)

    suspend fun createProgramme(name: String): Long = dao.insertProgramme(WorkoutProgramme(name = name))

    suspend fun renameProgramme(programme: WorkoutProgramme, name: String) =
        dao.updateProgramme(programme.copy(name = name))

    suspend fun deleteProgramme(programme: WorkoutProgramme) = dao.deleteProgramme(programme)

    /** Activating a programme immediately materialises its first cycle so the timeline has
     * something to show going forward — see [continueProgramme]. */
    suspend fun setActiveProgramme(programmeId: Long) {
        dao.setActiveProgramme(programmeId)
        continueProgramme(programmeId)
    }

    suspend fun exercisesForDayOnce(dayId: Long): List<ProgrammeExercise> = dao.exercisesForDayOnce(dayId)

    fun exercisesForDay(dayId: Long): Flow<List<ProgrammeExercise>> = dao.exercisesForDay(dayId)

    suspend fun daysForProgrammeOnce(programmeId: Long): List<ProgrammeDay> = dao.daysForProgrammeOnce(programmeId)

    suspend fun programmeDayById(dayId: Long): ProgrammeDay? = dao.programmeDayById(dayId)

    /** Wholesale replace of a programme's day/exercise structure — used by the programme
     * editor's Save action. See GymDao.replaceProgrammeDays. */
    suspend fun saveProgrammeStructure(programmeId: Long, days: List<ProgrammeDay>, exercisesByDay: List<List<ProgrammeExercise>>) =
        dao.replaceProgrammeDays(programmeId, days, exercisesByDay)

    // ---- Scheduling (the timeline's future entries) ----

    /** Materialises one more full cycle of [ScheduledWorkout] rows by repeating the programme's
     * day sequence, starting the day after whatever's already scheduled (or today, if nothing is
     * yet) — both the initial "just activated" schedule and the explicit "Continue Programme"
     * action call this same function; it's what makes future workouts visible on the timeline
     * ahead of time instead of only ever showing "today". */
    suspend fun continueProgramme(programmeId: Long) {
        val days = dao.daysForProgrammeOnce(programmeId).sortedBy { it.orderIndex }
        if (days.isEmpty()) return
        val latest = dao.latestScheduledWorkout(programmeId)
        val startEpoch = (latest?.dateEpochDay ?: (LocalDate.now().toEpochDay() - 1)) + 1
        val rows = days.mapIndexed { index, day ->
            ScheduledWorkout(programmeId = programmeId, programmeDayId = day.id, dateEpochDay = startEpoch + index)
        }
        dao.insertScheduledWorkouts(rows)
    }

    fun scheduledForProgramme(programmeId: Long): Flow<List<ScheduledWorkoutWithDay>> = dao.scheduledForProgramme(programmeId)

    suspend fun scheduledForDate(programmeId: Long, date: LocalDate): ScheduledWorkout? =
        dao.scheduledForDate(programmeId, date.toEpochDay())

    suspend fun fulfillScheduledWorkout(programmeDayId: Long, date: LocalDate, sessionId: Long) =
        dao.markScheduledFulfilled(programmeDayId, date.toEpochDay(), sessionId)

    // ---- Daily routines (e.g. "Daily Morning Mobility") ----

    fun allRoutinesWithExercises(): Flow<List<DailyRoutineWithExercises>> = dao.allRoutinesWithExercises()

    fun allRoutineLogs(): Flow<List<DailyRoutineLog>> = dao.allRoutineLogs()

    suspend fun createRoutine(name: String, exercises: List<Pair<String, String>>): Long {
        val id = dao.insertRoutine(DailyRoutine(name = name))
        dao.insertRoutineExercises(
            exercises.mapIndexed { index, (exerciseName, prescription) ->
                DailyRoutineExercise(routineId = id, orderIndex = index, name = exerciseName, prescription = prescription)
            },
        )
        return id
    }

    suspend fun seedDailyRoutineIfNeeded() {
        if (dao.routineCount() > 0) return
        createRoutine(
            "Daily Morning Mobility",
            listOf(
                "Walkouts + Head Rotation" to "1×5",
                "World's Greatest Stretch" to "1×10 each side",
                "Hip Circles" to "2×5 each side",
                "Tall-Kneeling Hip Rotation" to "1×10 each side",
                "Bow & Arrow (Thoracic)" to "1×5",
                "Bow & Arrow Extended (Thoracic)" to "1×5×5",
                "Shoulder Rotations" to "1×5",
                "Cat–Cow (Child's Pose)" to "1×10",
                "Down-regulation Breathing" to "60 sec",
            ),
        )
    }

    fun isRoutineLoggedFlow(date: LocalDate, routineId: Long): Flow<Boolean> =
        dao.routineLoggedCountFlow(date.toEpochDay(), routineId).map { it > 0 }

    suspend fun setRoutineLogged(date: LocalDate, routineId: Long, done: Boolean) {
        if (done) dao.insertRoutineLog(DailyRoutineLog(date.toEpochDay(), routineId)) else dao.deleteRoutineLog(date.toEpochDay(), routineId)
    }
}

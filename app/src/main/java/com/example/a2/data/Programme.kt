package com.example.a2.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/** A training split (e.g. "Push / Pull / Legs"). [currentDayIndex] is a completion-driven
 * pointer into its [ProgrammeDay] list (0-based, wraps) — it only advances when a workout for
 * the current day is finished, so skipped/rest days never throw the rotation off. Only one
 * programme is ever [isActive] at a time; see GymRepository.setActiveProgramme. */
@Entity(tableName = "programmes")
data class WorkoutProgramme(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val isActive: Boolean = false,
    val currentDayIndex: Int = 0,
)

/** What kind of slot a [ProgrammeDay] is — drives which detail screen opens (exercise table vs
 * run stats form) and whether it needs exercises at all. REST is an explicit slot (not merely
 * "no day configured") so it occupies its place in the weekly rotation, e.g. Push/Pull/Rest/Legs. */
enum class DayKind { STRENGTH, REST, RUN }

/** One day-template within a programme's rotation (e.g. "Push Day"), ordered by [orderIndex]. */
@Entity(
    tableName = "programme_days",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutProgramme::class,
            parentColumns = ["id"],
            childColumns = ["programmeId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("programmeId")],
)
data class ProgrammeDay(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val programmeId: Long,
    val orderIndex: Int,
    val label: String,
    val kind: DayKind = DayKind.STRENGTH,
)

/** A planned exercise within a [ProgrammeDay] — the target, not the performance. Actual
 * performance is recorded as a [WorkoutEntry] when a workout is finished. */
@Entity(
    tableName = "programme_exercises",
    foreignKeys = [
        ForeignKey(
            entity = ProgrammeDay::class,
            parentColumns = ["id"],
            childColumns = ["programmeDayId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("programmeDayId")],
)
data class ProgrammeExercise(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val programmeDayId: Long,
    val orderIndex: Int,
    val name: String,
    val targetSets: Int,
    val targetReps: Int,
    val restSeconds: Int,
)

data class ProgrammeDayWithExercises(
    @Embedded val day: ProgrammeDay,
    @Relation(parentColumn = "id", entityColumn = "programmeDayId")
    val exercises: List<ProgrammeExercise>,
)

data class ProgrammeWithDays(
    @Embedded val programme: WorkoutProgramme,
    @Relation(parentColumn = "id", entityColumn = "programmeId")
    val days: List<ProgrammeDay>,
)

/**
 * A single calendar-dated slot generated from a programme's day rotation — what makes future
 * workouts visible on the Gym timeline ahead of time, per the "Continue Programme" design: rather
 * than a pure completion-driven pointer (which can't show what's coming next), activating or
 * continuing a programme materialises one row per day for a full cycle. [sessionId] is set once
 * the slot is fulfilled (see GymRepository.finishScheduledWorkout); until then it's just a preview.
 * REST-kind slots never need a session — they're just rendered as-is, no action required.
 */
@Entity(
    tableName = "scheduled_workouts",
    foreignKeys = [
        ForeignKey(entity = WorkoutProgramme::class, parentColumns = ["id"], childColumns = ["programmeId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = ProgrammeDay::class, parentColumns = ["id"], childColumns = ["programmeDayId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("programmeId"), Index("programmeDayId"), Index(value = ["programmeId", "dateEpochDay"], unique = true)],
)
data class ScheduledWorkout(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val programmeId: Long,
    val programmeDayId: Long,
    val dateEpochDay: Long,
    val sessionId: Long? = null,
)

data class ScheduledWorkoutWithDay(
    @Embedded val scheduled: ScheduledWorkout,
    @Relation(parentColumn = "programmeDayId", entityColumn = "id")
    val day: ProgrammeDay,
)

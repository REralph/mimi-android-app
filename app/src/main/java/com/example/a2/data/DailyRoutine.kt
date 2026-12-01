package com.example.a2.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/** A recurring routine (e.g. "Daily Morning Mobility") that's defined once and repeats every day
 * rather than being a dated workout entry — see DailyRoutineLog for per-day completion. */
@Entity(tableName = "daily_routines")
data class DailyRoutine(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
)

@Entity(
    tableName = "daily_routine_exercises",
    foreignKeys = [
        ForeignKey(entity = DailyRoutine::class, parentColumns = ["id"], childColumns = ["routineId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("routineId")],
)
data class DailyRoutineExercise(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val routineId: Long,
    val orderIndex: Int,
    val name: String,
    /** Free text, e.g. "1×10 each side" or "60 sec" — prescriptions here are too varied in shape
     * (reps, per-side reps, hold durations) for separate typed sets/reps/rest columns. */
    val prescription: String,
)

@Entity(
    tableName = "daily_routine_logs",
    primaryKeys = ["dateEpochDay", "routineId"],
    foreignKeys = [
        ForeignKey(entity = DailyRoutine::class, parentColumns = ["id"], childColumns = ["routineId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("routineId")],
)
data class DailyRoutineLog(
    val dateEpochDay: Long,
    val routineId: Long,
)

data class DailyRoutineWithExercises(
    @Embedded val routine: DailyRoutine,
    @Relation(parentColumn = "id", entityColumn = "routineId")
    val exercises: List<DailyRoutineExercise>,
)

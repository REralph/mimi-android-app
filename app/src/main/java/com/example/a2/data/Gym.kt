package com.example.a2.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "workout_sessions")
data class WorkoutSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateEpochDay: Long,
    val label: String?,
    /** How long the workout took, from the in-session stopwatch; null for older/ad-hoc sessions
     * that weren't started from the dedicated workout screen. */
    val durationSeconds: Int? = null,
    /** Which scheduled [ProgrammeDay] this session fulfilled, if started via "Start Today's
     * Workout"; null for ad-hoc logged sessions. Used to detect "today's workout is already
     * done" and to advance the programme's rotation on finish. */
    val programmeDayId: Long? = null,
)

@Entity(
    tableName = "workout_entries",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutSession::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("sessionId")],
)
data class WorkoutEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val name: String,
    val weight: String = "",
    val sets: String = "",
    val rest: String = "",
    val newWeight: String = "",
    val nextWeight: String = "",
    val notes: String = "",
    /** Structured per-set performance as "weight×reps,weight×reps,..." (e.g. "32x8,32x8,32x7") —
     * written by the new dedicated workout screen; blank for older free-text-only rows. See
     * WorkoutSetLog.kt for the parse/format helpers and the suggested-next-weight calculation. */
    val setLog: String = "",
)

data class WorkoutSessionWithEntries(
    @Embedded val session: WorkoutSession,
    @Relation(parentColumn = "id", entityColumn = "sessionId")
    val entries: List<WorkoutEntry>,
)

/**
 * Run stats for a [WorkoutSession] of a "Run" day — kept as its own table rather than
 * [WorkoutEntry] rows since run metrics (distance/pace/splits) aren't exercise-shaped. Every
 * field is free text and stored exactly as recorded (e.g. "approximately 2:20") rather than
 * parsed into a canonical duration/unit, mirroring how WorkoutEntry already keeps weight/sets/rest
 * as free text — parsing risks silently normalising a value the user typed deliberately.
 */
@Entity(
    tableName = "run_sessions",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutSession::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("sessionId", unique = true)],
)
data class RunSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val distance: String = "",
    val movingTime: String = "",
    val elapsedTime: String = "",
    val avgPace: String = "",
    val split400m: String = "",
    val splitHalfMile: String = "",
    val split1km: String = "",
    val split1Mile: String = "",
    val elevationGain: String = "",
    val maxSpeed: String = "",
    val notes: String = "",
)

/** The Gym timeline's per-day card needs both possible detail shapes at once — a strength
 * session's entries, or a run's stats — since either (or neither, for a synthesized rest day) may
 * be present for a given [WorkoutSession]. */
data class WorkoutSessionFull(
    @Embedded val session: WorkoutSession,
    @Relation(parentColumn = "id", entityColumn = "sessionId")
    val entries: List<WorkoutEntry>,
    @Relation(parentColumn = "id", entityColumn = "sessionId")
    val run: RunSession?,
)

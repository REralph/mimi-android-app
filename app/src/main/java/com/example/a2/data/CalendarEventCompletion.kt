package com.example.a2.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/** One logged completion of a [CalendarEvent] occurrence — mirrors [RecurringTaskCompletion]
 * exactly, so Tasks and Events can share the same History presentation in the combined Upcoming
 * section (see UpcomingItem.kt) without a duplicate scheduling system: this is purely a completion
 * record, never a second source of truth for the event's own date/recurrence. [dueDateEpochDay] is
 * what [CalendarEvent.dateEpochDay] was *at the moment this occurrence was completed* — the fixed
 * historical record of what this specific completion was for, so History can show early/on time/
 * late without that judgement changing later as a recurring event keeps advancing. */
@Entity(
    tableName = "event_completions",
    foreignKeys = [
        ForeignKey(
            entity = CalendarEvent::class,
            parentColumns = ["id"],
            childColumns = ["eventId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("eventId")],
)
data class CalendarEventCompletion(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val eventId: Long,
    val completedDateEpochDay: Long,
    val dueDateEpochDay: Long,
    val completedTimeMinuteOfDay: Int = NO_TIME_MINUTE,
)

/** A completion joined with its parent event, purely for display — mirrors
 * [RecurringTaskCompletionWithTask]. */
data class CalendarEventCompletionWithEvent(
    @Embedded val completion: CalendarEventCompletion,
    @Relation(parentColumn = "eventId", entityColumn = "id")
    val event: CalendarEvent,
)

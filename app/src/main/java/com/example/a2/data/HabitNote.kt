package com.example.a2.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

/**
 * One habit's personal guidance text (see HabitNotesScreen — page 0.16) — "why I want to avoid
 * it", personal reasons, goals, reminders. [habitId] is the primary key rather than a separate
 * autogenerate id: a habit has at most one note, so saving one is always a plain upsert keyed by
 * the habit it belongs to, never a second row for the same habit. Cascades on delete along with
 * its [CustomHabit], so deleting a habit never leaves an orphaned note behind. Never AI-generated
 * and never sent anywhere by default — see [PromptSettings.includeHabitNotes] for the one opt-in
 * exception (Copy Prompt with Data / Copy Data).
 *
 * [selected] is whether this habit is one of the ones chosen via Habit Notes' own "Select Habits"
 * picker — independent of [CustomHabit.showInInformation] (which only gates the *candidate* list
 * offered in that picker, not what's actually shown on the page). A habit can have this true with
 * blank [text] (picked but nothing written yet), or false with real [text] (written previously,
 * then deselected — the text is kept, not discarded, so re-selecting it later brings it right
 * back).
 */
@Entity(
    tableName = "habit_notes",
    foreignKeys = [
        ForeignKey(
            entity = CustomHabit::class,
            parentColumns = ["id"],
            childColumns = ["habitId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class HabitNote(
    @PrimaryKey val habitId: Long,
    val text: String = "",
    val selected: Boolean = false,
)

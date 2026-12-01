package com.example.a2.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface HabitNoteDao {
    @Query("SELECT * FROM habit_notes")
    fun allNotes(): Flow<List<HabitNote>>

    @Query("SELECT * FROM habit_notes WHERE habitId = :habitId LIMIT 1")
    suspend fun noteFor(habitId: Long): HabitNote?

    /** REPLACE on the [HabitNote.habitId] primary key — a plain upsert, so saving a habit's note
     * always updates its one existing row instead of creating another. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(note: HabitNote)
}

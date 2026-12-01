package com.example.a2.data

import kotlinx.coroutines.flow.Flow

class HabitNoteRepository(private val dao: HabitNoteDao) {
    fun allNotes(): Flow<List<HabitNote>> = dao.allNotes()

    /** Preserves the existing [HabitNote.selected] flag — text and selection are independently
     * updated, never clobbering one when writing the other. */
    suspend fun setNote(habitId: Long, text: String) {
        val existing = dao.noteFor(habitId)
        dao.upsert(HabitNote(habitId = habitId, text = text, selected = existing?.selected ?: false))
    }

    /** Preserves whatever text was already there — deselecting a habit keeps its notes rather than
     * discarding them, so re-selecting it later brings them right back. */
    suspend fun setSelected(habitId: Long, selected: Boolean) {
        val existing = dao.noteFor(habitId)
        dao.upsert(HabitNote(habitId = habitId, text = existing?.text ?: "", selected = selected))
    }
}

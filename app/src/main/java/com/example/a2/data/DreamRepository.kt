package com.example.a2.data

import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

class DreamRepository(private val dao: DreamDao) {

    /** Only ever SAVED dreams — a DRAFT in progress never appears in Dreams Home or any
     * date-filtered list until it's promoted via [save]. */
    fun allDreams(): Flow<List<Dream>> = dao.dreamsByStatus(DreamStatus.SAVED)

    fun dreamsForDate(date: LocalDate): Flow<List<Dream>> = dao.dreamsForDateByStatus(DreamStatus.SAVED, date.toEpochDay())

    fun byId(id: Long): Flow<Dream?> = dao.byId(id)

    suspend fun draftOnce(): Dream? = dao.singleByStatus(DreamStatus.DRAFT)

    /** Explicitly saving (Save Dream) always promotes to [DreamStatus.SAVED], whether [dream] was
     * a fresh row, an in-progress draft being completed, or an existing saved dream being edited.
     * New rows (id == 0) get [Dream.recordedTime]/[Dream.createdAt] stamped now; editing an
     * existing row (draft or already-saved) leaves both untouched (so it doesn't jump position in
     * the newest-first order) and only bumps [Dream.updatedAt]. */
    suspend fun save(dream: Dream): Long {
        val now = System.currentTimeMillis()
        val toSave = dream.copy(status = DreamStatus.SAVED)
        return if (toSave.id == 0L) {
            dao.insert(toSave.copy(recordedTime = now, createdAt = now, updatedAt = now))
        } else {
            dao.update(toSave.copy(updatedAt = now))
            toSave.id
        }
    }

    /** Autosave for a brand-new, not-yet-saved dream — [current] is whatever draft row this
     * screen has written so far (null the very first time). Blank title and description deletes
     * the draft instead of leaving an empty row behind; otherwise it's a plain insert-once/
     * update-thereafter on the same row, so repeated autosave ticks never create duplicates.
     * Returns the row now backing the draft (null if it was just deleted/never created). */
    suspend fun saveDraft(current: Dream?, title: String, description: String, dateEpochDay: Long): Dream? {
        if (title.isBlank() && description.isBlank()) {
            current?.let { dao.delete(it) }
            return null
        }
        val now = System.currentTimeMillis()
        return if (current == null) {
            val fresh = Dream(
                dateEpochDay = dateEpochDay,
                title = title,
                description = description,
                status = DreamStatus.DRAFT,
                recordedTime = now,
                createdAt = now,
                updatedAt = now,
            )
            fresh.copy(id = dao.insert(fresh))
        } else {
            val updated = current.copy(dateEpochDay = dateEpochDay, title = title, description = description, updatedAt = now)
            dao.update(updated)
            updated
        }
    }

    suspend fun delete(dream: Dream) = dao.delete(dream)
}

package com.example.a2.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** [Dream.status] — DRAFT is an in-progress, not-yet-completed dream (Record Dream's autosave-
 * while-typing); it's a real row in the `dreams` table like any other, just filtered out of Dreams
 * Home and every date-filtered list until it's promoted. SAVED is a normal completed dream. Only
 * one DRAFT row should ever exist at a time (Record Dream reuses/updates the same one rather than
 * inserting a new one each autosave tick) — see [DreamRepository.saveDraft]. */
enum class DreamStatus { DRAFT, SAVED }

/** A single recorded dream — its own entity/table, entirely independent of the habit, event and
 * gym systems (no foreign keys into them, no code path here ever touches their tables). [date] is
 * the dream's date (defaults to whatever date was selected in Dreams Home when added, editable);
 * [recordedTime] is the epoch-millis moment it was first saved, used purely to order same-day
 * dreams newest-first without changing when the user edits one later. The dateEpochDay index here
 * must match the one MIGRATION_15_16 creates — Room validates the migrated schema against this
 * annotation, not just against the raw SQL. */
@Entity(tableName = "dreams", indices = [Index("dateEpochDay")])
data class Dream(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateEpochDay: Long,
    val recordedTime: Long = System.currentTimeMillis(),
    val title: String = "",
    val description: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val status: DreamStatus = DreamStatus.SAVED,
)

package com.example.a2.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DreamDao {
    @Query("SELECT * FROM dreams WHERE status = :status ORDER BY dateEpochDay DESC, recordedTime DESC")
    fun dreamsByStatus(status: DreamStatus): Flow<List<Dream>>

    @Query("SELECT * FROM dreams WHERE status = :status AND dateEpochDay = :epochDay ORDER BY recordedTime DESC")
    fun dreamsForDateByStatus(status: DreamStatus, epochDay: Long): Flow<List<Dream>>

    @Query("SELECT * FROM dreams WHERE id = :id")
    fun byId(id: Long): Flow<Dream?>

    /** The one in-progress draft, if any — see [DreamStatus]. A one-shot suspend read rather than
     * a Flow: Record Dream only needs this once, to seed its local editable state when it opens. */
    @Query("SELECT * FROM dreams WHERE status = :status LIMIT 1")
    suspend fun singleByStatus(status: DreamStatus): Dream?

    @Insert
    suspend fun insert(dream: Dream): Long

    @Update
    suspend fun update(dream: Dream)

    @Delete
    suspend fun delete(dream: Dream)
}

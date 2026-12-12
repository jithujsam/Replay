package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.ListeningEvent
import kotlinx.coroutines.flow.Flow

@Dao
interface ListeningEventDao {

    @Query("SELECT * FROM listening_events ORDER BY playedAtEpochMs DESC")
    fun observeAllEvents(): Flow<List<ListeningEvent>>

    @Query("SELECT * FROM listening_events ORDER BY playedAtEpochMs DESC")
    suspend fun getAllEventsSnapshot(): List<ListeningEvent>

    @Query("SELECT dedupeKey FROM listening_events")
    suspend fun getAllDedupeKeys(): List<String>

    @Query(
        """
        SELECT * FROM listening_events 
        WHERE playedAtEpochMs BETWEEN :minEpochMs AND :maxEpochMs
        """
    )
    suspend fun getEventsInRange(minEpochMs: Long, maxEpochMs: Long): List<ListeningEvent>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(events: List<ListeningEvent>): List<Long>

    @Update
    suspend fun updateEvents(events: List<ListeningEvent>)

    @Query("DELETE FROM listening_events WHERE source = :source")
    suspend fun deleteBySource(source: String): Int

    @Query("DELETE FROM listening_events")
    suspend fun deleteAll(): Int

    @Query("SELECT COUNT(*) FROM listening_events")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM listening_events WHERE source = :source")
    fun observeCountBySource(source: String): Flow<Int>
}

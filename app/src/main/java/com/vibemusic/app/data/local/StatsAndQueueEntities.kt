package com.vibemusic.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.util.UUID

@Entity(
    tableName = "play_events",
    indices = [androidx.room.Index(value = ["syncId"], unique = true)]
)
data class PlayEventEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val trackId: Long,
    val title: String,
    val artist: String,
    val startedAt: Long = System.currentTimeMillis(),
    val listenedMs: Long = 0L,
    val completed: Boolean = false,
    @ColumnInfo(defaultValue = "''")
    val syncId: String = UUID.randomUUID().toString()
)

@Entity(tableName = "saved_queues")
data class SavedQueueEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val trackIdsJson: String,
    val currentIndex: Int = 0,
    val positionMs: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis()
)

data class ArtistStatRow(
    val artist: String,
    val totalMs: Long,
    val plays: Int
)

data class TrackStatRow(
    val trackId: Long,
    val title: String,
    val artist: String,
    val totalMs: Long,
    val plays: Int
)

@Dao
interface StatsDao {
    @Insert
    suspend fun insertEvent(event: PlayEventEntity): Long

    @Update
    suspend fun updateEvent(event: PlayEventEntity)

    @Delete
    suspend fun deleteEvent(event: PlayEventEntity)

    @Query("SELECT * FROM play_events WHERE syncId = :syncId LIMIT 1")
    suspend fun getEventBySyncId(syncId: String): PlayEventEntity?

    @Query("SELECT * FROM play_events WHERE startedAt >= :sinceMs AND (listenedMs >= 15000 OR completed = 1) ORDER BY startedAt DESC")
    suspend fun getEventsSince(sinceMs: Long): List<PlayEventEntity>

    @Query("SELECT * FROM play_events WHERE listenedMs >= 15000 OR completed = 1 ORDER BY startedAt DESC LIMIT 200")
    suspend fun getEligibleEventsForLibrarySync(): List<PlayEventEntity>

    @Query("SELECT * FROM play_events ORDER BY startedAt DESC")
    fun observeAllEvents(): Flow<List<PlayEventEntity>>

    @Query("SELECT COALESCE(SUM(listenedMs), 0) FROM play_events WHERE startedAt >= :sinceMs AND (listenedMs >= 10000 OR completed = 1)")
    suspend fun getTotalListenMsSince(sinceMs: Long): Long

    @Query(
        "SELECT artist, SUM(listenedMs) AS totalMs, COUNT(*) AS plays " +
            "FROM play_events WHERE startedAt >= :sinceMs AND artist != '' AND (listenedMs >= 15000 OR completed = 1) " +
            "GROUP BY artist ORDER BY totalMs DESC, plays DESC LIMIT 10"
    )
    suspend fun getTopArtistsSince(sinceMs: Long): List<ArtistStatRow>

    @Query(
        "SELECT trackId, title, artist, SUM(listenedMs) AS totalMs, COUNT(*) AS plays " +
            "FROM play_events WHERE startedAt >= :sinceMs AND (listenedMs >= 15000 OR completed = 1) " +
            "GROUP BY title, artist ORDER BY totalMs DESC, plays DESC LIMIT 10"
    )
    suspend fun getTopTracksSince(sinceMs: Long): List<TrackStatRow>

    @Query("DELETE FROM play_events")
    suspend fun clearAll()
}

@Dao
interface SavedQueueDao {
    @Query("SELECT * FROM saved_queues ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<SavedQueueEntity>>

    @Query("SELECT * FROM saved_queues ORDER BY updatedAt DESC")
    suspend fun getAllOnce(): List<SavedQueueEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(queue: SavedQueueEntity): Long

    @Delete
    suspend fun delete(queue: SavedQueueEntity)
}

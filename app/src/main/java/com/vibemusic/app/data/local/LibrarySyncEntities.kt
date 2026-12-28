package com.vibemusic.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.util.UUID

/**
 * Local sync metadata is scoped to the Supabase auth user ID.
 * No credentials, local media paths or playable URLs are stored here.
 */
@Entity(tableName = "library_sync_state")
data class LibrarySyncStateEntity(
    @PrimaryKey
    val userId: String,
    val lastServerRevision: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "0")
    val initialSnapshotQueued: Boolean = false
)

@Entity(
    tableName = "library_track_mappings",
    primaryKeys = ["userId", "provider", "providerTrackId"],
    indices = [Index(value = ["userId", "localTrackId"], unique = true)]
)
data class LibraryTrackMappingEntity(
    val userId: String,
    val provider: String,
    val providerTrackId: String,
    val cloudTrackId: String,
    val localTrackId: Long? = null,
    val serverRevision: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "library_sync_outbox",
    indices = [
        Index(value = ["userId", "status", "createdAt"]),
        Index(value = ["userId", "entityType"])
    ]
)
data class LibrarySyncOutboxEntity(
    @PrimaryKey
    val operationId: String = UUID.randomUUID().toString(),
    val userId: String,
    val entityType: String,
    val entityId: String,
    val operation: String,
    val payloadJson: String,
    val baseServerRevision: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val attemptCount: Int = 0,
    val lastError: String? = null,
    val status: String = "pending"
)

@Entity(
    tableName = "library_sync_inbox",
    primaryKeys = ["userId", "serverRevision"],
    indices = [Index(value = ["userId", "appliedAt", "serverRevision"])]
)
data class LibrarySyncInboxEntity(
    val userId: String,
    val serverRevision: Long,
    val entityType: String,
    val entityId: String,
    val operation: String,
    val payloadJson: String,
    val receivedAt: Long = System.currentTimeMillis(),
    val appliedAt: Long? = null
)

@Dao
interface LibrarySyncDao {
    @Query("SELECT * FROM library_sync_state WHERE userId = :userId")
    suspend fun getState(userId: String): LibrarySyncStateEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun stageChanges(changes: List<LibrarySyncInboxEntity>): List<Long>

    @Query("SELECT * FROM library_sync_inbox WHERE userId = :userId AND appliedAt IS NULL ORDER BY serverRevision ASC LIMIT :limit")
    suspend fun getUnappliedChanges(userId: String, limit: Int): List<LibrarySyncInboxEntity>

    @Query("UPDATE library_sync_inbox SET appliedAt = :appliedAt WHERE userId = :userId AND serverRevision = :revision AND appliedAt IS NULL")
    suspend fun markChangeApplied(userId: String, revision: Long, appliedAt: Long): Int


    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertStateIfAbsent(state: LibrarySyncStateEntity): Long

    @Query("UPDATE library_sync_state SET initialSnapshotQueued = 1, updatedAt = :updatedAt WHERE userId = :userId AND initialSnapshotQueued = 0")
    suspend fun markInitialSnapshotQueued(userId: String, updatedAt: Long): Int

    // Cursor updates are monotonic: a slower overlapping sync must never move it backwards.
    @Query("UPDATE library_sync_state SET lastServerRevision = :revision, updatedAt = :updatedAt WHERE userId = :userId AND lastServerRevision <= :revision")
    suspend fun advanceCursor(userId: String, revision: Long, updatedAt: Long): Int

    @Query("SELECT * FROM library_track_mappings WHERE userId = :userId AND provider = :provider AND providerTrackId = :providerTrackId")
    suspend fun getMapping(userId: String, provider: String, providerTrackId: String): LibraryTrackMappingEntity?

    @Query("SELECT * FROM library_track_mappings WHERE userId = :userId AND localTrackId = :localTrackId")
    suspend fun getMappingForLocalTrack(userId: String, localTrackId: Long): LibraryTrackMappingEntity?

    @Query("SELECT * FROM library_track_mappings WHERE localTrackId = :localTrackId")
    suspend fun getMappingsForLocalTrackAnyUser(localTrackId: Long): List<LibraryTrackMappingEntity>

    @Query("SELECT * FROM library_track_mappings WHERE userId = :userId AND cloudTrackId = :cloudTrackId LIMIT 1")
    suspend fun getMappingByCloudTrackId(userId: String, cloudTrackId: String): LibraryTrackMappingEntity?

    @Query("DELETE FROM library_track_mappings WHERE userId = :userId AND provider = :provider AND providerTrackId = :providerTrackId")
    suspend fun deleteMapping(userId: String, provider: String, providerTrackId: String): Int

    @Query("UPDATE library_track_mappings SET localTrackId = :newLocalTrackId, updatedAt = :updatedAt WHERE userId = :userId AND provider = :provider AND providerTrackId = :providerTrackId")
    suspend fun updateMappingLocalTrackId(
        userId: String,
        provider: String,
        providerTrackId: String,
        newLocalTrackId: Long,
        updatedAt: Long = System.currentTimeMillis()
    ): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMapping(mapping: LibraryTrackMappingEntity): Long

    @Update
    suspend fun updateMapping(mapping: LibraryTrackMappingEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun enqueue(operation: LibrarySyncOutboxEntity): Long

    @Query("SELECT EXISTS(SELECT 1 FROM library_sync_outbox WHERE userId = :userId AND entityType = :entityType AND entityId = :entityId AND operation = :operation)")
    suspend fun hasUnacknowledgedOperation(userId: String, entityType: String, entityId: String, operation: String): Boolean

    @Query("SELECT * FROM library_sync_outbox WHERE userId = :userId AND status = 'pending' ORDER BY createdAt ASC, operationId ASC LIMIT :limit")
    suspend fun getPending(userId: String, limit: Int): List<LibrarySyncOutboxEntity>

    @Query("SELECT COUNT(*) FROM library_sync_outbox WHERE userId = :userId AND status = 'blocked'")
    suspend fun getBlockedCount(userId: String): Int

    @Query("SELECT COUNT(*) FROM library_sync_outbox WHERE userId = :userId AND status = 'pending'")
    fun observePendingCount(userId: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM library_sync_outbox WHERE userId = :userId AND status = 'pending'")
    suspend fun getPendingCount(userId: String): Int

    @Query("UPDATE library_sync_outbox SET attemptCount = attemptCount + 1, lastError = :error, status = :status WHERE userId = :userId AND operationId = :operationId")
    suspend fun recordAttempt(userId: String, operationId: String, error: String?, status: String): Int

    @Query("DELETE FROM library_sync_outbox WHERE userId = :userId AND operationId = :operationId")
    suspend fun acknowledge(userId: String, operationId: String): Int

    @Query("DELETE FROM library_sync_outbox WHERE userId = :userId AND entityType = :entityType AND entityId = :entityId AND status = 'pending'")
    suspend fun discardPendingEntity(userId: String, entityType: String, entityId: String): Int
}

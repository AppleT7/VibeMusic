package com.vibemusic.app.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "community_tracks")
data class CommunityTrackEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val artist: String,
    val genre: String = "Независимый",
    val description: String = "",
    val socialLink: String = "",
    val durationMs: Long = 0L,
    val uri: String,
    val filePath: String,
    val artworkUri: String? = null,
    val playsCount: Int = 0,
    val likesCount: Int = 0,
    val isLikedByMe: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val remoteId: String = "",
    val uploaderId: String = "",
    val uploaderPublicId: String = "",
    val moderationStatus: String = "approved",
    val isArtistVerified: Boolean = false,
    val reportsCount: Int = 0
)

@Dao
interface CommunityTrackDao {
    @Query("SELECT * FROM community_tracks ORDER BY (likesCount * 3 + playsCount) DESC, createdAt DESC")
    fun observeAll(): Flow<List<CommunityTrackEntity>>

    @Query("SELECT * FROM community_tracks WHERE remoteId = :remoteId LIMIT 1")
    suspend fun getByRemoteId(remoteId: String): CommunityTrackEntity?

    @Query("SELECT * FROM community_tracks WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): CommunityTrackEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(track: CommunityTrackEntity): Long

    @Query("UPDATE community_tracks SET playsCount = playsCount + 1 WHERE id = :id")
    suspend fun incrementPlays(id: Long)

    @Query("UPDATE community_tracks SET isLikedByMe = :liked, likesCount = MAX(0, likesCount + :delta) WHERE id = :id")
    suspend fun toggleLike(id: Long, liked: Boolean, delta: Int)

    @Query("SELECT * FROM community_tracks ORDER BY (likesCount * 3 + playsCount) DESC, createdAt DESC")
    suspend fun getAllOnce(): List<CommunityTrackEntity>

    @Query("UPDATE community_tracks SET reportsCount = reportsCount + 1 WHERE id = :id")
    suspend fun reportTrack(id: Long)

    @Delete
    suspend fun delete(track: CommunityTrackEntity)

    @Query("DELETE FROM community_tracks WHERE uploaderId = :uploaderId")
    suspend fun deleteByUploaderId(uploaderId: String)
}

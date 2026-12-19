package com.vibemusic.app.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackDao {
    @Query("SELECT * FROM tracks ORDER BY addedAt DESC")
    fun observeAllTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks")
    suspend fun getAllTracksOnce(): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE isFavorite = 1 ORDER BY addedAt DESC")
    fun observeFavoriteTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE source = :source ORDER BY addedAt DESC")
    fun observeBySource(source: TrackSource): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE lastPlayedAt > 0 ORDER BY lastPlayedAt DESC LIMIT :limit")
    fun observeRecentTracks(limit: Int = 12): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE playCount > 0 ORDER BY playCount DESC LIMIT :limit")
    fun observeMostPlayed(limit: Int = 12): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE uri = :uri LIMIT 1")
    suspend fun getByUri(uri: String): TrackEntity?

    @Query("SELECT * FROM tracks WHERE remoteId = :remoteId LIMIT 1")
    suspend fun getByRemoteId(remoteId: String): TrackEntity?

    @Query("SELECT remoteId FROM tracks WHERE remoteId IS NOT NULL AND source = 'DOWNLOADED'")
    fun observeDownloadedRemoteIds(): Flow<List<String>>

    @Query("SELECT * FROM tracks WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): TrackEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(track: TrackEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(tracks: List<TrackEntity>): List<Long>

    @Update
    suspend fun update(track: TrackEntity)

    @Query("UPDATE tracks SET isFavorite = :favorite WHERE id = :trackId")
    suspend fun setFavorite(trackId: Long, favorite: Boolean)

    @Query("UPDATE tracks SET isFavorite = 1")
    suspend fun markAllFavorites()

    @Query("UPDATE tracks SET playCount = playCount + 1, lastPlayedAt = :timestamp WHERE id = :trackId")
    suspend fun markPlayed(trackId: Long, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE tracks SET lastPlayedAt = :timestamp WHERE id = :trackId")
    suspend fun touchLastPlayed(trackId: Long, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE tracks SET lyrics = :lyrics WHERE id = :trackId")
    suspend fun updateLyrics(trackId: Long, lyrics: String)

    @Query("UPDATE tracks SET waveformJson = :waveformJson WHERE id = :trackId")
    suspend fun updateWaveform(trackId: Long, waveformJson: String)

    @Query("UPDATE tracks SET lyricsOffsetMs = :offsetMs WHERE id = :trackId")
    suspend fun updateLyricsOffset(trackId: Long, offsetMs: Long)

    @Query("UPDATE tracks SET moodTags = :tags WHERE id = :trackId")
    suspend fun updateMoodTags(trackId: Long, tags: String)

    @Query("UPDATE tracks SET dislikedInWave = :disliked WHERE id = :trackId")
    suspend fun setDislikedInWave(trackId: Long, disliked: Boolean)

    @Query("UPDATE tracks SET totalListenMs = totalListenMs + :deltaMs WHERE id = :trackId")
    suspend fun addListenTime(trackId: Long, deltaMs: Long)

    @Query("UPDATE tracks SET skipCount = skipCount + 1 WHERE id = :trackId")
    suspend fun incrementSkipCount(trackId: Long)

    @Delete
    suspend fun delete(track: TrackEntity)

    @Query("DELETE FROM tracks WHERE source = :source AND uri NOT IN (:existingUris)")
    suspend fun deleteMissingLocalTracks(source: TrackSource, existingUris: List<String>)
}

package com.vibemusic.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

enum class TrackSource {
    LOCAL,
    DOWNLOADED,
    // Metadata-only row mirrored from another signed-in device; never a playable source.
    SYNCED
}

@Entity(tableName = "tracks")
data class TrackEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val uri: String,
    val filePath: String = "",
    val artworkUri: String? = null,
    val source: TrackSource = TrackSource.LOCAL,
    val remoteId: String? = null,
    // Preserve the actual search provider. Legacy rows remain blank rather than guessed.
    @ColumnInfo(defaultValue = "''")
    val remoteProvider: String = "",
    val isFavorite: Boolean = false,
    val playCount: Int = 0,
    val addedAt: Long = System.currentTimeMillis(),
    val lastPlayedAt: Long = 0L,
    val lyrics: String? = null,
    val moodTags: String = "",
    val waveformJson: String? = null,
    val lyricsOffsetMs: Long = 0L,
    val dislikedInWave: Boolean = false,
    val totalListenMs: Long = 0L,
    val skipCount: Int = 0
)

package com.vibemusic.app.data.local

import android.content.Context
import androidx.room.Database
import java.util.UUID
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

class Converters {
    @TypeConverter
    fun fromTrackSource(value: TrackSource): String = value.name

    @TypeConverter
    fun toTrackSource(value: String): TrackSource =
        runCatching { TrackSource.valueOf(value) }.getOrDefault(TrackSource.LOCAL)
}

@Database(
    entities = [
        TrackEntity::class,
        PlaylistEntity::class,
        PlaylistTrackCrossRef::class,
        PlayEventEntity::class,
        SavedQueueEntity::class,
        CommunityTrackEntity::class,
        FriendEntity::class,
        ChatMessageEntity::class
    ],
    version = 7,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun statsDao(): StatsDao
    abstract fun savedQueueDao(): SavedQueueDao
    abstract fun communityTrackDao(): CommunityTrackDao
    abstract fun socialDao(): SocialDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN moodTags TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE tracks ADD COLUMN waveformJson TEXT")
                db.execSQL("ALTER TABLE tracks ADD COLUMN lyricsOffsetMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tracks ADD COLUMN dislikedInWave INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tracks ADD COLUMN totalListenMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tracks ADD COLUMN skipCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS play_events (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        trackId INTEGER NOT NULL,
                        title TEXT NOT NULL,
                        artist TEXT NOT NULL,
                        startedAt INTEGER NOT NULL,
                        listenedMs INTEGER NOT NULL,
                        completed INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS saved_queues (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        trackIdsJson TEXT NOT NULL,
                        currentIndex INTEGER NOT NULL,
                        positionMs INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS community_tracks (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        title TEXT NOT NULL,
                        artist TEXT NOT NULL,
                        genre TEXT NOT NULL DEFAULT 'Независимый',
                        description TEXT NOT NULL DEFAULT '',
                        socialLink TEXT NOT NULL DEFAULT '',
                        durationMs INTEGER NOT NULL DEFAULT 0,
                        uri TEXT NOT NULL,
                        filePath TEXT NOT NULL,
                        artworkUri TEXT,
                        playsCount INTEGER NOT NULL DEFAULT 0,
                        likesCount INTEGER NOT NULL DEFAULT 0,
                        isLikedByMe INTEGER NOT NULL DEFAULT 0,
                        createdAt INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE community_tracks ADD COLUMN remoteId TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS friends (
                        id TEXT PRIMARY KEY NOT NULL,
                        username TEXT NOT NULL,
                        displayName TEXT NOT NULL,
                        bio TEXT NOT NULL,
                        avatarUrl TEXT,
                        status TEXT NOT NULL,
                        nowPlayingTitle TEXT NOT NULL,
                        nowPlayingArtist TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS chat_messages (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        remoteId TEXT NOT NULL,
                        peerId TEXT NOT NULL,
                        senderId TEXT NOT NULL,
                        isMine INTEGER NOT NULL,
                        body TEXT NOT NULL,
                        msgType TEXT NOT NULL,
                        payloadJson TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE friends ADD COLUMN publicId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE community_tracks ADD COLUMN uploaderId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE community_tracks ADD COLUMN uploaderPublicId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE community_tracks ADD COLUMN moderationStatus TEXT NOT NULL DEFAULT 'approved'")
                db.execSQL("ALTER TABLE community_tracks ADD COLUMN isArtistVerified INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE community_tracks ADD COLUMN reportsCount INTEGER NOT NULL DEFAULT 0")
            }
        }


        /**
         * Adds stable sync identifiers while preserving all existing local primary keys,
         * playlist membership keys and foreign-key relationships.
         */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE playlists ADD COLUMN syncId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE playlist_tracks ADD COLUMN syncId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE play_events ADD COLUMN syncId TEXT NOT NULL DEFAULT ''")

                val playlistIds = mutableListOf<Long>()
                db.query("SELECT id FROM playlists").use { cursor ->
                    val idColumn = cursor.getColumnIndexOrThrow("id")
                    while (cursor.moveToNext()) playlistIds += cursor.getLong(idColumn)
                }
                playlistIds.forEach { id ->
                    db.execSQL(
                        "UPDATE playlists SET syncId = ? WHERE id = ?",
                        arrayOf(UUID.randomUUID().toString(), id)
                    )
                }

                val playlistItems = mutableListOf<Pair<Long, Long>>()
                db.query("SELECT playlistId, trackId FROM playlist_tracks").use { cursor ->
                    val playlistColumn = cursor.getColumnIndexOrThrow("playlistId")
                    val trackColumn = cursor.getColumnIndexOrThrow("trackId")
                    while (cursor.moveToNext()) {
                        playlistItems += cursor.getLong(playlistColumn) to cursor.getLong(trackColumn)
                    }
                }
                playlistItems.forEach { (playlistId, trackId) ->
                    db.execSQL(
                        "UPDATE playlist_tracks SET syncId = ? WHERE playlistId = ? AND trackId = ?",
                        arrayOf(UUID.randomUUID().toString(), playlistId, trackId)
                    )
                }

                val playEventIds = mutableListOf<Long>()
                db.query("SELECT id FROM play_events").use { cursor ->
                    val idColumn = cursor.getColumnIndexOrThrow("id")
                    while (cursor.moveToNext()) playEventIds += cursor.getLong(idColumn)
                }
                playEventIds.forEach { id ->
                    db.execSQL(
                        "UPDATE play_events SET syncId = ? WHERE id = ?",
                        arrayOf(UUID.randomUUID().toString(), id)
                    )
                }

                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_playlists_syncId ON playlists(syncId)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_playlist_tracks_syncId ON playlist_tracks(syncId)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_play_events_syncId ON play_events(syncId)")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "vibemusic.db"
                )
                    .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

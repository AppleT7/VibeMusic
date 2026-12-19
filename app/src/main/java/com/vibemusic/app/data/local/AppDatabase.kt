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
        ChatMessageEntity::class,
        LibrarySyncStateEntity::class,
        LibraryTrackMappingEntity::class,
        LibrarySyncOutboxEntity::class,
        LibrarySyncInboxEntity::class
    ],
    version = 11,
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
    abstract fun librarySyncDao(): LibrarySyncDao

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


        /**
         * Creates an account-scoped cursor, provider-to-cloud mapping table and durable
         * outbox. No existing music rows are copied or rewritten by this migration.
         */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS library_sync_state (
                        userId TEXT NOT NULL,
                        lastServerRevision INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        PRIMARY KEY(userId)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS library_track_mappings (
                        userId TEXT NOT NULL,
                        provider TEXT NOT NULL,
                        providerTrackId TEXT NOT NULL,
                        cloudTrackId TEXT NOT NULL,
                        localTrackId INTEGER,
                        serverRevision INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        PRIMARY KEY(userId, provider, providerTrackId)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE UNIQUE INDEX IF NOT EXISTS index_library_track_mappings_userId_localTrackId
                    ON library_track_mappings(userId, localTrackId)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS library_sync_outbox (
                        operationId TEXT NOT NULL,
                        userId TEXT NOT NULL,
                        entityType TEXT NOT NULL,
                        entityId TEXT NOT NULL,
                        operation TEXT NOT NULL,
                        payloadJson TEXT NOT NULL,
                        baseServerRevision INTEGER,
                        createdAt INTEGER NOT NULL,
                        attemptCount INTEGER NOT NULL,
                        lastError TEXT,
                        status TEXT NOT NULL,
                        PRIMARY KEY(operationId)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS index_library_sync_outbox_userId_status_createdAt
                    ON library_sync_outbox(userId, status, createdAt)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS index_library_sync_outbox_userId_entityType
                    ON library_sync_outbox(userId, entityType)
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Older raw YouTube IDs are ambiguous, so the new column intentionally defaults blank.
                db.execSQL("ALTER TABLE tracks ADD COLUMN remoteProvider TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS library_sync_inbox (
                        userId TEXT NOT NULL,
                        serverRevision INTEGER NOT NULL,
                        entityType TEXT NOT NULL,
                        entityId TEXT NOT NULL,
                        operation TEXT NOT NULL,
                        payloadJson TEXT NOT NULL,
                        receivedAt INTEGER NOT NULL,
                        appliedAt INTEGER,
                        PRIMARY KEY(userId, serverRevision)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS index_library_sync_inbox_userId_appliedAt_serverRevision
                    ON library_sync_inbox(userId, appliedAt, serverRevision)
                    """.trimIndent()
                )
            }
        }

        /**
         * Tracks whether this account has had its pre-existing local collection
         * queued for its first manual sync. The default keeps all existing accounts
         * eligible for exactly one bootstrap after upgrading.
         */
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE library_sync_state ADD COLUMN initialSnapshotQueued INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "vibemusic.db"
                )
                    .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11)
                    // Never erase a user's music library as an implicit response to a missing migration.
                    // An unsupported schema must fail visibly and be repaired with an explicit migration.
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

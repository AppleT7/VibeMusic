#!/usr/bin/env python3
"""Static and SQLite-fixture checks for Android Room migrations 6 -> 7 -> 8 -> 9 -> 10 -> 11."""
from pathlib import Path
import re
import sqlite3
import uuid

ROOT = Path(__file__).resolve().parents[1]
DB = (ROOT / "app/src/main/java/com/vibemusic/app/data/local/AppDatabase.kt").read_text(encoding="utf-8")
PLAYLIST = (ROOT / "app/src/main/java/com/vibemusic/app/data/local/PlaylistEntity.kt").read_text(encoding="utf-8")
STATS = (ROOT / "app/src/main/java/com/vibemusic/app/data/local/StatsAndQueueEntities.kt").read_text(encoding="utf-8")
TRACK = (ROOT / "app/src/main/java/com/vibemusic/app/data/local/TrackEntity.kt").read_text(encoding="utf-8")
SYNC = (ROOT / "app/src/main/java/com/vibemusic/app/data/local/LibrarySyncEntities.kt").read_text(encoding="utf-8")
PRODUCER = (ROOT / "app/src/main/java/com/vibemusic/app/data/repository/LibrarySyncOutboxProducer.kt").read_text(encoding="utf-8")
REPOSITORY = (ROOT / "app/src/main/java/com/vibemusic/app/data/repository/SocialRepository.kt").read_text(encoding="utf-8")

checks = {
    "Room version advanced to 11": bool(re.search(r"version\s*=\s*11\s*,", DB)),
    "8->9 migration declared": "Migration(8, 9)" in DB,
    "8->9 migration registered": "MIGRATION_8_9, MIGRATION_9_10" in DB,
    "9->10 migration declared": "Migration(9, 10)" in DB,
    "9->10 migration registered": "MIGRATION_9_10, MIGRATION_10_11" in DB,
    "10->11 migration declared": "Migration(10, 11)" in DB,
    "10->11 migration registered": "MIGRATION_10_11)" in DB,
    "first sync marker added additively": "ALTER TABLE library_sync_state ADD COLUMN initialSnapshotQueued INTEGER NOT NULL DEFAULT 0" in DB,
    "first sync marker entity default": "val initialSnapshotQueued: Boolean = false" in SYNC and "@ColumnInfo(defaultValue = \"0\")" in SYNC,
    "first sync marker account-scoped DAO update": "markInitialSnapshotQueued(userId: String, updatedAt: Long)" in SYNC and "WHERE userId = :userId AND initialSnapshotQueued = 0" in SYNC,
    "Android producer queues initial local snapshot": "suspend fun bootstrapExistingLibrary(): Int" in PRODUCER and "db.withTransaction" in PRODUCER,
    "Android bootstrap deduplicates all unacknowledged mutations": "hasUnacknowledgedOperation(userId: String, entityType: String, entityId: String, operation: String)" in SYNC and "deduplicateExisting && dao.hasUnacknowledgedOperation(" in PRODUCER,
    "Android normal collection edits are not deduplicated": "favoriteForUser(userId, track, isFavorite)" in PRODUCER and "playlistForUser(userId, playlist, deleted, previousName)" in PRODUCER and "playlistItemForUser(userId, playlist, item, track, deleted)" in PRODUCER and "historyForUser(userId, event, track)" in PRODUCER,
    "Android bootstrap explicitly enables snapshot deduplication": "favoriteForUser(userId, track, isFavorite = true, deduplicateExisting = true)" in PRODUCER and "playlistItemForUser(userId, playlist, membership, track, deduplicateExisting = true)" in PRODUCER and "historyForUser(userId, event, track, deduplicateExisting = true)" in PRODUCER,
    "Android first snapshot includes existing favourites": "tracks.filter { it.isFavorite }" in PRODUCER and "favoriteForUser(userId, track, isFavorite = true)" in PRODUCER,
    "Android first snapshot includes playlists and memberships": "getAllPlaylistsOnce()" in PRODUCER and "getAllCrossRefsOnce()" in PRODUCER and "playlistItemForUser(userId, playlist, membership, track)" in PRODUCER,
    "Android first snapshot includes qualified history": "getEligibleEventsForLibrarySync()" in PRODUCER and "historyForUser(userId, event, track)" in PRODUCER,
    "Android bootstrap uses provider-validated metadata snapshots": "LibrarySyncSnapshotFactory.playlistItem(playlist, membership, track)" in PRODUCER and "LibrarySyncSnapshotFactory.history(event, track)" in PRODUCER,
    "manual push bootstraps before draining": "libraryOutboxProducer.bootstrapExistingLibrary()" in REPOSITORY and REPOSITORY.index("libraryOutboxProducer.bootstrapExistingLibrary()") < REPOSITORY.index("librarySyncClient.pushPending("),
    "sync inbox table created": "CREATE TABLE IF NOT EXISTS library_sync_inbox" in DB,
    "sync inbox index created": "index_library_sync_inbox_userId_appliedAt_serverRevision" in DB,
    "sync inbox entity uses account and revision key": 'primaryKeys = ["userId", "serverRevision"]' in SYNC,
    "remote provider column added": "ALTER TABLE tracks ADD COLUMN remoteProvider TEXT NOT NULL DEFAULT ''" in DB,
    "TrackEntity persists an explicit provider": 'val remoteProvider: String = ""' in TRACK and "@ColumnInfo(defaultValue = \"''\")" in TRACK,
    "destructive fallback is disabled": "fallbackToDestructiveMigration()" not in DB,
    "6->7 migration declared": "Migration(6, 7)" in DB,
    "6->7 migration registered": "MIGRATION_6_7" in DB,
    "7->8 migration declared": "Migration(7, 8)" in DB,
    "7->8 migration registered": "MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11" in DB,
    "playlist UUID backfill": "UPDATE playlists SET syncId = ? WHERE id = ?" in DB,
    "playlist-item UUID backfill": "UPDATE playlist_tracks SET syncId = ? WHERE playlistId = ? AND trackId = ?" in DB,
    "play-event UUID backfill": "UPDATE play_events SET syncId = ? WHERE id = ?" in DB,
    "playlist unique UUID index": "index_playlists_syncId" in DB,
    "playlist-item unique UUID index": "index_playlist_tracks_syncId" in DB,
    "play-event unique UUID index": "index_play_events_syncId" in DB,
    "playlist UUID entity default": bool(re.search(r"val syncId: String = UUID\.randomUUID\(\)\.toString\(\)", PLAYLIST)),
    "play-event UUID entity default": bool(re.search(r"val syncId: String = UUID\.randomUUID\(\)\.toString\(\)", STATS)),
    "two playlist UUID SQL defaults": PLAYLIST.count("@ColumnInfo(defaultValue = \"''\")") == 2,
    "play-event UUID SQL default": "@ColumnInfo(defaultValue = \"''\")" in STATS,
    "old playlist numeric primary key retained": "val id: Long = 0" in PLAYLIST,
    "old play-event numeric primary key retained": "val id: Long = 0" in STATS,
    "old cross-reference composite primary key retained": 'primaryKeys = ["playlistId", "trackId"]' in PLAYLIST,
    "backfill reads rows before updating": "val playlistIds = mutableListOf<Long>()" in DB
        and "val playlistItems = mutableListOf<Pair<Long, Long>>()" in DB
        and "val playEventIds = mutableListOf<Long>()" in DB,
}
for label, ok in checks.items():
    print(("PASS" if ok else "FAIL") + ": " + label)
if not all(checks.values()):
    raise SystemExit(1)

# Execute an equivalent additive/backfill sequence against representative v6 tables.
# This checks data preservation and uniqueness; the Android CI build separately
# compiles the actual Room migration implementation.
connection = sqlite3.connect(":memory:")
connection.executescript("""
CREATE TABLE playlists (
    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
    name TEXT NOT NULL,
    description TEXT NOT NULL DEFAULT '',
    coverUri TEXT,
    createdAt INTEGER NOT NULL
);
CREATE TABLE playlist_tracks (
    playlistId INTEGER NOT NULL,
    trackId INTEGER NOT NULL,
    position INTEGER NOT NULL,
    addedAt INTEGER NOT NULL,
    PRIMARY KEY (playlistId, trackId)
);
CREATE TABLE play_events (
    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
    trackId INTEGER NOT NULL,
    title TEXT NOT NULL,
    artist TEXT NOT NULL,
    startedAt INTEGER NOT NULL,
    listenedMs INTEGER NOT NULL,
    completed INTEGER NOT NULL
);
INSERT INTO playlists(id, name, description, coverUri, createdAt) VALUES
    (7, 'Road', '', NULL, 100), (19, 'Focus', '', NULL, 200);
INSERT INTO playlist_tracks(playlistId, trackId, position, addedAt) VALUES
    (7, 101, 0, 100), (7, 102, 1, 101), (19, 103, 0, 200);
INSERT INTO play_events(id, trackId, title, artist, startedAt, listenedMs, completed) VALUES
    (11, 101, 'A', 'Artist', 100, 30000, 0),
    (12, 102, 'B', 'Artist', 200, 45000, 1);
""")
connection.executescript("""
ALTER TABLE playlists ADD COLUMN syncId TEXT NOT NULL DEFAULT '';
ALTER TABLE playlist_tracks ADD COLUMN syncId TEXT NOT NULL DEFAULT '';
ALTER TABLE play_events ADD COLUMN syncId TEXT NOT NULL DEFAULT '';
""")
playlist_ids = [row[0] for row in connection.execute("SELECT id FROM playlists").fetchall()]
for row_id in playlist_ids:
    connection.execute("UPDATE playlists SET syncId = ? WHERE id = ?", (str(uuid.uuid4()), row_id))
playlist_items = connection.execute("SELECT playlistId, trackId FROM playlist_tracks").fetchall()
for playlist_id, track_id in playlist_items:
    connection.execute(
        "UPDATE playlist_tracks SET syncId = ? WHERE playlistId = ? AND trackId = ?",
        (str(uuid.uuid4()), playlist_id, track_id),
    )
event_ids = [row[0] for row in connection.execute("SELECT id FROM play_events").fetchall()]
for row_id in event_ids:
    connection.execute("UPDATE play_events SET syncId = ? WHERE id = ?", (str(uuid.uuid4()), row_id))
connection.executescript("""
CREATE UNIQUE INDEX index_playlists_syncId ON playlists(syncId);
CREATE UNIQUE INDEX index_playlist_tracks_syncId ON playlist_tracks(syncId);
CREATE UNIQUE INDEX index_play_events_syncId ON play_events(syncId);
""")

assert connection.execute("SELECT id, name FROM playlists ORDER BY id").fetchall() == [(7, "Road"), (19, "Focus")]
assert connection.execute("SELECT playlistId, trackId, position FROM playlist_tracks ORDER BY playlistId, position").fetchall() == [
    (7, 101, 0), (7, 102, 1), (19, 103, 0)
]
assert connection.execute("SELECT id, trackId FROM play_events ORDER BY id").fetchall() == [(11, 101), (12, 102)]
for table in ("playlists", "playlist_tracks", "play_events"):
    values = [row[0] for row in connection.execute(f"SELECT syncId FROM {table}").fetchall()]
    assert all(values) and len(values) == len(set(values)), f"{table} UUID backfill is incomplete or duplicated"

print("Android Room 6->7 SQLite fixture migration checks passed.")


# The 7->8 sync queue and mapping tables are checked separately by
# scripts/check_android_library_sync_outbox.py.


# 8->9 is additive. Existing raw IDs remain unqualified because a YouTube video ID
# cannot be used to distinguish regular YouTube from YouTube Music.
provider_db = sqlite3.connect(":memory:")
provider_db.executescript("""
CREATE TABLE tracks (
  id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
  title TEXT NOT NULL,
  artist TEXT NOT NULL,
  remoteId TEXT
);
INSERT INTO tracks(id, title, artist, remoteId) VALUES
  (1, 'Legacy YouTube-shaped ID', 'Artist', 'dQw4w9WgXcQ'),
  (2, 'Legacy iTunes ID', 'Artist', 'itunes_321');
ALTER TABLE tracks ADD COLUMN remoteProvider TEXT NOT NULL DEFAULT '';
""")
assert provider_db.execute(
    "SELECT id, remoteId, remoteProvider FROM tracks ORDER BY id"
).fetchall() == [
    (1, "dQw4w9WgXcQ", ""),
    (2, "itunes_321", ""),
]
print("Android Room 8->9 explicit-provider migration fixture checks passed.")


# 9->10 durable change inbox fixture: revisions are isolated by account and pages
# can be staged before a cursor is committed, with an applied marker for the next phase.
inbox_db = sqlite3.connect(":memory:")
inbox_db.executescript("""
CREATE TABLE library_sync_inbox (
    userId TEXT NOT NULL,
    serverRevision INTEGER NOT NULL,
    entityType TEXT NOT NULL,
    entityId TEXT NOT NULL,
    operation TEXT NOT NULL,
    payloadJson TEXT NOT NULL,
    receivedAt INTEGER NOT NULL,
    appliedAt INTEGER,
    PRIMARY KEY (userId, serverRevision)
);
CREATE INDEX index_library_sync_inbox_userId_appliedAt_serverRevision
    ON library_sync_inbox(userId, appliedAt, serverRevision);
INSERT INTO library_sync_inbox VALUES
    ('user-a', 1, 'favorite', 'track-a', 'upsert', '{}', 100, NULL),
    ('user-a', 2, 'playlist', 'playlist-a', 'upsert', '{}', 101, NULL),
    ('user-b', 1, 'favorite', 'track-b', 'upsert', '{}', 102, NULL);
""")
# A retry of the same page cannot duplicate a revision for one account.
inbox_db.execute("INSERT OR IGNORE INTO library_sync_inbox VALUES(?,?,?,?,?,?,?,?)",
    ("user-a", 1, "favorite", "track-a", "upsert", "{}", 200, None))
assert inbox_db.execute("SELECT COUNT(*) FROM library_sync_inbox WHERE userId='user-a'").fetchone() == (2,)
assert inbox_db.execute(
    "SELECT serverRevision FROM library_sync_inbox WHERE userId=? AND appliedAt IS NULL ORDER BY serverRevision",
    ("user-a",),
).fetchall() == [(1,), (2,)]
inbox_db.execute(
    "UPDATE library_sync_inbox SET appliedAt=? WHERE userId=? AND serverRevision=? AND appliedAt IS NULL",
    (300, "user-a", 1),
)
assert inbox_db.execute(
    "SELECT serverRevision FROM library_sync_inbox WHERE userId=? AND appliedAt IS NULL ORDER BY serverRevision",
    ("user-a",),
).fetchall() == [(2,)]
assert inbox_db.execute(
    "SELECT appliedAt FROM library_sync_inbox WHERE userId=? AND serverRevision=1",
    ("user-b",),
).fetchone() == (None,)
print("Android Room 9->10 durable inbox fixture checks passed.")


# 10->11 adds one bootstrap marker without altering a user's existing cursor.
bootstrap_db = sqlite3.connect(":memory:")
bootstrap_db.executescript("""
CREATE TABLE library_sync_state (
    userId TEXT NOT NULL PRIMARY KEY,
    lastServerRevision INTEGER NOT NULL,
    updatedAt INTEGER NOT NULL
);
INSERT INTO library_sync_state(userId, lastServerRevision, updatedAt) VALUES
    ('user-a', 42, 100), ('user-b', 9, 200);
ALTER TABLE library_sync_state
    ADD COLUMN initialSnapshotQueued INTEGER NOT NULL DEFAULT 0;
""")
assert bootstrap_db.execute(
    "SELECT userId, lastServerRevision, updatedAt, initialSnapshotQueued FROM library_sync_state ORDER BY userId"
).fetchall() == [
    ("user-a", 42, 100, 0),
    ("user-b", 9, 200, 0),
]
assert bootstrap_db.execute(
    "UPDATE library_sync_state SET initialSnapshotQueued=1 WHERE userId='user-a' AND initialSnapshotQueued=0"
).rowcount == 1
assert bootstrap_db.execute(
    "SELECT initialSnapshotQueued FROM library_sync_state WHERE userId='user-a'"
).fetchone() == (1,)
assert bootstrap_db.execute(
    "SELECT initialSnapshotQueued FROM library_sync_state WHERE userId='user-b'"
).fetchone() == (0,)
print("Android Room 10->11 first-sync bootstrap marker fixture checks passed.")

#!/usr/bin/env python3
"""Static + SQLite-fixture guard for Android Room sync push, pull and apply paths."""
from pathlib import Path
import sqlite3

ROOT = Path(__file__).resolve().parents[1]
DB = (ROOT / "app/src/main/java/com/vibemusic/app/data/local/AppDatabase.kt").read_text(encoding="utf-8")
ENTITIES = (ROOT / "app/src/main/java/com/vibemusic/app/data/local/LibrarySyncEntities.kt").read_text(encoding="utf-8")
SNAPSHOTS = (ROOT / "app/src/main/java/com/vibemusic/app/data/remote/LibrarySyncSnapshotFactory.kt").read_text(encoding="utf-8")
SYNC_CLIENT = (ROOT / "app/src/main/java/com/vibemusic/app/data/remote/SupabaseLibrarySyncClient.kt").read_text(encoding="utf-8")
RETRY_POLICY = (ROOT / "app/src/main/java/com/vibemusic/app/data/remote/LibrarySyncRetryPolicy.kt").read_text(encoding="utf-8")
APPLIER = (ROOT / "app/src/main/java/com/vibemusic/app/data/repository/LibrarySyncInboxApplier.kt").read_text(encoding="utf-8")
TRACKS = (ROOT / "app/src/main/java/com/vibemusic/app/data/local/TrackEntity.kt").read_text(encoding="utf-8")
PLAYER = (ROOT / "app/src/main/java/com/vibemusic/app/player/PlayerController.kt").read_text(encoding="utf-8")
MUSIC = (ROOT / "app/src/main/java/com/vibemusic/app/data/repository/MusicRepository.kt").read_text(encoding="utf-8")
PRODUCER = (ROOT / "app/src/main/java/com/vibemusic/app/data/repository/LibrarySyncOutboxProducer.kt").read_text(encoding="utf-8")
SOCIAL_REPOSITORY = (ROOT / "app/src/main/java/com/vibemusic/app/data/repository/SocialRepository.kt").read_text(encoding="utf-8")
VIEW_MODEL = (ROOT / "app/src/main/java/com/vibemusic/app/ui/state/MainViewModel.kt").read_text(encoding="utf-8")
LIBRARY_SCREEN = (ROOT / "app/src/main/java/com/vibemusic/app/ui/screens/LibraryScreen.kt").read_text(encoding="utf-8")
MAIN_ACTIVITY = (ROOT / "app/src/main/java/com/vibemusic/app/MainActivity.kt").read_text(encoding="utf-8")

checks = {
    "Room version 11": "version = 11" in DB,
    "8->9 migration registered": "MIGRATION_8_9, MIGRATION_9_10" in DB,
    "9->10 migration declared": "Migration(9, 10)" in DB,
    "9->10 migration registered": "MIGRATION_9_10, MIGRATION_10_11" in DB,
    "10->11 migration declared": "Migration(10, 11)" in DB,
    "10->11 migration registered": "MIGRATION_10_11)" in DB,
    "first sync marker is account-scoped": "initialSnapshotQueued" in DB and "initialSnapshotQueued" in ENTITIES,
    "7->8 migration declared": "Migration(7, 8)" in DB,
    "7->8 migration registered": "MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11" in DB,
    "sync-state table created": "CREATE TABLE IF NOT EXISTS library_sync_state" in DB,
    "provider mapping table created": "CREATE TABLE IF NOT EXISTS library_track_mappings" in DB,
    "outbox table created": "CREATE TABLE IF NOT EXISTS library_sync_outbox" in DB,
    "change inbox table created": "CREATE TABLE IF NOT EXISTS library_sync_inbox" in DB,
    "change inbox index created": "index_library_sync_inbox_userId_appliedAt_serverRevision" in DB,
    "change inbox entity exists": "data class LibrarySyncInboxEntity" in ENTITIES,
    "change inbox account/revision primary key": 'primaryKeys = ["userId", "serverRevision"]' in ENTITIES,
    "pending inbox reads are account-scoped and ordered": "WHERE userId = :userId AND appliedAt IS NULL ORDER BY serverRevision ASC" in ENTITIES,
    "mapping unique index created": "index_library_track_mappings_userId_localTrackId" in DB,
    "outbox pending index created": "index_library_sync_outbox_userId_status_createdAt" in DB,
    "outbox entity index created": "index_library_sync_outbox_userId_entityType" in DB,
    "cursor DAO is user-scoped": "WHERE userId = :userId" in ENTITIES,
    "pending outbox DAO is user-scoped": "WHERE userId = :userId AND status = 'pending'" in ENTITIES,
    "server revision cursor cannot move backwards": "lastServerRevision <= :revision" in ENTITIES,
    "mapping DAO is user-scoped": "WHERE userId = :userId AND provider = :provider" in ENTITIES,
    "retry uses stable operation ID": "operationId" in ENTITIES,
    "entity source excludes token and media paths": all(x not in ENTITIES for x in ("accessToken", "refreshToken", "localPath", "filePath", "audioUrl")),
    "sync snapshots do not declare private path, stream or token fields": all(
        marker not in SNAPSHOTS
        for marker in (
            "val filePath:", "val localPath:", "val streamUrl:", "val audioUrl:",
            "val accessToken:", "val refreshToken:",
            '.put("filePath"', '.put("localPath"', '.put("streamUrl"', '.put("audioUrl"',
            '.put("accessToken"', '.put("refreshToken"',
        )
    ),
    "state entity exists": "data class LibrarySyncStateEntity" in ENTITIES,
    "mapping entity exists": "data class LibraryTrackMappingEntity" in ENTITIES,
    "outbox entity exists": "data class LibrarySyncOutboxEntity" in ENTITIES,
    "Supabase uploader handles all queued entity types": all(x in SYNC_CLIENT for x in ('"track"', '"favorite"', '"playlist"', '"playlist_item"', '"history_event"')),
    "Supabase uploader includes listening session fields": all(x in SYNC_CLIENT for x in ('"listened_ms"', '"completed"')),
    "Supabase uploader scopes database filters by current user": '"user_id=eq.' in SYNC_CLIENT,
    "change feed pull is account-scoped and cursor-based": '&user_id=eq.' in SYNC_CLIENT and '&server_revision=gt.$cursor' in SYNC_CLIENT,
    "change page is staged before cursor advance": "db.withTransaction {\n                    dao.stageChanges(staged)" in SYNC_CLIENT and "dao.advanceCursor(accountId, previousRevision" in SYNC_CLIENT,
    "playlist rename outbox stores the expected previous name": '"previous_name"' in PRODUCER,
    "playlist rename uses compare-and-swap instead of blind overwrite": '&name=eq.' in SYNC_CLIENT and "previousName" in SYNC_CLIENT,
    "stale playlist and membership tombstones are not silently restored": "stale upload was blocked" in SYNC_CLIENT,
    "Android cannot update tombstoned provider tracks": (
        'check(existing.isNull("deleted_at"))' in SYNC_CLIENT
        and "Track was deleted in the cloud library; stale upload was blocked" in SYNC_CLIENT
    ),
    "sync cancellation is rethrown rather than converted to a blocked operation": "catch (cancelled: CancellationException)" in SYNC_CLIENT and "if (failure is CancellationException)" in SYNC_CLIENT,
    "HTTP conflicts are blocked for explicit reconciliation": "httpStatusCode != null && httpStatusCode in setOf(401, 404, 408, 425, 429)" in RETRY_POLICY,
    "transport I/O failures remain retryable": "failure is IOException" in RETRY_POLICY and "librarySyncFailureStatus(" in SYNC_CLIENT,
    "Supabase uploader never serializes local paths, stream URLs or auth secrets": all(x not in SYNC_CLIENT for x in ("filePath", "localPath", "streamUrl", "audioUrl", "refreshToken", "service_role")),
    "history payload matches server listening metadata": all(x in PRODUCER for x in ('"played_at"', '"listened_ms"', '"completed"')),
    "manual sync orchestrates bounded push, pull and apply": "suspend fun syncLibraryOnce(" in SOCIAL_REPOSITORY and "flushLibraryOutbox(safePushSize, userId)" in SOCIAL_REPOSITORY and "stageLibraryChangePage(safePageSize, userId)" in SOCIAL_REPOSITORY and "applyStagedLibraryChanges(safePageSize, userId)" in SOCIAL_REPOSITORY,
    "manual sync drains retained inbox before pulling new pages": (
        "suspend fun drainStagedInbox(): Int" in SOCIAL_REPOSITORY
        and SOCIAL_REPOSITORY.count("applied += drainStagedInbox()") >= 2
        and "if (count < safePageSize) return total" in SOCIAL_REPOSITORY
    ),
    "manual sync reports blocked and incomplete operations": "getBlockedCount(userId)" in SOCIAL_REPOSITORY and "pushQueueRemaining" in SOCIAL_REPOSITORY and "pullLimitReached" in SOCIAL_REPOSITORY,
    "view model exposes an explicit sync action": "fun syncLibrary()" in VIEW_MODEL and "socialRepository.syncLibraryOnce()" in VIEW_MODEL and "_isLibrarySyncing" in VIEW_MODEL,
    "library UI exposes sync only for a configured cloud account": "canSyncLibrary" in LIBRARY_SCREEN and "onSyncLibrary" in LIBRARY_SCREEN and "isLibrarySyncing" in LIBRARY_SCREEN and "canSyncLibrary = accountState.isCloudAccount && accountState.isCloudConfigured" in MAIN_ACTIVITY and "onSyncLibrary = { vm.syncLibrary() }" in MAIN_ACTIVITY,
    "nullable artwork is serialized as non-null text": '.put("artwork_url", snapshot.artworkUrl.orEmpty())' in PRODUCER,
    "Room inbox applier supports every synced collection entity": all(x in APPLIER for x in ('"track"', '"favorite"', '"playlist"', '"playlist_item"', '"history_event"')),
    "Room inbox changes and acknowledgements are applied in one transaction": "db.withTransaction" in APPLIER and "markChangeApplied" in APPLIER,
    "Room inbox applier validates account ownership": 'payload.optString("user_id") == userId' in APPLIER and "change.userId == accountId" in APPLIER,
    "cloud-only tracks are metadata-only SYNCED rows": "source = TrackSource.SYNCED" in APPLIER and 'filePath = ""' in APPLIER and "vibemusic-sync://" in APPLIER,
    "identity resolution rejects non-provider matching": "fromDownloadedRemoteId(provider, providerTrackId)" in APPLIER and "coreTitleKey" not in APPLIER,
    "downloaded remote ID feed excludes metadata placeholders": "source = 'DOWNLOADED'" in (ROOT / "app/src/main/java/com/vibemusic/app/data/local/TrackDao.kt").read_text(encoding="utf-8"),
    "metadata-only rows are blocked from playback queue": "TrackSource.SYNCED" in PLAYER and "playable.isEmpty()" in PLAYER,
    "playback resolves synced rows only by provider identity": "resolvePlayableTracks" in MUSIC and "LibraryTrackIdentityResolver.fromDownloadedTrack(it) == identity" in MUSIC,
    "normal download duplicate search ignores metadata-only rows": "item.source != TrackSource.SYNCED" in MUSIC,
}
for label, ok in checks.items():
    print(("PASS" if ok else "FAIL") + ": " + label)
if not all(checks.values()):
    raise SystemExit(1)

db = sqlite3.connect(":memory:")
db.executescript("""
CREATE TABLE library_sync_state (
  userId TEXT NOT NULL PRIMARY KEY,
  lastServerRevision INTEGER NOT NULL,
  updatedAt INTEGER NOT NULL
);
CREATE TABLE library_track_mappings (
  userId TEXT NOT NULL,
  provider TEXT NOT NULL,
  providerTrackId TEXT NOT NULL,
  cloudTrackId TEXT NOT NULL,
  localTrackId INTEGER,
  serverRevision INTEGER NOT NULL,
  updatedAt INTEGER NOT NULL,
  PRIMARY KEY(userId, provider, providerTrackId)
);
CREATE UNIQUE INDEX index_library_track_mappings_userId_localTrackId
  ON library_track_mappings(userId, localTrackId);
CREATE TABLE library_sync_outbox (
  operationId TEXT NOT NULL PRIMARY KEY,
  userId TEXT NOT NULL,
  entityType TEXT NOT NULL,
  entityId TEXT NOT NULL,
  operation TEXT NOT NULL,
  payloadJson TEXT NOT NULL,
  baseServerRevision INTEGER,
  createdAt INTEGER NOT NULL,
  attemptCount INTEGER NOT NULL,
  lastError TEXT,
  status TEXT NOT NULL
);
CREATE INDEX index_library_sync_outbox_userId_status_createdAt
  ON library_sync_outbox(userId, status, createdAt);
CREATE INDEX index_library_sync_outbox_userId_entityType
  ON library_sync_outbox(userId, entityType);
""")
db.execute("INSERT INTO library_sync_state VALUES(?,?,?)", ("user-a", 12, 100))
db.execute("INSERT INTO library_sync_state VALUES(?,?,?)", ("user-b", 3, 110))
db.execute(
    "INSERT INTO library_track_mappings VALUES(?,?,?,?,?,?,?)",
    ("user-a", "itunes", "123", "cloud-a", 7, 12, 100),
)
db.execute(
    "INSERT INTO library_track_mappings VALUES(?,?,?,?,?,?,?)",
    ("user-b", "itunes", "123", "cloud-b", 7, 3, 110),
)
db.execute(
    "INSERT INTO library_sync_outbox VALUES(?,?,?,?,?,?,?,?,?,?,?)",
    ("op-a-1", "user-a", "favorite", "track-a", "upsert", "{}", 12, 100, 0, None, "pending"),
)
db.execute(
    "INSERT INTO library_sync_outbox VALUES(?,?,?,?,?,?,?,?,?,?,?)",
    ("op-b-1", "user-b", "favorite", "track-b", "upsert", "{}", 3, 110, 0, None, "pending"),
)
pending_a = db.execute(
    "SELECT operationId FROM library_sync_outbox WHERE userId = ? AND status = 'pending' ORDER BY createdAt",
    ("user-a",),
).fetchall()
assert pending_a == [("op-a-1",)]
assert db.execute(
    "SELECT cloudTrackId FROM library_track_mappings WHERE userId = ? AND provider = ? AND providerTrackId = ?",
    ("user-a", "itunes", "123"),
).fetchone() == ("cloud-a",)
assert db.execute(
    "SELECT cloudTrackId FROM library_track_mappings WHERE userId = ? AND provider = ? AND providerTrackId = ?",
    ("user-b", "itunes", "123"),
).fetchone() == ("cloud-b",)
try:
    db.execute(
        "INSERT INTO library_track_mappings VALUES(?,?,?,?,?,?,?)",
        ("user-a", "youtube", "video-id", "cloud-x", 7, 12, 120),
    )
    raise AssertionError("A local track can map to only one provider identity per account")
except sqlite3.IntegrityError:
    pass
try:
    db.execute(
        "INSERT INTO library_sync_outbox VALUES(?,?,?,?,?,?,?,?,?,?,?)",
        ("op-a-1", "user-a", "favorite", "other", "delete", "{}", 12, 101, 0, None, "pending"),
    )
    raise AssertionError("Outbox operation ID must be unique for idempotent retry")
except sqlite3.IntegrityError:
    pass

print("Android Room 7->8 outbox/account-isolation SQLite fixture checks passed.")


# Cursor monotonicity fixture: a delayed worker must not roll a newer cursor back.
cursor_db = sqlite3.connect(":memory:")
cursor_db.execute("""
CREATE TABLE library_sync_state (
  userId TEXT PRIMARY KEY NOT NULL,
  lastServerRevision INTEGER NOT NULL,
  updatedAt INTEGER NOT NULL
)
""")
cursor_db.execute("INSERT INTO library_sync_state VALUES(?,?,?)", ("user-a", 25, 100))
advanced = cursor_db.execute(
    "UPDATE library_sync_state SET lastServerRevision=?, updatedAt=? WHERE userId=? AND lastServerRevision <= ?",
    (31, 200, "user-a", 31),
).rowcount
assert advanced == 1
rolled_back = cursor_db.execute(
    "UPDATE library_sync_state SET lastServerRevision=?, updatedAt=? WHERE userId=? AND lastServerRevision <= ?",
    (27, 300, "user-a", 27),
).rowcount
assert rolled_back == 0
assert cursor_db.execute("SELECT lastServerRevision FROM library_sync_state WHERE userId='user-a'").fetchone() == (31,)
print("Android library-sync cursor monotonicity SQLite fixture check passed.")


# Durable inbox fixture: pages from different accounts cannot overlap or leak.
inbox_db = sqlite3.connect(":memory:")
inbox_db.execute("""
CREATE TABLE library_sync_inbox (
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
""")
inbox_db.executemany(
    "INSERT INTO library_sync_inbox VALUES(?,?,?,?,?,?,?,?)",
    [
        ("user-a", 1, "favorite", "track-a", "upsert", "{}", 10, None),
        ("user-a", 2, "playlist", "playlist-a", "upsert", "{}", 11, None),
        ("user-b", 1, "favorite", "track-b", "upsert", "{}", 12, None),
    ],
)
assert inbox_db.execute(
    "SELECT serverRevision FROM library_sync_inbox WHERE userId=? AND appliedAt IS NULL ORDER BY serverRevision",
    ("user-a",),
).fetchall() == [(1,), (2,)]
assert inbox_db.execute(
    "SELECT entityId FROM library_sync_inbox WHERE userId=? AND serverRevision=1",
    ("user-b",),
).fetchone() == ("track-b",)
try:
    inbox_db.execute(
        "INSERT INTO library_sync_inbox VALUES(?,?,?,?,?,?,?,?)",
        ("user-a", 1, "favorite", "other", "delete", "{}", 20, None),
    )
    raise AssertionError("An account revision must be unique in the durable inbox")
except sqlite3.IntegrityError:
    pass
print("Android durable sync inbox account isolation fixture checks passed.")

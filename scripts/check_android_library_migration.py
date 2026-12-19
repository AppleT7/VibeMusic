#!/usr/bin/env python3
"""Static guard for Android Room migration 6 -> 7 identity columns."""
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[1]
DB = (ROOT / "app/src/main/java/com/vibemusic/app/data/local/AppDatabase.kt").read_text(encoding="utf-8")
PLAYLIST = (ROOT / "app/src/main/java/com/vibemusic/app/data/local/PlaylistEntity.kt").read_text(encoding="utf-8")
STATS = (ROOT / "app/src/main/java/com/vibemusic/app/data/local/StatsAndQueueEntities.kt").read_text(encoding="utf-8")

checks = {
    "Room version advanced to 7": bool(re.search(r"version\s*=\s*7\s*,", DB)),
    "6->7 migration declared": "Migration(6, 7)" in DB,
    "6->7 migration registered": "MIGRATION_6_7)" in DB,
    "playlist UUID backfill": "UPDATE playlists SET syncId = ? WHERE id = ?" in DB,
    "playlist-item UUID backfill": "UPDATE playlist_tracks SET syncId = ? WHERE playlistId = ? AND trackId = ?" in DB,
    "play-event UUID backfill": "UPDATE play_events SET syncId = ? WHERE id = ?" in DB,
    "playlist unique UUID index": "index_playlists_syncId" in DB,
    "playlist-item unique UUID index": "index_playlist_tracks_syncId" in DB,
    "play-event unique UUID index": "index_play_events_syncId" in DB,
    "playlist UUID entity default": bool(re.search(r"val syncId: String = UUID\.randomUUID\(\)\.toString\(\)", PLAYLIST)),
    "play-event UUID entity default": bool(re.search(r"val syncId: String = UUID\.randomUUID\(\)\.toString\(\)", STATS)),
    "playlist SQL default declared": '@ColumnInfo(defaultValue = "''")' in PLAYLIST,
    "play-event SQL default declared": '@ColumnInfo(defaultValue = "''")' in STATS,
    "old playlist numeric primary key retained": "val id: Long = 0" in PLAYLIST,
    "old play-event numeric primary key retained": "val id: Long = 0" in STATS,
    "old cross-reference composite primary key retained": 'primaryKeys = ["playlistId", "trackId"]' in PLAYLIST,
}
for label, ok in checks.items():
    print(("PASS" if ok else "FAIL") + ": " + label)
if not all(checks.values()):
    raise SystemExit(1)
print("Android Room 6->7 migration source checks passed.")

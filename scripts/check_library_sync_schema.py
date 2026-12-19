#!/usr/bin/env python3
"""Static guard for the additive library-sync migration.

This checks parity between the migration and fresh-install schema and guards
against accidentally adding device-local paths or direct playback URLs.
It is not a substitute for applying the migration to a staging Supabase DB.
"""
from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parents[1]
MIGRATION = ROOT / "supabase/migrations/20261219_library_sync_foundation.sql"
SCHEMA = ROOT / "supabase_schema.sql"

migration = MIGRATION.read_text(encoding="utf-8")
schema = SCHEMA.read_text(encoding="utf-8")

start = "-- 7. User-owned cross-platform library sync foundation (see LIBRARY_SYNC_CONTRACT.md)"
if schema.count(start) != 1:
    raise SystemExit("Fresh-install schema must contain exactly one library-sync block marker")

schema_block = schema.split(start, 1)[1].strip()
if not schema_block.startswith("begin;") or not schema_block.endswith("commit;"):
    raise SystemExit("Fresh-install library-sync block must be transactional")

migration_parts = re.split(r"\n\nbegin;\s*\n", migration, maxsplit=1)
if len(migration_parts) != 2:
    raise SystemExit("Migration BEGIN block not found")
body_parts = re.split(r"\ncommit;\s*$", migration_parts[1], maxsplit=1)
if len(body_parts) != 2:
    raise SystemExit("Migration COMMIT block not found")
migration_body = body_parts[0].strip()
schema_body = schema_block[len("begin;"):].rsplit("commit;", 1)[0].strip()

if migration_body != schema_body:
    raise SystemExit("Library-sync migration and fresh-install schema have drifted")

for forbidden in ("local_path", "file_path", "content_uri", "stream_url", "audio_url", "service_role"):
    if forbidden in migration.lower():
        raise SystemExit(f"Forbidden local/private media field found in sync migration: {forbidden}")

required = (
    "user_library_sync_state",
    "user_library_tracks",
    "user_library_favorites",
    "user_library_playlists",
    "user_library_playlist_items",
    "user_library_history",
    "user_library_changes",
    "stamp_user_library_revision",
    "append_user_library_change",
    "listened_ms bigint not null default 0",
    "completed boolean not null default false",
    "grant insert (id, track_id, played_at, listened_ms, completed)",
)
for token in required:
    if token not in migration:
        raise SystemExit(f"Required library-sync object missing: {token}")

if "enable row level security" not in migration.lower():
    raise SystemExit("RLS enablement not found")
if re.search(r"grant\s+delete", migration, re.IGNORECASE):
    raise SystemExit("Hard DELETE grant is not permitted; use tombstones")

print("Library-sync migration/schema consistency checks passed.")

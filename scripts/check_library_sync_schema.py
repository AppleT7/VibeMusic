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
MIGRATION = ROOT / "supabase/migrations/20261219200444_library_sync_foundation.sql"
SCHEMA = ROOT / "supabase_schema.sql"
STAGING_WORKFLOW = ROOT / ".github/workflows/library-sync-staging.yml"
STAGING_TEST = ROOT / "scripts/test_library_sync_staging.py"
PUBLIC_API_HARDENING = ROOT / "supabase/migrations/20261220010000_public_api_privilege_hardening.sql"

MIGRATIONS_DIR = ROOT / "supabase/migrations"
migration_files = sorted(MIGRATIONS_DIR.glob("*.sql"))
migration_versions: list[str] = []
for migration_file in migration_files:
    match = re.match(r"^(\d{14})_", migration_file.name)
    if not match:
        raise SystemExit(
            f"Migration filename must start with a unique 14-digit timestamp: {migration_file.name}"
        )
    migration_versions.append(match.group(1))
if len(migration_versions) != len(set(migration_versions)):
    raise SystemExit("Supabase migration timestamps must be unique")

migration = MIGRATION.read_text(encoding="utf-8")
schema = SCHEMA.read_text(encoding="utf-8")
staging_workflow = STAGING_WORKFLOW.read_text(encoding="utf-8")
staging_test = STAGING_TEST.read_text(encoding="utf-8")
public_api_hardening = PUBLIC_API_HARDENING.read_text(encoding="utf-8")

start = "-- 7. User-owned cross-platform library sync foundation (see LIBRARY_SYNC_CONTRACT.md)"
if schema.count(start) != 1:
    raise SystemExit("Fresh-install schema must contain exactly one library-sync block marker")

hardening_marker = "-- Public API role privilege hardening"
if schema.count(hardening_marker) != 1:
    raise SystemExit("Fresh-install schema must contain exactly one public API hardening block marker")

schema_after_library = schema.split(start, 1)[1]
if hardening_marker not in schema_after_library:
    raise SystemExit("Public API hardening block must follow the library-sync schema block")
schema_block = schema_after_library.split(hardening_marker, 1)[0].strip()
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

# The bootstrap schema represents the final state after the foundation and
# performance migrations. Reverse only the performance migration's narrowly
# scoped edits to verify that its foundation portion still matches exactly.
schema_foundation_body = schema_body
schema_foundation_body = schema_foundation_body.replace(
    "using ((select auth.uid()) = user_id)",
    "using (auth.uid() = user_id)",
)
schema_foundation_body = schema_foundation_body.replace(
    "with check ((select auth.uid()) = user_id)",
    "with check (auth.uid() = user_id)",
)
schema_foundation_body = schema_foundation_body.replace(
    "create index if not exists idx_user_library_history_user_track\n"
    "    on public.user_library_history (user_id, track_id);\n",
    "",
)
schema_foundation_body = schema_foundation_body.replace(
    "create index if not exists idx_user_library_playlist_items_user_playlist\n"
    "    on public.user_library_playlist_items (user_id, playlist_id);\n",
    "",
)
schema_foundation_body = schema_foundation_body.replace(
    "create index if not exists idx_user_library_playlist_items_user_track\n"
    "    on public.user_library_playlist_items (user_id, track_id);\n",
    "",
)
if migration_body != schema_foundation_body:
    raise SystemExit("Library-sync foundation migration and bootstrap schema have drifted")

PERFORMANCE_MIGRATION = ROOT / "supabase/migrations/20261219200516_library_sync_policy_performance.sql"
performance_migration = PERFORMANCE_MIGRATION.read_text(encoding="utf-8")
performance_policies = re.findall(
    r"create\s+policy\b.*?;",
    performance_migration,
    re.IGNORECASE | re.DOTALL,
)
schema_policies = re.findall(
    r"create\s+policy\b.*?;",
    schema_block,
    re.IGNORECASE | re.DOTALL,
)

def normalize_sql(statement: str) -> str:
    return re.sub(r"\s+", " ", statement).strip().lower()

if len(performance_policies) != 17 or [
    normalize_sql(item) for item in performance_policies
] != [normalize_sql(item) for item in schema_policies]:
    raise SystemExit("Performance migration policies do not match all 17 bootstrap-schema policies")

for policy in performance_policies:
    without_scalar_uid = re.sub(
        r"\(\s*select\s+auth\.uid\(\)\s*\)",
        "",
        policy,
        flags=re.IGNORECASE,
    )
    if re.search(r"\bauth\.uid\s*\(", without_scalar_uid, re.IGNORECASE):
        raise SystemExit("A library-sync RLS policy uses a non-optimized direct auth.uid() call")

performance_indexes = re.findall(
    r"create\s+index\s+if\s+not\s+exists\s+idx_user_library_(?:history_user_track|playlist_items_user_track)\b.*?;",
    performance_migration,
    re.IGNORECASE | re.DOTALL,
)
schema_normalized = normalize_sql(schema_block)
if len(performance_indexes) != 2 or any(
    normalize_sql(index) not in schema_normalized for index in performance_indexes
):
    raise SystemExit("Dependent-row indexes from the performance migration are missing from the bootstrap schema")

PLAYLIST_FK_MIGRATION = ROOT / "supabase/migrations/20261219203457_library_sync_playlist_fk_index.sql"
playlist_fk_migration = PLAYLIST_FK_MIGRATION.read_text(encoding="utf-8")
playlist_fk_indexes = re.findall(
    r"create\s+index\s+if\s+not\s+exists\s+idx_user_library_playlist_items_user_playlist\b.*?;",
    playlist_fk_migration,
    re.IGNORECASE | re.DOTALL,
)
if len(playlist_fk_indexes) != 1 or normalize_sql(playlist_fk_indexes[0]) not in schema_normalized:
    raise SystemExit("Playlist-item foreign-key index is missing from the bootstrap schema or migration")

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
    "old.deleted_at is not null",
    "new.deleted_at is null",
    "tg_table_name <> 'user_library_favorites'",
    "Deleted library entities cannot be restored",
    "listened_ms bigint not null default 0",
    "completed boolean not null default false",
    "grant insert (id, track_id, played_at, listened_ms, completed)",
)
for token in required:
    if token not in migration:
        raise SystemExit(f"Required library-sync object missing: {token}")

# Both trigger functions write to server-owned tables. Keep SECURITY DEFINER
# explicit and pin search_path so authenticated callers can trigger the writes
# without receiving direct table privileges or exposing object-name resolution.
for sql_name, sql_text in (("migration", migration), ("fresh-install schema", schema)):
    for function_name in ("stamp_user_library_revision", "append_user_library_change"):
        pattern = (
            rf"create\s+or\s+replace\s+function\s+public\.{function_name}\s*\(\s*\)"
            rf"\s*returns\s+trigger\s+language\s+plpgsql"
            rf"\s+security\s+definer\s+set\s+search_path\s*=\s*public\s*,\s*pg_temp"
            rf"\s+as\s+\$\$"
        )
        if not re.search(pattern, sql_text, re.IGNORECASE | re.DOTALL):
            raise SystemExit(
                f"{sql_name} trigger function {function_name} must be SECURITY DEFINER "
                "with search_path pinned to public, pg_temp"
            )

if "enable row level security" not in migration.lower():
    raise SystemExit("RLS enablement not found")
if re.search(r"grant\s+delete", migration, re.IGNORECASE):
    raise SystemExit("Hard DELETE grant is not permitted; use tombstones")

# Public API hardening must remain represented in both migration and bootstrap schema.
hardening_required = (
    "revoke truncate, references, trigger on table",
    "from public, anon, authenticated",
    "public.guard_community_track_insert()",
    "public.guard_community_track_update()",
    "public.guard_profile_privilege_columns()",
    "public.handle_track_report_insert()",
    "public.reset_community_track_counters_before_insert()",
    "public.generate_vibe_public_id()",
    "public.normalize_artist_slug(text)",
    "revoke all on function public.delete_my_account() from public, anon",
    "grant execute on function public.delete_my_account() to authenticated",
    "security invoker",
    'create policy "Authenticated users read community tracks"',
    'using ((select auth.uid()) = user_id)',
    'with check ((select auth.uid()) = requester_id)',
)
for token in hardening_required:
    if token not in public_api_hardening:
        raise SystemExit(f"Public API hardening migration is missing: {token}")
hardening_schema_block = schema.split(hardening_marker, 1)[1]
if public_api_hardening.strip() not in hardening_schema_block:
    raise SystemExit("Fresh-install schema must include the complete public API hardening migration")

# The live RLS check is deliberately manual and protected by a dedicated environment.
workflow_required = (
    "workflow_dispatch:",
    "environment: staging",
    "SUPABASE_STAGING_PROJECT_REF",
    "SUPABASE_STAGING_URL",
    "SUPABASE_STAGING_ANON_KEY",
    "SUPABASE_STAGING_USER_A_EMAIL",
    "SUPABASE_STAGING_USER_A_PASSWORD",
    "SUPABASE_STAGING_USER_B_EMAIL",
    "SUPABASE_STAGING_USER_B_PASSWORD",
    "aoajubarqgzoyfnaavhf",
    "https://aoajubarqgzoyfnaavhf.supabase.co",
    "contents: read",
)
for token in workflow_required:
    if token not in staging_workflow:
        raise SystemExit(f"Protected staging workflow is missing: {token}")
if "push:" in staging_workflow or "pull_request:" in staging_workflow:
    raise SystemExit("The two-account staging test must never run automatically on push or pull request")
if "service_role" in staging_workflow.lower() or "SUPABASE_STAGING_SERVICE_ROLE" in staging_workflow:
    raise SystemExit("The protected staging workflow must not accept a service-role secret")

staging_required = (
    'claims_a.get("role") == "authenticated"',
    'claims_b.get("role") == "authenticated"',
    'canonical_uuid(str(claims_a.get("sub", ""))',
    'canonical_uuid(str(claims_b.get("sub", ""))',
    "hidden_a_state",
    "hidden_b_state",
    "foreign_feed",
    "deleted_at",
    "atexit.register(tombstone_created_rows)",
    "remember_for_cleanup",
    "stale update unexpectedly resurrected",
    "explicitly restored favorite",
    '["delete", "upsert", "delete"]',
)
for token in staging_required:
    if token not in staging_test:
        raise SystemExit(f"Two-account staging smoke test is missing: {token}")

# Favourite resurrection is valid only while its referenced track is still active.
tombstones_start = staging_test.find("    tombstones = (")
favorite_tuple_at = staging_test.find('        ("user_library_favorites",', tombstones_start)
track_tuple_at = staging_test.find('        ("user_library_tracks", {"id": "eq." + track_id', tombstones_start)
loop_start = staging_test.find("    for table, filters, _, _ in tombstones:", tombstones_start)
favorite_restore_at = staging_test.find('        if table == "user_library_favorites":', loop_start)
favorite_redelete_at = staging_test.find("            favorite_redeleted = rows(", favorite_restore_at)
loop_end = staging_test.find("    # A client may explicitly add", loop_start)
if min(
    tombstones_start, favorite_tuple_at, track_tuple_at, loop_start,
    favorite_restore_at, favorite_redelete_at, loop_end
) < 0:
    raise SystemExit("Staging favourite restoration ordering checks are missing")
if not (
    tombstones_start < favorite_tuple_at < track_tuple_at < loop_start
    < favorite_restore_at < favorite_redelete_at < loop_end
):
    raise SystemExit("Favourite restoration must complete inside the tombstone loop before track deletion")
if re.search(r'api\.request\(\s*(?:token_a|token_b)\s*,\s*"DELETE"', staging_test):
    raise SystemExit("The staging smoke test must use tombstones, never physical DELETE")
if "service_role" in staging_test.lower() and "service-role tokens are forbidden" not in staging_test:
    raise SystemExit("Unexpected service-role usage in the staging smoke test")

print("Library-sync migration/schema and protected staging-workflow checks passed.")

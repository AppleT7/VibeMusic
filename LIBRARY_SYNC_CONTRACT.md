# VibeMusic cross-platform library sync contract

Status: Manual account-scoped push/pull/apply adapters are implemented for Android, Desktop, PWA and iOS on parity/audit-baseline. Each client queues a one-time provider-backed snapshot of its pre-existing local collection on the first manual sync. On 2026-12-20 the community write-security migration, all three library-sync migrations and the public API privilege-hardening migration were applied to both the isolated staging project and production VibeMusic. Production has 7/7 library tables with RLS, 17 optimized library policies, 10 library triggers and all required foreign-key indexes; its new library tables are still empty. API roles have no TRUNCATE, REFERENCES or TRIGGER privileges on public tables, trigger-only functions are not directly executable by API roles, account deletion is authenticated-only, and the moderator helper uses invoker security. The two-account staging RLS/change-feed smoke test passed. Device-level cross-platform end-to-end and recovery/conflict tests remain pending. Sync remains user-triggered and is not scheduled automatically.  
Version: 1  
Date: 2026-12-19

## Goals and non-goals

The first sync version covers account-owned favourites, user playlists, playlist membership/order, and listening-history events across Android, Desktop, PWA and iOS.

The local libraries remain authoritative when signed out and must continue working offline. Cloud sync is an optional account feature, not a replacement for Room, Desktop JSON, browser storage or iOS UserDefaults.

Version 1 does not upload audio files, local paths, Android content URIs, Desktop paths, signed playback URLs, temporary preview URLs, lyrics, waveform data, equalizer settings, downloaded file metadata, or local file hashes. Local files stay on their originating device. Playlist items without a recognized provider identity remain local and are not included in the cloud playlist in v1; the source device retains its full local playlist and other devices must not invent a replacement track.

## Why IDs need normalization

The current clients do not use one shared identifier:

| Current source | Example in source | Canonical provider key |
|---|---|---|
| Android YouTube Music result | OnlineTrackResult.videoId | youtube_music + videoId |
| Desktop yt-dlp result | yt:<11-char-video-id> | youtube + video ID |
| Android iTunes result | itunes_12345 | itunes + 12345 |
| PWA iTunes search | itunes:12345 | itunes + 12345 |
| iOS iTunes search | itunes:12345 | itunes + 12345 |
| PWA / iOS Apple Music chart | chart-am:<catalogue-id> | apple_music + catalogue-id |
| PWA / iOS community track | community:<uuid> | community + uuid |
| Desktop scanned file | local:<md5(absolute-path)> | Not syncable in v1 |
| PWA chat share | chat:<message-id> | Not a provider identity |

Implementation rules:

1. Use (provider, provider_track_id) as the provider identity. The pair is case-sensitive after trimming; provider-specific normalization occurs before persistence. Android has a pure resolver for iTunes, Apple Music catalogue IDs, YouTube/YouTube Music IDs and community UUIDs, with JVM tests, plus a guarded Supabase push and pull/apply path. The path is not scheduled or called automatically by the app.
2. Normalize only IDs backed by an explicit provider result. Android itunes_123, PWA itunes:123 and iOS itunes:123 become the same pair when the suffix is the actual numeric iTunes track ID.
3. An iTunes RSS chart: ID is eligible only when it is a verified stable Apple track ID (for example the RSS im:id), not when the app fell back to the row index.
4. An Apple Music catalogue ID is namespaced as apple_music; do not assume it is interchangeable with an iTunes numeric track ID.
5. YouTube Music video IDs are namespaced as youtube_music; ordinary YouTube/yt-dlp video IDs use youtube. Do not merge a YouTube video, a YouTube Music result and an iTunes entry just because title/artist/duration appear similar.
6. Community IDs use the UUID from community_tracks, without the display prefix community:.
7. Never use title/artist fuzzy matching as an identity key. Remixes, edits, live versions and duplicate releases are distinct tracks.
8. Unknown, positional, chat-message and local-file IDs are not promoted to provider IDs. A client may keep them locally until it can resolve a real provider identity. Provider metadata is preserved in Desktop JSON records, PWA browser snapshots and iOS VMTrack snapshots. All four clients now have manual account-scoped push/pull/apply paths; none is invoked automatically.

## Server data model

The migration supabase/migrations/20261219200444_library_sync_foundation.sql introduces user-scoped rows:

- user_library_tracks: one metadata snapshot per user/provider/provider-ID pair. The server UUID is the canonical cloud track ID for that user's collection.
- user_library_favorites: a soft-deletable favourite relation to a user library track.
- user_library_playlists: stable UUID playlist ID, independent of its display name.
- user_library_playlist_items: stable UUID membership ID, playlist/track references and an ordered position.
- user_library_history: append-only play events with client event UUID, played_at, listened_ms and completed. Platforms without qualified-session metadata use the server defaults (0/false).
- user_library_sync_state: server-owned monotonic revision per user.
- user_library_changes: one ordered change feed across all collection tables. The row snapshot is written in the same transaction as the source row.

The follow-up migrations tune all 17 library-sync RLS policies with scalar `(select auth.uid())` expressions and index each dependent-row foreign-key path, including playlist items pointing to playlists and tracks. The separate playlist-item parent-key index also covers tombstoned rows; the active-membership partial index alone does not.

Every user collection row is scoped by auth.uid(). RLS exposes only the signed-in user's data. Clients cannot write user_id, created_at, updated_at or server_revision. Physical DELETE is not granted; clients set deleted_at, creating a tombstone that other devices can replay.

The sync change feed has one cursor per account, not one cursor per table. This avoids missing a write that occurs between separate table queries. Each server revision is allocated by locking/updating that user's sync-state row, and the change snapshot is committed in the same database transaction.

## Merge and conflict rules

- Do not use device wall-clock updatedAt as last-write-wins. Device clocks can be skewed or changed.
- Every server row update receives a new monotonic server_revision.
- Playlist metadata edits require optimistic concurrency. The Android push adapter currently uses compare-and-swap on the previous playlist name because the client does not yet retain a full per-entity server-revision baseline. If the remote name no longer matches that baseline, the operation is blocked; it never blindly overwrites. Full `server_revision`-conditional edits remain a rollout requirement.
- Favourites are idempotent by (user_id, track_id); adding the same favourite from two devices must not create duplicates.
- Playlist identity is UUID, never the playlist name. Two playlists may share a name.
- Playlist membership has its own UUID. Active duplicate membership of the same track within one playlist is rejected by a unique index.
- Playlist order uses a 64-bit position. New end-appends use max(position) + 1024; reads sort by position, id, so simultaneous inserts at the same position have a deterministic tie-break. The Android push adapter currently blocks a position mismatch rather than overwriting it. Full reorder support requires optimistic revision checks; if positions collide, re-space the list.
- History is append-only. Every play gets a client-generated event UUID; retrying the same event reuses that UUID. played_at is display data, not a conflict-resolution clock.
- Delete and clear operations create tombstones. Do not physically remove a row while an offline device may still hold an older copy.
- Tombstones for tracks, playlists, playlist memberships and history events are terminal: the server rejects an update that clears their deleted_at value. A user explicitly adding a favourite again may restore that favourite relation; this intentional upsert receives a new server revision/change-feed row. Stale playlist, membership and track upserts must never revive deleted entities.

## Client sync protocol

Each platform keeps an account-scoped outbox and a persisted last_server_revision:

1. Resolve the current account and load only that account's local sync metadata. Never carry a previous user's cursor/outbox into a different account. On the first manual sync for an account, enqueue the existing local favourites, playlists, eligible playlist memberships and history events once. Persist the bootstrap marker and queued snapshot together; skip rows without a verified provider identity or stable UUID. Deduplicate against equivalent unacknowledged account operations before queueing. Retries reuse their stable row/event IDs and must not create duplicates.
2. Resolve a provider identity by GET on (provider, provider_track_id). If it does not exist, INSERT a track snapshot; if a concurrent device wins the unique-key race, fetch the existing row and use its UUID. Do not fuzzy-match.
3. Push queued changes using stable client-generated UUIDs for playlists, playlist items and history events. Retries reuse the same IDs; a duplicate primary/unique key is treated as an already-submitted operation only after fetching and verifying the existing row.
4. Pull `user_library_changes` where `server_revision > last_server_revision`, ordered ascending and paged. Android validates each page and stages it in `library_sync_inbox` while advancing the account cursor in the same Room transaction. Desktop persists its inbox/cursor in the account's `library.json` sync state; PWA persists them in the account-scoped browser sync record; iOS persists them in the account-scoped UserDefaults sync record. Each client validates monotonically increasing revisions and persists a page before applying it.
5. Android applies each staged page and its applied markers in a Room transaction. Desktop and iOS apply their staged page to a merged local collection and persist the updated sync state; PWA applies each validated inbox change to its browser collection without re-enqueueing remote changes. Tombstones remove cloud-owned collection references but do not physically delete local audio. Incoming metadata with no downloaded match has no local path or playback URL and is non-playable until the exact provider identity matches a downloaded local copy.
6. If a conditional playlist update loses a revision race, refetch and reconcile. Never silently replace a newer server row.
7. Version 1 is explicitly manual on all four clients. Do not schedule sync on login, app launch or reconnect until staging/RLS and recovery tests pass. Sync must not block local playback or local collection editing; concurrent local mutations remain queued or are merged over the fetched cloud result.

For a new device, start from revision 0 and replay the per-user change feed. The feed currently has no retention/compaction policy; add a snapshot-and-cursor-reset mechanism before introducing pruning.

## Platform migration plan

### Android
- Keep the Room auto-increment TrackEntity.id, PlaylistEntity.id and cross-reference keys unchanged.
- Add separate stable UUIDs for playlists, playlist items and play events in Room migration 6→7; keep the auto-increment primary keys and foreign-key relations unchanged. Room migration 7→8 adds account-scoped sync cursors, provider-to-cloud mappings and a durable outbox. Room migration 8→9 adds an explicit `remoteProvider` field to downloaded tracks; legacy values stay blank rather than being guessed. Room migration 9→10 adds an account/revision-keyed durable inbox. Room migration 10→11 adds an account-scoped `initialSnapshotQueued` marker; the first manual push queues the pre-existing eligible favourites, playlists, provider-backed memberships and qualified history in the same Room transaction as this marker. The Android push adapter resolves server track UUIDs, uploads tracks/favourites/playlists/items/history, retries idempotently and writes tombstones. The pull path validates and stages ordered change pages; the applier reflects those changes into Room transactionally. Incoming tracks without downloaded audio use non-playable `TrackSource.SYNCED` metadata rows, never fake playback URLs.
- Normalize a downloaded remote ID only when its original search provider is known: iTunes `itunes_` + numeric ID → `itunes`; YouTube Music video IDs → `youtube_music`; ordinary YouTube video IDs → `youtube`. An unqualified legacy 11-character ID is not a sync identity. The search result model carries provider metadata into the download record.
- Local MediaStore uri/filePath-only tracks remain local and are never uploaded.
- Dedicated SQLite migration fixtures run in CI for Room 6→7 UUID backfills, 7→8 account-scoped outbox, 8→9 provider identity, 9→10 durable inbox and 10→11 first-sync bootstrap marker. Room no longer uses `fallbackToDestructiveMigration()`: an unsupported database version must fail visibly rather than silently erase a user's library. Add an explicit migration for every future version.

### Desktop
- Keep the scanned file path and current local:<md5(path)> ID local-only. That MD5 is not a cross-device identity and must not be sent.
- Online iTunes and yt-dlp results now carry explicit provider/providerTrackId fields when the source ID passes validation; ordinary yt-dlp videos use youtube, never youtube_music. Scanned local files remain local-only. Snapshot seeding skips the same entity/operation already in the account outbox.
- Persist cloud UUID mappings and per-account outbox/inbox/cursor state inside the local library JSON, separate from the user's session and app settings. The My Music screen exposes a manual sync action; local files remain local-only.

### PWA
- Keep provider metadata alongside itunes:, verified RSS chart:, chart-am: and community: records only when the payload includes a validated provider ID. Never derive it from a row index, preview URL or stream URL.
- Do not sync a random fallback ID, row index, chat: message ID or direct stream URL.
- The My Music screen exposes a manual sync action. The first sync for an account queues a fixed, URL-free snapshot of existing provider-backed favourites, playlists, memberships and history; the browser collection remains usable when logged out and offline.

### iOS
- VMTrack now carries optional explicit provider metadata for iTunes, Apple Music and UUID-backed community tracks. Do not treat every chart: prefix as a canonical provider ID.
- Keep UserDefaults data and local favourites intact while a server UUID mapping is established.
- Scope sync cursors and pending mutations by authenticated account. The first manual sync queues one provider-backed snapshot of existing collection data; subsequent syncs use the durable outbox and change feed. The My Music screen exposes the manual action. Initial seeding is deduplicated against unacknowledged operations.

## Rollout gates

1. The foundation, RLS-performance and playlist-item foreign-key migrations are applied to the isolated `VibeMusic-staging` Supabase project. Its 7 library tables have RLS enabled, all 17 policies use scalar `auth.uid()` subqueries, the 10 expected triggers exist, and the foreign-key indexes are present. Security and health advisors report no findings. The only current performance notices are unused-index notices on empty staging tables.
2. Passed in staging smoke test `50544396581`: two distinct authenticated users cannot read or modify each other's library rows, cannot assign another user_id, and tombstones/change-feed isolation work as expected.
3. Test concurrent updates to the same playlist, simultaneous favourite inserts, duplicate playlist item inserts, tombstone replay, retries after timeout, account switching and offline reconnect.
4. Migrate one platform at a time, beginning with Android after explicit Room migration tests. Keep local-only paths and downloaded audio out of requests.
5. The staging two-account smoke test passed. The community write-security migration, three library-sync migrations and public API privilege-hardening migration were applied to production on 2026-12-20. The production library tables are currently empty. Device-level cross-platform end-to-end and recovery/conflict testing remains required before advertising cross-device sync as fully verified.
6. The manually dispatched workflow `.github/workflows/library-sync-staging.yml` runs `scripts/test_library_sync_staging.py` against the dedicated `VibeMusic-staging` project. It is now available from the repository's default branch under **Actions → Library sync · staging RLS and change feed → Run workflow**. The protected GitHub Environment `staging` contains the five required environment secrets. The project ref and URL are pinned in the workflow and checked by the script. Use only the two dedicated staging accounts. The script signs in at runtime with the publishable key, verifies each JWT has role `authenticated` and that the users are distinct, and refuses service-role credentials. It creates random synthetic rows for both accounts, verifies read/write ownership isolation, revision ordering, change-feed payloads, duplicate constraints and tombstone behavior, and attempts tombstone cleanup even if a check fails. The workflow is manual-only; never point it at production.

## Current implementation boundary

Implementation boundary as of this revision:

- Supabase SQL foundation, RLS, server revisions, tombstones and the ordered change feed are applied to both the isolated `VibeMusic-staging` project and production VibeMusic. Both have 7/7 library tables with RLS, 17 optimized library policies, 10 library triggers and all required indexes. Production library tables are empty; staging has the synthetic tombstones from its successful test. The additional public API hardening migration is also installed on production and in the default-branch migration history; it removes excess API-role table privileges and closes direct execution of trigger-only helpers. The two-account Auth smoke test passed; real-device cross-platform end-to-end tests are still pending.
- Android records eligible local mutations in its account-scoped Room outbox in the same Room transaction as favourite, playlist, membership and qualified history changes. On the first manual push per account, `LibrarySyncOutboxProducer.bootstrapExistingLibrary()` queues the existing provider-backed favourites, playlists, eligible memberships and latest 200 qualified history events, then atomically marks that account's bootstrap complete. Room migration 10→11 adds the marker; later syncs do not repeat the snapshot. Bootstrap deduplicates against existing pending or blocked rows, while normal user edits always append fresh mutations. The Android Library screen now exposes a cloud-sync control for configured cloud accounts. `MainViewModel.syncLibrary()` runs a bounded push/pull/apply cycle, reports blocked or remaining operations, and remains strictly user-triggered; no automatic login/startup/reconnect sync is wired.
- Android push handles track snapshots, favourites, new/deleted playlists, playlist membership and history events. Stable track/provider IDs and UUIDs are used for retries. Playlist renames use the last observed name as a compare-and-swap baseline; unresolved rename/order conflicts are blocked. Stale playlist and membership uploads do not revive remote tombstones, and the server now rejects resurrection attempts for all tombstoned entities except an explicit favourite re-add.
- Android pull validates ordered `user_library_changes` pages and stages them in the account-scoped `library_sync_inbox`; the page and its monotonic cursor are committed together. `SocialRepository.stageLibraryChangePage()` exposes the manual transport.
- `LibrarySyncInboxApplier` applies staged tracks, favourites, playlists, membership and history in one Room transaction with their applied markers. The cursor represents a durably staged page; the separate applier makes the page visible. A cloud-only metadata row is tagged `SYNCED` and cannot be played. Playback resolves it only to a downloaded track with the exact same provider identity.
- Desktop, PWA and iOS now have manual account-scoped push/pull/apply adapters, including a one-time bootstrap of pre-existing provider-backed local data. Desktop persists its queue, inbox, cursor and provider mappings in `library.json` under the authenticated user ID and merges remote results with local edits made during sync. PWA uses an account-scoped browser outbox/inbox/cursor and filters temporary playback URLs from both durable and network payloads. iOS uses an account-scoped UserDefaults outbox/inbox/cursor and merges concurrent local collection edits after sync. Initial seeding is deduplicated against equivalent unacknowledged account operations.
- None of the four clients schedules sync automatically. Sync remains user-triggered. Production now has the required backend schema, but real-device cross-platform end-to-end testing and recovery/conflict checks remain a release gate.
- `.github/workflows/library-sync-staging.yml` and `scripts/test_library_sync_staging.py` provide the manual two-account staging check for RLS isolation, server revisions, change-feed payloads, duplicate constraints and tombstones. The workflow is on the default branch and the `staging` environment is configured with its five dedicated secrets. Re-run it manually after changes to the sync schema or test script; never use production credentials.
- Do not describe cross-device sync as fully verified until real-device cross-platform end-to-end tests, account-switching, offline reconnect and conflict/retry recovery checks pass. The production backend is installed, but sync remains an explicit user action and is not automatically scheduled.

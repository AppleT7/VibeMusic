# VibeMusic cross-platform library sync contract

Status: foundation and Android push-only uploader prepared on parity/audit-baseline; NOT deployed to the live Supabase project and NOT enabled in the app.  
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

1. Use (provider, provider_track_id) as the provider identity. The pair is case-sensitive after trimming; provider-specific normalization occurs before persistence. Android has a pure resolver for known downloaded iTunes/YouTube IDs and community UUIDs, with JVM tests, and a guarded push-only Supabase uploader for its Room outbox. The uploader is not scheduled or called by the app yet.
2. Normalize only IDs backed by an explicit provider result. Android itunes_123, PWA itunes:123 and iOS itunes:123 become the same pair when the suffix is the actual numeric iTunes track ID.
3. An iTunes RSS chart: ID is eligible only when it is a verified stable Apple track ID (for example the RSS im:id), not when the app fell back to the row index.
4. An Apple Music catalogue ID is namespaced as apple_music; do not assume it is interchangeable with an iTunes numeric track ID.
5. YouTube Music video IDs are namespaced as youtube_music; ordinary YouTube/yt-dlp video IDs use youtube. Do not merge a YouTube video, a YouTube Music result and an iTunes entry just because title/artist/duration appear similar.
6. Community IDs use the UUID from community_tracks, without the display prefix community:.
7. Never use title/artist fuzzy matching as an identity key. Remixes, edits, live versions and duplicate releases are distinct tracks.
8. Unknown, positional, chat-message and local-file IDs are not promoted to provider IDs. A client may keep them locally until it can resolve a real provider identity. Provider metadata is preserved in Desktop JSON records, PWA browser snapshots and iOS VMTrack snapshots; only Android currently has an implemented (but disabled) server push adapter.

## Server data model

The migration supabase/migrations/20261219_library_sync_foundation.sql introduces user-scoped rows:

- user_library_tracks: one metadata snapshot per user/provider/provider-ID pair. The server UUID is the canonical cloud track ID for that user's collection.
- user_library_favorites: a soft-deletable favourite relation to a user library track.
- user_library_playlists: stable UUID playlist ID, independent of its display name.
- user_library_playlist_items: stable UUID membership ID, playlist/track references and an ordered position.
- user_library_history: append-only play events with client event UUID, played_at, listened_ms and completed. Platforms without qualified-session metadata use the server defaults (0/false).
- user_library_sync_state: server-owned monotonic revision per user.
- user_library_changes: one ordered change feed across all collection tables. The row snapshot is written in the same transaction as the source row.

Every user collection row is scoped by auth.uid(). RLS exposes only the signed-in user's data. Clients cannot write user_id, created_at, updated_at or server_revision. Physical DELETE is not granted; clients set deleted_at, creating a tombstone that other devices can replay.

The sync change feed has one cursor per account, not one cursor per table. This avoids missing a write that occurs between separate table queries. Each server revision is allocated by locking/updating that user's sync-state row, and the change snapshot is committed in the same database transaction.

## Merge and conflict rules

- Do not use device wall-clock updatedAt as last-write-wins. Device clocks can be skewed or changed.
- Every server row update receives a new monotonic server_revision.
- Playlist metadata edits require optimistic concurrency. The target Android push-only adapter currently uses compare-and-swap on the previous playlist name because it does not yet have a pulled playlist-revision baseline. If the remote name no longer matches that baseline, the operation is blocked; it never blindly overwrites. Full `server_revision`-conditional edits are required once pull/apply and per-entity revision tracking are connected.
- Favourites are idempotent by (user_id, track_id); adding the same favourite from two devices must not create duplicates.
- Playlist identity is UUID, never the playlist name. Two playlists may share a name.
- Playlist membership has its own UUID. Active duplicate membership of the same track within one playlist is rejected by a unique index.
- Playlist order uses a 64-bit position. New end-appends use max(position) + 1024; reads sort by position, id, so simultaneous inserts at the same position have a deterministic tie-break. The Android push-only adapter currently blocks a position mismatch rather than overwriting it. Full reorder support requires optimistic revision checks; if positions collide, re-space the list.
- History is append-only. Every play gets a client-generated event UUID; retrying the same event reuses that UUID. played_at is display data, not a conflict-resolution clock.
- Delete and clear operations create tombstones. Do not physically remove a row while an offline device may still hold an older copy.

## Client sync protocol

Each platform keeps an account-scoped outbox and a persisted last_server_revision:

1. Resolve the current account and load only that account's local sync metadata. Never carry a previous user's cursor/outbox into a different account.
2. Resolve a provider identity by GET on (provider, provider_track_id). If it does not exist, INSERT a track snapshot; if a concurrent device wins the unique-key race, fetch the existing row and use its UUID. Do not fuzzy-match.
3. Push queued changes using stable client-generated UUIDs for playlists, playlist items and history events. Retries reuse the same IDs; a duplicate primary/unique key is treated as an already-submitted operation only after fetching and verifying the existing row.
4. Pull `user_library_changes` where `server_revision > last_server_revision`, ordered ascending and paged. Android now validates and stages each full page in `library_sync_inbox` and advances the account cursor in the same Room transaction. The inbox is durable local storage; the separate domain applier must consume it idempotently before changes become visible in collections. Room cursor writes are monotonic, so a slower overlapping worker cannot move a newer cursor backwards.
5. Apply tombstones exactly like other changes. A deleted playlist/track/favourite/history item must not reappear from a stale offline copy.
6. If a conditional playlist update loses a revision race, refetch and reconcile. Never silently replace a newer server row.
7. Run sync after login, app launch when online, reconnect and explicit refresh. It must not block local playback or collection editing.

For a new device, start from revision 0 and replay the per-user change feed. The feed currently has no retention/compaction policy; add a snapshot-and-cursor-reset mechanism before introducing pruning.

## Platform migration plan

### Android
- Keep the Room auto-increment TrackEntity.id, PlaylistEntity.id and cross-reference keys unchanged.
- Add separate stable UUIDs for playlists, playlist items and play events in Room migration 6→7; keep the auto-increment primary keys and foreign-key relations unchanged. Room migration 7→8 adds account-scoped sync cursors, provider-to-cloud mappings and a durable outbox. Room migration 8→9 adds an explicit `remoteProvider` field to downloaded tracks; legacy values stay blank rather than being guessed. Room migration 9→10 adds an account/revision-keyed durable inbox for pulled server change pages. A guarded push adapter now resolves server track UUIDs, uploads tracks/favourites/playlists/items/history, retries idempotently and writes tombstones. It preserves conflicting remote playlist names/order instead of blindly overwriting them. It is not auto-run and does not implement pull/apply.
- Normalize a downloaded remote ID only when its original search provider is known: iTunes `itunes_` + numeric ID → `itunes`; YouTube Music video IDs → `youtube_music`; ordinary YouTube video IDs → `youtube`. An unqualified legacy 11-character ID is not a sync identity. The search result model carries provider metadata into the download record.
- Local MediaStore uri/filePath-only tracks remain local and are never uploaded.
- A dedicated SQLite migration fixture is run in CI. Room no longer uses fallbackToDestructiveMigration(): an unsupported database version must fail visibly rather than silently erase a user's library. Add an explicit migration for every future version.

### Desktop
- Keep the scanned file path and current local:<md5(path)> ID local-only. That MD5 is not a cross-device identity and must not be sent.
- Online iTunes and yt-dlp results now carry explicit provider/providerTrackId fields when the source ID passes validation; ordinary yt-dlp videos use youtube, never youtube_music. Scanned local files remain local-only.
- Persist cloud UUID mappings separately from the local library JSON snapshots.

### PWA
- Keep provider metadata alongside itunes:, verified RSS chart:, chart-am: and community: records only when the payload includes a validated provider ID. Never derive it from a row index, preview URL or stream URL.
- Do not sync a random fallback ID, row index, chat: message ID or direct stream URL.
- Keep browser storage usable when logged out and offline.

### iOS
- VMTrack now carries optional explicit provider metadata for iTunes, Apple Music and UUID-backed community tracks. Do not treat every chart: prefix as a canonical provider ID.
- Keep UserDefaults data and local favourites intact while a server UUID mapping is established.
- Scope sync cursors and pending mutations by authenticated account.

## Rollout gates

1. Apply the migration to a staging Supabase project first; inspect grants, triggers, RLS and change-feed ordering.
2. Test with two accounts: cross-account SELECT/INSERT/UPDATE must return no foreign rows; a user must not be able to set another user_id.
3. Test concurrent updates to the same playlist, simultaneous favourite inserts, duplicate playlist item inserts, tombstone replay, retries after timeout, account switching and offline reconnect.
4. Migrate one platform at a time, beginning with Android after explicit Room migration tests. Keep local-only paths and downloaded audio out of requests.
5. Only after staging tests pass, apply to production. The migration is additive and is not included in the live project by this repository change.

## Current implementation boundary

Implementation boundary as of this revision:

- Supabase SQL foundation, RLS, server revisions, tombstones and the ordered change feed are prepared but have not been applied to staging or production.
- Android records eligible local mutations in its account-scoped Room outbox and contains a push-only REST adapter. The adapter is exposed through `SocialRepository.flushLibraryOutbox()` but is deliberately not called by login, app launch, connectivity callbacks or the UI.
- Android push handles track snapshots, favourites, new/deleted playlists, playlist membership and history events. Stable track/provider IDs and UUIDs are used for retries. Playlist renames use the last observed name as a compare-and-swap baseline; unresolved rename/order conflicts are blocked. Stale playlist and membership uploads do not revive remote tombstones.
- Android pull now validates ordered `user_library_changes` pages and stages them in the account-scoped `library_sync_inbox`. The staged page and its monotonic cursor are committed together. `SocialRepository.stageLibraryChangePage()` exposes the transport but is not called automatically.
- The pull transport and durable inbox are implemented, but the inbox-to-domain applier is NOT implemented: favourite flags, playlist rows/items and history are not yet updated in the visible Room library. The cursor now means the page is safely staged, not that it is visible. The push adapter itself never advances the cursor.
- Desktop, PWA and iOS collections remain local-only; their cloud adapters are not implemented.
- Do not enable the Android push method until the library migration is applied and verified in a staging Supabase project. Do not describe the product as cross-device synced until pull/apply and two-account tests pass.

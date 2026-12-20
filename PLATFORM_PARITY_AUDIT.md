# VibeMusic platform parity audit

Audit baseline: 2026-12-19  
Repository: [AppleT7/VibeMusic](https://github.com/AppleT7/VibeMusic)  
Branch: `parity/audit-baseline`

## Current main status — 2026-12-20

This section supersedes stale capability statements in the 2026-12-19 baseline below. It reflects the current `main` branch after PRs #7, #11, #12 and #13, source inspection, the latest cross-platform CI run, and read-only inspection of the production Supabase project.

### Features now available across all four clients

- **Account-scoped library sync:** Android, Desktop, PWA and iOS each have a manual push/pull/apply flow for favourites, user playlists, playlist membership/order and listening-history events. The sync button is visible in each local-collection screen. Mutations queue locally and the user starts sync explicitly; background/automatic sync is not enabled.
- **Provider identity safety:** only tracks with a validated stable provider identity are eligible for cloud sync. Local files, file paths, content URIs, audio bytes, direct/temporary playback URLs, chat-message IDs and positional IDs are excluded. Cloud-only metadata does not invent a playable local file.
- **Local audio import:** Android scans device media; Desktop scans local folders; iOS imports local files into its app-managed storage; PWA stores imported audio in browser IndexedDB. Local files remain on their originating device and do not enter cloud library sync.
- **Lyrics:** all four clients expose LRCLIB-backed lyrics in their player UI, with a not-found/error state.
- **Sleep timer:** all four clients support fixed durations and a separate “stop at the end of the current track” mode. Android, Desktop, iOS and PWA all stop on the natural track-ended event; manual Next remains a separate action. Background/lock-screen acceptance tests are still required.
- **Google sign-in:** Android uses native Google Credential Manager as the preferred path and PKCE for its browser fallback. Desktop, iOS and PWA use PKCE authorization-code flows. The client implementations do not put access/refresh tokens in callback URLs.

- **Community play analytics:** Android, Desktop, iOS and PWA call the aggregate play-count RPC when the platform player confirms actual playback. Android uses Media3's `isPlaying` event, Desktop uses VLC's `playing` event, iOS waits for AVPlayer `.playing`, and PWA waits for the HTML media `playing` event. Per-attempt gates prevent pause/resume and repeated event callbacks from incrementing the same attempt twice. Android's separate 15–30 second genuine-listen threshold remains only for local listening-history qualification; it no longer delays the public community counter. A PostgREST pre-request rate limit is implemented and verified on staging: guest requests are capped at 60 per 5 minutes / 300 per hour per HMAC-pseudonymized Cloudflare `CF-Connecting-IP`, ignoring client-supplied `X-Forwarded-For`, while signed-in users are capped at 120 per 5 minutes / 600 per hour per user ID. The production database has not yet received this migration.

### Platform-specific gaps that remain

| Capability | Android | Desktop | PWA | iOS |
|---|---|---|---|---|
| 10-band equalizer | Present | Present | Present for imported local audio | Present for supported file-based audio; HLS streams play unprocessed |
| Online download/offline pack manager | Present | Partial | No provider-download manager; imported files are offline | No provider-download manager; imported files are offline |
| Local file discovery | MediaStore | Folder scanner | User-selected files | User-selected files |
| Ambient mixer, car mode, Wi-Fi transfer, Vibe Jam, ringtone trimming, duplicate cleanup | Present | Not implemented | Not implemented | Not implemented |

The equalizer is implemented on all four clients, with different DSP boundaries: Android and Desktop apply it in their player pipelines; iOS uses AVAudioMix audio taps for supported file-based assets and explicitly leaves HLS (`.m3u8`) streams unprocessed; PWA routes imported local audio through Web Audio and disables processing for remote streams that cannot be handled safely under browser CORS rules. These are real capability limits, not placeholder controls. Any expansion to streamed sources must preserve normal playback when DSP is unavailable.

### Production Supabase verification

Read-only queries against production project `vzipjvkubxqrnwjslaux` confirmed:

- All seven `user_library_*` tables exist and have row-level security enabled.
- There are 17 library RLS policies and 10 distinct library triggers.
- The seven library tables currently contain zero rows. The schema is deployed, but no production library snapshots have been pushed by users yet.
- The sync schema has no local-file path, content-URI, audio payload, stream URL or file-hash columns. The only URL-shaped field found in those tables is `artwork_url`.
- `community_tracks` UPDATE is restricted to the uploader or a moderator/admin; API table-level grants do not grant broad UPDATE to `anon` or `authenticated`. Ordinary content-column updates are additionally owner-scoped by RLS.
- `community_track_likes` exposes only each authenticated user's own rows; inserts/deletes are performed through the authenticated SECURITY DEFINER RPC.
- One residual abuse-resistance item remains: `increment_community_track_play(uuid)` is executable by `anon` and `authenticated` and increments approved-track play counts. The function has no per-user or per-IP rate limit. Public listening may need anonymous counting, so this should be addressed with a deliberate rate-limiting design rather than by casually revoking anonymous access.

### Verification status and release caveats

- The cross-platform CI run on merge commit `2023b98fe93383639efec161c528dd408356f89f` completed successfully for Android, Desktop, PWA and iOS.
- The Android browser OAuth PKCE tests cover S256 verifier/challenge generation, fresh verifier uniqueness, exact callback routing and the absence of the verifier from the authorization URL. Native Credential Manager sign-in remains unchanged.
- The source-level and CI gates do **not** substitute for running the staging workflow with its two dedicated test accounts and testing two physical devices. The staging test procedure is documented in `docs/staging-library-sync-setup.md`; device-to-device offline replay, tombstone propagation, account switching and conflict recovery still need acceptance testing.
- Google OAuth still depends on the external Google Web OAuth client credentials and the production Supabase provider/redirect allowlist being configured correctly. A successful build only proves the client code compiles; it does not prove a live Google login.
- PWA, Desktop and iOS cloud sync is manual, as is Android sync. No automatic background sync is claimed.

## Scope and limits

The comparison below preserves the historical 2026-12-19 baseline. For the current merged state, use the dated addendum above. Historical "branch only" notes are intentionally retained as provenance and must not be read as a statement that those features are still branch-only. This remains a source/CI audit, not a claim that all flows were exercised on physical devices.

## Android reference capabilities found in source

The Android app has the broadest implementation:
- Local Room library with tracks, favourites, playlists and ordered playlist membership, recent/play statistics, saved queues and community/social cache.
- Media3 playback service, queue, background playback, waveform/visualizer, equalizer, audio output, speed/repeat/shuffle and sleep timer.
- Online discovery/search/charts, YouTube Music / yt-dlp paths, downloads, smart cache and travel/offline pack.
- Lyrics client, video resolver, metadata enrichment, playlist import, local media scanning and track metadata tools.
- Ambient audio, car mode, Wi-Fi transfer, Vibe Jam, ringtone trimming, duplicate cleanup, widgets and listening statistics.
- Accounts, profiles, friends/chat, community uploads/moderation and VM2 themes/HUD customization.

Relevant reference files include `MainActivity.kt`, `MainViewModel.kt`, `MusicRepository.kt`, `AppDatabase.kt`, `PlayerController.kt`, `PlaybackService.kt`, the `ui/screens` and `ui/components` directories.

## Platform comparison

| Capability | Android | Desktop | PWA | iOS |
|---|---|---|---|---|
| Account, profile, friends/chat, community | Present | Present | Present | Present |
| Charts and search | Present | Present | Present | Present |
| VM2 themes / player layouts | Present | Present | Present | Present |
| Local device music library | Room + MediaStore | Folder scanner + local collection | Browser collection metadata; no file scanner | Local collection metadata; no file scanner |
| User playlists and ordered tracks | Room | Local JSON collection | Browser localStorage collection | UserDefaults collection |
| Favourites | Room | Local JSON collection | Browser localStorage snapshots + legacy ID migration | UserDefaults snapshots + legacy ID migration |
| Listening history / statistics | Room + play events | Local JSON history | Browser localStorage history | UserDefaults history |
| Full offline music/download management | Present | Partial (downloads + local files) | App-shell cache only | Not found |
| Lyrics / translation | Lyrics client + player UI | Not found | Not found | Explicitly reports unavailable |
| Equalizer | Present | Present | Not found | Explicitly reports unavailable |
| Sleep timer | Present | Not found | Basic 15/30/60-minute timer | Explicitly delegates to Clock app |
| Ambient audio / Car mode / Wi-Fi transfer / Vibe Jam | Present | Not found | Not found | Not found |
| Ringtone trim / duplicate cleanup / waveform tools | Present | Not found | Not found | Not found |
| Listening widgets | Present | Not applicable | Not found | Not found |

“Not found” means no corresponding implementation was found in the inspected source paths; it is not a claim about a hidden platform capability.

## Confirmed high-priority gaps

### P0 — The platforms do not yet have functional parity

1. **Desktop remains less capable than Android, but now has a local collection on this branch.** The branch adds device-local favourites, user playlists, ordered playlist tracks and play history alongside the folder-scanned library. It does not add cross-device sync or an Android-style filesystem/library provider.
2. **PWA now has a device-local collection on this branch, but is still not an offline music library.** Favourites retain track metadata, playlists and listening history are stored in browser `localStorage`, and the Service Worker caches the app shell. The PWA still has no local audio-file scanner or downloaded-audio manager; its collection does not cache audio files. Existing legacy favourite IDs are migrated safely without discarding them.
3. **iOS now has a device-local collection on this branch.** Favourites retain track snapshots, playlists and play history are stored in `UserDefaults`, and the collection is accessible from «Ещё». It still has no local audio-file scanner or downloaded-audio manager. The player dock continues to display unavailable placeholders for lyrics and equalizer and delegates sleep timing to the system Clock app.
4. **Cross-platform sync is still not connected to clients.** This branch now prepares user-scoped Supabase library tables, a per-user revision/change feed and a shared provider-ID contract. Android has stable local UUIDs for playlists/items/history, and all clients now preserve explicit provider metadata in local records, but no client writes to or reads from the cloud-library tables yet. Local collections remain local and are not cloud-synced.

### P0 — Community track update authorization is too broad

The current schema grants `UPDATE` on `public.community_tracks` to the `authenticated` role and defines an UPDATE RLS policy with `USING (true)`. The separate grant at the end of the schema gives `anon` only SELECT, so the confirmed issue is for **any signed-in user**, not anonymous visitors.

The `guard_community_track_update` trigger preserves a limited set of protected fields for non-moderators (moderation status/reason, artist verification, uploader identity and artist-name fields). It does not preserve ordinary content fields such as `title`, `genre`, `description`, `social_link`, `duration_ms`, `audio_url` or `cover_url`. As a result, a signed-in user can potentially update another user's community track through PostgREST.

The current Android client also PATCHes absolute `plays_count` / `likes_count` values directly from `SupabaseSocialClient.updateCloudCommunityStats`. Those writes are non-atomic and can overwrite newer counts during concurrent activity. The same broad UPDATE policy currently permits them, but the access model should not depend on allowing arbitrary users to edit arbitrary track rows.

**Branch remediation prepared:** the migration now restricts row UPDATE to the track owner or moderators/admins, grants clients UPDATE only on ordinary content columns, restricts INSERT to track-content columns, and adds a before-insert trigger that sets uploader metadata and resets public counters. Play increments, per-user likes and moderation now use narrowly scoped RPCs. The Android client was updated to use those RPCs and load the signed-in user's like state. The same secure policy/RPC definitions are included in the fresh-install `supabase_schema.sql`. The migration has not been applied to the live Supabase project, and the RLS scenarios still need two-account integration tests before this is safe to release. Legacy aggregate like counts are retained; historical per-user likes cannot be reconstructed from the old aggregate counter.

### P1 — Persistence and data safety

- Android's Room schema has a local auto-increment track key. Desktop scanned-file IDs are path-derived, while online IDs vary by provider. None of these local keys is itself a cross-platform cloud key.
- Android migration 6→7 adds separate UUIDs for playlists, playlist membership rows and play-history events without changing existing numeric primary keys or foreign-key relationships. A shared provider + providerTrackId identity and per-user cloud UUID are defined separately.
- `AppDatabase` currently includes `fallbackToDestructiveMigration()`. All Room schema changes must have explicit migrations and preservation tests; destructive fallback is a data-loss risk if a migration path is missed.
- The proposed client-clock last-write-wins design must not be used as-is. Device clock skew, equal timestamps and stale offline replays need deterministic conflict handling. Tombstones must remain durable and be covered by tests.
- Playlist reconciliation must use stable playlist IDs, not matching names. Two different playlists may legitimately have the same title.

### P1 — Build and test coverage

- The repository contains one desktop smoke-test entry point, but it expects local fixture files under `/tmp/vibemusic-music` and network/tool availability. The release workflow does not invoke it.
- Android now has JVM unit tests for provider-ID normalization; it also has a static + SQLite-fixture check for the Room 6→7 UUID backfill. This is not yet a real emulator migration test. No Android instrumentation suite or iOS XCTest target is present. PWA collection Node tests cover legacy migration, snapshots, playlists and history; Desktop collection persistence has a deterministic test.
- The workflows on `main` build/release packages and deploy Pages, but do not run a cross-platform gate for every pull request.
- This audit branch adds .github/workflows/cross-platform-ci.yml: Android debug build + JVM tests + Room-migration guard, Desktop Kotlin compile + collection persistence test, PWA syntax + Node tests + SQL parity guard, and iOS Simulator build.
- Latest fully completed run 50494592496 (head 0b3e07a73ae6dd67d08d53148432c9ef44483b9e) passed all four jobs, including Android APK + six provider identity JVM tests.
- The CI workflow is a build/syntax gate, not a behaviour suite. Green builds do not prove login, playback, local data, offline flows, RLS or cross-device sync work.

## Sync design constraints before implementation

1. Android's current local Room library remains intact and remains usable without an account.
2. Add a platform-neutral contract for track identity, playlist identity, event identity, tombstones, conflict ordering and sync cursors before writing platform-specific adapters.
3. Preserve source identifiers where available (for example provider + provider ID). For local files, a metadata hash alone is not guaranteed unique; define a fallback identity strategy and make matching collisions visible rather than silently merging.
4. Use server-issued monotonic revisions or another deterministic version strategy. Do not rely solely on untrusted client wall clocks.
5. Scope every database row and every upsert to the authenticated user. Keep service-role credentials out of clients and build artifacts.
6. Treat initial merge, delete propagation, account switching, offline replay, token refresh and duplicate requests as first-class tested cases.
7. Do not upload local file paths, file contents or other device-private metadata to the cloud.

## User-facing identity and privacy

- The Telegram contact `@VAYRO012` is an intentional support contact confirmed by the owner; keep it.
- Build-time Supabase values are supplied through GitHub Actions variables/secrets. The committed `web-pwa/config.js` in the current tree contains placeholders, not a live project URL/key.
- A targeted scan of key UI/configuration files did not find an obvious personal email, phone number, home-directory path, test credential or AI/tool attribution. This was a targeted sample, not a fully exhaustive scan of all 185 repository files. Before release, complete a repository-wide scan for personal data and accidental AI/tool references. Do not mistake ordinary profile fields or the intentional support contact for leaked personal data.

## Recommended implementation order

1. Android remains the reference for local library behaviour; keep its Room primary keys intact and retain the additive 6→7 sync UUID migration.
2. Shared provider identity and an additive user-scoped Supabase schema are prepared, including revisions, a unified change feed and tombstones.
3. Local favourites, playlists and history now exist on Desktop, PWA and iOS; explicit provider metadata is preserved where a source ID is verifiable. Add runtime/device acceptance tests before calling these features behaviourally verified.
4. Implement account-scoped outboxes and sync adapters one platform at a time, beginning with Android after a real Room upgrade test and staging Supabase RLS/concurrency/offline tests. Do not upload local file paths or audio files.
5. Bring missing playback features across clients in coherent slices: lyrics, equalizer, sleep timer, offline downloads, then device-specific tools where there is a supported equivalent.
6. Expand automated behaviour checks for all four targets. Mark hardware-dependent features separately when a real device is required.

## Verification status

- Source inspection: completed for the platform entry points, local data models, player services, main views/controllers, configuration and workflows listed above.
- `.github/workflows/cross-platform-ci.yml`: run 50494592496 passed Android (APK + six provider identity JVM tests), Desktop, PWA (including Node tests + schema guard) and iOS Simulator.
- Desktop, PWA and iOS local collections have compile/syntax/unit-test coverage as indicated above, but physical-device/browser runtime behaviour tests remain outstanding.
- Security issue: the broad authenticated UPDATE policy on `main` is confirmed by source review; a restrictive migration is prepared on this branch but has not been applied or live-tested.
- Supabase: an incremental migration is prepared at `supabase/migrations/20261219_community_track_write_security.sql`; it is not applied to the live project. `supabase_schema.sql` now includes the secure equivalent for fresh installations.
- Application code: Android community play/like/moderation writes now call scoped RPCs; user-specific community likes are fetched through RLS. No Android UI, playback, library or player-reference behaviour was changed.
- Build verification: latest observed CI has passed the PWA syntax, Desktop compile and iOS Simulator jobs; Android assembly was still running. No SQL migration execution, live RLS/two-account tests, physical-device tests or end-to-end library sync tests have been performed. The Android/Desktop code and database migration still require separate runtime verification.


## Cross-platform library sync foundation (branch only)

- Added LIBRARY_SYNC_CONTRACT.md defining canonical provider identities, local-only exclusions, server revisions, optimistic playlist updates, idempotent event IDs, tombstones and a single per-user change feed.
- Added supabase/migrations/20261219_library_sync_foundation.sql and the matching fresh-install definitions in supabase_schema.sql. New tables are user-scoped and RLS-protected. The migration is additive and does not touch existing local libraries. A CI consistency guard checks the fresh-install block matches the migration and rejects local-path/audio-URL fields in the sync migration.
- This is schema preparation only. No platform client currently reads/writes these tables, no migration has been applied to live Supabase, and staging RLS/concurrency tests are still required.
- Current IDs are demonstrably not interchangeable: Android Room row IDs are local integers and Android online results carry provider IDs separately; Desktop local IDs hash absolute file paths; PWA/iOS use UI-prefixed IDs such as itunes:, chart:, chart-am:, community: and chat:. Only verified stable provider IDs are eligible for sync.


## Android Room identity migration foundation (branch only)

- Room database version is advanced from 6 to 7 with an explicit `MIGRATION_6_7`.
- Adds separate UUIDs for playlists, playlist membership rows and play-history events. Existing numeric primary keys and foreign-key relationships remain unchanged.
- The migration backfills all existing rows and creates unique indexes. New rows receive UUIDs from entity defaults.
- This prepares stable idempotency keys for a future Android sync adapter. It does not upload data or enable sync.
- A CI source guard checks Room version, migration registration, UUID backfill and preservation of old primary-key definitions. The migration still needs a device/emulator test against a copy of a real version-6 database before release.


## Explicit provider metadata preparation (branch only)

- Android has a tested resolver for downloaded iTunes IDs, YouTube Music video IDs and community UUIDs.
- Desktop online records now preserve explicit provider/providerTrackId fields for iTunes search, Apple Music RSS, YouTube yt-dlp results and community tracks; local file records leave them empty.
- PWA snapshots now preserve validated provider IDs from iTunes RSS/search, Apple Music RSS and UUID-backed community records. RSS row-index fallbacks are not promoted to provider IDs.
- iOS VMTrack snapshots now preserve explicit iTunes, Apple Music and community identities. Its iTunes RSS provider ID uses only the official im:id attribute.
- The SQL provider allowlist distinguishes ordinary YouTube results (`youtube`) from YouTube Music (`youtube_music`). No platform is yet sending these identities to Supabase.


## Explicit provider metadata prepared (branch only)

- Android's resolver and six JVM tests validate downloaded iTunes IDs, YouTube Music IDs and community UUIDs; local file paths, direct URLs and unknown IDs stay ineligible.
- Desktop online records preserve iTunes, Apple Music, ordinary YouTube/yt-dlp and community provider metadata. Local scanner records remain local-only.
- PWA and iOS preserve provider metadata from stable source fields only. iTunes RSS fallback labels/row positions and preview URLs are not accepted as provider identity.
- The SQL allowlist distinguishes ordinary YouTube (youtube) from YouTube Music (youtube_music). None of this metadata is being sent to Supabase yet.


## Android account-scoped sync storage (branch only)

- Room migration 7→8 creates a per-user server cursor table, provider-to-cloud track mapping table and durable per-user outbox with stable operation IDs.
- The outbox DAO filters every read/update by userId; mappings are also keyed by userId + provider + providerTrackId. Duplicate retries reuse operationId.
- No access tokens, refresh tokens, local file paths, stream URLs or audio payloads are stored in the sync tables.
- This remains storage plumbing only: no code queues actual library mutations or sends them to Supabase yet. A device/emulator migration test and a network adapter are still pending.

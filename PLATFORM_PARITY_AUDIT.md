# VibeMusic platform parity audit

Audit baseline: 2026-12-19  
Repository: [AppleT7/VibeMusic](https://github.com/AppleT7/VibeMusic)  
Branch: `parity/audit-baseline`

## Scope and limits

This is a source-level audit of the current `main` branch. It does not claim that features were exercised on physical devices. Builds and manual runtime checks must be recorded separately. Android is the reference implementation and should only be changed when a verified defect or shared contract requires it.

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
| Local device music library | Room + MediaStore | Folder scanner | Not found | Not found |
| User playlists and ordered tracks | Room | Not found in controller/UI | Not found | Not found |
| Favourites | Room | Not found in controller/UI | localStorage only | UserDefaults only |
| Listening history / statistics | Room + play events | Not found in controller/UI | Not found | Not found |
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

1. **Desktop library is only a folder-scanned track list.** `AppController` keeps a list of `LocalTrack` and provides scan/play/download operations. There are no matching playlist, favourites or play-history state/repositories in the inspected controller and screens.
2. **PWA is an online-first client, not an offline music library.** Its routes cover home, charts, search, community, friends/chat, themes, more and player. Favourites are stored in `localStorage`; the app has a service-worker shell cache and basic sleep timer, but no playlist/history/library implementation or downloaded-audio manager was found.
3. **iOS is a reduced client.** It has charts, iTunes search, community, account/social, local favourites, queue controls, background playback and VM2 themes. It has no local library, playlists or listening-history data model in `AppStore`. The player dock currently displays unavailable placeholders for lyrics and equalizer, and delegates sleep timing to the system Clock app.
4. **Account state is not a cross-platform media library.** The current Supabase service layer covers profiles, friends, messages and community tracks. No library-sync tables or client sync engine were found in the current repository. Local favourites on iOS/PWA are not cloud-synced.

### P1 — Persistence and data safety

- Android's Room schema has stable local columns such as `uri` and `remoteId`, while its primary track key is an auto-increment integer. Desktop uses file paths; iOS/PWA use service-specific track IDs. A cloud key cannot safely be derived from Android Room IDs or assumed identical across platforms.
- Android playlist membership has a local integer `trackId` and explicit `position`; playlist identity is also a local auto-increment integer. The cloud contract must introduce stable cross-device IDs without rewriting or losing the existing local database.
- `AppDatabase` currently includes `fallbackToDestructiveMigration()`. All Room schema changes must have explicit migrations and preservation tests; destructive fallback is a data-loss risk if a migration path is missed.
- The proposed client-clock last-write-wins design must not be used as-is. Device clock skew, equal timestamps and stale offline replays need deterministic conflict handling. Tombstones must remain durable and be covered by tests.
- Playlist reconciliation must use stable playlist IDs, not matching names. Two different playlists may legitimately have the same title.

### P1 — Build and test coverage

- The repository contains one desktop smoke-test entry point, but it expects local fixture files under `/tmp/vibemusic-music` and network/tool availability. The release workflow does not invoke it.
- No Android unit/instrumentation test sources or iOS test target are present in the current tree. No PWA automated tests are present.
- The workflows on `main` build/release packages and deploy Pages, but do not run a cross-platform gate for every pull request.
- This audit branch also adds `.github/workflows/cross-platform-ci.yml`: Android debug build, Desktop Kotlin compilation, PWA JavaScript syntax checks and an iOS Simulator build. GitHub does not run a new pull-request workflow until its definition is present on the base/default branch, so this workflow is prepared but has no execution result yet.
- The first CI version is a build/syntax gate, not a behaviour suite. A green build still does not prove login, playback, local data, offline flows or cross-device sync work.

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
- The audit did not identify a reason to add the owner's personal identity to user-facing screens. Before release, run a separate repository-wide scan for personal emails, phone numbers, machine paths, test credentials, private URLs and accidental AI/tool references. Do not mistake ordinary profile fields or the intentional support contact for leaked personal data.

## Recommended implementation order

1. Introduce parity acceptance criteria and reusable fixtures based on Android behaviour.
2. Build the shared library data contract and migration plan; review it before touching user data.
3. Add local playlists, favourites and history to Desktop, PWA and iOS, preserving offline behaviour.
4. Add account-backed sync adapters platform by platform: Android adapter first as the reference, then Desktop, PWA and iOS.
5. Bring missing playback features across clients in coherent slices: lyrics, equalizer, sleep timer, offline downloads, then device-specific tools where there is a supported equivalent.
6. Add automated build and behaviour checks for all four targets. Mark hardware-dependent features separately when a real device is required.

## Verification status

- Source inspection: completed for the platform entry points, local data models, player services, main views/controllers, configuration and workflows listed above.
- Prepared `.github/workflows/cross-platform-ci.yml` for future PR/push checks; not yet executed.
- Runtime/device tests: not yet performed.
- Supabase schema changes: none applied.
- Application feature code changes: none; this branch contains audit documentation and CI infrastructure only.

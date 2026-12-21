# VibeMusic — Project State

Updated: 2026-12-21
Canonical version: `1.2.9` (`release-version.txt`, remote tags up to `v1.2.9`)
Repository: `AppleT7/VibeMusic` (`main`)

## Shipped Highlights (through v1.2.9)

- **Account-scoped Library Sync (manual, all 4 platforms):** Supabase RLS-protected `user_library_*` tables (7 tables, 17 policies, 10 triggers deployed in production). Syncs favourites, playlists/order, and listening history via validated provider IDs only (`LIBRARY_SYNC_CONTRACT.md`). Local audio files stay strictly device-local.
- **Single-source Versioning & In-App Updates:** `release-version.txt` drives Android, Desktop, iOS, and PWA versions via `scripts/sync_release_version.py`; all 4 platforms check for new releases (PWA publishes a network-only version manifest + active-cache isolation).
- **Music Discovery & Playback Reliability:**
  - Multi-source discovery & SoundCloud playback support (`supabase/functions/music-discovery`).
  - Android: fast YouTube stream resolution (`IOS_PRODUCER`), restored YouTube downloads, automatic recovery of failed online playback, custom 1:1 HUD editor (`CustomHudPlayer.kt`, `HudCanvasGeometry.kt`) with live spectrum visualizer, clipboard read gated on window focus, account gates (`AccountGate.kt`).
  - Desktop: crash-free VLC playback (safe MP3 direct play, M4A/MP4/WebM transcode via ffmpeg), next-track preload, temp stream-cache cleanup on track switch & exit, iTunes RSS primary charts + Apple RSS fallback.
  - Web/PWA: full-screen player layout fix, active-cache service worker isolation, Node unit tests (`web-pwa/tests/`).
  - iOS: static cleanups, in-app update detection, CI simulator build on `macos-latest`.
- **Cross-Platform Parity & Monetization:** 10-band EQ (platform DSP boundaries documented in `PLATFORM_PARITY_AUDIT.md`), LRCLIB lyrics, sleep timer (fixed + end-of-track), Google OAuth (native Credential Manager on Android + PKCE elsewhere), Boosty link (`https://boosty.to/vibemusic`) & Telegram support across all clients and `README.md`.
- **CI & Tooling:** GitHub Actions updated to Node 24 versions (`cross-platform-ci.yml`, `release.yml`, `pages.yml`, `library-sync-staging.yml`, `community-play-rate-limit-*.yml`). Unified offline fast verifier `scripts/run_fast_checks.py` is merged on `main` (20/20 checks, restores synced version files automatically).
- **Batch 1 Merged (2026-12-21):**
  - Android multi-source lyrics (`LyricsClient.kt` + `LyricsClientTest.kt`): smart normalization, Cyrillic-Latin transliteration, multi-query LRCLIB scoring with synced preference, `api.lyrics.ovh` fallback, bounded LRU cache.
  - Android YouTube playback/download speed (`PR #36`, `StreamDownloadPolicy.kt` + `StreamDownloadPolicyTest.kt`): chunked HTTP Range downloads, short-TTL stream URL cache reused across play→download, next-queue prefetch with stale cancellation.
  - PWA unified YouTube search (`web-pwa/js/music.js`, `views.js`, `app.js`, `sw.js`): merged `youtube_music` + `youtube` into one clean `YouTube` source while preserving backend compatibility.
  - PWA offline library sync tests (`web-pwa/tests/collection-sync.test.cjs`): conflict resolution, tombstone handling, provider ID filtering.
- **Batch 2 Merged (2026-12-21):**
  - Android YouTube stream recovery follow-up (`PR #39`): refreshes failed streams, resets fallback progress, and cancels stale queue prefetch.
  - Desktop player & library UX parity (`PR #38`): improved controls, queue, library UX, and initial SoundCloud theme support.
  - PWA multi-source lyrics (`web-pwa/js/music.js` + `lyrics.test.cjs`): normalization, translit, LRCLIB scoring, `lyrics.ovh` fallback, in-memory cache.
  - Desktop unified YouTube search & lyrics (`SearchProviders.kt`, `LyricsClient.kt`, `DesktopSearchLyricsTest.kt`).

## Active Product Focus (Android as Reference Ideal)

1. **Lyrics everywhere:** Multi-source normalization, scoring, LRCLIB + `lyrics.ovh` fallback, caching on Android, PWA, and Desktop.
2. **YouTube speed:** Fast online playback startup, chunked HTTP Range downloads, URL reuse (play → download), and next-track pre-resolution on Android.
3. **Unified search & cross-platform parity:** Merge YouTube/YouTube Music into one clean YouTube source (no confusing split) and bring Web/PWA and Desktop (full overhaul) up to Android quality.
4. **HUD Editor v2:** Direct drag-to-resize handles on canvas, single collapse/close control, safe Undo/Save/Exit flow, 20+ functional widgets, zero cluttered meta-hints.
5. **Custom Audio Visualizer Studio:** Rich `VisualizerConfig` (Ring, Bars, Mirrored Bars, SoundCloud Waveform, Smooth Wave, Glow/Pulse, Dots) + user-saved named presets.
6. **Full-App Theme Studio:** SoundCloud preset + upgraded Spotify / Apple Music / Yandex Music / Deezer / VibeMusic presets transforming the entire app via user-editable controls + Save/Rename/Duplicate/Delete custom presets & VM2 share codes.

## Known Gaps & Next Priorities

- **Production rate-limit migration:** `increment_community_track_play(uuid)` rate-limiting is verified on staging but not yet deployed to production (`docs/community-play-rate-limit.md`).
- **Two-device acceptance tests:** Staging library sync tests (offline replay, tombstones, conflict recovery, account switching) still need live execution with 2 test accounts/devices (`docs/staging-library-sync-setup.md`).
- **Live auth verification:** Verify Google OAuth and post-login social/chat/stats flows on real devices.
- **Test coverage & tooling:** Fast unified local check runner, extra offline unit tests for PWA sync conflict/tombstone logic and Desktop audio routing/cleanup, and updated parity audit notes for `v1.2.3`–`v1.2.9`.
- **iOS physical testing:** CI compiles on `macos-latest`, but real device execution requires Apple Developer/TestFlight or sideloading (`ios/SIDELOAD_IOS.md`).

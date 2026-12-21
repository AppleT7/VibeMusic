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

- **Phase 2 Completed (2026-12-21):**
  - **HUD Editor 2.0 (`1d1dc57`):** 27 real working widgets (`HudElements`, `HudCanvasGeometry.kt`, `HudEditorOverlay.kt`, `CustomHudPlayer.kt`), SoundCloud HUD preset, 4 corner drag-to-resize handles with live `%` badge, Undo/Redo stack, single `✕` inspector collapse button, safe 3-choice Exit confirmation dialog, categorized `+ Виджеты` modal sheet, zero meta-hints, `HudElementsTest.kt`.
  - **Custom Audio Visualizer Studio (`bcb5b1c`):** `VisualizerStudio.kt` with 8 live draw-phase modes (`OFF`, `BARS`, `MIRRORED_BARS`, `SOUNDCLOUD_WAVE`, `SMOOTH_WAVE`, `RING`, `GLOW_PULSE`, `DOTS`), 4 color modes, sensitivity/smoothing/thickness/corner-radius/opacity/bass-boost controls, live animated preview, built-in & user-saved named presets CRUD, `VisualizerStudioTest.kt`.
  - **Full-App Theme Studio & Saved User Presets (`PR #40`, `b258e5e`, `bcb5b1c`):** `AppStylePreset.SOUNDCLOUD` (`#FF5500`) + upgraded Spotify/Apple Music/Yandex Music/Deezer/VibeMusic presets, `SavedUserThemePreset.kt` (raised `PresetJson` token cap to `65536` for 27-widget HUD snapshots), `applySavedUserThemeSnapshot`, `"Мои пресеты"` CRUD (Save/Apply/Share/Rename/Duplicate/Delete), SoundCloud feed header & hero shell styling in `HomeScreen.kt`, clean modern Russian UI without developer jargon.
  - **Desktop & PWA Phase 2 Parity (`desktop-audio-cleanup-tests`, `PR #41`, `PR #42`):** Desktop `DesktopAudioCleanupRoutingTest.kt`, synced LRC lyrics UI & theme presets, clean Russian UI; PWA `theme-studio.js`, `theme-studio.test.cjs`, SoundCloud + upgraded presets, and `localStorage` saved user presets.
  - **Version Display & Manual Update Check UI (`f2c88e1`):** Added clear `"Версия X.Y.Z"` display and manual `"Проверить обновления"` button wired to existing update checks on Android (`AppUpdateManager.checkForUpdateDetailed`, `SettingsScreen.kt`, `MainActivity.kt`), Desktop (`AppController.kt`, `ScreensAccountSettings.kt`), Web/PWA (`update-notice.js`, `modals.js`, `views.js`, `app.js`), and cleaned jargon in iOS `MoreView.swift`.
- **Verification (2026-12-21):**
  - `python3 scripts/run_fast_checks.py` -> **20/20 PASS** (2.2s, 15 PWA test files).
  - Desktop `compileKotlin audioCleanupTest searchLyricsTest collectionTest` -> **BUILD SUCCESSFUL** (32s).
  - Android `:app:testDebugUnitTest` -> **BUILD SUCCESSFUL** (52s).
  - Android `:app:assembleDebug` (56M) & signed `:app:assembleRelease` (48M, synced `1.2.9` / `1002009`) -> **BUILD SUCCESSFUL** (2m 46s).
  - USB device `R5GL63QD3FE`: in-place upgrade via `adb -s R5GL63QD3FE install -r app/build/outputs/apk/release/app-release.apk` -> **Success**, launched cleanly (`PID=8395`), **0 crashes** in `logcat -b crash` and **0 errors** in `AndroidRuntime:E`. Screen was locked (`deviceLocked=1`), so interactive UI screenshots await unlocking the phone.

## Known Gaps & Next Priorities

- **Interactive USB screenshots:** Unlock `R5GL63QD3FE` to visually inspect Home, Settings (version/update block), Theme & Visualizer Studio, and HUD Editor 2.0 screenshots.
- **Production rate-limit migration:** `increment_community_track_play(uuid)` rate-limiting is verified on staging but not yet deployed to production (`docs/community-play-rate-limit.md`).
- **Two-device acceptance tests:** Staging library sync tests (offline replay, tombstones, conflict recovery, account switching) still need live execution with 2 test accounts/devices (`docs/staging-library-sync-setup.md`).
- **Live auth verification:** Verify Google OAuth and post-login social/chat/stats flows on real devices.
- **iOS physical testing:** CI compiles on `macos-latest`, but real device execution requires Apple Developer/TestFlight or sideloading (`ios/SIDELOAD_IOS.md`).

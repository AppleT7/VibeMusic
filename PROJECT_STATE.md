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
  - USB device `R5GL63QD3FE`: in-place upgrade via `adb -s R5GL63QD3FE install -r app/build/outputs/apk/release/app-release.apk` -> **Success**, launched cleanly (`PID=8395`), **0 crashes** in `logcat -b crash` and **0 errors** in `AndroidRuntime:E`.
- **Phase 3A Fixes & Upgrades (2026-12-21):**
  - **Android Live Visualizer Studio:** Added symmetrical platform presets (`VibeMusic`, `SoundCloud`, `Spotify`, `Яндекс Музыка`, `Apple Music`, `Deezer`), `"Пресеты"` strip label, `VisualizerColorMode.CUSTOM` with 12 color swatches & RGB sliders (also enabled for `GRADIENT`), wired `MainViewModel` to collect `VisualizerStudioStore.config`, replaced hardcoded ring drawing in `NowPlayingSheet.kt` with `VisualizerStudioCanvas`, enabled studio visualizer in compact mode, and added smooth playback fallback animation when PCM signal is quiet (`VisualizerStudioTest.kt`).
  - **Android HUD Editor 2.0 & Custom Button Builder:** Mounted `HudEditorOverlay` fullscreen above `Scaffold` (hiding bottom nav bar), widened `ARTWORK`→`TITLE_ARTIST` default spacing and `PLAY_PAUSE` selection frame (`72dp` frame / `62dp` circle), added `VOLUME_SLIDER` widget, preserved `custom_*` keys in `HudElements.normalize/serialize/parseJson`, and built `HudCustomButtons.kt` (`+ Создать свою кнопку` dialog with Circle/Pill/Horizontal/Vertical Volume Slider, 18 icons, color swatches, live `AudioManager.STREAM_MUSIC` control) + `HudCustomButtonsTest.kt`.
  - **Android Infinite «Моя волна» (My Wave):** Added pure-Kotlin `WaveFilterPolicy.kt` + `WaveFilterPolicyTest.kt` (strict exclusion of ALL library/favorites/downloads/disliked tracks even with `(feat.)`/`[Official Video]` suffixes, rolling 200-item persistent history, randomized artist pool, varied queries per batch). Rewrote `MainViewModel.playMyWave()` with fast 2-track startup, automatic background infinite queue refill when `<= 3` tracks remain, `ensureNotRepeatOne()`, dual YouTube+SoundCloud sources, and user-selectable seed tracks (up to 5) inside `"Настроить волну"` in `HomeScreen.kt`.
  - **Desktop Search Crash & SoundCloud/Yandex Fixes:** Fixed root-cause `NullPointerException` in `ArtworkCache` (`ConcurrentHashMap` rejected `null` on missing/broken covers — now non-null + `failed` set), replaced `items(..., key = { it.id })` with `itemsIndexed` across Desktop lists, added `CoroutineExceptionHandler` in `AppController`, UTF-8 + safe JSON extraction in `YtDlpService`, unique fallback IDs in `MusicDiscoveryClient`, uncaught error logger in `Main.kt` (`~/.vibemusic/desktop-error.log`), fallback from failed `action:"resolve"` (`"Неизвестное действие"`) to SoundCloud search `streamUrl`, and direct `api.music.yandex.net/landing3/chart` fetch.
  - **Web/PWA In-App Playback & Yandex Charts Fix:** Removed automatic `VM.openLink` redirects from `playFromList`, `play-search`, `play-chart-all`, and `play-search-all` (`app.js`); added `findMatchingSoundCloudStream` + fallback when deployed edge function returns HTTP 400 `"Неизвестное действие"` on `action:"resolve"`, preferring direct `streamUrl` from search results (`music.js`, `discovery.test.cjs`). Fixed Yandex Music charts across Android (`ChartsClient.kt`), Desktop (`ChartsClient.kt`, `AppController.kt`), Web/PWA (`music.js` RU fallback), and Edge Function (`supabase/functions/music-discovery/index.ts` `Accept-Language: ru-RU` + RU fallback).
- **Phase 3B Merged & Studio Visualizer 2.0 (2026-12-21):**
  - **ChatGPT PR #43 (`735511a`):** Desktop 8-mode Visualizer Studio & symmetrical platform presets (`StudioVisualizer.kt`, `StudioVisualizerConfigTest.kt`, `ScreensPlayer.kt`).
  - **ChatGPT PR #44 (`2399841`) — REVERTED (`bdfc8e5`):** Reverted cleanly after live phone inspection showed PR #44 duplicated `"Макет приложения"` controls above `"Стилистика приложения"`, deleted Home carousels (`Недавно слушали`, `Скачано`, `Недавно добавленные`), hid quick actions/nav labels on presets, and overcrowded the MiniPlayer with 6 cramped buttons.
  - **Android Charts VPN/Timeout Fix:** Added strict 5/6/7s OkHttp timeouts, per-source `withTimeoutOrNull(7_500L)`, `Accept-Language: ru-RU` on Yandex, `fetchAppleRss` fallback to `fetchItunesRss`, final `ALL`/`APPLE` iTunes fallback, and auto-reload in `networkCallback.onAvailable`.
  - **ChatGPT PR #45 (`e42e8c4`):** Web/PWA 8-mode Canvas Visualizer Studio (`visualizer-studio.js`, `visualizer-studio.test.cjs`).
  - **Android Studio-Grade Visualizer 2.0:** Upgraded `VisualizerStudio.kt` + `NowPlayingSheet.kt` (`vs2` backward-compatible codec): 4 placements (`Под обложкой`, `За обложкой`, `На весь фон`, `Вокруг обложки`), customizable height (`36..220 dp`), dynamic auto-gain, falling peak caps, multi-layer neon glow, glass mirror reflection, center-out symmetry, bar gap control, animated `Радуга` spectrum mode, `"Клуб / Фон"` preset, taller `120 dp` Studio preview, and full-screen interactive preview modal.

## Known Gaps & Next Priorities

- **Redeploy `music-discovery` edge function:** Client fallbacks fix `"Неизвестное действие"` and Yandex charts immediately; redeploying `supabase/functions/music-discovery/index.ts` enables updated server-side `action: "resolve"` and RU Yandex fallback.
- **Full-App 1-to-1 All-Tabs Customizer (Phase 3B):** Extend custom layout & button builder beyond NowPlaying HUD to Home, Search, Library, Navigation Bar, and Mini-Player with true 1-to-1 platform presets (queued for OpenCode & ChatGPT).
- **Production rate-limit migration:** `increment_community_track_play(uuid)` rate-limiting is verified on staging but not yet deployed to production (`docs/community-play-rate-limit.md`).
- **Two-device acceptance tests:** Staging library sync tests (offline replay, tombstones, conflict recovery, account switching) still need live execution with 2 test accounts/devices (`docs/staging-library-sync-setup.md`).
- **Live auth verification:** Verify Google OAuth and post-login social/chat/stats flows on real devices.
- **iOS physical testing:** CI compiles on `macos-latest`, but real device execution requires Apple Developer/TestFlight or sideloading (`ios/SIDELOAD_IOS.md`).

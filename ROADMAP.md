# VibeMusic — Roadmap & AI Team Queue

Format for automated workers: `- [ ] [slug] [scope] Description`
`vm-autopilot` reads ONLY unchecked items under `## Active Queue (Autopilot-Safe)`,
runs each inside an isolated `auto/<slug>` branch, and never touches `main`.

## Active Queue (Autopilot-Safe)

## Architecture / Lead Sprints (Antigravity + Team)

- [ ] [cross-platform-parity-android-reference] [desktop,web-pwa,ios] Port Android's Studio Visualizer 2.0 effects (placement, height, neon glow, reflection, peak caps, auto-gain, rainbow) and All-Tabs Layout Studio parity across Desktop, Web/PWA, and iOS.

## Lead / ChatGPT / Manual Queue

- [ ] [edge-music-discovery-redeploy] [supabase] Redeploy `supabase/functions/music-discovery/index.ts` so server-side `action: "resolve"` and RU Yandex fallback match the clients.
- [ ] [prod-rate-limit-deploy] [supabase] Deploy community play rate-limit migration to production after manual preflight and backup (`docs/community-play-rate-limit.md`).
- [ ] [sync-two-device-qa] [qa] Run live two-device / two-account library sync acceptance test (offline queue, tombstones, conflict recovery, account switching) per `docs/staging-library-sync-setup.md`.
- [ ] [google-oauth-live-qa] [qa] Verify Google OAuth login & post-login friends/chat/stats flows on real Android/Desktop/PWA builds.
- [ ] [ios-device-qa] [ios] Validate compiled IPA on a real iPhone (sideload or TestFlight).

## Done

- [x] [desktop-visualizer-studio-1to1] [desktop] Ported 8-mode Visualizer Studio and symmetrical platform presets (`StudioVisualizer.kt`, `StudioVisualizerConfigTest.kt`, `ScreensPlayer.kt`). (merged PR #43)
- [x] [android-charts-vpn-reliability] [app] Per-source 7.5s timeouts, fast OkHttp timeouts, Apple→iTunes fallback, Yandex `Accept-Language`, and auto-reload on reconnect. (verified on main)
- [x] [android-1to1-home-customizer] [app] Pure-Kotlin `HomeLayoutConfig.kt` (`hl1|` codec, 6 authentic 1-to-1 presets + `HomeLayoutStore`), `HomeLayoutConfigTest.kt`, symmetric visualizer+home switching in `MainViewModel.kt`, dynamic 8-section `HomeScreen.kt` (Spotify 2×3 grid, Yandex centered glowing Wave hero, Apple editorial showcase, SoundCloud vertical waveform feed), and upgraded existing `Конструктор Главного экрана` in `CustomizationScreen.kt` (zero duplicate cards, zero MiniPlayer/nav changes). Verified live on `R5GL63QD3FE` with screenshots across presets. (supersedes reverted PR #44)
- [x] [crossplatform-visualizer-2] [desktop,web-pwa] Ported Studio Visualizer 2.0 effects (placement, height, glow, bar gap, reflection, symmetry, peak caps, auto-gain, RAINBOW mode, `"Клуб / Фон"` preset) and expanded unit tests across Desktop and Web/PWA. (merged PR #46; closed duplicate PR #47)
- [x] [pwa-visualizer-2-studio] [web-pwa] Completed via PR #46 (`visualizer-studio.js`, `visualizer-studio.test.cjs`).
- [x] [android-search-library-style-presets] [app] Styled `SearchScreen.kt` & `LibraryScreen.kt` per active `AppStylePreset` (`SearchLibraryStyle.kt`, `SearchLibraryStyleMapperTest.kt`) with zero duplicate settings cards. Live phone QA fixed SoundCloud category-tile wave/icon overlap & header spacing. (merged PR #48)
- [x] [desktop-home-layout-1to1] [desktop] Ported 6 platform 1-to-1 Home layouts, reorderable Home constructor, Search/Library preset styling, and My Wave filter/history policy (`DesktopHomeLayoutConfig.kt`, `DesktopSearchLibraryStyle.kt`, `DesktopWaveFilterPolicy.kt` + tests). (merged PR #51)
- [x] [pwa-home-layout-1to1] [web-pwa] Added 1-to-1 Home layouts (`home-layout.js`), Search/Library presets, unified Android-grade Home UI (lush 2×2 tiles, Spotify 2×3 cover grid, SoundCloud waveform feed, Apple 204×248 showcase, horizontal cover carousels, topbar Wrapped/Ambient/Themes controls, zero jargon). (merged PR #50 + polish)
- [x] [pwa-infinite-wave-mixes] [web-pwa] Added infinite My Wave (`wave-engine.js`), Daily Mixes, Vibe Wrapped stats, and procedural Web Audio ambient mixer (`listening-tools.js`) unified into Home hero with no duplicate panels + tests. (merged PR #49)
- [x] [pwa-wrapped-ambient-mixer] [web-pwa] Completed via PR #49 (`listening-tools.js`, `listening-tools.test.cjs`).
- [x] [android-all-tabs-layout-reverted] [app] Reverted PR #44 (`bdfc8e5`): duplicated settings, removed Home carousels, overcrowded MiniPlayer. Superseded for Home by `android-1to1-home-customizer`.
- [x] [pwa-visualizer-studio-1to1] [web-pwa] 8-mode Canvas Visualizer Studio (`visualizer-studio.js`, `visualizer-studio.test.cjs`). (merged PR #45)
- [x] [android-visualizer-studio-2] [app] Studio-Grade Visualizer 2.0 (`vs2` codec): 4 placements, height 36..220dp, auto-gain, falling peak caps, neon glow, mirror reflection, center-out symmetry, bar gap, animated rainbow spectrum, fullscreen preview modal, `"Клуб / Фон"` preset. (verified on main)

- [x] [phase3a-android-vis-hud-wave] [app] Symmetrical platform visualizer presets + custom color picker + live rendering across all player layouts; fullscreen HUD Editor 2.0 + custom action button / volume slider builder (`HudCustomButtons.kt`); infinite My Wave with strict library exclusion, persistent history, and up to 5 seed tracks (`WaveFilterPolicy.kt`); Yandex charts fix for all regions. (verified on main)
- [x] [phase3a-desktop-search-crash-fix] [desktop] Fixed `ArtworkCache` ConcurrentHashMap NPE crash on failed/missing covers, `itemsIndexed` keys, `CoroutineExceptionHandler`, UTF-8/JSON yt-dlp hardening, uncaught error logger, SoundCloud resolve fallback, and direct Yandex chart fetch. (verified on main)
- [x] [phase3a-pwa-inapp-playback-fix] [web-pwa,supabase] Removed forced external `VM.openLink` redirects on Play, added direct `streamUrl` + SoundCloud search fallback for HTTP 400 `"Неизвестное действие"`, and Yandex RU chart fallback across PWA and Edge Function. (verified on main)

- [x] [verify-script-runner] [scripts] Add a single scripts/run_fast_checks.py helper that executes all fast PWA syntax/unit tests and scripts/check_*.py / test_*.py checks with a concise summary (matching cross-platform-ci.yml pwa job). (merged on main)
- [x] [android-lyrics-multisource] [app] Upgraded LyricsClient.kt (smart normalization, Cyrillic-Latin translit, multi-query LRCLIB scoring, lyrics.ovh fallback, LRU cache) + LyricsClientTest.kt. (merged on main)
- [x] [pwa-unify-youtube-search] [web-pwa] Unified YouTube Music + YouTube into a single clean YouTube search source with backwards compatibility and updated tests. (merged on main)
- [x] [pwa-sync-unit-tests] [web-pwa] Added offline unit tests in web-pwa/tests/collection-sync.test.cjs covering sync conflict resolution, tombstones, and provider ID filtering. (merged on main)
- [x] [android-youtube-fast-stream-download] [app] Chunked HTTP Range downloads, short-TTL stream URL reuse (play->download), and next-queue prefetch + StreamDownloadPolicyTest.kt. (merged PR #36)
- [x] [android-yt-fast-download-followup] [app] Refresh failed YouTube streams, reset fallback progress, and cancel stale queue prefetch. (merged PR #39)
- [x] [desktop-android-parity-ui] [desktop] Improved Desktop player, queue, library UX, and SoundCloud theme foundation. (merged PR #38)
- [x] [pwa-lyrics-multisource] [web-pwa] Mirrored Android multi-source lyrics normalization, LRCLIB scoring, lyrics.ovh fallback, and caching + lyrics.test.cjs. (merged on main)
- [x] [desktop-lyrics-and-search-parity] [desktop] Unified YouTube search provider and added multi-source LyricsClient + DesktopSearchLyricsTest.kt. (merged on main)
- [x] [android-hud-editor-v2] [app] Rebuilt HUD editor UX: 27 functional widgets, SoundCloud HUD preset, 4 corner drag-to-resize handles, Undo/Redo, single collapse button, safe 3-choice Exit dialog, zero cluttered hint text + HudElementsTest.kt. (merged on main `1d1dc57`)
- [x] [android-saved-theme-presets-model] [app] Added SoundCloud to AppStylePreset (#FF5500) and SavedUserThemePreset CRUD + raised PresetJson token cap to 65536 for 27-widget HUD snapshots. (merged PR #40 + `b258e5e`)
- [x] [desktop-audio-cleanup-tests] [desktop] Added unit tests in desktop/ covering stream-cache cleanup and MP3 vs M4A/WebM transcode routing decisions. (merged on main `f731b51`)
- [x] [desktop-full-android-parity] [desktop] Synced LRC lyrics UI, theme presets, and clean Russian UI. (merged PR #41)
- [x] [android-visualizer-studio] [app] Custom Audio Visualizer Studio (`VisualizerStudio.kt`, 8 modes, 4 color modes, sliders, live preview, built-in & user-saved named presets CRUD) + VisualizerStudioTest.kt. (merged on main `bcb5b1c`, supersedes `android-visualizer-config-model`)
- [x] [android-theme-studio-soundcloud] [app] Full-App Theme Studio & SoundCloud preset + Save/Apply/Share/Rename/Duplicate/Delete custom user presets + clean modern Russian UI. (merged on main `bcb5b1c`)
- [x] [pwa-full-track-offline-download] [web-pwa] Upgrade 30s iTunes previews to full unencrypted SoundCloud HLS streams, assemble full-track M4A/MP3 Blobs with MSE fallback, and add always-available IndexedDB offline save & file download buttons across Charts, Search, Community, Player, and Files (`7ef0234`).
- [x] [desktop-android-parity-wave] [desktop] Vibe Wrapped stats with deduplicated Top Artists (`DesktopStats.kt`, `ScreensStats.kt`), Daily Mixes (`DesktopDailyMixGenerator.kt`), procedural Java Sound Ambient Mixer (`DesktopAmbientMixer.kt`), Saved Theme Presets CRUD (`DesktopSavedThemePresets.kt`), upgraded Player + dock constructor (`ScreensPlayer.kt`), always-available downloads, M3U8 import/export, duplicate cleaner, and tag editor (`DesktopAudioTools.kt`) + 2 new Gradle test suites (all 9 passed).
- [x] [release-v1-3-3-all-platforms] [app,desktop,web-pwa,ios] Desktop parametric Bezier EQ, 20-card Home charts, silent beat/kit/NIST WAV filter, automatic Desktop library cover enrichment (`DesktopArtworkEnricher.kt`), automatic silent library sync (Desktop & Android), unlimited My Wave seed tracks (Android, Desktop, PWA), separate clickable multi-artists + full multi-source artist online discovery across all 4 platforms, clean jargon-free UI. (releasing `v1.3.3`)
- [x] [desktop-zero-bug-full-parity] [desktop] HLS/DRM resolver (`DesktopStreamResolver.kt`), `ffmpeg` deadlock fix, full-track chart playback & auto-recovery, `downloadDir` auto-scan, Mute/EQ re-apply fix, interactive HUD Editor (`DesktopHudConfig.kt`, `DesktopHudEditor.kt`), all 5 player layouts, synced karaoke lyrics, `WAVEFORM`/`NEON` seekbar, `ArtistDetailScreen`, My Wave seed tracks, file inspector & audio trimmer, global keyboard shortcuts + `streamAndHudTest` (10/10 Gradle suites + `SMOKE_OK` + 20/20 fast checks).
- [x] [desktop-v132-flagship-ui-and-speed] [desktop] Instant SoundCloud full-track playback first (~1.2s), parallel HLS download, `scoreStreamMatch` snippet/remix filtering, interruptible `yt-dlp` (zero zombies), startup JWT auto-refresh, clipped `MiniVisualizer`, sleek 3-column `NowPlayingBar`, sectioned `Sidebar`, gradient Hero/tiles/carousels, Search `Enter` + genre tiles + compact rows. Verified live via Monitor 2 screenshots + 10/10 Gradle suites + `SMOKE_OK` + 20/20 fast checks.
- [x] [pwa-theme-studio-soundcloud] [web-pwa] Full-app Theme Studio, SoundCloud preset, and localStorage saved user presets + theme-studio.test.cjs. (merged PR #42)
- [x] [version-check-ui-all-platforms] [app,desktop,web-pwa,ios] Clear version display ("Версия X.Y.Z") and manual "Проверить обновления" button wired to existing update checks on Android, Desktop, PWA, and cleaned jargon in iOS MoreView. (merged on main `f2c88e1`)
- [x] [android-sync-download-playback-hardening] [app,desktop] Fixed Android synced track in-place download from Library/Favorites/Playlists/Player, fixed `SYNCED` playback & bare iTunes/SoundCloud IDs, protected `DOWNLOADED`/`LOCAL` tracks from downgrade + self-healing dedup, hardened catalog/search matching on Android & Desktop (`TrackSearchMatchValidator.kt`, `LibrarySyncTrackMatcher`, cache v3).
- [x] [desktop-search-resilience-tests] [desktop] Verified `ArtworkCache.peek` null safety, M3U8 BOM/relative path import, chained duplicate durations, saved preset duplicate cap, daily mix dedup, sleep timer policy, shortcut text-input guard (`DesktopResilienceAndToolsTest.kt`, `DesktopSyncIdentityBackfillTest.kt`).
- [x] [desktop-audio-output-and-quote-card] [desktop] Added pure-JVM `DesktopAudioOutputSelector` and headless 1080×1350 PNG `DesktopQuoteCardRenderer` with unit coverage.
- [x] [cross-platform-audit-wave] [app,web-pwa,ios,scripts] Android Home offline count fix, `StatsArtistAggregator` aliases, `DailyMixGenerator` split artists, fresh backup restore, `EmailDomainValidator` `mail.com`, Exportify BOM CSV import, `SleepTimerManager` tests; PWA VM2 8-mode round-trip, unlimited wave seeds, `update-notice` dismissal fix, `local-media` retry/filename/ID fallbacks, `music.js` extension inference & 64-entry LRU, `collection.js` history window fix, `visualizer-studio` reparent fix, Wrapped alias parity, Home layout preset snapshot, shared SW version helper; iOS `SOUNDCLOUD` preset; `AGENTS.md` version drift guard.

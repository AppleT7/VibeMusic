# VibeMusic — Roadmap & AI Team Queue

Format for automated workers: `- [ ] [slug] [scope] Description`
`vm-autopilot` reads ONLY unchecked items under `## Active Queue (Autopilot-Safe)`,
runs each inside an isolated `auto/<slug>` branch, and never touches `main`.

## Active Queue (Autopilot-Safe)

- [ ] [desktop-search-resilience-tests] [desktop] Add unit tests in desktop/ covering MusicDiscoveryClient unique IDs/deduplication, SoundCloud resolve fallback ("Неизвестное действие"), and direct Yandex chart parsing.
- [ ] [pwa-visualizer-studio-8modes] [web-pwa] Port Android's 8-mode Custom Audio Visualizer Studio (OFF, BARS, MIRRORED_BARS, SOUNDCLOUD_WAVE, SMOOTH_WAVE, RING, GLOW_PULSE, DOTS), custom primary/secondary color picker, symmetrical platform presets (VibeMusic, SoundCloud, Spotify, Yandex, Apple, Deezer), and saved named visualizer presets to Web/PWA with Node unit tests.
- [ ] [desktop-visualizer-studio-8modes] [desktop] Port Android's 8-mode Custom Audio Visualizer Studio, symmetrical platform presets (VibeMusic, SoundCloud, Spotify, Yandex, Apple, Deezer), custom color picker, and saved named presets to Desktop.

## Architecture / Lead Sprints (Antigravity + Team)

- [ ] [android-all-tabs-layout-builder-1to1] [app] Full-App 1-to-1 All-Tabs Layout Builder: declarative ScreenLayoutConfig for Home, Search, Library, Navigation Bar, and Mini-Player with movable/custom action buttons and true 1-to-1 Spotify, SoundCloud, Yandex Music, Apple Music, Deezer, and VibeMusic presets.
- [ ] [cross-platform-parity-android-reference] [desktop,web-pwa,ios] Continue porting Android's upgraded HUD Editor 2.0, 8-mode Visualizer Studio, and 1-to-1 platform shells across Desktop, Web/PWA, and iOS.

## Lead / ChatGPT / Manual Queue

- [ ] [edge-music-discovery-redeploy] [supabase] Redeploy `supabase/functions/music-discovery/index.ts` so server-side `action: "resolve"` and RU Yandex fallback match the clients.
- [ ] [prod-rate-limit-deploy] [supabase] Deploy community play rate-limit migration to production after manual preflight and backup (`docs/community-play-rate-limit.md`).
- [ ] [sync-two-device-qa] [qa] Run live two-device / two-account library sync acceptance test (offline queue, tombstones, conflict recovery, account switching) per `docs/staging-library-sync-setup.md`.
- [ ] [google-oauth-live-qa] [qa] Verify Google OAuth login & post-login friends/chat/stats flows on real Android/Desktop/PWA builds.
- [ ] [ios-device-qa] [ios] Validate compiled IPA on a real iPhone (sideload or TestFlight).

## Done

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
- [x] [pwa-theme-studio-soundcloud] [web-pwa] Full-app Theme Studio, SoundCloud preset, and localStorage saved user presets + theme-studio.test.cjs. (merged PR #42)
- [x] [version-check-ui-all-platforms] [app,desktop,web-pwa,ios] Clear version display ("Версия X.Y.Z") and manual "Проверить обновления" button wired to existing update checks on Android, Desktop, PWA, and cleaned jargon in iOS MoreView. (merged on main `f2c88e1`)

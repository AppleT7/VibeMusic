# VibeMusic — Roadmap & AI Team Queue

Format for automated workers: `- [ ] [slug] [scope] Description`
`vm-autopilot` reads ONLY unchecked items under `## Active Queue (Autopilot-Safe)`,
runs each inside an isolated `auto/<slug>` branch, and never touches `main`.

## Active Queue (Autopilot-Safe)

- [ ] [pwa-lyrics-multisource] [web-pwa] Mirror Android's multi-source lyrics normalization & fallback (LRCLIB smart search + lyrics.ovh fallback) in web-pwa/js/music.js with unit tests.
- [ ] [desktop-lyrics-and-search-parity] [desktop] Bring Desktop search (unified YouTube source, no YouTube/YT Music split), playback reliability, and multi-source lyrics closer to Android parity, with collectionTest passing.
- [ ] [desktop-audio-cleanup-tests] [desktop] Add unit tests in desktop/ covering stream-cache cleanup and MP3 vs M4A/WebM transcode routing decisions.

## Architecture / Lead Sprints (Antigravity + Team)

- [ ] [android-hud-editor-v2] [app] Rebuild HUD editor UX: direct drag-to-resize corner/edge handles on canvas (no endless +/- clicks), single clear collapse/close button on inspector, safe Undo/Save/Exit confirmation (Cancel never silently wipes work), 20+ functional widgets (EQ, lyrics, timer, queue, download, share, SoundCloud waveform seekbar, custom visualizer), zero cluttered hint text.
- [ ] [android-visualizer-studio] [app] Full custom audio visualizer engine & studio: VisualizerConfig (Ring, Bars, Mirrored Bars, SoundCloud Waveform, Smooth Wave, Glow/Pulse, Dots), controls for bar count, sensitivity, smoothing, thickness, corner radius, color/gradient/cover-palette mode, bass boost, plus built-in & user-saved named visualizer presets.
- [ ] [android-theme-studio-soundcloud] [app] Full-app Theme Studio & presets parity: add SoundCloud preset (#FF5500 orange, dark surfaces, waveform progress, SC cards/nav) and upgrade Spotify, Apple Music, Yandex Music, Deezer, and VibeMusic presets so switching a preset transforms the ENTIRE app (home layout, nav bar, cards, typography, mini-player, NowPlaying, visualizer) using ONLY user-editable controls; add Save/Rename/Duplicate/Delete custom user presets + VM2 share codes.
- [ ] [cross-platform-parity-android-reference] [desktop,web-pwa,ios] Port Android's upgraded UX, unified search, lyrics, and Theme/Visualizer presets across Desktop (full overhaul from current bare state), Web/PWA, and iOS.

## Lead / ChatGPT / Manual Queue

- [ ] [prod-rate-limit-deploy] [supabase] Deploy community play rate-limit migration to production after manual preflight and backup (`docs/community-play-rate-limit.md`).
- [ ] [sync-two-device-qa] [qa] Run live two-device / two-account library sync acceptance test (offline queue, tombstones, conflict recovery, account switching) per `docs/staging-library-sync-setup.md`.
- [ ] [google-oauth-live-qa] [qa] Verify Google OAuth login & post-login friends/chat/stats flows on real Android/Desktop/PWA builds.
- [ ] [ios-device-qa] [ios] Validate compiled IPA on a real iPhone (sideload or TestFlight).

## Done

- [x] [verify-script-runner] [scripts] Add a single scripts/run_fast_checks.py helper that executes all fast PWA syntax/unit tests and scripts/check_*.py / test_*.py checks with a concise summary (matching cross-platform-ci.yml pwa job). (merged on main)
- [x] [android-lyrics-multisource] [app] Upgraded LyricsClient.kt (smart normalization, Cyrillic-Latin translit, multi-query LRCLIB scoring, lyrics.ovh fallback, LRU cache) + LyricsClientTest.kt. (merged on main)
- [x] [pwa-unify-youtube-search] [web-pwa] Unified YouTube Music + YouTube into a single clean YouTube search source with backwards compatibility and updated tests. (merged on main)
- [x] [pwa-sync-unit-tests] [web-pwa] Added offline unit tests in web-pwa/tests/collection-sync.test.cjs covering sync conflict resolution, tombstones, and provider ID filtering. (merged on main)
- [x] [android-youtube-fast-stream-download] [app] Chunked HTTP Range downloads, short-TTL stream URL reuse (play->download), and next-queue prefetch + StreamDownloadPolicyTest.kt. (merged PR #36)

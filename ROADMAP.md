# VibeMusic — Roadmap & AI Team Queue

Format for automated workers: `- [ ] [slug] [scope] Description`
`vm-autopilot` reads ONLY unchecked items under `## Active Queue (Autopilot-Safe)`,
runs each inside an isolated `auto/<slug>` branch, and never touches `main`.

## Active Queue (Autopilot-Safe)

- [ ] [android-lyrics-multisource] [app] Upgrade app/src/main/java/com/vibemusic/app/data/remote/LyricsClient.kt so lyrics are found for almost every track: smart normalization (split Artist - Title, strip feat/ft/prod/official/video/audio/remaster tags, primary artist extraction, Cyrillic-Latin transliteration), multi-query LRCLIB search with duration/title/artist scoring, plus fallback to api.lyrics.ovh and local caching, with JVM unit tests.
- [ ] [pwa-unify-youtube-search] [web-pwa] Remove the confusing YouTube vs YouTube Music split in web-pwa search providers (web-pwa/js/music.js, views.js, and related tests): unify into a single clean YouTube source matching Android's UX (preferring music results with fallback) and keep all PWA unit tests passing.
- [ ] [android-youtube-fast-stream-download] [app] Speed up YouTube online playback startup and downloads in TrackDownloader.kt and YouTubeMusicSearchClient.kt: add chunked HTTP Range downloading for googlevideo.com streams (avoiding single-stream throttling), reuse recently resolved stream URLs across play->download, and prefetch/pre-resolve next queue track stream URL with unit tests.
- [ ] [pwa-lyrics-multisource] [web-pwa] Mirror Android's multi-source lyrics normalization & fallback (LRCLIB smart search + lyrics.ovh fallback) in web-pwa/js/music.js with unit tests.
- [ ] [desktop-lyrics-and-search-parity] [desktop] Bring Desktop search (unified YouTube source, no YouTube/YT Music split), playback reliability, and multi-source lyrics closer to Android parity, with collectionTest passing.
- [ ] [pwa-sync-unit-tests] [web-pwa] Add unit tests in web-pwa/tests/ covering library sync conflict resolution / tombstone handling and provider ID filtering without network access.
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

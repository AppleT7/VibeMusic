# VibeMusic — Roadmap & AI Team Queue

Format for automated workers: `- [ ] [slug] [scope] Description`
`vm-autopilot` reads ONLY unchecked items under `## Active Queue (Autopilot-Safe)`,
runs each inside an isolated `auto/<slug>` branch, and never touches `main`.

## Active Queue (Autopilot-Safe)

- [ ] [pwa-sync-unit-tests] [web-pwa] Add unit tests in web-pwa/tests/ covering library sync conflict resolution / tombstone handling and provider ID filtering without network access.
- [ ] [desktop-audio-cleanup-tests] [desktop] Add unit tests in desktop/ covering stream-cache cleanup and MP3 vs M4A/WebM transcode routing decisions.
- [ ] [parity-audit-refresh] [docs] Audit scripts/ and current main (v1.2.9) and append a brief dated addendum to PLATFORM_PARITY_AUDIT.md covering v1.2.3-v1.2.9 changes (multi-source discovery, SoundCloud, in-app update checks, YouTube recovery).

## Lead / ChatGPT / Manual Queue

- [ ] [prod-rate-limit-deploy] [supabase] Deploy community play rate-limit migration to production after manual preflight and backup (`docs/community-play-rate-limit.md`).
- [ ] [sync-two-device-qa] [qa] Run live two-device / two-account library sync acceptance test (offline queue, tombstones, conflict recovery, account switching) per `docs/staging-library-sync-setup.md`.
- [ ] [google-oauth-live-qa] [qa] Verify Google OAuth login & post-login friends/chat/stats flows on real Android/Desktop/PWA builds.
- [ ] [ios-device-qa] [ios] Validate compiled IPA on a real iPhone (sideload or TestFlight).

## Done

- [x] [verify-script-runner] [scripts] Add a single scripts/run_fast_checks.py helper that executes all fast PWA syntax/unit tests and scripts/check_*.py / test_*.py checks with a concise summary (matching cross-platform-ci.yml pwa job). (merged on main)

<!-- Move merged tasks here with commit hash / PR link -->

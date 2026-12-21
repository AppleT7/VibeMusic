# VibeMusic — AI Agent Instructions

Cross-platform music player built in one monorepo.
Read `PROJECT_STATE.md` and `ROADMAP.md` before planning or editing.

## Architecture

- `app/` — Android app (Kotlin, Jetpack Compose, Media3, Room, Hilt/manual DI).
- `desktop/` — Desktop app for Windows & Linux (Compose Multiplatform / JVM, VLC, ffmpeg, yt-dlp).
- `web-pwa/` — Browser / PWA client (Vanilla JS, CSS, Service Worker, IndexedDB).
- `ios/` — iOS app (SwiftUI, XcodeGen project spec, AVPlayer).
- `supabase/` — Database migrations, RLS policies, and Edge Functions (`music-discovery`).
- `scripts/` — Cross-platform version sync, static/schema verification scripts, and preflight tests.
- `docs/` — Operational setup guides (OAuth, staging sync, community play rate limits).

## Source of Truth

- **Canonical version:** `release-version.txt` (currently `1.2.9`). Never hardcode version bumps separately — update `release-version.txt` and run `python3 scripts/sync_release_version.py`.
- **Current status & gaps:** `PROJECT_STATE.md` and `PLATFORM_PARITY_AUDIT.md`.
- **Task queue:** `ROADMAP.md` (autopilot picks unchecked items under `## Active Queue (Autopilot-Safe)`).
- **Cloud sync contract:** `LIBRARY_SYNC_CONTRACT.md` (strict provider-ID rules; no local paths/URIs/audio bytes in cloud).

## Verification Commands (match `.github/workflows/cross-platform-ci.yml`)

- **Fast PWA & Python checks:**
  ```bash
  node --check web-pwa/js/*.js web-pwa/config.js web-pwa/config.example.js web-pwa/sw.js
  node --test web-pwa/tests/*.test.cjs
  python3 scripts/test_release_version_sync.py
  python3 -m unittest scripts.test_production_migration_preflight
  ```
  Plus local static checks: `python3 scripts/check_*.py` (skip deploy/staging network scripts).
- **Android unit tests:**
  ```bash
  gradle :app:testDebugUnitTest --no-daemon
  ```
  Full Android CI check:
  ```bash
  gradle :app:assembleDebug :app:testDebugUnitTest :app:assembleStaging :app:testStagingUnitTest --no-daemon
  ```
- **Desktop compile & tests:**
  ```bash
  gradle -p desktop compileKotlin collectionTest --no-daemon
  ```
- **iOS:** no Swift/Xcode compiler on Linux; CI builds on `macos-latest` (`xcodegen generate` + simulator build). Keep Swift edits syntactically clean and run `python3 scripts/check_ios_*.py`.

## Strict Rules

1. **Secrets & binaries:** NEVER read, print, commit, or leak `local.properties`, `signing.properties`, `*.jks`, `*.keystore`, `*.apk`, or tokens/keys matching `eyJhbGci`, `service_role`, or `sk-`.
2. **Branch safety:** Automated workers MUST work only in isolated branches (`auto/<slug>`). NEVER commit or push directly to `main`, and NEVER create/push release tags without explicit user approval.
3. **Minimal scope:** Change only the files needed for the assigned task. Do not refactor unrelated platforms or overwrite user edits.
4. **Always verify:** Run the relevant verification command(s) before finishing and report exact pass/fail output.
5. **Version & releases:** Only bump versions or trigger releases when explicitly asked; rely on GitHub Actions (`release.yml`, `cross-platform-ci.yml`, `pages.yml`).
6. **Russian UX strings:** Keep user-facing UI text in clear, natural Russian without technical jargon or raw error dumps.

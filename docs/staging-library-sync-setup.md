# Library sync staging checks and test builds

This workflow targets only the dedicated Supabase staging project:

- Project: `VibeMusic-staging`
- Project ref: `aoajubarqgzoyfnaavhf`
- API URL: `https://aoajubarqgzoyfnaavhf.supabase.co`
- The staging project ref is pinned in the workflow and checked by the smoke-test script and PWA build.
- The build jobs use only the staging project's publishable/anon key. They never use the production Supabase URL or key.
- Test records are soft-deleted (tombstoned), never physically deleted.

## One-time setup

1. Open the [VibeMusic-staging Supabase dashboard](https://supabase.com/dashboard/project/aoajubarqgzoyfnaavhf).
2. Under **Authentication → Users**, create two dedicated test users. Use separate strong passwords and confirm both email addresses. Do not use personal production accounts.
3. In the GitHub repository, open **Settings → Environments → staging**. Create the `staging` environment if it does not exist.
4. Add these environment secrets (never commit them or paste them into an issue or chat):

   - `SUPABASE_STAGING_ANON_KEY` — the staging project's publishable/anon client key.
   - `SUPABASE_STAGING_USER_A_EMAIL`
   - `SUPABASE_STAGING_USER_A_PASSWORD`
   - `SUPABASE_STAGING_USER_B_EMAIL`
   - `SUPABASE_STAGING_USER_B_PASSWORD`

   The workflow pins the project URL and ref, so no URL secret is needed. Never use a `service_role` or secret API key.

## Run staging checks and build test clients

1. Open **Actions → Library sync · staging checks and client builds**.
2. Choose **Run workflow**, select `staging`, and start it.
3. Wait for the run's jobs to complete. A successful run verifies the two-account RLS/change-feed smoke test and creates separate staging-only artifacts:
   - `VibeMusic-Staging-Android-APK` — Android staging APK (separate app ID, safe to install alongside production).
   - `VibeMusic-Staging-Linux-Desktop` — Linux `.deb` and/or `.AppImage` packages with a separate staging package name.
   - `VibeMusic-Staging-PWA` — a ZIP containing the PWA with its config pinned to staging.
   - `VibeMusic-Staging-iOS-Simulator` — an unsigned app for the iOS Simulator with a separate bundle ID, not a physical-device IPA.
4. Download the artifacts from the completed workflow run. They expire after 14 days.

These builds are for testing only. Do not upload them to a public release or use them as production builds. Sign into them with the dedicated staging test accounts, never with a production account. The Android build uses the separate package ID `com.vibemusic.app.staging` and is labelled **VibeMusic STAGING**; it can be installed alongside the production app. The Desktop window is labelled **VibeMusic Desktop STAGING**, and package names are `VibeMusic-Staging` / `vibemusic-staging`; the staging client also uses `~/.vibemusic-staging` and `~/VibeMusic-Staging` for its local data/session and downloads, separate from production. The iOS Simulator bundle ID is `com.vibemusic.ios.staging`. The PWA bundle contains a staging-only `config.js`; serve the extracted files over HTTP rather than opening `index.html` directly. The iOS artifact is intended for a Mac with the iOS Simulator.

## Cross-platform test sequence

Use the same staging test account on each client in turn:

1. On Android, sign into staging User A, add a provider-backed favourite, create a playlist, and add a provider-backed track to it. Press **Sync**.
2. On Desktop and PWA, sign into the same User A and press **Sync**. Confirm that the favourite and playlist arrive. Verify that cloud-only metadata has no playable local file until a matching local download exists.
3. Make a change on Desktop or PWA, sync there, then sync Android and verify the change comes back.
4. Add a history event by playing a track on one client; sync and verify it appears on another client.
5. Turn off networking on one client, make a local change, turn networking back on, press **Sync**, and verify the pending mutation is delivered once.
6. On separate clients, sign into staging User B and verify User A's cloud-only favourites/playlists/history are not visible. Do not use the same local device library as a proof of account isolation: local collections are device-local and a first sync for a newly signed-in account may seed that account from the device's existing provider-backed local collection.
7. Delete a cloud favourite or playlist, sync the change to another client, then retry an older pending mutation. The deleted playlist/membership must not be revived; an explicit re-add of a favourite is allowed.

Before testing, make a local export/backup of any collection you care about. These tests are not a production rollout. If an operation is reported as blocked, preserve the error message and do not repeatedly retry it; blocked conflicts need inspection.

## What the automated smoke test covers

The script signs in at runtime with two ordinary authenticated staging users. It verifies account separation, ownership enforcement, monotonic server revisions, change-feed payloads, duplicate-favourite rejection, and tombstone behavior. It refuses service-role tokens and attempts to tombstone any generated records even if a check fails. The script leaves test tombstones in staging and never physically deletes rows.

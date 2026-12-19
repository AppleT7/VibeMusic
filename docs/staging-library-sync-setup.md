# Library sync staging smoke test

This workflow runs only against the dedicated Supabase staging project:

- Project: `VibeMusic-staging`
- Project ref: `aoajubarqgzoyfnaavhf`
- API URL is pinned in the workflow and checked again by the test script.
- The script refuses service-role tokens and signs in as two ordinary test users.
- Test records are soft-deleted (tombstoned), never physically deleted.

## One-time setup

1. Open the [VibeMusic-staging Supabase dashboard](https://supabase.com/dashboard/project/aoajubarqgzoyfnaavhf).
2. Go to **Authentication → Users** and create two dedicated test users, for example `vibemusic-staging-a@your-domain` and `vibemusic-staging-b@your-domain`. Use separate strong passwords and confirm both email addresses in the dashboard. Do not use personal production accounts.
3. In the GitHub repository, open **Settings → Environments → staging**. Create the `staging` environment if it does not exist.
4. Add these environment secrets (never commit them to the repository and never paste them into an issue or chat):

   - `SUPABASE_STAGING_ANON_KEY` — the staging project's anon/publishable client key.
   - `SUPABASE_STAGING_USER_A_EMAIL`
   - `SUPABASE_STAGING_USER_A_PASSWORD`
   - `SUPABASE_STAGING_USER_B_EMAIL`
   - `SUPABASE_STAGING_USER_B_PASSWORD`

   The workflow already pins the URL and project ref, so no URL or project-ref secret is needed. Do not use a `service_role` or secret API key.

## Run the test

For an owner-authored pull request from this repository targeting `main`, the staging smoke test runs automatically when the PR changes the workflow, test script, migrations or bootstrap schema. Other PRs and forks do not receive the staging environment secrets. Once this workflow exists on the default branch, it can also be started manually:

1. Open **Actions → Library sync · staging RLS and change feed**.
2. Choose **Run workflow**, select `staging`, and start it.
3. A successful run verifies two-account isolation, ownership enforcement, revision ordering, change-feed payloads, duplicate-favorite rejection, and tombstone behavior.

The test signs in at runtime, so access tokens are short-lived and do not need to be stored as GitHub secrets. If a run fails, inspect the job log; do not copy credentials into the log or a public issue.

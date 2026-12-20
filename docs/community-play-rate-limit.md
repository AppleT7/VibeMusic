# Community play-count rate limit

The public community playback counter remains available to guests, but the
PostgREST Data API now checks a per-client rate limit before executing
`rpc/increment_community_track_play`.

## Limits

| Caller | Five-minute window | One-hour window | Identity |
| --- | ---: | ---: | --- |
| Guest (`anon`) | 60 requests | 300 requests | HMAC-SHA256 of Cloudflare's `CF-Connecting-IP` |
| Signed-in (`authenticated`) | 120 requests | 600 requests | HMAC-SHA256 of the Supabase JWT subject |

The windows are fixed UTC-aligned buckets (five minutes and one hour), not a
sliding window. A client can therefore use part of its allowance on either side
of a bucket boundary. These are abuse-throttling limits, not proof that a play
represents a human listener.

Guest identity uses Cloudflare's `CF-Connecting-IP`, which Cloudflare overwrites
with the IP of the source connection. The implementation deliberately does not
trust `X-Forwarded-For`: a caller can supply that header and a proxy may append
its own address after the spoofed value. If `CF-Connecting-IP` is missing or
invalid, the public counter fails closed with HTTP 429 rather than using an
untrusted fallback.

## Privacy and permissions

- A random 32-byte HMAC secret is generated once and retained in the private
  schema. Client IPs and user IDs are not written to the rate-limit table.
- The private rate-limit tables have RLS enabled, no client table grants, and
  are stored outside the schemas exposed by the Data API.
- The hook itself is in the private schema. PostgREST invokes it after JWT-role
  impersonation, so the API roles receive `USAGE` on the private schema and
  `EXECUTE` on this one no-argument function only. They do not receive access
  to the private tables.
- The hook returns immediately for all requests except
  `POST /rpc/increment_community_track_play`.
- A rejected request returns HTTP 429. Because the rejection rolls back the
  request transaction, the stored count remains at the threshold and repeated
  requests continue to be rejected until the next bucket.
- Old pseudonymous keys are pruned opportunistically after 24 hours.

## Deployment and verification

Migrations, in order:

1. `20261220135131_community_play_rate_limit.sql`
2. `20261220135422_community_play_rate_limit_rls.sql`
3. `20261220135554_community_play_rate_limit_private_hook.sql`
4. `20261220140213_community_play_rate_limit_trusted_ip_header.sql`
5. `20261220223628_community_play_rate_limit_pgrst_error_fields.sql` (superseded error-format attempt)
6. `20261220223947_community_play_rate_limit_pt429_status.sql`

All six migration versions exist in staging. The final staging runtime state
was separately inspected: the active hook is in `private`, the authenticator
role points `pgrst.db_pre_request` to that private hook, and the executable
guest-IP branch uses only `CF-Connecting-IP`. Both private tables have RLS
enabled; the client roles cannot read them; the private hook is executable by
the required API roles; there is exactly one HMAC secret and no leftover test
counter rows.

The staging migration files were refined after their first application. As a
result, the SQL text stored in the four existing staging migration-history
records is not byte-for-byte identical to the current branch files. Do not copy
staging migration-history rows into production or treat the matching version
numbers as proof that the original SQL text is identical. The current staging
runtime state is instead verified by inspecting the live function and by
running the current transactional SQL integration test. The first real HTTP
threshold test exposed a `PGRST121` failure while using the custom `RAISE
PGRST` JSON envelope. Adding its documented fields did not clear the parser
failure. The sixth migration therefore switches both rejection paths to the
documented `PT429` SQLSTATE, which maps directly to HTTP 429 without custom
JSON parsing. The fifth migration remains recorded in staging history but is
superseded by the sixth.

The repeatable `supabase/tests/community_play_rate_limit.sql` was executed on
staging. It tests the actual `anon` and `authenticated` database roles and
checks the 60/61 and 300/301 guest thresholds and the 120/121 and 600/601
authenticated thresholds. It also checks that changing `X-Forwarded-For`
does not change guest identity, that a missing `CF-Connecting-IP` fails
closed even when `X-Forwarded-For` is supplied, and that rejected calls do not
increase the stored counters. The test ends with `ROLLBACK`.

PostgREST logs confirmed that its configuration and schema cache reload
successfully and that the private hook does not appear in the public RPC list.
A protected manual staging workflow also contains a real HTTP smoke test; the
ordinary pull-request CI does not have access to the environment-scoped key.

### Production migration preflight

The production project was inspected read-only on 2026-12-21:

- `public.community_tracks` and `public.increment_community_track_play(uuid)`
  exist.
- The `private` schema, private rate-limit hook, and authenticator
  `pgrst.db_pre_request` setting do not exist yet.
- Production has five existing migration-history records whose remote
  `version` values are execution timestamps, while their `name` values
  retain the repository migration names. The stored SQL payloads of all five
  records were compared with the matching repository migrations using
  PostgreSQL MD5; all five matched exactly.
- Two additional repository migrations have no production history row:
  `20261219235909_application_schema_baseline` and
  `20261220000142_community_rpc_role_hardening`. Their effects are already
  present in production, so they must be marked **applied in history only**,
  not executed again. The baseline preflight found all 14 expected public
  tables, all 109 declared columns, all 14 functions, all 16 triggers, all 51
  policies, all 14 indexes, and RLS enabled on all 14 tables. The 109
  expected column names were checked against `information_schema.columns`,
  and the source bodies of all 14 expected public functions were compared
  with PostgreSQL `md5(prosrc)`; every function body matched exactly. It also
  found all 36 reserved artist slugs, the three expected public storage
  buckets and both storage policies, plus no blank profile public IDs. The
  separate RPC-hardening preflight confirmed that anonymous callers cannot
  execute the like or moderation RPCs while authenticated callers can.

The production history repair therefore has three parts: mark the five
execution-time records reverted, mark their five repository versions applied,
and mark the two already-present schema migrations applied without rerunning
their SQL.

From the repository root, first link the CLI to the exact production project.
The current Supabase CLI documentation requires a linked project for
`migration repair`; keep the production credentials in environment
variables or a local shell session, never commit them:

```sh
export SUPABASE_ACCESS_TOKEN='...'
export SUPABASE_DB_PASSWORD='...'
supabase link --project-ref vzipjvkubxqrnwjslaux
supabase migration list
```

The migration repair commands below change only
`supabase_migrations.schema_migrations`. They do not execute or revert
application SQL:

```sh
set -e
supabase migration repair 20261219220753 20261219220811 20261219220841 20261219220845 20261219222005 --status reverted
supabase migration repair 20261219200300 20261219200444 20261219200516 20261219203457 20261219235909 20261220000142 20261220010000 --status applied
supabase migration list
```

Stop if the five old execution-time versions are not gone, or if all seven
repository versions are not shown as applied. Do not retry blindly.

Only after that history check, inspect the pending plan:

```sh
supabase db push --dry-run
```

The plan must contain **only** these six rate-limit migrations and nothing
else:

1. `20261220135131_community_play_rate_limit.sql`
2. `20261220135422_community_play_rate_limit_rls.sql`
3. `20261220135554_community_play_rate_limit_private_hook.sql`
4. `20261220140213_community_play_rate_limit_trusted_ip_header.sql`
5. `20261220223628_community_play_rate_limit_pgrst_error_fields.sql`
6. `20261220223947_community_play_rate_limit_pt429_status.sql`

If the dry-run includes either the baseline or any unrelated migration, stop
and do not run `db push`. When the plan is exactly those six files, apply
them with the normal migration workflow:

```sh
supabase db push
supabase migration list
```

Then use the Supabase SQL Editor or the connected database tool to execute
`supabase/tests/community_play_rate_limit.sql` as one transaction. It ends
with `ROLLBACK`. Verify the authenticator hook, live function body, RLS,
grants and PostgREST reload logs. Finally run the real HTTP smoke test against
production (using only the public anon key and a nonexistent UUID):

```sh
SUPABASE_URL=https://vzipjvkubxqrnwjslaux.supabase.co SUPABASE_ANON_KEY='...' python3 scripts/test_community_play_rate_limit_staging.py
```

The smoke test requires the first guest request to succeed, then verifies
that request 61 returns the expected HTTP 429 with PostgREST `PT429`. It
does not change any track row. Only after these production checks pass should
PR #34 be merged and the PWA deployment allowed to publish.

Do not run an ordinary `supabase db push` before the history repair or when
the dry-run includes any migration other than the six rate-limit files. Do not
copy staging migration-history rows into production.

## Rollback

To disable the rate limit without dropping its stored state:

```sql
alter role authenticator reset pgrst.db_pre_request;
notify pgrst, 'reload config';
```

The private function and tables can remain in place for investigation or a
future re-enable. Do not drop the whole `private` schema: it may contain
unrelated application objects in a later deployment.
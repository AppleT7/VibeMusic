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

The production project was inspected read-only on 2026-12-20:

- `public.community_tracks` and `public.increment_community_track_play(uuid)`
  exist.
- The `private` schema, private rate-limit hook, and authenticator
  `pgrst.db_pre_request` setting do not exist yet.
- Production has five existing migration-history records whose remote
  `version` values are the execution timestamps, while their `name` values
  retain the repository migration names.
- The stored SQL for all five records was compared with the corresponding
  current repository files using PostgreSQL MD5; all five matched exactly.
  This confirms that the discrepancy is in history timestamps, not in those
  five SQL payloads.

The production history can therefore be normalized with the supported
`supabase migration repair` command. This changes only
`supabase_migrations.schema_migrations`; it does not rerun or revert schema
SQL. Review the mapping below before running it:

| Current production version (mark reverted) | Repository version (mark applied) | Migration |
| --- | --- | --- |
| `20261219220753` | `20261219200300` | `community_track_write_security` |
| `20261219220811` | `20261219200444` | `library_sync_foundation` |
| `20261219220841` | `20261219200516` | `library_sync_policy_performance` |
| `20261219220845` | `20261219203457` | `library_sync_playlist_fk_index` |
| `20261219222005` | `20261220010000` | `public_api_privilege_hardening` |

From the repository root, first check the installed CLI syntax with
`supabase migration repair --help`. With the current CLI's `--remote=<ref>`
syntax, the history-only repair is:

```sh
set -e
supabase migration repair 20261219220753 20261219220811 20261219220841 20261219220845 20261219222005 --status reverted --remote=vzipjvkubxqrnwjslaux
supabase migration repair 20261219200300 20261219200444 20261219200516 20261219203457 20261220010000 --status applied --remote=vzipjvkubxqrnwjslaux
supabase migration list --remote=vzipjvkubxqrnwjslaux
```

Do not run `supabase db push` until the migration list shows the five
repository versions as applied and no corresponding execution-time versions
remaining. If either repair command fails, stop and inspect the migration list;
do not retry blindly.

After the history is aligned and this PR is on the deployment branch, apply
the six new rate-limit migrations to production in order with the normal
migration workflow. Then verify the role setting, the function body, RLS and
grants, run the SQL integration test in a rollback transaction, inspect
PostgREST reload logs, and perform the protected HTTP smoke test before
publishing the PWA change. The smoke test accepts an already-exhausted bucket
only when the response body contains the `PT429` code and explicit rate-limit
message; a fail-closed missing-IP response is not counted as success.

Do not run a blind `supabase db push` or copy staging migration records into
production. The history repair above is deliberately limited to the five
existing records whose SQL was verified to match the repository exactly.

## Rollback

To disable the rate limit without dropping its stored state:

```sql
alter role authenticator reset pgrst.db_pre_request;
notify pgrst, 'reload config';
```

The private function and tables can remain in place for investigation or a
future re-enable. Do not drop the whole `private` schema: it may contain
unrelated application objects in a later deployment.
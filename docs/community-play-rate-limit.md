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

All four migrations are applied and verified on the staging Supabase project.
SQL integration checks run the hook under the actual `anon` and
`authenticated` database roles and confirm the 60/61 and 300/301 guest
thresholds and the 120/121 and 600/601 authenticated thresholds. They also
verify spoofed `X-Forwarded-For`, fail-closed behavior without the trusted
header, and transaction rollback.
PostgREST logs confirm that its configuration and schema cache reload
successfully and that the private hook does not appear in the public RPC list.

For repeatable role-level checks, run `supabase/tests/community_play_rate_limit.sql`
in the staging SQL Editor or through the Supabase SQL tool. It uses reserved
documentation IP ranges and wraps every fixture in a transaction ending with
`ROLLBACK`, so it leaves no test counter rows behind.

**Production has not been migrated.** Apply these migrations to production
only after reviewing the staging rollout and confirming that its traffic and
proxy headers behave as expected.

### Production migration preflight

The production project was inspected read-only on 2026-12-20:

- `public.community_tracks` and `public.increment_community_track_play(uuid)` exist.
- The `private` schema, private rate-limit hook, and `pgrst.db_pre_request`
  setting do not exist yet.
- Production's recorded migration versions differ from the repository/staging
  migration versions (some production entries store the execution timestamp
  separately from the original migration filename).

Do not run a blind `supabase db push` or copy staging migration records into
production. First reconcile the production migration history with the actual
schema and decide which existing migrations are already represented. Then
apply the four rate-limit migrations in order, verify the Cloudflare header on
live PostgREST traffic, and check the Security Advisor and PostgREST logs.

## Rollback

To disable the rate limit without dropping its stored state:

```sql
alter role authenticator reset pgrst.db_pre_request;
notify pgrst, 'reload config';
```

The private function and tables can remain in place for investigation or a
future re-enable. Do not drop the whole `private` schema: it may contain
unrelated application objects in a later deployment.

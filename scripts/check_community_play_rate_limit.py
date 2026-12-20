#!/usr/bin/env python3
"""Static guardrails for the community play-count rate limiter."""

from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
BASE_SQL = (ROOT / "supabase/migrations/20261220135131_community_play_rate_limit.sql").read_text(
    encoding="utf-8"
)
RLS_SQL = (ROOT / "supabase/migrations/20261220135422_community_play_rate_limit_rls.sql").read_text(
    encoding="utf-8"
)
HOOK_SQL = (ROOT / "supabase/migrations/20261220135554_community_play_rate_limit_private_hook.sql").read_text(
    encoding="utf-8"
)
TRUSTED_IP_SQL = (ROOT / "supabase/migrations/20261220140213_community_play_rate_limit_trusted_ip_header.sql").read_text(
    encoding="utf-8"
)
PT429_SQL = (ROOT / "supabase/migrations/20261220223947_community_play_rate_limit_pt429_status.sql").read_text(
    encoding="utf-8"
)
# Ignore explanatory SQL comments when checking which request headers executable code reads.
TRUSTED_IP_EXECUTABLE = "\n".join(
    line for line in TRUSTED_IP_SQL.splitlines()
    if not line.lstrip().startswith("--")
).lower()
TEST_SQL = (ROOT / "supabase/tests/community_play_rate_limit.sql").read_text(
    encoding="utf-8"
)
PRODUCTION_DEPLOY_SCRIPT = (ROOT / "scripts/deploy_community_play_rate_limit_production.py").read_text(
    encoding="utf-8"
)


def require(condition: bool, message: str) -> None:
    if not condition:
        raise SystemExit(f"Community play-rate-limit check failed: {message}")


require("create schema if not exists private" in BASE_SQL
        and "revoke all on schema private from public, anon, authenticated" in BASE_SQL,
        "rate-limit state must live outside exposed API schemas")
require("private.community_play_rate_limit_secret" in BASE_SQL
        and "extensions.gen_random_bytes(32)" in BASE_SQL,
        "a random server-side HMAC key must be created once")
require("client_key bytea primary key" in BASE_SQL
        and "bucket_5m" in BASE_SQL and "bucket_1h" in BASE_SQL,
        "the private rate-limit table must store client hashes and fixed-window counters")
require("alter table private.community_play_rate_limit_secret enable row level security" in RLS_SQL
        and "alter table private.community_play_rate_limits enable row level security" in RLS_SQL,
        "both private rate-limit tables must have RLS enabled")

require("create or replace function private.community_play_rate_limit_pre_request()" in HOOK_SQL,
        "the pre-request hook must live in the non-exposed private schema")
require("v_method <> 'POST' or v_path <> 'rpc/increment_community_track_play'" in HOOK_SQL,
        "the hook must leave every unrelated Data API route untouched")
require("v_identity := 'ip:' || host(v_ip)" in HOOK_SQL
        and "v_identity := 'user:' || v_subject" in HOOK_SQL
        and "extensions.hmac(v_identity, encode(v_secret, 'hex'), 'sha256')" in HOOK_SQL,
        "guest IPs and authenticated user IDs must be stored only as keyed HMACs")
require("v_limit_5m := 60" in HOOK_SQL and "v_limit_1h := 300" in HOOK_SQL,
        "guest limits must be 60 requests per five minutes and 300 per hour")
require("v_limit_5m := 120" in HOOK_SQL and "v_limit_1h := 600" in HOOK_SQL,
        "authenticated limits must be 120 requests per five minutes and 600 per hour")
require("v_headers ->> 'cf-connecting-ip'" in TRUSTED_IP_EXECUTABLE
        and "x-forwarded-for" not in TRUSTED_IP_EXECUTABLE,
        "guest limits must use Cloudflare connection IP and never trust client-supplied X-Forwarded-For")

require(PT429_SQL.count("raise sqlstate 'PT429'") == 2
        and "raise sqlstate 'PGRST'" not in PT429_SQL,
        "both rate-limit rejection paths must use PostgREST's direct HTTP 429 SQLSTATE")
require("if v_count_5m > v_limit_5m or v_count_1h > v_limit_1h then" in HOOK_SQL
        and "status', 429" in HOOK_SQL,
        "excess requests must be rejected with HTTP 429")
require("security definer" in HOOK_SQL
        and "set search_path = pg_catalog, public, extensions, private" in HOOK_SQL,
        "the private hook must use SECURITY DEFINER with a pinned search_path")
require("grant usage on schema private to anon, authenticated, service_role, authenticator" in HOOK_SQL,
        "PostgREST's impersonated roles need only schema usage to invoke the hidden hook")
require("grant execute on function private.community_play_rate_limit_pre_request()" in HOOK_SQL
        and "to anon, authenticated, service_role, authenticator" in HOOK_SQL,
        "all PostgREST request roles must be able to invoke the hook after impersonation")
require("alter role authenticator" in HOOK_SQL
        and "pgrst.db_pre_request = 'private.community_play_rate_limit_pre_request'" in HOOK_SQL
        and "notify pgrst, 'reload config'" in HOOK_SQL,
        "PostgREST must load the private pre-request hook")
require("drop function if exists public.community_play_rate_limit_pre_request()" in HOOK_SQL,
        "the internal hook must not remain exposed as a public RPC")
require("delete from private.community_play_rate_limits" in HOOK_SQL
        and "updated_at < v_now - interval '24 hours'" in HOOK_SQL,
        "expired pseudonymous rate-limit keys must be pruned")

require("set local role anon" in TEST_SQL and "set local role authenticated" in TEST_SQL,
        "SQL integration test must exercise actual guest and authenticated roles")
require("request 61" in TEST_SQL or "1..60" in TEST_SQL,
        "SQL integration test must exercise the guest threshold")
require("1..120" in TEST_SQL and "CF-Connecting-IP" in TEST_SQL
        and "X-Forwarded-For" in TEST_SQL,
        "SQL integration test must cover authenticated limits and spoofed forwarded IP")
require("1..300" in TEST_SQL and "1..600" in TEST_SQL
        and "v_count_1h <> 300" in TEST_SQL and "v_count_1h <> 600" in TEST_SQL,
        "SQL integration test must cover the guest and authenticated hourly limits")
require("rollback;" in TEST_SQL,
        "SQL integration test must roll back all fixture counters")

require('PROJECT_REF = "vzipjvkubxqrnwjslaux"' in PRODUCTION_DEPLOY_SCRIPT
        and "OLD_REMOTE_VERSIONS" in PRODUCTION_DEPLOY_SCRIPT
        and "REPAIRED_BASE_VERSIONS" in PRODUCTION_DEPLOY_SCRIPT
        and "RATE_LIMIT_VERSIONS" in PRODUCTION_DEPLOY_SCRIPT,
        "production deployment helper must be pinned to the reviewed project and migration sets")
require("--dry-run" in PRODUCTION_DEPLOY_SCRIPT
        and "--confirm-production-ref" in PRODUCTION_DEPLOY_SCRIPT
        and "APPLY-" in PRODUCTION_DEPLOY_SCRIPT,
        "production deployment helper must require dry-run review and explicit confirmation")
require("remote_after != REPAIRED_BASE_VERSIONS" in PRODUCTION_DEPLOY_SCRIPT
        and "remote_after != EXPECTED_LOCAL_VERSIONS" in PRODUCTION_DEPLOY_SCRIPT,
        "production deployment helper must verify migration history after both phases")

print("Community play-rate-limit static checks passed")